package com.statusify.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews

class StatusifyWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val live = StatusifyService.status.value
        for (id in appWidgetIds) {
            updateOne(context, appWidgetManager, id, live)
        }
    }

    companion object {
        fun updateAll(context: Context, live: LiveStatus) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(context)
                val ids = mgr.getAppWidgetIds(ComponentName(context, StatusifyWidgetProvider::class.java))
                for (id in ids) {
                    updateOne(context, mgr, id, live)
                }
            }
        }

        private fun updateOne(context: Context, mgr: AppWidgetManager, widgetId: Int, live: LiveStatus) {
            val views = RemoteViews(context.packageName, R.layout.statusify_widget)
            views.setTextViewText(R.id.widget_title, live.trackTitle.ifBlank { "Statusify Android" })
            views.setTextViewText(
                R.id.widget_lyric,
                when {
                    !live.running -> "Sync stopped"
                    live.syncPaused -> "Sync paused"
                    live.currentLyric.isNotBlank() -> live.currentLyric
                    else -> live.trackArtist.ifBlank { "Listening..." }
                }
            )
            views.setTextViewText(
                R.id.widget_toggle_btn,
                when {
                    !live.running -> "Start"
                    live.syncPaused -> "Resume"
                    else -> "Pause"
                }
            )
            if (live.coverBitmap != null) {
                views.setImageViewBitmap(R.id.widget_cover, live.coverBitmap)
            } else {
                views.setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
            }

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

            val openIntent = Intent(context, MainActivity::class.java)
            val openPi = PendingIntent.getActivity(context, 10, openIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            val toggleIntent = Intent(context, StatusifyService::class.java).apply {
                action = if (live.running) StatusifyService.ACTION_TOGGLE_PAUSE else null
            }
            val togglePi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(context, 11, toggleIntent, flags)
            } else {
                PendingIntent.getService(context, 11, toggleIntent, flags)
            }
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePi)

            mgr.updateAppWidget(widgetId, views)
        }
    }
}
