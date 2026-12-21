import CryptoKit
import ImageIO
import LocalAuthentication
import OneAppShared
#if os(iOS)
import PhotosUI
#endif
import Security
import SwiftUI
import UniformTypeIdentifiers

struct PrivateGalleryView: View {
    @Environment(\.scenePhase) private var scene
    @State private var key: SymmetricKey?
    @State private var session = UUID()
    @State private var items: [PrivatePhotoItem] = []
    @State private var search = ""
    @State private var favoritesOnly = false
    @State private var sort: WorkspaceGallerySort = .recent
    @State private var busy = false
    @State private var importing = false
    #if os(iOS)
    @State private var photoPicker = false
    @State private var selectedPhotos: [PhotosPickerItem] = []
    #endif
    @State private var message = ""
    @State private var selectedIndex: SelectedPhotoIndex?
    @State private var pendingRemoval: PrivatePhotoItem?
    private let vault = AppleGalleryVault()
    private let catalog = PrivateVaultCatalog()

    private var filtered: [PrivatePhotoItem] {
        catalog.filter(items: items, query: search, favoritesOnly: favoritesOnly, sort: sort)
    }

    var body: some View {
        NavigationStack {
            ZStack {
                StudioBackdrop()
                if let key {
                    ScrollView {
                        VStack(alignment: .leading, spacing: 12) {
                            HStack {
                                Toggle("Favorites", isOn: $favoritesOnly).toggleStyle(.button)
                                Spacer()
                                Picker("Sort", selection: $sort) {
                                    Text("Newest").tag(WorkspaceGallerySort.recent)
                                    Text("Oldest").tag(WorkspaceGallerySort.oldest)
                                    Text("Name").tag(WorkspaceGallerySort.name)
                                }.pickerStyle(.menu)
                            }
                            if filtered.isEmpty {
                                ContentUnavailableView("No private images", systemImage: "photo.on.rectangle",
                                    description: Text("Import images to keep encrypted copies in this vault."))
                            } else {
                                LazyVGrid(columns: [GridItem(.adaptive(minimum: 118), spacing: 12)], spacing: 12) {
                                    ForEach(Array(filtered.enumerated()), id: \.element.id) { idx, item in
                                        VStack(alignment: .leading, spacing: 4) {
                                            Button { selectedIndex = SelectedPhotoIndex(index: idx) } label: {
                                                GalleryTile(vault: vault, id: item.id, key: key)
                                            }
                                            .buttonStyle(.plain)
                                            HStack {
                                                Text(item.name).font(StudioFontLoader.body(11.5)).lineLimit(1)
                                                Spacer()
                                                Button {
                                                    if let next = try? vault.setFavorite(id: item.id, favorite: !item.favorite, key: key) {
                                                        items = next
                                                    }
                                                } label: {
                                                    Image(systemName: item.favorite ? "heart.fill" : "heart")
                                                        .foregroundStyle(item.favorite ? .pink : .secondary)
                                                }
                                                .buttonStyle(.plain)
                                                .accessibilityLabel(item.favorite ? "Remove favorite" : "Favorite")
                                            }
                                        }
                                        .contextMenu {
                                            Button("Delete private copy", role: .destructive) { pendingRemoval = item }
                                        }
                                    }
                                }
                            }
                        }
                        .padding(16)
                    }
                    .searchable(text: $search, prompt: "Search private images")
                    .privacySensitive()
                } else {
                    VStack(spacing: 16) {
                        Image(systemName: "lock.shield").font(.system(size: 48)).foregroundStyle(.indigo)
                        Text("Private Gallery is locked").font(StudioFontLoader.heading(22))
                        Text("Protected by device authentication and AES-256-GCM encryption.")
                            .font(StudioFontLoader.body(14)).foregroundStyle(.secondary).multilineTextAlignment(.center)
                        Button("Unlock", systemImage: "lock.open") { unlock() }
                            .buttonStyle(.borderedProminent)
                            .disabled(busy)
                    }
                    .padding(28)
                    .studioGlassCard(cornerRadius: 24)
                    .padding(24)
                }
            }
            .navigationTitle("Private Gallery")
            .toolbar {
                if key != nil {
                    #if os(iOS)
                    Menu {
                        Button("Choose from Photos", systemImage: "photo.on.rectangle") { photoPicker = true }
                        Button("Choose from Files", systemImage: "folder") { importing = true }
                    } label: { Image(systemName: "plus") }
                    .disabled(busy)
                    .accessibilityLabel("Import images")
                    #else
                    Button("Import", systemImage: "plus") { importing = true }.disabled(busy)
                    #endif
                    Button("Lock", systemImage: "lock") { lock() }
                }
            }
        }
        .fileImporter(isPresented: $importing, allowedContentTypes: [.image], allowsMultipleSelection: true) { result in
            if case .success(let urls) = result, let key { importImages(urls, key: key) }
        }
        #if os(iOS)
        .photosPicker(isPresented: $photoPicker, selection: $selectedPhotos, maxSelectionCount: 30, matching: .images)
        .onChange(of: selectedPhotos) { _, selection in
            guard !selection.isEmpty, let activeKey = key else { selectedPhotos.removeAll(); return }
            selectedPhotos.removeAll()
            Task {
                let urls = await loadPickedMedia(selection)
                guard !urls.isEmpty else { return }
                guard key != nil else { cleanupPickedMedia(urls); return }
                importImages(urls, key: activeKey, cleanupPicked: true)
            }
        }
        #endif
        .sheet(item: $selectedIndex) { sel in
            if let key {
                PrivatePagerView(vault: vault, items: filtered, initialIndex: sel.index, key: key)
                    .privacySensitive()
            }
        }
        .confirmationDialog("Delete this private copy?", isPresented: Binding(
            get: { pendingRemoval != nil },
            set: { if !$0 { pendingRemoval = nil } }
        )) {
            Button("Delete", role: .destructive) {
                if let item = pendingRemoval, let key, let updated = try? vault.delete(id: item.id, key: key) {
                    items = updated
                }
                pendingRemoval = nil
            }
        }
        .alert("Private Gallery", isPresented: Binding(
            get: { !message.isEmpty },
            set: { if !$0 { message = "" } }
        )) { Button("OK", role: .cancel) { message = "" } } message: { Text(message) }
        .onChange(of: scene) { _, phase in
            if phase != .active && key != nil { lock() }
        }
        .onDisappear { lock() }
    }

