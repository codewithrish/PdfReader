import OneAppShared
import PDFKit
#if os(iOS)
import PhotosUI
#endif
import QuickLook
import SwiftUI
#if canImport(Translation)
import Translation
#endif
import UniformTypeIdentifiers
import ZIPFoundation

public struct PdfWorkspaceView: View {
    private let workspace = PdfWorkspace()
    var pinnedIds: [String] = []
    var language: WorkspaceLanguage = .english
    var onTogglePin: ((String) -> Void)?
    var onRecordTool: ((String) -> Void)?
    var preselectedToolId: String?
    var preselectedFiles: [URL] = []
    var onClearSeed: (() -> Void)?
    var onOneSend: (([URL]) -> Void)? = nil

    @State private var search = ""
    @State private var group = "All"
    @State private var fromPDF = false
    #if os(iOS)
    @State private var formTool: String?
    #endif
    @State private var activeTool: PdfWorkspaceTool?
    @Environment(\.colorScheme) private var scheme

    public init() {}

    init(
        pinnedIds: [String],
        language: WorkspaceLanguage = .english,
        onTogglePin: @escaping (String) -> Void,
        onRecordTool: @escaping (String) -> Void,
        preselectedToolId: String? = nil,
        preselectedFiles: [URL] = [],
        onClearSeed: (() -> Void)? = nil,
        onOneSend: (([URL]) -> Void)? = nil
    ) {
        self.pinnedIds = pinnedIds
        self.language = language
        self.onTogglePin = onTogglePin
        self.onRecordTool = onRecordTool
        self.preselectedToolId = preselectedToolId
        self.preselectedFiles = preselectedFiles
        self.onClearSeed = onClearSeed
        self.onOneSend = onOneSend
    }

    public var body: some View {
        NavigationStack {
            ZStack {
                StudioBackdrop()
                if let tool = activeTool {
                    PdfToolWorkbenchView(
                        workspace: workspace,
                        tool: tool,
                        initialFiles: preselectedFiles,
                        isPinned: pinnedIds.contains(tool.id),
                        language: language,
                        onTogglePin: { onTogglePin?(tool.id) },
                        onBack: { activeTool = nil; onClearSeed?() },
                        onOneSend: onOneSend
                    )
                } else {
                    directoryView
                }
            }
            .navigationTitle(MobileStrings(language: language)["tab.tools"])
            .searchable(text: $search, prompt: MobileStrings(language: language)["tools_search"])
        }
        #if os(iOS)
        .sheet(isPresented: Binding(get: { formTool != nil }, set: { if !$0 { formTool = nil } })) {
            if let formTool {
                MobileFormTools(resize: formTool == "form_resize", strings: MobileStrings(language: language), onOneSend: onOneSend)
            }
        }
        #endif
        .onAppear {
            if let id = preselectedToolId, let t = workspace.tool(id: id) {
                activeTool = t
            }
        }
        .onChange(of: preselectedToolId) { _, newId in
            if let id = newId, let t = workspace.tool(id: id) {
                activeTool = t
            }
        }
    }

    private var directoryView: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        let mobile = MobileStrings(language: language)
        let searchTerm = search.trimmingCharacters(in: .whitespacesAndNewlines)
        let matches = workspace.tools.filter {
            searchTerm.isEmpty || $0.label.localizedCaseInsensitiveContains(searchTerm) ||
                $0.description_.localizedCaseInsensitiveContains(searchTerm) ||
                displayTitle($0).localizedCaseInsensitiveContains(searchTerm)
        }
        let pinOrder = pinnedIds
        let pinned = pinOrder.compactMap { id in matches.first { $0.id == id } }
        return ScrollView {
            LazyVStack(alignment: .leading, spacing: 16) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack {
                        ForEach(["All", "Pinned"] + workspace.groups, id: \.self) { name in
                            Button(groupLabel(name)) { group = name }
                                .buttonStyle(.bordered)
                                .tint(group == name ? .blue : .secondary)
                                .accessibilityAddTraits(group == name ? .isSelected : [])
                        }
                    }
                }
                if group == "Convert" {
                    Picker(mobile["tools_group_convert"], selection: $fromPDF) {
                        Text(mobile["tools_create_pdf"]).tag(false)
                        Text(mobile["tools_from_pdf"]).tag(true)
                    }.pickerStyle(.segmented)
                }
                if (group == "All" || group == "Pinned") && !pinned.isEmpty {
                    toolSection(mobile["home_pinned"], tools: pinned, accent: p.amberInk, isPinned: true)
                }
                #if os(iOS)
                if group == "All" || group == "Convert" && !fromPDF {
                    let items = ["form_resize", "form_pack"].filter { searchTerm.isEmpty || mobile[$0].localizedCaseInsensitiveContains(searchTerm) }
                    if !items.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text(mobile["tools_group_forms"])
                                .font(StudioFontLoader.heading(18))
                                .foregroundStyle(p.mintInk)
                            LazyVGrid(columns: [GridItem(.adaptive(minimum: 175), spacing: 12)], spacing: 12) {
                                ForEach(items, id: \.self) { item in
                                    Button { formTool = item } label: {
                                        VStack(alignment: .leading, spacing: 8) {
                                            Image(systemName: item == "form_resize" ? "crop" : "archivebox")
                                                .frame(width: 40, height: 40)
                                                .background(p.mintInk.opacity(0.15), in: RoundedRectangle(cornerRadius: 12))
                                                .foregroundStyle(p.mintInk)
                                                .accessibilityHidden(true)
                                            VStack(alignment: .leading, spacing: 5) {
                                                Text(mobile[item]).font(StudioFontLoader.heading(15, weight: .semibold))
                                                Text(mobile["\(item)_detail"]).font(StudioFontLoader.body(12.5)).foregroundStyle(.secondary)
                                            }
                                            .frame(maxWidth: .infinity, minHeight: 65, alignment: .topLeading)
                                        }
                                        .padding(12)
                                        .frame(maxWidth: .infinity, minHeight: 130, alignment: .topLeading)
                                        .studioGlassCard(cornerRadius: 18)
                                    }.buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }
                #endif
                ForEach(workspace.groups, id: \.self) { groupName in
                    let items = matches.filter { tool in
                        groupName == catalogGroup(tool) &&
                            (group == "All" && !pinOrder.contains(tool.id) ||
                             group == groupName && (group != "Convert" || (tool.inputExtensions == [".pdf"]) == fromPDF))
                    }
                    if !items.isEmpty {
                        toolSection(groupLabel(groupName), tools: items, accent: p.indigo, isPinned: false)
                    }
                }
                if group == "Pinned" && pinned.isEmpty && searchTerm.isEmpty {
                    ContentUnavailableView(mobile["pinned_tools_empty"], systemImage: "pin")
                } else if matches.isEmpty || group == "Pinned" && pinned.isEmpty {
                    ContentUnavailableView(mobile["tools_no_matches"], systemImage: "magnifyingglass")
                }
            }
            .padding(16)
        }
    }

    private func groupLabel(_ group: String) -> String {
        let mobile = MobileStrings(language: language)
        switch group {
        case "All": return mobile["tools_filter_all"]
        case "Pinned": return mobile["home_pinned"]
        default: return mobile["tools_group_\(group.lowercased())"]
        }
    }

    private func catalogGroup(_ tool: PdfWorkspaceTool) -> String {
        ["COMPARE", "VISUAL_COMPARE"].contains(tool.id) ? "Edit" : tool.groupLabel
    }

    private func displayTitle(_ tool: PdfWorkspaceTool) -> String {
        let mobile = MobileStrings(language: language)
        switch tool.id {
        case "SCAN": return mobile["home_action_scan"]
        case "IMAGE": return mobile["home_action_photo_pdf"]
        case "MERGE": return mobile["home_action_merge"]
        case "COMPRESS": return mobile["home_action_compress"]
        default: return mobile["tool_label_\(tool.id.lowercased())"]
        }
    }

    private func toolSection(_ title: String, tools: [PdfWorkspaceTool], accent: Color, isPinned: Bool) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title)
                .font(StudioFontLoader.heading(18))
                .foregroundStyle(accent)
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 175), spacing: 12)], spacing: 12) {
                ForEach(tools, id: \.id) { tool in
                    let pinned = isPinned || pinnedIds.contains(tool.id)
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Image(systemName: tool.id == "COMPRESS" ? "arrow.down.right.and.arrow.up.left" : "doc")
                                .frame(width: 40, height: 40)
                                .background(accent.opacity(0.15), in: RoundedRectangle(cornerRadius: 12))
                                .foregroundStyle(accent)
                                .accessibilityHidden(true)
                            Spacer()
                            if onTogglePin != nil {
                                Button { onTogglePin?(tool.id) } label: {
                                    Image(systemName: pinned ? "pin.fill" : "pin")
                                        .frame(width: 44, height: 44)
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel(pinned ? "Unpin \(tool.label)" : "Pin \(tool.label)")
                            }
                        }
                        Button {
                            onRecordTool?(tool.id)
                            activeTool = tool
                        } label: {
                            VStack(alignment: .leading, spacing: 5) {
                                Text(displayTitle(tool)).font(StudioFontLoader.heading(15, weight: .semibold))
                                Text(MobileStrings(language: language)["tool_detail_\(tool.id.lowercased())"]).font(StudioFontLoader.body(12.5)).foregroundStyle(.secondary)
                            }
                            .frame(maxWidth: .infinity, minHeight: 65, alignment: .topLeading)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, minHeight: 130, alignment: .topLeading)
                    .studioGlassCard(cornerRadius: 18)
                }
            }
        }
    }
}

