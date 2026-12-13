<p align="left">
  <img src="docs/branding/melos-icon.png" alt="Melos Purple Wave" width="48" align="absmiddle" />
  <strong>&nbsp; Melos Feature Matrix</strong>
</p>

# Melos Feature Matrix

| Category | Feature | Implementation | Status |
|---|---|---|---|
| **Branding & Theme** | Pure OLED `#000000` & WCAG Purple Wave Light Mode (`#AC71FB` / `#6422D8`) | `Color`, `Theme`, `MainActivity`, Adaptive + Monochrome Launcher Icons | Implemented |
| **Local Playback** | MediaStore audio indexing, accurate format tags & `ACTION_VIEW` (`content://`/`file://`) | `MediaStoreScanner`, `AudioFormatUtils`, `MainActivity` | Implemented |
| **Audio Engine** | Gapless playback, transition-scoped crossfade, speed/pitch, A-B repeat, sleep timer, headset pause | `MelosAudioEngine`, `HeadsetBroadcastReceiver` | Implemented |
| **System Controls** | Non-exported foreground `MediaLibraryService`, `MediaController`, `MediaSession`, playback notification | `MelosMediaLibraryService`, `MelosAudioEngine` | Implemented |
| **DSP & Audio** | Multi-band EQ with HAL range guards, 9 presets, Bass Boost, Virtualizer, ReplayGain | `EqualizerEngine`, `EqualizerScreen` | Implemented |
| **Online Search** | Songs, Albums, Artists, Playlists + autocomplete & history | `InnerTubeClient`, `SearchScreen`, `SearchHistoryDao` | Implemented |
| **Online Browse** | Artist profiles, releases, related artists, album/playlist pages | `ArtistDetailScreen`, `AlbumDetailScreen`, `PlaylistDetailScreen` | Implemented |
| **Stream Queue** | Auto-pick related songs, Play Next, Add/Remove, Move Up/Down queue reordering | `MelosAudioEngine`, `QueueScreen` | Implemented |
| **Offline Mode** | Global network suppression + track & concurrent batch playlist download + Wi-Fi-only toggle | `MelosApplication`, `MelosDownloadManager`, `DownloadsScreen` | Implemented |
| **Lyrics** | Local `.lrc` sidecars + LRCLIB synced/plain + fallbacks + cache + tap-to-seek | `OnlineLyricsRepository`, `LrcParser`, `LyricsScreen` | Implemented |
| **SponsorBlock** | Millisecond-precision sponsor/intro/outro/off-topic segment skipping + offline cache | `SponsorBlockRepository`, `MelosAudioEngine` | Implemented |
| **Playlists** | Folders, pin up to 5 to Home, rename, sort, search inside playlist | `PlaylistRepositoryImpl`, `LibraryScreen`, `PlaylistDetailScreen` | Implemented |
| **Import / Share** | Spotify Exportify CSV importer, `melos://playlist/...` share codes, YT URL import | `CsvPlaylistImporter`, `PlaylistShareCodec`, `ImportSpotifyPlaylistScreen` | Implemented |
| **Analytics** | Confirmed-ready listening stats, Monthly Time Machine, 7-card Wrapped story & Purple Wave PNG share | `ListeningStatsRepository`, `TimeMachineScreen`, `WrappedScreen` | Implemented |
| **Radio** | 25+ curated public & world stations + genre filters + HTTPS custom URL validation | `RadioStationRepository`, `RadioScreen` | Implemented |
| **LAN Sync & Security** | UDP Wi-Fi discovery, explicit 2-min SRP-6a PIN consent, private-LAN raw socket AES-256-GCM CRDT sync, zero-backup manifests | `LocalSyncManager`, `SyncCrypto`, `SyncMergeEngine`, `data_extraction_rules.xml` | Implemented |
| **Backup** | Full SAF JSON backup export & merge restore | `BackupRestoreManager`, `SettingsScreen` | Implemented |
| **Accessibility & QA** | Merged TalkBack Switch/Checkbox semantics (`0 NAF` nodes), `>= 48dp` touch targets, JVM unit tests & Compose UI tests | `MelosUiTest`, `AudioEngineAndFormatTest`, `SyncAndBackupTest`, `LyricsAndSponsorBlockTest` | Implemented |
