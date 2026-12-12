package org.melos.music.core.playlist

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.Track
import org.melos.music.core.online.TrackMetadataFormatter
import java.util.Base64

/**
 * Encodes and decodes compact shareable playlist codes ("melos://playlist/<base64url>").
 */
object PlaylistShareCodec {

    private const val PREFIX = "melos://playlist/"

    data class DecodedPlaylist(
        val name: String,
        val description: String,
        val artworkUri: String?,
        val tracks: List<Track>
    )

    fun encode(playlist: Playlist, tracks: List<Track>): String {
        val json = JSONObject()
            .put("v", 1)
            .put("name", playlist.name)
            .put("description", playlist.description)
            .apply {
                if (!playlist.artworkUri.isNullOrBlank()) put("artwork", playlist.artworkUri)
            }
        val array = JSONArray()
        for (track in tracks) {
            if (track.sourceType == AudioSourceType.LOCAL_STORAGE) continue
            array.put(
                JSONObject()
                    .put("id", track.id)
                    .put("externalId", track.externalId ?: "")
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("durationMs", track.durationMs)
                    .put("mediaUri", track.mediaUri.toString())
                    .put("artworkUri", track.artworkUri?.toString() ?: "")
                    .put("sourceType", track.sourceType.name)
            )
        }
        json.put("tracks", array)
        return encodeJsonString(json.toString())
    }

    internal fun encodeJsonString(rawJson: String): String {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        val b64 = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return "$PREFIX$b64"
    }

    internal fun decodeRawJson(rawInput: String): JSONObject? {
        val payload = rawInput.trim().removePrefix(PREFIX)
        if (payload.isEmpty()) return null
        return runCatching {
            val decodedBytes = Base64.getUrlDecoder().decode(payload)
            JSONObject(String(decodedBytes, Charsets.UTF_8))
        }.getOrNull()
    }

    fun decode(rawInput: String, uriParser: (String) -> Uri = { Uri.parse(it) }): DecodedPlaylist? {
        val json = decodeRawJson(rawInput) ?: return null
        return runCatching {
            val name = json.optString("name").trim().ifEmpty { return null }
            val description = json.optString("description").trim()
            val artwork = json.optString("artwork").takeIf { it.isNotBlank() }
            val arr = json.optJSONArray("tracks") ?: JSONArray()
            val tracks = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val extId = obj.optString("externalId").takeIf { it.isNotBlank() }
                    val title = obj.optString("title").trim()
                    val artist = obj.optString("artist").trim()
                    if (title.isEmpty()) continue
                    if (extId != null) {
                        add(
                            TrackMetadataFormatter.buildOnlineTrack(
                                videoId = extId,
                                title = title,
                                artist = artist,
                                album = obj.optString("album"),
                                durationMs = obj.optLong("durationMs", 0L),
                                artworkUrl = obj.optString("artworkUri").takeIf { it.isNotBlank() }
                            )
                        )
                    } else {
                        val uriStr = obj.optString("mediaUri").takeIf { it.isNotBlank() } ?: continue
                        val source = runCatching { AudioSourceType.valueOf(obj.optString("sourceType")) }
                            .getOrDefault(AudioSourceType.PUBLIC_DOMAIN)
                        add(
                            Track(
                                id = obj.optString("id").ifBlank { "shared_${uriStr.hashCode()}" },
                                title = title,
                                artist = artist.ifBlank { "Unknown Artist" },
                                album = obj.optString("album"),
                                durationMs = obj.optLong("durationMs", 0L),
                                mediaUri = uriParser(uriStr),
                                artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() }?.let(uriParser),
                                sourceType = source
                            )
                        )
                    }
                }
            }
            DecodedPlaylist(name, description, artwork, tracks)
        }.getOrNull()
    }
}
