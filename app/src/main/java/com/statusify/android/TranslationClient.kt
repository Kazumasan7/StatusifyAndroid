package com.statusify.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class TranslationClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val cache = mutableMapOf<String, String>()

    suspend fun translateOrRomanize(text: String, targetLang: String): String = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isBlank() || clean == "♪") return@withContext ""
        val key = "$targetLang|$clean"
        cache[key]?.let { return@withContext it }

        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLang&dt=t&dt=rm&q=" +
            URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0").build()

        val result = runCatching {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                val root = JSONArray(resp.body?.string() ?: return@use "")
                val sentences = root.optJSONArray(0) ?: return@use ""
                val translated = buildString {
                    for (i in 0 until sentences.length()) {
                        val s = sentences.optJSONArray(i) ?: continue
                        if (!s.isNull(0)) append(s.optString(0, ""))
                    }
                }.trim()
                val romanized = runCatching {
                    val last = sentences.optJSONArray(sentences.length() - 1)
                    if (last != null && last.length() >= 4 && !last.isNull(3)) last.optString(3, "") else ""
                }.getOrDefault("")
                when {
                    romanized.isNotBlank() && !romanized.equals(clean, true) -> romanized
                    translated.isNotBlank() && !translated.equals(clean, true) -> translated
                    else -> ""
                }
            }
        }.getOrDefault("")

        cache[key] = result
        result
    }
}
