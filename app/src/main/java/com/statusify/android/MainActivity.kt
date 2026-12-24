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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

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
                        hasNotificationAccess = { MediaListenerService.isEnabled(this) },
                        openNotificationAccess = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        startService = {
                            val i = Intent(this, StatusifyService::class.java)
                            ContextCompat.startForegroundService(this, i)
                        },
                        stopService = {
                            stopService(Intent(this, StatusifyService::class.java))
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
    hasNotificationAccess: () -> Boolean,
    openNotificationAccess: () -> Unit,
    startService: () -> Unit,
    stopService: () -> Unit
) {
    val live by StatusifyService.status.collectAsState()

    var token by remember { mutableStateOf(store.discordToken) }
    var appId by remember { mutableStateOf(store.applicationId) }
    var spotify by remember { mutableStateOf(store.enableSpotify) }
    var ytMusic by remember { mutableStateOf(store.enableYoutubeMusic) }
    var hideSwears by remember { mutableStateOf(store.hideSwearWords) }
    var showPaused by remember { mutableStateOf(store.showPausedStatus) }
    var instrumental by remember { mutableStateOf(store.instrumentalText) }
    var offsetMs by remember { mutableLongStateOf(store.offsetMs) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Statusify Android",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Real-time Spotify & YouTube Music lyrics on Discord Rich Presence.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            ),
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
            }
        }

        OutlinedTextField(
            value = appId,
            onValueChange = {
                appId = it
                store.applicationId = it
            },
            label = { Text("Discord Application ID (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = token,
            onValueChange = {
                token = it
                store.discordToken = it
            },
            label = { Text("Discord Token") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text(
            text = "Warning: Using a Discord user token with a third-party Gateway client violates Discord's ToS. Use at your own risk.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )

        ToggleRow("Spotify", spotify) {
            spotify = it
            store.enableSpotify = it
        }
        ToggleRow("YouTube Music", ytMusic) {
            ytMusic = it
            store.enableYoutubeMusic = it
        }
        ToggleRow("Hide English swear words", hideSwears) {
            hideSwears = it
            store.hideSwearWords = it
        }
        ToggleRow("Show 'Paused' while paused", showPaused) {
            showPaused = it
            store.showPausedStatus = it
        }

        OutlinedTextField(
            value = instrumental,
            onValueChange = {
                instrumental = it
                store.instrumentalText = it
            },
            label = { Text("Instrumental break text") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Lyric offset: ${offsetMs} ms")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    offsetMs = (offsetMs - 250L).coerceAtLeast(-5000L)
                    store.offsetMs = offsetMs
                }) { Text("-250ms") }
                OutlinedButton(onClick = {
                    offsetMs = (offsetMs + 250L).coerceAtMost(5000L)
                    store.offsetMs = offsetMs
                }) { Text("+250ms") }
            }
        }

        OutlinedButton(
            onClick = openNotificationAccess,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (hasNotificationAccess()) "Notification Access: Enabled"
                else "Grant Notification Access (Required)"
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = startService,
                enabled = !live.running && token.isNotBlank() && hasNotificationAccess(),
                modifier = Modifier.weight(1f)
            ) {
                Text("Start Sync")
            }
            OutlinedButton(
                onClick = stopService,
                enabled = live.running,
                modifier = Modifier.weight(1f)
            ) {
                Text("Stop")
            }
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
        Text(label)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
