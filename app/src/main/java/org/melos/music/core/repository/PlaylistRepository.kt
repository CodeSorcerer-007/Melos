package org.melos.music.core.repository

import kotlinx.coroutines.flow.Flow
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.Track

interface PlaylistRepository {
    fun observeAllPlaylists(): Flow<List<Playlist>>
    fun observeTracksForPlaylist(playlistId: String): Flow<List<Track>>
    suspend fun getPlaylistById(id: String): Playlist?
    suspend fun createPlaylist(name: String, description: String = ""): Playlist
    suspend fun deletePlaylist(playlistId: String)
    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int = 0)
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)
}
