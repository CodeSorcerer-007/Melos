package org.melos.music

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.database.dao.ListeningStatsDao
import org.melos.music.core.database.entity.MonthlySongStatEntity
import org.melos.music.core.database.entity.MonthlyStatsEntity
import org.melos.music.core.model.MonthlyListenStats
import org.melos.music.core.model.SongListenStat
import org.melos.music.core.model.WrappedRepeatLevel
import org.melos.music.core.stats.ListeningStatsRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class ListeningStatsRepositoryTest {

    @Test
    fun qualifiedThreshold_appliesShortAndLongSongRules() {
        assertEquals(30_000L, ListeningStatsRepository.qualifiedThresholdMs(0L))
        assertEquals(30_000L, ListeningStatsRepository.qualifiedThresholdMs(60_000L))
        assertEquals(30_000L, ListeningStatsRepository.qualifiedThresholdMs(240_000L))
        assertEquals(20_000L, ListeningStatsRepository.qualifiedThresholdMs(40_000L))
        assertEquals(500L, ListeningStatsRepository.qualifiedThresholdMs(400L))
    }

    @Test
    fun retentionAndWrappedWindowRules_matchExpectedDates() {
        val janDate = LocalDate.of(2026, 1, 15)
        assertTrue(ListeningStatsRepository.isAnnualRecapWindow(janDate))
        assertEquals(2025, ListeningStatsRepository.annualWrappedYear(janDate))
        assertTrue(ListeningStatsRepository.shouldRetainMonth("2025-12", janDate))
        assertTrue(ListeningStatsRepository.shouldRetainMonth("2026-01", janDate))
        assertFalse(ListeningStatsRepository.shouldRetainMonth("2024-12", janDate))

        val febDate = LocalDate.of(2026, 2, 1)
        assertFalse(ListeningStatsRepository.isAnnualRecapWindow(febDate))
        assertEquals(2026, ListeningStatsRepository.annualWrappedYear(febDate))
        assertFalse(ListeningStatsRepository.shouldRetainMonth("2025-12", febDate))
        assertTrue(ListeningStatsRepository.shouldRetainMonth("2026-01", febDate))

        assertTrue(ListeningStatsRepository.isAnnualRecapWindow(LocalDate.of(2026, 11, 20)))
        assertFalse(ListeningStatsRepository.isAnnualRecapWindow(LocalDate.of(2026, 11, 19)))
    }

    @Test
    fun buildWrappedSummary_ranksSongsArtistsAndRepeatLevels() {
        val months = listOf(
            MonthlyListenStats(
                monthKey = "2025-03",
                totalSeconds = 1800L,
                songs = listOf(
                    SongListenStat("t1", "Song One", "Artist A", playCount = 12, totalSeconds = 1200L),
                    SongListenStat("t2", "Song Two", "Artist B", playCount = 5, totalSeconds = 600L)
                )
            ),
            MonthlyListenStats(
                monthKey = "2025-08",
                totalSeconds = 2400L,
                songs = listOf(
                    SongListenStat("t1", "Song One", "Artist A", playCount = 8, totalSeconds = 900L),
                    SongListenStat("t3", "Song Three", "Artist C", playCount = 2, totalSeconds = 300L)
                )
            )
        )

        val summary = ListeningStatsRepository.buildWrappedSummary(months, 2025)
        assertEquals(70, summary.totalMinutes)
        assertEquals(8, summary.topMonth)
        assertEquals("t1", summary.topSongs.first().trackId)
        assertEquals(20, summary.topSongs.first().playCount)
        assertEquals(2, summary.topSongMonthCount)
        assertEquals("Artist A", summary.topArtists.first().name)
        assertEquals(WrappedRepeatLevel.TAKEOVER, summary.repeatLevel)
    }

    @Test
    fun recordListeningDelta_prunesPreviousYearStartingInFebruary() = runBlocking {
        val fakeDao = FakeStatsDao()
        fakeDao.upsertMonth(MonthlyStatsEntity("2025-11", 500L, 1L))
        fakeDao.upsertMonthSong(MonthlySongStatEntity("2025-11", "old", "Old", "A", null, 0L, 2, 500L, 1L))

        val repo = ListeningStatsRepository(fakeDao, clockNow = { LocalDate.of(2026, 2, 2) })
        repo.recordListeningDelta(track = null, listenedSeconds = 90L, incrementPlayCount = false)

        val storedMonths = fakeDao.getAllMonths().map { it.monthKey }
        assertEquals(listOf("2026-02"), storedMonths)
        assertTrue(fakeDao.getMonthSongs("2025-11").isEmpty())
    }

    private class FakeStatsDao : ListeningStatsDao {
        private val months = linkedMapOf<String, MonthlyStatsEntity>()
        private val songs = mutableListOf<MonthlySongStatEntity>()

        override fun observeAllMonths(): Flow<List<MonthlyStatsEntity>> = MutableStateFlow(months.values.toList())
        override suspend fun getAllMonths(): List<MonthlyStatsEntity> = months.values.sortedByDescending { it.monthKey }
        override suspend fun getMonth(monthKey: String): MonthlyStatsEntity? = months[monthKey]
        override suspend fun upsertMonth(month: MonthlyStatsEntity) { months[month.monthKey] = month }
        override suspend fun deleteMonth(monthKey: String) { months.remove(monthKey) }
        override suspend fun clearAllMonths() { months.clear() }
        override fun observeMonthSongs(monthKey: String): Flow<List<MonthlySongStatEntity>> = MutableStateFlow(songs.filter { it.monthKey == monthKey })
        override fun observeAllMonthSongs(): Flow<List<MonthlySongStatEntity>> = MutableStateFlow(songs.toList())
        override suspend fun getMonthSongs(monthKey: String): List<MonthlySongStatEntity> = songs.filter { it.monthKey == monthKey }
        override suspend fun getMonthSong(monthKey: String, trackId: String): MonthlySongStatEntity? =
            songs.firstOrNull { it.monthKey == monthKey && it.trackId == trackId }
        override suspend fun upsertMonthSong(song: MonthlySongStatEntity) {
            songs.removeAll { it.monthKey == song.monthKey && it.trackId == song.trackId }
            songs += song
        }
        override suspend fun deleteMonthSongs(monthKey: String) { songs.removeAll { it.monthKey == monthKey } }
        override suspend fun clearAllMonthSongs() { songs.clear() }
    }
}