private struct PdfToolWorkbenchView: View {
    let workspace: PdfWorkspace
    let tool: PdfWorkspaceTool
    let initialFiles: [URL]
    let isPinned: Bool
    let language: WorkspaceLanguage
    let onTogglePin: () -> Void
    let onBack: () -> Void
    var onOneSend: (([URL]) -> Void)? = nil

    @State private var files: [URL] = []
    @State private var mergePasswords: [URL: String] = [:]
    @State private var lockedMergeFiles: Set<URL> = []
    @State private var mergeErrorFile: URL?
    @State private var pages = ""
    @State private var angle: Int32 = 90
    @State private var text = ""
    @State private var positionId = "BOTTOM_CENTER"
    @State private var margins = "24, 24, 24, 24"
    @State private var region = "10, 20, 70, 35"
    @State private var inputPassword = ""
    @State private var outputPassword = ""
    @State private var srcLang = "en"
    @State private var dstLang = "es"
    @State private var workflow: [String] = []
    @State private var importing = false
    @State private var exporting = false
    @State private var busy = false
    @State private var result: WorkspaceExport?
    @State private var previewURL: URL?
    @State private var pagePreview: CGImage?
    @State private var previewIndex = 0
    @State private var previewCount = 0
    @State private var message = ""
    @State private var targetPreset = 200
    @State private var customTarget = ""
    @State private var isSourceLocked = false
    @State private var scanning = false
    @State private var searchableScan = true
    #if os(iOS)
    @State private var photoPicker = false
    @State private var selectedPhotos: [PhotosPickerItem] = []
    #endif
    @State private var runningTask: Task<Void, Never>?
    @State private var resultURL: URL?
    @State private var pendingTranslation: PendingTranslationRequest?

    private var allowedTypes: [UTType] {
        tool.inputExtensions.compactMap { UTType(filenameExtension: String($0.dropFirst())) }.nonEmptyOr([.item])
    }
    private var acceptsImages: Bool {
        allowedTypes.contains { $0.conforms(to: .image) }
    }
    private var outputType: UTType { UTType(filenameExtension: tool.outputExtension) ?? .data }

    private var targetKb: Int? {
        guard tool.id == "COMPRESS" else { return nil }
        return targetPreset == 0 ? Int(customTarget) : targetPreset
    }

