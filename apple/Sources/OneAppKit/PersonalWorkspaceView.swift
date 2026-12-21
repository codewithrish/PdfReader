import AVFoundation
import AVKit
import Foundation
import ImageIO
import OneAppShared
import PDFKit
import QuickLook
import SwiftUI
import UniformTypeIdentifiers
import UserNotifications
import ZIPFoundation
#if os(iOS)
import PhotosUI
#endif

private enum AppleSection: String, CaseIterable, Identifiable {
    case home, library, bookmarks, gallery, tools, onesend, notes, reminders, vault, settings
    var id: String { rawValue }
    var symbol: String {
        switch self {
        case .home: "house"
        case .library: "folder"
        case .bookmarks: "bookmark"
        case .gallery: "photo.on.rectangle"
        case .tools: "doc.on.doc"
        case .onesend: "paperplane.fill"
        case .notes: "note.text"
        case .reminders: "checklist"
        case .vault: "lock.shield"
        case .settings: "gearshape"
        }
    }
    #if os(iOS)
    var mobileSymbol: String {
        switch self {
        case .tools: "square.grid.2x2"
        case .gallery: "photo"
        default: symbol
        }
    }
    #endif

    func title(_ s: OneAppStrings) -> String {
        switch self {
        case .home: s.home
        case .library: s.library
        case .bookmarks: s.bookmarks
        case .gallery: s.gallery
        case .tools: s.tools
        case .onesend: "OneSend"
        case .notes: s.notes
        case .reminders: s.reminders
        case .vault: s.privateGallery
        case .settings: s.settings
        }
    }
}

public struct OneAppWorkspaceView: View {
    @Environment(\.colorScheme) private var colorScheme
    @StateObject private var store = AppleWorkspace()
    @State private var selectedSection: AppleSection = .home
    #if os(iOS)
    @State private var presentedSection: AppleSection?
    @AppStorage("mobileIntroCompleted") private var introCompleted = false
    private let mobileTabs: [AppleSection] = [.home, .library, .gallery, .tools, .settings]
    #endif
    @State private var seededToolId: String?
    @State private var seededToolFiles: [URL] = []
    @State private var oneSendFiles: [URL] = []
    @State private var oneSendStartReceive = false
    @State private var pendingDocumentId: String?
    @State private var pendingNoteId: String?
    #if os(iOS)
    @State private var showKaju = false
    @State private var kajuFormTool: String?
    #endif

    public init() {
        StudioFontLoader.registerIfNeeded()
        #if DEBUG
        if UserDefaults.standard.bool(forKey: "oneappUITest") {
            if let name = UserDefaults.standard.string(forKey: "oneappInitialTab"),
               let section = AppleSection(rawValue: name) {
                #if os(iOS)
                if [.home, .library, .gallery, .tools, .settings].contains(section) {
                    _selectedSection = State(initialValue: section)
                } else {
                    _presentedSection = State(initialValue: section)
                }
                #else
                _selectedSection = State(initialValue: section)
                #endif
            }
            _seededToolId = State(initialValue: UserDefaults.standard.string(forKey: "oneappInitialTool"))
            _oneSendStartReceive = State(initialValue: UserDefaults.standard.bool(forKey: "oneappOneSendReceive"))
        }
        #endif
    }

    public var body: some View {
        let language = store.state.settings().language
        let s = OneAppStrings(language: language)
        let mobile = MobileStrings(language: language)
        Group {
            #if os(macOS)
            NavigationSplitView {
                List(AppleSection.allCases, selection: $selectedSection) { section in
                    Label(section.title(s), systemImage: section.symbol).tag(section)
                }
                .navigationTitle("One App")
                .listStyle(.sidebar)
            } detail: {
                sectionView(selectedSection, strings: s)
            }
            #else
            Group {
                if #available(iOS 26.0, *) {
                    TabView(selection: $selectedSection) {
                        ForEach(mobileTabs) { section in
                            sectionView(section, strings: s)
                                .tabItem {
                                    Label(mobile["tab." + section.rawValue], systemImage: section.mobileSymbol)
                                }
                                .tag(section)
                        }
                    }
                    .tint(colorScheme == .dark ? Color(argb: MobileDesignTokens.shared.colors(dark: true).primary) : Color(argb: MobileDesignTokens.shared.colors(dark: false).indigo))
                } else {
                    TabView(selection: $selectedSection) {
                        ForEach(mobileTabs) { section in
                            sectionView(section, strings: s)
                                .toolbar(.hidden, for: .tabBar)
                                .tabItem { Label(mobile["tab." + section.rawValue], systemImage: section.mobileSymbol) }
                                .tag(section)
                        }
                    }
                    .safeAreaInset(edge: .bottom, spacing: 0) {
                        MobileDock(items: mobileTabs.map { section in
                            MobileDockItem(id: section, title: mobile["tab." + section.rawValue],
                                symbol: section.mobileSymbol, selectedSymbol: section.mobileSymbol + ".fill")
                        }, selection: $selectedSection)
                    }
                }
            }
            .fullScreenCover(isPresented: Binding(get: { !introCompleted }, set: { if !$0 { introCompleted = true } })) {
                MobileOnboarding(strings: mobile) { introCompleted = true }
            }
            .fullScreenCover(isPresented: Binding(
                get: { presentedSection == .onesend },
                set: { if !$0 && presentedSection == .onesend { presentedSection = nil } }
            ), onDismiss: { oneSendFiles = []; oneSendStartReceive = false }) {
                sectionView(.onesend, strings: s)
            }
            .sheet(item: Binding(
                get: { presentedSection == .onesend ? nil : presentedSection },
                set: { presentedSection = $0 }
            )) { section in
                sectionView(section, strings: s)
                    .safeAreaInset(edge: .top, spacing: 0) {
                        HStack {
                            Spacer()
                            Button(mobile["action.close"]) { presentedSection = nil }
                                .padding(.trailing, 16)
                                .padding(.vertical, 8)
                        }
                        .background(.regularMaterial)
                    }
            }
            .overlay(alignment: .bottomTrailing) {
                KajuFloatingButton(label: mobile["kaju_pill"], showPill: selectedSection == .home) {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    showKaju = true
                }
                .padding(.trailing, 16)
                .padding(.bottom, 76)
            }
            .sheet(isPresented: $showKaju) {
                KajuAssistantSheet(
                    store: store,
                    strings: mobile,
                    onNavigateTab: { tab in
                        if let section = AppleSection(rawValue: tab) { navigate(to: section) }
                    },
                    onOpenFeature: { feature, urls in
                        switch feature {
                        case "notes": navigate(to: .notes)
                        case "reminders": navigate(to: .reminders)
                        case "bookmarks": navigate(to: .bookmarks)
                        case "private_vault": navigate(to: .vault)
                        case "form_resize": kajuFormTool = "form_resize"
                        case "form_pack": kajuFormTool = "form_pack"
                        case "onesend_send": openOneSend(urls, receive: false)
                        case "onesend_receive": openOneSend([], receive: true)
                        default: break
                        }
                    },
                    onOpenTool: { toolId, url in
                        seededToolId = toolId
                        seededToolFiles = url.map { [$0] } ?? []
                        navigate(to: .tools)
                    },
                    onOpenDocument: { doc in
                        if doc.type == .image || doc.type == .video { navigate(to: .gallery) }
                        else { pendingDocumentId = doc.id; navigate(to: .library) }
                    },
                    onOpenNote: { note in
                        pendingNoteId = note.id; navigate(to: .notes)
                    },
                    onDismiss: { showKaju = false }
                )
                .presentationDetents([.large, .medium])
                .presentationDragIndicator(.visible)
            }
            .sheet(isPresented: Binding(get: { kajuFormTool != nil }, set: { if !$0 { kajuFormTool = nil } })) {
                if let kajuFormTool {
                    MobileFormTools(resize: kajuFormTool == "form_resize", strings: mobile, onOneSend: { urls in openOneSend(urls) })
                }
            }
            #endif
        }
        .onOpenURL { url in
            guard url.isFileURL else { return }
            Task {
                let imported = await store.importFiles([url])
                if let document = imported.first {
                    if document.type == .image || document.type == .video {
                        navigate(to: .gallery)
                    } else {
                        pendingDocumentId = document.id
                        navigate(to: .library)
                    }
                }
            }
        }
        .preferredColorScheme(preferredScheme(for: store.state.settings().theme))
        .onReceive(NotificationCenter.default.publisher(for: .oneAppOpenReminder)) { note in
            if let id = note.userInfo?["id"] as? String {
                store.pendingReminderId = id
                navigate(to: .reminders)
            }
        }
        .alert("One App", isPresented: Binding(
            get: { store.message != nil },
            set: { if !$0 { store.message = nil } }
        )) {
            Button(mobile["action.ok"], role: .cancel) { store.message = nil }
        } message: { Text(store.message ?? "") }
    }

    private func navigate(to section: AppleSection) {
        #if os(iOS)
        if !mobileTabs.contains(section) {
            presentedSection = section
            return
        }
        presentedSection = nil
        #endif
        selectedSection = section
    }

    private func openOneSend(_ urls: [URL] = [], receive: Bool = false) {
        oneSendFiles = urls
        oneSendStartReceive = receive
        navigate(to: .onesend)
    }

    @ViewBuilder
    private func sectionView(_ section: AppleSection, strings s: OneAppStrings) -> some View {
        switch section {
        case .home:
            AppleHomeView(
                store: store,
                strings: s,
                onNavigate: navigate(to:),
                onOpenTool: { toolId in
                    seededToolId = toolId; seededToolFiles = []; navigate(to: .tools)
                },
                onOpenDocument: { doc in
                    pendingDocumentId = doc.id; navigate(to: .library)
                },
                onOpenNote: { note in
                    pendingNoteId = note.id; navigate(to: .notes)
                },
                onOneSend: { urls, receive in
                    openOneSend(urls, receive: receive)
                }
            )
        case .library:
            AppleLibraryView(
                store: store,
                strings: s,
                bookmarksOnly: false,
                pendingDocumentId: $pendingDocumentId,
                onSendToTool: { toolId, url in
                    seededToolId = toolId; seededToolFiles = [url]; navigate(to: .tools)
                },
                onSendMultipleToTool: { toolId, urls in
                    seededToolId = toolId; seededToolFiles = urls; navigate(to: .tools)
                },
                onAllTools: {
                    seededToolId = nil; seededToolFiles = []; navigate(to: .tools)
                },
                onOneSend: { urls in openOneSend(urls) }
            )
        case .bookmarks:
            AppleLibraryView(
                store: store,
                strings: s,
                bookmarksOnly: true,
                pendingDocumentId: .constant(nil),
                onSendToTool: { toolId, url in
                    seededToolId = toolId; seededToolFiles = [url]; navigate(to: .tools)
                },
                onSendMultipleToTool: { toolId, urls in
                    seededToolId = toolId; seededToolFiles = urls; navigate(to: .tools)
                },
                onAllTools: {
                    seededToolId = nil; seededToolFiles = []; navigate(to: .tools)
                },
                onOneSend: { urls in openOneSend(urls) }
            )
        case .gallery:
            AppleGalleryView(
                store: store,
                strings: s,
                onOpenVault: { navigate(to: .vault) },
                onImagesToPdf: { urls in
                    seededToolId = "IMAGE"; seededToolFiles = urls; navigate(to: .tools)
                },
                onOneSend: { urls in openOneSend(urls) }
            )
        case .tools:
            PdfWorkspaceView(
                pinnedIds: store.state.pinnedToolIds(),
                language: s.language,
                onTogglePin: { id in store.change { _ = store.state.togglePinnedTool(toolId: id) } },
                onRecordTool: { id in store.change { store.state.recordHomeAction(actionId: "tool:\(id)") } },
                preselectedToolId: seededToolId,
                preselectedFiles: seededToolFiles,
                onClearSeed: { seededToolId = nil; seededToolFiles = [] },
                onOneSend: { urls in openOneSend(urls) }
            )
        case .onesend:
            OneSendView(
                workspace: store,
                strings: MobileStrings(language: s.language),
                initialFiles: oneSendFiles,
                startOnReceive: oneSendStartReceive
            )
        case .notes:
            AppleNotesView(store: store, strings: s, pendingNoteId: $pendingNoteId)
        case .reminders:
            AppleRemindersView(store: store, strings: s)
        case .vault:
            PrivateGalleryView()
        case .settings:
            AppleSettingsView(store: store, strings: s, onNavigate: navigate(to:))
        }
    }
}

