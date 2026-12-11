package com.example.ui.profile

import android.app.Activity
import android.app.PendingIntent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.entities.DriveBackupRecordEntity
import com.example.data.entities.UserEntity
import com.example.domain.models.SyncSummary
import com.example.sync.drive.BackupProgressState
import com.example.sync.drive.PreparedRestorePayload
import com.example.ui.auth.AdminAuthorizationDialog
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.BackupHelper
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.PdfAndExportHelper
import com.example.utils.ShopSettingsState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun BackupDashboardScreen(
    currentUser: UserEntity,
    users: List<UserEntity>,
    settings: ShopSettingsState,
    syncSummary: SyncSummary,
    driveBackups: List<DriveBackupRecordEntity>,
    isOnline: Boolean,
    isBackingUp: Boolean,
    isTestingConnection: Boolean,
    driveProgress: BackupProgressState,
    driveActionMessage: String?,
    cloudTestMessage: String?,
    preparedRestore: PreparedRestorePayload?,
    nextScheduledBackupMs: Long?,
    onConnectFirebase: (Activity) -> Unit,
    onDisconnectFirebase: () -> Unit,
    onConnectDrive: (Activity, (PendingIntent) -> Unit) -> Unit,
    onDriveConsentResult: (Activity, android.content.Intent?) -> Unit,
    onDisconnectDrive: () -> Unit,
    onManualBackupNow: ((PendingIntent) -> Unit) -> Unit,
    onRefreshBackups: ((PendingIntent) -> Unit) -> Unit,
    onPrepareRestore: (DriveBackupRecordEntity, String, (PendingIntent) -> Unit) -> Unit,
    onCommitPreparedRestore: () -> Unit,
    onCancelPreparedRestore: () -> Unit,
    onSyncNow: () -> Unit,
    onTestCloudConnection: ((PendingIntent) -> Unit) -> Unit,
    onToggleBackupProtected: (DriveBackupRecordEntity) -> Unit,
    onDeleteBackup: (DriveBackupRecordEntity, (PendingIntent) -> Unit) -> Unit,
    onSaveRecoveryPassphrase: (String, Boolean, (String) -> Unit) -> Unit,
    onExportRecoveryKeyJson: suspend (String) -> Result<String>,
    onImportRecoveryKeyJson: (String, String, (Result<String>) -> Unit) -> Unit,
    onRecoverKeyFromFirebase: (String, (Result<String>) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val activity = context as? Activity
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (activity != null) {
            onDriveConsentResult(activity, res.data)
        }
    }
    val launchConsent: (PendingIntent) -> Unit = { pi ->
        consentLauncher.launch(IntentSenderRequest.Builder(pi).build())
    }

    var showHistoryDialog by remember { mutableStateOf(false) }
    var showRestoreSelectorDialog by remember { mutableStateOf(false) }
    var showKeyVaultDialog by remember { mutableStateOf(false) }
    var pendingAdminAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var adminActionTitle by remember { mutableStateOf<String?>(null) }
    var adminActionMessage by remember { mutableStateOf<String?>(null) }
    var pendingPassphraseRestore by remember { mutableStateOf<DriveBackupRecordEntity?>(null) }
    var importedKeyBundleJson by remember { mutableStateOf<String?>(null) }

    val keyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
            }.getOrNull()
            if (!content.isNullOrBlank()) {
                importedKeyBundleJson = content
            } else {
                Toast.makeText(context, "Unable to read key file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val completedBackups = remember(driveBackups) {
        driveBackups.filter { it.status == "COMPLETED" || it.status == "RESTORED" }
    }
    val totalBackupSize = remember(completedBackups) {
        completedBackups.sumOf { it.fileSizeBytes }
    }
    val lastCloudSyncMs = maxOf(settings.firebaseLastSyncTime, settings.lastSyncTimestamp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MrShopYellowHeader(
            title = strings.backupDashboardTitle,
            subtitle = settings.shopName,
            isOnline = isOnline,
            syncSummary = syncSummary,
            onToggleLanguage = {},
            onSyncClick = onSyncNow
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.profileTitle)
                    }
                }
            }

            // Real Upload/Verify/Restore Progress Card
            if (driveProgress.active || isTestingConnection) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = PrimaryBlueContainer),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth().padding(14.dp)
                        ) {
                            Text(
                                text = driveProgress.stepLabel.ifBlank { strings.syncing },
                                style = MaterialTheme.typography.labelLarge,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.Bold
                            )
                            if (driveProgress.active) {
                                LinearProgressIndicator(
                                    progress = { driveProgress.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = PrimaryBlue
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(6.dp))
                            }
                        }
                    }
                }
            }

            if (!driveActionMessage.isNullOrBlank()) {
                item {
                    Surface(color = BrandYellowSoftCompat(), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = driveActionMessage,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (!cloudTestMessage.isNullOrBlank()) {
                item {
                    Surface(color = ProfitEmeraldSoft, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = cloudTestMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = ProfitEmerald,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // 9 Live Telemetry Metrics Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    ) {
                        val fbConnected = settings.firebaseUid.isNotBlank()
                        val driveConnected = settings.driveConnectedEmail.isNotBlank()

                        TelemetryRow(
                            label = strings.firebaseStatusLabel,
                            value = if (fbConnected) settings.firebaseConnectedEmail.ifBlank { settings.firebaseUid.take(12) } else strings.connectionNotConfigured,
                            ok = fbConnected
                        )
                        HorizontalDivider()
                        TelemetryRow(
                            label = strings.driveStatusLabel,
                            value = if (driveConnected) settings.driveConnectedEmail else strings.connectionNotConfigured,
                            ok = driveConnected
                        )
                        HorizontalDivider()
                        TelemetryRow(
                            label = strings.lastCloudSyncLabel,
                            value = if (lastCloudSyncMs > 0L) DateTimeUtils.formatDateTime(lastCloudSyncMs, language) else strings.neverSynced,
                            ok = lastCloudSyncMs > 0L
                        )
                        HorizontalDivider()
                        TelemetryRow(
                            label = strings.lastSuccessfulBackupLabel,
                            value = if (settings.driveLastBackupTime > 0L) DateTimeUtils.formatDateTime(settings.driveLastBackupTime, language) else strings.neverSynced,
                            ok = settings.driveLastBackupTime > 0L && !settings.driveLastBackupStatus.startsWith("FAILED")
                        )
                        HorizontalDivider()
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            MetricChip(strings.totalBackupFilesLabel, "${completedBackups.size}", Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(8.dp))
                            MetricChip(strings.totalBackupSizeLabel, BackupHelper.formatFileSize(totalBackupSize), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            MetricChip(strings.pendingSync, "${syncSummary.pendingCount}", Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(8.dp))
                            MetricChip(strings.failedSync, "${syncSummary.failedCount}", Modifier.weight(1f), isError = syncSummary.failedCount > 0)
                        }
                        HorizontalDivider()
                        TelemetryRow(
                            label = strings.nextScheduledBackupLabel,
                            value = if (nextScheduledBackupMs != null) DateTimeUtils.formatDateTime(nextScheduledBackupMs, language) else strings.connectionNotConfigured,
                            ok = nextScheduledBackupMs != null
                        )
                    }
                }
            }

            // Primary Functional Action Buttons
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    ) {
                        val driveConnected = settings.driveConnectedEmail.isNotBlank()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { onManualBackupNow(launchConsent) },
                                enabled = driveConnected && !isBackingUp,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.weight(1f).testTag("dash_backup_now")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.backupNow, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    onRefreshBackups(launchConsent)
                                    showRestoreSelectorDialog = true
                                },
                                enabled = driveConnected && !isBackingUp,
                                modifier = Modifier.weight(1f).testTag("dash_restore_backup")
                            ) {
                                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.restoreBackup, maxLines = 1)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald),
                                modifier = Modifier.weight(1f).testTag("dash_sync_now")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.syncNow, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { showHistoryDialog = true },
                                modifier = Modifier.weight(1f).testTag("dash_view_history")
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.backupHistoryTitle, maxLines = 1)
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onTestCloudConnection(launchConsent) },
                                enabled = !isTestingConnection,
                                modifier = Modifier.weight(1f).testTag("dash_test_cloud")
                            ) {
                                Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.testCloudConnection, maxLines = 1)
                            }
                            if (driveConnected) {
                                OutlinedButton(
                                    onClick = onDisconnectDrive,
                                    modifier = Modifier.weight(1f).testTag("dash_disconnect_drive")
                                ) {
                                    Icon(Icons.Default.CloudOff, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.disconnectGoogleDrive, color = ExpenseCoral, maxLines = 1)
                                }
                            } else if (activity != null) {
                                Button(
                                    onClick = { onConnectDrive(activity, launchConsent) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(strings.connectGoogleDrive, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Firebase Cloud Connection Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    ) {
                        val fbConnected = settings.firebaseUid.isNotBlank()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Firebase Firestore Cloud", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(
                                text = if (fbConnected) strings.connectionConnected else strings.connectionNotConfigured,
                                color = if (fbConnected) ProfitEmerald else DueAmber,
                                background = if (fbConnected) ProfitEmeraldSoft else DueAmberSoft
                            )
                        }
                        if (fbConnected) {
                            Text(
                                text = "${settings.firebaseConnectedEmail} (${settings.firebaseUid.take(10)}...)",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (settings.firebaseLastSyncStatus.isNotBlank()) {
                                Text(settings.firebaseLastSyncStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            OutlinedButton(onClick = onDisconnectFirebase, modifier = Modifier.fillMaxWidth()) {
                                Text(strings.disconnectFirebase, color = ExpenseCoral)
                            }
                        } else if (activity != null) {
                            Button(
                                onClick = { onConnectFirebase(activity) },
                                enabled = !isTestingConnection,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.fillMaxWidth().testTag("dash_connect_firebase")
                            ) {
                                Text(strings.connectFirebase)
                            }
                        }
                    }
                }
            }

            // Cross-Device Recovery Key Vault Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.recoveryKeyTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(strings.recoveryKeySubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (settings.backupKeyFingerprint.isNotBlank()) {
                            Surface(color = ProfitEmeraldSoft, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = "AES-256 Key FP: ${settings.backupKeyFingerprint}" +
                                        if (settings.driveBackupPassphrase.isNotBlank()) " · Passphrase Active" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ProfitEmerald,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Button(
                            onClick = {
                                adminActionTitle = strings.recoveryKeyTitle
                                adminActionMessage = strings.adminVerifyMsg
                                pendingAdminAction = { showKeyVaultDialog = true }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier.fillMaxWidth().testTag("dash_open_key_vault")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.recoveryKeyTitle)
                        }
                    }
                }
            }
        }
    }

    // Restore Version Selector Dialog
    if (showRestoreSelectorDialog) {
        AlertDialog(
            onDismissRequest = { showRestoreSelectorDialog = false },
            title = { Text(strings.restoreBackup, fontWeight = FontWeight.Bold) },
            text = {
                if (completedBackups.isEmpty()) {
                    Text(strings.noDataYet)
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(completedBackups, key = { it.uuid }) { rec ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rec.tier} · ${rec.format} · ${BackupHelper.formatFileSize(rec.fileSizeBytes)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(DateTimeUtils.formatDateTime(rec.createdAt, language), style = MaterialTheme.typography.labelSmall)
                                    if (rec.sha256Checksum.isNotBlank()) {
                                        Text("SHA-256: ${rec.sha256Checksum.take(14)}...", style = MaterialTheme.typography.labelSmall, color = ProfitEmerald)
                                    }
                                }
                                Button(
                                    onClick = {
                                        showRestoreSelectorDialog = false
                                        onPrepareRestore(rec, "", launchConsent)
                                    },
                                    enabled = !isBackingUp && rec.driveFileId.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                                ) { Text(strings.restoreFromDrive) }
                            }
                            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRestoreSelectorDialog = false }) { Text(strings.close) }
            }
        )
    }

    // Full History Dialog (Pin/Protect + Safe Delete with Admin Authorization)
    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(strings.backupHistoryTitle, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { onRefreshBackups(launchConsent) }) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.retry, tint = PrimaryBlue)
                    }
                }
            },
            text = {
                if (driveBackups.isEmpty()) {
                    Text(strings.noDataYet)
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(driveBackups, key = { it.uuid }) { rec ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rec.tier} · ${rec.format} · ${BackupHelper.formatFileSize(rec.fileSizeBytes)}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(DateTimeUtils.formatDateTime(rec.createdAt, language), style = MaterialTheme.typography.labelSmall)
                                    if (rec.isProtected) {
                                        Text(strings.backupProtectedPin, style = MaterialTheme.typography.labelSmall, color = ProfitEmerald, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                IconButton(onClick = { onToggleBackupProtected(rec) }) {
                                    Icon(
                                        imageVector = if (rec.isProtected) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = strings.backupProtectedPin,
                                        tint = if (rec.isProtected) ProfitEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        adminActionTitle = strings.delete
                                        adminActionMessage = "${rec.fileName}\n${strings.adminVerifyMsg}"
                                        pendingAdminAction = { onDeleteBackup(rec, launchConsent) }
                                    },
                                    enabled = !rec.isProtected && !isBackingUp
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = strings.delete,
                                        tint = if (rec.isProtected) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f) else ExpenseCoral
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text(strings.close) }
            }
        )
    }

    // Two-Step Prepared Restore Confirmation Dialog (with Newer Data Warning + Admin Confirmation)
    val prepared = preparedRestore
    if (prepared != null) {
        var requireAdminConfirm by remember(prepared) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = onCancelPreparedRestore,
            icon = {
                Icon(
                    imageVector = if (prepared.inspection.newerLocalRecordsCount > 0) Icons.Default.Warning else Icons.Default.VerifiedUser,
                    contentDescription = null,
                    tint = if (prepared.inspection.newerLocalRecordsCount > 0) ExpenseCoral else ProfitEmerald
                )
            },
            title = {
                Text(
                    text = if (prepared.inspection.newerLocalRecordsCount > 0) strings.newerRecordsWarningTitle else strings.restoreBackup,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(prepared.record.fileName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    Text("Products: ${prepared.inspection.productsCount}, Sales: ${prepared.inspection.salesCount}, Customers: ${prepared.inspection.customersCount}, Expenses: ${prepared.inspection.expensesCount}", style = MaterialTheme.typography.bodySmall)
                    if (prepared.inspection.newerLocalRecordsCount > 0) {
                        Surface(color = ExpenseCoralSoft, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "${strings.newerRecordsWarningBody} (${prepared.inspection.newerLocalRecordsCount} newer local records)",
                                style = MaterialTheme.typography.bodySmall,
                                color = ExpenseCoral,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    } else {
                        Text("SHA-256 & AES-GCM verified. A local safety backup will be created before restoring.", style = MaterialTheme.typography.labelSmall, color = ProfitEmerald)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { requireAdminConfirm = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (prepared.inspection.newerLocalRecordsCount > 0) ExpenseCoral else PrimaryBlue
                    )
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = onCancelPreparedRestore) { Text(strings.cancel) }
            }
        )

        if (requireAdminConfirm) {
            AdminAuthorizationDialog(
                title = strings.adminVerifyTitle,
                message = strings.adminVerifyMsg,
                users = users,
                currentUser = currentUser,
                onAuthorized = {
                    requireAdminConfirm = false
                    onCommitPreparedRestore()
                },
                onDismiss = { requireAdminConfirm = false }
            )
        }
    }

    // Recovery Key Manager Dialog
    if (showKeyVaultDialog) {
        var passphrase by remember { mutableStateOf(settings.driveBackupPassphrase) }
        var statusMsg by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showKeyVaultDialog = false },
            title = { Text(strings.recoveryKeyTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(340.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(strings.recoveryKeySubtitle, style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(strings.backupPassphraseOptional) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onSaveRecoveryPassphrase(passphrase, settings.firebaseUid.isNotBlank()) { msg ->
                                statusMsg = msg
                            }
                        },
                        enabled = passphrase.length >= 6,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.syncKeyVaultCloud) }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                onExportRecoveryKeyJson(passphrase)
                                    .onSuccess { bundleJson ->
                                        val f = File(context.filesDir, "backups/mr_shop_recovery_key.json").apply {
                                            parentFile?.mkdirs()
                                            writeText(bundleJson, Charsets.UTF_8)
                                        }
                                        PdfAndExportHelper.shareFile(context, f, "application/json")
                                        statusMsg = "Recovery key bundle exported"
                                    }
                                    .onFailure { statusMsg = it.message }
                            }
                        },
                        enabled = passphrase.length >= 6,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportRecoveryKey)
                    }

                    OutlinedButton(
                        onClick = { keyFilePicker.launch("application/json") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(strings.importRecoveryKey) }

                    if (settings.firebaseUid.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onRecoverKeyFromFirebase(passphrase) { res ->
                                    statusMsg = res.fold({ it }, { it.message })
                                }
                            },
                            enabled = passphrase.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(strings.recoverKeyFromCloud) }
                    }

                    statusMsg?.takeIf { it.isNotBlank() }?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = PrimaryBlue)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showKeyVaultDialog = false }) { Text(strings.close) }
            }
        )
    }

    importedKeyBundleJson?.let { bundleJson ->
        var importPass by remember { mutableStateOf("") }
        var importErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { importedKeyBundleJson = null },
            title = { Text(strings.importRecoveryKey, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importPass,
                        onValueChange = { importPass = it; importErr = null },
                        label = { Text(strings.backupPassphraseOptional) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    importErr?.takeIf { it.isNotBlank() }?.let { msg ->
                        Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportRecoveryKeyJson(bundleJson, importPass) { res ->
                            res.onSuccess { msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                importedKeyBundleJson = null
                            }.onFailure { importErr = it.message }
                        }
                    },
                    enabled = importPass.isNotBlank()
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { importedKeyBundleJson = null }) { Text(strings.cancel) }
            }
        )
    }

    val adminAction = pendingAdminAction
    if (adminAction != null) {
        AdminAuthorizationDialog(
            title = adminActionTitle,
            message = adminActionMessage,
            users = users,
            currentUser = currentUser,
            onAuthorized = {
                pendingAdminAction = null
                adminAction()
            },
            onDismiss = { pendingAdminAction = null }
        )
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, ok: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (ok) ProfitEmerald else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MetricChip(label: String, value: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    Surface(
        color = if (isError) ExpenseCoralSoft else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = if (isError) ExpenseCoral else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BrandYellowSoftCompat() = com.example.ui.theme.BrandYellowSoft
