package com.example.sync.firebase

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

@Keep
@IgnoreExtraProperties
data class ShopProfileIndexCloud(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerEmailLower: String = "",
    val shopCode: String = "",
    val shopName: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "ownerUid" to ownerUid,
        "ownerEmail" to ownerEmail,
        "ownerEmailLower" to ownerEmailLower,
        "shopCode" to shopCode,
        "shopName" to shopName,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "ownerEmail" to ownerEmail,
        "ownerEmailLower" to ownerEmailLower,
        "shopCode" to shopCode,
        "shopName" to shopName,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ShopAccessInviteCloud(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val shopName: String = "",
    val staffEmail: String = "",
    val staffUid: String = "",
    val staffName: String = "",
    val role: String = "SALES_STAFF",
    val permissions: String = "",
    val status: String = "PENDING", // PENDING, ACTIVE, BLOCKED, REVOKED
    val requestedDeviceId: String = "",
    val requestedDeviceName: String = "",
    val requestedPlatform: String = "",
    val pinHash: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("ownerUid", ownerUid)
        put("ownerEmail", ownerEmail)
        put("shopName", shopName)
        put("staffEmail", staffEmail)
        put("staffUid", staffUid)
        put("staffName", staffName)
        put("role", role)
        put("permissions", permissions)
        put("status", status)
        put("requestedDeviceId", requestedDeviceId)
        put("requestedDeviceName", requestedDeviceName)
        put("requestedPlatform", requestedPlatform)
        if (pinHash.isNotBlank()) put("pinHash", pinHash)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class StaffUidAclCloud(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val staffUid: String = "",
    val staffEmail: String = "",
    val staffName: String = "",
    val accessDocId: String = "",
    val role: String = "SALES_STAFF",
    val permissions: String = "",
    val status: String = "ACTIVE", // ACTIVE, BLOCKED, REVOKED
    val pinHash: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("ownerUid", ownerUid)
        put("staffUid", staffUid)
        put("staffEmail", staffEmail)
        put("staffName", staffName)
        put("accessDocId", accessDocId)
        put("role", role)
        put("permissions", permissions)
        put("status", status)
        if (pinHash.isNotBlank()) put("pinHash", pinHash)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceRegistrationCloud(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val platform: String = "ANDROID", // ANDROID, WEB, DESKTOP
    val userUid: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val role: String = "ADMINISTRATOR", // ADMINISTRATOR, MANAGER, SALES_STAFF
    val appVersion: String = "1.9.7",
    val status: String = "ACTIVE", // ACTIVE, PENDING, BLOCKED, REVOKED
    @ServerTimestamp val lastActiveAt: Date? = null,
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "ownerUid" to ownerUid,
        "deviceId" to deviceId,
        "deviceName" to deviceName,
        "platform" to platform,
        "userUid" to userUid,
        "userEmail" to userEmail,
        "userName" to userName,
        "role" to role,
        "appVersion" to appVersion,
        "status" to status,
        "lastActiveAt" to FieldValue.serverTimestamp(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ShopRecordCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val entityType: String = "",
    val entityUuid: String = "",
    val operation: String = "UPSERT",
    val payloadSummary: String = "",
    val checksum: String = "",
    val sourceDevice: String = "Android",
    val actorUid: String = "",
    val actorEmail: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("entityType", entityType)
        put("entityUuid", entityUuid)
        put("operation", operation)
        put("payloadSummary", payloadSummary)
        put("checksum", checksum)
        put("sourceDevice", sourceDevice)
        if (actorUid.isNotBlank()) put("actorUid", actorUid)
        if (actorEmail.isNotBlank()) put("actorEmail", actorEmail)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    fun toUpdateMap(): Map<String, Any> = buildMap {
        put("operation", operation)
        put("payloadSummary", payloadSummary)
        put("checksum", checksum)
        put("sourceDevice", sourceDevice)
        if (actorUid.isNotBlank()) put("actorUid", actorUid)
        if (actorEmail.isNotBlank()) put("actorEmail", actorEmail)
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class BackupManifestCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val driveFileId: String = "",
    val fileName: String = "",
    val tier: String = "MANUAL",
    val format: String = "JSON",
    val periodKey: String = "",
    val fileSizeBytes: Long = 0L,
    val sha256Checksum: String = "",
    val keyFingerprint: String = "",
    val status: String = "COMPLETED",
    val protectedBackup: Boolean = false,
    val recordCount: Long = 0L,
    val wrappedDek: String = "",
    val wrappedSalt: String = "",
    val wrappedIv: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("driveFileId", driveFileId)
        put("fileName", fileName)
        put("tier", tier)
        put("format", format)
        put("periodKey", periodKey)
        put("fileSizeBytes", fileSizeBytes)
        put("sha256Checksum", sha256Checksum)
        put("keyFingerprint", keyFingerprint)
        put("status", status)
        put("protectedBackup", protectedBackup)
        put("recordCount", recordCount)
        if (wrappedDek.isNotBlank()) put("wrappedDek", wrappedDek)
        if (wrappedSalt.isNotBlank()) put("wrappedSalt", wrappedSalt)
        if (wrappedIv.isNotBlank()) put("wrappedIv", wrappedIv)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class KeyVaultCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val keyFingerprint: String = "",
    val wrappedKeyCiphertext: String = "",
    val iv: String = "",
    val salt: String = "",
    val iterations: Long = 65536L,
    val deviceLabel: String = "Android",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "keyFingerprint" to keyFingerprint,
        "wrappedKeyCiphertext" to wrappedKeyCiphertext,
        "iv" to iv,
        "salt" to salt,
        "iterations" to iterations,
        "deviceLabel" to deviceLabel,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class SyncMetaCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "Android",
    val pendingCount: Long = 0L,
    val failedCount: Long = 0L,
    val lastSyncStatus: String = "CONNECTED",
    val appVersion: String = "1.9.7",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "deviceName" to deviceName,
        "pendingCount" to pendingCount,
        "failedCount" to failedCount,
        "lastSyncStatus" to lastSyncStatus,
        "appVersion" to appVersion,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ShopNoticeCloud(
    @DocumentId val id: String = "",
    val uuid: String = "",
    val noticeUuid: String = "",
    val ownerUid: String = "",
    val title: String = "",
    val message: String = "",
    val targetRole: String = "ALL", // ALL, MANAGER, SALES_STAFF
    val senderName: String = "",
    val senderEmail: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val resolvedUuid = uuid.ifBlank { noticeUuid }.ifBlank { id }
        val resolvedRole = if (targetRole in listOf("ALL", "MANAGER", "SALES_STAFF")) targetRole else "ALL"
        return mapOf(
            "ownerUid" to ownerUid,
            "noticeUuid" to resolvedUuid,
            "title" to title.trim().ifBlank { "Notice" }.take(160),
            "message" to message.trim().ifBlank { "-" }.take(2000),
            "targetRole" to resolvedRole,
            "senderName" to senderName.trim().ifBlank { "Admin" }.take(128),
            "senderEmail" to senderEmail.trim().take(256),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}
