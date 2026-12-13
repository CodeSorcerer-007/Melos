package org.melos.music.core.scanner

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.melos.music.core.common.AudioFormatUtils
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.Track
import java.io.File

class MediaStoreScanner(private val context: Context) {

    suspend fun scanAllAudio(): List<Track> = withContext(Dispatchers.IO) {
        val tracks = mutableListOf<Track>()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        try {
            context.contentResolver.query(
                uri,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val titleRaw = cursor.getString(titleCol)
                    val artistRaw = cursor.getString(artistCol)
                    val albumRaw = cursor.getString(albumCol)
                    val albumId = cursor.getLong(albumIdCol)
                    val duration = cursor.getLong(durationCol)
                    val trackNumber = cursor.getInt(trackCol)
                    val year = cursor.getInt(yearCol)
                    val mimeType = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val size = cursor.getLong(sizeCol)
                    val dateAdded = cursor.getLong(dateAddedCol)

                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val artworkUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )

                    val isLossless = AudioFormatUtils.isLossless(mimeType, null)
                    val normalizedCodec = AudioFormatUtils.normalizeCodecLabel(mimeType)
                    val estimatedBitrate = estimateBitrateBps(size, duration)

                    val quality = AudioQuality(
                        format = normalizedCodec,
                        bitrateBps = estimatedBitrate,
                        sampleRateHz = 0,
                        bitDepth = 16,
                        isLossless = isLossless,
                        isHiRes = false
                    )

                    tracks.add(
                        Track(
                            id = "local_$id",
                            title = if (titleRaw.isNullOrBlank() || titleRaw == "<unknown>") "Track $id" else titleRaw,
                            artist = if (artistRaw.isNullOrBlank() || artistRaw == "<unknown>") "Unknown Artist" else artistRaw,
                            album = if (albumRaw.isNullOrBlank() || albumRaw == "<unknown>") "Unknown Album" else albumRaw,
                            durationMs = duration,
                            mediaUri = contentUri,
                            artworkUri = artworkUri,
                            trackNumber = trackNumber,
                            year = year,
                            mimeType = mimeType,
                            fileSize = size,
                            dateAdded = dateAdded * 1000L,
                            sourceType = AudioSourceType.LOCAL_STORAGE,
                            audioQuality = quality
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("MediaStoreScanner", "Error querying MediaStore: ${e.message}", e)
        }

        tracks
    }

    suspend fun parseSingleUri(uri: Uri): Track? = withContext(Dispatchers.IO) {
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)

            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?: uri.lastPathSegment ?: "Audio Track"
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Unknown Artist"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "Unknown Album"
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "audio/mpeg"
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 320000

            retriever.release()

            val isLossless = AudioFormatUtils.isLossless(mimeType, null)
            Track(
                id = "external_${uri.hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationMs = duration,
                mediaUri = uri,
                sourceType = AudioSourceType.LOCAL_STORAGE,
                audioQuality = AudioQuality(
                    format = AudioFormatUtils.normalizeCodecLabel(mimeType),
                    bitrateBps = bitrate,
                    sampleRateHz = 0,
                    bitDepth = 16,
                    isLossless = isLossless,
                    isHiRes = false
                )
            )
        } catch (e: Exception) {
            Log.e("MediaStoreScanner", "Error parsing URI $uri: ${e.message}")
            null
        }
    }

    companion object {
        internal fun estimateBitrateBps(sizeBytes: Long, durationMs: Long): Int {
            if (sizeBytes <= 0L || durationMs < 100L) return 320_000
            return ((sizeBytes * 8000L) / durationMs).coerceIn(8_000L, Int.MAX_VALUE.toLong()).toInt()
        }
    }
}
