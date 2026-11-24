# Melos 🎵

> **A God-Tier, Free & Open-Source Android Music Player**

Melos is a native Android music player crafted with an uncompromising standard of audio fidelity, visual refinement, privacy, and architectural excellence. It delivers the sound quality and deep feature set of premium commercial audio players while remaining **100% free, open source, and ad-free forever**.

---

## ✨ Features

- **No Accounts, No Ads, No Paywalls:** Install, launch, and listen immediately. Melos never asks you to create an account, purchase a subscription, or watch advertisements.
- **Pure Local & Lawful Discovery:** Seamlessly browse your local device music library and explore curated legal public-domain classical masterpieces (Beethoven, Bach, Chopin, Debussy, Vivaldi) and Creative Commons releases.
- **AndroidX Media3 & ExoPlayer Engine:** Built on Google's recommended modern audio stack with low latency, rock-solid background playback, and seamless `MediaLibraryService` foreground notification integration.
- **Parametric 5-Band Hardware Equalizer:** Hardware-bound signal processing using Android DSP effects—featuring customizable gain (-15dB to +15dB), real center frequencies, Bass Boost, Virtualizer, and presets (Flat, Bass Boost, Treble, Vocal, Rock, Classical, Jazz).
- **Honest Audio Quality Transparency:** No fake "8K Audio" badges or misleading labels. Melos inspects audio streams and decoders directly to report real sample rate, bit depth, channel count, bitrate, and codec format.
- **Synchronized LRC Lyrics:** Full support for timestamped `.lrc` lyrics with real-time autoscrolling, highlighted active lines, and tap-to-seek timestamp navigation.
- **Curated Internet Radio:** High-fidelity, continuous internet radio streaming from verified public stations including Radio Swiss Classic, Radio Paradise (320 kbps), FIP France, SomaFM Groove Salad, and KEXP.
- **Lawful Offline Downloads:** Download manager for verified public-domain and Creative Commons content with Wi-Fi only scheduling, download progress, and integrity validation. Zero DRM circumvention.
- **Helvetica Typography & OLED True-Black:** Meticulously designed with Swiss/International typographic hierarchy in **Helvetica**, high-contrast surfaces, and an optional 0% black OLED theme for maximum battery longevity.
- **Audio Focus & Safety:** Full handling of `AUDIO_BECOMING_NOISY` (automatic pausing when headphones or Bluetooth disconnect), incoming call pauses, and audio ducking.

---

## 🏛 Architecture

Melos is architected following **Clean Architecture** principles and **Android Jetpack** best practices:

```
Melos/
├── app/
│   ├── src/main/java/org/melos/music/
│   │   ├── MelosApplication.kt          # Application entrypoint & preloading
│   │   ├── MainActivity.kt              # Single-activity Compose host
│   │   ├── core/
│   │   │   ├── common/                  # Result types, TimeUtils, AudioFormatUtils
│   │   │   ├── model/                   # Pure Kotlin domain entities (Track, Album, etc.)
│   │   │   ├── database/                # Room DB, Entity mappings, DAOs
│   │   │   ├── repository/              # Repositories (Music, Playlists, Catalog, Preferences)
│   │   │   ├── media/                   # Media3 ExoPlayer, MediaLibraryService, Equalizer
│   │   │   ├── scanner/                 # MediaStore audio scanner & tag extraction
│   │   │   ├── lyrics/                  # LRC timestamp parser & syncer
│   │   │   └── download/                # Lawful download manager
│   │   ├── ui/
│   │   │   ├── theme/                   # Helvetica typography, OLED & Light palettes
│   │   │   ├── components/              # MiniPlayer, WaveformVisualizer, Badges
│   │   │   ├── screens/                 # NowPlaying, Home, Library, Queue, EQ, Radio, etc.
│   │   │   └── navigation/              # Type-safe Jetpack Navigation graph
│   │   └── di/                          # MelosContainer dependency injection
```

For in-depth architectural specifications and diagrams, see [ARCHITECTURE.md](file:///e:/Melos/ARCHITECTURE.md).

---

## 📋 Compatibility

| Parameter | Specification |
| :--- | :--- |
| **Minimum Android Version** | Android 8.0 (Oreo) • API Level 26 |
| **Target Android Version** | Android 15 • API Level 35 |
| **Compile SDK** | 35 |
| **Language** | Kotlin 2.0+ |
| **UI Framework** | Jetpack Compose + Material 3 |
| **Audio Pipeline** | AndroidX Media3 1.5.1 / ExoPlayer |
| **Local Database** | AndroidX Room 2.6.1 with KSP |
| **Storage Strategy** | Scoped Storage & MediaStore Audio API |

---

## 🛠 Building Melos

### Prerequisites
1. **JDK 21** or later.
2. **Android SDK** with Platform `android-35` and Build-Tools `35.0.0+`.
3. Set your `local.properties` or `ANDROID_HOME` environment variable to your Android SDK directory.

### Build Commands

```powershell
# Clone the repository
git clone https://github.com/melos-music/melos.git
cd melos

# Run unit tests
.\gradlew testDebugUnitTest

# Assemble Debug APK
.\gradlew assembleDebug

# Assemble Release APK
.\gradlew assembleRelease
```

The compiled APK will be generated at:
`app/build/outputs/apk/debug/app-debug.apk`

---

## 📜 Documentation

- [ARCHITECTURE.md](file:///e:/Melos/ARCHITECTURE.md) — Detailed technical architecture, audio pipeline, and media session lifecycle.
- [PROVIDERS_AND_COMPLIANCE.md](file:///e:/Melos/PROVIDERS_AND_COMPLIANCE.md) — Legal compliance, permitted open-catalog policies, and attribution guidelines.
- [PRIVACY_POLICY.md](file:///e:/Melos/PRIVACY_POLICY.md) — Comprehensive on-device privacy guarantee.
- [FEATURE_MATRIX.md](file:///e:/Melos/FEATURE_MATRIX.md) — Complete feature matrix and test coverage status.
- [CONTRIBUTING.md](file:///e:/Melos/CONTRIBUTING.md) — Contribution guidelines and pull request instructions.

---

## ⚖️ License

Melos application source code is distributed under the **Apache License, Version 2.0**.
See [LICENSE](file:///e:/Melos/LICENSE) for the full text.

*Note: Music recordings, artwork, station broadcasts, and metadata referenced in the legal catalog are governed by their respective public-domain and Creative Commons licenses as detailed in [PROVIDERS_AND_COMPLIANCE.md](file:///e:/Melos/PROVIDERS_AND_COMPLIANCE.md).*
