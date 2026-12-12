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
    suspend fun addStation(station: RadioStation)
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

    override suspend fun addStation(station: RadioStation) {
        radioStationDao.upsertStations(
            listOf(
                RadioStationEntity(
                    id = station.id,
                    name = station.name,
                    streamUrl = station.streamUrl,
                    homepageUrl = station.homepageUrl,
                    faviconUrl = station.faviconUrl,
                    country = station.country,
                    language = station.language,
                    tags = station.tags.joinToString(","),
                    codec = station.codec,
                    bitrate = station.bitrate,
                    isFavorite = station.isFavorite
                )
            )
        )
    }

    override suspend fun seedCuratedStations() {
        val existingFavorites = radioStationDao.getAllStations()
            .filter { it.isFavorite }
            .map { it.id }
            .toSet()

        val curated = listOf(
            // Original Melos curated public stations
            RadioStationEntity(
                id = "radio_swiss_classic",
                name = "Radio Swiss Classic",
                streamUrl = "https://stream.srg-ssr.ch/m/rsc_de/mp3_128",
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
                streamUrl = "https://stream.radioparadise.com/mp3-320",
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
                streamUrl = "https://icecast.radiofrance.fr/fip-midfi.mp3",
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
                streamUrl = "https://ice1.somafm.com/groovesalad-256-mp3",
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
            ),
            // Expanded curated international stations across Pop, Rock, R&B, Hip-Hop, Electronic, Lofi
            RadioStationEntity(
                id = "r_cap_london",
                name = "Capital London",
                streamUrl = "https://media-ssl.musicradio.com/CapitalMP3",
                homepageUrl = "https://www.capitalfm.com",
                faviconUrl = "https://www.radio.net/300/capitalfmuk.png",
                country = "United Kingdom",
                language = "English",
                tags = "Pop,Hits,Top 40",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_top_hits",
                name = "Top Hits Radio",
                streamUrl = "https://cdn.onlyhitsradio.net/tophits",
                homepageUrl = "https://onlyhitsradio.net",
                faviconUrl = "",
                country = "International",
                language = "English",
                tags = "Pop,Chart,Hits",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_bigfm",
                name = "bigFM",
                streamUrl = "https://stream.bigfm.de/deutschland/mp3-128/",
                homepageUrl = "https://www.bigfm.de",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Pop,Urban,Hip-Hop",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_kissfm",
                name = "KissFM 104.5",
                streamUrl = "https://ice-11.spilarinn.is/kissfm",
                homepageUrl = "",
                faviconUrl = "",
                country = "Iceland",
                language = "Icelandic",
                tags = "Pop,Dance,Hits",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_rockfm",
                name = "RockFM",
                streamUrl = "https://rockfm-cope-rrcast.flumotion.com/cope/rockfm-low.mp3",
                homepageUrl = "https://www.rockfm.fm",
                faviconUrl = "",
                country = "Spain",
                language = "Spanish",
                tags = "Rock,Classic Rock",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_radio1rock",
                name = "Radio 1 Rock",
                streamUrl = "https://live.radio.si/Radio1Rock",
                homepageUrl = "https://www.radio1.si",
                faviconUrl = "",
                country = "Slovenia",
                language = "Slovenian",
                tags = "Rock,Alternative",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_global_rnb",
                name = "Global RnB",
                streamUrl = "https://s5.radio.co/sf02cf450a/listen",
                homepageUrl = "",
                faviconUrl = "",
                country = "United Kingdom",
                language = "English",
                tags = "R&B,Soul,Urban",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_love_music_radio",
                name = "Love Music Radio",
                streamUrl = "https://radio2.reans.net/radio/8050/radio.mp3",
                homepageUrl = "",
                faviconUrl = "",
                country = "International",
                language = "English",
                tags = "R&B,Soul,Smooth",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_powerhitz_lit",
                name = "Powerhitz - Lit Hip Hop",
                streamUrl = "https://live.powerhitz.com/lit",
                homepageUrl = "https://powerhitz.com",
                faviconUrl = "",
                country = "United States",
                language = "English",
                tags = "Hip-Hop,Rap,Urban",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_011fm_hiphop",
                name = "011.FM - Hip Hop Hits",
                streamUrl = "https://listen.011fm.com/stream13",
                homepageUrl = "https://011fm.com",
                faviconUrl = "",
                country = "United States",
                language = "English",
                tags = "Hip-Hop,Hits",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_phonk_radio",
                name = "Phonk Radio",
                streamUrl = "https://stream.laut.fm/phonk",
                homepageUrl = "https://laut.fm/phonk",
                faviconUrl = "",
                country = "Germany",
                language = "Instrumental",
                tags = "Phonk,Electronic,Bass",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_technobase",
                name = "Technobase.FM",
                streamUrl = "https://mp3.stream.tb-group.fm/tb.mp3",
                homepageUrl = "https://www.technobase.fm",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Techno,Dance,HandsUp",
                codec = "MP3",
                bitrate = 192,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_housetime",
                name = "Housetime.FM",
                streamUrl = "https://mp3.stream.tb-group.fm/ht.mp3",
                homepageUrl = "https://www.housetime.fm",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "House,Electro,Club",
                codec = "MP3",
                bitrate = 192,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_trancebase",
                name = "Trancebase.FM",
                streamUrl = "https://mp3.stream.tb-group.fm/trb.mp3",
                homepageUrl = "https://www.trancebase.fm",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Trance,Uplifting,Progressive",
                codec = "MP3",
                bitrate = 192,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_lofi_radio",
                name = "Lofi Radio",
                streamUrl = "https://play.streamafrica.net/lofiradio",
                homepageUrl = "",
                faviconUrl = "",
                country = "International",
                language = "Instrumental",
                tags = "Lofi,Chill,Study",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_181fm_the_box",
                name = "181.FM - The Box Urban",
                streamUrl = "https://listen.181fm.com/181-thebox_128k.mp3",
                homepageUrl = "https://www.181.fm",
                faviconUrl = "",
                country = "United States",
                language = "English",
                tags = "Hip-Hop,Urban,R&B",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_swr1",
                name = "SWR1",
                streamUrl = "https://liveradio.swr.de/sw282p3/swr1bw/play.mp3",
                homepageUrl = "https://www.swr.de/swr1",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Pop,Rock,Oldies",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_swr3",
                name = "SWR3",
                streamUrl = "https://liveradio.swr.de/sw282p3/swr3/play.mp3",
                homepageUrl = "https://www.swr3.de",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Pop,Pop-Rock",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_dasding",
                name = "DASDING",
                streamUrl = "https://liveradio.swr.de/sw282p3/dasding/play.mp3",
                homepageUrl = "https://www.dasding.de",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Pop,Urban,Hip-Hop",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            ),
            RadioStationEntity(
                id = "r_1live",
                name = "1LIVE (WDR)",
                streamUrl = "https://wdr-1live-live.icecast.wdr.de/wdr/1live/live/mp3/128/stream.mp3",
                homepageUrl = "https://www1.wdr.de/radio/1live",
                faviconUrl = "",
                country = "Germany",
                language = "German",
                tags = "Pop,Hip-Hop,Urban,Dance",
                codec = "MP3",
                bitrate = 128,
                isFavorite = false
            )
        ).map { station ->
            if (station.id in existingFavorites) station.copy(isFavorite = true) else station
        }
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
