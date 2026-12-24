package com.statusify.android

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class AppProfile(val name: String, val appId: String)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("statusify_prefs", Context.MODE_PRIVATE)

    var discordToken: String
        get() = prefs.getString("discord_token", "").orEmpty()
        set(value) = prefs.edit().putString("discord_token", value.trim()).apply()

    var applicationId: String
        get() = prefs.getString("application_id", "").orEmpty()
        set(value) = prefs.edit().putString("application_id", value.trim()).apply()

    var enableSpotify: Boolean
        get() = prefs.getBoolean("enable_spotify", true)
        set(value) = prefs.edit().putBoolean("enable_spotify", value).apply()

    var enableYoutubeMusic: Boolean
        get() = prefs.getBoolean("enable_ytmusic", true)
        set(value) = prefs.edit().putBoolean("enable_ytmusic", value).apply()

    var hideSwearWords: Boolean
        get() = prefs.getBoolean("hide_swear_words", false)
        set(value) = prefs.edit().putBoolean("hide_swear_words", value).apply()

    var showPausedStatus: Boolean
        get() = prefs.getBoolean("show_paused", true)
        set(value) = prefs.edit().putBoolean("show_paused", value).apply()

    var enableAlbumArt: Boolean
        get() = prefs.getBoolean("enable_album_art", true)
        set(value) = prefs.edit().putBoolean("enable_album_art", value).apply()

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
        get() = prefs.getLong("presend_lead_ms", 350L)
        set(value) = prefs.edit().putLong("presend_lead_ms", value.coerceIn(0L, 1500L)).apply()

    var blacklistRaw: String
        get() = prefs.getString("blacklist_raw", "").orEmpty()
        set(value) = prefs.edit().putString("blacklist_raw", value).apply()

    fun getBlacklistTerms(): List<String> =
        blacklistRaw.split(",", "\n")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }

    fun getSongOffset(trackKey: String): Long {
        val raw = prefs.getString("song_offsets_json", "{}").orEmpty()
        return runCatching {
            val obj = JSONObject(raw)
            obj.optLong(trackKey, 0L)
        }.getOrDefault(0L)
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
        val current = getProfiles().filterNot { it.name.equals(cleanName, ignoreCase = true) }
        val updated = current + AppProfile(cleanName, cleanId)
        writeProfiles(updated)
    }

    fun deleteProfile(name: String) {
        writeProfiles(getProfiles().filterNot { it.name == name })
    }

    private fun writeProfiles(list: List<AppProfile>) {
        val arr = JSONArray()
        for (p in list) {
            arr.put(JSONObject().apply {
                put("name", p.name)
                put("appId", p.appId)
            })
        }
        prefs.edit().putString("app_profiles_json", arr.toString()).apply()
    }
}
