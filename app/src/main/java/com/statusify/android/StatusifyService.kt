package com.statusify.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import android.widget.Toast
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.URLEncoder

data class LiveStatus(
    val running: Boolean = false,
    val syncPaused: Boolean = false,
    val discordState: String = "Stopped",
    val isPlaying: Boolean = false,
    val isAd: Boolean = false,
    val trackKey: String = "",
    val trackTitle: String = "",
    val trackArtist: String = "",
    val trackAlbum: String = "",
    val currentLyric: String = "",
    val translatedLyric: String = "",
    val lyricLines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val activeLyricIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val sourceApp: String = "",
    val lyricsSource: String = "",
    val rawLrc: String = "",
    val coverBitmap: Bitmap? = null,
    val accentColorInt: Int = Color.rgb(214, 28, 42),
    val hasCoverArt: Boolean = false,
    val rateLimitedCount: Int = 0,
    val sleepEndMs: Long = 0L,
    val hasListenButton: Boolean = true
)

class StatusifyService : Service() {
    companion object {
        const val CHANNEL_ID = "statusify_rpc_channel"
        const val NOTIF_ID = 1001
        const val ACTION_STOP = "com.statusify.android.STOP"
        const val ACTION_TOGGLE_PAUSE = "com.statusify.android.TOGGLE_PAUSE"
        const val ACTION_RELOAD_LYRICS = "com.statusify.android.RELOAD_LYRICS"
        const val ACTION_MEDIA_PREV = "com.statusify.android.MEDIA_PREV"
        const val ACTION_MEDIA_PLAY_PAUSE = "com.statusify.android.MEDIA_PLAY_PAUSE"
        const val ACTION_MEDIA_NEXT = "com.statusify.android.MEDIA_NEXT"
        const val ACTION_RECONNECT_DISCORD = "com.statusify.android.RECONNECT"
        const val ACTION_SET_SLEEP_TIMER = "com.statusify.android.SLEEP_TIMER"
        const val EXTRA_SLEEP_MINUTES = "sleep_minutes"

        private val _status = MutableStateFlow(LiveStatus())
        val status: StateFlow<LiveStatus> = _status

        val SPOTIFY_KEYWORDS = listOf("spotify")
        val YTMUSIC_KEYWORDS = listOf("youtube.music", "ytmusic", "morphe", "rvx.android.apps.youtube.music", "revanced.android.apps.youtube.music")
        val KNOWN_MUSIC_KEYWORDS = listOf(
            "soundcloud", "apple.android.music", "anghami", "deezer",
            "tidal", "sec.android.app.music", "poweramp", "vlc", "aimp", "musicolet", "larkplayer"
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: SettingsStore
    private lateinit var lrclib: LrclibClient
    private lateinit var artClient: AlbumArtClient
    private lateinit var translator: TranslationClient
    private var gateway: DiscordGatewayClient? = null
    private var loopJob: Job? = null

    private var syncPaused = false
    private var currentTrackKey = ""
    private var currentTrackStartedAtMs = 0L
    private var recordedHistoryForTrack = false
    private var currentLyrics = LyricsResult(emptyList())
    private var currentCoverInfo = CoverInfo(null, null, Color.rgb(168, 28, 48))
    private var currentCoverAsset: String? = null
    private var lastNotificationText = ""
    private var lastTranslatedSrc = ""
    private var lastTranslatedOut = ""
    private var lastGoodTrackKey = ""
    private var lastGoodPositionMs = 0L
    private var lastGoodPositionElapsedMs = 0L
    private var lastSkipAttemptElapsedMs = 0L
    private var sleepEndMs = 0L
    private var lastWidgetText = ""

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        lrclib = LrclibClient(applicationContext)
        artClient = AlbumArtClient()
        translator = TranslationClient()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_TOGGLE_PAUSE -> {
                syncPaused = !syncPaused
                if (syncPaused) gateway?.clearPresence()
                _status.value = _status.value.copy(syncPaused = syncPaused)
                updateNotification(if (syncPaused) "Sync paused" else "Sync resumed")
                return START_STICKY
            }
            ACTION_RECONNECT_DISCORD -> {
                val tok = store.discordToken
                if (tok.isNotBlank()) {
                    gateway?.disconnect()
                    gateway = DiscordGatewayClient(tok, store.applicationId) { stateMsg ->
                        _status.value = _status.value.copy(discordState = stateMsg)
                        updateNotification(stateMsg)
                    }.also { it.connect() }
                    Toast.makeText(this, if (store.language == "ar") "جاري إعادة الاتصال بديسكورد..." else "Reconnecting to Discord...", Toast.LENGTH_SHORT).show()
                }
                return START_STICKY
            }
            ACTION_SET_SLEEP_TIMER -> {
                val mins = intent.getIntExtra(EXTRA_SLEEP_MINUTES, 0)
                sleepEndMs = if (mins > 0) System.currentTimeMillis() + mins * 60_000L else 0L
                _status.value = _status.value.copy(sleepEndMs = sleepEndMs)
                val msg = if (mins > 0) {
                    if (store.language == "ar") "تم ضبط مؤقت النوم: $mins دقيقة" else "Sleep timer set: $mins min"
                } else {
                    if (store.language == "ar") "تم إلغاء مؤقت النوم" else "Sleep timer cancelled"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                return START_STICKY
            }
            ACTION_RELOAD_LYRICS -> { currentTrackKey = ""; return START_STICKY }
            ACTION_MEDIA_PREV -> {
                lastSkipAttemptElapsedMs = SystemClock.elapsedRealtime()
                findActiveMusicController(msm)?.transportControls?.skipToPrevious()
                return START_STICKY
            }
            ACTION_MEDIA_NEXT -> {
                val ctrl = findActiveMusicController(msm)
                val actions = ctrl?.playbackState?.actions ?: 0L
                val canSkip = actions == 0L || (actions and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L
                if (!canSkip) {
                    val msg = if (store.language == "ar") "انتهى حد التخطي في سبوتيفاي المجاني" else "Spotify skip limit reached"
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                } else {
                    lastSkipAttemptElapsedMs = SystemClock.elapsedRealtime()
                    ctrl?.transportControls?.skipToNext()
                }
                return START_STICKY
            }
            ACTION_MEDIA_PLAY_PAUSE -> {
                val ctrl = findActiveMusicController(msm)
                if (ctrl?.playbackState?.state == PlaybackState.STATE_PLAYING) ctrl.transportControls.pause()
                else ctrl?.transportControls?.play()
                return START_STICKY
            }
        }

        val token = store.discordToken
        if (token.isBlank()) {
            _status.value = LiveStatus(running = false, discordState = "Missing Discord token")
            stopSelf()
            return START_NOT_STICKY
        }

        syncPaused = false
        startForeground(NOTIF_ID, buildNotification("Starting Statusify Android..."))
        _status.value = _status.value.copy(running = true, syncPaused = false, discordState = "Connecting...")

        gateway?.disconnect()
        gateway = DiscordGatewayClient(token, store.applicationId) { stateMsg ->
            _status.value = _status.value.copy(discordState = stateMsg)
            updateNotification(stateMsg)
        }.also { it.connect() }

        loopJob?.cancel()
        loopJob = scope.launch { pollLoop() }
        return START_STICKY
    }

    override fun onDestroy() {
        loopJob?.cancel()
        gateway?.disconnect()
        scope.cancel()
        _status.value = LiveStatus(running = false, discordState = "Stopped")
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun isAdTrack(title: String, artist: String): Boolean {
        val t = title.trim().lowercase()
        val a = artist.trim().lowercase()
        val adKeywords = listOf("advertisement", "إعلان", "اعلان", "sponsored", "spotify free")
        if (adKeywords.any { t.contains(it) || a.contains(it) }) return true
        if (t == "spotify" && (a.isEmpty() || a == "spotify" || a.contains("إعلان"))) return true
        return false
    }

    private suspend fun pollLoop() {
        val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

        while (scope.isActive) {
            if (sleepEndMs > 0L && System.currentTimeMillis() >= sleepEndMs) {
                sleepEndMs = 0L
                syncPaused = true
                gateway?.clearPresence()
                _status.value = _status.value.copy(syncPaused = true, sleepEndMs = 0L)
                updateNotification("Sleep timer ended — sync paused")
                StatusifyWidgetProvider.updateAll(this, _status.value)
            }
            if (syncPaused) { delay(500L); continue }

            val controller = findActiveMusicController(msm)
            if (controller == null) {
                if (currentTrackKey.isNotEmpty()) {
                    currentTrackKey = ""
                    currentCoverAsset = null
                    gateway?.clearPresence()
                }
                _status.value = _status.value.copy(
                    isPlaying = false, isAd = false, trackKey = "", trackTitle = "",
                    trackArtist = "", trackAlbum = "", currentLyric = "", translatedLyric = "",
                    lyricLines = emptyList(), plainLines = emptyList(), activeLyricIndex = -1,
                    positionMs = 0L, durationMs = 0L, sourceApp = "", lyricsSource = "",
                    rawLrc = "", hasCoverArt = false, rateLimitedCount = 0
                )
                delay(800L)
                continue
            }

            val meta = controller.metadata
            val pb = controller.playbackState
            val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty()
            val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            val isPlaying = pb?.state == PlaybackState.STATE_PLAYING

            if (title.isBlank()) { delay(500L); continue }

            if (store.hideAds && isAdTrack(title, artist)) {
                if (currentTrackKey != "__AD__") {
                    currentTrackKey = "__AD__"
                    gateway?.clearPresence()
                    gateway?.resetRateLimitCounter()
                }
                _status.value = _status.value.copy(
                    isPlaying = isPlaying, isAd = true, trackTitle = "Ad playing (hidden)",
                    trackArtist = sourceLabel(controller.packageName),
                    currentLyric = "Hidden on Discord", translatedLyric = "",
                    lyricLines = emptyList(), plainLines = emptyList(), activeLyricIndex = -1,
                    rateLimitedCount = 0
                )
                delay(800L)
                continue
            }

            if (isBlacklisted(title, artist)) {
                gateway?.clearPresence()
                _status.value = _status.value.copy(
                    isPlaying = isPlaying, isAd = false, trackTitle = title, trackArtist = artist,
                    currentLyric = "Blocked by blacklist", sourceApp = sourceLabel(controller.packageName)
                )
                delay(1_000L)
                continue
            }

            val trackKey = "${controller.packageName}|$title|$artist"
            if (trackKey != currentTrackKey) {
                currentTrackKey = trackKey
                currentTrackStartedAtMs = SystemClock.elapsedRealtime()
                recordedHistoryForTrack = false
                currentLyrics = LyricsResult(emptyList())
                currentCoverAsset = null
                lastTranslatedSrc = ""
                lastTranslatedOut = ""
                gateway?.resetRateLimitCounter()

                _status.value = _status.value.copy(
                    isPlaying = isPlaying, isAd = false, trackKey = trackKey, trackTitle = title,
                    trackArtist = artist, trackAlbum = album, currentLyric = "Fetching lyrics...",
                    translatedLyric = "", lyricLines = emptyList(), plainLines = emptyList(),
                    activeLyricIndex = -1, sourceApp = sourceLabel(controller.packageName),
                    lyricsSource = "", rawLrc = "", hasCoverArt = false, rateLimitedCount = 0
                )

                val searchTitle = TitleCleaner.cleanTitle(title)
                val searchArtist = TitleCleaner.cleanArtist(artist)
                val fetchedCover = artClient.fetchCover(searchTitle, searchArtist)
                val embeddedBmp = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                currentCoverInfo = if (fetchedCover.bitmap != null) {
                    fetchedCover
                } else if (embeddedBmp != null) {
                    CoverInfo(
                        url = fetchedCover.url,
                        bitmap = embeddedBmp,
                        accentColorInt = artClient.extractDominantColor(embeddedBmp)
                    )
                } else {
                    fetchedCover
                }
                _status.value = _status.value.copy(
                    coverBitmap = currentCoverInfo.bitmap,
                    accentColorInt = currentCoverInfo.accentColorInt
                )

                if (store.enableAlbumArt && store.applicationId.isNotBlank()) {
                    var artUrl = currentCoverInfo.url
                    if (artUrl.isNullOrBlank() && embeddedBmp != null) {
                        artUrl = artClient.uploadEmbeddedCover(trackKey, embeddedBmp)
                        if (!artUrl.isNullOrBlank()) {
                            currentCoverInfo = currentCoverInfo.copy(url = artUrl)
                        }
                    }
                    if (!artUrl.isNullOrBlank()) {
                        currentCoverAsset = gateway?.resolveExternalAsset(artUrl)
                    }
                }

                currentLyrics = lrclib.fetchLyrics(
                    trackKey = trackKey, title = searchTitle, artist = searchArtist,
                    album = album, durationSec = (durationMs / 1000L).toInt()
                )
            }

            if (isPlaying && !recordedHistoryForTrack && SystemClock.elapsedRealtime() - currentTrackStartedAtMs >= 15_000L) {
                recordedHistoryForTrack = true
                store.recordHistory(
                    HistoryEntry(
                        title = title, artist = artist, album = album,
                        source = sourceLabel(controller.packageName),
                        playedAtMs = System.currentTimeMillis(),
                        durationSec = (durationMs / 1000L).toInt(),
                        hasSyncedLyrics = currentLyrics.synced.isNotEmpty()
                    )
                )
            }

            val isSpotify = SPOTIFY_KEYWORDS.any { controller.packageName.lowercase().contains(it) }
            val encodedQuery = URLEncoder.encode("$artist $title", "UTF-8")
            val btnLabel = if (store.enableListenButton) {
                if (isSpotify) "Listen on Spotify" else "Listen on YT Music"
            } else null
            val btnUrl = if (store.enableListenButton) {
                if (isSpotify) "https://open.spotify.com/search/$encodedQuery"
                else "https://music.youtube.com/search?q=$encodedQuery"
            } else null

            val nowElapsed = SystemClock.elapsedRealtime()
            val reportedPosition = computePositionMs(pb)
            val recentSkip = (nowElapsed - lastSkipAttemptElapsedMs) < 5_000L
            val bogusPauseAfterSkip = !isPlaying &&
                trackKey == lastGoodTrackKey &&
                (getSystemService(Context.AUDIO_SERVICE) as AudioManager).isMusicActive &&
                (reportedPosition == 0L || recentSkip)

            val effectivePlaying = isPlaying || bogusPauseAfterSkip
            val unclampedPosition = if (bogusPauseAfterSkip) {
                (lastGoodPositionMs + (nowElapsed - lastGoodPositionElapsedMs)).coerceAtLeast(0L)
            } else {
                reportedPosition
            }
            val rawPosition = if (durationMs > 0L) unclampedPosition.coerceIn(0L, durationMs) else unclampedPosition.coerceAtLeast(0L)
            if (effectivePlaying) {
                lastGoodTrackKey = trackKey
                lastGoodPositionMs = rawPosition
                lastGoodPositionElapsedMs = nowElapsed
            }

            if (!effectivePlaying) {
                if (!store.showPausedStatus) {
                    gateway?.clearPresence()
                } else {
                    gateway?.updatePresence(
                        PresencePayload(
                            title = maybeCensor(title), details = maybeCensor(title),
                            state = "Paused — ${maybeCensor(artist)}", album = maybeCensor(album),
                            coverExternalAsset = currentCoverAsset, buttonLabel = btnLabel, buttonUrl = btnUrl,
                            startMs = null, endMs = null
                        )
                    )
                }
                _status.value = _status.value.copy(
                    isPlaying = false, positionMs = rawPosition, durationMs = durationMs,
                    currentLyric = "Paused", lyricLines = currentLyrics.synced,
                    plainLines = currentLyrics.plainLines, lyricsSource = currentLyrics.sourceLabel,
                    rawLrc = currentLyrics.rawLrc, hasCoverArt = !currentCoverAsset.isNullOrBlank(),
                    rateLimitedCount = gateway?.rateLimitedCount ?: 0
                )
                delay(600L)
                continue
            }

            val totalOffset = store.offsetMs + store.getSongOffset(trackKey)
            val effectivePositionMs = (rawPosition - totalOffset + store.preSendLeadMs).coerceAtLeast(0L)
            val activeIdx = resolveLyricIndex(currentLyrics, effectivePositionMs)
            val estimatedPlainIdx = if (
                activeIdx < 0 &&
                !currentLyrics.instrumental &&
                currentLyrics.synced.isEmpty() &&
                currentLyrics.plainLines.isNotEmpty() &&
                durationMs > 0L &&
                store.autoEstimatePlainLyrics
            ) {
                val introMs = 4_000L.coerceAtMost(durationMs / 10L)
                val usableMs = (durationMs - introMs * 2L).coerceAtLeast(1_000L)
                val ratio = ((effectivePositionMs - introMs).toFloat() / usableMs.toFloat()).coerceIn(0f, 0.999f)
                (ratio * currentLyrics.plainLines.size).toInt().coerceIn(0, currentLyrics.plainLines.size - 1)
            } else {
                -1
            }
            val resolvedText = when {
                currentLyrics.instrumental -> store.instrumentalText
                activeIdx >= 0 -> currentLyrics.synced[activeIdx].text.ifBlank { store.instrumentalText }
                estimatedPlainIdx >= 0 -> currentLyrics.plainLines[estimatedPlainIdx].ifBlank { store.instrumentalText }
                else -> store.instrumentalText
            }

            if (store.enableTranslation && resolvedText != lastTranslatedSrc && resolvedText != store.instrumentalText) {
                lastTranslatedSrc = resolvedText
                val targetLang = if (store.language == "ar") "ar" else "en"
                lastTranslatedOut = translator.translateOrRomanize(resolvedText, targetLang)
            } else if (!store.enableTranslation) {
                lastTranslatedOut = ""
            }

            val startWall = System.currentTimeMillis() - rawPosition
            val endWall = if (durationMs > 0L) startWall + durationMs else null

            val cleanTitle = maybeCensor(title)
            val cleanArtist = maybeCensor(artist)
            val cleanAlbum = maybeCensor(album)
            val cleanLyric = maybeCensor(resolvedText)

            when (store.displayMode) {
                "hidden" -> gateway?.clearPresence()
                "title_only" -> gateway?.updatePresence(
                    PresencePayload(
                        title = cleanTitle,
                        details = cleanTitle,
                        state = cleanArtist.ifBlank { "Listening" },
                        album = cleanAlbum, coverExternalAsset = currentCoverAsset,
                        buttonLabel = btnLabel, buttonUrl = btnUrl,
                        startMs = startWall, endMs = endWall
                    )
                )
                else -> gateway?.updatePresence(
                    PresencePayload(
                        title = cleanTitle,
                        details = applyTemplate(store.detailsTemplate, cleanTitle, cleanArtist, cleanAlbum, cleanLyric),
                        state = applyTemplate(store.stateTemplate, cleanTitle, cleanArtist, cleanAlbum, cleanLyric),
                        album = cleanAlbum, coverExternalAsset = currentCoverAsset,
                        buttonLabel = btnLabel, buttonUrl = btnUrl,
                        startMs = startWall, endMs = endWall
                    )
                )
            }

            _status.value = _status.value.copy(
                isPlaying = true, isAd = false, trackKey = trackKey, trackTitle = title,
                trackArtist = artist, trackAlbum = album, positionMs = rawPosition,
                durationMs = durationMs, currentLyric = cleanLyric,
                translatedLyric = lastTranslatedOut,
                lyricLines = currentLyrics.synced, plainLines = currentLyrics.plainLines,
                activeLyricIndex = activeIdx, lyricsSource = currentLyrics.sourceLabel,
                rawLrc = currentLyrics.rawLrc, hasCoverArt = !currentCoverAsset.isNullOrBlank(),
                rateLimitedCount = gateway?.rateLimitedCount ?: 0,
                sleepEndMs = sleepEndMs, hasListenButton = store.enableListenButton
            )
            updateNotification("$title — $cleanLyric")
            val wKey = "$title|$cleanLyric|$syncPaused|${store.displayMode}"
            if (wKey != lastWidgetText) {
                lastWidgetText = wKey
                StatusifyWidgetProvider.updateAll(this, _status.value)
            }

            delay(200L)
        }
    }

    private fun applyTemplate(t: String, title: String, artist: String, album: String, lyric: String): String =
        t.replace("{title}", title).replace("{artist}", artist).replace("{album}", album).replace("{lyric}", lyric).trim()

    private fun isBlacklisted(title: String, artist: String): Boolean {
        val terms = store.getBlacklistTerms()
        if (terms.isEmpty()) return false
        val hay = "${title.lowercase()} ${artist.lowercase()}"
        return terms.any { hay.contains(it) }
    }

    private fun sourceLabel(pkg: String): String {
        val p = pkg.lowercase()
        return when {
            SPOTIFY_KEYWORDS.any { p.contains(it) } -> "Spotify"
            YTMUSIC_KEYWORDS.any { p.contains(it) } -> "YouTube Music"
            p.contains("soundcloud") -> "SoundCloud"
            p.contains("apple.android.music") -> "Apple Music"
            p.contains("anghami") -> "Anghami"
            p.contains("deezer") -> "Deezer"
            p.contains("tidal") -> "Tidal"
            p.contains("sec.android.app.music") -> "Samsung Music"
            p.contains("poweramp") -> "Poweramp"
            p.contains("vlc") -> "VLC"
            else -> runCatching {
                val ai = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault("Music")
        }
    }

    private fun findActiveMusicController(msm: MediaSessionManager): MediaController? {
        if (!MediaListenerService.isEnabled(this)) return null
        val controllers = runCatching {
            msm.getActiveSessions(MediaListenerService.componentName(this))
        }.getOrDefault(emptyList())
        val matching = controllers.filter { ctrl ->
            val p = ctrl.packageName.lowercase()
            val isSpotify = SPOTIFY_KEYWORDS.any { p.contains(it) }
            val isYtMusic = YTMUSIC_KEYWORDS.any { p.contains(it) }
            val isOtherMusic = KNOWN_MUSIC_KEYWORDS.any { p.contains(it) }
            val hasTitle = !ctrl.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).isNullOrBlank()
            when {
                isSpotify -> store.enableSpotify
                isYtMusic -> store.enableYoutubeMusic
                isOtherMusic -> store.enableAllApps
                store.enableAllApps -> hasTitle
                else -> false
            }
        }
        return matching.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: matching.firstOrNull()
    }

    private fun computePositionMs(pb: PlaybackState?): Long {
        if (pb == null) return 0L
        return if (pb.state == PlaybackState.STATE_PLAYING) {
            pb.position + ((SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime) * pb.playbackSpeed).toLong()
        } else pb.position
    }

    private fun resolveLyricIndex(lyrics: LyricsResult, positionMs: Long): Int {
        if (lyrics.instrumental || lyrics.synced.isEmpty()) return -1
        var active = -1
        for (i in lyrics.synced.indices) {
            if (positionMs >= lyrics.synced[i].timeMs) active = i else break
        }
        return active
    }

    private fun maybeCensor(text: String): String =
        if (store.hideSwearWords) ProfanityFilter.censor(text) else text

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Statusify Sync", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val pauseIntent = PendingIntent.getService(
            this, 1, Intent(this, StatusifyService::class.java).setAction(ACTION_TOGGLE_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 2, Intent(this, StatusifyService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Statusify Android")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openIntent)
            .addAction(0, if (syncPaused) "Resume" else "Pause Sync", pauseIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        if (text == lastNotificationText) return
        lastNotificationText = text
        getSystemService(NotificationManager::class.java).notify(NOTIF_ID, buildNotification(text))
    }
}
