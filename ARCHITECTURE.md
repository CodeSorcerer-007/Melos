<p align="left">
  <img src="docs/branding/melos-icon.png" alt="Melos Purple Wave" width="48" align="absmiddle" />
  <strong>&nbsp; Melos Architecture</strong>
</p>

# Melos Architecture

Melos follows a modular single-activity Clean Architecture structured around `MelosContainer` manual dependency injection (`org.melos.music.di.MelosContainer`) and reactive Kotlin `StateFlow`/`Flow` streams.

```
MainActivity (Lifecycle + Intent handling + OLED / Purple Wave Light theme selection)
  └── MelosNavGraph (Jetpack Compose Navigation + BoxWithConstraints IME handling + Queue reorder controls)
        ├── UI Screens (Home, Search, Library, Radio, Settings, NowPlaying,
        │               Lyrics, Equalizer, Queue, Downloads, PlaylistDetail,
        │               ArtistDetail, AlbumDetail, ImportCSV, TimeMachine,
        │               Wrapped, LocalSync)
        └── MelosContainer
              ├── Core Engines
              │     ├── MelosAudioEngine (Media3 ExoPlayer + MediaController binding + ResolvingDataSource + SponsorBlock + Auto-Pick + Stats confirmation)
              │     ├── EqualizerEngine (Multi-band EQ, BassBoost, Virtualizer, LoudnessEnhancer)
              │     ├── MelosDownloadManager (OkHttp downloader, local artwork/SponsorBlock cache, playlist batch semaphore, Offline Mode gate)
              │     └── MelosMediaLibraryService (Non-exported MediaLibraryService + DefaultMediaNotificationProvider + system transport controls)
              ├── Online & Metadata Clients
              │     ├── InnerTubeClient, InnerTubeJsonParser, WebViewJsBridge (BotGuard/cipher, file/content access disabled) & TrackMetadataFormatter
              │     ├── OnlineLyricsRepository (Offline Mode guard) & LyricsQueryBuilder & LrcParser
              │     └── SponsorBlockRepository (Millisecond segment parsing + offline segment cache)
              ├── Sync, Backup & Playlist Tools
              │     ├── LocalSyncManager (RFC1918 LAN-restricted raw socket HTTP, LanHttpWire framing, consent window), SyncCrypto (SRP-6a w/ TTL + HKDF + AES-256-GCM), SyncMergeEngine (CRDT)
              │     ├── BackupRestoreManager (JSON schema v1 SAF export/restore)
              │     └── CsvPlaylistImporter & PlaylistShareCodec
              └── Persistence Layer
                    ├── MelosDatabase (Room v2 w/ MIGRATION_1_2: Tracks, Playlists, Folders, SearchHistory,
                    │                  PlayHistory, MonthlyStats, MonthlySongStats, LyricsCache, PairedDevices, SyncRecords,
                    │                  RadioStations, Downloads)
                    └── UserPreferencesRepository (DataStore Preferences; excluded from device/cloud backup)
```

## Key Data Flows

1. **Audio Resolution & Playback**: Local `content://` and downloaded `file://` URIs play directly via Media3 `DefaultDataSource`, with `MediaStoreScanner` safely computing bitrates without hardcoding misleading sample rates or bit depths. Online tracks use canonical `melos://yt/<videoId>` URIs resolved lazily at read time by `ResolvingDataSource` via `InnerTubeClient.resolveStream(...)` with visitor session headers, automatic 403 invalidation/retry, and clear root-cause error mapping (`buildUserFriendlyErrorMessage`).
2. **System Media Controls & Notifications**: `MelosAudioEngine` binds a `MediaController` to `MelosMediaLibraryService`, keeping the shared singleton `ExoPlayer` alive while exposing active `MediaSession` metadata, queue controls, `DefaultMediaNotificationProvider` transport actions, and headset disconnect pause (`ACTION_AUDIO_BECOMING_NOISY`).
3. **Listening Analytics**: `MelosAudioEngine` confirms track readiness on `Player.STATE_READY` before tracking active playback duration (preventing failed streams from inflating play counts). Once a track crosses 30s (or `max(duration/2, 500ms)` for sub-60s tracks), `ListeningStatsRepository` increments monthly totals and song counters in Room.
4. **Encrypted LAN Sync**: `LocalSyncManager` binds an ephemeral local TCP server plus UDP port `45454` multicast responder. Outbound LAN requests verify RFC1918 site-local/loopback/link-local targets over raw sockets without weakening app-wide HTTPS enforcement (`cleartextTrafficPermitted="false"`). Pairing requires an explicit user-triggered 2-minute consent window and runs RFC 5054 2048-bit SRP-6a (`expiresAtMs` enforced) to derive an HKDF-SHA256 shared key for GZIP + AES-256-GCM CRDT state exchanges.
