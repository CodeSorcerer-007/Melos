package org.melos.music.core.lyrics

import org.melos.music.core.model.LyricLine
import org.melos.music.core.model.Lyrics
import java.util.regex.Pattern

object LrcParser {

    private val TIMESTAMP_PATTERN = Pattern.compile("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\]")

    fun parse(lrcContent: String): Lyrics {
        if (lrcContent.isBlank()) return Lyrics()

        val lines = mutableListOf<LyricLine>()
        val rawLines = lrcContent.lines()

        for (rawLine in rawLines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("[ti:") || trimmed.startsWith("[ar:") ||
                trimmed.startsWith("[al:") || trimmed.startsWith("[by:") ||
                trimmed.startsWith("[offset:")
            ) {
                continue
            }

            val matcher = TIMESTAMP_PATTERN.matcher(trimmed)
            val timestamps = mutableListOf<Long>()

            var lastEnd = 0
            while (matcher.find()) {
                val minutes = matcher.group(1)?.toLongOrNull() ?: 0L
                val seconds = matcher.group(2)?.toLongOrNull() ?: 0L
                val fractionStr = matcher.group(3) ?: "0"
                val fraction = if (fractionStr.length == 2) {
                    fractionStr.toLongOrNull()?.times(10) ?: 0L
                } else {
                    fractionStr.toLongOrNull() ?: 0L
                }

                val totalMs = (minutes * 60 * 1000) + (seconds * 1000) + fraction
                timestamps.add(totalMs)
                lastEnd = matcher.end()
            }

            val lyricText = trimmed.substring(lastEnd).trim()
            if (lyricText.isNotBlank()) {
                for (ts in timestamps) {
                    lines.add(LyricLine(timestampMs = ts, text = lyricText))
                }
            }
        }

        lines.sortBy { it.timestampMs }

        return Lyrics(
            isSynced = lines.isNotEmpty(),
            lines = lines,
            plainText = lines.joinToString("\n") { it.text }
        )
    }
}
