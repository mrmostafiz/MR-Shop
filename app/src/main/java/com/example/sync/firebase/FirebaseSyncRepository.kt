package com.example.sync.firebase

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.room.withTransaction
import com.example.R
import com.example.data.database.MrShopDatabase
import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.DriveBackupRecordEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.PaymentEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.StockMovementEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.SyncQueueEntity
import com.example.sync.queue.SyncPayloadMapper
import com.example.utils.BackupHelper
import com.example.utils.WrappedKeyData
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

data class FirebaseUserSummary(
    val uid: String,
    val email: String,
    val displayName: String
)

class FirebaseSyncRepository(
    context: Context
) {
    private val appContext = context.applicationContext

    val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    // CRITICAL: Always pass explicit provisioned databaseId from firebase_applet_config.xml
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    fun currentUserSummary(): FirebaseUserSummary? {
        val user = auth.currentUser ?: return null
        return FirebaseUserSummary(
            uid = user.uid,
            email = user.email.orEmpty(),
            displayName = user.displayName.orEmpty()
        )
    }

    /**
     * Authenticates with Firebase using Google Sign-In via Jetpack Credential Manager.
     * Uses R.string.default_web_client_id generated from google-services.json.
     */
    suspend fun signInWithGoogle(activity: Activity): Result<FirebaseUserSummary> {
        return try {
            val credentialManager = CredentialManager.create(activity)
            val webClientId = activity.getString(R.string.default_web_client_id)

            val response = try {
                // Interactive Google account picker
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                    .build()
                val req = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                credentialManager.getCredential(activity, req)
            } catch (cancel: GetCredentialCancellationException) {
                return Result.failure(IllegalStateException("Google Sign-In cancelled"))
            } catch (_: NoCredentialException) {
                // Secondary option on devices needing GetGoogleIdOption
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .build()
                val req = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                credentialManager.getCredential(activity, req)
            }

            val googleCred = GoogleIdTokenCredential.createFrom(response.credential.data)
            val firebaseCred = GoogleAuthProvider.getCredential(googleCred.idToken, null)
            val authRes = auth.signInWithCredential(firebaseCred).await()
            val user: FirebaseUser = authRes.user
                ?: return Result.failure(IllegalStateException("Firebase sign-in returned no user"))

            // Initialize / update sync_meta document
            updateSyncMeta(0L, 0L, "CONNECTED").getOrNull()

            Result.success(
                FirebaseUserSummary(
                    uid = user.uid,
                    email = user.email.orEmpty(),
                    displayName = user.displayName.orEmpty()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut() {
        runCatching {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        }
        runCatching {
            auth.signOut()
        }
    }

    suspend fun testConnection(): Result<String> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Not signed in to Firebase"))
        val path = "users/$uid/sync_meta/primary"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("sync_meta").document("primary")
            val existing = docRef.get(Source.SERVER).await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceLabel(),
                        "lastSyncStatus" to "CONNECTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    SyncMetaCloud(
                        userId = uid,
                        deviceName = deviceLabel(),
                        pendingCount = 0L,
                        failedCount = 0L,
                        lastSyncStatus = "CONNECTED"
                    ).toCreateMap()
                ).await()
            }
            Result.success("Firebase Firestore connected ($uid)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
        }
    }

    suspend fun syncQueueBatch(events: List<SyncQueueEntity>): Result<List<String>> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Firebase user not signed in"))
        if (events.isEmpty()) return Result.success(emptyList())

        return try {
            val accepted = mutableListOf<String>()
            val baseCol = firestore.collection("users").document(uid).collection("shop_records")
            // Firestore allows max 500 ops per WriteBatch; our queue batch is <= 25
            for (ev in events) {
                val rawId = ev.entityUuid.ifBlank { ev.eventUuid }
                val docId = rawId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128).ifBlank { "rec" }
                val sanitizedSummary = sanitizePayloadForCloud(ev.payloadJson)
                val checksum = BackupHelper.sha256Hex(sanitizedSummary.toByteArray(Charsets.UTF_8))
                val docRef = baseCol.document(docId)
                val snap = docRef.get().await()
                if (snap.exists()) {
                    val cloud = ShopRecordCloud(
                        userId = uid,
                        entityType = ev.entityType,
                        entityUuid = ev.entityUuid,
                        operation = ev.operation,
                        payloadSummary = sanitizedSummary,
                        checksum = checksum,
                        sourceDevice = deviceLabel()
                    )
                    docRef.update(cloud.toUpdateMap()).await()
                } else {
                    val cloud = ShopRecordCloud(
                        userId = uid,
                        entityType = ev.entityType,
                        entityUuid = ev.entityUuid,
                        operation = ev.operation,
                        payloadSummary = sanitizedSummary,
                        checksum = checksum,
                        sourceDevice = deviceLabel()
                    )
                    docRef.set(cloud.toCreateMap()).await()
                }
                accepted.add(ev.eventUuid)
            }
            Result.success(accepted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/shop_records", auth)
        }
    }

    suspend fun updateSyncMeta(
        pendingCount: Long,
        failedCount: Long,
        lastSyncStatus: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid/sync_meta/primary"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("sync_meta").document("primary")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceLabel(),
                        "pendingCount" to pendingCount,
                        "failedCount" to failedCount,
                        "lastSyncStatus" to lastSyncStatus.take(180),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    SyncMetaCloud(
                        userId = uid,
                        deviceName = deviceLabel(),
                        pendingCount = pendingCount,
                        failedCount = failedCount,
                        lastSyncStatus = lastSyncStatus.take(180)
                    ).toCreateMap()
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
        }
    }

    suspend fun publishBackupManifest(record: DriveBackupRecordEntity): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (record.driveFileId.isBlank()) return Result.success(Unit)
        val docId = record.driveFileId
        val path = "users/$uid/backup_manifests/$docId"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("backup_manifests").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "status" to record.status,
                        "protectedBackup" to record.isProtected,
                        "sha256Checksum" to record.sha256Checksum,
                        "keyFingerprint" to record.keyFingerprint,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val manifest = BackupManifestCloud(
                    userId = uid,
                    driveFileId = record.driveFileId,
                    fileName = record.fileName,
                    tier = record.tier,
                    format = record.format,
                    periodKey = record.periodKey,
                    fileSizeBytes = record.fileSizeBytes,
                    sha256Checksum = record.sha256Checksum.ifBlank { "unverified" },
                    keyFingerprint = record.keyFingerprint.ifBlank { "default" },
                    status = record.status,
                    protectedBackup = record.isProtected,
                    recordCount = record.recordCount.toLong()
                )
                docRef.set(manifest.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
        }
    }

    suspend fun saveWrappedKeyVault(wrapped: WrappedKeyData): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in to Firebase first to sync Recovery Key Vault"))
        val path = "users/$uid/key_vault/primary"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("key_vault").document("primary")
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "keyFingerprint" to wrapped.keyFingerprint,
                        "wrappedKeyCiphertext" to wrapped.wrappedKeyCiphertextB64,
                        "iv" to wrapped.ivB64,
                        "salt" to wrapped.saltB64,
                        "iterations" to wrapped.iterations.toLong(),
                        "deviceLabel" to deviceLabel(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    KeyVaultCloud(
                        userId = uid,
                        keyFingerprint = wrapped.keyFingerprint,
                        wrappedKeyCiphertext = wrapped.wrappedKeyCiphertextB64,
                        iv = wrapped.ivB64,
                        salt = wrapped.saltB64,
                        iterations = wrapped.iterations.toLong(),
                        deviceLabel = deviceLabel()
                    ).toCreateMap(),
                    SetOptions.merge()
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path, auth)
        }
    }

    suspend fun fetchWrappedKeyVault(): Result<WrappedKeyData?> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in to Firebase first"))
        val path = "users/$uid/key_vault/primary"
        return try {
            val snap = firestore.collection("users").document(uid)
                .collection("key_vault").document("primary")
                .get(Source.SERVER)
                .await()
            if (!snap.exists()) return Result.success(null)
            val model = snap.toObject(KeyVaultCloud::class.java) ?: return Result.success(null)
            Result.success(
                WrappedKeyData(
                    keyFingerprint = model.keyFingerprint,
                    wrappedKeyCiphertextB64 = model.wrappedKeyCiphertext,
                    ivB64 = model.iv,
                    saltB64 = model.salt,
                    iterations = model.iterations.toInt()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path, auth)
        }
    }

    fun observeBackupManifests(): Flow<List<BackupManifestCloud>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val query = firestore.collection("users").document(uid)
            .collection("backup_manifests")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)

        val registration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                trySend(emptyList())
                return@addSnapshotListener
            }
            val list = snapshot?.documents?.mapNotNull { doc ->
                doc.toObject(BackupManifestCloud::class.java)
            } ?: emptyList()
            trySend(list)
        }
        awaitClose { registration.remove() }
    }

    /**
     * One-time backfill when Firebase is connected after local data already existed
     * (e.g., if items were previously marked SYNCED to Google Sheets or seeded locally).
     */
    suspend fun backfillLocalRecordsIfNeeded(db: MrShopDatabase): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.success(0)
        return try {
            val baseCol = firestore.collection("users").document(uid).collection("shop_records")
            val candidates = mutableListOf<Triple<String, String, String>>()
            db.productDao().getAll().forEach { p ->
                candidates.add(Triple("PRODUCTS", p.uuid, SyncPayloadMapper.productToJson(p)))
            }
            db.customerDao().getAll().forEach { c ->
                candidates.add(Triple("CUSTOMERS", c.uuid, SyncPayloadMapper.customerToJson(c)))
            }
            db.supplierDao().getAll().forEach { s ->
                candidates.add(Triple("SUPPLIERS", s.uuid, SyncPayloadMapper.supplierToJson(s)))
            }
            db.expenseDao().getAll().forEach { e ->
                candidates.add(Triple("EXPENSES", e.uuid, SyncPayloadMapper.expenseToJson(e)))
            }
            db.saleDao().getAllSales().forEach { s ->
                candidates.add(Triple("SALES", s.uuid, SyncPayloadMapper.saleToJson(s)))
            }
            db.saleDao().getAllSaleItems().forEach { item ->
                candidates.add(Triple("SALE_ITEMS", item.uuid, SyncPayloadMapper.saleItemToJson(item)))
            }
            db.paymentDao().getAll().forEach { pay ->
                candidates.add(Triple("PAYMENTS", pay.uuid, SyncPayloadMapper.paymentToJson(pay)))
            }
            db.stockMovementDao().getAll().takeLast(100).forEach { mv ->
                candidates.add(Triple("STOCK_HISTORY", mv.uuid, SyncPayloadMapper.stockMovementToJson(mv)))
            }
            db.cashBookDao().getAll().takeLast(100).forEach { cb ->
                candidates.add(Triple("CASH_BOOK", cb.uuid, SyncPayloadMapper.cashBookToJson(cb)))
            }

            var uploaded = 0
            for ((entityType, entityUuid, rawJson) in candidates) {
                val docId = entityUuid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128).ifBlank { continue }
                val docRef = baseCol.document(docId)
                val existing = docRef.get().await()
                if (!existing.exists()) {
                    val sanitized = sanitizePayloadForCloud(rawJson)
                    val checksum = BackupHelper.sha256Hex(sanitized.toByteArray(Charsets.UTF_8))
                    val cloud = ShopRecordCloud(
                        userId = uid,
                        entityType = entityType,
                        entityUuid = entityUuid,
                        operation = "UPSERT",
                        payloadSummary = sanitized,
                        checksum = checksum,
                        sourceDevice = deviceLabel()
                    )
                    docRef.set(cloud.toCreateMap()).await()
                    uploaded++
                }
            }
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/shop_records", auth)
        }
    }

    /**
     * Pulls shop_records from Firestore (written by Web or another Android device) and merges
     * them into local Room database without re-enqueueing to sync_queue (no sync loops).
     */
    suspend fun pullAndMergeShopRecords(db: MrShopDatabase): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.success(0)
        val path = "users/$uid/shop_records"
        return try {
            val snap = firestore.collection("users").document(uid)
                .collection("shop_records")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(500)
                .get(Source.SERVER)
                .await()

            val records = snap.documents.mapNotNull { d ->
                d.toObject(ShopRecordCloud::class.java)
            }.sortedBy { entityMergeOrder(it.entityType) }

            var mergedCount = 0
            db.withTransaction {
                for (rec in records) {
                    val entityUuid = rec.entityUuid.ifBlank { rec.id }
                    if (entityUuid.isBlank()) continue
                    if (db.syncQueueDao().countUnsyncedForEntity(entityUuid) > 0) {
                        continue
                    }
                    val obj = runCatching { JSONObject(rec.payloadSummary) }.getOrNull() ?: continue
                    val op = rec.operation.ifBlank { "UPSERT" }

                    when (rec.entityType) {
                        "PRODUCTS" -> {
                            val existing = db.productDao().findByUuid(entityUuid)
                            if (op == "DELETE") {
                                if (existing != null) {
                                    val refs = db.productDao().countSalesForProduct(existing.id) +
                                        db.productDao().countMovementsForProduct(existing.id)
                                    if (refs == 0) {
                                        db.productDao().deleteByUuid(entityUuid)
                                    } else {
                                        db.productDao().upsert(existing.copy(status = "INACTIVE", updatedAt = System.currentTimeMillis(), syncStatus = "SYNCED"))
                                    }
                                    mergedCount++
                                }
                            } else {
                                val cloudUpdatedAt = obj.optLong("updatedAt", rec.updatedAt?.time ?: System.currentTimeMillis())
                                if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                                    val entity = ProductEntity(
                                        id = existing?.id ?: 0L,
                                        uuid = entityUuid,
                                        name = obj.optString("name", existing?.name ?: "Product"),
                                        sku = obj.optString("sku", existing?.sku ?: ""),
                                        barcode = obj.optString("barcode", existing?.barcode ?: ""),
                                        category = obj.optString("category", existing?.category ?: ""),
                                        brand = obj.optString("brand", existing?.brand ?: ""),
                                        modelNumber = obj.optString("modelNumber", existing?.modelNumber ?: ""),
                                        purchasePrice = obj.optDouble("purchasePrice", existing?.purchasePrice ?: 0.0),
                                        sellingPrice = obj.optDouble("sellingPrice", existing?.sellingPrice ?: 0.0),
                                        wholesalePrice = obj.optDouble("wholesalePrice", existing?.wholesalePrice ?: 0.0),
                                        currentStock = obj.optInt("currentStock", existing?.currentStock ?: 0),
                                        minStockAlert = obj.optInt("minStockAlert", existing?.minStockAlert ?: 5),
                                        imageUri = existing?.imageUri ?: "",
                                        description = existing?.description ?: "",
                                        supplierId = existing?.supplierId,
                                        supplierName = obj.optString("supplierName", existing?.supplierName ?: ""),
                                        warrantyPeriod = obj.optString("warrantyPeriod", existing?.warrantyPeriod ?: ""),
                                        serialOrImei = obj.optString("serialOrImei", existing?.serialOrImei ?: ""),
                                        status = obj.optString("status", existing?.status ?: "ACTIVE").ifBlank { "ACTIVE" },
                                        createdAt = existing?.createdAt ?: obj.optLong("createdAt", cloudUpdatedAt),
                                        updatedAt = cloudUpdatedAt,
                                        syncStatus = "SYNCED"
                                    )
                                    db.productDao().upsert(entity)
                                    mergedCount++
                                }
                            }
                        }

                        "CUSTOMERS" -> {
                            val existing = db.customerDao().findByUuid(entityUuid)
                            if (op == "DELETE") {
                                if (existing != null && !existing.isDefault) {
                                    db.customerDao().softDelete(existing.id, System.currentTimeMillis())
                                    mergedCount++
                                }
                            } else {
                                val cloudUpdatedAt = obj.optLong("updatedAt", rec.updatedAt?.time ?: System.currentTimeMillis())
                                if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                                    val entity = CustomerEntity(
                                        id = existing?.id ?: 0L,
                                        uuid = entityUuid,
                                        name = obj.optString("name", existing?.name ?: "Customer"),
                                        phone = obj.optString("phone", existing?.phone ?: ""),
                                        address = obj.optString("address", existing?.address ?: ""),
                                        totalPurchase = obj.optDouble("totalPurchase", existing?.totalPurchase ?: 0.0),
                                        totalPaid = obj.optDouble("totalPaid", existing?.totalPaid ?: 0.0),
                                        totalDue = obj.optDouble("totalDue", existing?.totalDue ?: 0.0),
                                        isDefault = existing?.isDefault ?: obj.optBoolean("isDefault", false),
                                        isActive = obj.optBoolean("isActive", true),
                                        createdAt = existing?.createdAt ?: obj.optLong("createdAt", cloudUpdatedAt),
                                        updatedAt = cloudUpdatedAt,
                                        syncStatus = "SYNCED"
                                    )
                                    db.customerDao().upsert(entity)
                                    mergedCount++
                                }
                            }
                        }

                        "SUPPLIERS" -> {
                            val existing = db.supplierDao().findByUuid(entityUuid)
                            if (op == "DELETE") {
                                if (existing != null) {
                                    db.supplierDao().deleteByUuid(entityUuid)
                                    mergedCount++
                                }
                            } else {
                                val cloudUpdatedAt = obj.optLong("updatedAt", rec.updatedAt?.time ?: System.currentTimeMillis())
                                if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                                    val entity = SupplierEntity(
                                        id = existing?.id ?: 0L,
                                        uuid = entityUuid,
                                        name = obj.optString("name", existing?.name ?: "Supplier"),
                                        phone = obj.optString("phone", existing?.phone ?: ""),
                                        address = obj.optString("address", existing?.address ?: ""),
                                        companyName = obj.optString("companyName", existing?.companyName ?: ""),
                                        totalPurchased = obj.optDouble("totalPurchased", existing?.totalPurchased ?: 0.0),
                                        totalPaid = obj.optDouble("totalPaid", existing?.totalPaid ?: 0.0),
                                        totalDue = obj.optDouble("totalDue", existing?.totalDue ?: 0.0),
                                        createdAt = existing?.createdAt ?: obj.optLong("createdAt", cloudUpdatedAt),
                                        updatedAt = cloudUpdatedAt,
                                        syncStatus = "SYNCED"
                                    )
                                    db.supplierDao().upsert(entity)
                                    mergedCount++
                                }
                            }
                        }

                        "EXPENSES" -> {
                            val existing = db.expenseDao().findByUuid(entityUuid)
                            if (op == "DELETE") {
                                if (existing != null) {
                                    db.expenseDao().deleteByUuid(entityUuid)
                                    mergedCount++
                                }
                            } else {
                                val cloudUpdatedAt = obj.optLong("updatedAt", rec.updatedAt?.time ?: System.currentTimeMillis())
                                if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                                    val entity = ExpenseEntity(
                                        id = existing?.id ?: 0L,
                                        uuid = entityUuid,
                                        title = obj.optString("title", existing?.title ?: "Expense"),
                                        category = obj.optString("category", existing?.category ?: "Other"),
                                        amount = obj.optDouble("amount", existing?.amount ?: 0.0),
                                        expenseDate = obj.optLong("expenseDate", cloudUpdatedAt),
                                        paymentMethod = obj.optString("paymentMethod", "CASH"),
                                        customPaymentMethod = obj.optString("customPaymentMethod", ""),
                                        description = obj.optString("description", ""),
                                        receiptImageUri = existing?.receiptImageUri ?: "",
                                        userId = obj.optString("userId", uid),
                                        createdAt = existing?.createdAt ?: cloudUpdatedAt,
                                        updatedAt = cloudUpdatedAt,
                                        syncStatus = "SYNCED"
                                    )
                                    db.expenseDao().upsert(entity)
                                    mergedCount++
                                }
                            }
                        }

                        "SALES" -> {
                            if (op != "DELETE") {
                                val invoiceNo = obj.optString("invoiceNumber", "INV-${entityUuid.take(6)}")
                                val existing = db.saleDao().findSaleByUuid(entityUuid)
                                    ?: db.saleDao().findByInvoiceNumber(invoiceNo)
                                val cloudUpdatedAt = obj.optLong("updatedAt", rec.updatedAt?.time ?: System.currentTimeMillis())
                                if (existing == null) {
                                    val customerUuid = obj.optString("customerUuid", "")
                                    val customerId = if (customerUuid.isNotBlank()) db.customerDao().findByUuid(customerUuid)?.id else null
                                    val sale = SaleEntity(
                                        uuid = entityUuid,
                                        invoiceNumber = invoiceNo,
                                        customerId = customerId,
                                        customerUuid = customerUuid,
                                        customerName = obj.optString("customerName", "Walk-in"),
                                        customerPhone = obj.optString("customerPhone", ""),
                                        subtotal = obj.optDouble("subtotal", 0.0),
                                        discountAmount = obj.optDouble("discountAmount", 0.0),
                                        grandTotal = obj.optDouble("grandTotal", 0.0),
                                        paidAmount = obj.optDouble("paidAmount", 0.0),
                                        dueAmount = obj.optDouble("dueAmount", 0.0),
                                        totalPurchaseCost = obj.optDouble("totalPurchaseCost", 0.0),
                                        grossProfit = obj.optDouble("grossProfit", 0.0),
                                        paymentMethod = obj.optString("paymentMethod", "CASH"),
                                        customPaymentMethod = obj.optString("customPaymentMethod", ""),
                                        notes = obj.optString("notes", ""),
                                        userId = obj.optString("userId", uid),
                                        userName = obj.optString("userName", "Cloud"),
                                        saleDate = obj.optLong("saleDate", cloudUpdatedAt),
                                        createdAt = obj.optLong("createdAt", cloudUpdatedAt),
                                        updatedAt = cloudUpdatedAt,
                                        syncStatus = "SYNCED"
                                    )
                                    db.saleDao().upsertSale(sale)
                                    mergedCount++
                                }
                            }
                        }

                        "SALE_ITEMS" -> {
                            if (op != "DELETE" && db.saleDao().findSaleItemByUuid(entityUuid) == null) {
                                val saleUuid = obj.optString("saleUuid", "")
                                val parentSale = if (saleUuid.isNotBlank()) db.saleDao().findSaleByUuid(saleUuid) else null
                                val productUuid = obj.optString("productUuid", "")
                                val parentProduct = if (productUuid.isNotBlank()) db.productDao().findByUuid(productUuid) else null
                                if (parentSale != null) {
                                    val item = SaleItemEntity(
                                        uuid = entityUuid,
                                        saleId = parentSale.id,
                                        saleUuid = saleUuid,
                                        productId = parentProduct?.id ?: 0L,
                                        productUuid = productUuid,
                                        productName = obj.optString("productName", "Product"),
                                        sku = obj.optString("sku", ""),
                                        quantity = obj.optInt("quantity", 1),
                                        unitPrice = obj.optDouble("unitPrice", 0.0),
                                        purchasePrice = obj.optDouble("purchasePrice", 0.0),
                                        discount = obj.optDouble("discount", 0.0),
                                        lineTotal = obj.optDouble("lineTotal", 0.0),
                                        lineProfit = obj.optDouble("lineProfit", 0.0),
                                        warrantyPeriod = obj.optString("warrantyPeriod", ""),
                                        serialOrImei = obj.optString("serialOrImei", "")
                                    )
                                    db.saleDao().upsertSaleItems(listOf(item))
                                    mergedCount++
                                }
                            }
                        }

                        "PAYMENTS" -> {
                            if (op != "DELETE" && db.paymentDao().findByUuid(entityUuid) == null) {
                                val pay = PaymentEntity(
                                    uuid = entityUuid,
                                    referenceType = obj.optString("referenceType", "SALE"),
                                    referenceUuid = obj.optString("referenceUuid", ""),
                                    partyType = obj.optString("partyType", "CUSTOMER"),
                                    partyId = null,
                                    partyName = obj.optString("partyName", ""),
                                    amount = obj.optDouble("amount", 0.0),
                                    paymentMethod = obj.optString("paymentMethod", "CASH"),
                                    customPaymentMethod = obj.optString("customPaymentMethod", ""),
                                    direction = obj.optString("direction", "IN"),
                                    notes = obj.optString("notes", ""),
                                    userId = obj.optString("userId", uid),
                                    paymentDate = obj.optLong("paymentDate", System.currentTimeMillis()),
                                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                                    syncStatus = "SYNCED"
                                )
                                db.paymentDao().upsert(pay)
                                mergedCount++
                            }
                        }

                        "STOCK_HISTORY" -> {
                            if (op != "DELETE" && db.stockMovementDao().findByUuid(entityUuid) == null) {
                                val productUuid = obj.optString("productUuid", "")
                                val parentProduct = if (productUuid.isNotBlank()) db.productDao().findByUuid(productUuid) else null
                                if (parentProduct != null) {
                                    val mv = StockMovementEntity(
                                        uuid = entityUuid,
                                        productId = parentProduct.id,
                                        productUuid = productUuid,
                                        productName = obj.optString("productName", parentProduct.name),
                                        movementType = obj.optString("movementType", "ADJUSTMENT"),
                                        quantityDelta = obj.optInt("quantityDelta", 0),
                                        stockBefore = obj.optInt("stockBefore", 0),
                                        stockAfter = obj.optInt("stockAfter", 0),
                                        unitCost = obj.optDouble("unitCost", 0.0),
                                        referenceUuid = obj.optString("referenceUuid", ""),
                                        notes = obj.optString("notes", ""),
                                        userId = obj.optString("userId", uid),
                                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                                        syncStatus = "SYNCED"
                                    )
                                    db.stockMovementDao().insert(mv)
                                    mergedCount++
                                }
                            }
                        }

                        "CASH_BOOK" -> {
                            if (op != "DELETE" && db.cashBookDao().findByUuid(entityUuid) == null) {
                                val entry = CashBookEntryEntity(
                                    uuid = entityUuid,
                                    entryType = obj.optString("entryType", "CASH_IN"),
                                    sourceType = obj.optString("sourceType", "MANUAL"),
                                    referenceUuid = obj.optString("referenceUuid", ""),
                                    description = obj.optString("description", ""),
                                    amount = obj.optDouble("amount", 0.0),
                                    balanceAfter = obj.optDouble("balanceAfter", 0.0),
                                    entryDate = obj.optLong("entryDate", System.currentTimeMillis()),
                                    userId = obj.optString("userId", uid),
                                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                                    syncStatus = "SYNCED"
                                )
                                db.cashBookDao().insert(entry)
                                mergedCount++
                            }
                        }
                    }
                }
            }
            Result.success(mergedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path, auth)
        }
    }

    private fun entityMergeOrder(entityType: String): Int = when (entityType) {
        "PRODUCTS", "CUSTOMERS", "SUPPLIERS" -> 0
        "SALES", "EXPENSES" -> 1
        "SALE_ITEMS", "PAYMENTS", "STOCK_HISTORY", "CASH_BOOK" -> 2
        else -> 3
    }

    private fun sanitizePayloadForCloud(payloadJson: String): String {
        return try {
            val obj = JSONObject(payloadJson)
            obj.remove("passwordHash")
            obj.remove("pinHash")
            obj.remove("password")
            obj.toString().take(8000)
        } catch (_: Exception) {
            payloadJson.replace("passwordHash", "redacted").take(8000)
        }
    }

    private fun deviceLabel(): String =
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(60).ifBlank { "Android" }
}
