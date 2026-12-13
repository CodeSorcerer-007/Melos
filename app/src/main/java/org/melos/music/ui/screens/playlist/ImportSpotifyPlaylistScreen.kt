package org.melos.music.ui.screens.playlist

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.playlist.CsvImportResult
import org.melos.music.core.playlist.CsvPlaylistImporter
import org.melos.music.core.repository.PlaylistRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSpotifyPlaylistScreen(
    innerTubeClient: InnerTubeClient,
    playlistRepository: PlaylistRepository,
    onImportComplete: (playlistId: String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var playlistName by remember { mutableStateOf("") }
    var rawCsv by remember { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }
    var processedCount by remember { mutableIntStateOf(0) }
    var totalCount by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<CsvImportResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val parsedEntries = remember(rawCsv) { CsvPlaylistImporter.extractSongEntries(rawCsv) }

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (!text.isNullOrBlank()) {
                    rawCsv = text
                    if (playlistName.isBlank()) {
                        val fileName = uri.lastPathSegment?.substringAfterLast('/')
                            ?.substringBeforeLast('.')
                            ?.replace('_', ' ')
                            .orEmpty()
                        if (fileName.isNotBlank()) playlistName = fileName
                    }
                    errorMessage = null
                } else {
                    errorMessage = "Selected CSV file was empty or unreadable."
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Import Spotify CSV Playlist") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "How CSV Import Works",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Export your Spotify playlist via Exportify (or any CSV with Track Name + Artist Name columns), select the file below, and Melos will match each track for streaming & offline playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            OutlinedButton(
                onClick = { csvPicker.launch(arrayOf("text/*", "application/csv", "*/*")) },
                enabled = !isImporting,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.UploadFile, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Select .csv File")
            }

            OutlinedTextField(
                value = playlistName,
                onValueChange = { playlistName = it },
                label = { Text("Playlist Name") },
                placeholder = { Text("e.g. Late Night Mix") },
                singleLine = true,
                enabled = !isImporting,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = rawCsv,
                onValueChange = { rawCsv = it },
                label = { Text("CSV Content (or paste directly)") },
                minLines = 6,
                maxLines = 10,
                enabled = !isImporting,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = if (parsedEntries.isEmpty()) {
                    "No valid Track/Artist columns detected yet."
                } else {
                    "Detected ${parsedEntries.size} tracks ready to match."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (parsedEntries.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isImporting) {
                LinearProgressIndicator(
                    progress = { if (totalCount > 0) processedCount.toFloat() / totalCount else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Matching tracks: $processedCount / $totalCount",
                    style = MaterialTheme.typography.labelMedium
                )
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (result != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Imported '${result!!.playlist.name}'",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Matched ${result!!.matchedCount} of ${result!!.totalCount} songs.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = { onImportComplete(result!!.playlist.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Playlist")
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val targetName = playlistName.trim().ifBlank { "Imported Playlist" }
                    isImporting = true
                    errorMessage = null
                    result = null
                    processedCount = 0
                    totalCount = parsedEntries.size
                    scope.launch {
                        val imported = CsvPlaylistImporter.importIntoPlaylist(
                            playlistName = targetName,
                            rawCsv = rawCsv,
                            innerTubeClient = innerTubeClient,
                            playlistRepository = playlistRepository
                        ) { processed, total ->
                            processedCount = processed
                            totalCount = total
                        }
                        isImporting = false
                        if (imported != null) {
                            result = imported
                        } else {
                            errorMessage = "Could not import playlist. Verify CSV headers contain Track Name and Artist Name."
                        }
                    }
                },
                enabled = !isImporting && parsedEntries.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isImporting) "Importing..." else "Import ${parsedEntries.size} Tracks")
            }
        }
    }
}
