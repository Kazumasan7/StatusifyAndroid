package com.statusify.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LyricLine(val timeMs: Long, val text: String)

data class LyricsResult(
    val synced: List<LyricLine>,
    val instrumental: Boolean
)

class LrclibClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    private val cache = mutableMapOf<String, LyricsResult>()
    private val lrcRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?](.*)")

    suspend fun fetchLyrics(
        title: String,
        artist: String,
        album: String,
        durationSec: Int
    ): LyricsResult = withContext(Dispatchers.IO) {
        val key = "${title.lowercase()}|${artist.lowercase()}|$durationSec"
        cache[key]?.let { return@withContext it }

        val cleanTitle = cleanTrackName(title)
        val exact = requestGet(cleanTitle, artist, album, durationSec)
        val chosen = exact ?: requestSearch(cleanTitle, artist)

        val result = if (chosen != null) {
            val isInstrumental = chosen.optBoolean("instrumental", false)
            val syncedRaw = chosen.optString("syncedLyrics", "")
            val parsed = parseLrc(syncedRaw)
            LyricsResult(synced = parsed, instrumental = isInstrumental)
        } else {
            LyricsResult(synced = emptyList(), instrumental = false)
        }

        cache[key] = result
        result
    }

    private fun requestGet(
        title: String,
        artist: String,
        album: String,
        durationSec: Int
    ): JSONObject? {
        val params = buildString {
            append("track_name=").append(enc(title))
            append("&artist_name=").append(enc(artist))
            if (album.isNotBlank()) append("&album_name=").append(enc(album))
            if (durationSec > 0) append("&duration=").append(durationSec)
        }
        val request = Request.Builder()
            .url("https://lrclib.net/api/get?$params")
            .header("User-Agent", "StatusifyAndroid/1.0 (https://github.com/KurepaBoss/Statusify)")
            .build()

        return runCatching {
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private fun requestSearch(title: String, artist: String): JSONObject? {
        val q = enc("$artist $title")
        val request = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", "StatusifyAndroid/1.0 (https://github.com/KurepaBoss/Statusify)")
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

    private fun cleanTrackName(title: String): String {
        return title
            .replace(Regex("\\s*\\((official|lyric|audio|video|hd|4k).*?\\)", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\[(official|lyric|audio|video|hd|4k).*?]", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
