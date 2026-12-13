package org.melos.music.ui.screens.stats

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.melos.music.core.media.MelosAudioEngine
import org.melos.music.core.model.SongListenStat
import org.melos.music.core.model.Track
import org.melos.music.core.online.TrackMetadataFormatter
import org.melos.music.core.repository.MusicRepository
import org.melos.music.core.stats.ListeningStatsRepository
import org.melos.music.ui.components.EmptyStateView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeMachineScreen(
    statsRepository: ListeningStatsRepository,
    musicRepository: MusicRepository,
    audioEngine: MelosAudioEngine,
    onOpenWrapped: (year: Int) -> Unit,
    onBack: () -> Unit
) {
    val months by statsRepository.observeMonthlyStats().collectAsState(initial = emptyList())
    val allTracks by musicRepository.observeAllTracks().collectAsState(initial = emptyList())
    val trackById = remember(allTracks) { allTracks.associateBy { it.id } }

    val today = remember { LocalDate.now() }
    val wrappedYear = remember(today) { ListeningStatsRepository.annualWrappedYear(today) }
    val hasWrappedData = remember(months, wrappedYear) {
        months.any { it.monthKey.startsWith("$wrappedYear-") && (it.totalSeconds >= 60L || it.songs.any { s -> s.playCount > 0 }) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Time Machine & Recap") },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (hasWrappedData) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "$wrappedYear Wrapped",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Explore your top songs, top artists, listening milestones, and generate a shareable recap card.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { onOpenWrapped(wrappedYear) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("View $wrappedYear Wrapped")
                            }
                        }
                    }
                }
            }

            if (months.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateView(
                            icon = Icons.Default.Insights,
                            title = "No Listening History Yet",
                            message = "Play songs for 30+ seconds to build your monthly Time Machine and Wrapped recaps."
                        )
                    }
                }
            } else {
                items(months, key = { it.monthKey }) { month ->
                    val monthTitle = remember(month.monthKey) {
                        runCatching {
                            val ym = YearMonth.parse(month.monthKey)
                            "${ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${ym.year}"
                        }.getOrDefault(month.monthKey)
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = monthTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${month.displayMinutes} min",
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            month.songs.take(10).forEachIndexed { idx, stat ->
                                StatSongRow(
                                    rank = idx + 1,
                                    stat = stat,
                                    onPlay = {
                                        val playable = resolvePlayableTrack(stat, trackById)
                                        audioEngine.playTrack(playable)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatSongRow(
    rank: Int,
    stat: SongListenStat,
    onPlay: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$rank",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(28.dp)
        )
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center
        ) {
            if (!stat.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = stat.artworkUrl,
                    contentDescription = stat.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stat.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${stat.artist} • ${stat.playCount} ${if (stat.playCount == 1) "play" else "plays"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onPlay) {
            Icon(Icons.Default.PlayArrow, contentDescription = "Play", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun resolvePlayableTrack(stat: SongListenStat, trackById: Map<String, Track>): Track {
    trackById[stat.trackId]?.let { return it }
    val ytId = stat.trackId.removePrefix("yt_")
    return TrackMetadataFormatter.buildOnlineTrack(
        videoId = ytId,
        title = stat.title,
        artist = stat.artist,
        durationMs = stat.durationMs,
        artworkUrl = stat.artworkUrl
    )
}
