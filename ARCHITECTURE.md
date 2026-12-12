# Melos Architecture

Melos follows a modular single-activity Clean Architecture structured around `MelosContainer` manual dependency injection (`org.melos.music.di.MelosContainer`) and reactive Kotlin `StateFlow`/`Flow` streams.

```
MainActivity (Edge-to-edge + Intent handling)
  └── MelosAppScaffold / MelosNavGraph (Jetpack Compose Navigation)
        ├── UI Screens (Home, Search, Library, Radio, Settings, NowPlaying,
        │               Lyrics, Equalizer, Queue, Downloads, PlaylistDetail,
        │               ArtistDetail, AlbumDetail, ImportCSV, TimeMachine,
        │               Wrapped, LocalSync)
        └── MelosContainer
              ├── Core Engines
              │     ├── MelosAudioEngine (Media3 ExoPlayer + ResolvingDataSource + SponsorBlock + Auto-Pick + Stats tracker)
              │     ├── EqualizerEngine (Multi-band EQ, BassBoost, Virtualizer, LoudnessEnhancer)
              │     ├── MelosDownloadManager (OkHttp downloader, local artwork/SponsorBlock cache, playlist batch semaphore)
              │     └── MelosMediaLibraryService (MediaLibraryService for Android Auto / system media controls)
              ├── Online & Metadata Clients
              │     ├── InnerTubeClient & InnerTubeJsonParser & TrackMetadataFormatter
              │     ├── OnlineLyricsRepository & LyricsQueryBuilder & LrcParser
              │     └── SponsorBlockRepository
              ├── Sync, Backup & Playlist Tools
              │     ├── LocalSyncManager, SyncCrypto (SRP-6a + HKDF + AES-256-GCM), SyncMergeEngine (CRDT)
              │     ├── BackupRestoreManager (JSON schema v1 SAF export/restore)
              │     └── CsvPlaylistImporter & PlaylistShareCodec
              └── Persistence Layer
                    ├── MelosDatabase (Room v2 w/ MIGRATION_1_2: Tracks, Playlists, Folders, SearchHistory,
                    │                  PlayHistory, MonthlyStats, MonthlySongStats, LyricsCache, PairedDevices, SyncRecords,
                    │                  RadioStations, Downloads)
                    └── UserPreferencesRepository (DataStore Preferences)
```

## Key Data Flows

1. **Audio Resolution & Playback**: Local `content://` and downloaded `file://` URIs play directly via Media3 `DefaultDataSource`. Online tracks use canonical `melos://yt/<videoId>` URIs resolved lazily at read time by `ResolvingDataSource` via `InnerTubeClient.resolveStream(...)` with automatic 403 invalidation/retry.
2. **Listening Analytics**: `MelosAudioEngine` monitors active play duration (excluding internet radio when telemetry/Wrapped is disabled or live). Once a track crosses 30s (or `max(duration/2, 500ms)` for sub-60s tracks), `ListeningStatsRepository` increments monthly totals and song counters in Room.
3. **Encrypted LAN Sync**: `LocalSyncManager` binds an ephemeral local TCP/HTTP server plus UDP port `45454` multicast responder. Pairing runs RFC 5054 2048-bit SRP-6a over a 6-digit PIN so the PIN never leaves the device, deriving an HKDF-SHA256 shared key stored per peer in Room for subsequent GZIP + AES-256-GCM CRDT state exchanges.
