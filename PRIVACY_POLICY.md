# Melos Privacy Policy

Last updated: November 2026

## 1. Our Core Principle: Zero Telemetry

Melos is designed from the ground up as a **privacy-first** application. We believe your listening habits, playlists, and personal audio files belong solely to you.

## 2. Information We Do NOT Collect

- We do **NOT** require an account, email address, or phone number.
- We do **NOT** track, log, or transmit your listening history.
- We do **NOT** collect analytics, behavioral data, or telemetry.
- We do **NOT** integrate advertising SDKs, tracking pixels, or data brokers.
- We do **NOT** sell, rent, or monetize your information in any way.

## 3. Data Stored Locally On Your Device

All application data is persisted exclusively in local SQLite database files and encrypted DataStore files on your device:
- **Local Track Metadata:** Titles, artist names, album titles, and artwork paths indexed from your device storage.
- **Playlists:** Custom playlist definitions and track ordering created by you.
- **Playback State:** Last played track position to enable resume functionality.
- **User Preferences:** Dark theme selection, equalizer presets, and audio settings.

You can completely remove all data at any time by clearing the application storage in your Android system settings.

## 4. Permissions Requested & Why

Melos requests only the minimum permissions required to play audio:
- `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`: Needed to scan and index user-owned audio files on local storage.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MEDIA_PLAYBACK`: Required by Android to keep playback active when the screen is locked or another app is open.
- `POST_NOTIFICATIONS`: Required on Android 13+ to display media player controls (Play, Pause, Skip) in the notification shade.
- `INTERNET`: Required solely for lawful internet radio streams and authorized public-domain audio downloads.

## 5. Contact & Open Source Auditing

Because Melos is open source, anyone can audit our codebase to verify that no tracking or data transmission occurs.
Source repository: [https://github.com/melos-music/melos](https://github.com/melos-music/melos)
