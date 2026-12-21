import Foundation
import OneAppShared
#if os(iOS)
import PhotosUI
import UIKit
#endif
import SwiftUI
import UniformTypeIdentifiers

struct OneSendBannerCard: View {
    let strings: MobileStrings
    let onSend: () -> Void
    let onReceive: () -> Void
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let dark = colorScheme == .dark
        let teal = dark ? OneSendPalette.teal : Color(red: 0.059, green: 0.463, blue: 0.431)
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                TimelineView(.animation(paused: reduceMotion)) { timeline in
                    let t = reduceMotion ? 0.0 : timeline.date.timeIntervalSinceReferenceDate
                    let pulse = reduceMotion ? 1.0 : 1.0 + sin(t * 2.6) * 0.08
                    ZStack {
                        Circle()
                            .fill(OneSendPalette.teal.opacity(dark ? 0.22 : 0.16))
                            .frame(width: 48 * pulse, height: 48 * pulse)
                        Circle()
                            .fill(OneSendPalette.amber)
                            .frame(width: 38, height: 38)
                        Text("1")
                            .font(StudioFontLoader.heading(18, weight: .black))
                            .foregroundStyle(OneSendPalette.navy)
                        Circle()
                            .fill(OneSendPalette.emerald)
                            .frame(width: 10, height: 10)
                            .overlay(Circle().strokeBorder(dark ? OneSendPalette.navy : Color.white, lineWidth: 1.5))
                            .offset(x: 14, y: -14)
                    }
                    .frame(width: 50, height: 50)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(strings["onesend_title"])
                        .font(StudioFontLoader.heading(17, weight: .bold))
                        .foregroundStyle(.primary)
                    Text(strings["onesend_banner_sub"])
                        .font(StudioFontLoader.body(12.5))
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }
                Spacer(minLength: 0)
            }
            HStack(spacing: 10) {
                Button(action: onSend) {
                    Label(strings["onesend_back_send"], systemImage: "paperplane.fill")
                        .font(StudioFontLoader.heading(13.5, weight: .bold))
                        .foregroundStyle(OneSendPalette.navy)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, minHeight: 40)
                        .background(OneSendPalette.amber, in: Capsule())
                }
                .buttonStyle(.plain)
                Button(action: onReceive) {
                    Label(strings["onesend_receive"], systemImage: "arrow.down.circle.fill")
                        .font(StudioFontLoader.heading(13.5, weight: .bold))
                        .foregroundStyle(teal)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, minHeight: 40)
                        .background(teal.opacity(0.14), in: Capsule())
                        .overlay(Capsule().strokeBorder(teal.opacity(0.45), lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
        }
        .padding(14)
        .studioGlassCard(cornerRadius: 20, tint: OneSendPalette.teal.opacity(dark ? 0.08 : 0.05))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(
                    LinearGradient(
                        colors: [OneSendPalette.teal.opacity(0.55), OneSendPalette.amber.opacity(0.35)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    lineWidth: 1.2
                )
        )
    }
}

private enum OneSendPalette {
    static let teal = Color(red: 0.176, green: 0.831, blue: 0.749)       // #2DD4BF
    static let emerald = Color(red: 0.063, green: 0.725, blue: 0.506)    // #10B981
    static let amber = Color(red: 0.980, green: 0.749, blue: 0.141)      // #FABF24
    static let magenta = Color(red: 0.910, green: 0.353, blue: 0.722)    // #E85AB8
    static let blue = Color(red: 0.231, green: 0.510, blue: 0.965)       // #3B82F6
    static let orange = Color(red: 0.976, green: 0.451, blue: 0.086)     // #F97316
    static let navy = Color(red: 0.043, green: 0.071, blue: 0.149)       // #0B1226
    static let card = Color(red: 0.094, green: 0.133, blue: 0.251)       // #182240

    static func badgeColor(for os: String) -> Color {
        let lower = os.lowercased()
        if lower.contains("iphone") || lower.contains("ipad") || lower.contains("ios") { return magenta }
        if lower.contains("android") { return emerald }
        if lower.contains("mac") || lower.contains("win") || lower.contains("linux") || lower.contains("pc") { return blue }
        return orange
    }
}

struct OneSendView: View {
    @ObservedObject var workspace: AppleWorkspace
    let strings: MobileStrings
    var initialFiles: [URL] = []
    var startOnReceive: Bool = false

    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @StateObject private var engine = OneSendEngine()

