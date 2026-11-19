package com.example.sync.firebase

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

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
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "entityType" to entityType,
        "entityUuid" to entityUuid,
        "operation" to operation,
        "payloadSummary" to payloadSummary,
        "checksum" to checksum,
        "sourceDevice" to sourceDevice,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    fun toUpdateMap(): Map<String, Any> = mapOf(
        "entityType" to entityType,
        "operation" to operation,
        "payloadSummary" to payloadSummary,
        "checksum" to checksum,
        "sourceDevice" to sourceDevice,
        "updatedAt" to FieldValue.serverTimestamp()
    )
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
    val appVersion: String = "1.0",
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
