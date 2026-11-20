package com.example.sync.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.database.MrShopDatabase
import com.example.sync.api.AppsScriptApi
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.utils.SecurePreferences
import com.example.utils.ShopNotificationHelper
import com.example.utils.stringsFor

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = MrShopDatabase.getInstance(applicationContext)
        val syncDao = db.syncQueueDao()
        val prefs = SecurePreferences(applicationContext)
        val settings = prefs.getSnapshot()
        val strings = stringsFor(settings.language)

        val sheetsConfigured = settings.appsScriptUrl.isNotBlank()
        val firebaseRepo = FirebaseSyncRepository(applicationContext)
        val firebaseSignedIn = firebaseRepo.currentUserSummary() != null

        if (!sheetsConfigured && !firebaseSignedIn) {
            return Result.success()
        }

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
            val batch = syncDao.getPendingBatch(limit = 25)
            if (batch.isEmpty()) break

            val batchUuids = batch.map { it.eventUuid }
            val now = System.currentTimeMillis()
            syncDao.updateStatusBatch(batchUuids, "SYNCING", now)

            var sheetsOk = !sheetsConfigured
            var sheetsAccepted = batchUuids
            var sheetsError = ""

            if (sheetsConfigured) {
                val res = sheetsApi.syncBatch(
                    webAppUrl = settings.appsScriptUrl,
                    spreadsheetId = settings.spreadsheetId,
                    events = batch
                )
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
                    prefs.recordFirebaseSync(System.currentTimeMillis(), "Synced ${firebaseAccepted.size} record(s)")
                } else {
                    firebaseOk = false
                    firebaseError = res.exceptionOrNull()?.message ?: "Firestore sync error"
                    prefs.recordFirebaseSync(System.currentTimeMillis(), "FAILED: $firebaseError")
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
                if (sheetsConfigured && !sheetsOk) {
                    prefs.recordSyncStatus(System.currentTimeMillis(), sheetsError)
                }
                if (settings.notifySyncStatus) {
                    ShopNotificationHelper.notifyOnce(
                        context = applicationContext,
                        dedupKey = "sync_failed",
                        title = strings.failedSync,
                        message = combinedErr
                    )
                }
                shouldRetry = true
                break
            }
        }

        if (firebaseSignedIn && !shouldRetry) {
            val pullRes = firebaseRepo.pullAndMergeShopRecords(db)
            if (pullRes.isSuccess) {
                totalPulledNow = pullRes.getOrDefault(0)
                if (totalPulledNow > 0 || totalSyncedNow > 0) {
                    prefs.recordFirebaseSync(
                        System.currentTimeMillis(),
                        "Synced ↑$totalSyncedNow ↓$totalPulledNow"
                    )
                }
            } else {
                val pullErr = pullRes.exceptionOrNull()?.message ?: "Firestore pull error"
                prefs.recordFirebaseSync(System.currentTimeMillis(), "PULL_FAILED: $pullErr")
                shouldRetry = true
            }
        }

        if (totalSyncedNow > 0 || totalPulledNow > 0) {
            val doneTime = System.currentTimeMillis()
            if (sheetsConfigured && totalSyncedNow > 0) {
                prefs.recordSyncStatus(doneTime, "${strings.synced}: $totalSyncedNow")
            }
            if (firebaseSignedIn) {
                firebaseRepo.updateSyncMeta(0L, 0L, "Synced ↑$totalSyncedNow ↓$totalPulledNow")
            }
            if (settings.notifySyncStatus && totalSyncedNow > 0) {
                val dest = when {
                    sheetsConfigured && firebaseSignedIn -> "Firebase & Google Sheets"
                    firebaseSignedIn -> "Firebase Cloud"
                    else -> "Google Sheets"
                }
                ShopNotificationHelper.notifyOnce(
                    context = applicationContext,
                    dedupKey = "sync_success_${doneTime / 60000}",
                    title = strings.synced,
                    message = "$totalSyncedNow ${strings.pendingSync} -> $dest"
                )
            }
        }
        return if (shouldRetry) Result.retry() else Result.success()
    }
}
