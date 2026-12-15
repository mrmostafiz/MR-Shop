package com.example.sync.drive

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.TimeUnit

data class DriveAboutInfo(
    val email: String,
    val storageUsedBytes: Long,
    val storageLimitBytes: Long
)

data class DriveFileItem(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val createdTimeMs: Long,
    val tier: String,
    val format: String,
    val periodKey: String,
    val encrypted: Boolean,
    val md5Checksum: String = "",
    val sha256Checksum: String = "",
    val keyFingerprint: String = "",
    val isProtected: Boolean = false
)

class GoogleDriveApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        const val BACKUP_FOLDER_NAME = "MR Shop Backup"
        private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    }

    fun fetchAbout(accessToken: String): Result<DriveAboutInfo> {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/about?fields=user(emailAddress),storageQuota(limit,usage,usageInDrive)")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive API error (${resp.code}): $bodyStr")
                }
                val json = JSONObject(bodyStr)
                val email = json.optJSONObject("user")?.optString("emailAddress").orEmpty()
                val quota = json.optJSONObject("storageQuota")
                val used = quota?.optString("usage")?.toLongOrNull() ?: 0L
                val limit = quota?.optString("limit")?.toLongOrNull() ?: 0L
                DriveAboutInfo(email = email, storageUsedBytes = used, storageLimitBytes = limit)
            }
        }
    }

    fun ensureBackupFolder(accessToken: String, cachedFolderId: String): Result<String> {
        return runCatching {
            if (cachedFolderId.isNotBlank()) {
                val checkReq = Request.Builder()
                    .url("https://www.googleapis.com/drive/v3/files/$cachedFolderId?fields=id,name,trashed,mimeType")
                    .header("Authorization", "Bearer $accessToken")
                    .get()
                    .build()
                val valid = runCatching {
                    client.newCall(checkReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val obj = JSONObject(resp.body?.string().orEmpty())
                        !obj.optBoolean("trashed", false) && obj.optString("mimeType") == FOLDER_MIME
                    }
                }.getOrDefault(false)
                if (valid) return@runCatching cachedFolderId
            }

            // Search for existing MR Shop Backup folder
            val query = "name='$BACKUP_FOLDER_NAME' and mimeType='$FOLDER_MIME' and trashed=false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val searchReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=files(id,name)&spaces=drive")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(searchReq).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive folder search error (${resp.code}): $bodyStr")
                }
                val files = JSONObject(bodyStr).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    return@runCatching files.getJSONObject(0).getString("id")
                }
            }

            // Create dedicated MR Shop Backup folder
            val metadata = JSONObject().apply {
                put("name", BACKUP_FOLDER_NAME)
                put("mimeType", FOLDER_MIME)
                put("description", "Automatic encrypted database backups for MR Shop")
            }.toString()

            val createReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id")
                .header("Authorization", "Bearer $accessToken")
                .post(metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(createReq).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive folder creation error (${resp.code}): $bodyStr")
                }
                JSONObject(bodyStr).getString("id")
            }
        }
    }

    fun uploadEncryptedBackup(
        accessToken: String,
        folderId: String,
        fileName: String,
        contentMimeType: String,
        payloadBytes: ByteArray,
        tier: String,
        format: String,
        periodKey: String,
        plainSha256: String = "",
        keyFingerprint: String = "",
        protectedBackup: Boolean = false
    ): Result<DriveFileItem> {
        return runCatching {
            val metadata = JSONObject().apply {
                put("name", fileName)
                put("parents", JSONArray().put(folderId))
                put("description", "MR Shop encrypted full database backup ($tier / $format)")
                put(
                    "appProperties",
                    JSONObject().apply {
                        put("mrShopApp", "true")
                        put("tier", tier)
                        put("format", format)
                        put("periodKey", periodKey)
                        put("encrypted", "true")
                        if (plainSha256.isNotBlank()) put("sha256", plainSha256)
                        if (keyFingerprint.isNotBlank()) put("keyFp", keyFingerprint)
                        put("protectedBackup", protectedBackup.toString())
                    }
                )
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(payloadBytes.toRequestBody(contentMimeType.toMediaType()))
                .build()

            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,size,md5Checksum,createdTime,appProperties")
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive upload error (${resp.code}): $bodyStr")
                }
                parseFileItem(JSONObject(bodyStr), payloadBytes.size.toLong())
            }
        }
    }

    fun verifyUploadedFile(accessToken: String, fileId: String, expectedMd5: String, expectedSize: Long): Result<DriveFileItem> {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?fields=id,name,size,md5Checksum,trashed,createdTime,appProperties")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive verify error (${resp.code}): $bodyStr")
                }
                val obj = JSONObject(bodyStr)
                if (obj.optBoolean("trashed", false)) {
                    throw IllegalStateException("Uploaded backup is marked trashed")
                }
                val item = parseFileItem(obj)
                if (expectedSize > 0 && item.sizeBytes != expectedSize) {
                    throw IllegalStateException("Upload size verification failed (expected $expectedSize, got ${item.sizeBytes})")
                }
                if (expectedMd5.isNotBlank() && item.md5Checksum.isNotBlank() && !expectedMd5.equals(item.md5Checksum, ignoreCase = true)) {
                    throw IllegalStateException("Upload MD5 checksum verification failed")
                }
                item
            }
        }
    }

    fun listBackups(accessToken: String, folderId: String): Result<List<DriveFileItem>> {
        return runCatching {
            val query = "'$folderId' in parents and trashed=false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$encodedQ&orderBy=createdTime+desc&pageSize=100&fields=files(id,name,size,md5Checksum,createdTime,appProperties)")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive list error (${resp.code}): $bodyStr")
                }
                val arr = JSONObject(bodyStr).optJSONArray("files") ?: JSONArray()
                val result = mutableListOf<DriveFileItem>()
                for (i in 0 until arr.length()) {
                    result.add(parseFileItem(arr.getJSONObject(i)))
                }
                result
            }
        }
    }

    fun downloadFileBytes(accessToken: String, fileId: String): Result<ByteArray> {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty()
                    throw IllegalStateException("Drive download error (${resp.code}): $err")
                }
                resp.body?.bytes() ?: throw IllegalStateException("Empty Drive file body")
            }
        }
    }

    fun ensureChildFolder(
        accessToken: String,
        parentFolderId: String?,
        folderName: String,
        description: String = "MR Shop automated folder"
    ): Result<String> {
        return runCatching {
            val escapedName = folderName.replace("'", "\\'")
            val parentClause = if (!parentFolderId.isNullOrBlank()) "'$parentFolderId' in parents and " else ""
            val query = "${parentClause}name='$escapedName' and mimeType='$FOLDER_MIME' and trashed=false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val searchReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=files(id,name)&spaces=drive")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(searchReq).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive child folder search error (${resp.code}): $bodyStr")
                }
                val files = JSONObject(bodyStr).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    return@runCatching files.getJSONObject(0).getString("id")
                }
            }

            val metadata = JSONObject().apply {
                put("name", folderName)
                put("mimeType", FOLDER_MIME)
                put("description", description)
                if (!parentFolderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(parentFolderId))
                }
            }.toString()

            val createReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id")
                .header("Authorization", "Bearer $accessToken")
                .post(metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(createReq).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive child folder creation error (${resp.code}): $bodyStr")
                }
                JSONObject(bodyStr).getString("id")
            }
        }
    }

    fun findFileInFolder(accessToken: String, folderId: String, fileName: String): Result<DriveFileItem?> {
        return runCatching {
            val escaped = fileName.replace("'", "\\'")
            val query = "'$folderId' in parents and name='$escaped' and trashed=false"
            val encodedQ = URLEncoder.encode(query, "UTF-8")
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?q=$encodedQ&pageSize=1&fields=files(id,name,size,md5Checksum,createdTime,appProperties)")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive file lookup error (${resp.code}): $bodyStr")
                }
                val arr = JSONObject(bodyStr).optJSONArray("files") ?: return@runCatching null
                if (arr.length() == 0) return@runCatching null
                parseFileItem(arr.getJSONObject(0))
            }
        }
    }

    fun uploadPdfFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        pdfBytes: ByteArray,
        periodKey: String
    ): Result<DriveFileItem> {
        return runCatching {
            val metadata = JSONObject().apply {
                put("name", fileName)
                put("parents", JSONArray().put(folderId))
                put("description", "MR Shop monthly Audit Report ($periodKey)")
                put(
                    "appProperties",
                    JSONObject().apply {
                        put("mrShopApp", "true")
                        put("reportType", "MONTHLY_AUDIT")
                        put("periodKey", periodKey)
                    }
                )
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadata.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(pdfBytes.toRequestBody("application/pdf".toMediaType()))
                .build()

            val req = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,size,md5Checksum,createdTime,appProperties")
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            client.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Drive PDF upload error (${resp.code}): $bodyStr")
                }
                parseFileItem(JSONObject(bodyStr), pdfBytes.size.toLong())
            }
        }
    }

    fun deleteFile(accessToken: String, fileId: String): Result<Unit> {
        return runCatching {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    val err = resp.body?.string().orEmpty()
                    throw IllegalStateException("Drive delete error (${resp.code}): $err")
                }
            }
        }
    }

    private fun parseFileItem(obj: JSONObject, fallbackSize: Long = 0L): DriveFileItem {
        val name = obj.optString("name")
        val props = obj.optJSONObject("appProperties")
        val tier = props?.optString("tier").orEmpty().ifBlank {
            when {
                name.contains("_daily_", ignoreCase = true) -> "DAILY"
                name.contains("_weekly_", ignoreCase = true) -> "WEEKLY"
                name.contains("_monthly_", ignoreCase = true) -> "MONTHLY"
                else -> "MANUAL"
            }
        }
        val format = props?.optString("format").orEmpty().ifBlank {
            if (name.contains(".zip", ignoreCase = true)) "ZIP" else "JSON"
        }
        val periodKey = props?.optString("periodKey").orEmpty()
        val encrypted = props?.optString("encrypted")?.toBoolean() ?: name.endsWith(".enc")
        val createdIso = obj.optString("createdTime")
        val createdMs = runCatching {
            if (createdIso.isNotBlank()) Instant.parse(createdIso).toEpochMilli()
            else System.currentTimeMillis()
        }.getOrDefault(System.currentTimeMillis())

        return DriveFileItem(
            id = obj.getString("id"),
            name = name,
            sizeBytes = obj.optString("size").toLongOrNull() ?: fallbackSize,
            createdTimeMs = createdMs,
            tier = tier,
            format = format,
            periodKey = periodKey,
            encrypted = encrypted,
            md5Checksum = obj.optString("md5Checksum"),
            sha256Checksum = props?.optString("sha256").orEmpty(),
            keyFingerprint = props?.optString("keyFp").orEmpty(),
            isProtected = props?.optString("protectedBackup")?.toBoolean() ?: false
        )
    }
}
