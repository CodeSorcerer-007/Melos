package org.melos.music.core.online

import android.net.Uri
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Track

/**
 * Normalizes noisy online video titles and channel names into clean track metadata.
 */
object TrackMetadataFormatter {

    private const val NOISE_TERMS =
        "official music video|official lyric video|official lyrics video|" +
            "official video|official 4k video|official audio|lyric video|" +
            "lyrics video|official hd video|lyric visualizer|lyric vizualizer|" +
            "official visualizer|official visualiser|official song clip|" +
            "official|karaoke|remastered|remaster|explicit|clean|4k|1080p|\\bmv\\b|\\bhd\\b|\\bhq\\b"

    private val bracketedNoise = Regex(
        """\s*[\(\[【][^)\]】]*(?:$NOISE_TERMS)[^)\]】]*[\)\]】]""",
        RegexOption.IGNORE_CASE
    )

    private val trailingNoise = Regex(
        """\s*[-–—]?\s*\b(?:$NOISE_TERMS|audio)\b\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val trailingFeat = Regex(
        """\s+(?:feat\.?|ft\.?|featuring|prod\.?)\s+.*$""",
        RegexOption.IGNORE_CASE
    )

    fun cleanTitle(rawTitle: String): String {
        var text = rawTitle.trim()
        val pipeIdx = text.indexOf(" | ")
        if (pipeIdx > 0) text = text.substring(0, pipeIdx)

        text = text.replace(bracketedNoise, "")
        text = text
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .trim()

        var previous: String
        do {
            previous = text
            text = text.replace(trailingNoise, "").trim()
        } while (text != previous)

        text = text.replace(Regex("\\s{2,}"), " ").trim()
        return text.ifBlank { rawTitle.trim() }
    }

    fun cleanArtist(rawArtist: String): String {
        var artist = rawArtist.split(",").firstOrNull()?.trim().orEmpty()
        artist = artist.replace(Regex("""\s*-\s*topic\s*$""", RegexOption.IGNORE_CASE), "")
        artist = artist.replace(Regex("""\s*vevo\s*$""", RegexOption.IGNORE_CASE), "")
        artist = artist.replace(trailingFeat, "")
        return artist.trim().ifBlank { rawArtist.trim() }
    }

    fun splitArtistAndTitle(rawTitle: String, fallbackArtist: String): Pair<String, String> {
        val separatorIdx = rawTitle.indexOf(" - ")
        return if (separatorIdx > 0) {
            val artistPart = cleanArtist(rawTitle.substring(0, separatorIdx))
            val titlePart = cleanTitle(rawTitle.substring(separatorIdx + 3))
            artistPart to titlePart
        } else {
            cleanArtist(fallbackArtist) to cleanTitle(rawTitle)
        }
    }

    fun parseDurationMs(durationLabel: String?): Long {
        if (durationLabel.isNullOrBlank()) return 0L
        val parts = durationLabel.trim().split(":")
        if (parts.isEmpty() || parts.size > 3) return 0L
        var totalSeconds = 0L
        for (part in parts) {
            val value = part.trim().toLongOrNull() ?: return 0L
            totalSeconds = totalSeconds * 60L + value
        }
        return totalSeconds * 1000L
    }

    fun looksLikeSingleSong(durationMs: Long, isLive: Boolean): Boolean {
        if (isLive) return false
        if (durationMs <= 0L) return true
        return durationMs in 30_000L..480_000L
    }

    fun buildOnlineTrack(
        videoId: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        artworkUrl: String? = null,
        channelId: String? = null,
        isLive: Boolean = false
    ): Track {
        val resolvedArtwork = artworkUrl?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        return Track(
            id = "yt_$videoId",
            externalId = videoId,
            title = cleanTitle(title),
            artist = cleanArtist(artist).ifBlank { "Unknown Artist" },
            album = album,
            durationMs = durationMs,
            mediaUri = Uri.parse("melos://yt/$videoId"),
            artworkUri = Uri.parse(resolvedArtwork),
            sourceType = AudioSourceType.ONLINE_STREAM,
            canDownload = true,
            downloadUrl = "melos://yt/$videoId",
            isLive = isLive,
            channelId = channelId,
            audioQuality = AudioQuality(
                format = "OPUS/M4A",
                bitrateBps = 128000,
                sampleRateHz = 48000,
                bitDepth = 16
            )
        )
    }

    fun extractVideoId(input: String): String? {
        val trimmed = input.trim()
        if (Regex("^[a-zA-Z0-9_-]{11}$").matches(trimmed)) return trimmed
        val watchMatch = Regex("""(?:v=|youtu\.be/|shorts/|embed/)([a-zA-Z0-9_-]{11})""").find(trimmed)
        return watchMatch?.groupValues?.getOrNull(1)
    }

    fun extractPlaylistId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val listMatch = Regex("""[?&]list=([a-zA-Z0-9_-]+)""").find(trimmed)
        if (listMatch != null) return listMatch.groupValues[1]
        if (Regex("^(PL|OLAK5uy_|RD|UU|FL|VL)[a-zA-Z0-9_-]+$").matches(trimmed)) {
            return trimmed.removePrefix("VL")
        }
        return null
    }
}
