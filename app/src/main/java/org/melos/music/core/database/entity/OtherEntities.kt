package org.melos.music.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.PlaylistFolder
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.SongListenStat

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val trackCount: Int,
    val createdAt: Long,
    val isSmart: Boolean,
    val smartRule: String?,
    val folderId: String? = null,
    val isPinned: Boolean = false,
    val pinnedOrder: Int = 0,
    val artworkUri: String? = null,
    val sourceType: String = PlaylistSourceType.USER_CREATED.name,
    val externalId: String? = null
) {
    fun toDomain(): Playlist = Playlist(
        id = id,
        name = name,
        description = description,
        trackCount = trackCount,
        createdAt = createdAt,
        isSmart = isSmart,
        smartRule = smartRule,
        folderId = folderId,
        isPinned = isPinned,
        pinnedOrder = pinnedOrder,
        artworkUri = artworkUri,
        sourceType = runCatching { PlaylistSourceType.valueOf(sourceType) }
            .getOrDefault(PlaylistSourceType.USER_CREATED),
        externalId = externalId
    )

    companion object {
        fun fromDomain(playlist: Playlist): PlaylistEntity = PlaylistEntity(
            id = playlist.id,
            name = playlist.name,
            description = playlist.description,
            trackCount = playlist.trackCount,
            createdAt = playlist.createdAt,
            isSmart = playlist.isSmart,
            smartRule = playlist.smartRule,
            folderId = playlist.folderId,
            isPinned = playlist.isPinned,
            pinnedOrder = playlist.pinnedOrder,
            artworkUri = playlist.artworkUri,
            sourceType = playlist.sourceType.name,
            externalId = playlist.externalId
        )
    }
}

@Entity(tableName = "playlist_folders")
data class PlaylistFolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val sortOrder: Int = 0
) {
    fun toDomain(): PlaylistFolder = PlaylistFolder(
        id = id,
        name = name,
        createdAt = createdAt,
        sortOrder = sortOrder
    )

    companion object {
        fun fromDomain(folder: PlaylistFolder): PlaylistFolderEntity = PlaylistFolderEntity(
            id = folder.id,
            name = folder.name,
            createdAt = folder.createdAt,
            sortOrder = folder.sortOrder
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
    val createdAt: Long,
    val artworkUrl: String? = null,
    val playlistId: String? = null
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val timestamp: Long
)

@Entity(tableName = "monthly_stats")
data class MonthlyStatsEntity(
    @PrimaryKey val monthKey: String,
    val totalSeconds: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "monthly_song_stats",
    primaryKeys = ["monthKey", "trackId"]
)
data class MonthlySongStatEntity(
    val monthKey: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val durationMs: Long,
    val playCount: Int,
    val totalSeconds: Long,
    val lastPlayedMs: Long
) {
    fun toDomain(): SongListenStat = SongListenStat(
        trackId = trackId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
        playCount = playCount,
        totalSeconds = totalSeconds,
        lastPlayedMs = lastPlayedMs
    )
}

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val cacheKey: String,
    val source: String,
    val syncedLrc: String?,
    val plainText: String?,
    val updatedAt: Long
)

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val deviceId: String,
    val name: String,
    val secretBase64: String,
    val lastSyncedAtMs: Long
)

@Entity(tableName = "sync_records")
data class SyncRecordEntity(
    @PrimaryKey val recordKey: String,
    val kind: String,
    val clock: Long,
    val deviceId: String,
    val deleted: Boolean,
    val payloadJson: String,
    val epoch: String? = null
)
