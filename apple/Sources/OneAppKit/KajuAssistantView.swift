#if os(iOS)
import OneAppShared
import SwiftUI

private let kajuBlue = Color(red: 0x4F / 255.0, green: 0x7C / 255.0, blue: 1.0)
private let kajuViolet = Color(red: 0x7A / 255.0, green: 0x5A / 255.0, blue: 0xF8 / 255.0)
private let kajuSparkle = Color(red: 0xFA / 255.0, green: 0xBF / 255.0, blue: 0x24 / 255.0)
private let kajuTeal = Color(red: 0x2D / 255.0, green: 0xD4 / 255.0, blue: 0xBF / 255.0)
private let kajuMicCoral = Color(red: 0xF0 / 255.0, green: 0x64 / 255.0, blue: 0x5C / 255.0)

enum KajuSearchItem: Identifiable {
    case file(LibraryDocument)
    case note(WorkspaceNote)
    case reminder(WorkspaceReminder)
    case tool(PdfWorkspaceTool)

    var id: String {
        switch self {
        case .file(let d): "doc-\(d.id)"
        case .note(let n): "note-\(n.id)"
        case .reminder(let r): "rem-\(r.id)"
        case .tool(let t): "tool-\(t.id)"
        }
    }

    var title: String {
        switch self {
        case .file(let d): d.name
        case .note(let n): n.displayTitle
        case .reminder(let r): r.title
        case .tool(let t): t.label
        }
    }

    var subtitle: String {
        switch self {
        case .file(let d): d.contentType
        case .note(let n): String(n.body.prefix(72))
        case .reminder(let r): String(r.details.prefix(72))
        case .tool(let t): t.groupLabel
        }
    }

    var symbol: String {
        switch self {
        case .file: "doc"
        case .note: "note.text"
        case .reminder: "bell"
        case .tool: "wrench.and.screwdriver"
        }
    }
}

struct KajuFloatingButton: View {
    let label: String
    let showPill: Bool
    let action: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        if KajuAccessPolicy.shared.canUseKaju(isProEntitled: false) {
            HStack(spacing: 10) {
                if showPill {
                    Button(action: action) {
                        Text(label)
                            .font(StudioFontLoader.heading(13.5, weight: .semibold))
                            .padding(.horizontal, 14)
                            .padding(.vertical, 9)
                            .studioGlassCard(cornerRadius: 24)
                    }
                    .buttonStyle(.plain)
                }
                Button(action: action) {
                    KajuOrbView(size: 58, active: false, animate: !reduceMotion)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(label)
            }
        }
    }
}

struct KajuOrbView: View {
    let size: CGFloat
    let active: Bool
    let animate: Bool

    var body: some View {
        TimelineView(.animation(paused: !animate)) { timeline in
            let t = animate ? timeline.date.timeIntervalSinceReferenceDate : 0.3
            let speed = active ? 5.2 : 2.1
            let pulse = animate ? 0.97 + 0.03 * sin(t * speed) : 1.0
            Canvas { ctx, sz in
                let w = sz.width
                let h = sz.height
                let r = w * 0.41
                let c = CGPoint(x: w / 2, y: h / 2)

                let haloRect = CGRect(x: c.x - w * 0.5, y: c.y - w * 0.5, width: w, height: w)
                ctx.fill(
                    Path(ellipseIn: haloRect),
                    with: .radialGradient(
                        Gradient(colors: [kajuBlue.opacity(active ? 0.45 : 0.25), .clear]),
                        center: c,
                        startRadius: r * 0.2,
                        endRadius: w * 0.5
                    )
                )

                let orbRect = CGRect(x: c.x - r, y: c.y - r, width: r * 2, height: r * 2)
                ctx.fill(
                    Path(ellipseIn: orbRect),
                    with: .linearGradient(
                        Gradient(colors: [kajuBlue, kajuViolet]),
                        startPoint: CGPoint(x: c.x - r, y: c.y - r),
                        endPoint: CGPoint(x: c.x + r, y: c.y + r)
                    )
                )

                ctx.fill(
                    Path(ellipseIn: orbRect),
                    with: .radialGradient(
                        Gradient(colors: [.white.opacity(0.28), .clear]),
                        center: CGPoint(x: c.x - r * 0.28, y: c.y - r * 0.32),
                        startRadius: 1,
                        endRadius: r * 0.72
                    )
                )

                var kPath = Path()
                let xL = c.x - r * 0.22
                let topY = c.y - r * 0.32
                let botY = c.y + r * 0.34
                kPath.move(to: CGPoint(x: xL, y: topY))
                kPath.addLine(to: CGPoint(x: xL, y: botY))
                kPath.move(to: CGPoint(x: xL + r * 0.04, y: c.y + r * 0.04))
                kPath.addLine(to: CGPoint(x: c.x + r * 0.28, y: topY + r * 0.03))
                kPath.move(to: CGPoint(x: xL + r * 0.05, y: c.y + r * 0.02))
                kPath.addLine(to: CGPoint(x: c.x + r * 0.28, y: botY - r * 0.02))
                ctx.stroke(kPath, with: .color(.white), style: StrokeStyle(lineWidth: r * 0.19, lineCap: .round))

                let tw1 = 0.7 + 0.3 * sin(t * speed)
                let tw2 = 0.7 + 0.3 * sin(t * speed + 2.4)
                let tw3 = 0.65 + 0.35 * sin(t * speed + 4.2)
                drawSparkle(in: &ctx, center: CGPoint(x: w * 0.84, y: h * 0.18), radius: r * 0.20 * tw1)
                drawSparkle(in: &ctx, center: CGPoint(x: w * 0.14, y: h * 0.28), radius: r * 0.12 * tw2)
                drawSparkle(in: &ctx, center: CGPoint(x: w * 0.86, y: h * 0.78), radius: r * 0.14 * tw3)
            }
            .frame(width: size, height: size)
            .scaleEffect(pulse)
            .shadow(color: kajuBlue.opacity(active ? 0.5 : 0.3), radius: active ? 16 : 9, y: 4)
        }
    }

