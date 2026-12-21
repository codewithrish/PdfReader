package com.codewithrish.pdfreader.ui.screen.onesend

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.multiplatform.OneSendDevice
import com.codewithrish.pdfreader.multiplatform.OneSendFileMeta
import com.codewithrish.pdfreader.multiplatform.OneSendMode
import com.codewithrish.pdfreader.multiplatform.OneSendOffer
import com.codewithrish.pdfreader.multiplatform.OneSendOfferResponse
import com.codewithrish.pdfreader.multiplatform.OneSendPairRequest
import com.codewithrish.pdfreader.multiplatform.OneSendPairResponse
import com.codewithrish.pdfreader.multiplatform.OneSendProtocol
import com.codewithrish.pdfreader.multiplatform.OneSendRoute
import com.codewithrish.pdfreader.multiplatform.OneSendTrustState
import com.codewithrish.pdfreader.multiplatform.OneSendUploadAck
import com.codewithrish.pdfreader.multiplatform.OneSendVisibility
import com.codewithrish.pdfreader.multiplatform.defaultInitials
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.security.SecureRandom
import java.io.BufferedInputStream
import java.io.File
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

internal data class AndroidQueuedFile(
    val id: String,
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256Hex: String,
)

internal data class AndroidPendingOffer(
    val offer: OneSendOffer,
    val decision: CompletableDeferred<OneSendOfferResponse>,
)

internal data class AndroidPendingPair(
    val peer: OneSendDevice,
    val reply: CompletableDeferred<OneSendPairResponse>,
)

internal const val ONE_SEND_QUEUE_LIMIT = 100

internal data class AndroidTransferProgress(
    val id: String,
    val title: String,
    val peerName: String,
    val isIncoming: Boolean,
    val transferredBytes: Long,
    val totalBytes: Long,
    val bytesPerSecond: Double,
    val paused: Boolean = false,
    val resumed: Boolean = false,
    val completed: Boolean = false,
    val failedMessage: String? = null,
    val sha256Verified: Boolean = false,
    val routeLabel: String = "",
    val fileNumber: Int = 0,
    val fileCount: Int = 0,
    val awaitingAcceptance: Boolean = false,
) {
    val fraction: Float get() = if (totalBytes <= 0L) (if (completed) 1f else 0f) else (transferredBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    val percent: Int get() = (fraction * 100f).toInt()
}

internal data class AndroidHistoryItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val detail: String,
    val route: OneSendRoute,
    val verified: Boolean,
    val savedUri: Uri? = null,
)

internal data class OneSendUiState(
    val mode: OneSendMode = OneSendMode.NEARBY,
    val visibility: OneSendVisibility = OneSendVisibility.EVERYONE,
    val trustedIds: Set<String> = emptySet(),
    val peers: List<OneSendDevice> = emptyList(),
    val selectedPeerId: String? = null,
    val queuedFiles: List<AndroidQueuedFile> = emptyList(),
    val sharedText: String = "",
    val pendingOffer: AndroidPendingOffer? = null,
    val pendingPair: AndroidPendingPair? = null,
    val connectedPeer: OneSendDevice? = null,
    val connecting: Boolean = false,
    val listening: Boolean = false,
    val activeTransfer: AndroidTransferProgress? = null,
    val history: List<AndroidHistoryItem> = emptyList(),
    val pairingPin: String = OneSendController.randomPin(),
    val localHost: String = OneSendController.detectLocalIPv4(),
    val listeningPort: Int = OneSendProtocol.DEFAULT_PORT,
    val statusNote: String = "",
) {
    val formattedPin: String get() = OneSendProtocol.formatPin(pairingPin)
    val pairingQr: String get() = if (listening) OneSendProtocol.pairingQr(localHost, listeningPort, pairingPin) else ""
    val shareUrl: String get() = OneSendProtocol.browserShareUrl(localHost, listeningPort, pairingPin)
    val totalQueuedBytes: Long get() = queuedFiles.sumOf { it.sizeBytes }
    val selectedPeer: OneSendDevice? get() = peers.firstOrNull { it.id == selectedPeerId } ?: peers.firstOrNull()
}