    var body: some View {
        let mobile = MobileStrings(language: language)
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    Button("All tools", systemImage: "chevron.left", action: onBack)
                    Spacer()
                    Button(isPinned ? "Unpin" : "Pin", systemImage: isPinned ? "pin.fill" : "pin", action: onTogglePin)
                }
                StudioHeroCard(title: tool.id == "COMPRESS" ? mobile["home_action_compress"] : mobile["tool_label_\(tool.id.lowercased())"], subtitle: mobile["tool_detail_\(tool.id.lowercased())"])
                if tool.id == "COMPRESS" {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(mobile["tools_target"]).font(StudioFontLoader.heading(17))
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                ForEach([50, 100, 200, 500, 0], id: \.self) { preset in
                                    Button(preset == 0 ? mobile["tools_custom_kb"] : "\(preset) KB") { targetPreset = preset }
                                        .buttonStyle(.bordered)
                                        .tint(targetPreset == preset ? .blue : .secondary)
                                }
                            }
                        }
                        if targetPreset == 0 {
                            TextField(mobile["tools_custom_kb"], text: $customTarget).textFieldStyle(.roundedBorder)
                            #if os(iOS)
                                .keyboardType(.numberPad)
                            #endif
                        }
                        Text(mobile["tools_target_info"]).font(StudioFontLoader.body(12.5)).foregroundStyle(.secondary)
                        if !files.isEmpty && (!isSourceLocked || !inputPassword.isEmpty) {
                            Button(mobile["tools_preview_source"], systemImage: "eye") { loadPagePreview(index: 0) }
                                .buttonStyle(.bordered)
                            if let pagePreview {
                                Image(decorative: pagePreview, scale: 1)
                                    .resizable().scaledToFit().frame(maxHeight: 180)
                                    .accessibilityLabel(mobile["tools_preview_source"])
                            }
                        }
                    }
                    .padding(14).studioGlassCard()
                    .disabled(busy)
                }
                #if os(iOS)
                if tool.id == "SCAN" {
                    if MobileDocumentScanner.available {
                        Button(mobile["scan_open"], systemImage: "camera.viewfinder") { scanning = true }
                            .buttonStyle(.borderedProminent)
                            .disabled(busy || files.count >= Int(tool.maximumFiles))
                    }
                    if !files.isEmpty {
                        Text(mobile["scan_review"]).font(StudioFontLoader.body(13))
                    }
                    Toggle(mobile["scan_searchable"], isOn: $searchableScan).disabled(busy)
                        .onChange(of: searchableScan) { _, _ in result = nil; resultURL = nil }
                }
                #endif
                if tool.id == "TRANSLATE" {
                    Text("Translates extracted PDF text on-device using Apple Translation (iOS 18+ / macOS 15+); language packs download automatically when needed.")
                        .font(StudioFontLoader.body(13))
                        .padding(12)
                        .studioGlassCard(cornerRadius: 14, tint: .orange.opacity(0.14))
                }
                let hasControls = !files.isEmpty || tool.id == "MERGE" || tool.isWorkflow ||
                    tool.canSelectPages || tool.needsAngle || tool.acceptsText ||
                    tool.acceptsPosition || tool.acceptsMargins || tool.acceptsRegion ||
                    (tool.acceptsInputPassword && isSourceLocked) ||
                    tool.acceptsOutputPassword || tool.acceptsLanguages ||
                    busy || !message.isEmpty
                #if os(iOS)
                if !hasControls && acceptsImages {
                    VStack(spacing: 12) {
                        Image(systemName: "photo.on.rectangle.angled")
                            .font(.system(size: 32, weight: .medium))
                            .foregroundStyle(.indigo)
                        Text("Select images from Photos or Files")
                            .font(StudioFontLoader.body(14, weight: .medium))
                            .foregroundStyle(.secondary)
                        HStack(spacing: 10) {
                            Button(mobile["pick_from_photos"], systemImage: "photo.on.rectangle") { photoPicker = true }
                                .buttonStyle(.borderedProminent)
                            Button(mobile["pick_from_files"], systemImage: "folder") { importing = true }
                                .buttonStyle(.bordered)
                        }
                    }
                    .frame(maxWidth: .infinity)
                    .padding(20)
                    .studioGlassCard(cornerRadius: 20)
                }
                #endif
                if hasControls {
                VStack(alignment: .leading, spacing: 12) {
                    if !files.isEmpty {
                        ForEach(Array(files.enumerated()), id: \.offset) { idx, url in
                            HStack {
                                Label(url.lastPathComponent, systemImage: "doc").lineLimit(1)
                                Spacer()
                                if tool.multipleFiles && idx > 0 {
                                    Button { files.swapAt(idx, idx - 1) } label: { Image(systemName: "arrow.up") }
                                        .accessibilityLabel("Move up")
                                }
                                if tool.multipleFiles && idx < files.count - 1 {
                                    Button { files.swapAt(idx, idx + 1) } label: { Image(systemName: "arrow.down") }
                                        .accessibilityLabel("Move down")
                                }
                                Button { files.remove(at: idx); result = nil } label: { Image(systemName: "xmark.circle") }
                                    .accessibilityLabel("Remove")
                            }
                        }
                    }
                    if tool.id == "MERGE" {
                        ForEach(files.filter { lockedMergeFiles.contains($0) }, id: \.self) { url in
                            let password = Binding(get: { mergePasswords[url] ?? "" }, set: {
                                mergePasswords[url] = $0
                                if mergeErrorFile == url { mergeErrorFile = nil }
                            })
                            VStack(alignment: .leading, spacing: 6) {
                                Label(url.lastPathComponent, systemImage: "lock")
                                    .font(StudioFontLoader.body(13, weight: .semibold))
                                SecureField(mobile["tools_source_password"], text: password)
                                    .textFieldStyle(.roundedBorder)
                                    .disabled(busy)
                                if mergeErrorFile == url {
                                    Text(mobile["viewer_wrong_password"]).font(.caption).foregroundStyle(.red)
                                }
                            }
                            .padding(10).studioGlassCard()
                        }
                    }
                    if tool.isWorkflow {
                        Text("Select at least two steps (Protect always runs last):")
                            .font(StudioFontLoader.body(13, weight: .semibold))
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                ForEach(workspace.workflowStepIds, id: \.self) { stepId in
                                    let active = workflow.contains(stepId)
                                    Button(workspace.tool(id: stepId)?.label ?? stepId) {
                                        if let i = workflow.firstIndex(of: stepId) { workflow.remove(at: i) }
                                        else { workflow.append(stepId) }
                                    }
                                    .buttonStyle(.bordered)
                                    .tint(active ? .indigo : .secondary)
                                }
                            }
                        }
                    }
                    if tool.canSelectPages || tool.isWorkflow {
                        TextField(tool.pageHint, text: $pages).textFieldStyle(.roundedBorder)
                    }
                    if tool.needsAngle || tool.isWorkflow {
                        Picker("Rotation", selection: $angle) {
                            ForEach([Int32(90), 180, 270], id: \.self) { Text("\($0)°").tag($0) }
                        }.pickerStyle(.segmented)
                    }
                    if tool.acceptsText || tool.isWorkflow {
                        if tool.id == "FORM" {
                            Button("Read form fields") { inspectFields() }.disabled(files.isEmpty)
                            TextField(tool.textHint, text: $text, axis: .vertical).lineLimit(3...6).textFieldStyle(.roundedBorder)
                        } else {
                            TextField(tool.textLabel, text: $text, prompt: Text(tool.textHint)).textFieldStyle(.roundedBorder)
                        }
                    }
                    if tool.acceptsPosition || tool.isWorkflow {
                        Picker("Placement", selection: $positionId) {
                            ForEach(workspace.stampPositions, id: \.id) { Text($0.label).tag($0.id) }
                        }
                    }
                    if tool.acceptsMargins {
                        TextField("Margins (left, top, right, bottom)", text: $margins).textFieldStyle(.roundedBorder)
                    }
                    if tool.acceptsRegion {
                        TextField("Area % (left, top, right, bottom)", text: $region).textFieldStyle(.roundedBorder)
                        HStack {
                            Button("Preview page") { loadPagePreview(index: previewIndex) }.disabled(files.isEmpty)
                            if previewCount > 1 {
                                Button("Prev") { loadPagePreview(index: max(0, previewIndex - 1)) }.disabled(previewIndex <= 0)
                                Button("Next") { loadPagePreview(index: min(previewCount - 1, previewIndex + 1)) }.disabled(previewIndex >= previewCount - 1)
                            }
                        }
                        if let pagePreview {
                            GeometryReader { geo in
                                ZStack(alignment: .topLeading) {
                                    Image(decorative: pagePreview, scale: 1).resizable().scaledToFit()
                                    if let r = try? workspace.parsePercentRegion(region: region) {
                                        Rectangle()
                                            .fill(tool.id == "REDACT" ? Color.black.opacity(0.88) : Color.indigo.opacity(0.38))
                                            .frame(
                                                width: geo.size.width * CGFloat((r.right - r.left) / 100.0),
                                                height: geo.size.height * CGFloat((r.bottom - r.top) / 100.0)
                                            )
                                            .offset(
                                                x: geo.size.width * CGFloat(r.left / 100.0),
                                                y: geo.size.height * CGFloat(r.top / 100.0)
                                            )
                                    }
                                }
                            }
                            .aspectRatio(CGFloat(pagePreview.width) / CGFloat(max(1, pagePreview.height)), contentMode: .fit)
                        }
                    }
                    if tool.acceptsInputPassword && isSourceLocked {
                        SecureField(tool.id == "UNLOCK" ? "Owner password" : mobile["tools_source_password"], text: $inputPassword)
                            .textFieldStyle(.roundedBorder)
                    }
                    if tool.acceptsOutputPassword || tool.isWorkflow {
                        SecureField("New PDF password", text: $outputPassword).textFieldStyle(.roundedBorder)
                    }
                    if tool.acceptsLanguages {
                        TextField("Source language (e.g. en)", text: $srcLang).textFieldStyle(.roundedBorder)
                        TextField("Target language (e.g. es, hi)", text: $dstLang).textFieldStyle(.roundedBorder)
                    }
                    if busy { ProgressView() }
                    if !message.isEmpty {
                        Text(message).font(StudioFontLoader.body(13)).foregroundStyle(.secondary)
                    }
                }
                .padding(16)
                .studioGlassCard(cornerRadius: 20)
                }
            }
            .padding(16)
        }
        .safeAreaInset(edge: .bottom) {
            HStack(spacing: 10) {
                #if os(iOS)
                if acceptsImages {
                    Menu {
                        Button(mobile["pick_from_photos"], systemImage: "photo.on.rectangle") { photoPicker = true }
                        Button(mobile["pick_from_files"], systemImage: "folder") { importing = true }
                    } label: {
                        Label(tool.multipleFiles ? "Add files" : "Choose", systemImage: "plus.circle")
                            .lineLimit(1)
                    }
                    .fixedSize(horizontal: true, vertical: false)
                    .disabled(busy)
                } else {
                    Button(tool.multipleFiles ? "Add files" : "Choose file", systemImage: "folder") { importing = true }
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                        .disabled(busy)
                }
                #else
                Button(tool.multipleFiles ? "Choose files" : "Choose file", systemImage: "folder") { importing = true }
                    .disabled(busy)
                #endif
                if busy {
                    Button("Cancel") { cancelTool() }
                } else if result != nil {
                    if let resultURL {
                        if let onOneSend {
                            Button(mobile["onesend_title"], systemImage: "paperplane.fill") {
                                onOneSend([resultURL])
                            }
                            .tint(Color(red: 0.176, green: 0.831, blue: 0.749))
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                        }
                        ShareLink(item: resultURL).labelStyle(.iconOnly)
                    }
                    Button("Preview", systemImage: "eye") { openPreview() }.labelStyle(.iconOnly)
                    Button("Save", systemImage: "square.and.arrow.down") { exporting = true }.labelStyle(.iconOnly)
                } else {
                    Button("Create \(tool.outputExtension.uppercased())", systemImage: "doc.badge.plus") { runTool() }
                        .lineLimit(1)
                        .fixedSize(horizontal: true, vertical: false)
                        .disabled(!(Int(tool.minimumFiles)...Int(tool.maximumFiles)).contains(files.count) ||
                                  isSourceLocked && inputPassword.isEmpty ||
                                  lockedMergeFiles.contains { mergePasswords[$0]?.isEmpty ?? true } ||
                                  tool.id == "COMPRESS" && !(1...100_000).contains(targetKb ?? 0))
                        .buttonStyle(.borderedProminent)
                }
            }
            .studioGlassCapsule()
            .padding(.bottom, 8)
        }
        .onAppear {
            if files.isEmpty && !initialFiles.isEmpty { files = initialFiles }
        }
        .onChange(of: files, initial: true) { _, files in
            if tool.id == "MERGE" {
                mergePasswords = mergePasswords.filter { files.contains($0.key) }
                lockedMergeFiles = Set(files.filter(requiresSourcePassword))
                mergeErrorFile = nil
            } else {
                inputPassword = ""
                isSourceLocked = tool.acceptsInputPassword && (files.first.map(requiresSourcePassword) ?? false)
            }
            resultURL = nil
            pagePreview = nil
        }
        .onChange(of: targetKb) { _, _ in
            if !busy { result = nil; resultURL = nil; message = "" }
        }
        .onDisappear { cancelTool() }
        #if os(iOS)
        .fullScreenCover(isPresented: $scanning) {
            MobileDocumentScanner { outcome in
                scanning = false
                switch outcome {
                case .some(.success(let images)):
                    files.append(contentsOf: images.prefix(max(0, Int(tool.maximumFiles) - files.count)))
                    result = nil
                    message = ""
                case .some(.failure):
                    message = mobile["scan_unavailable"]
                case nil:
                    break
                }
            }.ignoresSafeArea()
        }
        #endif
        .quickLookPreview($previewURL)
        .fileImporter(isPresented: $importing, allowedContentTypes: allowedTypes, allowsMultipleSelection: tool.multipleFiles) { response in
            if case .success(let urls) = response {
                if tool.multipleFiles { files.append(contentsOf: urls) } else { files = urls }
                result = nil; message = ""; pagePreview = nil
            }
        }
        #if os(iOS)
        .photosPicker(
            isPresented: $photoPicker,
            selection: $selectedPhotos,
            maxSelectionCount: tool.multipleFiles ? max(1, Int(tool.maximumFiles) - files.count) : 1,
            matching: .images
        )
        .onChange(of: selectedPhotos) { _, selection in
            guard !selection.isEmpty else { return }
            selectedPhotos.removeAll()
            Task {
                let urls = await loadPickedMedia(selection)
                guard !urls.isEmpty else { return }
                if tool.multipleFiles { files.append(contentsOf: urls) } else { files = urls }
                result = nil; message = ""; pagePreview = nil
            }
        }
        #endif
        .fileExporter(isPresented: $exporting, document: result, contentType: outputType, defaultFilename: "One App Result") { response in
            switch response {
            case .success: message = "File saved."
            case .failure(let err): if (err as NSError).code != NSUserCancelledError { message = "Could not save file." }
            }
        }
        .modifier(AppleTranslationModifier(request: $pendingTranslation) { outcome in
            busy = false
            switch outcome {
            case .success(let data):
                publishResult(data)
                message = "PDF ready."
            case .failure(let error):
                message = error.localizedDescription
            }
        })
    }

    private func requiresSourcePassword(_ url: URL) -> Bool {
        (try? withScopedURL(url) { scoped in
            guard let document = PDFDocument(url: scoped) else { return false }
            return document.isLocked || document.isEncrypted && document.permissionsStatus != .owner
        }) ?? false
    }

    private func inspectFields() {
        guard let url = files.first else { return }
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        guard let doc = PDFDocument(url: url) else { message = "Could not open PDF."; return }
        if doc.isEncrypted { _ = doc.unlock(withPassword: inputPassword) }
        var names: [String] = []
        for i in 0..<doc.pageCount {
            doc.page(at: i)?.annotations.forEach { if let n = $0.fieldName, !n.isEmpty { names.append(n) } }
        }
        message = names.isEmpty ? "No form fields found." : "Fields: \(Array(Set(names)).sorted().joined(separator: ", "))"
    }

    private func loadPagePreview(index: Int) {
        guard let url = files.first else { return }
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        guard let doc = PDFDocument(url: url) else { return }
        if doc.isEncrypted { _ = doc.unlock(withPassword: inputPassword) }
        previewCount = doc.pageCount
        previewIndex = max(0, min(index, doc.pageCount - 1))
        pagePreview = doc.page(at: previewIndex).flatMap { renderPDFPageImage($0, maxPixels: 760) }
    }

    private func openPreview() {
        guard let data = result?.data else { return }
        let tmp = FileManager.default.temporaryDirectory.appending(path: "oneapp-preview.\(tool.outputExtension)")
        do { try data.write(to: tmp, options: .atomic); previewURL = tmp }
        catch { message = "Could not preview output." }
    }

    private func runTool() {
        var opts = ToolRunOptions(
            pages: pages, angle: angle, text: text, positionId: positionId, margins: margins,
            region: region, inputPassword: inputPassword, outputPassword: outputPassword,
            srcLang: srcLang, dstLang: dstLang, workflow: workflow
        )
        opts.targetKb = targetKb
        opts.mergePasswords = mergePasswords
        opts.searchableScan = tool.id == "SCAN" && searchableScan
        let selected = files
        let op = tool.id
        busy = true
        result = nil
        resultURL = nil
        message = "Creating \(tool.outputExtension.uppercased())…"
        if op == "TRANSLATE" {
            startAppleTranslation(urls: selected, options: opts)
            return
        }
        let execution = Task.detached(priority: .userInitiated) { [opts] in
            Result { try executeAppleTool(id: op, urls: selected, options: opts) }
        }
        runningTask = Task {
            let outcome = await withTaskCancellationHandler {
                await execution.value
            } onCancel: {
                execution.cancel()
            }
            guard !Task.isCancelled else { return }
            switch outcome {
            case .success(let data):
                publishResult(data)
                message = "\(tool.outputExtension.uppercased()) ready · \(ByteCountFormatter.string(fromByteCount: Int64(data.count), countStyle: .file))"
            case .failure(let error):
                if let issue = error as? MergeSourceRestricted {
                    lockedMergeFiles.insert(issue.url)
                    mergeErrorFile = issue.url
                    message = mobileErrorForMerge()
                } else if let issue = error as? CompressionTargetMiss {
                    message = String(format: MobileStrings(language: language)["tools_target_miss"], Int64(issue.kilobytes))
                } else {
                    message = error.localizedDescription
                }
            }
            busy = false
            runningTask = nil
        }
    }

    private func mobileErrorForMerge() -> String {
        MobileStrings(language: language)["merge_check_password"]
    }

    private func publishResult(_ data: Data) {
        result = WorkspaceExport(data: data)
        let url = FileManager.default.temporaryDirectory.appending(path: "oneapp-\(UUID().uuidString).\(tool.outputExtension)")
        if (try? data.write(to: url, options: .atomic)) != nil { resultURL = url }
    }

    private func cancelTool() {
        guard busy else { return }
        runningTask?.cancel()
        runningTask = nil
        pendingTranslation = nil
        busy = false
        message = ""
    }

    private func startAppleTranslation(urls: [URL], options: ToolRunOptions) {
        #if canImport(Translation)
        if #available(iOS 18.0, macOS 15.0, *) {
            do {
                _ = try workspace.validateLanguagePair(source: options.srcLang, target: options.dstLang)
                guard let url = urls.first else {
                    busy = false
                    message = "Choose a PDF to translate."
                    return
                }
                let doc = try withScopedURL(url) { try openPDF($0, password: options.inputPassword) }
                let pageTexts = try readPdfText(doc)
                pendingTranslation = PendingTranslationRequest(
                    source: options.srcLang.trimmingCharacters(in: .whitespacesAndNewlines),
                    target: options.dstLang.trimmingCharacters(in: .whitespacesAndNewlines),
                    pages: pageTexts
                )
            } catch {
                busy = false
                message = error.localizedDescription
            }
            return
        }
        #endif
        busy = false
        message = "On-device translation requires iOS 18 / macOS 15 or later."
    }
}

