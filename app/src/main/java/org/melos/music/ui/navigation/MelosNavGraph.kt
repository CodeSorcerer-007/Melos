package org.melos.music.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.melos.music.MelosApplication
import org.melos.music.core.common.AudioFormatUtils
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Lyrics
import org.melos.music.core.model.RadioStation
import org.melos.music.core.model.Track
import org.melos.music.core.scanner.MediaStoreScanner
import org.melos.music.di.MelosContainer
import org.melos.music.ui.components.AddToPlaylistDialog
import org.melos.music.ui.components.MelosBottomNav
import org.melos.music.ui.components.MelosDestination
import org.melos.music.ui.components.MelosMiniPlayer
import org.melos.music.ui.screens.downloads.DownloadsScreen
import org.melos.music.ui.screens.equalizer.EqualizerScreen
import org.melos.music.ui.screens.home.HomeScreen
import org.melos.music.ui.screens.library.LibraryScreen
import org.melos.music.ui.screens.lyrics.LyricsScreen
import org.melos.music.ui.screens.nowplaying.NowPlayingScreen
import org.melos.music.ui.screens.online.AlbumDetailScreen
import org.melos.music.ui.screens.online.ArtistDetailScreen
import org.melos.music.ui.screens.playlist.ImportSpotifyPlaylistScreen
import org.melos.music.ui.screens.playlist.PlaylistDetailScreen
import org.melos.music.ui.screens.queue.QueueScreen
import org.melos.music.ui.screens.radio.RadioScreen
import org.melos.music.ui.screens.search.SearchScreen
import org.melos.music.ui.screens.search.SearchUiStateHolder
import org.melos.music.ui.screens.settings.SettingsScreen
import org.melos.music.ui.screens.stats.TimeMachineScreen
import org.melos.music.ui.screens.stats.WrappedScreen
import org.melos.music.ui.screens.sync.LocalSyncScreen

@Composable
fun MelosAppScaffold(
    app: MelosApplication,
    onScanMusic: () -> Unit = {}
) {
    MelosNavGraph(
        container = app.container,
        onRequestMediaScan = onScanMusic
    )
}