internal class OneSendController(private val appContext: Context) {
    private val prefs = appContext.getSharedPreferences("onesend_prefs", Context.MODE_PRIVATE)
    private val deviceId: String = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("device_id", it).apply()
    }
    private val deviceName: String = "${Build.MANUFACTURER.replaceFirstChar(Char::uppercase)} ${Build.MODEL}".take(28)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsd = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val inboxDir = File(appContext.cacheDir, "onesend-inbox").apply { mkdirs() }
    private val acceptedOffers = ConcurrentHashMap<String, OneSendOffer>()

    @Volatile private var session: Pair<OneSendDevice, String>? = null
    private val waitingPair = java.util.concurrent.atomic.AtomicReference<AndroidPendingPair?>()
    private val waitingOffer = java.util.concurrent.atomic.AtomicReference<AndroidPendingOffer?>()
    private var pairJob: Job? = null
    @Volatile private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var sendJob: Job? = null
    @Volatile private var pauseRequested = false
    private var registered = false
    @Volatile private var discovering = false
    private var lastOutgoing: OutgoingResume? = null

    private data class OutgoingResume(
        val peer: OneSendDevice,
        val offer: OneSendOffer,
        val files: List<AndroidQueuedFile>,
        val fileIndex: Int,
        val offset: Long,
    )

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<OneSendUiState> = _state.asStateFlow()

    private val registrationListener = object : NsdManager.RegistrationListener {
        override fun onServiceRegistered(info: NsdServiceInfo) = Unit
        override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
        override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
    }

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { discovering = false }
        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { discovering = false }
        override fun onDiscoveryStarted(serviceType: String) { discovering = true }
        override fun onDiscoveryStopped(serviceType: String) { discovering = false }
        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (!serviceInfo.serviceType.contains("_onesend._tcp")) return
            try {
                @Suppress("DEPRECATION")
                nsd?.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val attrs = resolved.attributes
                        val peerId = attrs["id"]?.decodeToString().orEmpty()
                        if (peerId.isEmpty() || peerId == deviceId) return
                        val host = attrs["host"]?.decodeToString()?.takeIf(OneSendProtocol::isLocalIPv4)
                            ?: resolved.host?.hostAddress?.takeIf(OneSendProtocol::isLocalIPv4) ?: return
                        val os = attrs["os"]?.decodeToString() ?: "Device"
                        val name = attrs["name"]?.decodeToString() ?: resolved.serviceName
                        val device = OneSendDevice(
                            id = peerId,
                            name = name,
                            os = os,
                            host = host,
                            port = resolved.port,
                            initials = defaultInitials(os),
                            trusted = peerId in _state.value.trustedIds,
                        )
                        _state.update { curr ->
                            if (curr.peers.any { it.id == device.id }) curr
                            else curr.copy(
                                peers = curr.peers + device,
                                selectedPeerId = curr.selectedPeerId ?: device.id,
                            )
                        }
                    }
                })
            } catch (_: Exception) {
                // Concurrent resolve calls can be rejected transiently by NsdManager.
            }
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            _state.update { curr -> curr.copy(peers = curr.peers.filterNot { it.name == serviceInfo.serviceName }) }
        }
    }

    private fun loadInitialState(): OneSendUiState {
        val raw = prefs.getString("trust_state", null)
        val trust = if (raw != null) OneSendProtocol.decodeTrustState(raw) else OneSendTrustState()
        return OneSendUiState(
            trustedIds = trust.deviceIds,
            visibility = trust.visibility,
        )
    }

    fun start() {
        if (serverJob?.isActive == true) return
        _state.update { it.copy(localHost = detectLocalIPv4()) }
        serverJob = scope.launch {
            try {
                val socket = runCatching { ServerSocket(OneSendProtocol.DEFAULT_PORT) }
                    .getOrElse { ServerSocket(0) }
                serverSocket = socket
                val port = socket.localPort
                _state.update { it.copy(listeningPort = port, listening = true) }
                if (_state.value.visibility != OneSendVisibility.OFF) {
                    registerNsd(port)
                    startDiscovery()
                }
                while (!socket.isClosed) {
                    val client = socket.accept()
                    launch { handleClient(client) }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (serverSocket?.isClosed != true) {
                    NonFatal.report("onesend_server", error)
                    _state.update { it.copy(statusNote = "Could not open OneSend on this network.", listening = false) }
                }
            }
        }
    }

    fun stop() {
        clearSession()
        _state.update { it.copy(listening = false) }
        sendJob?.cancel()
        stopNsd()
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        scope.cancel()
    }

    fun refreshDiscovery() {
        _state.update { it.copy(peers = emptyList(), localHost = detectLocalIPv4()) }
        stopDiscoveryOnly()
        if (_state.value.visibility != OneSendVisibility.OFF) startDiscovery()
    }

    fun setMode(mode: OneSendMode) { _state.update { it.copy(mode = mode) } }

    fun setSharedText(text: String) { _state.update { it.copy(sharedText = text.trim().take(16_384)) } }

    fun selectPeer(id: String) { _state.update { it.copy(selectedPeerId = id) } }

    fun clearQueue() { _state.update { it.copy(queuedFiles = emptyList(), sharedText = "") } }

    fun cycleVisibility() {
        val next = when (_state.value.visibility) {
            OneSendVisibility.EVERYONE -> OneSendVisibility.TRUSTED_ONLY
            OneSendVisibility.TRUSTED_ONLY -> OneSendVisibility.OFF
            OneSendVisibility.OFF -> OneSendVisibility.EVERYONE
        }
        _state.update { it.copy(visibility = next) }
        persistTrust()
        if (next == OneSendVisibility.OFF) {
            disconnect()
            stopNsd()
        } else {
            val port = serverSocket?.localPort ?: return
            registerNsd(port)
            startDiscovery()
        }
    }

    fun addFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val candidates = uris.take(ONE_SEND_QUEUE_LIMIT - state.value.queuedFiles.size)
            val added = candidates.mapNotNull { uri ->
                runCatching {
                    val (name, _) = queryMeta(uri)
                    val mime = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
                    val (size, sha) = readFileDigest(uri)
                    AndroidQueuedFile(UUID.randomUUID().toString(), uri, OneSendProtocol.sanitizeFileName(name), mime, size, sha)
                }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            }
            _state.update {
                it.copy(queuedFiles = (it.queuedFiles + added).take(ONE_SEND_QUEUE_LIMIT),
                    statusNote = if (added.size < candidates.size) "Some selected files could not be read." else "")
            }
        }
    }

    fun acceptPendingOffer(trustSender: Boolean) {
        val pending = waitingOffer.getAndSet(null) ?: return
        if (trustSender) {
            _state.update { it.copy(trustedIds = it.trustedIds + pending.offer.senderId) }
            persistTrust()
        }
        acceptedOffers[pending.offer.transferId] = pending.offer
        val offsets = pending.offer.files.associate { file ->
            val part = File(inboxDir, "${pending.offer.transferId}-${file.id}.part")
            file.id to OneSendProtocol.computeResumeOffset(if (part.exists()) part.length() else 0L, file.sizeBytes)
        }
        _state.update { it.copy(pendingOffer = null) }
        if (pending.offer.files.isEmpty() && !pending.offer.textSnippet.isNullOrBlank()) {
            copyToClipboard(pending.offer.textSnippet.orEmpty())
            val snippet = pending.offer.textSnippet.orEmpty()
            _state.update {
                it.copy(
                    history = listOf(AndroidHistoryItem(title = "Text snippet", detail = "From ${pending.offer.senderName} · Copied", route = OneSendRoute.TEXT, verified = true)) + it.history,
                    activeTransfer = AndroidTransferProgress(
                        id = pending.offer.transferId,
                        title = "Text snippet",
                        peerName = pending.offer.senderName,
                        isIncoming = true,
                        transferredBytes = snippet.length.toLong(),
                        totalBytes = snippet.length.toLong(),
                        bytesPerSecond = 0.0,
                        completed = true,
                        sha256Verified = true,
                        routeLabel = "Clipboard",
                    ),
                )
            }
        }
        pending.decision.complete(OneSendOfferResponse(accepted = true, trusted = pending.offer.senderId in _state.value.trustedIds, resumeOffsets = offsets))
    }

    fun declinePendingOffer() {
        val pending = waitingOffer.getAndSet(null) ?: return
        _state.update { it.copy(pendingOffer = null) }
        pending.decision.complete(OneSendOfferResponse(accepted = false, reason = "Declined on device"))
    }

    fun connectNearby(code: String? = null) {
        val peer = state.value.selectedPeer ?: run {
            _state.update { it.copy(statusNote = "Select the other device in Nearby first.") }
            return
        }
        connect(peer.host, peer.port, code)
    }

    fun connectAddress(host: String, port: Int, code: String) = connect(host, port, code)

    fun connectQr(value: String) {
        val target = OneSendProtocol.parsePairingQr(value)
        if (target == null) {
            _state.update { it.copy(statusNote = "Scan a OneSend pairing QR from the other device.") }
            return
        }
        connect(target.host, target.port, target.code)
    }

    private fun connect(host: String, port: Int, code: String?) {
        if (pairJob?.isActive == true || session != null) return
        val snapshot = state.value
        if (!snapshot.listening || snapshot.visibility == OneSendVisibility.OFF ||
            !OneSendProtocol.isLocalIPv4(host) || port !in 1..65535 ||
            (code != null && !OneSendProtocol.isPairCode(code)) ||
            (host == snapshot.localHost && port == snapshot.listeningPort)
        ) {
            _state.update { it.copy(statusNote = "Check the device address, code and Wi-Fi connection.") }
            return
        }
        _state.update { it.copy(connecting = true, statusNote = "Waiting for the other device to accept.") }
        pairJob = scope.launch {
            try {
                val request = OneSendPairRequest(deviceId, deviceName, "Android", snapshot.listeningPort, code)
                val reply = requestOneSend(host, port, "POST", "/api/pair",
                    OneSendProtocol.encodePairRequest(request).encodeToByteArray(), timeoutMs = 50_000)
                val result = OneSendProtocol.parsePairResponse(reply.body)
                val remote = result?.peer
                ensureActive()
                if (reply.status == 200 && result?.accepted == true && remote != null && remote.id != deviceId) {
                    setConnected(remote.copy(host = host, port = port), result.session)
                } else {
                    _state.update { it.copy(statusNote = result?.reason?.ifBlank { null } ?: "Could not connect to the other device.") }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: IOException) {
                _state.update { it.copy(statusNote = "The other device did not respond. Check that OneSend is open on both devices.") }
            } catch (error: Exception) {
                NonFatal.report("onesend_connect", error)
                _state.update { it.copy(statusNote = "Could not connect to the other device.") }
            } finally {
                _state.update { it.copy(connecting = false) }
            }
        }
    }

    private fun setConnected(peer: OneSendDevice, token: String) {
        session = peer to token
        _state.update { it.copy(connectedPeer = peer, statusNote = "") }
    }

    fun decidePair(accept: Boolean) {
        val pending = waitingPair.getAndSet(null) ?: return
        _state.update { it.copy(pendingPair = null) }
        if (!accept || session != null) {
            pending.reply.complete(OneSendPairResponse(false, reason = "Connection declined."))
            return
        }
        val snapshot = state.value
        val token = UUID.randomUUID().toString()
        setConnected(pending.peer, token)
        val self = OneSendDevice(deviceId, deviceName, "Android", snapshot.localHost, snapshot.listeningPort)
        pending.reply.complete(OneSendPairResponse(true, self, token))
    }

    fun disconnect() {
        val remote = clearSession() ?: return
        scope.launch {
            runCatching {
                requestOneSend(remote.first.host, remote.first.port, "POST", "/api/disconnect",
                    ByteArray(0), session = remote.second, timeoutMs = 3_000)
            }
        }
    }

    private fun clearSession(): Pair<OneSendDevice, String>? {
        val prior = session
        session = null
        pairJob?.cancel()
        sendJob?.cancel()
        lastOutgoing = null
        decidePair(false)
        declinePendingOffer()
        acceptedOffers.clear()
        val nextPin = if (prior == null) null else randomPin()
        _state.update {
            it.copy(
                connectedPeer = null,
                connecting = false,
                activeTransfer = null,
                statusNote = "",
                pairingPin = nextPin ?: it.pairingPin,
            )
        }
        return prior
    }

    fun sendToSelectedPeer() {
        val snapshot = _state.value
        val peer = snapshot.connectedPeer ?: run {
            _state.update { it.copy(statusNote = "Connect the other device before sending.") }
            return
        }
        if (snapshot.queuedFiles.isEmpty() && snapshot.sharedText.isBlank()) {
            _state.update { it.copy(statusNote = "Add a file or text snippet to send.") }
            return
        }
        val offer = OneSendOffer(
            transferId = UUID.randomUUID().toString(),
            senderId = deviceId,
            senderName = deviceName,
            senderOs = "Android",
            files = snapshot.queuedFiles.map { OneSendFileMeta(it.id, it.name, it.mimeType, it.sizeBytes, it.sha256Hex) },
            textSnippet = snapshot.sharedText.ifBlank { null },
            createdAtMs = System.currentTimeMillis(),
        )
        startSend(peer, offer, snapshot.queuedFiles, 0, 0L, false)
    }

    fun togglePauseOutgoing() {
        val active = _state.value.activeTransfer ?: return
        if (active.isIncoming || active.completed) return
        if (active.paused) {
            val resume = lastOutgoing ?: return
            startSend(resume.peer, resume.offer, resume.files, resume.fileIndex, resume.offset, true)
        } else {
            pauseRequested = true
            sendJob?.cancel()
            _state.update { it.copy(activeTransfer = active.copy(paused = true, resumed = true)) }
        }
    }

    private fun startSend(
        peer: OneSendDevice,
        offer: OneSendOffer,
        files: List<AndroidQueuedFile>,
        startIndex: Int,
        startOffset: Long,
        resumed: Boolean,
    ) {
        if (sendJob?.isActive == true) return
        val token = session?.takeIf { it.first.id == peer.id }?.second ?: return
        lastOutgoing = OutgoingResume(peer, offer, files, startIndex, startOffset)
        pauseRequested = false
        val total = maxOf(offer.totalBytes, offer.textSnippet?.length?.toLong() ?: 0L)
        _state.update {
            it.copy(
                statusNote = "",
                activeTransfer = AndroidTransferProgress(
                    id = offer.transferId,
                    title = offer.summaryTitle,
                    peerName = peer.name,
                    isIncoming = false,
                    transferredBytes = 0L,
                    totalBytes = total,
                    bytesPerSecond = 0.0,
                    resumed = resumed,
                    fileNumber = if (files.isEmpty()) 0 else startIndex + 1,
                    fileCount = files.size,
                    awaitingAcceptance = true,
                ),
            )
        }
        sendJob = scope.launch {
            try {
                val offerReply = requestOneSend(peer.host, peer.port, "POST", "/api/offer",
                    OneSendProtocol.encodeOffer(offer).encodeToByteArray(), session = token, timeoutMs = 50_000)
                ensureActive()
                val decision = OneSendProtocol.parseOfferResponse(offerReply.body)
                    ?: throw IOException("The other device could not accept the transfer.")
                if (!decision.accepted) {
                    _state.update { it.copy(activeTransfer = it.activeTransfer?.copy(failedMessage = decision.reason.ifBlank { "Declined" })) }
                    return@launch
                }
                _state.update { it.copy(activeTransfer = it.activeTransfer?.copy(awaitingAcceptance = false)) }
                if (files.isEmpty()) {
                    _state.update {
                        it.copy(
                            activeTransfer = it.activeTransfer?.copy(transferredBytes = total, completed = true, sha256Verified = true),
                            history = listOf(AndroidHistoryItem(title = "Text snippet", detail = "Sent to ${peer.name}", route = OneSendRoute.TEXT, verified = true)) + it.history,
                        )
                    }
                    return@launch
                }
                val startedAt = System.currentTimeMillis()
                var cumulative = files.take(startIndex).sumOf { it.sizeBytes }
                var lastVerified = true
                for (i in startIndex until files.size) {
                    val file = files[i]
                    _state.update { it.copy(activeTransfer = it.activeTransfer?.copy(fileNumber = i + 1)) }
                    val remoteOffset = decision.resumeOffsets[file.id] ?: 0L
                    require(remoteOffset in 0..file.sizeBytes)
                    var offset = remoteOffset
                    cumulative += offset
                    val input = appContext.contentResolver.openInputStream(file.uri)
                        ?: throw IOException("The selected file is unavailable.")
                    input.use { stream ->
                        var skipped = 0L
                        while (skipped < offset) {
                            val step = stream.skip(offset - skipped)
                            if (step <= 0L) {
                                if (stream.read() < 0) throw IOException("The selected file changed. Choose it again.")
                                skipped++
                            } else skipped += step
                        }
                        val buffer = ByteArray(OneSendProtocol.CHUNK_SIZE_BYTES)
                        while (offset < file.sizeBytes || file.sizeBytes == 0L) {
                            if (pauseRequested) {
                                lastOutgoing = OutgoingResume(peer, offer, files, i, offset)
                                return@launch
                            }
                            val read = stream.read(buffer)
                            if (read <= 0 && file.sizeBytes > 0L) throw IOException("The selected file changed. Choose it again.")
                            val count = maxOf(0, read)
                            val path = "/api/upload/${offer.transferId}/${file.id}?offset=$offset"
                            val upload = requestOneSend(peer.host, peer.port, "PUT", path, buffer, length = count, session = token)
                            ensureActive()
                            val ack = OneSendProtocol.parseUploadAck(upload.body)
                            val expected = offset + count
                            if (upload.status != 200 || ack == null || ack.fileId != file.id ||
                                ack.receivedBytes != expected ||
                                (expected == file.sizeBytes && (!ack.completed || !ack.sha256Verified))
                            ) throw IOException("The other device could not verify or save the file.")
                            if (ack.completed) lastVerified = lastVerified && ack.sha256Verified
                            offset = expected
                            cumulative += count
                            val elapsedSec = maxOf(0.05, (System.currentTimeMillis() - startedAt) / 1000.0)
                            lastOutgoing = OutgoingResume(peer, offer, files, i, offset)
                            _state.update {
                                it.copy(
                                    activeTransfer = it.activeTransfer?.copy(
                                        transferredBytes = minOf(total, cumulative),
                                        bytesPerSecond = cumulative / elapsedSec,
                                        resumed = resumed || remoteOffset > 0L,
                                    ),
                                )
                            }
                            if (file.sizeBytes == 0L) break
                        }
                    }
                }
                lastOutgoing = null
                val route = OneSendProtocol.classifyRoute(files.first().name, files.first().mimeType)
                _state.update {
                    it.copy(
                        activeTransfer = it.activeTransfer?.copy(transferredBytes = total, completed = true, sha256Verified = lastVerified),
                        history = listOf(AndroidHistoryItem(title = offer.summaryTitle, detail = "Sent to ${peer.name} · ${OneSendProtocol.formatBytes(total)}", route = route, verified = lastVerified)) + it.history,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (!pauseRequested) {
                    NonFatal.report("onesend_send", error)
                    _state.update { it.copy(activeTransfer = it.activeTransfer?.copy(failedMessage = "Transfer interrupted")) }
                }
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                val input = BufferedInputStream(s.getInputStream())
                s.soTimeout = 12_000
                val lines = input.readOneSendHeaders()
                val reqParts = lines.firstOrNull()?.split(" ") ?: return
                if (reqParts.size < 2) return
                val method = reqParts[0]
                val rawTarget = reqParts[1]
                val path = rawTarget.substringBefore('?')
                val query = parseQuery(rawTarget.substringAfter('?', ""))
                val headers = lines.drop(1).mapNotNull { line ->
                    val idx = line.indexOf(':')
                    if (idx > 0) line.substring(0, idx).lowercase() to line.substring(idx + 1).trim() else null
                }.toMap()
                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                val limit = if (method == "PUT") OneSendProtocol.CHUNK_SIZE_BYTES else OneSendProtocol.MAX_CONTROL_BYTES
                if (contentLength !in 0..limit) {
                    writeResponse(s, 400, "text/plain", ByteArray(0))
                    return
                }
                val body = input.readOneSendBody(contentLength)

                routeRequest(s, method, path, query, headers, body)
            }.onFailure { error ->
                if (error is CancellationException) throw error
            }
        }
    }

    private suspend fun routeRequest(
        socket: Socket,
        method: String,
        path: String,
        query: Map<String, String>,
        headers: Map<String, String>,
        body: ByteArray,
    ) {
        val snap = _state.value
        when {
            method == "GET" && path == "/api/info" -> {
                val json = """{"id":"$deviceId","name":"$deviceName","os":"Android","v":"1"}"""
                writeResponse(socket, 200, "application/json", json.toByteArray())
            }
            method == "GET" && (path == "/" || path.startsWith("/s/")) -> {
                if (path != "/s/${snap.pairingPin}") {
                    writeResponse(socket, 403, "text/plain", "Invalid code.".toByteArray())
                    return
                }
                val metas = snap.queuedFiles.map { OneSendFileMeta(it.id, it.name, it.mimeType, it.sizeBytes, it.sha256Hex) }
                val html = OneSendProtocol.browserShareHtml(deviceName, snap.pairingPin, metas, snap.sharedText.ifBlank { null })
                writeResponse(socket, 200, "text/html; charset=utf-8", html.toByteArray())
            }
            method == "GET" && path.startsWith("/api/download/") -> {
                val segs = path.split("/").filter(String::isNotEmpty)
                val idx = segs.getOrNull(3)?.toIntOrNull()
                if (segs.size < 4 || segs[2] != snap.pairingPin || idx == null || idx !in snap.queuedFiles.indices) {
                    writeResponse(socket, 404, "text/plain", "Not found".toByteArray())
                    return
                }
                val file = snap.queuedFiles[idx]
                val data = appContext.contentResolver.openInputStream(file.uri)?.use { it.readBytes() } ?: run {
                    writeResponse(socket, 500, "text/plain", "Could not read".toByteArray())
                    return
                }
                val start = OneSendProtocol.parseRangeStart(headers["range"], data.size.toLong()).toInt()
                val slice = data.copyOfRange(start, data.size)
                val extra = buildMap {
                    put("Content-Disposition", "attachment; filename=\"${file.name}\"")
                    put("Accept-Ranges", "bytes")
                    if (start > 0) put("Content-Range", "bytes $start-${data.size - 1}/${data.size}")
                }
                writeResponse(socket, if (start > 0) 206 else 200, file.mimeType, slice, extra)
            }
            method == "POST" && path == "/api/pair" -> {
                val request = OneSendProtocol.parsePairRequest(body.decodeToString())
                val host = socket.inetAddress.hostAddress
                val denied = when {
                    request == null || host == null || !OneSendProtocol.isLocalIPv4(host) || request.id == deviceId ->
                        "Invalid pairing request."
                    snap.visibility == OneSendVisibility.OFF -> "The other device has turned off pairing."
                    request.code != null && request.code != snap.pairingPin -> "That code did not match. Check the other device."
                    request.code == null && snap.visibility == OneSendVisibility.TRUSTED_ONLY && request.id !in snap.trustedIds ->
                        "Use the QR or six-digit code to connect."
                    session != null || snap.connecting -> "The other device is already connecting or connected."
                    else -> null
                }
                val response = if (denied != null || request == null || host == null) {
                    OneSendPairResponse(false, reason = denied ?: "Invalid pairing request.")
                } else {
                    val peer = OneSendDevice(request.id, request.name, request.os, host, request.port)
                    val pending = AndroidPendingPair(peer, CompletableDeferred())
                    if (!waitingPair.compareAndSet(null, pending)) {
                        OneSendPairResponse(false, reason = "The other device is handling another request.")
                    } else {
                        _state.update { it.copy(pendingPair = pending) }
                        try {
                            withTimeoutOrNull(OneSendProtocol.PAIRING_TIMEOUT_MS) { pending.reply.await() }
                                ?: OneSendPairResponse(false, reason = "Connection request timed out.")
                        } finally {
                            waitingPair.compareAndSet(pending, null)
                            _state.update { if (it.pendingPair === pending) it.copy(pendingPair = null) else it }
                        }
                    }
                }
                writeResponse(socket, 200, "application/json", OneSendProtocol.encodePairResponse(response).encodeToByteArray())
            }
            method == "POST" && path == "/api/disconnect" -> {
                val connected = session
                if (connected != null && connected.second == headers["x-onesend-session"] &&
                    connected.first.host == socket.inetAddress.hostAddress
                ) {
                    clearSession()
                    writeResponse(socket, 200, "text/plain", ByteArray(0))
                } else writeResponse(socket, 403, "text/plain", ByteArray(0))
            }
            method == "POST" && path == "/api/offer" -> {
                val offer = OneSendProtocol.parseOffer(body.decodeToString())
                val connected = session
                if (offer == null || !OneSendProtocol.isValidOffer(offer) ||
                    connected == null || connected.first.id != offer.senderId ||
                    headers["x-onesend-session"] != connected.second ||
                    socket.inetAddress.hostAddress != connected.first.host
                ) {
                    val denied = OneSendOfferResponse(false, false, "Connect with OneSend before sending.")
                    writeResponse(socket, 200, "application/json", OneSendProtocol.encodeOfferResponse(denied).toByteArray())
                    return
                }
                if (acceptedOffers[offer.transferId]?.senderId == offer.senderId) {
                    acceptedOffers[offer.transferId] = offer
                    val offsets = offer.files.associate { file ->
                        val part = File(inboxDir, "${offer.transferId}-${file.id}.part")
                        file.id to OneSendProtocol.computeResumeOffset(if (part.exists()) part.length() else 0L, file.sizeBytes)
                    }
                    val auto = OneSendOfferResponse(true, true, "", offsets)
                    writeResponse(socket, 200, "application/json", OneSendProtocol.encodeOfferResponse(auto).toByteArray())
                    return
                }
                val deferred = CompletableDeferred<OneSendOfferResponse>()
                val pending = AndroidPendingOffer(offer, deferred)
                val decision = if (!waitingOffer.compareAndSet(null, pending)) {
                    OneSendOfferResponse(false, reason = "The other device is reviewing another transfer.")
                } else {
                    _state.update { it.copy(pendingOffer = pending) }
                    try {
                        withTimeoutOrNull(OneSendProtocol.PAIRING_TIMEOUT_MS) { deferred.await() }
                            ?: OneSendOfferResponse(false, reason = "The transfer request timed out.")
                    } finally {
                        waitingOffer.compareAndSet(pending, null)
                        _state.update { if (it.pendingOffer === pending) it.copy(pendingOffer = null) else it }
                    }
                }
                writeResponse(socket, 200, "application/json", OneSendProtocol.encodeOfferResponse(decision).toByteArray())
            }
            method == "PUT" && path.startsWith("/api/upload/") -> {
                val segs = path.split("/").filter(String::isNotEmpty)
                val transferId = segs.getOrNull(2).orEmpty()
                val fileId = segs.getOrNull(3).orEmpty()
                val offer = acceptedOffers[transferId]
                val meta = offer?.files?.firstOrNull { it.id == fileId }
                val connected = session
                if (offer == null || meta == null || connected == null || offer.senderId != connected.first.id ||
                    connected.second != headers["x-onesend-session"] || connected.first.host != socket.inetAddress.hostAddress
                ) {
                    writeResponse(socket, 403, "text/plain", ByteArray(0))
                    return
                }
                val name = OneSendProtocol.sanitizeFileName(meta.name)
                val mime = meta.mimeType
                val expectedSize = meta.sizeBytes
                val expectedSha = meta.sha256Hex
                val offset = query["offset"]?.toLongOrNull()
                val partFile = File(inboxDir, "$transferId-$fileId.part")
                if (offset == null || offset != partFile.length() || offset > expectedSize ||
                    body.size > expectedSize - offset || (body.isEmpty() && expectedSize != 0L)
                ) {
                    writeResponse(socket, 400, "text/plain", ByteArray(0))
                    return
                }
                RandomAccessFile(partFile, "rw").use { part ->
                    part.seek(offset)
                    part.write(body)
                }
                val received = partFile.length()
                val completed = received >= expectedSize
                val route = OneSendProtocol.classifyRoute(name, mime)
                var verified = false
                var savedUri: Uri? = null
                if (completed) {
                    val actualSha = computeSha256(partFile).lowercase()
                    verified = actualSha == expectedSha
                    if (verified) savedUri = saveReceivedFile(partFile, name, mime, route)
                    partFile.delete()
                    if (!verified || savedUri == null) {
                        _state.update { it.copy(statusNote = "The incoming file could not be verified or saved.") }
                        writeResponse(socket, 500, "text/plain", ByteArray(0))
                        return
                    }
                }
                _state.update {
                    it.copy(
                        activeTransfer = AndroidTransferProgress(
                            id = transferId,
                            title = name,
                            peerName = offer?.senderName ?: "Browser",
                            isIncoming = true,
                            transferredBytes = received,
                            totalBytes = maxOf(expectedSize, received),
                            bytesPerSecond = 0.0,
                            resumed = offset > 0L,
                            completed = completed && offer.files.last().id == fileId,
                            sha256Verified = verified,
                            routeLabel = if (route == OneSendRoute.GALLERY) "Gallery" else "Library",
                            fileNumber = offer.files.indexOf(meta) + 1,
                            fileCount = offer.files.size,
                        ),
                        history = if (completed) {
                            listOf(AndroidHistoryItem(title = name, detail = "Saved to ${if (route == OneSendRoute.GALLERY) "Gallery" else "Library"} · ${OneSendProtocol.formatBytes(received)}", route = route, verified = verified, savedUri = savedUri)) + it.history
                        } else it.history,
                    )
                }
                val ack = OneSendUploadAck(fileId, received, completed, verified, route.name)
                writeResponse(socket, 200, "application/json", OneSendProtocol.encodeUploadAck(ack).toByteArray())
            }
            else -> writeResponse(socket, 404, "text/plain", "Not found".toByteArray())
        }
    }

    private fun saveReceivedFile(file: File, name: String, mime: String, route: OneSendRoute): Uri? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = when {
                route == OneSendRoute.GALLERY && mime.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                route == OneSendRoute.GALLERY -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
            }
            val relDir = when {
                route == OneSendRoute.GALLERY && mime.startsWith("video/") -> "${Environment.DIRECTORY_MOVIES}/OneSend"
                route == OneSendRoute.GALLERY -> "${Environment.DIRECTORY_PICTURES}/OneSend"
                else -> "${Environment.DIRECTORY_DOWNLOADS}/OneSend"
            }
            val resolver = appContext.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = requireNotNull(resolver.insert(collection, values))
            try {
                requireNotNull(resolver.openOutputStream(uri, "w")).use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                }
                val published = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                check(resolver.update(uri, published, null, null) == 1)
            } catch (error: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
            uri
        } else {
            val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "OneSend").apply { mkdirs() }
            val dst = File(dir, name)
            file.copyTo(dst, overwrite = true)
            Uri.fromFile(dst)
        }
    }.onFailure { NonFatal.report("onesend_save", it) }.getOrNull()

    private fun registerNsd(port: Int) {
        val manager = nsd ?: return
        if (registered) return
        val info = NsdServiceInfo().apply {
            serviceName = deviceName
            serviceType = OneSendProtocol.SERVICE_TYPE
            setPort(port)
            setAttribute("id", deviceId)
            setAttribute("name", deviceName)
            setAttribute("os", "Android")
            setAttribute("port", port.toString())
            _state.value.localHost.takeIf(OneSendProtocol::isLocalIPv4)?.let { setAttribute("host", it) }
            setAttribute("v", OneSendProtocol.PROTOCOL_VERSION)
        }
        runCatching {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, registrationListener)
            registered = true
        }
    }

    private fun startDiscovery() {
        val manager = nsd ?: return
        if (discovering) return
        discovering = true
        runCatching {
            manager.discoverServices(OneSendProtocol.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure { discovering = false }
    }

    private fun stopDiscoveryOnly() {
        val manager = nsd ?: return
        if (!discovering) return
        runCatching { manager.stopServiceDiscovery(discoveryListener) }
        discovering = false
    }

    private fun stopNsd() {
        stopDiscoveryOnly()
        val manager = nsd ?: return
        if (registered) {
            runCatching { manager.unregisterService(registrationListener) }
            registered = false
        }
    }

    private fun persistTrust() {
        val snap = _state.value
        prefs.edit().putString("trust_state", OneSendProtocol.encodeTrustState(OneSendTrustState(snap.trustedIds, snap.visibility))).apply()
    }

    private fun copyToClipboard(text: String) {
        val cm = appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("OneSend", text))
    }

    private fun queryMeta(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = 0L
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nIdx >= 0 && !cursor.isNull(nIdx)) name = cursor.getString(nIdx)
                if (sIdx >= 0 && !cursor.isNull(sIdx)) size = cursor.getLong(sIdx)
            }
        }
        return name to size
    }

    private suspend fun readFileDigest(uri: Uri): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        requireNotNull(appContext.contentResolver.openInputStream(uri)).use { stream ->
            val buffer = ByteArray(OneSendProtocol.CHUNK_SIZE_BYTES)
            while (true) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val count = stream.read(buffer)
                if (count < 0) break
                size += count
                digest.update(buffer, 0, count)
            }
        }
        return size to digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun computeSha256(file: File): String = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buf = ByteArray(65_536)
            while (true) {
                val r = stream.read(buf)
                if (r <= 0) break
                digest.update(buf, 0, r)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")

    private fun writeResponse(
        socket: Socket,
        status: Int,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap(),
    ) {
        val reason = when (status) { 200 -> "OK"; 206 -> "Partial Content"; 403 -> "Forbidden"; 404 -> "Not Found"; else -> "Error" }
        val head = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${body.size}\r\n")
            append("Connection: close\r\n")
            extraHeaders.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }
        socket.getOutputStream().apply {
            write(head.toByteArray())
            write(body)
            flush()
        }
    }

    private fun parseQuery(raw: String): Map<String, String> =
        if (raw.isEmpty()) emptyMap()
        else raw.split("&").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx > 0) part.substring(0, idx) to URLDecoder.decode(part.substring(idx + 1), "UTF-8") else null
        }.toMap()

    companion object {
        private val secureRandom = SecureRandom()
        fun randomPin(): String = (100_000 + secureRandom.nextInt(900_000)).toString()

        fun detectLocalIPv4(): String {
            return runCatching {
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
                interfaces.toList()
                    .filter { it.isUp && !it.isLoopback }
                    .sortedBy { if (it.name.startsWith("wlan") || it.name.startsWith("eth")) 0 else 1 }
                    .asSequence()
                    .flatMap { it.inetAddresses.toList().asSequence() }
                    .filterIsInstance<Inet4Address>()
                    .mapNotNull { it.hostAddress }
                    .firstOrNull(OneSendProtocol::isLocalIPv4) ?: "127.0.0.1"
            }.getOrDefault("127.0.0.1")
        }
    }
}
