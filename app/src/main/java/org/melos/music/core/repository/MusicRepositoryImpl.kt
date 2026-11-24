package org.melos.music.core.repository

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.melos.music.core.database.dao.TrackDao
import org.melos.music.core.database.entity.TrackEntity
import org.melos.music.core.model.Album
import org.melos.music.core.model.Artist
import org.melos.music.core.model.Track

class MusicRepositoryImpl(
    private val trackDao: TrackDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : MusicRepository {

    override fun observeAllTracks(): Flow<List<Track>> =
        trackDao.observeAllTracks().map { entities -> entities.map { it.toDomain() } }

    override fun observeFavoriteTracks(): Flow<List<Track>> =
        trackDao.observeFavoriteTracks().map { entities -> entities.map { it.toDomain() } }

    override fun observeRecentlyAdded(limit: Int): Flow<List<Track>> =
        trackDao.observeRecentlyAdded(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> =
        trackDao.observeRecentlyPlayed(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeMostPlayed(limit: Int): Flow<List<Track>> =
        trackDao.observeMostPlayed(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeAlbums(): Flow<List<Album>> =
        trackDao.observeAllTracks().map { entities ->
            entities.groupBy { it.album }
                .filterKeys { it.isNotBlank() }
                .map { (albumTitle, tracks) ->
                    val first = tracks.first()
                    Album(
                        id = albumTitle,
                        title = albumTitle,
                        artist = first.artist,
                        year = tracks.map { it.year }.filter { it > 0 }.minOrNull() ?: 0,
                        trackCount = tracks.size,
                        artworkUri = first.artworkUri?.let { android.net.Uri.parse(it) }
                    )
                }.sortedBy { it.title.lowercase() }
        }

    override fun observeArtists(): Flow<List<Artist>> =
        trackDao.observeAllTracks().map { entities ->
            entities.groupBy { it.artist }
                .filterKeys { it.isNotBlank() }
                .map { (artistName, tracks) ->
                    val albumCount = tracks.map { it.album }.filter { it.isNotBlank() }.distinct().size
                    val first = tracks.first()
                    Artist(
                        id = artistName,
                        name = artistName,
                        trackCount = tracks.size,
                        albumCount = albumCount,
                        artworkUri = first.artworkUri?.let { android.net.Uri.parse(it) }
                    )
                }.sortedBy { it.name.lowercase() }
        }

    override fun observeTracksByAlbum(album: String): Flow<List<Track>> =
        trackDao.observeTracksByAlbum(album).map { entities -> entities.map { it.toDomain() } }

    override fun observeTracksByArtist(artist: String): Flow<List<Track>> =
        trackDao.observeTracksByArtist(artist).map { entities -> entities.map { it.toDomain() } }

    override fun observeTracksByGenre(genre: String): Flow<List<Track>> =
        trackDao.observeTracksByGenre(genre).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getTrackById(id: String): Track? = withContext(ioDispatcher) {
        trackDao.getTrackById(id)?.toDomain()
    }

    override suspend fun search(query: String): List<Track> = withContext(ioDispatcher) {
        trackDao.searchTracks(query).map { it.toDomain() }
    }

    override suspend fun setFavorite(trackId: String, isFavorite: Boolean) = withContext(ioDispatcher) {
        trackDao.setFavorite(trackId, isFavorite)
    }

    override suspend fun recordPlay(trackId: String) = withContext(ioDispatcher) {
        trackDao.recordPlay(trackId, System.currentTimeMillis())
    }

    override suspend fun insertOrUpdateTracks(tracks: List<Track>) = withContext(ioDispatcher) {
        trackDao.upsertTracks(tracks.map { TrackEntity.fromDomain(it) })
    }

    override suspend fun deleteTrack(trackId: String) = withContext(ioDispatcher) {
        trackDao.deleteTrackById(trackId)
    }
}
