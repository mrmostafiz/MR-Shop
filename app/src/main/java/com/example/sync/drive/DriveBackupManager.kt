package com.example.sync.drive

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.database.MrShopDatabase
import com.example.data.entities.DriveBackupRecordEntity
import com.example.domain.models.AuditReportHelper
import com.example.domain.models.CompletedMonthPeriod
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.utils.BackupHelper
import com.example.utils.BackupInspection
import com.example.utils.PdfAndExportHelper
import com.example.utils.SecurePreferences
import com.example.utils.ShopNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class BackupProgressState(
    val active: Boolean = false,
    val progress: Float = 0f,
    val stepLabel: String = ""
)

data class PreparedRestorePayload(
    val record: DriveBackupRecordEntity,
    val jsonString: String,
    val inspection: BackupInspection,
    val recoveredMasterKey: ByteArray?
)

class DriveBackupManager(
    context: Context,
    private val driveApi: GoogleDriveApi = GoogleDriveApi()
) {
    private val appContext = context.applicationContext

    private val _progressState = MutableStateFlow(BackupProgressState())
    val progressState: StateFlow<BackupProgressState> = _progressState.asStateFlow()

    private fun workManagerOrNull(): WorkManager? =
        runCatching { WorkManager.getInstance(appContext) }.getOrNull()

    fun schedulePeriodicBackup() {
        val wm = workManagerOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val periodic = PeriodicWorkRequestBuilder<DriveBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()

        wm.enqueueUniquePeriodicWork(
            "mr_shop_drive_auto_backup",
            ExistingPeriodicWorkPolicy.KEEP,
            periodic
        )
    }

    fun cancelPeriodicBackup() {
        workManagerOrNull()?.cancelUniqueWork("mr_shop_drive_auto_backup")
    }

    fun triggerImmediateAutoCheck() {
        val wm = workManagerOrNull() ?: return
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val req = OneTimeWorkRequestBuilder<DriveBackupWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        wm.enqueueUniqueWork(
            "mr_shop_drive_immediate_backup",
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun getNextScheduledBackupTimeMs(lastBackupTimeMs: Long, autoEnabled: Boolean): Long? {
        if (!autoEnabled) return null
        val wm = workManagerOrNull()
        val infos = runCatching {
            wm?.getWorkInfosForUniqueWork("mr_shop_drive_auto_backup")?.get()
        }.getOrNull()
        val nextFromWm = infos?.firstOrNull {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        }?.nextScheduleTimeMillis
        if (nextFromWm != null && nextFromWm > System.currentTimeMillis() && nextFromWm < Long.MAX_VALUE) {
            return nextFromWm
        }
        return if (lastBackupTimeMs > 0L) lastBackupTimeMs + TimeUnit.DAYS.toMillis(1) else null
    }

    suspend fun testDriveConnection(accessToken: String): Result<DriveAboutInfo> = withContext(Dispatchers.IO) {
        driveApi.fetchAbout(accessToken)
    }

    suspend fun runBackup(
        db: MrShopDatabase,
        prefs: SecurePreferences,
        accessToken: String,
        manualOnly: Boolean,
        formatOverride: String? = null,
        firebaseSync: FirebaseSyncRepository? = null
    ): Result<List<DriveBackupRecordEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            _progressState.value = BackupProgressState(true, 0.08f, "Checking Google Drive folder & quota...")
            val settings = prefs.getSnapshot()
            val about = driveApi.fetchAbout(accessToken).getOrThrow()
            val folderId = driveApi.ensureBackupFolder(accessToken, settings.driveFolderId).getOrThrow()

            prefs.setDriveAccountConnected(
                email = about.email.ifBlank { settings.driveConnectedEmail },
                folderId = folderId
            )

            val now = System.currentTimeMillis()
            val tiersToRun: List<Pair<String, String>> = if (manualOnly) {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
                listOf("MANUAL" to stamp)
            } else {
                determineDueTiers(db, now)
            }

            if (tiersToRun.isEmpty()) {
                syncRemoteBackupListInternal(db, prefs, accessToken, folderId, about)
                _progressState.value = BackupProgressState()
                return@runCatching emptyList()
            }

            _progressState.value = BackupProgressState(true, 0.22f, "Exporting Shop database snapshot...")
            val buildResult = BackupHelper.buildFullBackupWithStats(db)
            val masterKey = prefs.getOrCreateDriveEncryptionKey()
            val keyFp = BackupHelper.keyFingerprint(masterKey)
            val passphrase = settings.driveBackupPassphrase
            val selectedFormat = (formatOverride ?: settings.driveBackupFormat).uppercase()
            val formats = when (selectedFormat) {
                "JSON" -> listOf("JSON")
                "ZIP" -> listOf("ZIP")
                else -> listOf("JSON", "ZIP")
            }

            var currentFiles = driveApi.listBackups(accessToken, folderId).getOrDefault(emptyList()).toMutableList()
            val localProtectedIds = db.driveBackupDao().getAll()
                .filter { it.isProtected && it.driveFileId.isNotBlank() }
                .map { it.driveFileId }
                .toSet()

            var currentQuotaUsed = about.storageUsedBytes
            val quotaLimit = about.storageLimitBytes
            val createdRecords = mutableListOf<DriveBackupRecordEntity>()
            val totalUploads = (tiersToRun.size * formats.size).coerceAtLeast(1)
            var completedCount = 0

            for ((tier, periodKey) in tiersToRun) {
                for (fmt in formats) {
                    val plainBytes: ByteArray
                    val mimeType = "application/octet-stream"
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
                    val fileName: String

                    if (fmt == "ZIP") {
                        plainBytes = BackupHelper.createBackupZipBytes(buildResult.jsonString, tier, periodKey)
                        fileName = "mr_shop_backup_${tier.lowercase()}_${periodKey}_$stamp.zip.enc"
                    } else {
                        plainBytes = buildResult.jsonString.toByteArray(Charsets.UTF_8)
                        fileName = "mr_shop_backup_${tier.lowercase()}_${periodKey}_$stamp.json.enc"
                    }

                    val plainSha = BackupHelper.sha256Hex(plainBytes)
                    val baseProgress = 0.30f + (completedCount.toFloat() / totalUploads.toFloat()) * 0.55f
                    _progressState.value = BackupProgressState(true, baseProgress, "Encrypting AES-256-GCM ($fmt)...")

                    val encryptedBytes = BackupHelper.encryptBackupBytes(
                        plainBytes = plainBytes,
                        masterKey = masterKey,
                        passphrase = passphrase,
                        recordCount = buildResult.totalRecords
                    )
                    val encryptedMd5 = BackupHelper.md5Hex(encryptedBytes)

                    val plan = DriveRetentionPolicy.evaluate(
                        existingFiles = currentFiles,
                        incomingTier = tier,
                        incomingSizeBytes = encryptedBytes.size.toLong(),
                        quotaUsedBytes = currentQuotaUsed,
                        quotaLimitBytes = quotaLimit,
                        reserveSlotForIncoming = true,
                        protectedFileIds = localProtectedIds
                    )

                    if (plan.insufficientStorage) {
                        val errMsg = "Insufficient Google Drive storage (${BackupHelper.formatFileSize(encryptedBytes.size.toLong())} required)"
                        val failedRecord = DriveBackupRecordEntity(
                            fileName = fileName,
                            tier = tier,
                            format = fmt,
                            periodKey = periodKey,
                            fileSizeBytes = encryptedBytes.size.toLong(),
                            encrypted = true,
                            status = "FAILED",
                            errorMessage = errMsg,
                            sha256Checksum = plainSha,
                            keyFingerprint = keyFp,
                            recordCount = buildResult.totalRecords,
                            createdAt = System.currentTimeMillis()
                        )
                        db.driveBackupDao().insert(failedRecord)
                        prefs.recordDriveBackupResult(
                            timestamp = System.currentTimeMillis(),
                            status = "FAILED: $errMsg",
                            sizeBytes = encryptedBytes.size.toLong(),
                            quotaUsed = currentQuotaUsed,
                            quotaLimit = quotaLimit
                        )
                        throw IllegalStateException(errMsg)
                    }

                    _progressState.value = BackupProgressState(true, (baseProgress + 0.15f).coerceAtMost(0.88f), "Uploading $fileName...")
                    val uploaded = driveApi.uploadEncryptedBackup(
                        accessToken = accessToken,
                        folderId = folderId,
                        fileName = fileName,
                        contentMimeType = mimeType,
                        payloadBytes = encryptedBytes,
                        tier = tier,
                        format = fmt,
                        periodKey = periodKey,
                        plainSha256 = plainSha,
                        keyFingerprint = keyFp,
                        protectedBackup = false
                    ).getOrThrow()

                    // Verify uploaded file integrity on Drive BEFORE pruning older valid backups!
                    _progressState.value = BackupProgressState(true, 0.90f, "Verifying Drive checksum...")
                    val verified = driveApi.verifyUploadedFile(
                        accessToken = accessToken,
                        fileId = uploaded.id,
                        expectedMd5 = encryptedMd5,
                        expectedSize = encryptedBytes.size.toLong()
                    ).getOrThrow()

                    currentFiles.add(0, verified)
                    currentQuotaUsed += verified.sizeBytes

                    val record = DriveBackupRecordEntity(
                        uuid = "drive_${verified.id}",
                        driveFileId = verified.id,
                        fileName = verified.name,
                        tier = tier,
                        format = fmt,
                        periodKey = periodKey,
                        fileSizeBytes = verified.sizeBytes,
                        encrypted = true,
                        status = "COMPLETED",
                        isProtected = false,
                        sha256Checksum = plainSha,
                        keyFingerprint = keyFp,
                        recordCount = buildResult.totalRecords,
                        createdAt = verified.createdTimeMs
                    )
                    db.driveBackupDao().insert(record)
                    createdRecords.add(record)

                    // Publish manifest to Firestore if authenticated
                    runCatching { firebaseSync?.publishBackupManifest(record) }

                    // Now safely prune older expired backups ONLY AFTER new backup is verified
                    val postUploadPlan = DriveRetentionPolicy.evaluate(
                        existingFiles = currentFiles,
                        incomingTier = tier,
                        incomingSizeBytes = 0L,
                        quotaUsedBytes = currentQuotaUsed,
                        quotaLimitBytes = 0L,
                        reserveSlotForIncoming = false,
                        protectedFileIds = localProtectedIds
                    )
                    for (oldFile in postUploadPlan.filesToDelete) {
                        if (driveApi.deleteFile(accessToken, oldFile.id).isSuccess) {
                            db.driveBackupDao().deleteByDriveFileId(oldFile.id)
                            currentFiles.removeAll { it.id == oldFile.id }
                            currentQuotaUsed = (currentQuotaUsed - oldFile.sizeBytes).coerceAtLeast(0L)
                        }
                    }

                    completedCount++
                }
            }

            // If passphrase is configured and Firebase user signed in, sync key vault too
            if (passphrase.isNotBlank() && firebaseSync != null) {
                runCatching {
                    val wrapped = BackupHelper.wrapMasterKeyWithPassphrase(masterKey, passphrase)
                    firebaseSync.saveWrappedKeyVault(wrapped)
                }
            }

            val totalUploadedBytes = createdRecords.sumOf { it.fileSizeBytes }
            val latestQuota = driveApi.fetchAbout(accessToken).getOrNull() ?: about
            prefs.recordDriveBackupResult(
                timestamp = System.currentTimeMillis(),
                status = "COMPLETED",
                sizeBytes = totalUploadedBytes,
                quotaUsed = latestQuota.storageUsedBytes,
                quotaLimit = latestQuota.storageLimitBytes
            )

            if (createdRecords.isNotEmpty()) {
                ShopNotificationHelper.notifyOnce(
                    context = appContext,
                    dedupKey = "drive_backup_${createdRecords.last().tier}_${createdRecords.last().periodKey}",
                    title = "MR Shop Drive Backup",
                    message = "${createdRecords.size} verified encrypted backup(s) saved (${BackupHelper.formatFileSize(totalUploadedBytes)})"
                )
            }

            _progressState.value = BackupProgressState(false, 1f, "Completed")
            createdRecords
        }.onFailure { err ->
            _progressState.value = BackupProgressState()
            val msg = err.message ?: "Backup failed"
            runCatching {
                val cur = prefs.getSnapshot()
                prefs.recordDriveBackupResult(
                    timestamp = System.currentTimeMillis(),
                    status = "FAILED: $msg",
                    sizeBytes = 0L,
                    quotaUsed = cur.driveQuotaUsedBytes,
                    quotaLimit = cur.driveQuotaLimitBytes
                )
                ShopNotificationHelper.notifyOnce(
                    context = appContext,
                    dedupKey = "drive_backup_fail_${System.currentTimeMillis() / 3600000}",
                    title = "MR Shop Backup Failed",
                    message = msg
                )
            }
        }
    }

    suspend fun syncRemoteBackupList(
        db: MrShopDatabase,
        prefs: SecurePreferences,
        accessToken: String
    ): Result<List<DriveBackupRecordEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = prefs.getSnapshot()
            val about = driveApi.fetchAbout(accessToken).getOrThrow()
            val folderId = driveApi.ensureBackupFolder(accessToken, settings.driveFolderId).getOrThrow()
            prefs.setDriveAccountConnected(
                email = about.email.ifBlank { settings.driveConnectedEmail },
                folderId = folderId
            )
            syncRemoteBackupListInternal(db, prefs, accessToken, folderId, about)
        }
    }

    private suspend fun syncRemoteBackupListInternal(
        db: MrShopDatabase,
        prefs: SecurePreferences,
        accessToken: String,
        folderId: String,
        about: DriveAboutInfo
    ): List<DriveBackupRecordEntity> {
        val remoteFiles = driveApi.listBackups(accessToken, folderId).getOrThrow()
        val inserted = mutableListOf<DriveBackupRecordEntity>()
        val dao = db.driveBackupDao()
        remoteFiles.forEach { rf ->
            val existing = dao.findByDriveFileId(rf.id)
            val record = DriveBackupRecordEntity(
                id = existing?.id ?: 0L,
                uuid = existing?.uuid ?: "drive_${rf.id}",
                driveFileId = rf.id,
                fileName = rf.name,
                tier = rf.tier,
                format = rf.format,
                periodKey = rf.periodKey,
                fileSizeBytes = rf.sizeBytes,
                encrypted = rf.encrypted,
                status = existing?.status ?: "COMPLETED",
                isProtected = existing?.isProtected ?: rf.isProtected,
                sha256Checksum = existing?.sha256Checksum?.ifBlank { rf.sha256Checksum } ?: rf.sha256Checksum,
                keyFingerprint = existing?.keyFingerprint?.ifBlank { rf.keyFingerprint } ?: rf.keyFingerprint,
                recordCount = existing?.recordCount ?: 0,
                createdAt = rf.createdTimeMs
            )
            dao.insert(record)
            inserted.add(record)
        }
        val latest = remoteFiles.firstOrNull()
        prefs.recordDriveBackupResult(
            timestamp = latest?.createdTimeMs ?: prefs.getSnapshot().driveLastBackupTime,
            status = if (latest != null) "COMPLETED" else prefs.getSnapshot().driveLastBackupStatus,
            sizeBytes = latest?.sizeBytes ?: 0L,
            quotaUsed = about.storageUsedBytes,
            quotaLimit = about.storageLimitBytes
        )
        return inserted
    }

    /**
     * Step 1 of safe restore: Downloads backup from Drive, verifies SHA-256 & AES-GCM authenticity,
     * parses JSON, and inspects whether local data is newer than the backup snapshot.
     * NEVER modifies the local database yet.
     */
    suspend fun prepareAndVerifyRestore(
        db: MrShopDatabase,
        prefs: SecurePreferences,
        accessToken: String,
        record: DriveBackupRecordEntity,
        passphraseOverride: String = ""
    ): Result<PreparedRestorePayload> = withContext(Dispatchers.IO) {
        runCatching {
            if (record.driveFileId.isBlank()) {
                throw IllegalStateException("Missing Drive file ID")
            }
            _progressState.value = BackupProgressState(true, 0.25f, "Downloading encrypted backup...")
            val rawBytes = driveApi.downloadFileBytes(accessToken, record.driveFileId).getOrThrow()
            val settings = prefs.getSnapshot()
            val masterKey = prefs.getOrCreateDriveEncryptionKey()
            val passphrase = passphraseOverride.ifBlank { settings.driveBackupPassphrase }

            _progressState.value = BackupProgressState(true, 0.55f, "Verifying encryption & SHA-256 integrity...")
            val decrypted = BackupHelper.decryptBackupBytes(
                encryptedBytes = rawBytes,
                masterKey = masterKey,
                passphrase = passphrase,
                expectedPlainSha256 = record.sha256Checksum
            ).getOrThrow()

            val jsonString = if (record.format.equals("ZIP", ignoreCase = true) ||
                record.fileName.contains(".zip", ignoreCase = true)
            ) {
                BackupHelper.extractBackupJsonFromZipBytes(decrypted.plainBytes).getOrThrow()
            } else {
                decrypted.plainBytes.toString(Charsets.UTF_8)
            }

            _progressState.value = BackupProgressState(true, 0.80f, "Inspecting backup consistency...")
            val inspection = BackupHelper.inspectBackupForRestore(
                db = db,
                jsonString = jsonString,
                keyFingerprint = decrypted.keyFingerprint
            ).getOrThrow()

            _progressState.value = BackupProgressState()
            PreparedRestorePayload(
                record = record,
                jsonString = jsonString,
                inspection = inspection,
                recoveredMasterKey = decrypted.recoveredMasterKey
            )
        }.onFailure {
            _progressState.value = BackupProgressState()
        }
    }

    /**
     * Step 2 of safe restore (after Admin confirms): Creates a local pre-restore safety snapshot first,
     * optionally imports the recovered master key if restoring on a new device, and applies transactional restore.
     */
    suspend fun commitPreparedRestore(
        db: MrShopDatabase,
        prefs: SecurePreferences,
        prepared: PreparedRestorePayload
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            _progressState.value = BackupProgressState(true, 0.35f, "Creating local safety backup...")
            BackupHelper.createLocalSafetyBackup(appContext, db)

            _progressState.value = BackupProgressState(true, 0.75f, "Restoring verified records...")
            val count = BackupHelper.restoreFromJson(db, prepared.jsonString).getOrThrow()

            if (prepared.recoveredMasterKey != null) {
                prefs.importDriveEncryptionKey(prepared.recoveredMasterKey)
            }

            db.driveBackupDao().insert(prepared.record.copy(status = "RESTORED"))
            _progressState.value = BackupProgressState()
            count
        }.onFailure {
            _progressState.value = BackupProgressState()
        }
    }

    suspend fun deleteBackupSafely(
        db: MrShopDatabase,
        accessToken: String,
        record: DriveBackupRecordEntity
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (record.isProtected) {
                throw IllegalStateException("Backup is protected. Unpin protection before deleting.")
            }
            val completedCount = db.driveBackupDao().getAll().count {
                it.status == "COMPLETED" || it.status == "RESTORED"
            }
            if (completedCount <= 1) {
                throw IllegalStateException("Cannot delete the last remaining valid backup.")
            }
            if (record.driveFileId.isNotBlank()) {
                driveApi.deleteFile(accessToken, record.driveFileId).getOrThrow()
            }
            db.driveBackupDao().deleteByUuid(record.uuid)
        }
    }

    private suspend fun determineDueTiers(
        db: MrShopDatabase,
        nowMs: Long
    ): List<Pair<String, String>> {
        val dao = db.driveBackupDao()
        val date = Date(nowMs)
        val dailyKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val weekNum = cal.get(Calendar.WEEK_OF_YEAR)
        val weekYear = cal.get(Calendar.YEAR)
        val weeklyKey = String.format(Locale.US, "%04d-W%02d", weekYear, weekNum)
        val monthlyKey = SimpleDateFormat("yyyy-MM", Locale.US).format(date)

        val due = mutableListOf<Pair<String, String>>()
        if (dao.findCompletedForPeriod("DAILY", dailyKey) == null) {
            due.add("DAILY" to dailyKey)
        }
        if (dao.findCompletedForPeriod("WEEKLY", weeklyKey) == null) {
            due.add("WEEKLY" to weeklyKey)
        }
        if (dao.findCompletedForPeriod("MONTHLY", monthlyKey) == null) {
            due.add("MONTHLY" to monthlyKey)
        }
        return due
    }

    suspend fun syncMonthlyAuditReports(
        db: MrShopDatabase,
        prefs: SecurePreferences,
        accessToken: String,
        canViewProfit: Boolean = true
    ): Result<List<CompletedMonthPeriod>> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = prefs.getSnapshot()
            val sales = db.saleDao().getAllSales()
            val products = db.productDao().getAll()
            val movements = db.stockMovementDao().getAll()
            val expenses = db.expenseDao().getAll()

            val earliestMs = listOfNotNull(
                sales.minOfOrNull { it.saleDate },
                movements.minOfOrNull { it.createdAt },
                expenses.minOfOrNull { it.expenseDate },
                products.minOfOrNull { it.createdAt }
            ).minOrNull() ?: 0L

            if (earliestMs <= 0L) return@runCatching emptyList()

            val duePeriods = AuditReportHelper.completedMonthsNeedingReport(
                nowMs = System.currentTimeMillis(),
                earliestActivityMs = earliestMs,
                uploadedPeriods = settings.uploadedMonthlyAuditPeriods
            )
            if (duePeriods.isEmpty()) return@runCatching emptyList()

            val reportsRootId = driveApi.ensureChildFolder(
                accessToken = accessToken,
                parentFolderId = null,
                folderName = "Reports",
                description = "MR Shop Monthly Audit PDF Reports"
            ).getOrThrow()

            val uploaded = mutableListOf<CompletedMonthPeriod>()
            for (period in duePeriods) {
                val monthFolderId = driveApi.ensureChildFolder(
                    accessToken = accessToken,
                    parentFolderId = reportsRootId,
                    folderName = period.folderName,
                    description = "MR Shop Audit Report (${period.folderName})"
                ).getOrThrow()

                val existing = driveApi.findFileInFolder(
                    accessToken = accessToken,
                    folderId = monthFolderId,
                    fileName = period.fileName
                ).getOrNull()

                if (existing != null) {
                    prefs.addUploadedMonthlyAuditPeriod(period.periodKey)
                    continue
                }

                val audit = AuditReportHelper.compute(
                    products = products,
                    sales = sales,
                    stockMovements = movements,
                    expenses = expenses,
                    startMs = period.startMs,
                    endMs = period.endMs
                )
                val pdfFile = PdfAndExportHelper.generateAuditReportPdf(
                    context = appContext,
                    fileName = period.fileName.removeSuffix(".pdf"),
                    settings = settings,
                    language = settings.language,
                    audit = audit,
                    canViewProfit = canViewProfit
                )
                val pdfBytes = pdfFile.readBytes()
                driveApi.uploadPdfFile(
                    accessToken = accessToken,
                    folderId = monthFolderId,
                    fileName = period.fileName,
                    pdfBytes = pdfBytes,
                    periodKey = period.periodKey
                ).getOrThrow()

                prefs.addUploadedMonthlyAuditPeriod(period.periodKey)
                uploaded.add(period)
            }

            if (uploaded.isNotEmpty()) {
                ShopNotificationHelper.notifyOnce(
                    context = appContext,
                    dedupKey = "monthly_audit_pdf_${uploaded.last().periodKey}",
                    title = "MR Shop Monthly Audit PDF",
                    message = "Uploaded ${uploaded.size} monthly Audit report(s) to Drive/Reports/${uploaded.last().folderName}"
                )
            }
            uploaded
        }
    }
}
