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
    val message: String = "",
    val isError: Boolean = false
)

object UpdateChecker {
    const val CURRENT_VERSION = "4.3.6"
    private const val REPO_LATEST_API = "https://api.github.com/repos/Kazumasan7/StatusifyAndroid/releases/latest"
    private const val REPO_LATEST_WEB = "https://github.com/Kazumasan7/StatusifyAndroid/releases/latest"

    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val noRedirectHttp = http.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val apiResult = runCatching {
            val req = Request.Builder()
                .url(REPO_LATEST_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "StatusifyAndroid/$CURRENT_VERSION")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 403 || resp.code == 429) return@use null
                    val msg = if (resp.code == 404) "No public release found yet." else "Update check failed (${resp.code})."
                    return@use UpdateCheckResult(false, message = msg, isError = true)
                }
                val json = JSONObject(resp.body?.string() ?: return@use null)
                val tag = json.optString("tag_name", "").removePrefix("v").trim()
                val htmlUrl = json.optString("html_url", REPO_LATEST_WEB)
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
                buildResult(tag, apkUrl)
            }
        }.getOrNull()

        if (apiResult != null) return@withContext apiResult

        // Fallback via GitHub web redirect (no API rate limit!)
        runCatching {
            val req = Request.Builder()
                .url(REPO_LATEST_WEB)
                .header("User-Agent", "StatusifyAndroid/$CURRENT_VERSION")
                .build()
            noRedirectHttp.newCall(req).execute().use { resp ->
                val loc = resp.header("Location").orEmpty()
                val marker = "/releases/tag/"
                val idx = loc.indexOf(marker)
                if (idx >= 0) {
                    val rawTag = loc.substring(idx + marker.length).trim().trimEnd('/')
                    val tag = rawTag.removePrefix("v")
                    val apkUrl = "https://github.com/Kazumasan7/StatusifyAndroid/releases/download/$rawTag/Statusify.Android.apk"
                    buildResult(tag, apkUrl)
                } else {
                    UpdateCheckResult(false, message = "Could not check updates right now (rate limit).", isError = true)
                }
            }
        }.getOrElse {
            UpdateCheckResult(false, message = "Network error while checking updates.", isError = true)
        }
    }

    private fun buildResult(tag: String, downloadUrl: String): UpdateCheckResult {
        return if (tag.isNotBlank() && isNewer(tag, CURRENT_VERSION)) {
            UpdateCheckResult(true, tag, downloadUrl, "New version v$tag available!")
        } else {
            UpdateCheckResult(false, tag, downloadUrl, "You are on the latest version (v$CURRENT_VERSION).")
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
