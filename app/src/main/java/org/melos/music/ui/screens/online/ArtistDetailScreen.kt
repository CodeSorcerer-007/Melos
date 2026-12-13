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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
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
import org.melos.music.core.model.OnlineArtistProfile
import org.melos.music.core.model.OnlineArtistSummary
import org.melos.music.core.model.OnlineRelease
import org.melos.music.core.model.OnlineReleaseType
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.repository.MusicRepository
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.components.TrackListItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistDetailScreen(
    artistId: String,
    artistNameHint: String? = null,
    innerTubeClient: InnerTubeClient,
    musicRepository: MusicRepository,
    audioEngine: MelosAudioEngine,
    downloadManager: MelosDownloadManager,
    onAddToPlaylist: (Track) -> Unit,
    onNavigateToAlbum: (OnlineRelease) -> Unit,
    onNavigateToArtist: (OnlineArtistSummary) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val playbackState by audioEngine.playbackState.collectAsState()

    var profile by remember { mutableStateOf<OnlineArtistProfile?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(artistId) {
        isLoading = true
        errorMessage = null
        val loaded = innerTubeClient.getArtistProfile(artistId)
        if (loaded != null) {
            profile = loaded
        } else {
            errorMessage = "Could not load artist profile."
        }
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = profile?.name ?: artistNameHint ?: "Artist",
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

        val currentProfile = profile
        if (currentProfile == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = Icons.Default.Person,
                    title = "Artist Unavailable",
                    message = errorMessage ?: "Check your connection and try again."
                )
            }
            return@Scaffold
        }

        val topTracks = remember(currentProfile) { currentProfile.topSongs.map { it.track } }
        val albums = remember(currentProfile) {
            currentProfile.releases.filter { it.releaseType == OnlineReleaseType.ALBUM }
        }
        val singlesAndEps = remember(currentProfile) {
            currentProfile.releases.filter { it.releaseType != OnlineReleaseType.ALBUM }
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
                                .size(88.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!currentProfile.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = currentProfile.thumbnailUrl,
                                    contentDescription = currentProfile.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentProfile.name,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            currentProfile.monthlyListeners?.let { listeners ->
                                Text(
                                    text = listeners,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            currentProfile.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (topTracks.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { audioEngine.playTrack(topTracks.first(), topTracks) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Play Top Songs")
                            }
                            OutlinedButton(
                                onClick = {
                                    val shuffled = topTracks.shuffled()
                                    audioEngine.playTrack(shuffled.first(), shuffled)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Shuffle, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Shuffle")
                            }
                        }
                    }
                }
            }

            if (currentProfile.topSongs.isNotEmpty()) {
                item {
                    SectionHeading("Top Songs")
                }
                items(currentProfile.topSongs, key = { it.track.id }) { topItem ->
                    val track = topItem.track
                    TrackListItem(
                        track = track,
                        isPlaying = playbackState.currentTrack?.id == track.id,
                        onClick = { audioEngine.playTrack(track, topTracks) },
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
                        onDownload = { downloadManager.enqueueDownload(track) }
                    )
                }
            }

            if (albums.isNotEmpty()) {
                item {
                    SectionHeading("Albums")
                    ReleaseShelf(releases = albums, onReleaseClick = onNavigateToAlbum)
                }
            }

            if (singlesAndEps.isNotEmpty()) {
                item {
                    SectionHeading("Singles & EPs")
                    ReleaseShelf(releases = singlesAndEps, onReleaseClick = onNavigateToAlbum)
                }
            }

            if (currentProfile.relatedArtists.isNotEmpty()) {
                item {
                    SectionHeading("Related Artists")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(currentProfile.relatedArtists, key = { it.id }) { related ->
                            Column(
                                modifier = Modifier
                                    .width(96.dp)
                                    .clickable { onNavigateToArtist(related) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!related.thumbnailUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = related.thumbnailUrl,
                                            contentDescription = related.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.matchParentSize()
                                        )
                                    } else {
                                        Icon(Icons.Default.Person, contentDescription = null)
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = related.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
    )
}

@Composable
private fun ReleaseShelf(
    releases: List<OnlineRelease>,
    onReleaseClick: (OnlineRelease) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(releases, key = { it.id }) { release ->
            Column(
                modifier = Modifier
                    .width(136.dp)
                    .clickable { onReleaseClick(release) }
            ) {
                Box(
                    modifier = Modifier
                        .size(136.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!release.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = release.thumbnailUrl,
                            contentDescription = release.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    } else {
                        Icon(Icons.Default.Album, contentDescription = null, modifier = Modifier.size(36.dp))
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = release.year?.takeIf { it.isNotBlank() } ?: release.releaseType.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}
