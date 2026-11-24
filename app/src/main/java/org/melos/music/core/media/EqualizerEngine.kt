package org.melos.music.core.media

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.melos.music.core.model.EqualizerBand
import org.melos.music.core.model.EqualizerConfig

class EqualizerEngine(private val context: Context) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0

    private val _config = MutableStateFlow(EqualizerConfig())
    val config: StateFlow<EqualizerConfig> = _config.asStateFlow()

    fun bindAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId

        try {
            val eq = Equalizer(0, audioSessionId)
            eq.enabled = _config.value.isEnabled

            val numBands = eq.numberOfBands.toInt()
            val minBandLevel = eq.bandLevelRange[0].toInt()
            val maxBandLevel = eq.bandLevelRange[1].toInt()

            val bands = (0 until numBands).map { bandIndex ->
                val centerFreq = eq.getCenterFreq(bandIndex.toShort()) / 1000 // Convert mHz to Hz
                val currentLevel = eq.getBandLevel(bandIndex.toShort()).toInt()
                EqualizerBand(
                    index = bandIndex,
                    centerFrequencyHz = centerFreq,
                    gainMilliBels = currentLevel,
                    minGainMilliBels = minBandLevel,
                    maxGainMilliBels = maxBandLevel
                )
            }

            equalizer = eq

            val bb = BassBoost(0, audioSessionId)
            if (bb.strengthSupported) {
                bb.setStrength(_config.value.bassBoostStrength.toShort())
                bb.enabled = _config.value.isEnabled
            }
            bassBoost = bb

            val virt = Virtualizer(0, audioSessionId)
            if (virt.strengthSupported) {
                virt.setStrength(_config.value.virtualizerStrength.toShort())
                virt.enabled = _config.value.isEnabled
            }
            virtualizer = virt

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.KITKAT) {
                val le = LoudnessEnhancer(audioSessionId)
                le.enabled = _config.value.isEnabled
                loudnessEnhancer = le
            }

            _config.value = _config.value.copy(bands = bands)
            Log.d(TAG, "Equalizer bound successfully to session $audioSessionId with $numBands bands")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize hardware equalizer: ${e.message}")
        }
    }

    fun setEnabled(enabled: Boolean) {
        try {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
            virtualizer?.enabled = enabled
            loudnessEnhancer?.enabled = enabled
            _config.value = _config.value.copy(isEnabled = enabled)
        } catch (e: Exception) {
            Log.e(TAG, "Error toggling equalizer: ${e.message}")
        }
    }

    fun setBandGain(bandIndex: Int, gainMilliBels: Int) {
        try {
            equalizer?.setBandLevel(bandIndex.toShort(), gainMilliBels.toShort())
            val updatedBands = _config.value.bands.map { band ->
                if (band.index == bandIndex) band.copy(gainMilliBels = gainMilliBels) else band
            }
            _config.value = _config.value.copy(bands = updatedBands, currentPresetName = "Custom")
        } catch (e: Exception) {
            Log.e(TAG, "Error setting band gain: ${e.message}")
        }
    }

    fun setBassBoost(strength: Int) {
        try {
            bassBoost?.setStrength(strength.coerceIn(0, 1000).toShort())
            _config.value = _config.value.copy(bassBoostStrength = strength)
        } catch (e: Exception) {
            Log.e(TAG, "Error setting bass boost: ${e.message}")
        }
    }

    fun setVirtualizer(strength: Int) {
        try {
            virtualizer?.setStrength(strength.coerceIn(0, 1000).toShort())
            _config.value = _config.value.copy(virtualizerStrength = strength)
        } catch (e: Exception) {
            Log.e(TAG, "Error setting virtualizer: ${e.message}")
        }
    }

    fun applyPreset(presetName: String) {
        val bands = _config.value.bands.toMutableList()
        val gains = when (presetName.lowercase()) {
            "bass boost" -> listOf(600, 400, 0, 0, 0)
            "treble" -> listOf(-200, 0, 200, 400, 600)
            "vocal" -> listOf(-300, 200, 500, 300, -200)
            "rock" -> listOf(400, 200, -100, 200, 400)
            "classical" -> listOf(300, 100, -200, 200, 300)
            "jazz" -> listOf(200, 100, 100, 200, 200)
            else -> listOf(0, 0, 0, 0, 0) // Flat
        }

        bands.forEachIndexed { index, band ->
            val targetGain = gains.getOrElse(index) { 0 }
            setBandGain(band.index, targetGain)
        }

        _config.value = _config.value.copy(currentPresetName = presetName)
    }

    fun release() {
        try {
            equalizer?.release()
            bassBoost?.release()
            virtualizer?.release()
            loudnessEnhancer?.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error releasing audio effects: ${e.message}")
        } finally {
            equalizer = null
            bassBoost = null
            virtualizer = null
            loudnessEnhancer = null
            currentSessionId = 0
        }
    }

    companion object {
        private const val TAG = "MelosEqualizer"
    }
}
