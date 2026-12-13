package org.melos.music.core.sync

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.melos.music.core.database.MelosDatabase
import org.melos.music.core.database.entity.PairedDeviceEntity
import org.melos.music.core.database.entity.PlaylistEntity
import org.melos.music.core.database.entity.PlaylistFolderEntity
import org.melos.music.core.database.entity.PlaylistTrackCrossRef
import org.melos.music.core.database.entity.SearchHistoryEntity
import org.melos.music.core.database.entity.TrackEntity
import org.melos.music.core.model.AudioSourceType
import org.melos.music.core.model.DiscoveredSyncDevice
import org.melos.music.core.model.IncomingPairingInfo
import org.melos.music.core.model.LocalSyncStage
import org.melos.music.core.model.LocalSyncState
import org.melos.music.core.model.LocalSyncStatus
import org.melos.music.core.model.MonthlyListenStats
import org.melos.music.core.model.PairedSyncDevice
import org.melos.music.core.model.PlaylistSourceType
import org.melos.music.core.model.SongListenStat
import org.melos.music.core.model.SyncCategory
import org.melos.music.core.model.Track
import org.melos.music.core.repository.UserPreferencesRepository
import org.melos.music.core.stats.ListeningStatsRepository
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Encrypted, PIN-paired LAN device synchronization service using:
 * - UDP LAN discovery (port 45454)
 * - Embedded HTTP/TCP server for SRP-6a PIN pairing & AES-256-GCM sync exchange
 * - CRDT-style SyncMergeEngine preserving local device tracks & file paths
 */
