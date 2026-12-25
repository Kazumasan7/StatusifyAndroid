package com.statusify.android

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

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
            var themeMode by remember { mutableStateOf(store.themeMode) }
            val targetAccent = when (themeMode) {
                "crimson" -> Color(0xFFD61C2A)
                "spotify" -> Color(0xFF1DB954)
                "amoled" -> Color(0xFFE53945)
                else -> Color(live.accentColorInt)
            }
            val accent by animateColorAsState(targetAccent, tween(650), label = "accent")
            val readableAccent = Color(
                red = (accent.red * 0.72f + 0.28f).coerceIn(0f, 1f),
                green = (accent.green * 0.72f + 0.28f).coerceIn(0f, 1f),
                blue = (accent.blue * 0.72f + 0.28f).coerceIn(0f, 1f),
                alpha = 1f
            )
            var lang by remember { mutableStateOf(store.language) }
            val layoutDir = if (lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr

            CompositionLocalProvider(LocalLayoutDirection provides layoutDir) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        primary = readableAccent,
                        secondary = readableAccent,
                        background = when (themeMode) {
                            "amoled" -> Color.Black
                            "crimson" -> Color(0xFF0D0406)
                            else -> Color(0xFF09090C)
                        },
                        surface = if (themeMode == "crimson") Color(0xFF190A0D) else Color(0xFF14141A),
                        surfaceVariant = if (themeMode == "crimson") Color(0xFF261216) else Color(0xFF1E1E27),
                        onPrimary = Color.White,
                        onBackground = Color.White,
                        onSurface = Color.White,
                        onSurfaceVariant = Color(0xFFC2C2D0)
                    )
                ) {
                    StatusifyApp(
                        store = store,
                        live = live,
                        accent = accent,
                        readableAccent = readableAccent,
                        themeMode = themeMode,
                        onThemeChange = { themeMode = it; store.themeMode = it },
                        isAr = lang == "ar",
                        onToggleLanguage = {
                            lang = if (lang == "ar") "en" else "ar"
                            store.language = lang
                        },
                        openNotificationAccess = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        startService = {
                            ContextCompat.startForegroundService(this, Intent(this, StatusifyService::class.java))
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
}

@Composable
private fun StatusifyApp(
    store: SettingsStore,
    live: LiveStatus,
    accent: Color,
    readableAccent: Color,
    themeMode: String,
    onThemeChange: (String) -> Unit,
    isAr: Boolean,
    onToggleLanguage: () -> Unit,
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
            if (event == Lifecycle.Event.ON_RESUME) hasAccess = MediaListenerService.isEnabled(ctx)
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

    val navBg = when (themeMode) {
        "amoled" -> Color.Black
        "crimson" -> Color(0xFF140609)
        else -> Color(0xFF0D0D11)
    }
    val bgBrush = when {
        themeMode == "amoled" -> Brush.verticalGradient(listOf(Color.Black, Color.Black))
        themeMode == "crimson" && selectedTab == 0 -> Brush.verticalGradient(listOf(accent.copy(alpha = 0.32f), Color(0xFF120306), Color(0xFF0D0406)))
        themeMode == "crimson" -> Brush.verticalGradient(listOf(Color(0xFF19080C), Color(0xFF0D0406)))
        selectedTab == 0 -> Brush.verticalGradient(listOf(accent.copy(alpha = 0.30f), Color(0xFF121218), Color(0xFF09090C)))
        else -> Brush.verticalGradient(listOf(Color(0xFF101015), Color(0xFF09090C)))
    }

    var bannerUpdate by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var bannerDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val res = UpdateChecker.check()
        if (res.hasUpdate) bannerUpdate = res
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Color.White,
        bottomBar = {
            Column(modifier = Modifier.background(navBg)) {
                if (selectedTab >= 2 && live.trackTitle.isNotBlank()) {
                    MiniPlayerBar(
                        live = live, accent = readableAccent,
                        onOpen = { selectedTab = 0 },
                        onPlayPause = { sendAction(StatusifyService.ACTION_MEDIA_PLAY_PAUSE) },
                        onNext = { sendAction(StatusifyService.ACTION_MEDIA_NEXT) }
                    )
                }
                NavigationBar(containerColor = navBg) {
                    val items = if (isAr) {
                        listOf(
                            Triple(0, "الآن", Icons.Rounded.GraphicEq),
                            Triple(1, "الكلمات", Icons.Rounded.Lyrics),
                            Triple(2, "السجل", Icons.Rounded.History),
                            Triple(3, "الإعدادات", Icons.Rounded.Settings)
                        )
                    } else {
                        listOf(
                            Triple(0, "Playing", Icons.Rounded.GraphicEq),
                            Triple(1, "Lyrics", Icons.Rounded.Lyrics),
                            Triple(2, "History", Icons.Rounded.History),
                            Triple(3, "Settings", Icons.Rounded.Settings)
                        )
                    }
                    items.forEach { (idx, label, icon) ->
                        NavigationBarItem(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Color.White,
                                selectedTextColor = Color.White,
                                indicatorColor = accent.copy(alpha = 0.50f),
                                unselectedIconColor = Color(0xFF8C8C9A),
                                unselectedTextColor = Color(0xFF8C8C9A)
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().background(bgBrush).padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                val up = bannerUpdate
                if (up != null && !bannerDismissed) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = accent.copy(alpha = 0.24f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                if (isAr) "تحديث جديد متوفر: v${up.latestVersion}" else "Update available: v${up.latestVersion}",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(up.downloadUrl))) }) {
                                Text(if (isAr) "تحميل" else "Download", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { bannerDismissed = true }) {
                                Text("×", color = Color(0xFFD0D0DC))
                            }
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                0 -> NowPlayingTab(
                    store = store, live = live, accent = readableAccent, isAr = isAr,
                    hasAccess = hasAccess, hasToken = store.discordToken.isNotBlank(),
                    onStart = startService,
                    onTogglePause = { sendAction(StatusifyService.ACTION_TOGGLE_PAUSE) },
                    onStop = { sendAction(StatusifyService.ACTION_STOP) },
                    onPrev = { sendAction(StatusifyService.ACTION_MEDIA_PREV) },
                    onPlayPause = { sendAction(StatusifyService.ACTION_MEDIA_PLAY_PAUSE) },
                    onNext = { sendAction(StatusifyService.ACTION_MEDIA_NEXT) },
                    onSearchLyrics = { showSearchDialog = true },
                    onOpenSettings = { selectedTab = 3 }
                )
                1 -> LyricsTab(live = live, accent = readableAccent, isAr = isAr, onSearchLyrics = { showSearchDialog = true })
                2 -> HistoryTab(store = store, accent = readableAccent, isAr = isAr)
                3 -> SettingsTab(
                    store = store, live = live, hasAccess = hasAccess, isAr = isAr,
                    themeMode = themeMode, onThemeChange = onThemeChange,
                    onToggleLanguage = onToggleLanguage,
                    openNotificationAccess = openNotificationAccess
                )
            }
                }
            }
        }
    }
}

