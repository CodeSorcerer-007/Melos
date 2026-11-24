package org.melos.music.core.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.melos.music.core.database.dao.PlaylistDao
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.Track
import java.util.UUID

class PlaylistRepositoryImpl(
    private val playlistDao: PlaylistDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PlaylistRepository {

    override fun observeAllPlaylists(): Flow<List<Playlist>> =
        playlistDao.observeAllPlaylists().map { entities -> entities.map { it.toDomain() } }

    override fun observeTracksForPlaylist(playlistId: String): Flow<List<Track>> =
        playlistDao.observeTracksForPlaylist(playlistId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getPlaylistById(id: String): Playlist? = withContext(ioDispatcher) {
        playlistDao.getPlaylistById(id)?.toDomain()
    }

    override suspend fun createPlaylist(name: String, description: String): Playlist = withContext(ioDispatcher) {
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name,
            description = description,
            createdAt = System.currentTimeMillis()
        )
        playlistDao.upsertPlaylist(PlaylistEntity.fromDomain(playlist))
        playlist
    }

    override suspend fun deletePlaylist(playlistId: String) = withContext(ioDispatcher) {
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int) = withContext(ioDispatcher) {
        playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, trackId, position))
        playlistDao.updatePlaylistTrackCount(playlistId)
    }

    override suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) = withContext(ioDispatcher) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        playlistDao.updatePlaylistTrackCount(playlistId)
    }
}
