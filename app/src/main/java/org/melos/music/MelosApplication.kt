package org.melos.music

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.melos.music.di.MelosContainer

class MelosApplication : Application() {

    lateinit var container: MelosContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = MelosContainer(this)

        // Preload radio stations & curated legal tracks into database, and initialize LAN sync if enabled
        applicationScope.launch {
            container.radioStationRepository.seedCuratedStations()
            val curatedTracks = container.legalCatalogRepository.getPublicDomainClassicalTracks() +
                    container.legalCatalogRepository.getCreativeCommonsFeaturedTracks()
            container.musicRepository.insertOrUpdateTracks(curatedTracks)
            // Touch lazy LocalSyncManager so UDP/TCP server auto-starts when enabled in preferences
            container.localSyncManager.hashCode()
        }
    }
}
