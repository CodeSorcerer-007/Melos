package org.melos.music.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.melos.music.ui.theme.HelveticaFontFamily
import org.melos.music.ui.theme.MelosCyan
import org.melos.music.ui.theme.MelosDarkSurfaceCard

@Composable
fun SettingsScreen(
    isOledDark: Boolean,
    isGapless: Boolean,
    isCrossfade: Boolean,
    crossfadeDuration: Int,
    isReplayGain: Boolean,
    onToggleOledDark: (Boolean) -> Unit,
    onToggleGapless: (Boolean) -> Unit,
    onToggleCrossfade: (Boolean) -> Unit,
    onCrossfadeDurationChange: (Int) -> Unit,
    onToggleReplayGain: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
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
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineLarge,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Appearance Section
            Text(
                text = "APPEARANCE",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MelosDarkSurfaceCard)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "True Black OLED Theme",
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = HelveticaFontFamily,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Maximizes battery efficiency on OLED displays",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = HelveticaFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Switch(
                        checked = isOledDark,
                        onCheckedChange = onToggleOledDark,
                        colors = SwitchDefaults.colors(checkedThumbColor = MelosCyan)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Audio Playback Section
            Text(
                text = "AUDIO ENGINE",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MelosDarkSurfaceCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Gapless Playback
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Gapless Playback",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Eliminates silence between consecutive album tracks",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isGapless,
                            onCheckedChange = onToggleGapless,
                            colors = SwitchDefaults.colors(checkedThumbColor = MelosCyan)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // ReplayGain
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ReplayGain Loudness Normalization",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Equalizes track volume without dynamic compression",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isReplayGain,
                            onCheckedChange = onToggleReplayGain,
                            colors = SwitchDefaults.colors(checkedThumbColor = MelosCyan)
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Crossfade
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Crossfade",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Smoothly blends outgoing and incoming tracks",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = HelveticaFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isCrossfade,
                            onCheckedChange = onToggleCrossfade,
                            colors = SwitchDefaults.colors(checkedThumbColor = MelosCyan)
                        )
                    }

                    if (isCrossfade) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Slider(
                                value = crossfadeDuration.toFloat(),
                                onValueChange = { onCrossfadeDurationChange(it.toInt()) },
                                valueRange = 1f..10f,
                                colors = SliderDefaults.colors(thumbColor = MelosCyan, activeTrackColor = MelosCyan),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${crossfadeDuration}s",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = HelveticaFontFamily,
                                color = MelosCyan,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Open Source & About Section
            Text(
                text = "ABOUT MELOS",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MelosDarkSurfaceCard)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Melos v1.0.0",
                        style = MaterialTheme.typography.titleLarge,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MelosCyan
                    )
                    Text(
                        text = "Licensed under Apache-2.0. Completely free & open source without paywalls, subscriptions, telemetry, or hidden tracking.",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = HelveticaFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Typography: Helvetica / Swiss International Style\nAudio Stack: AndroidX Media3 / ExoPlayer",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = HelveticaFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
