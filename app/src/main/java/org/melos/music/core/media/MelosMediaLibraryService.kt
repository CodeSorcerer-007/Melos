package org.melos.music.core.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.melos.music.MainActivity
import org.melos.music.MelosApplication
import org.melos.music.core.model.Track

@OptIn(UnstableApi::class)
class MelosMediaLibraryService : MediaLibraryService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaLibrarySession: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setNotificationId(NOTIFICATION_ID)
                .build()
        )

        val container = (applicationContext as MelosApplication).container
        val player = container.audioEngine.exoPlayer

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val callback = object : MediaLibrarySession.Callback {
            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val rootItem = MediaItem.Builder()
                    .setMediaId(ROOT_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("Melos")
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                if (parentId == ROOT_ID) {
                    val roots = listOf(
                        browsableFolder(QUEUE_ID, "Now Playing Queue"),
                        browsableFolder(FAVORITES_ID, "Favorites"),
                        browsableFolder(OFFLINE_ID, "Offline Library"),
                        browsableFolder(RECENT_ID, "Recently Played")
                    )
                    return Futures.immediateFuture(
                        LibraryResult.ofItemList(ImmutableList.copyOf(roots), params)
                    )
                }
                if (parentId == QUEUE_ID) {
                    val queueItems = container.audioEngine.playbackState.value.queue.map { it.toBrowseMediaItem() }
                    return Futures.immediateFuture(
                        LibraryResult.ofItemList(ImmutableList.copyOf(queueItems), params)
                    )
                }

                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch {
                    val items = runCatching {
                        when (parentId) {
                            FAVORITES_ID -> container.musicRepository.observeFavoriteTracks()
                                .first().map { it.toBrowseMediaItem() }
                            OFFLINE_ID -> container.musicRepository.observeDownloadedTracks()
                                .first().map { it.toBrowseMediaItem() }
                            RECENT_ID -> container.musicRepository.observeRecentlyPlayed(30)
                                .first().map { it.toBrowseMediaItem() }
                            else -> emptyList()
                        }
                    }.getOrDefault(emptyList())
                    future.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
                }
                return future
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, callback)
            .setSessionActivity(sessionActivityPendingIntent)
            .setId("MelosMediaSession")
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        serviceScope.cancel()
        mediaLibrarySession?.run {
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }

    private fun browsableFolder(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()

    private fun Track.toBrowseMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setUri(playbackUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Melos Playback Channel",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Controls and information for active media playback"
            setShowBadge(false)
        }
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "melos_playback_channel"
        const val NOTIFICATION_ID = 1001
        const val ROOT_ID = "ROOT_MELOS_LIBRARY"
        const val QUEUE_ID = "MELOS_QUEUE"
        const val FAVORITES_ID = "MELOS_FAVORITES"
        const val OFFLINE_ID = "MELOS_OFFLINE"
        const val RECENT_ID = "MELOS_RECENT"
    }
}
