#if os(iOS)
import CoreImage
import ImageIO
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers
import ZIPFoundation

struct MobileFormTools: View {
    let resize: Bool
    let strings: MobileStrings
    var onOneSend: (([URL]) -> Void)? = nil

    @Environment(\.dismiss) private var dismiss
    @State private var source: URL?
    @State private var signature = false
    @State private var cleanInk = false
    @State private var width = "300"
    @State private var height = "400"
    @State private var target = "50"
    @State private var filePicker = false
    @State private var photoPicker = false
    @State private var selectedPhotos: [PhotosPickerItem] = []
    @State private var savePicker = false
    @State private var slot: DraftSlot = .photo
    @State private var files: [DraftSlot: URL] = [:]
    @State private var output: Data?
    @State private var export: WorkspaceExport?
    @State private var busy = false
    @State private var message: String?
    private let presets = ["SSC", "UPSC", "Bank", "Railway"]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if resize {
                        Picker(strings["form_resize"], selection: $signature) {
                            Text(strings["form_photo"]).tag(false)
                            Text(strings["form_signature"]).tag(true)
                        }.pickerStyle(.segmented)
                        .onChange(of: signature) { _, _ in applyPreset(0) }
                        Text(strings["form_presets"]).font(StudioFontLoader.body(12.5))
                        HStack {
                            ForEach(presets.indices, id: \.self) { index in
                                Button(presets[index]) { applyPreset(index) }.buttonStyle(.bordered)
                            }
                        }
                        HStack {
                            numericField("form_width", value: $width)
                            numericField("form_height", value: $height)
                            numericField("tools_custom_kb", value: $target)
                        }
                        if signature {
                            Toggle(strings["form_ink"], isOn: $cleanInk).onChange(of: cleanInk) { _, _ in output = nil }
                        }
                        Menu {
                            Button(strings["pick_from_photos"], systemImage: "photo.on.rectangle") { photoPicker = true }
                            Button(strings["pick_from_files"], systemImage: "folder") { filePicker = true }
                        } label: {
                            Label(strings["form_pick"], systemImage: "photo")
                        }
                        .buttonStyle(.bordered)
                        Button(strings["form_resize_action"]) { resizeImage() }
                            .buttonStyle(.borderedProminent)
                            .disabled(source == nil || busy)
                        if let output, let preview = UIImage(data: output) {
                            Image(uiImage: preview).resizable().scaledToFit().frame(maxHeight: 130)
                            Text("\(width) × \(height) px · \(output.count) B · JPEG")
                            HStack {
                                Button(strings["form_save"]) { export = WorkspaceExport(data: output); savePicker = true }
                                    .buttonStyle(.borderedProminent)
                                Button(strings["form_add_to_pack"]) {
                                    do {
                                        try DraftSlot.store(output, slot: signature ? .signature : .photo, extension: "jpg")
                                        dismiss()
                                    } catch { message = strings["form_error"] }
                                }.buttonStyle(.bordered)
                                if let onOneSend {
                                    Button(strings["onesend_title"], systemImage: "paperplane.fill") {
                                        let url = FileManager.default.temporaryDirectory.appending(path: "oneapp-form-image-\(UUID().uuidString).jpg")
                                        if (try? output.write(to: url, options: .atomic)) != nil {
                                            dismiss()
                                            onOneSend([url])
                                        }
                                    }
                                    .buttonStyle(.bordered)
                                }
                            }
                        }
                    } else {
                        Text(strings["form_pack_hint"]).foregroundStyle(.secondary)
                        ProgressView(value: Double(files.count), total: 4)
                        Text(String(format: strings["form_pack_progress"], Int64(files.count))).font(.caption)
                        ForEach(DraftSlot.allCases, id: \.self) { item in
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(strings[item.label])
                                    if let url = files[item],
                                       let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize {
                                        Text("\(strings["form_ready"]) · \(size) B").font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                if item.acceptsImage {
                                    Menu {
                                        Button(strings["pick_from_photos"], systemImage: "photo.on.rectangle") { slot = item; photoPicker = true }
                                        Button(strings["pick_from_files"], systemImage: "folder") { slot = item; filePicker = true }
                                    } label: {
                                        Text(strings["form_pick"])
                                    }
                                    .buttonStyle(.bordered)
                                } else {
                                    Button(strings["form_pick"]) { slot = item; filePicker = true }.buttonStyle(.bordered)
                                }
                            }.padding(12).studioGlassCard()
                        }
                        Button(strings["form_pack_zip"]) { exportZip() }
                            .buttonStyle(.borderedProminent).disabled(files.isEmpty || busy)
                    }
                    if busy { ProgressView() }
                    if let message { Text(message).foregroundStyle(.red) }
                }
                .padding(18)
            }
            .background { StudioBackdrop() }
            .navigationTitle(strings[resize ? "form_resize" : "form_pack"])
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                Button(strings["action.close"]) { dismiss() }.disabled(busy)
            }
        }
        .fileImporter(isPresented: $filePicker, allowedContentTypes: resize || slot.acceptsImage ? [.image] : [.pdf]) { picked in
            guard case .success(let url) = picked else { return }
            if resize { source = url; output = nil }
            else { importFile(url) }
        }
        .photosPicker(isPresented: $photoPicker, selection: $selectedPhotos, maxSelectionCount: 1, matching: .images)
        .onChange(of: selectedPhotos) { _, selection in
            guard !selection.isEmpty else { return }
            selectedPhotos.removeAll()
            Task {
                let urls = await loadPickedMedia(selection)
                guard let url = urls.first else { return }
                if resize {
                    source = url
                    output = nil
                } else {
                    importFile(url, cleanupPicked: true)
                }
            }
        }
        .fileExporter(isPresented: $savePicker, document: export, contentType: resize ? .jpeg : .zip,
                      defaultFilename: resize ? "One App Photo.jpg" : "One App Form Pack.zip") { result in
            if case .failure = result { message = strings["form_error"] }
        }
        .task { files = DraftSlot.files() }
    }

    private func numericField(_ key: String, value: Binding<String>) -> some View {
        TextField(strings[key], text: value).keyboardType(.numberPad).textFieldStyle(.roundedBorder)
            .onChange(of: value.wrappedValue) { _, _ in output = nil }
    }

    private func applyPreset(_ index: Int) {
        let sizes = signature ? [(300, 100, 20), (350, 150, 50), (280, 110, 20), (280, 120, 30)]
            : [(300, 400, 50), (350, 350, 100), (200, 230, 50), (320, 400, 50)]
        let size = sizes[index]
        width = String(size.0)
        height = String(size.1)
        target = String(size.2)
        output = nil
    }

    private func resizeImage() {
        guard let source, let w = Int(width), let h = Int(height), let kb = Int(target),
              (32...2400).contains(w), (32...2400).contains(h), (1...5000).contains(kb)
        else { message = strings["form_invalid"]; return }
        busy = true
        message = nil
        let ink = signature && cleanInk
        Task {
            let resized = await Task.detached(priority: .userInitiated) {
                resizeMobileImage(url: source, width: w, height: h, maxBytes: kb * 1000, cleanInk: ink)
            }.value
            output = resized
            if resized == nil { message = strings["form_invalid"] }
            busy = false
        }
    }

    private func importFile(_ url: URL, cleanupPicked: Bool = false) {
        let currentSlot = slot
        busy = true
        message = nil
        Task {
            let stored = await Task.detached {
                let access = url.startAccessingSecurityScopedResource()
                defer {
                    if access { url.stopAccessingSecurityScopedResource() }
                    if cleanupPicked { cleanupPickedMedia([url]) }
                }
                let ext = url.pathExtension.lowercased()
                guard let size = try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize, size <= 50 * 1024 * 1024,
                      ["jpg", "jpeg", "png", "heic", "pdf"].contains(ext),
                      let data = try? Data(contentsOf: url), !data.isEmpty else { return false }
                let safeExt = (ext == "jpeg" || ext == "heic") ? "jpg" : ext
                if ext == "heic",
                   let image = UIImage(data: data),
                   let jpg = image.jpegData(compressionQuality: 0.92) {
                    return (try? DraftSlot.store(jpg, slot: currentSlot, extension: "jpg")) != nil
                }
                return (try? DraftSlot.store(data, slot: currentSlot, extension: safeExt)) != nil
            }.value
            files = DraftSlot.files()
            if !stored { message = strings["form_error"] }
            busy = false
        }
    }

    private func exportZip() {
        busy = true
        message = nil
        let files = files.values.sorted { $0.lastPathComponent < $1.lastPathComponent }
        Task {
            let output = await Task.detached {
                try? DraftSlot.zip(files)
            }.value
            if let output { export = WorkspaceExport(data: output); savePicker = true }
            else { message = strings["form_error"] }
            busy = false
        }
    }
}

