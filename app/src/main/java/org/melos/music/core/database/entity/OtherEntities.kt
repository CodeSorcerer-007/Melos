package org.melos.music.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.melos.music.core.model.Playlist

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val trackCount: Int,
    val createdAt: Long,
    val isSmart: Boolean,
    val smartRule: String?
) {
    fun toDomain(): Playlist = Playlist(
        id = id,
        name = name,
        description = description,
        trackCount = trackCount,
        createdAt = createdAt,
        isSmart = isSmart,
        smartRule = smartRule
    )

    companion object {
        fun fromDomain(playlist: Playlist): PlaylistEntity = PlaylistEntity(
            id = playlist.id,
            name = playlist.name,
            description = playlist.description,
            trackCount = playlist.trackCount,
            createdAt = playlist.createdAt,
            isSmart = playlist.isSmart,
            smartRule = playlist.smartRule
        )
    }
}

@Entity(
    tableName = "playlist_track_cross_ref",
    primaryKeys = ["playlistId", "trackId"]
)
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val trackId: String,
    val position: Int
)

@Entity(tableName = "play_history")
data class PlayHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val trackId: String,
    val timestamp: Long,
    val completedRatio: Float
)

@Entity(tableName = "radio_stations")
data class RadioStationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val homepageUrl: String,
    val faviconUrl: String,
    val country: String,
    val language: String,
    val tags: String,
    val codec: String,
    val bitrate: Int,
    val isFavorite: Boolean
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val trackId: String,
    val trackTitle: String,
    val artistName: String,
    val downloadUrl: String,
    val localUri: String?,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val status: String,
    val errorMessage: String?,
    val createdAt: Long
)
