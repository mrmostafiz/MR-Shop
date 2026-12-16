package com.example.ui

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AppAlertEntity
import com.example.data.entities.AuditLogEntity
import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.DriveBackupRecordEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.PaymentEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.ShopNoticeEntity
import com.example.data.entities.StockMovementEntity
import android.util.Log
import com.example.ai.AiChatMessage
import com.example.ai.BusinessAiRepository
import com.example.ai.BusinessAnalyticsPromptBuilder
import com.example.data.entities.SupplierEntity
import com.example.data.entities.SyncQueueEntity
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.domain.models.AppPermission
import com.example.domain.models.SyncSummary
import com.example.domain.models.UserRole
import com.example.sync.api.AppsScriptApi
import com.example.sync.api.PingResult
import com.example.sync.drive.BackupProgressState
import com.example.sync.drive.DriveAuthHelper
import com.example.sync.drive.DriveAuthState
import com.example.sync.drive.PreparedRestorePayload
import com.example.sync.firebase.DeviceRegistrationCloud
import com.example.sync.firebase.FirebaseUserSummary
import com.example.sync.firebase.GoogleShopResolution
import com.example.sync.firebase.ShopAccessInviteCloud
import com.example.sync.firebase.ShopProfileIndexCloud
import com.example.ui.theme.ThemeMode
import com.example.utils.AppLanguage
import com.example.utils.BackupHelper
import com.example.utils.PasswordHasher
import com.example.utils.ShopSettingsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

sealed class PendingDriveAction {
    data object Connect : PendingDriveAction()
    data class ManualBackup(val formatOverride: String?) : PendingDriveAction()
    data object SyncList : PendingDriveAction()
    data class PrepareRestore(val record: DriveBackupRecordEntity, val passphraseOverride: String) : PendingDriveAction()
    data class DeleteBackup(val record: DriveBackupRecordEntity) : PendingDriveAction()
    data object TestConnection : PendingDriveAction()
    data object SyncMonthlyAuditPdf : PendingDriveAction()
}

sealed class GoogleShopSetupUiState {
    data class ChooseMode(
        val uid: String,
        val email: String,
        val displayName: String,
        val lookedUpShop: ShopProfileIndexCloud? = null,
        val lookupMessage: String? = null
    ) : GoogleShopSetupUiState()

    data class PendingApproval(
        val invite: ShopAccessInviteCloud
    ) : GoogleShopSetupUiState()

    data class BlockedOrRevoked(
        val reason: String,
        val status: String,
        val ownerUid: String,
        val accessDocId: String
    ) : GoogleShopSetupUiState()
}

class MainViewModel(val repository: ShopRepository) : ViewModel() {

