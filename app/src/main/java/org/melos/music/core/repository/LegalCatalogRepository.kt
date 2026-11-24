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
            album = "Beethoven: The Nine Symphonies",
            durationMs = 452000L,
            mediaUri = uriParser("https://ia800301.us.archive.org/21/items/beethoven_symphony5_allegro/beethoven_sym5.mp3"),
            trackNumber = 1,
            year = 1808,
            genre = "Classical",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0 (No Copyright)",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Performed by European Archive / Internet Archive Open Audio",
            canDownload = true,
            downloadUrl = "https://ia800301.us.archive.org/21/items/beethoven_symphony5_allegro/beethoven_sym5.mp3",
            audioQuality = AudioQuality(
                format = "FLAC/MP3",
                bitrateBps = 320000,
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
            durationMs = 284000L,
            mediaUri = uriParser("https://ia800204.us.archive.org/11/items/bach_air_on_g_string/bach_air.mp3"),
            trackNumber = 2,
            year = 1730,
            genre = "Baroque",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0 (No Copyright)",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Musopen Symphony Orchestra / Musopen.org",
            canDownload = true,
            downloadUrl = "https://ia800204.us.archive.org/11/items/bach_air_on_g_string/bach_air.mp3",
            audioQuality = AudioQuality(
                format = "Lossless FLAC",
                bitrateBps = 900000,
                sampleRateHz = 48000,
                bitDepth = 24,
                isLossless = true,
                isHiRes = true
            )
        ),
        Track(
            id = "pd_chopin_nocturne_op9_no2",
            title = "Nocturne in E-flat Major, Op. 9 No. 2",
            artist = "Frédéric Chopin",
            album = "Chopin: Complete Nocturnes",
            durationMs = 258000L,
            mediaUri = uriParser("https://ia800500.us.archive.org/20/items/chopin_nocturne_op9_2/chopin_nocturne.mp3"),
            trackNumber = 2,
            year = 1832,
            genre = "Romantic",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Creative Commons Zero 1.0 (CC0)",
            licenseUrl = "https://creativecommons.org/publicdomain/zero/1.0/",
            attribution = "Performed by Luke Faulkner / Open Classical Library",
            canDownload = true,
            downloadUrl = "https://ia800500.us.archive.org/20/items/chopin_nocturne_op9_2/chopin_nocturne.mp3",
            audioQuality = AudioQuality(
                format = "FLAC",
                bitrateBps = 850000,
                sampleRateHz = 96000,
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
            durationMs = 302000L,
            mediaUri = uriParser("https://ia800701.us.archive.org/15/items/debussy_clair_de_lune/clair_de_lune.mp3"),
            trackNumber = 3,
            year = 1905,
            genre = "Impressionist",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "Public Domain Mark 1.0",
            licenseUrl = "https://creativecommons.org/publicdomain/mark/1.0/",
            attribution = "Laurens Patzlaff / Musopen Public Audio",
            canDownload = true,
            downloadUrl = "https://ia800701.us.archive.org/15/items/debussy_clair_de_lune/clair_de_lune.mp3",
            audioQuality = AudioQuality(
                format = "MP3",
                bitrateBps = 320000,
                sampleRateHz = 44100,
                bitDepth = 16,
                isLossless = false,
                isHiRes = false
            )
        ),
        Track(
            id = "pd_vivaldi_four_seasons_spring",
            title = "The Four Seasons: Spring (La primavera), Op. 8 No. 1: I. Allegro",
            artist = "Antonio Vivaldi",
            album = "Vivaldi: Le quattro stagioni",
            durationMs = 215000L,
            mediaUri = uriParser("https://ia800902.us.archive.org/10/items/vivaldi_spring/vivaldi_spring.mp3"),
            trackNumber = 1,
            year = 1725,
            genre = "Baroque",
            sourceType = AudioSourceType.PUBLIC_DOMAIN,
            licenseName = "CC-BY 3.0 Unported",
            licenseUrl = "https://creativecommons.org/licenses/by/3.0/",
            attribution = "Wichita State University Chamber Players / John Harrison",
            canDownload = true,
            downloadUrl = "https://ia800902.us.archive.org/10/items/vivaldi_spring/vivaldi_spring.mp3",
            audioQuality = AudioQuality(
                format = "FLAC",
                bitrateBps = 920000,
                sampleRateHz = 44100,
                bitDepth = 16,
                isLossless = true,
                isHiRes = false
            )
        )
    )

    private val creativeCommonsFeatured = listOf(
        Track(
            id = "cc_scott_holmes_hot_shot",
            title = "Hot Shot",
            artist = "Scott Holmes Music",
            album = "Indie Corporate",
            durationMs = 153000L,
            mediaUri = uriParser("https://files.freemusicarchive.org/storage-freemusicarchive-org/music/no_curator/Scott_Holmes/Indie_Corporate/Scott_Holmes_-_Hot_Shot.mp3"),
            genre = "Electronic",
            sourceType = AudioSourceType.CREATIVE_COMMONS,
            licenseName = "CC-BY-NC 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-nc/4.0/",
            attribution = "Scott Holmes Music / Free Music Archive",
            canDownload = true,
            downloadUrl = "https://files.freemusicarchive.org/storage-freemusicarchive-org/music/no_curator/Scott_Holmes/Indie_Corporate/Scott_Holmes_-_Hot_Shot.mp3",
            audioQuality = AudioQuality(
                format = "MP3",
                bitrateBps = 320000,
                sampleRateHz = 44100,
                bitDepth = 16
            )
        ),
        Track(
            id = "cc_jahzzar_take_me_higher",
            title = "Take Me Higher",
            artist = "Jahzzar",
            album = "Tumbling Sheets",
            durationMs = 210000L,
            mediaUri = uriParser("https://files.freemusicarchive.org/storage-freemusicarchive-org/music/no_curator/Jahzzar/Tumbling_Sheets/Jahzzar_-_05_-_Take_Me_Higher.mp3"),
            genre = "Funk / Soul",
            sourceType = AudioSourceType.CREATIVE_COMMONS,
            licenseName = "CC-BY-SA 4.0",
            licenseUrl = "https://creativecommons.org/licenses/by-sa/4.0/",
            attribution = "Jahzzar (Better With Music) / FMA",
            canDownload = true,
            downloadUrl = "https://files.freemusicarchive.org/storage-freemusicarchive-org/music/no_curator/Jahzzar/Tumbling_Sheets/Jahzzar_-_05_-_Take_Me_Higher.mp3",
            audioQuality = AudioQuality(
                format = "MP3",
                bitrateBps = 256000,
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
