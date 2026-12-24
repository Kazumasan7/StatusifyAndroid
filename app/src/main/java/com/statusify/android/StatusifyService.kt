package com.statusify.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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
    val discordState: String = "Stopped",
    val trackTitle: String = "",
    val trackArtist: String = "",
    val currentLyric: String = "",
    val sourceApp: String = ""
)

class StatusifyService : Service() {
    companion object {
        const val CHANNEL_ID = "statusify_rpc_channel"
        const val NOTIF_ID = 1001
        const val ACTION_STOP = "com.statusify.android.STOP"

        private val _status = MutableStateFlow(LiveStatus())
        val status: StateFlow<LiveStatus> = _status

        val SPOTIFY_PACKAGES = setOf("com.spotify.music", "com.spotify.lite")
        val YTMUSIC_PACKAGES = setOf("com.google.android.apps.youtube.music")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: SettingsStore
    private lateinit var lrclib: LrclibClient
    private var gateway: DiscordGatewayClient? = null
    private var loopJob: Job? = null

    private var currentTrackKey: String = ""
    private var currentLyrics: LyricsResult = LyricsResult(emptyList(), false)

    override fun onCreate() {
        super.onCreate()
        store = SettingsStore(this)
        lrclib = LrclibClient()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val token = store.discordToken
        if (token.isBlank()) {
            _status.value = LiveStatus(running = false, discordState = "Missing Discord token")
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIF_ID, buildNotification("Starting Discord lyrics sync..."))
        _status.value = _status.value.copy(running = true, discordState = "Connecting...")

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
            val controller = findActiveMusicController(msm)
            if (controller == null) {
                if (currentTrackKey.isNotEmpty()) {
                    currentTrackKey = ""
                    gateway?.clearPresence()
                }
                _status.value = _status.value.copy(
                    trackTitle = "",
                    trackArtist = "",
                    currentLyric = "Nothing playing",
                    sourceApp = ""
                )
                delay(1_000L)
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
                delay(1_000L)
                continue
            }

            val trackKey = "${controller.packageName}|$title|$artist"
            if (trackKey != currentTrackKey) {
                currentTrackKey = trackKey
                currentLyrics = LyricsResult(emptyList(), false)
                _status.value = _status.value.copy(
                    trackTitle = title,
                    trackArtist = artist,
                    currentLyric = "Fetching lyrics...",
                    sourceApp = if (controller.packageName in SPOTIFY_PACKAGES) "Spotify" else "YouTube Music"
                )
                currentLyrics = lrclib.fetchLyrics(
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = (durationMs / 1000L).toInt()
                )
            }

            if (!isPlaying) {
                if (!store.showPausedStatus) {
                    gateway?.clearPresence()
                } else {
                    gateway?.updatePresence(
                        PresencePayload(
                            title = maybeCensor(title),
                            artist = maybeCensor(artist),
                            lyricLine = "Paused",
                            album = maybeCensor(album),
                            startMs = null,
                            endMs = null
                        )
                    )
                }
                _status.value = _status.value.copy(currentLyric = "Paused")
                delay(1_000L)
                continue
            }

            val rawPosition = computePositionMs(pb)
            val positionMs = (rawPosition - store.offsetMs).coerceAtLeast(0L)
            val lyricLine = resolveLyricLine(currentLyrics, positionMs)
                .ifBlank { store.instrumentalText }

            val startWall = System.currentTimeMillis() - rawPosition
            val endWall = if (durationMs > 0L) startWall + durationMs else null

            val cleanTitle = maybeCensor(title)
            val cleanArtist = maybeCensor(artist)
            val cleanLyric = maybeCensor(lyricLine)
            val cleanAlbum = maybeCensor(album)

            gateway?.updatePresence(
                PresencePayload(
                    title = cleanTitle,
                    artist = cleanArtist,
                    lyricLine = cleanLyric,
                    album = cleanAlbum,
                    startMs = startWall,
                    endMs = endWall
                )
            )

            _status.value = _status.value.copy(
                trackTitle = title,
                trackArtist = artist,
                currentLyric = cleanLyric
            )
            updateNotification("$title — $cleanLyric")

            delay(500L)
        }
    }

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
            if (positionMs >= line.timeMs) {
                active = line.text
            } else {
                break
            }
        }
        return active
    }

    private fun maybeCensor(text: String): String {
        return if (store.hideSwearWords) ProfanityFilter.censor(text) else text
    }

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
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Statusify Android")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildNotification(text))
    }
}