private struct PendingTranslationRequest: Equatable {
    let id = UUID()
    let source: String
    let target: String
    let pages: [String]
}

private struct AppleTranslationModifier: ViewModifier {
    @Binding var request: PendingTranslationRequest?
    let onFinish: (Result<Data, Error>) -> Void

    func body(content: Content) -> some View {
        #if canImport(Translation)
        if #available(iOS 18.0, macOS 15.0, *) {
            content.modifier(AvailableTranslationTaskModifier(request: $request, onFinish: onFinish))
        } else {
            content
        }
        #else
        content
        #endif
    }
}

#if canImport(Translation)
@available(iOS 18.0, macOS 15.0, *)
private struct AvailableTranslationTaskModifier: ViewModifier {
    @Binding var request: PendingTranslationRequest?
    let onFinish: (Result<Data, Error>) -> Void
    @State private var configuration: TranslationSession.Configuration?
    @State private var activePages: [String] = []

    func body(content: Content) -> some View {
        content
            .onChange(of: request) { _, next in
                guard let next else { return }
                activePages = next.pages
                let src = next.source.isEmpty ? nil : Locale.Language(identifier: next.source)
                let dst = Locale.Language(identifier: next.target)
                if configuration == nil || configuration?.source != src || configuration?.target != dst {
                    configuration = TranslationSession.Configuration(source: src, target: dst)
                } else {
                    configuration?.invalidate()
                }
            }
            .translationTask(configuration) { session in
                guard !activePages.isEmpty else { return }
                let pagesToTranslate = activePages
                do {
                    var translated: [String] = []
                    for page in pagesToTranslate {
                        if page.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                            translated.append("")
                        } else {
                            let response = try await session.translate(page)
                            translated.append(response.targetText)
                        }
                    }
                    let pdfData = try makeTextPdf(translated.joined(separator: "\n\n"))
                    await MainActor.run {
                        activePages = []
                        request = nil
                        onFinish(.success(pdfData))
                    }
                } catch {
                    await MainActor.run {
                        activePages = []
                        request = nil
                        onFinish(.failure(error))
                    }
                }
            }
    }
}
#endif