extension Notification.Name {
    static let oneAppOpenReminder = Notification.Name("com.codewithrish.oneapp.openReminder")
}

@MainActor
final class AppleNotificationDelegate: NSObject, UNUserNotificationCenterDelegate {
    static let shared = AppleNotificationDelegate()
    weak var store: AppleWorkspace?

    func registerCategories() {
        let done = UNNotificationAction(identifier: "DONE", title: "Done", options: [])
        let snooze = UNNotificationAction(identifier: "SNOOZE", title: "Snooze 10 min", options: [])
        let category = UNNotificationCategory(identifier: "ONEAPP_REMINDER", actions: [done, snooze], intentIdentifiers: [])
        let center = UNUserNotificationCenter.current()
        center.setNotificationCategories([category])
        center.delegate = self
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let id = response.notification.request.identifier.replacingOccurrences(of: "oneapp-", with: "")
        let action = response.actionIdentifier
        Task { @MainActor in
            if let store = self.store {
                if action == "DONE" {
                    store.change { _ = store.state.toggleReminderDone(id: id, now: clockMilliseconds(), zone: Kotlinx_datetimeTimeZone.Companion.shared.currentSystemDefault()) }
                } else if action == "SNOOZE" {
                    let target = clockMilliseconds() + 600_000
                    if store.change({ store.state.snoozeReminder(id: id, dueAt: target) }),
                       let updated = store.state.reminderById(id: id) {
                        await store.schedule(updated)
                    }
                } else {
                    NotificationCenter.default.post(name: .oneAppOpenReminder, object: nil, userInfo: ["id": id])
                }
            }
            completionHandler()
        }
    }
}

@MainActor
final class AppleWorkspace: ObservableObject {
    let state = PersonalWorkspace()
    @Published private(set) var revision = 0
    @Published var message: String?
    @Published var pendingReminderId: String?
    let folder: URL
    private var available = true

    init() {
        #if DEBUG
        if UserDefaults.standard.bool(forKey: "oneappUITest") {
            folder = FileManager.default.temporaryDirectory.appending(path: "workspace-test-\(UUID().uuidString)", directoryHint: .isDirectory)
        } else {
            folder = URL.applicationSupportDirectory.appending(path: "OneAppWorkspace", directoryHint: .isDirectory)
        }
        #else
        folder = URL.applicationSupportDirectory.appending(path: "OneAppWorkspace", directoryHint: .isDirectory)
        #endif
        AppleNotificationDelegate.shared.store = self
        AppleNotificationDelegate.shared.registerCategories()
        let metadata = folder.appending(path: "workspace.json")
        guard FileManager.default.fileExists(atPath: metadata.path) else { return }
        do { try state.restore(encoded: String(contentsOf: metadata, encoding: .utf8)) }
        catch {
            available = false
            message = "Could not open your saved workspace."
        }
    }

    @discardableResult
    func change(_ action: () throws -> Void) -> Bool {
        guard available else { message = "Your saved workspace could not be opened."; return false }
        let before = state.encode()
        do {
            try action()
            try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
            try Data(state.encode().utf8).write(to: folder.appending(path: "workspace.json"), options: .atomic)
            revision += 1
            return true
        } catch {
            try? state.restore(encoded: before)
            message = error.localizedDescription
            return false
        }
    }

    func documentURL(_ document: LibraryDocument) -> URL {
        let name = URL(fileURLWithPath: document.name).lastPathComponent
        return folder.appending(path: "files").appending(path: document.id).appending(path: name)
    }

    func noteAssetURL(noteId: String, kind: String, name: String) -> URL {
        folder.appending(path: "note-assets").appending(path: noteId).appending(path: kind).appending(path: name)
    }

    @discardableResult
    func importFiles(_ urls: [URL]) async -> [LibraryDocument] {
        guard available else { return [] }
        let base = folder
        let workspace = PersonalWorkspace()
        let items = urls.map { url in
            let type = UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? ""
            let size = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
            return workspace.addDocumentWithSize(name: url.lastPathComponent, contentType: type, sizeBytes: Int64(size), now: clockMilliseconds(), relativePath: "")
        }
        let destinations = items.map { doc in
            base.appending(path: "files").appending(path: doc.id).appending(path: URL(fileURLWithPath: doc.name).lastPathComponent)
        }
        let copied = await Task.detached(priority: .userInitiated) {
            var ok: [Int] = []
            for (idx, src) in urls.enumerated() {
                let access = src.startAccessingSecurityScopedResource()
                defer { if access { src.stopAccessingSecurityScopedResource() } }
                do {
                    let dst = destinations[idx]
                    try FileManager.default.createDirectory(at: dst.deletingLastPathComponent(), withIntermediateDirectories: true)
                    try FileManager.default.copyItem(at: src, to: dst)
                    ok.append(idx)
                } catch {}
            }
            return ok
        }.value
        guard !copied.isEmpty else { message = "Could not import the selected files."; return [] }
        let imported = copied.map { items[$0] }
        if change({ imported.forEach { state.putDocument(document: $0) } }) { return imported }
        for idx in copied { try? FileManager.default.removeItem(at: destinations[idx].deletingLastPathComponent()) }
        return []
    }

    func open(_ document: LibraryDocument) -> URL? {
        let url = documentURL(document)
        guard FileManager.default.fileExists(atPath: url.path) else { message = "The imported copy is unavailable."; return nil }
        change { state.openDocument(id: document.id, now: clockMilliseconds()) }
        return url
    }

    func remove(_ document: LibraryDocument) {
        if change({ state.removeDocument(id: document.id) }) {
            try? FileManager.default.removeItem(at: documentURL(document).deletingLastPathComponent())
        }
    }

    func cancelNotification(id: String) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: ["oneapp-" + id])
        center.removeDeliveredNotifications(withIdentifiers: ["oneapp-" + id])
    }

    func schedule(_ reminder: WorkspaceReminder) async {
        cancelNotification(id: reminder.id)
        guard reminder.active, let alert = reminder.alertAt else { return }
        do {
            let center = UNUserNotificationCenter.current()
            guard try await center.requestAuthorization(options: [.alert, .sound]) else {
                message = "Reminder saved. Enable notifications in Settings to receive alerts."
                return
            }
            let content = UNMutableNotificationContent()
            content.title = "One App reminder"
            content.body = reminder.title
            content.sound = .default
            content.categoryIdentifier = "ONEAPP_REMINDER"
            let delay = max(1, Double(alert.int64Value - clockMilliseconds()) / 1000.0)
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: delay, repeats: false)
            try await center.add(UNNotificationRequest(identifier: "oneapp-" + reminder.id, content: content, trigger: trigger))
        } catch {
            message = "Reminder saved. Could not schedule system alert."
        }
    }
}

// ---- Home ----

private struct AppleHomeView: View {
    @ObservedObject var store: AppleWorkspace
    let strings: OneAppStrings
    let onNavigate: (AppleSection) -> Void
    let onOpenTool: (String) -> Void
    let onOpenDocument: (LibraryDocument) -> Void
    let onOpenNote: (WorkspaceNote) -> Void
    var onOneSend: ([URL], Bool) -> Void = { _, _ in }

    #if os(iOS)
    @State private var search = ""

    var body: some View {
        let mobile = MobileStrings(language: strings.language)
        let recents = store.state.recentDocuments()
        let tools = PdfWorkspace()
        let actions: [(id: String, key: String, icon: String, color: Color)] = [
            ("SCAN", "home_action_scan", "viewfinder", Color(argb: MobileDesignTokens.shared.secondary)),
            ("IMAGE", "home_action_photo_pdf", "photo.on.rectangle", .mint),
            ("MERGE", "home_action_merge", "arrow.triangle.merge", .indigo),
            ("COMPRESS", "home_action_compress", "arrow.down.right.and.arrow.up.left", Color(argb: MobileDesignTokens.shared.colors(dark: true).primary))
        ]
        let pinned = store.state.pinnedToolIds()
            .filter { id in !actions.contains { $0.id == id } }
            .compactMap { tools.tool(id: $0) }
        let term = search.trimmingCharacters(in: .whitespacesAndNewlines)

        NavigationStack {
            ScrollView {
                LazyVStack(alignment: .leading, spacing: 16) {
                    if !term.isEmpty {
                        let matches = tools.tools.filter { tool in
                            tool.label.localizedCaseInsensitiveContains(term) ||
                                mobile["tool_detail_\(tool.id.lowercased())"].localizedCaseInsensitiveContains(term) ||
                                mobile["tool_label_\(tool.id.lowercased())"].localizedCaseInsensitiveContains(term) ||
                                actions.contains { $0.id == tool.id && mobile[$0.key].localizedCaseInsensitiveContains(term) }
                        }
                        ForEach(matches, id: \.id) { tool in
                            let localizedKey = actions.first { $0.id == tool.id }?.key
                            let title = localizedKey.map { mobile[$0] } ?? mobile["tool_label_\(tool.id.lowercased())"]
                            searchToolRow(tool, title: title)
                        }
                        ForEach(store.state.documents(query: term, bookmarksOnly: false), id: \.id) { document in
                            recentRow(document)
                        }
                        let notes = store.state.notes(query: term)
                        if !notes.isEmpty {
                            Text(strings.notes).font(StudioFontLoader.heading(18))
                            ForEach(notes, id: \.id) { note in
                                Button { onOpenNote(note) } label: {
                                    Label(note.displayTitle, systemImage: "note.text")
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                        .padding(12).studioGlassCard()
                                }.buttonStyle(.plain)
                            }
                        }
                        Button(strings.browseFiles, systemImage: "folder") { onNavigate(.library) }
                            .buttonStyle(.bordered)
                    } else {
                        Label(mobile["home_local_privacy"], systemImage: "checkmark.shield")
                            .font(StudioFontLoader.body(12, weight: .medium))
                            .padding(.horizontal, 12).padding(.vertical, 9)
                            .studioGlassCapsule()

                        Text(mobile["home_quick_actions"]).font(StudioFontLoader.heading(21))
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 10) {
                            ForEach(actions.map { $0.id }, id: \.self) { id in
                                if let action = actions.first(where: { $0.id == id }) {
                                    Button { onOpenTool(id) } label: {
                                        VStack(alignment: .leading, spacing: 8) {
                                            Image(systemName: action.icon)
                                                .frame(width: 40, height: 40)
                                                .foregroundStyle(action.color)
                                                .background(action.color.opacity(0.16), in: RoundedRectangle(cornerRadius: 12))
                                            Text(mobile[action.key]).font(StudioFontLoader.heading(15, weight: .semibold))
                                        }
                                        .frame(maxWidth: .infinity, minHeight: 91, alignment: .topLeading)
                                        .padding(12).studioGlassCard()
                                    }.buttonStyle(.plain)
                                }
                            }
                        }
                        OneSendBannerCard(
                            strings: mobile,
                            onSend: { onOneSend([], false) },
                            onReceive: { onOneSend([], true) }
                        )
                        if !recents.isEmpty {
                            Text(mobile["home_recent"]).font(StudioFontLoader.heading(18))
                            ForEach(recents.prefix(6), id: \.id) { recentRow($0) }
                        }
                        if !pinned.isEmpty {
                            Text(mobile["home_pinned"]).font(StudioFontLoader.heading(18))
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack {
                                    ForEach(pinned, id: \.id) { tool in
                                        Button(tool.label, systemImage: "pin") { onOpenTool(tool.id) }.buttonStyle(.bordered)
                                    }
                                }
                            }
                        }
                        Text(mobile["home_personal"]).font(StudioFontLoader.heading(18))
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                personalButton(.notes, strings.notes)
                                personalButton(.reminders, strings.reminders)
                                personalButton(.bookmarks, strings.bookmarks)
                                personalButton(.vault, mobile["home_private"])
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background { StudioBackdrop() }
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $search, placement: .navigationBarDrawer(displayMode: .always), prompt: mobile["home_search_everything"])
        }
    }

