package org.melos.music.core.backup

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.melos.music.core.database.MelosDatabase
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistFolderEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.SearchHistoryEntity
import org.melos.music.core.database.entity.TrackEntity
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.MonthlyListenStats
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.SongListenStat
import org.melos.music.core.model.Track
import org.melos.music.core.repository.UserPreferencesRepository
import org.melos.music.core.stats.ListeningStatsRepository

data class BackupResult(
    val success: Boolean,
    val message: String
)

/**
 * Exports and restores complete portable Melos library & settings backups as validated JSON.
 */
class BackupRestoreManager(
    private val database: MelosDatabase,
    private val statsRepository: ListeningStatsRepository,
    private val preferencesRepository: UserPreferencesRepository
) {
    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val trackDao = database.trackDao()
        val playlistDao = database.playlistDao()
        val radioDao = database.radioStationDao()
        val searchDao = database.searchHistoryDao()

        val allTracks = trackDao.getAllTracks()
        val portableTracks = allTracks.filter { it.sourceType != AudioSourceType.LOCAL_STORAGE.name }
        val playlists = playlistDao.getAllPlaylists()
        val folders = playlistDao.getAllFolders()
        val radioFavorites = radioDao.getAllStations().filter { it.isFavorite }.map { it.id }
        val searches = searchDao.getAllQueries()
        val statsMonths = statsRepository.getAllMonthsSnapshot()

        val root = JSONObject()
            .put("schemaVersion", SCHEMA_VERSION)
            .put("app", "Melos")
            .put("exportedAtMs", System.currentTimeMillis())

        val tracksArr = JSONArray()
        portableTracks.forEach { t -> tracksArr.put(serializeTrack(t)) }
        root.put("tracks", tracksArr)

        val foldersArr = JSONArray()
        folders.forEach { f ->
            foldersArr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("createdAt", f.createdAt)
                    .put("sortOrder", f.sortOrder)
            )
        }
        root.put("playlistFolders", foldersArr)

        val playlistsArr = JSONArray()
        for (p in playlists) {
            val trackIds = playlistDao.getCrossRefsForPlaylist(p.id)
                .map { it.trackId }
            playlistsArr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("createdAt", p.createdAt)
                    .put("isSmart", p.isSmart)
                    .put("smartRule", p.smartRule ?: JSONObject.NULL)
                    .put("folderId", p.folderId ?: JSONObject.NULL)
                    .put("isPinned", p.isPinned)
                    .put("pinnedOrder", p.pinnedOrder)
                    .put("artworkUri", p.artworkUri ?: JSONObject.NULL)
                    .put("sourceType", p.sourceType)
                    .put("externalId", p.externalId ?: JSONObject.NULL)
                    .put("trackIds", JSONArray(trackIds))
            )
        }
        root.put("playlists", playlistsArr)

        root.put("radioFavoriteIds", JSONArray(radioFavorites))

        val searchesArr = JSONArray()
        searches.forEach { s ->
            searchesArr.put(JSONObject().put("query", s.query).put("timestamp", s.timestamp))
        }
        root.put("searchHistory", searchesArr)

        val statsArr = JSONArray()
        statsMonths.forEach { m ->
            val songsArr = JSONArray()
            m.songs.forEach { s ->
                songsArr.put(
                    JSONObject()
                        .put("trackId", s.trackId)
                        .put("title", s.title)
                        .put("artist", s.artist)
                        .put("artworkUrl", s.artworkUrl ?: JSONObject.NULL)
                        .put("durationMs", s.durationMs)
                        .put("playCount", s.playCount)
                        .put("totalSeconds", s.totalSeconds)
                        .put("lastPlayedMs", s.lastPlayedMs)
                )
            }
            statsArr.put(
                JSONObject()
                    .put("monthKey", m.monthKey)
                    .put("totalSeconds", m.totalSeconds)
                    .put("songs", songsArr)
            )
        }
        root.put("listeningStats", statsArr)

        val settingsObj = JSONObject()
            .put("oledDark", preferencesRepository.isOledDarkTheme.first())
            .put("gapless", preferencesRepository.isGaplessEnabled.first())
            .put("crossfade", preferencesRepository.isCrossfadeEnabled.first())
            .put("crossfadeDuration", preferencesRepository.crossfadeDurationSeconds.first())
            .put("replayGain", preferencesRepository.isReplayGainEnabled.first())
            .put("wifiOnly", preferencesRepository.isWifiOnlyDownloads.first())
            .put("audioQuality", preferencesRepository.audioQualityPreference.first().name)
            .put("sponsorBlock", preferencesRepository.isSponsorBlockEnabled.first())
            .put("autoPick", preferencesRepository.isAutoPickEnabled.first())
            .put("wrappedEnabled", preferencesRepository.isWrappedEnabled.first())
        root.put("settings", settingsObj)

        root.toString(2)
    }

    suspend fun restoreFromBackupJson(rawJson: String): BackupResult = withContext(Dispatchers.IO) {
        val root = validateBackupJson(rawJson)
            ?: return@withContext BackupResult(false, "Invalid or corrupted Melos backup file")

        return@withContext runCatching {
            val trackDao = database.trackDao()
            val playlistDao = database.playlistDao()
            val radioDao = database.radioStationDao()
            val searchDao = database.searchHistoryDao()

            val tracksArr = root.optJSONArray("tracks") ?: JSONArray()
            val parsedTracks = mutableListOf<TrackEntity>()
            for (i in 0 until tracksArr.length()) {
                val obj = tracksArr.optJSONObject(i) ?: continue
                deserializeTrack(obj)?.let { parsedTracks += it }
            }
            if (parsedTracks.isNotEmpty()) {
                trackDao.upsertTracks(parsedTracks)
            }

            val foldersArr = root.optJSONArray("playlistFolders") ?: JSONArray()
            for (i in 0 until foldersArr.length()) {
                val obj = foldersArr.optJSONObject(i) ?: continue
                playlistDao.upsertFolder(
                    PlaylistFolderEntity(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        sortOrder = obj.optInt("sortOrder", i)
                    )
                )
            }

            val playlistsArr = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until playlistsArr.length()) {
                val obj = playlistsArr.optJSONObject(i) ?: continue
                val id = obj.getString("id")
                val trackIds = obj.optJSONArray("trackIds") ?: JSONArray()
                playlistDao.upsertPlaylist(
                    PlaylistEntity(
                        id = id,
                        name = obj.getString("name"),
                        description = obj.optString("description"),
                        trackCount = trackIds.length(),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                        isSmart = obj.optBoolean("isSmart", false),
                        smartRule = obj.optString("smartRule").takeIf { it.isNotBlank() && it != "null" },
                        folderId = obj.optString("folderId").takeIf { it.isNotBlank() && it != "null" },
                        isPinned = obj.optBoolean("isPinned", false),
                        pinnedOrder = obj.optInt("pinnedOrder", 0),
                        artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() && it != "null" },
                        sourceType = obj.optString("sourceType", PlaylistSourceType.USER_CREATED.name),
                        externalId = obj.optString("externalId").takeIf { it.isNotBlank() && it != "null" }
                    )
                )
                playlistDao.clearTracksForPlaylist(id)
                for (pos in 0 until trackIds.length()) {
                    val tId = trackIds.optString(pos)
                    if (tId.isNotBlank()) {
                        playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(id, tId, pos))
                    }
                }
                playlistDao.updatePlaylistTrackCount(id)
            }

            val favRadios = root.optJSONArray("radioFavoriteIds") ?: JSONArray()
            for (i in 0 until favRadios.length()) {
                val stationId = favRadios.optString(i)
                if (stationId.isNotBlank()) radioDao.setFavorite(stationId, true)
            }

            val searchesArr = root.optJSONArray("searchHistory") ?: JSONArray()
            for (i in 0 until searchesArr.length()) {
                val obj = searchesArr.optJSONObject(i) ?: continue
                val q = obj.optString("query").trim()
                if (q.isNotEmpty()) {
                    searchDao.upsertQuery(SearchHistoryEntity(q, obj.optLong("timestamp", System.currentTimeMillis())))
                }
            }

            val statsArr = root.optJSONArray("listeningStats") ?: JSONArray()
            val importedMonths = buildList {
                for (i in 0 until statsArr.length()) {
                    val mObj = statsArr.optJSONObject(i) ?: continue
                    val monthKey = mObj.optString("monthKey")
                    if (monthKey.isBlank()) continue
                    val songsArr = mObj.optJSONArray("songs") ?: JSONArray()
                    val songs = buildList {
                        for (j in 0 until songsArr.length()) {
                            val sObj = songsArr.optJSONObject(j) ?: continue
                            add(
                                SongListenStat(
                                    trackId = sObj.getString("trackId"),
                                    title = sObj.optString("title"),
                                    artist = sObj.optString("artist"),
                                    artworkUrl = sObj.optString("artworkUrl").takeIf { it.isNotBlank() && it != "null" },
                                    durationMs = sObj.optLong("durationMs", 0L),
                                    playCount = sObj.optInt("playCount", 0),
                                    totalSeconds = sObj.optLong("totalSeconds", 0L),
                                    lastPlayedMs = sObj.optLong("lastPlayedMs", 0L)
                                )
                            )
                        }
                    }
                    add(MonthlyListenStats(monthKey, mObj.optLong("totalSeconds", 0L), songs))
                }
            }
            if (importedMonths.isNotEmpty()) {
                statsRepository.mergeImportedMonths(importedMonths)
            }

            root.optJSONObject("settings")?.let { s ->
                if (s.has("oledDark")) preferencesRepository.setOledDarkTheme(s.getBoolean("oledDark"))
                if (s.has("gapless")) preferencesRepository.setGaplessEnabled(s.getBoolean("gapless"))
                if (s.has("crossfade")) preferencesRepository.setCrossfadeEnabled(s.getBoolean("crossfade"))
                if (s.has("crossfadeDuration")) preferencesRepository.setCrossfadeDurationSeconds(s.getInt("crossfadeDuration"))
                if (s.has("replayGain")) preferencesRepository.setReplayGainEnabled(s.getBoolean("replayGain"))
                if (s.has("wifiOnly")) preferencesRepository.setWifiOnlyDownloads(s.getBoolean("wifiOnly"))
                if (s.has("sponsorBlock")) preferencesRepository.setSponsorBlockEnabled(s.getBoolean("sponsorBlock"))
                if (s.has("autoPick")) preferencesRepository.setAutoPickEnabled(s.getBoolean("autoPick"))
                if (s.has("wrappedEnabled")) preferencesRepository.setWrappedEnabled(s.getBoolean("wrappedEnabled"))
                if (s.has("audioQuality")) {
                    runCatching { AudioQualityPreference.valueOf(s.getString("audioQuality")) }
                        .getOrNull()?.let { preferencesRepository.setAudioQualityPreference(it) }
                }
            }

            BackupResult(true, "Backup restored successfully (${parsedTracks.size} tracks, ${playlistsArr.length()} playlists)")
        }.getOrElse { err ->
            BackupResult(false, "Restore failed: ${err.localizedMessage ?: "Malformed data"}")
        }
    }

    private fun serializeTrack(t: TrackEntity): JSONObject = JSONObject()
        .put("id", t.id)
        .put("title", t.title)
        .put("artist", t.artist)
        .put("album", t.album)
        .put("durationMs", t.durationMs)
        .put("mediaUri", t.mediaUri)
        .put("artworkUri", t.artworkUri ?: JSONObject.NULL)
        .put("sourceType", t.sourceType)
        .put("isFavorite", t.isFavorite)
        .put("playCount", t.playCount)
        .put("lastPlayedTimestamp", t.lastPlayedTimestamp)
        .put("externalId", t.externalId ?: JSONObject.NULL)
        .put("channelId", t.channelId ?: JSONObject.NULL)
        .put("licenseName", t.licenseName ?: JSONObject.NULL)
        .put("licenseUrl", t.licenseUrl ?: JSONObject.NULL)
        .put("attribution", t.attribution ?: JSONObject.NULL)
        .put("canDownload", t.canDownload)
        .put("downloadUrl", t.downloadUrl ?: JSONObject.NULL)

    private fun deserializeTrack(obj: JSONObject): TrackEntity? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val mediaUri = obj.optString("mediaUri").takeIf { it.isNotBlank() } ?: return null
        return TrackEntity.fromDomain(
            Track(
                id = id,
                title = obj.optString("title", "Unknown"),
                artist = obj.optString("artist", "Unknown Artist"),
                album = obj.optString("album"),
                durationMs = obj.optLong("durationMs", 0L),
                mediaUri = Uri.parse(mediaUri),
                artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() && it != "null" }?.let { Uri.parse(it) },
                sourceType = runCatching { AudioSourceType.valueOf(obj.optString("sourceType")) }
                    .getOrDefault(AudioSourceType.ONLINE_STREAM),
                isFavorite = obj.optBoolean("isFavorite", false),
                playCount = obj.optInt("playCount", 0),
                lastPlayedTimestamp = obj.optLong("lastPlayedTimestamp", 0L),
                externalId = obj.optString("externalId").takeIf { it.isNotBlank() && it != "null" },
                channelId = obj.optString("channelId").takeIf { it.isNotBlank() && it != "null" },
                licenseName = obj.optString("licenseName").takeIf { it.isNotBlank() && it != "null" },
                licenseUrl = obj.optString("licenseUrl").takeIf { it.isNotBlank() && it != "null" },
                attribution = obj.optString("attribution").takeIf { it.isNotBlank() && it != "null" },
                canDownload = obj.optBoolean("canDownload", false),
                downloadUrl = obj.optString("downloadUrl").takeIf { it.isNotBlank() && it != "null" },
                audioQuality = AudioQuality()
            )
        )
    }

    companion object {
        const val SCHEMA_VERSION = 1

        fun validateBackupJson(rawJson: String): JSONObject? {
            if (rawJson.isBlank()) return null
            return runCatching {
                val obj = JSONObject(rawJson)
                if (obj.optString("app") != "Melos") return null
                val version = obj.optInt("schemaVersion", -1)
                if (version != SCHEMA_VERSION) return null
                if (!obj.has("tracks") && !obj.has("playlists")) return null
                obj
            }.getOrNull()
        }
    }
}
