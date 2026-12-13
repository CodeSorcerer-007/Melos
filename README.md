<p align="center">
  <img src="docs/branding/melos-banner.png" alt="Melos Purple Wave Logo" width="680" />
</p>

<h1 align="center">Melos Music Player</h1>

<p align="center">
  <strong>Offline-first, zero-telemetry Android music player built with Kotlin, Jetpack Compose, Media3, and Room.</strong>
</p>

<p align="center">
  <a href="https://github.com/CodeSorcerer-007/Melos/releases/download/v1.0.1/Melos-v1.0.1-release.apk"><img src="https://img.shields.io/badge/Download-Release%20APK%20(v1.0.1%20%E2%80%A2%203.15%20MB)-7631F6?style=for-the-badge&logo=android&logoColor=white" alt="Download Melos Release APK" /></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026--35)-7631F6?style=flat-square&logo=android&logoColor=white" alt="Android API 26-35" />
  <img src="https://img.shields.io/badge/Kotlin-2.x-8A3FF9?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.x" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-AC71FB?style=flat-square" alt="Jetpack Compose Material 3" />
  <img src="https://img.shields.io/badge/Media3-ExoPlayer-6422D8?style=flat-square" alt="Media3 ExoPlayer" />
  <img src="https://img.shields.io/badge/License-Apache--2.0-blue?style=flat-square" alt="Apache-2.0 License" />
</p>

---

Melos delivers local lossless/Hi-Res audio playback, online catalog streaming, synced LRCLIB lyrics, SponsorBlock segment skipping, hardware DSP effects, annual Wrapped recaps, and encrypted LAN sync—with **zero user accounts, zero tracking SDKs, and full Offline Mode isolation**.

## Feature Reel (`/brag`)

<p align="center">
  <a href="docs/demo/brag.mp4">
    <img src="docs/demo/brag.gif" alt="Melos Purple Wave Feature Reel (Auto-playing GIF)" width="760" />
  </a>
  <br/>
  <sub>Auto-playing preview &bull; <a href="docs/demo/brag.mp4"><strong>Watch full 1080p MP4 with audio (<code>docs/demo/brag.mp4</code>)</strong></a></sub>
</p>

## Real Device Screenshots

Captured directly via ADB on a physical **Google Pixel 3a XL (Android 12)** running Melos in **Pure OLED Black** and **Purple Wave Light** themes:

<table>
  <tr>
    <td align="center">
      <img src="docs/screenshots/home.png" alt="Melos Home Screen" width="210" /><br/>
      <sub><strong>Home & Discovery</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/now-playing.png" alt="Melos Now Playing Screen" width="210" /><br/>
      <sub><strong>Now Playing & SponsorBlock</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/lyrics.png" alt="Melos Synced Lyrics" width="210" /><br/>
      <sub><strong>Synced Lyrics (LRCLIB)</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/equalizer.png" alt="Melos 5-Band Equalizer" width="210" /><br/>
      <sub><strong>Hardware 5-Band EQ & DSP</strong></sub>
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="docs/screenshots/library.png" alt="Melos Local Library" width="210" /><br/>
      <sub><strong>Local Audio Library</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/radio.png" alt="Melos Internet Radio" width="210" /><br/>
      <sub><strong>25+ Curated Radio Stations</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/local-sync.png" alt="Melos Encrypted Local Wi-Fi Sync" width="210" /><br/>
      <sub><strong>SRP-6a Encrypted Wi-Fi Sync</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/wrapped.png" alt="Melos Wrapped Story" width="210" /><br/>
      <sub><strong>Time Machine & Wrapped</strong></sub>
    </td>
  </tr>
</table>

<details>
<summary>More screenshots: Time Machine &amp; WCAG-Compliant Purple Wave Light Theme</summary>
<br/>
<table>
  <tr>
    <td align="center">
      <img src="docs/screenshots/time-machine.png" alt="Melos Time Machine Monthly Recap" width="240" /><br/>
      <sub><strong>Time Machine Monthly Recap</strong></sub>
    </td>
    <td align="center">
      <img src="docs/screenshots/light-theme.png" alt="Melos Purple Wave Light Theme" width="240" /><br/>
      <sub><strong>Purple Wave Light Theme</strong></sub>
    </td>
  </tr>
</table>
</details>

---

## Core Capabilities

