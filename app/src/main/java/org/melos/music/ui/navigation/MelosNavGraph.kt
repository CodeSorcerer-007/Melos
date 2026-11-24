package org.melos.music.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.launch
import org.melos.music.MelosApplication
import org.melos.music.core.model.RadioStation
import org.melos.music.core.model.Track
import org.melos.music.ui.components.MelosBottomNav
import org.melos.music.ui.components.MelosDestination
import org.melos.music.ui.components.MelosMiniPlayer
import org.melos.music.ui.screens.downloads.DownloadsScreen
import org.melos.music.ui.screens.equalizer.EqualizerScreen
import org.melos.music.ui.screens.home.HomeScreen
import org.melos.music.ui.screens.library.LibraryScreen
import org.melos.music.ui.screens.lyrics.LyricsScreen
import org.melos.music.ui.screens.nowplaying.NowPlayingScreen
import org.melos.music.ui.screens.queue.QueueScreen
import org.melos.music.ui.screens.radio.RadioScreen
import org.melos.music.ui.screens.search.SearchScreen
import org.melos.music.ui.screens.settings.SettingsScreen

@Composable
fun MelosAppScaffold(
    app: MelosApplication,
    onScanMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val container = app.container

    val playbackState by container.audioEngine.playbackState.collectAsState()
    val allTracks by container.musicRepository.observeAllTracks().collectAsState(initial = emptyList())
    val favoriteTracks by container.musicRepository.observeFavoriteTracks().collectAsState(initial = emptyList())
    val recentTracks by container.musicRepository.observeRecentlyPlayed().collectAsState(initial = emptyList())
    val albums by container.musicRepository.observeAlbums().collectAsState(initial = emptyList())
    val artists by container.musicRepository.observeArtists().collectAsState(initial = emptyList())
    val playlists by container.playlistRepository.observeAllPlaylists().collectAsState(initial = emptyList())
    val curatedTracks by container.legalCatalogRepository.getCuratedLegalTracks().collectAsState(initial = emptyList())
    val radioStations by container.radioStationRepository.observeAllStations().collectAsState(initial = emptyList())
    val eqConfig by container.equalizerEngine.config.collectAsState()
    val isOledDark by container.userPreferencesRepository.isOledDarkTheme.collectAsState(initial = true)
    val isGapless by container.userPreferencesRepository.isGaplessEnabled.collectAsState(initial = true)
    val isCrossfade by container.userPreferencesRepository.isCrossfadeEnabled.collectAsState(initial = false)
    val crossfadeDuration by container.userPreferencesRepository.crossfadeDurationSeconds.collectAsState(initial = 3)
    val isReplayGain by container.userPreferencesRepository.isReplayGainEnabled.collectAsState(initial = true)
    val isWifiOnly by container.userPreferencesRepository.isWifiOnlyDownloads.collectAsState(initial = true)
    val downloads by container.downloadRepository.observeAllDownloads().collectAsState(initial = emptyList())

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: MelosDestination.Home.route

    var isNowPlayingExpanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                if (!isNowPlayingExpanded && currentRoute in listOf(
                        MelosDestination.Home.route,
                        MelosDestination.Search.route,
                        MelosDestination.Library.route,
                        MelosDestination.Radio.route,
                        MelosDestination.Settings.route
                    )
                ) {
                    androidx.compose.foundation.layout.Column {
                        // Persistent Mini Player above bottom bar
                        if (playbackState.currentTrack != null) {
                            MelosMiniPlayer(
                                playbackState = playbackState,
                                onPlayPause = { container.audioEngine.togglePlayPause() },
                                onSkipNext = { container.audioEngine.skipToNext() },
                                onClick = { isNowPlayingExpanded = true }
                            )
                        }
                        MelosBottomNav(
                            currentRoute = currentRoute,
                            onNavigate = { route ->
                                navController.navigate(route) {
                                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = MelosDestination.Home.route,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(MelosDestination.Home.route) {
                    HomeScreen(
                        curatedTracks = curatedTracks,
                        recentTracks = recentTracks,
                        favoriteTracks = favoriteTracks,
                        currentTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        onTrackClick = { track, queue ->
                            container.audioEngine.playTrack(track, queue)
                            scope.launch { container.musicRepository.recordPlay(track.id) }
                        },
                        onFavoriteToggle = { track ->
                            scope.launch { container.musicRepository.setFavorite(track.id, !track.isFavorite) }
                        },
                        onNavigateToLibrary = { navController.navigate(MelosDestination.Library.route) },
                        onNavigateToRadio = { navController.navigate(MelosDestination.Radio.route) }
                    )
                }

                composable(MelosDestination.Search.route) {
                    SearchScreen(
                        allTracks = if (allTracks.isNotEmpty()) allTracks else curatedTracks,
                        currentTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        onTrackClick = { track, queue ->
                            container.audioEngine.playTrack(track, queue)
                            scope.launch { container.musicRepository.recordPlay(track.id) }
                        },
                        onFavoriteToggle = { track ->
                            scope.launch { container.musicRepository.setFavorite(track.id, !track.isFavorite) }
                        }
                    )
                }

                composable(MelosDestination.Library.route) {
                    LibraryScreen(
                        tracks = allTracks,
                        albums = albums,
                        artists = artists,
                        playlists = playlists,
                        currentTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        onTrackClick = { track, queue ->
                            container.audioEngine.playTrack(track, queue)
                            scope.launch { container.musicRepository.recordPlay(track.id) }
                        },
                        onFavoriteToggle = { track ->
                            scope.launch { container.musicRepository.setFavorite(track.id, !track.isFavorite) }
                        },
                        onScanLocalFiles = onScanMusic,
                        onCreatePlaylist = {
                            scope.launch { container.playlistRepository.createPlaylist("My Melos Mix") }
                        }
                    )
                }

                composable(MelosDestination.Radio.route) {
                    RadioScreen(
                        stations = radioStations,
                        currentStreamUrl = playbackState.currentTrack?.mediaUri?.toString(),
                        isPlaying = playbackState.isPlaying,
                        onStationClick = { station ->
                            val radioTrack = Track(
                                id = station.id,
                                title = station.name,
                                artist = "${station.country} • Live Stream",
                                album = "Internet Radio",
                                durationMs = 0L,
                                mediaUri = android.net.Uri.parse(station.streamUrl),
                                sourceType = org.melos.music.core.model.AudioSourceType.INTERNET_RADIO,
                                audioQuality = org.melos.music.core.model.AudioQuality(
                                    format = station.codec,
                                    bitrateBps = station.bitrate * 1000
                                )
                            )
                            container.audioEngine.playTrack(radioTrack)
                        },
                        onFavoriteToggle = { station ->
                            scope.launch { container.radioStationRepository.setFavorite(station.id, !station.isFavorite) }
                        }
                    )
                }

                composable(MelosDestination.Settings.route) {
                    SettingsScreen(
                        isOledDark = isOledDark,
                        isGapless = isGapless,
                        isCrossfade = isCrossfade,
                        crossfadeDuration = crossfadeDuration,
                        isReplayGain = isReplayGain,
                        onToggleOledDark = { scope.launch { container.userPreferencesRepository.setOledDarkTheme(it) } },
                        onToggleGapless = { scope.launch { container.userPreferencesRepository.setGaplessEnabled(it) } },
                        onToggleCrossfade = { scope.launch { container.userPreferencesRepository.setCrossfadeEnabled(it) } },
                        onCrossfadeDurationChange = { scope.launch { container.userPreferencesRepository.setCrossfadeDurationSeconds(it) } },
                        onToggleReplayGain = { scope.launch { container.userPreferencesRepository.setReplayGainEnabled(it) } }
                    )
                }

                composable("queue") {
                    QueueScreen(
                        queue = playbackState.queue,
                        currentTrackIndex = playbackState.queueIndex,
                        isPlaying = playbackState.isPlaying,
                        onTrackClick = { track, q -> container.audioEngine.playTrack(track, q) },
                        onClearQueue = { container.audioEngine.playTrack(playbackState.currentTrack ?: return@QueueScreen) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("equalizer") {
                    EqualizerScreen(
                        config = eqConfig,
                        onToggleEnabled = { container.equalizerEngine.setEnabled(it) },
                        onBandGainChange = { band, gain -> container.equalizerEngine.setBandGain(band, gain) },
                        onBassBoostChange = { container.equalizerEngine.setBassBoost(it) },
                        onVirtualizerChange = { container.equalizerEngine.setVirtualizer(it) },
                        onPresetSelect = { container.equalizerEngine.applyPreset(it) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("lyrics") {
                    LyricsScreen(
                        track = playbackState.currentTrack,
                        lyrics = emptyList(),
                        currentPositionMs = playbackState.currentPositionMs,
                        onLineClick = { pos -> container.audioEngine.seekTo(pos) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("downloads") {
                    DownloadsScreen(
                        downloads = downloads,
                        isWifiOnly = isWifiOnly,
                        onToggleWifiOnly = { scope.launch { container.userPreferencesRepository.setWifiOnlyDownloads(it) } },
                        onDeleteDownload = { id -> scope.launch { container.downloadRepository.deleteDownload(id) } }
                    )
                }
            }
        }

        // Animated Fullscreen Now Playing Overlay
        AnimatedVisibility(
            visible = isNowPlayingExpanded && playbackState.currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            NowPlayingScreen(
                playbackState = playbackState,
                onPlayPause = { container.audioEngine.togglePlayPause() },
                onSeekTo = { container.audioEngine.seekTo(it) },
                onSkipNext = { container.audioEngine.skipToNext() },
                onSkipPrevious = { container.audioEngine.skipToPrevious() },
                onToggleShuffle = { container.audioEngine.toggleShuffle() },
                onCycleRepeat = { container.audioEngine.cycleRepeatMode() },
                onToggleFavorite = {
                    playbackState.currentTrack?.let { track ->
                        scope.launch { container.musicRepository.setFavorite(track.id, !track.isFavorite) }
                    }
                },
                onOpenQueue = {
                    isNowPlayingExpanded = false
                    navController.navigate("queue")
                },
                onOpenEqualizer = {
                    isNowPlayingExpanded = false
                    navController.navigate("equalizer")
                },
                onOpenLyrics = {
                    isNowPlayingExpanded = false
                    navController.navigate("lyrics")
                },
                onCollapse = { isNowPlayingExpanded = false }
            )
        }
    }
}