    private func searchToolRow(_ tool: PdfWorkspaceTool, title: String) -> some View {
        Button { onOpenTool(tool.id) } label: {
            HStack {
                Image(systemName: "doc")
                Text(title)
                Spacer()
            }
            .padding(12)
            .studioGlassCard()
        }
        .buttonStyle(.plain)
    }

    private func personalButton(_ section: AppleSection, _ label: String) -> some View {
        Button(label, systemImage: section.symbol) { onNavigate(section) }
            .buttonStyle(.bordered)
    }

    private func recentRow(_ document: LibraryDocument) -> some View {
        Button { onOpenDocument(document) } label: {
            HStack(spacing: 10) {
                AppleDocumentThumb(url: store.documentURL(document), type: document.type, size: CGSize(width: 32, height: 38))
                Text(document.name).font(StudioFontLoader.body(14, weight: .semibold)).lineLimit(1)
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(.secondary)
            }
            .padding(10).studioGlassCard()
        }
        .buttonStyle(.plain)
    }
    #else
    var body: some View {
        NavigationStack {
            ZStack {
                StudioBackdrop()
                ScrollView {
                    VStack(alignment: .leading, spacing: 18) {
                        StudioHeroCard(title: store.state.homeUsage().recent.isEmpty ? strings.welcomeTitle : strings.workspaceTitle, subtitle: strings.workspaceWelcomeDetail)
                        HStack(spacing: 10) {
                            Button(strings.browseFiles) { onNavigate(.library) }.buttonStyle(.borderedProminent)
                            Button(strings.notes) { onNavigate(.notes) }.buttonStyle(.bordered)
                            Button(strings.reminders) { onNavigate(.reminders) }.buttonStyle(.bordered)
                        }
                        Text("Quick access").font(StudioFontLoader.heading(18))
                        let shortcutIds = store.state.homeUsage().shortcuts()
                        let shortcutColumns = shortcutIds.count == 3
                            ? [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)]
                            : [GridItem(.adaptive(minimum: 112), spacing: 10)]
                        LazyVGrid(columns: shortcutColumns, spacing: 10) {
                            ForEach(shortcutIds, id: \.self) { id in
                                let sc = [WorkspaceHomeShortcut.gallery, .bookmarks, .tools].first { $0.id == id }
                                let tool = PdfWorkspace().tools.first { "tool:\($0.id)" == id }
                                Button {
                                    switch sc {
                                    case .gallery: onNavigate(.gallery)
                                    case .bookmarks: onNavigate(.bookmarks)
                                    case .tools: onNavigate(.tools)
                                    case nil: if let t = tool { onOpenTool(t.id) }
                                    default: if let t = tool { onOpenTool(t.id) }
                                    }
                                } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        Image(systemName: sc == .gallery ? "photo" : sc == .bookmarks ? "bookmark" : "wrench.and.screwdriver")
                                            .font(.system(size: 16, weight: .semibold))
                                        Text(sc?.label ?? tool?.label ?? id)
                                            .font(StudioFontLoader.heading(13.5, weight: .semibold))
                                            .lineLimit(1)
                                            .minimumScaleFactor(0.85)
                                    }
                                    .frame(maxWidth: .infinity, minHeight: 62, alignment: .topLeading)
                                    .padding(12)
                                    .studioGlassCard(cornerRadius: 16)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        #if os(iOS)
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Personal tools").font(StudioFontLoader.heading(18))
                            LazyVGrid(columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)], spacing: 10) {
                                Button { onNavigate(.bookmarks) } label: {
                                    Label(strings.bookmarks, systemImage: "bookmark")
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.85)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                }.buttonStyle(.bordered)
                                Button { onNavigate(.notes) } label: {
                                    Label(strings.notes, systemImage: "note.text")
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.85)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                }.buttonStyle(.bordered)
                                Button { onNavigate(.reminders) } label: {
                                    Label(strings.reminders, systemImage: "checklist")
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.85)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                }.buttonStyle(.bordered)
                                Button { onNavigate(.vault) } label: {
                                    Label(strings.privateGallery, systemImage: "lock.shield")
                                        .lineLimit(1)
                                        .minimumScaleFactor(0.85)
                                        .frame(maxWidth: .infinity, alignment: .leading)
                                }.buttonStyle(.bordered)
                            }
                        }
                        #endif
                        let recents = store.state.recentDocuments()
                        OneSendBannerCard(
                            strings: mobile,
                            onSend: { onOneSend([], false) },
                            onReceive: { onOneSend([], true) }
                        )
                        if !recents.isEmpty {
                            Text("Recently opened").font(StudioFontLoader.heading(18))
                            ForEach(recents.prefix(6), id: \.id) { doc in
                                Button {
                                    onOpenDocument(doc)
                                } label: {
                                    HStack(spacing: 10) {
                                        AppleDocumentThumb(url: store.documentURL(doc), type: doc.type, size: CGSize(width: 36, height: 42))
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(doc.name).font(StudioFontLoader.heading(14, weight: .semibold)).lineLimit(1)
                                            Text(doc.type.label).font(.caption).foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        Image(systemName: "chevron.right").font(.caption).foregroundStyle(.secondary)
                                    }
                                    .padding(10)
                                    .studioGlassCard(cornerRadius: 14)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        Text(strings.guideTitle).font(StudioFontLoader.heading(18))
                        VStack(spacing: 8) {
                            ForEach(DocumentCatalogKt.workspaceHomeGuide, id: \.toolId) { item in
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.title).font(StudioFontLoader.heading(14, weight: .semibold))
                                        Text(item.detail).font(StudioFontLoader.body(12.5)).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Button("Try") { onOpenTool(item.toolId) }.buttonStyle(.bordered)
                                }
                                .padding(12)
                                .studioGlassCard(cornerRadius: 16)
                            }
                        }
                    }
                    .padding(16)
                }
            }
            .navigationTitle("One App")
        }
    }
    #endif
}

// ---- Library & Bookmarks ----

private struct AppleLibraryView: View {
    @ObservedObject var store: AppleWorkspace
    let strings: OneAppStrings
    let bookmarksOnly: Bool
    @Binding var pendingDocumentId: String?
    let onSendToTool: (String, URL) -> Void
    let onSendMultipleToTool: (String, [URL]) -> Void
    let onAllTools: () -> Void
    var onOneSend: ([URL]) -> Void = { _ in }

    #if os(iOS)
    @State private var pdfPreview: LibraryDocument?
    @State private var openFormPack = false
    @State private var libraryScope = "all"
    @State private var selecting = false
    @State private var selectedIds: Set<String> = []
    #endif
    @State private var search = ""
    @State private var category: WorkspaceDocumentType?
    @State private var importing = false
    @State private var quickLookURL: URL?
    @State private var textPreview: TextPreviewPayload?
    @State private var renameTarget: LibraryDocument?
    @State private var renameText = ""