struct CompressionTargetMiss: Error { let kilobytes: Int }
private struct MergeSourceRestricted: Error { let url: URL }

struct ToolRunOptions {
    let pages: String; let angle: Int32; let text: String; let positionId: String
    let margins: String; let region: String; let inputPassword: String; let outputPassword: String
    let srcLang: String; let dstLang: String; let workflow: [String]
    var targetKb: Int? = nil
    var mergePasswords: [URL: String] = [:]
    var searchableScan = false
}

private func compressApplePdfPages(_ document: PDFDocument, pixels: CGFloat, quality: Double, grayscale: Bool = false) throws -> Data {
    let result = PDFDocument()
    for index in 0..<document.pageCount {
        try Task.checkCancellation()
        try autoreleasepool {
            guard let page = document.page(at: index),
                  let rendered = renderPDFPageImage(page, maxPixels: pixels)
            else { throw OfficeIssue.output }
            let prepared: CGImage
            if grayscale, let mono = makeGrayscaleImage(rendered) {
                prepared = mono
            } else {
                prepared = rendered
            }
            guard let jpeg = encodeJPEG(prepared, quality: quality),
                  let source = CGImageSourceCreateWithData(jpeg as CFData, nil),
                  let compressed = CGImageSourceCreateImageAtIndex(source, 0, nil)
            else { throw OfficeIssue.output }
            result.insert(makeImagePage(compressed, pageSize: page.bounds(for: .cropBox).size, margin: 0), at: result.pageCount)
        }
    }
    guard result.pageCount > 0, let data = result.dataRepresentation() else { throw OfficeIssue.output }
    return data
}

