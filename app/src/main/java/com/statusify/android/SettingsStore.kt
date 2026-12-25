package com.statusify.android

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AppProfile(val name: String, val appId: String)

data class HistoryEntry(
    val title: String,
    val artist: String,
    val album: String,
    val source: String,
    val playedAtMs: Long,
    val durationSec: Int,
    val hasSyncedLyrics: Boolean
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("statusify_prefs", Context.MODE_PRIVATE)

    var discordToken: String
        get() = SecureTokenStore.loadToken(prefs)
        set(value) = SecureTokenStore.saveToken(prefs, value)

    var applicationId: String
        get() = prefs.getString("application_id", "").orEmpty()
        set(value) = prefs.edit().putString("application_id", value.trim()).apply()

    var language: String
        get() = prefs.getString("app_lang", "en").orEmpty()
        set(value) = prefs.edit().putString("app_lang", value).apply()

    var enableSpotify: Boolean
        get() = prefs.getBoolean("enable_spotify", true)
        set(value) = prefs.edit().putBoolean("enable_spotify", value).apply()

    var enableAllApps: Boolean
        get() = prefs.getBoolean("enable_all_apps", true)
        set(value) = prefs.edit().putBoolean("enable_all_apps", value).apply()

    var enableYoutubeMusic: Boolean
        get() = prefs.getBoolean("enable_ytmusic", true)
        set(value) = prefs.edit().putBoolean("enable_ytmusic", value).apply()

    var enableAlbumArt: Boolean
        get() = prefs.getBoolean("enable_album_art", true)
        set(value) = prefs.edit().putBoolean("enable_album_art", value).apply()

    var enableListenButton: Boolean
        get() = prefs.getBoolean("enable_listen_button", true)
        set(value) = prefs.edit().putBoolean("enable_listen_button", value).apply()

    var enableTranslation: Boolean
        get() = prefs.getBoolean("enable_translation", false)
        set(value) = prefs.edit().putBoolean("enable_translation", value).apply()

    var hideAds: Boolean
        get() = prefs.getBoolean("hide_ads", true)
        set(value) = prefs.edit().putBoolean("hide_ads", value).apply()

    var hideSwearWords: Boolean
        get() = prefs.getBoolean("hide_swear_words", false)
        set(value) = prefs.edit().putBoolean("hide_swear_words", value).apply()

    var showPausedStatus: Boolean
        get() = prefs.getBoolean("show_paused", true)
        set(value) = prefs.edit().putBoolean("show_paused", value).apply()

    var instrumentalText: String
        get() = prefs.getString("instrumental_text", "♪ Instrumental ♪").orEmpty()
        set(value) = prefs.edit().putString("instrumental_text", value).apply()

    var detailsTemplate: String
        get() = prefs.getString("details_template", "{lyric}").orEmpty()
        set(value) = prefs.edit().putString("details_template", value.ifBlank { "{lyric}" }).apply()

    var stateTemplate: String
        get() = prefs.getString("state_template", "{artist}").orEmpty()
        set(value) = prefs.edit().putString("state_template", value.ifBlank { "{artist}" }).apply()

    var offsetMs: Long
        get() = prefs.getLong("offset_ms", 0L)
        set(value) = prefs.edit().putLong("offset_ms", value.coerceIn(-5000L, 5000L)).apply()

    var preSendLeadMs: Long
        get() = prefs.getLong("presend_lead_ms", 500L)
        set(value) = prefs.edit().putLong("presend_lead_ms", value.coerceIn(0L, 2000L)).apply()

    var themeMode: String
        get() = prefs.getString("theme_mode", "dynamic").orEmpty()
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    var autoEstimatePlainLyrics: Boolean
        get() = prefs.getBoolean("auto_estimate_plain", true)
        set(value) = prefs.edit().putBoolean("auto_estimate_plain", value).apply()

    var hapticsEnabled: Boolean
        get() = prefs.getBoolean("haptics_enabled", true)
        set(value) = prefs.edit().putBoolean("haptics_enabled", value).apply()

    var displayMode: String
        get() = prefs.getString("display_mode", "lyrics").orEmpty()
        set(value) = prefs.edit().putString("display_mode", value).apply()

    var overlayTextSizeSp: Float
        get() = prefs.getFloat("overlay_text_size_sp", 14f)
        set(value) = prefs.edit().putFloat("overlay_text_size_sp", value.coerceIn(11f, 26f)).apply()

    var overlayAlpha: Float
        get() = prefs.getFloat("overlay_alpha", 0.86f)
        set(value) = prefs.edit().putFloat("overlay_alpha", value.coerceIn(0.25f, 1f)).apply()

    var overlayLocked: Boolean
        get() = prefs.getBoolean("overlay_locked", false)
        set(value) = prefs.edit().putBoolean("overlay_locked", value).apply()

    var blacklistRaw: String
        get() = prefs.getString("blacklist_raw", "").orEmpty()
        set(value) = prefs.edit().putString("blacklist_raw", value).apply()

    fun addBlacklistTerm(term: String) {
        val clean = term.trim()
        if (clean.isEmpty()) return
        val existing = getBlacklistTerms()
        if (existing.any { it.equals(clean, ignoreCase = true) }) return
        blacklistRaw = if (blacklistRaw.isBlank()) clean else "${blacklistRaw.trimEnd()}, $clean"
    }

    fun getBlacklistTerms(): List<String> =
        blacklistRaw.split(",", "\n")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

    fun getSongOffset(trackKey: String): Long {
        val raw = prefs.getString("song_offsets_json", "{}").orEmpty()
        return runCatching { JSONObject(raw).optLong(trackKey, 0L) }.getOrDefault(0L)
    }

    fun setSongOffset(trackKey: String, offset: Long) {
        val clamped = offset.coerceIn(-5000L, 5000L)
        val raw = prefs.getString("song_offsets_json", "{}").orEmpty()
        val obj = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        if (clamped == 0L) obj.remove(trackKey) else obj.put(trackKey, clamped)
        prefs.edit().putString("song_offsets_json", obj.toString()).apply()
    }

    fun getProfiles(): List<AppProfile> {
        val raw = prefs.getString("app_profiles_json", "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                AppProfile(o.getString("name"), o.getString("appId"))
            }
        }.getOrDefault(emptyList())
    }

    fun saveProfile(name: String, appId: String) {
        val cleanName = name.trim()
        val cleanId = appId.trim()
        if (cleanName.isEmpty() || cleanId.isEmpty()) return
        val updated = getProfiles().filterNot { it.name.equals(cleanName, ignoreCase = true) } +
            AppProfile(cleanName, cleanId)
        val arr = JSONArray()
        updated.forEach {
            arr.put(JSONObject().put("name", it.name).put("appId", it.appId))
        }
        prefs.edit().putString("app_profiles_json", arr.toString()).apply()
    }

    fun deleteProfile(name: String) {
        val updated = getProfiles().filterNot { it.name.equals(name, ignoreCase = true) }
        val arr = JSONArray()
        updated.forEach {
            arr.put(JSONObject().put("name", it.name).put("appId", it.appId))
        }
        prefs.edit().putString("app_profiles_json", arr.toString()).apply()
    }

    fun getHistory(): List<HistoryEntry> {
        val raw = prefs.getString("play_history_json", "[]").orEmpty()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryEntry(
                    title = o.optString("title"),
                    artist = o.optString("artist"),
                    album = o.optString("album"),
                    source = o.optString("source"),
                    playedAtMs = o.optLong("playedAtMs"),
                    durationSec = o.optInt("durationSec"),
                    hasSyncedLyrics = o.optBoolean("hasSyncedLyrics")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun recordHistory(entry: HistoryEntry) {
        val current = getHistory().toMutableList()
        current.add(0, entry)
        val arr = JSONArray()
        current.take(120).forEach {
            arr.put(JSONObject().apply {
                put("title", it.title)
                put("artist", it.artist)
                put("album", it.album)
                put("source", it.source)
                put("playedAtMs", it.playedAtMs)
                put("durationSec", it.durationSec)
                put("hasSyncedLyrics", it.hasSyncedLyrics)
            })
        }
        prefs.edit().putString("play_history_json", arr.toString()).apply()
    }

    fun deleteHistoryEntry(playedAtMs: Long) {
        val updated = getHistory().filterNot { it.playedAtMs == playedAtMs }
        val arr = JSONArray()
        updated.forEach {
            arr.put(JSONObject().apply {
                put("title", it.title)
                put("artist", it.artist)
                put("album", it.album)
                put("source", it.source)
                put("playedAtMs", it.playedAtMs)
                put("durationSec", it.durationSec)
                put("hasSyncedLyrics", it.hasSyncedLyrics)
            })
        }
        prefs.edit().putString("play_history_json", arr.toString()).apply()
    }

    fun clearHistory() {
        prefs.edit().putString("play_history_json", "[]").apply()
    }

    fun exportBackupJson(): String {
        val obj = JSONObject().apply {
            put("version", 1)
            put("exported_at", System.currentTimeMillis())
            put("application_id", applicationId)
            put("app_lang", language)
            put("enable_spotify", enableSpotify)
            put("enable_ytmusic", enableYoutubeMusic)
            put("enable_all_apps", enableAllApps)
            put("enable_album_art", enableAlbumArt)
            put("enable_listen_button", enableListenButton)
            put("enable_translation", enableTranslation)
            put("hide_ads", hideAds)
            put("hide_swear_words", hideSwearWords)
            put("show_paused", showPausedStatus)
            put("instrumental_text", instrumentalText)
            put("details_template", detailsTemplate)
            put("state_template", stateTemplate)
            put("offset_ms", offsetMs)
            put("presend_lead_ms", preSendLeadMs)
            put("blacklist_raw", blacklistRaw)
            put("song_offsets_json", prefs.getString("song_offsets_json", "{}"))
            put("app_profiles_json", prefs.getString("app_profiles_json", "[]"))
            put("play_history_json", prefs.getString("play_history_json", "[]"))
        }
        return obj.toString(2)
    }

    fun importBackupJson(raw: String): Boolean = runCatching {
        val obj = JSONObject(raw)
        val ed = prefs.edit()
        if (obj.has("application_id")) ed.putString("application_id", obj.optString("application_id", ""))
        if (obj.has("app_lang")) ed.putString("app_lang", obj.optString("app_lang", "en"))
        if (obj.has("enable_spotify")) ed.putBoolean("enable_spotify", obj.optBoolean("enable_spotify", true))
        if (obj.has("enable_ytmusic")) ed.putBoolean("enable_ytmusic", obj.optBoolean("enable_ytmusic", true))
        if (obj.has("enable_all_apps")) ed.putBoolean("enable_all_apps", obj.optBoolean("enable_all_apps", true))
        if (obj.has("enable_album_art")) ed.putBoolean("enable_album_art", obj.optBoolean("enable_album_art", true))
        if (obj.has("enable_listen_button")) ed.putBoolean("enable_listen_button", obj.optBoolean("enable_listen_button", true))
        if (obj.has("enable_translation")) ed.putBoolean("enable_translation", obj.optBoolean("enable_translation", false))
        if (obj.has("hide_ads")) ed.putBoolean("hide_ads", obj.optBoolean("hide_ads", true))
        if (obj.has("hide_swear_words")) ed.putBoolean("hide_swear_words", obj.optBoolean("hide_swear_words", false))
        if (obj.has("show_paused")) ed.putBoolean("show_paused", obj.optBoolean("show_paused", true))
        if (obj.has("instrumental_text")) ed.putString("instrumental_text", obj.optString("instrumental_text", "♪ Instrumental ♪"))
        if (obj.has("details_template")) ed.putString("details_template", obj.optString("details_template", "{lyric}"))
        if (obj.has("state_template")) ed.putString("state_template", obj.optString("state_template", "{artist}"))
        if (obj.has("offset_ms")) ed.putLong("offset_ms", obj.optLong("offset_ms", 0L).coerceIn(-5000L, 5000L))
        if (obj.has("presend_lead_ms")) ed.putLong("presend_lead_ms", obj.optLong("presend_lead_ms", 500L).coerceIn(0L, 2000L))
        if (obj.has("blacklist_raw")) ed.putString("blacklist_raw", obj.optString("blacklist_raw", ""))
        if (obj.has("song_offsets_json")) ed.putString("song_offsets_json", obj.optString("song_offsets_json", "{}"))
        if (obj.has("app_profiles_json")) ed.putString("app_profiles_json", obj.optString("app_profiles_json", "[]"))
        if (obj.has("play_history_json")) ed.putString("play_history_json", obj.optString("play_history_json", "[]"))
        ed.apply()
        true
    }.getOrDefault(false)
}
