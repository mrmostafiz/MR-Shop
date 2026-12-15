package com.example.sync.firebase

import android.app.Activity
import android.content.Context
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
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.sync.queue.SyncPayloadMapper
import com.example.utils.BackupHelper
import com.example.utils.SecurePreferences
import com.example.utils.WrappedKeyData
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.Collections
import java.util.Date

data class FirebaseUserSummary(
    val uid: String,
    val email: String,
    val displayName: String
)

object SyncCoordinatorLock {
    val mutex = Mutex()
}

class FirebaseSyncRepository(
    context: Context
) {
    private val appContext = context.applicationContext
    private val prefs by lazy { SecurePreferences(appContext) }

    // Cache of docIds confirmed to exist in Firestore during this process lifetime,
    // allowing instant WriteBatch updates without per-doc get() roundtrips.
    private val knownRemoteDocIds: MutableSet<String> = Collections.synchronizedSet(HashSet())

    @Volatile
    private var cachedDeviceSourceId: String? = null

    val auth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }

    // CRITICAL: Always pass explicit provisioned databaseId from firebase_applet_config.xml
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }

    fun currentUserSummary(): FirebaseUserSummary? {
        val user = runCatching { auth.currentUser }.getOrNull() ?: return null
        return FirebaseUserSummary(
            uid = user.uid,
            email = user.email.orEmpty(),
            displayName = user.displayName.orEmpty()
        )
    }

    fun observeAuthUser(): Flow<FirebaseUserSummary?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val u = firebaseAuth.currentUser
            trySend(
                u?.let {
                    FirebaseUserSummary(
                        uid = it.uid,
                        email = it.email.orEmpty(),
                        displayName = it.displayName.orEmpty()
                    )
                }
            )
        }
        auth.addAuthStateListener(listener)
        trySend(currentUserSummary())
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun deviceSourceId(): String {
        cachedDeviceSourceId?.let { return it }
        val resolved = prefs.getOrCreateDeviceId()
        cachedDeviceSourceId = resolved
        return resolved
    }

    suspend fun effectiveShopOwnerUid(): String {
        val uid = auth.currentUser?.uid.orEmpty()
        if (uid.isBlank()) return ""
        val snap = prefs.getSnapshot()
        return snap.shopOwnerUid.ifBlank { uid }
    }

    private suspend fun isCloudSyncAllowedForSession(): Boolean {
        val status = prefs.getSnapshot().cloudDeviceStatus
        return status !in listOf("BLOCKED", "REVOKED", "PENDING")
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
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                    .build()
                val req = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                credentialManager.getCredential(activity, req)
            } catch (_: GetCredentialCancellationException) {
                return Result.failure(IllegalStateException("Google Sign-In cancelled"))
            } catch (_: NoCredentialException) {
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

            knownRemoteDocIds.clear()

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

    fun clearKnownRemoteDocsCache() {
        knownRemoteDocIds.clear()
    }

    suspend fun signOut() {
        knownRemoteDocIds.clear()
        runCatching {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        }
        runCatching {
            auth.signOut()
        }
    }

    suspend fun testConnection(): Result<String> {
        val actor = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in to Firebase"))
        if (!isCloudSyncAllowedForSession()) {
            return Result.failure(IllegalStateException("Device access is pending or blocked by Admin"))
        }
        val uid = effectiveShopOwnerUid()
        val deviceId = deviceSourceId()
        val path = "users/$uid/sync_meta/$deviceId"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("sync_meta").document(deviceId)
            val existing = docRef.get(Source.SERVER).await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceId,
                        "lastSyncStatus" to "CONNECTED",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    SyncMetaCloud(
                        userId = uid,
                        deviceName = deviceId,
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
            handleFirestoreFailure(e, OperationType.WRITE, path, auth)
        }
    }

    /**
     * Pushes ONLY changed entities via coalesced Firestore WriteBatch.
     * Multiple queued edits to the same (entityType, entityUuid) are folded into one latest write
     * while returning all coalesced eventUuids as accepted.
     */
    suspend fun syncQueueBatch(events: List<SyncQueueEntity>): Result<List<String>> {
        val actor = auth.currentUser
            ?: return Result.failure(IllegalStateException("Firebase user not signed in"))
        if (events.isEmpty()) return Result.success(emptyList())
        if (!isCloudSyncAllowedForSession()) {
            return Result.failure(IllegalStateException("Cloud sync paused: device pending or blocked by Admin"))
        }
        val snapPrefs = prefs.getSnapshot()
        val uid = snapPrefs.shopOwnerUid.ifBlank { actor.uid }
        val isStaff = uid != actor.uid
        val isSalesOnly = isStaff && snapPrefs.cloudMemberRole != "MANAGER"

        val sourceDevice = deviceSourceId()
        val baseCol = firestore.collection("users").document(uid).collection("shop_records")

        // Coalesce by (entityType, entityUuid) keeping latest event, preserving all eventUuids
        data class CoalescedOp(
            val docId: String,
            val latestEvent: SyncQueueEntity,
            val eventUuids: MutableList<String> = mutableListOf()
        )

        val grouped = LinkedHashMap<String, CoalescedOp>()
        val skippedRestrictedIds = mutableListOf<String>()
        for (ev in events) {
            if (isStaff && ev.entityType == "USERS") {
                skippedRestrictedIds.add(ev.eventUuid)
                continue
            }
            if (isSalesOnly && ev.entityType == "SETTINGS") {
                skippedRestrictedIds.add(ev.eventUuid)
                continue
            }
            val key = "${ev.entityType}::${ev.entityUuid.ifBlank { ev.eventUuid }}"
            val rawId = ev.entityUuid.ifBlank { ev.eventUuid }
            val docId = sanitizeDocId(rawId)
            val current = grouped[key]
            if (current == null) {
                grouped[key] = CoalescedOp(docId, ev, mutableListOf(ev.eventUuid))
            } else {
                current.eventUuids.add(ev.eventUuid)
                if (ev.createdAt >= current.latestEvent.createdAt) {
                    grouped[key] = CoalescedOp(docId, ev, current.eventUuids)
                }
            }
        }

        val ops = grouped.values.toList()
        val acceptedAll = mutableListOf<String>().apply { addAll(skippedRestrictedIds) }
        if (ops.isEmpty()) return Result.success(acceptedAll)

        return try {
            for (chunk in ops.chunked(200)) {
                // Only check docs we haven't already seen in this session
                val unknownDocIds = chunk.map { it.docId }.filter { it !in knownRemoteDocIds }.distinct()
                if (unknownDocIds.isNotEmpty()) {
                    for (idBatch in unknownDocIds.chunked(15)) {
                        val batchExists = coroutineScope {
                            idBatch.map { id ->
                                async {
                                    val exists = baseCol.document(id).get(Source.SERVER).await().exists()
                                    id to exists
                                }
                            }.awaitAll()
                        }
                        batchExists.forEach { (id, exists) ->
                            if (exists) knownRemoteDocIds.add(id)
                        }
                    }
                }

                try {
                    val batch = firestore.batch()
                    for (op in chunk) {
                        val ev = op.latestEvent
                        val docRef = baseCol.document(op.docId)
                        val sanitizedSummary = sanitizePayloadForCloud(ev.payloadJson)
                        val checksum = BackupHelper.sha256Hex(sanitizedSummary.toByteArray(Charsets.UTF_8))
                        val cloud = ShopRecordCloud(
                            userId = uid,
                            entityType = ev.entityType,
                            entityUuid = ev.entityUuid,
                            operation = ev.operation,
                            payloadSummary = sanitizedSummary,
                            checksum = checksum,
                            sourceDevice = sourceDevice,
                            actorUid = actor.uid,
                            actorEmail = actor.email.orEmpty()
                        )
                        val exists = op.docId in knownRemoteDocIds
                        if (exists) {
                            batch.update(docRef, cloud.toUpdateMap())
                        } else {
                            batch.set(docRef, cloud.toCreateMap())
                        }
                    }
                    batch.commit().await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Fallback if any cached docId was deleted remotely: verify and write individually
                    for (op in chunk) {
                        val ev = op.latestEvent
                        val docRef = baseCol.document(op.docId)
                        val sanitizedSummary = sanitizePayloadForCloud(ev.payloadJson)
                        val checksum = BackupHelper.sha256Hex(sanitizedSummary.toByteArray(Charsets.UTF_8))
                        val cloud = ShopRecordCloud(
                            userId = uid,
                            entityType = ev.entityType,
                            entityUuid = ev.entityUuid,
                            operation = ev.operation,
                            payloadSummary = sanitizedSummary,
                            checksum = checksum,
                            sourceDevice = sourceDevice,
                            actorUid = actor.uid,
                            actorEmail = actor.email.orEmpty()
                        )
                        val snap = docRef.get(Source.SERVER).await()
                        if (snap.exists()) {
                            knownRemoteDocIds.add(op.docId)
                            docRef.update(cloud.toUpdateMap()).await()
                        } else {
                            knownRemoteDocIds.remove(op.docId)
                            docRef.set(cloud.toCreateMap()).await()
                            knownRemoteDocIds.add(op.docId)
                        }
                    }
                }

                for (op in chunk) {
                    knownRemoteDocIds.add(op.docId)
                    acceptedAll.addAll(op.eventUuids)
                }
            }
            Result.success(acceptedAll)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreFailure(e, OperationType.WRITE, "users/$uid/shop_records", auth)
        }
    }

    suspend fun updateSyncMeta(
        pendingCount: Long,
        failedCount: Long,
        lastSyncStatus: String
    ): Result<Unit> {
        auth.currentUser ?: return Result.success(Unit)
        if (!isCloudSyncAllowedForSession()) return Result.success(Unit)
        val uid = effectiveShopOwnerUid()
        if (uid.isBlank()) return Result.success(Unit)
        val deviceId = deviceSourceId()
        val path = "users/$uid/sync_meta/$deviceId"
        return try {
            val docRef = firestore.collection("users").document(uid)
                .collection("sync_meta").document(deviceId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceId,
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
                        deviceName = deviceId,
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
            handleFirestoreFailure(e, OperationType.WRITE, path, auth)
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
            handleFirestoreFailure(e, OperationType.WRITE, path, auth)
        }
    }

    suspend fun saveWrappedKeyVault(wrapped: WrappedKeyData): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in to Firebase first to sync Recovery Key Vault"))
        val path = "users/$uid/key_vault/primary"
        val deviceId = deviceSourceId()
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
                        "deviceLabel" to deviceId,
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
                        deviceLabel = deviceId
                    ).toCreateMap(),
                    SetOptions.merge()
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreFailure(e, OperationType.WRITE, path, auth)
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
            handleFirestoreFailure(e, OperationType.GET, path, auth)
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
     * One-time fast backfill using a single collection listing + WriteBatch chunks
     * so existing local data reaches Firestore without N sequential roundtrips.
     */
    suspend fun backfillLocalRecordsIfNeeded(
        db: MrShopDatabase,
        prefsOverride: SecurePreferences? = null
    ): Result<Int> {
        val actor = auth.currentUser ?: return Result.success(0)
        val activePrefs = prefsOverride ?: prefs
        val snapPrefs = activePrefs.getSnapshot()
        if (snapPrefs.cloudDeviceStatus in listOf("BLOCKED", "REVOKED", "PENDING")) {
            return Result.success(0)
        }
        val uid = snapPrefs.shopOwnerUid.ifBlank { actor.uid }
        // Only the Shop Owner backfills initial offline records into their shop
        if (uid != actor.uid) {
            return Result.success(0)
        }
        val sourceDevice = deviceSourceId()
        return try {
            val baseCol = firestore.collection("users").document(uid).collection("shop_records")
            val remoteSnap = baseCol.get(Source.SERVER).await()
            val remoteIds = remoteSnap.documents.mapTo(HashSet()) { it.id }
            knownRemoteDocIds.addAll(remoteIds)

            val candidates = mutableListOf<Triple<String, String, String>>()
            val snapSettings = activePrefs.getSnapshot()
            if (snapSettings.shopProfileUpdatedAt > 0L ||
                snapSettings.shopLogoUri.startsWith("data:image/") ||
                snapSettings.facebookPageUrl.isNotBlank()
            ) {
                candidates.add(
                    Triple(
                        "SETTINGS",
                        "shop_profile_settings",
                        SyncPayloadMapper.shopSettingsToJson(snapSettings)
                    )
                )
            }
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
            db.stockMovementDao().getAll().takeLast(150).forEach { mv ->
                candidates.add(Triple("STOCK_HISTORY", mv.uuid, SyncPayloadMapper.stockMovementToJson(mv)))
            }
            db.cashBookDao().getAll().takeLast(150).forEach { cb ->
                candidates.add(Triple("CASH_BOOK", cb.uuid, SyncPayloadMapper.cashBookToJson(cb)))
            }
            db.tallyPersonDao().getAll().forEach { tp ->
                candidates.add(Triple("TALLY_PERSONS", tp.uuid, SyncPayloadMapper.tallyPersonToJson(tp)))
            }
            db.tallyEntryDao().getAll().forEach { te ->
                candidates.add(Triple("TALLY_ENTRIES", te.uuid, SyncPayloadMapper.tallyEntryToJson(te)))
            }

            val missing = candidates.filter { (_, entityUuid, _) ->
                val docId = sanitizeDocId(entityUuid)
                docId.isNotBlank() && docId !in remoteIds
            }

            var uploaded = 0
            for (chunk in missing.chunked(400)) {
                val batch = firestore.batch()
                for ((entityType, entityUuid, rawJson) in chunk) {
                    val docId = sanitizeDocId(entityUuid)
                    val docRef = baseCol.document(docId)
                    val sanitized = sanitizePayloadForCloud(rawJson)
                    val checksum = BackupHelper.sha256Hex(sanitized.toByteArray(Charsets.UTF_8))
                    val cloud = ShopRecordCloud(
                        userId = uid,
                        entityType = entityType,
                        entityUuid = entityUuid,
                        operation = "UPSERT",
                        payloadSummary = sanitized,
                        checksum = checksum,
                        sourceDevice = sourceDevice,
                        actorUid = actor.uid,
                        actorEmail = actor.email.orEmpty()
                    )
                    batch.set(docRef, cloud.toCreateMap())
                    knownRemoteDocIds.add(docId)
                    uploaded++
                }
                batch.commit().await()
            }
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreFailure(e, OperationType.WRITE, "users/$uid/shop_records", auth)
        }
    }

    /**
     * Real-time Firestore delta listener using documentChanges() so ONLY newly added or
     * modified remote records are streamed immediately (< 1s latency) while ignoring self-echoes.
     */
    fun observeRemoteShopDeltas(
        selfDeviceId: String,
        targetOwnerUid: String = ""
    ): Flow<List<ShopRecordCloud>> = callbackFlow {
        val actorUid = auth.currentUser?.uid
        val uid = targetOwnerUid.ifBlank { effectiveShopOwnerUid() }
        if (actorUid.isNullOrBlank() || uid.isBlank() || !isCloudSyncAllowedForSession()) {
            close()
            return@callbackFlow
        }

        val colRef = firestore.collection("users").document(uid).collection("shop_records")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .limit(500)
        val registration = colRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener

            val deltaRecords = mutableListOf<ShopRecordCloud>()
            for (change in snapshot.documentChanges) {
                val doc = change.document
                knownRemoteDocIds.add(doc.id)
                if (change.type == DocumentChange.Type.REMOVED) continue
                if (doc.metadata.hasPendingWrites()) continue

                val rec = doc.toObject(ShopRecordCloud::class.java)
                if (rec.sourceDevice == selfDeviceId) continue
                deltaRecords.add(rec)
            }

            if (deltaRecords.isNotEmpty()) {
                trySend(deltaRecords)
            }
        }
        awaitClose { registration.remove() }
    }

    /**
     * Incremental catch-up pull used on resume, connect, and background WorkManager runs.
     * Queries only documents updated after (sinceMs - 60_000) once an initial sync timestamp exists,
     * otherwise fetches up to 500 records.
     */
    suspend fun pullAndMergeShopRecords(
        db: MrShopDatabase,
        sinceMs: Long = 0L,
        prefsOverride: SecurePreferences? = null
    ): Result<Int> {
        auth.currentUser ?: return Result.success(0)
        val activePrefs = prefsOverride ?: prefs
        val snapPrefs = activePrefs.getSnapshot()
        if (snapPrefs.cloudDeviceStatus in listOf("BLOCKED", "REVOKED", "PENDING")) {
            return Result.success(0)
        }
        val uid = snapPrefs.shopOwnerUid.ifBlank { auth.currentUser?.uid.orEmpty() }
        if (uid.isBlank()) return Result.success(0)
        val path = "users/$uid/shop_records"
        return try {
            val baseCol = firestore.collection("users").document(uid).collection("shop_records")
            val query = if (sinceMs > 60_000L) {
                baseCol.whereGreaterThan("updatedAt", Date(sinceMs - 60_000L))
                    .orderBy("updatedAt", Query.Direction.ASCENDING)
                    .limit(500)
            } else {
                baseCol.orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(500)
            }

            val snap = query.get(Source.SERVER).await()
            snap.documents.forEach { knownRemoteDocIds.add(it.id) }

            val records = snap.documents.mapNotNull { d ->
                d.toObject(ShopRecordCloud::class.java)
            }
            val mergedCount = mergeCloudRecordsIntoDb(db, records, uid, deviceSourceId(), prefsOverride)
            Result.success(mergedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreFailure(e, OperationType.LIST, path, auth)
        }
    }

    /**
     * Merges a delta or full batch of cloud ShopRecordCloud entries into local Room DB
     * without re-enqueueing to sync_queue (zero echo loops).
     */
    internal suspend fun mergeCloudRecordsIntoDb(
        db: MrShopDatabase,
        rawRecords: List<ShopRecordCloud>,
        uidFallback: String = auth.currentUser?.uid ?: "cloud",
        selfDeviceId: String = "",
        prefsOverride: SecurePreferences? = null
    ): Int {
        if (rawRecords.isEmpty()) return 0
        val records = rawRecords
            .filter { selfDeviceId.isBlank() || it.sourceDevice != selfDeviceId }
            .sortedBy { entityMergeOrder(it.entityType) }
        if (records.isEmpty()) return 0

        var mergedCount = 0
        var latestSettingsSync: Pair<JSONObject, Long>? = null
        val touchedTallyPersonUuids = mutableSetOf<String>()
        db.withTransaction {
            for (rec in records) {
                val entityUuid = rec.entityUuid.ifBlank { rec.id }
                if (entityUuid.isBlank()) continue
                if (db.syncQueueDao().countUnsyncedForEntity(entityUuid) > 0) {
                    continue
                }
                val obj = runCatching { JSONObject(rec.payloadSummary) }.getOrNull() ?: continue
                val op = rec.operation.ifBlank { "UPSERT" }
                val serverUpdatedMs = rec.updatedAt?.time ?: 0L
                val payloadUpdatedMs = obj.optLong("updatedAt", 0L)
                val cloudUpdatedAt = maxOf(payloadUpdatedMs, serverUpdatedMs)
                    .takeIf { it > 0L } ?: System.currentTimeMillis()

                when (rec.entityType) {
                    "SETTINGS" -> {
                        if (op != "DELETE") {
                            val prevBest = latestSettingsSync?.second ?: 0L
                            if (cloudUpdatedAt > prevBest) {
                                latestSettingsSync = obj to cloudUpdatedAt
                            }
                        }
                    }
                    "PRODUCTS" -> {
                        val existing = db.productDao().findByUuid(entityUuid)
                        if (op == "DELETE") {
                            if (existing != null) {
                                val refs = db.productDao().countSalesForProduct(existing.id) +
                                    db.productDao().countMovementsForProduct(existing.id)
                                if (refs == 0) {
                                    db.productDao().deleteByUuid(entityUuid)
                                } else {
                                    db.productDao().upsert(
                                        existing.copy(
                                            status = "INACTIVE",
                                            updatedAt = cloudUpdatedAt,
                                            syncStatus = "SYNCED"
                                        )
                                    )
                                }
                                mergedCount++
                            }
                        } else if (existing == null || cloudUpdatedAt > existing.updatedAt) {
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

                    "CUSTOMERS" -> {
                        val incomingIsDefault = obj.optBoolean("isDefault", false) ||
                            entityUuid == "walkin-default-customer"
                        val existingByUuid = db.customerDao().findByUuid(entityUuid)
                        // Deduplicate walk-in default customer coming from Web or another device
                        val existing = existingByUuid
                            ?: if (incomingIsDefault) db.customerDao().findDefault() else null

                        if (op == "DELETE") {
                            if (existing != null && !existing.isDefault) {
                                db.customerDao().softDelete(existing.id, cloudUpdatedAt)
                                mergedCount++
                            }
                        } else if (existing == null) {
                            val entity = CustomerEntity(
                                id = 0L,
                                uuid = entityUuid,
                                name = obj.optString("name", "Customer"),
                                phone = obj.optString("phone", ""),
                                address = obj.optString("address", ""),
                                totalPurchase = obj.optDouble("totalPurchase", 0.0),
                                totalPaid = obj.optDouble("totalPaid", 0.0),
                                totalDue = obj.optDouble("totalDue", 0.0),
                                isDefault = incomingIsDefault,
                                isActive = obj.optBoolean("isActive", true),
                                createdAt = obj.optLong("createdAt", cloudUpdatedAt),
                                updatedAt = cloudUpdatedAt,
                                syncStatus = "SYNCED"
                            )
                            db.customerDao().upsert(entity)
                            mergedCount++
                        } else if (cloudUpdatedAt > existing.updatedAt) {
                            val entity = existing.copy(
                                name = obj.optString("name", existing.name),
                                phone = obj.optString("phone", existing.phone),
                                address = obj.optString("address", existing.address),
                                totalPurchase = obj.optDouble("totalPurchase", existing.totalPurchase),
                                totalPaid = obj.optDouble("totalPaid", existing.totalPaid),
                                totalDue = obj.optDouble("totalDue", existing.totalDue),
                                isDefault = existing.isDefault || incomingIsDefault,
                                isActive = obj.optBoolean("isActive", existing.isActive),
                                updatedAt = cloudUpdatedAt,
                                syncStatus = "SYNCED"
                            )
                            db.customerDao().upsert(entity)
                            mergedCount++
                        }
                    }

                    "SUPPLIERS" -> {
                        val existing = db.supplierDao().findByUuid(entityUuid)
                        if (op == "DELETE") {
                            if (existing != null) {
                                db.supplierDao().deleteByUuid(entityUuid)
                                mergedCount++
                            }
                        } else if (existing == null || cloudUpdatedAt > existing.updatedAt) {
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

                    "EXPENSES" -> {
                        val existing = db.expenseDao().findByUuid(entityUuid)
                        if (op == "DELETE") {
                            if (existing != null) {
                                db.expenseDao().deleteByUuid(entityUuid)
                                mergedCount++
                            }
                        } else if (existing == null || cloudUpdatedAt > existing.updatedAt) {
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
                                userId = obj.optString("userId", uidFallback),
                                createdAt = existing?.createdAt ?: cloudUpdatedAt,
                                updatedAt = cloudUpdatedAt,
                                syncStatus = "SYNCED"
                            )
                            db.expenseDao().upsert(entity)
                            mergedCount++
                        }
                    }

                    "SALES" -> {
                        if (op != "DELETE") {
                            val invoiceNo = obj.optString("invoiceNumber", "INV-${entityUuid.take(6)}")
                            val existing = db.saleDao().findSaleByUuid(entityUuid)
                                ?: db.saleDao().findByInvoiceNumber(invoiceNo)
                            if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                                val customerUuid = obj.optString("customerUuid", existing?.customerUuid ?: "")
                                val customerId = existing?.customerId ?: (
                                    if (customerUuid.isNotBlank()) db.customerDao().findByUuid(customerUuid)?.id
                                    else db.customerDao().findDefault()?.id
                                    )
                                val sale = SaleEntity(
                                    id = existing?.id ?: 0L,
                                    uuid = existing?.uuid ?: entityUuid,
                                    invoiceNumber = existing?.invoiceNumber ?: invoiceNo,
                                    customerId = customerId,
                                    customerUuid = customerUuid,
                                    customerName = obj.optString("customerName", existing?.customerName ?: "Walk-in"),
                                    customerPhone = obj.optString("customerPhone", existing?.customerPhone ?: ""),
                                    subtotal = obj.optDouble("subtotal", existing?.subtotal ?: 0.0),
                                    discountAmount = obj.optDouble("discountAmount", existing?.discountAmount ?: 0.0),
                                    grandTotal = obj.optDouble("grandTotal", existing?.grandTotal ?: 0.0),
                                    paidAmount = obj.optDouble("paidAmount", existing?.paidAmount ?: 0.0),
                                    dueAmount = obj.optDouble("dueAmount", existing?.dueAmount ?: 0.0),
                                    totalPurchaseCost = obj.optDouble("totalPurchaseCost", existing?.totalPurchaseCost ?: 0.0),
                                    grossProfit = obj.optDouble("grossProfit", existing?.grossProfit ?: 0.0),
                                    paymentMethod = obj.optString("paymentMethod", existing?.paymentMethod ?: "CASH"),
                                    customPaymentMethod = obj.optString("customPaymentMethod", existing?.customPaymentMethod ?: ""),
                                    notes = obj.optString("notes", existing?.notes ?: ""),
                                    userId = obj.optString("userId", existing?.userId ?: uidFallback),
                                    userName = obj.optString("userName", existing?.userName ?: "Cloud"),
                                    saleDate = existing?.saleDate ?: obj.optLong("saleDate", cloudUpdatedAt),
                                    createdAt = existing?.createdAt ?: obj.optLong("createdAt", cloudUpdatedAt),
                                    updatedAt = cloudUpdatedAt,
                                    syncStatus = "SYNCED"
                                )
                                db.saleDao().upsertSale(sale)
                                mergedCount++
                            }
                        }
                    }

                    "SALE_ITEMS" -> {
                        if (op != "DELETE") {
                            val existingItem = db.saleDao().findSaleItemByUuid(entityUuid)
                            val returnedQty = obj.optInt("returnedQuantity", 0)
                            if (existingItem == null) {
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
                                        returnedQuantity = returnedQty,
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
                            } else if (returnedQty > existingItem.returnedQuantity) {
                                db.saleDao().updateSaleItem(existingItem.copy(returnedQuantity = returnedQty))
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
                                userId = obj.optString("userId", uidFallback),
                                paymentDate = obj.optLong("paymentDate", cloudUpdatedAt),
                                createdAt = obj.optLong("createdAt", cloudUpdatedAt),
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
                                    userId = obj.optString("userId", uidFallback),
                                    createdAt = obj.optLong("createdAt", cloudUpdatedAt),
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
                                entryDate = obj.optLong("entryDate", cloudUpdatedAt),
                                userId = obj.optString("userId", uidFallback),
                                createdAt = obj.optLong("createdAt", obj.optLong("entryDate", cloudUpdatedAt)),
                                syncStatus = "SYNCED"
                            )
                            db.cashBookDao().insert(entry)
                            mergedCount++
                        }
                    }

                    "TALLY_PERSONS" -> {
                        val existing = db.tallyPersonDao().findByUuid(entityUuid)
                        if (op == "DELETE") {
                            if (existing != null) {
                                db.tallyEntryDao().deleteByPersonUuid(entityUuid)
                                db.tallyPersonDao().deleteByUuid(entityUuid)
                                mergedCount++
                            }
                        } else if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                            val entity = TallyPersonEntity(
                                id = existing?.id ?: 0L,
                                uuid = entityUuid,
                                name = obj.optString("name", existing?.name ?: "Person"),
                                phone = obj.optString("phone", existing?.phone ?: ""),
                                address = obj.optString("address", existing?.address ?: ""),
                                photoData = obj.optString("photoData", existing?.photoData ?: ""),
                                notes = obj.optString("notes", existing?.notes ?: ""),
                                totalGiven = obj.optDouble("totalGiven", existing?.totalGiven ?: 0.0),
                                totalReceived = obj.optDouble("totalReceived", existing?.totalReceived ?: 0.0),
                                netBalance = obj.optDouble("netBalance", existing?.netBalance ?: 0.0),
                                lastEntryAt = obj.optLong("lastEntryAt", existing?.lastEntryAt ?: cloudUpdatedAt),
                                createdAt = existing?.createdAt ?: obj.optLong("createdAt", cloudUpdatedAt),
                                updatedAt = cloudUpdatedAt,
                                syncStatus = "SYNCED"
                            )
                            db.tallyPersonDao().upsert(entity)
                            mergedCount++
                        }
                    }

                    "TALLY_ENTRIES" -> {
                        val existing = db.tallyEntryDao().findByUuid(entityUuid)
                        val targetPersonUuid = obj.optString("personUuid", existing?.personUuid ?: "")
                        if (op == "DELETE") {
                            if (existing != null) {
                                db.tallyEntryDao().deleteByUuid(entityUuid)
                                if (targetPersonUuid.isNotBlank()) {
                                    touchedTallyPersonUuids.add(targetPersonUuid)
                                }
                                mergedCount++
                            }
                        } else if (existing == null || cloudUpdatedAt > existing.updatedAt) {
                            if (targetPersonUuid.isNotBlank()) {
                                val parent = db.tallyPersonDao().findByUuid(targetPersonUuid)
                                    ?: run {
                                        val createdPerson = TallyPersonEntity(
                                            uuid = targetPersonUuid,
                                            name = obj.optString("personName", "Person"),
                                            lastEntryAt = obj.optLong("entryDate", cloudUpdatedAt),
                                            createdAt = obj.optLong("createdAt", cloudUpdatedAt),
                                            updatedAt = cloudUpdatedAt,
                                            syncStatus = "SYNCED"
                                        )
                                        val newId = db.tallyPersonDao().upsert(createdPerson)
                                        createdPerson.copy(id = newId)
                                    }
                                val cleanType = if (obj.optString("entryType", "GIVEN").uppercase() == "RECEIVED") {
                                    "RECEIVED"
                                } else {
                                    "GIVEN"
                                }
                                val entry = TallyEntryEntity(
                                    id = existing?.id ?: 0L,
                                    uuid = entityUuid,
                                    personId = parent.id,
                                    personUuid = targetPersonUuid,
                                    personName = obj.optString("personName", parent.name),
                                    entryType = cleanType,
                                    amount = obj.optDouble("amount", 0.0),
                                    purpose = obj.optString("purpose", ""),
                                    notes = obj.optString("notes", ""),
                                    entryDate = obj.optLong("entryDate", cloudUpdatedAt),
                                    userId = obj.optString("userId", uidFallback),
                                    createdAt = existing?.createdAt ?: obj.optLong("createdAt", cloudUpdatedAt),
                                    updatedAt = cloudUpdatedAt,
                                    syncStatus = "SYNCED"
                                )
                                db.tallyEntryDao().upsert(entry)
                                touchedTallyPersonUuids.add(targetPersonUuid)
                                mergedCount++
                            }
                        }
                    }
                }
            }

            for (personUuid in touchedTallyPersonUuids) {
                recalculateTallyPersonInDb(db, personUuid)
            }
        }
        latestSettingsSync?.let { (obj, updatedAt) ->
            val targetPrefs = prefsOverride ?: prefs
            val applied = targetPrefs.applySyncedShopProfile(
                shopName = if (obj.has("shopName")) obj.optString("shopName") else null,
                ownerName = if (obj.has("ownerName")) obj.optString("ownerName") else null,
                shopAddress = if (obj.has("shopAddress")) obj.optString("shopAddress") else null,
                shopPhone = if (obj.has("shopPhone")) obj.optString("shopPhone") else null,
                shopEmail = if (obj.has("shopEmail")) obj.optString("shopEmail") else null,
                shopLogoData = when {
                    obj.has("shopLogoData") -> obj.optString("shopLogoData")
                    obj.has("shopLogoUri") -> obj.optString("shopLogoUri")
                    else -> null
                },
                facebookPageUrl = if (obj.has("facebookPageUrl")) obj.optString("facebookPageUrl") else null,
                invoiceFooter = if (obj.has("invoiceFooter")) obj.optString("invoiceFooter") else null,
                invoiceLanguageCode = if (obj.has("invoiceLanguage")) obj.optString("invoiceLanguage") else null,
                updatedAt = updatedAt
            )
            if (applied) mergedCount++
        }
        return mergedCount
    }

    private suspend fun recalculateTallyPersonInDb(db: MrShopDatabase, personUuid: String) {
        val person = db.tallyPersonDao().findByUuid(personUuid) ?: return
        val entries = db.tallyEntryDao().getForPerson(personUuid)
        val totalGiven = entries.filter { it.entryType == "GIVEN" }.sumOf { it.amount }
        val totalReceived = entries.filter { it.entryType == "RECEIVED" }.sumOf { it.amount }
        val latestAt = entries.maxOfOrNull { it.entryDate } ?: person.createdAt
        val latestUpdated = maxOf(person.updatedAt, entries.maxOfOrNull { it.updatedAt } ?: person.updatedAt)
        db.tallyPersonDao().upsert(
            person.copy(
                totalGiven = totalGiven,
                totalReceived = totalReceived,
                netBalance = totalGiven - totalReceived,
                lastEntryAt = latestAt,
                updatedAt = latestUpdated,
                syncStatus = "SYNCED"
            )
        )
    }

    private fun entityMergeOrder(entityType: String): Int = when (entityType) {
        "PRODUCTS", "CUSTOMERS", "SUPPLIERS", "TALLY_PERSONS" -> 0
        "SALES", "EXPENSES" -> 1
        "SALE_ITEMS", "PAYMENTS", "STOCK_HISTORY", "CASH_BOOK", "TALLY_ENTRIES" -> 2
        else -> 3
    }

    private fun sanitizeDocId(rawId: String): String =
        rawId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128).ifBlank { "rec" }

    private fun sanitizePayloadForCloud(payloadJson: String): String {
        return try {
            val obj = JSONObject(payloadJson)
            obj.remove("passwordHash")
            obj.remove("pinHash")
            obj.remove("password")
            obj.toString().take(28000)
        } catch (_: Exception) {
            payloadJson.replace("passwordHash", "redacted").take(28000)
        }
    }
}
