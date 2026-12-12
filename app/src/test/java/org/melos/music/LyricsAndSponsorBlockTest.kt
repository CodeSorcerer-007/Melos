package org.melos.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.lyrics.LyricsQueryBuilder
import org.melos.music.core.lyrics.OnlineLyricsRepository
import org.melos.music.core.model.SponsorSegment
import org.melos.music.core.sponsorblock.SponsorBlockRepository

class LyricsAndSponsorBlockTest {

    @Test
    fun lyricsQueryBuilder_cleansDiacriticsAndGeneratesDashFallbacks() {
        assertEquals("beyonce", LyricsQueryBuilder.foldDiacritics("Beyoncé"))
        assertEquals("daft-punk", LyricsQueryBuilder.buildSlug("Daft Punk!"))
        assertEquals("Time", LyricsQueryBuilder.cleanTitle("Time (2011 Remastered Version) [Official Audio]"))

        val variants = LyricsQueryBuilder.buildVariants(
            artist = "Deadmau5 - Topic",
            title = "Deadmau5 - Strobe (Radio Edit)"
        )
        assertTrue(variants.isNotEmpty())
        assertEquals("Deadmau5", variants.first().artist)
        assertEquals("Strobe", variants.first().title)
    }

    @Test
    fun parseLrclibResponse_prefersExactSyncedMatchWithinDurationTolerance() {
        val repo = OnlineLyricsRepository()
        val query = LyricsQueryBuilder.QueryVariant(
            artist = "Nujabes",
            title = "Feather",
            durationMs = 175_000L
        )
        val json = """
            [
              {
                "trackName": "Feather",
                "artistName": "Nujabes",
                "duration": 300.0,
                "syncedLyrics": "[00:05.00]Too far away duration"
              },
              {
                "trackName": "Feather",
                "artistName": "Nujabes",
                "duration": 175.0,
                "plainLyrics": "Drift away like a feather"
              },
              {
                "trackName": "Feather",
                "artistName": "Nujabes",
                "duration": 176.0,
                "syncedLyrics": "[00:10.00]Light as a feather when I float through\n[00:14.50]Reading through the chapters of my life"
              }
            ]
        """.trimIndent()

        val (lyrics, rawLrc) = repo.parseLrclibResponse(json, query)
        assertNotNull(lyrics)
        assertTrue(lyrics!!.isSynced)
        assertEquals("lrclib.net", lyrics.source)
        assertEquals(2, lyrics.lines.size)
        assertEquals(10_000L, lyrics.lines[0].timestampMs)
        assertNotNull(rawLrc)
    }

    @Test
    fun parseLrclibResponse_returnsNullWhenAllCandidatesExceedDurationTolerance() {
        val repo = OnlineLyricsRepository()
        val query = LyricsQueryBuilder.QueryVariant(artist = "A", title = "B", durationMs = 200_000L)
        val json = """
            [
              {"trackName": "B", "artistName": "A", "duration": 260.0, "plainLyrics": "Wrong version"}
            ]
        """.trimIndent()

        val (lyrics, rawLrc) = repo.parseLrclibResponse(json, query)
        assertNull(lyrics)
        assertNull(rawLrc)
    }

    @Test
    fun sponsorBlock_mergesOverlappingSegmentsAndRoundTripsJson() {
        val raw = """
            [
              {"segment": [10.8, 15.2], "category": "intro"},
              {"segment": [15.0, 22.4], "category": "sponsor"},
              {"segment": [45.0, 48.1], "category": "outro"}
            ]
        """.trimIndent()

        val parsed = SponsorBlockRepository.parseAndMergeSegments(raw)
        assertEquals(2, parsed.size)
        assertEquals(SponsorSegment(10_000L, 23_000L, "intro"), parsed[0])
        assertEquals(SponsorSegment(45_000L, 49_000L, "outro"), parsed[1])

        val serialized = SponsorBlockRepository.serializeSegments(parsed)
        val restored = SponsorBlockRepository.deserializeSegments(serialized)
        assertEquals(parsed, restored)
    }
}
