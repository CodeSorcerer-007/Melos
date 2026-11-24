package org.melos.music.ui.screens.equalizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.melos.music.core.model.EqualizerBand
import org.melos.music.core.model.EqualizerConfig
import org.melos.music.ui.theme.HelveticaFontFamily
import org.melos.music.ui.theme.MelosCyan
import org.melos.music.ui.theme.MelosDarkSurfaceCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    config: EqualizerConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onBandGainChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onPresetSelect: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = listOf("Flat", "Bass Boost", "Treble", "Vocal", "Rock", "Classical", "Jazz")

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "Parametric Equalizer",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = HelveticaFontFamily,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Switch(
                    checked = config.isEnabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MelosCyan,
                        checkedTrackColor = MelosCyan.copy(alpha = 0.3f)
                    )
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Presets
            Text(
                text = "PRESETS",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { preset ->
                    val isSelected = config.currentPresetName.equals(preset, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onPresetSelect(preset) },
                        label = {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = HelveticaFontFamily
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MelosCyan.copy(alpha = 0.2f),
                            selectedLabelColor = MelosCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Equalizer Bands
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MelosDarkSurfaceCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "FREQUENCY BANDS (dB)",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = HelveticaFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    config.bands.forEach { band ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = band.displayFrequency,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(0.25f)
                            )

                            Slider(
                                value = band.gainMilliBels.toFloat(),
                                onValueChange = { onBandGainChange(band.index, it.toInt()) },
                                valueRange = band.minGainMilliBels.toFloat()..band.maxGainMilliBels.toFloat(),
                                colors = SliderDefaults.colors(
                                    thumbColor = MelosCyan,
                                    activeTrackColor = MelosCyan
                                ),
                                enabled = config.isEnabled,
                                modifier = Modifier.weight(0.6f)
                            )

                            val dbFormatted = String.format("%.1f dB", band.gainDecibels)
                            Text(
                                text = dbFormatted,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = HelveticaFontFamily,
                                color = if (band.gainMilliBels != 0) MelosCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.2f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Audio Enhancements (Bass Boost & Virtualizer)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MelosDarkSurfaceCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "DSP ENHANCEMENTS",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = HelveticaFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Bass Boost
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bass Boost",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = HelveticaFontFamily,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(0.3f)
                        )
                        Slider(
                            value = config.bassBoostStrength.toFloat(),
                            onValueChange = { onBassBoostChange(it.toInt()) },
                            valueRange = 0f..1000f,
                            colors = SliderDefaults.colors(
                                thumbColor = MelosCyan,
                                activeTrackColor = MelosCyan
                            ),
                            enabled = config.isEnabled,
                            modifier = Modifier.weight(0.6f)
                        )
                        Text(
                            text = "${config.bassBoostStrength / 10}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = HelveticaFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(0.15f)
                        )
                    }

                    // Virtualizer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Virtualizer",
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = HelveticaFontFamily,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(0.3f)
                        )
                        Slider(
                            value = config.virtualizerStrength.toFloat(),
                            onValueChange = { onVirtualizerChange(it.toInt()) },
                            valueRange = 0f..1000f,
                            colors = SliderDefaults.colors(
                                thumbColor = MelosCyan,
                                activeTrackColor = MelosCyan
                            ),
                            enabled = config.isEnabled,
                            modifier = Modifier.weight(0.6f)
                        )
                        Text(
                            text = "${config.virtualizerStrength / 10}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = HelveticaFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(0.15f)
                        )
                    }
                }
            }
        }
    }
}
