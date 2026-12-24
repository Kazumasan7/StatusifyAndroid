package com.statusify.android

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Android requires an enabled NotificationListenerService component
 * in order for MediaSessionManager.getActiveSessions(...) to return
 * active media controllers for Spotify and YouTube Music.
 */
class MediaListenerService : NotificationListenerService() {
    companion object {
        fun componentName(context: Context): ComponentName =
            ComponentName(context, MediaListenerService::class.java)

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ).orEmpty()
            return flat.contains(componentName(context).flattenToString())
        }
    }
}