    var body: some View {
        let sourceCounts = store.state.documentCounts(query: search, bookmarksOnly: bookmarksOnly)
        let sourceFiles = store.state.documentsByCategory(query: search, bookmarksOnly: bookmarksOnly, category: category)
        #if os(iOS)
        let counts = sourceCounts.filter { $0.key != .image && $0.key != .video }
        let libraryFiles = sourceFiles.filter { $0.type != .image && $0.type != .video }
        let files = scopedFiles(libraryFiles)
        let docTypes: [WorkspaceDocumentType] = [.pdf, .word, .excel, .ppt, .csv, .txt, .html, .ebook, .archive, .none]
        let mobile = MobileStrings(language: strings.language)
        #else
        let counts = sourceCounts
        let files = sourceFiles
        let docTypes: [WorkspaceDocumentType] = [.pdf, .word, .excel, .ppt, .csv, .txt, .html, .image, .video, .ebook, .archive, .none]
        #endif
        let totalCount = counts.values.reduce(0) { $0 + $1.intValue }
        NavigationStack {
            ZStack {
                StudioBackdrop()
                ScrollView {
                    LazyVStack(alignment: .leading, spacing: 12) {
                        #if os(macOS)
                        StudioHeroCard(title: bookmarksOnly ? strings.bookmarks : strings.library, subtitle: "\(files.count) file(s)")
                        #endif
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                Button("\(strings.allDocuments) \(totalCount)") {
                                    category = nil
                                    #if os(iOS)
                                    libraryScope = "all"
                                    #endif
                                }
                                    .buttonStyle(.bordered).tint(category == nil ? .indigo : .secondary)
                                #if os(iOS)
                                if !bookmarksOnly {
                                    Button(mobile["home_recent"]) { libraryScope = "recent"; category = nil }
                                        .buttonStyle(.bordered).tint(libraryScope == "recent" ? .indigo : .secondary)
                                    Button(strings.bookmarks) { libraryScope = "favorites"; category = nil }
                                        .buttonStyle(.bordered).tint(libraryScope == "favorites" ? .indigo : .secondary)
                                    Button(mobile["form_pack"]) { openFormPack = true }.buttonStyle(.bordered)
                                }
                                #endif
                                ForEach(docTypes, id: \.name) { type in
                                    if let c = counts[type], c.intValue > 0 {
                                        Button("\(type.label) \(c.intValue)") {
                                            category = type
                                            #if os(iOS)
                                            libraryScope = "all"
                                            #endif
                                        }
                                            .buttonStyle(.bordered).tint(category == type ? .indigo : .secondary)
                                    }
                                }
                            }
                        }
                        if files.isEmpty {
                            StudioEmptyState(
                                title: bookmarksOnly ? strings.noBookmarks : strings.noDocuments, icon: "folder",
                                action: MobileStrings(language: strings.language)["library_import"]
                            ) { importing = true }
                        }
                        #if os(iOS)
                        if selecting && !selectedIds.isEmpty {
                            let pickedFiles = files.filter { selectedIds.contains($0.id) }
                            let pickedURLs = pickedFiles.map { store.documentURL($0) }
                            let pickedPdfs = pickedFiles.filter { $0.type == .pdf }.map { store.documentURL($0) }
                            VStack(alignment: .leading, spacing: 8) {
                                Text(String(format: mobile["library_selected_count"], Int64(pickedFiles.count)))
                                    .font(StudioFontLoader.heading(14, weight: .semibold))
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 8) {
                                        if pickedPdfs.count >= 2 {
                                            Button(mobile["library_merge"], systemImage: "arrow.triangle.merge") {
                                                selecting = false; selectedIds.removeAll()
                                                onSendMultipleToTool("MERGE", pickedPdfs)
                                            }.buttonStyle(.borderedProminent)
                                        }
                                        if let firstPdf = pickedPdfs.first {
                                            Button(mobile["library_compress"], systemImage: "arrow.down.right.and.arrow.up.left") {
                                                selecting = false; selectedIds.removeAll()
                                                onSendToTool("COMPRESS", firstPdf)
                                            }.buttonStyle(.bordered)
                                        }
                                        if !pickedURLs.isEmpty {
                                            Button(mobile["onesend_title"], systemImage: "paperplane.fill") {
                                                selecting = false; selectedIds.removeAll()
                                                onOneSend(pickedURLs)
                                            }
                                            .buttonStyle(.borderedProminent)
                                            .tint(Color(red: 0.176, green: 0.831, blue: 0.749))
                                            ShareLink(items: pickedURLs) {
                                                Label(mobile["library_share"], systemImage: "square.and.arrow.up")
                                            }.buttonStyle(.bordered)
                                        }
                                        Button(mobile["library_delete"], systemImage: "trash", role: .destructive) {
                                            pickedFiles.forEach { store.remove($0) }
                                            selectedIds.removeAll(); selecting = false
                                        }.buttonStyle(.bordered)
                                    }
                                }
                            }
                            .padding(12)
                            .studioGlassCard(cornerRadius: 16)
                        }
                        #endif
                        ForEach(files, id: \.id) { file in
                            #if os(iOS)
                            let isPicked = selectedIds.contains(file.id)
                            #endif
                            HStack(spacing: 12) {
                                #if os(iOS)
                                if selecting {
                                    Button {
                                        if isPicked { selectedIds.remove(file.id) } else { selectedIds.insert(file.id) }
                                    } label: {
                                        Image(systemName: isPicked ? "checkmark.circle.fill" : "circle")
                                            .font(.system(size: 22))
                                            .foregroundStyle(isPicked ? Color(argb: MobileDesignTokens.shared.colors(dark: true).primary) : .secondary)
                                    }.buttonStyle(.plain)
                                }
                                #endif
                                Button {
                                    #if os(iOS)
                                    if selecting {
                                        if isPicked { selectedIds.remove(file.id) } else { selectedIds.insert(file.id) }
                                        return
                                    }
                                    #endif
                                    openPreview(file)
                                } label: {
                                    HStack(spacing: 12) {
                                        AppleDocumentThumb(url: store.documentURL(file), type: file.type, size: CGSize(width: 44, height: 54))
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(file.name).font(StudioFontLoader.heading(14, weight: .semibold)).lineLimit(1)
                                            Text("\(file.type.label) · \(DocumentCatalogKt.formatFileSizeBytes(bytes: file.sizeBytes))")
                                                .font(StudioFontLoader.body(12)).foregroundStyle(.secondary)
                                        }
                                    }
                                }
                                .buttonStyle(.plain)
                                Spacer()
                                #if os(iOS)
                                if !selecting {
                                    Button { store.change { store.state.toggleBookmark(id: file.id) } } label: {
                                        Image(systemName: file.bookmarked ? "bookmark.fill" : "bookmark")
                                    }.buttonStyle(.plain)
                                        .accessibilityLabel(file.bookmarked ? "Remove bookmark" : "Bookmark \(file.name)")
                                    Menu {
                                        Button(mobile["onesend_send_via"], systemImage: "paperplane.fill") {
                                            if let url = store.open(file) { onOneSend([url]) }
                                        }
                                        Button("Rename") { renameText = file.name; renameTarget = file }
                                        Button("Send to Tool") {
                                            if let url = store.open(file) {
                                                let target = file.type == .pdf ? "COMPRESS" : file.type == .image ? "IMAGE" : file.type == .word ? "WORD" : file.type == .excel || file.type == .csv ? "EXCEL" : file.type == .ppt ? "SLIDES" : "TEXT"
                                                onSendToTool(target, url)
                                            }
                                        }
                                        Button("Remove", role: .destructive) { store.remove(file) }
                                    } label: { Image(systemName: "ellipsis.circle") }
                                        .accessibilityLabel("More actions for \(file.name)")
                                }
                                #else
                                Button { store.change { store.state.toggleBookmark(id: file.id) } } label: {
                                    Image(systemName: file.bookmarked ? "bookmark.fill" : "bookmark")
                                }.buttonStyle(.plain)
                                    .accessibilityLabel(file.bookmarked ? "Remove bookmark" : "Bookmark \(file.name)")
                                Menu {
                                    Button("Rename") { renameText = file.name; renameTarget = file }
                                    Button("Send to Tool") {
                                        if let url = store.open(file) {
                                            let target = file.type == .pdf ? "COMPRESS" : file.type == .image ? "IMAGE" : file.type == .word ? "WORD" : file.type == .excel || file.type == .csv ? "EXCEL" : file.type == .ppt ? "SLIDES" : "TEXT"
                                            onSendToTool(target, url)
                                        }
                                    }
                                    Button("Remove", role: .destructive) { store.remove(file) }
                                } label: { Image(systemName: "ellipsis.circle") }
                                    .accessibilityLabel("More actions for \(file.name)")
                                #endif
                            }
                            .padding(12)
                            .studioGlassCard(cornerRadius: 16)
                        }
                    }
                    .padding(16)
                }
            }
            .searchable(text: $search, prompt: bookmarksOnly ? strings.searchBookmarks : strings.searchDocuments)
            .navigationTitle(bookmarksOnly ? strings.bookmarks : strings.library)
            .toolbar {
                #if os(iOS)
                if !files.isEmpty {
                    Button(selecting ? mobile["library_cancel"] : mobile["library_select"]) {
                        selecting.toggle()
                        if !selecting { selectedIds.removeAll() }
                    }
                }
                #endif
                Button("Import", systemImage: "plus") { importing = true }
            }
            #if os(iOS)
            .sheet(isPresented: $openFormPack) { MobileFormTools(resize: false, strings: mobile) }
            .fullScreenCover(isPresented: Binding(get: { pdfPreview != nil }, set: { if !$0 { pdfPreview = nil } })) {
                if let file = pdfPreview {
                MobilePdfReader(
                    title: file.name, url: store.documentURL(file), strings: MobileStrings(language: strings.language),
                    bookmarked: store.state.documentById(id: file.id)?.bookmarked ?? file.bookmarked,
                    onBookmark: { store.change { store.state.toggleBookmark(id: file.id) } },
                    onTool: { tool in
                        let url = store.documentURL(file)
                        pdfPreview = nil
                        onSendToTool(tool, url)
                    },
                    onAllTools: {
                        pdfPreview = nil
                        onAllTools()
                    },
                    onOneSend: {
                        let url = store.documentURL(file)
                        pdfPreview = nil
                        onOneSend([url])
                    }
                )
                }
            }
            #endif
            .quickLookPreview($quickLookURL)
            .sheet(item: $textPreview) { item in
                NavigationStack {
                    ScrollView { Text(item.content).font(.system(.body, design: .monospaced)).padding().frame(maxWidth: .infinity, alignment: .leading) }
                        .navigationTitle(item.title)
                        .toolbar { Button("Close") { textPreview = nil } }
                }.frame(minWidth: 380, minHeight: 420)
            }
            .alert("Rename file", isPresented: Binding(get: { renameTarget != nil }, set: { if !$0 { renameTarget = nil } })) {
                TextField("Name", text: $renameText)
                Button("Cancel", role: .cancel) { renameTarget = nil }
                Button("Save") {
                    if let doc = renameTarget { store.change { _ = try store.state.renameDocument(id: doc.id, newName: renameText) } }
                    renameTarget = nil
                }
            }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.item], allowsMultipleSelection: true) { res in
            if case .success(let urls) = res { Task { await store.importFiles(urls) } }
        }
        .onAppear { openPendingDocumentIfNeeded() }
        .onChange(of: pendingDocumentId) { _, _ in openPendingDocumentIfNeeded() }
    }

    #if os(iOS)
    private func scopedFiles(_ files: [LibraryDocument]) -> [LibraryDocument] {
        switch libraryScope {
        case "favorites":
            return files.filter { $0.bookmarked }
        case "recent":
            let indexed = Dictionary(uniqueKeysWithValues: files.map { ($0.id, $0) })
            return store.state.recentDocuments().compactMap { indexed[$0.id] }
        default:
            return files
        }
    }
    #endif

    private func openPendingDocumentIfNeeded() {
        guard let id = pendingDocumentId, let doc = store.state.documentById(id: id) else { return }
        pendingDocumentId = nil
        openPreview(doc)
    }

    private func openPreview(_ doc: LibraryDocument) {
        guard let url = store.open(doc) else { return }
        switch doc.type {
        #if os(iOS)
        case .pdf: pdfPreview = doc; return
        #endif
        case .word:
            if let text = try? readWordDocument(url) { textPreview = TextPreviewPayload(title: doc.name, content: text); return }
        case .excel, .csv:
            if let text = try? readSpreadsheetDocument(url) { textPreview = TextPreviewPayload(title: doc.name, content: text); return }
        case .ppt:
            if let text = try? readSlidesDocument(url) { textPreview = TextPreviewPayload(title: doc.name, content: text); return }
        case .ebook:
            if let text = try? readEpubDocument(url) { textPreview = TextPreviewPayload(title: doc.name, content: text); return }
        case .archive:
            if let text = try? listArchiveEntries(url) { textPreview = TextPreviewPayload(title: doc.name, content: text); return }
        default: break
        }
        quickLookURL = url
    }
}

private struct TextPreviewPayload: Identifiable { let id = UUID(); let title: String; let content: String }

// ---- Gallery ----

