import CoreImage
import CoreImage.CIFilterBuiltins
import CryptoKit
import Darwin
import Foundation
import Network
import OneAppShared
import SwiftUI
import UniformTypeIdentifiers
#if os(iOS)
import UIKit
#endif

struct OneSendQueuedFile: Identifiable, Hashable {
    let id: String
    let url: URL
    let name: String
    let mimeType: String
    let sizeBytes: Int64
    let sha256Hex: String
}

struct OneSendPendingOffer: Identifiable {
    let id: String
    let offer: OneSendOffer
    let resume: (OneSendOfferResponse) -> Void
}

struct OneSendPendingPair: Identifiable {
    var id: String { peer.id }
    let peer: OneSendDevice
    let respond: (OneSendPairResponse) -> Void
}

struct OneSendTransferProgress: Identifiable, Equatable {
    let id: String
    let title: String
    let peerName: String
    let isIncoming: Bool
    var transferredBytes: Int64
    var totalBytes: Int64
    var bytesPerSecond: Double
    var paused: Bool = false
    var resumed: Bool = false
    var completed: Bool = false
    var failedMessage: String?
    var sha256Verified: Bool = false
    var routeLabel: String = ""
    var fileNumber: Int = 0
    var fileCount: Int = 0
    var awaitingAcceptance: Bool = false

    var fraction: Double {
        guard totalBytes > 0 else { return completed ? 1.0 : 0.0 }
        return min(1.0, max(0.0, Double(transferredBytes) / Double(totalBytes)))
    }

    var percent: Int { Int((fraction * 100.0).rounded()) }
}

struct OneSendHistoryItem: Identifiable {
    let id = UUID()
    let title: String
    let detail: String
    let route: OneSendRoute
    let verified: Bool
    let textSnippet: String?
    let timestamp = Date()
}

@MainActor
final class OneSendEngine: ObservableObject {
    static let queueLimit = 100
    @Published var mode: OneSendMode = .nearby
    @Published var visibility: OneSendVisibility = .everyone
    @Published var trustedIds: Set<String> = []
    @Published var peers: [OneSendDevice] = []
    @Published var selectedPeerId: String?
    @Published var queuedFiles: [OneSendQueuedFile] = []
    @Published var sharedText: String = ""
    @Published var pendingOffer: OneSendPendingOffer?
    @Published var pendingPair: OneSendPendingPair?
    @Published var connectedPeer: OneSendDevice?
    @Published var connecting = false
    @Published var activeTransfer: OneSendTransferProgress?
    @Published var history: [OneSendHistoryItem] = []
    @Published var pairingPin: String = OneSendEngine.randomPin()
    @Published var localHost: String = OneSendEngine.detectLocalIPv4()
    @Published var listeningPort: Int = Int(OneSendProtocol.shared.DEFAULT_PORT)
    @Published var statusNote: String = ""
    @Published var serverRunning: Bool = false

    let deviceId: String
    let deviceName: String
    let deviceOs: String
    weak var workspace: AppleWorkspace?

    private let trustKey = "oneapp.onesend.trust"
    private let deviceIdKey = "oneapp.onesend.deviceId"
    private var listener: NWListener?
    private var browser: NWBrowser?
    private var resolvingConnections: [NWBrowser.Result: NWConnection] = [:]
    private var activeConnections: [UUID: NWConnection] = [:]
    private var pendingResume: [String: (OneSendOfferResponse) -> Void] = [:]
    private var acceptedOffers: [String: OneSendOffer] = [:]
    private var partBytesByKey: [String: Int64] = [:]
    private var pauseRequested = false
    private var sendTask: Task<Void, Never>?
    private var pairTask: Task<Void, Never>?
    private var sessionToken: String?
    private var pairDeadline: Task<Void, Never>?
    private var offerDeadline: Task<Void, Never>?
    private var lastOutgoingState: (peer: OneSendDevice, offer: OneSendOffer, files: [OneSendQueuedFile], fileIndex: Int, offset: Int64)?

    private let inboxFolder: URL = {
        FileManager.default.temporaryDirectory.appending(path: "oneapp-onesend-inbox", directoryHint: .isDirectory)
    }()

    init() {
        let defaults = UserDefaults.standard
        if let saved = defaults.string(forKey: deviceIdKey), !saved.isEmpty {
            deviceId = saved
        } else {
            let fresh = UUID().uuidString
            defaults.set(fresh, forKey: deviceIdKey)
            deviceId = fresh
        }
        #if os(iOS)
        deviceName = UIDevice.current.name
        deviceOs = UIDevice.current.userInterfaceIdiom == .pad ? "iPad" : "iPhone"
        #else
        deviceName = Host.current().localizedName ?? "Mac"
        deviceOs = "Mac"
        #endif
        if let rawTrust = defaults.string(forKey: trustKey) {
            let decoded = OneSendProtocol.shared.decodeTrustState(raw: rawTrust)
            trustedIds = Set(decoded.deviceIds)
            visibility = decoded.visibility
        }
    }

    var formattedPin: String { OneSendProtocol.shared.formatPin(raw: pairingPin) }
    var shareURL: String {
        OneSendProtocol.shared.browserShareUrl(host: localHost, port: Int32(listeningPort), pin: pairingPin)
    }

    var totalQueuedBytes: Int64 {
        queuedFiles.reduce(0) { $0 + $1.sizeBytes }
    }

    var selectedPeer: OneSendDevice? {
        if let id = selectedPeerId, let found = peers.first(where: { $0.id == id }) { return found }
        return peers.first
    }

    func start() {
        localHost = Self.detectLocalIPv4()
        guard listener == nil else { return }
        startListener()
        if visibility != .off {
            startBrowser()
        }
    }

