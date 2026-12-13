package org.melos.music.core.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Environment
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.melos.music.core.model.AudioQualityPreference
import org.melos.music.core.model.DownloadItem
import org.melos.music.core.model.DownloadStatus
import org.melos.music.core.model.Track
import org.melos.music.core.online.InnerTubeClient
import org.melos.music.core.repository.DownloadRepository
import org.melos.music.core.repository.MusicRepository
import org.melos.music.core.repository.UserPreferencesRepository
import org.melos.music.core.sponsorblock.SponsorBlockRepository
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class PlaylistDownloadProgress(
    val playlistId: String,
    val total: Int,
    val completed: Int = 0,
    val failed: Int = 0,
    val isCancelled: Boolean = false
) {
    val isFinished: Boolean
        get() = isCancelled || (completed + failed >= total && total > 0)
}

class MelosDownloadManager(
    private val context: Context,
    private val downloadRepository: DownloadRepository,
    private val musicRepository: MusicRepository? = null,
    private val innerTubeClient: InnerTubeClient? = null,
    private val sponsorBlockRepository: SponsorBlockRepository? = null,
    private val preferencesRepository: UserPreferencesRepository? = null,
    private val okHttpClient: OkHttpClient = OkHttpClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _playlistProgress = MutableStateFlow<Map<String, PlaylistDownloadProgress>>(emptyMap())
    val playlistProgress: StateFlow<Map<String, PlaylistDownloadProgress>> = _playlistProgress.asStateFlow()

    fun enqueueDownload(track: Track, playlistId: String? = null) {
        val rawUrl = track.downloadUrl ?: track.mediaUri.toString()
        if (!track.canDownload && !track.isOnlineTrack) {
            Log.w(TAG, "Track ${track.title} does not permit offline download.")
            return
        }

        val downloadId = UUID.randomUUID().toString()
        val downloadItem = DownloadItem(
            id = downloadId,
            trackId = track.id,
            trackTitle = track.title,
            artistName = track.artist,
            downloadUrl = rawUrl,
            status = DownloadStatus.PENDING,
            artworkUrl = track.artworkUri?.toString(),
            playlistId = playlistId
        )

        scope.launch {
            downloadRepository.addDownload(downloadItem)
            downloadSingleTrack(track, downloadItem)
        }
    }

    fun enqueuePlaylistDownload(playlistId: String, tracks: List<Track>) {
        val downloadable = tracks.filter { it.canDownload || it.isOnlineTrack }
        if (downloadable.isEmpty()) return

        _playlistProgress.update {
            it + (playlistId to PlaylistDownloadProgress(playlistId = playlistId, total = downloadable.size))
        }

        scope.launch {
            val semaphore = Semaphore(3)
            coroutineScope {
                downloadable.map { track ->
                    async {
                        semaphore.withPermit {
                            val current = _playlistProgress.value[playlistId]
                            if (current?.isCancelled == true) return@withPermit

                            val item = DownloadItem(
                                id = UUID.randomUUID().toString(),
                                trackId = track.id,
                                trackTitle = track.title,
                                artistName = track.artist,
                                downloadUrl = track.downloadUrl ?: track.mediaUri.toString(),
                                status = DownloadStatus.PENDING,
                                artworkUrl = track.artworkUri?.toString(),
                                playlistId = playlistId
                            )
                            downloadRepository.addDownload(item)
                            val ok = downloadSingleTrack(track, item)
                            _playlistProgress.update { map ->
                                val prev = map[playlistId] ?: return@update map
                                map + (
                                    playlistId to prev.copy(
                                        completed = prev.completed + if (ok) 1 else 0,
                                        failed = prev.failed + if (ok) 0 else 1
                                    )
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    fun cancelPlaylistDownload(playlistId: String) {
        _playlistProgress.update { map ->
            val current = map[playlistId] ?: return@update map
            map + (playlistId to current.copy(isCancelled = true))
        }
    }

    fun deleteDownloadedTrack(item: DownloadItem) {
        scope.launch {
            item.localUri?.path?.let { path ->
                runCatching { File(path).delete() }
            }
            musicRepository?.setLocalFileUri(item.trackId, null)
            downloadRepository.deleteDownload(item.id)
        }
    }

    private suspend fun downloadSingleTrack(track: Track, item: DownloadItem): Boolean {
        return try {
            val isOfflineMode = preferencesRepository?.isOfflineMode?.first() ?: false
            if (isOfflineMode) {
                downloadRepository.updateDownloadProgress(
                    id = item.id,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.FAILED,
                    errorMessage = "Offline Mode is enabled"
                )
                return false
            }

            val wifiOnly = preferencesRepository?.isWifiOnlyDownloads?.first() ?: true
            if (wifiOnly && !isOnWifiOrUnmetered()) {
                downloadRepository.updateDownloadProgress(
                    id = item.id,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    status = DownloadStatus.PAUSED,
                    errorMessage = "Waiting for Wi-Fi connection"
                )
                return false
            }

            downloadRepository.updateDownloadProgress(item.id, 0L, 0L, DownloadStatus.DOWNLOADING)

            val resolvedUrl: String
            val requestHeaders: Map<String, String>
            val fileExt: String

            val videoId = track.externalId ?: if (item.downloadUrl.startsWith("melos://yt/")) {
                item.downloadUrl.substringAfterLast("/")
            } else null

            if (!videoId.isNullOrBlank()) {
                val quality = preferencesRepository?.audioQualityPreference?.first() ?: AudioQualityPreference.HIGH
                val resolved = innerTubeClient?.resolveStream(videoId, quality)
                    ?: throw IllegalStateException("Could not resolve online stream")
                resolvedUrl = resolved.url
                requestHeaders = resolved.clientHeaders
                fileExt = if (resolved.mimeType.contains("webm", true)) "webm" else "m4a"
            } else {
                resolvedUrl = item.downloadUrl
                requestHeaders = emptyMap()
                fileExt = when {
                    resolvedUrl.contains(".flac", true) -> "flac"
                    resolvedUrl.contains(".ogg", true) || resolvedUrl.contains(".oga", true) -> "ogg"
                    resolvedUrl.contains(".m4a", true) -> "m4a"
                    else -> "mp3"
                }
            }

            val reqBuilder = Request.Builder().url(resolvedUrl)
            requestHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

            val response = okHttpClient.newCall(reqBuilder.build()).execute()
            if (!response.isSuccessful) {
                downloadRepository.updateDownloadProgress(
                    item.id, 0L, 0L, DownloadStatus.FAILED,
                    errorMessage = "HTTP ${response.code}"
                )
                return false
            }

            val body = response.body ?: return false
            val totalBytes = body.contentLength()

            val musicDir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir,
                "melos_offline"
            ).apply { mkdirs() }

            val safeBase = "${track.id}_${track.title}"
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .take(80)
            val destinationFile = File(musicDir, "$safeBase.$fileExt")

            body.byteStream().use { input ->
                FileOutputStream(destinationFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var bytesRead: Int
                    var totalDownloaded = 0L
                    var lastReportMs = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs > 250L) {
                            lastReportMs = now
                            downloadRepository.updateDownloadProgress(
                                item.id,
                                totalDownloaded,
                                totalBytes,
                                DownloadStatus.DOWNLOADING
                            )
                        }
                    }
                    output.flush()
                }
            }

            // Cache artwork locally if remote URL
            val localArtworkUri = cacheArtworkLocally(track)
            val localUri = Uri.fromFile(destinationFile)
            val updatedTrack = track.copy(
                localFileUri = localUri,
                artworkUri = localArtworkUri ?: track.artworkUri,
                fileSize = destinationFile.length(),
                canDownload = true
            )
            musicRepository?.insertOrUpdateTracks(listOf(updatedTrack))
            musicRepository?.setLocalFileUri(track.id, localUri.toString())

            // Pre-cache SponsorBlock segments alongside offline track
            if (!videoId.isNullOrBlank()) {
                runCatching { sponsorBlockRepository?.getSkipSegments(track.id, videoId) }
            }

            downloadRepository.updateDownloadProgress(
                id = item.id,
                downloadedBytes = destinationFile.length(),
                totalBytes = if (totalBytes > 0L) totalBytes else destinationFile.length(),
                status = DownloadStatus.COMPLETED,
                localUri = localUri.toString(),
                errorMessage = null
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Download failed: ${e.message}", e)
            downloadRepository.updateDownloadProgress(
                item.id, 0L, 0L, DownloadStatus.FAILED,
                errorMessage = e.localizedMessage ?: "Download error"
            )
            false
        }
    }

    private fun cacheArtworkLocally(track: Track): Uri? {
        val remoteUrl = track.artworkUri?.toString() ?: return null
        if (!remoteUrl.startsWith("http")) return null
        return runCatching {
            val artDir = File(context.filesDir, "offline_artwork").apply { mkdirs() }
            val artFile = File(artDir, "${track.id.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.jpg")
            if (artFile.exists() && artFile.length() > 0) return@runCatching Uri.fromFile(artFile)
            val req = Request.Builder().url(remoteUrl).build()
            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use null
                val bytes = res.body?.bytes() ?: return@use null
                if (bytes.isEmpty()) return@use null
                artFile.writeBytes(bytes)
                Uri.fromFile(artFile)
            }
        }.getOrNull()
    }

    private fun isOnWifiOrUnmetered(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    companion object {
        private const val TAG = "MelosDownloadManager"
    }
}
