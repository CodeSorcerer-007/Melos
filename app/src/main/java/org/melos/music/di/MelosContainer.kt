package org.melos.music.di

import android.content.Context
import org.melos.music.core.database.MelosDatabase
import org.melos.music.core.media.EqualizerEngine
import org.melos.music.core.media.MelosAudioEngine
import org.melos.music.core.repository.DownloadRepository
import org.melos.music.core.repository.DownloadRepositoryImpl
import org.melos.music.core.repository.LegalCatalogRepository
import org.melos.music.core.repository.LegalCatalogRepositoryImpl
import org.melos.music.core.repository.MusicRepository
import org.melos.music.core.repository.MusicRepositoryImpl
import org.melos.music.core.repository.PlaylistRepository
import org.melos.music.core.repository.PlaylistRepositoryImpl
import org.melos.music.core.repository.RadioStationRepository
import org.melos.music.core.repository.RadioStationRepositoryImpl
import org.melos.music.core.repository.UserPreferencesRepository
import org.melos.music.core.repository.UserPreferencesRepositoryImpl

class MelosContainer(private val context: Context) {

    val database: MelosDatabase by lazy {
        MelosDatabase.getInstance(context)
    }

    val musicRepository: MusicRepository by lazy {
        MusicRepositoryImpl(database.trackDao())
    }

    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepositoryImpl(database.playlistDao())
    }

    val legalCatalogRepository: LegalCatalogRepository by lazy {
        LegalCatalogRepositoryImpl()
    }

    val radioStationRepository: RadioStationRepository by lazy {
        RadioStationRepositoryImpl(database.radioStationDao())
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepositoryImpl(database.downloadDao())
    }

    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepositoryImpl(context)
    }

    val equalizerEngine: EqualizerEngine by lazy {
        EqualizerEngine(context)
    }

    val audioEngine: MelosAudioEngine by lazy {
        MelosAudioEngine(context, equalizerEngine)
    }
}