    private func unlock() {
        busy = true
        let attempt = session
        Task {
            defer { busy = false }
            do {
                let unlocked = try await vault.authenticate()
                guard session == attempt, scene == .active else { return }
                items = try vault.list(key: unlocked)
                key = unlocked
            } catch let error as LAError where [.userCancel, .systemCancel, .appCancel].contains(error.code) {
                return
            } catch {
                if session == attempt { message = "Could not unlock. Check that device authentication is set up." }
            }
        }
    }

    private func lock() {
        session = UUID()
        selectedIndex = nil
        pendingRemoval = nil
        items = []
        search = ""
        favoritesOnly = false
        key = nil
    }

    private func importImages(_ urls: [URL], key: SymmetricKey, cleanupPicked: Bool = false) {
        let active = session
        busy = true
        Task.detached(priority: .userInitiated) {
            var updated: [PrivatePhotoItem]?
            var saved = 0
            for url in urls {
                if let list = try? vault.saveImage(url: url, key: key) { updated = list; saved += 1 }
            }
            if cleanupPicked {
                #if os(iOS)
                cleanupPickedMedia(urls)
                #endif
            }
            await MainActor.run {
                busy = false
                guard session == active, self.key != nil else { return }
                if let updated { items = updated }
                if saved < urls.count { message = "Some images could not be imported." }
            }
        }
    }
}

private struct SelectedPhotoIndex: Identifiable {
    let id = UUID()
    let index: Int
}

private struct PrivatePagerView: View {
    @Environment(\.dismiss) private var dismiss
    let vault: AppleGalleryVault
    let items: [PrivatePhotoItem]
    @State var index: Int
    let key: SymmetricKey

    init(vault: AppleGalleryVault, items: [PrivatePhotoItem], initialIndex: Int, key: SymmetricKey) {
        self.vault = vault; self.items = items; self._index = State(initialValue: initialIndex); self.key = key
    }

    var body: some View {
        NavigationStack {
            VStack {
                if items.indices.contains(index), let image = vault.image(id: items[index].id, key: key, maxPixels: 2400) {
                    Image(decorative: image, scale: 1).resizable().scaledToFit().padding()
                } else {
                    Text("Could not open this image.")
                }
                if items.count > 1 {
                    HStack {
                        Button("Previous") { if index > 0 { index -= 1 } }.disabled(index <= 0)
                        Spacer()
                        Text("\(index + 1) / \(items.count)")
                        Spacer()
                        Button("Next") { if index < items.count - 1 { index += 1 } }.disabled(index >= items.count - 1)
                    }.padding()
                }
            }
            .navigationTitle(items.indices.contains(index) ? items[index].name : "Private photo")
            .toolbar { Button("Close") { dismiss() } }
        }
        .frame(minWidth: 360, minHeight: 380)
    }
}

private struct GalleryTile: View {
    let vault: AppleGalleryVault
    let id: String
    let key: SymmetricKey
    @State private var image: CGImage?

    var body: some View {
        Group {
            if let image { Image(decorative: image, scale: 1).resizable().scaledToFill() }
            else { Image(systemName: "photo").foregroundStyle(.secondary) }
        }
        .frame(maxWidth: .infinity).frame(height: 118)
        .background(.quaternary)
        .clipShape(RoundedRectangle(cornerRadius: 16))
        .task {
            let loaded = await Task.detached(priority: .utility) { vault.image(id: id, key: key, maxPixels: 320) }.value
            if !Task.isCancelled { image = loaded }
        }
    }
}

private struct AppleGalleryVault: Sendable {
    private let folder = URL.applicationSupportDirectory.appending(path: "OneAppPrivateImages", directoryHint: .isDirectory)
    private var catalogFile: URL { folder.appending(path: "catalog.vault") }
    private let service = "com.codewithrish.oneapp.private-gallery"
    private let catalog = PrivateVaultCatalog()

