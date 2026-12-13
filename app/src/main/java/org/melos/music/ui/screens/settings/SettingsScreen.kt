package org.melos.music.ui.screens.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.melos.music.core.backup.BackupRestoreManager
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.repository.UserPreferencesRepository
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferencesRepository: UserPreferencesRepository,
    backupRestoreManager: BackupRestoreManager,
    onOpenEqualizer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenTimeMachine: () -> Unit,
    onOpenLocalSync: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val oledDark by preferencesRepository.isOledDarkTheme.collectAsState(initial = true)
    val gapless by preferencesRepository.isGaplessEnabled.collectAsState(initial = true)
    val crossfade by preferencesRepository.isCrossfadeEnabled.collectAsState(initial = false)
    val crossfadeSec by preferencesRepository.crossfadeDurationSeconds.collectAsState(initial = 3)
    val replayGain by preferencesRepository.isReplayGainEnabled.collectAsState(initial = true)
    val wifiOnly by preferencesRepository.isWifiOnlyDownloads.collectAsState(initial = true)

    val audioQuality by preferencesRepository.audioQualityPreference.collectAsState(initial = AudioQualityPreference.HIGH)
    val sponsorBlock by preferencesRepository.isSponsorBlockEnabled.collectAsState(initial = true)
    val autoPick by preferencesRepository.isAutoPickEnabled.collectAsState(initial = true)
    val offlineMode by preferencesRepository.isOfflineMode.collectAsState(initial = false)
    val wrappedEnabled by preferencesRepository.isWrappedEnabled.collectAsState(initial = true)

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = backupRestoreManager.exportBackupJson()
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                        true
                    }.getOrDefault(false)
                }
                snackbarHostState.showSnackbar(
                    if (ok) "Library backup exported successfully." else "Failed to write backup file."
                )
            }
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (text.isNullOrBlank()) {
                    snackbarHostState.showSnackbar("Selected file is empty.")
                } else {
                    val res = backupRestoreManager.restoreFromBackupJson(text)
                    snackbarHostState.showSnackbar(res.message)
                }
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 140.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { SettingsGroupHeader("Tools & Sync") }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column {
                        NavRow(Icons.Default.WifiTethering, "Local Wi-Fi Sync", "PIN-paired encrypted sync across devices", onOpenLocalSync)
                        NavRow(Icons.Default.Insights, "Time Machine & Wrapped", "Monthly stats and yearly music story", onOpenTimeMachine)
                        NavRow(Icons.Default.DownloadDone, "Offline Downloads", "Manage downloaded tracks and playlists", onOpenDownloads)
                        NavRow(Icons.Default.Equalizer, "Audio Equalizer & Effects", "Multi-band EQ, Bass Boost, Virtualizer", onOpenEqualizer)
                    }
                }
            }

            item { SettingsGroupHeader("Streaming & Discovery") }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Preferred Stream Audio Quality", fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AudioQualityPreference.entries.forEach { pref ->
                                FilterChip(
                                    selected = audioQuality == pref,
                                    onClick = { scope.launch { preferencesRepository.setAudioQualityPreference(pref) } },
                                    label = {
                                        Text(
                                            when (pref) {
                                                AudioQualityPreference.LOW -> "Low"
                                                AudioQualityPreference.MEDIUM -> "Medium"
                                                AudioQualityPreference.HIGH -> "High"
                                            }
                                        )
                                    }
                                )
                            }
                        }
                        ToggleRow(
                            title = "SponsorBlock Segment Skipping",
                            subtitle = "Skip non-music intros, outros, and sponsor segments",
                            checked = sponsorBlock,
                            onCheckedChange = { scope.launch { preferencesRepository.setSponsorBlockEnabled(it) } }
                        )
                        ToggleRow(
                            title = "Auto-Pick Next Song",
                            subtitle = "Queue related music automatically at end of queue",
                            checked = autoPick,
                            onCheckedChange = { scope.launch { preferencesRepository.setAutoPickEnabled(it) } }
                        )
                        ToggleRow(
                            title = "Offline Mode",
                            subtitle = "Limit browsing & playback to local and downloaded tracks",
                            checked = offlineMode,
                            onCheckedChange = { scope.launch { preferencesRepository.setOfflineMode(it) } }
                        )
                        ToggleRow(
                            title = "Listening Recap & Wrapped",
                            subtitle = "Track monthly play time for Time Machine & annual Wrapped",
                            checked = wrappedEnabled,
                            onCheckedChange = { scope.launch { preferencesRepository.setWrappedEnabled(it) } }
                        )
                    }
                }
            }

            item { SettingsGroupHeader("Playback, Downloads & Theme") }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToggleRow(
                            title = "Gapless Playback",
                            subtitle = "Seamless transitions between sequential tracks",
                            checked = gapless,
                            onCheckedChange = { scope.launch { preferencesRepository.setGaplessEnabled(it) } }
                        )
                        ToggleRow(
                            title = "Crossfade",
                            subtitle = "Fade volume smoothly between sequential tracks",
                            checked = crossfade,
                            onCheckedChange = { scope.launch { preferencesRepository.setCrossfadeEnabled(it) } }
                        )
                        if (crossfade) {
                            Text("Crossfade Duration: ${crossfadeSec}s", style = MaterialTheme.typography.bodySmall)
                            Slider(
                                value = crossfadeSec.toFloat(),
                                onValueChange = {
                                    scope.launch { preferencesRepository.setCrossfadeDurationSeconds(it.toInt().coerceIn(1, 12)) }
                                },
                                valueRange = 1f..12f,
                                steps = 10
                            )
                        }
                        ToggleRow(
                            title = "ReplayGain Loudness Normalization",
                            subtitle = "Maintain balanced volume via Android LoudnessEnhancer",
                            checked = replayGain,
                            onCheckedChange = { scope.launch { preferencesRepository.setReplayGainEnabled(it) } }
                        )
                        ToggleRow(
                            title = "Wi-Fi Only Downloads",
                            subtitle = "Pause downloads when only metered cellular is active",
                            checked = wifiOnly,
                            onCheckedChange = { scope.launch { preferencesRepository.setWifiOnlyDownloads(it) } }
                        )
                        ToggleRow(
                            title = "Pure OLED Black Theme",
                            subtitle = "Dark OLED #000000 theme (turn off for Light theme)",
                            checked = oledDark,
                            onCheckedChange = { scope.launch { preferencesRepository.setOledDarkTheme(it) } }
                        )
                    }
                }
            }

            item { SettingsGroupHeader("Backup & Restore") }
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column {
                        NavRow(
                            icon = Icons.Default.Backup,
                            title = "Export JSON Backup",
                            subtitle = "Save playlists, folders, favorites, stats, radio favorites & settings",
                            onClick = { createBackupLauncher.launch("melos-backup-${LocalDate.now()}.json") }
                        )
                        NavRow(
                            icon = Icons.Default.Restore,
                            title = "Restore from JSON Backup",
                            subtitle = "Merge an exported Melos JSON backup into your library",
                            onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("About Melos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Native Android Media3 + Jetpack Compose audio player licensed under Apache-2.0. Features local library playback, online discovery/streaming, LRCLIB synced lyrics, SponsorBlock skipping, Time Machine/Wrapped analytics, and encrypted Wi-Fi sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroupHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun NavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch
            )
            .semantics(mergeDescendants = true) {
                contentDescription = title
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