    func stop() {
        disconnect()
        browser?.cancel()
        browser = nil
        listener?.cancel()
        listener = nil
        serverRunning = false
        for conn in activeConnections.values { conn.cancel() }
        activeConnections.removeAll()
        sendTask?.cancel()
        sendTask = nil
        clearQueue()
    }

    func refreshDiscovery() {
        localHost = Self.detectLocalIPv4()
        peers.removeAll()
        browser?.cancel()
        browser = nil
        if visibility != .off { startBrowser() }
        if !serverRunning { startListener() }
    }

    func regeneratePin() {
        pairingPin = Self.randomPin()
    }

    func setVisibility(_ value: OneSendVisibility) {
        guard visibility != value else { return }
        visibility = value
        persistTrust()
        if visibility == .off {
            disconnect()
            listener?.service = nil
            browser?.cancel()
            browser = nil
        } else {
            advertiseBonjourService()
            if browser == nil { startBrowser() }
        }
    }

    func toggleTrust(deviceId: String) {
        if trustedIds.contains(deviceId) { trustedIds.remove(deviceId) }
        else { trustedIds.insert(deviceId) }
        persistTrust()
        peers = peers.map {
            OneSendDevice(
                id: $0.id, name: $0.name, os: $0.os, host: $0.host, port: $0.port,
                initials: $0.initials, trusted: trustedIds.contains($0.id)
            )
        }
    }

    func addFiles(_ urls: [URL], removePickerCopies: Bool = false) {
        let count = Self.queueLimit - queuedFiles.count
        Task {
            let added = await Task.detached(priority: .userInitiated) {
                var files: [OneSendQueuedFile] = []
                for url in urls.prefix(count) {
                    let access = url.startAccessingSecurityScopedResource()
                    defer { if access { url.stopAccessingSecurityScopedResource() } }
                    let root = FileManager.default.temporaryDirectory.appending(path: "onesend-outgoing-\(UUID().uuidString)")
                    do {
                        try FileManager.default.createDirectory(at: root, withIntermediateDirectories: true)
                        let copy = root.appending(path: url.lastPathComponent)
                        try FileManager.default.copyItem(at: url, to: copy)
                        let size = try copy.resourceValues(forKeys: [.fileSizeKey]).fileSize ?? 0
                        let mime = UTType(filenameExtension: copy.pathExtension)?.preferredMIMEType ?? "application/octet-stream"
                        let hash = try Self.sha256Hex(of: copy)
                        files.append(OneSendQueuedFile(
                            id: UUID().uuidString, url: copy,
                            name: OneSendProtocol.shared.sanitizeFileName(raw: copy.lastPathComponent),
                            mimeType: mime, sizeBytes: Int64(size), sha256Hex: hash
                        ))
                    } catch {
                        try? FileManager.default.removeItem(at: root)
                    }
                }
                return files
            }.value
            #if os(iOS)
            if removePickerCopies { cleanupPickedMedia(urls) }
            #endif
            let remaining = Self.queueLimit - queuedFiles.count
            queuedFiles.append(contentsOf: added.prefix(remaining))
            for file in added.dropFirst(remaining) {
                try? FileManager.default.removeItem(at: file.url.deletingLastPathComponent())
            }
            if added.count < min(count, urls.count) { statusNote = "Some selected files could not be read." }
        }
    }

    func removeQueuedFile(_ id: String) {
        guard let file = queuedFiles.first(where: { $0.id == id }) else { return }
        queuedFiles.removeAll { $0.id == id }
        try? FileManager.default.removeItem(at: file.url.deletingLastPathComponent())
    }

    func clearQueue() {
        for file in queuedFiles { try? FileManager.default.removeItem(at: file.url.deletingLastPathComponent()) }
        queuedFiles.removeAll()
        sharedText = ""
    }

    func acceptPendingOffer(trustSender: Bool) {
        guard let pending = pendingOffer else { return }
        offerDeadline?.cancel()
        if trustSender {
            trustedIds.insert(pending.offer.senderId)
            persistTrust()
        }
        acceptedOffers[pending.offer.transferId] = pending.offer
        var offsets: [String: KotlinLong] = [:]
        for file in pending.offer.files {
            let existing = existingPartSize(transferId: pending.offer.transferId, fileId: file.id)
            let resumeAt = OneSendProtocol.shared.computeResumeOffset(existingPartBytes: existing, expectedTotalBytes: file.sizeBytes)
            offsets[file.id] = KotlinLong(value: resumeAt)
        }
        let response = OneSendOfferResponse(
            accepted: true,
            trusted: trustedIds.contains(pending.offer.senderId),
            reason: "",
            resumeOffsets: offsets
        )
        pendingOffer = nil
        if pending.offer.files.isEmpty, let snippet = pending.offer.textSnippet, !snippet.isEmpty {
            #if os(iOS)
            UIPasteboard.general.string = snippet
            #endif
            history.insert(OneSendHistoryItem(
                title: "Text snippet",
                detail: "From \(pending.offer.senderName) · Copied",
                route: .text,
                verified: true,
                textSnippet: snippet
            ), at: 0)
            activeTransfer = OneSendTransferProgress(
                id: pending.offer.transferId,
                title: "Text snippet",
                peerName: pending.offer.senderName,
                isIncoming: true,
                transferredBytes: Int64(snippet.utf8.count),
                totalBytes: Int64(snippet.utf8.count),
                bytesPerSecond: 0,
                completed: true,
                sha256Verified: true,
                routeLabel: "Clipboard"
            )
        }
        pending.resume(response)
    }

    func declinePendingOffer() {
        guard let pending = pendingOffer else { return }
        offerDeadline?.cancel()
        pendingOffer = nil
        pending.resume(OneSendOfferResponse(accepted: false, trusted: false, reason: "Declined on device", resumeOffsets: [:]))
    }

    var pairingQR: String {
        guard serverRunning else { return "" }
        return OneSendProtocol.shared.pairingQr(host: localHost, port: Int32(listeningPort), code: pairingPin)
    }

