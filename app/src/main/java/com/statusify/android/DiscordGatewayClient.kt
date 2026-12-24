package com.statusify.android

import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit

data class PresencePayload(
    val title: String,
    val artist: String,
    val lyricLine: String,
    val album: String,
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
        .build()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var sequence: Int? = null
    private var connected = false
    private var manuallyClosed = false

    // Match Statusify's rate limit handling: max 5 presence updates per 20 seconds
    private val sendTimestamps = ArrayDeque<Long>()
    private var lastSentFingerprint: String = ""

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
        onStatus("Disconnected")
    }

    fun updatePresence(payload: PresencePayload) {
        if (!connected) return
        val fingerprint = "${payload.title}|${payload.artist}|${payload.lyricLine}"
        if (fingerprint == lastSentFingerprint) return

        val now = System.currentTimeMillis()
        synchronized(sendTimestamps) {
            while (sendTimestamps.isNotEmpty() && now - sendTimestamps.first() > 20_000L) {
                sendTimestamps.removeFirst()
            }
            if (sendTimestamps.size >= 5) {
                // Skip this update to avoid Gateway close code 4008 (rate limited)
                return
            }
            sendTimestamps.addLast(now)
        }

        lastSentFingerprint = fingerprint

        val activity = JSONObject().apply {
            put("name", payload.title.ifBlank { "Music" })
            put("type", 2) // Listening
            put("details", payload.lyricLine.ifBlank { payload.title }.take(128))
            put("state", payload.artist.ifBlank { "Unknown Artist" }.take(128))
            if (applicationId.isNotBlank()) {
                put("application_id", applicationId)
            }
            if (payload.startMs != null && payload.endMs != null && payload.endMs > payload.startMs) {
                put("timestamps", JSONObject().apply {
                    put("start", payload.startMs)
                    put("end", payload.endMs)
                })
            }
            if (payload.album.isNotBlank()) {
                put("assets", JSONObject().apply {
                    put("large_text", payload.album.take(128))
                })
            }
        }

        val packet = JSONObject().apply {
            put("op", 3)
            put("d", JSONObject().apply {
                put("since", JSONObject.NULL)
                put("activities", JSONArray().put(activity))
                put("status", "online")
                put("afk", true) // Keep mobile push notifications active
            })
        }
        webSocket?.send(packet.toString())
    }

    fun clearPresence() {
        lastSentFingerprint = ""
        val packet = JSONObject().apply {
            put("op", 3)
            put("d", JSONObject().apply {
                put("since", JSONObject.NULL)
                put("activities", JSONArray())
                put("status", "online")
                put("afk", true)
            })
        }
        webSocket?.send(packet.toString())
    }

    private fun identify() {
        val identify = JSONObject().apply {
            put("op", 2)
            put("d", JSONObject().apply {
                put("token", token)
                put("capabilities", 65)
                put("properties", JSONObject().apply {
                    put("os", "Android")
                    put("browser", "Discord Android")
                    put("device", Build.MODEL ?: "Android")
                })
                put("presence", JSONObject().apply {
                    put("status", "online")
                    put("since", 0)
                    put("activities", JSONArray())
                    put("afk", true)
                })
            })
        }
        webSocket?.send(identify.toString())
    }

    private fun startHeartbeat(intervalMs: Long) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            delay((intervalMs * 0.5).toLong())
            while (isActive) {
                val hb = JSONObject().apply {
                    put("op", 1)
                    put("d", sequence ?: JSONObject.NULL)
                }
                webSocket?.send(hb.toString())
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
                    10 -> { // Hello
                        val interval = json.getJSONObject("d").getLong("heartbeat_interval")
                        startHeartbeat(interval)
                        identify()
                    }
                    0 -> { // Dispatch
                        if (json.optString("t") == "READY") {
                            connected = true
                            onStatus("Connected to Discord")
                        }
                    }
                    9 -> { // Invalid Session
                        connected = false
                        onStatus("Invalid Discord session (check token)")
                    }
                }
            }
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            connected = false
            heartbeatJob?.cancel()
            if (!manuallyClosed) {
                onStatus("Disconnected ($code), reconnecting...")
                scope.launch {
                    delay(5_000L)
                    if (!manuallyClosed) connect()
                }
            }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            connected = false
            heartbeatJob?.cancel()
            if (!manuallyClosed) {
                onStatus("Connection error: ${t.message ?: "unknown"}")
                scope.launch {
                    delay(8_000L)
                    if (!manuallyClosed) connect()
                }
            }
        }
    }
}
