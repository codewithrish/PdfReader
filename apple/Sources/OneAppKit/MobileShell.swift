import Foundation
import OneAppShared
#if os(iOS)
import PhotosUI
#endif
import SwiftUI

struct MobileStrings {
    private let translation: Bundle?
    private let english: Bundle?

    init(language: WorkspaceLanguage) {
        translation = Self.bundle(for: language.code)
        english = Self.bundle(for: "en")
    }

    subscript(_ key: String) -> String {
        if let value = translation?.localizedString(forKey: key, value: nil, table: nil), value != key {
            return value
        }
        return english?.localizedString(forKey: key, value: nil, table: nil) ?? key
    }

    private static func bundle(for code: String) -> Bundle? {
        Bundle.module.url(forResource: code, withExtension: "lproj").flatMap { Bundle(url: $0) }
    }
}

#if os(iOS)
struct MobileDockItem<Selection: Hashable>: Identifiable {
    let id: Selection
    let title: String
    let symbol: String
    let selectedSymbol: String
}

struct MobileDock<Selection: Hashable>: View {
    let items: [MobileDockItem<Selection>]
    @Binding var selection: Selection
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @Namespace private var indicator
    private let tokens = MobileDesignTokens.shared

    var body: some View {
        let dark = scheme == .dark
        let palette = AppleStudioPalette(dark: dark)
        HStack(spacing: 0) {
            ForEach(items) { item in
                let active = selection == item.id
                Button {
                    withAnimation(reduceMotion ? nil : .spring(response: 0.28, dampingFraction: 0.85)) {
                        selection = item.id
                    }
                } label: {
                    VStack(spacing: 3) {
                        Image(systemName: active ? item.selectedSymbol : item.symbol)
                            .font(.system(size: CGFloat(tokens.tabIconSize), weight: .medium))
                            .accessibilityHidden(true)
                        Text(item.title)
                            .font(.custom("DM Sans", size: CGFloat(tokens.tabLabelSize), relativeTo: .caption2))
                            .fontWeight(active ? .bold : .medium)
                            .multilineTextAlignment(.center)
                            .lineLimit(2)
                    }
                    .foregroundStyle(active ? palette.ink : palette.muted)
                    .padding(.horizontal, 2)
                    .padding(.vertical, 5)
                    .frame(maxWidth: .infinity, minHeight: CGFloat(tokens.tabMinimumHeight))
                    .background {
                        if active {
                            RoundedRectangle(cornerRadius: CGFloat(tokens.buttonRadius))
                                .fill(Color(argb: tokens.secondary).opacity(dark ? 0.30 : 0.16))
                                .matchedGeometryEffect(id: "selected", in: indicator)
                        }
                    }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(active ? .isSelected : [])
                .accessibilityIdentifier("tab-\(item.id)")
            }
        }
        .padding(CGFloat(tokens.dockPadding))
        .frame(maxWidth: 480)
        .background(dockFill(palette, dark: dark))
        .overlay {
            RoundedRectangle(cornerRadius: CGFloat(tokens.cardRadius))
                .strokeBorder(palette.line, lineWidth: 1)
                .allowsHitTesting(false)
        }
        .padding(.horizontal, CGFloat(tokens.dockMargin))
        .padding(.vertical, 6)
    }

    @ViewBuilder
    private func dockFill(_ palette: AppleStudioPalette, dark: Bool) -> some View {
        if #available(iOS 26.0, *) {
            GlassEffectContainer {
                Capsule()
                    .fill(.clear)
                    .glassEffect(.regular.interactive(), in: Capsule())
            }
        } else {
            RoundedRectangle(cornerRadius: CGFloat(tokens.cardRadius))
                .fill(.regularMaterial)
        }
    }
}

struct PickedMediaFile: Transferable {
    let url: URL

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(importedContentType: .image) { try copy($0.file) }
        FileRepresentation(importedContentType: .movie) { try copy($0.file) }
    }

    private static func copy(_ source: URL) throws -> Self {
        let folder = FileManager.default.temporaryDirectory.appending(path: "oneapp-picked-\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        let destination = folder.appending(path: source.lastPathComponent)
        do {
            try FileManager.default.copyItem(at: source, to: destination)
            return Self(url: destination)
        } catch {
            try? FileManager.default.removeItem(at: folder)
            throw error
        }
    }
}

func loadPickedMedia(_ items: [PhotosPickerItem]) async -> [URL] {
    var urls: [URL] = []
    for item in items {
        if let picked = try? await item.loadTransferable(type: PickedMediaFile.self) {
            urls.append(picked.url)
        }
    }
    return urls
}

func cleanupPickedMedia(_ urls: [URL]) {
    for url in urls {
        let parent = url.deletingLastPathComponent()
        if parent.lastPathComponent.hasPrefix("oneapp-picked-") {
            try? FileManager.default.removeItem(at: parent)
        }
    }
}
#endif
