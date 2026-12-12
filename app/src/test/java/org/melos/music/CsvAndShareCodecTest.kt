package org.melos.music

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.melos.music.core.playlist.CsvPlaylistImporter
import org.melos.music.core.playlist.PlaylistShareCodec

class CsvAndShareCodecTest {

    @Test
    fun parseCsvRows_handlesBomQuotesCommasAndCrlf() {
        val raw = "\uFEFFTrack URI,Track Name,Artist Name,Album Name\r\n" +
            "spotify:track:1,\"Hello, World\",\"AC/DC, Live\",\"Best \"\"Greatest\"\" Hits\"\r\n" +
            "spotify:track:2,Simple Song,Simple Artist,Single\n"

        val rows = CsvPlaylistImporter.parseCsvRows(raw)
        assertEquals(3, rows.size)
        assertEquals("Track Name", rows[0][1])
        assertEquals("Hello, World", rows[1][1])
        assertEquals("AC/DC, Live", rows[1][2])
        assertEquals("Best \"Greatest\" Hits", rows[1][3])
    }

    @Test
    fun extractSongEntries_matchesSongAndArtistColumnsWhileSkippingUriColumns() {
        val exportifyCsv = """
            Track URI,Track Name,Artist URI(s),Artist Name(s),Album Name
            spotify:track:111,"Nude","spotify:artist:1","Radiohead","In Rainbows"
            spotify:track:222,"Teardrop","spotify:artist:2","Massive Attack","Mezzanine"
            spotify:track:333,"","spotify:artist:3","EmptyTitleShouldSkip",""
        """.trimIndent()

        val entries = CsvPlaylistImporter.extractSongEntries(exportifyCsv)
        assertEquals(2, entries.size)
        assertEquals("Nude", entries[0].title)
        assertEquals("Radiohead", entries[0].artist)
        assertEquals("Teardrop", entries[1].title)
        assertEquals("Massive Attack", entries[1].artist)
    }

    @Test
    fun shareCodec_encodeJsonAndDecodeRawJson_roundTrip() {
        val json = JSONObject()
            .put("v", 1)
            .put("name", "Night Drive")
            .put("description", "Synthwave & ambient favorites")
            .put(
                "tracks",
                JSONArray().put(
                    JSONObject()
                        .put("externalId", "abc123def45")
                        .put("title", "Nightcall")
                        .put("artist", "Kavinsky")
                )
            )
            .toString()

        val encoded = PlaylistShareCodec.encodeJsonString(json)
        assertTrue(encoded.startsWith("melos://playlist/"))

        val decoded = PlaylistShareCodec.decodeRawJson(encoded)
        assertNotNull(decoded)
        assertEquals("Night Drive", decoded!!.getString("name"))
        assertEquals("Nightcall", decoded.getJSONArray("tracks").getJSONObject(0).getString("title"))
        assertNull(PlaylistShareCodec.decodeRawJson("melos://playlist/!!!not-base64!!!"))
    }
}
