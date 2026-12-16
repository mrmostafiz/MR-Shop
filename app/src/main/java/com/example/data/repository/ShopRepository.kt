package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.database.MrShopDatabase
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
import com.example.data.entities.SupplierEntity
import com.example.data.entities.SyncQueueEntity
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.data.entities.UserEntity
import com.example.domain.models.AppPermission
import com.example.domain.models.InventoryAlertHelper
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PosCartItem
import com.example.domain.models.StockMovementType
import com.example.domain.models.SyncSummary
import com.example.domain.models.UserRole
import com.example.sync.SyncManager
import com.example.sync.api.AppsScriptApi
import com.example.sync.drive.DriveBackupManager
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.FirebaseUserSummary
import com.example.sync.firebase.ShopCloudAccessRepository
import com.example.sync.firebase.ShopNoticeCloud
import com.example.sync.firebase.SyncCoordinatorLock
import com.example.sync.queue.SyncPayloadMapper
import com.example.utils.DateTimeUtils
import com.example.utils.PasswordHasher
import com.example.utils.SecurePreferences
import com.example.utils.ShopNotificationHelper
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID

sealed class AuthResult {
    data class Success(val user: UserEntity) : AuthResult()
    data class Error(val reason: String) : AuthResult()
}

class ShopRepository(
    private val context: Context,
    val db: MrShopDatabase,
    val prefs: SecurePreferences,
    val syncManager: SyncManager,
    val driveBackupManager: DriveBackupManager = DriveBackupManager(context),
    val firebaseSync: FirebaseSyncRepository = FirebaseSyncRepository(context)
) {
    private val alertReconcileMutex = Mutex()
    val cloudAccess: ShopCloudAccessRepository by lazy { ShopCloudAccessRepository(firebaseSync) }

    val usersFlow: Flow<List<UserEntity>> = db.userDao().observeAll()
    val productsFlow: Flow<List<ProductEntity>> = db.productDao().observeAll()
    val lowStockProductsFlow: Flow<List<ProductEntity>> = combine(
        db.productDao().observeAll(),
        prefs.settingsFlow
    ) { products, settings ->
        InventoryAlertHelper.evaluate(products, settings).items.map { it.product }
    }.flowOn(Dispatchers.Default)
    val customersFlow: Flow<List<CustomerEntity>> = db.customerDao().observeAll()
    val suppliersFlow: Flow<List<SupplierEntity>> = db.supplierDao().observeAll()
    val salesFlow: Flow<List<SaleEntity>> = db.saleDao().observeAllSales()
    val saleItemsFlow: Flow<List<SaleItemEntity>> = db.saleDao().observeAllSaleItems()
    val paymentsFlow: Flow<List<PaymentEntity>> = db.paymentDao().observeAll()
    val expensesFlow: Flow<List<ExpenseEntity>> = db.expenseDao().observeAll()
    val stockMovementsFlow: Flow<List<StockMovementEntity>> = db.stockMovementDao().observeRecent()
    val cashBookFlow: Flow<List<CashBookEntryEntity>> = db.cashBookDao().observeAll()
    val syncQueueFlow: Flow<List<SyncQueueEntity>> = db.syncQueueDao().observeAll()
    val auditLogsFlow: Flow<List<AuditLogEntity>> = db.auditLogDao().observeRecent()
    val alertsFlow: Flow<List<AppAlertEntity>> = db.appAlertDao().observeAll()
    val unreadAlertsCountFlow: Flow<Int> = db.appAlertDao().observeUnreadCount()
    val driveBackupsFlow: Flow<List<DriveBackupRecordEntity>> = db.driveBackupDao().observeAll()
    val tallyPersonsFlow: Flow<List<TallyPersonEntity>> = db.tallyPersonDao().observeAll()
    val tallyEntriesFlow: Flow<List<TallyEntryEntity>> = db.tallyEntryDao().observeAll()
    val noticesFlow: Flow<List<ShopNoticeEntity>> = db.noticeDao().observeAll()

    fun observeTallyEntriesForPerson(personUuid: String): Flow<List<TallyEntryEntity>> =
        db.tallyEntryDao().observeForPerson(personUuid)

    val syncSummaryFlow: Flow<SyncSummary> = combine(
        db.syncQueueDao().observePendingCount(),
        db.syncQueueDao().observeSyncingCount(),
        db.syncQueueDao().observeSyncedCount(),
        db.syncQueueDao().observeFailedCount()
    ) { pending, syncing, synced, failed ->
        SyncSummary(pending, syncing, synced, failed)
    }

    suspend fun ensureSeeded() {
        db.withTransaction {
            if (db.userDao().count() == 0) {
                val admin = UserEntity(
                    username = "admin",
                    fullName = "Shop Administrator",
                    passwordHash = PasswordHasher.hashPassword("ChangeMe123!"),
                    role = UserRole.ADMINISTRATOR.name,
                    permissionsRaw = AppPermission.serialize(AppPermission.defaultForRole(UserRole.ADMINISTRATOR)),
                    mustChangePassword = true,
                    isActive = true
                )
                db.userDao().upsert(admin)
                enqueueSync("USERS", admin.uuid, "UPSERT", SyncPayloadMapper.userToJson(admin), admin.uuid)
            }
            if (db.customerDao().findDefault() == null) {
                val general = CustomerEntity(
                    name = "General Customer (সাধারণ ক্রেতা)",
                    phone = "",
                    address = "",
                    isDefault = true
                )
                db.customerDao().upsert(general)
                enqueueSync("CUSTOMERS", general.uuid, "UPSERT", SyncPayloadMapper.customerToJson(general), "system")
            }
        }
    }

    suspend fun login(username: String, password: String): AuthResult {
        ensureSeeded()
        val user = db.userDao().findByUsername(username.trim())
            ?: return AuthResult.Error("INVALID_CREDENTIALS")
        if (!user.isActive) return AuthResult.Error("ACCOUNT_DISABLED")
        if (!PasswordHasher.verifyPassword(password, user.passwordHash)) {
            return AuthResult.Error("INVALID_CREDENTIALS")
        }
        prefs.setLoggedInUserUuid(user.uuid)
        prefs.recordAuthTime(System.currentTimeMillis())
        logAudit(user, "LOGIN", "USERS", user.uuid, "User signed in with password")
        return AuthResult.Success(user)
    }

    suspend fun loginWithBiometric(userUuid: String): AuthResult {
        ensureSeeded()
        val settings = prefs.getSnapshot()
        if (!settings.globalBiometricEnabled) {
            return AuthResult.Error("BIOMETRIC_DISABLED")
        }
        val user = db.userDao().findByUuid(userUuid)
            ?: return AuthResult.Error("BIOMETRIC_REVOKED")
        if (!user.isActive) return AuthResult.Error("ACCOUNT_DISABLED")
        if (!user.biometricEnabled) return AuthResult.Error("BIOMETRIC_REVOKED")
        val token = prefs.getBiometricToken(user.uuid)
        if (token.isBlank()) return AuthResult.Error("BIOMETRIC_REVOKED")
        prefs.setLoggedInUserUuid(user.uuid)
        prefs.recordAuthTime(System.currentTimeMillis())
        logAudit(user, "LOGIN_BIOMETRIC", "USERS", user.uuid, "User signed in with biometric")
        return AuthResult.Success(user)
    }

    suspend fun loginWithPin(username: String, pin: String): AuthResult {
        ensureSeeded()
        val settings = prefs.getSnapshot()
        if (!settings.pinLoginEnabled) {
            return AuthResult.Error("PIN_DISABLED")
        }
        val cleanPin = pin.trim()
        if (!PasswordHasher.isValidPinFormat(cleanPin) && cleanPin.length !in 4..8) {
            return AuthResult.Error("INVALID_PIN")
        }
        val cleanUser = username.trim()
        val allUsers = db.userDao().getAll()
        val user = if (cleanUser.isNotBlank()) {
            allUsers.firstOrNull {
                it.username.equals(cleanUser, ignoreCase = true) ||
                    (settings.firebaseConnectedEmail.isNotBlank() &&
                        cleanUser.equals(settings.firebaseConnectedEmail.trim(), ignoreCase = true) &&
                        UserRole.fromName(it.role) == UserRole.ADMINISTRATOR)
            } ?: return AuthResult.Error("INVALID_CREDENTIALS")
        } else {
            allUsers.firstOrNull {
                it.isActive && it.pinHash.isNotBlank() && PasswordHasher.verifyFlexiblePin(cleanPin, it.pinHash)
            } ?: return AuthResult.Error("INVALID_PIN")
        }
        if (!user.isActive) return AuthResult.Error("ACCOUNT_DISABLED")
        if (user.pinHash.isBlank() || !PasswordHasher.verifyFlexiblePin(cleanPin, user.pinHash)) {
            return AuthResult.Error("INVALID_PIN")
        }
        prefs.setLoggedInUserUuid(user.uuid)
        prefs.recordAuthTime(System.currentTimeMillis())
        logAudit(user, "LOGIN_PIN", "USERS", user.uuid, "User signed in with PIN")
        return AuthResult.Success(user)
    }

    suspend fun loginWithGoogleAccount(googleUser: FirebaseUserSummary): AuthResult {
        ensureSeeded()
        val allUsers = db.userDao().getAll()
        val normalizedEmail = googleUser.email.trim().lowercase()

        val emailMatch = if (normalizedEmail.isNotBlank()) {
            allUsers.firstOrNull { it.username.trim().lowercase() == normalizedEmail }
        } else {
            null
        }
        if (emailMatch != null && !emailMatch.isActive) {
            return AuthResult.Error("ACCOUNT_DISABLED")
        }

        val target = emailMatch
            ?: allUsers.firstOrNull {
                it.isActive && it.username.equals("admin", ignoreCase = true)
            }
            ?: allUsers.firstOrNull {
                it.isActive && UserRole.fromName(it.role) == UserRole.ADMINISTRATOR
            }
            ?: allUsers.firstOrNull { it.isActive }
            ?: return AuthResult.Error("ACCOUNT_DISABLED")

        val cleanDisplayName = googleUser.displayName.trim()
        val shouldUpdateProfile = target.mustChangePassword ||
            (cleanDisplayName.isNotBlank() && target.fullName == "Shop Administrator")
        val resolvedUser = if (shouldUpdateProfile) {
            val updated = target.copy(
                fullName = if (cleanDisplayName.isNotBlank() && target.fullName == "Shop Administrator") {
                    cleanDisplayName
                } else {
                    target.fullName
                },
                mustChangePassword = false,
                updatedAt = System.currentTimeMillis()
            )
            db.userDao().upsert(updated)
            updated
        } else {
            target
        }

        prefs.setLoggedInUserUuid(resolvedUser.uuid)
        prefs.recordAuthTime(System.currentTimeMillis())
        prefs.setFirebaseConnected(googleUser.uid, googleUser.email)
        val emailTag = googleUser.email.ifBlank { googleUser.uid }
        logAudit(resolvedUser, "LOGIN_GOOGLE", "USERS", resolvedUser.uuid, "User signed in with Google ($emailTag)")
        return AuthResult.Success(resolvedUser)
    }

    suspend fun loginCloudMemberWithGoogle(
        googleUser: FirebaseUserSummary,
        role: UserRole,
        permissions: Set<AppPermission>,
        displayNameOverride: String = "",
        remotePinHash: String = ""
    ): AuthResult {
        ensureSeeded()
        val cleanEmail = googleUser.email.trim().lowercase()
        val resolvedName = displayNameOverride.trim().ifBlank {
            googleUser.displayName.trim().ifBlank {
                cleanEmail.substringBefore("@").ifBlank { "Member" }
            }
        }
        val allUsers = db.userDao().getAll()
        val existingByEmail = if (cleanEmail.isNotBlank()) {
            allUsers.firstOrNull { it.username.trim().lowercase() == cleanEmail }
        } else null

        val target = if (role == UserRole.ADMINISTRATOR) {
            existingByEmail
                ?: allUsers.firstOrNull { it.isActive && it.username.equals("admin", ignoreCase = true) }
                ?: allUsers.firstOrNull { it.isActive && UserRole.fromName(it.role) == UserRole.ADMINISTRATOR }
        } else {
            existingByEmail
        }

        val now = System.currentTimeMillis()
        val resolvedPermsRaw = AppPermission.serialize(
            if (role == UserRole.ADMINISTRATOR) AppPermission.defaultForRole(UserRole.ADMINISTRATOR) else permissions
        )

        val resolvedUser = if (target != null) {
            val mergedPin = remotePinHash.trim().takeIf { it.isNotBlank() } ?: target.pinHash
            val updated = target.copy(
                username = if (role != UserRole.ADMINISTRATOR && cleanEmail.isNotBlank()) cleanEmail else target.username,
                fullName = if (target.fullName == "Shop Administrator" || role != UserRole.ADMINISTRATOR) resolvedName else target.fullName,
                role = role.name,
                permissionsRaw = resolvedPermsRaw,
                pinHash = mergedPin,
                mustChangePassword = false,
                isActive = true,
                updatedAt = now
            )
            db.userDao().upsert(updated)
            updated
        } else {
            val created = UserEntity(
                username = cleanEmail.ifBlank { "staff_${googleUser.uid.take(8)}" },
                fullName = resolvedName,
                passwordHash = PasswordHasher.hashPassword(UUID.randomUUID().toString()),
                role = role.name,
                permissionsRaw = resolvedPermsRaw,
                pinHash = remotePinHash.trim(),
                mustChangePassword = false,
                isActive = true,
                createdAt = now,
                updatedAt = now
            )
            val newId = db.userDao().upsert(created)
            created.copy(id = newId)
        }

        prefs.setLoggedInUserUuid(resolvedUser.uuid)
        prefs.recordAuthTime(now)
        prefs.setFirebaseConnected(googleUser.uid, googleUser.email)
        val emailTag = googleUser.email.ifBlank { googleUser.uid }
        logAudit(resolvedUser, "LOGIN_GOOGLE", "USERS", resolvedUser.uuid, "Cloud sign-in ($emailTag, ${role.name})")
        return AuthResult.Success(resolvedUser)
    }

    suspend fun completeMandatoryPinSetup(userUuid: String, pin: String): Result<UserEntity> {
        val cleanPin = pin.trim()
        if (!PasswordHasher.isValidPinFormat(cleanPin)) {
            return Result.failure(IllegalArgumentException("PIN must be 6-8 digits"))
        }
        return runCatching {
            val user = db.userDao().findByUuid(userUuid) ?: throw IllegalStateException("User not found")
            val updated = user.copy(
                pinHash = PasswordHasher.hashPin(cleanPin),
                mustChangePassword = false,
                updatedAt = System.currentTimeMillis()
            )
            db.userDao().upsert(updated)
            logAudit(updated, "SET_MANDATORY_PIN", "USERS", userUuid, "Mandatory 6-8 digit PIN configured")
            updated
        }
    }

    suspend fun changeOwnPin(userUuid: String, currentPin: String, newPin: String): Result<Unit> {
        val cleanNewPin = newPin.trim()
        if (!PasswordHasher.isValidPinFormat(cleanNewPin)) {
            return Result.failure(IllegalArgumentException("PIN must be 6-8 digits"))
        }
        return runCatching {
            val user = db.userDao().findByUuid(userUuid) ?: throw IllegalStateException("User not found")
            if (user.pinHash.isNotBlank() && !PasswordHasher.verifyFlexiblePin(currentPin.trim(), user.pinHash)) {
                throw IllegalStateException("INVALID_CURRENT_PIN")
            }
            val updated = user.copy(
                pinHash = PasswordHasher.hashPin(cleanNewPin),
                mustChangePassword = false,
                updatedAt = System.currentTimeMillis()
            )
            db.userDao().upsert(updated)
            logAudit(updated, "CHANGE_PIN", "USERS", userUuid, "User changed own PIN")
        }
    }

    suspend fun resetPinAfterEmailVerification(targetUserUuid: String, newPin: String): Result<Unit> {
        val cleanPin = newPin.trim()
        if (!PasswordHasher.isValidPinFormat(cleanPin)) {
            return Result.failure(IllegalArgumentException("PIN must be 6-8 digits"))
        }
        return runCatching {
            val user = db.userDao().findByUuid(targetUserUuid) ?: throw IllegalStateException("User not found")
            val updated = user.copy(
                pinHash = PasswordHasher.hashPin(cleanPin),
                mustChangePassword = false,
                updatedAt = System.currentTimeMillis()
            )
            db.userDao().upsert(updated)
            prefs.recordAuthTime(System.currentTimeMillis())
            logAudit(updated, "FORGOT_PIN_RESET", "USERS", targetUserUuid, "PIN reset after Gmail verification")
        }
    }

    suspend fun setUserBiometricEnabled(userUuid: String, enabled: Boolean): Result<Unit> {
        return runCatching {
            val user = db.userDao().findByUuid(userUuid) ?: throw IllegalStateException("User not found")
            val updated = user.copy(biometricEnabled = enabled, updatedAt = System.currentTimeMillis())
            db.userDao().upsert(updated)
            if (enabled) {
                val randomToken = ByteArray(32).also { SecureRandom().nextBytes(it) }
                prefs.storeBiometricToken(userUuid, Base64.encodeToString(randomToken, Base64.NO_WRAP))
                logAudit(updated, "ENABLE_BIOMETRIC", "USERS", userUuid, "Biometric login enrolled")
            } else {
                prefs.clearBiometricToken(userUuid)
                logAudit(updated, "DISABLE_BIOMETRIC", "USERS", userUuid, "Biometric login disabled")
            }
        }
    }

    suspend fun setUserPin(actor: UserEntity, targetUuid: String, pin: String): Result<Unit> {
        val isSelf = actor.uuid == targetUuid
        if (!isSelf && !hasPermission(actor, AppPermission.MANAGE_USERS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        val cleanPin = pin.trim()
        if (cleanPin.isNotEmpty() && !PasswordHasher.isValidPinFormat(cleanPin)) {
            return Result.failure(IllegalArgumentException("PIN must be 6-8 digits"))
        }
        return runCatching {
            val user = db.userDao().findByUuid(targetUuid) ?: throw IllegalStateException("User not found")
            val newHash = if (cleanPin.isEmpty()) "" else PasswordHasher.hashPin(cleanPin)
            val updated = user.copy(pinHash = newHash, updatedAt = System.currentTimeMillis())
            db.userDao().upsert(updated)
            logAudit(actor, if (cleanPin.isEmpty()) "CLEAR_PIN" else "SET_PIN", "USERS", targetUuid, "PIN updated for ${user.username}")
        }
    }

    suspend fun revokeUserSessionsAndBiometrics(actor: UserEntity, targetUuid: String): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_USERS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val target = db.userDao().findByUuid(targetUuid) ?: throw IllegalStateException("User not found")
            val now = System.currentTimeMillis()
            val updated = target.copy(
                biometricEnabled = false,
                sessionRevokedAt = now,
                updatedAt = now
            )
            db.userDao().upsert(updated)
            prefs.clearBiometricToken(targetUuid)
            if (prefs.getSnapshot().loggedInUserUuid == targetUuid) {
                prefs.setLoggedInUserUuid(null)
            }
            logAudit(actor, "REVOKE_SESSION", "USERS", targetUuid, "Revoked biometric & sessions for ${target.username}")
        }
    }

    suspend fun setBackupProtected(uuid: String, isProtected: Boolean) {
        db.driveBackupDao().updateProtected(uuid, isProtected)
    }

    suspend fun logout(currentUser: UserEntity?) {
        if (currentUser != null) {
            logAudit(currentUser, "LOGOUT", "USERS", currentUser.uuid, "User signed out")
        }
        prefs.setLoggedInUserUuid(null)
    }

    suspend fun changePassword(userUuid: String, newPassword: String): UserEntity? {
        val existing = db.userDao().findByUuid(userUuid) ?: return null
        val updated = existing.copy(
            passwordHash = PasswordHasher.hashPassword(newPassword),
            mustChangePassword = false,
            updatedAt = System.currentTimeMillis()
        )
        db.userDao().upsert(updated)
        logAudit(updated, "CHANGE_PASSWORD", "USERS", updated.uuid, "Password updated")
        return updated
    }

    suspend fun saveUser(
        actor: UserEntity,
        existingUuid: String?,
        username: String,
        fullName: String,
        rawPassword: String?,
        role: UserRole,
        permissions: Set<AppPermission>,
        isActive: Boolean
    ): Result<UserEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_USERS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            val existing = existingUuid?.let { db.userDao().findByUuid(it) }
            val passwordHash = when {
                !rawPassword.isNullOrBlank() -> PasswordHasher.hashPassword(rawPassword)
                existing != null -> existing.passwordHash
                else -> throw IllegalArgumentException("Password is required")
            }
            val user = UserEntity(
                id = existing?.id ?: 0L,
                uuid = existing?.uuid ?: UUID.randomUUID().toString(),
                username = username.trim(),
                fullName = fullName.trim(),
                passwordHash = passwordHash,
                role = role.name,
                permissionsRaw = AppPermission.serialize(permissions),
                pinHash = existing?.pinHash ?: "",
                biometricEnabled = existing?.biometricEnabled ?: false,
                sessionRevokedAt = existing?.sessionRevokedAt ?: 0L,
                mustChangePassword = existing?.mustChangePassword ?: false,
                isActive = isActive,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                syncStatus = "PENDING"
            )
            db.withTransaction {
                db.userDao().upsert(user)
                enqueueSync("USERS", user.uuid, "UPSERT", SyncPayloadMapper.userToJson(user), actor.uuid)
                logAuditInternal(actor, "SAVE_USER", "USERS", user.uuid, "Saved user ${user.username} (${role.name})")
            }
            syncManager.scheduleImmediateSync()
            user
        }
    }

    suspend fun deleteUser(actor: UserEntity, targetUuid: String): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_USERS) || actor.uuid == targetUuid) {
            return Result.failure(SecurityException("Cannot delete user"))
        }
        return runCatching {
            db.withTransaction {
                db.userDao().deleteByUuid(targetUuid)
                enqueueSync("USERS", targetUuid, "DELETE", "{\"uuid\":\"$targetUuid\"}", actor.uuid)
                logAuditInternal(actor, "DELETE_USER", "USERS", targetUuid, "Deleted user")
            }
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun findProductByBarcode(barcode: String): ProductEntity? =
        db.productDao().findByBarcode(barcode.trim())

    suspend fun findProductForPosScan(rawCode: String): ProductEntity? =
        findProductForPosScanCandidates(listOf(rawCode))

    suspend fun findProductForPosScanCandidates(rawCodes: List<String>): ProductEntity? {
        for (raw in rawCodes) {
            for (candidate in extractScanCodeCandidates(raw)) {
                val found = db.productDao().findActiveByScanCode(candidate)
                if (found != null) return found
            }
        }
        return null
    }

    suspend fun findProductForProductScreenScan(rawCode: String): ProductEntity? =
        findProductForProductScreenScanCandidates(listOf(rawCode))

    suspend fun findProductForProductScreenScanCandidates(rawCodes: List<String>): ProductEntity? {
        for (raw in rawCodes) {
            for (candidate in extractScanCodeCandidates(raw)) {
                val found = db.productDao().findAnyByScanCode(candidate)
                if (found != null) return found
            }
        }
        return null
    }

    fun normalizeScannedBarcode(rawCode: String): String {
        val cleaned = rawCode
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .trim()
        val candidates = extractScanCodeCandidates(cleaned)
        return candidates.firstOrNull { !it.startsWith("{") } ?: cleaned
    }

    internal fun extractScanCodeCandidates(rawCode: String): List<String> {
        val sanitized = rawCode
            .replace(Regex("[\\u0000-\\u0009\\u000B\\u000C\\u000E-\\u001C\\u001E-\\u001F\\u007F]"), "")
            .replace('\u001D', ';')
            .trim()
        if (sanitized.isEmpty()) return emptyList()

        val candidates = linkedSetOf<String>()
        fun addWithVariants(code: String) {
            val c = code.replace(Regex("[\\u0000-\\u001F\\u007F]"), "").trim()
            if (c.isEmpty()) return
            candidates.add(c)
            val noSpaces = c.replace(Regex("\\s+"), "")
            if (noSpaces.isNotEmpty()) candidates.add(noSpaces)
            // UPC-A (12 digits) <-> EAN-13 with leading zero (13 digits)
            if (noSpaces.length == 12 && noSpaces.all { it.isDigit() }) {
                candidates.add("0$noSpaces")
            } else if (noSpaces.length == 13 && noSpaces.startsWith("0") && noSpaces.all { it.isDigit() }) {
                candidates.add(noSpaces.substring(1))
            }
            // Trim leading URL path if barcode came from a QR URL (only alphanumeric/dash tail)
            if ((c.startsWith("http://", ignoreCase = true) || c.startsWith("https://", ignoreCase = true))) {
                val tail = c.substringBefore('?').substringBefore('#').trimEnd('/').substringAfterLast('/').trim()
                if (tail.length in 4..48) candidates.add(tail)
            }
        }

        addWithVariants(sanitized)
        if (sanitized.startsWith("{") && sanitized.endsWith("}")) {
            runCatching {
                val obj = JSONObject(sanitized)
                listOf("barcode", "sku", "code", "serial", "serialOrImei", "imei").forEach { key ->
                    val v = obj.optString(key, "").trim()
                    if (v.isNotEmpty()) addWithVariants(v)
                }
            }
        }
        sanitized.split('\n', ';', '|', ',').forEach { part ->
            val cleanPart = part.trim()
            val eqIdx = cleanPart.indexOf('=')
            val colonIdx = cleanPart.indexOf(':')
            val sepIdx = listOf(eqIdx, colonIdx).filter { it > 0 }.minOrNull()
            if (sepIdx != null && !cleanPart.startsWith("http", ignoreCase = true)) {
                val value = cleanPart.substring(sepIdx + 1).trim()
                if (value.isNotEmpty()) addWithVariants(value)
            }
        }
        return candidates.toList()
    }

    suspend fun isBarcodeDuplicate(barcode: String, excludeProductId: Long): Boolean {
        if (barcode.isBlank()) return false
        return db.productDao().countDuplicateBarcode(barcode.trim(), excludeProductId) > 0
    }

    suspend fun saveProduct(actor: UserEntity, product: ProductEntity): Result<ProductEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_PRODUCTS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            val isNew = product.id == 0L
            lateinit var saved: ProductEntity
            db.withTransaction {
                val existing = if (!isNew) db.productDao().findById(product.id) else null
                val toSave = product.copy(
                    updatedAt = now,
                    createdAt = existing?.createdAt ?: now,
                    syncStatus = "PENDING"
                )
                val newId = db.productDao().upsert(toSave)
                saved = toSave.copy(id = if (toSave.id > 0) toSave.id else newId)
                enqueueSync("PRODUCTS", saved.uuid, "UPSERT", SyncPayloadMapper.productToJson(saved), actor.uuid)

                if (isNew && saved.currentStock > 0) {
                    val movement = StockMovementEntity(
                        productId = saved.id,
                        productUuid = saved.uuid,
                        productName = saved.name,
                        movementType = StockMovementType.OPENING.name,
                        quantityDelta = saved.currentStock,
                        stockBefore = 0,
                        stockAfter = saved.currentStock,
                        unitCost = saved.purchasePrice,
                        notes = "Opening stock on product creation",
                        userId = actor.uuid
                    )
                    db.stockMovementDao().insert(movement)
                    enqueueSync("STOCK_HISTORY", movement.uuid, "UPSERT", SyncPayloadMapper.stockMovementToJson(movement), actor.uuid)
                }
                logAuditInternal(actor, if (isNew) "CREATE_PRODUCT" else "UPDATE_PRODUCT", "PRODUCTS", saved.uuid, saved.name)
            }
            reconcileLowStockAlerts()
            syncManager.scheduleImmediateSync()
            saved
        }
    }

    suspend fun bulkImportProducts(actor: UserEntity, products: List<ProductEntity>): Result<Int> {
        if (!hasPermission(actor, AppPermission.MANAGE_PRODUCTS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            var count = 0
            db.withTransaction {
                for (p in products) {
                    val newId = db.productDao().upsert(p)
                    val saved = p.copy(id = newId)
                    enqueueSync("PRODUCTS", saved.uuid, "UPSERT", SyncPayloadMapper.productToJson(saved), actor.uuid)
                    if (saved.currentStock > 0) {
                        val mv = StockMovementEntity(
                            productId = saved.id,
                            productUuid = saved.uuid,
                            productName = saved.name,
                            movementType = StockMovementType.OPENING.name,
                            quantityDelta = saved.currentStock,
                            stockBefore = 0,
                            stockAfter = saved.currentStock,
                            unitCost = saved.purchasePrice,
                            notes = "Bulk CSV import",
                            userId = actor.uuid
                        )
                        db.stockMovementDao().insert(mv)
                        enqueueSync("STOCK_HISTORY", mv.uuid, "UPSERT", SyncPayloadMapper.stockMovementToJson(mv), actor.uuid)
                    }
                    count++
                }
                logAuditInternal(actor, "BULK_IMPORT", "PRODUCTS", "batch", "Imported $count products")
            }
            reconcileLowStockAlerts()
            syncManager.scheduleImmediateSync()
            count
        }
    }

    /**
     * Deletes a product only if it has no historical sales/stock movements; otherwise deactivates it.
     */
    suspend fun deleteProductSafely(actor: UserEntity, product: ProductEntity): Result<Boolean> {
        if (!hasPermission(actor, AppPermission.MANAGE_PRODUCTS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val hasSales = db.productDao().countSalesForProduct(product.id) > 0
            val hasMovements = db.productDao().countMovementsForProduct(product.id) > 0
            val hardDeleted = !hasSales && !hasMovements
            db.withTransaction {
                if (hardDeleted) {
                    db.productDao().deleteById(product.id)
                    enqueueSync("PRODUCTS", product.uuid, "DELETE", "{\"uuid\":\"${product.uuid}\"}", actor.uuid)
                    logAuditInternal(actor, "DELETE_PRODUCT", "PRODUCTS", product.uuid, "Deleted ${product.name}")
                } else {
                    val deactivated = product.copy(
                        status = "INACTIVE",
                        updatedAt = System.currentTimeMillis(),
                        syncStatus = "PENDING"
                    )
                    db.productDao().upsert(deactivated)
                    enqueueSync("PRODUCTS", deactivated.uuid, "UPSERT", SyncPayloadMapper.productToJson(deactivated), actor.uuid)
                    logAuditInternal(actor, "DEACTIVATE_PRODUCT", "PRODUCTS", product.uuid, "Deactivated ${product.name} (has history)")
                }
            }
            reconcileLowStockAlerts(sendSystemNotifications = false)
            syncManager.scheduleImmediateSync()
            hardDeleted
        }
    }

    suspend fun recordStockMovementAtomic(
        actor: UserEntity,
        productId: Long,
        movementType: StockMovementType,
        quantity: Int,
        unitCost: Double,
        isPositiveAdjustment: Boolean = movementType.isAddition,
        supplierId: Long? = null,
        paidToSupplier: Double = 0.0,
        paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
        notes: String = ""
    ): Result<StockMovementEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_STOCK)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        if (quantity <= 0) return Result.failure(IllegalArgumentException("Quantity must be positive"))
        val settings = prefs.getSnapshot()

        return runCatching {
            lateinit var savedMovement: StockMovementEntity
            lateinit var updatedProduct: ProductEntity
            db.withTransaction {
                val product = db.productDao().findById(productId)
                    ?: throw IllegalStateException("Product not found")
                val delta = when (movementType) {
                    StockMovementType.ADJUSTMENT -> if (isPositiveAdjustment) quantity else -quantity
                    else -> if (movementType.isAddition) quantity else -quantity
                }
                val newStock = product.currentStock + delta
                if (newStock < 0 && !settings.allowNegativeStock) {
                    throw IllegalStateException("NEGATIVE_STOCK_BLOCKED")
                }

                val now = System.currentTimeMillis()
                updatedProduct = product.copy(
                    currentStock = newStock,
                    purchasePrice = if (movementType == StockMovementType.PURCHASE && unitCost > 0) unitCost else product.purchasePrice,
                    updatedAt = now,
                    syncStatus = "PENDING"
                )
                db.productDao().upsert(updatedProduct)
                enqueueSync("PRODUCTS", updatedProduct.uuid, "UPSERT", SyncPayloadMapper.productToJson(updatedProduct), actor.uuid)

                savedMovement = StockMovementEntity(
                    productId = product.id,
                    productUuid = product.uuid,
                    productName = product.name,
                    movementType = movementType.name,
                    quantityDelta = delta,
                    stockBefore = product.currentStock,
                    stockAfter = newStock,
                    unitCost = if (unitCost > 0) unitCost else product.purchasePrice,
                    notes = notes,
                    userId = actor.uuid,
                    createdAt = now
                )
                db.stockMovementDao().insert(savedMovement)
                enqueueSync("STOCK_HISTORY", savedMovement.uuid, "UPSERT", SyncPayloadMapper.stockMovementToJson(savedMovement), actor.uuid)

                if (movementType == StockMovementType.PURCHASE && supplierId != null) {
                    val supplier = db.supplierDao().findById(supplierId)
                    if (supplier != null) {
                        val totalPurchaseCost = quantity * unitCost
                        val paid = paidToSupplier.coerceIn(0.0, totalPurchaseCost)
                        val due = (totalPurchaseCost - paid).coerceAtLeast(0.0)
                        val updatedSupplier = supplier.copy(
                            totalPurchased = supplier.totalPurchased + totalPurchaseCost,
                            totalPaid = supplier.totalPaid + paid,
                            totalDue = supplier.totalDue + due,
                            updatedAt = now
                        )
                        db.supplierDao().upsert(updatedSupplier)
                        enqueueSync("SUPPLIERS", updatedSupplier.uuid, "UPSERT", SyncPayloadMapper.supplierToJson(updatedSupplier), actor.uuid)

                        if (paid > 0) {
                            val pay = PaymentEntity(
                                referenceType = "PURCHASE",
                                referenceUuid = savedMovement.uuid,
                                partyType = "SUPPLIER",
                                partyId = supplier.id,
                                partyName = supplier.name,
                                amount = paid,
                                paymentMethod = paymentMethod.name,
                                direction = "OUT",
                                notes = "Purchase: ${product.name} x$quantity",
                                userId = actor.uuid,
                                paymentDate = now
                            )
                            db.paymentDao().upsert(pay)
                            enqueueSync("PAYMENTS", pay.uuid, "UPSERT", SyncPayloadMapper.paymentToJson(pay), actor.uuid)
                            if (paymentMethod == PaymentMethodType.CASH) {
                                appendCashBookEntryInternal("CASH_OUT", "SUPPLIER_PAYMENT", pay.uuid, "Purchase from ${supplier.name}", paid, actor.uuid, now)
                            }
                        }
                    }
                }

                logAuditInternal(actor, "STOCK_${movementType.name}", "STOCK_HISTORY", savedMovement.uuid, "${product.name}: $delta -> $newStock")
            }
            reconcileLowStockAlerts()
            syncManager.scheduleImmediateSync()
            savedMovement
        }
    }

    /**
     * Atomic POS Sale Creation:
     * 1. Validates stock (prevents negative stock unless admin enabled)
     * 2. Saves SaleEntity & SaleItemEntity rows
     * 3. Reduces ProductEntity stock & inserts StockMovementEntity (SALE)
     * 4. Records PaymentEntity ONLY for paidAmount > 0
     * 5. Records CashBookEntryEntity ONLY if paidAmount > 0 and paymentMethod == CASH
     * 6. Updates CustomerEntity totals (totalPurchase, totalPaid, totalDue)
     * 7. Queues SyncQueueEntity events & AuditLog
     */
    suspend fun createSaleAtomic(
        actor: UserEntity,
        cartItems: List<PosCartItem>,
        invoiceDiscount: Double,
        paidAmount: Double,
        paymentMethod: PaymentMethodType,
        customPaymentMethod: String,
        selectedCustomer: CustomerEntity?,
        manualCustomerName: String,
        manualCustomerPhone: String,
        notes: String,
        defaultWalkInName: String = "সাধারণ ক্রেতা"
    ): Result<SaleEntity> {
        if (!hasPermission(actor, AppPermission.CREATE_SALES)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        if (cartItems.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cart is empty"))
        }
        val settings = prefs.getSnapshot()

        return runCatching {
            val now = System.currentTimeMillis()
            val subtotal = cartItems.sumOf { it.lineTotal }
            val cleanDiscount = invoiceDiscount.coerceIn(0.0, subtotal)
            val grandTotal = (subtotal - cleanDiscount).coerceAtLeast(0.0)
            val cleanPaid = paidAmount.coerceIn(0.0, grandTotal)
            val dueAmount = (grandTotal - cleanPaid).coerceAtLeast(0.0)
            val totalCost = cartItems.sumOf { it.lineCost }
            val grossProfit = grandTotal - totalCost

            lateinit var savedSale: SaleEntity
            val updatedProducts = mutableListOf<ProductEntity>()

            db.withTransaction {
                // Resolve customer: saved dropdown selection OR manual/default walk-in (only save new customer if credit due > 0)
                var customerEntity: CustomerEntity? = selectedCustomer
                val cleanManualName = manualCustomerName.trim()
                val cleanManualPhone = manualCustomerPhone.trim()
                if (customerEntity == null && cleanManualName.isNotBlank() && dueAmount > 0.0) {
                    val createdCustomer = CustomerEntity(
                        name = cleanManualName,
                        phone = cleanManualPhone,
                        createdAt = now,
                        updatedAt = now
                    )
                    val cid = db.customerDao().upsert(createdCustomer)
                    customerEntity = createdCustomer.copy(id = cid)
                    enqueueSync("CUSTOMERS", customerEntity.uuid, "UPSERT", SyncPayloadMapper.customerToJson(customerEntity), actor.uuid)
                }
                val finalCustomerName = customerEntity?.name
                    ?: cleanManualName.ifEmpty { defaultWalkInName }
                val finalCustomerPhone = customerEntity?.phone ?: cleanManualPhone

                val saleUuid = UUID.randomUUID().toString()
                val invoiceNumber = DateTimeUtils.generateInvoiceNumber()

                val sale = SaleEntity(
                    uuid = saleUuid,
                    invoiceNumber = invoiceNumber,
                    customerId = customerEntity?.id,
                    customerUuid = customerEntity?.uuid ?: "",
                    customerName = finalCustomerName,
                    customerPhone = finalCustomerPhone,
                    subtotal = subtotal,
                    discountAmount = cleanDiscount,
                    grandTotal = grandTotal,
                    paidAmount = cleanPaid,
                    dueAmount = dueAmount,
                    totalPurchaseCost = totalCost,
                    grossProfit = grossProfit,
                    paymentMethod = paymentMethod.name,
                    customPaymentMethod = customPaymentMethod.trim(),
                    notes = notes.trim(),
                    userId = actor.uuid,
                    userName = actor.fullName,
                    saleDate = now,
                    createdAt = now,
                    updatedAt = now
                )
                val saleId = db.saleDao().upsertSale(sale)
                savedSale = sale.copy(id = saleId)
                enqueueSync("SALES", savedSale.uuid, "UPSERT", SyncPayloadMapper.saleToJson(savedSale), actor.uuid)

                // Process items & deduct stock
                val saleItemEntities = mutableListOf<SaleItemEntity>()
                for (cartItem in cartItems) {
                    val freshProduct = db.productDao().findById(cartItem.product.id)
                        ?: throw IllegalStateException("Product missing: ${cartItem.product.name}")
                    val newStock = freshProduct.currentStock - cartItem.quantity
                    if (newStock < 0 && !settings.allowNegativeStock) {
                        throw IllegalStateException("NEGATIVE_STOCK_BLOCKED:${freshProduct.name}")
                    }
                    val updatedProduct = freshProduct.copy(
                        currentStock = newStock,
                        updatedAt = now,
                        syncStatus = "PENDING"
                    )
                    db.productDao().upsert(updatedProduct)
                    updatedProducts.add(updatedProduct)
                    enqueueSync("PRODUCTS", updatedProduct.uuid, "UPSERT", SyncPayloadMapper.productToJson(updatedProduct), actor.uuid)

                    val movement = StockMovementEntity(
                        productId = freshProduct.id,
                        productUuid = freshProduct.uuid,
                        productName = freshProduct.name,
                        movementType = StockMovementType.SALE.name,
                        quantityDelta = -cartItem.quantity,
                        stockBefore = freshProduct.currentStock,
                        stockAfter = newStock,
                        unitCost = freshProduct.purchasePrice,
                        referenceUuid = savedSale.uuid,
                        notes = "Invoice $invoiceNumber",
                        userId = actor.uuid,
                        createdAt = now
                    )
                    db.stockMovementDao().insert(movement)
                    enqueueSync("STOCK_HISTORY", movement.uuid, "UPSERT", SyncPayloadMapper.stockMovementToJson(movement), actor.uuid)

                    val lineEntity = SaleItemEntity(
                        saleId = saleId,
                        saleUuid = savedSale.uuid,
                        productId = freshProduct.id,
                        productUuid = freshProduct.uuid,
                        productName = freshProduct.name,
                        sku = freshProduct.sku,
                        quantity = cartItem.quantity,
                        unitPrice = cartItem.unitPrice,
                        purchasePrice = freshProduct.purchasePrice,
                        discount = cartItem.itemDiscount,
                        lineTotal = cartItem.lineTotal,
                        lineProfit = cartItem.lineProfit,
                        warrantyPeriod = freshProduct.warrantyPeriod,
                        serialOrImei = freshProduct.serialOrImei
                    )
                    saleItemEntities.add(lineEntity)
                    enqueueSync("SALE_ITEMS", lineEntity.uuid, "UPSERT", SyncPayloadMapper.saleItemToJson(lineEntity), actor.uuid)
                }
                db.saleDao().upsertSaleItems(saleItemEntities)

                // Separate payment ledger — NEVER count unpaid due as cash received
                if (cleanPaid > 0.0) {
                    val payment = PaymentEntity(
                        referenceType = "SALE",
                        referenceUuid = savedSale.uuid,
                        partyType = "CUSTOMER",
                        partyId = customerEntity?.id,
                        partyName = finalCustomerName,
                        amount = cleanPaid,
                        paymentMethod = paymentMethod.name,
                        customPaymentMethod = customPaymentMethod.trim(),
                        direction = "IN",
                        notes = "Invoice $invoiceNumber",
                        userId = actor.uuid,
                        paymentDate = now
                    )
                    db.paymentDao().upsert(payment)
                    enqueueSync("PAYMENTS", payment.uuid, "UPSERT", SyncPayloadMapper.paymentToJson(payment), actor.uuid)

                    if (paymentMethod == PaymentMethodType.CASH) {
                        appendCashBookEntryInternal(
                            entryType = "CASH_IN",
                            sourceType = "SALE",
                            referenceUuid = savedSale.uuid,
                            description = "Sale $invoiceNumber ($finalCustomerName)",
                            amount = cleanPaid,
                            userId = actor.uuid,
                            timestamp = now
                        )
                    }
                }

                // Update customer ledger
                if (customerEntity != null) {
                    val updatedCust = customerEntity.copy(
                        totalPurchase = customerEntity.totalPurchase + grandTotal,
                        totalPaid = customerEntity.totalPaid + cleanPaid,
                        totalDue = customerEntity.totalDue + dueAmount,
                        updatedAt = now
                    )
                    db.customerDao().upsert(updatedCust)
                    enqueueSync("CUSTOMERS", updatedCust.uuid, "UPSERT", SyncPayloadMapper.customerToJson(updatedCust), actor.uuid)
                }

                logAuditInternal(
                    actor,
                    "CREATE_SALE",
                    "SALES",
                    savedSale.uuid,
                    "Invoice $invoiceNumber Total=$grandTotal Paid=$cleanPaid Due=$dueAmount"
                )
            }

            reconcileLowStockAlerts()
            if (settings.notifyNewSale) {
                createAlertIfAbsent(
                    alertKey = "sale_${savedSale.uuid}",
                    title = "New Sale: ${savedSale.invoiceNumber}",
                    message = "${savedSale.customerName} — ৳${savedSale.grandTotal.toInt()}",
                    type = "SALE"
                )
            }
            if (dueAmount > 0 && settings.notifyDueAlert) {
                createAlertIfAbsent(
                    alertKey = "due_${savedSale.uuid}",
                    title = "Customer Due Recorded",
                    message = "${savedSale.customerName}: ৳${dueAmount.toInt()}",
                    type = "DUE"
                )
            }
            syncManager.scheduleImmediateSync()
            savedSale
        }
    }

    suspend fun getSaleItems(saleId: Long): List<SaleItemEntity> =
        db.saleDao().getItemsForSale(saleId)

    suspend fun processSaleReturnAtomic(
        actor: UserEntity,
        sale: SaleEntity,
        item: SaleItemEntity,
        returnQty: Int
    ): Result<Unit> {
        if (!hasPermission(actor, AppPermission.CREATE_SALES) && !hasPermission(actor, AppPermission.MANAGE_STOCK)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        val returnable = item.quantity - item.returnedQuantity
        if (returnQty <= 0 || returnQty > returnable) {
            return Result.failure(IllegalArgumentException("Invalid return quantity"))
        }

        return runCatching {
            val now = System.currentTimeMillis()
            val unitNet = item.lineTotal / item.quantity.coerceAtLeast(1)
            val refundAmount = unitNet * returnQty
            val costRecovered = item.purchasePrice * returnQty
            val profitReversed = refundAmount - costRecovered

            db.withTransaction {
                val product = db.productDao().findById(item.productId)
                if (product != null) {
                    val updatedProduct = product.copy(
                        currentStock = product.currentStock + returnQty,
                        updatedAt = now,
                        syncStatus = "PENDING"
                    )
                    db.productDao().upsert(updatedProduct)
                    enqueueSync("PRODUCTS", updatedProduct.uuid, "UPSERT", SyncPayloadMapper.productToJson(updatedProduct), actor.uuid)

                    val mv = StockMovementEntity(
                        productId = product.id,
                        productUuid = product.uuid,
                        productName = product.name,
                        movementType = StockMovementType.RETURN.name,
                        quantityDelta = returnQty,
                        stockBefore = product.currentStock,
                        stockAfter = updatedProduct.currentStock,
                        unitCost = item.purchasePrice,
                        referenceUuid = sale.uuid,
                        notes = "Return from ${sale.invoiceNumber}",
                        userId = actor.uuid,
                        createdAt = now
                    )
                    db.stockMovementDao().insert(mv)
                    enqueueSync("STOCK_HISTORY", mv.uuid, "UPSERT", SyncPayloadMapper.stockMovementToJson(mv), actor.uuid)
                }

                val updatedSaleItem = item.copy(returnedQuantity = item.returnedQuantity + returnQty)
                db.saleDao().updateSaleItem(updatedSaleItem)
                enqueueSync("SALE_ITEMS", updatedSaleItem.uuid, "UPSERT", SyncPayloadMapper.saleItemToJson(updatedSaleItem), actor.uuid)

                val newGrand = (sale.grandTotal - refundAmount).coerceAtLeast(0.0)
                val dueReduction = minOf(sale.dueAmount, refundAmount)
                val cashRefund = (refundAmount - dueReduction).coerceAtLeast(0.0)
                val updatedSale = sale.copy(
                    grandTotal = newGrand,
                    dueAmount = (sale.dueAmount - dueReduction).coerceAtLeast(0.0),
                    paidAmount = (sale.paidAmount - cashRefund).coerceAtLeast(0.0),
                    totalPurchaseCost = (sale.totalPurchaseCost - costRecovered).coerceAtLeast(0.0),
                    grossProfit = sale.grossProfit - profitReversed,
                    updatedAt = now
                )
                db.saleDao().upsertSale(updatedSale)
                enqueueSync("SALES", updatedSale.uuid, "UPSERT", SyncPayloadMapper.saleToJson(updatedSale), actor.uuid)

                if (cashRefund > 0) {
                    val refundPay = PaymentEntity(
                        referenceType = "REFUND",
                        referenceUuid = sale.uuid,
                        partyType = "CUSTOMER",
                        partyId = sale.customerId,
                        partyName = sale.customerName,
                        amount = cashRefund,
                        paymentMethod = PaymentMethodType.CASH.name,
                        direction = "OUT",
                        notes = "Return refund ${sale.invoiceNumber}",
                        userId = actor.uuid,
                        paymentDate = now
                    )
                    db.paymentDao().upsert(refundPay)
                    enqueueSync("PAYMENTS", refundPay.uuid, "UPSERT", SyncPayloadMapper.paymentToJson(refundPay), actor.uuid)
                    appendCashBookEntryInternal("CASH_OUT", "REFUND", sale.uuid, "Return refund ${sale.invoiceNumber}", cashRefund, actor.uuid, now)
                }

                if (sale.customerId != null) {
                    val cust = db.customerDao().findById(sale.customerId)
                    if (cust != null) {
                        val updatedCust = cust.copy(
                            totalPurchase = (cust.totalPurchase - refundAmount).coerceAtLeast(0.0),
                            totalPaid = (cust.totalPaid - cashRefund).coerceAtLeast(0.0),
                            totalDue = (cust.totalDue - dueReduction).coerceAtLeast(0.0),
                            updatedAt = now
                        )
                        db.customerDao().upsert(updatedCust)
                        enqueueSync("CUSTOMERS", updatedCust.uuid, "UPSERT", SyncPayloadMapper.customerToJson(updatedCust), actor.uuid)
                    }
                }
                logAuditInternal(actor, "SALE_RETURN", "SALES", sale.uuid, "Returned ${item.productName} x$returnQty")
            }
            reconcileLowStockAlerts(sendSystemNotifications = false)
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun saveExpenseAtomic(
        actor: UserEntity,
        title: String,
        category: String,
        amount: Double,
        expenseDate: Long,
        paymentMethod: PaymentMethodType,
        customPaymentMethod: String,
        description: String,
        receiptImageUri: String
    ): Result<ExpenseEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_EXPENSES)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            lateinit var saved: ExpenseEntity
            db.withTransaction {
                val expense = ExpenseEntity(
                    title = title.trim(),
                    category = category.trim(),
                    amount = amount,
                    expenseDate = expenseDate,
                    paymentMethod = paymentMethod.name,
                    customPaymentMethod = customPaymentMethod.trim(),
                    description = description.trim(),
                    receiptImageUri = receiptImageUri,
                    userId = actor.uuid,
                    createdAt = now,
                    updatedAt = now
                )
                val id = db.expenseDao().upsert(expense)
                saved = expense.copy(id = id)
                enqueueSync("EXPENSES", saved.uuid, "UPSERT", SyncPayloadMapper.expenseToJson(saved), actor.uuid)

                val pay = PaymentEntity(
                    referenceType = "EXPENSE",
                    referenceUuid = saved.uuid,
                    partyType = "EXPENSE",
                    partyName = saved.title,
                    amount = amount,
                    paymentMethod = paymentMethod.name,
                    customPaymentMethod = customPaymentMethod.trim(),
                    direction = "OUT",
                    notes = saved.category,
                    userId = actor.uuid,
                    paymentDate = expenseDate
                )
                db.paymentDao().upsert(pay)
                enqueueSync("PAYMENTS", pay.uuid, "UPSERT", SyncPayloadMapper.paymentToJson(pay), actor.uuid)

                if (paymentMethod == PaymentMethodType.CASH) {
                    appendCashBookEntryInternal("CASH_OUT", "EXPENSE", saved.uuid, "${saved.title} (${saved.category})", amount, actor.uuid, expenseDate)
                }
                logAuditInternal(actor, "CREATE_EXPENSE", "EXPENSES", saved.uuid, "${saved.title}: $amount")
            }
            syncManager.scheduleImmediateSync()
            saved
        }
    }

    suspend fun saveCustomer(actor: UserEntity, customer: CustomerEntity): Result<CustomerEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            val toSave = customer.copy(updatedAt = now)
            lateinit var saved: CustomerEntity
            db.withTransaction {
                val id = db.customerDao().upsert(toSave)
                saved = toSave.copy(id = if (toSave.id > 0) toSave.id else id)
                enqueueSync("CUSTOMERS", saved.uuid, "UPSERT", SyncPayloadMapper.customerToJson(saved), actor.uuid)
                logAuditInternal(actor, "SAVE_CUSTOMER", "CUSTOMERS", saved.uuid, saved.name)
            }
            syncManager.scheduleImmediateSync()
            saved
        }
    }

    suspend fun deleteCustomerSafely(actor: UserEntity, customer: CustomerEntity): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS) || customer.isDefault) {
            return Result.failure(SecurityException("Cannot delete customer"))
        }
        return runCatching {
            val hasSales = db.customerDao().countSalesForCustomer(customer.id) > 0
            db.withTransaction {
                if (hasSales) {
                    db.customerDao().softDelete(customer.id, System.currentTimeMillis())
                } else {
                    db.customerDao().deleteById(customer.id)
                }
                enqueueSync("CUSTOMERS", customer.uuid, "DELETE", "{\"uuid\":\"${customer.uuid}\"}", actor.uuid)
                logAuditInternal(actor, "DELETE_CUSTOMER", "CUSTOMERS", customer.uuid, customer.name)
            }
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun saveSupplier(actor: UserEntity, supplier: SupplierEntity): Result<SupplierEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS) && !hasPermission(actor, AppPermission.MANAGE_STOCK)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            lateinit var saved: SupplierEntity
            db.withTransaction {
                val id = db.supplierDao().upsert(supplier.copy(updatedAt = now))
                saved = supplier.copy(id = if (supplier.id > 0) supplier.id else id, updatedAt = now)
                enqueueSync("SUPPLIERS", saved.uuid, "UPSERT", SyncPayloadMapper.supplierToJson(saved), actor.uuid)
                logAuditInternal(actor, "SAVE_SUPPLIER", "SUPPLIERS", saved.uuid, saved.name)
            }
            syncManager.scheduleImmediateSync()
            saved
        }
    }

    suspend fun collectCustomerDueAtomic(
        actor: UserEntity,
        customerId: Long,
        amount: Double,
        paymentMethod: PaymentMethodType,
        customPaymentMethod: String,
        notes: String
    ): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_PAYMENTS) && !hasPermission(actor, AppPermission.CREATE_SALES)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        if (amount <= 0) return Result.failure(IllegalArgumentException("Amount must be positive"))
        return runCatching {
            val now = System.currentTimeMillis()
            lateinit var custName: String
            db.withTransaction {
                val cust = db.customerDao().findById(customerId) ?: throw IllegalStateException("Customer not found")
                val collect = minOf(amount, cust.totalDue.coerceAtLeast(amount))
                val updated = cust.copy(
                    totalPaid = cust.totalPaid + collect,
                    totalDue = (cust.totalDue - collect).coerceAtLeast(0.0),
                    updatedAt = now
                )
                custName = updated.name
                db.customerDao().upsert(updated)
                enqueueSync("CUSTOMERS", updated.uuid, "UPSERT", SyncPayloadMapper.customerToJson(updated), actor.uuid)

                val pay = PaymentEntity(
                    referenceType = "DUE_COLLECTION",
                    referenceUuid = updated.uuid,
                    partyType = "CUSTOMER",
                    partyId = updated.id,
                    partyName = updated.name,
                    amount = collect,
                    paymentMethod = paymentMethod.name,
                    customPaymentMethod = customPaymentMethod.trim(),
                    direction = "IN",
                    notes = notes.ifBlank { "Due collection" },
                    userId = actor.uuid,
                    paymentDate = now
                )
                db.paymentDao().upsert(pay)
                enqueueSync("PAYMENTS", pay.uuid, "UPSERT", SyncPayloadMapper.paymentToJson(pay), actor.uuid)

                if (paymentMethod == PaymentMethodType.CASH) {
                    appendCashBookEntryInternal("CASH_IN", "DUE_COLLECTION", pay.uuid, "Due collected: ${updated.name}", collect, actor.uuid, now)
                }
                logAuditInternal(actor, "COLLECT_DUE", "CUSTOMERS", updated.uuid, "${updated.name}: $collect")
            }
            createAlertIfAbsent("due_pay_${now / 1000}", "Payment Received", "$custName — ৳${amount.toInt()}", "DUE")
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun paySupplierDueAtomic(
        actor: UserEntity,
        supplierId: Long,
        amount: Double,
        paymentMethod: PaymentMethodType,
        customPaymentMethod: String,
        notes: String
    ): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_PAYMENTS) && !hasPermission(actor, AppPermission.MANAGE_STOCK)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        if (amount <= 0) return Result.failure(IllegalArgumentException("Amount must be positive"))
        return runCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                val sup = db.supplierDao().findById(supplierId) ?: throw IllegalStateException("Supplier not found")
                val updated = sup.copy(
                    totalPaid = sup.totalPaid + amount,
                    totalDue = (sup.totalDue - amount).coerceAtLeast(0.0),
                    updatedAt = now
                )
                db.supplierDao().upsert(updated)
                enqueueSync("SUPPLIERS", updated.uuid, "UPSERT", SyncPayloadMapper.supplierToJson(updated), actor.uuid)

                val pay = PaymentEntity(
                    referenceType = "SUPPLIER_PAYMENT",
                    referenceUuid = updated.uuid,
                    partyType = "SUPPLIER",
                    partyId = updated.id,
                    partyName = updated.name,
                    amount = amount,
                    paymentMethod = paymentMethod.name,
                    customPaymentMethod = customPaymentMethod.trim(),
                    direction = "OUT",
                    notes = notes.ifBlank { "Supplier due payment" },
                    userId = actor.uuid,
                    paymentDate = now
                )
                db.paymentDao().upsert(pay)
                enqueueSync("PAYMENTS", pay.uuid, "UPSERT", SyncPayloadMapper.paymentToJson(pay), actor.uuid)

                if (paymentMethod == PaymentMethodType.CASH) {
                    appendCashBookEntryInternal("CASH_OUT", "SUPPLIER_PAYMENT", pay.uuid, "Paid supplier: ${updated.name}", amount, actor.uuid, now)
                }
                logAuditInternal(actor, "PAY_SUPPLIER", "SUPPLIERS", updated.uuid, "${updated.name}: $amount")
            }
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun setOpeningCashAtomic(actor: UserEntity, amount: Double): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_PAYMENTS) && !hasPermission(actor, AppPermission.CHANGE_SETTINGS)) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            prefs.setOpeningCashBalance(amount)
            db.withTransaction {
                val entry = CashBookEntryEntity(
                    entryType = "OPENING",
                    sourceType = "MANUAL",
                    description = "Opening Cash Balance",
                    amount = amount,
                    balanceAfter = amount,
                    entryDate = now,
                    userId = actor.uuid,
                    createdAt = now
                )
                db.cashBookDao().insert(entry)
                enqueueSync("CASH_BOOK", entry.uuid, "UPSERT", SyncPayloadMapper.cashBookToJson(entry), actor.uuid)
            }
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun retryFailedSyncs() {
        val retried = db.syncQueueDao().retryAllFailed(System.currentTimeMillis())
        if (retried > 0) {
            syncManager.scheduleImmediateSync()
        }
    }

    /**
     * Pushes ONLY pending/failed delta events under a process-wide mutex and optionally
     * performs an incremental pull of recent remote changes. Returns Pair(pushedCount, errorOrNull).
     */
    suspend fun pushPendingDeltaNow(pullRemote: Boolean = false): Pair<Int, String?> {
        return SyncCoordinatorLock.mutex.withLock {
            val settings = prefs.getSnapshot()
            val sheetsConfigured = settings.appsScriptUrl.isNotBlank()
            val deviceAllowed = settings.cloudDeviceStatus !in listOf("BLOCKED", "REVOKED", "PENDING")
            val firebaseSignedIn = firebaseSync.currentUserSummary() != null && deviceAllowed
            if (!sheetsConfigured && !firebaseSignedIn) return@withLock 0 to null

            // Recover any rows left in SYNCING if process was killed mid-batch
            db.syncQueueDao().resetStuckSyncing(System.currentTimeMillis())

            // Recover items that were previously marked FAILED solely by a Google Sheets 401/403 error
            // now that Firebase Cloud sync runs independently.
            if (firebaseSignedIn) {
                db.syncQueueDao().retrySheetsAuthFailed(System.currentTimeMillis())
            }

            val syncDao = db.syncQueueDao()
            val needsBootstrap = firebaseSignedIn && settings.firebaseLastSyncTime == 0L
            val unsyncedCount = syncDao.countUnsyncedTotal()
            if (unsyncedCount == 0 && !needsBootstrap && !(pullRemote && firebaseSignedIn)) {
                return@withLock 0 to null
            }

            val sheetsApi = AppsScriptApi()
            var totalSynced = 0
            var lastError: String? = null
            var sheetsWarning: String? = null
            var skipSheetsThisRun = false

            if (needsBootstrap) {
                val backfill = firebaseSync.backfillLocalRecordsIfNeeded(db, prefs)
                if (backfill.isSuccess) {
                    val count = backfill.getOrDefault(0)
                    totalSynced += count
                    prefs.recordFirebaseSync(System.currentTimeMillis(), "Initial cloud sync ($count)")
                } else {
                    lastError = backfill.exceptionOrNull()?.message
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
                    val res = firebaseSync.syncQueueBatch(batch)
                    if (res.isSuccess) {
                        firebaseOk = true
                        firebaseAccepted = res.getOrDefault(batchUuids)
                    } else {
                        firebaseOk = false
                        firebaseError = res.exceptionOrNull()?.message ?: "Firestore sync error"
                    }
                }

                var sheetsOk = !sheetsConfigured || skipSheetsThisRun
                var sheetsAccepted = batchUuids
                var sheetsError = ""

                if (sheetsConfigured && !skipSheetsThisRun) {
                    val res = sheetsApi.syncBatch(
                        webAppUrl = settings.appsScriptUrl,
                        spreadsheetId = settings.spreadsheetId,
                        events = batch
                    )
                    sheetsOk = res.success
                    sheetsAccepted = res.acceptedEventUuids.ifEmpty { batchUuids }
                    sheetsError = res.errorMessage
                    if (!sheetsOk && (sheetsError.contains("401") || sheetsError.contains("403"))) {
                        // Do not keep hammering an unauthorized Apps Script endpoint on subsequent batches
                        skipSheetsThisRun = true
                    }
                }

                if (firebaseSignedIn && firebaseOk) {
                    // Firebase succeeded: commit Firebase-synced events so optional Sheets errors
                    // never clog the cloud sync queue or block pulling changes from PC.
                    if (firebaseAccepted.isNotEmpty()) {
                        syncDao.updateStatusBatch(firebaseAccepted, "SYNCED", System.currentTimeMillis())
                        totalSynced += firebaseAccepted.size
                    }
                    val fbRejected = batchUuids.filterNot { it in firebaseAccepted }
                    if (fbRejected.isNotEmpty()) {
                        syncDao.markFailedBatch(fbRejected, "Partial Firebase rejection", System.currentTimeMillis())
                    }
                    if (sheetsConfigured && !sheetsOk && sheetsError.isNotBlank()) {
                        sheetsWarning = sheetsError
                        prefs.recordSyncStatus(System.currentTimeMillis(), sheetsError)
                    }
                } else if (!firebaseSignedIn && sheetsOk) {
                    if (sheetsAccepted.isNotEmpty()) {
                        syncDao.updateStatusBatch(sheetsAccepted, "SYNCED", System.currentTimeMillis())
                        totalSynced += sheetsAccepted.size
                    }
                    val gsRejected = batchUuids.filterNot { it in sheetsAccepted }
                    if (gsRejected.isNotEmpty()) {
                        syncDao.markFailedBatch(gsRejected, "Partial Sheets rejection", System.currentTimeMillis())
                    }
                } else {
                    val combinedErr = listOfNotNull(
                        firebaseError.takeIf { !firebaseOk && it.isNotBlank() },
                        sheetsError.takeIf { !sheetsOk && it.isNotBlank() }
                    ).joinToString(" | ").ifBlank { "Sync failed" }
                    syncDao.markFailedBatch(batchUuids, combinedErr, System.currentTimeMillis())
                    if (firebaseSignedIn && !firebaseOk) {
                        prefs.recordFirebaseSync(System.currentTimeMillis(), "FAILED: $firebaseError")
                    }
                    if (sheetsConfigured && !sheetsOk && sheetsError.isNotBlank()) {
                        prefs.recordSyncStatus(System.currentTimeMillis(), sheetsError)
                    }
                    lastError = combinedErr
                    break
                }
            }

            var pulled = 0
            if (pullRemote && firebaseSignedIn && lastError == null) {
                val pullRes = firebaseSync.pullAndMergeShopRecords(db, settings.firebaseLastSyncTime, prefs)
                if (pullRes.isSuccess) {
                    pulled = pullRes.getOrDefault(0)
                } else {
                    lastError = pullRes.exceptionOrNull()?.message ?: "Firestore pull error"
                    prefs.recordFirebaseSync(System.currentTimeMillis(), "PULL_FAILED: $lastError")
                }
            }

            if (pulled > 0) {
                reconcileLowStockAlerts()
            }

            if (totalSynced > 0 || pulled > 0) {
                val now = System.currentTimeMillis()
                if (sheetsConfigured && totalSynced > 0 && sheetsWarning == null) {
                    prefs.recordSyncStatus(now, "Synced: $totalSynced")
                }
                if (firebaseSignedIn) {
                    prefs.recordFirebaseSync(now, "Synced ↑$totalSynced ↓$pulled")
                    firebaseSync.updateSyncMeta(0L, 0L, "Synced ↑$totalSynced ↓$pulled")
                }
            } else if (firebaseSignedIn && settings.firebaseLastSyncTime == 0L && lastError == null) {
                prefs.recordFirebaseSync(System.currentTimeMillis(), "Connected & up to date")
            }

            val returnedErr = lastError ?: sheetsWarning
            totalSynced to returnedErr
        }
    }

    suspend fun markAllAlertsRead() {
        db.appAlertDao().markAllRead()
    }

    fun hasPermission(user: UserEntity, permission: AppPermission): Boolean {
        val role = UserRole.fromName(user.role)
        if (role == UserRole.ADMINISTRATOR) return true
        val perms = AppPermission.deserialize(user.permissionsRaw, role)
        return permission in perms
    }

    private suspend fun enqueueSync(
        entityType: String,
        entityUuid: String,
        operation: String,
        payloadJson: String,
        userId: String
    ) {
        val item = SyncQueueEntity(
            entityType = entityType,
            entityUuid = entityUuid,
            operation = operation,
            payloadJson = payloadJson,
            userId = userId,
            status = "PENDING"
        )
        db.syncQueueDao().insert(item)
    }

    private suspend fun appendCashBookEntryInternal(
        entryType: String,
        sourceType: String,
        referenceUuid: String,
        description: String,
        amount: Double,
        userId: String,
        timestamp: Long
    ) {
        val latest = db.cashBookDao().getLatest()
        val prevBalance = latest?.balanceAfter ?: prefs.getSnapshot().openingCashBalance
        val newBalance = when (entryType) {
            "CASH_IN" -> prevBalance + amount
            "CASH_OUT" -> prevBalance - amount
            else -> amount
        }
        val entry = CashBookEntryEntity(
            entryType = entryType,
            sourceType = sourceType,
            referenceUuid = referenceUuid,
            description = description,
            amount = amount,
            balanceAfter = newBalance,
            entryDate = timestamp,
            userId = userId,
            createdAt = timestamp
        )
        db.cashBookDao().insert(entry)
        enqueueSync("CASH_BOOK", entry.uuid, "UPSERT", SyncPayloadMapper.cashBookToJson(entry), userId)
    }

    private suspend fun logAudit(
        user: UserEntity,
        action: String,
        entityType: String,
        entityUuid: String,
        details: String
    ) {
        db.withTransaction {
            logAuditInternal(user, action, entityType, entityUuid, details)
        }
    }

    private suspend fun logAuditInternal(
        user: UserEntity,
        action: String,
        entityType: String,
        entityUuid: String,
        details: String
    ) {
        val log = AuditLogEntity(
            userId = user.uuid,
            username = user.username,
            action = action,
            entityType = entityType,
            entityUuid = entityUuid,
            details = details
        )
        db.auditLogDao().insert(log)
        enqueueSync("AUDIT_LOGS", log.uuid, "UPSERT", SyncPayloadMapper.auditLogToJson(log), user.uuid)
    }

    suspend fun dismissDashboardLowStockBanner(signature: String) {
        prefs.setDismissedLowStockSignature(signature)
    }

    suspend fun updateInventoryThresholdSettings(
        actor: UserEntity?,
        defaultThreshold: Int,
        useGlobalThreshold: Boolean,
        notifyLowStock: Boolean,
        applyToAllProducts: Boolean
    ): Result<Int> {
        val cleanThreshold = defaultThreshold.coerceAtLeast(1)
        return runCatching {
            prefs.setInventoryThresholdSettings(
                defaultThreshold = cleanThreshold,
                useGlobalThreshold = useGlobalThreshold,
                notifyLowStock = notifyLowStock
            )
            var updatedCount = 0
            if (applyToAllProducts && actor != null && hasPermission(actor, AppPermission.MANAGE_PRODUCTS)) {
                val now = System.currentTimeMillis()
                db.withTransaction {
                    val products = db.productDao().getAll()
                    for (p in products) {
                        if (p.status == "ACTIVE" && p.minStockAlert != cleanThreshold) {
                            val updated = p.copy(
                                minStockAlert = cleanThreshold,
                                updatedAt = now,
                                syncStatus = "PENDING"
                            )
                            db.productDao().upsert(updated)
                            enqueueSync(
                                "PRODUCTS",
                                updated.uuid,
                                "UPSERT",
                                SyncPayloadMapper.productToJson(updated),
                                actor.uuid
                            )
                            updatedCount++
                        }
                    }
                    if (updatedCount > 0) {
                        logAuditInternal(
                            actor,
                            "UPDATE_STOCK_THRESHOLDS",
                            "PRODUCTS",
                            "bulk",
                            "Updated min threshold to $cleanThreshold for $updatedCount products"
                        )
                    }
                }
                if (updatedCount > 0) {
                    syncManager.scheduleImmediateSync()
                }
            }
            reconcileLowStockAlerts(sendSystemNotifications = false)
            updatedCount
        }
    }

    suspend fun reconcileLowStockAlerts(sendSystemNotifications: Boolean = true) {
        alertReconcileMutex.withLock {
            val settings = prefs.getSnapshot()
            val pendingSystemNotifications = mutableListOf<Triple<String, String, String>>()
            val keysToResetCooldown = mutableListOf<String>()

            db.withTransaction {
                val products = db.productDao().getAll()
                val summary = InventoryAlertHelper.evaluate(products, settings)
                val activeKeys = summary.items.map { InventoryAlertHelper.alertKeyFor(it.product, it.effectiveThreshold) }
                val activeKeySet = activeKeys.toHashSet()
                val existingAlerts = db.appAlertDao().getAllLowStockAlerts()
                val existingByKey = existingAlerts.associateBy { it.alertKey }

                for (old in existingAlerts) {
                    if (old.alertKey !in activeKeySet) {
                        val uuid = old.alertKey.removePrefix("low_stock_").substringBeforeLast("_t")
                        if (uuid.isNotBlank()) {
                            keysToResetCooldown.add("low_stock_$uuid")
                        }
                    }
                }

                if (!settings.notifyLowStock || activeKeys.isEmpty()) {
                    db.appAlertDao().deleteAllLowStockAlerts()
                    return@withTransaction
                }

                db.appAlertDao().deleteLowStockAlertsNotIn(activeKeys)

                for (entry in summary.items) {
                    val product = entry.product
                    val threshold = entry.effectiveThreshold
                    val key = InventoryAlertHelper.alertKeyFor(product, threshold)
                    val title = if (entry.isOutOfStock) {
                        "Out of Stock: ${product.name}"
                    } else {
                        "Low Stock: ${product.name}"
                    }
                    val message = "Stock: ${product.currentStock} / Min threshold: $threshold"
                    val dedupKey = "low_stock_${product.uuid}"
                    val existing = existingByKey[key]

                    if (existing == null) {
                        val insertedId = db.appAlertDao().insertIgnore(
                            AppAlertEntity(
                                alertKey = key,
                                title = title,
                                message = message,
                                type = "LOW_STOCK"
                            )
                        )
                        if (sendSystemNotifications && insertedId > 0L) {
                            pendingSystemNotifications.add(Triple(dedupKey, title, message))
                        }
                    } else if (existing.title != title || existing.message != message) {
                        val escalatedToOutOfStock =
                            entry.isOutOfStock && !existing.title.startsWith("Out of Stock")
                        db.appAlertDao().update(
                            existing.copy(
                                title = title,
                                message = message,
                                isRead = if (escalatedToOutOfStock) false else existing.isRead
                            )
                        )
                        if (sendSystemNotifications && escalatedToOutOfStock) {
                            keysToResetCooldown.add(dedupKey)
                            pendingSystemNotifications.add(Triple(dedupKey, title, message))
                        }
                    }
                }
            }

            for (dedupKey in keysToResetCooldown) {
                ShopNotificationHelper.clearKey(dedupKey)
            }
            for ((dedupKey, title, message) in pendingSystemNotifications) {
                ShopNotificationHelper.notifyOnce(
                    context = context,
                    dedupKey = dedupKey,
                    title = title,
                    message = message
                )
            }
        }
    }

    private suspend fun checkLowStockAlert(product: ProductEntity) {
        reconcileLowStockAlerts()
    }

    suspend fun saveTallyPerson(
        actor: UserEntity,
        existingUuid: String?,
        name: String,
        phone: String,
        address: String = "",
        photoData: String = "",
        notes: String = ""
    ): Result<TallyPersonEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS) &&
            !hasPermission(actor, AppPermission.MANAGE_PAYMENTS)
        ) {
            return Result.failure(SecurityException("Permission denied"))
        }
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Name cannot be blank"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            lateinit var saved: TallyPersonEntity
            db.withTransaction {
                val existing = existingUuid?.let { db.tallyPersonDao().findByUuid(it) }
                val candidate = TallyPersonEntity(
                    id = existing?.id ?: 0L,
                    uuid = existing?.uuid ?: UUID.randomUUID().toString(),
                    name = cleanName,
                    phone = phone.trim(),
                    address = address.trim(),
                    photoData = photoData.trim(),
                    notes = notes.trim(),
                    totalGiven = existing?.totalGiven ?: 0.0,
                    totalReceived = existing?.totalReceived ?: 0.0,
                    netBalance = existing?.netBalance ?: 0.0,
                    lastEntryAt = existing?.lastEntryAt ?: now,
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    syncStatus = "PENDING"
                )
                val newId = db.tallyPersonDao().upsert(candidate)
                saved = candidate.copy(id = if (candidate.id > 0L) candidate.id else newId)
                enqueueSync(
                    "TALLY_PERSONS",
                    saved.uuid,
                    "UPSERT",
                    SyncPayloadMapper.tallyPersonToJson(saved),
                    actor.uuid
                )
                logAuditInternal(
                    actor,
                    if (existing == null) "CREATE_TALLY_PERSON" else "UPDATE_TALLY_PERSON",
                    "TALLY_PERSONS",
                    saved.uuid,
                    saved.name
                )
            }
            syncManager.scheduleImmediateSync()
            saved
        }
    }

    suspend fun deleteTallyPerson(actor: UserEntity, personUuid: String): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS) &&
            !hasPermission(actor, AppPermission.MANAGE_PAYMENTS)
        ) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            db.withTransaction {
                val entries = db.tallyEntryDao().getForPerson(personUuid)
                for (entry in entries) {
                    enqueueSync(
                        "TALLY_ENTRIES",
                        entry.uuid,
                        "DELETE",
                        "{\"uuid\":\"${entry.uuid}\",\"personUuid\":\"$personUuid\"}",
                        actor.uuid
                    )
                }
                db.tallyEntryDao().deleteByPersonUuid(personUuid)
                db.tallyPersonDao().deleteByUuid(personUuid)
                enqueueSync(
                    "TALLY_PERSONS",
                    personUuid,
                    "DELETE",
                    "{\"uuid\":\"$personUuid\"}",
                    actor.uuid
                )
                logAuditInternal(actor, "DELETE_TALLY_PERSON", "TALLY_PERSONS", personUuid, "Deleted tally account")
            }
            syncManager.scheduleImmediateSync()
        }
    }

    suspend fun addTallyEntry(
        actor: UserEntity,
        personUuid: String,
        entryType: String,
        amount: Double,
        purpose: String,
        notes: String = "",
        entryDate: Long = System.currentTimeMillis()
    ): Result<TallyEntryEntity> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS) &&
            !hasPermission(actor, AppPermission.MANAGE_PAYMENTS)
        ) {
            return Result.failure(SecurityException("Permission denied"))
        }
        if (amount <= 0.0) {
            return Result.failure(IllegalArgumentException("Amount must be greater than zero"))
        }
        val cleanType = if (entryType.uppercase() == "RECEIVED") "RECEIVED" else "GIVEN"
        return runCatching {
            val now = System.currentTimeMillis()
            lateinit var savedEntry: TallyEntryEntity
            db.withTransaction {
                val person = db.tallyPersonDao().findByUuid(personUuid)
                    ?: throw IllegalStateException("Tally person not found")
                val candidate = TallyEntryEntity(
                    personId = person.id,
                    personUuid = person.uuid,
                    personName = person.name,
                    entryType = cleanType,
                    amount = amount,
                    purpose = purpose.trim(),
                    notes = notes.trim(),
                    entryDate = entryDate,
                    userId = actor.uuid,
                    createdAt = now,
                    updatedAt = now,
                    syncStatus = "PENDING"
                )
                val newId = db.tallyEntryDao().upsert(candidate)
                savedEntry = candidate.copy(id = newId)
                enqueueSync(
                    "TALLY_ENTRIES",
                    savedEntry.uuid,
                    "UPSERT",
                    SyncPayloadMapper.tallyEntryToJson(savedEntry),
                    actor.uuid
                )
                recalculateTallyPersonInternal(person.uuid, actor.uuid, now)
                logAuditInternal(
                    actor,
                    "ADD_TALLY_ENTRY",
                    "TALLY_ENTRIES",
                    savedEntry.uuid,
                    "${person.name}: $cleanType $amount (${savedEntry.purpose})"
                )
            }
            syncManager.scheduleImmediateSync()
            savedEntry
        }
    }

    suspend fun deleteTallyEntry(actor: UserEntity, entry: TallyEntryEntity): Result<Unit> {
        if (!hasPermission(actor, AppPermission.MANAGE_CUSTOMERS) &&
            !hasPermission(actor, AppPermission.MANAGE_PAYMENTS)
        ) {
            return Result.failure(SecurityException("Permission denied"))
        }
        return runCatching {
            val now = System.currentTimeMillis()
            db.withTransaction {
                db.tallyEntryDao().deleteByUuid(entry.uuid)
                enqueueSync(
                    "TALLY_ENTRIES",
                    entry.uuid,
                    "DELETE",
                    "{\"uuid\":\"${entry.uuid}\",\"personUuid\":\"${entry.personUuid}\"}",
                    actor.uuid
                )
                recalculateTallyPersonInternal(entry.personUuid, actor.uuid, now)
                logAuditInternal(
                    actor,
                    "DELETE_TALLY_ENTRY",
                    "TALLY_ENTRIES",
                    entry.uuid,
                    "Deleted ${entry.entryType} ${entry.amount} for ${entry.personName}"
                )
            }
            syncManager.scheduleImmediateSync()
        }
    }

    private suspend fun recalculateTallyPersonInternal(
        personUuid: String,
        actorUuid: String,
        now: Long
    ) {
        val person = db.tallyPersonDao().findByUuid(personUuid) ?: return
        val entries = db.tallyEntryDao().getForPerson(personUuid)
        val totalGiven = entries.filter { it.entryType == "GIVEN" }.sumOf { it.amount }
        val totalReceived = entries.filter { it.entryType == "RECEIVED" }.sumOf { it.amount }
        val latestAt = entries.maxOfOrNull { it.entryDate } ?: person.createdAt
        val updated = person.copy(
            totalGiven = totalGiven,
            totalReceived = totalReceived,
            netBalance = totalGiven - totalReceived,
            lastEntryAt = latestAt,
            updatedAt = now,
            syncStatus = "PENDING"
        )
        db.tallyPersonDao().upsert(updated)
        enqueueSync(
            "TALLY_PERSONS",
            updated.uuid,
            "UPSERT",
            SyncPayloadMapper.tallyPersonToJson(updated),
            actorUuid
        )
    }

    suspend fun saveShopProfileAndEnqueueSync(
        actor: UserEntity?,
        shopName: String,
        ownerName: String,
        shopAddress: String,
        shopPhone: String,
        shopEmail: String,
        shopLogoUri: String,
        facebookPageUrl: String,
        invoiceFooter: String
    ) {
        val updated = prefs.updateShopProfile(
            shopName = shopName.trim(),
            ownerName = ownerName.trim(),
            shopAddress = shopAddress.trim(),
            shopPhone = shopPhone.trim(),
            shopEmail = shopEmail.trim(),
            shopLogoUri = shopLogoUri.trim(),
            invoiceFooter = invoiceFooter.trim(),
            facebookPageUrl = facebookPageUrl.trim()
        )
        enqueueSync(
            "SETTINGS",
            "shop_profile_settings",
            "UPSERT",
            SyncPayloadMapper.shopSettingsToJson(updated),
            actor?.uuid ?: "system"
        )
        syncManager.scheduleImmediateSync()
    }

    suspend fun setInvoiceLanguageAndSync(
        language: com.example.utils.AppLanguage,
        actor: UserEntity? = null
    ) {
        prefs.setInvoiceLanguage(language)
        val snap = prefs.getSnapshot()
        val now = System.currentTimeMillis()
        enqueueSync(
            "SETTINGS",
            "shop_profile_settings",
            "UPSERT",
            SyncPayloadMapper.shopSettingsToJson(snap.copy(invoiceLanguage = language), now),
            actor?.uuid ?: "system"
        )
        syncManager.scheduleImmediateSync()
    }

    suspend fun createAlertIfAbsent(
        alertKey: String,
        title: String,
        message: String,
        type: String
    ) {
        db.appAlertDao().insertIgnore(
            AppAlertEntity(
                alertKey = alertKey,
                title = title,
                message = message,
                type = type
            )
        )
    }

    suspend fun syncNoticesFromCloud(ownerUid: String, cloudNotices: List<ShopNoticeCloud>) {
        val now = System.currentTimeMillis()
        val entities = cloudNotices.map { c ->
            val resolvedUuid = c.uuid.ifBlank { c.noticeUuid }.ifBlank { c.id }.ifBlank { UUID.randomUUID().toString() }
            ShopNoticeEntity(
                uuid = resolvedUuid,
                ownerUid = c.ownerUid.ifBlank { ownerUid },
                title = c.title.ifBlank { "Notice" },
                message = c.message.ifBlank { "-" },
                targetRole = c.targetRole.ifBlank { "ALL" },
                senderName = c.senderName,
                senderEmail = c.senderEmail,
                createdAt = if (c.createdAtMs > 0L) c.createdAtMs else now,
                updatedAt = now
            )
        }
        val remoteIds = entities.map { it.uuid }.toSet()
        db.withTransaction {
            val local = db.noticeDao().getAll()
            for (item in local) {
                if ((ownerUid.isBlank() || item.ownerUid == ownerUid) && item.uuid !in remoteIds) {
                    db.noticeDao().deleteByUuid(item.uuid)
                }
            }
            if (entities.isNotEmpty()) {
                db.noticeDao().upsertAll(entities)
            }
        }
    }

    suspend fun publishNotice(
        actor: UserEntity,
        ownerUid: String,
        senderEmail: String,
        title: String,
        message: String,
        targetRole: String
    ): Result<Unit> {
        if (UserRole.fromName(actor.role) != UserRole.ADMINISTRATOR) {
            return Result.failure(SecurityException("Only Admin can send notices"))
        }
        val cleanTitle = title.trim()
        val cleanMsg = message.trim()
        if (cleanTitle.isBlank() || cleanMsg.isBlank()) {
            return Result.failure(IllegalArgumentException("Notice title and message are required"))
        }
        val cleanRole = if (targetRole in listOf("ALL", "MANAGER", "SALES_STAFF")) targetRole else "ALL"
        val now = System.currentTimeMillis()
        val uuid = UUID.randomUUID().toString()
        val entity = ShopNoticeEntity(
            uuid = uuid,
            ownerUid = ownerUid,
            title = cleanTitle,
            message = cleanMsg,
            targetRole = cleanRole,
            senderName = actor.fullName.ifBlank { actor.username },
            senderEmail = senderEmail.trim(),
            createdAt = now,
            updatedAt = now
        )
        db.noticeDao().upsert(entity)
        if (ownerUid.isNotBlank()) {
            val cloudRes = cloudAccess.publishNotice(
                ownerUid = ownerUid,
                notice = ShopNoticeCloud(
                    id = uuid,
                    uuid = uuid,
                    noticeUuid = uuid,
                    ownerUid = ownerUid,
                    title = cleanTitle,
                    message = cleanMsg,
                    targetRole = cleanRole,
                    senderName = entity.senderName,
                    senderEmail = entity.senderEmail,
                    createdAtMs = now
                )
            )
            if (cloudRes.isFailure) return cloudRes
        }
        return Result.success(Unit)
    }

    suspend fun deleteNotice(
        actor: UserEntity,
        ownerUid: String,
        notice: ShopNoticeEntity
    ): Result<Unit> {
        if (UserRole.fromName(actor.role) != UserRole.ADMINISTRATOR) {
            return Result.failure(SecurityException("Only Admin can delete notices"))
        }
        db.noticeDao().deleteByUuid(notice.uuid)
        if (ownerUid.isNotBlank()) {
            return cloudAccess.deleteNotice(ownerUid, notice.uuid)
        }
        return Result.success(Unit)
    }
}
