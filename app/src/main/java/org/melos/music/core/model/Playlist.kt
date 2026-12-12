package org.melos.music.core.model

import android.net.Uri

enum class PlaylistSourceType {
    USER_CREATED,
    ONLINE_IMPORTED,
    CURATED,
    SPOTIFY_CSV_IMPORTED
}

enum class PlaylistSortOrder {
    DEFAULT,
    TITLE,
    ARTIST,
    DATE_ADDED
}

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int = 0,
    val trackCount: Int = 0,
    val artworkUri: Uri? = null
)

data class Artist(
    val id: String,
    val name: String,
    val trackCount: Int = 0,
    val albumCount: Int = 0,
    val artworkUri: Uri? = null
)

data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val trackCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val isSmart: Boolean = false,
    val smartRule: String? = null,
    val folderId: String? = null,
    val isPinned: Boolean = false,
    val pinnedOrder: Int = 0,
    val artworkUri: String? = null,
    val sourceType: PlaylistSourceType = PlaylistSourceType.USER_CREATED,
    val externalId: String? = null
)

data class PlaylistFolder(
    val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0
)
