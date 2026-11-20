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
        // Prefer delegating to the process-wide repository if running in-process
        val app = applicationContext as? MrShopApplication
        if (app != null) {
            val (synced, err) = app.repository.pushPendingDeltaNow(pullRemote = true)
            val settings = app.preferences.getSnapshot()
            val strings = stringsFor(settings.language)
            if (err != null) {
                if (settings.notifySyncStatus) {
                    ShopNotificationHelper.notifyOnce(
                        context = applicationContext,
                        dedupKey = "sync_failed",
                        title = strings.failedSync,
                        message = err
                    )
                }
                return Result.retry()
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
            val firebaseSignedIn = firebaseRepo.currentUserSummary() != null

            if (!sheetsConfigured && !firebaseSignedIn) return@withLock Result.success()

            syncDao.resetStuckSyncing(System.currentTimeMillis())
            val sheetsApi = AppsScriptApi()
            var totalSyncedNow = 0
            var totalPulledNow = 0
            var shouldRetry = false

            if (firebaseSignedIn && settings.firebaseLastSyncTime == 0L) {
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

                var sheetsOk = !sheetsConfigured
                var sheetsAccepted = batchUuids
                var sheetsError = ""
                if (sheetsConfigured) {
                    val res = sheetsApi.syncBatch(settings.appsScriptUrl, settings.spreadsheetId, batch)
                    sheetsOk = res.success
                    sheetsAccepted = res.acceptedEventUuids.ifEmpty { batchUuids }
                    sheetsError = res.errorMessage
                }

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

                if (sheetsOk && firebaseOk) {
                    val acceptedBoth = batchUuids.filter { it in sheetsAccepted && it in firebaseAccepted }
                    if (acceptedBoth.isNotEmpty()) {
                        syncDao.updateStatusBatch(acceptedBoth, "SYNCED", System.currentTimeMillis())
                        totalSyncedNow += acceptedBoth.size
                    }
                    val rejected = batchUuids.filterNot { it in acceptedBoth }
                    if (rejected.isNotEmpty()) {
                        syncDao.markFailedBatch(rejected, "Partial destination rejection", System.currentTimeMillis())
                    }
                } else {
                    val combinedErr = listOfNotNull(
                        sheetsError.takeIf { !sheetsOk && it.isNotBlank() },
                        firebaseError.takeIf { !firebaseOk && it.isNotBlank() }
                    ).joinToString(" | ").ifBlank { "Sync failed" }
                    syncDao.markFailedBatch(batchUuids, combinedErr, System.currentTimeMillis())
                    shouldRetry = true
                    break
                }
            }

            if (firebaseSignedIn && !shouldRetry) {
                val pullRes = firebaseRepo.pullAndMergeShopRecords(db, settings.firebaseLastSyncTime)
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
