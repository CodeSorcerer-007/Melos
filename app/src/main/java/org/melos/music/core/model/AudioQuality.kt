package org.melos.music.core.model

data class AudioQuality(
    val format: String = "MP3",
    val bitrateBps: Int = 320000,
    val sampleRateHz: Int = 44100,
    val bitDepth: Int = 16,
    val channelCount: Int = 2,
    val isLossless: Boolean = false,
    val isHiRes: Boolean = false
) {
    val summary: String
        get() = buildString {
            append(format.uppercase())
            if (isHiRes) {
                append(" • Hi-Res")
            } else if (isLossless) {
                append(" • Lossless")
            }
            if (sampleRateHz > 0) {
                append(" • ${sampleRateHz / 1000.0} kHz")
            }
            if (bitDepth > 0) {
                append(" • $bitDepth-bit")
            }
        }
}