    @State private var showingReceive = false
    @State private var filePicker = false
    #if os(iOS)
    @State private var photoPicker = false
    @State private var selectedPhotos: [PhotosPickerItem] = []
    #endif
    @State private var textSheet = false
    @State private var draftText = ""
    @State private var trustOnAccept = false
    @State private var enterCode = false
    @State private var code = ""
    @State private var address = ""
    @State private var scanQR = false
    @State private var seeded = false
    @Namespace private var modeNS

    var body: some View {
        NavigationStack {
            ZStack {
                LinearGradient(
                    colors: colorScheme == .dark
                        ? [OneSendPalette.navy, Color(red: 0.06, green: 0.095, blue: 0.20), OneSendPalette.navy]
                        : [Color(red: 0.92, green: 0.95, blue: 1.0), Color(red: 0.97, green: 0.98, blue: 1.0)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                .ignoresSafeArea()

                if showingReceive {
                    receiveContent
                        .transition(reduceMotion ? .opacity : .asymmetric(
                            insertion: .move(edge: .trailing).combined(with: .opacity),
                            removal: .move(edge: .trailing).combined(with: .opacity)
                        ))
                } else {
                    sendContent
                        .transition(reduceMotion ? .opacity : .asymmetric(
                            insertion: .move(edge: .leading).combined(with: .opacity),
                            removal: .move(edge: .leading).combined(with: .opacity)
                        ))
                }
            }
            .navigationTitle(showingReceive ? strings["onesend_receive"] : strings["onesend_send_title"])
            #if os(iOS)
            .navigationBarTitleDisplayMode(.inline)
            #endif
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(showingReceive ? strings["onesend_back_send"] : strings["action.close"]) {
                        if showingReceive {
                            withAnimation(reduceMotion ? nil : .spring(response: 0.36, dampingFraction: 0.82)) {
                                showingReceive = false
                            }
                        } else {
                            dismiss()
                        }
                    }
                }
                ToolbarItem(placement: .primaryAction) {
                    if showingReceive {
                        visibilityMenu
                    } else {
                        Button {
                            withAnimation(reduceMotion ? nil : .spring(response: 0.36, dampingFraction: 0.82)) {
                                showingReceive = true
                            }
                        } label: {
                            HStack(spacing: 6) {
                                Circle()
                                    .fill(engine.visibility == .off ? Color.secondary : OneSendPalette.emerald)
                                    .frame(width: 7, height: 7)
                                Text(strings["onesend_receive"])
                                    .font(StudioFontLoader.heading(13, weight: .semibold))
                            }
                            .padding(.horizontal, 12)
                            .padding(.vertical, 6)
                            .background(OneSendPalette.teal.opacity(0.16), in: Capsule())
                            .overlay(Capsule().strokeBorder(OneSendPalette.teal.opacity(0.45), lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .onAppear {
            engine.workspace = workspace
            engine.start()
            if startOnReceive { showingReceive = true }
            if !seeded && !initialFiles.isEmpty {
                seeded = true
                engine.addFiles(initialFiles)
            }
        }
        .onDisappear { engine.stop() }
        .onChange(of: engine.activeTransfer?.completed) { _, done in
            #if os(iOS)
            if done == true {
                UINotificationFeedbackGenerator().notificationOccurred(.success)
            }
            #endif
        }
        .onChange(of: engine.pendingOffer?.id) { _, id in
            if id != nil && !showingReceive {
                withAnimation(reduceMotion ? nil : .spring(response: 0.38, dampingFraction: 0.8)) {
                    showingReceive = true
                }
            }
        }
        .fileImporter(isPresented: $filePicker, allowedContentTypes: [.item], allowsMultipleSelection: true) { res in
            if case .success(let urls) = res { engine.addFiles(urls) }
        }
        #if os(iOS)
        .photosPicker(
            isPresented: $photoPicker,
            selection: $selectedPhotos,
            maxSelectionCount: max(1, OneSendEngine.queueLimit - engine.queuedFiles.count),
            matching: .any(of: [.images, .videos])
        )
        .onChange(of: selectedPhotos) { _, selection in
            guard !selection.isEmpty else { return }
            selectedPhotos.removeAll()
            Task {
                let urls = await loadPickedMedia(selection)
                if !urls.isEmpty { engine.addFiles(urls, removePickerCopies: true) }
            }
        }
        #endif
        .alert(
            engine.pendingPair.map { String(format: strings["onesend_pair_prompt"], $0.peer.name) } ?? "",
            isPresented: Binding(get: { engine.pendingPair != nil }, set: { _ in })
        ) {
            Button(strings["onesend_connect"]) {
                engine.decidePair(true)
                showingReceive = false
            }
            Button(strings["onesend_decline"], role: .cancel) { engine.decidePair(false) }
        } message: {
            Text(strings["onesend_pair_both_directions"])
        }
        .sheet(isPresented: $enterCode, onDismiss: { code = ""; address = "" }) {
            pairCodeEditor
        }
        #if os(iOS)
        .sheet(isPresented: $scanQR) {
            NavigationStack {
                OneSendQrScanner { result in
                    scanQR = false
                    if let result { engine.connectQR(result) }
                    else { engine.statusNote = strings["onesend_scan_error"] }
                }
                .navigationTitle(strings["onesend_scan"])
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button(strings["action.close"]) { scanQR = false }
                    }
                }
            }
        }
        #endif
        .sheet(isPresented: $textSheet) {
            NavigationStack {
                Form {
                    TextField(strings["onesend_text_placeholder"], text: $draftText, axis: .vertical)
                        .lineLimit(4...10)
                    #if os(iOS)
                    if let clip = UIPasteboard.general.string, !clip.isEmpty {
                        Button("Paste from clipboard") { draftText = clip }
                    }
                    #endif
                }
                .navigationTitle(strings["onesend_send_text"])
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button(strings["action.close"]) { textSheet = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button(strings["action.ok"]) {
                            engine.sharedText = draftText.trimmingCharacters(in: .whitespacesAndNewlines)
                            textSheet = false
                        }
                    }
                }
            }
            .presentationDetents([.medium])
        }
    }

    // MARK: - Send Screen

    private var sendContent: some View {
        ScrollView {
            VStack(spacing: 16) {
                if let peer = engine.connectedPeer {
                    HStack {
                        Text(String(format: strings["onesend_connected"], peer.name))
                            .font(StudioFontLoader.heading(17, weight: .semibold))
                        Spacer()
                        Button(strings["onesend_disconnect"]) { engine.disconnect() }.buttonStyle(.bordered)
                    }
                    queuedFilesCard
                    sendActionBar
                } else {
                    modeSwitcher
                    switch engine.mode {
                    case .nearby:
                        radarStage
                        Button(strings["onesend_connect"], systemImage: "link") { engine.connectNearby() }
                            .buttonStyle(.borderedProminent)
                            .disabled(engine.connecting || engine.selectedPeer == nil || !engine.serverRunning)
                    case .qrCode:
                        pairCredentials(showQR: true)
                        #if os(iOS)
                        Button(strings["onesend_scan"], systemImage: "qrcode.viewfinder") {
                            if OneSendQrScanner.isAvailable { scanQR = true }
                            else { engine.statusNote = strings["onesend_scan_error"] }
                        }
                        .buttonStyle(.borderedProminent)
                        .disabled(engine.connecting || !engine.serverRunning)
                        #endif
                    case .code:
                        pairCredentials(showQR: false)
                        Button(strings["onesend_enter_code"], systemImage: "number") { enterCode = true }
                            .buttonStyle(.borderedProminent)
                            .disabled(engine.connecting || !engine.serverRunning)
                    default:
                        EmptyView()
                    }
                }

                if let transfer = engine.activeTransfer, !transfer.isIncoming {
                    transferProgressCard(transfer)
                        .transition(.move(edge: .bottom).combined(with: .opacity))
                }

                if !engine.statusNote.isEmpty {
                    Text(engine.statusNote)
                        .font(StudioFontLoader.body(12.5))
                        .foregroundStyle(OneSendPalette.amber)
                }
            }
            .padding(16)
        }
    }

    private var queuedFilesCard: some View {
        let count = engine.queuedFiles.count
        let primary = engine.queuedFiles.first
        let subtitle: String = {
            if count == 0 && engine.sharedText.isEmpty { return strings["onesend_add_hint"] }
            if count == 0 { return "Text snippet · \(engine.sharedText.count) chars" }
            let size = OneSendProtocol.shared.formatBytes(bytes: engine.totalQueuedBytes)
            let selection = String(format: strings["onesend_queued_count"], count, OneSendEngine.queueLimit)
            return "\(selection) · \(size)"
        }()
        return HStack(spacing: 12) {
            ZStack {
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(count == 0 && !engine.sharedText.isEmpty ? OneSendPalette.teal.opacity(0.22) : Color(red: 0.85, green: 0.25, blue: 0.35).opacity(0.22))
                    .frame(width: 44, height: 44)
                Text(count == 0 && !engine.sharedText.isEmpty ? "TXT" : (primary?.url.pathExtension.uppercased().prefix(3) ?? "PDF"))
                    .font(.system(size: 11, weight: .bold))
                    .foregroundStyle(count == 0 && !engine.sharedText.isEmpty ? OneSendPalette.teal : Color(red: 0.96, green: 0.45, blue: 0.50))
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(primary?.name ?? (engine.sharedText.isEmpty ? strings["onesend_no_files"] : engine.sharedText))
                    .font(StudioFontLoader.heading(15, weight: .semibold))
                    .lineLimit(1)
                Text(subtitle)
                    .font(StudioFontLoader.body(12.5))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
            }
            Spacer()
            if count > 0 || !engine.sharedText.isEmpty {
                Button { engine.clearQueue() } label: {
                    Image(systemName: "xmark.circle.fill").foregroundStyle(.secondary)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Clear queued files")
            }
            Menu {
                #if os(iOS)
                Button(strings["pick_from_photos"], systemImage: "photo.on.rectangle") { photoPicker = true }
                    .disabled(count >= OneSendEngine.queueLimit)
                #endif
                Button(strings["pick_from_files"], systemImage: "folder") { filePicker = true }
                    .disabled(count >= OneSendEngine.queueLimit)
                Button(strings["onesend_send_text"], systemImage: "text.bubble") {
                    draftText = engine.sharedText
                    textSheet = true
                }
            } label: {
                Image(systemName: "plus")
                    .font(.system(size: 18, weight: .bold))
                    .foregroundStyle(OneSendPalette.blue)
                    .frame(width: 36, height: 36)
                    .background(OneSendPalette.blue.opacity(0.14), in: Circle())
            }
            .accessibilityLabel("Add files to send")
        }
        .padding(14)
        .studioGlassCard(cornerRadius: 18)
    }

    private var radarStage: some View {
        TimelineView(.animation(paused: reduceMotion)) { timeline in
            let t = reduceMotion ? 0.0 : timeline.date.timeIntervalSinceReferenceDate
            GeometryReader { geo in
                let w = geo.size.width
                let h = geo.size.height
                let center = CGPoint(x: w / 2, y: h / 2)
                let maxR = min(w, h) * 0.44
                let sending = engine.activeTransfer != nil && !(engine.activeTransfer?.isIncoming ?? true) && !(engine.activeTransfer?.completed ?? true) && !(engine.activeTransfer?.paused ?? false)
                let done = engine.activeTransfer?.completed == true && !(engine.activeTransfer?.isIncoming ?? true)

                ZStack {
                    // Expanding concentric sonar rings
                    ForEach(0..<4, id: \.self) { idx in
                        let progress = reduceMotion ? Double(idx + 1) / 4.0 : ((t * 0.32 + Double(idx) * 0.25).truncatingRemainder(dividingBy: 1.0))
                        let radius = 34 + progress * (maxR - 20)
                        Circle()
                            .strokeBorder(
                                (done ? OneSendPalette.emerald : sending ? OneSendPalette.teal : OneSendPalette.blue)
                                    .opacity(reduceMotion ? 0.25 : max(0.0, (1.0 - progress) * 0.55)),
                                lineWidth: sending ? 1.8 : 1.2
                            )
                            .frame(width: radius * 2, height: radius * 2)
                            .position(center)
                    }

                    // Rotating radar sweep wedge
                    if !reduceMotion {
                        Circle()
                            .fill(
                                AngularGradient(
                                    colors: [.clear, .clear, (done ? OneSendPalette.emerald : OneSendPalette.teal).opacity(sending ? 0.26 : 0.14)],
                                    center: .center
                                )
                            )
                            .frame(width: maxR * 2, height: maxR * 2)
                            .rotationEffect(.degrees((t * (sending ? 140 : 48)).truncatingRemainder(dividingBy: 360)))
                            .position(center)
                            .allowsHitTesting(false)
                    }

                    // Static faint orbit rings
                    ForEach([0.45, 0.72, 0.96], id: \.self) { scale in
                        Circle()
                            .strokeBorder(Color.secondary.opacity(0.14), lineWidth: 1)
                            .frame(width: maxR * 2 * scale, height: maxR * 2 * scale)
                            .position(center)
                    }

                    // Packet particles flying along arc to selected peer
                    if sending || done, let peerIdx = engine.peers.firstIndex(where: { $0.id == engine.selectedPeer?.id }) {
                        let target = peerPosition(index: peerIdx, total: engine.peers.count, center: center, radius: maxR * 0.78, time: t)
                        Path { path in
                            path.move(to: center)
                            path.addLine(to: target)
                        }
                        .stroke(
                            (done ? OneSendPalette.emerald : OneSendPalette.teal).opacity(done ? 0.8 : 0.45),
                            style: StrokeStyle(lineWidth: 2, dash: done ? [] : [6, 6])
                        )
                        if sending && !reduceMotion {
                            ForEach(0..<4, id: \.self) { p in
                                let u = (t * 1.15 + Double(p) * 0.25).truncatingRemainder(dividingBy: 1.0)
                                Circle()
                                    .fill(OneSendPalette.amber)
                                    .frame(width: 9, height: 9)
                                    .shadow(color: OneSendPalette.amber.opacity(0.8), radius: 6)
                                    .position(
                                        x: center.x + (target.x - center.x) * u,
                                        y: center.y + (target.y - center.y) * u
                                    )
                            }
                        }
                    }

                    // Center glowing "1" orb
                    let pulse = reduceMotion ? 1.0 : 1.0 + sin(t * 2.8) * 0.055
                    Button {
                        engine.refreshDiscovery()
                    } label: {
                        ZStack {
                            Circle()
                                .fill((done ? OneSendPalette.emerald : OneSendPalette.amber).opacity(0.22))
                                .frame(width: 78 * pulse, height: 78 * pulse)
                                .blur(radius: 6)
                            Circle()
                                .fill(done ? OneSendPalette.emerald : OneSendPalette.amber)
                                .frame(width: 56, height: 56)
                                .shadow(color: (done ? OneSendPalette.emerald : OneSendPalette.amber).opacity(0.55), radius: 14)
                            if done {
                                Image(systemName: "checkmark")
                                    .font(.system(size: 24, weight: .black))
                                    .foregroundStyle(OneSendPalette.navy)
                            } else {
                                Text("1")
                                    .font(StudioFontLoader.heading(26, weight: .black))
                                    .foregroundStyle(OneSendPalette.navy)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                    .position(center)
                    .accessibilityLabel("Rescan nearby devices")

                    // Discovered peer nodes
                    ForEach(Array(engine.peers.enumerated()), id: \.element.id) { idx, peer in
                        let pos = peerPosition(index: idx, total: engine.peers.count, center: center, radius: maxR * 0.78, time: t)
                        let selected = engine.selectedPeer?.id == peer.id
                        let tint = OneSendPalette.badgeColor(for: peer.os)
                        Button {
                            #if os(iOS)
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            #endif
                            withAnimation(reduceMotion ? nil : .spring(response: 0.3, dampingFraction: 0.72)) {
                                engine.selectedPeerId = peer.id
                            }
                        } label: {
                            VStack(spacing: 5) {
                                ZStack {
                                    if selected {
                                        Circle()
                                            .strokeBorder(OneSendPalette.teal, lineWidth: 2.5)
                                            .frame(width: 60, height: 60)
                                    }
                                    Circle()
                                        .fill(OneSendPalette.card.opacity(0.95))
                                        .frame(width: 50, height: 50)
                                    Circle()
                                        .strokeBorder(tint, lineWidth: 2.2)
                                        .frame(width: 50, height: 50)
                                    Text(peer.initials)
                                        .font(StudioFontLoader.heading(15, weight: .bold))
                                        .foregroundStyle(tint)
                                    if peer.trusted {
                                        Image(systemName: "checkmark.seal.fill")
                                            .font(.system(size: 14))
                                            .foregroundStyle(OneSendPalette.emerald)
                                            .offset(x: 18, y: -18)
                                    }
                                }
                                Text(peer.name)
                                    .font(StudioFontLoader.body(11.5, weight: .semibold))
                                    .lineLimit(1)
                                    .frame(maxWidth: 96)
                            }
                        }
                        .buttonStyle(.plain)
                        .position(pos)
                        .transition(.scale.combined(with: .opacity))
                    }

                    if engine.peers.isEmpty {
                        Text(strings["onesend_waiting_peers"])
                            .font(StudioFontLoader.body(12.5, weight: .medium))
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal, 18)
                            .padding(.vertical, 8)
                            .studioGlassCapsule()
                            .position(x: center.x, y: h - 22)
                    }
                }
            }
        }
        .frame(height: 300)
    }

    private func peerPosition(index: Int, total: Int, center: CGPoint, radius: CGFloat, time: TimeInterval) -> CGPoint {
        let baseAngles: [Double] = [-2.25, -0.58, 2.35, 0.72, -1.55, 1.55]
        let angle = index < baseAngles.count
            ? baseAngles[index]
            : (Double(index) / Double(max(1, total))) * .pi * 2 - .pi / 2
        let bob = reduceMotion ? 0 : sin(time * 1.4 + Double(index) * 1.7) * 5.0
        return CGPoint(
            x: center.x + cos(angle) * radius,
            y: center.y + sin(angle) * radius + bob
        )
    }

    private var modeSwitcher: some View {
        HStack(spacing: 10) {
            modeCard(.nearby, title: strings["onesend_mode_nearby"], subtitle: strings["onesend_mode_nearby_sub"], accent: OneSendPalette.teal)
            modeCard(.qrCode, title: strings["onesend_mode_qr"], subtitle: strings["onesend_mode_qr_sub"], accent: OneSendPalette.blue)
            modeCard(.code, title: strings["onesend_mode_code"], subtitle: strings["onesend_mode_code_sub"], accent: Color.indigo)
        }
    }

    private func modeCard(_ item: OneSendMode, title: String, subtitle: String, accent: Color) -> some View {
        let active = engine.mode == item
        return Button {
            withAnimation(reduceMotion ? nil : .spring(response: 0.34, dampingFraction: 0.78)) {
                engine.mode = item
            }
        } label: {
            VStack(spacing: 4) {
                Text(title)
                    .font(StudioFontLoader.heading(14, weight: .bold))
                    .foregroundStyle(active ? accent : .primary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
                Text(subtitle)
                    .font(StudioFontLoader.body(11))
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity, minHeight: 62)
            .padding(.horizontal, 8)
            .background {
                if active {
                    RoundedRectangle(cornerRadius: 16, style: .continuous)
                        .fill(accent.opacity(0.14))
                        .matchedGeometryEffect(id: "onesend-mode", in: modeNS)
                }
            }
            .studioGlassCard(cornerRadius: 16)
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .strokeBorder(active ? accent : Color.clear, lineWidth: 1.6)
            )
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(active ? .isSelected : [])
    }

    private var sendActionBar: some View {
        let transfer = engine.activeTransfer
        let idle = transfer == nil || transfer?.completed == true || transfer?.failedMessage != nil
        let canSend = engine.connectedPeer != nil && idle && (!engine.queuedFiles.isEmpty || !engine.sharedText.isEmpty)
        let title = engine.connectedPeer.map { String(format: strings["onesend_send_to"], $0.name) } ?? strings["onesend_connect"]
        return Button(title, systemImage: "paperplane.fill", action: engine.sendToSelectedPeer)
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(!canSend)
    }

    private var receiveContent: some View {
        ScrollView {
            VStack(spacing: 14) {
                if let pending = engine.pendingOffer {
                    incomingOfferCard(pending)
                        .transition(reduceMotion ? .opacity : .asymmetric(
                            insertion: .scale(scale: 0.94).combined(with: .opacity),
                            removal: .opacity
                        ))
                }

                if let transfer = engine.activeTransfer {
                    transferProgressCard(transfer)
                }

                if engine.connectedPeer != nil {
                    Button(strings["onesend_back_send"]) { showingReceive = false }.buttonStyle(.borderedProminent)
                } else {
                    pairCredentials(showQR: true)
                }
                if !engine.statusNote.isEmpty { Text(engine.statusNote).font(.caption).foregroundStyle(.secondary) }

                autoRouteInfoCard

                if !engine.history.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(strings["onesend_recent"])
                            .font(StudioFontLoader.heading(16, weight: .semibold))
                        ForEach(engine.history.prefix(6)) { item in
                            HStack(spacing: 10) {
                                Image(systemName: item.route == .gallery ? "photo.fill" : item.route == .text ? "text.bubble.fill" : "doc.fill")
                                    .foregroundStyle(item.verified ? OneSendPalette.emerald : OneSendPalette.amber)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(item.title).font(StudioFontLoader.heading(14, weight: .semibold)).lineLimit(1)
                                    Text(item.detail).font(StudioFontLoader.body(12)).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if item.verified {
                                    Image(systemName: "checkmark.shield.fill").foregroundStyle(OneSendPalette.emerald)
                                }
                            }
                            .padding(12)
                            .studioGlassCard(cornerRadius: 14)
                        }
                    }
                }
            }
            .padding(16)
        }
    }

    private var visibilityMenu: some View {
        let (label, icon): (String, String) = {
            switch engine.visibility {
            case .trustedOnly: return (strings["onesend_vis_trusted"], "person.badge.shield.checkmark")
            case .off: return (strings["onesend_vis_off"], "eye.slash")
            default: return (strings["onesend_vis_everyone"], "eye")
            }
        }()
        return Menu {
            Picker(strings["onesend_visibility"], selection: Binding(
                get: { engine.visibility },
                set: { engine.setVisibility($0) }
            )) {
                Label(strings["onesend_vis_everyone"], systemImage: "eye").tag(OneSendVisibility.everyone)
                Label(strings["onesend_vis_trusted"], systemImage: "person.badge.shield.checkmark").tag(OneSendVisibility.trustedOnly)
                Label(strings["onesend_vis_off"], systemImage: "eye.slash").tag(OneSendVisibility.off)
            }
        } label: {
            Label(strings["onesend_visibility"], systemImage: icon)
                .labelStyle(.iconOnly)
        }
        .accessibilityValue(label)
    }

    private func incomingOfferCard(_ pending: OneSendPendingOffer) -> some View {
        let offer = pending.offer
        let badge = OneSendPalette.badgeColor(for: offer.senderOs)
        let summary: String = {
            if !offer.files.isEmpty {
                return "\(offer.summaryTitle) · \(OneSendProtocol.shared.formatBytes(bytes: offer.totalBytes))"
            }
            return offer.textSnippet ?? "Text note"
        }()
        return VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                ZStack {
                    Circle().fill(badge.opacity(0.2)).frame(width: 44, height: 44)
                    Text(OneSendProtocolKt.defaultInitials(os: offer.senderOs))
                        .font(StudioFontLoader.heading(14, weight: .bold))
                        .foregroundStyle(badge)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(offer.senderName).font(StudioFontLoader.heading(16, weight: .bold))
                    Text(summary).font(StudioFontLoader.body(13)).foregroundStyle(.secondary).lineLimit(2)
                }
                Spacer()
            }
            Toggle(strings["onesend_trust_sender"], isOn: $trustOnAccept)
                .font(StudioFontLoader.body(13))
                .tint(OneSendPalette.teal)
            HStack(spacing: 10) {
                Button {
                    trustOnAccept = false
                    engine.declinePendingOffer()
                } label: {
                    Text(strings["onesend_decline"])
                        .font(StudioFontLoader.heading(14.5, weight: .semibold))
                        .foregroundStyle(.primary)
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background(Color.secondary.opacity(0.20), in: RoundedRectangle(cornerRadius: AppleStudioPalette.buttonRadius, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: AppleStudioPalette.buttonRadius, style: .continuous)
                                .strokeBorder(Color.primary.opacity(0.18), lineWidth: 1)
                        )
                }
                .buttonStyle(.plain)
                Button {
                    #if os(iOS)
                    UINotificationFeedbackGenerator().notificationOccurred(.success)
                    #endif
                    let trust = trustOnAccept
                    trustOnAccept = false
                    engine.acceptPendingOffer(trustSender: trust)
                } label: {
                    Text(strings["onesend_accept"])
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(StudioAccentButtonStyle())
            }
        }
        .padding(16)
        .studioGlassCard(cornerRadius: 20)
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .strokeBorder(OneSendPalette.teal.opacity(0.65), lineWidth: 1.5)
        )
    }

    private func transferProgressCard(_ transfer: OneSendTransferProgress) -> some View {
        let speedLine = OneSendProtocol.shared.formatSpeedAndEta(
            transferredBytes: transfer.transferredBytes,
            totalBytes: transfer.totalBytes,
            bytesPerSecond: transfer.bytesPerSecond
        )
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(transfer.title)
                    .font(StudioFontLoader.heading(15, weight: .bold))
                    .lineLimit(1)
                Spacer()
                Text(transfer.completed ? "100%" : "\(transfer.percent)%")
                    .font(StudioFontLoader.heading(15, weight: .bold))
                    .foregroundStyle(transfer.completed ? OneSendPalette.emerald : OneSendPalette.teal)
                    .monospacedDigit()
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.secondary.opacity(0.18))
                    Capsule()
                        .fill(LinearGradient(
                            colors: transfer.completed ? [OneSendPalette.emerald, OneSendPalette.teal] : [OneSendPalette.teal, OneSendPalette.emerald],
                            startPoint: .leading,
                            endPoint: .trailing
                        ))
                        .frame(width: max(8, geo.size.width * transfer.fraction))
                        .animation(reduceMotion ? nil : .easeOut(duration: 0.2), value: transfer.fraction)
                }
            }
            .frame(height: 10)

            Text(speedLine)
                .font(StudioFontLoader.body(12.5))
                .foregroundStyle(.secondary)
                .monospacedDigit()

            if transfer.fileCount > 1 && !transfer.awaitingAcceptance {
                Text(String(format: strings["onesend_file_progress"], transfer.fileNumber, transfer.fileCount))
                    .font(StudioFontLoader.body(12.5))
                    .foregroundStyle(.secondary)
                    .monospacedDigit()
            }

            HStack {
                if let err = transfer.failedMessage {
                    Label(err, systemImage: "exclamationmark.triangle.fill")
                        .font(StudioFontLoader.body(12, weight: .medium))
                        .foregroundStyle(.red)
                } else if transfer.completed {
                    Label(
                        transfer.sha256Verified ? strings["onesend_verified"] : strings["onesend_done"],
                        systemImage: "checkmark.shield.fill"
                    )
                    .font(StudioFontLoader.body(12, weight: .semibold))
                    .foregroundStyle(OneSendPalette.emerald)
                } else {
                    Text(strings[transfer.awaitingAcceptance ? "onesend_waiting_approval" : "onesend_resume_hint"])
                        .font(StudioFontLoader.body(12, weight: .medium))
                        .foregroundStyle(OneSendPalette.emerald)
                }
                Spacer()
                if !transfer.isIncoming && !transfer.awaitingAcceptance && !transfer.completed && transfer.failedMessage == nil {
                    Button(transfer.paused ? strings["onesend_resume"] : strings["onesend_pause"]) {
                        engine.togglePauseOutgoing()
                    }
                    .buttonStyle(.bordered)
                }
            }
        }
        .padding(16)
        .studioGlassCard(cornerRadius: 18)
    }

