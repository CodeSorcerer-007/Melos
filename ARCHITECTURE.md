# Melos Technical Architecture

## 1. System Overview

Melos is engineered as a pure native Android application following **Clean Architecture** principles with a Unidirectional Data Flow (UDF) pattern.

```mermaid
flowchart TD
    UI["Jetpack Compose UI (NowPlaying, Home, Library, EQ)"]
    ViewModel["StateFlow / UI State Observers"]
    Engine["MelosAudioEngine (Media3 ExoPlayer)"]
    Service["MelosMediaLibraryService (Foreground)"]
    Repos["Repositories (Music, Playlist, LegalCatalog, Radio)"]
    Room["MelosDatabase (Room DAO)"]
    MediaStore["Android MediaStore / SAF"]
    DSP["Hardware Equalizer / BassBoost / Virtualizer"]

    UI -->|Events / Actions| ViewModel
    ViewModel -->|Observe State| Repos
    ViewModel -->|Playback Controls| Engine
    Engine -->|Bind AudioSession| DSP
    Engine <-->|MediaSession Token| Service
    Repos -->|Local Persistence| Room
    Repos -->|Local File Scan| MediaStore
```

---

## 2. Core Layers

### 2.1 Domain Layer (`core/model`)
- Pure Kotlin data classes without framework dependencies.
- Models: `Track`, `Album`, `Artist`, `Playlist`, `AudioQuality`, `MelosPlaybackState`, `EqualizerConfig`, `LyricLine`, `RadioStation`, `DownloadItem`.
- Immutability guarantees safe multithreaded sharing between playback coroutines and Compose recomposition.

### 2.2 Data Layer (`core/database`, `core/repository`, `core/scanner`)
- **Room Database (`MelosDatabase`)**: Stores local audio track index, user playlists, play history, internet radio favorites, and download status.
- **MediaStore Scanner (`MediaStoreScanner`)**: Efficiently queries `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI` with targeted projections, extracting duration, artwork URI, track number, and format metrics.
- **DataStore (`UserPreferencesRepository`)**: Handles reactive preference storage for OLED true-black theme, gapless playback, crossfade, and ReplayGain toggles.

### 2.3 Media Layer (`core/media`)
- **`MelosAudioEngine`**: Manages the underlying `ExoPlayer` instance, media item queues, shuffle state with original-order preservation, repeat modes (`OFF`, `ONE`, `ALL`), A-B repeat timestamp loops, and sleep timers.
- **`EqualizerEngine`**: Interacts with Android's audio effects framework (`android.media.audiofx`). Binds to the active audio session ID dynamically to apply real hardware frequency gains, bass boost, and stereo spatialization.
- **`MelosMediaLibraryService`**: Runs as an Android `MediaLibraryService` foreground service with a persistent media notification, lock-screen controls, and Android Auto metadata browsing.
- **`HeadsetBroadcastReceiver`**: Protects the user's hearing by instantly pausing playback when wired headsets or Bluetooth audio routes are disconnected (`AudioManager.ACTION_AUDIO_BECOMING_NOISY`).

---

## 3. Audio Pipeline & Signal Transparency

Melos strictly avoids artificial "enhancement" claims. Audio format reporting follows direct decoder inspection:

```
[Audio Source File / Stream]
       │
       ▼
[ExoPlayer Decoder (MediaCodec)]
       │
       ├── Reads sample format, sample rate (Hz), bit depth (bits), bitrate (bps)
       │
       ▼
[AudioTrack Output Sink] ──► [Equalizer / DSP Engine] ──► [DAC / Speaker / BT Route]
```

- **Lossless Detection**: Identified when MIME type is FLAC/WAV or file extension is lossless with 16/24-bit PCM.
- **Hi-Res Detection**: Strictly reported only when source is $\ge 48\,\text{kHz}$ and $\ge 24\,\text{bit}$.

---

## 4. Typography & Helvetica Design System

Melos implements typography using the Swiss/International Neo-Grotesque archetype in `ui/theme/Type.kt`. The type scale features clean horizontal proportions, tight letter-spacing for headlines, and open legibility for body labels, honoring the aesthetic legacy of **Helvetica**.
