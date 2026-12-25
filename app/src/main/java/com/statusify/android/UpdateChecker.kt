package com.statusify.android

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class UpdateCheckResult(
    val hasUpdate: Boolean,
    val latestVersion: String = "",
    val downloadUrl: String = "",
    val message: String = ""
)

object UpdateChecker {
    const val CURRENT_VERSION = "4.3.1"
    private const val REPO_LATEST_URL = "https://api.github.com/repos/Kazumasan7/StatusifyAndroid/releases/latest"

    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(REPO_LATEST_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StatusifyAndroid/$CURRENT_VERSION")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use UpdateCheckResult(
                        hasUpdate = false,
                        message = if (resp.code == 404) "No public release found (private repo or no release published yet)."
                        else "Update check failed (${resp.code})."
                    )
                }
                val json = JSONObject(resp.body?.string() ?: return@use UpdateCheckResult(false, message = "Empty response."))
                val tag = json.optString("tag_name", "").removePrefix("v").trim()
                val htmlUrl = json.optString("html_url", "")
                var apkUrl = htmlUrl
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val a = assets.getJSONObject(i)
                        if (a.optString("name", "").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = a.optString("browser_download_url", htmlUrl)
                            break
                        }
                    }
                }
                if (tag.isNotBlank() && isNewer(tag, CURRENT_VERSION)) {
                    UpdateCheckResult(true, tag, apkUrl, "New version v$tag available!")
                } else {
                    UpdateCheckResult(false, tag, htmlUrl, "You are on the latest version (v$CURRENT_VERSION).")
                }
            }
        }.getOrElse {
            UpdateCheckResult(false, message = "Network error while checking updates.")
        }
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val rParts = remote.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val lParts = local.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        return false
    }
}
