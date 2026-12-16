package com.example.sync.firebase

import android.os.Build
import com.example.domain.models.AppPermission
import com.example.domain.models.UserRole
import com.example.utils.BackupHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

sealed class GoogleShopResolution {
    data class ConnectedOwner(
        val ownerUid: String,
        val ownerEmail: String,
        val shopCode: String,
        val deviceStatus: String,
        val deviceName: String
    ) : GoogleShopResolution()

    data class ConnectedStaff(
        val invite: ShopAccessInviteCloud,
        val shopCode: String,
        val deviceStatus: String,
        val deviceName: String
    ) : GoogleShopResolution()

    data class PendingApproval(
        val invite: ShopAccessInviteCloud
    ) : GoogleShopResolution()

    data class BlockedOrRevoked(
        val reason: String,
        val status: String,
        val ownerUid: String,
        val accessDocId: String
    ) : GoogleShopResolution()

    data class NeedsShopSelection(
        val uid: String,
        val email: String,
        val displayName: String
    ) : GoogleShopResolution()
}

data class LiveMemberAccessSnapshot(
    val deviceStatus: String = "ACTIVE",
    val deviceName: String = "",
    val staffStatus: String = "ACTIVE",
    val role: String = "",
    val permissions: String = "",
    val pinHash: String = "",
    val isRevokedOrRemoved: Boolean = false
)

