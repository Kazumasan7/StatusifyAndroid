package com.statusify.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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

data class LiveStatus(
    val running: Boolean = false,
    val syncPaused: Boolean = false,
    val discordState: String = "Stopped",
    val trackKey: String = "",
    val trackTitle: String = "",
    val trackArtist: String = "",
    val currentLyric: String = "",
    val sourceApp: String = "",
    val lyricsSource: String = "",
    val hasCoverArt: Boolean = false,
    val rateLimitedCount: Int = 0
)

class StatusifyService : Service() {
    companion object {
        const val CHANNEL_ID = "statusify_rpc_channel"
        const val NOTIF_ID = 1001
        const val ACTION_STOP = "com.statusify.android.STOP"
        const val ACTION_TOGGLE_PAUSE = "com.statusify.android.TOGGLE_PAUSE"
        const val ACTION_RELOAD_LYRICS = "com.statusify.android.RELOAD_LYRICS"

        private val _status = MutableStateFlow(LiveStatus())
        val status: StateFlow<LiveStatus> = _status

        val SPOTIFY_PACKAGES = setOf("com.spotify.music", "com.spotify.lite")
        val YTMUSIC_PACKAGES = setOf("com.google.android.apps.youtube.music")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: SettingsStore
    private lateinit var lrclib: LrclibClient
    private lateinit var artClient: AlbumArtClient
    private var gateway: DiscordGatewayClient? = null
    private var loopJob: Job? = null

    private var syncPaused: Boolean = false
    private var currentTrackKey: String = ""
    private var currentLyrics: LyricsResult = LyricsResult(emptyList(), false)
    private var currentCoverAsset: String? = null
    private var lastNotificationText: String = ""

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        lrclib = LrclibClient(applicationContext)
        artClient = AlbumArtClient()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                syncPaused = !syncPaused
                if (syncPaused) gateway?.clearPresence()
                _status.value = _status.value.copy(syncPaused = syncPaused)
                updateNotification(if (syncPaused) "Sync paused" else "Sync resumed")
                return START_STICKY
            }
            ACTION_RELOAD_LYRICS -> {
                currentTrackKey = ""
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
        startForeground(NOTIF_ID, buildNotification("Starting Discord lyrics sync..."))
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

    private suspend fun pollLoop() {
        val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

        while (scope.isActive) {
            if (syncPaused) {
                delay(500L)
                continue
            }

            val controller = findActiveMusicController(msm)
            if (controller == null) {
                if (currentTrackKey.isNotEmpty()) {
                    currentTrackKey = ""
                    currentCoverAsset = null
                    gateway?.clearPresence()
                }
                _status.value = _status.value.copy(
                    trackKey = "",
                    trackTitle = "",
                    trackArtist = "",
                    currentLyric = "Nothing playing",
                    sourceApp = "",
                    lyricsSource = "",
                    hasCoverArt = false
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

            if (title.isBlank()) {
                delay(600L)
                continue
            }

            if (isBlacklisted(title, artist)) {
                gateway?.clearPresence()
                _status.value = _status.value.copy(
                    trackTitle = title,
                    trackArtist = artist,
                    currentLyric = "Blocked by blacklist",
                    sourceApp = sourceLabel(controller.packageName)
                )
                delay(1_000L)
                continue
            }

            val trackKey = "${controller.packageName}|$title|$artist"
            if (trackKey != currentTrackKey) {
                currentTrackKey = trackKey
                currentLyrics = LyricsResult(emptyList(), false)
                currentCoverAsset = null
                val srcName = sourceLabel(controller.packageName)

                _status.value = _status.value.copy(
                    trackKey = trackKey,
                    trackTitle = title,
                    trackArtist = artist,
                    currentLyric = "Fetching lyrics...",
                    sourceApp = srcName,
                    lyricsSource = "",
                    hasCoverArt = false
                )

                currentLyrics = lrclib.fetchLyrics(
                    trackKey = trackKey,
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = (durationMs / 1000L).toInt()
                )

                if (store.enableAlbumArt && store.applicationId.isNotBlank()) {
                    val coverUrl = artClient.fetchCoverUrl(title, artist)
                    if (!coverUrl.isNullOrBlank()) {
                        currentCoverAsset = gateway?.resolveExternalAsset(coverUrl)
                    }
                }
            }

            if (!isPlaying) {
                if (!store.showPausedStatus) {
                    gateway?.clearPresence()
                } else {
                    gateway?.updatePresence(
                        PresencePayload(
                            title = maybeCensor(title),
                            details = maybeCensor(title),
                            state = "Paused — ${maybeCensor(artist)}",
                            album = maybeCensor(album),
                            coverExternalAsset = currentCoverAsset,
                            startMs = null,
                            endMs = null
                        )
                    )
                }
                _status.value = _status.value.copy(
                    currentLyric = "Paused",
                    lyricsSource = currentLyrics.sourceLabel,
                    hasCoverArt = !currentCoverAsset.isNullOrBlank()
                )
                delay(800L)
                continue
            }

            val rawPosition = computePositionMs(pb)
            val totalOffset = store.offsetMs + store.getSongOffset(trackKey)
            // Predictive pre-send lead compensates for network latency to Discord Gateway
            val effectivePositionMs = (rawPosition - totalOffset + store.preSendLeadMs).coerceAtLeast(0L)
            val lyricLine = resolveLyricLine(currentLyrics, effectivePositionMs)
                .ifBlank { store.instrumentalText }

            val startWall = System.currentTimeMillis() - rawPosition
            val endWall = if (durationMs > 0L) startWall + durationMs else null

            val cleanTitle = maybeCensor(title)
            val cleanArtist = maybeCensor(artist)
            val cleanAlbum = maybeCensor(album)
            val cleanLyric = maybeCensor(lyricLine)

            val detailsText = applyTemplate(store.detailsTemplate, cleanTitle, cleanArtist, cleanAlbum, cleanLyric)
            val stateText = applyTemplate(store.stateTemplate, cleanTitle, cleanArtist, cleanAlbum, cleanLyric)

            gateway?.updatePresence(
                PresencePayload(
                    title = cleanTitle,
                    details = detailsText,
                    state = stateText,
                    album = cleanAlbum,
                    coverExternalAsset = currentCoverAsset,
                    startMs = startWall,
                    endMs = endWall
                )
            )

            _status.value = _status.value.copy(
                trackKey = trackKey,
                trackTitle = title,
                trackArtist = artist,
                currentLyric = cleanLyric,
                lyricsSource = currentLyrics.sourceLabel,
                hasCoverArt = !currentCoverAsset.isNullOrBlank(),
                rateLimitedCount = gateway?.rateLimitedCount ?: 0
            )
            updateNotification("$title — $cleanLyric")

            delay(200L)
        }
    }

    private fun applyTemplate(
        template: String,
        title: String,
        artist: String,
        album: String,
        lyric: String
    ): String {
        return template
            .replace("{title}", title)
            .replace("{artist}", artist)
            .replace("{album}", album)
            .replace("{lyric}", lyric)
            .trim()
    }

    private fun isBlacklisted(title: String, artist: String): Boolean {
        val terms = store.getBlacklistTerms()
        if (terms.isEmpty()) return false
        val hay = "${title.lowercase()} ${artist.lowercase()}"
        return terms.any { hay.contains(it) }
    }

    private fun sourceLabel(pkg: String): String =
        if (pkg in SPOTIFY_PACKAGES) "Spotify" else "YouTube Music"

    private fun findActiveMusicController(msm: MediaSessionManager): MediaController? {
        if (!MediaListenerService.isEnabled(this)) return null
        val allowed = buildSet {
            if (store.enableSpotify) addAll(SPOTIFY_PACKAGES)
            if (store.enableYoutubeMusic) addAll(YTMUSIC_PACKAGES)
        }
        val controllers = runCatching {
            msm.getActiveSessions(MediaListenerService.componentName(this))
        }.getOrDefault(emptyList())

        val matching = controllers.filter { it.packageName in allowed }
        return matching.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: matching.firstOrNull()
    }

    private fun computePositionMs(pb: PlaybackState?): Long {
        if (pb == null) return 0L
        if (pb.state == PlaybackState.STATE_PLAYING) {
            val delta = SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime
            return pb.position + (delta * pb.playbackSpeed).toLong()
        }
        return pb.position
    }

    private fun resolveLyricLine(lyrics: LyricsResult, positionMs: Long): String {
        if (lyrics.instrumental) return store.instrumentalText
        val lines = lyrics.synced
        if (lines.isEmpty()) return ""
        var active = ""
        for (line in lines) {
            if (positionMs >= line.timeMs) active = line.text else break
        }
        return active
    }

    private fun maybeCensor(text: String): String =
        if (store.hideSwearWords) ProfanityFilter.censor(text) else text

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Statusify Sync",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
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
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }
}
