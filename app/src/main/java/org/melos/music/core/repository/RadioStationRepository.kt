package org.melos.music.core.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.melos.music.core.database.dao.RadioStationDao
import org.melos.music.core.database.entity.RadioStationEntity
import org.melos.music.core.model.RadioStation

interface RadioStationRepository {
    fun observeAllStations(): Flow<List<RadioStation>>
    fun observeFavoriteStations(): Flow<List<RadioStation>>
    suspend fun setFavorite(id: String, isFavorite: Boolean)
    suspend fun seedCuratedStations()
}

class RadioStationRepositoryImpl(
    private val radioStationDao: RadioStationDao
) : RadioStationRepository {

    override fun observeAllStations(): Flow<List<RadioStation>> =
        radioStationDao.observeAllStations().map { list -> list.map { it.toDomain() } }

    override fun observeFavoriteStations(): Flow<List<RadioStation>> =
        radioStationDao.observeFavoriteStations().map { list -> list.map { it.toDomain() } }

    override suspend fun setFavorite(id: String, isFavorite: Boolean) {
        radioStationDao.setFavorite(id, isFavorite)
    }

    override suspend fun seedCuratedStations() {
        val curated = listOf(
            RadioStationEntity(
                id = "radio_swiss_classic",
                name = "Radio Swiss Classic",
                streamUrl = "http://stream.srg-ssr.ch/m/rsc_de/mp3_128",
                homepageUrl = "https://www.radioswissclassic.ch",
                faviconUrl = "",
                country = "Switzerland",
                language = "German/French/Italian",
                tags = "Classical,Instrumental,Public",
                codec = "MP3",
                bitrate = 128,
                isFavorite = true
            ),
            RadioStationEntity(
                id = "radio_paradise_main",
                name = "Radio Paradise (Main Mix)",
                streamUrl = "http://stream.radioparadise.com/mp3-320",
                homepageUrl = "https://radioparadise.com",
                faviconUrl = "",
                country = "United States",
                language = "English",
                tags = "Eclectic,Rock,World,Indie",
                codec = "MP3",
                bitrate = 320,
                isFavorite = true
            ),
            RadioStationEntity(
                id = "radio_fip",
                name = "FIP Radio (Radio France)",
                streamUrl = "http://icecast.radiofrance.fr/fip-midfi.mp3",
                homepageUrl = "https://www.radiofrance.fr/fip",
                faviconUrl = "",
                country = "France",
                language = "French",
                tags = "Eclectic,Jazz,World,Groove",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "radio_somafm_groovesalad",
                name = "SomaFM Groove Salad",
                streamUrl = "http://ice1.somafm.com/groovesalad-256-mp3",
                homepageUrl = "https://somafm.com/groovesalad/",
                faviconUrl = "",
                country = "United States",
                language = "English",
                tags = "Ambient,Downtempo,Chillout",
                codec = "MP3",
                bitrate = 256,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "radio_kexp",
                name = "KEXP 90.3 FM Seattle",
                streamUrl = "https://kexp.streamguys1.com/kexp160.aac",
                homepageUrl = "https://kexp.org",
                faviconUrl = "",
                country = "United States",
                language = "English",
                tags = "Indie,Alternative,Live Music",
                codec = "AAC",
                bitrate = 160,
                isFavorite = false
            )
        )
        radioStationDao.upsertStations(curated)
    }

    private fun RadioStationEntity.toDomain() = RadioStation(
        id = id,
        name = name,
        streamUrl = streamUrl,
        homepageUrl = homepageUrl,
        faviconUrl = faviconUrl,
        country = country,
        language = language,
        tags = tags.split(",").filter { it.isNotBlank() },
        codec = codec,
        bitrate = bitrate,
        isFavorite = isFavorite
    )
}
