package com.example.ui.profile

import android.app.Activity
import android.app.PendingIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.entities.DriveBackupRecordEntity
import com.example.sync.drive.BackupProgressState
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
import com.example.utils.ShopSettingsState

@Composable
fun DriveBackupCard(
    settings: ShopSettingsState,
    driveBackups: List<DriveBackupRecordEntity>,
    isBackingUp: Boolean,
    driveProgress: BackupProgressState,
    driveActionMessage: String?,
    onConnectDrive: (Activity, (PendingIntent) -> Unit) -> Unit,
    onConsentResult: (Activity, android.content.Intent?) -> Unit,
    onDisconnectDrive: () -> Unit,
    onSaveDriveSettings: (Boolean, String, String) -> Unit,
    onManualBackupNow: ((PendingIntent) -> Unit) -> Unit,
    onRefreshDriveBackups: ((PendingIntent) -> Unit) -> Unit,
    onPrepareRestore: (DriveBackupRecordEntity, String, (PendingIntent) -> Unit) -> Unit,
    onOpenBackupDashboard: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current

    var showConfigDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    var pendingRestoreRecord by remember { mutableStateOf<DriveBackupRecordEntity?>(null) }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (activity != null) {
            onConsentResult(activity, res.data)
        }
    }

    val launchConsent: (PendingIntent) -> Unit = { pi ->
        consentLauncher.launch(IntentSenderRequest.Builder(pi).build())
    }

    val isConnected = settings.driveConnectedEmail.isNotBlank()

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (isConnected) Icons.Default.CloudDone else Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = if (isConnected) ProfitEmerald else PrimaryBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.googleDriveBackupTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusPill(
                    text = if (isConnected) strings.connectionConnected else strings.connectionNotConfigured,
                    color = if (isConnected) ProfitEmerald else DueAmber,
                    background = if (isConnected) ProfitEmeraldSoft else DueAmberSoft
                )
            }

            if (isConnected) {
                Text(
                    text = "${strings.driveConnectedAs}: ${settings.driveConnectedEmail}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(color = PrimaryBlueContainer, shape = RoundedCornerShape(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.driveFolderLabel, style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                        }
                    }
                    Surface(color = ProfitEmeraldSoft, shape = RoundedCornerShape(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = ProfitEmerald, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            val fpSuffix = if (settings.backupKeyFingerprint.isNotBlank()) " · ${settings.backupKeyFingerprint.take(6)}" else ""
                            Text("AES-256 · ${settings.driveBackupFormat}$fpSuffix", style = MaterialTheme.typography.labelSmall, color = ProfitEmerald)
                        }
                    }
                }

                if (settings.driveQuotaLimitBytes > 0L) {
                    val ratio = (settings.driveQuotaUsedBytes.toFloat() / settings.driveQuotaLimitBytes.toFloat())
                        .coerceIn(0f, 1f)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(strings.driveStorageUsage, style = MaterialTheme.typography.labelSmall)
                            Text(
                                "${BackupHelper.formatFileSize(settings.driveQuotaUsedBytes)} / ${BackupHelper.formatFileSize(settings.driveQuotaLimitBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = if (ratio > 0.9f) ExpenseCoral else PrimaryBlue
                        )
                    }
                }

                // Latest backup date, file size & status summary
                val lastDateText = if (settings.driveLastBackupTime > 0L) {
                    DateTimeUtils.formatDateTime(settings.driveLastBackupTime, language)
                } else strings.neverSynced
                val lastSizeText = if (settings.driveLastBackupSizeBytes > 0L) {
                    BackupHelper.formatFileSize(settings.driveLastBackupSizeBytes)
                } else "—"
                val lastStatusText = settings.driveLastBackupStatus.ifBlank { strings.neverSynced }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            "${strings.backupDateLabel}: $lastDateText",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "${strings.backupSizeLabel}: $lastSizeText",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text(
                                "${strings.backupStatusLabel}: $lastStatusText",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (lastStatusText.startsWith("FAILED") || lastStatusText.startsWith("AUTH")) {
                                    ExpenseCoral
                                } else ProfitEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (driveProgress.active) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(driveProgress.stepLabel, style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                        LinearProgressIndicator(
                            progress = { driveProgress.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = PrimaryBlue
                        )
                    }
                }

                if (!driveActionMessage.isNullOrBlank()) {
                    Text(
                        text = driveActionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = PrimaryBlue
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { onManualBackupNow(launchConsent) },
                        enabled = !isBackingUp,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("drive_backup_now_button")
                    ) {
                        if (isBackingUp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.backingUpNow, maxLines = 1)
                        } else {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.manualBackupNow, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = { showHistoryDialog = true },
                        modifier = Modifier.testTag("drive_history_button")
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("${driveBackups.size}")
                    }

                    IconButton(
                        onClick = { showConfigDialog = true },
                        modifier = Modifier.testTag("drive_settings_button")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = strings.googleDriveBackupTitle, tint = PrimaryBlue)
                    }
                }
            } else {
                Text(
                    text = strings.driveNotConnected,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = strings.retentionPolicyNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!driveActionMessage.isNullOrBlank()) {
                    Text(
                        text = driveActionMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ExpenseCoral
                    )
                }
                Button(
                    onClick = {
                        if (activity != null) {
                            onConnectDrive(activity, launchConsent)
                        }
                    },
                    enabled = !isBackingUp && activity != null,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connect_google_drive_button")
                ) {
                    if (isBackingUp) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(strings.connectGoogleDrive)
                }
            }

            OutlinedButton(
                onClick = onOpenBackupDashboard,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_backup_dashboard_button")
            ) {
                Icon(Icons.Default.Dashboard, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryBlue)
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.openBackupDashboard, color = PrimaryBlue, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (showConfigDialog) {
        var autoEnabled by remember { mutableStateOf(settings.driveAutoBackupEnabled) }
        var selectedFormat by remember { mutableStateOf(settings.driveBackupFormat) }
        var passphrase by remember { mutableStateOf(settings.driveBackupPassphrase) }

        AlertDialog(
            onDismissRequest = { showConfigDialog = false },
            title = { Text(strings.googleDriveBackupTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.autoBackupLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(strings.autoBackupScheduleNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = autoEnabled,
                            onCheckedChange = { autoEnabled = it },
                            modifier = Modifier.testTag("drive_auto_backup_switch")
                        )
                    }

                    HorizontalDivider()

                    Text(strings.backupFormatLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("JSON", "ZIP", "BOTH").forEach { fmt ->
                            FilterChip(
                                selected = selectedFormat == fmt,
                                onClick = { selectedFormat = fmt },
                                label = { Text(if (fmt == "BOTH") "JSON + ZIP" else fmt) },
                                modifier = Modifier.testTag("drive_format_${fmt.lowercase()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(strings.backupPassphraseOptional) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = strings.retentionPolicyNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveDriveSettings(autoEnabled, selectedFormat, passphrase)
                        showConfigDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.save) }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            onDisconnectDrive()
                            showConfigDialog = false
                        }
                    ) { Text(strings.disconnectGoogleDrive, color = ExpenseCoral) }
                    TextButton(onClick = { showConfigDialog = false }) { Text(strings.cancel) }
                }
            }
        )
    }

    if (showHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.backupHistoryTitle, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { onRefreshDriveBackups(launchConsent) }) {
                        Icon(Icons.Default.Refresh, contentDescription = strings.retry, tint = PrimaryBlue)
                    }
                }
            },
            text = {
                if (driveBackups.isEmpty()) {
                    Text(strings.noDataYet, style = MaterialTheme.typography.bodyMedium)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(340.dp)
                    ) {
                        items(driveBackups, key = { it.uuid }) { rec ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${rec.tier} · ${rec.format} · ${BackupHelper.formatFileSize(rec.fileSizeBytes)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = DateTimeUtils.formatDateTime(rec.createdAt, language),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = rec.fileName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                    if (rec.errorMessage.isNotBlank()) {
                                        Text(
                                            text = rec.errorMessage,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ExpenseCoral
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val isOk = rec.status == "COMPLETED" || rec.status == "RESTORED"
                                    StatusPill(
                                        text = rec.status,
                                        color = if (isOk) ProfitEmerald else ExpenseCoral,
                                        background = if (isOk) ProfitEmeraldSoft else ExpenseCoralSoft
                                    )
                                    if (isOk && rec.driveFileId.isNotBlank()) {
                                        TextButton(
                                            onClick = { pendingRestoreRecord = rec },
                                            enabled = !isBackingUp
                                        ) {
                                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.restoreFromDrive, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text(strings.close) }
            }
        )
    }

    val recordToRestore = pendingRestoreRecord
    if (recordToRestore != null) {
        AlertDialog(
            onDismissRequest = { pendingRestoreRecord = null },
            title = { Text(strings.restoreBackup, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${recordToRestore.fileName}\n${DateTimeUtils.formatDateTime(recordToRestore.createdAt, language)} (${BackupHelper.formatFileSize(recordToRestore.fileSizeBytes)})"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPrepareRestore(recordToRestore, "", launchConsent)
                        pendingRestoreRecord = null
                        showHistoryDialog = false
                        onOpenBackupDashboard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreRecord = null }) { Text(strings.cancel) }
            }
        )
    }
}
