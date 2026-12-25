package com.statusify.android

import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class PresencePayload(
    val title: String,
    val details: String,
    val state: String,
    val album: String,
    val coverExternalAsset: String?,
    val buttonLabel: String?,
    val buttonUrl: String?,
    val startMs: Long?,
    val endMs: Long?
)

class DiscordGatewayClient(
    private val token: String,
    private val applicationId: String,
    private val onStatus: (String) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var sequence: Int? = null
    private var connected = false
    private var manuallyClosed = false

    private val sendTimestamps = ArrayDeque<Long>()
    private var lastSentFingerprint = ""
    private var lastSkippedFingerprint = ""
    private var lastSentStartMs: Long? = null
    private var lastSentEndMs: Long? = null
    private val externalAssetCache = mutableMapOf<String, String>()

    var rateLimitedCount: Int = 0
        private set

    fun resetRateLimitCounter() {
        rateLimitedCount = 0
        lastSkippedFingerprint = ""
    }

    fun connect() {
        manuallyClosed = false
        val request = Request.Builder()
            .url("wss://gateway.discord.gg/?v=10&encoding=json")
            .build()
        onStatus("Connecting to Discord...")
        webSocket = http.newWebSocket(request, listener)
    }

    fun disconnect() {
        manuallyClosed = true
        heartbeatJob?.cancel()
        heartbeatJob = null
        connected = false
        clearPresence()
        webSocket?.close(1000, "Client stopped")
        webSocket = null
        scope.cancel()
        onStatus("Disconnected")
    }

    suspend fun resolveExternalAsset(imageUrl: String): String? = withContext(Dispatchers.IO) {
        if (applicationId.isBlank() || imageUrl.isBlank()) return@withContext null
        externalAssetCache[imageUrl]?.let { return@withContext it }

        val json = JSONObject().put("urls", JSONArray().put(imageUrl)).toString()
        val req = Request.Builder()
            .url("https://discord.com/api/v9/applications/$applicationId/external-assets")
            .header("Authorization", token)
            .header("Content-Type", "application/json")
            .post(json.toRequestBody("application/json".toMediaType()))
            .build()

        val asset = runCatching {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string() ?: return@use null)
                if (arr.length() == 0) return@use null
                val path = arr.getJSONObject(0).optString("external_asset_path", "")
                if (path.isBlank()) null else "mp:$path"
            }
        }.getOrNull()

        if (asset != null) externalAssetCache[imageUrl] = asset
        asset
    }

    fun updatePresence(payload: PresencePayload) {
        if (!connected) return
        val fingerprint = "${payload.title}|${payload.details}|${payload.state}|${payload.coverExternalAsset.orEmpty()}"
        val startDrifted = when {
            payload.startMs == null && lastSentStartMs == null -> false
            payload.startMs == null || lastSentStartMs == null -> true
            else -> abs(payload.startMs - lastSentStartMs!!) > 3_000L
        }
        val endDrifted = when {
            payload.endMs == null && lastSentEndMs == null -> false
            payload.endMs == null || lastSentEndMs == null -> true
            else -> abs(payload.endMs - lastSentEndMs!!) > 2_000L
        }
        if (fingerprint == lastSentFingerprint && !startDrifted && !endDrifted) return

        val now = System.currentTimeMillis()
        synchronized(sendTimestamps) {
            while (sendTimestamps.isNotEmpty() && now - sendTimestamps.first() > 20_000L) {
                sendTimestamps.removeFirst()
            }
            if (sendTimestamps.size >= 5) {
                if (fingerprint != lastSkippedFingerprint) {
                    rateLimitedCount++
                    lastSkippedFingerprint = fingerprint
                }
                return
            }
            sendTimestamps.addLast(now)
        }

        lastSentFingerprint = fingerprint
        lastSkippedFingerprint = ""
        lastSentStartMs = payload.startMs
        lastSentEndMs = payload.endMs

        val activity = JSONObject().apply {
            put("name", payload.title.ifBlank { "Music" })
            put("type", 2)
            put("details", payload.details.ifBlank { payload.title }.take(128))
            put("state", payload.state.ifBlank { "Listening" }.take(128))
            if (applicationId.isNotBlank()) put("application_id", applicationId)
            if (payload.startMs != null && payload.endMs != null && payload.endMs > payload.startMs) {
                put("timestamps", JSONObject().put("start", payload.startMs).put("end", payload.endMs))
            }
            val assets = JSONObject()
            if (payload.album.isNotBlank()) assets.put("large_text", payload.album.take(128))
            if (!payload.coverExternalAsset.isNullOrBlank()) assets.put("large_image", payload.coverExternalAsset)
            if (assets.length() > 0) put("assets", assets)
            if (applicationId.isNotBlank() && !payload.buttonLabel.isNullOrBlank() && !payload.buttonUrl.isNullOrBlank()) {
                put("buttons", JSONArray().put(payload.buttonLabel.take(32)))
                put("metadata", JSONObject().put("button_urls", JSONArray().put(payload.buttonUrl)))
            }
        }

        val packet = JSONObject().put("op", 3).put(
            "d",
            JSONObject()
                .put("since", JSONObject.NULL)
                .put("activities", JSONArray().put(activity))
                .put("status", "online")
                .put("afk", true)
        )
        webSocket?.send(packet.toString())
    }

    fun clearPresence() {
        lastSentFingerprint = ""
        lastSkippedFingerprint = ""
        lastSentStartMs = null
        lastSentEndMs = null
        val packet = JSONObject().put("op", 3).put(
            "d",
            JSONObject()
                .put("since", JSONObject.NULL)
                .put("activities", JSONArray())
                .put("status", "online")
                .put("afk", true)
        )
        webSocket?.send(packet.toString())
    }

    private fun identify() {
        val identify = JSONObject().put("op", 2).put(
            "d",
            JSONObject()
                .put("token", token)
                .put("capabilities", 65)
                .put(
                    "properties",
                    JSONObject()
                        .put("os", "Android")
                        .put("browser", "Discord Android")
                        .put("device", Build.MODEL ?: "Android")
                )
                .put(
                    "presence",
                    JSONObject()
                        .put("status", "online")
                        .put("since", 0)
                        .put("activities", JSONArray())
                        .put("afk", true)
                )
        )
        webSocket?.send(identify.toString())
    }

    private fun startHeartbeat(intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay((intervalMs * 0.5).toLong())
            while (isActive) {
                webSocket?.send(
                    JSONObject().put("op", 1).put("d", sequence ?: JSONObject.NULL).toString()
                )
                delay(intervalMs)
            }
        }
    }

    private val listener = object : WebSocketListener() {
        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching {
                val json = JSONObject(text)
                if (!json.isNull("s")) sequence = json.getInt("s")
                when (json.optInt("op")) {
                    10 -> {
                        startHeartbeat(json.getJSONObject("d").getLong("heartbeat_interval"))
                        identify()
                    }
                    0 -> if (json.optString("t") == "READY") {
                        connected = true
                        onStatus("Connected to Discord")
                    }
                    9 -> {
                        connected = false
                        onStatus("Invalid session (check token)")
                    }
                }
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            connected = false
            heartbeatJob?.cancel()
            if (!manuallyClosed) {
                onStatus("Disconnected ($code), reconnecting...")
                scope.launch { delay(5_000L); if (!manuallyClosed) connect() }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            connected = false
            heartbeatJob?.cancel()
            if (!manuallyClosed) {
                onStatus("Connection error: ${t.message ?: "unknown"}")
                scope.launch { delay(8_000L); if (!manuallyClosed) connect() }
            }
        }
    }
}
