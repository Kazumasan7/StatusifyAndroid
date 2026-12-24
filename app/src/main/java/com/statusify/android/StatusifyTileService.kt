package com.statusify.android

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

class StatusifyTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val live = StatusifyService.status.value
        if (live.running) {
            val intent = Intent(this, StatusifyService::class.java).apply {
                action = StatusifyService.ACTION_TOGGLE_PAUSE
            }
            startService(intent)
        } else {
            val store = SettingsStore(this)
            if (store.discordToken.isNotBlank() && MediaListenerService.isEnabled(this)) {
                val intent = Intent(this, StatusifyService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    startForegroundService(intent)
                } else {
                    startService(intent)
                }
            } else {
                val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivityAndCollapse(open)
            }
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val live = StatusifyService.status.value
        val active = live.running && !live.syncPaused
        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Statusify"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !live.running -> "Off"
                live.syncPaused -> "Paused"
                else -> "Syncing"
            }
        }
        tile.updateTile()
    }
}
