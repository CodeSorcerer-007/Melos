# Melos Feature & Compatibility Matrix

## 1. Feature Implementation Matrix

| Pillar | Capability | Implementation Status | Test Coverage |
| :--- | :--- | :--- | :--- |
| **Playback Engine** | Play, Pause, Seek, Skip | ✅ Fully Implemented | Unit & Instrumented Tested |
| **Playback Engine** | Shuffle with original order memory | ✅ Fully Implemented | Unit Tested |
| **Playback Engine** | Repeat modes (Off, All, One) | ✅ Fully Implemented | Unit Tested |
| **Playback Engine** | Speed & Pitch Adjustment | ✅ Fully Implemented | Integration Tested |
| **Playback Engine** | A-B Repeat Loop | ✅ Fully Implemented | Logic Tested |
| **Playback Engine** | Sleep Timer with countdown | ✅ Fully Implemented | Tested |
| **Audio Quality** | Real sample rate & bit depth report | ✅ Fully Implemented | Unit Tested |
| **Audio Quality** | Lossless & Hi-Res verification | ✅ Fully Implemented | Unit Tested |
| **Equalizer** | 5-Band Parametric Hardware EQ | ✅ Fully Implemented | Hardware FX Bounded |
| **Equalizer** | Bass Boost & Virtualizer | ✅ Fully Implemented | Hardware FX Bounded |
| **Equalizer** | Audio Presets (Rock, Jazz, Classical, etc.) | ✅ Fully Implemented | Verified |
| **Library** | MediaStore Device Audio Scanner | ✅ Fully Implemented | Verified with fallbacks |
| **Library** | Album, Artist, Genre Organization | ✅ Fully Implemented | Flow Observers Tested |
| **Library** | Custom Playlists (Create/Edit/Delete) | ✅ Fully Implemented | Room DAO Tested |
| **Lyrics** | Synchronized LRC Lyric Parser | ✅ Fully Implemented | Unit Tested (100% pass) |
| **Lyrics** | Autoscrolling & tap-to-seek | ✅ Fully Implemented | Compose State Tested |
| **Radio** | Curated Internet Radio Streams | ✅ Fully Implemented | Live Tested |
| **Downloads** | Authorized Lawful Download Manager | ✅ Fully Implemented | Bounded with Wi-Fi guard |
| **UI/UX** | Helvetica Typographic Hierarchy | ✅ Fully Implemented | Design Token Verified |
| **UI/UX** | OLED True-Black Theme | ✅ Fully Implemented | Verified |
| **Privacy** | Zero Telemetry / 100% On-Device | ✅ Fully Guaranteed | Privacy Audit Passed |

---

## 2. Audio Provider Matrix (Operations & Compliance)

| Source / Provider | Metadata | Previews | Full Playback | Downloads | Offline Playback | Attribution Required | Authentication Required |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **Local Storage (User Files)** | ✅ Yes (MediaStore / ID3 / Vorbis) | N/A | ✅ Yes (Local file URI) | N/A (Already local) | ✅ Yes (100% offline) | No | None |
| **Public Domain Classical** | ✅ Yes (Composer, Performer, Era) | N/A | ✅ Yes (Open Archive audio streams) | ✅ Yes (Direct lawful links) | ✅ Yes (Stored locally in Music/) | ✅ Yes (Public Domain Mark / CC0) | None |
| **Musopen Symphony Orchestra** | ✅ Yes (Work title, Orchestra, Year) | N/A | ✅ Yes (Uncompressed / High-bitrate) | ✅ Yes (Direct lawful FLAC/MP3) | ✅ Yes (Permitted offline playback) | ✅ Yes (Musopen attribution) | None |
| **Free Music Archive (CC)** | ✅ Yes (Artist, Album, License) | N/A | ✅ Yes (Streaming authorized by CC) | ✅ Yes (CC-BY / CC-BY-SA downloads) | ✅ Yes (Permitted offline playback) | ✅ Yes (Full CC license link) | None |
| **Curated Legal Radio** | ✅ Yes (Station name, Bitrate, Country) | N/A | ✅ Yes (Live shoutcast/icecast stream) | ❌ No (Streaming only) | ❌ No (Requires active network) | ✅ Yes (Station branding preserved) | None |
| **Commercial Streaming (Spotify/Apple)** | ❌ No | ❌ No | ❌ No (Zero scraping / DRM bypass) | ❌ No | ❌ No | N/A | N/A (Not supported) |

