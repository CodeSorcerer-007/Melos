package org.melos.music.ui.screens.nowplaying

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import java.util.Locale
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.melos.music.R
import org.melos.music.core.common.AudioFormatUtils
import org.melos.music.core.common.TimeUtils
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.MelosPlaybackState
import org.melos.music.core.model.RepeatMode
import org.melos.music.core.model.Track
import org.melos.music.ui.theme.MelosGoldHiRes
import org.melos.music.ui.theme.MelosGreenLossless

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NowPlayingScreen(
    playbackState: MelosPlaybackState,
    onPlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onSetPitch: (Float) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSetAbRepeatA: (Long?) -> Unit,
    onSetAbRepeatB: (Long?) -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenArtist: (channelId: String, artistName: String) -> Unit,
    onRetryPlayback: () -> Unit = {},
    onBack: () -> Unit
) {
    val track = playbackState.currentTrack
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var showSpeedPitchDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }

    val durationMs = playbackState.durationMs.coerceAtLeast(track?.durationMs ?: 0L)
    val currentFraction = if (durationMs > 0L) {
        (playbackState.currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val displayFraction = if (isScrubbing) scrubFraction else currentFraction
    val displayPositionMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else playbackState.currentPositionMs

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Now Playing",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        playbackState.sleepTimerRemainingSeconds?.let { sec ->
                            Text(
                                text = "Sleep timer: ${TimeUtils.formatDuration(sec * 1000L)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (track != null && !track.channelId.isNullOrBlank()) {
                        IconButton(onClick = { onOpenArtist(track.channelId, track.artist) }) {
                            Icon(Icons.Default.Person, contentDescription = "Go to Artist")
                        }
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = stringResource(R.string.player_queue))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (track == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Nothing is currently playing.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.76f)
                    .heightIn(max = 310.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (track.artworkUri != null) {
                    AsyncImage(
                        model = track.artworkUri,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(84.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val displayFormat = AudioFormatUtils.normalizeCodecLabel(track.audioQuality.format)
                val isUnresolvedOnlinePlaceholder = displayFormat.equals("Stream", ignoreCase = true) &&
                    track.audioQuality.bitrateBps <= 0 &&
                    track.sourceType == AudioSourceType.ONLINE_STREAM
                if (!isUnresolvedOnlinePlaceholder) {
                    val losslessTag = if (track.audioQuality.isHiRes) {
                        stringResource(R.string.quality_hi_res)
                    } else {
                        stringResource(R.string.quality_lossless)
                    }
                    val qualityText = buildString {
                        append(displayFormat)
                        if (track.audioQuality.bitrateBps > 0 && !track.isLive) {
                            append(" ${track.audioQuality.bitrateBps / 1000}kbps")
                        }
                        if (track.audioQuality.isLossless) {
                            append(" • $losslessTag")
                        }
                    }
                    val badgeColor = when {
                        track.audioQuality.isHiRes -> MelosGoldHiRes
                        track.audioQuality.isLossless -> MelosGreenLossless
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = badgeColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = qualityText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (playbackState.isBuffering) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (playbackState.currentPositionMs == 0L && playbackState.isPlaying) {
                                    "Loading stream…"
                                } else {
                                    "Buffering…"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    val srcLabel = when (track.sourceType) {
                        AudioSourceType.LOCAL_STORAGE -> stringResource(R.string.source_local)
                        AudioSourceType.DOWNLOADED -> stringResource(R.string.source_download)
                        AudioSourceType.ONLINE_STREAM -> if (track.localFileUri != null) "Offline" else "Stream"
                        AudioSourceType.INTERNET_RADIO -> stringResource(R.string.source_radio)
                        AudioSourceType.CREATIVE_COMMONS -> stringResource(R.string.source_creative_commons)
                        AudioSourceType.PUBLIC_DOMAIN -> stringResource(R.string.source_public_domain)
                    }
                    Text(
                        text = srcLabel,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                if (playbackState.activeSponsorSegments.isNotEmpty() && playbackState.isSponsorBlockEnabled) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = playbackState.lastSkippedSponsorLabel
                                ?: "SponsorBlock: ${playbackState.activeSponsorSegments.size} segment(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onToggleFavorite(track) }) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Favorite",
                        tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            playbackState.errorMessage?.let { errorMsg ->
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = onRetryPlayback) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Retry")
                            }
                            if (playbackState.queue.size > 1) {
                                TextButton(onClick = onSkipNext) {
                                    Text("Next Track")
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Slider(
                value = displayFraction,
                onValueChange = {
                    isScrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    val target = (scrubFraction * durationMs).toLong()
                    isScrubbing = false
                    onSeekTo(target)
                },
                enabled = durationMs > 0L && !track.isLive,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (track.isLive) "LIVE" else TimeUtils.formatDuration(displayPositionMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (durationMs > 0L && !track.isLive) TimeUtils.formatDuration(durationMs) else "--:--",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (playbackState.isShuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSkipPrevious, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.player_previous), modifier = Modifier.size(34.dp))
                }
                FilledIconButton(
                    onClick = onPlayPause,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .size(68.dp)
                        .semantics {
                            if (playbackState.isBuffering && playbackState.currentPositionMs == 0L && playbackState.isPlaying) {
                                contentDescription = "Loading stream"
                            }
                        }
                ) {
                    if (playbackState.isBuffering && playbackState.currentPositionMs == 0L && playbackState.isPlaying) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = stringResource(if (playbackState.isPlaying) R.string.player_pause else R.string.player_play),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                IconButton(onClick = onSkipNext, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.player_next), modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = onCycleRepeat) {
                    val icon = if (playbackState.repeatMode == RepeatMode.ONE) {
                        Icons.Default.RepeatOne
                    } else {
                        Icons.Default.Repeat
                    }
                    Icon(
                        icon,
                        contentDescription = "Repeat mode",
                        tint = if (playbackState.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = false,
                    onClick = onOpenLyrics,
                    leadingIcon = { Icon(Icons.Default.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(stringResource(R.string.player_lyrics)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = onOpenEqualizer,
                    leadingIcon = { Icon(Icons.Default.Equalizer, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("EQ") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = false,
                    onClick = { onAddToPlaylist(track) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Save") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                if (track.canDownload || track.isOnlineTrack) {
                    val isDownloaded = track.localFileUri != null
                    FilterChip(
                        selected = isDownloaded,
                        onClick = { if (!isDownloaded) onDownloadTrack(track) },
                        leadingIcon = {
                            Icon(
                                if (isDownloaded) Icons.Default.DownloadDone else Icons.Default.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(if (isDownloaded) "Offline" else "Download") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                FilterChip(
                    selected = playbackState.playbackSpeed != 1.0f || playbackState.pitch != 1.0f,
                    onClick = { showSpeedPitchDialog = true },
                    leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(String.format(Locale.US, "%.2fx", playbackState.playbackSpeed)) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = playbackState.sleepTimerRemainingSeconds != null,
                    onClick = { showSleepDialog = true },
                    leadingIcon = { Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Sleep") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = playbackState.abRepeatA != null || playbackState.abRepeatB != null,
                    onClick = {
                        when {
                            playbackState.abRepeatA == null -> onSetAbRepeatA(playbackState.currentPositionMs)
                            playbackState.abRepeatB == null -> {
                                if (playbackState.currentPositionMs > (playbackState.abRepeatA ?: 0L)) {
                                    onSetAbRepeatB(playbackState.currentPositionMs)
                                }
                            }
                            else -> {
                                onSetAbRepeatA(null)
                                onSetAbRepeatB(null)
                            }
                        }
                    },
                    label = {
                        Text(
                            when {
                                playbackState.abRepeatA == null -> "Set A"
                                playbackState.abRepeatB == null -> "Set B"
                                else -> "Clear A-B"
                            }
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSpeedPitchDialog) {
        AlertDialog(
            onDismissRequest = { showSpeedPitchDialog = false },
            title = { Text("Speed & Pitch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Playback Speed: ${String.format(Locale.US, "%.2fx", playbackState.playbackSpeed)}")
                    Slider(
                        value = playbackState.playbackSpeed,
                        onValueChange = onSetPlaybackSpeed,
                        valueRange = 0.5f..2.0f
                    )
                    Text("Pitch: ${String.format(Locale.US, "%.2fx", playbackState.pitch)}")
                    Slider(
                        value = playbackState.pitch,
                        onValueChange = onSetPitch,
                        valueRange = 0.5f..1.5f
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSetPlaybackSpeed(1.0f)
                        onSetPitch(1.0f)
                    }
                ) { Text("Reset") }
            },
            dismissButton = {
                Button(onClick = { showSpeedPitchDialog = false }) { Text("Done") }
            }
        )
    }

    if (showSleepDialog) {
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text(stringResource(R.string.player_sleep_timer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(5, 15, 30, 45, 60).forEach { mins ->
                        Button(
                            onClick = {
                                onSetSleepTimer(mins)
                                showSleepDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("$mins minutes")
                        }
                    }
                }
            },
            confirmButton = {
                if (playbackState.sleepTimerRemainingSeconds != null) {
                    TextButton(
                        onClick = {
                            onCancelSleepTimer()
                            showSleepDialog = false
                        }
                    ) { Text("Turn Off Timer") }
                }
            },
            dismissButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text("Close") }
            }
        )
    }
}
