# Statusify Android

An Android port of the core idea behind [KurepaBoss/Statusify](https://github.com/KurepaBoss/Statusify): showing real-time synced **Spotify** and **YouTube Music** lyrics as your Discord `Listening` Rich Presence status.

## Why desktop Statusify doesn't work on Android
- Desktop Statusify injects a Spicetify bridge into Spotify and sends updates over Discord's local IPC pipe (`discord-ipc-N`).
- Android has no Spicetify and no local Discord IPC pipe.
- This project replaces those two pieces with:
  1. `MediaSessionManager` + `NotificationListenerService` to read playback state, track metadata, and live position from Spotify (`com.spotify.music`) and YouTube Music (`com.google.android.apps.youtube.music`).
  2. **LRCLIB** (`https://lrclib.net/api/get` with `/api/search` fallback) for synced `.lrc` lyrics — no API key required.
  3. **Discord Gateway WebSocket** (`wss://gateway.discord.gg/?v=10&encoding=json`) opcode `3` with a 5-updates-per-20s sliding-window rate limiter matching Statusify's design.

## Features included
- Spotify & YouTube Music toggles
- Synced LRC parsing with in-memory track cache
- Global lyric timing offset (`-5000 ms` to `+5000 ms` in `250 ms` steps)
- Optional English swear-word masking (inspired by Statusify v3.4.0)
- Customizable instrumental break text & optional `Paused` status
- Foreground service with persistent notification and `afk: true` so Discord mobile push notifications stay active

## Build & Install
1. Open the extracted `StatusifyAndroid` folder in **Android Studio** (Koala / Ladybug or newer).
2. Let Gradle sync (JDK 17, Android SDK 35).
3. Connect your Android phone with USB Debugging enabled and click **Run** (or **Build → Build APK(s)** and install the APK).
4. On Android 13+, if **Notification Access** is greyed out for a sideloaded app:
   - Open **App Info → Statusify Android → ⋮ (top right) → Allow restricted settings**.
   - Return to **Grant Notification Access** and enable *Statusify Media Reader*.
5. Set battery usage for *Statusify Android* to **Unrestricted** so Android doesn't kill the sync loop in the background.
6. Optional: Create an app at the Discord Developer Portal and paste its **Application ID** into the app.
7. Enter your Discord token, tap **Start Sync**, and play a song on Spotify or YouTube Music.

## Disclaimer
Discord does not provide an official mobile Rich Presence API for arbitrary user apps. Connecting to the Discord Gateway using a user token is against Discord's Terms of Service—the same caveat used by existing Android RPC apps like Kizzy. Use at your own risk.
