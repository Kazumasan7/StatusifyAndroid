package com.statusify.android

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch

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
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StatusifyScreen(
                        store = store,
                        openNotificationAccess = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        startService = {
                            ContextCompat.startForegroundService(
                                this,
                                Intent(this, StatusifyService::class.java)
                            )
                        },
                        stopService = {
                            stopService(Intent(this, StatusifyService::class.java))
                        },
                        togglePause = {
                            startService(
                                Intent(this, StatusifyService::class.java)
                                    .setAction(StatusifyService.ACTION_TOGGLE_PAUSE)
                            )
                        },
                        reloadLyrics = {
                            startService(
                                Intent(this, StatusifyService::class.java)
                                    .setAction(StatusifyService.ACTION_RELOAD_LYRICS)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusifyScreen(
    store: SettingsStore,
    openNotificationAccess: () -> Unit,
    startService: () -> Unit,
    stopService: () -> Unit,
    togglePause: () -> Unit,
    reloadLyrics: () -> Unit
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val lrclib = remember { LrclibClient(ctx.applicationContext) }
    val live by StatusifyService.status.collectAsState()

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

    var token by remember { mutableStateOf(store.discordToken) }
    var appId by remember { mutableStateOf(store.applicationId) }
    var profiles by remember { mutableStateOf(store.getProfiles()) }
    var newProfileName by remember { mutableStateOf("") }

    var spotify by remember { mutableStateOf(store.enableSpotify) }
    var ytMusic by remember { mutableStateOf(store.enableYoutubeMusic) }
    var enableArt by remember { mutableStateOf(store.enableAlbumArt) }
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

    var showSearchDialog by remember { mutableStateOf(false) }

    if (showSearchDialog) {
        LyricsSearchDialog(
            initialQuery = "${live.trackArtist} ${live.trackTitle}".trim(),
            lrclib = lrclib,
            onDismiss = { showSearchDialog = false },
            onSelect = { candidate ->
                if (live.trackKey.isNotBlank()) {
                    lrclib.pinLyrics(live.trackKey, candidate)
                    reloadLyrics()
                }
                showSearchDialog = false
            },
            onClearPin = {
                if (live.trackKey.isNotBlank()) {
                    lrclib.clearPin(live.trackKey)
                    reloadLyrics()
                }
                showSearchDialog = false
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Statusify Android v2.0",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Real-time Spotify & YouTube Music lyrics on Discord.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Live status card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Status: ${live.discordState}", fontWeight = FontWeight.SemiBold)
                if (live.trackTitle.isNotBlank()) {
                    Text("${live.sourceApp}: ${live.trackTitle} — ${live.trackArtist}")
                }
                if (live.currentLyric.isNotBlank()) {
                    Text(
                        text = live.currentLyric,
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                if (live.running) {
                    Text(
                        text = "Lyrics: ${live.lyricsSource.ifBlank { "-" }} | Cover: ${if (live.hasCoverArt) "ON" else "OFF"} | Rate-skipped: ${live.rateLimitedCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (live.trackKey.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showSearchDialog = true }) {
                            Text("Wrong lyrics? Search")
                        }
                    }
                }
            }
        }

        // Controls
        OutlinedButton(onClick = openNotificationAccess, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (hasAccess) "Notification Access: Enabled"
                else "Grant Notification Access (Required)"
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = startService,
                enabled = !live.running && token.isNotBlank() && hasAccess,
                modifier = Modifier.weight(1f)
            ) { Text("Start") }
            OutlinedButton(
                onClick = togglePause,
                enabled = live.running,
                modifier = Modifier.weight(1f)
            ) { Text(if (live.syncPaused) "Resume" else "Pause") }
            OutlinedButton(
                onClick = stopService,
                enabled = live.running,
                modifier = Modifier.weight(1f)
            ) { Text("Stop") }
        }

        HorizontalDivider()
        Text("Discord Connection & Profiles", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        OutlinedTextField(
            value = appId,
            onValueChange = { appId = it; store.applicationId = it },
            label = { Text("Discord Application ID (needed for album cover)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            }) { Text("Save") }
        }

        if (profiles.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                profiles.forEach { p ->
                    OutlinedButton(onClick = {
                        appId = p.appId
                        store.applicationId = p.appId
                    }) { Text(p.name) }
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
            text = "Warning: Using a user token violates Discord's ToS. Use at your own risk.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )

        HorizontalDivider()
        Text("Timing & Sync", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        OffsetRow("Global offset: ${globalOffset} ms",
            onMinus = { globalOffset = (globalOffset - 250L).coerceAtLeast(-5000L); store.offsetMs = globalOffset },
            onPlus = { globalOffset = (globalOffset + 250L).coerceAtMost(5000L); store.offsetMs = globalOffset }
        )

        OffsetRow("Pre-send lead: ${leadMs} ms",
            onMinus = { leadMs = (leadMs - 100L).coerceAtLeast(0L); store.preSendLeadMs = leadMs },
            onPlus = { leadMs = (leadMs + 100L).coerceAtMost(1500L); store.preSendLeadMs = leadMs }
        )

        if (live.trackKey.isNotBlank()) {
            OffsetRow("This song offset: ${currentSongOffset} ms",
                onMinus = {
                    val v = (currentSongOffset - 250L).coerceAtLeast(-5000L)
                    store.setSongOffset(live.trackKey, v)
                    songOffsetTrigger++
                },
                onPlus = {
                    val v = (currentSongOffset + 250L).coerceAtMost(5000L)
                    store.setSongOffset(live.trackKey, v)
                    songOffsetTrigger++
                }
            )
        }

        HorizontalDivider()
        Text("Sources & Display", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        ToggleRow("Spotify", spotify) { spotify = it; store.enableSpotify = it }
        ToggleRow("YouTube Music", ytMusic) { ytMusic = it; store.enableYoutubeMusic = it }
        ToggleRow("Album Cover Art (needs App ID)", enableArt) { enableArt = it; store.enableAlbumArt = it }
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
            label = { Text("Instrumental break text") },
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
        Text(label, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onMinus) { Text("-") }
            OutlinedButton(onClick = onPlus) { Text("+") }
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
        Text(label, modifier = Modifier.weight(1f))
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
                if (searching) {
                    Text("Searching LRCLIB...")
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(results) { item ->
                            TextButton(
                                onClick = { onSelect(item) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${item.trackName} — ${item.artistName} (${item.durationSec}s)")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onClearPin) { Text("Reset Pin") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
