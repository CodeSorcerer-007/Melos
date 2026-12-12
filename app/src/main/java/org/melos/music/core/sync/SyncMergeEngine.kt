package org.melos.music.core.sync

import org.json.JSONArray
import org.json.JSONObject
import org.melos.music.core.model.SyncCategory

/**
 * Conflict-free Lamport-clock record merge engine for portable Melos library categories.
 */
object SyncMergeEngine {

    const val PROTOCOL_VERSION = 1

    data class SyncCell(
        val key: String,
        val kind: String,
        val clock: Long,
        val deviceId: String,
        val deleted: Boolean,
        val payload: JSONObject
    )

    data class SyncDocument(
        val clock: Long,
        val records: MutableMap<String, SyncCell>
    ) {
        fun selectCategories(categories: Set<SyncCategory>): SyncDocument {
            val allowedKinds = categories.flatMap { kindsForCategory(it) }.toSet()
            val selected = records.filterValues { it.kind in allowedKinds }.toMutableMap()
            val maxClock = selected.values.maxOfOrNull { it.clock } ?: 0L
            return SyncDocument(maxClock, selected)
        }

        fun toJson(): JSONObject {
            val recordsObj = JSONObject()
            records.forEach { (k, cell) ->
                recordsObj.put(
                    k,
                    JSONObject()
                        .put("kind", cell.kind)
                        .put("clock", cell.clock)
                        .put("deviceId", cell.deviceId)
                        .put("deleted", cell.deleted)
                        .put("payload", cell.payload)
                )
            }
            return JSONObject()
                .put("version", PROTOCOL_VERSION)
                .put("clock", clock)
                .put("records", recordsObj)
        }

        companion object {
            fun fromJson(obj: JSONObject): SyncDocument {
                val version = obj.optInt("version", -1)
                require(version == PROTOCOL_VERSION) { "Unsupported sync version $version" }
                val clock = obj.optLong("clock", 0L).coerceAtLeast(0L)
                val recordsObj = obj.optJSONObject("records") ?: JSONObject()
                val map = linkedMapOf<String, SyncCell>()
                val keys = recordsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val cellObj = recordsObj.optJSONObject(key) ?: continue
                    val kind = cellObj.optString("kind")
                    if (kind.isBlank()) continue
                    map[key] = SyncCell(
                        key = key,
                        kind = kind,
                        clock = cellObj.optLong("clock", 0L).coerceAtLeast(0L),
                        deviceId = cellObj.optString("deviceId"),
                        deleted = cellObj.optBoolean("deleted", false),
                        payload = cellObj.optJSONObject("payload") ?: JSONObject()
                    )
                }
                return SyncDocument(clock, map)
            }
        }
    }

    fun merge(local: SyncDocument, remote: SyncDocument): SyncDocument {
        val mergedClock = maxOf(local.clock, remote.clock)
        val mergedRecords = linkedMapOf<String, SyncCell>()
        val allKeys = local.records.keys + remote.records.keys

        for (key in allKeys) {
            val l = local.records[key]
            val r = remote.records[key]
            val winner = when {
                l == null -> r!!
                r == null -> l
                l.kind == "recapMonth" && !l.deleted && !r.deleted -> mergeRecapMonth(l, r)
                r.clock > l.clock -> r
                r.clock < l.clock -> l
                r.deviceId > l.deviceId -> r
                else -> l
            }
            mergedRecords[key] = winner
        }
        return SyncDocument(mergedClock, mergedRecords)
    }

    private fun mergeRecapMonth(local: SyncCell, remote: SyncCell): SyncCell {
        val lSec = local.payload.optLong("totalSeconds", 0L)
        val rSec = remote.payload.optLong("totalSeconds", 0L)
        val mergedSeconds = maxOf(lSec, rSec)

        val songsById = linkedMapOf<String, JSONObject>()
        fun absorbSongs(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val id = s.optString("trackId").takeIf { it.isNotBlank() } ?: continue
                val prev = songsById[id]
                if (prev == null) {
                    songsById[id] = JSONObject(s.toString())
                } else {
                    val bestPlays = maxOf(prev.optInt("playCount", 0), s.optInt("playCount", 0))
                    val bestSecs = maxOf(prev.optLong("totalSeconds", 0L), s.optLong("totalSeconds", 0L))
                    val latestMs = maxOf(prev.optLong("lastPlayedMs", 0L), s.optLong("lastPlayedMs", 0L))
                    val base = if (s.optLong("lastPlayedMs", 0L) >= prev.optLong("lastPlayedMs", 0L)) s else prev
                    songsById[id] = JSONObject(base.toString())
                        .put("playCount", bestPlays)
                        .put("totalSeconds", bestSecs)
                        .put("lastPlayedMs", latestMs)
                }
            }
        }
        absorbSongs(local.payload.optJSONArray("songs"))
        absorbSongs(remote.payload.optJSONArray("songs"))

        val mergedPayload = JSONObject()
            .put("monthKey", local.payload.optString("monthKey"))
            .put("totalSeconds", mergedSeconds)
            .put("songs", JSONArray(songsById.values.toList()))

        return local.copy(
            clock = maxOf(local.clock, remote.clock),
            payload = mergedPayload
        )
    }

    fun kindsForCategory(category: SyncCategory): Set<String> = when (category) {
        SyncCategory.FAVOURITES -> setOf("favoriteTrack")
        SyncCategory.PLAYLISTS -> setOf("playlist", "playlistFolder")
        SyncCategory.RECENT -> setOf("recentTrack")
        SyncCategory.RECAP -> setOf("recapMonth")
        SyncCategory.SEARCHES -> setOf("searchQuery")
        SyncCategory.RADIO -> setOf("favoriteRadio")
    }
}
