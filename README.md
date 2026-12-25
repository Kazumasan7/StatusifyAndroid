# Statusify Android

An Android port inspired by [KurepaBoss/Statusify](https://github.com/KurepaBoss/Statusify) that displays real-time synced **Spotify**, **YouTube Music** (including **Morphe / ReVanced / RVX** builds), and other music app lyrics as your **Discord `Listening` Rich Presence** status.

---

## Features (v4.3.2)

### Playback & Lyrics
- **Multi-App Support:** Spotify, YouTube Music (official, Morphe Manager, ReVanced, RVX), SoundCloud, Apple Music, Anghami, Deezer, Tidal, Samsung Music, Poweramp, VLC, AIMP, Musicolet, and any media player exposing active track metadata.
- **Smart Title Cleaner:** Automatically strips YouTube Music tags like `(Official Video)`, `(Lyrics)`, `[HD]`, and `- Topic` before querying lyrics and cover art.
- **Multi-Source Lyrics:** Fetches synced `.lrc` lyrics from **LRCLIB** with **lyrics.ovh** and plain-lyrics fallback, disk caching, and manual **Search & Pin** with `Synced` / `Inst` / `Plain` badges.
- **Auto-Timed Plain Lyrics:** Optional automatic timing estimation spreads unsynced plain lyrics evenly across track duration so Discord keeps displaying lyrics instead of `♪ Instrumental ♪`.
- **Precision Timing:** Global offset (`-5000 ms` to `+5000 ms`), per-song offset (with `Reset`), and `Pre-send lead` slider (`0–2000 ms`).
- **Ad & Content Filtering:** Automatic Arabic/English ad hiding, optional English swear-word masking, custom blacklist, and one-tap **Block Song** from the Playing screen.
- **Spotify Free Skip-Limit Guard:** Prevents frozen/bogus `0:00` paused states when Spotify Free skip limits are exhausted.

### Discord Integration & Security
- **Built-in Discord Login (WebView):** Automatic token capture with full cookie/WebStorage wipe on login and logout for easy account switching.
- **Android Keystore Encryption:** Encrypts your Discord token locally using `AES/GCM` (with show/hide toggle and manual paste option).
- **Rich Presence Customization:** `Listening` status with live progress bar (drift-synced), `Listen on Spotify / YT Music` button, custom line templates (`{lyric}`, `{title}`, `{artist}`, `{album}`), and multiple **App Profiles** (saved Application IDs with tap-to-apply and long-press/`×` delete).
- **Album Cover Art Pipeline:** Fetches high-res artwork from **iTunes**, falls back to **Deezer API**, and supports embedded `MediaMetadata` cover upload for Discord external assets.
- **Quick Display Modes:** Switch instantly between **Lyrics**, **Title**, and **Hidden** from the Playing screen without stopping the service.
- **Rate-Limit Protection:** Sliding-window limiter matching Discord Gateway opcode `3` limits (5 updates / 20s) with `afk: true` so mobile push notifications stay active.

### Interface & Extras
- **Modern Dark UI:** 4-tab navigation (`Playing`, `Lyrics`, `History`, `Settings`), mini player, realistic live Discord preview card, and **Theme Picker** (`Dynamic` from cover art, `Crimson`, `Spotify`, `AMOLED`).
- **Full Arabic & English (RTL/LTR):** Instant language switching inside Settings.
- **Home Screen Widget & Quick Settings Tile:** Monitor current track/lyric and toggle sync directly from your home screen or notification shade.
- **Floating Lyrics Overlay:** Draggable bubble with adjustable font size, background opacity, and position lock.
- **Share Lyric Cards:** Export lyrics as `1:1 Post` or `9:16 Story` PNG cards with `Cover`, `AMOLED`, or `Crimson` backgrounds.
- **History & Stats:** Plays, minutes, Top 5 Artists, source filters (`All` / `Spotify` / `YT Music` / `Other`), and long-press delete for individual entries.
- **Backup & Restore:** Export/import History and non-secret settings as a JSON file (Discord token is excluded for safety).
- **Sleep Timer, Haptics & Update Checker:** Auto-pause sync after `15 / 30 / 60 min`, subtle haptic feedback toggle, and GitHub Releases update checker.

---

## Install & Setup

1. Download the latest **`Statusify Android.apk`** from the [**Releases**](../../releases) page and install it.
2. On Android 13+, if **Notification Access** is blocked for a sideloaded app:
   - Open **App Info → Statusify Android → ⋮ (top right) → Allow restricted settings**.
   - Return to the app and enable **Statusify Media Reader** under Notification Access.
3. Set Battery usage for **Statusify Android** to **Unrestricted** so Android does not kill the background sync loop.
4. *(Optional but recommended)* Create an app in the [Discord Developer Portal](https://discord.com/developers/applications) and paste its **Application ID** in Settings to enable album cover art and the `Listen on` button.
5. Sign in via **Login with Discord (Auto Token)** (or paste your token manually), then tap **Start Sync**.

---

## Build from Source

### Option A: GitHub Actions (No PC Required)
This repository includes `.github/workflows/build-apk.yml` to build **`Statusify Android.apk`** in the cloud automatically on every push to `main` or via manual workflow dispatch.

To produce **permanently signed Release APKs** (allowing seamless in-place `Update` installs without uninstalling):
1. Generate a keystore locally or in GitHub Codespaces:
   ```bash
   keytool -genkeypair -v -keystore ~/release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias statusify -storepass YOUR_PASSWORD -keypass YOUR_PASSWORD -dname "CN=StatusifyAndroid"
   base64 -w 0 ~/release.jks > ~/release_b64.txt
   ```
2. Add these 4 repository secrets under **Settings → Secrets and variables → Actions**:
   - `KEYSTORE_BASE64` — contents of `release_b64.txt`
   - `KEYSTORE_PASSWORD` — your keystore password
   - `KEY_ALIAS` — `statusify`
   - `KEY_PASSWORD` — your key password
3. Delete the temporary `release_b64.txt` file after saving the secret. Keep `release.jks` backed up privately—**never commit it to the repo**.

If those secrets are not configured, the workflow gracefully falls back to building a Debug APK.

### Option B: Android Studio
1. Open this folder in **Android Studio** (Koala / Ladybug or newer).
2. Let Gradle sync (JDK 17, Android SDK 35).
3. Build or run directly on your Android device (Android 8.0+ / `minSdk 26`).

---

## How It Works
- **`MediaSessionManager` + `NotificationListenerService`** read live track metadata, cover art, and playback position from supported music apps.
- **`LRCLIB`** & **`lyrics.ovh`** provide lyrics with zero API keys required.
- **`Discord Gateway WebSocket`** (`wss://gateway.discord.gg/?v=10&encoding=json`) sends `Listening` presence updates (`op 3`) and resolves album cover URLs via `external-assets`.

---

## Credits
- Created & maintained by [Kazumasan7](https://github.com/Kazumasan7).
- Inspired by [KurepaBoss/Statusify](https://github.com/KurepaBoss/Statusify).
- Lyrics powered by [LRCLIB](https://lrclib.net/) and [lyrics.ovh](https://lyrics.ovh/).

## Disclaimer
Discord does not provide an official mobile Rich Presence API for arbitrary third-party apps. Connecting to the Discord Gateway with a user token violates Discord's Terms of Service. This project is provided for educational and personal use—**use at your own risk** and never share your token.
