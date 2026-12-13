package org.melos.music

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import io.mockk.mockk
import org.junit.Test
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.repository.LegalCatalogRepositoryImpl

class LegalCatalogRepositoryTest {

    private val mockUri = mockk<Uri>(relaxed = true)
    private val repository = LegalCatalogRepositoryImpl(uriParser = { mockUri })

    @Test
    fun getPublicDomainClassicalTracks_areLawfulAndDownloadable() {
        val tracks = repository.getPublicDomainClassicalTracks()
        assertThat(tracks).isNotEmpty()

        for (track in tracks) {
            assertThat(track.sourceType).isEqualTo(AudioSourceType.PUBLIC_DOMAIN)
            assertThat(track.licenseName).isNotNull()
            assertThat(track.licenseUrl).isNotNull()
            assertThat(track.attribution).isNotNull()
            assertThat(track.canDownload).isTrue()
            assertThat(track.downloadUrl).isNotNull()
        }
        assertThat(tracks.any { it.audioQuality.isLossless && it.audioQuality.format == "FLAC" }).isTrue()
    }

    @Test
    fun getCreativeCommonsFeaturedTracks_haveValidAttribution() {
        val tracks = repository.getCreativeCommonsFeaturedTracks()
        assertThat(tracks).isNotEmpty()

        for (track in tracks) {
            assertThat(track.sourceType).isEqualTo(AudioSourceType.CREATIVE_COMMONS)
            assertThat(track.licenseName).contains("CC-BY")
            assertThat(track.attribution).isNotNull()
            assertThat(track.canDownload).isTrue()
        }
    }
}
