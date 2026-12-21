import CoreText
import OneAppShared
import SwiftUI

enum StudioFontLoader {
    private static var registered = false

    static func registerIfNeeded() {
        guard !registered else { return }
        registered = true
        for name in ["manrope_variable", "dm_sans_variable"] {
            if let url = Bundle.module.url(forResource: name, withExtension: "ttf") {
                CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
            }
        }
    }

    static func heading(_ size: CGFloat, weight: Font.Weight = .bold) -> Font {
        registerIfNeeded()
        return .custom("Manrope", size: size).weight(weight)
    }

    static func body(_ size: CGFloat = 15, weight: Font.Weight = .regular) -> Font {
        registerIfNeeded()
        return .custom("DM Sans", size: size).weight(weight)
    }
}

extension Color {
    init(argb: Int64) {
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b)
    }
}

struct AppleStudioPalette {
    let dark: Bool
    let canvas: Color
    let card: Color
    let cardRaised: Color
    let ink: Color
    let muted: Color
    let line: Color
    let indigo: Color
    let secondary: Color
    let violet: Color
    let mint: Color
    let violetInk: Color
    let mintInk: Color
    let amber: Color
    let amberInk: Color
    let rose: Color
    let roseInk: Color
    let success: Color
    let error: Color
    let warning: Color
    let heroStart: Color
    let heroEnd: Color
    let primary: Color
    let onPrimary: Color

    static let cardRadius: CGFloat = CGFloat(MobileDesignTokens.shared.cardRadius)
    static let buttonRadius: CGFloat = CGFloat(MobileDesignTokens.shared.buttonRadius)

    init(dark: Bool) {
        let tokens = MobileDesignTokens.shared.colors(dark: dark)
        self.dark = dark
        canvas = Color(argb: tokens.canvas)
        card = Color(argb: tokens.card)
        cardRaised = dark ? Color(argb: MobileDesignTokens.shared.cardRaised) : Color(argb: tokens.card)
        ink = Color(argb: tokens.ink)
        muted = Color(argb: tokens.muted)
        line = Color(argb: tokens.line)
        indigo = Color(argb: tokens.indigo)
        secondary = Color(argb: MobileDesignTokens.shared.secondary)
        violet = Color(argb: tokens.violet)
        mint = Color(argb: tokens.mint)
        violetInk = Color(argb: tokens.violetInk)
        mintInk = Color(argb: tokens.mintInk)
        amber = Color(argb: tokens.amber)
        amberInk = Color(argb: tokens.amberInk)
        rose = Color(argb: tokens.rose)
        roseInk = Color(argb: tokens.roseInk)
        success = Color(argb: MobileDesignTokens.shared.success)
        error = Color(argb: MobileDesignTokens.shared.error)
        warning = Color(argb: MobileDesignTokens.shared.warning)
        heroStart = Color(argb: tokens.heroStart)
        heroEnd = Color(argb: tokens.heroEnd)
        primary = Color(argb: tokens.primary)
        onPrimary = Color(argb: tokens.onPrimary)
    }

    func noteTint(_ color: NoteColor) -> Color {
        guard color != .default_ else { return card }
        return Color(argb: color.argb).opacity(dark ? 0.24 : 0.18)
    }
}

struct StudioBackdrop: View {
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        LinearGradient(
            colors: p.dark
                ? [p.canvas, p.card.opacity(0.92), p.canvas]
                : [p.violet.opacity(0.45), p.canvas, p.mint.opacity(0.32)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
        .ignoresSafeArea()
    }
}

struct StudioOfflinePill: View {
    let text: String
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        HStack(spacing: 6) {
            Image(systemName: "shield.checkmark.fill")
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(p.dark ? p.success : p.mintInk)
            Text(text)
                .font(StudioFontLoader.body(12.5, weight: .medium))
                .foregroundStyle(p.muted)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 7)
        .studioGlassCard(cornerRadius: 999, tint: (p.dark ? p.success : p.mintInk).opacity(0.10))
    }
}

