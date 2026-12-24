package com.statusify.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CoverInfo(
    val url: String?,
    val bitmap: Bitmap?,
    val accentColorInt: Int
)

class AlbumArtClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val defaultAccent = Color.rgb(168, 28, 48)
    private val cache = mutableMapOf<String, CoverInfo>()

    suspend fun fetchCover(title: String, artist: String): CoverInfo = withContext(Dispatchers.IO) {
        val key = "${title.lowercase()}|${artist.lowercase()}"
        cache[key]?.let { return@withContext it }

        val query = URLEncoder.encode("$artist $title", "UTF-8")
        val req = Request.Builder()
            .url("https://itunes.apple.com/search?term=$query&entity=song&limit=1")
            .header("User-Agent", "StatusifyAndroid/3.0")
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

        val bmp = if (!url.isNullOrBlank()) downloadBitmap(url) else null
        val accent = if (bmp != null) extractDominantColor(bmp) else defaultAccent
        val info = CoverInfo(url = url, bitmap = bmp, accentColorInt = accent)
        cache[key] = info
        info
    }

    private fun downloadBitmap(url: String): Bitmap? = runCatching {
        val req = Request.Builder().url(url).build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val bytes = resp.body?.bytes() ?: return@use null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }
    }.getOrNull()

    fun extractDominantColor(bitmap: Bitmap): Int {
        val scaled = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var weightSum = 0L
        val hsv = FloatArray(3)

        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val px = scaled.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                Color.RGBToHSV(r, g, b, hsv)
                val sat = hsv[1]
                val v = hsv[2]
                // Ignore near-black and near-white pixels for rich dynamic tint
                if (v < 0.14f || v > 0.96f) continue
                val w = (1 + (sat * 6f).toInt()).toLong()
                rSum += r * w
                gSum += g * w
                bSum += b * w
                weightSum += w
            }
        }
        if (weightSum == 0L) return defaultAccent
        val avgR = (rSum / weightSum).toInt().coerceIn(28, 220)
        val avgG = (gSum / weightSum).toInt().coerceIn(28, 220)
        val avgB = (bSum / weightSum).toInt().coerceIn(28, 220)
        Color.RGBToHSV(avgR, avgG, avgB, hsv)
        hsv[1] = (hsv[1] * 1.15f).coerceIn(0.30f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.82f)
        return Color.HSVToColor(hsv)
    }
}
