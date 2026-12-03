import SwiftUI
import UIKit

// BUBU glass design system — iOS twin of android ui/glass/BubuTheme.kt.
// All values come from Utilities/BubuTokens.swift (generated from design/tokens.json).
// NOT VERIFIED (needs macOS): nothing in Design/ has been compiled or rendered.

// MARK: - Fonts

/// Plus Jakarta Sans (EN/FR) and Cairo (AR). TTFs live in Resources/Fonts and are registered via
/// Info.plist `UIAppFonts`. If a font fails to load, SwiftUI silently falls back to the system font.
enum BubuFont {
    /// Snap an arbitrary CSS-style weight to one of the five bundled weights.
    static func snapped(_ weight: Int) -> Int {
        switch weight {
        case ..<450: return 400
        case 450..<550: return 500
        case 550..<650: return 600
        case 650..<750: return 700
        default: return 800
        }
    }

    /// PostScript names read from the bundled TTF `name` tables.
    static func postScriptName(weight: Int, arabic: Bool) -> String {
        let w = snapped(weight)
        let suffix: String
        switch w {
        case 400: suffix = "Regular"
        case 500: suffix = "Medium"
        case 600: suffix = "SemiBold"
        case 700: suffix = "Bold"
        default: suffix = "ExtraBold"
        }
        return (arabic ? "Cairo-" : "PlusJakartaSans-") + suffix
    }

    static func isArabic(_ locale: Locale) -> Bool {
        return locale.identifier.hasPrefix("ar")
    }

    static func font(size: CGFloat, weight: Int, arabic: Bool) -> Font {
        return Font.custom(postScriptName(weight: weight, arabic: arabic), size: size, relativeTo: .body)
    }

    /// True when the bundled fonts were registered (useful for diagnostics only).
    static var isRegistered: Bool {
        return UIFont(name: "PlusJakartaSans-Bold", size: 12) != nil
    }
}

// MARK: - Typography

/// Mirrors Android `BubuType`. Use `Text("…").bubuText(.title)`.
enum BubuTextStyle {
    case display, title, heading, section, bodyLg, body, bodySm, caption, label, button, price, priceSm, status

    var spec: BubuTextSpec {
        switch self {
        case .display: return BubuTypeScale.display
        case .title: return BubuTypeScale.title
        case .heading: return BubuTypeScale.heading
        case .section: return BubuTypeScale.section
        case .bodyLg: return BubuTypeScale.bodyLg
        case .body: return BubuTypeScale.body
        case .bodySm: return BubuTypeScale.bodySm
        case .caption: return BubuTypeScale.caption
        case .label: return BubuTypeScale.label
        case .button: return BubuTypeScale.button
        case .price: return BubuTypeScale.price
        case .priceSm: return BubuTypeScale.priceSm
        case .status: return BubuTypeScale.status
        }
    }

    var defaultColor: Color {
        switch self {
        case .bodySm, .caption: return BubuColor.textSecondary
        case .button: return BubuColor.white
        default: return BubuColor.textPrimary
        }
    }
}

typealias BubuType = BubuTextStyle

struct BubuTextModifier: ViewModifier {
    @Environment(\.locale) private var locale
    let style: BubuTextStyle
    let color: Color?

    func body(content: Content) -> some View {
        let arabic = BubuFont.isArabic(locale)
        let spec = style.spec
        // Cairo's tall ascent/descent needs ~18 % more line height for clean Arabic shaping.
        let lineHeight = arabic ? spec.lineHeight * 1.18 : spec.lineHeight
        let extraSpacing = max(0, lineHeight - spec.size * 1.2)
        return content
            .font(BubuFont.font(size: spec.size, weight: spec.weight, arabic: arabic))
            .foregroundColor(color ?? style.defaultColor)
            .lineSpacing(extraSpacing)
    }
}

extension View {
    func bubuText(_ style: BubuTextStyle = .body, color: Color? = nil) -> some View {
        modifier(BubuTextModifier(style: style, color: color))
    }

    /// Apply once at the root: BUBU is a light, glass-on-periwinkle design (no dark mode).
    func bubuTheme() -> some View {
        self.preferredColorScheme(.light).tint(BubuColor.blue)
    }
}

// MARK: - Glass helpers

enum BubuGlassStyle {
    /// 1 px white → transparent gradient border (reference: every card/tile).
    static var border: LinearGradient {
        LinearGradient(
            colors: [Color.white.opacity(BubuAlpha.glassBorder), Color.white.opacity(0.25),
                     Color.white.opacity(BubuAlpha.glassBorderSoft)],
            startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

extension View {
    /// Soft blue-tinted shadow (token: elevation.card by default).
    func bubuShadow(color: Color = BubuColor.glassShadow, alpha: Double = BubuElevation.cardAlpha,
                    y: CGFloat = BubuElevation.cardY, blur: CGFloat = BubuElevation.cardBlur) -> some View {
        self.shadow(color: color.opacity(alpha), radius: blur / 2, x: 0, y: y)
    }

    /// Real glass: ultra-thin material blended with the token white-alpha fills, gradient border,
    /// blue-tinted shadow. `strong` = more opaque (sheets, forms).
    func glassSurface<S: InsettableShape>(_ shape: S, strong: Bool = false, shadowed: Bool = true) -> some View {
        let fill = strong ? BubuAlpha.glassStrong : BubuAlpha.glass
        let tint = LinearGradient(
            colors: [Color.white.opacity(min(1, fill + 0.10)), Color.white.opacity(max(0, fill - 0.06))],
            startPoint: .top, endPoint: .bottom)
        return self
            .background(shape.fill(tint))
            .background(.ultraThinMaterial, in: shape)
            .overlay(shape.strokeBorder(BubuGlassStyle.border, lineWidth: 1))
            .clipShape(shape)
            .shadow(color: BubuColor.glassShadow.opacity(shadowed ? BubuElevation.cardAlpha : 0),
                    radius: BubuElevation.cardBlur / 2, x: 0, y: BubuElevation.cardY)
    }

    /// Mirrors directional glyphs (chevrons, back arrows) under RTL.
    func bubuMirrorInRTL(_ mirror: Bool = true) -> some View {
        self.flipsForRightToLeftLayoutDirection(mirror)
    }
}

/// Subtle scale-spring press feedback used by every tappable glass element.
struct BubuPressStyle: ButtonStyle {
    var pressedScale: CGFloat = 0.97

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? pressedScale : 1)
            .animation(BubuMotion.animationsEnabled
                       ? .spring(response: 0.3, dampingFraction: BubuMotionTokens.springDamping) : nil,
                       value: configuration.isPressed)
    }
}

// MARK: - Page background

/// The reference page: soft periwinkle gradient with a few blurred colour blooms behind the glass.
struct BubuBackground<Content: View>: View {
    private let content: Content