    private func pairCredentials(showQR: Bool) -> some View {
        VStack(spacing: 9) {
            Text(strings["onesend_pair_title"]).font(StudioFontLoader.heading(17, weight: .semibold))
            if !engine.pairingQR.isEmpty && engine.visibility != .off {
                if showQR, let qr = OneSendQRCode.image(for: engine.pairingQR) {
                    Image(decorative: qr, scale: 1)
                        .interpolation(.none)
                        .resizable().scaledToFit()
                        .frame(width: 174, height: 174)
                        .padding(14)
                        .background(.white, in: RoundedRectangle(cornerRadius: 10))
                }
                Text(engine.formattedPin).font(.title.bold()).monospacedDigit()
                Text(verbatim: "\(engine.localHost):\(engine.listeningPort)").font(.caption.monospaced())
                Text(strings[showQR ? "onesend_pair_scan_hint" : "onesend_pair_code_hint"])
                    .font(.caption).multilineTextAlignment(.center).foregroundStyle(.secondary)
            } else {
                Text(strings["onesend_pair_wifi_hint"]).font(.caption).foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(15)
        .studioGlassCard(cornerRadius: 18)
    }

    private var pairCodeEditor: some View {
        let target = address.trimmingCharacters(in: .whitespacesAndNewlines)
        let fields = target.split(separator: ":", omittingEmptySubsequences: false)
        let host = fields.first.map(String.init) ?? ""
        let port = fields.count == 2 ? Int(fields[1]) : fields.count == 1 ? Int(OneSendProtocol.shared.DEFAULT_PORT) : nil
        let canConnect = OneSendProtocol.shared.isPairCode(value: code) &&
            (target.isEmpty && engine.selectedPeer != nil ||
             OneSendProtocol.shared.isLocalIPv4(value: host) && port.map { (1...65_535).contains($0) } == true)
        return NavigationStack {
            Form {
                if !engine.peers.isEmpty {
                    Section(strings["onesend_code_choose"]) {
                        ForEach(engine.peers, id: \.id) { peer in
                            Button {
                                engine.selectedPeerId = peer.id
                                address = ""
                            } label: {
                                HStack {
                                    Text(peer.name)
                                    Spacer()
                                    if engine.selectedPeer?.id == peer.id { Image(systemName: "checkmark") }
                                }
                            }
                        }
                    }
                }
                TextField(strings["onesend_code_label"], text: $code)
                    #if os(iOS)
                    .keyboardType(.numberPad)
                    #endif
                    .onChange(of: code) { _, value in
                        let trimmed = String(value.filter { $0.isASCII && $0.isNumber }.prefix(6))
                        if code != trimmed { code = trimmed }
                    }
                TextField(strings["onesend_address"], text: $address)
            }
            .navigationTitle(strings["onesend_enter_code"])
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(strings["action.close"]) { enterCode = false }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(strings["onesend_connect"]) {
                        if target.isEmpty { engine.connectNearby(code: code) }
                        else if let port { engine.connect(host: host, port: port, code: code) }
                        enterCode = false
                    }
                    .disabled(!canConnect)
                }
            }
        }
    }

    private var autoRouteInfoCard: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(strings["onesend_route_title"])
                .font(StudioFontLoader.heading(14.5, weight: .bold))
            Text(strings["onesend_route_body"])
                .font(StudioFontLoader.body(12.5))
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .studioGlassCard(cornerRadius: 16)
    }
}
