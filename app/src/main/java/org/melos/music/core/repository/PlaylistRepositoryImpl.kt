package org.melos.music.core.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.melos.music.core.database.dao.PlaylistDao
import org.melos.music.core.database.dao.TrackDao
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistFolderEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.TrackEntity
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.PlaylistFolder
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.Track
import java.util.UUID

class PlaylistRepositoryImpl(
    private val playlistDao: PlaylistDao,
    private val trackDao: TrackDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : PlaylistRepository {

    companion object {
        const val MAX_PINNED_PLAYLISTS = 5
    }

    override fun observeAllPlaylists(): Flow<List<Playlist>> =
        playlistDao.observeAllPlaylists().map { entities -> entities.map { it.toDomain() } }

    override fun observeAllFolders(): Flow<List<PlaylistFolder>> =
        playlistDao.observeAllFolders().map { entities -> entities.map { it.toDomain() } }

    override fun observeTracksForPlaylist(playlistId: String): Flow<List<Track>> =
        playlistDao.observeTracksForPlaylist(playlistId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getPlaylistById(id: String): Playlist? = withContext(ioDispatcher) {
        playlistDao.getPlaylistById(id)?.toDomain()
    }

    override suspend fun getTracksForPlaylist(playlistId: String): List<Track> = withContext(ioDispatcher) {
        playlistDao.getTracksForPlaylist(playlistId).map { it.toDomain() }
    }

    override suspend fun createPlaylist(
        name: String,
        description: String,
        folderId: String?,
        artworkUri: String?,
        sourceType: PlaylistSourceType,
        externalId: String?
    ): Playlist = withContext(ioDispatcher) {
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Untitled Playlist" },
            description = description.trim(),
            createdAt = System.currentTimeMillis(),
            folderId = folderId,
            artworkUri = artworkUri,
            sourceType = sourceType,
            externalId = externalId
        )
        playlistDao.upsertPlaylist(PlaylistEntity.fromDomain(playlist))
        playlist
    }

    override suspend fun renamePlaylist(playlistId: String, newName: String, newDescription: String) =
        withContext(ioDispatcher) {
            val cleanName = newName.trim()
            if (cleanName.isNotEmpty()) {
                playlistDao.renamePlaylist(playlistId, cleanName, newDescription.trim())
            }
        }

    override suspend fun togglePinPlaylist(playlistId: String): Boolean = withContext(ioDispatcher) {
        val target = playlistDao.getPlaylistById(playlistId) ?: return@withContext false
        if (target.isPinned) {
            playlistDao.setPinned(playlistId, isPinned = false, pinnedOrder = 0)
            return@withContext true
        }
        val currentPinned = playlistDao.getAllPlaylists().filter { it.isPinned }
        if (currentPinned.size >= MAX_PINNED_PLAYLISTS) {
            return@withContext false
        }
        val nextOrder = (currentPinned.maxOfOrNull { it.pinnedOrder } ?: 0) + 1
        playlistDao.setPinned(playlistId, isPinned = true, pinnedOrder = nextOrder)
        true
    }

    override suspend fun movePlaylistToFolder(playlistId: String, folderId: String?) = withContext(ioDispatcher) {
        playlistDao.setFolder(playlistId, folderId)
    }

    override suspend fun deletePlaylist(playlistId: String) = withContext(ioDispatcher) {
        playlistDao.clearTracksForPlaylist(playlistId)
        playlistDao.deletePlaylist(playlistId)
    }

    override suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int?) =
        withContext(ioDispatcher) {
            val resolvedPosition = position ?: (playlistDao.getCrossRefsForPlaylist(playlistId).maxOfOrNull { it.position } ?: -1) + 1
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, trackId, resolvedPosition))
            playlistDao.updatePlaylistTrackCount(playlistId)
        }

    override suspend fun addTracksToPlaylist(playlistId: String, tracks: List<Track>) = withContext(ioDispatcher) {
        if (tracks.isEmpty()) return@withContext
        trackDao?.upsertTracks(tracks.map { TrackEntity.fromDomain(it) })
        var nextPos = (playlistDao.getCrossRefsForPlaylist(playlistId).maxOfOrNull { it.position } ?: -1) + 1
        tracks.forEach { track ->
            playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(playlistId, track.id, nextPos++))
        }
        playlistDao.updatePlaylistTrackCount(playlistId)
    }

    override suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) = withContext(ioDispatcher) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
        playlistDao.updatePlaylistTrackCount(playlistId)
    }

    override suspend fun createFolder(name: String): PlaylistFolder = withContext(ioDispatcher) {
        val cleanName = name.trim().ifBlank { "New Folder" }
        val existing = playlistDao.getAllFolders()
        val folder = PlaylistFolder(
            id = "folder_${UUID.randomUUID()}",
            name = cleanName,
            createdAt = System.currentTimeMillis(),
            sortOrder = (existing.maxOfOrNull { it.sortOrder } ?: 0) + 1
        )
        playlistDao.upsertFolder(PlaylistFolderEntity.fromDomain(folder))
        folder
    }

    override suspend fun renameFolder(folderId: String, newName: String) = withContext(ioDispatcher) {
        val cleanName = newName.trim()
        if (cleanName.isNotEmpty()) {
            playlistDao.renameFolder(folderId, cleanName)
        }
    }

    override suspend fun deleteFolder(folderId: String) = withContext(ioDispatcher) {
        playlistDao.clearFolderFromPlaylists(folderId)
        playlistDao.deleteFolder(folderId)
    }
}