    func authenticate() async throws -> SymmetricKey {
        let context = LAContext()
        guard context.canEvaluatePolicy(.deviceOwnerAuthentication, error: nil) else { throw VaultError.authentication }
        guard try await context.evaluatePolicy(.deviceOwnerAuthentication, localizedReason: "Unlock One App's private gallery") else {
            throw VaultError.authentication
        }
        let base: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: "gallery",
            kSecUseDataProtectionKeychain as String: true,
        ]
        var query = base
        query[kSecReturnData as String] = true
        query[kSecUseAuthenticationContext as String] = context
        var stored: CFTypeRef?
        switch SecItemCopyMatching(query as CFDictionary, &stored) {
        case errSecSuccess:
            guard let data = stored as? Data, data.count == 32 else { throw VaultError.key }
            return SymmetricKey(data: data)
        case errSecItemNotFound:
            guard !FileManager.default.fileExists(atPath: catalogFile.path) else { throw VaultError.key }
            guard let access = SecAccessControlCreateWithFlags(nil, kSecAttrAccessibleWhenUnlockedThisDeviceOnly, .userPresence, nil) else {
                throw VaultError.key
            }
            let generated = SymmetricKey(size: .bits256)
            var attributes = base
            attributes[kSecAttrAccessControl as String] = access
            attributes[kSecValueData as String] = generated.withUnsafeBytes { Data($0) }
            guard SecItemAdd(attributes as CFDictionary, nil) == errSecSuccess else { throw VaultError.key }
            return generated
        default:
            throw VaultError.key
        }
    }

    func list(key: SymmetricKey) throws -> [PrivatePhotoItem] {
        guard FileManager.default.fileExists(atPath: catalogFile.path) else { return [] }
        let enc = try Data(contentsOf: catalogFile)
        let box = try AES.GCM.SealedBox(combined: enc)
        let plain = try AES.GCM.open(box, using: key, authenticating: Data("catalog".utf8))
        guard let text = String(data: plain, encoding: .utf8) else { throw VaultError.image }
        return try catalog.decode(encoded: text)
    }

    private func writeCatalog(_ items: [PrivatePhotoItem], key: SymmetricKey) throws {
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let plain = Data(catalog.encode(items: items).utf8)
        guard let sealed = try AES.GCM.seal(plain, using: key, authenticating: Data("catalog".utf8)).combined else { throw VaultError.image }
        try writeProtected(sealed, to: catalogFile)
    }

    func saveImage(url: URL, key: SymmetricKey) throws -> [PrivatePhotoItem] {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        let data = try Data(contentsOf: url, options: .mappedIfSafe)
        guard let src = CGImageSourceCreateWithData(data as CFData, nil), CGImageSourceGetCount(src) > 0 else { throw VaultError.image }
        let id = UUID().uuidString
        guard let sealed = try AES.GCM.seal(data, using: key, authenticating: Data(id.utf8)).combined else { throw VaultError.image }
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        var dir = folder; var values = URLResourceValues(); values.isExcludedFromBackup = true; try? dir.setResourceValues(values)
        try writeProtected(sealed, to: folder.appending(path: "\(id).photo"))
        let item = PrivatePhotoItem(id: id, name: url.lastPathComponent, bytes: Int32(data.count), favorite: false, addedAt: Int64(Date.now.timeIntervalSince1970 * 1000))
        let updated = [item] + ((try? list(key: key)) ?? [])
        try writeCatalog(updated, key: key)
        return updated
    }

    func setFavorite(id: String, favorite: Bool, key: SymmetricKey) throws -> [PrivatePhotoItem] {
        let updated = try list(key: key).map {
            $0.id == id ? PrivatePhotoItem(id: $0.id, name: $0.name, bytes: $0.bytes, favorite: favorite, addedAt: $0.addedAt) : $0
        }
        try writeCatalog(updated, key: key)
        return updated
    }

    func delete(id: String, key: SymmetricKey) throws -> [PrivatePhotoItem] {
        let updated = try list(key: key).filter { $0.id != id }
        try writeCatalog(updated, key: key)
        try? FileManager.default.removeItem(at: folder.appending(path: "\(id).photo"))
        return updated
    }

    func image(id: String, key: SymmetricKey, maxPixels: Int) -> CGImage? {
        let url = folder.appending(path: "\(id).photo")
        guard let enc = try? Data(contentsOf: url),
              let box = try? AES.GCM.SealedBox(combined: enc),
              let plain = try? AES.GCM.open(box, using: key, authenticating: Data(id.utf8)),
              let src = CGImageSourceCreateWithData(plain as CFData, nil) else { return nil }
        return CGImageSourceCreateThumbnailAtIndex(src, 0, [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixels,
        ] as CFDictionary)
    }

    private func writeProtected(_ data: Data, to url: URL) throws {
        #if os(iOS)
        try data.write(to: url, options: [.atomic, .completeFileProtection])
        #else
        try data.write(to: url, options: .atomic)
        #endif
    }

    private enum VaultError: Error { case authentication, key, image }
}