class ShopCloudAccessRepository(
    private val firebaseSync: FirebaseSyncRepository
) {
    private val auth: FirebaseAuth get() = firebaseSync.auth
    private val firestore: FirebaseFirestore get() = firebaseSync.firestore

    fun defaultDeviceLabel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        val model = Build.MODEL.orEmpty().trim()
        val combined = when {
            manufacturer.isBlank() && model.isBlank() -> "Android Phone"
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model".trim()
        }
        return combined.take(64).ifBlank { "Android Phone" }
    }

    fun shopCodeForOwner(ownerUid: String): String {
        val clean = ownerUid.filter { it.isLetterOrDigit() }.uppercase()
        return clean.take(8).padEnd(8, 'X')
    }

    fun computeAccessDocId(ownerUid: String, staffEmail: String): String {
        val normalized = staffEmail.trim().lowercase()
        val hash = BackupHelper.sha256Hex(normalized.toByteArray(Charsets.UTF_8)).take(24)
        return "${ownerUid}__${hash}"
    }

    suspend fun ensureOwnerShopProfileIndex(
        ownerUid: String,
        ownerEmail: String,
        shopName: String
    ): Result<ShopProfileIndexCloud> {
        return try {
            val cleanShop = shopName.trim().ifBlank { "MR Shop Electronics" }.take(120)
            val cleanEmail = ownerEmail.trim().take(250)
            val code = shopCodeForOwner(ownerUid)
            val docRef = firestore.collection("shop_profiles_index").document(ownerUid)
            val snap = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
            if (snap != null && snap.exists()) {
                val existingCode = snap.getString("shopCode").orEmpty().ifBlank { code }
                docRef.update(
                    mapOf(
                        "ownerEmail" to cleanEmail,
                        "ownerEmailLower" to cleanEmail.lowercase(),
                        "shopCode" to existingCode,
                        "shopName" to cleanShop,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(
                    ShopProfileIndexCloud(
                        id = ownerUid,
                        ownerUid = ownerUid,
                        ownerEmail = cleanEmail,
                        ownerEmailLower = cleanEmail.lowercase(),
                        shopCode = existingCode,
                        shopName = cleanShop
                    )
                )
            } else {
                val model = ShopProfileIndexCloud(
                    id = ownerUid,
                    ownerUid = ownerUid,
                    ownerEmail = cleanEmail,
                    ownerEmailLower = cleanEmail.lowercase(),
                    shopCode = code,
                    shopName = cleanShop
                )
                docRef.set(model.toCreateMap()).await()
                Result.success(model)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerOrUpdateDevice(
        ownerUid: String,
        userUid: String,
        userEmail: String,
        userName: String,
        role: String,
        appVersion: String,
        customDeviceName: String = ""
    ): Result<DeviceRegistrationCloud> {
        return try {
            val deviceId = firebaseSync.deviceSourceId()
            val label = customDeviceName.trim().ifBlank { defaultDeviceLabel() }.take(120)
            val normalizedRole = when (role.uppercase()) {
                "ADMINISTRATOR", "MANAGER", "SALES_STAFF" -> role.uppercase()
                "ACCOUNTANT" -> "MANAGER"
                else -> "SALES_STAFF"
            }
            val docRef = firestore.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
            val existing = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
            if (existing != null && existing.exists()) {
                val remote = existing.toObject(DeviceRegistrationCloud::class.java)
                    ?: DeviceRegistrationCloud(id = deviceId, deviceId = deviceId, ownerUid = ownerUid)
                val remoteStatus = remote.status.ifBlank { "ACTIVE" }
                if (remoteStatus == "BLOCKED" || remoteStatus == "REVOKED") {
                    // Never overwrite BLOCKED/REVOKED device back to ACTIVE
                    return Result.success(remote.copy(id = deviceId))
                }
                val finalName = remote.deviceName.ifBlank { label }
                val updateMap = buildMap<String, Any> {
                    put("deviceName", finalName)
                    put("userEmail", userEmail.trim().take(250))
                    put("userName", userName.trim().take(120))
                    put("appVersion", appVersion.take(60))
                    put("lastActiveAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                    if (ownerUid == userUid) {
                        put("userUid", userUid)
                        put("role", normalizedRole)
                        put("status", "ACTIVE")
                    }
                }
                docRef.update(updateMap).await()
                Result.success(
                    remote.copy(
                        id = deviceId,
                        deviceName = finalName,
                        userEmail = userEmail.trim(),
                        userName = userName.trim(),
                        appVersion = appVersion,
                        status = if (ownerUid == userUid) "ACTIVE" else remoteStatus
                    )
                )
            } else {
                val model = DeviceRegistrationCloud(
                    id = deviceId,
                    ownerUid = ownerUid,
                    deviceId = deviceId,
                    deviceName = label,
                    platform = "ANDROID",
                    userUid = userUid,
                    userEmail = userEmail.trim().take(250),
                    userName = userName.trim().take(120),
                    role = normalizedRole,
                    appVersion = appVersion.take(60),
                    status = "ACTIVE"
                )
                docRef.set(model.toCreateMap()).await()
                Result.success(model)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resolveGoogleShopMembership(
        localShopName: String,
        appVersion: String,
        preferOwnShop: Boolean = false,
        customDeviceName: String = ""
    ): Result<GoogleShopResolution> {
        val fbUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in to Firebase"))
        val uid = fbUser.uid
        val email = fbUser.email.orEmpty().trim()
        val emailLower = email.lowercase()
        val displayName = fbUser.displayName.orEmpty().trim().ifBlank {
            email.substringBefore("@").ifBlank { "Member" }
        }
        val deviceId = firebaseSync.deviceSourceId()
        val deviceLabel = customDeviceName.trim().ifBlank { defaultDeviceLabel() }

        return try {
            // 1. Check staff invites / requests for this verified email or UID
            val invites = mutableListOf<ShopAccessInviteCloud>()
            if (emailLower.isNotBlank()) {
                val byEmail = runCatching {
                    firestore.collection("shop_access_directory")
                        .whereEqualTo("staffEmail", emailLower)
                        .get(Source.SERVER).await()
                }.getOrNull()
                byEmail?.documents?.mapNotNullTo(invites) { d ->
                    d.toObject(ShopAccessInviteCloud::class.java)?.copy(id = d.id)
                }
            }
            if (invites.isEmpty()) {
                val byUid = runCatching {
                    firestore.collection("shop_access_directory")
                        .whereEqualTo("staffUid", uid)
                        .get(Source.SERVER).await()
                }.getOrNull()
                byUid?.documents?.mapNotNullTo(invites) { d ->
                    d.toObject(ShopAccessInviteCloud::class.java)?.copy(id = d.id)
                }
            }

            val externalInvites = invites.filter { it.ownerUid.isNotBlank() && it.ownerUid != uid }
            val activeInvite = externalInvites.firstOrNull { it.status == "ACTIVE" }
            if (activeInvite != null) {
                val accessDocId = activeInvite.id.ifBlank { computeAccessDocId(activeInvite.ownerUid, emailLower) }
                // Claim invite with staffUid and current device info
                firestore.collection("shop_access_directory").document(accessDocId)
                    .update(
                        mapOf(
                            "staffUid" to uid,
                            "staffName" to (activeInvite.staffName.ifBlank { displayName }).take(120),
                            "requestedDeviceId" to deviceId,
                            "requestedDeviceName" to deviceLabel.take(120),
                            "requestedPlatform" to "ANDROID",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()

                // Ensure staff_uids ACL exists & is ACTIVE without clobbering newer staff-set PIN
                val invPinHash = activeInvite.pinHash.trim()
                val invUpdatedMs = activeInvite.updatedAt?.time ?: 0L
                val aclRef = firestore.collection("users").document(activeInvite.ownerUid)
                    .collection("staff_uids").document(uid)
                val existingAcl = runCatching { aclRef.get(Source.SERVER).await() }.getOrNull()
                var effectivePinHash = invPinHash
                if (existingAcl != null && existingAcl.exists()) {
                    val aclStatus = existingAcl.getString("status").orEmpty()
                    if (aclStatus == "BLOCKED" || aclStatus == "REVOKED") {
                        return Result.success(
                            GoogleShopResolution.BlockedOrRevoked(
                                reason = "Admin has $aclStatus your staff access",
                                status = aclStatus,
                                ownerUid = activeInvite.ownerUid,
                                accessDocId = accessDocId
                            )
                        )
                    }
                    val aclPinHash = existingAcl.getString("pinHash").orEmpty().trim()
                    val aclUpdatedMs = existingAcl.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                    val useInvitePin = invPinHash.isNotBlank() && (aclPinHash.isBlank() || invUpdatedMs >= aclUpdatedMs)
                    effectivePinHash = if (useInvitePin) invPinHash else aclPinHash
                    val aclUpdate = buildMap<String, Any> {
                        put("staffName", (activeInvite.staffName.ifBlank { displayName }).take(120))
                        put("role", activeInvite.role)
                        put("permissions", activeInvite.permissions)
                        put("status", "ACTIVE")
                        if (useInvitePin) put("pinHash", invPinHash)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    aclRef.update(aclUpdate).await()
                } else {
                    aclRef.set(
                        StaffUidAclCloud(
                            ownerUid = activeInvite.ownerUid,
                            staffUid = uid,
                            staffEmail = emailLower,
                            staffName = (activeInvite.staffName.ifBlank { displayName }).take(120),
                            accessDocId = accessDocId,
                            role = activeInvite.role,
                            permissions = activeInvite.permissions,
                            status = "ACTIVE",
                            pinHash = invPinHash
                        ).toCreateMap()
                    ).await()
                }

                // Register / check this specific device under owner's shop
                val devRes = registerOrUpdateDevice(
                    ownerUid = activeInvite.ownerUid,
                    userUid = uid,
                    userEmail = email,
                    userName = activeInvite.staffName.ifBlank { displayName },
                    role = activeInvite.role,
                    appVersion = appVersion,
                    customDeviceName = deviceLabel
                ).getOrThrow()

                if (devRes.status == "BLOCKED" || devRes.status == "REVOKED") {
                    return Result.success(
                        GoogleShopResolution.BlockedOrRevoked(
                            reason = "This device (${devRes.deviceName}) is ${devRes.status} by Admin",
                            status = devRes.status,
                            ownerUid = activeInvite.ownerUid,
                            accessDocId = accessDocId
                        )
                    )
                }

                return Result.success(
                    GoogleShopResolution.ConnectedStaff(
                        invite = activeInvite.copy(id = accessDocId, staffUid = uid, pinHash = effectivePinHash),
                        shopCode = shopCodeForOwner(activeInvite.ownerUid),
                        deviceStatus = devRes.status,
                        deviceName = devRes.deviceName
                    )
                )
            }

            val pendingInvite = externalInvites.firstOrNull { it.status == "PENDING" }
            if (pendingInvite != null) {
                return Result.success(GoogleShopResolution.PendingApproval(pendingInvite))
            }

            val blockedInvite = externalInvites.firstOrNull {
                it.status == "BLOCKED" || it.status == "REVOKED"
            }
            if (blockedInvite != null && !preferOwnShop) {
                return Result.success(
                    GoogleShopResolution.BlockedOrRevoked(
                        reason = "Access to ${blockedInvite.shopName.ifBlank { blockedInvite.ownerEmail }} is ${blockedInvite.status}",
                        status = blockedInvite.status,
                        ownerUid = blockedInvite.ownerUid,
                        accessDocId = blockedInvite.id
                    )
                )
            }

            // 2. Check if this Google user already owns a cloud shop
            val existingProfile = runCatching {
                firestore.collection("shop_profiles_index").document(uid).get(Source.SERVER).await()
            }.getOrNull()
            val hasOwnRecords = if (existingProfile?.exists() == true) {
                true
            } else {
                val recCheck = runCatching {
                    firestore.collection("users").document(uid)
                        .collection("shop_records").limit(1).get(Source.SERVER).await()
                }.getOrNull()
                recCheck != null && !recCheck.isEmpty
            }

            if (hasOwnRecords || preferOwnShop) {
                val index = ensureOwnerShopProfileIndex(uid, email, localShopName).getOrThrow()
                val devRes = registerOrUpdateDevice(
                    ownerUid = uid,
                    userUid = uid,
                    userEmail = email,
                    userName = displayName,
                    role = "ADMINISTRATOR",
                    appVersion = appVersion,
                    customDeviceName = deviceLabel
                ).getOrThrow()

                if (devRes.status == "BLOCKED" || devRes.status == "REVOKED") {
                    return Result.success(
                        GoogleShopResolution.BlockedOrRevoked(
                            reason = "This device (${devRes.deviceName}) is ${devRes.status} by Admin",
                            status = devRes.status,
                            ownerUid = uid,
                            accessDocId = ""
                        )
                    )
                }

                return Result.success(
                    GoogleShopResolution.ConnectedOwner(
                        ownerUid = uid,
                        ownerEmail = email,
                        shopCode = index.shopCode,
                        deviceStatus = devRes.status,
                        deviceName = devRes.deviceName
                    )
                )
            }

            // 3. Fresh Gmail with no existing shop and no invite yet -> prompt user: join Admin's shop OR start own shop
            Result.success(GoogleShopResolution.NeedsShopSelection(uid, email, displayName))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun lookupShopByEmailOrCode(query: String): Result<ShopProfileIndexCloud?> {
        val clean = query.trim()
        if (clean.isBlank()) return Result.success(null)
        return try {
            val col = firestore.collection("shop_profiles_index")
            val snap = when {
                clean.contains("@") -> col.whereEqualTo("ownerEmailLower", clean.lowercase()).limit(1).get(Source.SERVER).await()
                else -> col.whereEqualTo("shopCode", clean.uppercase()).limit(1).get(Source.SERVER).await()
            }
            val found = snap.documents.firstOrNull()?.let { d ->
                d.toObject(ShopProfileIndexCloud::class.java)?.copy(id = d.id)
            } ?: runCatching {
                val byDoc = col.document(clean).get(Source.SERVER).await()
                if (byDoc.exists()) byDoc.toObject(ShopProfileIndexCloud::class.java)?.copy(id = byDoc.id) else null
            }.getOrNull()
            Result.success(found)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendStaffJoinRequest(
        targetShop: ShopProfileIndexCloud,
        requestedRole: UserRole,
        staffName: String = "",
        customDeviceName: String = ""
    ): Result<ShopAccessInviteCloud> {
        val fbUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in to Google"))
        val emailLower = fbUser.email.orEmpty().trim().lowercase()
        if (emailLower.isBlank()) {
            return Result.failure(IllegalStateException("Verified Gmail address is required"))
        }
        if (targetShop.ownerUid == fbUser.uid) {
            return Result.failure(IllegalArgumentException("Cannot send a staff request to your own shop"))
        }
        val roleEnum = if (requestedRole == UserRole.MANAGER) UserRole.MANAGER else UserRole.SALES_STAFF
        val perms = AppPermission.serialize(AppPermission.defaultForRole(roleEnum))
        val accessDocId = computeAccessDocId(targetShop.ownerUid, emailLower)
        val deviceId = firebaseSync.deviceSourceId()
        val devLabel = customDeviceName.trim().ifBlank { defaultDeviceLabel() }.take(120)
        val cleanStaffName = staffName.trim().ifBlank {
            fbUser.displayName.orEmpty().ifBlank { emailLower.substringBefore("@") }
        }.take(120)

        return try {
            val docRef = firestore.collection("shop_access_directory").document(accessDocId)
            val existing = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
            val model = ShopAccessInviteCloud(
                id = accessDocId,
                ownerUid = targetShop.ownerUid,
                ownerEmail = targetShop.ownerEmail,
                shopName = targetShop.shopName,
                staffEmail = emailLower,
                staffUid = fbUser.uid,
                staffName = cleanStaffName,
                role = roleEnum.name,
                permissions = perms,
                status = "PENDING",
                requestedDeviceId = deviceId,
                requestedDeviceName = devLabel,
                requestedPlatform = "ANDROID"
            )
            if (existing != null && existing.exists()) {
                val currentStatus = existing.getString("status").orEmpty()
                if (currentStatus == "BLOCKED" || currentStatus == "REVOKED") {
                    return Result.failure(IllegalStateException("Admin has $currentStatus this Gmail from ${targetShop.shopName}"))
                }
                docRef.update(
                    mapOf(
                        "staffUid" to fbUser.uid,
                        "staffName" to cleanStaffName,
                        "requestedDeviceId" to deviceId,
                        "requestedDeviceName" to devLabel,
                        "requestedPlatform" to "ANDROID",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(model.toCreateMap()).await()
            }
            Result.success(model)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun cancelPendingJoinRequest(accessDocId: String): Result<Unit> {
        if (accessDocId.isBlank()) return Result.success(Unit)
        return try {
            firestore.collection("shop_access_directory").document(accessDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun inviteOrApproveStaffByEmail(
        ownerUid: String,
        ownerEmail: String,
        shopName: String,
        staffEmail: String,
        staffName: String,
        role: UserRole,
        permissions: Set<AppPermission>,
        status: String = "ACTIVE",
        pinHash: String? = null
    ): Result<ShopAccessInviteCloud> {
        val cleanEmail = staffEmail.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Valid Gmail address is required"))
        }
        val cleanOwnerEmail = ownerEmail.trim().lowercase()
        if (cleanOwnerEmail.isNotBlank() && cleanEmail == cleanOwnerEmail) {
            return Result.failure(IllegalArgumentException("Admin email does not need a staff invite"))
        }
        val mappedRole = if (role == UserRole.MANAGER) "MANAGER" else "SALES_STAFF"
        val cleanStatus = if (status in listOf("ACTIVE", "PENDING", "BLOCKED", "REVOKED")) status else "ACTIVE"
        val permsSerialized = AppPermission.serialize(permissions)
        val accessDocId = computeAccessDocId(ownerUid, cleanEmail)
        val cleanStaffName = staffName.trim().ifBlank { cleanEmail.substringBefore("@") }.take(120)
        val cleanPinHash = pinHash?.trim()?.take(256)

        return try {
            // Ensure shop index exists so staff can also discover by email/code
            ensureOwnerShopProfileIndex(ownerUid, ownerEmail, shopName)

            val docRef = firestore.collection("shop_access_directory").document(accessDocId)
            val existing = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
            val existingStaffUid = existing?.getString("staffUid").orEmpty()
            val existingDeviceId = existing?.getString("requestedDeviceId").orEmpty()
            val existingDeviceName = existing?.getString("requestedDeviceName").orEmpty()
            val existingPlatform = existing?.getString("requestedPlatform").orEmpty()
            val resolvedPinHash = if (!cleanPinHash.isNullOrBlank()) {
                cleanPinHash
            } else {
                existing?.getString("pinHash").orEmpty()
            }

            if (existing != null && existing.exists()) {
                val updateMap = buildMap<String, Any> {
                    put("ownerEmail", ownerEmail.trim())
                    put("shopName", shopName.trim().ifBlank { "MR Shop" })
                    put("staffName", cleanStaffName)
                    put("role", mappedRole)
                    put("permissions", permsSerialized)
                    put("status", cleanStatus)
                    if (!cleanPinHash.isNullOrBlank()) put("pinHash", cleanPinHash)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updateMap).await()
            } else {
                docRef.set(
                    ShopAccessInviteCloud(
                        id = accessDocId,
                        ownerUid = ownerUid,
                        ownerEmail = ownerEmail.trim(),
                        shopName = shopName.trim().ifBlank { "MR Shop" },
                        staffEmail = cleanEmail,
                        staffUid = "",
                        staffName = cleanStaffName,
                        role = mappedRole,
                        permissions = permsSerialized,
                        status = cleanStatus,
                        pinHash = resolvedPinHash
                    ).toCreateMap()
                ).await()
            }

            if (existingStaffUid.isNotBlank()) {
                val aclStatus = if (cleanStatus == "PENDING") "REVOKED" else cleanStatus
                val aclRef = firestore.collection("users").document(ownerUid)
                    .collection("staff_uids").document(existingStaffUid)
                val aclSnap = runCatching { aclRef.get(Source.SERVER).await() }.getOrNull()
                if (aclSnap != null && aclSnap.exists()) {
                    val aclUpdate = buildMap<String, Any> {
                        put("staffName", cleanStaffName)
                        put("role", mappedRole)
                        put("permissions", permsSerialized)
                        put("status", aclStatus)
                        if (resolvedPinHash.isNotBlank()) put("pinHash", resolvedPinHash)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    aclRef.update(aclUpdate).await()
                } else if (aclStatus == "ACTIVE") {
                    aclRef.set(
                        StaffUidAclCloud(
                            ownerUid = ownerUid,
                            staffUid = existingStaffUid,
                            staffEmail = cleanEmail,
                            staffName = cleanStaffName,
                            accessDocId = accessDocId,
                            role = mappedRole,
                            permissions = permsSerialized,
                            status = "ACTIVE",
                            pinHash = resolvedPinHash
                        ).toCreateMap()
                    ).await()
                }

                if (existingDeviceId.isNotBlank() && cleanStatus == "ACTIVE") {
                    val devRef = firestore.collection("users").document(ownerUid)
                        .collection("devices").document(existingDeviceId)
                    val devSnap = runCatching { devRef.get(Source.SERVER).await() }.getOrNull()
                    if (devSnap != null && devSnap.exists()) {
                        devRef.update(
                            mapOf(
                                "role" to mappedRole,
                                "status" to "ACTIVE",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        devRef.set(
                            DeviceRegistrationCloud(
                                ownerUid = ownerUid,
                                deviceId = existingDeviceId,
                                deviceName = existingDeviceName.ifBlank { existingDeviceId },
                                platform = existingPlatform.ifBlank { "ANDROID" },
                                userUid = existingStaffUid,
                                userEmail = cleanEmail,
                                userName = cleanStaffName,
                                role = mappedRole,
                                status = "ACTIVE"
                            ).toCreateMap()
                        ).await()
                    }
                }
            }

            Result.success(
                ShopAccessInviteCloud(
                    id = accessDocId,
                    ownerUid = ownerUid,
                    ownerEmail = ownerEmail.trim(),
                    shopName = shopName.trim(),
                    staffEmail = cleanEmail,
                    staffUid = existingStaffUid,
                    staffName = cleanStaffName,
                    role = mappedRole,
                    permissions = permsSerialized,
                    status = cleanStatus,
                    requestedDeviceId = existingDeviceId,
                    requestedDeviceName = existingDeviceName,
                    requestedPlatform = existingPlatform,
                    pinHash = resolvedPinHash
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateStaffPinDirect(
        ownerUid: String,
        invite: ShopAccessInviteCloud,
        pinHash: String
    ): Result<Unit> {
        val cleanHash = pinHash.trim().take(256)
        if (cleanHash.isBlank()) return Result.failure(IllegalArgumentException("PIN hash is required"))
        return try {
            val accessDocId = invite.id.ifBlank { computeAccessDocId(ownerUid, invite.staffEmail) }
            firestore.collection("shop_access_directory").document(accessDocId)
                .update(
                    mapOf(
                        "pinHash" to cleanHash,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            if (invite.staffUid.isNotBlank()) {
                runCatching {
                    firestore.collection("users").document(ownerUid)
                        .collection("staff_uids").document(invite.staffUid)
                        .update(
                            mapOf(
                                "pinHash" to cleanHash,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun changeStaffGmailDirect(
        ownerUid: String,
        ownerEmail: String,
        shopName: String,
        oldInvite: ShopAccessInviteCloud,
        newStaffEmail: String,
        staffName: String,
        role: UserRole,
        permissions: Set<AppPermission>,
        status: String = "ACTIVE",
        pinHashOverride: String? = null
    ): Result<ShopAccessInviteCloud> {
        val cleanNewEmail = newStaffEmail.trim().lowercase()
        if (cleanNewEmail.isBlank() || !cleanNewEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Valid Gmail address is required"))
        }
        val effectivePinHash = pinHashOverride?.trim()?.takeIf { it.isNotBlank() } ?: oldInvite.pinHash
        if (cleanNewEmail == oldInvite.staffEmail.trim().lowercase()) {
            return inviteOrApproveStaffByEmail(
                ownerUid = ownerUid,
                ownerEmail = ownerEmail,
                shopName = shopName,
                staffEmail = cleanNewEmail,
                staffName = staffName,
                role = role,
                permissions = permissions,
                status = status,
                pinHash = effectivePinHash.takeIf { it.isNotBlank() }
            )
        }
        return try {
            val oldDocId = oldInvite.id.ifBlank { computeAccessDocId(ownerUid, oldInvite.staffEmail) }
            val created = inviteOrApproveStaffByEmail(
                ownerUid = ownerUid,
                ownerEmail = ownerEmail,
                shopName = shopName,
                staffEmail = cleanNewEmail,
                staffName = staffName,
                role = role,
                permissions = permissions,
                status = status,
                pinHash = effectivePinHash.takeIf { it.isNotBlank() }
            ).getOrThrow()

            // Remove old invite & old UID ACL so the previous Gmail loses access immediately
            runCatching {
                firestore.collection("shop_access_directory").document(oldDocId).delete().await()
            }
            if (oldInvite.staffUid.isNotBlank()) {
                runCatching {
                    firestore.collection("users").document(ownerUid)
                        .collection("staff_uids").document(oldInvite.staffUid).delete().await()
                }
            }
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishNotice(ownerUid: String, notice: ShopNoticeCloud): Result<Unit> {
        if (ownerUid.isBlank()) return Result.failure(IllegalStateException("Missing shop owner UID"))
        return try {
            firestore.collection("users").document(ownerUid)
                .collection("notices").document(notice.uuid)
                .set(notice.toCreateMap())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteNotice(ownerUid: String, noticeUuid: String): Result<Unit> {
        if (ownerUid.isBlank() || noticeUuid.isBlank()) return Result.success(Unit)
        return try {
            firestore.collection("users").document(ownerUid)
                .collection("notices").document(noticeUuid)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeNotices(ownerUid: String): Flow<List<ShopNoticeCloud>> = callbackFlow {
        if (ownerUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("users").document(ownerUid)
            .collection("notices")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents.map { d ->
                    val noticeUuid = d.getString("noticeUuid").orEmpty()
                        .ifBlank { d.getString("uuid").orEmpty() }
                        .ifBlank { d.id }
                    val createdAtDate = d.getTimestamp("createdAt")?.toDate()
                    val createdMs = createdAtDate?.time ?: d.getLong("createdAtMs") ?: 0L
                    ShopNoticeCloud(
                        id = d.id,
                        uuid = noticeUuid,
                        noticeUuid = noticeUuid,
                        ownerUid = d.getString("ownerUid").orEmpty().ifBlank { ownerUid },
                        title = d.getString("title").orEmpty(),
                        message = d.getString("message").orEmpty(),
                        targetRole = d.getString("targetRole").orEmpty().ifBlank { "ALL" },
                        senderName = d.getString("senderName").orEmpty(),
                        senderEmail = d.getString("senderEmail").orEmpty(),
                        createdAtMs = createdMs,
                        createdAt = createdAtDate
                    )
                }.sortedByDescending { it.createdAtMs }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun removeStaffAccess(ownerUid: String, invite: ShopAccessInviteCloud): Result<Unit> {
        return try {
            val accessDocId = invite.id.ifBlank { computeAccessDocId(ownerUid, invite.staffEmail) }
            firestore.collection("shop_access_directory").document(accessDocId).delete().await()
            if (invite.staffUid.isNotBlank()) {
                runCatching {
                    firestore.collection("users").document(ownerUid)
                        .collection("staff_uids").document(invite.staffUid).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateDeviceStatus(ownerUid: String, deviceId: String, status: String): Result<Unit> {
        val cleanStatus = if (status in listOf("ACTIVE", "PENDING", "BLOCKED", "REVOKED")) status else "BLOCKED"
        return try {
            firestore.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(
                    mapOf(
                        "status" to cleanStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun renameDevice(ownerUid: String, deviceId: String, newName: String): Result<Unit> {
        val clean = newName.trim().take(120)
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Device name cannot be blank"))
        return try {
            firestore.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .update(
                    mapOf(
                        "deviceName" to clean,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeDevice(ownerUid: String, deviceId: String): Result<Unit> {
        return try {
            firestore.collection("users").document(ownerUid)
                .collection("devices").document(deviceId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun observeOwnerStaffInvites(ownerUid: String): Flow<List<ShopAccessInviteCloud>> = callbackFlow {
        if (ownerUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("shop_access_directory")
            .whereEqualTo("ownerUid", ownerUid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { d ->
                    d.toObject(ShopAccessInviteCloud::class.java)?.copy(id = d.id)
                }.sortedWith(
                    compareBy<ShopAccessInviteCloud>(
                        {
                            when (it.status) {
                                "PENDING" -> 0
                                "ACTIVE" -> 1
                                else -> 2
                            }
                        },
                        { it.staffEmail }
                    )
                )
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    fun observeOwnerDevices(ownerUid: String): Flow<List<DeviceRegistrationCloud>> = callbackFlow {
        if (ownerUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = firestore.collection("users").document(ownerUid)
            .collection("devices")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.documents.mapNotNull { d ->
                    d.toObject(DeviceRegistrationCloud::class.java)?.copy(id = d.id)
                }.sortedByDescending { it.lastActiveAt?.time ?: 0L }
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun updateOwnStaffPin(
        ownerUid: String,
        staffUid: String,
        pinHash: String
    ): Result<Unit> {
        if (ownerUid.isBlank() || staffUid.isBlank() || ownerUid == staffUid || pinHash.isBlank()) {
            return Result.success(Unit)
        }
        return runCatching {
            firestore.collection("users").document(ownerUid)
                .collection("staff_uids").document(staffUid)
                .update(
                    mapOf(
                        "pinHash" to pinHash.trim(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Unit
        }
    }

    fun observeMyLiveAccessState(
        ownerUid: String,
        uid: String,
        deviceId: String,
        accessDocId: String
    ): Flow<LiveMemberAccessSnapshot> = callbackFlow {
        if (ownerUid.isBlank() || uid.isBlank() || deviceId.isBlank()) {
            close()
            return@callbackFlow
        }
        var aclUpdatedMs = 0L
        var invUpdatedMs = 0L
        var latest = LiveMemberAccessSnapshot()

        val devReg = firestore.collection("users").document(ownerUid)
            .collection("devices").document(deviceId)
            .addSnapshotListener { snap, err ->
                if (err != null) return@addSnapshotListener
                if (snap != null && snap.exists()) {
                    latest = latest.copy(
                        deviceStatus = snap.getString("status").orEmpty().ifBlank { "ACTIVE" },
                        deviceName = snap.getString("deviceName").orEmpty(),
                        isRevokedOrRemoved = snap.getString("status") in listOf("BLOCKED", "REVOKED")
                    )
                    trySend(latest)
                }
            }

        val aclReg = if (ownerUid != uid) {
            firestore.collection("users").document(ownerUid)
                .collection("staff_uids").document(uid)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        latest = latest.copy(staffStatus = "REVOKED", isRevokedOrRemoved = true)
                        trySend(latest)
                        return@addSnapshotListener
                    }
                    if (snap != null && snap.exists()) {
                        val st = snap.getString("status").orEmpty().ifBlank { "ACTIVE" }
                        val aclPin = snap.getString("pinHash").orEmpty().trim()
                        aclUpdatedMs = snap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                        val nextPin = if (aclPin.isNotBlank() && (aclUpdatedMs >= invUpdatedMs || latest.pinHash.isBlank())) {
                            aclPin
                        } else {
                            latest.pinHash
                        }
                        latest = latest.copy(
                            staffStatus = st,
                            role = snap.getString("role").orEmpty(),
                            permissions = snap.getString("permissions").orEmpty(),
                            pinHash = nextPin,
                            isRevokedOrRemoved = st in listOf("BLOCKED", "REVOKED")
                        )
                        trySend(latest)
                    } else if (snap != null && !snap.exists()) {
                        latest = latest.copy(staffStatus = "REVOKED", isRevokedOrRemoved = true)
                        trySend(latest)
                    }
                }
        } else null

        val inviteReg = if (ownerUid != uid && accessDocId.isNotBlank()) {
            firestore.collection("shop_access_directory").document(accessDocId)
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    if (snap != null && snap.exists()) {
                        val st = snap.getString("status").orEmpty()
                        val invitePinHash = snap.getString("pinHash").orEmpty().trim()
                        invUpdatedMs = snap.getTimestamp("updatedAt")?.toDate()?.time ?: 0L
                        val blocked = st in listOf("BLOCKED", "REVOKED")
                        val shouldAdoptInvitePin = invitePinHash.isNotBlank() &&
                            invitePinHash != latest.pinHash &&
                            (latest.pinHash.isBlank() || invUpdatedMs >= aclUpdatedMs)
                        if (blocked || shouldAdoptInvitePin) {
                            latest = latest.copy(
                                staffStatus = if (blocked) st else latest.staffStatus,
                                pinHash = if (shouldAdoptInvitePin) invitePinHash else latest.pinHash,
                                isRevokedOrRemoved = blocked || latest.isRevokedOrRemoved
                            )
                            trySend(latest)
                        }
                    } else if (snap != null && !snap.exists()) {
                        latest = latest.copy(staffStatus = "REVOKED", isRevokedOrRemoved = true)
                        trySend(latest)
                    }
                }
        } else null

        awaitClose {
            devReg.remove()
            aclReg?.remove()
            inviteReg?.remove()
        }
    }
}
