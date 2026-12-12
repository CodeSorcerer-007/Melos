package org.melos.music.core.model

import android.net.Uri

enum class DownloadStatus {
    PENDING,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    PAUSED
}

data class DownloadItem(
    val id: String,
    val trackId: String,
    val trackTitle: String,
    val artistName: String,
    val downloadUrl: String,
    val localUri: Uri? = null,
    val totalBytes: Long = 0L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val artworkUrl: String? = null,
    val playlistId: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0) downloadedBytes.toFloat() / totalBytes.toFloat() else 0f
}

data class RadioStation(
    val id: String,
    val name: String,
    val streamUrl: String,
    val homepageUrl: String = "",
    val faviconUrl: String = "",
    val country: String = "",
    val language: String = "",
    val tags: List<String> = emptyList(),
    val codec: String = "MP3",
    val bitrate: Int = 128,
    val isFavorite: Boolean = false
)
