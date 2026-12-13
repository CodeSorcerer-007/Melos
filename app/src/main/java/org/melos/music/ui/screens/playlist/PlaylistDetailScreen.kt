package org.melos.music.ui.screens.playlist

import android.content.Intent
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.melos.music.core.download.MelosDownloadManager
import org.melos.music.core.media.MelosAudioEngine
import org.melos.music.core.model.OnlinePlaylistSummary
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.PlaylistSortOrder
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.playlist.PlaylistShareCodec
import org.melos.music.core.repository.MusicRepository
import org.melos.music.core.repository.PlaylistRepository
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.components.TrackListItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    playlistRepository: PlaylistRepository,
    musicRepository: MusicRepository,
    innerTubeClient: InnerTubeClient,
    audioEngine: MelosAudioEngine,
    downloadManager: MelosDownloadManager,
    onAddToPlaylist: (Track) -> Unit,
    onNavigateToArtist: (channelId: String, nameHint: String?) -> Unit,
    onBack: () -> Unit
) {
    val isOnlineMode = playlistId.startsWith("online:")
    val remoteId = remember(playlistId) { playlistId.removePrefix("online:") }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val playbackState by audioEngine.playbackState.collectAsState()
    val folders by playlistRepository.observeAllFolders().collectAsState(initial = emptyList())
    val allProgress by downloadManager.playlistProgress.collectAsState()

    var localPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var onlineSummary by remember { mutableStateOf<OnlinePlaylistSummary?>(null) }
    var isLoadingOnline by remember { mutableStateOf(isOnlineMode) }
    var onlineError by remember { mutableStateOf<String?>(null) }

    val localTracks by if (!isOnlineMode) {
        playlistRepository.observeTracksForPlaylist(playlistId).collectAsState(initial = emptyList())
    } else {
        remember { mutableStateOf(emptyList()) }
    }

    LaunchedEffect(playlistId) {
        if (isOnlineMode) {
            isLoadingOnline = true
            onlineError = null
            val loaded = innerTubeClient.getPlaylist(remoteId)
            if (loaded != null) {
                onlineSummary = loaded
            } else {
                onlineError = "Unable to load online playlist."
            }
            isLoadingOnline = false
        } else {
            localPlaylist = playlistRepository.getPlaylistById(playlistId)
        }
    }

    var sortOrder by remember { mutableStateOf(PlaylistSortOrder.DEFAULT) }
    var filterQuery by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val rawTracks = if (isOnlineMode) onlineSummary?.tracks.orEmpty() else localTracks
    val filteredTracks = remember(rawTracks, sortOrder, filterQuery) {
        val queried = if (filterQuery.isBlank()) {
            rawTracks
        } else {
            val q = filterQuery.trim().lowercase()
            rawTracks.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }
        when (sortOrder) {
            PlaylistSortOrder.DEFAULT -> queried
            PlaylistSortOrder.TITLE -> queried.sortedBy { it.title.lowercase() }
            PlaylistSortOrder.ARTIST -> queried.sortedBy { it.artist.lowercase() }
            PlaylistSortOrder.DATE_ADDED -> queried.sortedByDescending { it.dateAdded }
        }
    }

    val titleText = if (isOnlineMode) {
        onlineSummary?.title ?: "Playlist"
    } else {
        localPlaylist?.name ?: "Playlist"
    }
    val subtitleText = if (isOnlineMode) {
        onlineSummary?.author?.takeIf { it.isNotBlank() } ?: "${rawTracks.size} tracks"
    } else {
        localPlaylist?.description?.takeIf { it.isNotBlank() } ?: "${rawTracks.size} tracks"
    }
    val artworkUrl = if (isOnlineMode) onlineSummary?.thumbnailUrl else {
        localPlaylist?.artworkUri ?: rawTracks.firstOrNull()?.artworkUri?.toString()
    }
    val dlProgress = allProgress[playlistId]

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = titleText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!isOnlineMode && localPlaylist != null) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    val nowPinned = playlistRepository.togglePinPlaylist(playlistId)
                                    localPlaylist = playlistRepository.getPlaylistById(playlistId)
                                    val msg = if (localPlaylist?.isPinned == true) {
                                        "Pinned to Home"
                                    } else if (!nowPinned) {
                                        "Unpinned (max 5 pinned playlists)"
                                    } else {
                                        "Unpinned playlist"
                                    }
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = "Pin playlist",
                                tint = if (localPlaylist?.isPinned == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showRenameDialog = true }) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename playlist")
                        }
                        IconButton(onClick = { showFolderDialog = true }) {
                            Icon(Icons.Default.Folder, contentDescription = "Move to folder")
                        }
                        IconButton(
                            onClick = {
                                val pl = localPlaylist ?: return@IconButton
                                val code = PlaylistShareCodec.encode(pl, rawTracks)
                                clipboard.setText(AnnotatedString(code))
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, pl.name)
                                    putExtra(Intent.EXTRA_TEXT, code)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Playlist"))
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share playlist")
                        }
                        if (localPlaylist?.isSmart != true) {
                            IconButton(onClick = { showDeleteConfirm = true }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete playlist")
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (isLoadingOnline) {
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

        if (onlineError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                    title = "Failed to load playlist",
                    message = onlineError ?: "Try again later"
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
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!artworkUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = artworkUrl,
                                    contentDescription = titleText,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titleText,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val folderName = localPlaylist?.folderId?.let { fid ->
                                folders.firstOrNull { it.id == fid }?.name
                            }
                            if (!folderName.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Folder: $folderName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (filteredTracks.isNotEmpty()) {
                                    audioEngine.playTrack(filteredTracks.first(), filteredTracks)
                                }
                            },
                            enabled = filteredTracks.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Play")
                        }
                        OutlinedButton(
                            onClick = {
                                if (filteredTracks.isNotEmpty()) {
                                    val shuffled = filteredTracks.shuffled()
                                    audioEngine.playTrack(shuffled.first(), shuffled)
                                }
                            },
                            enabled = filteredTracks.isNotEmpty(),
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
                        if (isOnlineMode && onlineSummary != null) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val summary = onlineSummary ?: return@launch
                                        val created = playlistRepository.createPlaylist(
                                            name = summary.title,
                                            description = summary.author ?: "Imported online playlist",
                                            artworkUri = summary.thumbnailUrl,
                                            sourceType = PlaylistSourceType.ONLINE_IMPORTED,
                                            externalId = summary.id
                                        )
                                        playlistRepository.addTracksToPlaylist(created.id, summary.tracks)
                                        snackbarHostState.showSnackbar("Saved '${summary.title}' to Library")
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.BookmarkAdded, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Save to Library")
                            }
                        }

                        if (dlProgress == null || dlProgress.isFinished) {
                            OutlinedButton(
                                onClick = {
                                    downloadManager.enqueuePlaylistDownload(playlistId, filteredTracks)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Downloading ${filteredTracks.size} tracks")
                                    }
                                },
                                enabled = filteredTracks.any { it.canDownload || it.isOnlineTrack },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Download All")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { downloadManager.cancelPlaylistDownload(playlistId) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null)
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel (${dlProgress.completed}/${dlProgress.total})")
                            }
                        }
                    }

                    if (dlProgress != null && !dlProgress.isFinished) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                progress = {
                                    val done = dlProgress.completed + dlProgress.failed
                                    if (dlProgress.total > 0) done.toFloat() / dlProgress.total else 0f
                                },
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Downloaded ${dlProgress.completed} of ${dlProgress.total}" +
                                    if (dlProgress.failed > 0) " (${dlProgress.failed} failed)" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Search within playlist...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (filterQuery.isNotEmpty()) {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear filter")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val options = listOf(
                            PlaylistSortOrder.DEFAULT to "Default",
                            PlaylistSortOrder.TITLE to "Title",
                            PlaylistSortOrder.ARTIST to "Artist",
                            PlaylistSortOrder.DATE_ADDED to "Newest"
                        )
                        items(options) { (order, label) ->
                            FilterChip(
                                selected = sortOrder == order,
                                onClick = { sortOrder = order },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            if (filteredTracks.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                            title = if (rawTracks.isEmpty()) "Playlist is empty" else "No matching songs",
                            message = if (rawTracks.isEmpty()) {
                                "Use any track menu to add songs here."
                            } else {
                                "Try clearing your search filter."
                            }
                        )
                    }
                }
            } else {
                items(filteredTracks, key = { it.id }) { track ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrackListItem(
                            track = track,
                            isPlaying = playbackState.currentTrack?.id == track.id,
                            onClick = { audioEngine.playTrack(track, filteredTracks) },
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
                            onDownload = { downloadManager.enqueueDownload(track, playlistId = playlistId) },
                            onGoToArtist = track.channelId?.let { cid ->
                                { onNavigateToArtist(cid, track.artist) }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (!isOnlineMode) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        playlistRepository.removeTrackFromPlaylist(playlistId, track.id)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove from playlist",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRenameDialog && localPlaylist != null) {
        var newName by remember(localPlaylist) { mutableStateOf(localPlaylist?.name.orEmpty()) }
        var newDesc by remember(localPlaylist) { mutableStateOf(localPlaylist?.description.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Edit Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDesc,
                        onValueChange = { newDesc = it },
                        label = { Text("Description") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                playlistRepository.renamePlaylist(playlistId, trimmed, newDesc.trim())
                                localPlaylist = playlistRepository.getPlaylistById(playlistId)
                                showRenameDialog = false
                            }
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showFolderDialog && localPlaylist != null) {
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text("Move to Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (localPlaylist?.folderId == null) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                scope.launch {
                                    playlistRepository.movePlaylistToFolder(playlistId, null)
                                    localPlaylist = playlistRepository.getPlaylistById(playlistId)
                                    showFolderDialog = false
                                }
                            }
                    ) {
                        Text(
                            text = "No Folder (Root)",
                            modifier = Modifier.padding(12.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }
                    folders.forEach { folder ->
                        val selected = localPlaylist?.folderId == folder.id
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        playlistRepository.movePlaylistToFolder(playlistId, folder.id)
                                        localPlaylist = playlistRepository.getPlaylistById(playlistId)
                                        showFolderDialog = false
                                    }
                                }
                        ) {
                            Text(
                                text = folder.name,
                                modifier = Modifier.padding(12.dp),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text("Close") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Playlist?") },
            text = { Text("This deletes the playlist '${localPlaylist?.name}' from your library. Downloaded tracks remain available.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            playlistRepository.deletePlaylist(playlistId)
                            showDeleteConfirm = false
                            onBack()
                        }
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