private struct AppleGalleryView: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var store: AppleWorkspace
    let strings: OneAppStrings
    let onOpenVault: () -> Void
    let onImagesToPdf: ([URL]) -> Void
    var onOneSend: ([URL]) -> Void = { _ in }

    @State private var section: WorkspaceGallerySection = .library
    @State private var sort: WorkspaceGallerySort = .recent
    @State private var search = ""
    @State private var selectedAlbum: String?
    @State private var selectedIds: Set<String> = []
    @State private var importing = false
    #if os(iOS)
    @State private var photoPicker = false
    @State private var selectedMedia: [PhotosPickerItem] = []
    #endif
    @State private var playingVideo: URL?
    @State private var albumPrompt = false
    @State private var albumName = ""
    @State private var quickLookURL: URL?

    var body: some View {
        let items = store.state.mediaItems(section: section, albumName: selectedAlbum, query: search, sort: sort)
        NavigationStack {
            ZStack {
                StudioBackdrop()
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        #if os(macOS)
                        StudioHeroCard(title: strings.gallery, subtitle: "Photos, videos, albums, favorites, and Images to PDF.",
                            startColor: Color(red: 0.39, green: 0.1, blue: 0.2), endColor: Color(red: 0.56, green: 0.16, blue: 0.32))
                        #endif
                        let mobile = MobileStrings(language: strings.language)
                        let p = AppleStudioPalette(dark: colorScheme == .dark)
                        let galleryTabs: [(WorkspaceGallerySection, String)] = [
                            (.library, mobile["gallery_all_media"]),
                            (.videos, "Videos"),
                            (.albums, "Albums"),
                            (.favorites, "Favorites"),
                        ]
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(galleryTabs, id: \.0) { item in
                                    let active = section == item.0
                                    Button(item.1) {
                                        section = item.0
                                    }
                                    .lineLimit(1)
                                    .fixedSize(horizontal: true, vertical: false)
                                    .buttonStyle(.borderedProminent)
                                    .tint(active ? p.primary : Color.secondary.opacity(0.24))
                                    .foregroundStyle(active ? p.onPrimary : p.ink)
                                    .accessibilityAddTraits(active ? .isSelected : [])
                                }
                                Button("Private", systemImage: "lock.shield", action: onOpenVault)
                                    .lineLimit(1)
                                    .fixedSize(horizontal: true, vertical: false)
                                    .buttonStyle(.bordered)
                            }
                        }
                        if section == .albums {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack {
                                    Button("All") { selectedAlbum = nil }.buttonStyle(.bordered)
                                    ForEach(store.state.albums(), id: \.name) { album in
                                        Button("\(album.name) (\(album.documentIds.count))") { selectedAlbum = album.name }.buttonStyle(.bordered)
                                    }
                                }
                            }
                        }
                        if !selectedIds.isEmpty {
                            HStack {
                                Text("\(selectedIds.count) selected")
                                Spacer()
                                Button("Save album") { albumPrompt = true }.buttonStyle(.bordered)
                                Button("OneSend", systemImage: "paperplane.fill") {
                                    let urls = items.filter { selectedIds.contains($0.id) }.map { store.documentURL($0) }
                                    selectedIds.removeAll(); onOneSend(urls)
                                }.buttonStyle(.borderedProminent)
                                    .tint(Color(red: 0.176, green: 0.831, blue: 0.749))
                                Button("Make PDF") {
                                    let urls = items.filter { selectedIds.contains($0.id) && $0.type == .image }.map { store.documentURL($0) }
                                    selectedIds.removeAll(); onImagesToPdf(urls)
                                }.buttonStyle(.borderedProminent)
                            }.padding(10).studioGlassCard(cornerRadius: 14)
                        }
                        if items.isEmpty {
                            #if os(iOS)
                            VStack(spacing: 12) {
                                Image(systemName: "photo.on.rectangle")
                                    .font(.system(size: 38, weight: .medium))
                                    .foregroundStyle(p.primary)
                                Text(mobile["empty_gallery"])
                                    .font(StudioFontLoader.heading(18, weight: .bold))
                                    .foregroundStyle(p.ink)
                                    .multilineTextAlignment(.center)
                                Menu {
                                    Button(mobile["pick_from_photos"], systemImage: "photo.on.rectangle") { photoPicker = true }
                                    Button(mobile["pick_from_files"], systemImage: "folder") { importing = true }
                                } label: {
                                    Text(mobile["gallery_import"])
                                        .font(StudioFontLoader.heading(14, weight: .bold))
                                        .foregroundStyle(p.onPrimary)
                                        .padding(.horizontal, 20)
                                        .frame(minHeight: 48)
                                        .background(p.primary, in: RoundedRectangle(cornerRadius: AppleStudioPalette.buttonRadius, style: .continuous))
                                }
                                .padding(.top, 4)
                            }
                            .frame(maxWidth: .infinity)
                            .padding(24)
                            .studioGlassCard(cornerRadius: AppleStudioPalette.cardRadius)
                            #else
                            StudioEmptyState(title: mobile["empty_gallery"], icon: "photo.on.rectangle", action: mobile["gallery_import"]) {
                                importing = true
                            }
                            #endif
                        } else {
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 150), spacing: 10)], spacing: 10) {
                                ForEach(items, id: \.id) { doc in
                                    let picked = selectedIds.contains(doc.id)
                                    VStack(alignment: .leading, spacing: 6) {
                                        Button {
                                            if doc.type == .video { playingVideo = store.open(doc) }
                                            else { quickLookURL = store.open(doc) }
                                        } label: {
                                            VStack(alignment: .leading, spacing: 6) {
                                                AppleDocumentThumb(url: store.documentURL(doc), type: doc.type, size: CGSize(width: 140, height: 108))
                                                    .frame(maxWidth: .infinity)
                                                Text(doc.name).font(StudioFontLoader.body(12.5, weight: .medium)).lineLimit(1)
                                            }
                                        }.buttonStyle(.plain)
                                        HStack {
                                            Button(picked ? "Selected" : "Select") {
                                                if picked { selectedIds.remove(doc.id) } else { selectedIds.insert(doc.id) }
                                            }.buttonStyle(.bordered)
                                            Spacer()
                                            Button { store.change { store.state.toggleBookmark(id: doc.id) } } label: {
                                                Image(systemName: doc.bookmarked ? "heart.fill" : "heart").foregroundStyle(doc.bookmarked ? .pink : .secondary)
                                            }.buttonStyle(.plain)
                                                .accessibilityLabel(doc.bookmarked ? "Remove favorite" : "Favorite \(doc.name)")
                                        }
                                    }
                                    .padding(12)
                                    .studioGlassCard(cornerRadius: 16, tint: picked ? .indigo.opacity(0.18) : nil)
                                }
                            }
                        }
                    }.padding(16)
                }
            }
            .searchable(text: $search, prompt: "Search media")
            .navigationTitle(strings.gallery)
            .toolbar {
                Menu {
                    Picker("Sort", selection: $sort) {
                        Text("Newest").tag(WorkspaceGallerySort.recent)
                        Text("Oldest").tag(WorkspaceGallerySort.oldest)
                        Text("Name").tag(WorkspaceGallerySort.name)
                    }
                } label: {
                    Label(sort == .recent ? "Newest" : sort == .oldest ? "Oldest" : "Name", systemImage: "arrow.up.arrow.down")
                        .foregroundStyle(.primary)
                }
                #if os(iOS)
                Menu {
                    Button(MobileStrings(language: strings.language)["pick_from_photos"], systemImage: "photo.on.rectangle") { photoPicker = true }
                    Button(MobileStrings(language: strings.language)["pick_from_files"], systemImage: "folder") { importing = true }
                } label: { Image(systemName: "plus") }
                .accessibilityLabel(MobileStrings(language: strings.language)["gallery_import"])
                #else
                Button("Import", systemImage: "plus") { importing = true }
                #endif
            }
            .quickLookPreview($quickLookURL)
            .sheet(item: Binding(get: { playingVideo.map(VideoSheetItem.init) }, set: { playingVideo = $0?.url })) { item in
                AppleVideoPlayerSheet(url: item.url)
            }
            .alert("New album", isPresented: $albumPrompt) {
                TextField("Album name", text: $albumName)
                Button("Cancel", role: .cancel) {}
                Button("Save") {
                    if !albumName.isEmpty {
                        store.change { try store.state.saveAlbum(name: albumName, documentIds: Array(selectedIds)) }
                        selectedIds.removeAll(); albumName = ""
                    }
                }
            }
        }
        #if os(iOS)
        .photosPicker(isPresented: $photoPicker, selection: $selectedMedia, maxSelectionCount: 30, matching: .any(of: [.images, .videos]))
        .onChange(of: selectedMedia) { _, selection in
            guard !selection.isEmpty else { return }
            selectedMedia.removeAll()
            Task {
                let imported = await loadPickedMedia(selection)
                if !imported.isEmpty {
                    await store.importFiles(imported)
                    cleanupPickedMedia(imported)
                }
            }
        }
        #endif
        .fileImporter(isPresented: $importing, allowedContentTypes: [.image, .movie], allowsMultipleSelection: true) { res in
            if case .success(let urls) = res { Task { await store.importFiles(urls) } }
        }
    }
}

private struct VideoSheetItem: Identifiable { let id = UUID(); let url: URL }

private struct AppleVideoPlayerSheet: View {
    @Environment(\.dismiss) private var dismiss
    let url: URL
    @State private var player: AVPlayer?
    @State private var rate: Float = 1.0

    var body: some View {
        NavigationStack {
            VStack {
                if let player { VideoPlayer(player: player) }
                HStack {
                    Button("-10s") { seek(by: -10) }
                    Button("+10s") { seek(by: 10) }
                    Picker("Speed", selection: $rate) {
                        ForEach([Float(0.5), 1.0, 1.5, 2.0], id: \.self) { Text("\($0, specifier: "%.1f")x").tag($0) }
                    }.onChange(of: rate) { _, v in player?.rate = v }
                }.padding()
            }
            .navigationTitle(url.lastPathComponent)
            .toolbar { Button("Close") { player?.pause(); dismiss() } }
        }
        .frame(minWidth: 420, minHeight: 360)
        .onAppear { let p = AVPlayer(url: url); player = p; p.play() }
        .onDisappear { player?.pause() }
    }

    private func seek(by seconds: Double) {
        guard let player else { return }
        let target = max(0, player.currentTime().seconds + seconds)
        player.seek(to: CMTime(seconds: target, preferredTimescale: 600))
    }
}

// ---- Notes ----

private struct AppleNotesView: View {
    @Environment(\.colorScheme) private var colorScheme
    @ObservedObject var store: AppleWorkspace
    let strings: OneAppStrings
    @Binding var pendingNoteId: String?
    @State private var section: NotesSection = .notes
    @State private var search = ""
    @State private var labelFilter: String?
    @State private var sort: NotesSort = .recent
    @State private var editing: EditableNote?
    @State private var backupExport: WorkspaceExport?
    @State private var exportingBackup = false
    @State private var importingBackup = false

