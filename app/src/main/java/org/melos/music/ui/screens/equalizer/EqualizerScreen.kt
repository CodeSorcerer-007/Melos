package org.melos.music.ui.screens.equalizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.melos.music.R
import org.melos.music.core.media.EqualizerEngine
import org.melos.music.core.model.EqualizerConfig
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    config: EqualizerConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandGainChanged: (Int, Int) -> Unit,
    onBassBoostChanged: (Int) -> Unit,
    onVirtualizerChanged: (Int) -> Unit,
    onBack: () -> Unit
) {
    val presets = EqualizerEngine.AVAILABLE_PRESETS

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.player_equalizer)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Switch(
                        checked = config.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .semantics { contentDescription = "Enable Equalizer" }
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text(
                    text = "Presets",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(presets) { preset ->
                        val presetLabel = when (preset) {
                            "Flat" -> stringResource(R.string.preset_flat)
                            "Bass Boost" -> stringResource(R.string.preset_bass_boost)
                            "Treble" -> stringResource(R.string.preset_treble)
                            "Vocal" -> stringResource(R.string.preset_vocal)
                            "Rock" -> stringResource(R.string.preset_rock)
                            "Classical" -> stringResource(R.string.preset_classical)
                            "Jazz" -> stringResource(R.string.preset_jazz)
                            else -> preset
                        }
                        FilterChip(
                            selected = config.currentPresetName.equals(preset, ignoreCase = true),
                            onClick = { onSelectPreset(preset) },
                            enabled = config.isEnabled,
                            label = { Text(presetLabel) }
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (config.bands.isEmpty()) {
                                "Frequency Bands (Start playback to initialize audio session)"
                            } else {
                                "Frequency Bands (${config.bands.size}-Band)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )

                        config.bands.forEach { band ->
                            val freqLabel = if (band.centerFrequencyHz >= 1000) {
                                "${band.centerFrequencyHz / 1000} kHz"
                            } else {
                                "${band.centerFrequencyHz} Hz"
                            }
                            val dbVal = band.gainMilliBels / 100f
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(freqLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${if (dbVal >= 0) "+" else ""}${String.format(Locale.US, "%.1f", dbVal)} dB",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                val minGain = band.minGainMilliBels.toFloat()
                                val maxGain = band.maxGainMilliBels.toFloat().coerceAtLeast(minGain + 100f)
                                Slider(
                                    value = band.gainMilliBels.toFloat().coerceIn(minGain, maxGain),
                                    onValueChange = { onBandGainChanged(band.index, it.toInt()) },
                                    valueRange = minGain..maxGain,
                                    enabled = config.isEnabled,
                                    colors = SliderDefaults.colors(
                                        thumbColor = MaterialTheme.colorScheme.primary,
                                        activeTrackColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Hardware Effects", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Bass Boost")
                            Text("${config.bassBoostStrength / 10}%", color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = config.bassBoostStrength.toFloat(),
                            onValueChange = { onBassBoostChanged(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = config.isEnabled
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Surround Virtualizer")
                            Text("${config.virtualizerStrength / 10}%", color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = config.virtualizerStrength.toFloat(),
                            onValueChange = { onVirtualizerChanged(it.toInt()) },
                            valueRange = 0f..1000f,
                            enabled = config.isEnabled
                        )
                    }
                }
            }
        }
    }
}
