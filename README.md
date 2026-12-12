# Melos Music Player

Melos is an offline-first, privacy-focused Android music player built in **Kotlin**, **Jetpack Compose**, **Media3 (ExoPlayer)**, and **Room**, licensed under the **Apache-2.0 License**.

## Core Capabilities

- **Local Audio Library & Hi-Res Playback**: Indexes device audio via `MediaStore` with Media3 gapless playback, crossfade, A-B repeat, variable speed/pitch control, sleep timer, and hardware multi-band equalizer + Bass Boost + Virtualizer + ReplayGain normalization.
- **Online Streaming, Discovery & Offline Downloads**: Clean-room InnerTube client for searching songs, albums, artists, and playlists; artist and album detail views; autocomplete suggestions & search history; auto-pick queue continuation; and offline track/batch playlist downloads with Wi-Fi-only guardrails.
- **Synced & Plain Lyrics**: Prioritizes local sidecar `.lrc` files and Room-cached lyrics, then queries LRCLIB (time-synced LRC + plain lyrics) with concurrent plain-text fallbacks (`lyrics.ovh`, `paroles.net`, `lyricsmania.com`) and interactive tap-to-seek scrolling.
- **SponsorBlock Integration**: Optionally skips non-music intervals (sponsors, intros, outros, self-promotions, non-music sections) on online tracks using `sponsor.ajay.app` with local segment caching for offline downloads.
- **Playlist Power Features**: Organize playlists into folders, pin up to 5 playlists to Home, sort/search inside playlists, import Spotify Exportify `.csv` playlists, share/import compact `melos://playlist/...` codes, and import public playlist URLs.
- **Time Machine & Wrapped**: On-device monthly listening statistics (qualifying after 30s or half-duration for tracks under 60s), monthly top-track recaps, annual 7-card Wrapped story viewer, and PNG summary card sharing.
- **Curated Radio & Custom Stations**: 25+ curated public & global radio stations with genre/tag filters and support for adding custom stream URLs.
- **Backup & Encrypted Local Wi-Fi Sync**: Export/restore full JSON library + stats + preferences backups via Android SAF, or sync directly across devices on the same Wi-Fi LAN using UDP discovery, 6-digit SRP-6a PIN pairing, GZIP + AES-256-GCM transport encryption, and Lamport-clock CRDT merging.

## Tech Stack

- **UI**: Jetpack Compose + Material 3 OLED Black / Neon Cyan design system + Coil + Navigation Compose
- **Audio & Media**: AndroidX Media3 (`ExoPlayer`, `MediaLibraryService`, `OkHttpDataSource`, `ResolvingDataSource`) + `AudioEffect` (`Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`)
- **Persistence**: Room v2 SQLite (`MelosDatabase`) + DataStore Preferences
- **Networking**: OkHttp3 + InnerTube JSON parser + LRCLIB / fallback lyrics + SponsorBlock API
- **Language & Build**: Kotlin 2.x, JDK 17+, Gradle 8.11.1

## Building & Testing

Set `JAVA_HOME` to JDK 17+ (e.g., Android Studio JBR or Adoptium 17) and run:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug --console=plain
```

## License

Licensed under the [Apache License 2.0](LICENSE).