    func connectNearby(code: String? = nil) {
        guard let selectedPeer else {
            statusNote = "Select the other device in Nearby first."
            return
        }
        connect(host: selectedPeer.host, port: Int(selectedPeer.port), code: code)
    }

    func connectQR(_ value: String) {
        guard let address = OneSendProtocol.shared.parsePairingQr(raw: value) else {
            statusNote = "Scan a OneSend pairing QR from the other device."
            return
        }
        connect(host: address.host, port: Int(address.port), code: address.code)
    }

    func connect(host: String, port: Int, code: String?) {
        guard !connecting, connectedPeer == nil, serverRunning, visibility != .off,
              OneSendProtocol.shared.isLocalIPv4(value: host), (1...65_535).contains(port),
              host != localHost || port != listeningPort, code.map({ OneSendProtocol.shared.isPairCode(value: $0) }) ?? true else {
            statusNote = "Check the device address, code and Wi-Fi connection."
            return
        }
        connecting = true
        statusNote = "Waiting for the other device to accept."
        let request = OneSendPairRequest(id: deviceId, name: deviceName, os: deviceOs, port: Int32(listeningPort), code: code)
        pairTask = Task {
            defer { connecting = false }
            do {
                let data = Data(OneSendProtocol.shared.encodePairRequest(request: request).utf8)
                let reply = try await requestOneSend(host: host, port: port, method: "POST", path: "/api/pair", body: data, timeout: 50)
                try Task.checkCancellation()
                let result = OneSendProtocol.shared.parsePairResponse(raw: reply.body)
                if reply.status == 200, let result, result.accepted, let peer = result.peer, peer.id != deviceId {
                    connectedPeer = OneSendDevice(id: peer.id, name: peer.name, os: peer.os, host: host,
                                                port: Int32(port), initials: peer.initials, trusted: trustedIds.contains(peer.id))
                    sessionToken = result.session
                    statusNote = ""
                } else {
                    statusNote = result.flatMap { $0.reason.isEmpty ? nil : $0.reason } ?? "Could not connect to the other device."
                }
            } catch is CancellationError {
                return
            } catch {
                statusNote = "The other device did not respond. Check that OneSend is open on both devices."
            }
        }
    }

    func decidePair(_ accept: Bool) {
        guard let request = pendingPair else { return }
        pendingPair = nil
        pairDeadline?.cancel()
        if accept, connectedPeer == nil, visibility != .off {
            let token = UUID().uuidString
            connectedPeer = request.peer
            sessionToken = token
            statusNote = ""
            let me = OneSendDevice(id: deviceId, name: deviceName, os: deviceOs, host: localHost,
                                   port: Int32(listeningPort), initials: OneSendProtocolKt.defaultInitials(os: deviceOs), trusted: false)
            request.respond(OneSendPairResponse(accepted: true, peer: me, session: token, reason: ""))
        } else {
            request.respond(deniedPair("Connection declined."))
        }
    }

    private func deniedPair(_ reason: String) -> OneSendPairResponse {
        OneSendPairResponse(accepted: false, peer: nil, session: "", reason: reason)
    }

    func disconnect() {
        guard let (peer, token) = clearSession() else { return }
        Task {
            _ = try? await requestOneSend(host: peer.host, port: Int(peer.port), method: "POST", path: "/api/disconnect",
                                         body: Data(), session: token, timeout: 3)
        }
    }

    @discardableResult
    private func clearSession() -> (OneSendDevice, String)? {
        let prior = connectedPeer.flatMap { peer in sessionToken.map { (peer, $0) } }
        connectedPeer = nil
        sessionToken = nil
        if prior != nil { regeneratePin() }
        pairTask?.cancel()
        connecting = false
        decidePair(false)
        declinePendingOffer()
        cancelTransfer()
        acceptedOffers.removeAll()
        statusNote = ""
        return prior
    }

    func sendToSelectedPeer() {
        guard let peer = connectedPeer else {
            statusNote = "Connect the other device before sending."
            return
        }
        let files = queuedFiles
        let text = String(sharedText.trimmingCharacters(in: .whitespacesAndNewlines).prefix(16_384))
        guard !files.isEmpty || !text.isEmpty else {
            statusNote = "Add a file or text snippet to send."
            return
        }
        let metas = files.map {
            OneSendFileMeta(id: $0.id, name: $0.name, mimeType: $0.mimeType, sizeBytes: $0.sizeBytes, sha256Hex: $0.sha256Hex)
        }
        let offer = OneSendOffer(
            transferId: UUID().uuidString,
            senderId: deviceId,
            senderName: deviceName,
            senderOs: deviceOs,
            files: metas,
            textSnippet: text.isEmpty ? nil : text,
            pin: nil,
            createdAtMs: Int64(Date.now.timeIntervalSince1970 * 1000)
        )
        startSend(peer: peer, offer: offer, files: files, startFileIndex: 0, startOffset: 0, resumed: false)
    }

    func togglePauseOutgoing() {
        guard let active = activeTransfer, !active.completed else { return }
        if active.isIncoming { return }
        if active.paused {
            guard let state = lastOutgoingState else { return }
            startSend(
                peer: state.peer,
                offer: state.offer,
                files: state.files,
                startFileIndex: state.fileIndex,
                startOffset: state.offset,
                resumed: true
            )
        } else {
            pauseRequested = true
            sendTask?.cancel()
            activeTransfer?.paused = true
            activeTransfer?.resumed = true
        }
    }

    func cancelTransfer() {
        pauseRequested = false
        sendTask?.cancel()
        sendTask = nil
        activeTransfer = nil
        lastOutgoingState = nil
    }

