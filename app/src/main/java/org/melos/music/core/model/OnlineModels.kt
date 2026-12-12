package org.melos.music.core.model

enum class AudioQualityPreference {
    LOW,
    MEDIUM,
    HIGH
}

enum class OnlineSearchFilter {
    ALL,
    SONGS,
    ALBUMS,
    ARTISTS,
    PLAYLISTS
}

enum class OnlineReleaseType {
    ALBUM,
    SINGLE,
    EP,
    OTHER
}

data class ResolvedAudioStream(
    val url: String,
    val mimeType: String,
    val bitrateBps: Int,
    val sampleRateHz: Int,
    val codec: String,
    val contentLengthBytes: Long = -1L,
    val clientHeaders: Map<String, String> = emptyMap(),
    val expiresAtMs: Long = Long.MAX_VALUE
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis(), safetyMarginMs: Long = 60_000L): Boolean {
        return nowMs >= (expiresAtMs - safetyMarginMs)
    }
}

data class OnlineArtistSummary(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null
)

data class OnlineTopTrack(
    val track: Track,
    val playCountLabel: String? = null
)

data class OnlineRelease(
    val id: String,
    val title: String,
    val artist: String? = null,
    val artistId: String? = null,
    val thumbnailUrl: String? = null,
    val releaseType: OnlineReleaseType = OnlineReleaseType.OTHER,
    val year: String? = null,
    val tracks: List<Track> = emptyList()
)

data class OnlineArtistProfile(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
    val description: String? = null,
    val monthlyListeners: String? = null,
    val topSongs: List<OnlineTopTrack> = emptyList(),
    val releases: List<OnlineRelease> = emptyList(),
    val relatedArtists: List<OnlineArtistSummary> = emptyList()
)

data class OnlinePlaylistSummary(
    val id: String,
    val title: String,
    val author: String? = null,
    val thumbnailUrl: String? = null,
    val trackCount: Int = 0,
    val tracks: List<Track> = emptyList()
)

data class OnlineSearchResultBundle(
    val songs: List<Track> = emptyList(),
    val albums: List<OnlineRelease> = emptyList(),
    val artists: List<OnlineArtistSummary> = emptyList(),
    val playlists: List<OnlinePlaylistSummary> = emptyList()
)

data class SponsorSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String = "sponsor"
)
