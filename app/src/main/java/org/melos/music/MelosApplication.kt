package org.melos.music

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.melos.music.di.MelosContainer

class MelosApplication : Application() {

    lateinit var container: MelosContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = MelosContainer(this)

        applicationScope.launch {
            val isOffline = runCatching { container.userPreferencesRepository.isOfflineMode.first() }.getOrDefault(false)
            if (!isOffline) {
                launch { container.innerTubeClient.warmVisitorData() }
                container.innerTubeClient.prewarm()
            }
        }

        applicationScope.launch {
            container.radioStationRepository.seedCuratedStations()
            // Remove legacy broken catalog URLs or radio stream entries accidentally stored in tracks table
            val trackDao = container.database.trackDao()
            trackDao.clearRadioTrackEntries()
            trackDao.deleteTrackById("cc_scott_holmes_hot_shot")
            trackDao.deleteTrackById("cc_jahzzar_take_me_higher")
            trackDao.deleteTrackById("pd_vivaldi_four_seasons_spring")

            val curatedTracks = container.legalCatalogRepository.getPublicDomainClassicalTracks() +
                container.legalCatalogRepository.getCreativeCommonsFeaturedTracks()
            container.musicRepository.insertOrUpdateTracks(curatedTracks)
            container.localSyncManager.hashCode()
        }
    }
}
