#if os(iOS)
import SwiftUI

struct MobileOnboarding: View {
    let strings: MobileStrings
    let complete: () -> Void
    @State private var page = 0
    @Environment(\.colorScheme) private var scheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private let steps = [
        ("private", "checkmark.shield.fill"),
        ("form", "doc.on.doc.fill"),
        ("pin", "pin.fill")
    ]

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        ZStack {
            StudioBackdrop()
            ScrollView {
                VStack(alignment: .leading, spacing: 22) {
                    HStack {
                        Text(String(format: strings["onboard_progress"], Int64(page + 1)))
                            .font(StudioFontLoader.body(13, weight: .semibold))
                            .foregroundStyle(p.muted)
                        Spacer()
                        Button(strings["onboard_skip"], action: complete)
                            .buttonStyle(.bordered)
                            .tint(p.primary)
                    }
                    VStack(alignment: .leading, spacing: 14) {
                        Image(systemName: steps[page].1)
                            .font(.system(size: 48, weight: .medium))
                            .foregroundStyle(p.primary)
                            .accessibilityHidden(true)
                        Text(strings["onboard_\(steps[page].0)_title"])
                            .font(StudioFontLoader.heading(30))
                            .foregroundStyle(p.ink)
                        Text(strings["onboard_\(steps[page].0)_body"])
                            .font(StudioFontLoader.body(16))
                            .foregroundStyle(p.muted)
                    }
                    .id(page)
                    .frame(maxWidth: .infinity, minHeight: 260, alignment: .leading)
                    .padding(22).studioGlassCard()
                    .transition(.opacity)
                    Button {
                        if page == steps.count - 1 { complete() }
                        else { withAnimation(reduceMotion ? nil : .easeInOut(duration: 0.2)) { page += 1 } }
                    } label: {
                        Text(page == steps.count - 1 ? strings["onboard_done"] : strings["onboard_next"])
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(StudioAccentButtonStyle())
                }
                .padding(22)
            }
        }
    }
}

struct AppleProPaywallSheet: View {
    @Environment(\.dismiss) private var dismiss
    @Environment(\.colorScheme) private var scheme
    let strings: MobileStrings
    @State private var status = ""

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        NavigationStack {
            ZStack {
                StudioBackdrop()
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        StudioHeroCard(title: strings["pro_title"], subtitle: strings["pro_subtitle"])
                        VStack(alignment: .leading, spacing: 8) {
                            Text(strings["pro_unlocks"])
                                .font(StudioFontLoader.heading(14.5, weight: .semibold))
                                .foregroundStyle(p.ink)
                            Text(strings["pro_free_note"])
                                .font(StudioFontLoader.body(13))
                                .foregroundStyle(p.muted)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                        .studioGlassCard()

                        Button {
                            status = strings["pro_preview_notice"]
                        } label: {
                            HStack {
                                Text(strings["pro_lifetime"])
                                Spacer()
                                Image(systemName: "crown.fill")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(StudioAccentButtonStyle())

                        Button {
                            status = strings["pro_preview_notice"]
                        } label: {
                            Text(strings["pro_monthly"])
                                .frame(maxWidth: .infinity, minHeight: 48)
                        }
                        .buttonStyle(.bordered)

                        Button(strings["pro_restore"]) {
                            status = strings["pro_preview_notice"]
                        }
                        .frame(maxWidth: .infinity, minHeight: 44)

                        if !status.isEmpty {
                            Text(status)
                                .font(StudioFontLoader.body(13))
                                .foregroundStyle(p.muted)
                                .padding(12)
                                .studioGlassCard(cornerRadius: 14)
                        }
                    }
                    .padding(16)
                }
            }
            .navigationTitle(strings["pro_title"])
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { Button(strings["action.close"]) { dismiss() } }
        }
    }
}
#endif
