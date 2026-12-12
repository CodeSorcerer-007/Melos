package org.melos.music.core.repository

import kotlinx.coroutines.flow.Flow
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.PlaylistFolder
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.Track

interface PlaylistRepository {
    fun observeAllPlaylists(): Flow<List<Playlist>>
    fun observeAllFolders(): Flow<List<PlaylistFolder>>
    fun observeTracksForPlaylist(playlistId: String): Flow<List<Track>>
    suspend fun getPlaylistById(id: String): Playlist?
    suspend fun getTracksForPlaylist(playlistId: String): List<Track>
    suspend fun createPlaylist(
        name: String,
        description: String = "",
        folderId: String? = null,
        artworkUri: String? = null,
        sourceType: PlaylistSourceType = PlaylistSourceType.USER_CREATED,
        externalId: String? = null
    ): Playlist
    suspend fun renamePlaylist(playlistId: String, newName: String, newDescription: String = "")
    suspend fun togglePinPlaylist(playlistId: String): Boolean
    suspend fun movePlaylistToFolder(playlistId: String, folderId: String?)
    suspend fun deletePlaylist(playlistId: String)
    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int? = null)
    suspend fun addTracksToPlaylist(playlistId: String, tracks: List<Track>)
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)
    suspend fun createFolder(name: String): PlaylistFolder
    suspend fun renameFolder(folderId: String, newName: String)
    suspend fun deleteFolder(folderId: String)
}
