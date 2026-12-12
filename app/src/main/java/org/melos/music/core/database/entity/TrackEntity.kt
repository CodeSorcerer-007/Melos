package org.melos.music.core.database.entity

import android.net.Uri
import androidx.room.Entity
import androidx.room.PrimaryKey
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Track

@Entity(tableName = "tracks")
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val durationMs: Long,
    val mediaUri: String,
    val artworkUri: String?,
    val trackNumber: Int,
    val discNumber: Int,
    val year: Int,
    val genre: String,
    val composer: String,
    val mimeType: String,
    val fileSize: Long,
    val dateAdded: Long,
    val sourceType: String,
    val licenseName: String?,
    val licenseUrl: String?,
    val attribution: String?,
    val canDownload: Boolean,
    val downloadUrl: String?,
    val isFavorite: Boolean,
    val playCount: Int,
    val lastPlayedTimestamp: Long,
    // Audio quality metrics
    val audioFormat: String,
    val bitrateBps: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val channelCount: Int,
    val isLossless: Boolean,
    val isHiRes: Boolean,
    // Online streaming & offline download extensions (v2)
    val externalId: String? = null,
    val localFileUri: String? = null,
    val isLive: Boolean = false,
    val channelId: String? = null,
    val sponsorSegmentsJson: String? = null
) {
    fun toDomain(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        durationMs = durationMs,
        mediaUri = Uri.parse(mediaUri),
        artworkUri = artworkUri?.let { Uri.parse(it) },
        trackNumber = trackNumber,
        discNumber = discNumber,
        year = year,
        genre = genre,
        composer = composer,
        mimeType = mimeType,
        fileSize = fileSize,
        dateAdded = dateAdded,
        sourceType = runCatching { AudioSourceType.valueOf(sourceType) }.getOrDefault(AudioSourceType.LOCAL_STORAGE),
        licenseName = licenseName,
        licenseUrl = licenseUrl,
        attribution = attribution,
        canDownload = canDownload,
        downloadUrl = downloadUrl,
        isFavorite = isFavorite,
        playCount = playCount,
        lastPlayedTimestamp = lastPlayedTimestamp,
        audioQuality = AudioQuality(
            format = audioFormat,
            bitrateBps = bitrateBps,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            channelCount = channelCount,
            isLossless = isLossless,
            isHiRes = isHiRes
        ),
        externalId = externalId,
        localFileUri = localFileUri?.let { Uri.parse(it) },
        isLive = isLive,
        channelId = channelId
    )

    companion object {
        fun fromDomain(track: Track, sponsorSegmentsJson: String? = null): TrackEntity = TrackEntity(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            albumArtist = track.albumArtist,
            durationMs = track.durationMs,
            mediaUri = track.mediaUri.toString(),
            artworkUri = track.artworkUri?.toString(),
            trackNumber = track.trackNumber,
            discNumber = track.discNumber,
            year = track.year,
            genre = track.genre,
            composer = track.composer,
            mimeType = track.mimeType,
            fileSize = track.fileSize,
            dateAdded = track.dateAdded,
            sourceType = track.sourceType.name,
            licenseName = track.licenseName,
            licenseUrl = track.licenseUrl,
            attribution = track.attribution,
            canDownload = track.canDownload,
            downloadUrl = track.downloadUrl,
            isFavorite = track.isFavorite,
            playCount = track.playCount,
            lastPlayedTimestamp = track.lastPlayedTimestamp,
            audioFormat = track.audioQuality.format,
            bitrateBps = track.audioQuality.bitrateBps,
            sampleRateHz = track.audioQuality.sampleRateHz,
            bitDepth = track.audioQuality.bitDepth,
            channelCount = track.audioQuality.channelCount,
            isLossless = track.audioQuality.isLossless,
            isHiRes = track.audioQuality.isHiRes,
            externalId = track.externalId,
            localFileUri = track.localFileUri?.toString(),
            isLive = track.isLive,
            channelId = track.channelId,
            sponsorSegmentsJson = sponsorSegmentsJson
        )
    }
}
