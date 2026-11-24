package org.melos.music.ui.screens.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.melos.music.core.model.Track
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.components.TrackListItem
import org.melos.music.ui.theme.HelveticaFontFamily
import org.melos.music.ui.theme.MelosCyan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(
    queue: List<Track>,
    currentTrackIndex: Int,
    isPlaying: Boolean,
    onTrackClick: (Track, List<Track>) -> Unit,
    onClearQueue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "Playing Queue (${queue.size})",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = HelveticaFontFamily,
                    color = MaterialTheme.colorScheme.onSurface
                )

                TextButton(onClick = onClearQueue) {
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = HelveticaFontFamily,
                        color = MelosCyan
                    )
                }
            }

            if (queue.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.QueueMusic,
                    title = "Queue is Empty",
                    message = "Pick any track from Home, Library, or Radio to start listening."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp)
                ) {
                    itemsIndexed(queue) { index, track ->
                        val isCurrent = index == currentTrackIndex
                        TrackListItem(
                            track = track,
                            isCurrentTrack = isCurrent,
                            isPlaying = isPlaying && isCurrent,
                            onClick = { onTrackClick(track, queue) },
                            onFavoriteToggle = {}
                        )
                    }
                }
            }
        }
    }
}
