# Melos Feature Matrix

| Category | Feature | Implementation | Status |
|---|---|---|---|
| **Local Playback** | MediaStore audio indexing & `ACTION_VIEW` | `MediaStoreScanner`, `MainActivity` | Implemented |
| **Audio Engine** | Gapless playback, crossfade, speed/pitch, A-B repeat, sleep timer | `MelosAudioEngine` | Implemented |
| **DSP & Audio** | Multi-band EQ, 9 presets, Bass Boost, Virtualizer, ReplayGain | `EqualizerEngine`, `EqualizerScreen` | Implemented |
| **Online Search** | Songs, Albums, Artists, Playlists + autocomplete & history | `InnerTubeClient`, `SearchScreen`, `SearchHistoryDao` | Implemented |
| **Online Browse** | Artist profiles, releases, related artists, album/playlist pages | `ArtistDetailScreen`, `AlbumDetailScreen`, `PlaylistDetailScreen` | Implemented |
| **Stream Queue** | Auto-pick related songs, Play Next, Add/Remove Queue | `MelosAudioEngine`, `QueueScreen` | Implemented |
| **Offline Mode** | Track & concurrent batch playlist download, Wi-Fi-only toggle | `MelosDownloadManager`, `DownloadsScreen` | Implemented |
| **Lyrics** | Local `.lrc` sidecars + LRCLIB synced/plain + fallbacks + cache | `OnlineLyricsRepository`, `LrcParser`, `LyricsScreen` | Implemented |
| **SponsorBlock** | Auto-skip sponsor/intro/outro/off-topic segments + offline cache | `SponsorBlockRepository`, `MelosAudioEngine` | Implemented |
| **Playlists** | Folders, pin up to 5 to Home, rename, sort, search inside playlist | `PlaylistRepositoryImpl`, `LibraryScreen`, `PlaylistDetailScreen` | Implemented |
| **Import / Share** | Spotify Exportify CSV importer, `melos://playlist/...` share codes, YT URL import | `CsvPlaylistImporter`, `PlaylistShareCodec`, `ImportSpotifyPlaylistScreen` | Implemented |
| **Analytics** | On-device Monthly Time Machine & 7-card Annual Wrapped + PNG share | `ListeningStatsRepository`, `TimeMachineScreen`, `WrappedScreen` | Implemented |
| **Radio** | 25+ curated public & world stations + genre filters + custom URLs | `RadioStationRepository`, `RadioScreen` | Implemented |
| **LAN Sync** | UDP Wi-Fi discovery, 6-digit SRP-6a PIN pairing, AES-256-GCM CRDT sync | `LocalSyncManager`, `SyncCrypto`, `SyncMergeEngine`, `LocalSyncScreen` | Implemented |
| **Backup** | Full SAF JSON backup export & merge restore | `BackupRestoreManager`, `SettingsScreen` | Implemented |
