package com.statusify.android

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val store = SettingsStore(this)

        setContent {
            val live by StatusifyService.status.collectAsState()
            val targetAccent = Color(live.accentColorInt)
            val accent by animateColorAsState(targetAccent, tween(650), label = "accent")

            val readableAccent = Color(
                red = (accent.red * 0.72f + 0.28f).coerceIn(0f, 1f),
                green = (accent.green * 0.72f + 0.28f).coerceIn(0f, 1f),
                blue = (accent.blue * 0.72f + 0.28f).coerceIn(0f, 1f),
                alpha = 1f
            )
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = readableAccent,
                    secondary = accent,
                    background = Color(0xFF0A0A0D),
                    surface = Color(0xFF141419),
                    surfaceVariant = Color(0xFF1E1E26),
                    onPrimary = Color.White,
                    onBackground = Color.White,
                    onSurface = Color.White,
                    onSurfaceVariant = Color(0xFFB4B4C2)
                )
            ) {
                StatusifyApp(
                    store = store,
                    live = live,
                    accent = accent,
                    openNotificationAccess = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    startService = {
                        ContextCompat.startForegroundService(
                            this,
                            Intent(this, StatusifyService::class.java)
                        )
                    },
                    sendAction = { action ->
                        if (action == StatusifyService.ACTION_STOP) {
                            stopService(Intent(this, StatusifyService::class.java))
                        } else {
                            startService(Intent(this, StatusifyService::class.java).setAction(action))
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusifyApp(
    store: SettingsStore,
    live: LiveStatus,
    accent: Color,
    openNotificationAccess: () -> Unit,
    startService: () -> Unit,
    sendAction: (String) -> Unit
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lrclib = remember { LrclibClient(ctx.applicationContext) }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showSearchDialog by remember { mutableStateOf(false) }

    var hasAccess by remember { mutableStateOf(MediaListenerService.isEnabled(ctx)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccess = MediaListenerService.isEnabled(ctx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showSearchDialog) {
        LyricsSearchDialog(
            initialQuery = "${live.trackArtist} ${live.trackTitle}".trim(),
            lrclib = lrclib,
            onDismiss = { showSearchDialog = false },
            onSelect = { candidate ->
                if (live.trackKey.isNotBlank()) {
                    lrclib.pinLyrics(live.trackKey, candidate)
                    sendAction(StatusifyService.ACTION_RELOAD_LYRICS)
                }
                showSearchDialog = false
            },
            onClearPin = {
                if (live.trackKey.isNotBlank()) {
                    lrclib.clearPin(live.trackKey)
                    sendAction(StatusifyService.ACTION_RELOAD_LYRICS)
                }
                showSearchDialog = false
            }
        )
    }

    val bgBrush = if (selectedTab == 0) {
        Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = 0.30f),
                Color(0xFF121218),
                Color(0xFF09090C)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF101015),
                Color(0xFF09090C)
            )
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Color.White,
        bottomBar = {
            Column(modifier = Modifier.background(Color(0xFF0D0D11))) {
                if (selectedTab >= 2 && live.trackTitle.isNotBlank()) {
                    MiniPlayerBar(
                        live = live,
                        accent = accent,
                        onOpen = { selectedTab = 0 },
                        onPlayPause = { sendAction(StatusifyService.ACTION_MEDIA_PLAY_PAUSE) },
                        onNext = { sendAction(StatusifyService.ACTION_MEDIA_NEXT) }
                    )
                }
                NavigationBar(containerColor = Color(0xFF0D0D11)) {
                    val items = listOf(
                        Triple(0, "Playing", Icons.Rounded.GraphicEq),
                        Triple(1, "Lyrics", Icons.Rounded.Lyrics),
                        Triple(2, "History", Icons.Rounded.History),
                        Triple(3, "Settings", Icons.Rounded.Settings)
                    )
                    items.forEach { (idx, label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = accent.copy(alpha = 0.5f),
                                unselectedIconColor = Color(0xFF8C8C9A),
                                unselectedTextColor = Color(0xFF8C8C9A)
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush)
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> NowPlayingTab(
                    live = live,
                    accent = accent,
                    hasAccess = hasAccess,
                    hasToken = store.discordToken.isNotBlank(),
                    onStart = startService,
                    onTogglePause = { sendAction(StatusifyService.ACTION_TOGGLE_PAUSE) },
                    onStop = { sendAction(StatusifyService.ACTION_STOP) },
                    onPrev = { sendAction(StatusifyService.ACTION_MEDIA_PREV) },
                    onPlayPause = { sendAction(StatusifyService.ACTION_MEDIA_PLAY_PAUSE) },
                    onNext = { sendAction(StatusifyService.ACTION_MEDIA_NEXT) },
                    onSearchLyrics = { showSearchDialog = true },
                    onOpenSettings = { selectedTab = 3 }
                )
                1 -> LyricsTab(
                    live = live,
                    accent = accent,
                    onSearchLyrics = { showSearchDialog = true }
                )
                2 -> HistoryTab(store = store, accent = accent)
                3 -> SettingsTab(
                    store = store,
                    live = live,
                    hasAccess = hasAccess,
                    openNotificationAccess = openNotificationAccess
                )
            }
        }
    }
}

@Composable
private fun NowPlayingTab(
    live: LiveStatus,
    accent: Color,
    hasAccess: Boolean,
    hasToken: Boolean,
    onStart: () -> Unit,
    onTogglePause: () -> Unit,
    onStop: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSearchLyrics: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Top status pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Statusify Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Surface(
                shape = RoundedCornerShape(50),
                color = if (live.discordState.startsWith("Connected")) accent.copy(alpha = 0.85f) else Color(0xFF282834)
            ) {
                Text(
                    text = if (live.running) live.discordState else "Offline",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    maxLines = 1
                )
            }
        }

        // Large Album Art
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .aspectRatio(1f),
            shape = RoundedCornerShape(22.dp),
            color = Color(0xFF1D1D25),
            shadowElevation = 14.dp
        ) {
            val bmp = live.coverBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Album Cover",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(84.dp)
                    )
                }
            }
        }

        // Title + Artist
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = live.trackTitle.ifBlank { "Nothing Playing" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (live.trackArtist.isNotBlank()) "${live.trackArtist} • ${live.sourceApp}"
                else "Play Spotify or YouTube Music",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFFC2C2D0),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Progress Bar
        val progress = if (live.durationMs > 0L) (live.positionMs.toFloat() / live.durationMs).coerceIn(0f, 1f) else 0f
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.2f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMs(live.positionMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB4B4C2))
                Text(formatMs(live.durationMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB4B4C2))
            }
        }

        // Playback Transport Controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(34.dp))
            }
            Surface(
                shape = CircleShape,
                color = Color.White,
                modifier = Modifier.size(64.dp)
            ) {
                IconButton(onClick = onPlayPause) {
                    Icon(
                        if (live.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.Black,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(34.dp))
            }
        }

        // Live Discord Card Preview
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF18191E)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("LIVE ON DISCORD", style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA2B0))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF282A33), modifier = Modifier.size(52.dp)) {
                        val bmp = live.coverBitmap
                        if (bmp != null) {
                            Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop)
                        } else {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.MusicNote, null, tint = accent)
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = live.trackTitle.ifBlank { "Idle" },
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = live.currentLyric.ifBlank { "Waiting for music..." },
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Lyrics: ${live.lyricsSource.ifBlank { "-" }} • Skipped: ${live.rateLimitedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9EA2B0)
                        )
                    }
                }
            }
        }

        // Sync buttons
        if (!hasAccess || !hasToken) {
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (!hasAccess) "Grant Notification Access in Settings" else "Add Discord Token in Settings")
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = if (!live.running) onStart else onTogglePause,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            !live.running -> "Start Sync"
                            live.syncPaused -> "Resume Sync"
                            else -> "Pause Sync"
                        }
                    )
                }
                if (live.running) {
                    OutlinedButton(onClick = onStop) {
                        Icon(Icons.Rounded.Stop, contentDescription = "Stop")
                    }
                }
                if (live.trackKey.isNotBlank()) {
                    OutlinedButton(onClick = onSearchLyrics) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search lyrics")
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsTab(
    live: LiveStatus,
    accent: Color,
    onSearchLyrics: () -> Unit
) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(live.activeLyricIndex) {
        if (live.activeLyricIndex >= 0 && live.lyricLines.isNotEmpty()) {
            listState.animateScrollToItem((live.activeLyricIndex - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Synced Lyrics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (live.trackTitle.isNotBlank()) {
                    Text(
                        "${live.trackTitle} — ${live.trackArtist}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFB4B4C2),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (live.trackKey.isNotBlank()) {
                IconButton(onClick = onSearchLyrics) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search lyrics")
                }
            }
            if (live.rawLrc.isNotBlank()) {
                IconButton(onClick = {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, live.rawLrc)
                    }
                    ctx.startActivity(Intent.createChooser(share, "Export .lrc lyrics"))
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Export lyrics")
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        if (live.lyricLines.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = if (live.trackTitle.isBlank()) "Play a song to see synced lyrics"
                    else "No synced lyrics found for this track.\nTap search icon to search manually.",
                    textAlign = TextAlign.Center,
                    color = Color(0xFFB4B4C2)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(live.lyricLines) { index, line ->
                    val isActive = index == live.activeLyricIndex
                    val isPast = index < live.activeLyricIndex
                    Text(
                        text = line.text.ifBlank { "♪" },
                        fontSize = if (isActive) 24.sp else 19.sp,
                        fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = when {
                            isActive -> Color.White
                            isPast -> Color.White.copy(alpha = 0.42f)
                            else -> Color.White.copy(alpha = 0.62f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isActive) accent.copy(alpha = 0.24f) else Color.Transparent)
                            .clickable {
                                if (line.text.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(line.text))
                                    Toast.makeText(ctx, "Lyric copied", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryTab(store: SettingsStore, accent: Color) {
    var history by remember { mutableStateOf(store.getHistory()) }
    var search by remember { mutableStateOf("") }
    val filtered = remember(history, search) {
        if (search.isBlank()) history
        else history.filter {
            it.title.contains(search, true) || it.artist.contains(search, true)
        }
    }
    val totalMin = remember(history) { history.sumOf { it.durationSec } / 60 }
    val topArtist = remember(history) {
        history.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key ?: "-"
    }
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("History & Stats", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (history.isNotEmpty()) {
                TextButton(onClick = { store.clearHistory(); history = emptyList() }) {
                    Text("Clear")
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Plays", "${history.size}", accent, Modifier.weight(1f))
            StatCard("Minutes", "$totalMin", accent, Modifier.weight(1f))
            StatCard("Top Artist", topArtist, accent, Modifier.weight(1.3f))
        }
        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search history") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Songs appear here after 15 seconds of playback.", color = Color(0xFFB4B4C2))
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A22)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${item.artist} • ${item.source}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB4B4C2),
                                    maxLines = 1
                                )
                            }
                            Text(
                                fmt.format(Date(item.playedAtMs)),
                                style = MaterialTheme.typography.labelSmall,
                                color = accent
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A22)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA2B0))
            Text(value, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MiniPlayerBar(
    live: LiveStatus,
    accent: Color,
    onOpen: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        color = Color(0xFF1B1B24),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF282834), modifier = Modifier.size(40.dp)) {
                val bmp = live.coverBitmap
                if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop)
                else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = accent) }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(live.trackTitle, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    live.currentLyric.ifBlank { live.trackArtist },
                    style = MaterialTheme.typography.bodySmall,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onPlayPause) {
                Icon(if (live.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
            }
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.SkipNext, null)
            }
        }
    }
}

@Composable
private fun SettingsTab(
    store: SettingsStore,
    live: LiveStatus,
    hasAccess: Boolean,
    openNotificationAccess: () -> Unit
) {
    var token by remember { mutableStateOf(store.discordToken) }
    var appId by remember { mutableStateOf(store.applicationId) }
    var profiles by remember { mutableStateOf(store.getProfiles()) }
    var newProfileName by remember { mutableStateOf("") }

    var spotify by remember { mutableStateOf(store.enableSpotify) }
    var ytMusic by remember { mutableStateOf(store.enableYoutubeMusic) }
    var enableArt by remember { mutableStateOf(store.enableAlbumArt) }
    var hideAds by remember { mutableStateOf(store.hideAds) }
    var hideSwears by remember { mutableStateOf(store.hideSwearWords) }
    var showPaused by remember { mutableStateOf(store.showPausedStatus) }
    var instrumental by remember { mutableStateOf(store.instrumentalText) }
    var detailsTpl by remember { mutableStateOf(store.detailsTemplate) }
    var stateTpl by remember { mutableStateOf(store.stateTemplate) }
    var blacklist by remember { mutableStateOf(store.blacklistRaw) }

    var globalOffset by remember { mutableLongStateOf(store.offsetMs) }
    var leadMs by remember { mutableLongStateOf(store.preSendLeadMs) }
    var songOffsetTrigger by remember { mutableLongStateOf(0L) }
    val currentSongOffset = remember(live.trackKey, songOffsetTrigger) {
        if (live.trackKey.isNotBlank()) store.getSongOffset(live.trackKey) else 0L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings (v3.0)", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)

        OutlinedButton(onClick = openNotificationAccess, modifier = Modifier.fillMaxWidth()) {
            Text(if (hasAccess) "Notification Access: Enabled" else "Grant Notification Access (Required)", color = Color.White)
        }

        HorizontalDivider()
        Text("Discord Connection", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)

        OutlinedTextField(
            value = appId,
            onValueChange = { appId = it; store.applicationId = it },
            label = { Text("Application ID (needed for album cover)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newProfileName,
                onValueChange = { newProfileName = it },
                label = { Text("Save profile name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = {
                if (newProfileName.isNotBlank() && appId.isNotBlank()) {
                    store.saveProfile(newProfileName, appId)
                    profiles = store.getProfiles()
                    newProfileName = ""
                }
            }) { Text("Save", color = Color.White) }
        }
        if (profiles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                profiles.forEach { p ->
                    OutlinedButton(onClick = { appId = p.appId; store.applicationId = p.appId }) { Text(p.name) }
                }
            }
        }
        OutlinedTextField(
            value = token,
            onValueChange = { token = it; store.discordToken = it },
            label = { Text("Discord Token") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text(
            "Warning: Using a user token violates Discord's ToS. Use at your own risk.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )

        HorizontalDivider()
        Text("Timing & Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
        OffsetRow("Global offset: ${globalOffset} ms",
            { globalOffset = (globalOffset - 250L).coerceAtLeast(-5000L); store.offsetMs = globalOffset },
            { globalOffset = (globalOffset + 250L).coerceAtMost(5000L); store.offsetMs = globalOffset }
        )
        OffsetRow("Pre-send lead: ${leadMs} ms",
            { leadMs = (leadMs - 100L).coerceAtLeast(0L); store.preSendLeadMs = leadMs },
            { leadMs = (leadMs + 100L).coerceAtMost(2000L); store.preSendLeadMs = leadMs }
        )
        if (live.trackKey.isNotBlank()) {
            OffsetRow("This song offset: ${currentSongOffset} ms",
                { store.setSongOffset(live.trackKey, currentSongOffset - 250L); songOffsetTrigger++ },
                { store.setSongOffset(live.trackKey, currentSongOffset + 250L); songOffsetTrigger++ }
            )
        }

        HorizontalDivider()
        Text("Sources & Filters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
        ToggleRow("Spotify", spotify) { spotify = it; store.enableSpotify = it }
        ToggleRow("YouTube Music", ytMusic) { ytMusic = it; store.enableYoutubeMusic = it }
        ToggleRow("Album Cover Art (needs App ID)", enableArt) { enableArt = it; store.enableAlbumArt = it }
        ToggleRow("Hide ads automatically", hideAds) { hideAds = it; store.hideAds = it }
        ToggleRow("Hide English swear words", hideSwears) { hideSwears = it; store.hideSwearWords = it }
        ToggleRow("Show 'Paused' while paused", showPaused) { showPaused = it; store.showPausedStatus = it }

        OutlinedTextField(
            value = detailsTpl,
            onValueChange = { detailsTpl = it; store.detailsTemplate = it },
            label = { Text("Line 1 template ({lyric} {title} {artist} {album})") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = stateTpl,
            onValueChange = { stateTpl = it; store.stateTemplate = it },
            label = { Text("Line 2 template") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = instrumental,
            onValueChange = { instrumental = it; store.instrumentalText = it },
            label = { Text("Instrumental / fallback text") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = blacklist,
            onValueChange = { blacklist = it; store.blacklistRaw = it },
            label = { Text("Blacklist (comma or newline separated)") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun OffsetRow(label: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFFE8E8F0), modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onMinus) { Text("-", color = Color.White, fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onPlus) { Text("+", color = Color.White, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color(0xFFE8E8F0), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LyricsSearchDialog(
    initialQuery: String,
    lrclib: LrclibClient,
    onDismiss: () -> Unit,
    onSelect: (LyricsSearchCandidate) -> Unit,
    onClearPin: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf<List<LyricsSearchCandidate>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search & Pin Lyrics") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Artist & title") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = {
                        searching = true
                        scope.launch {
                            results = lrclib.searchCandidates(query)
                            searching = false
                        }
                    }) { Text("Go") }
                }
                if (searching) Text("Searching LRCLIB...")
                else LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(results) { item ->
                        TextButton(onClick = { onSelect(item) }, modifier = Modifier.fillMaxWidth()) {
                            Text("${item.trackName} — ${item.artistName} (${item.durationSec}s)")
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClearPin) { Text("Reset Pin") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