    private func startSend(
        peer: OneSendDevice,
        offer: OneSendOffer,
        files: [OneSendQueuedFile],
        startFileIndex: Int,
        startOffset: Int64,
        resumed: Bool
    ) {
        guard let token = sessionToken, connectedPeer?.id == peer.id else { return }
        lastOutgoingState = (peer, offer, files, startFileIndex, startOffset)
        pauseRequested = false
        statusNote = ""
        let total = max(offer.totalBytes, Int64(offer.textSnippet?.utf8.count ?? 0))
        activeTransfer = OneSendTransferProgress(
            id: offer.transferId,
            title: offer.summaryTitle,
            peerName: peer.name,
            isIncoming: false,
            transferredBytes: 0,
            totalBytes: total,
            bytesPerSecond: 0,
            paused: false,
            resumed: resumed,
            completed: false,
            fileNumber: files.isEmpty ? 0 : startFileIndex + 1,
            fileCount: files.count,
            awaitingAcceptance: true
        )
        sendTask = Task {
            do {
                let offerData = Data(OneSendProtocol.shared.encodeOffer(offer: offer).utf8)
                let reply = try await requestOneSend(host: peer.host, port: Int(peer.port), method: "POST",
                                                     path: "/api/offer", body: offerData, session: token, timeout: 50)
                guard reply.status == 200, let decision = OneSendProtocol.shared.parseOfferResponse(raw: reply.body) else {
                    throw URLError(.badServerResponse)
                }
                guard decision.accepted else {
                    activeTransfer?.failedMessage = decision.reason.isEmpty ? "Declined" : decision.reason
                    return
                }
                activeTransfer?.awaitingAcceptance = false
                if files.isEmpty {
                    activeTransfer?.transferredBytes = total
                    activeTransfer?.completed = true
                    activeTransfer?.sha256Verified = true
                    history.insert(OneSendHistoryItem(
                        title: "Text snippet",
                        detail: "Sent to \(peer.name)",
                        route: .text,
                        verified: true,
                        textSnippet: offer.textSnippet
                    ), at: 0)
                    return
                }

                let startedAt = Date.now
                var cumulative = files.prefix(startFileIndex).reduce(0) { $0 + $1.sizeBytes }
                var allVerified = true
                for idx in startFileIndex..<files.count {
                    let file = files[idx]
                    activeTransfer?.fileNumber = idx + 1
                    let remoteOffset = decision.resumeOffsets[file.id]?.int64Value ?? 0
                    guard (0...file.sizeBytes).contains(remoteOffset) else { throw URLError(.badServerResponse) }
                    var offset = remoteOffset
                    if offset > 0 { activeTransfer?.resumed = true }
                    cumulative += offset
                    activeTransfer?.transferredBytes = cumulative

                    let access = file.url.startAccessingSecurityScopedResource()
                    defer { if access { file.url.stopAccessingSecurityScopedResource() } }
                    let handle = try FileHandle(forReadingFrom: file.url)
                    defer { try? handle.close() }
                    try handle.seek(toOffset: UInt64(offset))

                    let chunkSize = Int(OneSendProtocol.shared.CHUNK_SIZE_BYTES)
                    var verified = false
                    while offset < file.sizeBytes || file.sizeBytes == 0 {
                        if Task.isCancelled || pauseRequested {
                            lastOutgoingState = (peer, offer, files, idx, offset)
                            return
                        }
                        let chunk = try handle.read(upToCount: chunkSize) ?? Data()
                        if chunk.isEmpty && file.sizeBytes > 0 { throw URLError(.cannotOpenFile) }
                        let path = "/api/upload/\(offer.transferId)/\(file.id)?offset=\(offset)"
                        let response = try await requestOneSend(host: peer.host, port: Int(peer.port), method: "PUT",
                                                                path: path, body: chunk, session: token)
                        let expected = offset + Int64(chunk.count)
                        guard response.status == 200, let ack = OneSendProtocol.shared.parseUploadAck(raw: response.body),
                              ack.fileId == file.id, ack.receivedBytes == expected,
                              expected != file.sizeBytes || (ack.completed && ack.sha256Verified) else {
                            throw URLError(.cannotWriteToFile)
                        }
                        if ack.completed { verified = ack.sha256Verified }
                        offset = expected
                        cumulative += Int64(chunk.count)
                        let elapsed = max(0.05, Date.now.timeIntervalSince(startedAt))
                        activeTransfer?.transferredBytes = min(total, cumulative)
                        activeTransfer?.bytesPerSecond = Double(cumulative) / elapsed
                        lastOutgoingState = (peer, offer, files, idx, offset)
                        if file.sizeBytes == 0 { break }
                    }
                    allVerified = allVerified && verified
                }
                activeTransfer?.sha256Verified = allVerified
                activeTransfer?.transferredBytes = total
                activeTransfer?.completed = true
                lastOutgoingState = nil
                history.insert(OneSendHistoryItem(
                    title: offer.summaryTitle,
                    detail: "Sent to \(peer.name) · \(OneSendProtocol.shared.formatBytes(bytes: total))",
                    route: OneSendProtocol.shared.classifyRoute(fileName: files[0].name, mimeType: files[0].mimeType, isTextOnly: false),
                    verified: activeTransfer?.sha256Verified ?? true,
                    textSnippet: nil
                ), at: 0)
            } catch {
                if !pauseRequested && !Task.isCancelled {
                    activeTransfer?.failedMessage = "The other device could not complete and verify the transfer. Try again."
                }
            }
        }
    }

    // MARK: - Embedded HTTP/1.1 Server + Bonjour

