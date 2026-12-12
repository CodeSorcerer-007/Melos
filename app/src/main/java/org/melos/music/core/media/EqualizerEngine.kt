package org.melos.music.core.media

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.melos.music.core.model.EqualizerBand
import org.melos.music.core.model.EqualizerConfig
import org.melos.music.core.repository.UserPreferencesRepository
import kotlin.math.roundToInt

class EqualizerEngine(
    private val context: Context,
    private val preferencesRepository: UserPreferencesRepository? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0
    private var replayGainEnabled: Boolean = true

    private val _config = MutableStateFlow(EqualizerConfig())
    val config: StateFlow<EqualizerConfig> = _config.asStateFlow()

    init {
        preferencesRepository?.let { repo ->
            scope.launch {
                val enabled = repo.equalizerEnabled.first()
                val preset = repo.equalizerPreset.first()
                val bandsJson = repo.equalizerBandsJson.first()
                val bass = repo.bassBoostStrength.first()
                val virt = repo.virtualizerStrength.first()
                val replayGain = repo.isReplayGainEnabled.first()
                replayGainEnabled = replayGain

                val savedGains = parseBandsJson(bandsJson)
                val initialBands = _config.value.bands.mapIndexed { idx, band ->
                    band.copy(gainMilliBels = savedGains.getOrElse(idx) { band.gainMilliBels })
                }
                _config.value = _config.value.copy(
                    isEnabled = enabled,
                    currentPresetName = preset,
                    bands = initialBands,
                    bassBoostStrength = bass,
                    virtualizerStrength = virt
                )
            }
        }
    }

    fun setReplayGainActive(enabled: Boolean) {
        replayGainEnabled = enabled
        runCatching {
            loudnessEnhancer?.apply {
                this.enabled = enabled || _config.value.isEnabled
                setTargetGain(if (enabled) 250 else 0)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun bindAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0 || audioSessionId == currentSessionId) return
        release()
        currentSessionId = audioSessionId

        try {
            val savedConfig = _config.value
            val eq = Equalizer(0, audioSessionId)
            eq.enabled = savedConfig.isEnabled

            val numBands = eq.numberOfBands.toInt()
            val minBandLevel = eq.bandLevelRange[0].toInt()
            val maxBandLevel = eq.bandLevelRange[1].toInt()

            val bands = (0 until numBands).map { bandIndex ->
                val centerFreq = eq.getCenterFreq(bandIndex.toShort()) / 1000
                val desiredGain = savedConfig.bands.getOrNull(bandIndex)?.gainMilliBels
                    ?.coerceIn(minBandLevel, maxBandLevel)
                    ?: eq.getBandLevel(bandIndex.toShort()).toInt()
                if (savedConfig.isEnabled) {
                    eq.setBandLevel(bandIndex.toShort(), desiredGain.toShort())
                }
                EqualizerBand(
                    index = bandIndex,
                    centerFrequencyHz = centerFreq,
                    gainMilliBels = desiredGain,
                    minGainMilliBels = minBandLevel,
                    maxGainMilliBels = maxBandLevel
                )
            }
            equalizer = eq

            val bb = BassBoost(0, audioSessionId)
            if (bb.strengthSupported) {
                bb.setStrength(savedConfig.bassBoostStrength.coerceIn(0, 1000).toShort())
                bb.enabled = savedConfig.isEnabled
            }
            bassBoost = bb

            val virt = Virtualizer(0, audioSessionId)
            if (virt.strengthSupported) {
                virt.setStrength(savedConfig.virtualizerStrength.coerceIn(0, 1000).toShort())
                virt.enabled = savedConfig.isEnabled
            }
            virtualizer = virt

            val le = LoudnessEnhancer(audioSessionId)
            le.enabled = replayGainEnabled || savedConfig.isEnabled
            le.setTargetGain(if (replayGainEnabled) 250 else 0)
            loudnessEnhancer = le

            _config.value = savedConfig.copy(bands = bands)
            Log.d(TAG, "Equalizer bound to session $audioSessionId with $numBands bands")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize hardware equalizer: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    fun setEnabled(enabled: Boolean) {
        try {
            equalizer?.enabled = enabled
            bassBoost?.enabled = enabled
            virtualizer?.enabled = enabled
            loudnessEnhancer?.enabled = enabled || replayGainEnabled
            _config.value = _config.value.copy(isEnabled = enabled)
            persistState()
        } catch (e: Exception) {
            Log.e(TAG, "Error toggling equalizer: ${e.message}")
        }
    }

    fun setBandGain(bandIndex: Int, gainMilliBels: Int) {
        try {
            val targetBand = _config.value.bands.getOrNull(bandIndex)
            val clamped = if (targetBand != null) {
                gainMilliBels.coerceIn(targetBand.minGainMilliBels, targetBand.maxGainMilliBels)
            } else {
                gainMilliBels
            }
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
            val updatedBands = _config.value.bands.map { band ->
                if (band.index == bandIndex) band.copy(gainMilliBels = clamped) else band
            }
            _config.value = _config.value.copy(bands = updatedBands, currentPresetName = "Custom")
            persistState()
        } catch (e: Exception) {
            Log.e(TAG, "Error setting band gain: ${e.message}")
        }
    }

    fun setBassBoost(strength: Int) {
        try {
            val clamped = strength.coerceIn(0, 1000)
            bassBoost?.setStrength(clamped.toShort())
            _config.value = _config.value.copy(bassBoostStrength = clamped)
            persistState()
        } catch (e: Exception) {
            Log.e(TAG, "Error setting bass boost: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    fun setVirtualizer(strength: Int) {
        try {
            val clamped = strength.coerceIn(0, 1000)
            virtualizer?.setStrength(clamped.toShort())
            _config.value = _config.value.copy(virtualizerStrength = clamped)
            persistState()
        } catch (e: Exception) {
            Log.e(TAG, "Error setting virtualizer: ${e.message}")
        }
    }

    fun applyPreset(presetName: String) {
        val currentBands = _config.value.bands
        if (currentBands.isEmpty()) return
        val count = currentBands.size

        val updatedBands = currentBands.mapIndexed { index, band ->
            val pos = if (count > 1) index.toFloat() / (count - 1).toFloat() else 0f
            val dbGain = presetDbForPosition(presetName, pos)
            val milliBels = (dbGain * 100f).roundToInt()
                .coerceIn(band.minGainMilliBels, band.maxGainMilliBels)
            runCatching { equalizer?.setBandLevel(band.index.toShort(), milliBels.toShort()) }
            band.copy(gainMilliBels = milliBels)
        }

        _config.value = _config.value.copy(
            bands = updatedBands,
            currentPresetName = presetName
        )
        persistState()
    }

    private fun presetDbForPosition(presetName: String, pos: Float): Float {
        return when (presetName.lowercase()) {
            "flat", "balanced" -> 0f
            "bass boost" -> when {
                pos < 0.33f -> 8f
                pos < 0.66f -> 3f
                else -> -2f
            }
            "treble" -> when {
                pos < 0.33f -> -2f
                pos < 0.66f -> 2f
                else -> 8f
            }
            "vocal" -> when {
                pos < 0.2f -> 2f
                pos < 0.5f -> 6f
                pos < 0.8f -> 4f
                else -> 1f
            }
            "rock" -> when {
                pos < 0.25f -> 7f
                pos < 0.5f -> 2f
                pos < 0.75f -> 4f
                else -> 6f
            }
            "pop" -> when {
                pos < 0.3f -> 3f
                pos < 0.7f -> 5f
                else -> 2f
            }
            "electronic" -> when {
                pos < 0.3f -> 8f
                pos < 0.6f -> 1f
                else -> 7f
            }
            "classical" -> when {
                pos < 0.25f -> 3f
                pos < 0.6f -> -2f
                else -> 3f
            }
            "jazz" -> when {
                pos < 0.35f -> 3f
                pos < 0.7f -> 1f
                else -> 3f
            }
            else -> 0f
        }
    }

    private fun persistState() {
        val repo = preferencesRepository ?: return
        val snapshot = _config.value
        val json = JSONArray().apply {
            snapshot.bands.forEach { put(it.gainMilliBels) }
        }.toString()
        scope.launch {
            repo.saveEqualizerState(
                enabled = snapshot.isEnabled,
                presetName = snapshot.currentPresetName,
                bandsJson = json,
                bassBoost = snapshot.bassBoostStrength,
                virtualizer = snapshot.virtualizerStrength
            )
        }
    }

    private fun parseBandsJson(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optInt(idx, 0) }
        }.getOrDefault(emptyList())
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
        val AVAILABLE_PRESETS = listOf(
            "Flat",
            "Bass Boost",
            "Treble",
            "Vocal",
            "Rock",
            "Pop",
            "Electronic",
            "Classical",
            "Jazz"
        )
    }
}
