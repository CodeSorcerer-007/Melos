package org.melos.music.core.model

data class SongListenStat(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String? = null,
    val durationMs: Long = 0L,
    val playCount: Int = 0,
    val totalSeconds: Long = 0L,
    val lastPlayedMs: Long = 0L
)

data class MonthlyListenStats(
    val monthKey: String,
    val totalSeconds: Long,
    val songs: List<SongListenStat>
) {
    val displayMinutes: Int
        get() {
            if (totalSeconds < 60L) {
                return if (songs.any { it.playCount > 0 }) 1 else 0
            }
            return (totalSeconds / 60L).toInt()
        }
}

data class ArtistListenStat(
    val name: String,
    val playCount: Int,
    val totalSeconds: Long
)

enum class WrappedRepeatLevel {
    TAKEOVER,
    CLEAR_FAVORITE,
    NECK_AND_NECK,
    SOLO_FAVORITE
}

data class WrappedSummary(
    val year: Int,
    val totalSeconds: Long,
    val topSongs: List<SongListenStat>,
    val topArtists: List<ArtistListenStat>,
    val topSongByMonth: Map<Int, SongListenStat>,
    val topMonth: Int?
) {
    val totalMinutes: Int
        get() = (totalSeconds / 60L).toInt()

    val isEmpty: Boolean
        get() = topSongs.isEmpty()

    val repeatLevel: WrappedRepeatLevel
        get() {
            if (topSongs.size < 2 || topSongs[1].playCount <= 0) {
                return WrappedRepeatLevel.SOLO_FAVORITE
            }
            val topPlays = topSongs.first().playCount
            val runnerUpPlays = topSongs[1].playCount
            return when {
                topPlays == runnerUpPlays -> WrappedRepeatLevel.NECK_AND_NECK
                topPlays >= runnerUpPlays * 2 -> WrappedRepeatLevel.TAKEOVER
                else -> WrappedRepeatLevel.CLEAR_FAVORITE
            }
        }

    val topSongMonthCount: Int
        get() {
            val topId = topSongs.firstOrNull()?.trackId ?: return 0
            return topSongByMonth.values.count { it.trackId == topId }
        }
}
