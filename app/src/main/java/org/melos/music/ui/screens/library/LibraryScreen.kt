package org.melos.music.ui.screens.library

import android.net.Uri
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import org.melos.music.core.model.PlaylistFolder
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
fun LibraryScreen(
    musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository,
    innerTubeClient: InnerTubeClient,
    audioEngine: MelosAudioEngine,
    downloadManager: MelosDownloadManager,
    onScanDeviceMedia: () -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onNavigateToPlaylist: (String) -> Unit,
    onNavigateToImportCsv: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToArtistOnline: (String, String?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val playbackState by audioEngine.playbackState.collectAsState()
    val allTracks by musicRepository.observeAllTracks().collectAsState(initial = emptyList())
    val favoriteTracks by musicRepository.observeFavoriteTracks().collectAsState(initial = emptyList())
    val playlists by playlistRepository.observeAllPlaylists().collectAsState(initial = emptyList())
    val folders by playlistRepository.observeAllFolders().collectAsState(initial = emptyList())
    val albums by musicRepository.observeAlbums().collectAsState(initial = emptyList())
    val artists by musicRepository.observeArtists().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tracks", "Favorites", "Playlists", "Albums", "Artists")

    var selectedFolderFilter by remember { mutableStateOf<String?>(null) } // null = All, "" = Root Only, id = folder
    var selectedAlbumTitle by remember { mutableStateOf<String?>(null) }
    var selectedArtistName by remember { mutableStateOf<String?>(null) }

    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var folderToEdit by remember { mutableStateOf<PlaylistFolder?>(null) }
    var showImportLinkDialog by remember { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Library") },
                actions = {
                    IconButton(onClick = onNavigateToDownloads) {
                        Icon(Icons.Default.DownloadDone, contentDescription = "Downloads")
                    }
                    IconButton(onClick = onScanDeviceMedia) {
                        Icon(Icons.Default.Refresh, contentDescription = "Scan Local Audio")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            selectedAlbumTitle = null
                            selectedArtistName = null
                        },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    if (allTracks.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.MusicNote,
                            title = "No Tracks in Library",
                            message = "Scan your device storage or stream songs from Search."
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                            items(allTracks, key = { it.id }) { track ->
                                LibraryTrackItem(
                                    track = track,
                                    queue = allTracks,
                                    currentTrackId = playbackState.currentTrack?.id,
                                    musicRepository = musicRepository,
                                    audioEngine = audioEngine,
                                    downloadManager = downloadManager,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onNavigateToArtistOnline = onNavigateToArtistOnline,
                                    scope = scope
                                )
                            }
                        }
                    }
                }

                1 -> {
                    if (favoriteTracks.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.Favorite,
                            title = "No Favorite Songs",
                            message = "Tap the heart icon on any track to keep it here."
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                            items(favoriteTracks, key = { it.id }) { track ->
                                LibraryTrackItem(
                                    track = track,
                                    queue = favoriteTracks,
                                    currentTrackId = playbackState.currentTrack?.id,
                                    musicRepository = musicRepository,
                                    audioEngine = audioEngine,
                                    downloadManager = downloadManager,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onNavigateToArtistOnline = onNavigateToArtistOnline,
                                    scope = scope
                                )
                            }
                        }
                    }
                }

                2 -> {
                    val displayedPlaylists = remember(playlists, selectedFolderFilter) {
                        when (selectedFolderFilter) {
                            null -> playlists
                            "" -> playlists.filter { it.folderId == null }
                            else -> playlists.filter { it.folderId == selectedFolderFilter }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 140.dp)
                    ) {
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item {
                                    AssistChip(
                                        onClick = { showNewPlaylistDialog = true },
                                        label = { Text("New Playlist") },
                                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = { showNewFolderDialog = true },
                                        label = { Text("New Folder") },
                                        leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = onNavigateToImportCsv,
                                        label = { Text("Spotify CSV") },
                                        leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = { showImportLinkDialog = true },
                                        label = { Text("Share / YT URL") },
                                        leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }

                        if (folders.isNotEmpty()) {
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        FilterChip(
                                            selected = selectedFolderFilter == null,
                                            onClick = { selectedFolderFilter = null },
                                            label = { Text("All") }
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = selectedFolderFilter == "",
                                            onClick = { selectedFolderFilter = "" },
                                            label = { Text("Unsorted") }
                                        )
                                    }
                                    items(folders, key = { it.id }) { folder ->
                                        FilterChip(
                                            selected = selectedFolderFilter == folder.id,
                                            onClick = { selectedFolderFilter = folder.id },
                                            label = { Text(folder.name) },
                                            leadingIcon = {
                                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                                            },
                                            trailingIcon = {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    contentDescription = "Manage folder",
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clickable { folderToEdit = folder }
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        if (displayedPlaylists.isEmpty()) {
                            item {
                                EmptyStateView(
                                    icon = Icons.AutoMirrored.Filled.QueueMusic,
                                    title = "No Playlists Here",
                                    message = "Create a playlist or import one from Spotify CSV / share link."
                                )
                            }
                        } else {
                            items(displayedPlaylists, key = { it.id }) { playlist ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 5.dp)
                                        .clickable { onNavigateToPlaylist(playlist.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MaterialTheme.colorScheme.surface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!playlist.artworkUri.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = playlist.artworkUri,
                                                    contentDescription = playlist.name,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.matchParentSize()
                                                )
                                            } else {
                                                Icon(
                                                    Icons.AutoMirrored.Filled.QueueMusic,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = playlist.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (playlist.isPinned) {
                                                    Icon(
                                                        Icons.Default.PushPin,
                                                        contentDescription = "Pinned",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${playlist.trackCount} tracks" +
                                                    if (playlist.description.isNotBlank()) " • ${playlist.description}" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    val albumFilter = selectedAlbumTitle
                    if (albumFilter != null) {
                        val tracksInAlbum = allTracks.filter { it.album == albumFilter }
                        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(albumFilter, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { selectedAlbumTitle = null }) { Text("All Albums") }
                                }
                            }
                            items(tracksInAlbum, key = { it.id }) { track ->
                                LibraryTrackItem(
                                    track = track,
                                    queue = tracksInAlbum,
                                    currentTrackId = playbackState.currentTrack?.id,
                                    musicRepository = musicRepository,
                                    audioEngine = audioEngine,
                                    downloadManager = downloadManager,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onNavigateToArtistOnline = onNavigateToArtistOnline,
                                    scope = scope
                                )
                            }
                        }
                    } else if (albums.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.Album,
                            title = "No Albums",
                            message = "Albums from scanned or saved tracks appear here."
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                            items(albums, key = { it.id }) { album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedAlbumTitle = album.title }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (album.artworkUri != null) {
                                            AsyncImage(
                                                model = album.artworkUri,
                                                contentDescription = album.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            Icon(Icons.Default.Album, contentDescription = null)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(album.title, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${album.artist} • ${album.trackCount} tracks",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    val artistFilter = selectedArtistName
                    if (artistFilter != null) {
                        val tracksByArtist = allTracks.filter { it.artist == artistFilter }
                        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(artistFilter, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    TextButton(onClick = { selectedArtistName = null }) { Text("All Artists") }
                                }
                            }
                            items(tracksByArtist, key = { it.id }) { track ->
                                LibraryTrackItem(
                                    track = track,
                                    queue = tracksByArtist,
                                    currentTrackId = playbackState.currentTrack?.id,
                                    musicRepository = musicRepository,
                                    audioEngine = audioEngine,
                                    downloadManager = downloadManager,
                                    onAddToPlaylist = onAddToPlaylist,
                                    onNavigateToArtistOnline = onNavigateToArtistOnline,
                                    scope = scope
                                )
                            }
                        }
                    } else if (artists.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.Person,
                            title = "No Artists",
                            message = "Artists in your library will appear here."
                        )
                    } else {
                        LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                            items(artists, key = { it.id }) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedArtistName = artist.name }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (artist.artworkUri != null) {
                                            AsyncImage(
                                                model = artist.artworkUri,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            Icon(Icons.Default.Person, contentDescription = null)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column {
                                        Text(artist.name, fontWeight = FontWeight.Medium)
                                        Text(
                                            "${artist.trackCount} tracks • ${artist.albumCount} albums",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewPlaylistDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            title = { Text("Create Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Playlist name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                val folderId = selectedFolderFilter?.takeIf { it.isNotEmpty() }
                                val created = playlistRepository.createPlaylist(
                                    name = trimmed,
                                    description = desc.trim(),
                                    folderId = folderId
                                )
                                showNewPlaylistDialog = false
                                onNavigateToPlaylist(created.id)
                            }
                        }
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Playlist Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = folderName.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                playlistRepository.createFolder(trimmed)
                                showNewFolderDialog = false
                            }
                        }
                    },
                    enabled = folderName.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    folderToEdit?.let { target ->
        var newName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { folderToEdit = null },
            title = { Text("Manage Folder") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newName.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                playlistRepository.renameFolder(target.id, trimmed)
                                folderToEdit = null
                            }
                        }
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            if (selectedFolderFilter == target.id) selectedFolderFilter = null
                            playlistRepository.deleteFolder(target.id)
                            folderToEdit = null
                        }
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(4.dp))
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    if (showImportLinkDialog) {
        var rawInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportLinkDialog = false },
            title = { Text("Import Share Code or Playlist URL") },
            text = {
                OutlinedTextField(
                    value = rawInput,
                    onValueChange = { rawInput = it },
                    label = { Text("melos://playlist/... or YouTube playlist URL") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val input = rawInput.trim()
                        showImportLinkDialog = false
                        scope.launch {
                            val decoded = PlaylistShareCodec.decode(input)
                            if (decoded != null) {
                                val created = playlistRepository.createPlaylist(
                                    name = decoded.name,
                                    description = decoded.description,
                                    artworkUri = decoded.artworkUri,
                                    sourceType = PlaylistSourceType.ONLINE_IMPORTED
                                )
                                playlistRepository.addTracksToPlaylist(created.id, decoded.tracks)
                                snackbarHostState.showSnackbar("Imported shared playlist '${decoded.name}'")
                                onNavigateToPlaylist(created.id)
                                return@launch
                            }
                            val ytPlaylistId = extractYoutubePlaylistId(input)
                            if (!ytPlaylistId.isNullOrBlank()) {
                                val onlinePl = innerTubeClient.getPlaylist(ytPlaylistId)
                                if (onlinePl != null && onlinePl.tracks.isNotEmpty()) {
                                    val created = playlistRepository.createPlaylist(
                                        name = onlinePl.title,
                                        description = onlinePl.author.orEmpty(),
                                        artworkUri = onlinePl.thumbnailUrl,
                                        sourceType = PlaylistSourceType.ONLINE_IMPORTED,
                                        externalId = onlinePl.id
                                    )
                                    playlistRepository.addTracksToPlaylist(created.id, onlinePl.tracks)
                                    snackbarHostState.showSnackbar("Imported '${onlinePl.title}'")
                                    onNavigateToPlaylist(created.id)
                                } else {
                                    snackbarHostState.showSnackbar("Could not fetch playlist tracks from YouTube URL.")
                                }
                            } else {
                                snackbarHostState.showSnackbar("Unrecognized share code or YouTube playlist link.")
                            }
                        }
                    },
                    enabled = rawInput.isNotBlank()
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportLinkDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LibraryTrackItem(
    track: Track,
    queue: List<Track>,
    currentTrackId: String?,
    musicRepository: MusicRepository,
    audioEngine: MelosAudioEngine,
    downloadManager: MelosDownloadManager,
    onAddToPlaylist: (Track) -> Unit,
    onNavigateToArtistOnline: (String, String?) -> Unit,
    scope: kotlinx.coroutines.CoroutineScope
) {
    TrackListItem(
        track = track,
        isPlaying = currentTrackId == track.id,
        onClick = { audioEngine.playTrack(track, queue) },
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
            { onNavigateToArtistOnline(cid, track.artist) }
        }
    )
}

private fun extractYoutubePlaylistId(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isBlank()) return null
    val listParam = runCatching { Uri.parse(trimmed).getQueryParameter("list") }.getOrNull()
    if (!listParam.isNullOrBlank()) return listParam
    if (trimmed.startsWith("PL") || trimmed.startsWith("OLAK5uy_") || trimmed.startsWith("VL")) {
        return trimmed.removePrefix("VL")
    }
    return null
}
