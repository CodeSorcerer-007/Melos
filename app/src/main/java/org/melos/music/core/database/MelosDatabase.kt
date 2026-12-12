package org.melos.music.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.melos.music.core.database.dao.DownloadDao
import org.melos.music.core.database.dao.ListeningStatsDao
import org.melos.music.core.database.dao.LocalSyncDao
import org.melos.music.core.database.dao.LyricsCacheDao
import org.melos.music.core.database.dao.PlayHistoryDao
import org.melos.music.core.database.dao.PlaylistDao
import org.melos.music.core.database.dao.RadioStationDao
import org.melos.music.core.database.dao.SearchHistoryDao
import org.melos.music.core.database.dao.TrackDao
import org.melos.music.core.database.entity.DownloadEntity
import org.melos.music.core.database.entity.LyricsCacheEntity
import org.melos.music.core.database.entity.MonthlySongStatEntity
import org.melos.music.core.database.entity.MonthlyStatsEntity
import org.melos.music.core.database.entity.PairedDeviceEntity
import org.melos.music.core.database.entity.PlayHistoryEntity
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistFolderEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.RadioStationEntity
import org.melos.music.core.database.entity.SearchHistoryEntity
import org.melos.music.core.database.entity.SyncRecordEntity
import org.melos.music.core.database.entity.TrackEntity

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistFolderEntity::class,
        PlaylistTrackCrossRef::class,
        PlayHistoryEntity::class,
        RadioStationEntity::class,
        DownloadEntity::class,
        SearchHistoryEntity::class,
        MonthlyStatsEntity::class,
        MonthlySongStatEntity::class,
        LyricsCacheEntity::class,
        PairedDeviceEntity::class,
        SyncRecordEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class MelosDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun radioStationDao(): RadioStationDao
    abstract fun downloadDao(): DownloadDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun listeningStatsDao(): ListeningStatsDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun localSyncDao(): LocalSyncDao

    companion object {
        @Volatile
        private var INSTANCE: MelosDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tracks ADD COLUMN externalId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN localFileUri TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN isLive INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE tracks ADD COLUMN channelId TEXT")
                db.execSQL("ALTER TABLE tracks ADD COLUMN sponsorSegmentsJson TEXT")

                db.execSQL("ALTER TABLE playlists ADD COLUMN folderId TEXT")
                db.execSQL("ALTER TABLE playlists ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE playlists ADD COLUMN pinnedOrder INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE playlists ADD COLUMN artworkUri TEXT")
                db.execSQL("ALTER TABLE playlists ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'USER_CREATED'")
                db.execSQL("ALTER TABLE playlists ADD COLUMN externalId TEXT")

                db.execSQL("ALTER TABLE downloads ADD COLUMN artworkUrl TEXT")
                db.execSQL("ALTER TABLE downloads ADD COLUMN playlistId TEXT")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_folders (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS search_history (
                        query TEXT NOT NULL PRIMARY KEY,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS monthly_stats (
                        monthKey TEXT NOT NULL PRIMARY KEY,
                        totalSeconds INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS monthly_song_stats (
                        monthKey TEXT NOT NULL,
                        trackId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        artworkUrl TEXT,
                        durationMs INTEGER NOT NULL,
                        playCount INTEGER NOT NULL,
                        totalSeconds INTEGER NOT NULL,
                        lastPlayedMs INTEGER NOT NULL,
                        PRIMARY KEY(monthKey, trackId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS lyrics_cache (
                        cacheKey TEXT NOT NULL PRIMARY KEY,
                        source TEXT NOT NULL,
                        syncedLrc TEXT,
                        plainText TEXT,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS paired_devices (
                        deviceId TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        secretBase64 TEXT NOT NULL,
                        lastSyncedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_records (
                        recordKey TEXT NOT NULL PRIMARY KEY,
                        kind TEXT NOT NULL,
                        clock INTEGER NOT NULL,
                        deviceId TEXT NOT NULL,
                        deleted INTEGER NOT NULL,
                        payloadJson TEXT NOT NULL,
                        epoch TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): MelosDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MelosDatabase::class.java,
                    "melos_music.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
