package org.melos.music.core.model

enum class RepeatMode {
    OFF, ONE, ALL
}

data class MelosPlaybackState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val isShuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val isCrossfadeEnabled: Boolean = false,
    val crossfadeDurationSeconds: Int = 3,
    val isReplayGainEnabled: Boolean = true,
    val isGaplessEnabled: Boolean = true,
    val abRepeatA: Long? = null,
    val abRepeatB: Long? = null,
    val sleepTimerRemainingSeconds: Long? = null,
    val errorMessage: String? = null,
    val activeSponsorSegments: List<SponsorSegment> = emptyList(),
    val isSponsorBlockEnabled: Boolean = true,
    val isAutoPickEnabled: Boolean = true,
    val lastSkippedSponsorLabel: String? = null
)
