package org.melos.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.melos.music.core.database.entity.DownloadEntity
import org.melos.music.core.database.entity.LyricsCacheEntity
import org.melos.music.core.database.entity.MonthlySongStatEntity
import org.melos.music.core.database.entity.MonthlyStatsEntity
import org.melos.music.core.database.entity.PairedDeviceEntity
import org.melos.music.core.database.entity.PlayHistoryEntity
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistFolderEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.RadioStationEntity
import org.melos.music.core.database.entity.SearchHistoryEntity
import org.melos.music.core.database.entity.SyncRecordEntity
import org.melos.music.core.database.entity.TrackEntity

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, pinnedOrder ASC, name COLLATE NOCASE ASC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY isPinned DESC, pinnedOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylistById(id: String): PlaylistEntity?

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("UPDATE playlists SET name = :name, description = :description WHERE id = :id")
    suspend fun renamePlaylist(id: String, name: String, description: String)

    @Query("UPDATE playlists SET isPinned = :isPinned, pinnedOrder = :pinnedOrder WHERE id = :id")
    suspend fun setPinned(id: String, isPinned: Boolean, pinnedOrder: Int)

    @Query("UPDATE playlists SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?)

    @Query("UPDATE playlists SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolderFromPlaylists(folderId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun clearTracksForPlaylist(playlistId: String)

    @Query("SELECT * FROM playlist_track_cross_ref WHERE playlistId = :playlistId ORDER BY position ASC")
    suspend fun getCrossRefsForPlaylist(playlistId: String): List<PlaylistTrackCrossRef>

    @Query("""
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref ref ON t.id = ref.trackId
        WHERE ref.playlistId = :playlistId
        ORDER BY ref.position ASC
    """)
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>

    @Query("""
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref ref ON t.id = ref.trackId
        WHERE ref.playlistId = :playlistId
        ORDER BY ref.position ASC
    """)
    suspend fun getTracksForPlaylist(playlistId: String): List<TrackEntity>

    @Query("UPDATE playlists SET trackCount = (SELECT COUNT(*) FROM playlist_track_cross_ref WHERE playlistId = :playlistId) WHERE id = :playlistId")
    suspend fun updatePlaylistTrackCount(playlistId: String)

    @Query("SELECT * FROM playlist_folders ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    fun observeAllFolders(): Flow<List<PlaylistFolderEntity>>

    @Query("SELECT * FROM playlist_folders ORDER BY sortOrder ASC, name COLLATE NOCASE ASC")
    suspend fun getAllFolders(): List<PlaylistFolderEntity>

    @Upsert
    suspend fun upsertFolder(folder: PlaylistFolderEntity)

    @Query("UPDATE playlist_folders SET name = :name WHERE id = :id")
    suspend fun renameFolder(id: String, name: String)

    @Query("DELETE FROM playlist_folders WHERE id = :id")
    suspend fun deleteFolder(id: String)
}

@Dao
interface PlayHistoryDao {
    @Insert
    suspend fun recordHistory(history: PlayHistoryEntity)

    @Query("SELECT * FROM play_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentHistory(limit: Int = 100): Flow<List<PlayHistoryEntity>>

    @Query("DELETE FROM play_history")
    suspend fun clearHistory()
}

@Dao
interface RadioStationDao {
    @Query("SELECT * FROM radio_stations ORDER BY isFavorite DESC, name COLLATE NOCASE ASC")
    fun observeAllStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllStations(): List<RadioStationEntity>

    @Query("SELECT * FROM radio_stations WHERE isFavorite = 1")
    fun observeFavoriteStations(): Flow<List<RadioStationEntity>>

    @Upsert
    suspend fun upsertStations(stations: List<RadioStationEntity>)

    @Query("UPDATE radio_stations SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: String, isFavorite: Boolean)

    @Query("DELETE FROM radio_stations WHERE id = :id")
    suspend fun deleteStation(id: String)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAllDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status = 'COMPLETED'")
    fun observeCompletedDownloads(): Flow<List<DownloadEntity>>

    @Upsert
    suspend fun upsertDownload(download: DownloadEntity)

    @Query("UPDATE downloads SET downloadedBytes = :bytes, totalBytes = :totalBytes, status = :status, localUri = COALESCE(:localUri, localUri), errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateProgress(
        id: String,
        bytes: Long,
        totalBytes: Long,
        status: String,
        localUri: String? = null,
        errorMessage: String? = null
    )

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentQueries(limit: Int = 25): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history ORDER BY timestamp DESC")
    suspend fun getAllQueries(): List<SearchHistoryEntity>

    @Upsert
    suspend fun upsertQuery(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun deleteQuery(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface ListeningStatsDao {
    @Query("SELECT * FROM monthly_stats ORDER BY monthKey DESC")
    fun observeAllMonths(): Flow<List<MonthlyStatsEntity>>

    @Query("SELECT * FROM monthly_stats ORDER BY monthKey DESC")
    suspend fun getAllMonths(): List<MonthlyStatsEntity>

    @Query("SELECT * FROM monthly_stats WHERE monthKey = :monthKey")
    suspend fun getMonth(monthKey: String): MonthlyStatsEntity?

    @Upsert
    suspend fun upsertMonth(month: MonthlyStatsEntity)

    @Query("DELETE FROM monthly_stats WHERE monthKey = :monthKey")
    suspend fun deleteMonth(monthKey: String)

    @Query("DELETE FROM monthly_stats")
    suspend fun clearAllMonths()

    @Query("SELECT * FROM monthly_song_stats WHERE monthKey = :monthKey ORDER BY playCount DESC, totalSeconds DESC, lastPlayedMs DESC")
    fun observeMonthSongs(monthKey: String): Flow<List<MonthlySongStatEntity>>

    @Query("SELECT * FROM monthly_song_stats ORDER BY monthKey DESC, playCount DESC, totalSeconds DESC")
    fun observeAllMonthSongs(): Flow<List<MonthlySongStatEntity>>

    @Query("SELECT * FROM monthly_song_stats WHERE monthKey = :monthKey ORDER BY playCount DESC, totalSeconds DESC, lastPlayedMs DESC")
    suspend fun getMonthSongs(monthKey: String): List<MonthlySongStatEntity>

    @Query("SELECT * FROM monthly_song_stats WHERE monthKey = :monthKey AND trackId = :trackId")
    suspend fun getMonthSong(monthKey: String, trackId: String): MonthlySongStatEntity?

    @Upsert
    suspend fun upsertMonthSong(song: MonthlySongStatEntity)

    @Query("DELETE FROM monthly_song_stats WHERE monthKey = :monthKey")
    suspend fun deleteMonthSongs(monthKey: String)

    @Query("DELETE FROM monthly_song_stats")
    suspend fun clearAllMonthSongs()
}

@Dao
interface LyricsCacheDao {
    @Query("SELECT * FROM lyrics_cache WHERE cacheKey = :cacheKey LIMIT 1")
    suspend fun getCachedLyrics(cacheKey: String): LyricsCacheEntity?

    @Upsert
    suspend fun upsertLyrics(entry: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE updatedAt < :olderThanMs")
    suspend fun pruneOld(olderThanMs: Long)
}

@Dao
interface LocalSyncDao {
    @Query("SELECT * FROM paired_devices ORDER BY lastSyncedAtMs DESC")
    fun observePairedDevices(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices")
    suspend fun getPairedDevices(): List<PairedDeviceEntity>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun getPairedDevice(deviceId: String): PairedDeviceEntity?

    @Upsert
    suspend fun upsertPairedDevice(device: PairedDeviceEntity)

    @Query("UPDATE paired_devices SET lastSyncedAtMs = :timestamp WHERE deviceId = :deviceId")
    suspend fun updateLastSynced(deviceId: String, timestamp: Long)

    @Query("DELETE FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun deletePairedDevice(deviceId: String)

    @Query("SELECT * FROM sync_records")
    suspend fun getAllSyncRecords(): List<SyncRecordEntity>

    @Upsert
    suspend fun upsertSyncRecords(records: List<SyncRecordEntity>)

    @Query("DELETE FROM sync_records")
    suspend fun clearSyncRecords()
}
