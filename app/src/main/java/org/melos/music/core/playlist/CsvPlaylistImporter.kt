package org.melos.music.core.playlist

import kotlinx.coroutines.delay
import org.melos.music.core.model.Playlist
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.repository.PlaylistRepository

data class CsvSongEntry(
    val index: Int,
    val title: String,
    val artist: String
)

data class CsvImportResult(
    val playlist: Playlist,
    val matchedCount: Int,
    val totalCount: Int
)

/**
 * Parses Spotify / Exportify style CSV files and resolves tracks via InnerTube search.
 */
object CsvPlaylistImporter {

    fun parseCsvRows(rawCsv: String): List<List<String>> {
        val input = rawCsv.removePrefix("\uFEFF")
        if (input.isBlank()) return emptyList()

        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < input.length) {
            val ch = input[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow += field.toString()
                        field.clear()
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        currentRow += field.toString()
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow += field.toString()
                        field.clear()
                        if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
        }
        return rows
    }

    fun extractSongEntries(rawCsv: String): List<CsvSongEntry> {
        val records = parseCsvRows(rawCsv)
        if (records.size < 2) return emptyList()

        val headers = records.first().map { it.trim().lowercase() }
        fun isNameColumn(header: String): Boolean =
            !header.contains("id") &&
                !header.contains("uri") &&
                !header.contains("url") &&
                !header.contains("genre") &&
                !header.contains("album")

        val songCol = headers.indexOfFirst { h ->
            (h.contains("song") || h.contains("track") || h == "title") && isNameColumn(h)
        }
        val artistCol = headers.indexOfFirst { h ->
            h.contains("artist") && isNameColumn(h)
        }
        if (songCol == -1 || artistCol == -1) return emptyList()

        return records.drop(1).mapIndexedNotNull { idx, row ->
            val title = row.getOrNull(songCol)?.trim().orEmpty()
            val artist = row.getOrNull(artistCol)?.trim().orEmpty()
            if (title.isEmpty()) null else CsvSongEntry(idx, title, artist)
        }
    }

    suspend fun importIntoPlaylist(
        playlistName: String,
        rawCsv: String,
        innerTubeClient: InnerTubeClient,
        playlistRepository: PlaylistRepository,
        onProgress: (processed: Int, total: Int) -> Unit
    ): CsvImportResult? {
        val entries = extractSongEntries(rawCsv)
        if (entries.isEmpty()) return null

        val matchedTracks = mutableListOf<Track>()
        var processed = 0
        val total = entries.size

        for (entry in entries) {
            val match = innerTubeClient.searchSongMatch(entry.title, entry.artist)
            if (match != null) {
                matchedTracks += match
            }
            processed++
            onProgress(processed, total)
            if (processed % 10 == 0) {
                delay(150L)
            }
        }

        val playlist = playlistRepository.createPlaylist(
            name = playlistName,
            description = "Imported from CSV (${matchedTracks.size}/$total tracks matched)",
            artworkUri = matchedTracks.firstOrNull()?.artworkUri?.toString(),
            sourceType = PlaylistSourceType.SPOTIFY_CSV_IMPORTED
        )
        playlistRepository.addTracksToPlaylist(playlist.id, matchedTracks)
        return CsvImportResult(
            playlist = playlist.copy(trackCount = matchedTracks.size),
            matchedCount = matchedTracks.size,
            totalCount = total
        )
    }
}