    private func drawSparkle(in ctx: inout GraphicsContext, center: CGPoint, radius: CGFloat) {
        var path = Path()
        path.move(to: CGPoint(x: center.x, y: center.y - radius))
        path.addQuadCurve(to: CGPoint(x: center.x + radius, y: center.y), control: CGPoint(x: center.x + radius * 0.2, y: center.y - radius * 0.2))
        path.addQuadCurve(to: CGPoint(x: center.x, y: center.y + radius), control: CGPoint(x: center.x + radius * 0.2, y: center.y + radius * 0.2))
        path.addQuadCurve(to: CGPoint(x: center.x - radius, y: center.y), control: CGPoint(x: center.x - radius * 0.2, y: center.y + radius * 0.2))
        path.addQuadCurve(to: CGPoint(x: center.x, y: center.y - radius), control: CGPoint(x: center.x - radius * 0.2, y: center.y - radius * 0.2))
        path.closeSubpath()
        ctx.fill(path, with: .color(kajuSparkle))
    }
}

struct KajuAssistantSheet: View {
    @ObservedObject var store: AppleWorkspace
    let strings: MobileStrings
    let onNavigateTab: (String) -> Void
    let onOpenFeature: (String, [URL]) -> Void
    let onOpenTool: (String, URL?) -> Void
    let onOpenDocument: (LibraryDocument) -> Void
    let onOpenNote: (WorkspaceNote) -> Void
    let onDismiss: () -> Void

    @StateObject private var speech = KajuSpeechEngine()
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var input = ""
    @State private var busy = false
    @State private var statusMessage = ""
    @State private var pendingConfirmation: KajuAction?
    @State private var nextStep: KajuAction?
    @State private var searchHits: [KajuSearchItem] = []
    @State private var showEngineSettings = false

    @AppStorage("kajuLlmEnabled") private var llmEnabled = false
    @AppStorage("kajuLlmBaseUrl") private var llmBaseUrl = "http://127.0.0.1:11434/v1"
    @AppStorage("kajuLlmModel") private var llmModel = "qwen2.5:1.5b"

    private let pdfWorkspace = PdfWorkspace()

    private var isHindi: Bool { store.state.settings().language == .hindi }

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    HStack {
                        Text(strings["kaju_free_badge"])
                            .font(StudioFontLoader.body(11.5, weight: .semibold))
                            .foregroundStyle(p.mintInk)
                            .padding(.horizontal, 10)
                            .padding(.vertical, 4)
                            .background(p.mint.opacity(0.25), in: Capsule())
                        Spacer()
                        Button { showEngineSettings.toggle() } label: {
                            Image(systemName: "slider.horizontal.3")
                                .foregroundStyle(.secondary)
                                .padding(8)
                        }
                        .accessibilityLabel(strings["kaju_engine_title"])
                    }

                    KajuOrbView(size: 86, active: speech.listening || busy, animate: !reduceMotion)

                    VStack(spacing: 4) {
                        Text(speech.listening ? strings["kaju_greeting"] : strings["kaju_greeting_idle"])
                            .font(StudioFontLoader.heading(22, weight: .bold))
                            .multilineTextAlignment(.center)
                        Text(strings["kaju_subtitle"])
                            .font(StudioFontLoader.body(13))
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }

