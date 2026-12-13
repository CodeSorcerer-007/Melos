package org.melos.music.core.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.melos.music.core.common.AudioFormatUtils
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.MelosPlaybackState
import org.melos.music.core.model.RepeatMode
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.online.TrackMetadataFormatter
import org.melos.music.core.repository.MusicRepository
import org.melos.music.core.repository.UserPreferencesRepository
import org.melos.music.core.sponsorblock.SponsorBlockRepository
import org.melos.music.core.stats.ListeningStatsRepository
import java.io.IOException

@OptIn(UnstableApi::class)
class MelosAudioEngine(
    private val context: Context,
    val equalizerEngine: EqualizerEngine,
    private val innerTubeClient: InnerTubeClient? = null,
    private val sponsorBlockRepository: SponsorBlockRepository? = null,
    private val listeningStatsRepository: ListeningStatsRepository? = null,
    private val musicRepository: MusicRepository? = null,
    private val preferencesRepository: UserPreferencesRepository? = null,
    private val okHttpClient: OkHttpClient = OkHttpClient()
) : Player.Listener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var progressTrackerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var sponsorJob: Job? = null
    private var autoPickRequestedForTrackId: String? = null

    @Volatile
    private var qualityPreference: AudioQualityPreference = AudioQualityPreference.HIGH
    @Volatile
    private var wrappedEnabled: Boolean = true
    @Volatile
    private var isOfflineMode: Boolean = false
    @Volatile
    private var retriedTrackId: String? = null
    @Volatile
    private var recordedPlayTrackKey: String? = null
    @Volatile
    private var lastTransitionWasAuto: Boolean = false
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null

    // Listening stats session state
    private var sessionTrack: Track? = null
    private var sessionAccumulatedMs: Long = 0L
    private var sessionLastTickMs: Long = 0L
    private var sessionQualified: Boolean = false
    private var pendingStatsSecondsRemainderMs: Long = 0L

    // SponsorBlock guard
    private var lastSkippedSegmentEndMs: Long = -1L

    private val resolvingDataSourceFactory: DataSource.Factory by lazy {
        val okHttpFactory = OkHttpDataSource.Factory(okHttpClient)
        val upstreamFactory = DefaultDataSource.Factory(context, okHttpFactory)
        ResolvingDataSource.Factory(upstreamFactory) { dataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme == "melos" && uri.host == "yt") {
                if (isOfflineMode) {
                    throw IOException("Offline Mode is enabled. Connect or disable Offline Mode to stream.")
                }
                val videoId = uri.lastPathSegment ?: throw IOException("Missing online videoId")
                val client = innerTubeClient ?: throw IOException("Online streaming client unavailable")
                val resolved = runBlocking(Dispatchers.IO) {
                    client.resolveStream(videoId, qualityPreference)
                } ?: throw IOException(
                    client.getLastResolveFailureReason(videoId)
                        ?: "Unable to resolve audio stream for $videoId"
                )

                scope.launch {
                    updateTrackQualityFromStream(videoId, resolved.codec, resolved.bitrateBps, resolved.sampleRateHz)
                }

                dataSpec.buildUpon()
                    .setUri(Uri.parse(resolved.url))
                    .setHttpRequestHeaders(resolved.clientHeaders)
                    .build()
            } else {
                dataSpec
            }
        }
    }

    val exoPlayer: ExoPlayer by lazy {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(resolvingDataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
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

        preferencesRepository?.let { repo ->
            scope.launch {
                repo.audioQualityPreference.collect { qualityPreference = it }
            }
            scope.launch {
                repo.isSponsorBlockEnabled.collect { enabled ->
                    _playbackState.update { it.copy(isSponsorBlockEnabled = enabled) }
                }
            }
            scope.launch {
                repo.isAutoPickEnabled.collect { enabled ->
                    _playbackState.update { it.copy(isAutoPickEnabled = enabled) }
                }
            }
            scope.launch {
                repo.isOfflineMode.collect { isOfflineMode = it }
            }
            scope.launch {
                repo.isWrappedEnabled.collect { wrappedEnabled = it }
            }
            scope.launch {
                repo.isGaplessEnabled.collect { enabled ->
                    exoPlayer.pauseAtEndOfMediaItems = !enabled
                    _playbackState.update { it.copy(isGaplessEnabled = enabled) }
                }
            }
            scope.launch {
                repo.isCrossfadeEnabled.collect { enabled ->
                    if (!enabled && exoPlayer.volume != 1.0f) {
                        exoPlayer.volume = 1.0f
                    }
                    _playbackState.update { it.copy(isCrossfadeEnabled = enabled) }
                }
            }
            scope.launch {
                repo.crossfadeDurationSeconds.collect { sec ->
                    _playbackState.update { it.copy(crossfadeDurationSeconds = sec) }
                }
            }
            scope.launch {
                repo.isReplayGainEnabled.collect { enabled ->
                    equalizerEngine.setReplayGainActive(enabled)
                    _playbackState.update { it.copy(isReplayGainEnabled = enabled) }
                }
            }
        }
    }

    private fun updateTrackQualityFromStream(
        videoId: String,
        codec: String,
        bitrateBps: Int,
        sampleRateHz: Int
    ) {
        val current = _playbackState.value.currentTrack ?: return
        if (current.externalId != videoId) return
        val normalizedCodec = AudioFormatUtils.normalizeCodecLabel(codec)
            .takeIf { it != "AUDIO" } ?: current.audioQuality.format
        val updatedQuality = current.audioQuality.copy(
            format = normalizedCodec,
            bitrateBps = if (bitrateBps > 0) bitrateBps else current.audioQuality.bitrateBps,
            sampleRateHz = if (sampleRateHz > 0) sampleRateHz else current.audioQuality.sampleRateHz
        )
        _playbackState.update { state ->
            state.copy(currentTrack = state.currentTrack?.copy(audioQuality = updatedQuality))
        }
    }

    private fun updateDetectedQuality(format: Format) {
        val currentTrack = _playbackState.value.currentTrack ?: return
        val sampleRate = if (format.sampleRate != Format.NO_VALUE) format.sampleRate else currentTrack.audioQuality.sampleRateHz
        val bitDepth = when (format.pcmEncoding) {
            C.ENCODING_PCM_24BIT -> 24
            C.ENCODING_PCM_32BIT -> 32
            else -> currentTrack.audioQuality.bitDepth
        }
        val detectedCodec = AudioFormatUtils.normalizeCodecLabel(format.codecs ?: format.sampleMimeType)
            .takeIf { it != "AUDIO" } ?: currentTrack.audioQuality.format
        val bitrate = if (format.bitrate != Format.NO_VALUE && format.bitrate > 0) format.bitrate else currentTrack.audioQuality.bitrateBps
        val isLossless = (sampleRate >= 44100 && (format.sampleMimeType?.contains("flac", ignoreCase = true) == true || detectedCodec == "FLAC")) || currentTrack.audioQuality.isLossless
        val isHiRes = sampleRate >= 48000 && bitDepth >= 24

        val updatedQuality = currentTrack.audioQuality.copy(
            format = detectedCodec,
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
        if (isOfflineMode && track.localFileUri == null &&
            (track.sourceType == AudioSourceType.ONLINE_STREAM ||
                track.sourceType == AudioSourceType.INTERNET_RADIO ||
                ((track.sourceType == AudioSourceType.PUBLIC_DOMAIN || track.sourceType == AudioSourceType.CREATIVE_COMMONS) &&
                    track.playbackUri.scheme?.startsWith("http") == true))
        ) {
            _playbackState.update {
                it.copy(
                    currentTrack = track,
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "Offline Mode is enabled. Download tracks or disable Offline Mode to stream."
                )
            }
            return
        }

        ensureMediaSessionConnected()
        finishCurrentListeningSession()
        retriedTrackId = null
        recordedPlayTrackKey = null
        lastTransitionWasAuto = false
        autoPickRequestedForTrackId = null
        lastSkippedSegmentEndMs = -1L

        val baseQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
        originalQueue = baseQueue
        currentQueue = if (_playbackState.value.isShuffleEnabled) {
            val shuffled = baseQueue.toMutableList()
            shuffled.removeAll { it.id == track.id }
            shuffled.shuffle()
            shuffled.add(0, track)
            shuffled
        } else {
            baseQueue.toMutableList()
        }

        currentIndex = currentQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        val mediaItems = currentQueue.map { it.toMediaItem() }
        exoPlayer.volume = 1.0f
        exoPlayer.setMediaItems(mediaItems, currentIndex, 0L)
        exoPlayer.prepare()
        exoPlayer.play()

        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = currentQueue.toList(),
                queueIndex = currentIndex,
                isPlaying = true,
                isBuffering = true,
                activeSponsorSegments = emptyList(),
                lastSkippedSponsorLabel = null,
                errorMessage = null
            )
        }
        onTrackActivated(track)
        startProgressTracker()
    }

    fun addToQueue(track: Track) {
        if (currentQueue.isEmpty()) {
            playTrack(track)
            return
        }
        originalQueue = originalQueue + track
        currentQueue.add(track)
        exoPlayer.addMediaItem(track.toMediaItem())
        _playbackState.update { it.copy(queue = currentQueue.toList()) }
    }

    fun playNext(track: Track) {
        if (currentQueue.isEmpty()) {
            playTrack(track)
            return
        }
        val insertIndex = (currentIndex + 1).coerceAtMost(currentQueue.size)
        originalQueue = originalQueue + track
        currentQueue.add(insertIndex, track)
        exoPlayer.addMediaItem(insertIndex, track.toMediaItem())
        _playbackState.update { it.copy(queue = currentQueue.toList()) }
    }

    fun removeFromQueue(index: Int) {
        if (index !in currentQueue.indices || currentQueue.size <= 1) return
        if (index == currentIndex) return
        val removed = currentQueue.removeAt(index)
        originalQueue = originalQueue.filterNot { it.id == removed.id }
        exoPlayer.removeMediaItem(index)
        if (index < currentIndex) currentIndex--
        _playbackState.update {
            it.copy(queue = currentQueue.toList(), queueIndex = currentIndex)
        }
    }

    fun clearQueueKeepingCurrent() {
        val current = _playbackState.value.currentTrack ?: return
        playTrack(current, listOf(current))
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex) return
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices) return
        val moved = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, moved)
        exoPlayer.moveMediaItem(fromIndex, toIndex)
        currentIndex = when {
            currentIndex == fromIndex -> toIndex
            fromIndex < currentIndex && toIndex >= currentIndex -> currentIndex - 1
            fromIndex > currentIndex && toIndex <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        _playbackState.update {
            it.copy(queue = currentQueue.toList(), queueIndex = currentIndex)
        }
    }

    fun play() {
        ensureMediaSessionConnected()
        val current = _playbackState.value.currentTrack
        if (exoPlayer.playbackState == Player.STATE_IDLE && current != null) {
            retryCurrent()
        } else {
            exoPlayer.play()
        }
    }

    fun pause() {
        flushListeningSession()
        exoPlayer.pause()
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) pause() else play()
    }

    fun clearError() {
        _playbackState.update { it.copy(errorMessage = null) }
    }

    fun retryCurrent() {
        val current = _playbackState.value.currentTrack ?: return
        ensureMediaSessionConnected()
        retriedTrackId = null
        current.externalId?.takeIf { it.isNotBlank() }?.let { innerTubeClient?.invalidateStream(it) }
        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val items = if (currentQueue.isNotEmpty()) currentQueue.map { it.toMediaItem() } else listOf(current.toMediaItem())
        val targetIndex = currentIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        _playbackState.update {
            it.copy(
                isPlaying = true,
                isBuffering = true,
                errorMessage = null
            )
        }
        exoPlayer.setMediaItems(items, targetIndex, resumePos)
        exoPlayer.prepare()
        exoPlayer.play()
        startProgressTracker()
    }

    fun seekTo(positionMs: Long) {
        lastSkippedSegmentEndMs = -1L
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
                shuffled.removeAll { it.id == currentTrack.id }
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

        exoPlayer.repeatMode = when (nextMode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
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

    fun syncFavoriteStatus(trackId: String, isFavorite: Boolean) {
        _playbackState.update { state ->
            val updatedCurrent = if (state.currentTrack?.id == trackId) {
                state.currentTrack.copy(isFavorite = isFavorite)
            } else state.currentTrack
            val updatedQueue = state.queue.map { if (it.id == trackId) it.copy(isFavorite = isFavorite) else it }
            state.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        _playbackState.update { it.copy(isPlaying = isPlaying) }
        if (isPlaying) {
            if (sessionTrack != null) sessionLastTickMs = System.currentTimeMillis()
            startProgressTracker()
        } else {
            flushListeningSession()
            progressTrackerJob?.cancel()
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        finishCurrentListeningSession()
        val index = exoPlayer.currentMediaItemIndex
        currentIndex = index
        val track = currentQueue.getOrNull(index)
        lastSkippedSegmentEndMs = -1L
        autoPickRequestedForTrackId = null
        lastTransitionWasAuto = (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        exoPlayer.volume = 1.0f

        _playbackState.update {
            it.copy(
                currentTrack = track,
                queueIndex = index,
                durationMs = exoPlayer.duration.coerceAtLeast(track?.durationMs ?: 0L),
                currentPositionMs = 0L,
                activeSponsorSegments = emptyList(),
                lastSkippedSponsorLabel = null,
                errorMessage = null
            )
        }
        if (track != null) {
            if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                recordedPlayTrackKey = null
            }
            onTrackActivated(track)
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_READY -> {
                _playbackState.value.currentTrack?.let { readyTrack ->
                    markTrackPlayConfirmed(readyTrack)
                }
                _playbackState.update {
                    it.copy(
                        isBuffering = false,
                        durationMs = exoPlayer.duration.coerceAtLeast(0L),
                        bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L),
                        errorMessage = null
                    )
                }
            }
            Player.STATE_ENDED -> {
                finishCurrentListeningSession()
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false
                    )
                }
            }
            Player.STATE_BUFFERING -> {
                _playbackState.update {
                    it.copy(
                        isBuffering = true,
                        bufferedPositionMs = exoPlayer.bufferedPosition.coerceAtLeast(0L)
                    )
                }
            }
            Player.STATE_IDLE -> {
                _playbackState.update { it.copy(isBuffering = false) }
            }
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.e(TAG, "Player error: ${error.message}", error)
        val current = _playbackState.value.currentTrack
        val videoId = current?.externalId
        if (current != null && !videoId.isNullOrBlank() && retriedTrackId != current.id) {
            retriedTrackId = current.id
            innerTubeClient?.invalidateStream(videoId)
            val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
            exoPlayer.setMediaItems(currentQueue.map { it.toMediaItem() }, currentIndex.coerceAtLeast(0), resumePos)
            exoPlayer.prepare()
            exoPlayer.play()
            return
        }

        flushListeningSession()
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = buildUserFriendlyErrorMessage(error, current)
            )
        }
    }

    private fun buildUserFriendlyErrorMessage(error: PlaybackException, track: Track?): String {
        val causes = generateSequence<Throwable>(error) { it.cause }.toList()
        return buildUserFriendlyErrorMessage(causes, error.errorCode, error.localizedMessage, track)
    }

    private fun onTrackActivated(track: Track) {
        startListeningSession(track)
        loadSponsorSegments(track)
        if (track.sourceType == AudioSourceType.INTERNET_RADIO) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                musicRepository?.insertOrUpdateTracks(listOf(track))
            }
        }
    }

    private fun markTrackPlayConfirmed(track: Track) {
        if (track.sourceType == AudioSourceType.INTERNET_RADIO) return
        if (recordedPlayTrackKey == track.id) return
        recordedPlayTrackKey = track.id
        scope.launch(Dispatchers.IO) {
            runCatching {
                musicRepository?.insertOrUpdateTracks(listOf(track))
                musicRepository?.recordPlay(track.id)
                preferencesRepository?.saveLastPlayedState(track.id, 0L)
            }
        }
    }

    private fun loadSponsorSegments(track: Track) {
        sponsorJob?.cancel()
        val videoId = track.externalId
        if (videoId.isNullOrBlank() || track.isLive || !_playbackState.value.isSponsorBlockEnabled || isOfflineMode) return
        val repo = sponsorBlockRepository ?: return

        sponsorJob = scope.launch {
            val segments = repo.getSkipSegments(track.id, videoId)
            if (_playbackState.value.currentTrack?.id == track.id) {
                _playbackState.update { it.copy(activeSponsorSegments = segments) }
            }
        }
    }

    private fun startListeningSession(track: Track) {
        if (!wrappedEnabled || track.sourceType == AudioSourceType.INTERNET_RADIO) {
            sessionTrack = null
            return
        }
        sessionTrack = track
        sessionAccumulatedMs = 0L
        sessionLastTickMs = System.currentTimeMillis()
        sessionQualified = false
        pendingStatsSecondsRemainderMs = 0L
    }

    private fun tickListeningSession(track: Track) {
        if (!wrappedEnabled || sessionTrack?.id != track.id) return
        val now = System.currentTimeMillis()
        val delta = (now - sessionLastTickMs).coerceIn(0L, 2000L)
        sessionLastTickMs = now
        if (delta <= 0L) return

        sessionAccumulatedMs += delta
        pendingStatsSecondsRemainderMs += delta

        val threshold = ListeningStatsRepository.qualifiedThresholdMs(track.durationMs)
        if (!sessionQualified && sessionAccumulatedMs >= threshold) {
            sessionQualified = true
            val sec = pendingStatsSecondsRemainderMs / 1000L
            pendingStatsSecondsRemainderMs %= 1000L
            scope.launch {
                listeningStatsRepository?.recordListeningDelta(
                    track = track,
                    listenedSeconds = sec,
                    incrementPlayCount = true
                )
            }
        } else if (pendingStatsSecondsRemainderMs >= 10_000L) {
            val sec = pendingStatsSecondsRemainderMs / 1000L
            pendingStatsSecondsRemainderMs %= 1000L
            scope.launch {
                listeningStatsRepository?.recordListeningDelta(
                    track = if (sessionQualified) track else null,
                    listenedSeconds = sec,
                    incrementPlayCount = false
                )
            }
        }
    }

    private fun flushListeningSession() {
        val track = sessionTrack ?: return
        val sec = pendingStatsSecondsRemainderMs / 1000L
        pendingStatsSecondsRemainderMs %= 1000L
        if (sec > 0L) {
            val target = if (sessionQualified) track else null
            scope.launch {
                listeningStatsRepository?.recordListeningDelta(
                    track = target,
                    listenedSeconds = sec,
                    incrementPlayCount = false
                )
            }
        }
    }

    private fun finishCurrentListeningSession() {
        flushListeningSession()
        sessionTrack = null
        sessionAccumulatedMs = 0L
        sessionQualified = false
        pendingStatsSecondsRemainderMs = 0L
    }

    private fun startProgressTracker() {
        progressTrackerJob?.cancel()
        progressTrackerJob = scope.launch {
            while (isActive) {
                if (exoPlayer.isPlaying) {
                    val state = _playbackState.value
                    val currentPos = exoPlayer.currentPosition
                    val duration = exoPlayer.duration.coerceAtLeast(state.currentTrack?.durationMs ?: 0L)
                    val buffered = exoPlayer.bufferedPosition

                    state.currentTrack?.let { tickListeningSession(it) }

                    // A-B repeat
                    val a = state.abRepeatA
                    val b = state.abRepeatB
                    if (a != null && b != null && b > a && currentPos >= b) {
                        seekTo(a)
                    }

                    // SponsorBlock auto-skip
                    if (state.isSponsorBlockEnabled && state.activeSponsorSegments.isNotEmpty()) {
                        val hit = state.activeSponsorSegments.firstOrNull { seg ->
                            currentPos in seg.startMs until seg.endMs && seg.endMs != lastSkippedSegmentEndMs
                        }
                        if (hit != null) {
                            lastSkippedSegmentEndMs = hit.endMs
                            val seekTarget = if (duration > 0L) hit.endMs.coerceAtMost(duration) else hit.endMs
                            exoPlayer.seekTo(seekTarget)
                            _playbackState.update {
                                it.copy(lastSkippedSponsorLabel = "Skipped ${hit.category}")
                            }
                        }
                    }

                    // Crossfade volume envelope near end/start of automatic transitions
                    if (state.isCrossfadeEnabled && duration > 0L) {
                        val fadeMs = state.crossfadeDurationSeconds * 1000L
                        val remainingMs = duration - currentPos
                        val targetVolume = when {
                            exoPlayer.hasNextMediaItem() && remainingMs in 1..fadeMs ->
                                (remainingMs.toFloat() / fadeMs.toFloat()).coerceIn(0.1f, 1.0f)
                            lastTransitionWasAuto && currentPos in 0..fadeMs ->
                                (currentPos.toFloat() / fadeMs.toFloat()).coerceIn(0.15f, 1.0f)
                            else -> {
                                if (currentPos > fadeMs) lastTransitionWasAuto = false
                                1.0f
                            }
                        }
                        exoPlayer.volume = targetVolume
                    } else if (exoPlayer.volume != 1.0f) {
                        exoPlayer.volume = 1.0f
                    }

                    // Auto-pick related song near end of queue
                    val track = state.currentTrack
                    if (!isOfflineMode &&
                        state.isAutoPickEnabled &&
                        track != null &&
                        !track.externalId.isNullOrBlank() &&
                        currentIndex == currentQueue.lastIndex &&
                        state.repeatMode == RepeatMode.OFF &&
                        duration > 0L &&
                        (duration - currentPos) <= 15_000L &&
                        autoPickRequestedForTrackId != track.id
                    ) {
                        autoPickRequestedForTrackId = track.id
                        fetchAndAppendAutoPick(track.externalId)
                    }

                    _playbackState.update {
                        it.copy(
                            currentPositionMs = currentPos,
                            durationMs = duration,
                            bufferedPositionMs = buffered
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    private fun fetchAndAppendAutoPick(seedVideoId: String) {
        val client = innerTubeClient ?: return
        scope.launch {
            val existingIds = currentQueue.mapNotNull { it.externalId }.toSet()
            val candidates = client.getRelatedTracks(seedVideoId)
            val next = candidates.firstOrNull { candidate ->
                candidate.externalId != null &&
                    candidate.externalId !in existingIds &&
                    TrackMetadataFormatter.looksLikeSingleSong(candidate.durationMs, candidate.isLive)
            }
            if (next != null) {
                addToQueue(next)
            }
        }
    }

    fun release() {
        finishCurrentListeningSession()
        progressTrackerJob?.cancel()
        sleepTimerJob?.cancel()
        sponsorJob?.cancel()
        equalizerEngine.release()
        mediaControllerFuture?.let { future ->
            runCatching { MediaController.releaseFuture(future) }
        }
        mediaControllerFuture = null
        exoPlayer.removeListener(this)
        exoPlayer.release()
    }

    private fun ensureMediaSessionConnected() {
        if (mediaControllerFuture != null) return
        scope.launch {
            runCatching {
                val token = SessionToken(
                    context,
                    ComponentName(context, MelosMediaLibraryService::class.java)
                )
                val future = MediaController.Builder(context, token).buildAsync()
                mediaControllerFuture = future
                future.addListener({}, ContextCompat.getMainExecutor(context))
            }.onFailure { err ->
                Log.w(TAG, "Unable to bind MediaLibraryService session: ${err.message}")
            }
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(playbackUri)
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

    companion object {
        private const val TAG = "MelosAudioEngine"

        internal fun buildUserFriendlyErrorMessage(
            causes: List<Throwable>,
            errorCode: Int,
            localizedMessage: String?,
            track: Track?
        ): String {
            if (track?.sourceType == AudioSourceType.INTERNET_RADIO) {
                return "Radio stream is currently offline or unreachable. Try another station."
            }
            val specificMessages = causes
                .mapNotNull { it.message?.trim()?.takeIf(String::isNotBlank) }
                .filterNot {
                    it.equals("Source error", ignoreCase = true) ||
                        it.startsWith("androidx.")
                }
            val causeMessage = specificMessages.lastOrNull()
                ?: causes.mapNotNull { it.message?.trim()?.takeIf(String::isNotBlank) }.lastOrNull().orEmpty()

            return when {
                causeMessage.contains("Offline Mode", ignoreCase = true) -> causeMessage
                causeMessage.contains("Sign in to confirm", ignoreCase = true) ||
                    causeMessage.contains("not a bot", ignoreCase = true) ->
                    "YouTube blocked guest playback for this track (bot check). Try another track, radio, or local/offline audio."
                causeMessage.contains("Age-restricted", ignoreCase = true) ||
                    causeMessage.contains("unavailable", ignoreCase = true) ||
                    causeMessage.contains("private", ignoreCase = true) ||
                    causeMessage.contains("blocked", ignoreCase = true) ||
                    causeMessage.contains("No playable", ignoreCase = true) -> causeMessage
                causeMessage.contains("403") ->
                    "Stream authorization expired or was denied (HTTP 403). Tap Retry."
                causeMessage.contains("404") || causeMessage.contains("410") ->
                    "Audio source was not found (HTTP 404). Try another track."
                errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                    causeMessage.contains("UnknownHost", ignoreCase = true) ||
                    causeMessage.contains("ConnectException", ignoreCase = true) ||
                    causeMessage.contains("SocketTimeout", ignoreCase = true) ->
                    "Network connection failed. Check internet and tap Retry."
                causeMessage.isNotBlank() && !causeMessage.contains("androidx.") -> causeMessage
                else -> localizedMessage ?: "Playback failed. Tap Retry to try again."
            }
        }
    }
}