    init(@ViewBuilder content: () -> Content) { self.content = content() }

    var body: some View {
        ZStack {
            LinearGradient(colors: [BubuColor.backgroundTop, BubuColor.backgroundBottom],
                           startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            GeometryReader { geo in
                ZStack {
                    bloom(BubuColor.blue, alpha: 0.16, radius: geo.size.width * 0.55)
                        .position(x: geo.size.width * 0.95, y: geo.size.height * 0.06)
                    bloom(BubuColor.burgundy, alpha: 0.10, radius: geo.size.width * 0.5)
                        .position(x: geo.size.width * 0.02, y: geo.size.height * 0.55)
                    bloom(BubuColor.blueSoft, alpha: 0.14, radius: geo.size.width * 0.6)
                        .position(x: geo.size.width * 0.85, y: geo.size.height * 0.95)
                }
            }
            .ignoresSafeArea()
            .allowsHitTesting(false)
            .accessibilityHidden(true)
            content
        }
    }

    private func bloom(_ color: Color, alpha: Double, radius: CGFloat) -> some View {
        Circle()
            .fill(RadialGradient(colors: [color.opacity(alpha), color.opacity(0)],
                                 center: .center, startRadius: 0, endRadius: radius))
            .frame(width: radius * 2, height: radius * 2)
    }
}

extension BubuBackground where Content == EmptyView {
    init() { self.content = EmptyView() }
}

extension View {
    /// Puts the glass page background behind any screen.
    func bubuPageBackground() -> some View {
        self.background(BubuBackground().ignoresSafeArea())
    }
}

// MARK: - Assets (BubuIc_<Pascal> / BubuIll_<Pascal> imagesets)

enum BubuAssets {
    /// "audit_log" -> "AuditLog"
    static func pascal(_ snake: String) -> String {
        return snake.split(separator: "_").map { part -> String in
            guard let first = part.first else { return "" }
            return String(first).uppercased() + part.dropFirst()
        }.joined()
    }

    static func iconAssetName(_ name: String) -> String { "BubuIc_" + pascal(name) }
    static func illustrationAssetName(_ name: String) -> String { "BubuIll_" + pascal(name) }

    /// Missing assets must never crash: callers check this and render a neutral placeholder.
    static func exists(_ assetName: String) -> Bool {
        return UIImage(named: assetName) != nil
    }
}

/// Duotone BUBU icon by snake_case name (`BubuIcon("car")` -> asset `BubuIc_Car`).
/// Missing asset -> neutral dot (never crashes; design/tools/check_ios_assets.py lists gaps).
struct BubuIcon: View {
    let name: String
    var size: CGFloat = BubuSize.icon
    var tint: Color? = nil
    var mirror: Bool = false

    init(_ name: String, size: CGFloat = BubuSize.icon, tint: Color? = nil, mirror: Bool = false) {
        self.name = name
        self.size = size
        self.tint = tint
        self.mirror = mirror
    }

    var body: some View {
        let asset = BubuAssets.iconAssetName(name)
        Group {
            if BubuAssets.exists(asset) {
                if let tint = tint {
                    Image(asset).renderingMode(.template).resizable().scaledToFit()
                        .foregroundColor(tint)
                } else {
                    Image(asset).renderingMode(.original).resizable().scaledToFit()
                }
            } else {
                Circle()
                    .fill(BubuColor.textTertiary.opacity(0.5))
                    .padding(size * 0.3)
            }
        }
        .frame(width: size, height: size)
        .flipsForRightToLeftLayoutDirection(mirror)
        .accessibilityHidden(true)
    }
}

/// Soft-3D illustration by snake_case name (`BubuIllustration("sedan_white")` -> `BubuIll_SedanWhite`).
struct BubuIllustration: View {
    let name: String
    var fill: Bool = false

    init(_ name: String, fill: Bool = false) {
        self.name = name
        self.fill = fill
    }

    var body: some View {
        let asset = BubuAssets.illustrationAssetName(name)
        Group {
            if BubuAssets.exists(asset) {
                if fill {
                    Image(asset).resizable().scaledToFill()
                } else {
                    Image(asset).resizable().scaledToFit()
                }
            } else {
                RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                    .fill(BubuColor.lightBlue.opacity(0.6))
            }
        }
        .accessibilityHidden(true)
    }
}
