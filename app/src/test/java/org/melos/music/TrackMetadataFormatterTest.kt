package org.melos.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.online.TrackMetadataFormatter

class TrackMetadataFormatterTest {

    @Test
    fun cleanTitle_stripsNoiseTagsPipesAndEntities() {
        assertEquals(
            "Midnight City",
            TrackMetadataFormatter.cleanTitle("Midnight City (Official Music Video) [4K] | Synthwave")
        )
        assertEquals(
            "Rock & Roll",
            TrackMetadataFormatter.cleanTitle("Rock &amp; Roll - Official Audio")
        )
    }

    @Test
    fun cleanArtist_stripsTopicVevoAndFeaturing() {
        assertEquals("Boards of Canada", TrackMetadataFormatter.cleanArtist("Boards of Canada - Topic"))
        assertEquals("Metric", TrackMetadataFormatter.cleanArtist("MetricVEVO"))
        assertEquals("Daft Punk", TrackMetadataFormatter.cleanArtist("Daft Punk feat. Pharrell Williams, Nile Rodgers"))
    }

    @Test
    fun splitArtistAndTitle_splitsDashPatternProperly() {
        val (artist, title) = TrackMetadataFormatter.splitArtistAndTitle(
            rawTitle = "Nujabes - Feather (Official Audio)",
            fallbackArtist = "RandomUploader"
        )
        assertEquals("Nujabes", artist)
        assertEquals("Feather", title)

        val (fallbackA, fallbackT) = TrackMetadataFormatter.splitArtistAndTitle(
            rawTitle = "Aruarian Dance [HQ]",
            fallbackArtist = "Nujabes - Topic"
        )
        assertEquals("Nujabes", fallbackA)
        assertEquals("Aruarian Dance", fallbackT)
    }

    @Test
    fun parseDurationMs_andSingleSongHeuristic_work() {
        assertEquals(215_000L, TrackMetadataFormatter.parseDurationMs("3:35"))
        assertEquals(3_661_000L, TrackMetadataFormatter.parseDurationMs("1:01:01"))
        assertEquals(0L, TrackMetadataFormatter.parseDurationMs("invalid"))

        assertTrue(TrackMetadataFormatter.looksLikeSingleSong(215_000L, isLive = false))
        assertFalse(TrackMetadataFormatter.looksLikeSingleSong(215_000L, isLive = true))
        assertFalse(TrackMetadataFormatter.looksLikeSingleSong(15_000L, isLive = false))
        assertFalse(TrackMetadataFormatter.looksLikeSingleSong(900_000L, isLive = false))
    }

    @Test
    fun extractIds_handlesRawAndUrlInputs() {
        assertEquals("dQw4w9WgXcQ", TrackMetadataFormatter.extractVideoId("dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", TrackMetadataFormatter.extractVideoId("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals("dQw4w9WgXcQ", TrackMetadataFormatter.extractVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123"))
        assertNull(TrackMetadataFormatter.extractVideoId("not-a-valid-id"))

        assertEquals("PL12345_abc", TrackMetadataFormatter.extractPlaylistId("https://youtube.com/playlist?list=PL12345_abc"))
        assertEquals("OLAK5uy_xyz987", TrackMetadataFormatter.extractPlaylistId("OLAK5uy_xyz987"))
        assertEquals("PL999", TrackMetadataFormatter.extractPlaylistId("VLPL999"))
    }
}
