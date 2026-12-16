package com.example.ui.profile

import android.app.Activity
import android.app.PendingIntent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.BiometricAuthHelper
import com.example.auth.BiometricOutcome
import com.example.data.entities.DriveBackupRecordEntity
import com.example.data.entities.SyncQueueEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.AppPermission
import com.example.domain.models.SyncSummary
import com.example.domain.models.UserRole
import com.example.sync.api.PingResult
import com.example.sync.drive.BackupProgressState
import com.example.sync.drive.PreparedRestorePayload
import com.example.sync.firebase.DeviceRegistrationCloud
import com.example.sync.firebase.ShopAccessInviteCloud
import com.example.ui.auth.ForgotPinViaGmailDialog
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.ui.theme.ThemeMode
import com.example.utils.AppLanguage
import com.example.utils.BackupHelper
import com.example.utils.DateTimeUtils
import com.example.utils.ImageCompressionHelper
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.PasswordHasher
import com.example.utils.PdfAndExportHelper
import com.example.utils.ShopSettingsState
import kotlinx.coroutines.launch

@Composable
fun ProfileSettingsScreen(
    user: UserEntity,
    users: List<UserEntity>,
    settings: ShopSettingsState,
    syncSummary: SyncSummary,
    syncQueue: List<SyncQueueEntity>,
    driveBackups: List<DriveBackupRecordEntity>,
    isOnline: Boolean,
    isTestingConnection: Boolean,
    connectionResult: PingResult?,
    isBackingUpToDrive: Boolean,
    driveProgress: BackupProgressState,
    driveActionMessage: String?,
    cloudTestMessage: String?,
    preparedRestore: PreparedRestorePayload?,
    nextScheduledBackupMs: Long?,
    repository: ShopRepository,
    canConfigureSheets: Boolean,
    canManageUsers: Boolean,
    canBackupRestore: Boolean,
    canChangeSettings: Boolean,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSaveAndTestSheets: (String, String) -> Unit,
    onDisconnectSheets: () -> Unit,
    onSyncNow: () -> Unit,
    onConnectFirebase: (Activity) -> Unit,
    onDisconnectFirebase: () -> Unit,
    onConnectDrive: (Activity, (PendingIntent) -> Unit) -> Unit,
    onDriveConsentResult: (Activity, android.content.Intent?) -> Unit,
    onDisconnectDrive: () -> Unit,
    onSaveDriveSettings: (Boolean, String, String) -> Unit,
    onManualDriveBackup: ((PendingIntent) -> Unit) -> Unit,
    onRefreshDriveBackups: ((PendingIntent) -> Unit) -> Unit,
    onPrepareRestoreDriveBackup: (DriveBackupRecordEntity, String, (PendingIntent) -> Unit) -> Unit,
    onCommitPreparedRestore: () -> Unit,
    onCancelPreparedRestore: () -> Unit,
    onTestCloudConnection: ((PendingIntent) -> Unit) -> Unit,
    onToggleBackupProtected: (DriveBackupRecordEntity) -> Unit,
    onDeleteDriveBackup: (DriveBackupRecordEntity, (PendingIntent) -> Unit) -> Unit,
    onSaveRecoveryPassphrase: (String, Boolean, (String) -> Unit) -> Unit,
    onExportRecoveryKeyJson: suspend (String) -> Result<String>,
    onImportRecoveryKeyJson: (String, String, (Result<String>) -> Unit) -> Unit,
    onRecoverKeyFromFirebase: (String, (Result<String>) -> Unit) -> Unit,
    onSetCurrentUserBiometric: (Boolean, (Result<Unit>) -> Unit) -> Unit,
    onUpdateSecurityPreferences: (Boolean, Boolean, Long) -> Unit,
    onSetUserPin: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onChangeOwnPin: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onVerifyEmailForForgotPin: (Activity, String, (Result<String>) -> Unit) -> Unit = { _, _, _ -> },
    onResetPinAfterEmailVerification: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onRevokeUserSessions: (String, (Result<Unit>) -> Unit) -> Unit,
    onChangeOwnPassword: (String, String, (Boolean) -> Unit) -> Unit,
    unreadNotices: Int = 0,
    onNoticesClick: (() -> Unit)? = null,
    isAdminCloudOwner: Boolean = false,
    currentDeviceId: String = "",
    ownerStaffInvites: List<ShopAccessInviteCloud> = emptyList(),
    ownerDevices: List<DeviceRegistrationCloud> = emptyList(),
    onInviteOrApproveStaff: (String, String, UserRole, Set<AppPermission>, String, String, (Result<ShopAccessInviteCloud>) -> Unit) -> Unit = { _, _, _, _, _, _, _ -> },
    onChangeStaffGmail: (ShopAccessInviteCloud, String, String, UserRole, Set<AppPermission>, String, String, (Result<ShopAccessInviteCloud>) -> Unit) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onUpdateStaffPin: (ShopAccessInviteCloud, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onRemoveStaffAccess: (ShopAccessInviteCloud, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onUpdateCloudDeviceStatus: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onRenameCloudDevice: (String, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onRemoveCloudDevice: (String, (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onSignOutCloudAndLogout: () -> Unit = {},
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var showBackupDashboard by rememberSaveable { mutableStateOf(false) }

    if (showBackupDashboard && canBackupRestore) {
        BackupDashboardScreen(
            currentUser = user,
            users = users,
            settings = settings,
            syncSummary = syncSummary,
            driveBackups = driveBackups,
            isOnline = isOnline,
            isBackingUp = isBackingUpToDrive,
            isTestingConnection = isTestingConnection,
            driveProgress = driveProgress,
            driveActionMessage = driveActionMessage,
            cloudTestMessage = cloudTestMessage,
            preparedRestore = preparedRestore,
            nextScheduledBackupMs = nextScheduledBackupMs,
            onConnectFirebase = onConnectFirebase,
            onDisconnectFirebase = onDisconnectFirebase,
            onConnectDrive = onConnectDrive,
            onDriveConsentResult = onDriveConsentResult,
            onDisconnectDrive = onDisconnectDrive,
            onManualBackupNow = onManualDriveBackup,
            onRefreshBackups = onRefreshDriveBackups,
            onPrepareRestore = onPrepareRestoreDriveBackup,
            onCommitPreparedRestore = onCommitPreparedRestore,
            onCancelPreparedRestore = onCancelPreparedRestore,
            onSyncNow = onSyncNow,
            onTestCloudConnection = onTestCloudConnection,
            onToggleBackupProtected = onToggleBackupProtected,
            onDeleteBackup = onDeleteDriveBackup,
            onSaveRecoveryPassphrase = onSaveRecoveryPassphrase,
            onExportRecoveryKeyJson = onExportRecoveryKeyJson,
            onImportRecoveryKeyJson = onImportRecoveryKeyJson,
            onRecoverKeyFromFirebase = onRecoverKeyFromFirebase,
            onBack = { showBackupDashboard = false }
        )
        return
    }

    var showShopProfileDialog by remember { mutableStateOf(false) }
    var showSheetsDialog by remember { mutableStateOf(false) }
    var showSetupWizard by remember { mutableStateOf(false) }
    var showSyncHistory by remember { mutableStateOf(false) }
    var showUsersDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showStaffDeviceDialog by remember { mutableStateOf(false) }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val jsonText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                if (!jsonText.isNullOrBlank()) {
                    BackupHelper.createLocalSafetyBackup(context, repository.db)
                    BackupHelper.restoreFromJson(repository.db, jsonText)
                        .onSuccess { count ->
                            repository.reconcileLowStockAlerts(sendSystemNotifications = false)
                            Toast.makeText(context, "Restored $count records", Toast.LENGTH_LONG).show()
                        }
                        .onFailure { err ->
                            Toast.makeText(context, err.message ?: "Restore failed", Toast.LENGTH_LONG).show()
                        }
                }
            }
        }
    }

    val hardwareBiometricReady = remember { BiometricAuthHelper.canPrompt(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MrShopYellowHeader(
            title = strings.profileTitle,
            subtitle = settings.shopName,
            isOnline = isOnline,
            syncSummary = syncSummary,
            unreadNotices = unreadNotices,
            onToggleLanguage = {
                onSetLanguage(if (language == AppLanguage.BANGLA) AppLanguage.ENGLISH else AppLanguage.BANGLA)
            },
            onSyncClick = onSyncNow,
            onNoticesClick = onNoticesClick
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Current User Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        val shopLogoBitmap = remember(settings.shopLogoUri) {
                            ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, settings.shopLogoUri)?.asImageBitmap()
                        }
                        if (shopLogoBitmap != null) {
                            Image(
                                bitmap = shopLogoBitmap,
                                contentDescription = settings.shopName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                            )
                        } else if (settings.shopLogoUri.isNotBlank()) {
                            AsyncImage(
                                model = settings.shopLogoUri,
                                contentDescription = settings.shopName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_mr_shop_logo),
                                contentDescription = settings.shopName,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            StatusPill(
                                text = UserRole.fromName(user.role).displayTitle(language),
                                color = PrimaryBlue,
                                background = PrimaryBlueContainer
                            )
                        }
                        IconButton(
                            onClick = onLogout,
                            modifier = Modifier.testTag("logout_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = strings.logout, tint = ExpenseCoral)
                        }
                    }
                }
            }

            // Admin Staff Gmail & Device Management OR Staff Connected Shop Info
            if (isAdminCloudOwner) {
                val bn = language == AppLanguage.BANGLA
                val pendingCount = ownerStaffInvites.count { it.status == "PENDING" }
                val activeDeviceCount = ownerDevices.count { it.status == "ACTIVE" }
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Devices, contentDescription = null, tint = PrimaryBlue)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (bn) "স্টাফ জিমেইল ও ডিভাইস" else "Staff Gmail & Devices",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (pendingCount > 0) {
                                    StatusPill(
                                        text = if (bn) "$pendingCount অনুরোধ" else "$pendingCount Pending",
                                        color = DueAmber,
                                        background = DueAmberSoft
                                    )
                                } else if (settings.firebaseUid.isNotBlank()) {
                                    StatusPill(
                                        text = if (bn) "$activeDeviceCount ডিভাইস" else "$activeDeviceCount Active",
                                        color = ProfitEmerald,
                                        background = ProfitEmeraldSoft
                                    )
                                }
                            }
                            if (settings.firebaseUid.isNotBlank()) {
                                val displayCode = settings.shopCode.ifBlank { settings.firebaseUid.filter { it.isLetterOrDigit() }.uppercase().take(8) }
                                Surface(color = BrandYellowSoft, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = if (bn) {
                                            "অ্যাডমিন Gmail: ${settings.firebaseConnectedEmail}\nShop Code: $displayCode"
                                        } else {
                                            "Admin Gmail: ${settings.firebaseConnectedEmail}\nShop Code: $displayCode"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NavyInk,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = if (bn) {
                                        "ম্যানেজার/সেলসম্যানের ব্যক্তিগত জিমেইল অনুমোদন ও কানেক্টেড ডিভাইস নিয়ন্ত্রণ করুন।"
                                    } else {
                                        "Authorize Manager/Salesman personal Gmail accounts and manage connected devices."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { showStaffDeviceDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.fillMaxWidth().testTag("open_staff_device_manager_button")
                            ) {
                                Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (bn) "স্টাফ অ্যাক্সেস ও ডিভাইস ম্যানেজ করুন"
                                    else "Manage Staff Gmail & Devices"
                                )
                            }
                        }
                    }
                }
            } else if (settings.shopOwnerUid.isNotBlank() && settings.firebaseUid.isNotBlank()) {
                val bn = language == AppLanguage.BANGLA
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (bn) "যুক্ত দোকান (Admin Shop)" else "Connected Admin Shop",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill(
                                    text = settings.cloudDeviceStatus.ifBlank { "ACTIVE" },
                                    color = ProfitEmerald,
                                    background = ProfitEmeraldSoft
                                )
                            }
                            Text(
                                text = "${settings.shopName} (${settings.shopOwnerEmail})\n" +
                                    "${if (bn) "ডিভাইস" else "Device"}: ${settings.cloudDeviceName.ifBlank { "Android" }} • ${UserRole.fromName(user.role).displayTitle(language)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = onSignOutCloudAndLogout,
                                modifier = Modifier.fillMaxWidth().testTag("staff_switch_shop_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (bn) "অন্য দোকান / সাইন আউট" else "Switch Shop / Sign Out",
                                    color = ExpenseCoral
                                )
                            }
                        }
                    }
                }
            }

            // Sync Status Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(strings.googleSheetsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val connected = settings.appsScriptUrl.isNotBlank()
                            StatusPill(
                                text = if (connected) strings.connectionConnected else strings.connectionNotConfigured,
                                color = if (connected) ProfitEmerald else DueAmber,
                                background = if (connected) ProfitEmeraldSoft else DueAmberSoft
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${strings.pendingSync}: ${syncSummary.pendingCount}", style = MaterialTheme.typography.bodySmall)
                            Text("${strings.synced}: ${syncSummary.syncedCount}", style = MaterialTheme.typography.bodySmall, color = ProfitEmerald)
                            Text("${strings.failedSync}: ${syncSummary.failedCount}", style = MaterialTheme.typography.bodySmall, color = ExpenseCoral)
                        }
                        val lastSyncText = if (settings.lastSyncTimestamp > 0) {
                            DateTimeUtils.formatDateTime(settings.lastSyncTimestamp, language)
                        } else strings.neverSynced
                        Text("${strings.lastSync}: $lastSyncText", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        val hasSheetsError = settings.appsScriptUrl.isNotBlank() && (
                            settings.lastSyncMessage.contains("401") ||
                                settings.lastSyncMessage.contains("403") ||
                                settings.lastSyncMessage.contains("HTTP", ignoreCase = true) ||
                                settings.lastSyncMessage.contains("Anyone", ignoreCase = true) ||
                                settings.lastSyncMessage.contains("failed", ignoreCase = true)
                            )
                        if (hasSheetsError) {
                            Surface(
                                color = ExpenseCoralSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Text(
                                        text = settings.lastSyncMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ExpenseCoral,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = onDisconnectSheets) {
                                        Text(strings.disconnect, color = ExpenseCoral, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = onSyncNow,
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.syncNow)
                            }
                            OutlinedButton(
                                onClick = { showSyncHistory = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.syncHistory)
                            }
                        }
                    }
                }
            }

            // Google Drive Automatic Encrypted Backup & Cloud Dashboard Card
            if (canBackupRestore) {
                item {
                    DriveBackupCard(
                        settings = settings,
                        driveBackups = driveBackups,
                        isBackingUp = isBackingUpToDrive,
                        driveProgress = driveProgress,
                        driveActionMessage = driveActionMessage,
                        onConnectDrive = onConnectDrive,
                        onConsentResult = onDriveConsentResult,
                        onDisconnectDrive = onDisconnectDrive,
                        onSaveDriveSettings = onSaveDriveSettings,
                        onManualBackupNow = onManualDriveBackup,
                        onRefreshDriveBackups = onRefreshDriveBackups,
                        onPrepareRestore = onPrepareRestoreDriveBackup,
                        onOpenBackupDashboard = { showBackupDashboard = true }
                    )
                }
            }

            // Security, Biometrics & PIN Card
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.securitySettingsTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }

                        // Personal Fingerprint Sign-In Toggle
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.fingerprintLogin, style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(
                                checked = user.biometricEnabled,
                                enabled = hardwareBiometricReady && settings.globalBiometricEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (!wantEnable) {
                                        onSetCurrentUserBiometric(false) { res ->
                                            res.onSuccess {
                                                Toast.makeText(context, "Fingerprint sign-in disabled", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    } else if (activity != null) {
                                        BiometricAuthHelper.authenticate(
                                            activity = activity,
                                            title = strings.biometricEnrollTitle,
                                            subtitle = "${user.fullName} (@${user.username})",
                                            negativeButtonText = strings.cancel
                                        ) { outcome ->
                                            when (outcome) {
                                                BiometricOutcome.Success,
                                                BiometricOutcome.BiometricChangedInvalidated -> {
                                                    if (outcome == BiometricOutcome.BiometricChangedInvalidated) {
                                                        BiometricAuthHelper.recreateStrongKey()
                                                    }
                                                    onSetCurrentUserBiometric(true) { res ->
                                                        res.onSuccess {
                                                            Toast.makeText(context, "Fingerprint sign-in enabled", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                }
                                                is BiometricOutcome.CancelledOrFailed -> {
                                                    Toast.makeText(context, outcome.message, Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("user_biometric_switch")
                            )
                        }

                        // Configure Personal PIN
                        OutlinedButton(
                            onClick = { showPinSetupDialog = true },
                            enabled = settings.pinLoginEnabled,
                            modifier = Modifier.fillMaxWidth().testTag("setup_my_pin_button")
                        ) {
                            Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (user.pinHash.isNotBlank()) "${strings.setupPinTitle} (Active)" else strings.setupPinTitle
                            )
                        }

                        if (canChangeSettings) {
                            HorizontalDivider()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.enableBiometricGlobal, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = settings.globalBiometricEnabled,
                                    onCheckedChange = { enabled ->
                                        onUpdateSecurityPreferences(enabled, settings.pinLoginEnabled, settings.autoLockTimeoutSeconds)
                                    }
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.enablePinGlobal, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = settings.pinLoginEnabled,
                                    onCheckedChange = { pinEnabled ->
                                        onUpdateSecurityPreferences(settings.globalBiometricEnabled, pinEnabled, settings.autoLockTimeoutSeconds)
                                    }
                                )
                            }

                            Text(strings.autoLockTimeoutLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                listOf(
                                    60L to "1 min",
                                    300L to "5 min",
                                    900L to "15 min",
                                    0L to "Never"
                                ).forEach { (sec, label) ->
                                    FilterChip(
                                        selected = settings.autoLockTimeoutSeconds == sec,
                                        onClick = {
                                            onUpdateSecurityPreferences(settings.globalBiometricEnabled, settings.pinLoginEnabled, sec)
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Language & Theme Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Translate, contentDescription = null, tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = language == lang,
                                    onClick = { onSetLanguage(lang) },
                                    label = { Text(lang.displayName) }
                                )
                            }
                        }

                        HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Palette, contentDescription = null, tint = PrimaryBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.themeLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                ThemeMode.LIGHT to strings.themeLight,
                                ThemeMode.DARK to strings.themeDark,
                                ThemeMode.SYSTEM to strings.themeSystem
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Menu List
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column {
                        if (canChangeSettings) {
                            SettingsRow(Icons.Default.Store, strings.shopProfile) { showShopProfileDialog = true }
                            HorizontalDivider()
                        }
                        if (canConfigureSheets) {
                            SettingsRow(Icons.Default.CloudQueue, strings.googleSheetsTitle, tag = "settings_google_sheets") { showSheetsDialog = true }
                            HorizontalDivider()
                            SettingsRow(Icons.AutoMirrored.Filled.HelpOutline, strings.setupWizard) { showSetupWizard = true }
                            HorizontalDivider()
                        }
                        if (isAdminCloudOwner) {
                            SettingsRow(
                                Icons.Default.Devices,
                                if (language == AppLanguage.BANGLA) "স্টাফ জিমেইল ও ডিভাইস ম্যানেজমেন্ট" else "Staff Gmail & Devices",
                                tag = "menu_staff_device_management"
                            ) { showStaffDeviceDialog = true }
                            HorizontalDivider()
                        }
                        if (canManageUsers) {
                            SettingsRow(Icons.Default.Group, strings.userManagement) { showUsersDialog = true }
                            HorizontalDivider()
                        }
                        SettingsRow(Icons.Default.LockReset, strings.changePassword) { showChangePasswordDialog = true }
                        HorizontalDivider()
                        SettingsRow(Icons.Default.Notifications, strings.notificationsTitle) { showNotificationsDialog = true }
                        if (canBackupRestore) {
                            HorizontalDivider()
                            SettingsRow(Icons.Default.Backup, strings.backupNow) {
                                scope.launch {
                                    val file = BackupHelper.exportFullBackupJson(context, repository.db)
                                    PdfAndExportHelper.shareFile(context, file, "application/json")
                                }
                            }
                            HorizontalDivider()
                            SettingsRow(Icons.Default.Backup, strings.restoreBackup) {
                                restoreLauncher.launch("application/json")
                            }
                        }
                        HorizontalDivider()
                        SettingsRow(Icons.Default.Info, strings.aboutApp) { showAboutDialog = true }
                    }
                }
            }
        }
    }

    if (showPinSetupDialog) {
        var currentPinInput by remember { mutableStateOf("") }
        var pinInput by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf<String?>(null) }
        var showForgotPinFromSettings by remember { mutableStateOf(false) }

        if (showForgotPinFromSettings) {
            ForgotPinViaGmailDialog(
                targetUser = user,
                activity = activity,
                isOnline = isOnline,
                onVerifyGmail = onVerifyEmailForForgotPin,
                onResetPin = { targetUuid, newP, cb ->
                    onResetPinAfterEmailVerification(targetUuid, newP) { res ->
                        res.onSuccess {
                            Toast.makeText(context, "PIN updated", Toast.LENGTH_SHORT).show()
                            showPinSetupDialog = false
                        }
                        cb(res)
                    }
                },
                onDismiss = { showForgotPinFromSettings = false }
            )
        }

        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text(strings.changePinTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (user.pinHash.isNotBlank()) {
                        OutlinedTextField(
                            value = currentPinInput,
                            onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { currentPinInput = it; pinError = null } },
                            label = { Text(strings.currentPinLabel) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { pinInput = it; pinError = null } },
                        label = { Text(strings.pinCodeHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { confirmPin = it; pinError = null } },
                        label = { Text(strings.confirmPinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    pinError?.takeIf { it.isNotBlank() }?.let { msg ->
                        Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { showForgotPinFromSettings = true }) {
                        Text(strings.forgotPin)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        pinInput.length !in 6..8 -> pinError = strings.pinLengthError
                        pinInput != confirmPin -> pinError = strings.pinMismatchError
                        else -> onChangeOwnPin(currentPinInput, pinInput) { res ->
                            res.onSuccess {
                                Toast.makeText(context, "PIN updated", Toast.LENGTH_SHORT).show()
                                showPinSetupDialog = false
                            }.onFailure { err ->
                                pinError = if (err.message == "INVALID_CURRENT_PIN") strings.invalidCurrentPinError else err.message
                            }
                        }
                    }
                }) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showShopProfileDialog) {
        var shopName by remember { mutableStateOf(settings.shopName) }
        var ownerName by remember { mutableStateOf(settings.ownerName) }
        var address by remember { mutableStateOf(settings.shopAddress) }
        var phone by remember { mutableStateOf(settings.shopPhone) }
        var email by remember { mutableStateOf(settings.shopEmail) }
        var logoUri by remember { mutableStateOf(settings.shopLogoUri) }
        var facebookPageUrl by remember { mutableStateOf(settings.facebookPageUrl) }
        var footer by remember { mutableStateOf(settings.invoiceFooter) }
        var allowNegStock by remember { mutableStateOf(settings.allowNegativeStock) }

        val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                scope.launch {
                    ImageCompressionHelper.compressUriToLogoDataUrl(
                        context = context,
                        sourceUri = uri
                    ).onSuccess { dataUrl ->
                        logoUri = dataUrl
                    }.onFailure {
                        ImageCompressionHelper.compressAndStoreImage(
                            context = context,
                            sourceUri = uri,
                            subDir = "shop_media",
                            maxDimensionPx = 512,
                            jpegQuality = 80
                        ).onSuccess { compressedUri ->
                            logoUri = compressedUri
                        }.onFailure {
                            logoUri = uri.toString()
                        }
                    }
                }
            }
        }

        val dialogLogoBitmap = remember(logoUri) {
            ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, logoUri)?.asImageBitmap()
        }

        AlertDialog(
            onDismissRequest = { showShopProfileDialog = false },
            title = { Text(strings.shopProfile, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(450.dp).verticalScroll(rememberScrollState())
                ) {
                    Text(strings.shopLogoLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (dialogLogoBitmap != null) {
                            Image(
                                bitmap = dialogLogoBitmap,
                                contentDescription = strings.shopLogoLabel,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.drawable.img_mr_shop_logo),
                                contentDescription = strings.shopLogoLabel,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                        }
                        OutlinedButton(
                            onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f).testTag("pick_shop_logo_button")
                        ) {
                            Text(strings.pickImage, maxLines = 1)
                        }
                        if (logoUri.isNotBlank()) {
                            IconButton(
                                onClick = { logoUri = "" },
                                modifier = Modifier.testTag("remove_shop_logo_button")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = strings.removeLogoLabel, tint = ExpenseCoral)
                            }
                        }
                    }
                    OutlinedTextField(value = shopName, onValueChange = { shopName = it }, label = { Text(strings.shopName) }, singleLine = true)
                    OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text(strings.ownerName) }, singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.shopAddress) }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneNumber) }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text(strings.email) }, singleLine = true)
                    OutlinedTextField(
                        value = facebookPageUrl,
                        onValueChange = { facebookPageUrl = it },
                        label = { Text(strings.facebookPageUrlLabel) },
                        placeholder = { Text("https://facebook.com/yourshop") },
                        singleLine = true,
                        modifier = Modifier.testTag("shop_facebook_url_input")
                    )
                    OutlinedTextField(value = footer, onValueChange = { footer = it }, label = { Text(strings.invoiceFooter) })
                    if (UserRole.fromName(user.role) == UserRole.ADMINISTRATOR) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(strings.allowNegativeStock, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Switch(checked = allowNegStock, onCheckedChange = { allowNegStock = it })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        repository.saveShopProfileAndEnqueueSync(
                            actor = user,
                            shopName = shopName,
                            ownerName = ownerName,
                            shopAddress = address,
                            shopPhone = phone,
                            shopEmail = email,
                            shopLogoUri = logoUri,
                            facebookPageUrl = facebookPageUrl,
                            invoiceFooter = footer
                        )
                        if (UserRole.fromName(user.role) == UserRole.ADMINISTRATOR) {
                            repository.prefs.setAllowNegativeStock(allowNegStock)
                        }
                        showShopProfileDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showShopProfileDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showSheetsDialog) {
        var scriptUrl by remember { mutableStateOf(settings.appsScriptUrl) }
        var sheetId by remember { mutableStateOf(settings.spreadsheetId) }

        AlertDialog(
            onDismissRequest = { showSheetsDialog = false },
            title = { Text(strings.googleSheetsTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = sheetId,
                        onValueChange = { sheetId = it },
                        label = { Text(strings.spreadsheetId) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = scriptUrl,
                        onValueChange = { scriptUrl = it },
                        label = { Text(strings.appsScriptUrl) },
                        placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (isTestingConnection) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.syncing)
                        }
                    } else if (connectionResult != null) {
                        Surface(
                            color = if (connectionResult.success) ProfitEmeraldSoft else ExpenseCoralSoft,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = connectionResult.message + if (connectionResult.spreadsheetName.isNotBlank()) " (${connectionResult.spreadsheetName})" else "",
                                color = if (connectionResult.success) ProfitEmerald else ExpenseCoral,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onSaveAndTestSheets(scriptUrl, sheetId) },
                    enabled = scriptUrl.isNotBlank() && !isTestingConnection,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.testConnection) }
            },
            dismissButton = {
                Row {
                    if (settings.appsScriptUrl.isNotBlank()) {
                        TextButton(onClick = {
                            onDisconnectSheets()
                            showSheetsDialog = false
                        }) { Text(strings.disconnect, color = ExpenseCoral) }
                    }
                    TextButton(onClick = { showSheetsDialog = false }) { Text(strings.close) }
                }
            }
        )
    }

    if (showSetupWizard) {
        AlertDialog(
            onDismissRequest = { showSetupWizard = false },
            title = { Text(strings.setupWizard, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(360.dp).verticalScroll(rememberScrollState())
                ) {
                    val steps = listOf(
                        "1. Create a new Google Spreadsheet in Google Drive.",
                        "2. Open Extensions -> Apps Script.",
                        "3. Copy all files from the project's google-apps-script/ folder (Code.gs, Config.gs, Database.gs, SyncApi.gs, Reports.gs) into the Apps Script editor.",
                        "4. Click Deploy -> New deployment -> Web app.",
                        "5. Set 'Execute as: Me' and 'Who has access: Anyone' (or configure a shared secret token in Config.gs).",
                        "6. Copy the generated /exec Web App URL.",
                        "7. Paste the /exec URL into Profile -> Google Sheets Connection and tap Test Connection. All 15 tabs will be initialized automatically."
                    )
                    steps.forEach { step ->
                        Surface(color = BrandYellowSoft, shape = RoundedCornerShape(8.dp)) {
                            Text(step, style = MaterialTheme.typography.bodySmall, color = NavyInk, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSetupWizard = false }) { Text(strings.close) } }
        )
    }

    if (showSyncHistory) {
        AlertDialog(
            onDismissRequest = { showSyncHistory = false },
            title = { Text(strings.syncHistory, fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(syncQueue, key = { it.id }) { ev ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${ev.entityType} (${ev.operation})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(DateTimeUtils.formatDateTime(ev.updatedAt, language), style = MaterialTheme.typography.labelSmall)
                                if (ev.lastError.isNotBlank()) {
                                    Text(ev.lastError, style = MaterialTheme.typography.labelSmall, color = ExpenseCoral)
                                }
                            }
                            val (col, bg) = when (ev.status) {
                                "SYNCED" -> ProfitEmerald to ProfitEmeraldSoft
                                "FAILED" -> ExpenseCoral to ExpenseCoralSoft
                                else -> DueAmber to DueAmberSoft
                            }
                            StatusPill(ev.status, col, bg)
                        }
                        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSyncHistory = false }) { Text(strings.close) } }
        )
    }

    if (showUsersDialog) {
        UserManagementDialog(
            actor = user,
            users = users,
            repository = repository,
            onSetUserPin = onSetUserPin,
            onRevokeUserSessions = onRevokeUserSessions,
            onDismiss = { showUsersDialog = false }
        )
    }

    if (showChangePasswordDialog) {
        val isGoogleAccount = user.username.contains("@") && settings.firebaseUid.isNotBlank()
        var curPass by remember { mutableStateOf("") }
        var newPass by remember { mutableStateOf("") }
        var confPass by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePasswordDialog = false },
            title = { Text(strings.changePassword, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isGoogleAccount) {
                        OutlinedTextField(value = curPass, onValueChange = { curPass = it; err = null }, label = { Text(strings.currentPassword) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    } else {
                        Text(
                            text = if (language == AppLanguage.BANGLA) {
                                "Google অ্যাকাউন্টের জন্য অফলাইন ব্যাকআপ পাসওয়ার্ড সেট/আপডেট করুন।"
                            } else {
                                "Set or update an offline fallback password for this Google account."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(value = newPass, onValueChange = { newPass = it; err = null }, label = { Text(strings.newPassword) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    OutlinedTextField(value = confPass, onValueChange = { confPass = it; err = null }, label = { Text(strings.confirmPassword) }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    err?.let { msg -> Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when {
                        newPass.length < 8 -> err = strings.passwordTooShort
                        newPass != confPass -> err = strings.passwordMismatch
                        else -> onChangeOwnPassword(curPass, newPass) { ok ->
                            if (ok) showChangePasswordDialog = false else err = strings.invalidCredentials
                        }
                    }
                }) { Text(strings.updatePassword) }
            },
            dismissButton = { TextButton(onClick = { showChangePasswordDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showStaffDeviceDialog && isAdminCloudOwner) {
        StaffAndDeviceManagementDialog(
            settings = settings,
            currentDeviceId = currentDeviceId,
            invites = ownerStaffInvites,
            devices = ownerDevices,
            activity = activity,
            onConnectAdminGoogle = onConnectFirebase,
            onInviteOrUpdateStaff = onInviteOrApproveStaff,
            onChangeStaffGmail = onChangeStaffGmail,
            onUpdateStaffPin = onUpdateStaffPin,
            onRemoveStaff = onRemoveStaffAccess,
            onUpdateDeviceStatus = onUpdateCloudDeviceStatus,
            onRenameDevice = onRenameCloudDevice,
            onRemoveDevice = onRemoveDevice@{ id, cb -> onRemoveCloudDevice(id, cb) },
            onDismiss = { showStaffDeviceDialog = false }
        )
    }

    if (showNotificationsDialog) {
        var lowStock by remember(settings.notifyLowStock) { mutableStateOf(settings.notifyLowStock) }
        var newSale by remember(settings.notifyNewSale) { mutableStateOf(settings.notifyNewSale) }
        var syncStatus by remember(settings.notifySyncStatus) { mutableStateOf(settings.notifySyncStatus) }
        var dueAlert by remember(settings.notifyDueAlert) { mutableStateOf(settings.notifyDueAlert) }
        var minThresholdText by remember(settings.defaultMinStockThreshold) {
            mutableStateOf(settings.defaultMinStockThreshold.coerceAtLeast(1).toString())
        }
        var useGlobalThreshold by remember(settings.useGlobalMinStockThreshold) {
            mutableStateOf(settings.useGlobalMinStockThreshold)
        }

        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text(strings.notificationsTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    NotifToggleRow(strings.lowStockProducts, lowStock) { lowStock = it }
                    NotifToggleRow(strings.newSale, newSale) { newSale = it }
                    NotifToggleRow(strings.syncHistory, syncStatus) { syncStatus = it }
                    NotifToggleRow(strings.customerDue, dueAlert) { dueAlert = it }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = strings.thresholdSettingsTitle,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                    OutlinedTextField(
                        value = minThresholdText,
                        onValueChange = { input -> minThresholdText = input.filter(Char::isDigit).take(4) },
                        label = { Text(strings.defaultMinThresholdLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_min_threshold_input")
                    )
                    NotifToggleRow(strings.useGlobalThresholdLabel, useGlobalThreshold) {
                        useGlobalThreshold = it
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val threshold = (minThresholdText.toIntOrNull() ?: settings.defaultMinStockThreshold).coerceIn(1, 9999)
                    scope.launch {
                        repository.prefs.setNotificationPreferences(lowStock, newSale, syncStatus, dueAlert)
                        repository.updateInventoryThresholdSettings(
                            actor = user,
                            defaultThreshold = threshold,
                            useGlobalThreshold = useGlobalThreshold,
                            notifyLowStock = lowStock,
                            applyToAllProducts = false
                        )
                        Toast.makeText(context, strings.thresholdUpdatedMsg, Toast.LENGTH_SHORT).show()
                        showNotificationsDialog = false
                    }
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showNotificationsDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(strings.appName, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MR Shop v1.9.7 — Offline-First Electronics Retail & Wholesale Management")
                    Text(
                        "Security & Cloud Architecture:\n" +
                            "• Local Room SQLite persistence with atomic transactions.\n" +
                            "• PBKDF2WithHmacSHA256 salted password & PIN hashing (never exported to Sheets, Firestore, or backups).\n" +
                            "• AndroidX BiometricPrompt (BIOMETRIC_STRONG + Keystore enrollment invalidation).\n" +
                            "• Android Keystore AES-256-GCM encryption for Drive backups & Cross-Device Key Recovery.\n" +
                            "• Dual Cloud Sync: Firebase Firestore Enterprise (Google Sign-In) + Google Sheets + Google Drive backup.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text(strings.close) } }
        )
    }
}

@Composable
private fun SettingsRow(icon: ImageVector, title: String, tag: String? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun NotifToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun UserManagementDialog(
    actor: UserEntity,
    users: List<UserEntity>,
    repository: ShopRepository,
    onSetUserPin: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onRevokeUserSessions: (String, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var showUserForm by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<UserEntity?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(strings.userManagement, fontWeight = FontWeight.Bold)
                TextButton(onClick = { editingUser = null; showUserForm = true }) {
                    Text(strings.addUser)
                }
            }
        },
        text = {
            LazyColumn(modifier = Modifier.height(340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(users, key = { it.uuid }) { u ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingUser = u; showUserForm = true }
                            .padding(vertical = 4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${u.fullName} (@${u.username})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val badges = buildList {
                                add(UserRole.fromName(u.role).displayTitle(language))
                                if (u.biometricEnabled) add("Bio")
                                if (u.pinHash.isNotBlank()) add("PIN")
                            }.joinToString(" · ")
                            Text(badges, style = MaterialTheme.typography.bodySmall, color = PrimaryBlue)
                        }
                        if (u.uuid != actor.uuid) {
                            IconButton(onClick = { scope.launch { repository.deleteUser(actor, u.uuid) } }) {
                                Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ExpenseCoral)
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )

    if (showUserForm) {
        val existing = editingUser
        var username by remember { mutableStateOf(existing?.username ?: "") }
        var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
        var rawPassword by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(UserRole.fromName(existing?.role)) }
        var perms by remember {
            mutableStateOf(
                if (existing != null) AppPermission.deserialize(existing.permissionsRaw, role)
                else AppPermission.defaultForRole(role)
            )
        }
        var isActive by remember { mutableStateOf(existing?.isActive ?: true) }

        AlertDialog(
            onDismissRequest = { showUserForm = false },
            title = { Text(if (existing == null) strings.addUser else strings.edit, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(420.dp).verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(strings.username) }, enabled = existing == null, singleLine = true)
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true)
                    OutlinedTextField(value = rawPassword, onValueChange = { rawPassword = it }, label = { Text(if (existing == null) strings.password else "${strings.password} (optional)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)

                    if (existing != null) {
                        OutlinedTextField(
                            value = newPin,
                            onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) newPin = it },
                            label = { Text("${strings.pinLogin} (6-8 digits, optional)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = {
                                onRevokeUserSessions(existing.uuid) { res ->
                                    res.onSuccess {
                                        Toast.makeText(context, "Sessions & biometrics revoked", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(strings.revokeSessions, color = ExpenseCoral)
                        }
                    }

                    Text(strings.roleLabel, style = MaterialTheme.typography.labelLarge)
                    Column {
                        UserRole.entries.forEach { r ->
                            FilterChip(
                                selected = role == r,
                                onClick = {
                                    role = r
                                    perms = AppPermission.defaultForRole(r)
                                },
                                label = { Text(r.displayTitle(language)) }
                            )
                        }
                    }

                    Text(strings.permissionsLabel, style = MaterialTheme.typography.labelLarge)
                    AppPermission.entries.forEach { perm ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = perm in perms,
                                onCheckedChange = { checked ->
                                    perms = if (checked) perms + perm else perms - perm
                                }
                            )
                            Text(perm.displayTitle(language), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.activeStatus)
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanNewPin = newPin.trim()
                        if (existing != null && cleanNewPin.isNotEmpty() && !PasswordHasher.isValidPinFormat(cleanNewPin)) {
                            Toast.makeText(context, strings.pinLengthError, Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        scope.launch {
                            val saveRes = repository.saveUser(actor, existing?.uuid, username, fullName, rawPassword.ifBlank { null }, role, perms, isActive)
                            saveRes.onSuccess {
                                if (existing != null && cleanNewPin.isNotEmpty()) {
                                    onSetUserPin(existing.uuid, cleanNewPin) {}
                                }
                                showUserForm = false
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = username.isNotBlank() && fullName.isNotBlank() && (existing != null || rawPassword.length >= 6)
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showUserForm = false }) { Text(strings.cancel) } }
        )
    }
}