    var body: some View {
        let notes = store.state.notesFiltered(query: search, section: section, label: labelFilter, calendarDayIso: nil, sort: sort, zone: Kotlinx_datetimeTimeZone.Companion.shared.currentSystemDefault())
        NavigationStack {
            ZStack {
                StudioBackdrop()
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        Picker("Section", selection: $section) {
                            Text("All").tag(NotesSection.notes)
                            Text("To-dos").tag(NotesSection.tasks)
                            Text("Calendar").tag(NotesSection.calendar)
                            Text("Archive").tag(NotesSection.archive)
                            Text("Trash").tag(NotesSection.trash)
                        }.pickerStyle(.segmented)
                        if notes.isEmpty {
                            let mobile = MobileStrings(language: strings.language)
                            StudioEmptyState(title: mobile["empty_notes"], icon: "note.text", action: mobile["create_note"]) {
                                editing = EditableNote(nil)
                            }
                        }
                        LazyVGrid(columns: [GridItem(.adaptive(minimum: 185), spacing: 10)], spacing: 10) {
                            ForEach(notes, id: \.id) { note in
                                Button { editing = EditableNote(note) } label: {
                                    VStack(alignment: .leading, spacing: 6) {
                                        Label(note.displayTitle, systemImage: note.pinned ? "pin.fill" : "note.text")
                                            .font(StudioFontLoader.heading(15, weight: .semibold)).lineLimit(1)
                                        if !note.body.isEmpty { Text(note.body).lineLimit(3).foregroundStyle(.secondary).font(StudioFontLoader.body(13)) }
                                        if !note.labels.isEmpty {
                                            Text(note.labels.joined(separator: " · ")).font(.caption).foregroundStyle(.secondary)
                                        }
                                    }
                                    .frame(maxWidth: .infinity, alignment: .topLeading)
                                    .padding(14)
                                    .studioGlassCard(cornerRadius: 16, tint: AppleStudioPalette(dark: colorScheme == .dark).noteTint(note.color))
                                }.buttonStyle(.plain)
                            }
                        }
                    }.padding(16)
                }
            }
            .navigationTitle(strings.notes)
            .searchable(text: $search, prompt: "Search notes")
            .toolbar {
                Button("Backup", systemImage: "archivebox") {
                    if let data = try? createNotesBackupZip(store: store) { backupExport = WorkspaceExport(data: data); exportingBackup = true }
                }
                Button("Restore", systemImage: "square.and.arrow.down") { importingBackup = true }
                Button(MobileStrings(language: strings.language)["create_note"], systemImage: "square.and.pencil") { editing = EditableNote(nil) }
            }
        }
        .onChange(of: pendingNoteId, initial: true) { _, id in
            guard let id, let note = store.state.allNotes().first(where: { $0.id == id }) else { return }
            pendingNoteId = nil
            editing = EditableNote(note)
        }
        .sheet(item: $editing) { AppleNoteEditor(store: store, initial: $0) }
        .fileExporter(isPresented: $exportingBackup, document: backupExport, contentType: .zip, defaultFilename: "One-App-Notes") { _ in }
        .fileImporter(isPresented: $importingBackup, allowedContentTypes: [.zip]) { res in
            if case .success(let url) = res { restoreNotesBackupZip(url: url, store: store) }
        }
    }
}

private struct EditableNote: Identifiable { let id = UUID(); let source: WorkspaceNote?; init(_ s: WorkspaceNote?) { source = s } }

private struct AppleNoteEditor: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var store: AppleWorkspace
    let initial: EditableNote
    @State private var title = ""
    @State private var bodyText = ""
    @State private var checklist = false
    @State private var items = ""
    @State private var labels = ""
    @State private var color: NoteColor = .default_
    @State private var sketchOpen = false
    @State private var importingPhoto = false
    #if os(iOS)
    @State private var notePhotoPicker = false
    @State private var selectedNotePhotos: [PhotosPickerItem] = []
    #endif
    @State private var quickLookURL: URL?
    @State private var pdf: WorkspaceExport?
    @State private var exportingPdf = false
    @StateObject private var audio = AppleNoteAudioController()

    private var currentNote: WorkspaceNote? {
        guard let id = initial.source?.id else { return nil }
        return store.state.allNotes().first { $0.id == id } ?? initial.source
    }

    var body: some View {
        let _ = store.revision
        NavigationStack {
            Form {
                TextField("Title", text: $title)
                TextField("Body", text: $bodyText, axis: .vertical).lineLimit(4...10)
                Picker("Color", selection: $color) {
                    ForEach([NoteColor.default_, .amber, .mint, .violet, .rose, .blue], id: \.name) { Text($0.label).tag($0) }
                }
                TextField("Labels (comma-separated)", text: $labels)
                Toggle("Checklist", isOn: $checklist)
                if checklist { TextField("Items, one per line", text: $items, axis: .vertical).lineLimit(2...8) }
                if let note = currentNote {
                    Section("Attachments") {
                        HStack(spacing: 12) {
                            #if os(iOS)
                            Menu {
                                Button("Choose from Photos", systemImage: "photo.on.rectangle") { notePhotoPicker = true }
                                Button("Choose from Files", systemImage: "folder") { importingPhoto = true }
                            } label: {
                                Label("Photo", systemImage: "photo.badge.plus")
                            }
                            #else
                            Button("Photo", systemImage: "photo.badge.plus") { importingPhoto = true }
                            #endif
                            Button("Sketch", systemImage: "scribble") { sketchOpen = true }
                            Button(audio.isRecording ? "Stop" : "Voice", systemImage: audio.isRecording ? "stop.circle.fill" : "mic") {
                                toggleRecording(noteId: note.id)
                            }
                        }
                        if !note.photos.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 10) {
                                    ForEach(note.photos, id: \.self) { pId in
                                        let url = store.noteAssetURL(noteId: note.id, kind: "photos", name: pId)
                                        Button { quickLookURL = url } label: {
                                            AppleNotePhotoThumb(url: url)
                                        }.buttonStyle(.plain)
                                    }
                                }
                            }
                        }
                        ForEach(note.voices, id: \.id) { voice in
                            let url = store.noteAssetURL(noteId: note.id, kind: "voices", name: "\(voice.id).m4a")
                            HStack {
                                Label("Voice \(formatVoiceDuration(voice.durationMs))", systemImage: "waveform")
                                Spacer()
                                Button(audio.playingId == voice.id ? "Stop" : "Play") {
                                    audio.togglePlayback(id: voice.id, url: url)
                                }
                            }
                        }
                    }
                    Section("Actions") {
                        ShareLink(item: note.exportText())
                        Button("Export PDF") {
                            if let data = try? makeTextPdf(note.exportText()) { pdf = WorkspaceExport(data: data); exportingPdf = true }
                        }
                        Button(note.location == .active ? "Archive" : "Restore to Active") {
                            store.change { store.state.moveNote(id: note.id, location: note.location == .active ? .archive : .active, now: clockMilliseconds()) }
                            dismiss()
                        }
                        Button(note.location == .trash ? "Delete permanently" : "Move to Trash", role: .destructive) {
                            store.change {
                                if note.location == .trash { store.state.removeNote(id: note.id) }
                                else { store.state.moveNote(id: note.id, location: .trash, now: clockMilliseconds()) }
                            }
                            dismiss()
                        }
                    }
                }
            }
            .navigationTitle(initial.source == nil ? "New note" : "Edit note")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { audio.stopAll(); dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        audio.stopAll()
                        store.change {
                            let now = clockMilliseconds()
                            let saved = store.state.saveNote(id: initial.source?.id, title: title, body: bodyText, checklist: checklist, taskLines: items, now: now)
                            store.state.updateNoteOrganization(id: saved.id, color: color, rawLabels: labels, now: now)
                        }
                        dismiss()
                    }.disabled([title, bodyText, items].allSatisfy { $0.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty })
                }
            }
        }
        .frame(minWidth: 360, minHeight: 420)
        .quickLookPreview($quickLookURL)
        .fileImporter(isPresented: $importingPhoto, allowedContentTypes: [.image], allowsMultipleSelection: true) { res in
            if case .success(let urls) = res, let id = currentNote?.id {
                attachNotePhotos(urls, noteId: id, cleanupPicked: false)
            }
        }
        #if os(iOS)
        .photosPicker(isPresented: $notePhotoPicker, selection: $selectedNotePhotos, maxSelectionCount: 20, matching: .images)
        .onChange(of: selectedNotePhotos) { _, selection in
            guard !selection.isEmpty, let id = currentNote?.id else { selectedNotePhotos.removeAll(); return }
            selectedNotePhotos.removeAll()
            Task {
                let urls = await loadPickedMedia(selection)
                guard !urls.isEmpty else { return }
                attachNotePhotos(urls, noteId: id, cleanupPicked: true)
            }
        }
        #endif
        .sheet(isPresented: $sketchOpen) {
            AppleSketchSheet { pngData in
                if let id = initial.source?.id {
                    let photoId = UUID().uuidString
                    let url = store.noteAssetURL(noteId: id, kind: "photos", name: photoId)
                    try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
                    try? pngData.write(to: url, options: .atomic)
                    store.change { store.state.addNotePhoto(id: id, photoId: photoId, now: clockMilliseconds()) }
                }
            }
        }
        .fileExporter(isPresented: $exportingPdf, document: pdf, contentType: .pdf, defaultFilename: "One App Note") { _ in }
        .onAppear {
            title = initial.source?.title ?? ""
            bodyText = initial.source?.body ?? ""
            checklist = initial.source?.checklist ?? false
            items = initial.source?.tasks.map(\.text).joined(separator: "\n") ?? ""
            labels = initial.source?.labels.joined(separator: ", ") ?? ""
            color = initial.source?.color ?? .default_
        }
        .onDisappear { audio.stopAll() }
    }

    private func toggleRecording(noteId: String) {
        if audio.isRecording {
            if let recorded = audio.stopRecording() {
                store.change {
                    store.state.addNoteVoice(id: noteId, voice: WorkspaceVoice(id: recorded.id, durationMs: recorded.durationMs), now: clockMilliseconds())
                }
            }
        } else {
            let voiceId = UUID().uuidString
            let url = store.noteAssetURL(noteId: noteId, kind: "voices", name: "\(voiceId).m4a")
            try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            if !audio.startRecording(id: voiceId, to: url) {
                store.message = "Microphone permission is unavailable."
            }
        }
    }

    private func attachNotePhotos(_ urls: [URL], noteId id: String, cleanupPicked: Bool) {
        for src in urls {
            let access = src.startAccessingSecurityScopedResource()
            defer { if access { src.stopAccessingSecurityScopedResource() } }
            if let data = try? Data(contentsOf: src) {
                let photoId = UUID().uuidString
                let dst = store.noteAssetURL(noteId: id, kind: "photos", name: photoId)
                try? FileManager.default.createDirectory(at: dst.deletingLastPathComponent(), withIntermediateDirectories: true)
                if (try? data.write(to: dst, options: .atomic)) != nil {
                    store.change { store.state.addNotePhoto(id: id, photoId: photoId, now: clockMilliseconds()) }
                }
            }
        }
        #if os(iOS)
        if cleanupPicked { cleanupPickedMedia(urls) }
        #endif
    }

    private func formatVoiceDuration(_ ms: Int64) -> String {
        let secs = max(1, Int(ms / 1000))
        return String(format: "%d:%02d", secs / 60, secs % 60)
    }
}

private struct AppleNotePhotoThumb: View {
    let url: URL
    @State private var image: CGImage?
    var body: some View {
        Group {
            if let image {
                Image(decorative: image, scale: 1).resizable().scaledToFill()
            } else {
                Image(systemName: "photo").foregroundStyle(.secondary)
            }
        }
        .frame(width: 68, height: 68)
        .background(.quaternary)
        .clipShape(RoundedRectangle(cornerRadius: 10))
        .task {
            if let src = CGImageSourceCreateWithURL(url as CFURL, nil) {
                image = CGImageSourceCreateThumbnailAtIndex(src, 0, [
                    kCGImageSourceCreateThumbnailFromImageAlways: true,
                    kCGImageSourceCreateThumbnailWithTransform: true,
                    kCGImageSourceThumbnailMaxPixelSize: 220,
                ] as CFDictionary)
            }
        }
    }
}

