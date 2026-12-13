package org.melos.music.core.sponsorblock

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.melos.music.core.database.dao.TrackDao
import org.melos.music.core.model.SponsorSegment
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong

/**
 * Fetches and caches SponsorBlock skip segments for non-music intervals in streamed/downloaded tracks.
 */
class SponsorBlockRepository(
    private val trackDao: TrackDao? = null,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val memoryCache = ConcurrentHashMap<String, List<SponsorSegment>>()

    suspend fun getSkipSegments(trackId: String, videoId: String): List<SponsorSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext emptyList()

        memoryCache[videoId]?.let { return@withContext it }

        // Check persisted segments on track entity if offline/stored
        val storedJson = trackDao?.getTrackById(trackId)?.sponsorSegmentsJson
        if (!storedJson.isNullOrBlank()) {
            val cached = deserializeSegments(storedJson)
            memoryCache[videoId] = cached
            return@withContext cached
        }

        val fetched = fetchSegmentsFromApi(videoId) ?: return@withContext emptyList()
        memoryCache[videoId] = fetched
        trackDao?.setSponsorSegmentsJson(trackId, serializeSegments(fetched))
        fetched
    }

    private fun fetchSegmentsFromApi(videoId: String): List<SponsorSegment>? {
        val builder = "https://sponsor.ajay.app/api/skipSegments".toHttpUrl().newBuilder()
            .addQueryParameter("videoID", videoId)
            .addQueryParameter("actionType", "skip")
        CATEGORIES.forEach { builder.addQueryParameter("category", it) }

        val req = Request.Builder().url(builder.build()).build()
        return runCatching {
            okHttpClient.newCall(req).execute().use { res ->
                when (res.code) {
                    404 -> emptyList()
                    200 -> parseAndMergeSegments(res.body?.string().orEmpty())
                    else -> null
                }
            }
        }.getOrNull()
    }

    companion object {
        private val CATEGORIES = listOf(
            "sponsor",
            "selfpromo",
            "interaction",
            "intro",
            "outro",
            "music_offtopic"
        )

        fun parseAndMergeSegments(rawJson: String): List<SponsorSegment> {
            if (rawJson.isBlank()) return emptyList()
            val array = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
            val parsed = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val seg = obj.optJSONArray("segment") ?: continue
                    if (seg.length() < 2) continue
                    val startMs = (seg.optDouble(0, 0.0) * 1000.0).roundToLong().coerceAtLeast(0L)
                    val endMs = (seg.optDouble(1, 0.0) * 1000.0).roundToLong()
                    val category = obj.optString("category", "sponsor")
                    if (endMs > startMs) {
                        add(SponsorSegment(startMs, endMs, category))
                    }
                }
            }
            return mergeSegments(parsed)
        }

        fun mergeSegments(segments: List<SponsorSegment>): List<SponsorSegment> {
            if (segments.isEmpty()) return emptyList()
            val sorted = segments.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
            val merged = mutableListOf<SponsorSegment>()
            for (seg in sorted) {
                val last = merged.lastOrNull()
                if (last != null && seg.startMs <= last.endMs) {
                    merged[merged.lastIndex] = last.copy(endMs = maxOf(last.endMs, seg.endMs))
                } else {
                    merged += seg
                }
            }
            return merged
        }

        fun serializeSegments(segments: List<SponsorSegment>): String {
            val array = JSONArray()
            segments.forEach { seg ->
                array.put(
                    org.json.JSONObject()
                        .put("startMs", seg.startMs)
                        .put("endMs", seg.endMs)
                        .put("category", seg.category)
                )
            }
            return array.toString()
        }

        fun deserializeSegments(json: String): List<SponsorSegment> {
            val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
            return buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val startMs = obj.optLong("startMs", -1L)
                    val endMs = obj.optLong("endMs", -1L)
                    if (startMs >= 0L && endMs > startMs) {
                        add(SponsorSegment(startMs, endMs, obj.optString("category", "sponsor")))
                    }
                }
            }
        }
    }
}