private func makeGrayscaleImage(_ image: CGImage) -> CGImage? {
    guard let context = CGContext(
        data: nil,
        width: image.width,
        height: image.height,
        bitsPerComponent: 8,
        bytesPerRow: 0,
        space: CGColorSpaceCreateDeviceGray(),
        bitmapInfo: CGImageAlphaInfo.none.rawValue
    ) else { return nil }
    context.draw(image, in: CGRect(x: 0, y: 0, width: image.width, height: image.height))
    return context.makeImage()
}

func executeAppleTool(id: String, urls: [URL], options: ToolRunOptions) throws -> Data {
    let workspace = PdfWorkspace()
    let office = OfficeText()
    guard let tool = workspace.tool(id: id) else { throw OfficeIssue.unsupported("Unknown tool.") }
    try workspace.validateFileCount(tool: tool, count: Int32(urls.count))

    switch id {
    case "IMAGE", "SCAN":
        let scanned = try makeImagesPdf(urls: urls)
        if id == "SCAN" && options.searchableScan {
            guard let document = PDFDocument(data: scanned) else { throw OfficeIssue.output }
            return try makeSearchablePdf(document, requireText: false)
        }
        return scanned
    case "TEXT":
        let raw = try readScopedString(urls[0])
        return try makeTextPdf(raw)
    case "WORD":
        return try makeTextPdf(try withScopedURL(urls[0]) { try readWordDocument($0) })
    case "EXCEL":
        return try makeTextPdf(try withScopedURL(urls[0]) { try readSpreadsheetDocument($0) }, landscape: true)
    case "SLIDES":
        return try makeTextPdf(try withScopedURL(urls[0]) { try readSlidesDocument($0) }, landscape: true)
    case "HTML":
        let html = try readScopedString(urls[0])
        return try makeTextPdf(office.requireText(text: office.stripHtmlToText(html: html)))
    case "COMPARE":
        let first = try withScopedURL(urls[0]) { try readPdfText(try openPDF($0, password: "")) }
        let second = try withScopedURL(urls[1]) { try readPdfText(try openPDF($0, password: "")) }
        return Data(try workspace.compareTextPages(first: first, second: second).utf8)
    case "VISUAL_COMPARE":
        let first = try withScopedURL(urls[0]) { try openPDF($0, password: "") }
        let second = try withScopedURL(urls[1]) { try openPDF($0, password: "") }
        return try makeVisualComparisonPdf(first: first, second: second)
    case "TRANSLATE":
        _ = try workspace.validateLanguagePair(source: options.srcLang, target: options.dstLang)
        throw OfficeIssue.unsupported("On-device translation requires Apple Translation language packs installed on this device.")
    case "MERGE":
        let result = PDFDocument()
        for url in urls {
            try Task.checkCancellation()
            let doc: PDFDocument
            do {
                doc = try withScopedURL(url) { try openPDF($0, password: options.mergePasswords[url] ?? options.inputPassword) }
            } catch is LockedApplePDF {
                throw MergeSourceRestricted(url: url)
            }
            if doc.isEncrypted && doc.permissionsStatus != .owner && !doc.allowsDocumentAssembly {
                throw MergeSourceRestricted(url: url)
            }
            for i in 0..<doc.pageCount {
                if let copy = doc.page(at: i)?.copy() as? PDFPage { result.insert(copy, at: result.pageCount) }
            }
        }
        guard result.pageCount > 0, let bytes = result.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    default:
        let doc = try withScopedURL(urls[0]) { try openPDF($0, password: options.inputPassword) }
        if doc.isEncrypted && doc.permissionsStatus != .owner {
            throw OfficeIssue.unsupported("Enter the PDF owner password to create a copy.")
        }
        return try processAppleSinglePdf(id: id, doc: doc, options: options, workspace: workspace)
    }
}

