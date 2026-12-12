package org.melos.music.core.model

enum class SyncCategory(val wireName: String, val label: String) {
    FAVOURITES("favourites", "Favorites"),
    PLAYLISTS("playlists", "Playlists & Folders"),
    RECENT("recent", "Recently Played"),
    RECAP("recap", "Listening Recap"),
    SEARCHES("searches", "Search History"),
    RADIO("radio", "Radio Favorites")
}

data class DiscoveredSyncDevice(
    val deviceId: String,
    val name: String,
    val hostAddress: String,
    val port: Int
)

data class PairedSyncDevice(
    val deviceId: String,
    val name: String,
    val secretBase64: String,
    val lastSyncedAtMs: Long = 0L
)

enum class LocalSyncStatus {
    IDLE,
    SCANNING,
    WAITING_FOR_PIN,
    PAIRING,
    SYNCING,
    SUCCESS,
    ERROR
}

enum class LocalSyncStage {
    EXPORTING,
    EXCHANGING,
    MERGING
}

data class IncomingPairingInfo(
    val clientName: String,
    val pin: String,
    val expiresAtMs: Long
)

data class LocalSyncState(
    val isEnabled: Boolean = false,
    val isServerRunning: Boolean = false,
    val serverPort: Int = 0,
    val deviceName: String = "Melos Android",
    val deviceId: String = "",
    val status: LocalSyncStatus = LocalSyncStatus.IDLE,
    val stage: LocalSyncStage? = null,
    val discoveredDevices: List<DiscoveredSyncDevice> = emptyList(),
    val pairedDevices: List<PairedSyncDevice> = emptyList(),
    val incomingPairing: IncomingPairingInfo? = null,
    val activeDeviceName: String? = null,
    val lastSyncedAtMs: Long = 0L,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)
