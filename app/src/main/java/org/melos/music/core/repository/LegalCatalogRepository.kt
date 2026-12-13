package org.melos.music.core.repository

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Track

interface LegalCatalogRepository {
    fun getCuratedLegalTracks(): Flow<List<Track>>
    fun getPublicDomainClassicalTracks(): List<Track>
    fun getCreativeCommonsFeaturedTracks(): List<Track>
}

class LegalCatalogRepositoryImpl(
    private val uriParser: (String) -> Uri = { Uri.parse(it) }
) : LegalCatalogRepository {

    private val publicDomainClassical = listOf(
        Track(
            id = "pd_beethoven_sym5",
            title = "Symphony No. 5 in C Minor, Op. 67: I. Allegro con brio",
            artist = "Ludwig van Beethoven",
            album = "Beethoven: Symphonies",
            durationMs = 436000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/5/5b/Ludwig_van_Beethoven_-_Symphonie_5_c-moll_-_1._Allegro_con_brio.ogg"),
            trackNumber = 1,
            year = 1808,
            genre = "Classical",
            mimeType = "audio/ogg",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0 (No Copyright)",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Skidmore College Orchestra / Wikimedia Commons",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/5/5b/Ludwig_van_Beethoven_-_Symphonie_5_c-moll_-_1._Allegro_con_brio.ogg",
            audioQuality = AudioQuality(
                format = "VORBIS",
                bitrateBps = 192000,
                sampleRateHz = 44100,
                bitDepth = 16,
                isLossless = false,
                isHiRes = false
            )
        ),
        Track(
            id = "pd_bach_air_g_string",
            title = "Orchestral Suite No. 3 in D Major, BWV 1068: II. Air",
            artist = "Johann Sebastian Bach",
            album = "Bach: Orchestral Suites",
            durationMs = 183000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/e/ec/Air_-_Air_Force_Strings_-_United_States_Air_Force_Band.mp3"),
            trackNumber = 2,
            year = 1730,
            genre = "Baroque",
            mimeType = "audio/mpeg",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0 (No Copyright)",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "United States Air Force Band Strings / Public Domain",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/e/ec/Air_-_Air_Force_Strings_-_United_States_Air_Force_Band.mp3",
            audioQuality = AudioQuality(
                format = "MP3",
                bitrateBps = 192000,
                sampleRateHz = 44100,
                bitDepth = 16,
                isLossless = false,
                isHiRes = false
            )
        ),
        Track(
            id = "pd_chopin_nocturne_op9_no2",
            title = "Nocturne in E-flat Major, Op. 9 No. 2",
            artist = "Frédéric Chopin",
            album = "Chopin: Complete Nocturnes",
            durationMs = 271000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/8/89/Chopin_-_Nocturne_No._2_in_E-flat_major%2C_Op._9_No._2_%28Frank_Levy%29.flac"),
            trackNumber = 2,
            year = 1832,
            genre = "Romantic",
            mimeType = "audio/flac",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0 / CC0",
            licenseUrl = "https://creativecommons.org/publicdomain/zero/1.0/",
            attribution = "Performed by Frank Levy / Wikimedia Commons",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/8/89/Chopin_-_Nocturne_No._2_in_E-flat_major%2C_Op._9_No._2_%28Frank_Levy%29.flac",
            audioQuality = AudioQuality(
                format = "FLAC",
                bitrateBps = 750000,
                sampleRateHz = 48000,
                bitDepth = 24,
                isLossless = true,
                isHiRes = true
            )
        ),
        Track(
            id = "pd_debussy_clair_de_lune",
            title = "Suite bergamasque: III. Clair de lune",
            artist = "Claude Debussy",
            album = "Impressionist Masterpieces",
            durationMs = 304000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/b/be/Clair_de_lune_%28Claude_Debussy%29_Suite_bergamasque.ogg"),
            trackNumber = 3,
            year = 1905,
            genre = "Impressionist",
            mimeType = "audio/ogg",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Laurens Patzlaff / Wikimedia Commons Public Domain",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/b/be/Clair_de_lune_%28Claude_Debussy%29_Suite_bergamasque.ogg",
            audioQuality = AudioQuality(
                format = "VORBIS",
                bitrateBps = 192000,
                sampleRateHz = 44100,
                bitDepth = 16,
                isLossless = false,
                isHiRes = false
            )
        ),
        Track(
            id = "pd_mozart_eine_kleine",
            title = "Serenade No. 13 in G Major, K. 525: I. Allegro",
            artist = "Wolfgang Amadeus Mozart",
            album = "Mozart: Serenades",
            durationMs = 350000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/2/24/Mozart_-_Eine_kleine_Nachtmusik_-_1._Allegro.ogg"),
            trackNumber = 1,
            year = 1787,
            genre = "Classical",
            mimeType = "audio/ogg",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Advent Chamber Orchestra / Wikimedia Commons",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/2/24/Mozart_-_Eine_kleine_Nachtmusik_-_1._Allegro.ogg",
            audioQuality = AudioQuality(
                format = "VORBIS",
                bitrateBps = 192000,
                sampleRateHz = 44100,
                bitDepth = 16,
                isLossless = false,
                isHiRes = false
            )
        )
    )

    private val creativeCommonsFeatured = listOf(
        Track(
            id = "cc_vivaldi_four_seasons_spring",
            title = "The Four Seasons: Spring (La primavera), Op. 8 No. 1: I. Allegro",
            artist = "Antonio Vivaldi (John Harrison)",
            album = "Vivaldi: Le quattro stagioni",
            durationMs = 215000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/f/ff/Vivaldi_-_Four_Seasons_1_Spring_mvt_1_Allegro_-_John_Harrison_violin.oga"),
            trackNumber = 1,
            year = 1725,
            genre = "Baroque",
            mimeType = "audio/ogg",
            sourceType = AudioSourceType.CREATIVE_COMMONS,
            licenseName = "CC-BY 3.0 Unported",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            attribution = "John Harrison & Wichita State University Chamber Players",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/f/ff/Vivaldi_-_Four_Seasons_1_Spring_mvt_1_Allegro_-_John_Harrison_violin.oga",
            audioQuality = AudioQuality(
                format = "VORBIS",
                bitrateBps = 192000,
                sampleRateHz = 44100,
                bitDepth = 16
            )
        ),
        Track(
            id = "cc_kevin_macleod_impromptu",
            title = "Impromptu in Quarter Comma Meantone",
            artist = "Kevin MacLeod",
            album = "Microtonal Classical",
            durationMs = 153000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/b/b8/Kevin_MacLeod_-_Impromptu_in_Quarter_Comma_Meantone.ogg"),
            genre = "Classical / Ambient",
            mimeType = "audio/ogg",
            sourceType = AudioSourceType.CREATIVE_COMMONS,
            licenseName = "CC-BY 3.0 Unported",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            attribution = "Kevin MacLeod (incompetech.com) / Wikimedia Commons",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/b/b8/Kevin_MacLeod_-_Impromptu_in_Quarter_Comma_Meantone.ogg",
            audioQuality = AudioQuality(
                format = "VORBIS",
                bitrateBps = 160000,
                sampleRateHz = 44100,
                bitDepth = 16
            )
        ),
        Track(
            id = "cc_strauss_zarathustra",
            title = "Also Sprach Zarathustra (Einleitung)",
            artist = "Kevin MacLeod (arr. Strauss)",
            album = "Open Orchestral Works",
            durationMs = 86000L,
            mediaUri = uriParser("https://upload.wikimedia.org/wikipedia/commons/0/0b/Also_Sprach_Zarathustra_-_Einleitung.ogg"),
            genre = "Orchestral",
            mimeType = "audio/ogg",
            sourceType = AudioSourceType.CREATIVE_COMMONS,
            licenseName = "CC-BY 3.0 Unported",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            attribution = "Kevin MacLeod (incompetech.com) / Wikimedia Commons",
            canDownload = true,
            downloadUrl = "https://upload.wikimedia.org/wikipedia/commons/0/0b/Also_Sprach_Zarathustra_-_Einleitung.ogg",
            audioQuality = AudioQuality(
                format = "VORBIS",
                bitrateBps = 192000,
                sampleRateHz = 44100,
                bitDepth = 16
            )
        )
    )

    override fun getCuratedLegalTracks(): Flow<List<Track>> = flow {
        emit(publicDomainClassical + creativeCommonsFeatured)
    }

    override fun getPublicDomainClassicalTracks(): List<Track> = publicDomainClassical

    override fun getCreativeCommonsFeaturedTracks(): List<Track> = creativeCommonsFeatured
}
