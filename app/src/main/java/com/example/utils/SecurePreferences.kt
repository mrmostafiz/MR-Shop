package com.example.utils

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mr_shop_prefs")

data class ShopSettingsState(
    val language: AppLanguage = AppLanguage.BANGLA,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val loggedInUserUuid: String? = null,
    val shopName: String = "MR Shop Electronics",
    val ownerName: String = "Owner",
    val shopAddress: String = "Dhaka, Bangladesh",
    val shopPhone: String = "+880 1700-000000",
    val shopEmail: String = "",
    val shopLogoUri: String = "",
    val facebookPageUrl: String = "",
    val invoiceLanguage: AppLanguage = AppLanguage.BANGLA,
    val shopProfileUpdatedAt: Long = 0L,
    val invoiceFooter: String = "ধন্যবাদ! আবার আসবেন। / Thank you for shopping with us!",
    val allowNegativeStock: Boolean = false,
    val openingCashBalance: Double = 0.0,
    val appsScriptUrl: String = "",
    val spreadsheetId: String = "",
    val lastSyncTimestamp: Long = 0L,
    val lastSyncMessage: String = "",
    val notifyLowStock: Boolean = true,
    val notifyNewSale: Boolean = true,
    val notifySyncStatus: Boolean = true,
    val notifyDueAlert: Boolean = true,
    val defaultMinStockThreshold: Int = 5,
    val useGlobalMinStockThreshold: Boolean = false,
    val dismissedLowStockSignature: String = "",
    val driveConnectedEmail: String = "",
    val driveFolderId: String = "",
    val driveAutoBackupEnabled: Boolean = true,
    val driveBackupFormat: String = "BOTH", // JSON, ZIP, BOTH
    val driveLastBackupTime: Long = 0L,
    val driveLastBackupStatus: String = "",
    val driveLastBackupSizeBytes: Long = 0L,
    val driveQuotaUsedBytes: Long = 0L,
    val driveQuotaLimitBytes: Long = 0L,
    val driveBackupPassphrase: String = "",
    // Firebase cloud sync status
    val firebaseUid: String = "",
    val firebaseConnectedEmail: String = "",
    val firebaseLastSyncTime: Long = 0L,
    val firebaseLastSyncStatus: String = "",
    // Biometric, PIN & Auto-lock security settings
    val globalBiometricEnabled: Boolean = true,
    val pinLoginEnabled: Boolean = true,
    val autoLockTimeoutSeconds: Long = 300L, // 5 min default; 0 = Never
    val lastBackgroundTime: Long = 0L,
    val lastAuthTime: Long = 0L,
    val lastBiometricUserUuid: String = "",
    // Cross-device backup key fingerprint
    val backupKeyFingerprint: String = "",
    // Multi-user Staff / Admin Cloud Shop binding & device status
    val shopOwnerUid: String = "",
    val shopOwnerEmail: String = "",
    val shopCode: String = "",
    val cloudMemberRole: String = "",
    val cloudDeviceStatus: String = "ACTIVE",
    val cloudAccessDocId: String = "",
    val cloudDeviceName: String = "",
    // Notice & Monthly Audit PDF tracking
    val readNoticeUuids: Set<String> = emptySet(),
    val uploadedMonthlyAuditPeriods: Set<String> = emptySet()
)

