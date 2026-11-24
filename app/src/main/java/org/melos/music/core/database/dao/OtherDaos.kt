package org.melos.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.melos.music.core.database.entity.DownloadEntity
import org.melos.music.core.database.entity.PlayHistoryEntity
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.RadioStationEntity
import org.melos.music.core.database.entity.TrackEntity

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE ASC")
    fun observeAllPlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    suspend fun getPlaylistById(id: String): PlaylistEntity?

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrackToPlaylist(crossRef: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    @Query("""
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref ref ON t.id = ref.trackId
        WHERE ref.playlistId = :playlistId
        ORDER BY ref.position ASC
    """)
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>

    @Query("UPDATE playlists SET trackCount = (SELECT COUNT(*) FROM playlist_track_cross_ref WHERE playlistId = :playlistId) WHERE id = :playlistId")
    suspend fun updatePlaylistTrackCount(playlistId: String)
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
    @Query("SELECT * FROM radio_stations ORDER BY name COLLATE NOCASE ASC")
    fun observeAllStations(): Flow<List<RadioStationEntity>>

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

    @Query("UPDATE downloads SET downloadedBytes = :bytes, totalBytes = :totalBytes, status = :status WHERE id = :id")
    suspend fun updateProgress(id: String, bytes: Long, totalBytes: Long, status: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: String)
}
