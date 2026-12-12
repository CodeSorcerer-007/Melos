package org.melos.music.core.lyrics

/**
 * Cleans track titles and artist names and generates fallback query pairs for lyrics providers.
 */
object LyricsQueryBuilder {

    data class QueryVariant(
        val artist: String,
        val title: String,
        val album: String = "",
        val durationMs: Long = 0L
    )

    private val noisePattern = Regex(
        """\s*[\(\[【][^)\]】]*(?:official|video|audio|lyric|lyrics|visuali[sz]er|music video|radio edit|album version|single version|\bmv\b|\bhd\b|\bhq\b|4k|1080p|remaster(?:ed)?|explicit|clean|karaoke|feat\.?|ft\.?|featuring|prod\.?)[^)\]】]*[\)\]】]""",
        RegexOption.IGNORE_CASE
    )
    private val remasterSuffix = Regex(
        """\s+[-–]\s+(?:\d{4}\s+)?remaster(?:ed)?(?:\s+\d{4})?\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingFeat = Regex(
        """\s+(?:feat\.?|ft\.?|featuring)\s+.*$""",
        RegexOption.IGNORE_CASE
    )
    private val trailingKeyword = Regex(
        """\s+(?:lyrics?|karaoke)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val dashSeparator = Regex("""\s+[-–—]\s+""")

    private val diacriticFold = mapOf(
        "àáâãäåāăą" to "a",
        "çćĉċč" to "c",
        "ďđ" to "d",
        "èéêëēĕėęě" to "e",
        "ĝğġģ" to "g",
        "ìíîïĩīĭįı" to "i",
        "ķ" to "k",
        "ĺļľŀł" to "l",
        "ñńņňŉ" to "n",
        "òóôõöøōŏő" to "o",
        "ŕŗř" to "r",
        "śŝşš" to "s",
        "ţťŧ" to "t",
        "ùúûüũūŭůűų" to "u",
        "ŵ" to "w",
        "ýÿŷ" to "y",
        "źżž" to "z",
        "ß" to "ss",
        "æ" to "ae",
        "œ" to "oe"
    )

    fun cleanTitle(input: String): String {
        var text = input.trim()
        val pipeIdx = text.indexOf(" | ")
        if (pipeIdx > 0) text = text.substring(0, pipeIdx)
        text = text.replace(noisePattern, "")
        text = text.replace(remasterSuffix, "")
        text = text.replace(trailingFeat, "")
        val stripped = text.replace(trailingKeyword, "").trim()
        if (stripped.isNotEmpty()) text = stripped
        text = text.replace(Regex("\\s+"), " ").trim()
        return text.ifEmpty { input.trim() }
    }

    fun cleanArtist(input: String): String {
        var artist = input.split(",").firstOrNull()?.trim().orEmpty()
        artist = artist.replace(Regex("""\s*-\s*topic\s*$""", RegexOption.IGNORE_CASE), "")
        artist = artist.replace(Regex("""\s*vevo\s*$""", RegexOption.IGNORE_CASE), "")
        artist = artist.replace(trailingFeat, "")
        return artist.trim()
    }

    fun foldDiacritics(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input.lowercase()) {
            var replacement = ch.toString()
            for ((chars, ascii) in diacriticFold) {
                if (ch in chars) {
                    replacement = ascii
                    break
                }
            }
            sb.append(replacement)
        }
        return sb.toString()
    }

    fun buildSlug(input: String, spaceReplacement: String = "-", allowUnderscore: Boolean = false): String {
        var slug = foldDiacritics(input).trim().replace(Regex("\\s+"), spaceReplacement)
        val allowedRegex = if (allowUnderscore) Regex("[^a-z0-9_'-]") else Regex("[^a-z0-9-]")
        slug = slug.replace(allowedRegex, "")
        val multi = Regex("${Regex.escape(spaceReplacement)}+")
        slug = slug.replace(multi, spaceReplacement)
        return slug.trim(spaceReplacement.first(), '-', '_')
    }

    fun buildVariants(
        artist: String,
        title: String,
        album: String = "",
        durationMs: Long = 0L,
        maxVariants: Int = 4
    ): List<QueryVariant> {
        val cleanedArtist = cleanArtist(artist)
        val cleanedTitle = cleanTitle(title)
        val seen = linkedSetOf<String>()
        val result = mutableListOf<QueryVariant>()

        fun add(a: String, t: String) {
            val ta = a.trim()
            val tt = t.trim()
            if (ta.isEmpty() || tt.isEmpty()) return
            val key = "${foldDiacritics(ta)}|${foldDiacritics(tt)}"
            if (seen.add(key)) {
                result += QueryVariant(ta, tt, album, durationMs)
            }
        }

        val parts = cleanedTitle.split(dashSeparator)
        if (parts.size >= 2) {
            val left = parts.first().trim()
            val right = parts.drop(1).joinToString(" - ").trim()
            if (foldDiacritics(left) == foldDiacritics(cleanedArtist)) {
                add(cleanedArtist, right)
            }
            add(cleanedArtist, cleanedTitle)
            add(left, right)
            add(right, left)
        } else {
            add(cleanedArtist, cleanedTitle)
        }
        return result.take(maxVariants)
    }
}
