package org.melos.music.core.repository

import kotlinx.coroutines.flow.Flow
import org.melos.music.core.model.Album
import org.melos.music.core.model.Artist
import org.melos.music.core.model.Track

interface MusicRepository {
    fun observeAllTracks(): Flow<List<Track>>
    fun observeFavoriteTracks(): Flow<List<Track>>
    fun observeDownloadedTracks(): Flow<List<Track>>
    fun observeRecentlyAdded(limit: Int = 50): Flow<List<Track>>
    fun observeRecentlyPlayed(limit: Int = 50): Flow<List<Track>>
    fun observeMostPlayed(limit: Int = 50): Flow<List<Track>>
    fun observeAlbums(): Flow<List<Album>>
    fun observeArtists(): Flow<List<Artist>>
    fun observeTracksByAlbum(album: String): Flow<List<Track>>
    fun observeTracksByArtist(artist: String): Flow<List<Track>>
    fun observeTracksByGenre(genre: String): Flow<List<Track>>

    suspend fun getTrackById(id: String): Track?
    suspend fun getTrackByExternalId(externalId: String): Track?
    suspend fun search(query: String): List<Track>
    suspend fun setFavorite(trackId: String, isFavorite: Boolean)
    suspend fun setFavoriteForTrack(track: Track, isFavorite: Boolean)
    suspend fun recordPlay(trackId: String)
    suspend fun setLocalFileUri(trackId: String, localFileUri: String?)
    suspend fun insertOrUpdateTracks(tracks: List<Track>)
    suspend fun deleteTrack(trackId: String)
}
