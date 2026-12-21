#if os(iOS)
import PDFKit
import SwiftUI

struct MobilePdfReader: View {
    let title: String
    let url: URL
    let strings: MobileStrings
    let bookmarked: Bool
    let onBookmark: () -> Void
    let onTool: (String) -> Void
    var onAllTools: (() -> Void)? = nil
    var onOneSend: (() -> Void)? = nil
    @Environment(\.dismiss) private var dismiss
    @State private var document: PDFDocument?
    @State private var reader = PDFView()
    @State private var password = ""
    @State private var search = ""
    @State private var page = 1.0
    @State private var goTo = ""
    @State private var message: String?
    @State private var tools = false
    @State private var searchVisible = false
    @State private var goToVisible = false
    @State private var nightMode = false

    private var resumeKey: String {
        let size = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
        return "oneapp.viewer.page.\(title).\(size)"
    }

    var body: some View {
        NavigationStack {
            ZStack {
                StudioBackdrop()
                if let document, !document.isLocked {
                    VStack(spacing: 0) {
                        if searchVisible {
                            TextField(strings["viewer_search"], text: $search)
                                .textFieldStyle(.roundedBorder)
                                .submitLabel(.search)
                                .padding(12)
                                .onSubmit { findText(document) }
                        }
                        NativePdfReader(view: reader, document: document)
                            .modifier(NightModeModifier(enabled: nightMode))
                        HStack {
                            Button("\(Int(page)) / \(document.pageCount)") {
                                goTo = String(Int(page))
                                goToVisible = true
                            }.buttonStyle(.bordered)
                            if document.pageCount > 1 {
                                Slider(
                                    value: Binding(get: { page }, set: { showPage(Int($0)) }),
                                    in: 1...Double(document.pageCount), step: 1
                                )
                                .accessibilityLabel(strings["viewer_page"])
                            }
                            Button {
                                nightMode.toggle()
                            } label: {
                                Image(systemName: nightMode ? "sun.max.fill" : "moon.fill")
                            }
                            .buttonStyle(.bordered)
                            .accessibilityLabel(strings["viewer_night_mode"])
                        }
                        .padding(12)
                    }
                } else if document?.isLocked == true {
                    VStack(spacing: 12) {
                        Label(strings["tools_pdf_locked"], systemImage: "lock")
                        SecureField(strings["tools_source_password"], text: $password)
                            .textFieldStyle(.roundedBorder)
                            .onSubmit(unlock)
                        Button(strings["viewer_open_pdf"], action: unlock)
                            .buttonStyle(.borderedProminent)
                            .disabled(password.isEmpty)
                    }
                    .padding(16)
                    .studioGlassCard()
                    .padding(16)
                } else {
                    ContentUnavailableView {
                        Label(strings["viewer_unavailable"], systemImage: "doc.badge.ellipsis")
                    } actions: {
                        Button(strings["action.close"]) { dismiss() }
                    }
                }
            }
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarLeading) {
                    Button(strings["action.close"], systemImage: "xmark") { dismiss() }.labelStyle(.iconOnly)
                }
                ToolbarItemGroup(placement: .topBarTrailing) {
                    if document?.isLocked == false {
                        Button(strings["viewer_search"], systemImage: "magnifyingglass") { searchVisible.toggle() }.labelStyle(.iconOnly)
                        Button(strings["viewer_bookmark"], systemImage: bookmarked ? "bookmark.fill" : "bookmark", action: onBookmark).labelStyle(.iconOnly)
                        ShareLink(item: url).labelStyle(.iconOnly)
                        Button(strings["tab.tools"], systemImage: "square.grid.2x2") { tools = true }.labelStyle(.iconOnly)
                    }
                }
            }
            .alert(strings["viewer_page"], isPresented: $goToVisible) {
                TextField(strings["viewer_page"], text: $goTo).keyboardType(.numberPad)
                Button(strings["action.ok"]) { if let next = Int(goTo) { showPage(next) } }
                Button(strings["action.close"], role: .cancel) {}
            }
            .alert(message ?? "", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
                Button(strings["action.ok"]) { message = nil }
            }
            .sheet(isPresented: $tools) {
                NavigationStack {
                    List {
                        if let onOneSend {
                            Button {
                                tools = false
                                dismiss()
                                onOneSend()
                            } label: {
                                Label(strings["onesend_send_via"], systemImage: "paperplane.fill")
                                    .foregroundStyle(Color(red: 0.176, green: 0.831, blue: 0.749))
                            }
                        }
                        toolRow("COMPRESS", strings["home_action_compress"], "arrow.down.right.and.arrow.up.left")
                        toolRow("SIGN", strings["tool_label_sign"], "signature")
                        toolRow("FORM", strings["tool_label_form"], "list.bullet.rectangle")
                        toolRow("EXTRACT", strings["viewer_extract"], "doc.on.doc")
                        toolRow("SPLIT", strings["tool_label_split"], "scissors")
                        toolRow("OCR", strings["viewer_ocr"], "text.viewfinder")
                        toolRow("PROTECT", strings["tool_label_protect"], "lock")
                        toolRow("SUMMARY", strings["tool_label_summary"], "text.alignleft")
                        toolRow("TRANSLATE", strings["tool_label_translate"], "globe")
                        if let onAllTools {
                            Button(strings["viewer_all_tools"], systemImage: "square.grid.2x2") {
                                tools = false
                                dismiss()
                                onAllTools()
                            }
                        }
                    }
                    .navigationTitle(strings["viewer_work_on_pdf"])
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar { Button(strings["action.close"]) { tools = false } }
                }
                .presentationDetents([.medium, .large])
            }
        }
        .task {
            let loaded = PDFDocument(url: url)
            document = loaded
            if let loaded, !loaded.isLocked {
                let saved = UserDefaults.standard.integer(forKey: resumeKey)
                if saved > 1 && saved <= loaded.pageCount {
                    showPage(saved)
                }
            }
        }
        .onReceive(NotificationCenter.default.publisher(for: .PDFViewPageChanged, object: reader)) { _ in
            if let document, let currentPage = reader.currentPage {
                let next = document.index(for: currentPage) + 1
                page = Double(next)
                UserDefaults.standard.set(next, forKey: resumeKey)
            }
        }
    }

    private func toolRow(_ id: String, _ label: String, _ icon: String) -> some View {
        Button {
            tools = false
            dismiss()
            onTool(id)
        } label: {
            Label(label, systemImage: icon)
        }
    }

    private func unlock() {
        guard let document else { return }
        if document.unlock(withPassword: password) {
            password = ""
            self.document = nil
            self.document = document
            reader.document = document
        } else {
            message = strings["viewer_wrong_password"]
        }
    }

    private func showPage(_ index: Int) {
        guard let document, document.pageCount > 0 else { return }
        let target = min(max(index, 1), document.pageCount)
        if let next = document.page(at: target - 1) {
            reader.go(to: next)
            page = Double(target)
            UserDefaults.standard.set(target, forKey: resumeKey)
        }
    }

    private func findText(_ document: PDFDocument) {
        guard !search.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        if let result = document.findString(search, withOptions: .caseInsensitive).first {
            reader.setCurrentSelection(result, animate: true)
            reader.go(to: result)
        } else {
            message = strings["viewer_no_matches"]
        }
    }
}

private struct NightModeModifier: ViewModifier {
    let enabled: Bool
    func body(content: Content) -> some View {
        if enabled { content.colorInvert() } else { content }
    }
}

private struct NativePdfReader: UIViewRepresentable {
    let view: PDFView
    let document: PDFDocument

    func makeUIView(context: Context) -> PDFView {
        view.autoScales = true
        view.displayMode = .singlePageContinuous
        view.document = document
        return view
    }

    func updateUIView(_ view: PDFView, context: Context) {
        if view.document !== document { view.document = document }
    }
}
#endif
