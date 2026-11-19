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
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun ping(webAppUrl: String, spreadsheetId: String): PingResult =
        withContext(Dispatchers.IO) {
            if (webAppUrl.isBlank() || !webAppUrl.startsWith("https://")) {
                return@withContext PingResult(false, "Invalid Apps Script HTTPS URL")
            }
            try {
                val payload = JSONObject().apply {
                    put("action", "ping")
                    if (spreadsheetId.isNotBlank()) put("spreadsheetId", spreadsheetId)
                }
                val request = Request.Builder()
                    .url(webAppUrl)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext PingResult(false, "HTTP ${response.code}: $bodyStr")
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
                            ?: "Non-JSON response (verify Web App 'Anyone' access)"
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
        if (webAppUrl.isBlank()) {
            return@withContext BatchSyncResult(false, errorMessage = "Google Sheets not configured")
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
                if (spreadsheetId.isNotBlank()) put("spreadsheetId", spreadsheetId)
                put("events", eventsArray)
            }
            val request = Request.Builder()
                .url(webAppUrl)
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext BatchSyncResult(false, errorMessage = "HTTP ${response.code}")
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                    ?: return@withContext BatchSyncResult(false, errorMessage = "Invalid server response")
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
