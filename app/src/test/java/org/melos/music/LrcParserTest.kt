package org.melos.music

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.melos.music.core.lyrics.LrcParser

class LrcParserTest {

    @Test
    fun parse_emptyString_returnsEmptyLyrics() {
        val result = LrcParser.parse("")
        assertThat(result.isSynced).isFalse()
        assertThat(result.lines).isEmpty()
    }

    @Test
    fun parse_validLrcString_returnsChronologicalLines() {
        val lrc = """
            [ti:Symphony No. 5]
            [ar:Ludwig van Beethoven]
            [00:01.20]First motif starts
            [00:05.50]Orchestra joins
            [00:12.80]Full crescendo
        """.trimIndent()

        val lyrics = LrcParser.parse(lrc)
        assertThat(lyrics.isSynced).isTrue()
        assertThat(lyrics.lines).hasSize(3)

        assertThat(lyrics.lines[0].timestampMs).isEqualTo(1200L)
        assertThat(lyrics.lines[0].text).isEqualTo("First motif starts")

        assertThat(lyrics.lines[1].timestampMs).isEqualTo(5500L)
        assertThat(lyrics.lines[1].text).isEqualTo("Orchestra joins")

        assertThat(lyrics.lines[2].timestampMs).isEqualTo(12800L)
        assertThat(lyrics.lines[2].text).isEqualTo("Full crescendo")
    }

    @Test
    fun parse_outOfOrderTimestamps_areSortedChronologically() {
        val lrc = """
            [00:10.00]Second line
            [00:02.00]First line
        """.trimIndent()

        val lyrics = LrcParser.parse(lrc)
        assertThat(lyrics.lines[0].text).isEqualTo("First line")
        assertThat(lyrics.lines[1].text).isEqualTo("Second line")
    }
}
