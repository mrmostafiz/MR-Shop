package com.example.sync.firebase

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.entities.DriveBackupRecordEntity
import com.example.data.entities.SyncQueueEntity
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
                val docId = ev.entityUuid.ifBlank { ev.eventUuid }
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
