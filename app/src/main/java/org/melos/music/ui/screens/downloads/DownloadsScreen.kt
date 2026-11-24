package org.melos.music.ui.screens.downloads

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.melos.music.core.model.DownloadItem
import org.melos.music.core.model.DownloadStatus
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.theme.HelveticaFontFamily
import org.melos.music.ui.theme.MelosCyan
import org.melos.music.ui.theme.MelosDarkSurfaceCard

@Composable
fun DownloadsScreen(
    downloads: List<DownloadItem>,
    isWifiOnly: Boolean,
    onToggleWifiOnly: (Boolean) -> Unit,
    onDeleteDownload: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Text(
                text = "Downloads",
                style = MaterialTheme.typography.headlineLarge,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Authorized lawful offline playback • Zero DRM bypassing",
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = HelveticaFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Wi-Fi only toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = MelosCyan
                    )
                    Spacer(modifier = Modifier.padding(4.dp))
                    Text(
                        text = "Download over Wi-Fi only",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = HelveticaFontFamily,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Switch(
                    checked = isWifiOnly,
                    onCheckedChange = onToggleWifiOnly,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MelosCyan,
                        checkedTrackColor = MelosCyan.copy(alpha = 0.3f)
                    )
                )
            }
        }

        if (downloads.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.Download,
                title = "No Downloads",
                message = "Public domain and artist-authorized Creative Commons tracks can be saved offline for zero-data listening."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
            ) {
                items(downloads) { download ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MelosDarkSurfaceCard)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (download.status == DownloadStatus.COMPLETED) Icons.Default.CheckCircle else Icons.Default.Downloading,
                                    contentDescription = null,
                                    tint = if (download.status == DownloadStatus.COMPLETED) MelosCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.padding(6.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = download.trackTitle,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontFamily = HelveticaFontFamily,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${download.artistName} • ${download.status.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = HelveticaFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                IconButton(onClick = { onDeleteDownload(download.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (download.status == DownloadStatus.DOWNLOADING) {
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { download.progress },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = MelosCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