@MainActor
private final class AppleNoteAudioController: ObservableObject {
    @Published var isRecording = false
    @Published var playingId: String?
    private var recorder: AVAudioRecorder?
    private var recordingId: String?
    private var startedAt: Date?
    private var player: AVAudioPlayer?

    func startRecording(id: String, to url: URL) -> Bool {
        stopAll()
        #if os(iOS)
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker])
        try? session.setActive(true)
        #endif
        let settings: [String: Any] = [
            AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
            AVSampleRateKey: 22050,
            AVNumberOfChannelsKey: 1,
            AVEncoderAudioQualityKey: AVAudioQuality.medium.rawValue,
        ]
        guard let rec = try? AVAudioRecorder(url: url, settings: settings), rec.record() else { return false }
        recorder = rec
        recordingId = id
        startedAt = .now
        isRecording = true
        return true
    }

    func stopRecording() -> (id: String, durationMs: Int64)? {
        guard let rec = recorder, let id = recordingId else { return nil }
        rec.stop()
        let duration = Int64(max(1.0, Date.now.timeIntervalSince(startedAt ?? .now)) * 1000)
        recorder = nil
        recordingId = nil
        startedAt = nil
        isRecording = false
        return (id, duration)
    }

    func togglePlayback(id: String, url: URL) {
        if playingId == id {
            player?.stop()
            player = nil
            playingId = nil
            return
        }
        stopAll()
        guard let p = try? AVAudioPlayer(contentsOf: url), p.play() else { return }
        player = p
        playingId = id
    }

    func stopAll() {
        recorder?.stop(); recorder = nil; recordingId = nil; isRecording = false
        player?.stop(); player = nil; playingId = nil
    }
}

private struct AppleSketchSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onSave: (Data) -> Void
    @State private var strokes: [[CGPoint]] = []
    @State private var current: [CGPoint] = []

    var body: some View {
        NavigationStack {
            Canvas { ctx, _ in
                for stroke in strokes + [current] where stroke.count > 1 {
                    var path = Path(); path.addLines(stroke)
                    ctx.stroke(path, with: .color(.primary), style: StrokeStyle(lineWidth: 4, lineCap: .round, lineJoin: .round))
                }
            }
            .background(.white)
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { value in current.append(value.location) }
                .onEnded { _ in if current.count > 1 { strokes.append(current) }; current = [] })
            .navigationTitle("Sketch")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        if let cg = renderSketch(strokes: strokes), let png = encodePNG(cg) { onSave(png) }
                        dismiss()
                    }.disabled(strokes.isEmpty)
                }
            }
        }.frame(minWidth: 360, minHeight: 380)
    }

    private func renderSketch(strokes: [[CGPoint]]) -> CGImage? {
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let ctx = CGContext(data: nil, width: 720, height: 720, bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return nil }
        ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1)); ctx.fill(CGRect(x: 0, y: 0, width: 720, height: 720))
        ctx.setStrokeColor(CGColor(red: 0.13, green: 0.16, blue: 0.24, alpha: 1)); ctx.setLineWidth(6); ctx.setLineCap(.round)
        for s in strokes where s.count > 1 {
            ctx.beginPath()
            ctx.move(to: CGPoint(x: s[0].x * 2, y: 720 - s[0].y * 2))
            for p in s.dropFirst() { ctx.addLine(to: CGPoint(x: p.x * 2, y: 720 - p.y * 2)) }
            ctx.strokePath()
        }
        return ctx.makeImage()
    }
}

@MainActor
private func createNotesBackupZip(store: AppleWorkspace) throws -> Data {
    let archive = try Archive(accessMode: .create)
    try addArchiveEntry(archive, path: "notes.json", data: Data(store.state.encodeNotesBackup().utf8))
    for note in store.state.allNotes() {
        for pId in note.photos {
            let url = store.noteAssetURL(noteId: note.id, kind: "photos", name: pId)
            if let data = try? Data(contentsOf: url) { try addArchiveEntry(archive, path: "photos/\(note.id)/\(pId)", data: data) }
        }
        for voice in note.voices {
            let url = store.noteAssetURL(noteId: note.id, kind: "voices", name: "\(voice.id).m4a")
            if let data = try? Data(contentsOf: url) { try addArchiveEntry(archive, path: "voice/\(note.id)/\(voice.id).m4a", data: data) }
        }
    }
    guard let data = archive.data else { throw OfficeIssue.output }
    return data
}

@MainActor
private func restoreNotesBackupZip(url: URL, store: AppleWorkspace) {
    let access = url.startAccessingSecurityScopedResource()
    defer { if access { url.stopAccessingSecurityScopedResource() } }
    guard let archive = try? Archive(url: url, accessMode: .read),
          let manifest = archive["notes.json"] else { store.message = "No notes.json found in backup."; return }
    var jsonData = Data()
    _ = try? archive.extract(manifest) { jsonData.append($0) }
    guard let text = String(data: jsonData, encoding: .utf8),
          let notes = try? store.state.decodeNotesBackup(encoded: text) else {
        store.message = "Could not read backup manifest."
        return
    }
    store.change {
        for orig in notes {
            let copyId = store.state.generateId()
            for pId in orig.photos {
                if let entry = archive["photos/\(orig.id)/\(pId)"] {
                    var data = Data()
                    _ = try? archive.extract(entry) { data.append($0) }
                    let dst = store.noteAssetURL(noteId: copyId, kind: "photos", name: pId)
                    try? FileManager.default.createDirectory(at: dst.deletingLastPathComponent(), withIntermediateDirectories: true)
                    try? data.write(to: dst, options: .atomic)
                }
            }
            for voice in orig.voices {
                if let entry = archive["voice/\(orig.id)/\(voice.id).m4a"] {
                    var data = Data()
                    _ = try? archive.extract(entry) { data.append($0) }
                    let dst = store.noteAssetURL(noteId: copyId, kind: "voices", name: "\(voice.id).m4a")
                    try? FileManager.default.createDirectory(at: dst.deletingLastPathComponent(), withIntermediateDirectories: true)
                    try? data.write(to: dst, options: .atomic)
                }
            }
            let copy = WorkspaceNote(id: copyId, title: orig.title, body: orig.body, modifiedAt: orig.modifiedAt,
                pinned: orig.pinned, checklist: orig.checklist, tasks: orig.tasks, photos: orig.photos,
                voices: orig.voices, labels: orig.labels, color: orig.color, location: orig.location, reminderAt: nil)
            store.state.putNote(note: copy)
        }
    }
}

// ---- Reminders ----

private struct AppleRemindersView: View {
    @ObservedObject var store: AppleWorkspace
    let strings: OneAppStrings
    @State private var view: ReminderView = .today
    @State private var listId: String?
    @State private var search = ""
    @State private var editing: EditableReminder?
    @State private var newListPrompt = false
    @State private var newListName = ""

    var body: some View {
        let items = store.state.remindersByView(view: view, listId: listId, query: search, now: clockMilliseconds(), zone: Kotlinx_datetimeTimeZone.Companion.shared.currentSystemDefault())
        NavigationStack {
            ZStack {
                StudioBackdrop()
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        StudioHeroCard(title: strings.reminders, subtitle: "Today, Scheduled, Flagged, Completed, custom lists, subtasks, and repeat.",
                            startColor: Color(red: 0.36, green: 0.18, blue: 0.03), endColor: Color(red: 0.54, green: 0.29, blue: 0.04))
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                let allViews: [ReminderView] = [.today, .scheduled, .all, .flagged, .completed, .deleted]
                                ForEach(allViews, id: \.name) { v in
                                    let isSelected = view == v && listId == nil
                                    Button(v.title) { view = v; listId = nil }
                                        .buttonStyle(.bordered).tint(isSelected ? .indigo : .secondary)
                                }
                            }
                        }
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                ForEach(store.state.reminderLists(), id: \.id) { list in
                                    Button(list.title) { listId = list.id }.buttonStyle(.bordered).tint(listId == list.id ? .orange : .secondary)
                                }
                                Button("+ List") { newListPrompt = true }.buttonStyle(.bordered)
                            }
                        }
                        if items.isEmpty {
                            let mobile = MobileStrings(language: strings.language)
                            StudioEmptyState(title: mobile["empty_reminders"], icon: "checklist", action: mobile["create_reminder"]) {
                                editing = EditableReminder(source: nil)
                            }
                        }
                        ForEach(items, id: \.id) { r in
                            HStack {
                                Button {
                                    if store.change({ _ = store.state.toggleReminderDone(id: r.id, now: clockMilliseconds(), zone: Kotlinx_datetimeTimeZone.Companion.shared.currentSystemDefault()) }) {
                                        if let updated = store.state.reminderById(id: r.id) {
                                            if updated.active { Task { await store.schedule(updated) } }
                                            else { store.cancelNotification(id: r.id) }
                                        }
                                    }
                                } label: { Image(systemName: r.isCompleted ? "checkmark.circle.fill" : "circle") }.buttonStyle(.plain)
                                    .accessibilityLabel(r.isCompleted ? "Mark incomplete" : "Complete \(r.title)")
                                Button { editing = EditableReminder(source: r) } label: {
                                    VStack(alignment: .leading, spacing: 2) {
                                        HStack {
                                            if r.flagged { Image(systemName: "flag.fill").foregroundStyle(.orange) }
                                            Text(r.title).font(StudioFontLoader.heading(14.5, weight: .semibold))
                                        }
                                        if let alert = r.alertAt {
                                            Text(Date(timeIntervalSince1970: Double(alert.int64Value) / 1000), format: .dateTime.month().day().hour().minute())
                                                .font(.caption).foregroundStyle(.secondary)
                                        }
                                    }
                                }.buttonStyle(.plain)
                                Spacer()
                                if r.active {
                                    Button("Snooze", systemImage: "zzz") {
                                        if store.change({ store.state.snoozeReminder(id: r.id, dueAt: clockMilliseconds() + 600_000) }),
                                           let updated = store.state.reminderById(id: r.id) {
                                            Task { await store.schedule(updated) }
                                        }
                                    }.labelStyle(.iconOnly).buttonStyle(.plain)
                                        .accessibilityLabel("Snooze \(r.title) for 10 minutes")
                                }
                            }
                            .padding(12)
                            .studioGlassCard(cornerRadius: 16)
                        }
                    }.padding(16)
                }
            }
            .searchable(text: $search, prompt: "Search reminders")
            .navigationTitle(strings.reminders)
            .toolbar { Button(MobileStrings(language: strings.language)["create_reminder"], systemImage: "plus") { editing = EditableReminder(source: nil) } }
            .alert("New list", isPresented: $newListPrompt) {
                TextField("List name", text: $newListName)
                Button("Cancel", role: .cancel) {}
                Button("Add") {
                    if !newListName.isEmpty { store.change { _ = try store.state.saveReminderList(id: nil, title: newListName) }; newListName = "" }
                }
            }
        }
        .sheet(item: $editing) { AppleReminderEditor(store: store, initial: $0.source) }
        .onChange(of: store.pendingReminderId) { _, id in
            if let id, let found = store.state.reminderById(id: id) {
                editing = EditableReminder(source: found)
                store.pendingReminderId = nil
            }
        }
    }
}

private struct EditableReminder: Identifiable { let id = UUID(); let source: WorkspaceReminder? }

