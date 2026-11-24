package org.melos.music.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import org.melos.music.core.database.dao.DownloadDao
import org.melos.music.core.database.dao.PlayHistoryDao
import org.melos.music.core.database.dao.PlaylistDao
import org.melos.music.core.database.dao.RadioStationDao
import org.melos.music.core.database.dao.TrackDao
import org.melos.music.core.database.entity.DownloadEntity
import org.melos.music.core.database.entity.PlayHistoryEntity
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.RadioStationEntity
import org.melos.music.core.database.entity.TrackEntity

@Database(
    entities = [
        TrackEntity::class,
        PlaylistEntity::class,
        PlaylistTrackCrossRef::class,
        PlayHistoryEntity::class,
        RadioStationEntity::class,
        DownloadEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MelosDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playHistoryDao(): PlayHistoryDao
    abstract fun radioStationDao(): RadioStationDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: MelosDatabase? = null

        fun getInstance(context: Context): MelosDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    MelosDatabase::class.java,
                    "melos_music.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
