package com.statusify.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class AlbumArtClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val cache = mutableMapOf<String, String?>()

    suspend fun fetchCoverUrl(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        val key = "${title.lowercase()}|${artist.lowercase()}"
        if (cache.containsKey(key)) return@withContext cache[key]

        val query = URLEncoder.encode("$artist $title", "UTF-8")
        val req = Request.Builder()
            .url("https://itunes.apple.com/search?term=$query&entity=song&limit=1")
            .header("User-Agent", "StatusifyAndroid/2.0")
            .build()

        val url = runCatching {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val results = JSONObject(body).optJSONArray("results") ?: return@use null
                if (results.length() == 0) return@use null
                val art100 = results.getJSONObject(0).optString("artworkUrl100", "")
                if (art100.isBlank()) null else art100.replace("100x100bb", "512x512bb")
            }
        }.getOrNull()

        cache[key] = url
        url
    }
}