- **Local Audio Library & Reliable Background Playback**: Indexes device audio via `MediaStore` with honest bitrate/codec detection, integrated `MelosMediaLibraryService` + `MediaController` system transport controls & playback notifications, headset unplug (`ACTION_AUDIO_BECOMING_NOISY`) pause, gapless playback, crossfade, A-B repeat, variable speed/pitch control, sleep timer, and hardware 5-band Equalizer + Bass Boost + Virtualizer + ReplayGain (`LoudnessEnhancer`).
- **Online Streaming, Discovery & Offline Downloads**: Clean-room InnerTube client with hardened WebView JS bridge (no file/content access), `visitorData` session header propagation, artist/album detail views, autocomplete & search history, auto-pick queue continuation, live queue Move Up/Down reordering, and offline track/batch playlist downloads with Wi-Fi-only guardrails.
- **Synced & Plain Lyrics**: Prioritizes local sidecar `.lrc` files and Room-cached lyrics, then queries `lrclib.net` (time-synced LRC + plain lyrics) with concurrent fallbacks (`lyrics.ovh`, `paroles.net`, `lyricsmania.com`) and interactive tap-to-seek scrolling.
- **SponsorBlock Integration**: Skips non-music intervals (sponsors, intros, outros, self-promotions, non-music sections) with millisecond-precision `sponsor.ajay.app` timestamps and offline segment caching.
- **Playlist Power Features**: Organize playlists into folders, pin up to 5 playlists to Home, sort/search inside playlists, import Spotify Exportify `.csv` playlists, share/import compact `melos://playlist/...` codes, and import public playlist URLs.
- **Time Machine & Wrapped**: On-device listening telemetry confirmed only once playback actually becomes ready (30s or half-duration threshold), monthly top-track recaps, 7-card annual Wrapped story viewer with accessible swipe/tap navigation, and Purple Wave PNG summary card sharing.
- **Curated Radio & Custom Stations**: 25+ curated public & global radio stations with genre filters and HTTPS-validated custom stream URLs.
- **Encrypted Local Wi-Fi Sync & JSON Backup**: Export/restore full JSON library + stats + preferences via Android SAF, or sync directly across devices on your local Wi-Fi using UDP discovery (`45454`), explicit 2-minute consent-gated 6-digit SRP-6a PIN pairing (`expiresAtMs` enforced), GZIP + AES-256-GCM transport encryption restricted to private RFC1918 LAN addresses, and Lamport-clock CRDT merging.

---

## Purple Wave Design System & Security

| Token / Control | Dark OLED Theme | Light Theme | Purpose |
|---|---|---|---|
| Background | `#000000` (`MelosOledBlack`) | `#F9FAFB` (`MelosLightBackground`) | True OLED black & clean daylight ground |
| Surface | `#0C0D10` (`MelosDarkSurface`) | `#FFFFFF` (`MelosLightSurface`) | Elevated player chrome & containers |
| Primary Brand Accent | `#AC71FB` (`MelosPurpleWave`) | `#6422D8` (`MelosPurpleLightPrimary`) | High-contrast Purple Wave controls (`>= 5:1` / `7.6:1`) |
| Secondary Accent | `#8A3FF9` (`MelosPurpleDeep`) | `#6422D8` (`MelosPurpleLightPrimary`) | Adaptive wave gradients & highlights |

**Security & Privacy Defaults**
- `android:allowBackup="false"` and explicit [data_extraction_rules.xml](app/src/main/res/xml/data_extraction_rules.xml) exclude Room databases, DataStore prefs, and SRP/AES sync keys from cloud/device-transfer backups.
- Global cleartext traffic is blocked via [network_security_config.xml](app/src/main/res/xml/network_security_config.xml); LAN sync communicates directly over raw sockets restricted exclusively to private/loopback/link-local addresses.
- **Offline Mode** suppresses InnerTube prewarm, stream resolution, online lyrics, radio streams, and downloads app-wide.

---

## Tech Stack

- **UI**: Jetpack Compose + Material 3 Purple Wave OLED / Light design system + Coil + Navigation Compose
- **Audio & Media**: AndroidX Media3 (`ExoPlayer`, `MediaLibraryService`, `MediaController`, `ResolvingDataSource`) + `AudioEffect` (`Equalizer`, `BassBoost`, `Virtualizer`, `LoudnessEnhancer`)
- **Persistence**: Room v2 SQLite (`MelosDatabase`) + DataStore Preferences
- **Networking**: OkHttp3 + InnerTube JSON parser + LRCLIB / fallback lyrics + SponsorBlock API
- **Build & Tooling**: Kotlin 2.x, JDK 17+, Gradle 8.11.1, R8 minification & resource shrinking (`release`)

---

## Building & Testing

Set `JAVA_HOME` to JDK 17+ (e.g., Android Studio JBR or Adoptium 17) and run:

```powershell
# JVM unit tests (46 tests across InnerTube resolution, audio format, SRP-6a sync, SponsorBlock, lyrics & stats)
.\gradlew.bat testDebugUnitTest --console=plain

# Android Lint static checks (0 errors)
.\gradlew.bat lintDebug --console=plain

# R8 minified + resource-shrunk release build
.\gradlew.bat assembleRelease --console=plain

# Instrumented Compose UI & accessibility tests (requires connected device/emulator)
.\gradlew.bat connectedDebugAndroidTest --console=plain
```

## Documentation & Policies

- [Architecture Overview](ARCHITECTURE.md)
- [Feature Matrix](FEATURE_MATRIX.md)
- [Privacy Policy](PRIVACY_POLICY.md)
- [Contributing Guidelines](CONTRIBUTING.md)

## License

Licensed under the [Apache License 2.0](LICENSE).