private func processAppleSinglePdf(id: String, doc: PDFDocument, options: ToolRunOptions, workspace: PdfWorkspace) throws -> Data {
    switch id {
    case "SPLIT":
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        let archive = try Archive(accessMode: .create)
        for i in 0..<plan.outputPageCount {
            let srcIdx = Int(plan.sourcePageAt(outputIndex: i))
            let single = PDFDocument()
            if let copy = doc.page(at: srcIdx)?.copy() as? PDFPage { single.insert(copy, at: 0) }
            if let data = single.dataRepresentation() {
                try addArchiveEntry(archive, path: "page-\(srcIdx + 1).pdf", data: data)
            }
        }
        guard let zip = archive.data else { throw OfficeIssue.output }
        return zip
    case "EXTRACT", "ORGANIZE", "DELETE":
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        let result = PDFDocument()
        for i in 0..<plan.outputPageCount {
            if let copy = doc.page(at: Int(plan.sourcePageAt(outputIndex: i)))?.copy() as? PDFPage {
                result.insert(copy, at: result.pageCount)
            }
        }
        guard let bytes = result.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "ROTATE":
        try workspace.validateAngle(angle: options.angle)
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        for i in 0..<doc.pageCount where plan.rotates(sourcePage: Int32(i)) {
            if let p = doc.page(at: i) { p.rotation = (p.rotation % 360 + Int(options.angle) + 360) % 360 }
        }
        guard let bytes = doc.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "TEXT_EXPORT":
        return Data(try readPdfText(doc).joined(separator: "\n\n").utf8)
    case "MARKDOWN":
        return Data(workspace.toMarkdown(pages: try readPdfText(doc)).utf8)
    case "SUMMARY":
        return Data(try workspace.summarizeText(text: try readPdfText(doc).joined(separator: "\n")).utf8)
    case "DOCX":
        return try makeWordDocument(try readPdfText(doc))
    case "XLSX":
        return try makeExcelDocument(try readPdfText(doc))
    case "PPTX":
        return try makePowerPointDocument(doc)
    case "JPG":
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        let archive = try Archive(accessMode: .create)
        for i in 0..<plan.outputPageCount {
            let srcIdx = Int(plan.sourcePageAt(outputIndex: i))
            if let p = doc.page(at: srcIdx), let cg = renderPDFPageImage(p), let jpg = encodeJPEG(cg, quality: 0.92) {
                try addArchiveEntry(archive, path: "page-\(srcIdx + 1).jpg", data: jpg)
            }
        }
        guard let zip = archive.data else { throw OfficeIssue.output }
        return zip
    case "NUMBER", "WATERMARK", "ADD_TEXT", "SIGN":
        if id != "NUMBER" { _ = try workspace.validateStampText(text: options.text) }
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        for i in 0..<doc.pageCount where plan.rotates(sourcePage: Int32(i)) {
            guard let page = doc.page(at: i) else { continue }
            let box = page.bounds(for: .cropBox)
            let label = id == "NUMBER" ? "\(i + 1)" : options.text.trimmingCharacters(in: .whitespaces)
            let rect = workspace.stampRect(
                visibleWidth: Double(box.width), visibleHeight: Double(box.height),
                aspectRatio: max(1.5, Double(label.count) * 0.55),
                positionName: id == "WATERMARK" ? "CENTER" : options.positionId,
                watermark: id == "WATERMARK"
            )
            let annot = PDFAnnotation(bounds: CGRect(x: box.minX + rect.x, y: box.minY + rect.y, width: rect.width, height: rect.height), forType: .freeText, withProperties: nil)
            annot.contents = label
            annot.color = .clear
            annot.fontColor = id == "WATERMARK" ? .red.withAlphaComponent(0.35) : .black
            annot.font = .systemFont(ofSize: id == "WATERMARK" ? 36 : 16, weight: id == "WATERMARK" ? .bold : .regular)
            page.addAnnotation(annot)
        }
        guard let bytes = doc.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "CROP":
        let m = try workspace.parseMargins(text: options.margins)
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        for i in 0..<doc.pageCount where plan.rotates(sourcePage: Int32(i)) {
            guard let page = doc.page(at: i) else { continue }
            let box = page.bounds(for: .cropBox)
            guard m.left + m.right < Double(box.width), m.top + m.bottom < Double(box.height) else {
                throw OfficeIssue.unsupported("Margins leave no visible area on page \(i + 1).")
            }
            page.setBounds(CGRect(x: box.minX + m.left, y: box.minY + m.bottom, width: box.width - m.left - m.right, height: box.height - m.top - m.bottom), for: .cropBox)
        }
        guard let bytes = doc.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "FORM":
        let entries = try workspace.parseFormEntries(text: options.text)
        for entry in entries {
            var matched = false
            for i in 0..<doc.pageCount {
                doc.page(at: i)?.annotations.forEach { annot in
                    if annot.fieldName == entry.name { annot.widgetStringValue = entry.value; matched = true }
                }
            }
            guard matched else { throw OfficeIssue.unsupported("Unknown form field: \(entry.name).") }
        }
        guard let bytes = doc.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "ADD_FIELD":
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        guard plan.outputPageCount == 1, let page = doc.page(at: Int(plan.sourcePageAt(outputIndex: 0))) else {
            throw OfficeIssue.unsupported("Choose a single page for the new form field.")
        }
        let name = try workspace.validateFieldName(name: options.text)
        let r = try workspace.parsePercentRegion(region: options.region)
        let box = page.bounds(for: .cropBox)
        let field = PDFAnnotation(
            bounds: CGRect(
                x: box.minX + box.width * r.left / 100.0,
                y: box.minY + box.height * (100.0 - r.bottom) / 100.0,
                width: box.width * (r.right - r.left) / 100.0,
                height: box.height * (r.bottom - r.top) / 100.0
            ),
            forType: .widget, withProperties: nil
        )
        field.widgetFieldType = .text
        field.fieldName = name
        page.addAnnotation(field)
        guard let bytes = doc.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "REDACT":
        let r = try workspace.parsePercentRegion(region: options.region)
        let plan = try workspace.plan(toolId: id, pageCount: Int32(doc.pageCount), selection: options.pages)
        var target = Set<Int>()
        for i in 0..<plan.outputPageCount { target.insert(Int(plan.sourcePageAt(outputIndex: i))) }
        return try makeRedactedPdf(doc, pages: target, region: r)
    case "PROTECT":
        guard !options.outputPassword.isEmpty else { throw OfficeIssue.unsupported("Enter a password for the new PDF.") }
        guard let bytes = doc.dataRepresentation(options: [
            PDFDocumentWriteOption.userPasswordOption: options.outputPassword,
            PDFDocumentWriteOption.ownerPasswordOption: options.outputPassword,
        ]) else { throw OfficeIssue.output }
        return bytes
    case "UNLOCK":
        let unlocked = PDFDocument()
        for i in 0..<doc.pageCount {
            if let copy = doc.page(at: i)?.copy() as? PDFPage { unlocked.insert(copy, at: unlocked.pageCount) }
        }
        guard unlocked.pageCount > 0, let bytes = unlocked.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "COMPRESS" where options.targetKb != nil:
        let kb = options.targetKb ?? 0
        guard (1...100_000).contains(kb) else { throw OfficeIssue.unsupported("Enter a valid target size.") }
        let maxBytes = kb * 1000
        if let original = doc.dataRepresentation(), original.count <= maxBytes { return original }
        let attempts: [(CGFloat, Double, Bool)] = [
            (1500.0, 0.76, false),
            (1200.0, 0.60, false),
            (900.0, 0.48, false),
            (640.0, 0.35, false),
            (640.0, 0.30, true),
        ]
        for (pixels, quality, grayscale) in attempts {
            try Task.checkCancellation()
            let packed = try compressApplePdfPages(doc, pixels: pixels, quality: quality, grayscale: grayscale)
            if packed.count <= maxBytes { return packed }
        }
        throw CompressionTargetMiss(kilobytes: kb)
    case "COMPRESS", "ARCHIVE":
        let out = PDFDocument()
        for i in 0..<doc.pageCount {
            guard let p = doc.page(at: i), let cg = renderPDFPageImage(p, maxPixels: id == "COMPRESS" ? 1300 : 1800),
                  let jpg = encodeJPEG(cg, quality: id == "COMPRESS" ? 0.65 : 0.90),
                  let src = CGImageSourceCreateWithData(jpg as CFData, nil),
                  let compressed = CGImageSourceCreateImageAtIndex(src, 0, nil) else { continue }
            out.insert(makeImagePage(compressed, pageSize: p.bounds(for: .cropBox).size, margin: 0), at: out.pageCount)
        }
        guard let bytes = out.dataRepresentation() else { throw OfficeIssue.output }
        if id == "COMPRESS", let original = doc.dataRepresentation(), original.count <= bytes.count {
            return original
        }
        return bytes
    case "REPAIR":
        guard let bytes = doc.dataRepresentation() else { throw OfficeIssue.output }
        return bytes
    case "OCR":
        return try makeSearchablePdf(doc)
    case "WORKFLOW":
        let steps = try workspace.validateWorkflowSteps(stepIds: options.workflow)
        var current = doc
        var latestData: Data?
        for step in steps {
            let data = try processAppleSinglePdf(id: step, doc: current, options: options, workspace: workspace)
            latestData = data
            if let reopened = PDFDocument(data: data) { current = reopened }
        }
        guard let finalBytes = latestData else { throw OfficeIssue.output }
        return finalBytes
    default:
        throw OfficeIssue.unsupported("This operation is not available yet.")
    }
}