class SecurePreferences(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LOGGED_IN_USER_UUID = stringPreferencesKey("logged_in_user_uuid")
        val SHOP_NAME = stringPreferencesKey("shop_name")
        val OWNER_NAME = stringPreferencesKey("owner_name")
        val SHOP_ADDRESS = stringPreferencesKey("shop_address")
        val SHOP_PHONE = stringPreferencesKey("shop_phone")
        val SHOP_EMAIL = stringPreferencesKey("shop_email")
        val SHOP_LOGO_URI = stringPreferencesKey("shop_logo_uri")
        val FACEBOOK_PAGE_URL = stringPreferencesKey("facebook_page_url")
        val INVOICE_LANGUAGE = stringPreferencesKey("invoice_language")
        val SHOP_PROFILE_UPDATED_AT = longPreferencesKey("shop_profile_updated_at")
        val INVOICE_FOOTER = stringPreferencesKey("invoice_footer")
        val ALLOW_NEGATIVE_STOCK = booleanPreferencesKey("allow_negative_stock")
        val OPENING_CASH_BALANCE = doublePreferencesKey("opening_cash_balance")
        val ENCRYPTED_APPS_SCRIPT_URL = stringPreferencesKey("enc_apps_script_url")
        val ENCRYPTED_SPREADSHEET_ID = stringPreferencesKey("enc_spreadsheet_id")
        val LAST_SYNC_TIMESTAMP = longPreferencesKey("last_sync_timestamp")
        val LAST_SYNC_MESSAGE = stringPreferencesKey("last_sync_message")
        val NOTIFY_LOW_STOCK = booleanPreferencesKey("notify_low_stock")
        val NOTIFY_NEW_SALE = booleanPreferencesKey("notify_new_sale")
        val NOTIFY_SYNC_STATUS = booleanPreferencesKey("notify_sync_status")
        val NOTIFY_DUE_ALERT = booleanPreferencesKey("notify_due_alert")
        val DEFAULT_MIN_STOCK_THRESHOLD = intPreferencesKey("default_min_stock_threshold")
        val USE_GLOBAL_MIN_STOCK_THRESHOLD = booleanPreferencesKey("use_global_min_stock_threshold")
        val DISMISSED_LOW_STOCK_SIGNATURE = stringPreferencesKey("dismissed_low_stock_signature")
        val DRIVE_CONNECTED_EMAIL = stringPreferencesKey("drive_connected_email")
        val DRIVE_FOLDER_ID = stringPreferencesKey("drive_folder_id")
        val DRIVE_AUTO_BACKUP_ENABLED = booleanPreferencesKey("drive_auto_backup_enabled")
        val DRIVE_BACKUP_FORMAT = stringPreferencesKey("drive_backup_format")
        val DRIVE_LAST_BACKUP_TIME = longPreferencesKey("drive_last_backup_time")
        val DRIVE_LAST_BACKUP_STATUS = stringPreferencesKey("drive_last_backup_status")
        val DRIVE_LAST_BACKUP_SIZE = longPreferencesKey("drive_last_backup_size")
        val DRIVE_QUOTA_USED = longPreferencesKey("drive_quota_used")
        val DRIVE_QUOTA_LIMIT = longPreferencesKey("drive_quota_limit")
        val ENCRYPTED_DRIVE_MASTER_KEY = stringPreferencesKey("enc_drive_master_key")
        val ENCRYPTED_DRIVE_PASSPHRASE = stringPreferencesKey("enc_drive_passphrase")
        val BACKUP_KEY_FINGERPRINT = stringPreferencesKey("backup_key_fingerprint")

        // Firebase
        val FIREBASE_UID = stringPreferencesKey("firebase_uid")
        val FIREBASE_CONNECTED_EMAIL = stringPreferencesKey("firebase_connected_email")
        val FIREBASE_LAST_SYNC_TIME = longPreferencesKey("firebase_last_sync_time")
        val FIREBASE_LAST_SYNC_STATUS = stringPreferencesKey("firebase_last_sync_status")
        val DEVICE_ID = stringPreferencesKey("sync_device_id")

        // Security / Biometrics / PIN / Session Lock
        val GLOBAL_BIOMETRIC_ENABLED = booleanPreferencesKey("global_biometric_enabled")
        val PIN_LOGIN_ENABLED = booleanPreferencesKey("pin_login_enabled")
        val AUTO_LOCK_TIMEOUT_SECONDS = longPreferencesKey("auto_lock_timeout_seconds")
        val LAST_BACKGROUND_TIME = longPreferencesKey("last_background_time")
        val LAST_AUTH_TIME = longPreferencesKey("last_auth_time")
        val LAST_BIOMETRIC_USER_UUID = stringPreferencesKey("last_biometric_user_uuid")

        // Multi-user Cloud Shop binding & device status
        val SHOP_OWNER_UID = stringPreferencesKey("shop_owner_uid")
        val SHOP_OWNER_EMAIL = stringPreferencesKey("shop_owner_email")
        val SHOP_CODE = stringPreferencesKey("shop_code")
        val CLOUD_MEMBER_ROLE = stringPreferencesKey("cloud_member_role")
        val CLOUD_DEVICE_STATUS = stringPreferencesKey("cloud_device_status")
        val CLOUD_ACCESS_DOC_ID = stringPreferencesKey("cloud_access_doc_id")
        val CLOUD_DEVICE_NAME = stringPreferencesKey("cloud_device_name")

        // Notice & Monthly Audit PDF tracking
        val READ_NOTICE_UUIDS = stringPreferencesKey("read_notice_uuids")
        val UPLOADED_MONTHLY_AUDIT_PERIODS = stringPreferencesKey("uploaded_monthly_audit_periods")
    }

    private fun bioTokenKey(userUuid: String) =
        stringPreferencesKey("enc_bio_token_${userUuid.replace('-', '_')}")

    val settingsFlow: Flow<ShopSettingsState> = context.dataStore.data.map { prefs ->
        ShopSettingsState(
            language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.name)
            }.getOrDefault(ThemeMode.LIGHT),
            loggedInUserUuid = prefs[Keys.LOGGED_IN_USER_UUID]?.takeIf { it.isNotBlank() },
            shopName = prefs[Keys.SHOP_NAME] ?: "MR Shop Electronics",
            ownerName = prefs[Keys.OWNER_NAME] ?: "Owner",
            shopAddress = prefs[Keys.SHOP_ADDRESS] ?: "Dhaka, Bangladesh",
            shopPhone = prefs[Keys.SHOP_PHONE] ?: "+880 1700-000000",
            shopEmail = prefs[Keys.SHOP_EMAIL] ?: "",
            shopLogoUri = prefs[Keys.SHOP_LOGO_URI] ?: "",
            facebookPageUrl = prefs[Keys.FACEBOOK_PAGE_URL] ?: "",
            invoiceLanguage = AppLanguage.fromCode(prefs[Keys.INVOICE_LANGUAGE] ?: prefs[Keys.LANGUAGE]),
            shopProfileUpdatedAt = prefs[Keys.SHOP_PROFILE_UPDATED_AT] ?: 0L,
            invoiceFooter = prefs[Keys.INVOICE_FOOTER]
                ?: "ধন্যবাদ! আবার আসবেন। / Thank you for shopping with us!",
            allowNegativeStock = prefs[Keys.ALLOW_NEGATIVE_STOCK] ?: false,
            openingCashBalance = prefs[Keys.OPENING_CASH_BALANCE] ?: 0.0,
            appsScriptUrl = decrypt(prefs[Keys.ENCRYPTED_APPS_SCRIPT_URL] ?: ""),
            spreadsheetId = decrypt(prefs[Keys.ENCRYPTED_SPREADSHEET_ID] ?: ""),
            lastSyncTimestamp = prefs[Keys.LAST_SYNC_TIMESTAMP] ?: 0L,
            lastSyncMessage = prefs[Keys.LAST_SYNC_MESSAGE] ?: "",
            notifyLowStock = prefs[Keys.NOTIFY_LOW_STOCK] ?: true,
            notifyNewSale = prefs[Keys.NOTIFY_NEW_SALE] ?: true,
            notifySyncStatus = prefs[Keys.NOTIFY_SYNC_STATUS] ?: true,
            notifyDueAlert = prefs[Keys.NOTIFY_DUE_ALERT] ?: true,
            defaultMinStockThreshold = (prefs[Keys.DEFAULT_MIN_STOCK_THRESHOLD] ?: 5).coerceAtLeast(1),
            useGlobalMinStockThreshold = prefs[Keys.USE_GLOBAL_MIN_STOCK_THRESHOLD] ?: false,
            dismissedLowStockSignature = prefs[Keys.DISMISSED_LOW_STOCK_SIGNATURE] ?: "",
            driveConnectedEmail = prefs[Keys.DRIVE_CONNECTED_EMAIL] ?: "",
            driveFolderId = prefs[Keys.DRIVE_FOLDER_ID] ?: "",
            driveAutoBackupEnabled = prefs[Keys.DRIVE_AUTO_BACKUP_ENABLED] ?: true,
            driveBackupFormat = prefs[Keys.DRIVE_BACKUP_FORMAT] ?: "BOTH",
            driveLastBackupTime = prefs[Keys.DRIVE_LAST_BACKUP_TIME] ?: 0L,
            driveLastBackupStatus = prefs[Keys.DRIVE_LAST_BACKUP_STATUS] ?: "",
            driveLastBackupSizeBytes = prefs[Keys.DRIVE_LAST_BACKUP_SIZE] ?: 0L,
            driveQuotaUsedBytes = prefs[Keys.DRIVE_QUOTA_USED] ?: 0L,
            driveQuotaLimitBytes = prefs[Keys.DRIVE_QUOTA_LIMIT] ?: 0L,
            driveBackupPassphrase = decrypt(prefs[Keys.ENCRYPTED_DRIVE_PASSPHRASE] ?: ""),
            firebaseUid = prefs[Keys.FIREBASE_UID] ?: "",
            firebaseConnectedEmail = prefs[Keys.FIREBASE_CONNECTED_EMAIL] ?: "",
            firebaseLastSyncTime = prefs[Keys.FIREBASE_LAST_SYNC_TIME] ?: 0L,
            firebaseLastSyncStatus = prefs[Keys.FIREBASE_LAST_SYNC_STATUS] ?: "",
            globalBiometricEnabled = prefs[Keys.GLOBAL_BIOMETRIC_ENABLED] ?: true,
            pinLoginEnabled = prefs[Keys.PIN_LOGIN_ENABLED] ?: true,
            autoLockTimeoutSeconds = prefs[Keys.AUTO_LOCK_TIMEOUT_SECONDS] ?: 300L,
            lastBackgroundTime = prefs[Keys.LAST_BACKGROUND_TIME] ?: 0L,
            lastAuthTime = prefs[Keys.LAST_AUTH_TIME] ?: 0L,
            lastBiometricUserUuid = prefs[Keys.LAST_BIOMETRIC_USER_UUID] ?: "",
            backupKeyFingerprint = prefs[Keys.BACKUP_KEY_FINGERPRINT] ?: "",
            shopOwnerUid = prefs[Keys.SHOP_OWNER_UID] ?: "",
            shopOwnerEmail = prefs[Keys.SHOP_OWNER_EMAIL] ?: "",
            shopCode = prefs[Keys.SHOP_CODE] ?: "",
            cloudMemberRole = prefs[Keys.CLOUD_MEMBER_ROLE] ?: "",
            cloudDeviceStatus = prefs[Keys.CLOUD_DEVICE_STATUS] ?: "ACTIVE",
            cloudAccessDocId = prefs[Keys.CLOUD_ACCESS_DOC_ID] ?: "",
            cloudDeviceName = prefs[Keys.CLOUD_DEVICE_NAME] ?: "",
            readNoticeUuids = (prefs[Keys.READ_NOTICE_UUIDS] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet(),
            uploadedMonthlyAuditPeriods = (prefs[Keys.UPLOADED_MONTHLY_AUDIT_PERIODS] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toSet()
        )
    }

    suspend fun getSnapshot(): ShopSettingsState = settingsFlow.first()

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.code }
    }

    suspend fun setInvoiceLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.INVOICE_LANGUAGE] = language.code }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLoggedInUserUuid(userUuid: String?) {
        context.dataStore.edit {
            if (userUuid.isNullOrBlank()) {
                it.remove(Keys.LOGGED_IN_USER_UUID)
            } else {
                it[Keys.LOGGED_IN_USER_UUID] = userUuid
                it[Keys.LAST_AUTH_TIME] = System.currentTimeMillis()
                it[Keys.LAST_BACKGROUND_TIME] = 0L
            }
        }
    }

    suspend fun updateShopProfile(
        shopName: String,
        ownerName: String,
        shopAddress: String,
        shopPhone: String,
        shopEmail: String,
        shopLogoUri: String,
        invoiceFooter: String,
        facebookPageUrl: String = ""
    ): ShopSettingsState {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            it[Keys.SHOP_NAME] = shopName
            it[Keys.OWNER_NAME] = ownerName
            it[Keys.SHOP_ADDRESS] = shopAddress
            it[Keys.SHOP_PHONE] = shopPhone
            it[Keys.SHOP_EMAIL] = shopEmail
            it[Keys.SHOP_LOGO_URI] = shopLogoUri
            it[Keys.FACEBOOK_PAGE_URL] = facebookPageUrl
            it[Keys.INVOICE_FOOTER] = invoiceFooter
            it[Keys.SHOP_PROFILE_UPDATED_AT] = now
        }
        return getSnapshot()
    }

    suspend fun applySyncedShopProfile(
        shopName: String?,
        ownerName: String?,
        shopAddress: String?,
        shopPhone: String?,
        shopEmail: String?,
        shopLogoData: String?,
        facebookPageUrl: String?,
        invoiceFooter: String?,
        invoiceLanguageCode: String?,
        updatedAt: Long
    ): Boolean {
        var applied = false
        context.dataStore.edit { prefs ->
            val currentUpdated = prefs[Keys.SHOP_PROFILE_UPDATED_AT] ?: 0L
            if (updatedAt > currentUpdated) {
                if (!shopName.isNullOrBlank()) prefs[Keys.SHOP_NAME] = shopName
                if (ownerName != null) prefs[Keys.OWNER_NAME] = ownerName
                if (shopAddress != null) prefs[Keys.SHOP_ADDRESS] = shopAddress
                if (shopPhone != null) prefs[Keys.SHOP_PHONE] = shopPhone
                if (shopEmail != null) prefs[Keys.SHOP_EMAIL] = shopEmail
                if (shopLogoData != null) prefs[Keys.SHOP_LOGO_URI] = shopLogoData
                if (facebookPageUrl != null) prefs[Keys.FACEBOOK_PAGE_URL] = facebookPageUrl
                if (invoiceFooter != null) prefs[Keys.INVOICE_FOOTER] = invoiceFooter
                if (!invoiceLanguageCode.isNullOrBlank()) {
                    prefs[Keys.INVOICE_LANGUAGE] = AppLanguage.fromCode(invoiceLanguageCode).code
                }
                prefs[Keys.SHOP_PROFILE_UPDATED_AT] = updatedAt
                applied = true
            }
        }
        return applied
    }

    suspend fun setAllowNegativeStock(allowed: Boolean) {
        context.dataStore.edit { it[Keys.ALLOW_NEGATIVE_STOCK] = allowed }
    }

    suspend fun setOpeningCashBalance(amount: Double) {
        context.dataStore.edit { it[Keys.OPENING_CASH_BALANCE] = amount }
    }

    suspend fun setGoogleSheetsConfig(appsScriptUrl: String, spreadsheetId: String) {
        context.dataStore.edit {
            it[Keys.ENCRYPTED_APPS_SCRIPT_URL] = encrypt(appsScriptUrl.trim())
            it[Keys.ENCRYPTED_SPREADSHEET_ID] = encrypt(spreadsheetId.trim())
        }
    }

    suspend fun disconnectGoogleSheets() {
        context.dataStore.edit {
            it.remove(Keys.ENCRYPTED_APPS_SCRIPT_URL)
            it.remove(Keys.ENCRYPTED_SPREADSHEET_ID)
            it.remove(Keys.LAST_SYNC_TIMESTAMP)
            it.remove(Keys.LAST_SYNC_MESSAGE)
        }
    }

    suspend fun recordSyncStatus(timestamp: Long, message: String) {
        context.dataStore.edit {
            it[Keys.LAST_SYNC_TIMESTAMP] = timestamp
            it[Keys.LAST_SYNC_MESSAGE] = message
        }
    }

    suspend fun setNotificationPreferences(
        lowStock: Boolean,
        newSale: Boolean,
        syncStatus: Boolean,
        dueAlert: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.NOTIFY_LOW_STOCK] = lowStock
            it[Keys.NOTIFY_NEW_SALE] = newSale
            it[Keys.NOTIFY_SYNC_STATUS] = syncStatus
            it[Keys.NOTIFY_DUE_ALERT] = dueAlert
        }
    }

    suspend fun setInventoryThresholdSettings(
        defaultThreshold: Int,
        useGlobalThreshold: Boolean,
        notifyLowStock: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.DEFAULT_MIN_STOCK_THRESHOLD] = defaultThreshold.coerceAtLeast(1)
            it[Keys.USE_GLOBAL_MIN_STOCK_THRESHOLD] = useGlobalThreshold
            it[Keys.NOTIFY_LOW_STOCK] = notifyLowStock
            // Reset banner dismissal when threshold configuration changes so user sees updated warnings
            it.remove(Keys.DISMISSED_LOW_STOCK_SIGNATURE)
        }
    }

    suspend fun setDismissedLowStockSignature(signature: String) {
        context.dataStore.edit {
            if (signature.isBlank()) {
                it.remove(Keys.DISMISSED_LOW_STOCK_SIGNATURE)
            } else {
                it[Keys.DISMISSED_LOW_STOCK_SIGNATURE] = signature
            }
        }
    }

    suspend fun setDriveAccountConnected(email: String, folderId: String) {
        context.dataStore.edit {
            it[Keys.DRIVE_CONNECTED_EMAIL] = email
            if (folderId.isNotBlank()) it[Keys.DRIVE_FOLDER_ID] = folderId
        }
    }

    suspend fun setDriveFolderId(folderId: String) {
        context.dataStore.edit { it[Keys.DRIVE_FOLDER_ID] = folderId }
    }

    suspend fun setDriveBackupSettings(
        autoEnabled: Boolean,
        format: String,
        passphrase: String
    ) {
        context.dataStore.edit {
            it[Keys.DRIVE_AUTO_BACKUP_ENABLED] = autoEnabled
            it[Keys.DRIVE_BACKUP_FORMAT] = format
            it[Keys.ENCRYPTED_DRIVE_PASSPHRASE] = encrypt(passphrase)
        }
    }

    suspend fun recordDriveBackupResult(
        timestamp: Long,
        status: String,
        sizeBytes: Long,
        quotaUsed: Long,
        quotaLimit: Long
    ) {
        context.dataStore.edit {
            it[Keys.DRIVE_LAST_BACKUP_TIME] = timestamp
            it[Keys.DRIVE_LAST_BACKUP_STATUS] = status
            if (sizeBytes > 0) it[Keys.DRIVE_LAST_BACKUP_SIZE] = sizeBytes
            if (quotaUsed > 0) it[Keys.DRIVE_QUOTA_USED] = quotaUsed
            if (quotaLimit > 0) it[Keys.DRIVE_QUOTA_LIMIT] = quotaLimit
        }
    }

    suspend fun disconnectDriveAccount() {
        context.dataStore.edit {
            it.remove(Keys.DRIVE_CONNECTED_EMAIL)
            it.remove(Keys.DRIVE_FOLDER_ID)
            it.remove(Keys.DRIVE_LAST_BACKUP_STATUS)
            it.remove(Keys.DRIVE_QUOTA_USED)
            it.remove(Keys.DRIVE_QUOTA_LIMIT)
        }
    }

    suspend fun setFirebaseConnected(uid: String, email: String) {
        context.dataStore.edit {
            it[Keys.FIREBASE_UID] = uid
            it[Keys.FIREBASE_CONNECTED_EMAIL] = email
        }
    }

    suspend fun disconnectFirebase() {
        context.dataStore.edit {
            it.remove(Keys.FIREBASE_UID)
            it.remove(Keys.FIREBASE_CONNECTED_EMAIL)
            it.remove(Keys.FIREBASE_LAST_SYNC_STATUS)
            it.remove(Keys.SHOP_OWNER_UID)
            it.remove(Keys.SHOP_OWNER_EMAIL)
            it.remove(Keys.SHOP_CODE)
            it.remove(Keys.CLOUD_MEMBER_ROLE)
            it.remove(Keys.CLOUD_DEVICE_STATUS)
            it.remove(Keys.CLOUD_ACCESS_DOC_ID)
        }
    }

    suspend fun setCloudShopSession(
        ownerUid: String,
        ownerEmail: String,
        shopCode: String,
        memberRole: String,
        deviceStatus: String,
        accessDocId: String = ""
    ) {
        context.dataStore.edit {
            it[Keys.SHOP_OWNER_UID] = ownerUid
            it[Keys.SHOP_OWNER_EMAIL] = ownerEmail
            it[Keys.SHOP_CODE] = shopCode
            it[Keys.CLOUD_MEMBER_ROLE] = memberRole
            it[Keys.CLOUD_DEVICE_STATUS] = deviceStatus
            it[Keys.CLOUD_ACCESS_DOC_ID] = accessDocId
        }
    }

    suspend fun updateCloudDeviceStatus(
        deviceStatus: String,
        memberRole: String? = null,
        deviceName: String? = null
    ) {
        context.dataStore.edit {
            it[Keys.CLOUD_DEVICE_STATUS] = deviceStatus
            if (memberRole != null) it[Keys.CLOUD_MEMBER_ROLE] = memberRole
            if (deviceName != null) it[Keys.CLOUD_DEVICE_NAME] = deviceName
        }
    }

    suspend fun resetFirebaseLastSyncTime() {
        context.dataStore.edit {
            it[Keys.FIREBASE_LAST_SYNC_TIME] = 0L
            it.remove(Keys.FIREBASE_LAST_SYNC_STATUS)
        }
    }

    suspend fun recordFirebaseSync(timestamp: Long, status: String) {
        context.dataStore.edit {
            it[Keys.FIREBASE_LAST_SYNC_TIME] = timestamp
            it[Keys.FIREBASE_LAST_SYNC_STATUS] = status
        }
    }

    suspend fun getOrCreateDeviceId(): String {
        val prefs = context.dataStore.data.first()
        val existing = prefs[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = "Android_${java.util.UUID.randomUUID().toString().replace("-", "").take(12)}"
        context.dataStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun setSecuritySettings(
        globalBiometricEnabled: Boolean,
        pinLoginEnabled: Boolean,
        autoLockTimeoutSeconds: Long
    ) {
        context.dataStore.edit {
            it[Keys.GLOBAL_BIOMETRIC_ENABLED] = globalBiometricEnabled
            it[Keys.PIN_LOGIN_ENABLED] = pinLoginEnabled
            it[Keys.AUTO_LOCK_TIMEOUT_SECONDS] = autoLockTimeoutSeconds
        }
    }

    suspend fun recordBackgroundTime(timestamp: Long) {
        context.dataStore.edit { it[Keys.LAST_BACKGROUND_TIME] = timestamp }
    }

    suspend fun recordAuthTime(timestamp: Long) {
        context.dataStore.edit {
            it[Keys.LAST_AUTH_TIME] = timestamp
            it[Keys.LAST_BACKGROUND_TIME] = 0L
        }
    }

    suspend fun setLastBiometricUserUuid(userUuid: String) {
        context.dataStore.edit { it[Keys.LAST_BIOMETRIC_USER_UUID] = userUuid }
    }

    suspend fun storeBiometricToken(userUuid: String, token: String) {
        context.dataStore.edit {
            it[bioTokenKey(userUuid)] = encrypt(token)
            it[Keys.LAST_BIOMETRIC_USER_UUID] = userUuid
        }
    }

    suspend fun getBiometricToken(userUuid: String): String {
        val prefs = context.dataStore.data.first()
        return decrypt(prefs[bioTokenKey(userUuid)] ?: "")
    }

    suspend fun clearBiometricToken(userUuid: String) {
        context.dataStore.edit {
            it.remove(bioTokenKey(userUuid))
            if (it[Keys.LAST_BIOMETRIC_USER_UUID] == userUuid) {
                it.remove(Keys.LAST_BIOMETRIC_USER_UUID)
            }
        }
    }

    suspend fun clearAllBiometricTokens(userUuids: List<String>) {
        context.dataStore.edit { prefs ->
            userUuids.forEach { prefs.remove(bioTokenKey(it)) }
            prefs.remove(Keys.LAST_BIOMETRIC_USER_UUID)
        }
    }

    suspend fun markNoticeIdsRead(noticeUuids: Collection<String>) {
        if (noticeUuids.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.READ_NOTICE_UUIDS] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            current.addAll(noticeUuids.map { it.trim() }.filter { it.isNotBlank() })
            prefs[Keys.READ_NOTICE_UUIDS] = current.take(400).joinToString(",")
        }
    }

    suspend fun addUploadedMonthlyAuditPeriod(periodKey: String) {
        val clean = periodKey.trim()
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.UPLOADED_MONTHLY_AUDIT_PERIODS] ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .toMutableSet()
            current.add(clean)
            prefs[Keys.UPLOADED_MONTHLY_AUDIT_PERIODS] = current.sorted().joinToString(",")
        }
    }

    suspend fun getOrCreateDriveEncryptionKey(): ByteArray {
        val prefs = context.dataStore.data.first()
        val stored = decrypt(prefs[Keys.ENCRYPTED_DRIVE_MASTER_KEY] ?: "")
        if (stored.isNotBlank()) {
            val decoded = runCatching { Base64.decode(stored, Base64.NO_WRAP) }.getOrNull()
            if (decoded != null && decoded.size == 32) {
                if ((prefs[Keys.BACKUP_KEY_FINGERPRINT] ?: "").isBlank()) {
                    context.dataStore.edit { it[Keys.BACKUP_KEY_FINGERPRINT] = fingerprint(decoded) }
                }
                return decoded
            }
        }
        val keyBytes = ByteArray(32)
        java.security.SecureRandom().nextBytes(keyBytes)
        val b64 = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val fp = fingerprint(keyBytes)
        context.dataStore.edit {
            it[Keys.ENCRYPTED_DRIVE_MASTER_KEY] = encrypt(b64)
            it[Keys.BACKUP_KEY_FINGERPRINT] = fp
        }
        return keyBytes
    }

    suspend fun importDriveEncryptionKey(keyBytes: ByteArray) {
        require(keyBytes.size == 32) { "Encryption key must be 32 bytes (256-bit)" }
        val b64 = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val fp = fingerprint(keyBytes)
        context.dataStore.edit {
            it[Keys.ENCRYPTED_DRIVE_MASTER_KEY] = encrypt(b64)
            it[Keys.BACKUP_KEY_FINGERPRINT] = fp
        }
    }

    private fun fingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    // Android Keystore AES-256-GCM encryption for sensitive sync endpoints/IDs
    // Falls back gracefully in Robolectric unit tests where AndroidKeyStore may not be present.
    private fun getOrCreateAesKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val alias = "mr_shop_prefs_aes_key"
            val existing = keyStore.getKey(alias, null) as? SecretKey
            if (existing != null) return existing
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        val key = getOrCreateAesKey() ?: return "PLAIN:${Base64.encodeToString(plainText.toByteArray(), Base64.NO_WRAP)}"
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "GCM:$ivB64:$dataB64"
        } catch (_: Exception) {
            "PLAIN:${Base64.encodeToString(plainText.toByteArray(), Base64.NO_WRAP)}"
        }
    }

    private fun decrypt(cipherText: String): String {
        if (cipherText.isBlank()) return ""
        if (cipherText.startsWith("PLAIN:")) {
            return runCatching {
                String(Base64.decode(cipherText.removePrefix("PLAIN:"), Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")
        }
        if (!cipherText.startsWith("GCM:")) return cipherText
        val key = getOrCreateAesKey() ?: return ""
        return try {
            val parts = cipherText.split(":")
            if (parts.size != 3) return ""
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[2], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
