package org.melos.music.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.melos.music.core.database.dao.SearchHistoryDao
import org.melos.music.core.database.entity.SearchHistoryEntity
import org.melos.music.core.model.MelosPlaybackState
import org.melos.music.core.model.OnlineArtistSummary
import org.melos.music.core.model.OnlinePlaylistSummary
import org.melos.music.core.model.OnlineRelease
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.repository.MusicRepository
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.components.TrackListItem

enum class SearchScopeTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
    LOCAL("On Device")
}

@Stable
class SearchUiStateHolder(initialOfflineMode: Boolean = false) {
    val queryState = mutableStateOf("")
    val submittedQueryState = mutableStateOf("")
    val activeTabState = mutableStateOf(if (initialOfflineMode) SearchScopeTab.LOCAL else SearchScopeTab.SONGS)
    val suggestionsState = mutableStateOf<List<String>>(emptyList())
    val localTracksState = mutableStateOf<List<Track>>(emptyList())
    val onlineSongsState = mutableStateOf<List<Track>>(emptyList())
    val onlineAlbumsState = mutableStateOf<List<OnlineRelease>>(emptyList())
    val onlineArtistsState = mutableStateOf<List<OnlineArtistSummary>>(emptyList())
    val onlinePlaylistsState = mutableStateOf<List<OnlinePlaylistSummary>>(emptyList())
    val isSearchingState = mutableStateOf(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    innerTubeClient: InnerTubeClient,
    musicRepository: MusicRepository,
    searchHistoryDao: SearchHistoryDao,
    playbackState: MelosPlaybackState,
    isOfflineMode: Boolean,
    searchState: SearchUiStateHolder = remember { SearchUiStateHolder(isOfflineMode) },
    onTrackClick: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onNavigateToArtist: (OnlineArtistSummary) -> Unit,
    onNavigateToAlbum: (OnlineRelease) -> Unit,
    onNavigateToOnlinePlaylist: (OnlinePlaylistSummary) -> Unit
) {
    val scope = rememberCoroutineScope()
    val history by searchHistoryDao.observeRecentQueries(20).collectAsState(initial = emptyList())

    var query by searchState.queryState
    var submittedQuery by searchState.submittedQueryState
    var activeTab by searchState.activeTabState

    var suggestions by searchState.suggestionsState
    var localTracks by searchState.localTracksState
    var onlineSongs by searchState.onlineSongsState
    var onlineAlbums by searchState.onlineAlbumsState
    var onlineArtists by searchState.onlineArtistsState
    var onlinePlaylists by searchState.onlinePlaylistsState
    var isSearching by searchState.isSearchingState

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    // Debounced live autocomplete suggestions + instant local search
    LaunchedEffect(query, isOfflineMode) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            suggestions = emptyList()
            localTracks = emptyList()
            return@LaunchedEffect
        }
        localTracks = musicRepository.search(trimmed)
        if (trimmed == submittedQuery) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        if (!isOfflineMode) {
            delay(280L)
            suggestions = innerTubeClient.getSearchSuggestions(trimmed)
        } else {
            suggestions = emptyList()
        }
    }

    fun executeSearch(targetQuery: String, tab: SearchScopeTab = activeTab) {
        val trimmed = targetQuery.trim()
        if (trimmed.isEmpty()) return
        dismissKeyboard()
        query = trimmed
        submittedQuery = trimmed
        suggestions = emptyList()

        scope.launch {
            searchHistoryDao.upsertQuery(SearchHistoryEntity(trimmed, System.currentTimeMillis()))
            localTracks = musicRepository.search(trimmed)
            if (isOfflineMode || tab == SearchScopeTab.LOCAL) {
                isSearching = false
                return@launch
            }
            isSearching = true
            when (tab) {
                SearchScopeTab.SONGS -> onlineSongs = innerTubeClient.searchSongs(trimmed)
                SearchScopeTab.ALBUMS -> onlineAlbums = innerTubeClient.searchAlbums(trimmed)
                SearchScopeTab.ARTISTS -> onlineArtists = innerTubeClient.searchArtists(trimmed)
                SearchScopeTab.PLAYLISTS -> onlinePlaylists = innerTubeClient.searchPlaylists(trimmed)
                SearchScopeTab.LOCAL -> Unit
            }
            isSearching = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search") },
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
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(if (isOfflineMode) "Search offline & local songs..." else "Songs, albums, artists, playlists...")
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = ""
                                submittedQuery = ""
                                suggestions = emptyList()
                                onlineSongs = emptyList()
                                onlineAlbums = emptyList()
                                onlineArtists = emptyList()
                                onlinePlaylists = emptyList()
                            }
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { executeSearch(query) }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchScopeTab.entries) { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = {
                            activeTab = tab
                            if (submittedQuery.isNotEmpty() || query.isNotBlank()) {
                                executeSearch(query.ifBlank { submittedQuery }, tab)
                            }
                        },
                        label = { Text(tab.label) }
                    )
                }
            }

            if (isOfflineMode && activeTab != SearchScopeTab.LOCAL) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Offline Mode is enabled. Online search is paused; showing On Device results under 'On Device'.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (isSearching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val imeCompact = maxHeight < 280.dp
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = if (imeCompact) 16.dp else 140.dp)
                ) {
                // Live autocomplete suggestions when typing
                if (suggestions.isNotEmpty() && query.trim() != submittedQuery) {
                    items(suggestions) { sug ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { executeSearch(sug) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(sug, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                // Recent search history when query is empty
                if (query.isBlank() && history.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Recent Searches",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { scope.launch { searchHistoryDao.clearAll() } }) {
                                Text("Clear")
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(history, key = { it.query }) { item ->
                                AssistChip(
                                    onClick = { executeSearch(item.query) },
                                    label = { Text(item.query) },
                                    leadingIcon = {
                                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { scope.launch { searchHistoryDao.deleteQuery(item.query) } },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Clear,
                                                contentDescription = "Remove",
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                // Results by active tab
                when (activeTab) {
                    SearchScopeTab.LOCAL -> {
                        if (localTracks.isEmpty() && query.isNotBlank()) {
                            item {
                                EmptySearchBox("No matching local or downloaded songs.")
                            }
                        } else {
                            items(localTracks, key = { "loc_${it.id}" }) { track ->
                                TrackListItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        dismissKeyboard()
                                        onTrackClick(track, localTracks)
                                    },
                                    onFavoriteClick = { onToggleFavorite(track) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onGoToArtist = track.channelId?.let { cid ->
                                        { onNavigateToArtist(OnlineArtistSummary(cid, track.artist)) }
                                    }
                                )
                            }
                        }
                    }

                    SearchScopeTab.SONGS -> {
                        val combined = if (onlineSongs.isNotEmpty()) onlineSongs else localTracks
                        if (combined.isEmpty() && submittedQuery.isNotBlank() && !isSearching) {
                            item { EmptySearchBox("No songs found for '$submittedQuery'.") }
                        } else {
                            items(combined, key = { "song_${it.id}" }) { track ->
                                TrackListItem(
                                    track = track,
                                    isPlaying = playbackState.currentTrack?.id == track.id,
                                    onClick = {
                                        dismissKeyboard()
                                        onTrackClick(track, combined)
                                    },
                                    onFavoriteClick = { onToggleFavorite(track) },
                                    onPlayNext = { onPlayNext(track) },
                                    onAddToQueue = { onAddToQueue(track) },
                                    onAddToPlaylist = { onAddToPlaylist(track) },
                                    onDownload = { onDownloadTrack(track) },
                                    onGoToArtist = track.channelId?.let { cid ->
                                        { onNavigateToArtist(OnlineArtistSummary(cid, track.artist)) }
                                    }
                                )
                            }
                        }
                    }

                    SearchScopeTab.ALBUMS -> {
                        if (onlineAlbums.isEmpty() && submittedQuery.isNotBlank() && !isSearching) {
                            item { EmptySearchBox("No albums found for '$submittedQuery'.") }
                        } else {
                            items(onlineAlbums, key = { "alb_${it.id}" }) { album ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dismissKeyboard()
                                            onNavigateToAlbum(album)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!album.thumbnailUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = album.thumbnailUrl,
                                                contentDescription = album.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            Icon(Icons.Default.Album, contentDescription = null)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            album.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            listOfNotNull(album.artist, album.year).joinToString(" • "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SearchScopeTab.ARTISTS -> {
                        if (onlineArtists.isEmpty() && submittedQuery.isNotBlank() && !isSearching) {
                            item { EmptySearchBox("No artists found for '$submittedQuery'.") }
                        } else {
                            items(onlineArtists, key = { "art_${it.id}" }) { artist ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dismissKeyboard()
                                            onNavigateToArtist(artist)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!artist.thumbnailUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = artist.thumbnailUrl,
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            Icon(Icons.Default.Person, contentDescription = null)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        artist.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }

                    SearchScopeTab.PLAYLISTS -> {
                        if (onlinePlaylists.isEmpty() && submittedQuery.isNotBlank() && !isSearching) {
                            item { EmptySearchBox("No playlists found for '$submittedQuery'.") }
                        } else {
                            items(onlinePlaylists, key = { "pl_${it.id}" }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dismissKeyboard()
                                            onNavigateToOnlinePlaylist(pl)
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!pl.thumbnailUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = pl.thumbnailUrl,
                                                contentDescription = pl.title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            pl.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        pl.author?.takeIf { it.isNotBlank() }?.let { author ->
                                            Text(
                                                author,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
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
        }
    }
}

@Composable
private fun EmptySearchBox(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center
    ) {
        EmptyStateView(
            icon = Icons.Default.Search,
            title = "No Results",
            message = message
        )
    }
}
