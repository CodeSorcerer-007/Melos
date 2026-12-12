package org.melos.music.core.model

import android.net.Uri

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val durationMs: Long = 0L,
    val mediaUri: Uri,
    val artworkUri: Uri? = null,
    val trackNumber: Int = 0,
    val discNumber: Int = 1,
    val year: Int = 0,
    val genre: String = "",
    val composer: String = "",
    val mimeType: String = "audio/mpeg",
    val fileSize: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val sourceType: AudioSourceType = AudioSourceType.LOCAL_STORAGE,
    val licenseName: String? = null,
    val licenseUrl: String? = null,
    val attribution: String? = null,
    val canDownload: Boolean = false,
    val downloadUrl: String? = null,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedTimestamp: Long = 0L,
    val audioQuality: AudioQuality = AudioQuality(),
    val externalId: String? = null,
    val localFileUri: Uri? = null,
    val isLive: Boolean = false,
    val channelId: String? = null
) {
    /** Returns the offline file URI when downloaded, otherwise the canonical media URI. */
    val playbackUri: Uri
        get() = localFileUri ?: mediaUri

    val isOnlineTrack: Boolean
        get() = sourceType == AudioSourceType.ONLINE_STREAM || !externalId.isNullOrBlank()
}
