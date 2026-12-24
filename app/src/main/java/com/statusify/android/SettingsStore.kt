package com.statusify.android

import android.content.Context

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

    var instrumentalText: String
        get() = prefs.getString("instrumental_text", "♪ Instrumental ♪").orEmpty()
        set(value) = prefs.edit().putString("instrumental_text", value).apply()

    var offsetMs: Long
        get() = prefs.getLong("offset_ms", 0L)
        set(value) = prefs.edit().putLong("offset_ms", value.coerceIn(-5000L, 5000L)).apply()
}