    val settings: StateFlow<ShopSettingsState> = repository.prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ShopSettingsState())

    val isOnline: StateFlow<Boolean> = repository.syncManager.isOnline

    val syncSummary: StateFlow<SyncSummary> = repository.syncSummaryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SyncSummary())

    val currentUser: StateFlow<UserEntity?> = combine(
        settings,
        repository.usersFlow
    ) { prefsState, users ->
        val uuid = prefsState.loggedInUserUuid ?: return@combine null
        users.firstOrNull { it.uuid == uuid && it.isActive }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val users: StateFlow<List<UserEntity>> = repository.usersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val products: StateFlow<List<ProductEntity>> = repository.productsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val lowStockProducts: StateFlow<List<ProductEntity>> = repository.lowStockProductsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customers: StateFlow<List<CustomerEntity>> = repository.customersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliers: StateFlow<List<SupplierEntity>> = repository.suppliersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val sales: StateFlow<List<SaleEntity>> = repository.salesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val saleItems: StateFlow<List<SaleItemEntity>> = repository.saleItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val payments: StateFlow<List<PaymentEntity>> = repository.paymentsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val expenses: StateFlow<List<ExpenseEntity>> = repository.expensesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stockMovements: StateFlow<List<StockMovementEntity>> = repository.stockMovementsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val cashBookEntries: StateFlow<List<CashBookEntryEntity>> = repository.cashBookFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val syncQueue: StateFlow<List<SyncQueueEntity>> = repository.syncQueueFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val auditLogs: StateFlow<List<AuditLogEntity>> = repository.auditLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val alerts: StateFlow<List<AppAlertEntity>> = repository.alertsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadAlertsCount: StateFlow<Int> = repository.unreadAlertsCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val driveBackups: StateFlow<List<DriveBackupRecordEntity>> = repository.driveBackupsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tallyPersons: StateFlow<List<TallyPersonEntity>> = repository.tallyPersonsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tallyEntries: StateFlow<List<TallyEntryEntity>> = repository.tallyEntriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val driveProgress: StateFlow<BackupProgressState> = repository.driveBackupManager.progressState

    val allNotices: StateFlow<List<ShopNoticeEntity>> = repository.noticesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val visibleNotices: StateFlow<List<ShopNoticeEntity>> = combine(
        allNotices,
        currentUser
    ) { list, user ->
        val role = UserRole.fromName(user?.role)
        list.filter { n ->
            when (role) {
                UserRole.ADMINISTRATOR -> true
                UserRole.MANAGER, UserRole.ACCOUNTANT -> n.targetRole == "ALL" || n.targetRole == "MANAGER"
                UserRole.SALES_STAFF -> n.targetRole == "ALL" || n.targetRole == "SALES_STAFF"
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val unreadNoticesCount: StateFlow<Int> = combine(
        visibleNotices,
        settings
    ) { list, s ->
        list.count { it.uuid !in s.readNoticeUuids }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val isAdminCloudOwner: StateFlow<Boolean> = combine(
        currentUser,
        settings
    ) { user, s ->
        user != null &&
            UserRole.fromName(user.role) == UserRole.ADMINISTRATOR &&
            (s.shopOwnerUid.isBlank() || s.shopOwnerUid == s.firebaseUid) &&
            s.cloudMemberRole !in listOf("MANAGER", "SALES_STAFF")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _currentDeviceId = MutableStateFlow("")
    val currentDeviceId: StateFlow<String> = _currentDeviceId.asStateFlow()

    private val _googleShopSetup = MutableStateFlow<GoogleShopSetupUiState?>(null)
    val googleShopSetup: StateFlow<GoogleShopSetupUiState?> = _googleShopSetup.asStateFlow()

    private val _isCloudAccessLoading = MutableStateFlow(false)
    val isCloudAccessLoading: StateFlow<Boolean> = _isCloudAccessLoading.asStateFlow()

    private val _isShopLookupLoading = MutableStateFlow(false)
    val isShopLookupLoading: StateFlow<Boolean> = _isShopLookupLoading.asStateFlow()

    private val _ownerStaffInvites = MutableStateFlow<List<ShopAccessInviteCloud>>(emptyList())
    val ownerStaffInvites: StateFlow<List<ShopAccessInviteCloud>> = _ownerStaffInvites.asStateFlow()

    private val _ownerDevices = MutableStateFlow<List<DeviceRegistrationCloud>>(emptyList())
    val ownerDevices: StateFlow<List<DeviceRegistrationCloud>> = _ownerDevices.asStateFlow()

    private var pendingGoogleUser: FirebaseUserSummary? = null

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading: StateFlow<Boolean> = _isAuthLoading.asStateFlow()

    private val _showBiometricOptIn = MutableStateFlow(false)
    val showBiometricOptIn: StateFlow<Boolean> = _showBiometricOptIn.asStateFlow()

    private val _isSessionLocked = MutableStateFlow(false)
    val isSessionLocked: StateFlow<Boolean> = _isSessionLocked.asStateFlow()

    private val _connectionTestResult = MutableStateFlow<PingResult?>(null)
    val connectionTestResult: StateFlow<PingResult?> = _connectionTestResult.asStateFlow()

    private val _isTestingConnection = MutableStateFlow(false)
    val isTestingConnection: StateFlow<Boolean> = _isTestingConnection.asStateFlow()

    private val _cloudTestMessage = MutableStateFlow<String?>(null)
    val cloudTestMessage: StateFlow<String?> = _cloudTestMessage.asStateFlow()

    private val _isBackingUpToDrive = MutableStateFlow(false)
    val isBackingUpToDrive: StateFlow<Boolean> = _isBackingUpToDrive.asStateFlow()

    private val _driveActionMessage = MutableStateFlow<String?>(null)
    val driveActionMessage: StateFlow<String?> = _driveActionMessage.asStateFlow()

    private val _preparedRestore = MutableStateFlow<PreparedRestorePayload?>(null)
    val preparedRestore: StateFlow<PreparedRestorePayload?> = _preparedRestore.asStateFlow()

    private val aiRepository by lazy { BusinessAiRepository() }

    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiChatMessage>> = _aiMessages.asStateFlow()

    private val _aiStreamingText = MutableStateFlow("")
    val aiStreamingText: StateFlow<String> = _aiStreamingText.asStateFlow()

    private val _isAiGenerating = MutableStateFlow(false)
    val isAiGenerating: StateFlow<Boolean> = _isAiGenerating.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private var pendingDriveAction: PendingDriveAction? = null

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            repository.reconcileLowStockAlerts(sendSystemNotifications = false)
            repository.prefs.getOrCreateDriveEncryptionKey()
            val devId = repository.firebaseSync.deviceSourceId()
            _currentDeviceId.value = devId
            val fbUser = repository.firebaseSync.currentUserSummary()
            if (fbUser != null) {
                repository.prefs.setFirebaseConnected(fbUser.uid, fbUser.email)
                val snap = repository.prefs.getSnapshot()
                val ownerUid = snap.shopOwnerUid.ifBlank { fbUser.uid }
                val roleName = snap.cloudMemberRole.ifBlank {
                    if (ownerUid == fbUser.uid) "ADMINISTRATOR" else "SALES_STAFF"
                }
                if (ownerUid == fbUser.uid) {
                    repository.cloudAccess.ensureOwnerShopProfileIndex(fbUser.uid, fbUser.email, snap.shopName)
                }
                repository.cloudAccess.registerOrUpdateDevice(
                    ownerUid = ownerUid,
                    userUid = fbUser.uid,
                    userEmail = fbUser.email,
                    userName = fbUser.displayName.ifBlank { fbUser.email.substringBefore("@") },
                    role = roleName,
                    appVersion = "1.9.7",
                    customDeviceName = snap.cloudDeviceName
                )
                val needsSync = repository.db.syncQueueDao().countUnsyncedTotal() > 0 ||
                    snap.firebaseLastSyncTime == 0L
                if (needsSync && snap.cloudDeviceStatus !in listOf("BLOCKED", "REVOKED", "PENDING")) {
                    repository.syncManager.scheduleImmediateSync()
                }
            }
            val snapshot = repository.prefs.getSnapshot()
            if (snapshot.driveConnectedEmail.isNotBlank() && snapshot.driveAutoBackupEnabled) {
                repository.driveBackupManager.schedulePeriodicBackup()
                repository.driveBackupManager.triggerImmediateAutoCheck()
            }
        }
        startRealtimePushLoop()
        startRealtimePullListener()
        startCloudAccessAndNoticeListeners()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startCloudAccessAndNoticeListeners() {
        viewModelScope.launch {
            combine(
                repository.firebaseSync.observeAuthUser(),
                settings.map { Triple(it.shopOwnerUid, it.cloudMemberRole, it.cloudAccessDocId) }.distinctUntilChanged(),
                isOnline
            ) { fbUser, (ownerUid, role, accessDocId), online ->
                listOf(fbUser?.uid.orEmpty(), ownerUid, role, accessDocId, online.toString())
            }
                .distinctUntilChanged()
                .flatMapLatest { parts ->
                    val uid = parts[0]
                    val configuredOwner = parts[1]
                    val effectiveOwner = configuredOwner.ifBlank { uid }
                    val accessDocId = parts[3]
                    val online = parts[4].toBoolean()
                    if (uid.isBlank() || effectiveOwner.isBlank() || !online) {
                        emptyFlow()
                    } else {
                        val devId = _currentDeviceId.value.ifBlank { repository.firebaseSync.deviceSourceId() }
                        repository.cloudAccess.observeMyLiveAccessState(
                            ownerUid = effectiveOwner,
                            uid = uid,
                            deviceId = devId,
                            accessDocId = accessDocId
                        ).catch { }
                    }
                }
                .collect { live ->
                    val targetStatus = when {
                        live.deviceStatus in listOf("BLOCKED", "REVOKED") -> live.deviceStatus
                        live.staffStatus in listOf("BLOCKED", "REVOKED") -> live.staffStatus
                        live.isRevokedOrRemoved -> "REVOKED"
                        else -> "ACTIVE"
                    }
                    repository.prefs.updateCloudDeviceStatus(
                        deviceStatus = targetStatus,
                        memberRole = live.role.takeIf { it.isNotBlank() },
                        deviceName = live.deviceName.takeIf { it.isNotBlank() }
                    )
                    val cur = currentUser.value
                    if (cur != null && live.role.isNotBlank() && UserRole.fromName(cur.role) != UserRole.ADMINISTRATOR) {
                        val nextRole = UserRole.fromName(live.role)
                        val nextPerms = AppPermission.deserialize(live.permissions, nextRole)
                        val nextPermsRaw = AppPermission.serialize(nextPerms)
                        val nextPin = live.pinHash.takeIf { it.isNotBlank() } ?: cur.pinHash
                        if (cur.role != nextRole.name || cur.permissionsRaw != nextPermsRaw || cur.pinHash != nextPin) {
                            repository.db.userDao().upsert(
                                cur.copy(
                                    role = nextRole.name,
                                    permissionsRaw = nextPermsRaw,
                                    pinHash = nextPin,
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                        }
                    }
                }
        }

        // Observe notices for connected shop
        viewModelScope.launch {
            combine(
                repository.firebaseSync.observeAuthUser(),
                settings.map { it.shopOwnerUid to it.cloudDeviceStatus }.distinctUntilChanged(),
                isOnline
            ) { fbUser, (ownerUid, status), online ->
                Triple(
                    if (fbUser != null && online && status !in listOf("BLOCKED", "REVOKED", "PENDING")) ownerUid.ifBlank { fbUser.uid } else "",
                    online,
                    fbUser?.uid.orEmpty()
                )
            }
                .distinctUntilChanged()
                .flatMapLatest { (effectiveOwner, _, _) ->
                    if (effectiveOwner.isBlank()) {
                        emptyFlow()
                    } else {
                        repository.cloudAccess.observeNotices(effectiveOwner)
                            .map { effectiveOwner to it }
                            .catch { }
                    }
                }
                .collect { (ownerUid, cloudNotices) ->
                    repository.syncNoticesFromCloud(ownerUid, cloudNotices)
                }
        }

        // Observe owner staff invites & connected devices
        viewModelScope.launch {
            combine(
                repository.firebaseSync.observeAuthUser(),
                isAdminCloudOwner,
                isOnline
            ) { fbUser, isOwner, online ->
                if (fbUser != null && isOwner && online) fbUser.uid else ""
            }
                .distinctUntilChanged()
                .flatMapLatest { ownerUid ->
                    if (ownerUid.isBlank()) {
                        _ownerStaffInvites.value = emptyList()
                        emptyFlow()
                    } else {
                        repository.cloudAccess.observeOwnerStaffInvites(ownerUid).catch { }
                    }
                }
                .collect { list -> _ownerStaffInvites.value = list }
        }

        viewModelScope.launch {
            combine(
                repository.firebaseSync.observeAuthUser(),
                isAdminCloudOwner,
                isOnline
            ) { fbUser, isOwner, online ->
                if (fbUser != null && isOwner && online) fbUser.uid else ""
            }
                .distinctUntilChanged()
                .flatMapLatest { ownerUid ->
                    if (ownerUid.isBlank()) {
                        _ownerDevices.value = emptyList()
                        emptyFlow()
                    } else {
                        repository.cloudAccess.observeOwnerDevices(ownerUid).catch { }
                    }
                }
                .collect { list -> _ownerDevices.value = list }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startRealtimePushLoop() {
        viewModelScope.launch {
            combine(
                repository.db.syncQueueDao().observePendingCount(),
                isOnline,
                repository.firebaseSync.observeAuthUser(),
                settings.map { it.appsScriptUrl.isNotBlank() to it.cloudDeviceStatus }.distinctUntilChanged()
            ) { pendingCount, online, fbUser, (hasSheets, deviceStatus) ->
                val firebaseAllowed = fbUser != null && deviceStatus !in listOf("BLOCKED", "REVOKED", "PENDING")
                Triple(pendingCount > 0 && online && (firebaseAllowed || hasSheets), online, pendingCount)
            }
                .distinctUntilChanged()
                .collectLatest { (ready, _, _) ->
                    if (ready) {
                        delay(350L)
                        repository.pushPendingDeltaNow(pullRemote = false)
                    }
                }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startRealtimePullListener() {
        viewModelScope.launch {
            combine(
                repository.firebaseSync.observeAuthUser().map { it?.uid }.distinctUntilChanged(),
                settings.map { it.shopOwnerUid to it.cloudDeviceStatus }.distinctUntilChanged(),
                isOnline
            ) { uid, (ownerUid, deviceStatus), online ->
                Triple(
                    uid.orEmpty(),
                    ownerUid.ifBlank { uid.orEmpty() },
                    online && deviceStatus !in listOf("BLOCKED", "REVOKED", "PENDING")
                )
            }
                .distinctUntilChanged()
                .flatMapLatest { (uid, effectiveOwner, ready) ->
                    if (uid.isBlank() || effectiveOwner.isBlank() || !ready) {
                        emptyFlow()
                    } else {
                        val deviceId = repository.firebaseSync.deviceSourceId()
                        val lastSync = repository.prefs.getSnapshot().firebaseLastSyncTime
                        val unsyncedCount = repository.db.syncQueueDao().countUnsyncedTotal()
                        if (lastSync == 0L) {
                            repository.pushPendingDeltaNow(pullRemote = true)
                        } else if (unsyncedCount > 0) {
                            repository.pushPendingDeltaNow(pullRemote = false)
                        }
                        repository.firebaseSync.observeRemoteShopDeltas(deviceId)
                            .map { deltas -> Triple(effectiveOwner, deviceId, deltas) }
                            .catch { }
                    }
                }
                .collect { (uid, deviceId, deltaRecords) ->
                    val merged = repository.firebaseSync.mergeCloudRecordsIntoDb(
                        db = repository.db,
                        rawRecords = deltaRecords,
                        uidFallback = uid,
                        selfDeviceId = deviceId,
                        prefsOverride = repository.prefs
                    )
                    if (merged > 0) {
                        repository.reconcileLowStockAlerts()
                        repository.prefs.recordFirebaseSync(
                            System.currentTimeMillis(),
                            "Live synced ↓$merged"
                        )
                    }
                }
        }
    }

    fun clearAuthMessage() {
        _authMessage.value = null
    }

    fun clearDriveActionMessage() {
        _driveActionMessage.value = null
    }

    fun clearCloudTestMessage() {
        _cloudTestMessage.value = null
    }

    fun dismissBiometricOptIn() {
        _showBiometricOptIn.value = false
    }

    fun onAppBackgrounded() {
        if (currentUser.value != null) {
            viewModelScope.launch {
                repository.prefs.recordBackgroundTime(System.currentTimeMillis())
            }
        }
    }

    fun onAppResumed() {
        viewModelScope.launch {
            val user = currentUser.value ?: return@launch
            val snap = repository.prefs.getSnapshot()
            // Check session revocation
            if (user.sessionRevokedAt > snap.lastAuthTime && snap.lastAuthTime > 0L) {
                repository.logout(user)
                return@launch
            }
            if (snap.autoLockTimeoutSeconds > 0L && snap.lastBackgroundTime > 0L) {
                val elapsedSec = (System.currentTimeMillis() - snap.lastBackgroundTime) / 1000L
                if (elapsedSec >= snap.autoLockTimeoutSeconds) {
                    _isSessionLocked.value = true
                }
            }
            if (repository.firebaseSync.currentUserSummary() != null &&
                isOnline.value &&
                repository.db.syncQueueDao().countUnsyncedTotal() > 0
            ) {
                repository.retryFailedSyncs()
                repository.pushPendingDeltaNow(pullRemote = false)
            }
        }
    }

    fun unlockSessionWithBiometricSuccess() {
        viewModelScope.launch {
            repository.prefs.recordAuthTime(System.currentTimeMillis())
            _isSessionLocked.value = false
        }
    }

    fun unlockSessionWithPassword(password: String, onResult: (Boolean) -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val ok = PasswordHasher.verifyPassword(password, user.passwordHash)
            if (ok) {
                repository.prefs.recordAuthTime(System.currentTimeMillis())
                _isSessionLocked.value = false
            }
            onResult(ok)
        }
    }

    fun unlockSessionWithPin(pin: String, onResult: (Boolean) -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val ok = user.pinHash.isNotBlank() && PasswordHasher.verifyFlexiblePin(pin.trim(), user.pinHash)
            if (ok) {
                repository.prefs.recordAuthTime(System.currentTimeMillis())
                _isSessionLocked.value = false
            }
            onResult(ok)
        }
    }

    fun login(username: String, password: String, canOfferBiometric: Boolean = false) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authMessage.value = null
            when (val res = repository.login(username, password)) {
                is AuthResult.Success -> {
                    _authMessage.value = null
                    _isSessionLocked.value = false
                    if (canOfferBiometric &&
                        !res.user.biometricEnabled &&
                        !res.user.mustChangePassword &&
                        settings.value.globalBiometricEnabled
                    ) {
                        _showBiometricOptIn.value = true
                    }
                }
                is AuthResult.Error -> _authMessage.value = res.reason
            }
            _isAuthLoading.value = false
        }
    }

    fun loginWithBiometric(userUuid: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authMessage.value = null
            when (val res = repository.loginWithBiometric(userUuid)) {
                is AuthResult.Success -> {
                    _authMessage.value = null
                    _isSessionLocked.value = false
                }
                is AuthResult.Error -> _authMessage.value = res.reason
            }
            _isAuthLoading.value = false
        }
    }

    fun loginWithPin(username: String, pin: String) {
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authMessage.value = null
            when (val res = repository.loginWithPin(username, pin)) {
                is AuthResult.Success -> {
                    _authMessage.value = null
                    _isSessionLocked.value = false
                }
                is AuthResult.Error -> _authMessage.value = res.reason
            }
            _isAuthLoading.value = false
        }
    }

    fun loginWithGoogle(activity: Activity) {
        if (!isOnline.value) {
            _authMessage.value = "GOOGLE_LOGIN_OFFLINE"
            return
        }
        viewModelScope.launch {
            _isAuthLoading.value = true
            _authMessage.value = null
            repository.firebaseSync.signInWithGoogle(activity)
                .onSuccess { fbUser ->
                    pendingGoogleUser = fbUser
                    resolveAndApplyGoogleMembership(fbUser, preferOwnShop = false)
                }
                .onFailure { err ->
                    val rawMsg = err.message.orEmpty()
                    if (rawMsg.contains("cancelled", ignoreCase = true) ||
                        rawMsg.contains("canceled", ignoreCase = true)
                    ) {
                        _authMessage.value = null
                    } else {
                        _authMessage.value = "GOOGLE_LOGIN_FAILED:$rawMsg"
                    }
                }
            _isAuthLoading.value = false
        }
    }

    private suspend fun resolveAndApplyGoogleMembership(
        fbUser: FirebaseUserSummary,
        preferOwnShop: Boolean
    ) {
        val snap = repository.prefs.getSnapshot()
        val res = repository.cloudAccess.resolveGoogleShopMembership(
            localShopName = snap.shopName,
            appVersion = "1.9.7",
            preferOwnShop = preferOwnShop,
            customDeviceName = snap.cloudDeviceName
        )
        res.onSuccess { resolution ->
            when (resolution) {
                is GoogleShopResolution.ConnectedOwner -> {
                    val prevOwner = snap.shopOwnerUid
                    if (prevOwner.isNotBlank() && prevOwner != resolution.ownerUid) {
                        repository.db.clearBusinessDataForShopSwitch()
                        repository.prefs.resetFirebaseLastSyncTime()
                    }
                    repository.prefs.setCloudShopSession(
                        ownerUid = resolution.ownerUid,
                        ownerEmail = resolution.ownerEmail,
                        shopCode = resolution.shopCode,
                        memberRole = UserRole.ADMINISTRATOR.name,
                        deviceStatus = resolution.deviceStatus,
                        accessDocId = ""
                    )
                    when (val auth = repository.loginCloudMemberWithGoogle(
                        googleUser = fbUser,
                        role = UserRole.ADMINISTRATOR,
                        permissions = AppPermission.entries.toSet()
                    )) {
                        is AuthResult.Success -> {
                            _googleShopSetup.value = null
                            _authMessage.value = null
                            _isSessionLocked.value = false
                            repository.syncManager.scheduleImmediateSync()
                            viewModelScope.launch { repository.pushPendingDeltaNow(pullRemote = true) }
                        }
                        is AuthResult.Error -> _authMessage.value = auth.reason
                    }
                }
                is GoogleShopResolution.ConnectedStaff -> {
                    val invite = resolution.invite
                    val prevOwner = snap.shopOwnerUid
                    if (prevOwner != invite.ownerUid) {
                        repository.db.clearBusinessDataForShopSwitch()
                        repository.prefs.resetFirebaseLastSyncTime()
                    }
                    val staffRole = UserRole.fromName(invite.role)
                    val perms = AppPermission.deserialize(invite.permissions, staffRole)
                    repository.prefs.setCloudShopSession(
                        ownerUid = invite.ownerUid,
                        ownerEmail = invite.ownerEmail,
                        shopCode = resolution.shopCode,
                        memberRole = staffRole.name,
                        deviceStatus = resolution.deviceStatus,
                        accessDocId = invite.id
                    )
                    when (val auth = repository.loginCloudMemberWithGoogle(
                        googleUser = fbUser,
                        role = staffRole,
                        permissions = perms,
                        displayNameOverride = invite.staffName,
                        remotePinHash = invite.pinHash
                    )) {
                        is AuthResult.Success -> {
                            _googleShopSetup.value = null
                            _authMessage.value = null
                            _isSessionLocked.value = false
                            repository.syncManager.scheduleImmediateSync()
                            viewModelScope.launch { repository.pushPendingDeltaNow(pullRemote = true) }
                        }
                        is AuthResult.Error -> _authMessage.value = auth.reason
                    }
                }
                is GoogleShopResolution.PendingApproval -> {
                    _googleShopSetup.value = GoogleShopSetupUiState.PendingApproval(resolution.invite)
                }
                is GoogleShopResolution.BlockedOrRevoked -> {
                    _googleShopSetup.value = GoogleShopSetupUiState.BlockedOrRevoked(
                        reason = resolution.reason,
                        status = resolution.status,
                        ownerUid = resolution.ownerUid,
                        accessDocId = resolution.accessDocId
                    )
                }
                is GoogleShopResolution.NeedsShopSelection -> {
                    _googleShopSetup.value = GoogleShopSetupUiState.ChooseMode(
                        uid = resolution.uid,
                        email = resolution.email,
                        displayName = resolution.displayName
                    )
                }
            }
        }.onFailure { err ->
            // Fallback to local Google sign-in if cloud shop lookup fails transiently
            when (val fallback = repository.loginWithGoogleAccount(fbUser)) {
                is AuthResult.Success -> {
                    _googleShopSetup.value = null
                    _authMessage.value = null
                    _isSessionLocked.value = false
                    repository.syncManager.scheduleImmediateSync()
                }
                is AuthResult.Error -> {
                    _authMessage.value = "GOOGLE_LOGIN_FAILED:${err.message ?: fallback.reason}"
                }
            }
        }
    }

    fun lookupAdminShopByQuery(query: String) {
        val current = _googleShopSetup.value as? GoogleShopSetupUiState.ChooseMode ?: return
        viewModelScope.launch {
            _isShopLookupLoading.value = true
            repository.cloudAccess.lookupShopByEmailOrCode(query)
                .onSuccess { shop ->
                    _googleShopSetup.value = current.copy(
                        lookedUpShop = shop,
                        lookupMessage = if (shop == null) "NOT_FOUND" else null
                    )
                }
                .onFailure { err ->
                    _googleShopSetup.value = current.copy(
                        lookedUpShop = null,
                        lookupMessage = err.message ?: "Lookup failed"
                    )
                }
            _isShopLookupLoading.value = false
        }
    }

    fun sendStaffJoinRequest(shop: ShopProfileIndexCloud, role: UserRole) {
        viewModelScope.launch {
            _isCloudAccessLoading.value = true
            val snap = repository.prefs.getSnapshot()
            repository.cloudAccess.sendStaffJoinRequest(
                targetShop = shop,
                requestedRole = role,
                customDeviceName = snap.cloudDeviceName
            ).onSuccess { invite ->
                _googleShopSetup.value = GoogleShopSetupUiState.PendingApproval(invite)
            }.onFailure { err ->
                val cur = _googleShopSetup.value as? GoogleShopSetupUiState.ChooseMode
                if (cur != null) {
                    _googleShopSetup.value = cur.copy(lookupMessage = err.message ?: "Request failed")
                }
            }
            _isCloudAccessLoading.value = false
        }
    }

    fun startOwnAdminShopFromGoogle() {
        val fbUser = pendingGoogleUser ?: repository.firebaseSync.currentUserSummary() ?: return
        viewModelScope.launch {
            _isCloudAccessLoading.value = true
            resolveAndApplyGoogleMembership(fbUser, preferOwnShop = true)
            _isCloudAccessLoading.value = false
        }
    }

    fun refreshPendingShopApproval() {
        val fbUser = pendingGoogleUser ?: repository.firebaseSync.currentUserSummary() ?: return
        viewModelScope.launch {
            _isCloudAccessLoading.value = true
            resolveAndApplyGoogleMembership(fbUser, preferOwnShop = false)
            _isCloudAccessLoading.value = false
        }
    }

    fun cancelPendingJoinRequestAndSignOut() {
        val docId = (_googleShopSetup.value as? GoogleShopSetupUiState.PendingApproval)?.invite?.id.orEmpty()
        viewModelScope.launch {
            _isCloudAccessLoading.value = true
            if (docId.isNotBlank()) {
                repository.cloudAccess.cancelPendingJoinRequest(docId)
            }
            signOutGoogleCloudSetup()
            _isCloudAccessLoading.value = false
        }
    }

    fun signOutGoogleCloudSetup() {
        viewModelScope.launch {
            pendingGoogleUser = null
            _googleShopSetup.value = null
            repository.firebaseSync.signOut()
            repository.prefs.disconnectFirebase()
        }
    }

    fun retryCloudAccessCheck() {
        val fbUser = repository.firebaseSync.currentUserSummary() ?: return
        viewModelScope.launch {
            _isCloudAccessLoading.value = true
            resolveAndApplyGoogleMembership(fbUser, preferOwnShop = false)
            _isCloudAccessLoading.value = false
        }
    }

    fun signOutCloudAndLogout() {
        viewModelScope.launch {
            pendingGoogleUser = null
            _googleShopSetup.value = null
            _isSessionLocked.value = false
            repository.firebaseSync.signOut()
            repository.prefs.disconnectFirebase()
            repository.logout(currentUser.value)
        }
    }

    fun completeMandatoryPinSetup(pin: String, onDone: (Result<Unit>) -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.completeMandatoryPinSetup(user.uuid, pin)
            res.onSuccess { updated ->
                val snap = repository.prefs.getSnapshot()
                if (snap.shopOwnerUid.isNotBlank() &&
                    snap.firebaseUid.isNotBlank() &&
                    snap.shopOwnerUid != snap.firebaseUid &&
                    updated.pinHash.isNotBlank()
                ) {
                    repository.cloudAccess.updateOwnStaffPin(snap.shopOwnerUid, snap.firebaseUid, updated.pinHash)
                }
            }
            onDone(res.map { Unit })
        }
    }

    fun changeOwnPin(currentPin: String, newPin: String, onDone: (Result<Unit>) -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.changeOwnPin(user.uuid, currentPin, newPin)
            if (res.isSuccess) {
                val snap = repository.prefs.getSnapshot()
                val updatedHash = repository.db.userDao().findByUuid(user.uuid)?.pinHash.orEmpty()
                if (snap.shopOwnerUid.isNotBlank() &&
                    snap.firebaseUid.isNotBlank() &&
                    snap.shopOwnerUid != snap.firebaseUid &&
                    updatedHash.isNotBlank()
                ) {
                    repository.cloudAccess.updateOwnStaffPin(snap.shopOwnerUid, snap.firebaseUid, updatedHash)
                }
            }
            onDone(res)
        }
    }

    fun verifyEmailForForgotPin(
        activity: Activity,
        expectedEmail: String,
        onDone: (Result<String>) -> Unit
    ) {
        if (!isOnline.value) {
            onDone(Result.failure(IllegalStateException("Internet connection is required for Gmail verification")))
            return
        }
        viewModelScope.launch {
            repository.firebaseSync.signInWithGoogle(activity)
                .onSuccess { fbUser ->
                    val verified = fbUser.email.trim()
                    val cleanExpected = expectedEmail.trim().lowercase()
                    if (cleanExpected.contains("@") && verified.lowercase() != cleanExpected) {
                        onDone(Result.failure(IllegalStateException("Verified Gmail ($verified) does not match $expectedEmail")))
                    } else {
                        repository.prefs.setFirebaseConnected(fbUser.uid, fbUser.email)
                        onDone(Result.success(verified.ifBlank { fbUser.uid }))
                    }
                }
                .onFailure { err ->
                    onDone(Result.failure(err))
                }
        }
    }

    fun resetPinAfterEmailVerification(
        targetUserUuid: String,
        newPin: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.resetPinAfterEmailVerification(targetUserUuid, newPin)
            if (res.isSuccess) {
                _isSessionLocked.value = false
                val snap = repository.prefs.getSnapshot()
                val updatedHash = repository.db.userDao().findByUuid(targetUserUuid)?.pinHash.orEmpty()
                if (snap.shopOwnerUid.isNotBlank() &&
                    snap.firebaseUid.isNotBlank() &&
                    snap.shopOwnerUid != snap.firebaseUid &&
                    updatedHash.isNotBlank()
                ) {
                    repository.cloudAccess.updateOwnStaffPin(snap.shopOwnerUid, snap.firebaseUid, updatedHash)
                }
            }
            onDone(res)
        }
    }

    fun markVisibleNoticesRead() {
        val ids = visibleNotices.value.map { it.uuid }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.prefs.markNoticeIdsRead(ids)
        }
    }

    fun publishNotice(
        title: String,
        message: String,
        targetRole: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val ownerUid = snap.shopOwnerUid.ifBlank { snap.firebaseUid }
            val senderEmail = snap.firebaseConnectedEmail
            onDone(repository.publishNotice(actor, ownerUid, senderEmail, title, message, targetRole))
        }
    }

    fun deleteNotice(notice: ShopNoticeEntity) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val ownerUid = snap.shopOwnerUid.ifBlank { snap.firebaseUid }
            repository.deleteNotice(actor, ownerUid, notice)
        }
    }

    fun inviteOrApproveStaff(
        staffEmail: String,
        staffName: String,
        role: UserRole,
        permissions: Set<AppPermission>,
        status: String,
        pin: String,
        onDone: (Result<ShopAccessInviteCloud>) -> Unit
    ) {
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
                ?: return@launch onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
            val ownerUid = snap.shopOwnerUid.ifBlank { fb.uid }
            val cleanPin = pin.trim()
            val pinHash = when {
                cleanPin.isBlank() -> null
                PasswordHasher.isValidPinFormat(cleanPin) -> PasswordHasher.hashPin(cleanPin)
                else -> return@launch onDone(Result.failure(IllegalArgumentException("PIN must be 6-8 digits")))
            }
            val res = repository.cloudAccess.inviteOrApproveStaffByEmail(
                ownerUid = ownerUid,
                ownerEmail = fb.email,
                shopName = snap.shopName,
                staffEmail = staffEmail,
                staffName = staffName,
                role = role,
                permissions = permissions,
                status = status,
                pinHash = pinHash
            )
            onDone(res)
        }
    }

    fun changeStaffGmail(
        oldInvite: ShopAccessInviteCloud,
        newEmail: String,
        staffName: String,
        role: UserRole,
        permissions: Set<AppPermission>,
        status: String,
        newPin: String,
        onDone: (Result<ShopAccessInviteCloud>) -> Unit
    ) {
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
                ?: return@launch onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
            val ownerUid = snap.shopOwnerUid.ifBlank { fb.uid }
            val cleanPin = newPin.trim()
            val pinHash = when {
                cleanPin.isBlank() -> null
                PasswordHasher.isValidPinFormat(cleanPin) -> PasswordHasher.hashPin(cleanPin)
                else -> return@launch onDone(Result.failure(IllegalArgumentException("PIN must be 6-8 digits")))
            }
            val res = repository.cloudAccess.changeStaffGmailDirect(
                ownerUid = ownerUid,
                ownerEmail = fb.email,
                shopName = snap.shopName,
                oldInvite = oldInvite,
                newStaffEmail = newEmail,
                staffName = staffName,
                role = role,
                permissions = permissions,
                status = status,
                pinHashOverride = pinHash
            )
            onDone(res)
        }
    }

    fun updateStaffPinDirect(
        invite: ShopAccessInviteCloud,
        newPin: String,
        onDone: (Result<Unit>) -> Unit
    ) {
        viewModelScope.launch {
            val cleanPin = newPin.trim()
            if (!PasswordHasher.isValidPinFormat(cleanPin)) {
                onDone(Result.failure(IllegalArgumentException("PIN must be 6-8 digits")))
                return@launch
            }
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
            val ownerUid = snap.shopOwnerUid.ifBlank { fb?.uid.orEmpty() }
            if (ownerUid.isBlank()) {
                onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
                return@launch
            }
            val pinHash = PasswordHasher.hashPin(cleanPin)
            onDone(repository.cloudAccess.updateStaffPinDirect(ownerUid, invite, pinHash))
        }
    }

    fun removeStaffAccess(invite: ShopAccessInviteCloud, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
            val ownerUid = snap.shopOwnerUid.ifBlank { fb?.uid.orEmpty() }
            if (ownerUid.isBlank()) {
                onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
                return@launch
            }
            onDone(repository.cloudAccess.removeStaffAccess(ownerUid, invite))
        }
    }

    fun updateCloudDeviceStatus(deviceId: String, status: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
            val ownerUid = snap.shopOwnerUid.ifBlank { fb?.uid.orEmpty() }
            if (ownerUid.isBlank()) {
                onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
                return@launch
            }
            onDone(repository.cloudAccess.updateDeviceStatus(ownerUid, deviceId, status))
        }
    }

    fun renameCloudDevice(deviceId: String, newName: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
            val ownerUid = snap.shopOwnerUid.ifBlank { fb?.uid.orEmpty() }
            if (ownerUid.isBlank()) {
                onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
                return@launch
            }
            onDone(repository.cloudAccess.renameDevice(ownerUid, deviceId, newName))
        }
    }

    fun removeCloudDevice(deviceId: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val snap = repository.prefs.getSnapshot()
            val fb = repository.firebaseSync.currentUserSummary()
            val ownerUid = snap.shopOwnerUid.ifBlank { fb?.uid.orEmpty() }
            if (ownerUid.isBlank()) {
                onDone(Result.failure(IllegalStateException("Admin Google account is not connected")))
                return@launch
            }
            onDone(repository.cloudAccess.removeDevice(ownerUid, deviceId))
        }
    }

    fun handleBiometricEnrollmentInvalidated(allUserUuids: List<String>) {
        viewModelScope.launch {
            repository.prefs.clearAllBiometricTokens(allUserUuids)
            allUserUuids.forEach { uuid ->
                val u = repository.db.userDao().findByUuid(uuid)
                if (u != null && u.biometricEnabled) {
                    repository.db.userDao().upsert(u.copy(biometricEnabled = false))
                }
            }
            _authMessage.value = "BIOMETRIC_CHANGED"
        }
    }

    fun setCurrentUserBiometricEnabled(enabled: Boolean, onDone: (Result<Unit>) -> Unit = {}) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val res = repository.setUserBiometricEnabled(user.uuid, enabled)
            _showBiometricOptIn.value = false
            onDone(res)
        }
    }

    fun updateSecurityPreferences(
        globalBiometric: Boolean,
        pinEnabled: Boolean,
        autoLockSeconds: Long
    ) {
        viewModelScope.launch {
            repository.prefs.setSecuritySettings(globalBiometric, pinEnabled, autoLockSeconds)
        }
    }

    fun setUserPin(targetUuid: String, pin: String, onDone: (Result<Unit>) -> Unit) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            onDone(repository.setUserPin(actor, targetUuid, pin))
        }
    }

    fun revokeUserSessions(targetUuid: String, onDone: (Result<Unit>) -> Unit) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            onDone(repository.revokeUserSessionsAndBiometrics(actor, targetUuid))
        }
    }

    fun updateForcedPassword(newPassword: String, onDone: () -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.changePassword(user.uuid, newPassword)
            onDone()
        }
    }

    fun changeOwnPassword(
        currentPassword: String,
        newPassword: String,
        onResult: (Boolean) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val isGoogleAccount = user.username.contains("@") && settings.value.firebaseUid.isNotBlank()
            if (!isGoogleAccount && !PasswordHasher.verifyPassword(currentPassword, user.passwordHash)) {
                onResult(false)
                return@launch
            }
            repository.changePassword(user.uuid, newPassword)
            onResult(true)
        }
    }

    fun logout() {
        viewModelScope.launch {
            _isSessionLocked.value = false
            repository.logout(currentUser.value)
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.prefs.setLanguage(language)
        }
    }

    fun setInvoiceLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.setInvoiceLanguageAndSync(language, currentUser.value)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.prefs.setThemeMode(mode)
        }
    }

    fun hasPermission(permission: AppPermission): Boolean {
        val user = currentUser.value ?: return false
        return repository.hasPermission(user, permission)
    }

    fun hasRole(role: UserRole): Boolean {
        val user = currentUser.value ?: return false
        return UserRole.fromName(user.role) == role
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            repository.retryFailedSyncs()
            repository.pushPendingDeltaNow(pullRemote = true)
        }
    }

    // ---- Firebase Auth & Cloud Vault Actions ----
    fun connectFirebase(activity: Activity) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            _cloudTestMessage.value = null
            repository.firebaseSync.signInWithGoogle(activity)
                .onSuccess { user ->
                    val snap = repository.prefs.getSnapshot()
                    repository.prefs.setFirebaseConnected(user.uid, user.email)
                    val code = repository.cloudAccess.shopCodeForOwner(user.uid)
                    repository.cloudAccess.ensureOwnerShopProfileIndex(user.uid, user.email, snap.shopName)
                    repository.cloudAccess.registerOrUpdateDevice(
                        ownerUid = user.uid,
                        userUid = user.uid,
                        userEmail = user.email,
                        userName = user.displayName.ifBlank { snap.ownerName },
                        role = UserRole.ADMINISTRATOR.name,
                        appVersion = "1.9.7",
                        customDeviceName = snap.cloudDeviceName
                    )
                    repository.prefs.setCloudShopSession(
                        ownerUid = user.uid,
                        ownerEmail = user.email,
                        shopCode = code,
                        memberRole = UserRole.ADMINISTRATOR.name,
                        deviceStatus = "ACTIVE",
                        accessDocId = ""
                    )
                    _cloudTestMessage.value = "Firebase connected: ${user.email.ifBlank { user.uid }}"
                    repository.syncManager.scheduleImmediateSync()
                }
                .onFailure { err ->
                    _cloudTestMessage.value = "Firebase sign-in failed: ${err.message}"
                }
            _isTestingConnection.value = false
        }
    }

    fun disconnectFirebase() {
        viewModelScope.launch {
            repository.firebaseSync.signOut()
            repository.prefs.disconnectFirebase()
            _cloudTestMessage.value = "Firebase disconnected"
        }
    }

    fun testAllCloudConnections(
        context: Context,
        onNeedsDriveConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            val parts = mutableListOf<String>()

            // 1. Firebase real round-trip ping
            val fbRes = repository.firebaseSync.testConnection()
            parts.add(
                if (fbRes.isSuccess) "Firebase: OK (${fbRes.getOrNull()})"
                else "Firebase: ${fbRes.exceptionOrNull()?.message ?: "Not connected"}"
            )

            // 2. Google Sheets real ping
            val s = settings.value
            if (s.appsScriptUrl.isNotBlank()) {
                val ping = AppsScriptApi().ping(s.appsScriptUrl, s.spreadsheetId)
                parts.add("Sheets: ${ping.message}")
            } else {
                parts.add("Sheets: Not configured")
            }

            // 3. Google Drive real /about ping
            if (s.driveConnectedEmail.isNotBlank()) {
                when (val auth = DriveAuthHelper.requestDriveAuthorization(context, s.driveConnectedEmail)) {
                    is DriveAuthState.Authorized -> {
                        val about = repository.driveBackupManager.testDriveConnection(auth.accessToken)
                        parts.add(
                            if (about.isSuccess) "Drive: OK (${about.getOrNull()?.email})"
                            else "Drive: ${about.exceptionOrNull()?.message}"
                        )
                    }
                    is DriveAuthState.NeedsConsent -> {
                        pendingDriveAction = PendingDriveAction.TestConnection
                        onNeedsDriveConsent(auth.pendingIntent)
                        parts.add("Drive: Consent prompt opened")
                    }
                    is DriveAuthState.Error -> parts.add("Drive: ${auth.message}")
                }
            } else {
                parts.add("Drive: Not connected")
            }

            _cloudTestMessage.value = parts.joinToString("\n")
            _isTestingConnection.value = false
        }
    }

    fun saveRecoveryPassphraseAndSyncVault(passphrase: String, syncToFirebase: Boolean, onDone: (String) -> Unit) {
        viewModelScope.launch {
            if (passphrase.length < 6) {
                onDone("Passphrase must be at least 6 characters")
                return@launch
            }
            val snap = repository.prefs.getSnapshot()
            repository.prefs.setDriveBackupSettings(
                autoEnabled = snap.driveAutoBackupEnabled,
                format = snap.driveBackupFormat,
                passphrase = passphrase
            )
            if (syncToFirebase) {
                val masterKey = repository.prefs.getOrCreateDriveEncryptionKey()
                val wrapped = BackupHelper.wrapMasterKeyWithPassphrase(masterKey, passphrase)
                repository.firebaseSync.saveWrappedKeyVault(wrapped)
                    .onSuccess { onDone("Recovery passphrase saved & Key Vault synced to Firebase") }
                    .onFailure { onDone("Passphrase saved locally (Firebase Vault: ${it.message})") }
            } else {
                onDone("Recovery passphrase saved securely")
            }
        }
    }

    suspend fun exportRecoveryKeyBundleJson(passphrase: String): Result<String> {
        return runCatching {
            val masterKey = repository.prefs.getOrCreateDriveEncryptionKey()
            val label = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            BackupHelper.exportRecoveryKeyBundle(masterKey, passphrase, label)
        }
    }

    fun importRecoveryKeyBundleJson(bundleJson: String, passphrase: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val res = BackupHelper.importRecoveryKeyBundle(bundleJson, passphrase)
            res.onSuccess { key ->
                repository.prefs.importDriveEncryptionKey(key)
                onDone(Result.success("Recovery Key imported (FP: ${BackupHelper.keyFingerprint(key)})"))
            }.onFailure { err ->
                onDone(Result.failure(err))
            }
        }
    }

    fun recoverKeyFromFirebaseVault(passphrase: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val fetched = repository.firebaseSync.fetchWrappedKeyVault()
            if (fetched.isFailure) {
                onDone(
                    Result.failure(
                        fetched.exceptionOrNull() ?: IllegalStateException("Failed to fetch Key Vault from Firebase")
                    )
                )
                return@launch
            }
            val wrapped = fetched.getOrNull()
            if (wrapped == null) {
                onDone(Result.failure(IllegalStateException("No Key Vault found in Firebase account")))
                return@launch
            }
            val unwrapped = BackupHelper.unwrapMasterKeyWithPassphrase(wrapped, passphrase)
            unwrapped.onSuccess { key ->
                repository.prefs.importDriveEncryptionKey(key)
                onDone(Result.success("Encryption key recovered from Firebase (FP: ${BackupHelper.keyFingerprint(key)})"))
            }.onFailure { err ->
                onDone(Result.failure(err))
            }
        }
    }

    fun saveAndTestGoogleSheets(webAppUrl: String, spreadsheetId: String) {
        viewModelScope.launch {
            _isTestingConnection.value = true
            repository.prefs.setGoogleSheetsConfig(webAppUrl, spreadsheetId)
            val ping = AppsScriptApi().ping(webAppUrl.trim(), spreadsheetId.trim())
            _connectionTestResult.value = ping
            if (ping.success) {
                repository.prefs.recordSyncStatus(System.currentTimeMillis(), ping.message)
                repository.syncManager.scheduleImmediateSync()
            }
            _isTestingConnection.value = false
        }
    }

    fun disconnectGoogleSheets() {
        viewModelScope.launch {
            repository.prefs.disconnectGoogleSheets()
            repository.retryFailedSyncs()
            _connectionTestResult.value = null
            if (settings.value.firebaseUid.isNotBlank()) {
                repository.pushPendingDeltaNow(pullRemote = true)
            }
        }
    }

    fun connectGoogleDrive(
        activity: Activity,
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            _driveActionMessage.value = null
            when (val auth = DriveAuthHelper.connectGoogleAccount(activity)) {
                is DriveAuthState.Authorized -> executeDriveConnection(auth.accessToken)
                is DriveAuthState.NeedsConsent -> {
                    pendingDriveAction = PendingDriveAction.Connect
                    _isBackingUpToDrive.value = false
                    onNeedsConsent(auth.pendingIntent)
                }
                is DriveAuthState.Error -> {
                    _driveActionMessage.value = auth.message
                    _isBackingUpToDrive.value = false
                }
            }
        }
    }

    fun handleDriveConsentResult(activity: Activity, data: Intent?) {
        val action = pendingDriveAction
        pendingDriveAction = null
        viewModelScope.launch {
            val tokenRes = DriveAuthHelper.extractTokenFromConsentResult(activity, data)
            tokenRes.onSuccess { accessToken ->
                when (action) {
                    PendingDriveAction.Connect, null -> executeDriveConnection(accessToken)
                    is PendingDriveAction.ManualBackup -> executeManualDriveBackup(accessToken, action.formatOverride)
                    PendingDriveAction.SyncList -> executeRefreshDriveBackups(accessToken)
                    is PendingDriveAction.PrepareRestore -> executePrepareRestore(accessToken, action.record, action.passphraseOverride)
                    is PendingDriveAction.DeleteBackup -> executeDeleteBackup(accessToken, action.record)
                    PendingDriveAction.TestConnection -> {
                        val about = repository.driveBackupManager.testDriveConnection(accessToken)
                        _cloudTestMessage.value = about.fold(
                            onSuccess = { "Drive: OK (${it.email})" },
                            onFailure = { "Drive: ${it.message}" }
                        )
                    }
                    PendingDriveAction.SyncMonthlyAuditPdf -> executeSyncMonthlyAuditReports(accessToken)
                }
            }.onFailure { err ->
                _driveActionMessage.value = err.message ?: "Google Drive authorization cancelled"
                _isBackingUpToDrive.value = false
            }
        }
    }

    fun syncMonthlyAuditReportsToDrive(
        context: Context,
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            _driveActionMessage.value = null
            val emailHint = settings.value.driveConnectedEmail
            when (val auth = DriveAuthHelper.requestDriveAuthorization(context, emailHint)) {
                is DriveAuthState.Authorized -> executeSyncMonthlyAuditReports(auth.accessToken)
                is DriveAuthState.NeedsConsent -> {
                    pendingDriveAction = PendingDriveAction.SyncMonthlyAuditPdf
                    _isBackingUpToDrive.value = false
                    onNeedsConsent(auth.pendingIntent)
                }
                is DriveAuthState.Error -> {
                    _driveActionMessage.value = auth.message
                    _isBackingUpToDrive.value = false
                }
            }
        }
    }

    private suspend fun executeSyncMonthlyAuditReports(accessToken: String) {
        _isBackingUpToDrive.value = true
        val canViewProfit = hasPermission(AppPermission.VIEW_PROFIT)
        val res = repository.driveBackupManager.syncMonthlyAuditReports(
            db = repository.db,
            prefs = repository.prefs,
            accessToken = accessToken,
            canViewProfit = canViewProfit
        )
        res.onSuccess { uploaded ->
            _driveActionMessage.value = if (uploaded.isEmpty()) {
                "All completed monthly audit PDFs are already synced to Drive/Reports"
            } else {
                "Uploaded ${uploaded.size} monthly PDF(s) to Drive/Reports/${uploaded.last().folderName}"
            }
        }.onFailure { err ->
            _driveActionMessage.value = err.message ?: "Monthly Audit Drive upload failed"
        }
        _isBackingUpToDrive.value = false
    }

    fun disconnectGoogleDrive(context: Context) {
        viewModelScope.launch {
            repository.driveBackupManager.cancelPeriodicBackup()
            DriveAuthHelper.clearSession(context)
            repository.prefs.disconnectDriveAccount()
            _driveActionMessage.value = "Google Drive disconnected"
        }
    }

    fun saveDriveBackupSettings(
        autoEnabled: Boolean,
        format: String,
        passphrase: String
    ) {
        viewModelScope.launch {
            repository.prefs.setDriveBackupSettings(autoEnabled, format, passphrase)
            val snapshot = repository.prefs.getSnapshot()
            if (autoEnabled && snapshot.driveConnectedEmail.isNotBlank()) {
                repository.driveBackupManager.schedulePeriodicBackup()
            } else {
                repository.driveBackupManager.cancelPeriodicBackup()
            }
            _driveActionMessage.value = "Backup settings saved"
        }
    }

    fun triggerManualDriveBackup(
        context: Context,
        formatOverride: String? = null,
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            _driveActionMessage.value = null
            val emailHint = settings.value.driveConnectedEmail
            when (val auth = DriveAuthHelper.requestDriveAuthorization(context, emailHint)) {
                is DriveAuthState.Authorized -> executeManualDriveBackup(auth.accessToken, formatOverride)
                is DriveAuthState.NeedsConsent -> {
                    pendingDriveAction = PendingDriveAction.ManualBackup(formatOverride)
                    _isBackingUpToDrive.value = false
                    onNeedsConsent(auth.pendingIntent)
                }
                is DriveAuthState.Error -> {
                    _driveActionMessage.value = auth.message
                    _isBackingUpToDrive.value = false
                }
            }
        }
    }

    fun refreshDriveBackups(
        context: Context,
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            val emailHint = settings.value.driveConnectedEmail
            when (val auth = DriveAuthHelper.requestDriveAuthorization(context, emailHint)) {
                is DriveAuthState.Authorized -> executeRefreshDriveBackups(auth.accessToken)
                is DriveAuthState.NeedsConsent -> {
                    pendingDriveAction = PendingDriveAction.SyncList
                    _isBackingUpToDrive.value = false
                    onNeedsConsent(auth.pendingIntent)
                }
                is DriveAuthState.Error -> {
                    _driveActionMessage.value = auth.message
                    _isBackingUpToDrive.value = false
                }
            }
        }
    }

    fun prepareRestoreDriveBackup(
        context: Context,
        record: DriveBackupRecordEntity,
        passphraseOverride: String = "",
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            _driveActionMessage.value = null
            val emailHint = settings.value.driveConnectedEmail
            when (val auth = DriveAuthHelper.requestDriveAuthorization(context, emailHint)) {
                is DriveAuthState.Authorized -> executePrepareRestore(auth.accessToken, record, passphraseOverride)
                is DriveAuthState.NeedsConsent -> {
                    pendingDriveAction = PendingDriveAction.PrepareRestore(record, passphraseOverride)
                    _isBackingUpToDrive.value = false
                    onNeedsConsent(auth.pendingIntent)
                }
                is DriveAuthState.Error -> {
                    _driveActionMessage.value = auth.message
                    _isBackingUpToDrive.value = false
                }
            }
        }
    }

    fun commitPreparedRestore() {
        val prepared = _preparedRestore.value ?: return
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            val res = repository.driveBackupManager.commitPreparedRestore(
                db = repository.db,
                prefs = repository.prefs,
                prepared = prepared
            )
            res.onSuccess { count ->
                repository.reconcileLowStockAlerts(sendSystemNotifications = false)
                _driveActionMessage.value = "Safety snapshot saved & $count records restored from ${prepared.record.fileName}"
                _preparedRestore.value = null
            }.onFailure { err ->
                _driveActionMessage.value = err.message ?: "Restore failed"
            }
            _isBackingUpToDrive.value = false
        }
    }

    fun cancelPreparedRestore() {
        _preparedRestore.value = null
    }

    fun toggleBackupProtected(record: DriveBackupRecordEntity) {
        viewModelScope.launch {
            repository.setBackupProtected(record.uuid, !record.isProtected)
        }
    }

    fun deleteDriveBackup(
        context: Context,
        record: DriveBackupRecordEntity,
        onNeedsConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _isBackingUpToDrive.value = true
            val emailHint = settings.value.driveConnectedEmail
            when (val auth = DriveAuthHelper.requestDriveAuthorization(context, emailHint)) {
                is DriveAuthState.Authorized -> executeDeleteBackup(auth.accessToken, record)
                is DriveAuthState.NeedsConsent -> {
                    pendingDriveAction = PendingDriveAction.DeleteBackup(record)
                    _isBackingUpToDrive.value = false
                    onNeedsConsent(auth.pendingIntent)
                }
                is DriveAuthState.Error -> {
                    _driveActionMessage.value = auth.message
                    _isBackingUpToDrive.value = false
                }
            }
        }
    }

    fun getNextScheduledBackupTimeMs(): Long? =
        repository.driveBackupManager.getNextScheduledBackupTimeMs(
            settings.value.driveLastBackupTime,
            settings.value.driveAutoBackupEnabled && settings.value.driveConnectedEmail.isNotBlank()
        )

    private suspend fun executeDriveConnection(accessToken: String) {
        _isBackingUpToDrive.value = true
        val res = repository.driveBackupManager.syncRemoteBackupList(
            db = repository.db,
            prefs = repository.prefs,
            accessToken = accessToken
        )
        res.onSuccess { files ->
            if (repository.prefs.getSnapshot().driveAutoBackupEnabled) {
                repository.driveBackupManager.schedulePeriodicBackup()
            }
            _driveActionMessage.value = "Connected to Google Drive (${files.size} backup files in MR Shop Backup)"
        }.onFailure { err ->
            _driveActionMessage.value = err.message ?: "Failed to initialize MR Shop Backup folder"
        }
        _isBackingUpToDrive.value = false
    }

    private suspend fun executeManualDriveBackup(accessToken: String, formatOverride: String?) {
        _isBackingUpToDrive.value = true
        val res = repository.driveBackupManager.runBackup(
            db = repository.db,
            prefs = repository.prefs,
            accessToken = accessToken,
            manualOnly = true,
            formatOverride = formatOverride,
            firebaseSync = if (repository.firebaseSync.currentUserSummary() != null) repository.firebaseSync else null
        )
        res.onSuccess { records ->
            val totalSize = BackupHelper.formatFileSize(records.sumOf { it.fileSizeBytes })
            _driveActionMessage.value = "Verified encrypted backup uploaded (${records.size} file(s), $totalSize)"
        }.onFailure { err ->
            _driveActionMessage.value = err.message ?: "Google Drive backup failed"
        }
        _isBackingUpToDrive.value = false
    }

    private suspend fun executeRefreshDriveBackups(accessToken: String) {
        _isBackingUpToDrive.value = true
        val res = repository.driveBackupManager.syncRemoteBackupList(
            db = repository.db,
            prefs = repository.prefs,
            accessToken = accessToken
        )
        res.onSuccess { list ->
            _driveActionMessage.value = "Loaded ${list.size} backups from MR Shop Backup"
        }.onFailure { err ->
            _driveActionMessage.value = err.message ?: "Failed to load Drive backups"
        }
        _isBackingUpToDrive.value = false
    }

    private suspend fun executePrepareRestore(
        accessToken: String,
        record: DriveBackupRecordEntity,
        passphraseOverride: String
    ) {
        _isBackingUpToDrive.value = true
        val res = repository.driveBackupManager.prepareAndVerifyRestore(
            db = repository.db,
            prefs = repository.prefs,
            accessToken = accessToken,
            record = record,
            passphraseOverride = passphraseOverride
        )
        res.onSuccess { prepared ->
            _preparedRestore.value = prepared
        }.onFailure { err ->
            _driveActionMessage.value = err.message ?: "Backup verification failed — existing database preserved"
        }
        _isBackingUpToDrive.value = false
    }

    private suspend fun executeDeleteBackup(accessToken: String, record: DriveBackupRecordEntity) {
        _isBackingUpToDrive.value = true
        val res = repository.driveBackupManager.deleteBackupSafely(
            db = repository.db,
            accessToken = accessToken,
            record = record
        )
        res.onSuccess {
            _driveActionMessage.value = "Deleted ${record.fileName}"
        }.onFailure { err ->
            _driveActionMessage.value = err.message ?: "Delete blocked"
        }
        _isBackingUpToDrive.value = false
    }

    fun markAlertsRead() {
        viewModelScope.launch {
            repository.markAllAlertsRead()
        }
    }

    fun dismissDashboardLowStockBanner(signature: String) {
        viewModelScope.launch {
            repository.dismissDashboardLowStockBanner(signature)
        }
    }

    fun updateInventoryThresholdSettings(
        defaultThreshold: Int,
        useGlobalThreshold: Boolean,
        notifyLowStock: Boolean,
        applyToAllProducts: Boolean,
        onDone: (Result<Int>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.updateInventoryThresholdSettings(
                actor = currentUser.value,
                defaultThreshold = defaultThreshold,
                useGlobalThreshold = useGlobalThreshold,
                notifyLowStock = notifyLowStock,
                applyToAllProducts = applyToAllProducts
            )
            onDone(res)
        }
    }

    // ---- Tally Khata (ট্যালি খাতা) ----
    fun saveTallyPerson(
        existingUuid: String?,
        name: String,
        phone: String,
        address: String,
        photoData: String,
        notes: String,
        onDone: (Result<TallyPersonEntity>) -> Unit = {}
    ) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            onDone(repository.saveTallyPerson(actor, existingUuid, name, phone, address, photoData, notes))
        }
    }

    fun deleteTallyPerson(personUuid: String, onDone: (Result<Unit>) -> Unit = {}) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            onDone(repository.deleteTallyPerson(actor, personUuid))
        }
    }

    fun addTallyEntry(
        personUuid: String,
        entryType: String,
        amount: Double,
        purpose: String,
        notes: String = "",
        entryDate: Long = System.currentTimeMillis(),
        onDone: (Result<TallyEntryEntity>) -> Unit = {}
    ) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            onDone(
                repository.addTallyEntry(
                    actor = actor,
                    personUuid = personUuid,
                    entryType = entryType,
                    amount = amount,
                    purpose = purpose,
                    notes = notes,
                    entryDate = entryDate
                )
            )
        }
    }

    fun deleteTallyEntry(entry: TallyEntryEntity, onDone: (Result<Unit>) -> Unit = {}) {
        val actor = currentUser.value ?: return
        viewModelScope.launch {
            onDone(repository.deleteTallyEntry(actor, entry))
        }
    }

    // ---- Business AI Analyst (Firebase AI Logic) ----
    fun askBusinessAi(question: String) {
        val clean = question.trim()
        if (clean.isBlank() || _isAiGenerating.value) return
        val lang = settings.value.language
        if (!isOnline.value) {
            _aiError.value = if (lang == AppLanguage.BANGLA) {
                "AI বিশ্লেষণের জন্য ইন্টারনেট সংযোগ প্রয়োজন।"
            } else {
                "Internet connection is required for AI analysis."
            }
            return
        }

        val previousHistory = _aiMessages.value
        val userTurn = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = clean
        )
        _aiMessages.value = previousHistory + userTurn
        _aiError.value = null
        _aiStreamingText.value = ""
        _isAiGenerating.value = true

        viewModelScope.launch {
            try {
                val contextSummary = withContext(Dispatchers.Default) {
                    BusinessAnalyticsPromptBuilder.buildContext(
                        settings = settings.value,
                        products = repository.db.productDao().getAll(),
                        sales = repository.db.saleDao().getAllSales(),
                        saleItems = repository.db.saleDao().getAllSaleItems(),
                        expenses = repository.db.expenseDao().getAll(),
                        customers = repository.db.customerDao().getAll(),
                        suppliers = repository.db.supplierDao().getAll(),
                        cashBookEntries = repository.db.cashBookDao().getAll(),
                        tallyPersons = repository.db.tallyPersonDao().getAll(),
                        tallyEntries = repository.db.tallyEntryDao().getAll()
                    )
                }
                val fullAnswer = aiRepository.askQuestionStreaming(
                    question = clean,
                    liveContext = contextSummary.promptContext,
                    history = previousHistory,
                    language = lang,
                    onPartialText = { partial ->
                        _aiStreamingText.value = partial
                    }
                )
                _aiMessages.value = _aiMessages.value + AiChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = fullAnswer
                )
                _aiStreamingText.value = ""
            } catch (e: TimeoutCancellationException) {
                Log.e("MainViewModel", "Business AI request timed out", e)
                _aiError.value = if (lang == AppLanguage.BANGLA) {
                    "AI উত্তর দিতে বেশি সময় নিচ্ছে (টাইমআউট)। আবার চেষ্টা করুন।"
                } else {
                    "AI request timed out. Please try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Business AI failed", e)
                _aiError.value = e.localizedMessage ?: "AI analysis failed."
            } finally {
                _isAiGenerating.value = false
            }
        }
    }

    fun clearAiConversation() {
        _aiMessages.value = emptyList()
        _aiStreamingText.value = ""
        _aiError.value = null
    }

    class Factory(private val repository: ShopRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(repository) as T
        }
    }
}