@Composable
fun MelosNavGraph(
    container: MelosContainer? = null,
    onRequestMediaScan: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val resolvedContainer = container ?: (context.applicationContext as MelosApplication).container
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: MelosDestination.Home.route

    val playbackState by resolvedContainer.audioEngine.playbackState.collectAsState()
    val equalizerConfig by resolvedContainer.equalizerEngine.config.collectAsState()
    val isOfflineMode by resolvedContainer.userPreferencesRepository.isOfflineMode.collectAsState(initial = false)
    val isWrappedEnabled by resolvedContainer.userPreferencesRepository.isWrappedEnabled.collectAsState(initial = true)

    val allPlaylists by resolvedContainer.playlistRepository.observeAllPlaylists().collectAsState(initial = emptyList())
    val pinnedPlaylists = remember(allPlaylists) { allPlaylists.filter { it.isPinned }.take(5) }
    val allTracks by resolvedContainer.musicRepository.observeAllTracks().collectAsState(initial = emptyList())
    val recentlyPlayed by resolvedContainer.musicRepository.observeRecentlyPlayed(20).collectAsState(initial = emptyList())
    val months by resolvedContainer.listeningStatsRepository.observeMonthlyStats().collectAsState(initial = emptyList())

    val curatedTracks = remember(allTracks) {
        allTracks.filter {
            it.sourceType == AudioSourceType.PUBLIC_DOMAIN || it.sourceType == AudioSourceType.CREATIVE_COMMONS
        }
    }

    var discoverTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var isDiscoverLoading by remember { mutableStateOf(false) }
    val searchUiState = remember { SearchUiStateHolder() }

    fun refreshDiscover() {
        if (isOfflineMode) return
        scope.launch {
            isDiscoverLoading = true
            discoverTracks = resolvedContainer.innerTubeClient.getDiscoverTracks(recentlyPlayed)
            isDiscoverLoading = false
        }
    }

    LaunchedEffect(isOfflineMode) {
        if (!isOfflineMode && discoverTracks.isEmpty()) {
            refreshDiscover()
        }
    }

    // Lyrics state synchronized with currently playing track
    var currentLyrics by remember { mutableStateOf<Lyrics?>(null) }
    var isLyricsLoading by remember { mutableStateOf(false) }
    var lyricsRefreshCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(playbackState.currentTrack?.id, lyricsRefreshCounter, isOfflineMode) {
        val track = playbackState.currentTrack
        if (track == null || track.sourceType == AudioSourceType.INTERNET_RADIO) {
            currentLyrics = null
            isLyricsLoading = false
        } else {
            isLyricsLoading = true
            currentLyrics = resolvedContainer.onlineLyricsRepository.getLyricsForTrack(
                track = track,
                forceRefresh = lyricsRefreshCounter > 0,
                allowNetwork = !isOfflineMode
            )
            isLyricsLoading = false
        }
    }

    var trackForPlaylistDialog by remember { mutableStateOf<Track?>(null) }

    val scanPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    fun runMediaScan() {
        scope.launch {
            val scanned = withContext(Dispatchers.IO) {
                MediaStoreScanner(context).scanAllAudio()
            }
            if (scanned.isNotEmpty()) {
                resolvedContainer.musicRepository.insertOrUpdateTracks(scanned)
                snackbarHostState.showSnackbar("Indexed ${scanned.size} local audio tracks")
            } else {
                snackbarHostState.showSnackbar("No local audio files found")
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            runMediaScan()
        } else {
            scope.launch { snackbarHostState.showSnackbar("Audio permission required to scan local files") }
        }
    }

    fun triggerScan() {
        if (onRequestMediaScan != null) {
            onRequestMediaScan()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, scanPermission) == PackageManager.PERMISSION_GRANTED
        if (granted) runMediaScan() else permissionLauncher.launch(scanPermission)
    }

    fun navigateToArtist(channelId: String, nameHint: String? = null) {
        val encodedId = Uri.encode(channelId)
        val encodedName = Uri.encode(nameHint.orEmpty())
        navController.navigate("artist/$encodedId?name=$encodedName")
    }

    fun navigateToAlbum(albumId: String) {
        navController.navigate("album/${Uri.encode(albumId)}")
    }

    fun navigateToPlaylist(playlistId: String) {
        navController.navigate("playlist/${Uri.encode(playlistId)}")
    }

    fun RadioStation.toRadioTrack(): Track = Track(
        id = "radio_$id",
        title = name,
        artist = country.ifBlank { "Live Internet Radio" },
        album = tags.firstOrNull() ?: "Radio",
        durationMs = 0L,
        mediaUri = Uri.parse(streamUrl),
        artworkUri = faviconUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
        sourceType = AudioSourceType.INTERNET_RADIO,
        isLive = true,
        audioQuality = AudioQuality(
            format = AudioFormatUtils.normalizeCodecLabel(codec),
            bitrateBps = bitrate * 1000
        )
    )

    fun playRadioStation(station: RadioStation, queueStations: List<RadioStation> = listOf(station)) {
        val queueTracks = (if (queueStations.isNotEmpty()) queueStations else listOf(station)).map { it.toRadioTrack() }
        val selected = queueTracks.firstOrNull { it.id == "radio_${station.id}" } ?: station.toRadioTrack()
        resolvedContainer.audioEngine.playTrack(selected, queueTracks)
    }

    LaunchedEffect(playbackState.errorMessage, currentRoute) {
        val errorMsg = playbackState.errorMessage
        if (!errorMsg.isNullOrBlank() && currentRoute != "now_playing") {
            val result = snackbarHostState.showSnackbar(
                message = errorMsg,
                actionLabel = "Retry",
                withDismissAction = true,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                resolvedContainer.audioEngine.retryCurrent()
            } else {
                resolvedContainer.audioEngine.clearError()
            }
        }
    }

    val mainTabRoutes = remember {
        setOf(
            MelosDestination.Home.route,
            MelosDestination.Search.route,
            MelosDestination.Library.route,
            MelosDestination.Radio.route,
            MelosDestination.Settings.route
        )
    }

    val hideBottomControlsRoutes = remember {
        setOf("now_playing", "equalizer", "lyrics", "wrapped/{year}")
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isCompactImeHeight = maxHeight < 500.dp
        val showBottomChrome = currentRoute !in hideBottomControlsRoutes && !isCompactImeHeight

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showBottomChrome) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        playbackState.currentTrack?.let { currentTrack ->
                            MelosMiniPlayer(
                                playbackState = playbackState,
                                onPlayPause = { resolvedContainer.audioEngine.togglePlayPause() },
                                onSkipNext = { resolvedContainer.audioEngine.skipToNext() },
                                onClick = { navController.navigate("now_playing") }
                            )
                        }
                        if (currentRoute in mainTabRoutes) {
                            MelosBottomNav(
                                currentRoute = currentRoute,
                                onNavigate = { route ->
                                    navController.navigate(route) {
                                        popUpTo(MelosDestination.Home.route) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                navController = navController,
                startDestination = MelosDestination.Home.route
            ) {
                composable(MelosDestination.Home.route) {
                    HomeScreen(
                        playbackState = playbackState,
                        pinnedPlaylists = pinnedPlaylists,
                        recentlyPlayed = recentlyPlayed,
                        curatedTracks = curatedTracks,
                        discoverTracks = discoverTracks,
                        isDiscoverLoading = isDiscoverLoading,
                        isOfflineMode = isOfflineMode,
                        isWrappedEnabled = isWrappedEnabled,
                        months = months,
                        onRefreshDiscover = { refreshDiscover() },
                        onTrackClick = { track, queue -> resolvedContainer.audioEngine.playTrack(track, queue) },
                        onToggleFavorite = { track ->
                            val next = !track.isFavorite
                            scope.launch {
                                resolvedContainer.musicRepository.setFavoriteForTrack(track, next)
                                resolvedContainer.audioEngine.syncFavoriteStatus(track.id, next)
                            }
                        },
                        onPlayNext = { resolvedContainer.audioEngine.playNext(it) },
                        onAddToQueue = { resolvedContainer.audioEngine.addToQueue(it) },
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onDownloadTrack = { resolvedContainer.downloadManager.enqueueDownload(it) },
                        onNavigateToArtist = { cid, name -> navigateToArtist(cid, name) },
                        onNavigateToPlaylist = { pid -> navigateToPlaylist(pid) },
                        onNavigateToTimeMachine = { navController.navigate("time_machine") },
                        onNavigateToWrapped = { year -> navController.navigate("wrapped/$year") },
                        onNavigateToSearch = {
                            navController.navigate(MelosDestination.Search.route) {
                                popUpTo(MelosDestination.Home.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onNavigateToDownloads = { navController.navigate("downloads") }
                    )
                }

                composable(MelosDestination.Search.route) {
                    SearchScreen(
                        innerTubeClient = resolvedContainer.innerTubeClient,
                        musicRepository = resolvedContainer.musicRepository,
                        searchHistoryDao = resolvedContainer.searchHistoryDao,
                        playbackState = playbackState,
                        isOfflineMode = isOfflineMode,
                        searchState = searchUiState,
                        onTrackClick = { track, queue -> resolvedContainer.audioEngine.playTrack(track, queue) },
                        onToggleFavorite = { track ->
                            val next = !track.isFavorite
                            scope.launch {
                                resolvedContainer.musicRepository.setFavoriteForTrack(track, next)
                                resolvedContainer.audioEngine.syncFavoriteStatus(track.id, next)
                            }
                        },
                        onPlayNext = { resolvedContainer.audioEngine.playNext(it) },
                        onAddToQueue = { resolvedContainer.audioEngine.addToQueue(it) },
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onDownloadTrack = { resolvedContainer.downloadManager.enqueueDownload(it) },
                        onNavigateToArtist = { artist -> navigateToArtist(artist.id, artist.name) },
                        onNavigateToAlbum = { album -> navigateToAlbum(album.id) },
                        onNavigateToOnlinePlaylist = { pl -> navigateToPlaylist("online:${pl.id}") }
                    )
                }

                composable(MelosDestination.Library.route) {
                    LibraryScreen(
                        musicRepository = resolvedContainer.musicRepository,
                        playlistRepository = resolvedContainer.playlistRepository,
                        innerTubeClient = resolvedContainer.innerTubeClient,
                        audioEngine = resolvedContainer.audioEngine,
                        downloadManager = resolvedContainer.downloadManager,
                        onScanDeviceMedia = { triggerScan() },
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onNavigateToPlaylist = { pid -> navigateToPlaylist(pid) },
                        onNavigateToImportCsv = { navController.navigate("import_csv") },
                        onNavigateToDownloads = { navController.navigate("downloads") },
                        onNavigateToArtistOnline = { cid, name -> navigateToArtist(cid, name) }
                    )
                }

                composable(MelosDestination.Radio.route) {
                    RadioScreen(
                        radioStationRepository = resolvedContainer.radioStationRepository,
                        playbackState = playbackState,
                        isOfflineMode = isOfflineMode,
                        onPlayStation = { station, queue -> playRadioStation(station, queue) }
                    )
                }

                composable(MelosDestination.Settings.route) {
                    SettingsScreen(
                        preferencesRepository = resolvedContainer.userPreferencesRepository,
                        backupRestoreManager = resolvedContainer.backupRestoreManager,
                        onOpenEqualizer = { navController.navigate("equalizer") },
                        onOpenDownloads = { navController.navigate("downloads") },
                        onOpenTimeMachine = { navController.navigate("time_machine") },
                        onOpenLocalSync = { navController.navigate("local_sync") }
                    )
                }

                composable("now_playing") {
                    NowPlayingScreen(
                        playbackState = playbackState,
                        onPlayPause = { resolvedContainer.audioEngine.togglePlayPause() },
                        onSkipNext = { resolvedContainer.audioEngine.skipToNext() },
                        onSkipPrevious = { resolvedContainer.audioEngine.skipToPrevious() },
                        onSeekTo = { resolvedContainer.audioEngine.seekTo(it) },
                        onToggleShuffle = { resolvedContainer.audioEngine.toggleShuffle() },
                        onCycleRepeat = { resolvedContainer.audioEngine.cycleRepeatMode() },
                        onToggleFavorite = { track ->
                            val next = !track.isFavorite
                            scope.launch {
                                resolvedContainer.musicRepository.setFavoriteForTrack(track, next)
                                resolvedContainer.audioEngine.syncFavoriteStatus(track.id, next)
                            }
                        },
                        onDownloadTrack = { resolvedContainer.downloadManager.enqueueDownload(it) },
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onSetPlaybackSpeed = { resolvedContainer.audioEngine.setPlaybackSpeed(it) },
                        onSetPitch = { resolvedContainer.audioEngine.setPitch(it) },
                        onSetSleepTimer = { resolvedContainer.audioEngine.setSleepTimer(it) },
                        onCancelSleepTimer = { resolvedContainer.audioEngine.cancelSleepTimer() },
                        onSetAbRepeatA = { resolvedContainer.audioEngine.setAbRepeatA(it) },
                        onSetAbRepeatB = { resolvedContainer.audioEngine.setAbRepeatB(it) },
                        onOpenLyrics = { navController.navigate("lyrics") },
                        onOpenEqualizer = { navController.navigate("equalizer") },
                        onOpenQueue = { navController.navigate("queue") },
                        onOpenArtist = { cid, name -> navigateToArtist(cid, name) },
                        onRetryPlayback = { resolvedContainer.audioEngine.retryCurrent() },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("equalizer") {
                    EqualizerScreen(
                        config = equalizerConfig,
                        onToggleEnabled = { resolvedContainer.equalizerEngine.setEnabled(it) },
                        onSelectPreset = { resolvedContainer.equalizerEngine.applyPreset(it) },
                        onBandGainChanged = { idx, gain -> resolvedContainer.equalizerEngine.setBandGain(idx, gain) },
                        onBassBoostChanged = { resolvedContainer.equalizerEngine.setBassBoost(it) },
                        onVirtualizerChanged = { resolvedContainer.equalizerEngine.setVirtualizer(it) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("lyrics") {
                    LyricsScreen(
                        track = playbackState.currentTrack,
                        lyrics = currentLyrics?.lines.orEmpty(),
                        currentPositionMs = playbackState.currentPositionMs,
                        onLineClick = { resolvedContainer.audioEngine.seekTo(it) },
                        onBack = { navController.popBackStack() },
                        lyricsObj = currentLyrics,
                        isLoading = isLyricsLoading,
                        onRefresh = { lyricsRefreshCounter++ }
                    )
                }

                composable("queue") {
                    QueueScreen(
                        playbackState = playbackState,
                        onSelectTrack = { track, queue -> resolvedContainer.audioEngine.playTrack(track, queue) },
                        onMoveItem = { from, to -> resolvedContainer.audioEngine.moveQueueItem(from, to) },
                        onRemoveAt = { resolvedContainer.audioEngine.removeFromQueue(it) },
                        onClearQueue = { resolvedContainer.audioEngine.clearQueueKeepingCurrent() },
                        onToggleFavorite = { track ->
                            val next = !track.isFavorite
                            scope.launch {
                                resolvedContainer.musicRepository.setFavoriteForTrack(track, next)
                                resolvedContainer.audioEngine.syncFavoriteStatus(track.id, next)
                            }
                        },
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("downloads") {
                    DownloadsScreen(
                        downloadRepository = resolvedContainer.downloadRepository,
                        downloadManager = resolvedContainer.downloadManager,
                        onPlayDownloadedItem = { item ->
                            scope.launch {
                                val track = resolvedContainer.musicRepository.getTrackById(item.trackId)
                                if (track != null) {
                                    resolvedContainer.audioEngine.playTrack(track)
                                }
                            }
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "playlist/{playlistId}",
                    arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
                ) { entry ->
                    val playlistId = entry.arguments?.getString("playlistId").orEmpty()
                    PlaylistDetailScreen(
                        playlistId = playlistId,
                        playlistRepository = resolvedContainer.playlistRepository,
                        musicRepository = resolvedContainer.musicRepository,
                        innerTubeClient = resolvedContainer.innerTubeClient,
                        audioEngine = resolvedContainer.audioEngine,
                        downloadManager = resolvedContainer.downloadManager,
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onNavigateToArtist = { cid, name -> navigateToArtist(cid, name) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "artist/{artistId}?name={name}",
                    arguments = listOf(
                        navArgument("artistId") { type = NavType.StringType },
                        navArgument("name") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    val artistId = entry.arguments?.getString("artistId").orEmpty()
                    val artistName = entry.arguments?.getString("name")?.takeIf { it.isNotBlank() }
                    ArtistDetailScreen(
                        artistId = artistId,
                        artistNameHint = artistName,
                        innerTubeClient = resolvedContainer.innerTubeClient,
                        musicRepository = resolvedContainer.musicRepository,
                        audioEngine = resolvedContainer.audioEngine,
                        downloadManager = resolvedContainer.downloadManager,
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onNavigateToAlbum = { rel -> navigateToAlbum(rel.id) },
                        onNavigateToArtist = { relArtist -> navigateToArtist(relArtist.id, relArtist.name) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "album/{albumId}",
                    arguments = listOf(navArgument("albumId") { type = NavType.StringType })
                ) { entry ->
                    val albumId = entry.arguments?.getString("albumId").orEmpty()
                    AlbumDetailScreen(
                        albumId = albumId,
                        innerTubeClient = resolvedContainer.innerTubeClient,
                        musicRepository = resolvedContainer.musicRepository,
                        playlistRepository = resolvedContainer.playlistRepository,
                        audioEngine = resolvedContainer.audioEngine,
                        downloadManager = resolvedContainer.downloadManager,
                        onAddToPlaylist = { trackForPlaylistDialog = it },
                        onNavigateToArtist = { cid, name -> navigateToArtist(cid, name) },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("import_csv") {
                    ImportSpotifyPlaylistScreen(
                        innerTubeClient = resolvedContainer.innerTubeClient,
                        playlistRepository = resolvedContainer.playlistRepository,
                        onImportComplete = { createdId ->
                            navController.popBackStack()
                            navigateToPlaylist(createdId)
                        },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("time_machine") {
                    TimeMachineScreen(
                        statsRepository = resolvedContainer.listeningStatsRepository,
                        musicRepository = resolvedContainer.musicRepository,
                        audioEngine = resolvedContainer.audioEngine,
                        onOpenWrapped = { year -> navController.navigate("wrapped/$year") },
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = "wrapped/{year}",
                    arguments = listOf(navArgument("year") { type = NavType.IntType })
                ) { entry ->
                    val year = entry.arguments?.getInt("year") ?: 2026
                    WrappedScreen(
                        year = year,
                        statsRepository = resolvedContainer.listeningStatsRepository,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable("local_sync") {
                    LocalSyncScreen(
                        localSyncManager = resolvedContainer.localSyncManager,
                        preferencesRepository = resolvedContainer.userPreferencesRepository,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
        }
    }

    trackForPlaylistDialog?.let { selectedTrack ->
        AddToPlaylistDialog(
            track = selectedTrack,
            playlists = allPlaylists.filter { !it.isSmart },
            onSelectPlaylist = { playlist ->
                scope.launch {
                    resolvedContainer.playlistRepository.addTracksToPlaylist(playlist.id, listOf(selectedTrack))
                    trackForPlaylistDialog = null
                    snackbarHostState.showSnackbar("Added '${selectedTrack.title}' to '${playlist.name}'")
                }
            },
            onCreateAndAdd = { newName ->
                scope.launch {
                    val created = resolvedContainer.playlistRepository.createPlaylist(
                        name = newName,
                        artworkUri = selectedTrack.artworkUri?.toString()
                    )
                    resolvedContainer.playlistRepository.addTracksToPlaylist(created.id, listOf(selectedTrack))
                    trackForPlaylistDialog = null
                    snackbarHostState.showSnackbar("Added to new playlist '$newName'")
                }
            },
            onDismiss = { trackForPlaylistDialog = null }
        )
    }
}
