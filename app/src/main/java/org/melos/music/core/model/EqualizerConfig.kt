package org.melos.music.core.model

data class EqualizerBand(
    val index: Int,
    val centerFrequencyHz: Int,
    val gainMilliBels: Int = 0, // -1500 to +1500 mB (-15dB to +15dB)
    val minGainMilliBels: Int = -1500,
    val maxGainMilliBels: Int = 1500
) {
    val displayFrequency: String
        get() = if (centerFrequencyHz >= 1000) {
            "${centerFrequencyHz / 1000} kHz"
        } else {
            "$centerFrequencyHz Hz"
        }

    val gainDecibels: Float
        get() = gainMilliBels / 100f
}

data class EqualizerConfig(
    val isEnabled: Boolean = false,
    val currentPresetName: String = "Flat",
    val bands: List<EqualizerBand> = defaultBands(),
    val bassBoostStrength: Int = 0, // 0 to 1000
    val virtualizerStrength: Int = 0, // 0 to 1000
    val balance: Float = 0f, // -1.0f (left) to 1.0f (right)
    val isMono: Boolean = false
) {
    companion object {
        fun defaultBands(): List<EqualizerBand> = listOf(
            EqualizerBand(0, 60, 0),
            EqualizerBand(1, 230, 0),
            EqualizerBand(2, 910, 0),
            EqualizerBand(3, 3600, 0),
            EqualizerBand(4, 14000, 0)
        )
    }
}