@Composable
private fun NowPlayingTab(
    store: SettingsStore, live: LiveStatus, accent: Color, isAr: Boolean, hasAccess: Boolean, hasToken: Boolean,
    onStart: () -> Unit, onTogglePause: () -> Unit, onStop: () -> Unit,
    onPrev: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit,
    onSearchLyrics: () -> Unit, onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val ctx = LocalContext.current
        val haptics = LocalHapticFeedback.current
        var showShareDialog by remember { mutableStateOf(false) }
        var shareStoryFormat by remember { mutableStateOf(false) }
        var shareBgMode by remember { mutableStateOf("cover") }

        if (showShareDialog && live.trackTitle.isNotBlank()) {
            LyricCardStyleDialog(
                isAr = isAr,
                storyFormat = shareStoryFormat,
                bgMode = shareBgMode,
                onFormatChange = { shareStoryFormat = it },
                onBgChange = { shareBgMode = it },
                onDismiss = { showShareDialog = false },
                onShare = {
                    showShareDialog = false
                    LyricCardGenerator.shareLyricCard(
                        ctx,
                        live.currentLyric.ifBlank { live.trackTitle },
                        live.trackTitle, live.trackArtist,
                        live.coverBitmap, live.accentColorInt,
                        storyFormat = shareStoryFormat, bgMode = shareBgMode
                    )
                }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Statusify Android v${UpdateChecker.CURRENT_VERSION}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if (live.trackKey.isNotBlank()) {
                    IconButton(onClick = onSearchLyrics, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Search, "Search", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { showShareDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Share, "Share", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        store.addBlacklistTerm(live.trackTitle)
                        if (store.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        Toast.makeText(ctx, if (isAr) "تم حظر الأغنية من ديسكورد" else "Song blocked from Discord", Toast.LENGTH_SHORT).show()
                    }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Block, "Block song", tint = Color(0xFFFF8A8A), modifier = Modifier.size(20.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (live.discordState.startsWith("Connected")) accent.copy(alpha = 0.8f) else Color(0xFF282834),
                    modifier = Modifier.clickable {
                        if (live.running) {
                            val i = Intent(ctx, StatusifyService::class.java).apply { action = StatusifyService.ACTION_RECONNECT_DISCORD }
                            ctx.startService(i)
                        }
                    }
                ) {
                    Text(
                        text = if (live.running) live.discordState else if (isAr) "متوقف" else "Offline",
                        style = MaterialTheme.typography.labelSmall, color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), maxLines = 1
                    )
                }
            }
        }

        if (!hasAccess || !hasToken || store.applicationId.isBlank()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A24)), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (isAr) "قائمة الإعداد السريع" else "Quick Setup Checklist", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    SetupCheckRow(if (isAr) "صلاحية قراءة الإشعارات" else "Notification Access", hasAccess)
                    SetupCheckRow(if (isAr) "تسجيل دخول ديسكورد (Token)" else "Discord Login (Token)", hasToken)
                    SetupCheckRow(if (isAr) "Application ID (للغلاف والأزرار)" else "Application ID (Cover & Button)", store.applicationId.isNotBlank())
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(0.75f).aspectRatio(1f),
            shape = RoundedCornerShape(22.dp), color = Color(0xFF1D1D25), shadowElevation = 14.dp
        ) {
            val bmp = live.coverBitmap
            if (bmp != null) {
                Image(bmp.asImageBitmap(), "Album Cover", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(84.dp))
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = live.trackTitle.ifBlank { if (isAr) "لا يوجد تشغيل حالياً" else "Nothing Playing" },
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
            )
            Text(
                text = if (live.trackArtist.isNotBlank()) "${live.trackArtist} • ${live.sourceApp}"
                else if (isAr) "شغّل Spotify أو YouTube Music" else "Play Spotify or YouTube Music",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC2C2D0),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }

        val progress = if (live.durationMs > 0L) (live.positionMs.toFloat() / live.durationMs).coerceIn(0f, 1f) else 0f
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress }, color = Color.White, trackColor = Color.White.copy(alpha = 0.2f),
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMs(live.positionMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB4B4C2))
                Text(formatMs(live.durationMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB4B4C2))
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(34.dp))
            }
            Surface(shape = CircleShape, color = Color.White, modifier = Modifier.size(64.dp)) {
                IconButton(onClick = onPlayPause) {
                    Icon(if (live.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", tint = Color.Black, modifier = Modifier.size(36.dp))
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(34.dp))
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF111214)), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (live.trackTitle.isNotBlank()) "Listening to ${live.trackTitle}" else if (isAr) "معاينة الحالة على ديسكورد" else "LIVE ON DISCORD",
                        style = MaterialTheme.typography.labelSmall, color = Color(0xFFB5BAC1), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (live.sleepEndMs > System.currentTimeMillis()) {
                        val remMin = ((live.sleepEndMs - System.currentTimeMillis()) / 60_000L) + 1L
                        Text("⏱ ${remMin}m", style = MaterialTheme.typography.labelSmall, color = accent)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(shape = RoundedCornerShape(10.dp), color = Color(0xFF2B2D31), modifier = Modifier.size(56.dp)) {
                        val bmp = live.coverBitmap
                        if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop)
                        else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = accent) }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(live.currentLyric.ifBlank { live.trackTitle.ifBlank { if (isAr) "بانتظار الموسيقى..." else "Waiting for music..." } }, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(live.trackArtist.ifBlank { if (isAr) "خامل" else "Idle" }, color = Color(0xFFB5BAC1), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (live.translatedLyric.isNotBlank()) {
                            Text(live.translatedLyric, color = accent, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(
                            text = "Lyrics: ${live.lyricsSource.ifBlank { "-" }} • Skipped: ${live.rateLimitedCount}",
                            style = MaterialTheme.typography.labelSmall, color = Color(0xFF80848E)
                        )
                    }
                }
                if (live.durationMs > 0L) {
                    val prog = (live.positionMs.toFloat() / live.durationMs.toFloat()).coerceIn(0f, 1f)
                    Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xFF2B2D31))) {
                        Box(modifier = Modifier.fillMaxWidth(prog).height(4.dp).clip(RoundedCornerShape(50)).background(Color(0xFF5865F2)))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatMs(live.positionMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB5BAC1))
                        Text(formatMs(live.durationMs), style = MaterialTheme.typography.labelSmall, color = Color(0xFFB5BAC1))
                    }
                }
                if (live.hasListenButton && live.trackTitle.isNotBlank()) {
                    Surface(color = Color(0xFF2B2D31), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                            val btnTxt = if (live.sourceApp.contains("Spotify", true)) "Listen on Spotify" else "Listen on YT Music"
                            Text(btnTxt, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        var displayMode by remember { mutableStateOf(store.displayMode) }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "lyrics" to (if (isAr) "كلمات" else "Lyrics"),
                "title_only" to (if (isAr) "العنوان" else "Title"),
                "hidden" to (if (isAr) "مخفي" else "Hidden")
            ).forEach { (key, label) ->
                val selected = displayMode == key
                if (selected) {
                    Button(
                        onClick = { displayMode = key; store.displayMode = key; if (store.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                        modifier = Modifier.weight(1f)
                    ) { Text(label, color = Color.White, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                } else {
                    OutlinedButton(
                        onClick = { displayMode = key; store.displayMode = key; if (store.hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                        modifier = Modifier.weight(1f)
                    ) { Text(label, color = Color(0xFFB4B4C2), maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                }
            }
        }
        if (!hasAccess || !hasToken) {
            Button(onClick = onOpenSettings, colors = ButtonDefaults.buttonColors(containerColor = accent), modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (!hasAccess) { if (isAr) "فعّل صلاحية الإشعارات من الإعدادات" else "Grant Notification Access in Settings" }
                    else { if (isAr) "أضف Discord Token من الإعدادات" else "Add Discord Token in Settings" },
                    color = Color.White
                )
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
                            !live.running -> if (isAr) "بدء المزامنة" else "Start Sync"
                            live.syncPaused -> if (isAr) "استئناف" else "Resume Sync"
                            else -> if (isAr) "إيقاف مؤقت" else "Pause Sync"
                        },
                        color = Color.White
                    )
                }
                if (live.running) {
                    OutlinedButton(onClick = onStop) { Icon(Icons.Rounded.Stop, "Stop", tint = Color.White) }
                }
                if (live.trackKey.isNotBlank()) {
                    OutlinedButton(onClick = onSearchLyrics) { Icon(Icons.Rounded.Search, "Search", tint = Color.White) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricsTab(live: LiveStatus, accent: Color, isAr: Boolean, onSearchLyrics: () -> Unit) {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(live.activeLyricIndex) {
        if (live.activeLyricIndex >= 0 && live.lyricLines.isNotEmpty()) {
            listState.animateScrollToItem((live.activeLyricIndex - 2).coerceAtLeast(0))
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(if (isAr) "الكلمات" else "Lyrics", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
                if (live.trackTitle.isNotBlank()) {
                    Text("${live.trackTitle} — ${live.trackArtist} (${live.lyricsSource})", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB4B4C2), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (live.trackKey.isNotBlank()) {
                IconButton(onClick = onSearchLyrics) { Icon(Icons.Rounded.Search, "Search", tint = Color.White) }
            }
            if (live.currentLyric.isNotBlank() && live.trackTitle.isNotBlank()) {
                IconButton(onClick = {
                    LyricCardGenerator.shareLyricCard(ctx, live.currentLyric, live.trackTitle, live.trackArtist, live.coverBitmap, live.accentColorInt)
                }) { Icon(Icons.Rounded.Share, "Share Card", tint = Color.White) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (isAr) "اضغط لنسخ السطر • اضغط مطوّلاً لمشاركته كبطاقة صورة"
            else "Tap a line to copy • Long-press to share as image card",
            style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA2B0)
        )
        Spacer(Modifier.height(10.dp))

        val scopeLyric = rememberCoroutineScope()
        when {
            live.lyricLines.isNotEmpty() -> {
                Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(live.lyricLines) { index, line ->
                        val isActive = index == live.activeLyricIndex
                        val isPast = index < live.activeLyricIndex
                        val dist = if (live.activeLyricIndex >= 0) abs(index - live.activeLyricIndex) else 0
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) accent.copy(alpha = 0.22f) else Color.Transparent)
                                .combinedClickable(
                                    onClick = {
                                        if (line.text.isNotBlank()) {
                                            clipboard.setText(AnnotatedString(line.text))
                                            Toast.makeText(ctx, if (isAr) "تم نسخ السطر" else "Lyric copied", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onLongClick = {
                                        if (line.text.isNotBlank()) {
                                            LyricCardGenerator.shareLyricCard(ctx, line.text, live.trackTitle, live.trackArtist, live.coverBitmap, live.accentColorInt)
                                        }
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = line.text.ifBlank { "♪" },
                                fontSize = if (isActive) 24.sp else 19.sp,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = when {
                                    isActive -> Color.White
                                    isPast -> Color.White.copy(alpha = (0.65f - dist * 0.14f).coerceIn(0.22f, 0.65f))
                                    else -> Color.White.copy(alpha = (0.78f - dist * 0.14f).coerceIn(0.25f, 0.78f))
                                }
                            )
                            if (isActive && live.translatedLyric.isNotBlank()) {
                                Text(live.translatedLyric, fontSize = 15.sp, color = Color(0xFFD5D5E2))
                            }
                        }
                    }
                }
                if (live.activeLyricIndex >= 0) {
                    val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
                    if (live.activeLyricIndex !in visible) {
                        Button(
                            onClick = { scopeLyric.launch { listState.animateScrollToItem((live.activeLyricIndex - 2).coerceAtLeast(0)) } },
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        ) {
                            Icon(Icons.Rounded.VerticalAlignCenter, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isAr) "السطر الحالي" else "Current", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                }
            }
            live.plainLines.isNotEmpty() -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                    items(live.plainLines) { line ->
                        Text(
                            text = line, fontSize = 19.sp, fontWeight = FontWeight.Medium, color = Color(0xFFEAEAF2),
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(line))
                                        Toast.makeText(ctx, if (isAr) "تم نسخ السطر" else "Lyric copied", Toast.LENGTH_SHORT).show()
                                    },
                                    onLongClick = {
                                        LyricCardGenerator.shareLyricCard(ctx, line, live.trackTitle, live.trackArtist, live.coverBitmap, live.accentColorInt)
                                    }
                                )
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (live.trackTitle.isBlank()) {
                            if (isAr) "شغّل أغنية لعرض الكلمات" else "Play a song to see lyrics"
                        } else {
                            if (isAr) "لم يتم العثور على كلمات.\nاضغط أيقونة البحث للبحث يدوياً."
                            else "No lyrics found for this track.\nTap the search icon to search manually."
                        },
                        textAlign = TextAlign.Center, color = Color(0xFFB4B4C2)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryTab(store: SettingsStore, accent: Color, isAr: Boolean) {
    val ctx = LocalContext.current
    var history by remember { mutableStateOf(store.getHistory()) }
    var search by remember { mutableStateOf("") }
    var sourceFilter by remember { mutableStateOf("All") }
    var itemToDelete by remember { mutableStateOf<HistoryEntry?>(null) }
    val filtered = remember(history, search, sourceFilter) {
        history.filter { item ->
            val matchSource = when (sourceFilter) {
                "Spotify" -> item.source.contains("Spotify", ignoreCase = true)
                "YT Music" -> item.source.contains("YouTube", ignoreCase = true)
                "Other" -> !item.source.contains("Spotify", ignoreCase = true) && !item.source.contains("YouTube", ignoreCase = true)
                else -> true
            }
            val matchSearch = search.isBlank() || item.title.contains(search, true) || item.artist.contains(search, true)
            matchSource && matchSearch
        }
    }
    val totalMin = remember(history) { history.sumOf { it.durationSec } / 60 }
    val topArtists = remember(history) {
        history.groupingBy { it.artist }.eachCount().entries.sortedByDescending { it.value }.take(5)
    }
    val topArtist = topArtists.firstOrNull()?.key ?: "-"
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    if (itemToDelete != null) {
        val target = itemToDelete!!
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text(if (isAr) "حذف من السجل؟" else "Delete from history?") },
            text = { Text("${target.title} — ${target.artist}") },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteHistoryEntry(target.playedAtMs)
                    history = store.getHistory()
                    itemToDelete = null
                    Toast.makeText(ctx, if (isAr) "تم الحذف" else "Deleted", Toast.LENGTH_SHORT).show()
                }) { Text(if (isAr) "حذف" else "Delete", color = accent) }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) { Text(if (isAr) "إلغاء" else "Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (isAr) "السجل والإحصائيات" else "History & Stats", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            if (history.isNotEmpty()) {
                TextButton(onClick = { store.clearHistory(); history = emptyList() }) {
                    Text(if (isAr) "مسح الكل" else "Clear", color = accent)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(if (isAr) "التشغيل" else "Plays", "${history.size}", accent, Modifier.weight(1f))
            StatCard(if (isAr) "الدقائق" else "Minutes", "$totalMin", accent, Modifier.weight(1f))
            StatCard(if (isAr) "الأكثر استماعاً" else "Top Artist", topArtist, accent, Modifier.weight(1.3f))
        }
        if (topArtists.size >= 2) {
            Spacer(Modifier.height(8.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A22)), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (isAr) "أكثر 5 فنانين استماعاً" else "Top 5 Artists", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
                    topArtists.forEachIndexed { idx, e ->
                        Text("${idx + 1}. ${e.key} (${e.value})", style = MaterialTheme.typography.bodySmall, color = Color(0xFFE8E8F0), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("All", "Spotify", "YT Music", "Other").forEach { f ->
                val sel = sourceFilter == f
                OutlinedButton(
                    onClick = { sourceFilter = f },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        when {
                            isAr && f == "All" -> "الكل"
                            isAr && f == "Other" -> "أخرى"
                            else -> f
                        },
                        color = if (sel) accent else Color(0xFFB4B4C2),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = search, onValueChange = { search = it },
            label = { Text(if (isAr) "بحث بالسجل (اضغط مطول للحذف)" else "Search history (long-press item to delete)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (isAr) "تظهر الأغاني هنا بعد 15 ثانية من التشغيل." else "Songs appear here after 15 seconds of playback.", color = Color(0xFFB4B4C2))
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered) { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A22)),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {},
                            onLongClick = { itemToDelete = item }
                        )
                    ) {
                        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${item.artist} • ${item.source}", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB4B4C2), maxLines = 1)
                            }
                            Text(fmt.format(Date(item.playedAtMs)), style = MaterialTheme.typography.labelSmall, color = accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A22)), modifier = modifier) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF9EA2B0))
            Text(value, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MiniPlayerBar(live: LiveStatus, accent: Color, onOpen: () -> Unit, onPlayPause: () -> Unit, onNext: () -> Unit) {
    Surface(
        color = Color(0xFF1B1B24),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onOpen)
    ) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF282834), modifier = Modifier.size(40.dp)) {
                val bmp = live.coverBitmap
                if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop)
                else Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MusicNote, null, tint = accent) }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(live.trackTitle, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(live.currentLyric.ifBlank { live.trackArtist }, style = MaterialTheme.typography.bodySmall, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onPlayPause) { Icon(if (live.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White) }
            IconButton(onClick = onNext) { Icon(Icons.Rounded.SkipNext, null, tint = Color.White) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsTab(
    store: SettingsStore, live: LiveStatus, hasAccess: Boolean, isAr: Boolean,
    themeMode: String, onThemeChange: (String) -> Unit,
    onToggleLanguage: () -> Unit, openNotificationAccess: () -> Unit
) {
    val ctx = LocalContext.current
    var token by remember { mutableStateOf(store.discordToken) }
    var showToken by remember { mutableStateOf(false) }
    var appId by remember { mutableStateOf(store.applicationId) }
    var profiles by remember { mutableStateOf(store.getProfiles()) }
    var newProfileName by remember { mutableStateOf("") }

    var spotify by remember { mutableStateOf(store.enableSpotify) }
    var ytMusic by remember { mutableStateOf(store.enableYoutubeMusic) }
    var allApps by remember { mutableStateOf(store.enableAllApps) }
    var enableArt by remember { mutableStateOf(store.enableAlbumArt) }
    var enableBtn by remember { mutableStateOf(store.enableListenButton) }
    var enableTr by remember { mutableStateOf(store.enableTranslation) }
    var autoEstPlain by remember { mutableStateOf(store.autoEstimatePlainLyrics) }
    var hideAds by remember { mutableStateOf(store.hideAds) }
    var hideSwears by remember { mutableStateOf(store.hideSwearWords) }
    var showPaused by remember { mutableStateOf(store.showPausedStatus) }
    var instrumental by remember { mutableStateOf(store.instrumentalText) }
    var detailsTpl by remember { mutableStateOf(store.detailsTemplate) }
    var stateTpl by remember { mutableStateOf(store.stateTemplate) }
    var blacklist by remember { mutableStateOf(store.blacklistRaw) }
    var overlayOn by remember { mutableStateOf(false) }
    var overlaySize by remember { mutableStateOf(store.overlayTextSizeSp) }
    var overlayAlpha by remember { mutableStateOf(store.overlayAlpha) }
    var overlayLocked by remember { mutableStateOf(store.overlayLocked) }
    var updateMsg by remember { mutableStateOf("") }
    var updateUrl by remember { mutableStateOf("") }
    var updateIsError by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    val uiScope = rememberCoroutineScope()
    var profileToDelete by remember { mutableStateOf<AppProfile?>(null) }

    var globalOffset by remember { mutableLongStateOf(store.offsetMs) }
    var leadMs by remember { mutableLongStateOf(store.preSendLeadMs) }
    var songOffsetTrigger by remember { mutableLongStateOf(0L) }
    val currentSongOffset = remember(live.trackKey, songOffsetTrigger) {
        if (live.trackKey.isNotBlank()) store.getSongOffset(live.trackKey) else 0L
    }

    val discordLoginLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val captured = result.data?.getStringExtra(DiscordLoginActivity.EXTRA_TOKEN).orEmpty()
            if (captured.isNotBlank()) {
                token = captured
                store.discordToken = captured
                Toast.makeText(ctx, if (isAr) "تم تسجيل الدخول وحفظ التوكن مشفّراً!" else "Logged in & token saved securely!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(store.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            Toast.makeText(
                ctx,
                if (ok) { if (isAr) "تم حفظ النسخة الاحتياطية بنجاح" else "Backup exported successfully" }
                else { if (isAr) "فشل حفظ النسخة الاحتياطية" else "Failed to export backup" },
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                val text = ctx.contentResolver.openInputStream(uri)?.use { inp ->
                    inp.bufferedReader(Charsets.UTF_8).readText()
                }.orEmpty()
                store.importBackupJson(text)
            }.getOrDefault(false)
            if (ok) {
                appId = store.applicationId
                profiles = store.getProfiles()
                spotify = store.enableSpotify
                ytMusic = store.enableYoutubeMusic
                allApps = store.enableAllApps
                enableArt = store.enableAlbumArt
                enableBtn = store.enableListenButton
                enableTr = store.enableTranslation
                hideAds = store.hideAds
                hideSwears = store.hideSwearWords
                showPaused = store.showPausedStatus
                instrumental = store.instrumentalText
                detailsTpl = store.detailsTemplate
                stateTpl = store.stateTemplate
                blacklist = store.blacklistRaw
                globalOffset = store.offsetMs
                leadMs = store.preSendLeadMs
                songOffsetTrigger++
                Toast.makeText(ctx, if (isAr) "تمت استعادة السجل والإعدادات!" else "History & settings restored!", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(ctx, if (isAr) "ملف النسخة غير صالح" else "Invalid backup file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    if (profileToDelete != null) {
        val p = profileToDelete!!
        AlertDialog(
            onDismissRequest = { profileToDelete = null },
            title = { Text(if (isAr) "حذف البروفايل؟" else "Delete profile?") },
            text = { Text("${p.name} (${p.appId})") },
            confirmButton = {
                TextButton(onClick = {
                    store.deleteProfile(p.name)
                    profiles = store.getProfiles()
                    profileToDelete = null
                    Toast.makeText(ctx, if (isAr) "تم حذف البروفايل" else "Profile deleted", Toast.LENGTH_SHORT).show()
                }) { Text(if (isAr) "حذف" else "Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { profileToDelete = null }) { Text(if (isAr) "إلغاء" else "Cancel") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(if (isAr) "الإعدادات (v${UpdateChecker.CURRENT_VERSION})" else "Settings (v${UpdateChecker.CURRENT_VERSION})", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            OutlinedButton(onClick = onToggleLanguage) {
                Text(if (isAr) "EN" else "العربية", color = Color.White)
            }
        }

        OutlinedButton(onClick = openNotificationAccess, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (hasAccess) { if (isAr) "صلاحية الإشعارات: مفعّلة" else "Notification Access: Enabled" }
                else { if (isAr) "تفعيل صلاحية الإشعارات (مطلوب)" else "Grant Notification Access (Required)" },
                color = Color.White
            )
        }

        ToggleRow(if (isAr) "فقاعة كلمات عائمة (Overlay)" else "Floating Lyrics Overlay", overlayOn, subtitle = if (isAr) "يعرض السطر الحالي فوق التطبيقات والألعاب." else "Shows the current lyric line floating over other apps.") { enabled ->
            if (enabled) {
                if (!Settings.canDrawOverlays(ctx)) {
                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                    Toast.makeText(ctx, if (isAr) "اسمح بالظهور فوق التطبيقات" else "Grant overlay permission", Toast.LENGTH_SHORT).show()
                } else {
                    ctx.startService(Intent(ctx, FloatingLyricsService::class.java))
                    overlayOn = true
                }
            } else {
                ctx.stopService(Intent(ctx, FloatingLyricsService::class.java))
                overlayOn = false
            }
        }
        if (overlayOn) {
            Text((if (isAr) "حجم خط الفقاعة: " else "Overlay text size: ") + "${overlaySize.toInt()} sp", color = Color(0xFFE8E8F0))
            Slider(
                value = overlaySize,
                onValueChange = { overlaySize = it; store.overlayTextSizeSp = it },
                valueRange = 12f..24f
            )
            Text((if (isAr) "شفافية الخلفية: " else "Overlay opacity: ") + "${(overlayAlpha * 100).toInt()}%", color = Color(0xFFE8E8F0))
            Slider(
                value = overlayAlpha,
                onValueChange = { overlayAlpha = it; store.overlayAlpha = it },
                valueRange = 0.3f..1f
            )
            ToggleRow(if (isAr) "تثبيت مكان الفقاعة (منع السحب)" else "Lock overlay position", overlayLocked) {
                overlayLocked = it; store.overlayLocked = it
            }
        }

        ExpandableSection(if (isAr) "المظهر والثيم" else "Theme & Feel", initiallyExpanded = true) {
            val themeRows = listOf(
                listOf("dynamic" to (if (isAr) "ديناميكي" else "Dynamic"), "crimson" to (if (isAr) "أحمر قرمزي" else "Crimson")),
                listOf("spotify" to "Spotify", "amoled" to "AMOLED")
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                themeRows.forEach { rowItems ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        rowItems.forEach { (key, label) ->
                            val sel = themeMode == key
                            if (sel) {
                                Button(onClick = { onThemeChange(key) }, modifier = Modifier.weight(1f)) {
                                    Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            } else {
                                OutlinedButton(onClick = { onThemeChange(key) }, modifier = Modifier.weight(1f)) {
                                    Text(label, color = Color(0xFFB4B4C2), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Text(
                if (isAr) "ديناميكي يأخذ لون الغلاف تلقائياً • أحمر قرمزي يطابق أيقونة الفينيل."
                else "Dynamic matches album art • Crimson matches the vinyl icon.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF9E9EB0)
            )
            var hapticsOn by remember { mutableStateOf(store.hapticsEnabled) }
            ToggleRow(
                if (isAr) "اهتزاز لمسي خفيف (Haptics)" else "Subtle haptic feedback",
                hapticsOn,
                subtitle = if (isAr) "اهتزاز بسيط عند الضغط على أزرار التحكم." else "Light vibration on playback control taps."
            ) {
                hapticsOn = it; store.hapticsEnabled = it
            }
        }

        ExpandableSection(if (isAr) "مؤقت النوم وتشخيص الاتصال" else "Sleep Timer & Diagnostics", initiallyExpanded = false) {
            Text(if (isAr) "إيقاف المزامنة تلقائياً بعد:" else "Auto-pause sync after:", color = Color(0xFFE8E8F0), style = MaterialTheme.typography.bodySmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0, 15, 30, 60).forEach { mins ->
                    OutlinedButton(
                        onClick = {
                            val i = Intent(ctx, StatusifyService::class.java).apply {
                                action = StatusifyService.ACTION_SET_SLEEP_TIMER
                                putExtra(StatusifyService.EXTRA_SLEEP_MINUTES, mins)
                            }
                            ctx.startService(i)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (mins == 0) (if (isAr) "إيقاف" else "Off") else "${mins}m", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(
                (if (isAr) "حالة الاتصال: " else "Status: ") + live.discordState + " • Rate-skipped: ${live.rateLimitedCount}",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFFB4B4C2)
            )
            OutlinedButton(
                onClick = {
                    val i = Intent(ctx, StatusifyService::class.java).apply { action = StatusifyService.ACTION_RECONNECT_DISCORD }
                    ctx.startService(i)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isAr) "إعادة الاتصال بديسكورد (Reconnect)" else "Reconnect to Discord", color = Color.White)
            }
        }

        HorizontalDivider()
        Text(if (isAr) "الاتصال بديسكورد (مشفر بـ Keystore)" else "Discord Connection (Keystore Encrypted)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)

        OutlinedTextField(
            value = appId, onValueChange = { appId = it; store.applicationId = it },
            label = { Text(if (isAr) "Application ID (للغلاف وزر الاستماع)" else "Application ID (for cover & button)") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newProfileName, onValueChange = { newProfileName = it },
                label = { Text(if (isAr) "اسم البروفايل" else "Save profile name") },
                singleLine = true, modifier = Modifier.weight(1f)
            )
            OutlinedButton(onClick = {
                if (newProfileName.isNotBlank() && appId.isNotBlank()) {
                    store.saveProfile(newProfileName, appId)
                    profiles = store.getProfiles()
                    newProfileName = ""
                }
            }) { Text(if (isAr) "حفظ" else "Save", color = Color.White) }
        }
        Text(
            if (isAr) "فائدة البروفايلات: حفظ أكثر من Application ID (مثلاً واحد لـ Spotify وواحد لـ YT Music) للتبديل السريع. اضغط للتطبيق أو اضغط مطوّل / × للحذف."
            else "App Profiles let you save multiple Application IDs for quick switching. Tap to apply, long-press (or tap ×) to delete.",
            style = MaterialTheme.typography.bodySmall, color = Color(0xFFB4B4C2)
        )
        if (profiles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                profiles.forEach { p ->
                    Surface(
                        color = if (appId == p.appId) Color(0xFF720D1D) else Color(0xFF1F1F29),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.combinedClickable(
                            onClick = { appId = p.appId; store.applicationId = p.appId },
                            onLongClick = { profileToDelete = p }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(p.name, color = Color.White, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "×",
                                color = Color(0xFFFFB4B4),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { profileToDelete = p }
                            )
                        }
                    }
                }
            }
        }
        Button(
            onClick = { discordLoginLauncher.launch(Intent(ctx, DiscordLoginActivity::class.java)) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isAr) "تسجيل دخول ديسكورد (تلقائي)" else "Login with Discord (Auto Token)", color = Color.White, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(
            value = token, onValueChange = { token = it; store.discordToken = it },
            label = { Text("Discord Token") },
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { showToken = !showToken }) {
                    Icon(
                        if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (showToken) "Hide token" else "Show token",
                        tint = Color(0xFFB4B4C2)
                    )
                }
            },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        if (token.isNotBlank()) {
            OutlinedButton(
                onClick = {
                    token = ""
                    showToken = false
                    store.discordToken = ""
                    runCatching {
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                        WebStorage.getInstance().deleteAllData()
                    }
                    ctx.stopService(Intent(ctx, StatusifyService::class.java))
                    Toast.makeText(
                        ctx,
                        if (isAr) "تم تسجيل الخروج ومسح جلسة الحساب" else "Logged out & cleared session",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isAr) "تسجيل خروج / تبديل حساب ديسكورد" else "Logout / Switch Discord Account", color = Color(0xFFFF8A8A))
            }
        }
        Text(
            if (isAr) "تنبيه: استخدام التوكن الشخصي مخالف لشروط ديسكورد (ToS)."
            else "Warning: Using a user token violates Discord's ToS. Use at your own risk.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error
        )

        ExpandableSection(if (isAr) "التوقيت والمزامنة" else "Timing & Sync", initiallyExpanded = false) {
            Text(
                if (isAr) "القيمة السالبة (-) تقدّم الكلمات المتأخرة، والموجبة (+) تؤخّر الكلمات السريعة."
                else "Negative (-) speeds up late lyrics; positive (+) delays early lyrics.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF9E9EB0)
            )
            OffsetRow(
                label = (if (isAr) "الأوفست العام: " else "Global offset: ") + "$globalOffset ms",
                onMinus = { globalOffset = (globalOffset - 250L).coerceAtLeast(-5000L); store.offsetMs = globalOffset },
                onPlus = { globalOffset = (globalOffset + 250L).coerceAtMost(5000L); store.offsetMs = globalOffset },
                onReset = { globalOffset = 0L; store.offsetMs = 0L },
                isAr = isAr
            )

            Text((if (isAr) "التقديم التلقائي (Pre-send lead): " else "Pre-send lead: ") + "$leadMs ms", color = Color(0xFFE8E8F0))
            Text(
                if (isAr) "يرسل السطر لديسكورد أبكر قليلاً لتعويض تأخير الإنترنت."
                else "Sends each line slightly early to compensate for Discord latency.",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF9E9EB0)
            )
            Slider(
                value = leadMs.toFloat(),
                onValueChange = { leadMs = (it.toLong() / 50L) * 50L; store.preSendLeadMs = leadMs },
                valueRange = 0f..2000f
            )

            if (live.trackKey.isNotBlank()) {
                OffsetRow(
                    label = (if (isAr) "أوفست هذه الأغنية: " else "This song offset: ") + "$currentSongOffset ms",
                    onMinus = { store.setSongOffset(live.trackKey, currentSongOffset - 250L); songOffsetTrigger++ },
                    onPlus = { store.setSongOffset(live.trackKey, currentSongOffset + 250L); songOffsetTrigger++ },
                    onReset = { store.setSongOffset(live.trackKey, 0L); songOffsetTrigger++ },
                    isAr = isAr
                )
            }
        }

        ExpandableSection(if (isAr) "المصادر والفلاتر" else "Sources & Filters", initiallyExpanded = false) {
            ToggleRow("Spotify", spotify, subtitle = if (isAr) "التقاط الأغاني من تطبيق Spotify الرسمي." else "Detect songs from the official Spotify app.") { spotify = it; store.enableSpotify = it }
            ToggleRow(if (isAr) "YouTube Music (مع المعدّل Morphe / RVX)" else "YouTube Music (incl. Morphe / RVX)", ytMusic, subtitle = if (isAr) "يدعم النسخة الرسمية والمعدّلة." else "Supports official and patched YT Music builds.") { ytMusic = it; store.enableYoutubeMusic = it }
            ToggleRow(if (isAr) "تطبيقات الموسيقى الأخرى" else "All other music apps", allApps, subtitle = if (isAr) "مثل SoundCloud وApple Music وAnghami وغيرها." else "SoundCloud, Apple Music, Anghami, etc.") { allApps = it; store.enableAllApps = it }
            HorizontalDivider()
            ToggleRow(if (isAr) "صورة غلاف الأغنية" else "Album Cover Art", enableArt, subtitle = if (isAr) "إظهار الغلاف ببطاقة ديسكورد (iTunes / Deezer / المضمّن)." else "Show cover art on Discord (iTunes / Deezer / embedded).") { enableArt = it; store.enableAlbumArt = it }
            ToggleRow(if (isAr) "زر Listen on Spotify / YT Music" else "Show Listen button on Discord", enableBtn, subtitle = if (isAr) "يضيف زر رابط مباشر للأغنية ببطاقة ديسكورد." else "Adds a clickable track link button to your Discord card.") { enableBtn = it; store.enableListenButton = it }
            ToggleRow(if (isAr) "ترجمة / نطق تحت السطر الحالي" else "Romanization / Translation line", enableTr, subtitle = if (isAr) "يعرض نطق/ترجمة مساعدة للكلمات غير الإنجليزية." else "Shows a helper pronunciation or translation line.") { enableTr = it; store.enableTranslation = it }
            ToggleRow(if (isAr) "إخفاء الإعلانات تلقائياً" else "Hide ads automatically", hideAds, subtitle = if (isAr) "يوقف تحديث الحالة أثناء الإعلانات." else "Pauses Discord updates during audio ads.") { hideAds = it; store.hideAds = it }
            ToggleRow(if (isAr) "إخفاء الكلمات النابية الإنجليزية" else "Hide English swear words", hideSwears, subtitle = if (isAr) "يستبدل الكلمات النابية بنجوم ***." else "Masks English profanity with asterisks.") { hideSwears = it; store.hideSwearWords = it }
            ToggleRow(if (isAr) "إظهار Paused عند التوقف" else "Show 'Paused' while paused", showPaused, subtitle = if (isAr) "يعرض الحالة كموقوفة مؤقتاً بدل إخفائها." else "Keeps a paused indicator instead of clearing status.") { showPaused = it; store.showPausedStatus = it }
            ToggleRow(if (isAr) "توقيت تقريبي للكلمات العادية (Plain)" else "Auto-time plain (unsynced) lyrics", autoEstPlain, subtitle = if (isAr) "يوزع الكلمات غير المتزامنة بالتساوي على مدة الأغنية." else "Spreads unsynced lyrics evenly across track duration.") { autoEstPlain = it; store.autoEstimatePlainLyrics = it }
            HorizontalDivider()
            Text(
                if (isAr) "المتغيرات المتاحة: {lyric} • {title} • {artist} • {album}"
                else "Available variables: {lyric} • {title} • {artist} • {album}",
                style = MaterialTheme.typography.bodySmall, color = Color(0xFF9E9EB0)
            )
            OutlinedTextField(value = detailsTpl, onValueChange = { detailsTpl = it; store.detailsTemplate = it }, label = { Text(if (isAr) "قالب السطر الأول" else "Line 1 template") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = stateTpl, onValueChange = { stateTpl = it; store.stateTemplate = it }, label = { Text(if (isAr) "قالب السطر الثاني" else "Line 2 template") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = instrumental, onValueChange = { instrumental = it; store.instrumentalText = it }, label = { Text(if (isAr) "نص الفاصل الموسيقي" else "Instrumental / fallback text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = blacklist, onValueChange = { blacklist = it; store.blacklistRaw = it }, label = { Text(if (isAr) "قائمة الحظر (مفصولة بفاصلة)" else "Blacklist (comma or newline separated)") }, modifier = Modifier.fillMaxWidth())
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isAr) "النسخ الاحتياطي والاستعادة" else "Backup & Restore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                Text(
                    if (isAr) "يحفظ السجل (History) والإعدادات بملف JSON بدون حفظ توكن ديسكورد لأمانك."
                    else "Saves History & settings to a JSON file (Discord token excluded for safety).",
                    style = MaterialTheme.typography.bodySmall, color = Color(0xFFB4B4C2)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { exportBackupLauncher.launch("statusify_backup.json") },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isAr) "تصدير Backup" else "Export Backup", color = Color.White) }
                    OutlinedButton(
                        onClick = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (isAr) "استعادة Backup" else "Import Backup", color = Color.White) }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (isAr) "تحديثات التطبيق" else "App Updates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)) {
                        Text("v${UpdateChecker.CURRENT_VERSION}", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
                OutlinedButton(
                    onClick = {
                        checkingUpdate = true
                        updateMsg = ""
                        updateUrl = ""
                        uiScope.launch {
                            val res = UpdateChecker.check()
                            checkingUpdate = false
                            updateMsg = res.message
                            updateIsError = res.isError
                            updateUrl = if (res.hasUpdate) res.downloadUrl else ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (checkingUpdate) { if (isAr) "جاري الفحص..." else "Checking..." }
                        else { if (isAr) "فحص التحديثات (GitHub)" else "Check for Updates (GitHub)" },
                        color = Color.White
                    )
                }
                if (updateMsg.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when { updateUrl.isNotBlank() -> MaterialTheme.colorScheme.primary.copy(alpha = 0.20f); updateIsError -> Color(0xFF3A1A1E); else -> Color(0xFF1D2B22) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(updateMsg, style = MaterialTheme.typography.bodySmall, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp))
                    }
                }
                if (updateUrl.isNotBlank()) {
                    Button(
                        onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(updateUrl))) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (isAr) "تحميل التحديث الآن" else "Download Update", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun OffsetRow(label: String, onMinus: () -> Unit, onPlus: () -> Unit, onReset: () -> Unit, isAr: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color(0xFFE8E8F0), modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = onMinus) { Text("-", color = Color.White, fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onPlus) { Text("+", color = Color.White, fontWeight = FontWeight.Bold) }
            TextButton(onClick = onReset) { Text(if (isAr) "تصفير" else "Reset", color = Color(0xFFB4B4C2)) }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, subtitle: String = "", onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, color = Color(0xFFE8E8F0))
            if (subtitle.isNotBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFF9E9EB0))
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LyricsSearchDialog(
    initialQuery: String, lrclib: LrclibClient, onDismiss: () -> Unit,
    onSelect: (LyricsSearchCandidate) -> Unit, onClearPin: () -> Unit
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
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Artist & title") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(onClick = {
                        searching = true
                        scope.launch { results = lrclib.searchCandidates(query); searching = false }
                    }) { Text("Go", color = Color.White) }
                }
                if (searching) Text("Searching LRCLIB...")
                else LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(results) { item ->
                        TextButton(onClick = { onSelect(item) }, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val badgeTxt = when {
                                    item.syncedLyrics.isNotBlank() -> "Synced"
                                    item.instrumental -> "Inst"
                                    else -> "Plain"
                                }
                                val badgeColor = when {
                                    item.syncedLyrics.isNotBlank() -> Color(0xFF3BA55D)
                                    item.instrumental -> Color(0xFFFAA61A)
                                    else -> Color(0xFF80848E)
                                }
                                Text(badgeTxt, color = badgeColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text("${item.trackName} — ${item.artistName} (${item.durationSec}s)", maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClearPin) { Text("Reset Pin") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun SetupCheckRow(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            Icons.Rounded.CheckCircle, null,
            tint = if (done) Color(0xFF3BA55D) else Color(0xFF555763),
            modifier = Modifier.size(18.dp)
        )
        Text(label, color = if (done) Color.White else Color(0xFFB4B4C2), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ExpandableSection(title: String, initiallyExpanded: Boolean = true, content: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF15151D)), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = Color(0xFFB4B4C2))
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun LyricCardStyleDialog(
    isAr: Boolean,
    storyFormat: Boolean,
    bgMode: String,
    onFormatChange: (Boolean) -> Unit,
    onBgChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onShare: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isAr) "تصميم بطاقة الكلمات" else "Lyric Card Style") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (isAr) "المقاس:" else "Format:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!storyFormat) Button(onClick = { onFormatChange(false) }, modifier = Modifier.weight(1f)) { Text("1:1 Post", color = Color.White) }
                    else OutlinedButton(onClick = { onFormatChange(false) }, modifier = Modifier.weight(1f)) { Text("1:1 Post", color = Color.White) }
                    if (storyFormat) Button(onClick = { onFormatChange(true) }, modifier = Modifier.weight(1f)) { Text("9:16 Story", color = Color.White) }
                    else OutlinedButton(onClick = { onFormatChange(true) }, modifier = Modifier.weight(1f)) { Text("9:16 Story", color = Color.White) }
                }
                Text(if (isAr) "لون الخلفية:" else "Background:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("cover" to (if (isAr) "الغلاف" else "Cover"), "amoled" to "AMOLED", "crimson" to (if (isAr) "أحمر" else "Crimson")).forEach { (k, lbl) ->
                        if (bgMode == k) Button(onClick = { onBgChange(k) }, modifier = Modifier.weight(1f)) { Text(lbl, color = Color.White, style = MaterialTheme.typography.labelSmall) }
                        else OutlinedButton(onClick = { onBgChange(k) }, modifier = Modifier.weight(1f)) { Text(lbl, color = Color.White, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = onShare) { Text(if (isAr) "مشاركة" else "Share", color = Color.White) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (isAr) "إلغاء" else "Cancel") } }
    )
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}
