package org.melos.music

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.model.OnlineReleaseType
import org.melos.music.core.online.InnerTubeJsonParser

class InnerTubeJsonParserTest {

    @Test
    fun parseSearchSuggestions_handlesJsonpAndStringOrArrayItems() {
        val jsonp = """melosSuggest(["synth",[["synthwave",0],["synth pop",0],"synthwave mix"]])"""
        val suggestions = InnerTubeJsonParser.parseSearchSuggestions(jsonp)
        assertEquals(listOf("synthwave", "synth pop", "synthwave mix"), suggestions)
    }

    @Test
    fun parseMusicArtists_andAlbums_extractExpectedMetadata() {
        val artistsJson = JSONObject().put(
            "items",
            JSONArray().put(
                JSONObject().put(
                    "musicResponsiveListItemRenderer",
                    JSONObject()
                        .put(
                            "navigationEndpoint",
                            JSONObject().put(
                                "browseEndpoint",
                                JSONObject().put("browseId", "UCartist123")
                            )
                        )
                        .put(
                            "flexColumns",
                            JSONArray().put(
                                JSONObject().put(
                                    "musicResponsiveListItemFlexColumnRenderer",
                                    JSONObject().put(
                                        "text",
                                        JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Tycho")))
                                    )
                                )
                            )
                        )
                )
            )
        )
        val artists = InnerTubeJsonParser.parseMusicArtists(artistsJson)
        assertEquals(1, artists.size)
        assertEquals("UCartist123", artists[0].id)
        assertEquals("Tycho", artists[0].name)

        val albumsJson = JSONObject().put(
            "items",
            JSONArray().put(
                JSONObject().put(
                    "musicResponsiveListItemRenderer",
                    JSONObject()
                        .put(
                            "navigationEndpoint",
                            JSONObject().put(
                                "browseEndpoint",
                                JSONObject().put("browseId", "MPREalbum999")
                            )
                        )
                        .put(
                            "flexColumns",
                            JSONArray()
                                .put(
                                    JSONObject().put(
                                        "musicResponsiveListItemFlexColumnRenderer",
                                        JSONObject().put(
                                            "text",
                                            JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Dive")))
                                        )
                                    )
                                )
                                .put(
                                    JSONObject().put(
                                        "musicResponsiveListItemFlexColumnRenderer",
                                        JSONObject().put(
                                            "text",
                                            JSONObject().put(
                                                "runs",
                                                JSONArray()
                                                    .put(JSONObject().put("text", "Album"))
                                                    .put(JSONObject().put("text", " • "))
                                                    .put(JSONObject().put("text", "Tycho"))
                                                    .put(JSONObject().put("text", " • "))
                                                    .put(JSONObject().put("text", "2011"))
                                            )
                                        )
                                    )
                                )
                        )
                )
            )
        )
        val albums = InnerTubeJsonParser.parseMusicAlbums(albumsJson)
        assertEquals(1, albums.size)
        assertEquals("MPREalbum999", albums[0].id)
        assertEquals("Dive", albums[0].title)
        assertEquals("Tycho", albums[0].artist)
        assertEquals(OnlineReleaseType.ALBUM, albums[0].releaseType)
        assertEquals("2011", albums[0].year)
    }

    @Test
    fun parsePlayerAudioStreams_selectsBitrateTierAndRejectsDrmAndDrc() {
        val playerRoot = JSONObject()
            .put("playabilityStatus", JSONObject().put("status", "OK"))
            .put(
                "streamingData",
                JSONObject().put(
                    "adaptiveFormats",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("mimeType", "audio/webm; codecs=\"opus\"")
                                .put("url", "https://example.com/low?expire=1999999999")
                                .put("bitrate", 64000)
                                .put("audioSampleRate", "48000")
                        )
                        .put(
                            JSONObject()
                                .put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
                                .put("url", "https://example.com/med?expire=1999999999")
                                .put("bitrate", 128000)
                                .put("audioSampleRate", "44100")
                        )
                        .put(
                            JSONObject()
                                .put("mimeType", "audio/webm; codecs=\"opus\"")
                                .put("url", "https://example.com/high?expire=1999999999")
                                .put("bitrate", 256000)
                                .put("audioSampleRate", "48000")
                        )
                        .put(
                            JSONObject()
                                .put("mimeType", "audio/webm; codecs=\"opus\"")
                                .put("url", "https://example.com/drc?expire=1999999999")
                                .put("bitrate", 320000)
                                .put("isDrc", true)
                        )
                )
            )

        val headers = mapOf("User-Agent" to "MelosTest")
        val low = InnerTubeJsonParser.parsePlayerAudioStreams(playerRoot, AudioQualityPreference.LOW, headers)
        val med = InnerTubeJsonParser.parsePlayerAudioStreams(playerRoot, AudioQualityPreference.MEDIUM, headers)
        val high = InnerTubeJsonParser.parsePlayerAudioStreams(playerRoot, AudioQualityPreference.HIGH, headers)

        assertNotNull(low)
        assertEquals(64000, low!!.bitrateBps)
        assertEquals(128000, med!!.bitrateBps)
        assertEquals(256000, high!!.bitrateBps)
        assertEquals("https://example.com/high?expire=1999999999", high.url)

        val unplayable = JSONObject().put("playabilityStatus", JSONObject().put("status", "UNPLAYABLE"))
        assertNull(InnerTubeJsonParser.parsePlayerAudioStreams(unplayable, AudioQualityPreference.HIGH, headers))
    }

    @Test
    fun extractPlayerAudioCandidates_handlesSignatureCipherAndQueryUpsert() {
        val playerRoot = JSONObject()
            .put("playabilityStatus", JSONObject().put("status", "OK"))
            .put(
                "streamingData",
                JSONObject().put(
                    "adaptiveFormats",
                    JSONArray().put(
                        JSONObject()
                            .put("mimeType", "audio/mp4; codecs=\"mp4a.40.2\"")
                            .put("bitrate", 129000)
                            .put("audioSampleRate", "44100")
                            .put(
                                "signatureCipher",
                                "s=ABC123%3DXYZ&sp=sig&url=https%3A%2F%2Frr1.googlevideo.com%2Fvideoplayback%3Fexpire%3D1999999999%26n%3DoldN"
                            )
                    )
                )
            )

        val directOnly = InnerTubeJsonParser.extractPlayerAudioCandidates(playerRoot, includeCiphered = false)
        assertEquals(0, directOnly.size)

        val withCiphered = InnerTubeJsonParser.extractPlayerAudioCandidates(playerRoot, includeCiphered = true)
        assertEquals(1, withCiphered.size)
        val c = withCiphered[0]
        assertEquals("AAC", c.codec)
        assertEquals("sig", c.sp)
        assertEquals("ABC123=XYZ", c.s)
        assertEquals("oldN", c.n)

        val updated = InnerTubeJsonParser.upsertQueryParam(
            InnerTubeJsonParser.upsertQueryParam(c.baseUrl, "n", "newN"),
            "pot",
            "webpo123"
        )
        assertEquals("newN", InnerTubeJsonParser.extractQueryParam(updated, "n"))
        assertEquals("webpo123", InnerTubeJsonParser.extractQueryParam(updated, "pot"))
    }
}
