package org.melos.music.ui.screens.online

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.melos.music.core.download.MelosDownloadManager
import org.melos.music.core.media.MelosAudioEngine
import org.melos.music.core.model.OnlineRelease
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.repository.MusicRepository
import org.melos.music.core.repository.PlaylistRepository
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.components.TrackListItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    innerTubeClient: InnerTubeClient,
    musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository,
    audioEngine: MelosAudioEngine,
    downloadManager: MelosDownloadManager,
    onAddToPlaylist: (Track) -> Unit,
    onNavigateToArtist: (channelId: String, nameHint: String?) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val playbackState by audioEngine.playbackState.collectAsState()

    var release by remember { mutableStateOf<OnlineRelease?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(albumId) {
        isLoading = true
        errorMessage = null
        val loaded = innerTubeClient.getAlbum(albumId)
        if (loaded != null) {
            release = loaded
        } else {
            errorMessage = "Could not load album tracks."
        }
        isLoading = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = release?.title ?: "Album",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Scaffold
        }

        val currentRelease = release
        if (currentRelease == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = Icons.Default.Album,
                    title = "Album Unavailable",
                    message = errorMessage ?: "Unable to fetch release info."
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 120.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(104.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!currentRelease.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentRelease.thumbnailUrl,
                                    contentDescription = currentRelease.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else {
                                Icon(Icons.Default.Album, contentDescription = null, modifier = Modifier.size(40.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentRelease.title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            currentRelease.artist?.takeIf { it.isNotBlank() }?.let { artistName ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = artistName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable(enabled = !currentRelease.artistId.isNullOrBlank()) {
                                        currentRelease.artistId?.let { cid -> onNavigateToArtist(cid, artistName) }
                                    }
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            val meta = listOfNotNull(
                                currentRelease.releaseType.name,
                                currentRelease.year?.takeIf { it.isNotBlank() },
                                "${currentRelease.tracks.size} tracks"
                            ).joinToString(" • ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (currentRelease.tracks.isNotEmpty()) {
                                    audioEngine.playTrack(currentRelease.tracks.first(), currentRelease.tracks)
                                }
                            },
                            enabled = currentRelease.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Play Album")
                        }
                        OutlinedButton(
                            onClick = {
                                if (currentRelease.tracks.isNotEmpty()) {
                                    val shuffled = currentRelease.tracks.shuffled()
                                    audioEngine.playTrack(shuffled.first(), shuffled)
                                }
                            },
                            enabled = currentRelease.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Shuffle, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Shuffle")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val created = playlistRepository.createPlaylist(
                                        name = currentRelease.title,
                                        description = "Album by ${currentRelease.artist.orEmpty()}",
                                        artworkUri = currentRelease.thumbnailUrl,
                                        sourceType = PlaylistSourceType.ONLINE_IMPORTED,
                                        externalId = currentRelease.id
                                    )
                                    playlistRepository.addTracksToPlaylist(created.id, currentRelease.tracks)
                                    snackbarHostState.showSnackbar("Saved album as playlist '${currentRelease.title}'")
                                }
                            },
                            enabled = currentRelease.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.BookmarkAdded, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Save Playlist")
                        }

                        OutlinedButton(
                            onClick = {
                                downloadManager.enqueuePlaylistDownload("album_${currentRelease.id}", currentRelease.tracks)
                                scope.launch {
                                    snackbarHostState.showSnackbar("Queued ${currentRelease.tracks.size} album tracks")
                                }
                            },
                            enabled = currentRelease.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Download All")
                        }
                    }
                }
            }

            items(currentRelease.tracks, key = { it.id }) { track ->
                TrackListItem(
                    track = track,
                    isPlaying = playbackState.currentTrack?.id == track.id,
                    onClick = { audioEngine.playTrack(track, currentRelease.tracks) },
                    onFavoriteClick = {
                        val nextFav = !track.isFavorite
                        scope.launch {
                            musicRepository.setFavoriteForTrack(track, nextFav)
                            audioEngine.syncFavoriteStatus(track.id, nextFav)
                        }
                    },
                    onPlayNext = { audioEngine.playNext(track) },
                    onAddToQueue = { audioEngine.addToQueue(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onDownload = { downloadManager.enqueueDownload(track) },
                    onGoToArtist = track.channelId?.let { cid ->
                        { onNavigateToArtist(cid, track.artist) }
                    }
                )
            }
        }
    }
}