struct StudioEmptyState: View {
    let title: String
    let icon: String
    var detail: String? = nil
    var action: String? = nil
    var onAction: (() -> Void)? = nil

    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        VStack(spacing: 12) {
            Image(systemName: icon)
                .font(.system(size: 38, weight: .medium))
                .foregroundStyle(p.primary)
            Text(title)
                .font(StudioFontLoader.heading(18, weight: .bold))
                .foregroundStyle(p.ink)
                .multilineTextAlignment(.center)
            if let detail, !detail.isEmpty {
                Text(detail)
                    .font(StudioFontLoader.body(13.5))
                    .foregroundStyle(p.muted)
                    .multilineTextAlignment(.center)
            }
            if let action, let onAction {
                Button(action: onAction) {
                    Text(action)
                        .font(StudioFontLoader.heading(14, weight: .bold))
                        .foregroundStyle(p.onPrimary)
                        .padding(.horizontal, 20)
                        .frame(minHeight: 48)
                        .background(p.primary, in: RoundedRectangle(cornerRadius: AppleStudioPalette.buttonRadius, style: .continuous))
                }
                .buttonStyle(.plain)
                .padding(.top, 4)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(24)
        .studioGlassCard(cornerRadius: AppleStudioPalette.cardRadius)
    }
}

struct StudioHeroCard: View {
    let title: String
    let subtitle: String
    var startColor: Color?
    var endColor: Color?

    @Environment(\.colorScheme) private var scheme

    var body: some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(StudioFontLoader.heading(24, weight: .bold))
                .foregroundStyle(.white)
            Text(subtitle)
                .font(StudioFontLoader.body(13.5))
                .foregroundStyle(.white.opacity(0.88))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(18)
        .background(
            LinearGradient(
                colors: [startColor ?? p.heroStart, endColor ?? p.heroEnd],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            ),
            in: RoundedRectangle(cornerRadius: AppleStudioPalette.cardRadius, style: .continuous)
        )
    }
}

struct StudioGlassModifier: ViewModifier {
    var cornerRadius: CGFloat = AppleStudioPalette.cardRadius
    var tint: Color?

    func body(content: Content) -> some View {
        if #available(iOS 26.0, macOS 26.0, *) {
            content
                .background(tint ?? .clear, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
                .glassEffect(.regular, in: RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        } else {
            content
                .background(
                    Group {
                        if let tint {
                            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous).fill(tint)
                        } else {
                            RoundedRectangle(cornerRadius: cornerRadius, style: .continuous).fill(.regularMaterial)
                        }
                    }
                )
                .overlay(
                    RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                        .strokeBorder(.primary.opacity(0.12), lineWidth: 1)
                )
        }
    }
}

struct StudioCapsuleGlassModifier: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26.0, macOS 26.0, *) {
            GlassEffectContainer(spacing: 10) {
                content
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .glassEffect(.regular, in: .capsule)
            }
        } else {
            content
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(.regularMaterial, in: Capsule())
                .overlay(Capsule().strokeBorder(.primary.opacity(0.12), lineWidth: 1))
        }
    }
}

struct StudioAccentButtonStyle: ButtonStyle {
    @Environment(\.colorScheme) private var scheme
    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        let p = AppleStudioPalette(dark: scheme == .dark)
        configuration.label
            .font(StudioFontLoader.heading(14.5, weight: .bold))
            .foregroundStyle(enabled ? p.onPrimary : p.muted)
            .padding(.horizontal, 16)
            .frame(minHeight: 48)
            .background(
                (enabled ? p.primary : p.line).opacity(configuration.isPressed ? 0.85 : 1),
                in: RoundedRectangle(cornerRadius: AppleStudioPalette.buttonRadius, style: .continuous)
            )
    }
}

extension View {
    func studioGlassCard(cornerRadius: CGFloat = AppleStudioPalette.cardRadius, tint: Color? = nil) -> some View {
        modifier(StudioGlassModifier(cornerRadius: cornerRadius, tint: tint))
    }

    func studioGlassCapsule() -> some View {
        modifier(StudioCapsuleGlassModifier())
    }
}

func preferredScheme(for config: WorkspaceThemeConfig) -> ColorScheme? {
    switch config {
    case .light: return .light
    case .dark: return .dark
    default: return nil
    }
}