    private func startListener(advertise: Bool = true) {
        guard listener == nil else { return }
        do {
            let nwListener = try NWListener(using: .tcp)
            listener = nwListener
            if advertise && visibility != .off { advertiseBonjourService() }
            nwListener.stateUpdateHandler = { [weak self, weak nwListener] state in
                Task { @MainActor in
                    guard let self, let nwListener, self.listener === nwListener else { return }
                    switch state {
                    case .ready:
                        if let actual = nwListener.port?.rawValue { self.listeningPort = Int(actual) }
                        self.serverRunning = true
                        self.statusNote = ""
                    case .failed(let error):
                        #if DEBUG
                        print("OneSend listener failed: \(error)")
                        #endif
                        self.serverRunning = false
                        self.listener = nil
                        nwListener.cancel()
                        if advertise && self.visibility != .off {
                            self.startListener(advertise: false)
                        } else {
                            self.statusNote = "Could not start OneSend. Check Wi-Fi and Local Network access in Settings."
                        }
                    default:
                        break
                    }
                }
            }
            nwListener.newConnectionHandler = { [weak self] conn in
                Task { @MainActor in self?.acceptConnection(conn) }
            }
            nwListener.start(queue: .main)
        } catch {
            statusNote = "Could not start local OneSend server."
        }
    }

    private func advertiseBonjourService() {
        guard let listener else { return }
        var txt = NWTXTRecord()
        txt["id"] = deviceId
        txt["name"] = deviceName
        txt["os"] = deviceOs
        txt["v"] = OneSendProtocol.shared.PROTOCOL_VERSION
        if OneSendProtocol.shared.isLocalIPv4(value: localHost) { txt["host"] = localHost }
        listener.service = NWListener.Service(name: nil, type: OneSendProtocol.shared.SERVICE_TYPE_APPLE, txtRecord: txt)
    }

    private func startBrowser() {
        let params = NWParameters()
        params.includePeerToPeer = true
        let descriptor = NWBrowser.Descriptor.bonjourWithTXTRecord(
            type: OneSendProtocol.shared.SERVICE_TYPE_APPLE,
            domain: nil
        )
        let nwBrowser = NWBrowser(for: descriptor, using: params)
        browser = nwBrowser
        nwBrowser.stateUpdateHandler = { [weak self] state in
            if case .waiting = state {
                Task { @MainActor in self?.statusNote = "Check Wi-Fi and allow Local Network access in Settings." }
            }
        }
        nwBrowser.browseResultsChangedHandler = { [weak self] results, _ in
            Task { @MainActor in
                self?.handleBrowseResults(results)
            }
        }
        nwBrowser.start(queue: .main)
    }

    private func handleBrowseResults(_ results: Set<NWBrowser.Result>) {
        var next: [OneSendDevice] = []
        for result in results {
            guard case let .bonjour(txt) = result.metadata else { continue }
            let id = txt["id"] ?? ""
            if id.isEmpty || id == deviceId { continue }
            let name = txt["name"] ?? "Device"
            let os = txt["os"] ?? "Device"
            if let existing = peers.first(where: { $0.id == id }) {
                next.append(existing)
                continue
            }
            if let host = txt["host"], OneSendProtocol.shared.isLocalIPv4(value: host),
               let port = txt["port"].flatMap({ Int32($0) }), (1...65_535).contains(port) {
                next.append(OneSendDevice(id: id, name: name, os: os, host: host, port: port,
                                          initials: OneSendProtocolKt.defaultInitials(os: os), trusted: trustedIds.contains(id)))
            } else {
                resolvePeerEndpoint(result: result, id: id, name: name, os: os)
            }
        }
        peers = next
        if !peers.contains(where: { $0.id == selectedPeerId }) { selectedPeerId = peers.first?.id }
    }

    private func resolvePeerEndpoint(result: NWBrowser.Result, id: String, name: String, os: String) {
        guard resolvingConnections[result] == nil else { return }
        let conn = NWConnection(to: result.endpoint, using: .tcp)
        resolvingConnections[result] = conn
        conn.stateUpdateHandler = { [weak self] state in
            if case .ready = state {
                if case let .hostPort(host, port)? = conn.currentPath?.remoteEndpoint {
                    let cleanHost = Self.cleanHostString("\(host)")
                    guard OneSendProtocol.shared.isLocalIPv4(value: cleanHost) else {
                        Task { @MainActor in self?.resolvingConnections.removeValue(forKey: result); conn.cancel() }
                        return
                    }
                    let peer = OneSendDevice(
                        id: id,
                        name: name,
                        os: os,
                        host: cleanHost,
                        port: Int32(port.rawValue),
                        initials: OneSendProtocolKt.defaultInitials(os: os),
                        trusted: false
                    )
                    Task { @MainActor in
                        guard let self else { return }
                        let trustedPeer = OneSendDevice(
                            id: peer.id, name: peer.name, os: peer.os, host: peer.host, port: peer.port,
                            initials: peer.initials, trusted: self.trustedIds.contains(peer.id)
                        )
                        if !self.peers.contains(where: { $0.id == trustedPeer.id }) {
                            withAnimation(.spring(response: 0.42, dampingFraction: 0.72)) {
                                self.peers.append(trustedPeer)
                                if self.selectedPeerId == nil { self.selectedPeerId = trustedPeer.id }
                            }
                        }
                        self.resolvingConnections.removeValue(forKey: result)
                        conn.cancel()
                    }
                }
            } else if case .failed = state {
                Task { @MainActor in
                    self?.resolvingConnections.removeValue(forKey: result)
                    conn.cancel()
                }
            }
        }
        conn.start(queue: .main)
    }

    private func acceptConnection(_ conn: NWConnection) {
        guard activeConnections.count < 24 else { conn.cancel(); return }
        let key = UUID()
        activeConnections[key] = conn
        conn.start(queue: .main)
        readHTTPRequest(conn: conn, buffer: Data()) { [weak self] in
            Task { @MainActor in self?.activeConnections.removeValue(forKey: key) }
        }
    }