                    waveformView
                        .frame(height: 42)

                    if !speech.partialText.isEmpty {
                        Text(speech.partialText)
                            .font(StudioFontLoader.body(14, weight: .medium))
                            .foregroundStyle(kajuTeal)
                            .multilineTextAlignment(.center)
                    }

                    if let code = speech.errorCode {
                        Text(code == "permission" ? strings["kaju_mic_denied"] : strings["kaju_mic_unavailable"])
                            .font(StudioFontLoader.body(12.5))
                            .foregroundStyle(code == "permission" ? p.roseInk : .secondary)
                            .multilineTextAlignment(.center)
                    }

                    if showEngineSettings {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(strings["kaju_engine_title"]).font(StudioFontLoader.heading(15, weight: .semibold))
                            Text(strings["kaju_engine_offline"]).font(StudioFontLoader.body(12.5)).foregroundStyle(p.mintInk)
                            Toggle(strings["kaju_engine_llm_toggle"], isOn: $llmEnabled)
                                .font(StudioFontLoader.body(13))
                            if llmEnabled {
                                TextField(strings["kaju_engine_url"], text: $llmBaseUrl)
                                    .textFieldStyle(.roundedBorder)
                                    .textInputAutocapitalization(.never)
                                    .autocorrectionDisabled()
                                TextField(strings["kaju_engine_model"], text: $llmModel)
                                    .textFieldStyle(.roundedBorder)
                                    .textInputAutocapitalization(.never)
                                    .autocorrectionDisabled()
                                Text(strings["kaju_engine_note"]).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                        .padding(14)
                        .studioGlassCard(cornerRadius: 16)
                    }

                    if busy { ProgressView() }

                    if !statusMessage.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text(statusMessage).font(StudioFontLoader.body(14.5))
                            if pendingConfirmation != nil {
                                HStack(spacing: 10) {
                                    Button(strings["kaju_cancel"]) { pendingConfirmation = nil; statusMessage = "" }
                                        .buttonStyle(.bordered)
                                        .frame(maxWidth: .infinity)
                                    Button(strings["kaju_confirm"]) { confirmPending() }
                                        .buttonStyle(.borderedProminent)
                                        .frame(maxWidth: .infinity)
                                }
                            }
                            if nextStep != nil {
                                Button(strings["kaju_next_step"]) { runNextStep() }
                                    .buttonStyle(.borderedProminent)
                                    .frame(maxWidth: .infinity)
                            }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(14)
                        .studioGlassCard(cornerRadius: 16)
                    }

                    if !searchHits.isEmpty {
                        VStack(spacing: 8) {
                            ForEach(searchHits) { hit in
                                Button { openHit(hit) } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: hit.symbol).foregroundStyle(kajuTeal)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(hit.title).font(StudioFontLoader.heading(14, weight: .semibold)).lineLimit(1)
                                            if !hit.subtitle.isEmpty {
                                                Text(hit.subtitle).font(StudioFontLoader.body(12)).foregroundStyle(.secondary).lineLimit(1)
                                            }
                                        }
                                        Spacer()
                                        Image(systemName: "chevron.right").font(.caption).foregroundStyle(.secondary)
                                    }
                                    .padding(12)
                                    .studioGlassCard(cornerRadius: 14)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    VStack(spacing: 8) {
                        ForEach([strings["kaju_chip_compress"], strings["kaju_chip_resize_send"], strings["kaju_chip_remind"]], id: \.self) { chip in
                            Button { submit(chip) } label: {
                                Text(chip)
                                    .font(StudioFontLoader.body(14, weight: .medium))
                                    .frame(maxWidth: .infinity)
                                    .padding(.horizontal, 16)
                                    .padding(.vertical, 12)
                                    .background(p.card.opacity(0.8), in: Capsule())
                                    .overlay(Capsule().stroke(p.line, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    HStack(spacing: 8) {
                        TextField(strings["kaju_input_hint"], text: $input)
                            .textFieldStyle(.plain)
                            .submitLabel(.send)
                            .onSubmit { submit(input) }
                        Button { submit(input) } label: {
                            Image(systemName: "paperplane.fill").foregroundStyle(input.trimmingCharacters(in: .whitespaces).isEmpty ? .secondary : kajuBlue)
                        }
                        .disabled(input.trimmingCharacters(in: .whitespaces).isEmpty || busy)
                    }
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .background(p.card.opacity(0.9), in: Capsule())
                    .overlay(Capsule().stroke(p.line, lineWidth: 1))

                    Button { toggleMic() } label: {
                        Image(systemName: speech.listening ? "stop.fill" : "mic.fill")
                            .font(.system(size: 24, weight: .semibold))
                            .foregroundStyle(.white)
                            .frame(width: 62, height: 62)
                            .background(kajuMicCoral, in: Circle())
                            .shadow(color: kajuMicCoral.opacity(0.45), radius: 10, y: 4)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(speech.listening ? strings["kaju_mic_stop"] : strings["kaju_mic_start"])
                }
                .padding(20)
            }
            .background { StudioBackdrop() }
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(strings["action.close"]) { speech.stop(); onDismiss() }
                }
            }
        }
        .onDisappear { speech.stop() }
    }

