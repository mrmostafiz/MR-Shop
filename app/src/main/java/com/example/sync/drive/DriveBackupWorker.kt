package com.example.sync.drive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.database.MrShopDatabase
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.utils.SecurePreferences
import com.example.utils.ShopNotificationHelper

class DriveBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = SecurePreferences(applicationContext)
        val settings = prefs.getSnapshot()
        if (settings.driveConnectedEmail.isBlank() || !settings.driveAutoBackupEnabled) {
            return Result.success()
        }

        val tokenResult = DriveAuthHelper.authorizeSilently(
            context = applicationContext,
            connectedEmail = settings.driveConnectedEmail
        )
        val accessToken = tokenResult.getOrElse { err ->
            val msg = "AUTH_REQUIRED: ${err.message ?: "Reconnect Google Drive"}"
            prefs.recordDriveBackupResult(
                timestamp = System.currentTimeMillis(),
                status = msg,
                sizeBytes = 0L,
                quotaUsed = settings.driveQuotaUsedBytes,
                quotaLimit = settings.driveQuotaLimitBytes
            )
            ShopNotificationHelper.notifyOnce(
                context = applicationContext,
                dedupKey = "drive_auth_required_${System.currentTimeMillis() / 3600000}",
                title = "MR Shop Backup Action Needed",
                message = msg
            )
            return Result.failure()
        }

        val db = MrShopDatabase.getInstance(applicationContext)
        val manager = DriveBackupManager(applicationContext)
        val firebaseRepo = FirebaseSyncRepository(applicationContext)
        val backupResult = manager.runBackup(
            db = db,
            prefs = prefs,
            accessToken = accessToken,
            manualOnly = false,
            firebaseSync = if (firebaseRepo.currentUserSummary() != null) firebaseRepo else null
        )

        runCatching {
            manager.syncMonthlyAuditReports(
                db = db,
                prefs = prefs,
                accessToken = accessToken
            )
        }

        return if (backupResult.isSuccess) {
            Result.success()
        } else {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