    private func readHTTPRequest(conn: NWConnection, buffer: Data, onDone: @escaping () -> Void) {
        conn.receive(minimumIncompleteLength: 1, maximumLength: 131_072) { [weak self] data, _, isComplete, error in
            guard let self else { conn.cancel(); onDone(); return }
            var acc = buffer
            if let data { acc.append(data) }
            if let headerEnd = acc.range(of: Data("\r\n\r\n".utf8)), headerEnd.lowerBound < 16_384 {
                let headerStr = String(decoding: acc[..<headerEnd.lowerBound], as: UTF8.self)
                let contentLength = Self.parseContentLength(headerStr)
                let maxBody = headerStr.hasPrefix("PUT ") ? Int(OneSendProtocol.shared.CHUNK_SIZE_BYTES)
                    : Int(OneSendProtocol.shared.MAX_CONTROL_BYTES)
                guard (0...maxBody).contains(contentLength) else { conn.cancel(); onDone(); return }
                let bodyStart = headerEnd.upperBound
                if acc.count - bodyStart >= contentLength {
                    let body = acc.subdata(in: bodyStart..<(bodyStart + contentLength))
                    Task { @MainActor in
                        await self.routeHTTP(conn: conn, header: headerStr, body: body)
                        onDone()
                    }
                    return
                }
            }
            if isComplete || error != nil || acc.count > Int(OneSendProtocol.shared.MAX_CONTROL_BYTES) + 16_384 {
                conn.cancel()
                onDone()
                return
            }
            self.readHTTPRequest(conn: conn, buffer: acc, onDone: onDone)
        }
    }