    private var waveformView: some View {
        TimelineView(.animation(paused: reduceMotion)) { timeline in
            let t = reduceMotion ? 0 : timeline.date.timeIntervalSinceReferenceDate
            let barCount = 27
            HStack(spacing: 4) {
                ForEach(0..<barCount, id: \.self) { i in
                    let env = sin((Double(i) / Double(barCount - 1)) * .pi)
                    let wave = reduceMotion ? 0.45 : (0.35 + 0.65 * abs(sin(t * (speech.listening ? 6.0 : 2.2) + Double(i) * 0.48)))
                    let amp = speech.listening ? (0.28 + 0.72 * Double(speech.rmsLevel)) * wave : (0.22 + 0.28 * wave)
                    let height = max(6, 40 * amp * env)
                    let color = i % 3 == 0 ? kajuTeal : (i % 3 == 1 ? kajuBlue : kajuViolet)
                    Capsule()
                        .fill(color)
                        .frame(width: 4, height: height)
                }
            }
        }
    }

    private func toggleMic() {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        if speech.listening {
            speech.stop()
        } else {
            speech.start(localeIdentifier: isHindi ? "hi-IN" : "en-IN") { text in
                submit(text)
            }
        }
    }

    private func submit(_ raw: String) {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, !busy else { return }
        speech.stop()
        input = trimmed
        busy = true
        searchHits = []
        pendingConfirmation = nil
        nextStep = nil
        Task {
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            let offsetMin = Int32(TimeZone.current.secondsFromGMT() / 60)
            let llmPlan = llmEnabled ? await tryLocalLlm(trimmed, nowMs: now) : nil
            let plan = llmPlan ?? KajuPlanner.shared.plan(input: trimmed, nowEpochMs: now, timezoneOffsetMinutes: offsetMin, hindiUi: isHindi)
            busy = false
            statusMessage = plan.action.message
            if plan.action.requiresConfirmation {
                pendingConfirmation = plan.action
            } else {
                await execute(plan.action)
            }
        }
    }

    private func confirmPending() {
        guard let action = pendingConfirmation else { return }
        pendingConfirmation = nil
        Task { await execute(action) }
    }

    private func runNextStep() {
        guard let step = nextStep else { return }
        nextStep = nil
        Task { await execute(step) }
    }

