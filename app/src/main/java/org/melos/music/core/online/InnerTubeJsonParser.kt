package org.melos.music.core.online

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.melos.music.core.common.AudioFormatUtils
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioQualityPreference
import java.net.URLDecoder
import java.net.URLEncoder
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.OnlineArtistProfile
import org.melos.music.core.model.OnlineArtistSummary
import org.melos.music.core.model.OnlinePlaylistSummary
import org.melos.music.core.model.OnlineRelease
import org.melos.music.core.model.OnlineReleaseType
import org.melos.music.core.model.OnlineTopTrack
import org.melos.music.core.model.ResolvedAudioStream
import org.melos.music.core.model.Track

/**
 * Pure JSON parser for YouTube / YouTube Music InnerTube responses.
 */
object InnerTubeJsonParser {

    fun parseSearchSuggestions(rawResponse: String): List<String> {
        val trimmed = rawResponse.trim()
        if (trimmed.isEmpty()) return emptyList()
        val jsonPayload = if (trimmed.startsWith("[")) {
            trimmed
        } else {
            val start = trimmed.indexOf('(')
            val end = trimmed.lastIndexOf(')')
            if (start != -1 && end > start) trimmed.substring(start + 1, end) else return emptyList()
        }
        return runCatching {
            val root = JSONArray(jsonPayload)
            val items = root.optJSONArray(1) ?: return emptyList()
            buildList {
                for (i in 0 until items.length()) {
                    val entry = items.opt(i)
                    val value = when (entry) {
                        is String -> entry
                        is JSONArray -> entry.optString(0)
                        else -> null
                    }?.trim()
                    if (!value.isNullOrEmpty()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun parseMusicSongs(root: JSONObject, uriParser: (String) -> Uri = { Uri.parse(it) }): List<Track> {
        val items = findAllObjectsByKey(root, "musicResponsiveListItemRenderer")
        val seenIds = mutableSetOf<String>()
        val results = mutableListOf<Track>()

        for (item in items) {
            val videoId = extractMusicVideoId(item) ?: continue
            if (!seenIds.add(videoId)) continue
            val title = flexColumnText(item, 0)?.takeIf { it.isNotBlank() } ?: continue
            val subtitleRaw = flexColumnText(item, 1).orEmpty()
            val subtitleParts = splitBullets(subtitleRaw)
            val artist = subtitleParts.firstOrNull { !isDurationPart(it) && !isPlayCountPart(it) } ?: "Unknown Artist"
            val durationPart = subtitleParts.lastOrNull { isDurationPart(it) } ?: fixedColumnText(item)
            val durationMs = TrackMetadataFormatter.parseDurationMs(durationPart)
            val artwork = extractThumbnailUrl(item, "thumbnail")
            val channelId = flexColumnBrowseId(item, 1)

            results += createTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                durationMs = durationMs,
                artworkUrl = artwork,
                channelId = channelId,
                uriParser = uriParser
            )
        }
        return results
    }

    fun parseWebSearchVideos(root: JSONObject, uriParser: (String) -> Uri = { Uri.parse(it) }): List<Track> {
        val renderers = findAllObjectsByKey(root, "videoRenderer")
        val seen = mutableSetOf<String>()
        val tracks = mutableListOf<Track>()
        for (renderer in renderers) {
            val videoId = renderer.optString("videoId").takeIf { it.isNotBlank() } ?: continue
            if (!seen.add(videoId)) continue
            val rawTitle = runsText(renderer.optJSONObject("title")).orEmpty()
            if (rawTitle.isBlank()) continue
            val author = runsText(renderer.optJSONObject("ownerText"))
                ?: runsText(renderer.optJSONObject("longBylineText"))
                ?: "Unknown Artist"
            val (cleanArtist, cleanTitle) = TrackMetadataFormatter.splitArtistAndTitle(rawTitle, author)
            val lengthLabel = renderer.optJSONObject("lengthText")?.optString("simpleText")
            val isLive = lengthLabel.isNullOrBlank()
            val durationMs = TrackMetadataFormatter.parseDurationMs(lengthLabel)
            val thumbList = renderer.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            val thumbUrl = lastThumbnailUrl(thumbList)
            val channelId = renderer.optJSONObject("ownerText")
                ?.optJSONArray("runs")?.optJSONObject(0)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                ?.takeIf { it.isNotBlank() }

            tracks += createTrack(
                videoId = videoId,
                title = cleanTitle,
                artist = cleanArtist,
                durationMs = durationMs,
                artworkUrl = thumbUrl,
                channelId = channelId,
                isLive = isLive,
                uriParser = uriParser
            )
        }
        return tracks
    }

    fun parseMusicArtists(root: JSONObject): List<OnlineArtistSummary> {
        val items = findAllObjectsByKey(root, "musicResponsiveListItemRenderer")
        val seen = mutableSetOf<String>()
        val artists = mutableListOf<OnlineArtistSummary>()
        for (item in items) {
            val endpoint = item.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val browseId = endpoint.optString("browseId")
            if (!browseId.startsWith("UC") || !seen.add(browseId)) continue
            val pageType = endpoint.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            if (pageType != null && pageType.isNotEmpty() && pageType != "MUSIC_PAGE_TYPE_ARTIST") continue
            val name = flexColumnText(item, 0)?.trim()
            if (name.isNullOrEmpty()) continue
            artists += OnlineArtistSummary(
                id = browseId,
                name = name,
                thumbnailUrl = extractThumbnailUrl(item, "thumbnail")
            )
        }
        return artists
    }

    fun parseMusicAlbums(root: JSONObject): List<OnlineRelease> {
        val items = findAllObjectsByKey(root, "musicResponsiveListItemRenderer")
        val seen = mutableSetOf<String>()
        val albums = mutableListOf<OnlineRelease>()
        for (item in items) {
            val browseId = item.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                ?: continue
            if (!browseId.startsWith("MPRE") || !seen.add(browseId)) continue
            val title = flexColumnText(item, 0)?.trim().orEmpty()
            if (title.isEmpty()) continue
            val subtitleParts = splitBullets(flexColumnText(item, 1).orEmpty())
            val releaseType = parseReleaseType(subtitleParts)
            val year = subtitleParts.firstOrNull { Regex("^(19|20)\\d{2}$").matches(it) }
            val artist = subtitleParts.firstOrNull {
                !it.equals("Album", true) && !it.equals("Single", true) && !it.equals("EP", true) && it != year
            }
            albums += OnlineRelease(
                id = browseId,
                title = title,
                artist = artist,
                thumbnailUrl = extractThumbnailUrl(item, "thumbnail"),
                releaseType = releaseType,
                year = year
            )
        }
        return albums
    }

    fun parseMusicPlaylists(root: JSONObject): List<OnlinePlaylistSummary> {
        val items = findAllObjectsByKey(root, "musicResponsiveListItemRenderer")
        val seen = mutableSetOf<String>()
        val playlists = mutableListOf<OnlinePlaylistSummary>()
        for (item in items) {
            val browseId = item.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
                ?: continue
            if (!browseId.startsWith("VL") && !browseId.startsWith("PL")) continue
            val cleanId = browseId.removePrefix("VL")
            if (!seen.add(cleanId)) continue
            val title = flexColumnText(item, 0)?.trim().orEmpty()
            if (title.isEmpty()) continue
            val subtitleParts = splitBullets(flexColumnText(item, 1).orEmpty())
            val author = subtitleParts.firstOrNull()
            playlists += OnlinePlaylistSummary(
                id = cleanId,
                title = title,
                author = author,
                thumbnailUrl = extractThumbnailUrl(item, "thumbnail")
            )
        }
        return playlists
    }

    fun parseArtistProfile(
        requestedChannelId: String,
        root: JSONObject,
        extraGrids: List<JSONObject> = emptyList(),
        uriParser: (String) -> Uri = { Uri.parse(it) }
    ): OnlineArtistProfile {
        val header = findAllObjectsByKey(root, "musicImmersiveHeaderRenderer").firstOrNull()
            ?: findAllObjectsByKey(root, "musicVisualHeaderRenderer").firstOrNull()
        val name = runsText(header?.optJSONObject("title"))?.trim().orEmpty()
        val canonicalId = header?.optJSONObject("subscriptionButton")
            ?.optJSONObject("subscribeButtonRenderer")
            ?.optString("channelId")
            ?.takeIf { it.startsWith("UC") }
            ?: requestedChannelId

        val shelf = findAllObjectsByKey(root, "musicShelfRenderer").firstOrNull()
        val topSongs = mutableListOf<OnlineTopTrack>()
        val seenSongIds = mutableSetOf<String>()
        if (shelf != null) {
            for (item in findAllObjectsByKey(shelf, "musicResponsiveListItemRenderer")) {
                val videoId = extractMusicVideoId(item) ?: continue
                if (!seenSongIds.add(videoId)) continue
                val title = flexColumnText(item, 0)?.takeIf { it.isNotBlank() } ?: continue
                val trackAuthor = flexColumnText(item, 1)?.let { splitBullets(it).firstOrNull() }
                    ?.takeIf { it.isNotBlank() } ?: name
                val durationMs = TrackMetadataFormatter.parseDurationMs(fixedColumnText(item))
                val playCount = (1..3).firstNotNullOfOrNull { idx ->
                    flexColumnText(item, idx)?.takeIf { isPlayCountPart(it) }
                }
                val track = createTrack(
                    videoId = videoId,
                    title = title,
                    artist = trackAuthor,
                    durationMs = durationMs,
                    artworkUrl = extractThumbnailUrl(item, "thumbnail"),
                    channelId = canonicalId,
                    uriParser = uriParser
                )
                topSongs += OnlineTopTrack(track, playCount)
            }
        }

        val releasesMap = linkedMapOf<String, OnlineRelease>()
        for (grid in extraGrids + listOf(root)) {
            for (item in findAllObjectsByKey(grid, "musicTwoRowItemRenderer")) {
                val browseId = item.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("browseEndpoint")
                    ?.optString("browseId")
                    ?: continue
                if (!browseId.startsWith("MPRE") || releasesMap.containsKey(browseId)) continue
                val title = runsText(item.optJSONObject("title"))?.trim().orEmpty()
                val subtitleParts = splitBullets(runsText(item.optJSONObject("subtitle")).orEmpty())
                releasesMap[browseId] = OnlineRelease(
                    id = browseId,
                    title = title,
                    artist = name,
                    artistId = canonicalId,
                    thumbnailUrl = extractThumbnailUrl(item, "thumbnailRenderer"),
                    releaseType = parseReleaseType(subtitleParts),
                    year = subtitleParts.firstOrNull { Regex("^(19|20)\\d{2}$").matches(it) }
                )
            }
        }

        val relatedMap = linkedMapOf<String, OnlineArtistSummary>()
        for (item in findAllObjectsByKey(root, "musicTwoRowItemRenderer")) {
            val endpoint = item.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: continue
            val browseId = endpoint.optString("browseId")
            if (!browseId.startsWith("UC") || browseId == canonicalId || relatedMap.containsKey(browseId)) continue
            val pageType = endpoint.optJSONObject("browseEndpointContextSupportedConfigs")
                ?.optJSONObject("browseEndpointContextMusicConfig")
                ?.optString("pageType")
            if (pageType != "MUSIC_PAGE_TYPE_ARTIST") continue
            val artistName = runsText(item.optJSONObject("title"))?.trim() ?: continue
            relatedMap[browseId] = OnlineArtistSummary(
                id = browseId,
                name = artistName,
                thumbnailUrl = extractThumbnailUrl(item, "thumbnailRenderer")
            )
        }

        return OnlineArtistProfile(
            id = canonicalId,
            name = name,
            thumbnailUrl = extractThumbnailUrl(header, "thumbnail"),
            description = runsText(header?.optJSONObject("description")),
            monthlyListeners = runsText(header?.optJSONObject("monthlyListenerCount")),
            topSongs = topSongs,
            releases = releasesMap.values.toList(),
            relatedArtists = relatedMap.values.toList()
        )
    }

    fun extractMoreReleaseBrowseIds(root: JSONObject): List<Pair<String, String?>> {
        val headers = findAllObjectsByKey(root, "musicCarouselShelfBasicHeaderRenderer")
        val result = mutableListOf<Pair<String, String?>>()
        for (header in headers) {
            val endpoint = header.optJSONObject("moreContentButton")
                ?.optJSONObject("buttonRenderer")
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?: continue
            val browseId = endpoint.optString("browseId")
            if (browseId.startsWith("MPAD")) {
                val params = endpoint.optString("params").takeIf { it.isNotBlank() }
                result += browseId to params
            }
        }
        return result
    }

    fun parseAlbumDetail(
        albumBrowseId: String,
        root: JSONObject,
        uriParser: (String) -> Uri = { Uri.parse(it) }
    ): OnlineRelease {
        val header = findAllObjectsByKey(root, "musicResponsiveHeaderRenderer").firstOrNull()
            ?: findAllObjectsByKey(root, "musicDetailHeaderRenderer").firstOrNull()
        val albumTitle = runsText(header?.optJSONObject("title"))?.trim().orEmpty()
        val artist = runsText(header?.optJSONObject("straplineTextOne"))?.trim()
        val artistId = header?.optJSONObject("straplineTextOne")
            ?.optJSONArray("runs")?.let { runs ->
                (0 until runs.length()).firstNotNullOfOrNull { idx ->
                    runs.optJSONObject(idx)
                        ?.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                        ?.optString("browseId")
                        ?.takeIf { it.startsWith("UC") }
                }
            }
        val subtitleParts = splitBullets(runsText(header?.optJSONObject("subtitle")).orEmpty())
        val year = subtitleParts.firstOrNull { Regex("^(19|20)\\d{2}$").matches(it) }
        val artwork = extractThumbnailUrl(header, "thumbnail")

        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()
        for (item in findAllObjectsByKey(root, "musicResponsiveListItemRenderer")) {
            val videoId = extractMusicVideoId(item) ?: continue
            if (!seen.add(videoId)) continue
            val title = flexColumnText(item, 0)?.takeIf { it.isNotBlank() } ?: continue
            val durationMs = TrackMetadataFormatter.parseDurationMs(fixedColumnText(item))
            tracks += createTrack(
                videoId = videoId,
                title = title,
                artist = artist.orEmpty().ifBlank { "Unknown Artist" },
                album = albumTitle,
                durationMs = durationMs,
                artworkUrl = extractThumbnailUrl(item, "thumbnail") ?: artwork,
                channelId = artistId,
                trackNumber = tracks.size + 1,
                uriParser = uriParser
            )
        }

        return OnlineRelease(
            id = albumBrowseId,
            title = albumTitle,
            artist = artist,
            artistId = artistId,
            thumbnailUrl = artwork,
            releaseType = parseReleaseType(subtitleParts),
            year = year,
            tracks = tracks
        )
    }

    fun parsePlaylistPage(
        playlistId: String,
        root: JSONObject,
        uriParser: (String) -> Uri = { Uri.parse(it) }
    ): Pair<OnlinePlaylistSummary, String?> {
        val header = findAllObjectsByKey(root, "musicResponsiveHeaderRenderer").firstOrNull()
            ?: findAllObjectsByKey(root, "musicDetailHeaderRenderer").firstOrNull()
        val title = runsText(header?.optJSONObject("title"))?.trim()
            ?: root.optJSONObject("metadata")?.optJSONObject("playlistMetadataRenderer")?.optString("title")
            ?: "Playlist"
        val author = runsText(header?.optJSONObject("straplineTextOne"))?.trim()
        val headerArt = extractThumbnailUrl(header, "thumbnail")

        val tracks = mutableListOf<Track>()
        val seen = mutableSetOf<String>()

        for (item in findAllObjectsByKey(root, "musicResponsiveListItemRenderer")) {
            val videoId = extractMusicVideoId(item) ?: continue
            if (!seen.add(videoId)) continue
            val trackTitle = flexColumnText(item, 0)?.takeIf { it.isNotBlank() } ?: continue
            val subtitle = splitBullets(flexColumnText(item, 1).orEmpty())
            val artist = subtitle.firstOrNull { !isDurationPart(it) } ?: author ?: "Unknown Artist"
            val durationMs = TrackMetadataFormatter.parseDurationMs(fixedColumnText(item))
            tracks += createTrack(
                videoId = videoId,
                title = trackTitle,
                artist = artist,
                durationMs = durationMs,
                artworkUrl = extractThumbnailUrl(item, "thumbnail") ?: headerArt,
                channelId = flexColumnBrowseId(item, 1),
                uriParser = uriParser
            )
        }

        if (tracks.isEmpty()) {
            for (item in findAllObjectsByKey(root, "playlistVideoRenderer")) {
                val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
                if (!seen.add(videoId)) continue
                val trackTitle = runsText(item.optJSONObject("title"))?.takeIf { it.isNotBlank() } ?: continue
                val artist = runsText(item.optJSONObject("shortBylineText")) ?: "Unknown Artist"
                val durationMs = item.optString("lengthSeconds").toLongOrNull()?.times(1000L) ?: 0L
                val thumb = lastThumbnailUrl(item.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
                tracks += createTrack(
                    videoId = videoId,
                    title = trackTitle,
                    artist = artist,
                    durationMs = durationMs,
                    artworkUrl = thumb ?: headerArt,
                    uriParser = uriParser
                )
            }
        }

        val continuationToken = findAllObjectsByKey(root, "continuationEndpoint")
            .firstNotNullOfOrNull { endpoint ->
                endpoint.optJSONObject("continuationCommand")?.optString("token")?.takeIf { it.isNotBlank() }
            }

        return OnlinePlaylistSummary(
            id = playlistId,
            title = title,
            author = author,
            thumbnailUrl = headerArt ?: tracks.firstOrNull()?.artworkUri?.toString(),
            trackCount = tracks.size,
            tracks = tracks
        ) to continuationToken
    }

    fun parseRelatedTracks(
        root: JSONObject,
        seedVideoId: String? = null,
        uriParser: (String) -> Uri = { Uri.parse(it) }
    ): List<Track> {
        val seen = mutableSetOf<String>()
        if (seedVideoId != null) seen.add(seedVideoId)
        val tracks = mutableListOf<Track>()

        for (item in findAllObjectsByKey(root, "playlistPanelVideoRenderer")) {
            val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
            if (!seen.add(videoId)) continue
            val title = runsText(item.optJSONObject("title"))?.takeIf { it.isNotBlank() } ?: continue
            val artist = runsText(item.optJSONObject("longBylineText"))
                ?.let { splitBullets(it).firstOrNull() }
                ?: runsText(item.optJSONObject("shortBylineText"))
                ?: "Unknown Artist"
            val durationMs = TrackMetadataFormatter.parseDurationMs(
                runsText(item.optJSONObject("lengthText")) ?: item.optJSONObject("lengthText")?.optString("simpleText")
            )
            val thumb = lastThumbnailUrl(item.optJSONObject("thumbnail")?.optJSONArray("thumbnails"))
            tracks += createTrack(
                videoId = videoId,
                title = title,
                artist = artist,
                durationMs = durationMs,
                artworkUrl = thumb,
                uriParser = uriParser
            )
        }

        if (tracks.isEmpty()) {
            tracks += parseWebSearchVideos(root, uriParser).filter { it.externalId != seedVideoId }
        }
        return tracks
    }

    data class PlayerAudioCandidate(
        val directUrl: String?,
        val baseUrl: String,
        val sp: String,
        val s: String?,
        val n: String?,
        val mimeType: String,
        val codec: String,
        val bitrateBps: Int,
        val sampleRateHz: Int,
        val contentLengthBytes: Long
    )

    fun extractPlayerAudioCandidates(
        root: JSONObject,
        includeCiphered: Boolean = false
    ): List<PlayerAudioCandidate> {
        val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (!status.equals("OK", ignoreCase = true)) return emptyList()

        val streamingData = root.optJSONObject("streamingData") ?: return emptyList()
        val rawList = mutableListOf<JSONObject>()
        streamingData.optJSONArray("adaptiveFormats")?.let { array ->
            for (i in 0 until array.length()) array.optJSONObject(i)?.let { rawList += it }
        }
        streamingData.optJSONArray("formats")?.let { array ->
            for (i in 0 until array.length()) array.optJSONObject(i)?.let { rawList += it }
        }

        val parsed = rawList.mapNotNull { fmt ->
            val mime = fmt.optString("mimeType")
            val hasDrm = fmt.has("drmFamilies")
            val isDrc = fmt.optBoolean("isDrc", false)
            if (hasDrm || isDrc || !mime.startsWith("audio/")) return@mapNotNull null

            val directUrl = fmt.optString("url").takeIf { it.isNotBlank() }
            val rawCipher = fmt.optString("signatureCipher").ifBlank { fmt.optString("cipher") }

            val baseUrl: String
            val sp: String
            val s: String?
            if (directUrl != null) {
                baseUrl = directUrl
                sp = "sig"
                s = null
            } else if (includeCiphered && rawCipher.isNotBlank()) {
                val cipherMap = parseFormEncoded(rawCipher)
                val extractedUrl = cipherMap["url"].orEmpty()
                if (extractedUrl.isBlank()) return@mapNotNull null
                baseUrl = extractedUrl
                sp = cipherMap["sp"]?.takeIf { it.isNotBlank() } ?: "sig"
                s = cipherMap["s"]?.takeIf { it.isNotBlank() }
            } else {
                return@mapNotNull null
            }

            val rawCodec = mime.substringAfter("codecs=\"", "").substringBefore("\"").ifBlank {
                mime.substringAfter("/").substringBefore(";")
            }
            val nParam = extractQueryParam(baseUrl, "n")
            PlayerAudioCandidate(
                directUrl = directUrl,
                baseUrl = baseUrl,
                sp = sp,
                s = s,
                n = nParam,
                mimeType = mime.substringBefore(";"),
                codec = AudioFormatUtils.normalizeCodecLabel(rawCodec),
                bitrateBps = fmt.optInt("bitrate", 128000),
                sampleRateHz = fmt.optString("audioSampleRate").toIntOrNull() ?: 48000,
                contentLengthBytes = fmt.optString("contentLength").toLongOrNull() ?: -1L
            )
        }
        return parsed
    }

    fun selectCandidateByQuality(
        candidates: List<PlayerAudioCandidate>,
        qualityPreference: AudioQualityPreference
    ): PlayerAudioCandidate? {
        if (candidates.isEmpty()) return null
        val sorted = candidates.sortedBy { it.bitrateBps }
        return when (qualityPreference) {
            AudioQualityPreference.LOW -> sorted.first()
            AudioQualityPreference.MEDIUM -> sorted[sorted.size / 2]
            AudioQualityPreference.HIGH -> sorted.last()
        }
    }

    fun parsePlayerAudioStreams(
        root: JSONObject,
        qualityPreference: AudioQualityPreference,
        clientHeaders: Map<String, String>
    ): ResolvedAudioStream? {
        val candidates = extractPlayerAudioCandidates(root, includeCiphered = false)
        val selected = selectCandidateByQuality(candidates, qualityPreference) ?: return null
        val streamUrl = selected.directUrl ?: return null
        return ResolvedAudioStream(
            url = streamUrl,
            mimeType = selected.mimeType,
            bitrateBps = selected.bitrateBps,
            sampleRateHz = selected.sampleRateHz,
            codec = selected.codec,
            contentLengthBytes = selected.contentLengthBytes,
            clientHeaders = clientHeaders,
            expiresAtMs = extractExpireTimestampMs(streamUrl)
        )
    }

    fun parseFormEncoded(raw: String): Map<String, String> {
        val result = linkedMapOf<String, String>()
        for (pair in raw.split('&')) {
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) continue
            val key = URLDecoder.decode(pair.substring(0, eqIdx), "UTF-8")
            val value = URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8")
            result[key] = value
        }
        return result
    }

    fun extractQueryParam(url: String, key: String): String? {
        val query = url.substringAfter('?', "")
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val eqIdx = pair.indexOf('=')
            val k = if (eqIdx >= 0) URLDecoder.decode(pair.substring(0, eqIdx), "UTF-8") else pair
            if (k == key && eqIdx >= 0) {
                return URLDecoder.decode(pair.substring(eqIdx + 1), "UTF-8")
            }
        }
        return null
    }

    fun upsertQueryParam(url: String, key: String, value: String): String {
        val qIdx = url.indexOf('?')
        val encodedKey = URLEncoder.encode(key, "UTF-8")
        val encodedValue = URLEncoder.encode(value, "UTF-8")
        if (qIdx == -1) return "$url?$encodedKey=$encodedValue"
        val base = url.substring(0, qIdx)
        val rawQuery = url.substring(qIdx + 1)
        val parts = rawQuery.split('&').filter { it.isNotEmpty() }.toMutableList()
        var replaced = false
        for (i in parts.indices) {
            val pair = parts[i]
            val eqIdx = pair.indexOf('=')
            val rawName = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            if (rawName == key || URLDecoder.decode(rawName, "UTF-8") == key) {
                parts[i] = "$encodedKey=$encodedValue"
                replaced = true
                break
            }
        }
        if (!replaced) parts += "$encodedKey=$encodedValue"
        return "$base?${parts.joinToString("&")}"
    }

    fun extractExpireTimestampMs(url: String): Long {
        val match = Regex("""[?&]expire=(\d+)""").find(url)
        val seconds = match?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return Long.MAX_VALUE
        return seconds * 1000L
    }

    private fun createTrack(
        videoId: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
        artworkUrl: String? = null,
        channelId: String? = null,
        trackNumber: Int = 0,
        isLive: Boolean = false,
        uriParser: (String) -> Uri
    ): Track {
        val resolvedArt = artworkUrl?.takeIf { it.isNotBlank() }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        return Track(
            id = "yt_$videoId",
            externalId = videoId,
            title = TrackMetadataFormatter.cleanTitle(title),
            artist = TrackMetadataFormatter.cleanArtist(artist).ifBlank { "Unknown Artist" },
            album = album,
            durationMs = durationMs,
            mediaUri = uriParser("melos://yt/$videoId"),
            artworkUri = uriParser(resolvedArt),
            trackNumber = trackNumber,
            sourceType = AudioSourceType.ONLINE_STREAM,
            canDownload = true,
            downloadUrl = "melos://yt/$videoId",
            isLive = isLive,
            channelId = channelId,
            audioQuality = AudioQuality(
                format = if (isLive) "LIVE" else "Stream",
                bitrateBps = 0,
                sampleRateHz = 48000
            )
        )
    }

    private fun extractMusicVideoId(item: JSONObject): String? {
        return item.optJSONObject("overlay")
            ?.optJSONObject("musicItemThumbnailOverlayRenderer")
            ?.optJSONObject("content")
            ?.optJSONObject("musicPlayButtonRenderer")
            ?.optJSONObject("playNavigationEndpoint")
            ?.optJSONObject("watchEndpoint")
            ?.optString("videoId")
            ?.takeIf { it.isNotBlank() }
            ?: item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
    }

    private fun flexColumnText(item: JSONObject, index: Int): String? {
        val cols = item.optJSONArray("flexColumns") ?: return null
        val col = cols.optJSONObject(index) ?: return null
        val renderer = col.optJSONObject("musicResponsiveListItemFlexColumnRenderer") ?: return null
        return runsText(renderer.optJSONObject("text"))
    }

    private fun flexColumnBrowseId(item: JSONObject, index: Int): String? {
        val cols = item.optJSONArray("flexColumns") ?: return null
        val runs = cols.optJSONObject(index)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")
            ?: return null
        for (i in 0 until runs.length()) {
            val browseId = runs.optJSONObject(i)
                ?.optJSONObject("navigationEndpoint")
                ?.optJSONObject("browseEndpoint")
                ?.optString("browseId")
            if (!browseId.isNullOrBlank() && browseId.startsWith("UC")) return browseId
        }
        return null
    }

    private fun fixedColumnText(item: JSONObject): String? {
        val cols = item.optJSONArray("fixedColumns") ?: return null
        if (cols.length() == 0) return null
        val col = cols.optJSONObject(cols.length() - 1) ?: return null
        return runsText(col.optJSONObject("musicResponsiveListItemFixedColumnRenderer")?.optJSONObject("text"))
    }

    private fun extractThumbnailUrl(node: JSONObject?, key: String): String? {
        val thumbs = node?.optJSONObject(key)
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: return null
        return lastThumbnailUrl(thumbs)
    }

    private fun lastThumbnailUrl(array: JSONArray?): String? {
        if (array == null || array.length() == 0) return null
        return array.optJSONObject(array.length() - 1)?.optString("url")?.takeIf { it.isNotBlank() }
    }

    private fun runsText(node: JSONObject?): String? {
        if (node == null) return null
        val simple = node.optString("simpleText")
        if (simple.isNotBlank()) return simple
        val runs = node.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().takeIf { it.isNotEmpty() }
    }

    private fun splitBullets(text: String): List<String> =
        text.split("•").map { it.trim() }.filter { it.isNotEmpty() }

    private fun isDurationPart(part: String): Boolean =
        Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?$").matches(part.trim())

    private fun isPlayCountPart(part: String): Boolean =
        Regex("^[\\d.,]+\\s?[KMB]?\\s+plays$", RegexOption.IGNORE_CASE).matches(part.trim())

    private fun parseReleaseType(parts: List<String>): OnlineReleaseType {
        for (part in parts) {
            when (part.lowercase()) {
                "album" -> return OnlineReleaseType.ALBUM
                "single" -> return OnlineReleaseType.SINGLE
                "ep" -> return OnlineReleaseType.EP
            }
        }
        return OnlineReleaseType.OTHER
    }

    private fun findAllObjectsByKey(node: Any?, targetKey: String): List<JSONObject> {
        val results = mutableListOf<JSONObject>()
        fun walk(current: Any?) {
            when (current) {
                is JSONObject -> {
                    val direct = current.optJSONObject(targetKey)
                    if (direct != null) results += direct
                    val keys = current.keys()
                    while (keys.hasNext()) {
                        walk(current.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until current.length()) {
                        walk(current.opt(i))
                    }
                }
            }
        }
        walk(node)
        return results
    }
}
