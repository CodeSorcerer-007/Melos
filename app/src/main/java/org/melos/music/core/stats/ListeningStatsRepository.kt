package org.melos.music.core.stats

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import org.melos.music.core.database.dao.ListeningStatsDao
import org.melos.music.core.database.entity.MonthlySongStatEntity
import org.melos.music.core.database.entity.MonthlyStatsEntity
import org.melos.music.core.model.ArtistListenStat
import org.melos.music.core.model.MonthlyListenStats
import org.melos.music.core.model.SongListenStat
import org.melos.music.core.model.Track
import org.melos.music.core.model.WrappedSummary
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Tracks monthly and yearly listening statistics for Time Machine and Wrapped recaps.
 */
class ListeningStatsRepository(
    private val statsDao: ListeningStatsDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clockNow: () -> LocalDate = { LocalDate.now() }
) {
    private val monthFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

    fun observeMonthlyStats(): Flow<List<MonthlyListenStats>> =
        combine(
            statsDao.observeAllMonths(),
            statsDao.observeAllMonthSongs()
        ) { months, songs ->
            val songsByMonth = songs.groupBy { it.monthKey }
            months.map { month ->
                MonthlyListenStats(
                    monthKey = month.monthKey,
                    totalSeconds = month.totalSeconds,
                    songs = songsByMonth[month.monthKey]
                        .orEmpty()
                        .map { it.toDomain() }
                        .sortedWith(
                            compareByDescending<SongListenStat> { it.playCount }
                                .thenByDescending { it.totalSeconds }
                                .thenByDescending { it.lastPlayedMs }
                        )
                )
            }.filter { it.totalSeconds >= 60L || it.songs.any { s -> s.playCount > 0 } }
        }

    suspend fun recordListeningDelta(
        track: Track?,
        listenedSeconds: Long,
        incrementPlayCount: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        date: LocalDate = clockNow()
    ) = withContext(ioDispatcher) {
        if (listenedSeconds <= 0L && !incrementPlayCount) return@withContext
        val monthKey = date.format(monthFormatter)

        val existingMonth = statsDao.getMonth(monthKey)
        val newMonthTotal = (existingMonth?.totalSeconds ?: 0L) + listenedSeconds.coerceAtLeast(0L)
        statsDao.upsertMonth(
            MonthlyStatsEntity(
                monthKey = monthKey,
                totalSeconds = newMonthTotal,
                updatedAt = nowMs
            )
        )

        if (track != null) {
            val existingSong = statsDao.getMonthSong(monthKey, track.id)
            statsDao.upsertMonthSong(
                MonthlySongStatEntity(
                    monthKey = monthKey,
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    artworkUrl = track.artworkUri?.toString(),
                    durationMs = track.durationMs,
                    playCount = (existingSong?.playCount ?: 0) + if (incrementPlayCount) 1 else 0,
                    totalSeconds = (existingSong?.totalSeconds ?: 0L) + listenedSeconds.coerceAtLeast(0L),
                    lastPlayedMs = nowMs
                )
            )
        }
        pruneExpiredHistory(date)
    }

    suspend fun getAllMonthsSnapshot(): List<MonthlyListenStats> = withContext(ioDispatcher) {
        val months = statsDao.getAllMonths()
        months.map { month ->
            MonthlyListenStats(
                monthKey = month.monthKey,
                totalSeconds = month.totalSeconds,
                songs = statsDao.getMonthSongs(month.monthKey).map { it.toDomain() }
            )
        }
    }

    suspend fun mergeImportedMonths(months: List<MonthlyListenStats>) = withContext(ioDispatcher) {
        for (month in months) {
            val existingMonth = statsDao.getMonth(month.monthKey)
            val mergedSeconds = maxOf(existingMonth?.totalSeconds ?: 0L, month.totalSeconds)
            statsDao.upsertMonth(
                MonthlyStatsEntity(
                    monthKey = month.monthKey,
                    totalSeconds = mergedSeconds,
                    updatedAt = System.currentTimeMillis()
                )
            )
            for (song in month.songs) {
                val existingSong = statsDao.getMonthSong(month.monthKey, song.trackId)
                statsDao.upsertMonthSong(
                    MonthlySongStatEntity(
                        monthKey = month.monthKey,
                        trackId = song.trackId,
                        title = song.title,
                        artist = song.artist,
                        artworkUrl = song.artworkUrl,
                        durationMs = song.durationMs,
                        playCount = maxOf(existingSong?.playCount ?: 0, song.playCount),
                        totalSeconds = maxOf(existingSong?.totalSeconds ?: 0L, song.totalSeconds),
                        lastPlayedMs = maxOf(existingSong?.lastPlayedMs ?: 0L, song.lastPlayedMs)
                    )
                )
            }
        }
    }

    suspend fun clearAll() = withContext(ioDispatcher) {
        statsDao.clearAllMonthSongs()
        statsDao.clearAllMonths()
    }

    private suspend fun pruneExpiredHistory(now: LocalDate) {
        val months = statsDao.getAllMonths()
        for (month in months) {
            if (!shouldRetainMonth(month.monthKey, now)) {
                statsDao.deleteMonthSongs(month.monthKey)
                statsDao.deleteMonth(month.monthKey)
            }
        }
    }

    companion object {
        const val QUALIFIED_THRESHOLD_MS = 30_000L
        const val SHORT_SONG_BOUNDARY_MS = 60_000L
        const val MIN_SHORT_THRESHOLD_MS = 500L

        fun qualifiedThresholdMs(durationMs: Long): Long {
            if (durationMs <= 0L) return QUALIFIED_THRESHOLD_MS
            if (durationMs < SHORT_SONG_BOUNDARY_MS) {
                return maxOf(durationMs / 2L, MIN_SHORT_THRESHOLD_MS)
            }
            return QUALIFIED_THRESHOLD_MS
        }

        fun annualWrappedYear(date: LocalDate): Int =
            if (date.monthValue == 1) date.year - 1 else date.year

        fun isAnnualRecapWindow(date: LocalDate): Boolean =
            date.monthValue == 1 || date.monthValue == 12 || (date.monthValue == 11 && date.dayOfMonth >= 20)

        fun shouldRetainMonth(monthKey: String, now: LocalDate): Boolean {
            val ym = runCatching { YearMonth.parse(monthKey) }.getOrNull() ?: return false
            if (ym.year == now.year) return ym.monthValue <= now.monthValue
            return now.monthValue == 1 && ym.year == now.year - 1
        }

        fun buildWrappedSummary(
            months: List<MonthlyListenStats>,
            year: Int,
            topLimit: Int = 5
        ): WrappedSummary {
            var totalSeconds = 0L
            var topMonth: Int? = null
            var topMonthSeconds = 0L
            val topSongByMonth = linkedMapOf<Int, SongListenStat>()
            val aggregatedSongs = linkedMapOf<String, SongListenStat>()
            val aggregatedArtists = linkedMapOf<String, ArtistListenStat>()

            for (month in months) {
                val ym = runCatching { YearMonth.parse(month.monthKey) }.getOrNull() ?: continue
                if (ym.year != year) continue

                totalSeconds += month.totalSeconds
                if (month.totalSeconds > topMonthSeconds) {
                    topMonthSeconds = month.totalSeconds
                    topMonth = ym.monthValue
                }

                val rankedMonthSongs = month.songs.sortedWith(
                    compareByDescending<SongListenStat> { it.playCount }
                        .thenByDescending { it.totalSeconds }
                        .thenByDescending { it.lastPlayedMs }
                )
                rankedMonthSongs.firstOrNull()?.let { topSongByMonth[ym.monthValue] = it }

                for (song in rankedMonthSongs) {
                    val prev = aggregatedSongs[song.trackId]
                    aggregatedSongs[song.trackId] = if (prev == null) {
                        song
                    } else {
                        prev.copy(
                            playCount = prev.playCount + song.playCount,
                            totalSeconds = prev.totalSeconds + song.totalSeconds,
                            lastPlayedMs = maxOf(prev.lastPlayedMs, song.lastPlayedMs),
                            title = if (song.lastPlayedMs >= prev.lastPlayedMs) song.title else prev.title,
                            artist = if (song.lastPlayedMs >= prev.lastPlayedMs) song.artist else prev.artist,
                            artworkUrl = song.artworkUrl ?: prev.artworkUrl
                        )
                    }

                    val artistKey = song.artist.trim().lowercase()
                    if (artistKey.isNotEmpty()) {
                        val prevArtist = aggregatedArtists[artistKey]
                        aggregatedArtists[artistKey] = if (prevArtist == null) {
                            ArtistListenStat(song.artist.trim(), song.playCount, song.totalSeconds)
                        } else {
                            prevArtist.copy(
                                playCount = prevArtist.playCount + song.playCount,
                                totalSeconds = prevArtist.totalSeconds + song.totalSeconds
                            )
                        }
                    }
                }
            }

            val topSongs = aggregatedSongs.values
                .sortedWith(
                    compareByDescending<SongListenStat> { it.playCount }
                        .thenByDescending { it.totalSeconds }
                        .thenByDescending { it.lastPlayedMs }
                )
                .take(topLimit)

            val topArtists = aggregatedArtists.values
                .sortedWith(
                    compareByDescending<ArtistListenStat> { it.playCount }
                        .thenByDescending { it.totalSeconds }
                )
                .take(topLimit)

            return WrappedSummary(
                year = year,
                totalSeconds = totalSeconds,
                topSongs = topSongs,
                topArtists = topArtists,
                topSongByMonth = topSongByMonth,
                topMonth = topMonth
            )
        }
    }
}