    private func execute(_ action: KajuAction) async {
        switch action.type {
        case .navigateTab:
            onDismiss()
            onNavigateTab(action.target)
        case .openFeature:
            let urls: [URL] = (action.target == "onesend_send" && action.useRecentPdf) ? latestPdfURL().map { [$0] } ?? [] : []
            nextStep = action.secondaryAction
            if action.secondaryAction == nil { onDismiss() }
            onOpenFeature(action.target, urls)
        case .openTool:
            let url = action.useRecentPdf ? latestPdfURL() : nil
            if let kb = action.targetKb, action.target == "COMPRESS" {
                statusMessage = isHindi ? "\(action.message) (लक्ष्य: \(kb.intValue) KB)" : "\(action.message) (Target: \(kb.intValue) KB)"
            }
            onDismiss()
            onOpenTool(action.target, url)
        case .searchAll:
            let hits = searchEverything(action.query)
            searchHits = hits
            statusMessage = hits.isEmpty
                ? strings["kaju_results_empty"]
                : (isHindi ? "\(hits.count) परिणाम मिले — खोलने के लिए टैप करें।" : "Found \(hits.count) matching items — tap to open.")
        case .createNote:
            let title = String((action.text.components(separatedBy: .newlines).first ?? "").prefix(48))
            var created: WorkspaceNote?
            store.change {
                created = store.state.saveNote(id: nil, title: title, body: action.text, checklist: false, taskLines: "", now: Int64(Date().timeIntervalSince1970 * 1000))
            }
            if let created { searchHits = [.note(created)] }
        case .createReminder:
            let due = action.dueAtMillis?.int64Value ?? (Int64(Date().timeIntervalSince1970 * 1000) + 3_600_000)
            var created: WorkspaceReminder?
            store.change {
                created = store.state.saveReminder(id: nil, title: action.text.isEmpty ? "Reminder" : action.text, details: "", dueAt: due)
            }
            if let created {
                await store.schedule(created)
                searchHits = [.reminder(created)]
            }
        case .setTheme:
            let theme: WorkspaceThemeConfig = switch action.target.uppercased() {
            case "DARK": .dark
            case "LIGHT": .light
            default: .followSystem
            }
            store.change {
                let s = store.state.settings()
                _ = store.state.updateSettings(theme: theme, language: s.language, notesListView: s.notesListView, notesSort: s.notesSort)
            }
        case .setLanguage:
            let lang: WorkspaceLanguage = action.target.uppercased() == "HINDI" ? .hindi : .english
            store.change {
                let s = store.state.settings()
                _ = store.state.updateSettings(theme: s.theme, language: lang, notesListView: s.notesListView, notesSort: s.notesSort)
            }
        case .pinTool:
            if !store.state.pinnedToolIds().contains(action.target) {
                store.change { _ = store.state.togglePinnedTool(toolId: action.target) }
            }
        case .unpinTool:
            if store.state.pinnedToolIds().contains(action.target) {
                store.change { _ = store.state.togglePinnedTool(toolId: action.target) }
            }
        case .clearCache:
            let cache = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            if let cache, let items = try? FileManager.default.contentsOfDirectory(at: cache, includingPropertiesForKeys: nil) {
                for item in items { try? FileManager.default.removeItem(at: item) }
            }
            statusMessage = isHindi ? "अस्थायी कैश साफ़ कर दिया।" : "Temporary cache cleared."
        default:
            break
        }
    }

    private func openHit(_ hit: KajuSearchItem) {
        onDismiss()
        switch hit {
        case .file(let doc): onOpenDocument(doc)
        case .note(let note): onOpenNote(note)
        case .reminder: onOpenFeature("reminders", [])
        case .tool(let tool): onOpenTool(tool.id, nil)
        }
    }

    private func latestPdfURL() -> URL? {
        store.state.documents(query: "", bookmarksOnly: false)
            .filter { $0.type == .pdf }
            .sorted { $0.effectiveTimestamp > $1.effectiveTimestamp }
            .first
            .map { store.documentURL($0) }
            .flatMap { FileManager.default.fileExists(atPath: $0.path) ? $0 : nil }
    }

    private func searchEverything(_ term: String) -> [KajuSearchItem] {
        let q = term.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !q.isEmpty else { return [] }
        let tools = pdfWorkspace.tools
            .filter { $0.label.localizedCaseInsensitiveContains(q) || $0.description_.localizedCaseInsensitiveContains(q) }
            .prefix(4)
            .map { KajuSearchItem.tool($0) }
        let files = store.state.documents(query: q, bookmarksOnly: false).prefix(6).map { KajuSearchItem.file($0) }
        let notes = store.state.notes(query: q).prefix(4).map { KajuSearchItem.note($0) }
        let reminders = store.state.reminders(includeCompleted: false)
            .filter { $0.title.localizedCaseInsensitiveContains(q) || $0.details.localizedCaseInsensitiveContains(q) }
            .prefix(4)
            .map { KajuSearchItem.reminder($0) }
        return tools + files + notes + reminders
    }

    private func tryLocalLlm(_ userText: String, nowMs: Int64) async -> KajuPlan? {
        let base = llmBaseUrl.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        guard let url = URL(string: "\(base)/chat/completions") else { return nil }
        var req = URLRequest(url: url, timeoutInterval: 8)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        let body: [String: Any] = [
            "model": llmModel.trimmingCharacters(in: .whitespacesAndNewlines),
            "temperature": 0.0,
            "messages": [
                ["role": "system", "content": KajuPlanner.shared.systemPromptForLocalLlm()],
                ["role": "user", "content": userText],
            ],
        ]
        guard let data = try? JSONSerialization.data(withJSONObject: body) else { return nil }
        req.httpBody = data
        guard let (respData, resp) = try? await URLSession.shared.data(for: req),
              let http = resp as? HTTPURLResponse, (200...299).contains(http.statusCode),
              let json = try? JSONSerialization.jsonObject(with: respData) as? [String: Any],
              let choices = json["choices"] as? [[String: Any]],
              let message = choices.first?["message"] as? [String: Any],
              let content = message["content"] as? String else { return nil }
        return KajuPlanner.shared.parseLlmResponse(rawJson: content, sourceInput: userText, nowEpochMs: nowMs, hindiUi: isHindi)
    }
}
#endif
