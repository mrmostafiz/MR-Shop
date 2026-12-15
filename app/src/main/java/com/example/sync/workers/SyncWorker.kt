package com.example.sync.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MrShopApplication
import com.example.data.database.MrShopDatabase
import com.example.sync.SyncManager
import com.example.sync.api.AppsScriptApi
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.SyncCoordinatorLock
import com.example.utils.SecurePreferences
import com.example.utils.ShopNotificationHelper
import com.example.utils.stringsFor
import kotlinx.coroutines.sync.withLock

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val forcePull = inputData.getBoolean(SyncManager.KEY_FORCE_PULL, false)

        // Prefer delegating to the process-wide repository if running in-process
        val app = applicationContext as? MrShopApplication
        if (app != null) {
            val settings = app.preferences.getSnapshot()
            val unsyncedCount = app.database.syncQueueDao().countUnsyncedTotal()
            val firebaseAllowed = settings.firebaseUid.isNotBlank() &&
                settings.cloudDeviceStatus !in listOf("BLOCKED", "REVOKED", "PENDING")
            val isOwner = settings.shopOwnerUid.isBlank() || settings.shopOwnerUid == settings.firebaseUid
            val needsBootstrap = firebaseAllowed && settings.firebaseLastSyncTime == 0L
            if (!forcePull && !needsBootstrap && unsyncedCount == 0) {
                return Result.success()
            }

            val (synced, err) = app.repository.pushPendingDeltaNow(
                pullRemote = (forcePull || needsBootstrap) && (firebaseAllowed || isOwner)
            )
            val strings = stringsFor(settings.language)
            val isPermanentAuthErr = err != null &&
                (err.contains("401") || err.contains("403") || err.contains("Anyone") || err.contains("/exec"))
            if (err != null) {
                if (settings.notifySyncStatus) {
                    ShopNotificationHelper.notifyOnce(
                        context = applicationContext,
                        dedupKey = if (isPermanentAuthErr) "sync_sheets_auth_error" else "sync_failed",
                        title = strings.failedSync,
                        message = err
                    )
                }
                // Never spin WorkManager retries forever on a permanent 401/403 Sheets config error
                return if (isPermanentAuthErr) Result.success() else Result.retry()
            }
            if (synced > 0 && settings.notifySyncStatus) {
                val dest = when {
                    settings.appsScriptUrl.isNotBlank() && settings.firebaseUid.isNotBlank() -> "Firebase & Google Sheets"
                    settings.firebaseUid.isNotBlank() -> "Firebase Cloud"
                    else -> "Google Sheets"
                }
                ShopNotificationHelper.notifyOnce(
                    context = applicationContext,
                    dedupKey = "sync_success_${System.currentTimeMillis() / 60000}",
                    title = strings.synced,
                    message = "$synced ${strings.pendingSync} -> $dest"
                )
            }
            return Result.success()
        }

        // Fallback isolated worker execution path
        return SyncCoordinatorLock.mutex.withLock {
            val db = MrShopDatabase.getInstance(applicationContext)
            val syncDao = db.syncQueueDao()
            val prefs = SecurePreferences(applicationContext)
            val settings = prefs.getSnapshot()
            val sheetsConfigured = settings.appsScriptUrl.isNotBlank()
            val firebaseRepo = FirebaseSyncRepository(applicationContext)
            val fbSummary = firebaseRepo.currentUserSummary()
            val firebaseAllowed = fbSummary != null &&
                settings.cloudDeviceStatus !in listOf("BLOCKED", "REVOKED", "PENDING")
            val firebaseSignedIn = firebaseAllowed
            val isOwnerSession = fbSummary != null &&
                (settings.shopOwnerUid.isBlank() || settings.shopOwnerUid == fbSummary.uid)

            if (!sheetsConfigured && !firebaseSignedIn) return@withLock Result.success()

            syncDao.resetStuckSyncing(System.currentTimeMillis())
            if (firebaseSignedIn) {
                syncDao.retrySheetsAuthFailed(System.currentTimeMillis())
            }
            val needsBootstrap = firebaseSignedIn && settings.firebaseLastSyncTime == 0L
            if (!forcePull && !needsBootstrap && syncDao.countUnsyncedTotal() == 0) {
                return@withLock Result.success()
            }
            val sheetsApi = AppsScriptApi()
            var totalSyncedNow = 0
            var totalPulledNow = 0
            var shouldRetry = false
            var skipSheets = false

            if (firebaseSignedIn && isOwnerSession && settings.firebaseLastSyncTime == 0L) {
                val backfill = firebaseRepo.backfillLocalRecordsIfNeeded(db)
                if (backfill.isSuccess) {
                    val count = backfill.getOrDefault(0)
                    totalSyncedNow += count
                    prefs.recordFirebaseSync(System.currentTimeMillis(), "Initial cloud sync ($count)")
                }
            }

            while (true) {
                val batch = syncDao.getPendingBatch(limit = 50)
                if (batch.isEmpty()) break

                val batchUuids = batch.map { it.eventUuid }
                syncDao.updateStatusBatch(batchUuids, "SYNCING", System.currentTimeMillis())

                var firebaseOk = !firebaseSignedIn
                var firebaseAccepted = batchUuids
                var firebaseError = ""
                if (firebaseSignedIn) {
                    val res = firebaseRepo.syncQueueBatch(batch)
                    if (res.isSuccess) {
                        firebaseOk = true
                        firebaseAccepted = res.getOrDefault(batchUuids)
                    } else {
                        firebaseOk = false
                        firebaseError = res.exceptionOrNull()?.message ?: "Firestore sync error"
                    }
                }

                var sheetsOk = !sheetsConfigured || skipSheets
                var sheetsAccepted = batchUuids
                var sheetsError = ""
                if (sheetsConfigured && !skipSheets) {
                    val res = sheetsApi.syncBatch(settings.appsScriptUrl, settings.spreadsheetId, batch)
                    sheetsOk = res.success
                    sheetsAccepted = res.acceptedEventUuids.ifEmpty { batchUuids }
                    sheetsError = res.errorMessage
                    if (!sheetsOk && (sheetsError.contains("401") || sheetsError.contains("403"))) {
                        skipSheets = true
                    }
                }

                if (firebaseSignedIn && firebaseOk) {
                    if (firebaseAccepted.isNotEmpty()) {
                        syncDao.updateStatusBatch(firebaseAccepted, "SYNCED", System.currentTimeMillis())
                        totalSyncedNow += firebaseAccepted.size
                    }
                    if (!sheetsOk && sheetsError.isNotBlank()) {
                        prefs.recordSyncStatus(System.currentTimeMillis(), sheetsError)
                    }
                } else if (!firebaseSignedIn && sheetsOk) {
                    if (sheetsAccepted.isNotEmpty()) {
                        syncDao.updateStatusBatch(sheetsAccepted, "SYNCED", System.currentTimeMillis())
                        totalSyncedNow += sheetsAccepted.size
                    }
                } else {
                    val combinedErr = listOfNotNull(
                        firebaseError.takeIf { !firebaseOk && it.isNotBlank() },
                        sheetsError.takeIf { !sheetsOk && it.isNotBlank() }
                    ).joinToString(" | ").ifBlank { "Sync failed" }
                    syncDao.markFailedBatch(batchUuids, combinedErr, System.currentTimeMillis())
                    val isPermanentAuthErr = combinedErr.contains("401") || combinedErr.contains("403")
                    shouldRetry = !isPermanentAuthErr
                    break
                }
            }

            if (firebaseSignedIn && !shouldRetry && (forcePull || needsBootstrap)) {
                val pullRes = firebaseRepo.pullAndMergeShopRecords(db, settings.firebaseLastSyncTime, prefs)
                if (pullRes.isSuccess) {
                    totalPulledNow = pullRes.getOrDefault(0)
                } else {
                    shouldRetry = true
                }
            }

            if (totalSyncedNow > 0 || totalPulledNow > 0) {
                val now = System.currentTimeMillis()
                if (firebaseSignedIn) {
                    prefs.recordFirebaseSync(now, "Synced ↑$totalSyncedNow ↓$totalPulledNow")
                    firebaseRepo.updateSyncMeta(0L, 0L, "Synced ↑$totalSyncedNow ↓$totalPulledNow")
                }
            }
            if (shouldRetry) Result.retry() else Result.success()
        }
    }
}