class LocalSyncManager(
    private val context: Context,
    private val database: MelosDatabase,
    private val statsRepository: ListeningStatsRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled LAN sync coroutine failure: ${throwable.message}", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    private val _state = MutableStateFlow(
        LocalSyncState(
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Melos Android" }
        )
    )
    val state: StateFlow<LocalSyncState> = _state.asStateFlow()

    private var httpServerSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var serverJob: Job? = null
    private var discoveryResponderJob: Job? = null
    @Volatile
    private var activePairingSession: SyncCrypto.SrpServerSession? = null
    @Volatile
    private var pairingWindowUntilMs: Long = 0L

    fun openPairingWindow(durationMs: Long = SyncCrypto.SrpServerSession.DEFAULT_PAIRING_TTL_MS) {
        pairingWindowUntilMs = System.currentTimeMillis() + durationMs
        _state.update {
            it.copy(
                errorMessage = null,
                statusMessage = "Pairing window open for ${(durationMs / 1000L)}s"
            )
        }
    }

    fun cancelActivePairing() {
        activePairingSession = null
        pairingWindowUntilMs = 0L
        _state.update {
            it.copy(
                incomingPairing = null,
                status = LocalSyncStatus.IDLE,
                statusMessage = "Pairing cancelled"
            )
        }
    }

    init {
        scope.launch {
            val deviceId = preferencesRepository.getOrCreateLocalSyncDeviceId()
            val lastSynced = preferencesRepository.localSyncLastSyncedAt.first()
            val enabled = preferencesRepository.isLocalSyncEnabled.first()
            _state.update {
                it.copy(
                    deviceId = deviceId,
                    deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Melos Android" },
                    lastSyncedAtMs = lastSynced,
                    isEnabled = enabled
                )
            }
            if (enabled) startServer()
        }

        scope.launch {
            database.localSyncDao().observePairedDevices().collect { list ->
                _state.update { state ->
                    state.copy(
                        pairedDevices = list.map {
                            PairedSyncDevice(it.deviceId, it.name, it.secretBase64, it.lastSyncedAtMs)
                        }
                    )
                }
            }
        }
    }

    suspend fun setEnabled(enabled: Boolean) {
        preferencesRepository.setLocalSyncEnabled(enabled)
        _state.update { it.copy(isEnabled = enabled, errorMessage = null) }
        if (enabled) {
            startServer()
        } else {
            stopServer()
        }
    }

    fun startServer() {
        if (serverJob?.isActive == true) return
        serverJob = scope.launch {
            runCatching {
                val server = ServerSocket(0)
                httpServerSocket = server
                val port = server.localPort
                _state.update { it.copy(isServerRunning = true, serverPort = port, errorMessage = null) }
                startUdpResponder(port)

                while (isActive && !server.isClosed) {
                    val client = server.accept()
                    launch { handleIncomingConnection(client) }
                }
            }.onFailure { err ->
                if (serverJob?.isActive == true) {
                    Log.e(TAG, "LAN sync server error: ${err.message}", err)
                    _state.update {
                        it.copy(isServerRunning = false, errorMessage = "Sync server error: ${err.message}")
                    }
                }
            }
        }
    }

    fun stopServer() {
        runCatching { httpServerSocket?.close() }
        runCatching { udpSocket?.close() }
        serverJob?.cancel()
        discoveryResponderJob?.cancel()
        httpServerSocket = null
        udpSocket = null
        activePairingSession = null
        pairingWindowUntilMs = 0L
        _state.update {
            it.copy(
                isServerRunning = false,
                serverPort = 0,
                incomingPairing = null,
                status = LocalSyncStatus.IDLE
            )
        }
    }

    private fun startUdpResponder(serverPort: Int) {
        discoveryResponderJob?.cancel()
        discoveryResponderJob = scope.launch {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = wifiManager?.createMulticastLock("melos_sync_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            try {
                val sock = DatagramSocket(DISCOVERY_PORT).apply { broadcast = true }
                udpSocket = sock
                val buf = ByteArray(1024)
                while (isActive && !sock.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    sock.receive(packet)
                    val message = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    val req = runCatching { JSONObject(message) }.getOrNull() ?: continue
                    if (req.optString("type") != "MELOS_DISCOVER") continue
                    val senderId = req.optString("deviceId")
                    if (senderId == _state.value.deviceId) continue

                    val reply = JSONObject()
                        .put("type", "MELOS_HERE")
                        .put("deviceId", _state.value.deviceId)
                        .put("name", _state.value.deviceName)
                        .put("port", serverPort)
                        .toString()
                        .toByteArray(Charsets.UTF_8)
                    sock.send(DatagramPacket(reply, reply.size, packet.address, packet.port))
                }
            } catch (e: Exception) {
                Log.d(TAG, "UDP responder stopped: ${e.message}")
            } finally {
                runCatching { lock?.release() }
            }
        }
    }

    suspend fun scanForDevices(timeoutMs: Int = 2500): List<DiscoveredSyncDevice> = withContext(Dispatchers.IO) {
        _state.update { it.copy(status = LocalSyncStatus.SCANNING, errorMessage = null) }
        val found = linkedMapOf<String, DiscoveredSyncDevice>()
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifiManager?.createMulticastLock("melos_sync_scan")?.apply {
            setReferenceCounted(false)
            acquire()
        }
        try {
            val deviceId = _state.value.deviceId.ifBlank { preferencesRepository.getOrCreateLocalSyncDeviceId() }
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 400
                val payload = JSONObject()
                    .put("type", "MELOS_DISCOVER")
                    .put("deviceId", deviceId)
                    .toString()
                    .toByteArray(Charsets.UTF_8)

                val targets = listOf(InetAddress.getByName("255.255.255.255")) + getDirectedBroadcastAddresses()
                for (target in targets) {
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, target, DISCOVERY_PORT))
                    }
                }

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(1024)
                while (System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                        val host = packet.address?.hostAddress ?: continue
                        val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val json = runCatching { JSONObject(msg) }.getOrNull() ?: continue
                        if (json.optString("type") != "MELOS_HERE") continue
                        val peerId = json.optString("deviceId")
                        val port = json.optInt("port", 0)
                        if (peerId.isBlank() || peerId == deviceId || port <= 0) continue
                        found[peerId] = DiscoveredSyncDevice(
                            deviceId = peerId,
                            name = json.optString("name", "Melos Device"),
                            hostAddress = host,
                            port = port
                        )
                    } catch (_: Exception) {
                        // Receive timeout tick
                    }
                }
            }
        } finally {
            runCatching { lock?.release() }
        }
        val list = found.values.toList()
        _state.update {
            it.copy(
                status = LocalSyncStatus.IDLE,
                discoveredDevices = list,
                statusMessage = if (list.isEmpty()) "No nearby Melos devices found on Wi-Fi" else "Found ${list.size} device(s)"
            )
        }
        list
    }

    suspend fun pairWithDevice(device: DiscoveredSyncDevice, pin: String): Boolean = withContext(Dispatchers.IO) {
        _state.update {
            it.copy(status = LocalSyncStatus.PAIRING, activeDeviceName = device.name, errorMessage = null)
        }
        return@withContext runCatching {
            val myId = _state.value.deviceId.ifBlank { preferencesRepository.getOrCreateLocalSyncDeviceId() }
            val myName = _state.value.deviceName

            val startBody = JSONObject()
                .put("clientId", myId)
                .put("clientName", myName)
            val challengeResp = postLanJson(device.hostAddress, device.port, "/pair/start", startBody)
                ?: throw IllegalStateException("Device unreachable")
            if (!challengeResp.optBoolean("ok", false)) {
                throw IllegalStateException(challengeResp.optString("error", "Peer rejected pairing"))
            }

            val contextStr = challengeResp.getString("context")
            val srpClient = SyncCrypto.SrpClientSession.create(challengeResp, contextStr, pin)

            val verifyBody = srpClient.proofJson()
                .put("clientId", myId)
                .put("clientName", myName)
            val verifyResp = postLanJson(device.hostAddress, device.port, "/pair/verify", verifyBody)
                ?: throw IllegalStateException("Pairing verification failed")

            if (!verifyResp.optBoolean("ok", false)) {
                throw IllegalStateException(verifyResp.optString("error", "Incorrect PIN"))
            }

            val secret = srpClient.verifyServerAndDeriveSecret(verifyResp.getString("serverProof"))
            database.localSyncDao().upsertPairedDevice(
                PairedDeviceEntity(
                    deviceId = device.deviceId,
                    name = device.name,
                    secretBase64 = secret,
                    lastSyncedAtMs = 0L
                )
            )
            _state.update {
                it.copy(
                    status = LocalSyncStatus.SUCCESS,
                    statusMessage = "Paired securely with ${device.name}",
                    activeDeviceName = null
                )
            }
            true
        }.getOrElse { err ->
            _state.update {
                it.copy(
                    status = LocalSyncStatus.ERROR,
                    errorMessage = err.localizedMessage ?: "Pairing failed",
                    activeDeviceName = null
                )
            }
            false
        }
    }

    suspend fun syncWithDevice(
        device: DiscoveredSyncDevice,
        categories: Set<SyncCategory>
    ): Boolean = withContext(Dispatchers.IO) {
        val paired = database.localSyncDao().getPairedDevice(device.deviceId)
        if (paired == null) {
            _state.update { it.copy(status = LocalSyncStatus.ERROR, errorMessage = "Device is not paired") }
            return@withContext false
        }

        _state.update {
            it.copy(
                status = LocalSyncStatus.SYNCING,
                stage = LocalSyncStage.EXPORTING,
                activeDeviceName = device.name,
                errorMessage = null
            )
        }

        return@withContext runCatching {
            val myId = _state.value.deviceId.ifBlank { preferencesRepository.getOrCreateLocalSyncDeviceId() }
            val localDoc = exportSyncDocument(myId).selectCategories(categories)
            val contextStr = "$myId:${device.deviceId}"
            val envelope = JSONObject()
                .put("protocolVersion", SyncMergeEngine.PROTOCOL_VERSION)
                .put("senderId", myId)
                .put("context", contextStr)
                .put("categories", JSONArray(categories.map { it.wireName }))
                .put("encrypted", SyncCrypto.sealJson(paired.secretBase64, localDoc.toJson(), contextStr))

            _state.update { it.copy(stage = LocalSyncStage.EXCHANGING) }
            val response = postLanJson(device.hostAddress, device.port, "/sync", envelope)
                ?: throw IllegalStateException("Sync request failed")

            if (!response.optBoolean("ok", false)) {
                throw IllegalStateException(response.optString("error", "Sync rejected by peer"))
            }

            _state.update { it.copy(stage = LocalSyncStage.MERGING) }
            val remoteJson = SyncCrypto.openJson(paired.secretBase64, response.getJSONObject("encrypted"), contextStr)
            val remoteDoc = SyncMergeEngine.SyncDocument.fromJson(remoteJson)
            val merged = SyncMergeEngine.merge(localDoc, remoteDoc)
            applyMergedDocument(merged, categories)

            val now = System.currentTimeMillis()
            database.localSyncDao().updateLastSynced(device.deviceId, now)
            preferencesRepository.setLocalSyncLastSyncedAt(now)
            _state.update {
                it.copy(
                    status = LocalSyncStatus.SUCCESS,
                    stage = null,
                    lastSyncedAtMs = now,
                    activeDeviceName = null,
                    statusMessage = "Synced with ${device.name}"
                )
            }
            true
        }.getOrElse { err ->
            _state.update {
                it.copy(
                    status = LocalSyncStatus.ERROR,
                    stage = null,
                    activeDeviceName = null,
                    errorMessage = err.localizedMessage ?: "Sync error"
                )
            }
            false
        }
    }

    suspend fun unpairDevice(deviceId: String) {
        database.localSyncDao().deletePairedDevice(deviceId)
    }

    private suspend fun handleIncomingConnection(socket: Socket) {
        try {
            socket.use { sock ->
                sock.soTimeout = 15_000
                val input = BufferedInputStream(sock.getInputStream())
                val rawRequest = LanHttpWire.readHttpRequest(input) ?: run {
                    writeJsonResponse(
                        sock,
                        400,
                        "Bad Request",
                        JSONObject().put("ok", false).put("error", "Malformed HTTP request")
                    )
                    return
                }
                val (method, path, body) = rawRequest

                val (statusCode, statusText, responseJson) = try {
                    when {
                        method == "GET" && path == "/ping" -> Triple(
                            200,
                            "OK",
                            JSONObject()
                                .put("ok", true)
                                .put("deviceId", _state.value.deviceId)
                                .put("name", _state.value.deviceName)
                                .put("protocolVersion", SyncMergeEngine.PROTOCOL_VERSION)
                        )
                        method == "POST" && path == "/pair/start" -> Triple(200, "OK", handlePairStart(JSONObject(body)))
                        method == "POST" && path == "/pair/verify" -> Triple(200, "OK", handlePairVerify(JSONObject(body)))
                        method == "POST" && path == "/sync" -> Triple(200, "OK", handleIncomingSync(JSONObject(body)))
                        else -> Triple(404, "Not Found", JSONObject().put("ok", false).put("error", "Unknown endpoint"))
                    }
                } catch (e: JSONException) {
                    Triple(400, "Bad Request", JSONObject().put("ok", false).put("error", "Invalid JSON payload"))
                } catch (e: Exception) {
                    Log.w(TAG, "LAN sync endpoint error on $path: ${e.message}")
                    Triple(500, "Internal Server Error", JSONObject().put("ok", false).put("error", "Server error"))
                }

                writeJsonResponse(sock, statusCode, statusText, responseJson)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Incoming sync socket closed/failed: ${e.message}")
        }
    }

    private fun writeJsonResponse(sock: Socket, statusCode: Int, statusText: String, json: JSONObject) {
        val payload = json.toString().toByteArray(Charsets.UTF_8)
        val header = (
            "HTTP/1.1 $statusCode $statusText\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${payload.size}\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        sock.getOutputStream().write(header)
        sock.getOutputStream().write(payload)
        sock.getOutputStream().flush()
    }

    private fun handlePairStart(req: JSONObject): JSONObject {
        val clientId = req.optString("clientId").ifBlank {
            return JSONObject().put("ok", false).put("error", "Missing clientId")
        }
        val now = System.currentTimeMillis()
        if (now > pairingWindowUntilMs) {
            return JSONObject().put("ok", false).put("error", "Host device has not enabled pairing mode")
        }
        val existing = activePairingSession
        if (existing != null && !existing.isExpired(now)) {
            return JSONObject().put("ok", false).put("error", "Another pairing request is already pending")
        }
        val clientName = req.optString("clientName", "Melos Device").take(64)
        val contextStr = "$clientId:${_state.value.deviceId}"
        val session = SyncCrypto.SrpServerSession.create(contextStr)
        activePairingSession = session
        _state.update {
            it.copy(
                status = LocalSyncStatus.WAITING_FOR_PIN,
                incomingPairing = IncomingPairingInfo(
                    clientName = clientName,
                    pin = session.pin,
                    expiresAtMs = session.expiresAtMs
                )
            )
        }
        return session.challengeJson()
            .put("ok", true)
            .put("context", contextStr)
    }

    private suspend fun handlePairVerify(req: JSONObject): JSONObject {
        val session = activePairingSession
            ?: return JSONObject().put("ok", false).put("error", "No active pairing request")
        if (session.isExpired()) {
            activePairingSession = null
            _state.update { it.copy(incomingPairing = null, status = LocalSyncStatus.IDLE) }
            return JSONObject().put("ok", false).put("error", "Pairing PIN expired")
        }
        val clientId = req.optString("clientId").ifBlank {
            return JSONObject().put("ok", false).put("error", "Missing clientId")
        }
        val clientName = req.optString("clientName", "Melos Device").take(64)
        return runCatching {
            val (secret, serverProof) = session.verifyClientAndDeriveSecret(
                clientPublicB64 = req.getString("publicKey"),
                clientProofB64 = req.getString("verifier")
            )
            database.localSyncDao().upsertPairedDevice(
                PairedDeviceEntity(
                    deviceId = clientId,
                    name = clientName,
                    secretBase64 = secret,
                    lastSyncedAtMs = 0L
                )
            )
            activePairingSession = null
            pairingWindowUntilMs = 0L
            _state.update {
                it.copy(
                    status = LocalSyncStatus.SUCCESS,
                    incomingPairing = null,
                    statusMessage = "Paired with $clientName"
                )
            }
            JSONObject().put("ok", true).put("serverProof", serverProof)
        }.getOrElse { err ->
            activePairingSession = null
            _state.update {
                it.copy(
                    status = LocalSyncStatus.ERROR,
                    incomingPairing = null,
                    errorMessage = err.localizedMessage ?: "Incorrect PIN"
                )
            }
            JSONObject().put("ok", false).put("error", err.localizedMessage ?: "Pairing failed")
        }
    }

    private suspend fun handleIncomingSync(req: JSONObject): JSONObject {
        val senderId = req.optString("senderId")
        val paired = database.localSyncDao().getPairedDevice(senderId)
            ?: return JSONObject().put("ok", false).put("error", "Untrusted device")

        return runCatching {
            val contextStr = req.getString("context")
            val catsArr = req.optJSONArray("categories") ?: JSONArray()
            val categories = (0 until catsArr.length()).mapNotNull { idx ->
                val wire = catsArr.optString(idx)
                SyncCategory.entries.firstOrNull { it.wireName == wire }
            }.toSet().ifEmpty { SyncCategory.entries.toSet() }

            val remoteJson = SyncCrypto.openJson(paired.secretBase64, req.getJSONObject("encrypted"), contextStr)
            val remoteDoc = SyncMergeEngine.SyncDocument.fromJson(remoteJson)

            val myId = _state.value.deviceId.ifBlank { preferencesRepository.getOrCreateLocalSyncDeviceId() }
            val localDoc = exportSyncDocument(myId).selectCategories(categories)
            val merged = SyncMergeEngine.merge(localDoc, remoteDoc)
            applyMergedDocument(merged, categories)

            val now = System.currentTimeMillis()
            database.localSyncDao().updateLastSynced(senderId, now)
            preferencesRepository.setLocalSyncLastSyncedAt(now)
            _state.update {
                it.copy(
                    status = LocalSyncStatus.SUCCESS,
                    lastSyncedAtMs = now,
                    statusMessage = "Synced library with ${paired.name}"
                )
            }

            val replyBox = SyncCrypto.sealJson(paired.secretBase64, merged.toJson(), contextStr)
            JSONObject().put("ok", true).put("encrypted", replyBox)
        }.getOrElse { err ->
            JSONObject().put("ok", false).put("error", err.localizedMessage ?: "Sync error")
        }
    }

    private suspend fun exportSyncDocument(deviceId: String): SyncMergeEngine.SyncDocument {
        val records = linkedMapOf<String, SyncMergeEngine.SyncCell>()
        val trackDao = database.trackDao()
        val playlistDao = database.playlistDao()
        val radioDao = database.radioStationDao()
        val searchDao = database.searchHistoryDao()

        val allTracks = trackDao.getAllTracks()
        val portableTracks = allTracks.filter { it.sourceType != AudioSourceType.LOCAL_STORAGE.name }
        val trackById = portableTracks.associateBy { it.id }

        for (t in portableTracks) {
            if (t.isFavorite) {
                records["fav:${t.id}"] = SyncMergeEngine.SyncCell(
                    key = "fav:${t.id}",
                    kind = "favoriteTrack",
                    clock = maxOf(t.dateAdded, t.lastPlayedTimestamp),
                    deviceId = deviceId,
                    deleted = false,
                    payload = serializePortableTrack(t)
                )
            }
            if (t.lastPlayedTimestamp > 0L) {
                records["recent:${t.id}"] = SyncMergeEngine.SyncCell(
                    key = "recent:${t.id}",
                    kind = "recentTrack",
                    clock = t.lastPlayedTimestamp,
                    deviceId = deviceId,
                    deleted = false,
                    payload = serializePortableTrack(t)
                        .put("playCount", t.playCount)
                        .put("lastPlayedTimestamp", t.lastPlayedTimestamp)
                )
            }
        }

        for (f in playlistDao.getAllFolders()) {
            records["folder:${f.id}"] = SyncMergeEngine.SyncCell(
                key = "folder:${f.id}",
                kind = "playlistFolder",
                clock = f.createdAt,
                deviceId = deviceId,
                deleted = false,
                payload = JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("createdAt", f.createdAt)
                    .put("sortOrder", f.sortOrder)
            )
        }

        for (p in playlistDao.getAllPlaylists()) {
            val refs = playlistDao.getCrossRefsForPlaylist(p.id)
            val tracksArr = JSONArray()
            refs.forEach { ref ->
                trackById[ref.trackId]?.let { tracksArr.put(serializePortableTrack(it)) }
            }
            records["playlist:${p.id}"] = SyncMergeEngine.SyncCell(
                key = "playlist:${p.id}",
                kind = "playlist",
                clock = p.createdAt,
                deviceId = deviceId,
                deleted = false,
                payload = JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("createdAt", p.createdAt)
                    .put("folderId", p.folderId ?: JSONObject.NULL)
                    .put("isPinned", p.isPinned)
                    .put("pinnedOrder", p.pinnedOrder)
                    .put("artworkUri", p.artworkUri ?: JSONObject.NULL)
                    .put("sourceType", p.sourceType)
                    .put("externalId", p.externalId ?: JSONObject.NULL)
                    .put("tracks", tracksArr)
            )
        }

        for (r in radioDao.getAllStations().filter { it.isFavorite }) {
            records["radio:${r.id}"] = SyncMergeEngine.SyncCell(
                key = "radio:${r.id}",
                kind = "favoriteRadio",
                clock = System.currentTimeMillis(),
                deviceId = deviceId,
                deleted = false,
                payload = JSONObject().put("id", r.id)
            )
        }

        for (s in searchDao.getAllQueries()) {
            records["search:${s.query}"] = SyncMergeEngine.SyncCell(
                key = "search:${s.query}",
                kind = "searchQuery",
                clock = s.timestamp,
                deviceId = deviceId,
                deleted = false,
                payload = JSONObject().put("query", s.query).put("timestamp", s.timestamp)
            )
        }

        for (m in statsRepository.getAllMonthsSnapshot()) {
            val songsArr = JSONArray()
            m.songs.forEach { song ->
                songsArr.put(
                    JSONObject()
                        .put("trackId", song.trackId)
                        .put("title", song.title)
                        .put("artist", song.artist)
                        .put("artworkUrl", song.artworkUrl ?: JSONObject.NULL)
                        .put("durationMs", song.durationMs)
                        .put("playCount", song.playCount)
                        .put("totalSeconds", song.totalSeconds)
                        .put("lastPlayedMs", song.lastPlayedMs)
                )
            }
            records["recap:${m.monthKey}"] = SyncMergeEngine.SyncCell(
                key = "recap:${m.monthKey}",
                kind = "recapMonth",
                clock = m.totalSeconds,
                deviceId = deviceId,
                deleted = false,
                payload = JSONObject()
                    .put("monthKey", m.monthKey)
                    .put("totalSeconds", m.totalSeconds)
                    .put("songs", songsArr)
            )
        }

        val maxClock = records.values.maxOfOrNull { it.clock } ?: 0L
        return SyncMergeEngine.SyncDocument(maxClock, records)
    }

    private suspend fun applyMergedDocument(
        doc: SyncMergeEngine.SyncDocument,
        categories: Set<SyncCategory>
    ) {
        val trackDao = database.trackDao()
        val playlistDao = database.playlistDao()
        val radioDao = database.radioStationDao()
        val searchDao = database.searchHistoryDao()

        val importedMonths = mutableListOf<MonthlyListenStats>()

        for (cell in doc.records.values) {
            if (cell.deleted) continue
            when (cell.kind) {
                "favoriteTrack" -> if (SyncCategory.FAVOURITES in categories) {
                    val track = deserializePortableTrack(cell.payload, isFavorite = true) ?: continue
                    val existing = trackDao.getTrackById(track.id)
                    if (existing == null) {
                        trackDao.upsertTrack(track)
                    } else {
                        trackDao.setFavorite(track.id, true)
                    }
                }
                "recentTrack" -> if (SyncCategory.RECENT in categories) {
                    val track = deserializePortableTrack(cell.payload, isFavorite = false) ?: continue
                    val existing = trackDao.getTrackById(track.id)
                    if (existing == null) {
                        trackDao.upsertTrack(track)
                    } else if (track.lastPlayedTimestamp > existing.lastPlayedTimestamp) {
                        trackDao.upsertTrack(
                            existing.copy(
                                playCount = maxOf(existing.playCount, track.playCount),
                                lastPlayedTimestamp = track.lastPlayedTimestamp
                            )
                        )
                    }
                }
                "playlistFolder" -> if (SyncCategory.PLAYLISTS in categories) {
                    playlistDao.upsertFolder(
                        PlaylistFolderEntity(
                            id = cell.payload.getString("id"),
                            name = cell.payload.getString("name"),
                            createdAt = cell.payload.optLong("createdAt", System.currentTimeMillis()),
                            sortOrder = cell.payload.optInt("sortOrder", 0)
                        )
                    )
                }
                "playlist" -> if (SyncCategory.PLAYLISTS in categories) {
                    val pId = cell.payload.getString("id")
                    val tracksArr = cell.payload.optJSONArray("tracks") ?: JSONArray()
                    val tracks = (0 until tracksArr.length()).mapNotNull { idx ->
                        deserializePortableTrack(tracksArr.optJSONObject(idx) ?: return@mapNotNull null, false)
                    }
                    tracks.forEach { incoming ->
                        val existing = trackDao.getTrackById(incoming.id)
                        if (existing == null) trackDao.upsertTrack(incoming)
                    }
                    playlistDao.upsertPlaylist(
                        PlaylistEntity(
                            id = pId,
                            name = cell.payload.getString("name"),
                            description = cell.payload.optString("description"),
                            trackCount = tracks.size,
                            createdAt = cell.payload.optLong("createdAt", System.currentTimeMillis()),
                            isSmart = false,
                            smartRule = null,
                            folderId = cell.payload.optString("folderId").takeIf { it.isNotBlank() && it != "null" },
                            isPinned = cell.payload.optBoolean("isPinned", false),
                            pinnedOrder = cell.payload.optInt("pinnedOrder", 0),
                            artworkUri = cell.payload.optString("artworkUri").takeIf { it.isNotBlank() && it != "null" },
                            sourceType = cell.payload.optString("sourceType", PlaylistSourceType.USER_CREATED.name),
                            externalId = cell.payload.optString("externalId").takeIf { it.isNotBlank() && it != "null" }
                        )
                    )
                    tracks.forEachIndexed { pos, t ->
                        playlistDao.addTrackToPlaylist(PlaylistTrackCrossRef(pId, t.id, pos))
                    }
                    playlistDao.updatePlaylistTrackCount(pId)
                }
                "favoriteRadio" -> if (SyncCategory.RADIO in categories) {
                    val stationId = cell.payload.optString("id")
                    if (stationId.isNotBlank()) radioDao.setFavorite(stationId, true)
                }
                "searchQuery" -> if (SyncCategory.SEARCHES in categories) {
                    val q = cell.payload.optString("query").trim()
                    if (q.isNotEmpty()) {
                        searchDao.upsertQuery(SearchHistoryEntity(q, cell.payload.optLong("timestamp", System.currentTimeMillis())))
                    }
                }
                "recapMonth" -> if (SyncCategory.RECAP in categories) {
                    val monthKey = cell.payload.optString("monthKey")
                    val totalSeconds = cell.payload.optLong("totalSeconds", 0L)
                    val songsArr = cell.payload.optJSONArray("songs") ?: JSONArray()
                    val songs = buildList {
                        for (i in 0 until songsArr.length()) {
                            val s = songsArr.optJSONObject(i) ?: continue
                            add(
                                SongListenStat(
                                    trackId = s.getString("trackId"),
                                    title = s.optString("title"),
                                    artist = s.optString("artist"),
                                    artworkUrl = s.optString("artworkUrl").takeIf { it.isNotBlank() && it != "null" },
                                    durationMs = s.optLong("durationMs", 0L),
                                    playCount = s.optInt("playCount", 0),
                                    totalSeconds = s.optLong("totalSeconds", 0L),
                                    lastPlayedMs = s.optLong("lastPlayedMs", 0L)
                                )
                            )
                        }
                    }
                    if (monthKey.isNotBlank()) {
                        importedMonths += MonthlyListenStats(monthKey, totalSeconds, songs)
                    }
                }
            }
        }

        if (importedMonths.isNotEmpty()) {
            statsRepository.mergeImportedMonths(importedMonths)
        }
    }

    private fun serializePortableTrack(t: TrackEntity): JSONObject = JSONObject()
        .put("id", t.id)
        .put("title", t.title)
        .put("artist", t.artist)
        .put("album", t.album)
        .put("durationMs", t.durationMs)
        .put("mediaUri", t.mediaUri)
        .put("artworkUri", t.artworkUri ?: JSONObject.NULL)
        .put("sourceType", t.sourceType)
        .put("externalId", t.externalId ?: JSONObject.NULL)
        .put("channelId", t.channelId ?: JSONObject.NULL)

    private fun deserializePortableTrack(obj: JSONObject, isFavorite: Boolean): TrackEntity? {
        val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
        val mediaUri = obj.optString("mediaUri").takeIf { it.isNotBlank() } ?: return null
        return TrackEntity.fromDomain(
            Track(
                id = id,
                title = obj.optString("title", "Unknown"),
                artist = obj.optString("artist", "Unknown Artist"),
                album = obj.optString("album"),
                durationMs = obj.optLong("durationMs", 0L),
                mediaUri = Uri.parse(mediaUri),
                artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() && it != "null" }?.let { Uri.parse(it) },
                sourceType = runCatching { AudioSourceType.valueOf(obj.optString("sourceType")) }
                    .getOrDefault(AudioSourceType.ONLINE_STREAM),
                isFavorite = isFavorite,
                playCount = obj.optInt("playCount", 0),
                lastPlayedTimestamp = obj.optLong("lastPlayedTimestamp", 0L),
                externalId = obj.optString("externalId").takeIf { it.isNotBlank() && it != "null" },
                channelId = obj.optString("channelId").takeIf { it.isNotBlank() && it != "null" },
                canDownload = true
            )
        )
    }

    private fun postLanJson(hostAddress: String, port: Int, path: String, body: JSONObject): JSONObject? {
        return runCatching {
            val addr = InetAddress.getByName(hostAddress)
            require(addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress) {
                "Refusing LAN sync to non-local host: $hostAddress"
            }
            val payloadBytes = body.toString().toByteArray(Charsets.UTF_8)
            Socket().use { sock ->
                sock.connect(InetSocketAddress(addr, port), 10_000)
                sock.soTimeout = 25_000
                val headers = (
                    "POST $path HTTP/1.1\r\n" +
                        "Host: $hostAddress:$port\r\n" +
                        "Content-Type: application/json; charset=utf-8\r\n" +
                        "Content-Length: ${payloadBytes.size}\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(Charsets.US_ASCII)
                val out = sock.getOutputStream()
                out.write(headers)
                out.write(payloadBytes)
                out.flush()

                val input = BufferedInputStream(sock.getInputStream())
                val raw = LanHttpWire.readHttpMessage(input) ?: return@runCatching null
                val text = raw.third
                if (text.isBlank()) null else JSONObject(text)
            }
        }.onFailure { err ->
            Log.w(TAG, "LAN sync POST $path failed: ${err.message}")
        }.getOrNull()
    }

    internal fun readHttpRequest(input: BufferedInputStream): Triple<String, String, String>? =
        LanHttpWire.readHttpRequest(input)

    private fun getDirectedBroadcastAddresses(): List<InetAddress> {
        val result = mutableListOf<InetAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (addr in iface.interfaceAddresses) {
                    if (addr.address is Inet4Address && addr.broadcast != null) {
                        result += addr.broadcast
                    }
                }
            }
        }
        return result
    }

    companion object {
        private const val TAG = "MelosLocalSync"
        const val DISCOVERY_PORT = 45454
    }
}

