package org.melos.music.core.repository

import android.net.Uri
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.melos.music.core.database.dao.DownloadDao
import org.melos.music.core.database.entity.DownloadEntity
import org.melos.music.core.model.DownloadItem
import org.melos.music.core.model.DownloadStatus

interface DownloadRepository {
    fun observeAllDownloads(): Flow<List<DownloadItem>>
    fun observeCompletedDownloads(): Flow<List<DownloadItem>>
    suspend fun addDownload(item: DownloadItem)
    suspend fun updateDownloadProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        status: DownloadStatus,
        localUri: String? = null,
        errorMessage: String? = null
    )
    suspend fun deleteDownload(id: String)
}

class DownloadRepositoryImpl(
    private val downloadDao: DownloadDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : DownloadRepository {

    override fun observeAllDownloads(): Flow<List<DownloadItem>> =
        downloadDao.observeAllDownloads().map { list -> list.map { it.toDomain() } }

    override fun observeCompletedDownloads(): Flow<List<DownloadItem>> =
        downloadDao.observeCompletedDownloads().map { list -> list.map { it.toDomain() } }

    override suspend fun addDownload(item: DownloadItem) = withContext(ioDispatcher) {
        downloadDao.upsertDownload(
            DownloadEntity(
                id = item.id,
                trackId = item.trackId,
                trackTitle = item.trackTitle,
                artistName = item.artistName,
                downloadUrl = item.downloadUrl,
                localUri = item.localUri?.toString(),
                totalBytes = item.totalBytes,
                downloadedBytes = item.downloadedBytes,
                status = item.status.name,
                errorMessage = item.errorMessage,
                createdAt = item.createdAt,
                artworkUrl = item.artworkUrl,
                playlistId = item.playlistId
            )
        )
    }

    override suspend fun updateDownloadProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        status: DownloadStatus,
        localUri: String?,
        errorMessage: String?
    ) = withContext(ioDispatcher) {
        downloadDao.updateProgress(id, downloadedBytes, totalBytes, status.name, localUri, errorMessage)
    }

    override suspend fun deleteDownload(id: String) = withContext(ioDispatcher) {
        downloadDao.deleteDownload(id)
    }

    private fun DownloadEntity.toDomain() = DownloadItem(
        id = id,
        trackId = trackId,
        trackTitle = trackTitle,
        artistName = artistName,
        downloadUrl = downloadUrl,
        localUri = localUri?.let { Uri.parse(it) },
        totalBytes = totalBytes,
        downloadedBytes = downloadedBytes,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.PENDING),
        errorMessage = errorMessage,
        createdAt = createdAt,
        artworkUrl = artworkUrl,
        playlistId = playlistId
    )
}
