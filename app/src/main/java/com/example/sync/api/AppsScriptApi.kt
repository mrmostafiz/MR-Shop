package com.example.sync.api

import com.example.data.entities.SyncQueueEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PingResult(
    val success: Boolean,
    val message: String,
    val spreadsheetName: String = ""
)

data class BatchSyncResult(
    val success: Boolean,
    val acceptedEventUuids: List<String> = emptyList(),
    val errorMessage: String = ""
)

class AppsScriptApi(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    private val textPlainMediaType = "text/plain; charset=utf-8".toMediaType()

    private fun validateWebAppUrl(webAppUrl: String): String? {
        val trimmed = webAppUrl.trim()
        if (trimmed.isBlank() || !trimmed.startsWith("https://")) {
            return "Invalid Apps Script HTTPS URL"
        }
        if (trimmed.endsWith("/dev") || trimmed.contains("/dev?")) {
            return "Use the deployed /exec URL instead of /dev"
        }
        return null
    }

    private fun formatHttpError(code: Int, redirectedHost: String?, bodyStr: String): String {
        if (redirectedHost != null && redirectedHost.contains("accounts.google.com", ignoreCase = true)) {
            return "Google Sheets HTTP 401 — Apps Script Deploy-এ 'Who has access: Anyone' সেট করুন"
        }
        if (code == 401 || code == 403) {
            return "Google Sheets HTTP $code — Apps Script 'Who has access: Anyone' সেট করুন অথবা Sheets ডিসকানেক্ট করুন"
        }
        val trimmedBody = bodyStr.trimStart()
        if (trimmedBody.startsWith("<!DOCTYPE", ignoreCase = true) || trimmedBody.startsWith("<html", ignoreCase = true)) {
            return "Google Sheets HTTP $code — HTML response (Apps Script 'Anyone' অ্যাক্সেস চেক করুন)"
        }
        return "HTTP $code"
    }

    suspend fun ping(webAppUrl: String, spreadsheetId: String): PingResult =
        withContext(Dispatchers.IO) {
            val cleanUrl = webAppUrl.trim()
            val validationError = validateWebAppUrl(cleanUrl)
            if (validationError != null) {
                return@withContext PingResult(false, validationError)
            }
            try {
                val payload = JSONObject().apply {
                    put("action", "ping")
                    if (spreadsheetId.isNotBlank()) put("spreadsheetId", spreadsheetId.trim())
                }
                val request = Request.Builder()
                    .url(cleanUrl)
                    .post(payload.toString().toRequestBody(textPlainMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    val finalHost = response.request.url.host
                    if (finalHost.contains("accounts.google.com", ignoreCase = true)) {
                        return@withContext PingResult(
                            false,
                            formatHttpError(401, finalHost, bodyStr)
                        )
                    }
                    if (!response.isSuccessful) {
                        return@withContext PingResult(
                            false,
                            formatHttpError(response.code, finalHost, bodyStr)
                        )
                    }
                    val json = runCatching { JSONObject(bodyStr) }.getOrNull()
                    if (json != null && json.optBoolean("ok", false)) {
                        PingResult(
                            success = true,
                            message = json.optString("message", "Connected"),
                            spreadsheetName = json.optString("spreadsheetName", "")
                        )
                    } else {
                        val err = json?.optString("error", "Unexpected response from Apps Script")
                            ?: formatHttpError(response.code, finalHost, bodyStr)
                        PingResult(false, err)
                    }
                }
            } catch (e: Exception) {
                PingResult(false, e.localizedMessage ?: "Network error")
            }
        }

    suspend fun syncBatch(
        webAppUrl: String,
        spreadsheetId: String,
        events: List<SyncQueueEntity>
    ): BatchSyncResult = withContext(Dispatchers.IO) {
        if (events.isEmpty()) return@withContext BatchSyncResult(true, emptyList())
        val cleanUrl = webAppUrl.trim()
        val validationError = validateWebAppUrl(cleanUrl)
        if (validationError != null) {
            return@withContext BatchSyncResult(false, errorMessage = validationError)
        }
        try {
            val eventsArray = JSONArray()
            for (ev in events) {
                eventsArray.put(JSONObject().apply {
                    put("eventUuid", ev.eventUuid)
                    put("entityType", ev.entityType)
                    put("entityUuid", ev.entityUuid)
                    put("operation", ev.operation)
                    put("payload", runCatching { JSONObject(ev.payloadJson) }.getOrElse { ev.payloadJson })
                    put("userId", ev.userId)
                    put("createdAt", ev.createdAt)
                    put("updatedAt", ev.updatedAt)
                })
            }
            val body = JSONObject().apply {
                put("action", "syncBatch")
                if (spreadsheetId.isNotBlank()) put("spreadsheetId", spreadsheetId.trim())
                put("events", eventsArray)
            }
            val request = Request.Builder()
                .url(cleanUrl)
                .post(body.toString().toRequestBody(textPlainMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val finalHost = response.request.url.host
                if (finalHost.contains("accounts.google.com", ignoreCase = true)) {
                    return@withContext BatchSyncResult(
                        false,
                        errorMessage = formatHttpError(401, finalHost, raw)
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext BatchSyncResult(
                        false,
                        errorMessage = formatHttpError(response.code, finalHost, raw)
                    )
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                    ?: return@withContext BatchSyncResult(
                        false,
                        errorMessage = formatHttpError(response.code, finalHost, raw)
                    )
                if (!json.optBoolean("ok", false)) {
                    return@withContext BatchSyncResult(
                        false,
                        errorMessage = json.optString("error", "Sync rejected by server")
                    )
                }
                val accepted = mutableListOf<String>()
                val arr = json.optJSONArray("acceptedUuids")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        accepted.add(arr.optString(i))
                    }
                } else {
                    accepted.addAll(events.map { it.eventUuid })
                }
                BatchSyncResult(success = true, acceptedEventUuids = accepted)
            }
        } catch (e: Exception) {
            BatchSyncResult(false, errorMessage = e.localizedMessage ?: "Connection failed")
        }
    }
}
