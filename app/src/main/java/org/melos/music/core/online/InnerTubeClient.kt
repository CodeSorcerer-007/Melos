package org.melos.music.core.online

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.model.OnlineArtistProfile
import org.melos.music.core.model.OnlineArtistSummary
import org.melos.music.core.model.OnlinePlaylistSummary
import org.melos.music.core.model.OnlineRelease
import org.melos.music.core.model.OnlineSearchResultBundle
import org.melos.music.core.model.ResolvedAudioStream
import org.melos.music.core.model.Track
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Clean-room Kotlin client for YouTube / YouTube Music InnerTube metadata & audio stream resolution.
 */
class InnerTubeClient(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private data class ClientProfile(
        val name: String,
        val version: String,
        val userAgent: String,
        val payloadBuilder: (String, String?) -> JSONObject
    )

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val streamCache = ConcurrentHashMap<String, ResolvedAudioStream>()
    @Volatile
    private var cachedVisitorData: String? = null

    private val webRemixContext: JSONObject
        get() = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", "1.20250922.03.00")
                .put("hl", "en")
                .put("gl", "US")
        )

    private val webContext: JSONObject
        get() = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20260708.00.00")
                .put("hl", "en")
                .put("gl", "US")
        )

    private val streamClientProfiles = listOf(
        ClientProfile(
            name = "VISIONOS",
            version = "1.02",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        ) { videoId, _ ->
            JSONObject()
                .put("videoId", videoId)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "VISIONOS")
                            .put("clientVersion", "1.02")
                            .put("deviceMake", "Apple")
                            .put("deviceModel", "RealityDevice17,1")
                            .put("userAgent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15")
                            .put("osName", "visionOS")
                            .put("osVersion", "26.5.23O471")
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
        },
        ClientProfile(
            name = "ANDROID",
            version = "21.26.364",
            userAgent = "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip"
        ) { videoId, _ ->
            JSONObject()
                .put("videoId", videoId)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "ANDROID")
                            .put("clientVersion", "21.26.364")
                            .put("androidSdkVersion", 30)
                            .put("userAgent", "com.google.android.youtube/21.26.364 (Linux; U; Android 11) gzip")
                            .put("osName", "Android")
                            .put("osVersion", "11")
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
        },
        ClientProfile(
            name = "IOS",
            version = "21.26.4",
            userAgent = "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        ) { videoId, visitor ->
            val client = JSONObject()
                .put("clientName", "IOS")
                .put("clientVersion", "21.26.4")
                .put("deviceMake", "Apple")
                .put("deviceModel", "iPhone16,2")
                .put("userAgent", "com.google.ios.youtube/21.26.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)")
                .put("platform", "MOBILE")
                .put("osName", "IOS")
                .put("osVersion", "18.3.2.22D82")
                .put("hl", "en")
                .put("gl", "US")
            if (!visitor.isNullOrBlank()) client.put("visitorData", visitor)
            JSONObject()
                .put("videoId", videoId)
                .put("context", JSONObject().put("client", client))
        },
        ClientProfile(
            name = "WEB_EMBEDDED_PLAYER",
            version = "2.20260708.00.00",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)"
        ) { videoId, _ ->
            JSONObject()
                .put("videoId", videoId)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "WEB_EMBEDDED_PLAYER")
                            .put("clientVersion", "2.20260708.00.00")
                            .put("userAgent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.5 Safari/605.1.15,gzip(gfe)")
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
        }
    )

    suspend fun getSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val url = "https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&hl=en&gl=US&q=$encoded&callback=melosSuggest"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_USER_AGENT)
            .build()
        runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                InnerTubeJsonParser.parseSearchSuggestions(body)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchAll(query: String): OnlineSearchResultBundle = coroutineScope {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@coroutineScope OnlineSearchResultBundle()
        val songsJob = async { searchSongs(trimmed) }
        val albumsJob = async { searchAlbums(trimmed) }
        val artistsJob = async { searchArtists(trimmed) }
        val playlistsJob = async { searchPlaylists(trimmed) }
        OnlineSearchResultBundle(
            songs = songsJob.await(),
            albums = albumsJob.await(),
            artists = artistsJob.await(),
            playlists = playlistsJob.await()
        )
    }

    suspend fun searchSongs(query: String): List<Track> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val musicPayload = JSONObject()
            .put("context", webRemixContext)
            .put("query", trimmed)
            .put("params", "EgWKAQIIAWoMEA4QChADEAQQCRAF")
        val musicRoot = postJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", musicPayload)
        val musicResults = musicRoot?.let { InnerTubeJsonParser.parseMusicSongs(it) }.orEmpty()
        if (musicResults.isNotEmpty()) return@withContext musicResults

        val webPayload = JSONObject()
            .put("context", webContext)
            .put("query", trimmed)
        val webRoot = postJson("https://www.youtube.com/youtubei/v1/search?prettyPrint=false", webPayload)
        webRoot?.let { InnerTubeJsonParser.parseWebSearchVideos(it) }.orEmpty()
    }

    suspend fun searchSongMatch(title: String, artist: String): Track? {
        val query = listOf(artist.trim(), title.trim()).filter { it.isNotEmpty() }.joinToString(" ")
        val candidates = searchSongs(query)
        if (candidates.isEmpty()) return null
        val targetTitle = title.lowercase()
        val targetArtist = artist.lowercase()
        return candidates.firstOrNull { candidate ->
            candidate.title.lowercase().contains(targetTitle) &&
                (targetArtist.isBlank() || candidate.artist.lowercase().contains(targetArtist))
        } ?: candidates.first()
    }

    suspend fun searchAlbums(query: String): List<OnlineRelease> = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("context", webRemixContext)
            .put("query", query.trim())
            .put("params", "EgWKAQIYAWoMEA4QChADEAQQCRAF")
        val root = postJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return@withContext emptyList()
        InnerTubeJsonParser.parseMusicAlbums(root)
    }

    suspend fun searchArtists(query: String): List<OnlineArtistSummary> = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("context", webRemixContext)
            .put("query", query.trim())
            .put("params", "EgWKAQIgAWoMEA4QChADEAQQCRAF")
        val root = postJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return@withContext emptyList()
        InnerTubeJsonParser.parseMusicArtists(root)
    }

    suspend fun searchPlaylists(query: String): List<OnlinePlaylistSummary> = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("context", webRemixContext)
            .put("query", query.trim())
            .put("params", "EgWKAQIoAWoMEA4QChADEAQQCRAF")
        val root = postJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return@withContext emptyList()
        InnerTubeJsonParser.parseMusicPlaylists(root)
    }

    suspend fun getArtistProfile(channelId: String): OnlineArtistProfile? = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("context", webRemixContext)
            .put("browseId", channelId)
        val root = postJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload)
            ?: return@withContext null

        val extraGrids = mutableListOf<JSONObject>()
        for ((moreId, moreParams) in InnerTubeJsonParser.extractMoreReleaseBrowseIds(root).take(4)) {
            val gridPayload = JSONObject()
                .put("context", webRemixContext)
                .put("browseId", moreId)
                .apply { if (moreParams != null) put("params", moreParams) }
            postJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", gridPayload)
                ?.let { extraGrids += it }
        }
        InnerTubeJsonParser.parseArtistProfile(channelId, root, extraGrids)
    }

    suspend fun getAlbum(albumBrowseId: String): OnlineRelease? = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("context", webRemixContext)
            .put("browseId", albumBrowseId)
        val root = postJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload)
            ?: return@withContext null
        InnerTubeJsonParser.parseAlbumDetail(albumBrowseId, root)
    }

    suspend fun getPlaylist(playlistId: String, maxPages: Int = 3): OnlinePlaylistSummary? = withContext(Dispatchers.IO) {
        val cleanId = playlistId.removePrefix("VL")
        val initialPayload = JSONObject()
            .put("context", webRemixContext)
            .put("browseId", "VL$cleanId")
        val root = postJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", initialPayload)
            ?: return@withContext null

        var (summary, token) = InnerTubeJsonParser.parsePlaylistPage(cleanId, root)
        if (summary.tracks.isEmpty()) {
            val webRoot = postJson(
                "https://www.youtube.com/youtubei/v1/browse?prettyPrint=false",
                JSONObject().put("context", webContext).put("browseId", "VL$cleanId")
            )
            if (webRoot != null) {
                val webParsed = InnerTubeJsonParser.parsePlaylistPage(cleanId, webRoot)
                if (webParsed.first.tracks.isNotEmpty()) {
                    summary = webParsed.first
                    token = webParsed.second
                }
            }
        }

        val collectedTracks = summary.tracks.toMutableList()
        val seenIds = collectedTracks.map { it.id }.toMutableSet()
        var currentToken = token
        var pagesFetched = 1

        while (!currentToken.isNullOrBlank() && pagesFetched < maxPages) {
            val nextPayload = JSONObject()
                .put("context", webRemixContext)
                .put("continuation", currentToken)
            val nextRoot = postJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", nextPayload)
                ?: break
            val (nextSummary, nextToken) = InnerTubeJsonParser.parsePlaylistPage(cleanId, nextRoot)
            val fresh = nextSummary.tracks.filter { seenIds.add(it.id) }
            if (fresh.isEmpty()) break
            collectedTracks += fresh
            currentToken = if (nextToken == currentToken) null else nextToken
            pagesFetched++
        }

        summary.copy(
            trackCount = collectedTracks.size,
            tracks = collectedTracks
        )
    }

    suspend fun getRelatedTracks(videoId: String): List<Track> = withContext(Dispatchers.IO) {
        val remixPayload = JSONObject()
            .put("context", webRemixContext)
            .put("videoId", videoId)
            .put("playlistId", "RDAMVM$videoId")
            .put("isAudioOnly", true)
        val remixRoot = postJson("https://music.youtube.com/youtubei/v1/next?prettyPrint=false", remixPayload)
        val remixTracks = remixRoot?.let { InnerTubeJsonParser.parseRelatedTracks(it, seedVideoId = videoId) }.orEmpty()
        if (remixTracks.isNotEmpty()) return@withContext remixTracks

        val webPayload = JSONObject()
            .put("context", webContext)
            .put("videoId", videoId)
        val webRoot = postJson("https://www.youtube.com/youtubei/v1/next?prettyPrint=false", webPayload)
        webRoot?.let { InnerTubeJsonParser.parseRelatedTracks(it, seedVideoId = videoId) }.orEmpty()
    }

    suspend fun getDiscoverTracks(seedTracks: List<Track> = emptyList()): List<Track> = withContext(Dispatchers.IO) {
        val onlineSeed = seedTracks.firstOrNull { !it.externalId.isNullOrBlank() }?.externalId
        if (!onlineSeed.isNullOrBlank()) {
            val related = getRelatedTracks(onlineSeed).filter {
                TrackMetadataFormatter.looksLikeSingleSong(it.durationMs, it.isLive)
            }
            if (related.isNotEmpty()) return@withContext related.take(15)
        }
        // Fallback curated public chart playlist or music discovery query
        val playlist = getPlaylist("PLgzTt0k8mXzEk586ze4BjvDXR7c-TUSnx", maxPages = 1)
        if (playlist != null && playlist.tracks.isNotEmpty()) {
            return@withContext playlist.tracks.take(20)
        }
        searchSongs("top global music hits").take(15)
    }

    suspend fun resolveStream(
        videoId: String,
        qualityPreference: AudioQualityPreference = AudioQualityPreference.HIGH
    ): ResolvedAudioStream? = withContext(Dispatchers.IO) {
        val cacheKey = "${videoId}_${qualityPreference.name}"
        val cached = streamCache[cacheKey]
        if (cached != null && !cached.isExpired() && validateStreamUrl(cached)) {
            return@withContext cached
        }
        streamCache.remove(cacheKey)

        for (profile in streamClientProfiles) {
            val visitor = if (profile.name == "IOS") fetchVisitorData() else null
            val payload = profile.payloadBuilder(videoId, visitor)
            val headers = mapOf(
                "User-Agent" to profile.userAgent,
                "X-Youtube-Client-Name" to profile.name,
                "X-Youtube-Client-Version" to profile.version,
                "Origin" to "https://www.youtube.com"
            )
            val root = postJson(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                payload,
                extraHeaders = headers
            ) ?: continue

            val playbackHeaders = mapOf("User-Agent" to profile.userAgent)
            val stream = InnerTubeJsonParser.parsePlayerAudioStreams(root, qualityPreference, playbackHeaders)
            if (stream != null && validateStreamUrl(stream)) {
                streamCache[cacheKey] = stream
                return@withContext stream
            }
        }
        null
    }

    fun getCachedStreamHeaders(videoId: String): Map<String, String> {
        return streamCache.entries
            .firstOrNull { it.key.startsWith("${videoId}_") && !it.value.isExpired() }
            ?.value
            ?.clientHeaders
            ?: mapOf("User-Agent" to streamClientProfiles.first().userAgent)
    }

    fun invalidateStream(videoId: String) {
        streamCache.keys.removeIf { it.startsWith("${videoId}_") }
    }

    private fun validateStreamUrl(stream: ResolvedAudioStream): Boolean {
        val reqBuilder = Request.Builder()
            .url(stream.url)
            .head()
        stream.clientHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }
        return runCatching {
            okHttpClient.newCall(reqBuilder.build()).execute().use { res ->
                res.isSuccessful || res.code == 206
            }
        }.getOrDefault(false)
    }

    private fun fetchVisitorData(): String? {
        cachedVisitorData?.let { return it }
        return runCatching {
            val req = Request.Builder()
                .url("https://www.youtube.com/sw.js_data")
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            okHttpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty().removePrefix(")]}'")
                val arr = JSONArray(raw)
                val visitor = arr.getJSONArray(0)
                    .getJSONArray(2)
                    .getJSONArray(0)
                    .getJSONArray(0)
                    .getString(13)
                cachedVisitorData = visitor
                visitor
            }
        }.getOrNull()
    }

    private fun postJson(
        url: String,
        body: JSONObject,
        extraHeaders: Map<String, String> = emptyMap()
    ): JSONObject? {
        val builder = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
        if (!extraHeaders.containsKey("User-Agent")) {
            builder.header("User-Agent", WEB_USER_AGENT)
        }
        extraHeaders.forEach { (key, value) -> builder.header(key, value) }

        return runCatching {
            okHttpClient.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "InnerTube HTTP ${response.code} for $url")
                    return@use null
                }
                val text = response.body?.string().orEmpty()
                if (text.isBlank()) null else JSONObject(text)
            }
        }.onFailure { err ->
            Log.e(TAG, "InnerTube request failed: ${err.message}")
        }.getOrNull()
    }

    companion object {
        private const val TAG = "InnerTubeClient"
        private const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/149.0.0.0 Safari/537.36"
    }
}