    private func routeHTTP(conn: NWConnection, header: String, body: Data) async {
        let lines = header.components(separatedBy: "\r\n")
        guard let requestLine = lines.first else { sendResponse(conn, status: 400, body: Data()); return }
        let parts = requestLine.split(separator: " ")
        guard parts.count >= 2 else { sendResponse(conn, status: 400, body: Data()); return }
        let method = String(parts[0])
        let fullPath = String(parts[1])
        let comps = URLComponents(string: "http://localhost\(fullPath)")
        let path = comps?.path ?? fullPath
        let query = Dictionary((comps?.queryItems ?? []).map { ($0.name, $0.value ?? "") }, uniquingKeysWith: { first, _ in first })
        let headers = Self.parseHeaders(lines.dropFirst())

        if method == "GET" && path == "/api/info" {
            let info = #"{"id":"\#(deviceId)","name":"\#(deviceName)","os":"\#(deviceOs)","v":"1"}"#
            sendResponse(conn, status: 200, contentType: "application/json", body: Data(info.utf8))
            return
        }

        if method == "GET" && (path == "/" || path.hasPrefix("/s/")) {
            let pinMatch = path == "/s/\(pairingPin)"
            guard pinMatch else {
                sendResponse(conn, status: 403, contentType: "text/plain", body: Data("Invalid code.".utf8))
                return
            }
            let metas = queuedFiles.map {
                OneSendFileMeta(id: $0.id, name: $0.name, mimeType: $0.mimeType, sizeBytes: $0.sizeBytes, sha256Hex: $0.sha256Hex)
            }
            let html = OneSendProtocol.shared.browserShareHtml(
                deviceName: deviceName,
                pin: pairingPin,
                files: metas,
                textSnippet: sharedText.isEmpty ? nil : sharedText
            )
            sendResponse(conn, status: 200, contentType: "text/html; charset=utf-8", body: Data(html.utf8))
            return
        }

        if method == "GET" && path.hasPrefix("/api/download/") {
            let segs = path.split(separator: "/")
            guard segs.count >= 4, String(segs[2]) == pairingPin, let idx = Int(segs[3]), queuedFiles.indices.contains(idx) else {
                sendResponse(conn, status: 404, body: Data("Not found".utf8))
                return
            }
            let file = queuedFiles[idx]
            let access = file.url.startAccessingSecurityScopedResource()
            defer { if access { file.url.stopAccessingSecurityScopedResource() } }
            guard let data = try? Data(contentsOf: file.url) else {
                sendResponse(conn, status: 500, body: Data("Could not read file".utf8))
                return
            }
            let start = Int(OneSendProtocol.shared.parseRangeStart(headerValue: headers["range"], totalBytes: Int64(data.count)))
            let slice = data.subdata(in: start..<data.count)
            var extraHeaders: [String: String] = [
                "Content-Disposition": "attachment; filename=\"\(file.name)\"",
                "Accept-Ranges": "bytes",
            ]
            if start > 0 {
                extraHeaders["Content-Range"] = "bytes \(start)-\(data.count - 1)/\(data.count)"
            }
            sendResponse(
                conn,
                status: start > 0 ? 206 : 200,
                contentType: file.mimeType,
                extraHeaders: extraHeaders,
                body: slice
            )
            return
        }

        if method == "POST" && path == "/api/pair" {
            let request = OneSendProtocol.shared.parsePairRequest(raw: String(decoding: body, as: UTF8.self))
            let response: OneSendPairResponse
            if let request, let host = peerAddress(conn), request.id != deviceId {
                if visibility == .off {
                    response = deniedPair("The other device has turned off pairing.")
                } else if let code = request.code, code != pairingPin {
                    response = deniedPair("That code did not match. Check the other device.")
                } else if request.code == nil && visibility == .trustedOnly && !trustedIds.contains(request.id) {
                    response = deniedPair("Use the QR or six-digit code to connect.")
                } else if pendingPair != nil || connecting || connectedPeer != nil {
                    response = deniedPair("The other device is already connecting or connected.")
                } else {
                    let peer = OneSendDevice(id: request.id, name: request.name, os: request.os, host: host,
                                            port: request.port, initials: OneSendProtocolKt.defaultInitials(os: request.os),
                                            trusted: trustedIds.contains(request.id))
                    response = await withCheckedContinuation { continuation in
                        pendingPair = OneSendPendingPair(peer: peer) { continuation.resume(returning: $0) }
                        pairDeadline = Task {
                            do { try await Task.sleep(for: .seconds(45)) } catch { return }
                            guard let pending = pendingPair, pending.id == peer.id else { return }
                            pendingPair = nil
                            pending.respond(deniedPair("Connection request timed out."))
                        }
                    }
                }
            } else {
                response = deniedPair("Invalid pairing request.")
            }
            sendResponse(conn, status: 200, contentType: "application/json",
                         body: Data(OneSendProtocol.shared.encodePairResponse(response: response).utf8))
            return
        }

        if method == "POST" && path == "/api/disconnect" {
            guard let connectedPeer, let sessionToken, headers["x-onesend-session"] == sessionToken,
                  peerAddress(conn) == connectedPeer.host else {
                sendResponse(conn, status: 403, body: Data())
                return
            }
            clearSession()
            sendResponse(conn, status: 200, body: Data())
            return
        }

        if method == "POST" && path == "/api/offer" {
            let raw = String(decoding: body, as: UTF8.self)
            let reply: OneSendOfferResponse
            if let offer = OneSendProtocol.shared.parseOffer(raw: raw), OneSendProtocol.shared.isValidOffer(offer: offer),
               let connectedPeer, let sessionToken, offer.senderId == connectedPeer.id,
               headers["x-onesend-session"] == sessionToken, peerAddress(conn) == connectedPeer.host {
                if acceptedOffers[offer.transferId]?.senderId == offer.senderId {
                    let offsets = Dictionary(uniqueKeysWithValues: offer.files.map {
                        ($0.id, KotlinLong(value: existingPartSize(transferId: offer.transferId, fileId: $0.id)))
                    })
                    reply = OneSendOfferResponse(accepted: true, trusted: false, reason: "", resumeOffsets: offsets)
                } else if pendingOffer != nil {
                    reply = OneSendOfferResponse(accepted: false, trusted: false, reason: "The other device is reviewing another transfer.", resumeOffsets: [:])
                } else {
                    reply = await withCheckedContinuation { cont in
                        pendingOffer = OneSendPendingOffer(id: offer.transferId, offer: offer) { cont.resume(returning: $0) }
                        offerDeadline = Task {
                            do { try await Task.sleep(for: .seconds(45)) } catch { return }
                            guard pendingOffer?.id == offer.transferId else { return }
                            declinePendingOffer()
                        }
                    }
                }
            } else {
                reply = OneSendOfferResponse(accepted: false, trusted: false, reason: "Connect with OneSend before sending.", resumeOffsets: [:])
            }
            sendResponse(conn, status: 200, contentType: "application/json",
                         body: Data(OneSendProtocol.shared.encodeOfferResponse(response: reply).utf8))
            return
        }

        if method == "PUT" && path.hasPrefix("/api/upload/") {
            let segs = path.split(separator: "/")
            guard segs.count >= 4 else { sendResponse(conn, status: 400, body: Data()); return }
            let transferId = String(segs[2])
            let fileId = String(segs[3])
            guard let offer = acceptedOffers[transferId], let connectedPeer, let sessionToken,
                  offer.senderId == connectedPeer.id, headers["x-onesend-session"] == sessionToken,
                  peerAddress(conn) == connectedPeer.host,
                  let fileIndex = offer.files.firstIndex(where: { $0.id == fileId }),
                  let offset = query["offset"].flatMap(Int64.init), offset >= 0,
                  offset <= offer.files[fileIndex].sizeBytes else {
                sendResponse(conn, status: 403, body: Data())
                return
            }
            let fileMeta = offer.files[fileIndex]
            let fileName = OneSendProtocol.shared.sanitizeFileName(raw: fileMeta.name)
            let mime = fileMeta.mimeType
            let expectedSize = fileMeta.sizeBytes
            let expectedSha = fileMeta.sha256Hex

            do {
                try FileManager.default.createDirectory(at: inboxFolder, withIntermediateDirectories: true)
                let partURL = inboxFolder.appending(path: "\(transferId)-\(fileId).part")
                guard offset == existingPartSize(transferId: transferId, fileId: fileId),
                      Int64(body.count) <= expectedSize - offset, !body.isEmpty || expectedSize == 0 else {
                    sendResponse(conn, status: 400, body: Data())
                    return
                }
                if offset == 0 {
                    try body.write(to: partURL, options: .atomic)
                } else {
                    let handle = try FileHandle(forWritingTo: partURL)
                    defer { try? handle.close() }
                    try handle.seek(toOffset: UInt64(offset))
                    try handle.write(contentsOf: body)
                }
                let receivedBytes = Int64((try? partURL.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0)
                let completed = receivedBytes >= expectedSize
                var verified = false
                let route = OneSendProtocol.shared.classifyRoute(fileName: fileName, mimeType: mime, isTextOnly: false)
                activeTransfer = OneSendTransferProgress(
                    id: transferId,
                    title: fileName,
                    peerName: offer.senderName,
                    isIncoming: true,
                    transferredBytes: receivedBytes,
                    totalBytes: max(expectedSize, receivedBytes),
                    bytesPerSecond: 0,
                    resumed: offset > 0,
                    completed: false,
                    routeLabel: route == .gallery ? "Gallery" : "Library",
                    fileNumber: fileIndex + 1,
                    fileCount: offer.files.count
                )
                if completed {
                    let actualSha = try Self.sha256Hex(of: partURL)
                    verified = actualSha == expectedSha
                    guard verified, let workspace else {
                        try? FileManager.default.removeItem(at: partURL)
                        throw URLError(.cannotWriteToFile)
                    }
                    let folder = inboxFolder.appending(path: UUID().uuidString, directoryHint: .isDirectory)
                    try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                    defer { try? FileManager.default.removeItem(at: folder) }
                    let finalURL = folder.appending(path: fileName)
                    try FileManager.default.moveItem(at: partURL, to: finalURL)
                    guard !(await workspace.importFiles([finalURL])).isEmpty else { throw URLError(.cannotWriteToFile) }
                    activeTransfer?.completed = fileIndex == offer.files.count - 1
                    activeTransfer?.sha256Verified = verified
                    history.insert(OneSendHistoryItem(
                        title: fileName,
                        detail: "Saved to \(route == .gallery ? "Gallery" : "Library") · \(OneSendProtocol.shared.formatBytes(bytes: receivedBytes))",
                        route: route,
                        verified: verified,
                        textSnippet: nil
                    ), at: 0)
                }
                let ack = OneSendUploadAck(
                    fileId: fileId,
                    receivedBytes: receivedBytes,
                    completed: completed,
                    sha256Verified: verified,
                    route: route.name
                )
                sendResponse(conn, status: 200, contentType: "application/json", body: Data(OneSendProtocol.shared.encodeUploadAck(ack: ack).utf8))
            } catch {
                activeTransfer?.failedMessage = "The incoming file could not be verified or saved."
                statusNote = "The incoming file could not be verified or saved."
                sendResponse(conn, status: 500, body: Data("Write failed".utf8))
            }
            return
        }

        sendResponse(conn, status: 404, body: Data("Not found".utf8))
    }

    private func peerAddress(_ conn: NWConnection) -> String? {
        guard case let .hostPort(host, _) = conn.endpoint else { return nil }
        let raw = Self.cleanHostString("\(host)")
        let value = raw.lowercased().hasPrefix("::ffff:") ? String(raw.dropFirst(7)) : raw
        return OneSendProtocol.shared.isLocalIPv4(value: value) ? value : nil
    }

    private func sendResponse(
        _ conn: NWConnection,
        status: Int,
        contentType: String = "text/plain",
        extraHeaders: [String: String] = [:],
        body: Data
    ) {
        let reason = status == 200 ? "OK" : status == 206 ? "Partial Content" : status == 403 ? "Forbidden" : status == 404 ? "Not Found" : "Error"
        var header = "HTTP/1.1 \(status) \(reason)\r\nContent-Type: \(contentType)\r\nContent-Length: \(body.count)\r\nConnection: close\r\n"
        for (k, v) in extraHeaders { header += "\(k): \(v)\r\n" }
        header += "\r\n"
        var packet = Data(header.utf8)
        packet.append(body)
        conn.send(content: packet, completion: .contentProcessed { _ in conn.cancel() })
    }

    private func existingPartSize(transferId: String, fileId: String) -> Int64 {
        let url = inboxFolder.appending(path: "\(transferId)-\(fileId).part")
        return Int64((try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0)
    }

    private func persistTrust() {
        let state = OneSendTrustState(deviceIds: trustedIds, visibility: visibility)
        UserDefaults.standard.set(OneSendProtocol.shared.encodeTrustState(state: state), forKey: trustKey)
    }

    nonisolated private static func sha256Hex(of url: URL) throws -> String {
        let handle = try FileHandle(forReadingFrom: url)
        defer { try? handle.close() }
        var hasher = SHA256()
        while let data = try handle.read(upToCount: 65_536), !data.isEmpty {
            hasher.update(data: data)
        }
        return hasher.finalize().map { String(format: "%02x", $0) }.joined()
    }

    nonisolated private static func parseContentLength(_ header: String) -> Int {
        for line in header.components(separatedBy: "\r\n").dropFirst() {
            if line.lowercased().hasPrefix("content-length:") {
                return Int(line.split(separator: ":").last?.trimmingCharacters(in: .whitespaces) ?? "0") ?? 0
            }
        }
        return 0
    }

    private static func parseHeaders<S: Sequence>(_ lines: S) -> [String: String] where S.Element == String {
        var map: [String: String] = [:]
        for line in lines {
            if let idx = line.firstIndex(of: ":") {
                map[line[..<idx].lowercased()] = line[line.index(after: idx)...].trimmingCharacters(in: .whitespaces)
            }
        }
        return map
    }

    private static func randomPin() -> String {
        String(format: "%06d", Int.random(in: 100_000...999_999))
    }

    nonisolated private static func cleanHostString(_ raw: String) -> String {
        raw.components(separatedBy: "%").first ?? raw
    }

    static func detectLocalIPv4() -> String {
        var ifaddr: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&ifaddr) == 0, let first = ifaddr else { return "127.0.0.1" }
        defer { freeifaddrs(ifaddr) }
        var candidate = "127.0.0.1"
        var ptr: UnsafeMutablePointer<ifaddrs>? = first
        while let current = ptr {
            let flags = Int32(current.pointee.ifa_flags)
            if let address = current.pointee.ifa_addr,
               (flags & IFF_UP) != 0, (flags & IFF_LOOPBACK) == 0, address.pointee.sa_family == UInt8(AF_INET) {
                var hostname = [CChar](repeating: 0, count: Int(NI_MAXHOST))
                if getnameinfo(address, socklen_t(address.pointee.sa_len), &hostname, socklen_t(hostname.count), nil, 0, NI_NUMERICHOST) == 0 {
                    let ip = String(cString: hostname)
                    let name = String(cString: current.pointee.ifa_name)
                    if OneSendProtocol.shared.isLocalIPv4(value: ip) {
                        if name == "en0" { return ip }
                        candidate = ip
                    }
                }
            }
            ptr = current.pointee.ifa_next
        }
        return candidate
    }
}

enum OneSendQRCode {
    static func image(for value: String) -> CGImage? {
        let context = CIContext()
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(value.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let scaled = output.transformed(by: CGAffineTransform(scaleX: 10, y: 10))
        return context.createCGImage(scaled, from: scaled.extent)
    }
}
