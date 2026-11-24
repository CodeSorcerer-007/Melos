package org.melos.music.core.download

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.melos.music.core.model.DownloadItem
import org.melos.music.core.model.DownloadStatus
import org.melos.music.core.model.Track
import org.melos.music.core.repository.DownloadRepository
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class MelosDownloadManager(
    private val context: Context,
    private val downloadRepository: DownloadRepository,
    private val okHttpClient: OkHttpClient = OkHttpClient()
) {
    private val scope = CoroutineScope(Dispatchers.IO + Job())

    fun enqueueDownload(track: Track) {
        val downloadUrl = track.downloadUrl ?: return
        if (!track.canDownload) {
            Log.w("DownloadManager", "Track ${track.title} is not authorized for lawful offline download.")
            return
        }

        val downloadId = UUID.randomUUID().toString()
        val downloadItem = DownloadItem(
            id = downloadId,
            trackId = track.id,
            trackTitle = track.title,
            artistName = track.artist,
            downloadUrl = downloadUrl,
            status = DownloadStatus.PENDING
        )

        scope.launch {
            downloadRepository.addDownload(downloadItem)
            startDownload(downloadItem)
        }
    }

    private suspend fun startDownload(item: DownloadItem) {
        try {
            downloadRepository.updateDownloadProgress(item.id, 0L, 0L, DownloadStatus.DOWNLOADING)

            val request = Request.Builder()
                .url(item.downloadUrl)
                .build()

            val response = okHttpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                downloadRepository.updateDownloadProgress(item.id, 0L, 0L, DownloadStatus.FAILED)
                return
            }

            val body = response.body ?: return
            val totalBytes = body.contentLength()

            val musicDir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val safeFileName = "${item.trackTitle.replace(Regex("[^a-zA-Z0-9.-]"), "_")}.mp3"
            val destinationFile = File(musicDir, safeFileName)

            body.byteStream().use { input ->
                FileOutputStream(destinationFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var bytesRead: Int
                    var totalDownloaded = 0L

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalDownloaded += bytesRead
                        downloadRepository.updateDownloadProgress(
                            item.id,
                            totalDownloaded,
                            totalBytes,
                            DownloadStatus.DOWNLOADING
                        )
                    }
                    output.flush()
                }
            }

            val localUri = Uri.fromFile(destinationFile)
            downloadRepository.updateDownloadProgress(
                item.id,
                totalBytes,
                totalBytes,
                DownloadStatus.COMPLETED
            )
            Log.d("DownloadManager", "Download complete for ${item.trackTitle} saved at $localUri")
        } catch (e: Exception) {
            Log.e("DownloadManager", "Download failed: ${e.message}", e)
            downloadRepository.updateDownloadProgress(item.id, 0L, 0L, DownloadStatus.FAILED)
        }
    }
}