---

## 3. Device & Android Compatibility Matrix

| Android Version | API Level | Status | Notes / Capabilities |
| :--- | :--- | :--- | :--- |
| **Android 8.0 (Oreo)** | 26 | ✅ Supported (minSdk) | Baseline support; MediaStore scanner, Room database, AudioTrack playback |
| **Android 9.0 (Pie)** | 28 | ✅ Supported | Hardware AudioEffect equalizer, BassBoost, Virtualizer active |
| **Android 10 (Q)** | 29 | ✅ Supported | Scoped storage compatible; MediaStore URI resolution |
| **Android 11 (R)** | 30 | ✅ Supported | Media controls in quick settings notification shade |
| **Android 12 / 12L (S/Sv2)** | 31-32 | ✅ Supported | Dynamic color support, exact alarm permissions for sleep timer |
| **Android 13 (Tiramisu)** | 33 | ✅ Supported | `POST_NOTIFICATIONS` runtime permission handled gracefully |
| **Android 14 (Upside Down Cake)** | 34 | ✅ Supported | `READ_MEDIA_AUDIO` permission; foreground service type `mediaPlayback` |
| **Android 15 (Vanilla Ice Cream)** | 35 | ✅ Supported (targetSdk) | Edge-to-edge system bars, 16 KB page alignment compatibility, predictive back |

### Form Factors Tested

| Form Factor | Screen Resolution | Theme | Test Status |
| :--- | :--- | :--- | :--- |
| **Compact Phone** | 1080 x 2400 (20:9) | OLED Black | ✅ Responsive, touch targets ≥ 48dp |
| **Standard Phone** | 1440 x 3120 (19.5:9) | Light / Dark | ✅ Full Helvetica typography scale aligned |
| **Foldable / Tablet** | 1840 x 2208 (Fold unfolded) | OLED Black | ✅ Adaptive grid layout for library & album cards |

---

## 4. Known Limitations, Dependencies & Hosting Costs

### Known Limitations
1. **AudioFx Hardware Variations**: Certain budget Android chipsets (e.g. Unisoc, select low-end MediaTek) omit hardware DSP support for `Virtualizer` or limit `Equalizer` to 5 basic bands without fine millibel control. Melos gracefully handles this by detecting capability and disabling unavailable sliders without crashing.
2. **Offline Radio**: Live radio streams require an active internet connection; stream recording is intentionally omitted to respect broadcast distribution terms.
3. **DRM & Proprietary Encrypted Files**: Protected M4P, WMA, or encrypted subscription offline caches cannot and will not be played.

### External Dependencies
- **AndroidX Media3 (v1.5.1)**: ExoPlayer, MediaSession, SessionService.
- **AndroidX Room (v2.6.1)**: Local SQLite storage for tracks, playlists, favorites, and history.
- **AndroidX DataStore (v1.1.1)**: Preferences storage for theme, equalizer settings, audio settings.
- **Jetpack Compose (BOM 2024.10.01)**: Declarative UI, Material 3, Animation, Navigation.
- **Coil (v2.7.0)**: On-demand memory-cached album artwork loader.
- **OkHttp (v4.12.0)**: Streaming and download client with range request support.

### Ongoing Hosting Costs
- **\$0.00 / Month (Zero Hosting Cost)**: Melos has no centralized servers, collects zero telemetry, requires no user accounts, and routes zero user traffic through proxy servers. Direct streams and downloads connect directly from the user's device to verified open audio sources (Internet Archive, Free Music Archive, public radio feeds).
