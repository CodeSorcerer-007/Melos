package org.melos.music.core.online

import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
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
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Clean-room Kotlin client for YouTube / YouTube Music InnerTube metadata & audio stream resolution.
 */
class InnerTubeClient(
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val streamScriptSolver: StreamScriptSolver? = null
) {
    private val resolutionHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .callTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    private val probeHttpClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val fastHedgeGuestNames = setOf("VISIONOS", "ANDROID_VR")

    private val recentlyValidatedUrls = ConcurrentHashMap<String, Long>()

    @Volatile
    private var cachedQuickVisitorData: String? = null

    @Volatile
    private var cachedQuickVisitorFetchedAtMs: Long = 0L
    private data class ClientProfile(
        val name: String,
        val clientId: String,
        val version: String,
        val userAgent: String,
        val payloadBuilder: (String, String?) -> JSONObject
    )

    private data class WebMusicConfig(
        val clientVersion: String,
        val visitorData: String,
        val playerJsUrl: String,
        val signatureTimestamp: Int,
        val playerJsContent: String,
        val fetchedAtMs: Long
    ) {
        fun isFresh(): Boolean = (System.currentTimeMillis() - fetchedAtMs) < 90 * 60 * 1000L
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val streamCache = ConcurrentHashMap<String, ResolvedAudioStream>()
    private val lastFailureReasons = ConcurrentHashMap<String, String>()
    @Volatile
    private var cachedVisitorData: String? = null
    @Volatile
    private var cachedWebConfig: WebMusicConfig? = null

    private val webRemixClientVersion: String
        get() = cachedWebConfig?.clientVersion ?: "1.20261208.11.00"

    private val webRemixContext: JSONObject
        get() = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB_REMIX")
                .put("clientVersion", webRemixClientVersion)
                .put("hl", "en")
                .put("gl", "US")
        )

    private val webContext: JSONObject
        get() = JSONObject().put(
            "client",
            JSONObject()
                .put("clientName", "WEB")
                .put("clientVersion", "2.20261210.10.00")
                .put("hl", "en")
                .put("gl", "US")
        )

    private val streamClientProfiles = listOf(
        ClientProfile(
            name = "ANDROID_VR",
            clientId = "28",
            version = "1.61.48",
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12; en_US; Oculus Quest 3; Build/SQ3A.220605.009.A1; Cronet/132.0.6808.3)"
        ) { videoId, _ ->
            JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "ANDROID_VR")
                            .put("clientVersion", "1.61.48")
                            .put("deviceMake", "Oculus")
                            .put("deviceModel", "Quest 3")
                            .put("androidSdkVersion", 32)
                            .put("osName", "Android")
                            .put("osVersion", "12")
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
        },
        ClientProfile(
            name = "VISIONOS",
            clientId = "101",
            version = "1.02",
            userAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15"
        ) { videoId, _ ->
            JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "VISIONOS")
                            .put("clientVersion", "1.02")
                            .put("deviceMake", "Apple")
                            .put("deviceModel", "RealityDevice17,1")
                            .put("osName", "visionOS")
                            .put("osVersion", "26.5.23O471")
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
        },
        ClientProfile(
            name = "ANDROID",
            clientId = "3",
            version = "20.10.38",
            userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 11) gzip"
        ) { videoId, _ ->
            JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject()
                            .put("clientName", "ANDROID")
                            .put("clientVersion", "20.10.38")
                            .put("androidSdkVersion", 30)
                            .put("osName", "Android")
                            .put("osVersion", "11")
                            .put("hl", "en")
                            .put("gl", "US")
                    )
                )
        },
        ClientProfile(
            name = "IOS",
            clientId = "5",
            version = "20.10.4",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
        ) { videoId, visitor ->
            val client = JSONObject()
                .put("clientName", "IOS")
                .put("clientVersion", "20.10.4")
                .put("deviceMake", "Apple")
                .put("deviceModel", "iPhone16,2")
                .put("platform", "MOBILE")
                .put("osName", "IOS")
                .put("osVersion", "18.3.2.22D82")
                .put("hl", "en")
                .put("gl", "US")
            if (!visitor.isNullOrBlank()) client.put("visitorData", visitor)
            JSONObject()
                .put("videoId", videoId)
                .put("contentCheckOk", true)
                .put("racyCheckOk", true)
                .put("context", JSONObject().put("client", client))
        }
    )

    suspend fun prewarm() = withContext(Dispatchers.IO) {
        val solver = streamScriptSolver ?: return@withContext
        val cfg = getOrFetchWebMusicConfig() ?: return@withContext
        runCatching {
            solver.ensureBotGuardReady(cfg.visitorData, cfg.clientVersion, WEB_USER_AGENT)
        }
    }

    fun getLastResolveFailureReason(videoId: String): String? = lastFailureReasons[videoId]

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
            lastFailureReasons.remove(videoId)
            return@withContext cached
        }
        streamCache.remove(cacheKey)

        var lastReason: String? = null

        // 1. Concurrent hedged fast-path: race WEB_REMIX alongside fast direct guest profiles
        // (VISIONOS / ANDROID_VR) so neither BotGuard initialization nor a stalled endpoint blocks playback.
        resolveViaFastHedge(videoId, qualityPreference)?.let { resolved ->
            streamCache[cacheKey] = resolved
            lastFailureReasons.remove(videoId)
            return@withContext resolved
        } ?: run {
            lastReason = lastFailureReasons[videoId] ?: lastReason
        }

        // 2. Remaining guest client fallbacks (ANDROID, IOS) validated across initial and >1MB ranges
        val visitor = getQuickVisitorData()
        for (profile in streamClientProfiles.filterNot { it.name in fastHedgeGuestNames }) {
            val payload = profile.payloadBuilder(videoId, visitor)
            val headers = buildMap {
                put("User-Agent", profile.userAgent)
                put("X-Youtube-Client-Name", profile.clientId)
                put("X-Youtube-Client-Version", profile.version)
                put("Origin", "https://www.youtube.com")
                if (!visitor.isNullOrBlank()) put("X-Goog-Visitor-Id", visitor)
            }
            val root = postJsonCancellable(
                "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
                payload,
                extraHeaders = headers
            ) ?: continue

            val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
            val reason = root.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
            if (!status.equals("OK", ignoreCase = true)) {
                Log.w(TAG, "Client ${profile.name} rejected $videoId: $status ($reason)")
                if (reason.isNotBlank() && lastReason.isNullOrBlank()) {
                    lastReason = reason
                }
            }

            val playbackHeaders = mapOf(
                "User-Agent" to profile.userAgent,
                "Origin" to "https://www.youtube.com",
                "Referer" to "https://www.youtube.com/"
            )
            val stream = InnerTubeJsonParser.parsePlayerAudioStreams(root, qualityPreference, playbackHeaders)
            if (stream != null && validateStreamUrl(stream)) {
                streamCache[cacheKey] = stream
                lastFailureReasons.remove(videoId)
                return@withContext stream
            }
        }

        val finalReason = lastReason
        if (!finalReason.isNullOrBlank()) {
            lastFailureReasons[videoId] = finalReason
        }
        null
    }

    private suspend fun resolveViaWebRemix(
        videoId: String,
        qualityPreference: AudioQualityPreference
    ): ResolvedAudioStream? {
        val solver = streamScriptSolver ?: return null
        val cfg = getOrFetchWebMusicConfig() ?: return null
        val botGuardOk = solver.ensureBotGuardReady(cfg.visitorData, cfg.clientVersion, WEB_USER_AGENT)
        val sessionPot = if (botGuardOk) solver.mintPoToken(cfg.visitorData) else null
        val videoPot = if (botGuardOk) solver.mintPoToken(videoId) else null

        val payload = JSONObject()
            .put("videoId", videoId)
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB_REMIX")
                        .put("clientVersion", cfg.clientVersion)
                        .put("visitorData", cfg.visitorData)
                        .put("hl", "en")
                        .put("gl", "US")
                )
            )
            .put(
                "playbackContext",
                JSONObject().put(
                    "contentPlaybackContext",
                    JSONObject()
                        .put("signatureTimestamp", cfg.signatureTimestamp)
                        .put("html5Preference", "HTML5_PREF_WANTS")
                )
            )
        if (!sessionPot.isNullOrBlank()) {
            payload.put(
                "serviceIntegrityDimensions",
                JSONObject().put("poToken", sessionPot)
            )
        }

        val root = postJson(
            "https://music.youtube.com/youtubei/v1/player?prettyPrint=false",
            payload,
            extraHeaders = mapOf(
                "User-Agent" to WEB_USER_AGENT,
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/",
                "X-Youtube-Client-Name" to "67",
                "X-Youtube-Client-Version" to cfg.clientVersion,
                "X-Goog-Visitor-Id" to cfg.visitorData
            )
        ) ?: return null

        val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (!status.equals("OK", ignoreCase = true)) {
            val reason = root.optJSONObject("playabilityStatus")?.optString("reason").orEmpty()
            Log.w(TAG, "WEB_REMIX rejected $videoId: $status ($reason)")
            reason.takeIf { it.isNotBlank() }?.let { lastFailureReasons[videoId] = it }
            return null
        }

        val candidates = InnerTubeJsonParser.extractPlayerAudioCandidates(root, includeCiphered = true)
        val selected = InnerTubeJsonParser.selectCandidateByQuality(candidates, qualityPreference)
        if (selected == null) {
            Log.w(TAG, "WEB_REMIX returned no playable audio candidates for $videoId")
            return null
        }

        var finalUrl = selected.baseUrl
        val needsSolver = !selected.s.isNullOrBlank() || !selected.n.isNullOrBlank()
        if (needsSolver) {
            val solved = solver.decipherStreams(
                playerJsUrl = cfg.playerJsUrl,
                playerJsContent = cfg.playerJsContent,
                sigChallenges = listOfNotNull(selected.s),
                nChallenges = listOfNotNull(selected.n),
                userAgent = WEB_USER_AGENT
            )
            if (solved == null) {
                Log.w(TAG, "WEB_REMIX yt.solver decipher returned null for $videoId")
                return null
            }

            if (!selected.s.isNullOrBlank()) {
                val solvedSig = solved.sigMap[selected.s] ?: return null
                finalUrl = InnerTubeJsonParser.upsertQueryParam(finalUrl, selected.sp, solvedSig)
            }
            if (!selected.n.isNullOrBlank()) {
                solved.nMap[selected.n]?.let { solvedN ->
                    finalUrl = InnerTubeJsonParser.upsertQueryParam(finalUrl, "n", solvedN)
                }
            }
        }

        if (!videoPot.isNullOrBlank()) {
            finalUrl = InnerTubeJsonParser.upsertQueryParam(finalUrl, "pot", videoPot)
        }

        val playbackHeaders = mapOf(
            "User-Agent" to WEB_USER_AGENT,
            "Origin" to "https://music.youtube.com",
            "Referer" to "https://music.youtube.com/"
        )

        return ResolvedAudioStream(
            url = finalUrl,
            mimeType = selected.mimeType,
            bitrateBps = selected.bitrateBps,
            sampleRateHz = selected.sampleRateHz,
            codec = selected.codec,
            contentLengthBytes = selected.contentLengthBytes,
            clientHeaders = playbackHeaders,
            expiresAtMs = InnerTubeJsonParser.extractExpireTimestampMs(finalUrl)
        )
    }

    private fun getOrFetchWebMusicConfig(): WebMusicConfig? {
        cachedWebConfig?.takeIf { it.isFresh() }?.let { return it }
        return runCatching {
            val pageReq = Request.Builder()
                .url("https://music.youtube.com/")
                .header("User-Agent", WEB_USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val html = okHttpClient.newCall(pageReq).execute().use { res ->
                if (!res.isSuccessful) null else res.body?.string()
            } ?: return@runCatching null

            val clientVersion = Regex(""""INNERTUBE_CLIENT_VERSION"\s*:\s*"([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1)
                ?: "1.20261208.11.00"
            val visitorData = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1)
                ?: fetchVisitorData()
                ?: return@runCatching null
            val rawJsPath = Regex(""""PLAYER_JS_URL"\s*:\s*"([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1)
                ?: Regex(""""jsUrl"\s*:\s*"([^"]+)"""")
                    .find(html)?.groupValues?.getOrNull(1)
                ?: return@runCatching null
            val playerJsUrl = if (rawJsPath.startsWith("http")) rawJsPath else "https://www.youtube.com$rawJsPath"

            val jsReq = Request.Builder()
                .url(playerJsUrl)
                .header("User-Agent", WEB_USER_AGENT)
                .build()
            val playerJs = okHttpClient.newCall(jsReq).execute().use { res ->
                if (!res.isSuccessful) null else res.body?.string()
            } ?: return@runCatching null

            val sts = Regex("""signatureTimestamp\s*[:=]\s*(\d+)""")
                .find(playerJs)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: 20795

            WebMusicConfig(
                clientVersion = clientVersion,
                visitorData = visitorData,
                playerJsUrl = playerJsUrl,
                signatureTimestamp = sts,
                playerJsContent = playerJs,
                fetchedAtMs = System.currentTimeMillis()
            ).also {
                cachedVisitorData = visitorData
                cachedWebConfig = it
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to load WebMusicConfig: ${err.message}")
        }.getOrNull()
    }

    fun getCachedStreamHeaders(videoId: String): Map<String, String> {
        return streamCache.entries
            .firstOrNull { it.key.startsWith("${videoId}_") && !it.value.isExpired() }
            ?.value
            ?.clientHeaders
            ?: mapOf(
                "User-Agent" to WEB_USER_AGENT,
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/"
            )
    }

    fun invalidateStream(videoId: String) {
        streamCache.keys.removeIf { it.startsWith("${videoId}_") }
    }

    /**
     * Googlevideo rejects HTTP HEAD with 403 and cuts unauthenticated GVS streams at 1 MB (1,048,576 bytes).
     * Probing small GET ranges at both byte 0 and past 1 MB ensures full-track playback readiness.
     */
    private suspend fun resolveViaFastHedge(
        videoId: String,
        qualityPreference: AudioQualityPreference
    ): ResolvedAudioStream? = coroutineScope {
        val fastGuestProfiles = streamClientProfiles
            .filter { it.name in fastHedgeGuestNames }
            .sortedBy { if (it.name == "VISIONOS") 0 else 1 }

        val raceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val parentHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) raceScope.cancel()
        }
        val winner = CompletableDeferred<ResolvedAudioStream?>()
        val remaining = AtomicInteger(if (fastGuestProfiles.isEmpty()) 1 else 2)

        fun finishBranch(candidate: ResolvedAudioStream?) {
            if (candidate != null) {
                winner.complete(candidate)
            } else if (remaining.decrementAndGet() == 0) {
                winner.complete(null)
            }
        }

        raceScope.launch {
            val candidate = withTimeoutOrNull(9_000L) {
                val resolved = resolveViaWebRemix(videoId, qualityPreference) ?: return@withTimeoutOrNull null
                if (validateStreamUrl(resolved)) {
                    Log.i(TAG, "Stream resolved via WEB_REMIX for $videoId")
                    resolved
                } else {
                    Log.w(TAG, "WEB_REMIX stream URL failed range validation for $videoId")
                    null
                }
            }
            finishBranch(candidate)
        }

        val cachedVisitor = cachedQuickVisitorData?.takeIf {
            it.isNotBlank() && (System.currentTimeMillis() - cachedQuickVisitorFetchedAtMs) < 30 * 60 * 1000L
        }
        raceScope.launch {
            val visitor = cachedVisitor ?: getQuickVisitorData()
            if (fastGuestProfiles.isEmpty()) {
                return@launch
            }
            val guestRemaining = AtomicInteger(fastGuestProfiles.size)
            for (profile in fastGuestProfiles) {
                raceScope.launch {
                    val candidate = resolveGuestProfile(profile, videoId, qualityPreference, visitor)
                    if (candidate != null) {
                        winner.complete(candidate)
                    } else if (guestRemaining.decrementAndGet() == 0 && remaining.decrementAndGet() == 0) {
                        winner.complete(null)
                    }
                }
            }
        }

        try {
            winner.await()
        } finally {
            parentHandle?.dispose()
            raceScope.cancel()
        }
    }

    private suspend fun resolveGuestProfile(
        profile: ClientProfile,
        videoId: String,
        qualityPreference: AudioQualityPreference,
        visitor: String?
    ): ResolvedAudioStream? {
        val payload = profile.payloadBuilder(videoId, visitor)
        val headers = buildMap {
            put("User-Agent", profile.userAgent)
            put("X-Youtube-Client-Name", profile.clientId)
            put("X-Youtube-Client-Version", profile.version)
            put("Origin", "https://www.youtube.com")
            if (!visitor.isNullOrBlank()) put("X-Goog-Visitor-Id", visitor)
        }
        val root = postJsonCancellable(
            "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            payload,
            extraHeaders = headers
        ) ?: return null

        val playability = root.optJSONObject("playabilityStatus")
        val status = playability?.optString("status").orEmpty()
        if (!status.equals("OK", ignoreCase = true)) {
            val reason = playability?.optString("reason").orEmpty()
            Log.w(TAG, "Client ${profile.name} rejected $videoId: $status ($reason)")
            lastFailureReasons[videoId] = if (reason.isNotBlank()) "$status: $reason" else status
            return null
        }

        val stream = InnerTubeJsonParser.parsePlayerAudioStreams(root, qualityPreference, headers) ?: return null
        if (!validateStreamUrl(stream)) {
            Log.w(TAG, "Client ${profile.name} stream URL failed range validation for $videoId")
            return null
        }
        Log.i(TAG, "Stream resolved via ${profile.name} (${stream.codec} ${stream.bitrateBps / 1000}kbps) for $videoId")
        return stream
    }

    suspend fun warmVisitorData(): String? = withContext(Dispatchers.IO) {
        getQuickVisitorData()
    }

    private suspend fun getQuickVisitorData(): String? {
        val now = System.currentTimeMillis()
        val cached = cachedQuickVisitorData
        if (!cached.isNullOrBlank() && (now - cachedQuickVisitorFetchedAtMs) < 30 * 60 * 1000L) {
            return cached
        }
        val fetched = withTimeoutOrNull(1_800L) { fetchVisitorDataFast() }
            ?: withTimeoutOrNull(1_800L) { fetchVisitorData() }
        if (!fetched.isNullOrBlank()) {
            cachedQuickVisitorData = fetched
            cachedQuickVisitorFetchedAtMs = System.currentTimeMillis()
        }
        return fetched
    }

    private suspend fun fetchVisitorDataFast(): String? {
        val req = Request.Builder()
            .url("https://www.youtube.com/sw.js_data")
            .get()
            .header("User-Agent", WEB_USER_AGENT)
            .build()
        return try {
            executeAwait(resolutionHttpClient, req).use { res ->
                if (!res.isSuccessful) return null
                val body = res.body?.string().orEmpty()
                Regex("\"(Cg[a-zA-Z0-9_%-]{10,})\"").find(body)?.groupValues?.getOrNull(1)
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun postJsonCancellable(
        url: String,
        payload: JSONObject,
        extraHeaders: Map<String, String> = emptyMap()
    ): JSONObject? {
        val body = payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val reqBuilder = Request.Builder()
            .url(url)
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", WEB_USER_AGENT)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
        extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

        return try {
            executeAwait(resolutionHttpClient, reqBuilder.build()).use { res ->
                if (!res.isSuccessful) {
                    Log.w(TAG, "InnerTube HTTP ${res.code} for $url")
                    return null
                }
                val text = res.body?.string().orEmpty()
                if (text.isBlank()) null else JSONObject(text)
            }
        } catch (e: Exception) {
            Log.e(TAG, "InnerTube request failed: ${e.message}")
            null
        }
    }

    private suspend fun executeAwait(client: OkHttpClient, request: Request): Response =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (cont.isActive) {
                        cont.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }

    private suspend fun validateStreamUrl(stream: ResolvedAudioStream): Boolean {
        val now = System.currentTimeMillis()
        val lastOkAt = recentlyValidatedUrls[stream.url]
        if (lastOkAt != null && (now - lastOkAt) < 90_000L) {
            return true
        }

        val valid = coroutineScope {
            val t0 = System.currentTimeMillis()
            val firstDeferred = async {
                probeRangeCodeCancellable(stream.url, stream.clientHeaders, "bytes=0-1023")
            }
            val secondDeferred = if (stream.contentLengthBytes > 1_100_000L) {
                async {
                    probeRangeCodeCancellable(stream.url, stream.clientHeaders, "bytes=1048576-1049599")
                }
            } else {
                null
            }

            val firstCode = firstDeferred.await()
            if (firstCode !in 200..299 && firstCode != 206) {
                secondDeferred?.cancel()
                Log.w(
                    TAG,
                    "probeRange 0-1023 failed code=$firstCode (${System.currentTimeMillis() - t0}ms) mime=${stream.mimeType} hasPot=${stream.url.contains("pot=")} hasSig=${stream.url.contains("sig=")} nLen=${InnerTubeJsonParser.extractQueryParam(stream.url, "n")?.length}"
                )
                return@coroutineScope false
            }

            if (secondDeferred != null) {
                val secondCode = secondDeferred.await()
                if (secondCode !in 200..299 && secondCode != 206) {
                    Log.w(
                        TAG,
                        "probeRange 1MB+ failed code=$secondCode (${System.currentTimeMillis() - t0}ms) mime=${stream.mimeType} hasPot=${stream.url.contains("pot=")} hasSig=${stream.url.contains("sig=")} nLen=${InnerTubeJsonParser.extractQueryParam(stream.url, "n")?.length}"
                    )
                    return@coroutineScope false
                }
            }
            true
        }

        if (valid) {
            if (recentlyValidatedUrls.size > 128) recentlyValidatedUrls.clear()
            recentlyValidatedUrls[stream.url] = System.currentTimeMillis()
        }
        return valid
    }

    private suspend fun probeRangeCodeCancellable(
        url: String,
        headers: Map<String, String>,
        range: String
    ): Int {
        val reqBuilder = Request.Builder()
            .url(url)
            .get()
            .header("Range", range)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        return try {
            executeAwait(probeHttpClient, reqBuilder.build()).use { res ->
                res.code
            }
        } catch (e: Exception) {
            Log.w(TAG, "probeRange($range) exception: ${e.javaClass.simpleName}: ${e.message}")
            -1
        }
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
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
    }
}
