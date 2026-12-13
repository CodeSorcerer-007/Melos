package org.melos.music.core.lyrics

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.melos.music.core.database.dao.LyricsCacheDao
import org.melos.music.core.database.entity.LyricsCacheEntity
import org.melos.music.core.model.Lyrics
import org.melos.music.core.model.Track
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Multi-provider online + sidecar lyrics repository:
 * 1) Local sidecar .lrc file (for file:// URIs)
 * 2) Room persistent cache
 * 3) LRCLIB open API (synced LRC + plain lyrics)
 * 4) Concurrent plain-text fallbacks (lyrics.ovh, paroles.net, lyricsmania.com)
 */
class OnlineLyricsRepository(
    private val lyricsCacheDao: LyricsCacheDao? = null,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val memoryCache = ConcurrentHashMap<String, Pair<Long, Lyrics?>>()

    suspend fun getLyricsForTrack(
        track: Track,
        forceRefresh: Boolean = false,
        allowNetwork: Boolean = true
    ): Lyrics? = withContext(Dispatchers.IO) {
        if (track.title.isBlank()) return@withContext null

        // Check sidecar .lrc next to local file
        checkSidecarLrc(track.playbackUri)?.let { return@withContext it }

        val variants = LyricsQueryBuilder.buildVariants(
            artist = track.artist,
            title = track.title,
            album = track.album,
            durationMs = track.durationMs
        )
        if (variants.isEmpty()) return@withContext null

        val primary = variants.first()
        val cacheKey = "${LyricsQueryBuilder.foldDiacritics(primary.artist)}|${LyricsQueryBuilder.foldDiacritics(primary.title)}"

        if (!forceRefresh) {
            val mem = memoryCache[cacheKey]
            if (mem != null) {
                val ttl = if (mem.second != null) HIT_TTL_MS else MISS_TTL_MS
                if (System.currentTimeMillis() - mem.first < ttl) {
                    return@withContext mem.second
                }
            }

            lyricsCacheDao?.getCachedLyrics(cacheKey)?.let { cached ->
                if (System.currentTimeMillis() - cached.updatedAt < HIT_TTL_MS) {
                    val parsed = if (!cached.syncedLrc.isNullOrBlank()) {
                        LrcParser.parse(cached.syncedLrc).copy(source = cached.source)
                    } else if (!cached.plainText.isNullOrBlank()) {
                        Lyrics(isSynced = false, lines = emptyList(), plainText = cached.plainText, source = cached.source)
                    } else null
                    if (parsed != null) {
                        memoryCache[cacheKey] = System.currentTimeMillis() to parsed
                        return@withContext parsed
                    }
                }
            }
        }

        if (!allowNetwork) return@withContext null

        val fetched = searchProviders(variants)
        memoryCache[cacheKey] = System.currentTimeMillis() to fetched.first
        if (fetched.first != null) {
            lyricsCacheDao?.upsertLyrics(
                LyricsCacheEntity(
                    cacheKey = cacheKey,
                    source = fetched.first!!.source,
                    syncedLrc = fetched.second,
                    plainText = fetched.first!!.plainText,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        fetched.first
    }

    internal fun checkSidecarLrc(uri: Uri): Lyrics? {
        if (uri.scheme != "file") return null
        val path = uri.path ?: return null
        val dot = path.lastIndexOf('.')
        val lrcPath = if (dot > 0) "${path.substring(0, dot)}.lrc" else "$path.lrc"
        val file = File(lrcPath)
        if (!file.exists() || !file.isFile) return null
        val content = runCatching { file.readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val parsed = LrcParser.parse(content)
        return if (parsed.isSynced) parsed.copy(source = "Local LRC") else Lyrics(
            isSynced = false,
            plainText = content.trim(),
            source = "Local LRC"
        )
    }

    private suspend fun searchProviders(variants: List<LyricsQueryBuilder.QueryVariant>): Pair<Lyrics?, String?> {
        for (variant in variants.take(3)) {
            val lrclib = fetchFromLrclib(variant)
            if (lrclib.first != null) return lrclib
        }

        for (variant in variants.take(2)) {
            val fallback = coroutineScope {
                val ovh = async { fetchFromLyricsOvh(variant) }
                val paroles = async { fetchFromParolesNet(variant) }
                val mania = async { fetchFromLyricsMania(variant) }
                ovh.await() ?: paroles.await() ?: mania.await()
            }
            if (fallback != null) return fallback to null
        }
        return null to null
    }

    internal fun parseLrclibResponse(jsonBody: String, query: LyricsQueryBuilder.QueryVariant): Pair<Lyrics?, String?> {
        val list = runCatching { JSONArray(jsonBody) }.getOrNull() ?: return null to null
        if (list.length() == 0) return null to null

        var bestItem: JSONObject? = null
        var bestScore = Int.MIN_VALUE
        val targetDurationSec = query.durationMs / 1000L

        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val synced = item.optString("syncedLyrics").takeIf { it.isNotBlank() }
            val plain = item.optString("plainLyrics").takeIf { it.isNotBlank() }
            if (synced == null && plain == null) continue

            val candidateDuration = item.optDouble("duration", -1.0).toLong()
            if (targetDurationSec > 0 && candidateDuration > 0 && abs(candidateDuration - targetDurationSec) > 15L) {
                continue
            }

            var score = 0
            if (synced != null) score += 100
            val trackName = LyricsQueryBuilder.foldDiacritics(item.optString("trackName"))
            val artistName = LyricsQueryBuilder.foldDiacritics(item.optString("artistName"))
            val qTitle = LyricsQueryBuilder.foldDiacritics(query.title)
            val qArtist = LyricsQueryBuilder.foldDiacritics(query.artist)
            if (trackName == qTitle) score += 50 else if (trackName.contains(qTitle)) score += 20
            if (artistName == qArtist) score += 50 else if (artistName.contains(qArtist)) score += 20
            if (targetDurationSec > 0 && candidateDuration > 0) {
                val diff = abs(candidateDuration - targetDurationSec)
                if (diff <= 2L) score += 40 else score += (15 - diff.toInt()).coerceAtLeast(0)
            }
            if (score > bestScore) {
                bestScore = score
                bestItem = item
            }
        }

        val winner = bestItem ?: return null to null
        val syncedRaw = winner.optString("syncedLyrics").takeIf { it.isNotBlank() }
        val plainRaw = winner.optString("plainLyrics").takeIf { it.isNotBlank() }
        val parsedSynced = syncedRaw?.let { LrcParser.parse(it) }
        return if (parsedSynced != null && parsedSynced.isSynced) {
            parsedSynced.copy(
                plainText = plainRaw ?: parsedSynced.plainText,
                source = "lrclib.net"
            ) to syncedRaw
        } else if (plainRaw != null) {
            Lyrics(isSynced = false, lines = emptyList(), plainText = plainRaw.trim(), source = "lrclib.net") to null
        } else {
            null to null
        }
    }

    private fun fetchFromLrclib(variant: LyricsQueryBuilder.QueryVariant): Pair<Lyrics?, String?> {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", variant.title)
            .addQueryParameter("artist_name", variant.artist)
            .build()
        val body = executeGet(url.toString()) ?: return null to null
        return parseLrclibResponse(body, variant)
    }

    private fun fetchFromLyricsOvh(variant: LyricsQueryBuilder.QueryVariant): Lyrics? {
        val url = "https://api.lyrics.ovh".toHttpUrl().newBuilder()
            .addPathSegment("v1")
            .addPathSegment(variant.artist)
            .addPathSegment(variant.title)
            .build()
        val body = executeGet(url.toString()) ?: return null
        val rawLyrics = runCatching { JSONObject(body).optString("lyrics") }.getOrNull()?.trim()
        if (rawLyrics.isNullOrBlank()) return null
        return Lyrics(isSynced = false, plainText = cleanPlainLyrics(rawLyrics), source = "lyrics.ovh")
    }

    private fun fetchFromParolesNet(variant: LyricsQueryBuilder.QueryVariant): Lyrics? {
        val artistSlug = LyricsQueryBuilder.buildSlug(variant.artist)
        val titleSlug = LyricsQueryBuilder.buildSlug(variant.title)
        if (artistSlug.isEmpty() || titleSlug.isEmpty()) return null
        val body = executeGet("https://www.paroles.net/$artistSlug/paroles-$titleSlug") ?: return null
        val match = Regex("""class="song-text"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(body) ?: return null
        val extracted = stripHtml(match.groupValues[1])
            .lines()
            .drop(1)
            .joinToString("\n")
        val cleaned = cleanPlainLyrics(extracted)
        return if (cleaned.isNotBlank()) Lyrics(isSynced = false, plainText = cleaned, source = "paroles.net") else null
    }

    private fun fetchFromLyricsMania(variant: LyricsQueryBuilder.QueryVariant): Lyrics? {
        val artistSlug = LyricsQueryBuilder.buildSlug(variant.artist, spaceReplacement = "_", allowUnderscore = true)
        val titleSlug = LyricsQueryBuilder.buildSlug(variant.title, spaceReplacement = "_", allowUnderscore = true)
        if (artistSlug.isEmpty() || titleSlug.isEmpty()) return null
        val body = executeGet("https://www.lyricsmania.com/${titleSlug}_lyrics_$artistSlug.html") ?: return null
        val match = Regex("""class="lyrics-body"[^>]*>(.*?)</div>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
            .find(body) ?: return null
        val cleaned = cleanPlainLyrics(stripHtml(match.groupValues[1]))
        return if (cleaned.isNotBlank()) Lyrics(isSynced = false, plainText = cleaned, source = "lyricsmania.com") else null
    }

    private fun executeGet(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        return runCatching {
            okHttpClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@use null
                res.body?.string()
            }
        }.getOrNull()
    }

    private fun stripHtml(html: String): String {
        return html
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n\n")
            .replace(Regex("""<[^>]+>"""), "")
            .replace("&amp;", "&")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
    }

    private fun cleanPlainLyrics(raw: String): String {
        return raw.replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { it.trim() }
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    companion object {
        private const val USER_AGENT = "Melos/1.0 (https://github.com/CodeSorcerer-007/Melos)"
        private const val HIT_TTL_MS = 6 * 60 * 60 * 1000L
        private const val MISS_TTL_MS = 5 * 60 * 1000L
    }
}
