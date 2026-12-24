package com.statusify.android

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class LyricLine(val timeMs: Long, val text: String)

data class LyricsResult(
    val synced: List<LyricLine>,
    val instrumental: Boolean,
    val sourceLabel: String = ""
)

data class LyricsSearchCandidate(
    val id: Int,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSec: Int,
    val syncedLyrics: String,
    val instrumental: Boolean
)

class LrclibClient(
    private val context: Context? = null,
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    private val memCache = mutableMapOf<String, LyricsResult>()
    private val lrcRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)")

    private fun cacheDir(): File? {
        val ctx = context ?: return null
        return File(ctx.filesDir, "lyrics_cache").apply { mkdirs() }
    }

    private fun hashKey(key: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    private fun readDisk(key: String): LyricsResult? {
        val dir = cacheDir() ?: return null
        val f = File(dir, "${hashKey(key)}.json")
        if (!f.exists()) return null
        return runCatching {
            val obj = JSONObject(f.readText(Charsets.UTF_8))
            LyricsResult(
                synced = parseLrc(obj.optString("syncedLyrics", "")),
                instrumental = obj.optBoolean("instrumental", false),
                sourceLabel = obj.optString("sourceLabel", "cached")
            )
        }.getOrNull()
    }

    private fun writeDisk(key: String, rawSynced: String, instrumental: Boolean, label: String) {
        val dir = cacheDir() ?: return
        runCatching {
            val f = File(dir, "${hashKey(key)}.json")
            val obj = JSONObject().apply {
                put("syncedLyrics", rawSynced)
                put("instrumental", instrumental)
                put("sourceLabel", label)
            }
            f.writeText(obj.toString(), Charsets.UTF_8)
        }
    }

    fun pinLyrics(trackKey: String, candidate: LyricsSearchCandidate) {
        val label = "pinned"
        writeDisk("pin|$trackKey", candidate.syncedLyrics, candidate.instrumental, label)
        memCache["pin|$trackKey"] = LyricsResult(
            synced = parseLrc(candidate.syncedLyrics),
            instrumental = candidate.instrumental,
            sourceLabel = label
        )
    }

    fun clearPin(trackKey: String) {
        memCache.remove("pin|$trackKey")
        val dir = cacheDir() ?: return
        File(dir, "${hashKey("pin|$trackKey")}.json").delete()
    }

    suspend fun fetchLyrics(
        trackKey: String,
        title: String,
        artist: String,
        album: String,
        durationSec: Int
    ): LyricsResult = withContext(Dispatchers.IO) {
        // 1. Pinned user override
        memCache["pin|$trackKey"]?.let { return@withContext it }
        readDisk("pin|$trackKey")?.let {
            memCache["pin|$trackKey"] = it
            return@withContext it
        }

        // 2. Memory + disk cache
        val key = "${title.lowercase()}|${artist.lowercase()}|$durationSec"
        memCache[key]?.let { return@withContext it }
        readDisk(key)?.let {
            memCache[key] = it
            return@withContext it
        }

        // 3. LRCLIB /api/get then /api/search
        val cleanTitle = cleanTrackName(title)
        val exact = requestGet(cleanTitle, artist, album, durationSec)
        val chosen = exact ?: requestSearchRaw(cleanTitle, artist)

        val result = if (chosen != null) {
            val isInstrumental = chosen.optBoolean("instrumental", false)
            val syncedRaw = chosen.optString("syncedLyrics", "")
            val parsed = parseLrc(syncedRaw)
            if (parsed.isNotEmpty() || isInstrumental) {
                writeDisk(key, syncedRaw, isInstrumental, "lrclib")
            }
            LyricsResult(synced = parsed, instrumental = isInstrumental, sourceLabel = "lrclib")
        } else {
            LyricsResult(synced = emptyList(), instrumental = false, sourceLabel = "none")
        }

        memCache[key] = result
        result
    }

    suspend fun searchCandidates(query: String): List<LyricsSearchCandidate> = withContext(Dispatchers.IO) {
        val q = enc(query.trim())
        if (q.isBlank()) return@withContext emptyList()
        val request = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", "StatusifyAndroid/2.0 (https://github.com/KurepaBoss/Statusify)")
            .build()

        runCatching {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                val arr = JSONArray(body)
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    val synced = o.optString("syncedLyrics", "")
                    val inst = o.optBoolean("instrumental", false)
                    if (synced.isBlank() && !inst) return@mapNotNull null
                    LyricsSearchCandidate(
                        id = o.optInt("id"),
                        trackName = o.optString("trackName", ""),
                        artistName = o.optString("artistName", ""),
                        albumName = o.optString("albumName", ""),
                        durationSec = o.optInt("duration", 0),
                        syncedLyrics = synced,
                        instrumental = inst
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun requestGet(title: String, artist: String, album: String, durationSec: Int): JSONObject? {
        val params = buildString {
            append("track_name=").append(enc(title))
            append("&artist_name=").append(enc(artist))
            if (album.isNotBlank()) append("&album_name=").append(enc(album))
            if (durationSec > 0) append("&duration=").append(durationSec)
        }
        val request = Request.Builder()
            .url("https://lrclib.net/api/get?$params")
            .header("User-Agent", "StatusifyAndroid/2.0 (https://github.com/KurepaBoss/Statusify)")
            .build()

        return runCatching {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private fun requestSearchRaw(title: String, artist: String): JSONObject? {
        val q = enc("$artist $title")
        val request = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", "StatusifyAndroid/2.0 (https://github.com/KurepaBoss/Statusify)")
            .build()

        return runCatching {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val arr = JSONArray(body)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    if (!obj.optString("syncedLyrics", "").isNullOrBlank()) return@use obj
                }
                if (arr.length() > 0) arr.getJSONObject(0) else null
            }
        }.getOrNull()
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val lines = mutableListOf<LyricLine>()
        for (line in raw.lines()) {
            val match = lrcRegex.find(line) ?: continue
            val min = match.groupValues[1].toLong()
            val sec = match.groupValues[2].toLong()
            val fracStr = match.groupValues[3]
            val msPart = when (fracStr.length) {
                0 -> 0L
                1 -> fracStr.toLong() * 100L
                2 -> fracStr.toLong() * 10L
                else -> fracStr.take(3).toLong()
            }
            val totalMs = min * 60_000L + sec * 1_000L + msPart
            val text = match.groupValues[4].trim()
            lines.add(LyricLine(totalMs, text))
        }
        return lines.sortedBy { it.timeMs }
    }

    private fun cleanTrackName(title: String): String = title
        .replace(Regex("\\s*\\((official|lyric|audio|video|hd|4k).*?\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\[(official|lyric|audio|video|hd|4k).*?]", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
