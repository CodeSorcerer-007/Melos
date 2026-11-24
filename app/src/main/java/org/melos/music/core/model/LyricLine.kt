package org.melos.music.core.model

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class Lyrics(
    val isSynced: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
    val plainText: String = "",
    val source: String = "Embedded"
)
