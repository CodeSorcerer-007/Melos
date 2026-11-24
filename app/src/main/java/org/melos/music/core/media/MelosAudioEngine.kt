package org.melos.music.core.media

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.MelosPlaybackState
import org.melos.music.core.model.RepeatMode
import org.melos.music.core.model.Track

@OptIn(UnstableApi::class)
class MelosAudioEngine(
    private val context: Context,
    val equalizerEngine: EqualizerEngine
) : Player.Listener {

    private val scope = CoroutineScope(Dispatchers.Main + Job())
    private var progressTrackerJob: Job? = null
    private var sleepTimerJob: Job? = null

    val exoPlayer: ExoPlayer by lazy {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true // handleAudioFocus = true
            )
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build().apply {
                addListener(this@MelosAudioEngine)
            }
    }

    private val _playbackState = MutableStateFlow(MelosPlaybackState())
    val playbackState: StateFlow<MelosPlaybackState> = _playbackState.asStateFlow()

    private var originalQueue: List<Track> = emptyList()
    private var currentQueue: MutableList<Track> = mutableListOf()
    private var currentIndex: Int = -1

    init {
        exoPlayer.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                equalizerEngine.bindAudioSession(audioSessionId)
            }

            override fun onAudioInputFormatChanged(
                eventTime: AnalyticsListener.EventTime,
                format: Format,
                decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?
            ) {
                updateDetectedQuality(format)
            }
        })
    }

    private fun updateDetectedQuality(format: Format) {
        val currentTrack = _playbackState.value.currentTrack ?: return
        val sampleRate = if (format.sampleRate != Format.NO_VALUE) format.sampleRate else currentTrack.audioQuality.sampleRateHz
        val bitDepth = if (format.pcmEncoding == C.ENCODING_PCM_24BIT) 24 else if (format.pcmEncoding == C.ENCODING_PCM_32BIT) 32 else 16
        val bitrate = if (format.bitrate != Format.NO_VALUE) format.bitrate else currentTrack.audioQuality.bitrateBps
        val isLossless = (sampleRate >= 44100 && format.sampleMimeType?.contains("flac") == true) || currentTrack.audioQuality.isLossless
        val isHiRes = sampleRate >= 48000 && bitDepth >= 24

        val updatedQuality = currentTrack.audioQuality.copy(
            format = format.sampleMimeType?.substringAfter('/')?.uppercase() ?: currentTrack.audioQuality.format,
            sampleRateHz = sampleRate,
            bitDepth = bitDepth,
            bitrateBps = bitrate,
            channelCount = if (format.channelCount != Format.NO_VALUE) format.channelCount else 2,
            isLossless = isLossless,
            isHiRes = isHiRes
        )

        _playbackState.update { state ->
            state.copy(currentTrack = state.currentTrack?.copy(audioQuality = updatedQuality))
        }
    }

    fun playTrack(track: Track, queue: List<Track> = listOf(track)) {
        originalQueue = queue
        currentQueue = if (_playbackState.value.isShuffleEnabled) {
            val shuffled = queue.toMutableList()
            shuffled.remove(track)
            shuffled.shuffle()
            shuffled.add(0, track)
            shuffled
        } else {
            queue.toMutableList()
        }

        currentIndex = currentQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val mediaItems = currentQueue.map { it.toMediaItem() }
        exoPlayer.setMediaItems(mediaItems, currentIndex, 0L)
        exoPlayer.prepare()
        exoPlayer.play()

        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = currentQueue.toList(),
                queueIndex = currentIndex,
                isPlaying = true
            )
        }
        startProgressTracker()
    }

    fun play() {
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) pause() else play()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        _playbackState.update { it.copy(currentPositionMs = positionMs) }
    }

    fun skipToNext() {
        if (exoPlayer.hasNextMediaItem()) {
            exoPlayer.seekToNextMediaItem()
        } else if (currentQueue.isNotEmpty() && _playbackState.value.repeatMode == RepeatMode.ALL) {
            exoPlayer.seekTo(0, 0L)
        }
    }

    fun skipToPrevious() {
        if (exoPlayer.currentPosition > 3000L) {
            exoPlayer.seekTo(0L)
        } else if (exoPlayer.hasPreviousMediaItem()) {
            exoPlayer.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val newShuffle = !_playbackState.value.isShuffleEnabled
        val currentTrack = _playbackState.value.currentTrack

        if (newShuffle) {
            val shuffled = originalQueue.toMutableList()
            if (currentTrack != null) {
                shuffled.remove(currentTrack)
                shuffled.shuffle()
                shuffled.add(0, currentTrack)
            } else {
                shuffled.shuffle()
            }
            currentQueue = shuffled
            currentIndex = 0
        } else {
            currentQueue = originalQueue.toMutableList()
            currentIndex = currentQueue.indexOfFirst { it.id == currentTrack?.id }.coerceAtLeast(0)
        }

        val currentPos = exoPlayer.currentPosition
        val isCurrentlyPlaying = exoPlayer.isPlaying
        exoPlayer.setMediaItems(currentQueue.map { it.toMediaItem() }, currentIndex, currentPos)
        if (isCurrentlyPlaying) exoPlayer.play()

        _playbackState.update {
            it.copy(
                isShuffleEnabled = newShuffle,
                queue = currentQueue.toList(),
                queueIndex = currentIndex
            )
        }
    }

    fun cycleRepeatMode() {
        val nextMode = when (_playbackState.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }

        when (nextMode) {
            RepeatMode.OFF -> {
                exoPlayer.repeatMode = Player.REPEAT_MODE_OFF
            }
            RepeatMode.ALL -> {
                exoPlayer.repeatMode = Player.REPEAT_MODE_ALL
            }
            RepeatMode.ONE -> {
                exoPlayer.repeatMode = Player.REPEAT_MODE_ONE
            }
        }

        _playbackState.update { it.copy(repeatMode = nextMode) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clampedSpeed = speed.coerceIn(0.25f, 3.0f)
        exoPlayer.playbackParameters = PlaybackParameters(clampedSpeed, _playbackState.value.pitch)
        _playbackState.update { it.copy(playbackSpeed = clampedSpeed) }
    }

    fun setPitch(pitch: Float) {
        val clampedPitch = pitch.coerceIn(0.5f, 2.0f)
        exoPlayer.playbackParameters = PlaybackParameters(_playbackState.value.playbackSpeed, clampedPitch)
        _playbackState.update { it.copy(pitch = clampedPitch) }
    }

    fun setAbRepeatA(posMs: Long?) {
        _playbackState.update { it.copy(abRepeatA = posMs) }
    }

    fun setAbRepeatB(posMs: Long?) {
        _playbackState.update { it.copy(abRepeatB = posMs) }
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _playbackState.update { it.copy(sleepTimerRemainingSeconds = null) }
            return
        }

        var remainingSeconds = minutes * 60L
        _playbackState.update { it.copy(sleepTimerRemainingSeconds = remainingSeconds) }

        sleepTimerJob = scope.launch {
            while (isActive && remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds--
                _playbackState.update { it.copy(sleepTimerRemainingSeconds = remainingSeconds) }
            }
            pause()
            _playbackState.update { it.copy(sleepTimerRemainingSeconds = null) }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _playbackState.update { it.copy(sleepTimerRemainingSeconds = null) }
    }

    // Player.Listener implementations
    override fun onIsPlayingChanged(isPlaying: Boolean) {
        _playbackState.update { it.copy(isPlaying = isPlaying) }
        if (isPlaying) startProgressTracker() else progressTrackerJob?.cancel()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val index = exoPlayer.currentMediaItemIndex
        currentIndex = index
        val track = currentQueue.getOrNull(index)

        _playbackState.update {
            it.copy(
                currentTrack = track,
                queueIndex = index,
                durationMs = exoPlayer.duration.coerceAtLeast(0L),
                currentPositionMs = 0L
            )
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> {
                _playbackState.update {
                    it.copy(
                        durationMs = exoPlayer.duration.coerceAtLeast(0L),
                        bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L),
                        errorMessage = null
                    )
                }
            }
            Player.STATE_ENDED -> {
                _playbackState.update { it.copy(isPlaying = false) }
            }
            Player.STATE_BUFFERING -> {
                _playbackState.update {
                    it.copy(bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L))
                }
            }
            Player.STATE_IDLE -> Unit
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.e("MelosAudioEngine", "Player error: ${error.message}", error)
        _playbackState.update {
            it.copy(
                isPlaying = false,
                errorMessage = error.localizedMessage ?: "Playback error"
            )
        }
    }

    private fun startProgressTracker() {
        progressTrackerJob?.cancel()
        progressTrackerJob = scope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    val currentPos = exoPlayer.currentPosition
                    val duration = exoPlayer.duration.coerceAtLeast(0L)
                    val buffered = exoPlayer.bufferedPosition

                    // Check A-B repeat
                    val a = _playbackState.value.abRepeatA
                    val b = _playbackState.value.abRepeatB
                    if (a != null && b != null && b > a && currentPos >= b) {
                        seekTo(a)
                    }

                    _playbackState.update {
                        it.copy(
                            currentPositionMs = currentPos,
                            durationMs = duration,
                            bufferedPositionMs = buffered
                        )
                    }
                }
                delay(300L)
            }
        }
    }

    fun release() {
        progressTrackerJob?.cancel()
        sleepTimerJob?.cancel()
        equalizerEngine.release()
        exoPlayer.removeListener(this)
        exoPlayer.release()
    }

    private fun Track.toMediaItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(mediaUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri)
                    .build()
            )
            .build()
    }
}