internal object LanHttpWire {
    fun readHttpRequest(input: BufferedInputStream): Triple<String, String, String>? {
        val msg = readHttpMessage(input) ?: return null
        val requestLine = msg.first.split(" ")
        if (requestLine.size < 2) return null
        val method = requestLine[0].uppercase(Locale.US)
        val path = requestLine[1].substringBefore("?")
        return Triple(method, path, msg.third)
    }

    fun readHttpMessage(input: BufferedInputStream): Triple<String, String, String>? {
        val headerBuf = ByteArrayOutputStream()
        var w0 = 0
        var w1 = 0
        var w2 = 0
        var w3 = 0
        var cur: Int
        var headerBytes = 0
        var foundEnd = false
        while (input.read().also { cur = it } != -1) {
            headerBuf.write(cur)
            headerBytes++
            if (headerBytes > 32 * 1024) return null
            w0 = w1
            w1 = w2
            w2 = w3
            w3 = cur
            if (headerBytes >= 4 && w0 == '\r'.code && w1 == '\n'.code && w2 == '\r'.code && w3 == '\n'.code) {
                foundEnd = true
                break
            }
        }
        if (!foundEnd) return null
        val headerStr = String(headerBuf.toByteArray(), Charsets.US_ASCII)
        val lines = headerStr.split("\r\n")
        val firstLine = lines.firstOrNull()?.takeIf { it.isNotBlank() } ?: return null

        val contentLength = lines
            .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
            ?.substringAfter(":")?.trim()?.toIntOrNull() ?: 0

        if (contentLength < 0 || contentLength > SyncCrypto.MAX_SYNC_BYTES) return null

        val bodyBytes = ByteArray(contentLength)
        var offset = 0
        while (offset < contentLength) {
            val read = input.read(bodyBytes, offset, contentLength - offset)
            if (read == -1) break
            offset += read
        }
        if (offset < contentLength) return null
        return Triple(firstLine, headerStr, String(bodyBytes, 0, offset, Charsets.UTF_8))
    }
}