private struct LockedApplePDF: LocalizedError {
    var errorDescription: String? { "This PDF is locked. Check the password and try again." }
}

private func openPDF(_ url: URL, password: String) throws -> PDFDocument {
    guard let doc = PDFDocument(url: url) else {
        throw OfficeIssue.unsupported("Choose a readable PDF.")
    }
    if doc.isLocked || doc.isEncrypted && !password.isEmpty {
        guard !password.isEmpty, doc.unlock(withPassword: password) else { throw LockedApplePDF() }
    }
    guard doc.pageCount > 0 else { throw OfficeIssue.unsupported("The PDF contains no pages.") }
    return doc
}

private func readScopedString(_ url: URL) throws -> String {
    try withScopedURL(url) { try String(contentsOf: $0, encoding: .utf8).replacingOccurrences(of: "\u{FEFF}", with: "") }
}

private func withScopedURL<T>(_ url: URL, _ body: (URL) throws -> T) throws -> T {
    let access = url.startAccessingSecurityScopedResource()
    defer { if access { url.stopAccessingSecurityScopedResource() } }
    return try body(url)
}

private extension Array {
    func nonEmptyOr(_ fallback: [Element]) -> [Element] { isEmpty ? fallback : self }
}

struct WorkspaceExport: FileDocument {
    static var readableContentTypes: [UTType] { [.data] }
    let data: Data
    init(data: Data) { self.data = data }
    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents else { throw OfficeIssue.output }
        self.data = data
    }
    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}