private enum DraftSlot: String, CaseIterable, Sendable {
    case photo, signature, documents, completed
    var label: String { self == .completed ? "form_filled" : "form_\(rawValue)" }
    var acceptsImage: Bool { self == .photo || self == .signature }
    static var folder: URL { URL.applicationSupportDirectory.appending(path: "one-app-form-draft", directoryHint: .isDirectory) }

    static func files() -> [Self: URL] {
        let urls = (try? FileManager.default.contentsOfDirectory(at: folder, includingPropertiesForKeys: nil)) ?? []
        var outputs: [Self: URL] = [:]
        for file in urls where ["jpg", "png", "pdf"].contains(file.pathExtension) {
            if let slot = Self(rawValue: file.deletingPathExtension().lastPathComponent) { outputs[slot] = file }
        }
        return outputs
    }

    static func store(_ data: Data, slot: Self, extension ext: String) throws {
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let previous = files()[slot]
        let url = folder.appending(path: "\(slot.rawValue).\(ext)")
        try data.write(to: url, options: .atomic)
        if let previous, previous != url { try FileManager.default.removeItem(at: previous) }
    }

    static func zip(_ files: [URL]) throws -> Data {
        let archive = try Archive(accessMode: .create)
        for file in files {
            try archive.addEntry(with: file.lastPathComponent, fileURL: file, compressionMethod: .deflate)
        }
        guard let data = archive.data else { throw OfficeIssue.output }
        return data
    }
}