private struct AppleReminderEditor: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var store: AppleWorkspace
    let initial: WorkspaceReminder?
    @State private var title = ""
    @State private var details = ""
    @State private var hasDue = true
    @State private var due = Date.now.addingTimeInterval(3600)
    @State private var listId = "inbox"
    @State private var tags = ""
    @State private var flagged = false
    @State private var repeatRule: RepeatRule = .none
    @State private var stepsText = ""

    var body: some View {
        NavigationStack {
            Form {
                TextField("Title", text: $title)
                TextField("Notes", text: $details, axis: .vertical)
                Toggle("Due date", isOn: $hasDue)
                if hasDue {
                    DatePicker("Due", selection: $due)
                    Picker("Repeat", selection: $repeatRule) {
                        ForEach([RepeatRule.none, .daily, .weekly, .monthly], id: \.name) { Text($0.title).tag($0) }
                    }
                }
                Picker("List", selection: $listId) {
                    Text("Inbox").tag("inbox")
                    ForEach(store.state.reminderLists(), id: \.id) { Text($0.title).tag($0.id) }
                }
                Toggle("Flagged", isOn: $flagged)
                TextField("Tags (comma-separated)", text: $tags)
                TextField("Subtasks (one per line)", text: $stepsText, axis: .vertical).lineLimit(2...6)
                if let r = initial {
                    if r.isDeleted {
                        Button("Recover") { store.change { store.state.recoverReminder(id: r.id) }; dismiss() }
                        Button("Delete permanently", role: .destructive) {
                            store.change { store.state.removeReminder(id: r.id) }; store.cancelNotification(id: r.id); dismiss()
                        }
                    } else {
                        Button("Move to Recently deleted", role: .destructive) {
                            store.change { store.state.trashReminder(id: r.id, now: clockMilliseconds()) }; store.cancelNotification(id: r.id); dismiss()
                        }
                    }
                }
            }
            .navigationTitle(initial == nil ? "New reminder" : "Edit reminder")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save") {
                        let existing = Dictionary(uniqueKeysWithValues: (initial?.steps ?? []).map { ($0.title, $0) })
                        let steps = stepsText.split(separator: "\n").map { String($0).trimmingCharacters(in: .whitespaces) }
                            .filter { !$0.isEmpty }.map { existing[$0] ?? ReminderStep(id: store.state.generateId(), title: $0, complete: false) }
                        var saved: WorkspaceReminder?
                        if store.change({
                            saved = try store.state.saveRichReminder(
                                id: initial?.id, title: title, details: details,
                                dueAt: hasDue ? KotlinLong(value: Int64(due.timeIntervalSince1970 * 1000)) : nil,
                                listId: listId, rawTags: tags, flagged: flagged, repeat: repeatRule,
                                steps: steps, zone: Kotlinx_datetimeTimeZone.Companion.shared.currentSystemDefault()
                            )
                        }), let saved {
                            dismiss()
                            Task { await store.schedule(saved) }
                        }
                    }.disabled(title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
            }
        }
        .frame(minWidth: 360, minHeight: 420)
        .onAppear {
            if let r = initial {
                title = r.title; details = r.details; listId = r.listId; tags = r.tags.joined(separator: ", ")
                flagged = r.flagged; repeatRule = r.repeat; stepsText = r.steps.map(\.title).joined(separator: "\n")
                if let dueMs = r.dueAt { hasDue = true; due = Date(timeIntervalSince1970: Double(dueMs.int64Value) / 1000) }
                else { hasDue = false }
            }
        }
    }
}

// ---- Settings ----

private struct AppleSettingsView: View {
    @ObservedObject var store: AppleWorkspace
    let strings: OneAppStrings
    let onNavigate: (AppleSection) -> Void
    @State private var cacheBytes: Int64 = 0
    @State private var cacheNotice: String?
    #if os(iOS)
    @State private var showPro = false
    #endif

    var body: some View {
        let mobile = MobileStrings(language: strings.language)
        NavigationStack {
            Form {
                #if os(iOS)
                Section {
                    Button {
                        showPro = true
                    } label: {
                        HStack(spacing: 12) {
                            Image(systemName: "crown.fill")
                                .foregroundStyle(Color(argb: MobileDesignTokens.shared.colors(dark: true).primary))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(mobile["pro_title"]).font(StudioFontLoader.heading(15, weight: .semibold))
                                Text(mobile["pro_lifetime"]).font(.caption).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(.secondary)
                        }
                    }
                    .buttonStyle(.plain)
                }
                #endif
                Section(strings.languageLabel) {
                    Picker(strings.languageLabel, selection: Binding(
                        get: { store.state.settings().language },
                        set: { next in store.change { _ = store.state.updateSettings(theme: store.state.settings().theme, language: next, notesListView: store.state.settings().notesListView, notesSort: store.state.settings().notesSort) } }
                    )) {
                        Text(mobile["language.english"]).tag(WorkspaceLanguage.english)
                        Text(mobile["language.hindi"]).tag(WorkspaceLanguage.hindi)
                    }
                    .pickerStyle(.inline)
                    .labelsHidden()
                }
                Section(strings.selectTheme) {
                    Picker(strings.theme, selection: Binding(
                        get: { store.state.settings().theme },
                        set: { next in store.change { _ = store.state.updateSettings(theme: next, language: store.state.settings().language, notesListView: store.state.settings().notesListView, notesSort: store.state.settings().notesSort) } }
                    )) {
                        Text(strings.systemDefault).tag(WorkspaceThemeConfig.followSystem)
                        Text(strings.light).tag(WorkspaceThemeConfig.light)
                        Text(strings.dark).tag(WorkspaceThemeConfig.dark)
                    }
                }
                Section(mobile["settings_privacy"]) {
                    Label(mobile["settings_privacy_body"], systemImage: "checkmark.shield")
                        .font(StudioFontLoader.body(13))
                        .foregroundStyle(.secondary)
                }
                Section(mobile["settings_storage"]) {
                    HStack {
                        Text(mobile["settings_clear_cache"])
                        Spacer()
                        Text(ByteCountFormatter.string(fromByteCount: cacheBytes, countStyle: .file))
                            .foregroundStyle(.secondary)
                    }
                    Button(mobile["settings_clear_cache"], role: .destructive) {
                        clearTempCache()
                        cacheNotice = mobile["settings_cache_cleared"]
                    }
                    if let cacheNotice {
                        Text(cacheNotice).font(.caption).foregroundStyle(.secondary)
                    }
                }
                #if os(iOS)
                Section(mobile["settings_quick_nav"]) {
                    Button(mobile["onesend_title"], systemImage: "paperplane.fill") { onNavigate(.onesend) }
                    Button(strings.bookmarks, systemImage: "bookmark") { onNavigate(.bookmarks) }
                    Button(strings.notes, systemImage: "note.text") { onNavigate(.notes) }
                    Button(strings.reminders, systemImage: "checklist") { onNavigate(.reminders) }
                    Button(strings.privateGallery, systemImage: "lock.shield") { onNavigate(.vault) }
                }
                #endif
                Section(strings.appVersion) {
                    Text("One App 1.0.0 (Apple Native · SwiftPM + Liquid Glass)")
                }
            }
            .navigationTitle(strings.settings)
            .task { cacheBytes = computeTempCacheBytes() }
            #if os(iOS)
            .sheet(isPresented: $showPro) { AppleProPaywallSheet(strings: mobile) }
            #endif
        }
    }

    private func computeTempCacheBytes() -> Int64 {
        let tmp = FileManager.default.temporaryDirectory
        let urls = (try? FileManager.default.contentsOfDirectory(at: tmp, includingPropertiesForKeys: [.fileSizeKey])) ?? []
        return urls.filter { $0.lastPathComponent.hasPrefix("oneapp-") }
            .reduce(0) { $0 + Int64((try? $1.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0) }
    }

    private func clearTempCache() {
        let tmp = FileManager.default.temporaryDirectory
        let urls = (try? FileManager.default.contentsOfDirectory(at: tmp, includingPropertiesForKeys: nil)) ?? []
        for url in urls where url.lastPathComponent.hasPrefix("oneapp-") {
            try? FileManager.default.removeItem(at: url)
        }
        cacheBytes = computeTempCacheBytes()
    }
}

private func clockMilliseconds() -> Int64 { Int64(Date.now.timeIntervalSince1970 * 1000) }

private struct AppleDocumentThumb: View {
    let url: URL
    let type: WorkspaceDocumentType
    let size: CGSize
    @State private var image: CGImage?

    private var iconName: String {
        switch type {
        case .pdf: "doc.richtext"
        case .word: "doc.text"
        case .excel, .csv: "tablecells"
        case .ppt: "rectangle.stack"
        case .image: "photo"
        case .video: "play.rectangle"
        case .ebook: "book"
        case .archive: "doc.zipper"
        case .html: "globe"
        default: "doc"
        }
    }

    private var badgeTint: Color {
        switch type {
        case .pdf: Color(red: 0.85, green: 0.25, blue: 0.35)
        case .excel, .csv: Color(red: 0.14, green: 0.56, blue: 0.44)
        case .ppt, .archive: Color(red: 0.78, green: 0.45, blue: 0.1)
        default: Color(red: 0.32, green: 0.28, blue: 0.68)
        }
    }

    var body: some View {
        ZStack {
            if let image {
                Image(decorative: image, scale: 1)
                    .resizable()
                    .scaledToFill()
                if type == .video {
                    Image(systemName: "play.circle.fill")
                        .font(.system(size: min(size.width, size.height) * 0.32))
                        .foregroundStyle(.white.opacity(0.92))
                        .shadow(radius: 4)
                }
            } else {
                badgeTint.opacity(0.16)
                Image(systemName: iconName)
                    .font(.system(size: min(size.width, size.height) * 0.38, weight: .semibold))
                    .foregroundStyle(badgeTint)
            }
        }
        .frame(width: size.width, height: size.height)
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .strokeBorder(.primary.opacity(0.1), lineWidth: 1)
        )
        .task(id: url) {
            guard type == .pdf || type == .image || type == .video else { return }
            let targetUrl = url
            let docType = type
            let maxPx = Int(max(size.width, size.height) * 2)
            let loaded = await Task.detached(priority: .utility) { () -> CGImage? in
                switch docType {
                case .image:
                    guard let src = CGImageSourceCreateWithURL(targetUrl as CFURL, nil) else { return nil }
                    return CGImageSourceCreateThumbnailAtIndex(src, 0, [
                        kCGImageSourceCreateThumbnailFromImageAlways: true,
                        kCGImageSourceCreateThumbnailWithTransform: true,
                        kCGImageSourceThumbnailMaxPixelSize: maxPx,
                    ] as CFDictionary)
                case .pdf:
                    guard let doc = PDFDocument(url: targetUrl), let page = doc.page(at: 0) else { return nil }
                    return renderPDFPageImage(page, maxPixels: CGFloat(maxPx))
                case .video:
                    let asset = AVURLAsset(url: targetUrl)
                    let gen = AVAssetImageGenerator(asset: asset)
                    gen.appliesPreferredTrackTransform = true
                    gen.maximumSize = CGSize(width: maxPx, height: maxPx)
                    return try? gen.copyCGImage(at: .zero, actualTime: nil)
                default:
                    return nil
                }
            }.value
            if !Task.isCancelled { image = loaded }
        }
    }
}
