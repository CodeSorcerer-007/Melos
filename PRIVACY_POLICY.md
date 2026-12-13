<p align="left">
  <img src="docs/branding/melos-icon.png" alt="Melos Purple Wave" width="48" align="absmiddle" />
  <strong>&nbsp; Melos Privacy Policy</strong>
</p>

# Melos Privacy Policy

Last updated: December 2026

## 1. Our Core Principle: Zero Analytics & Zero Accounts

Melos is built as a **privacy-first**, offline-capable Android music player under the **Apache-2.0 License**. Your library, listening statistics, playlists, and personal audio files remain under your control on your device.

## 2. Information We Do NOT Collect

- We do **NOT** require an account, login, email address, or phone number.
- We do **NOT** run central servers, analytics SDKs, advertising SDKs, or telemetry pipelines.
- We do **NOT** upload your listening history, Time Machine recaps, or Wrapped summaries to any cloud backend.
- We do **NOT** allow Android Auto Backup or device-to-device data extraction to export your Room database, preferences, or LAN sync keys (`android:allowBackup="false"` and explicit [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml)).

## 3. Data Stored Locally On Your Device

Application data is persisted locally in Android Room SQLite databases and Jetpack DataStore preferences:
- **Media Library & Metadata:** Track metadata from device storage (`MediaStore`), open catalogs, downloaded tracks, and playlists/folders created or imported by you.
- **Search History & Lyrics Cache:** Recent search queries and cached `.lrc`/plain lyrics so offline viewing works quickly.
- **Listening Statistics:** Local monthly minutes and per-song play counts (recorded only once playback becomes ready and crosses listening thresholds) used solely for your on-device Time Machine and Wrapped views. You can disable this toggle in Settings at any time.
- **Sync Keys:** Device pairing secrets (`SRP-6a` with short-lived pairing windows and `HKDF-SHA256` derived AES-256-GCM keys) stored only when you explicitly pair two of your devices over local Wi-Fi.

## 4. Direct Third-Party & Local Network Requests

All global cleartext traffic is blocked by [network_security_config.xml](app/src/main/res/xml/network_security_config.xml). Optional online features communicate directly from your device (without any Melos proxy or tracking) and are suppressed app-wide when **Offline Mode** is enabled:
- **Streaming & Metadata Lookups:** Direct queries to public YouTube / InnerTube endpoints when searching, browsing artists/albums, or streaming audio. Internal WebView cipher helpers explicitly disable local file and content URI access.
- **Lyrics Lookups:** Direct queries to LRCLIB (`lrclib.net`) and public fallback lyric providers (`lyrics.ovh`, `paroles.net`, `lyricsmania.com`).
- **SponsorBlock:** Segment queries to `sponsor.ajay.app` using public video IDs when SponsorBlock skipping is enabled.
- **Internet Radio:** Direct connections to curated public stations or user-added `HTTPS` radio stream URLs.
- **Local Wi-Fi Sync:** Optional peer-to-peer LAN UDP discovery (`45454`) and encrypted TCP exchange initiated only after explicit user consent (`Allow New Device Pairing (2 min)`) and restricted strictly to private RFC1918, loopback, or link-local LAN addresses.

## 5. Permissions Requested & Why

- `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`: Index user-owned audio files on local device storage.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_MEDIA_PLAYBACK`: Keep audio playback running reliably when the screen is off or backgrounded via the non-exported `MelosMediaLibraryService`.
- `POST_NOTIFICATIONS`: Display media notification controls on Android 13+.
- `INTERNET` / `ACCESS_NETWORK_STATE`: Play online streams, radio stations, lyrics, and enforce Wi-Fi-only download preferences.
- `ACCESS_WIFI_STATE` / `CHANGE_WIFI_MULTICAST_STATE`: Used only for user-enabled Local Wi-Fi Sync peer discovery.

## 6. Open Source Transparency

Melos is open source under the Apache-2.0 License, allowing anyone to audit all network requests and storage logic directly in the repository.
