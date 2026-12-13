package org.melos.music.core.common

import java.util.Locale

object AudioFormatUtils {
    fun formatBitrate(bitrateBps: Int): String {
        if (bitrateBps <= 0) return "Unknown"
        val kbps = bitrateBps / 1000
        return "$kbps kbps"
    }

    fun formatSampleRate(sampleRateHz: Int): String {
        if (sampleRateHz <= 0) return "Unknown"
        val khz = sampleRateHz / 1000.0
        return if (khz % 1.0 == 0.0) {
            String.format(Locale.US, "%.0f kHz", khz)
        } else {
            String.format(Locale.US, "%.1f kHz", khz)
        }
    }

    fun formatBitDepth(bitDepth: Int): String {
        return if (bitDepth > 0) "$bitDepth-bit" else "16-bit"
    }

    fun normalizeCodecLabel(rawCodecOrMime: String?): String {
        val raw = rawCodecOrMime?.trim()?.lowercase(Locale.US).orEmpty()
        if (raw.isEmpty()) return "AUDIO"
        return when {
            raw.contains("flac") -> "FLAC"
            raw.contains("alac") -> "ALAC"
            raw.contains("opus") -> "OPUS"
            raw.contains("vorbis") -> "VORBIS"
            raw.contains("mp4a.40.5") -> "HE-AAC"
            raw.contains("mp4a") || raw.contains("aac") -> "AAC"
            raw.contains("mpeg") || raw.contains("mp3") -> "MP3"
            raw.contains("ogg") || raw.contains("oga") -> "OGG"
            raw.contains("wav") -> "WAV"
            raw.contains("webm") -> "WEBM"
            raw.contains("mp4") -> "AAC"
            raw.contains("stream") -> "Stream"
            raw.contains("live") -> "LIVE"
            else -> raw.substringAfter('/').substringBefore(';').uppercase(Locale.US).ifBlank { "AUDIO" }
        }
    }

    fun isHiRes(sampleRateHz: Int, bitDepth: Int): Boolean {
        return sampleRateHz >= 48000 && bitDepth >= 24
    }

    fun isLossless(mimeType: String?, extension: String?): Boolean {
        val ext = extension?.lowercase(Locale.US) ?: ""
        val mime = mimeType?.lowercase(Locale.US) ?: ""
        return ext in listOf("flac", "wav", "alac", "aiff", "dsd") ||
                mime.contains("flac") || mime.contains("wav") || mime.contains("audio/x-wav")
    }
}