private func resizeMobileImage(url: URL, width: Int, height: Int, maxBytes: Int, cleanInk: Bool) -> Data? {
    let access = url.startAccessingSecurityScopedResource()
    defer { if access { url.stopAccessingSecurityScopedResource() } }
    guard let source = CGImageSourceCreateWithURL(url as CFURL, nil),
          let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: 3000
          ] as CFDictionary) else { return nil }
    let sourceImage = CIImage(cgImage: thumbnail)
    let filtered = cleanInk ? sourceImage.applyingFilter("CIColorControls", parameters: ["inputSaturation": 0, "inputContrast": 1.65]) : sourceImage
    let image = CIContext().createCGImage(filtered, from: filtered.extent) ?? thumbnail
    guard let context = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8, bytesPerRow: 0,
                                  space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return nil }
    let w = CGFloat(width), h = CGFloat(height)
    let ratio = max(w / CGFloat(image.width), h / CGFloat(image.height))
    let drawnWidth = CGFloat(image.width) * ratio, drawnHeight = CGFloat(image.height) * ratio
    context.setFillColor(CGColor(gray: 1, alpha: 1))
    context.fill(CGRect(x: 0, y: 0, width: w, height: h))
    context.draw(image, in: CGRect(x: (w - drawnWidth) / 2, y: (h - drawnHeight) / 2, width: drawnWidth, height: drawnHeight))
    guard let output = context.makeImage() else { return nil }
    var low = 5
    var high = 96
    var result: Data?
    while low <= high {
        let quality = (low + high) / 2
        guard let data = encodeJPEG(output, quality: Double(quality) / 100) else { return nil }
        if data.count <= maxBytes { result = data; low = quality + 1 }
        else { high = quality - 1 }
    }
    return result
}
#endif
