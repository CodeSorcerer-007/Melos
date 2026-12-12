package org.melos.music.core.repository

import android.net.Uri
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

    override fun observeDownloadedTracks(): Flow<List<Track>> =
        trackDao.observeDownloadedTracks().map { entities -> entities.map { it.toDomain() } }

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
                        artworkUri = first.artworkUri?.let { Uri.parse(it) }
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
                        artworkUri = first.artworkUri?.let { Uri.parse(it) }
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

    override suspend fun getTrackByExternalId(externalId: String): Track? = withContext(ioDispatcher) {
        trackDao.getTrackByExternalId(externalId)?.toDomain()
    }

    override suspend fun search(query: String): List<Track> = withContext(ioDispatcher) {
        trackDao.searchTracks(query).map { it.toDomain() }
    }

    override suspend fun setFavorite(trackId: String, isFavorite: Boolean) = withContext(ioDispatcher) {
        trackDao.setFavorite(trackId, isFavorite)
    }

    override suspend fun setFavoriteForTrack(track: Track, isFavorite: Boolean) = withContext(ioDispatcher) {
        val existing = trackDao.getTrackById(track.id)
        if (existing == null) {
            trackDao.upsertTrack(TrackEntity.fromDomain(track.copy(isFavorite = isFavorite)))
        } else {
            trackDao.setFavorite(track.id, isFavorite)
        }
    }

    override suspend fun recordPlay(trackId: String) = withContext(ioDispatcher) {
        trackDao.recordPlay(trackId, System.currentTimeMillis())
    }

    override suspend fun setLocalFileUri(trackId: String, localFileUri: String?) = withContext(ioDispatcher) {
        trackDao.setLocalFileUri(trackId, localFileUri)
    }

    override suspend fun insertOrUpdateTracks(tracks: List<Track>) = withContext(ioDispatcher) {
        // Preserve existing favorite/playCount/localFileUri when refreshing catalog entries
        val merged = tracks.map { incoming ->
            val existing = trackDao.getTrackById(incoming.id)
            if (existing != null) {
                TrackEntity.fromDomain(
                    incoming.copy(
                        isFavorite = existing.isFavorite || incoming.isFavorite,
                        playCount = maxOf(existing.playCount, incoming.playCount),
                        lastPlayedTimestamp = maxOf(existing.lastPlayedTimestamp, incoming.lastPlayedTimestamp),
                        localFileUri = incoming.localFileUri ?: existing.localFileUri?.let { Uri.parse(it) }
                    ),
                    sponsorSegmentsJson = existing.sponsorSegmentsJson
                )
            } else {
                TrackEntity.fromDomain(incoming)
            }
        }
        trackDao.upsertTracks(merged)
    }

    override suspend fun deleteTrack(trackId: String) = withContext(ioDispatcher) {
        trackDao.deleteTrackById(trackId)
    }
}
