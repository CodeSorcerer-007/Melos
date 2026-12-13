package org.melos.music.di

import android.content.Context
import okhttp3.OkHttpClient
import org.melos.music.core.backup.BackupRestoreManager
import org.melos.music.core.database.MelosDatabase
import org.melos.music.core.database.dao.ListeningStatsDao
import org.melos.music.core.database.dao.LocalSyncDao
import org.melos.music.core.database.dao.LyricsCacheDao
import org.melos.music.core.database.dao.SearchHistoryDao
import org.melos.music.core.download.MelosDownloadManager
import org.melos.music.core.lyrics.OnlineLyricsRepository
import org.melos.music.core.media.EqualizerEngine
import org.melos.music.core.media.MelosAudioEngine
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.online.StreamScriptSolver
import org.melos.music.core.online.WebViewJsBridge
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
import org.melos.music.core.sponsorblock.SponsorBlockRepository
import org.melos.music.core.stats.ListeningStatsRepository
import org.melos.music.core.sync.LocalSyncManager
import java.util.concurrent.TimeUnit

class MelosContainer(private val context: Context) {

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val existingUa = req.header("User-Agent")
                if (existingUa.isNullOrBlank()) {
                    chain.proceed(
                        req.newBuilder()
                            .header("User-Agent", "MelosMusic/1.0 (https://github.com/CodeSorcerer-007/Melos)")
                            .build()
                    )
                } else {
                    chain.proceed(req)
                }
            }
            .build()
    }

    val database: MelosDatabase by lazy { MelosDatabase.getInstance(context) }

    val searchHistoryDao: SearchHistoryDao by lazy { database.searchHistoryDao() }
    val listeningStatsDao: ListeningStatsDao by lazy { database.listeningStatsDao() }
    val lyricsCacheDao: LyricsCacheDao by lazy { database.lyricsCacheDao() }
    val localSyncDao: LocalSyncDao by lazy { database.localSyncDao() }

    val musicRepository: MusicRepository by lazy { MusicRepositoryImpl(database.trackDao()) }
    val playlistRepository: PlaylistRepository by lazy {
        PlaylistRepositoryImpl(database.playlistDao(), database.trackDao())
    }
    val legalCatalogRepository: LegalCatalogRepository by lazy { LegalCatalogRepositoryImpl() }
    val radioStationRepository: RadioStationRepository by lazy {
        RadioStationRepositoryImpl(database.radioStationDao())
    }
    val downloadRepository: DownloadRepository by lazy {
        DownloadRepositoryImpl(database.downloadDao())
    }
    val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepositoryImpl(context)
    }

    val streamScriptSolver: StreamScriptSolver by lazy {
        WebViewJsBridge(context, okHttpClient)
    }

    val innerTubeClient: InnerTubeClient by lazy { InnerTubeClient(okHttpClient, streamScriptSolver) }
    val onlineLyricsRepository: OnlineLyricsRepository by lazy {
        OnlineLyricsRepository(lyricsCacheDao, okHttpClient)
    }
    val sponsorBlockRepository: SponsorBlockRepository by lazy {
        SponsorBlockRepository(database.trackDao(), okHttpClient)
    }
    val listeningStatsRepository: ListeningStatsRepository by lazy {
        ListeningStatsRepository(listeningStatsDao)
    }

    val equalizerEngine: EqualizerEngine by lazy {
        EqualizerEngine(context, userPreferencesRepository)
    }

    val audioEngine: MelosAudioEngine by lazy {
        MelosAudioEngine(
            context = context,
            equalizerEngine = equalizerEngine,
            innerTubeClient = innerTubeClient,
            sponsorBlockRepository = sponsorBlockRepository,
            listeningStatsRepository = listeningStatsRepository,
            musicRepository = musicRepository,
            preferencesRepository = userPreferencesRepository,
            okHttpClient = okHttpClient
        )
    }

    val downloadManager: MelosDownloadManager by lazy {
        MelosDownloadManager(
            context = context,
            downloadRepository = downloadRepository,
            musicRepository = musicRepository,
            innerTubeClient = innerTubeClient,
            sponsorBlockRepository = sponsorBlockRepository,
            preferencesRepository = userPreferencesRepository,
            okHttpClient = okHttpClient
        )
    }

    val backupRestoreManager: BackupRestoreManager by lazy {
        BackupRestoreManager(
            database = database,
            statsRepository = listeningStatsRepository,
            preferencesRepository = userPreferencesRepository
        )
    }

    val localSyncManager: LocalSyncManager by lazy {
        LocalSyncManager(
            context = context,
            database = database,
            statsRepository = listeningStatsRepository,
            preferencesRepository = userPreferencesRepository,
            okHttpClient = okHttpClient
        )
    }
}
