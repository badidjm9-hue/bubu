import SwiftUI
import UIKit

// BUBU glass design system — iOS twin of android ui/glass/BubuTheme.kt.
// All values come from Utilities/BubuTokens.swift (generated from design/tokens.json).
// NOT VERIFIED (needs macOS): nothing in Design/ has been compiled or rendered.

// MARK: - Fonts

/// Purple stage type system: Readex Pro for everything (display and body, Latin AND Arabic: one family in all three
/// languages, so the app does not change shape between fr / en / ar), Space Mono for the small uppercase eyebrows
/// (`family: "mono"`). TTFs live in Resources/Fonts and are registered via `UIAppFonts` in Info.plist AND
/// Info-Driver.plist. Readex Pro ships 400/500/600/700 and Space Mono 400/700, so weights are clamped per family.
/// The older families (Plus Jakarta Sans, Instrument Sans, Red Hat Mono, IBM Plex Sans Arabic, Cairo) stay bundled
/// but are no longer used. If a font fails to load, SwiftUI silently falls back to the system font.
enum BubuFont {
    /// Snap an arbitrary CSS-style weight to one of the bundled weights (400/500/600/700/800).
    static func snapped(_ weight: Int) -> Int {
        switch weight {
        case ..<450: return 400
        case 450..<550: return 500
        case 550..<650: return 600
        case 650..<750: return 700
        default: return 800
        }
    }

    private static func suffix(_ w: Int) -> String {
        switch w {
        case 400: return "Regular"
        case 500: return "Medium"
        case 600: return "SemiBold"
        case 700: return "Bold"
        default: return "ExtraBold"
        }
    }

    /// PostScript names read from the bundled TTF `name` tables (ReadexPro-Regular/-Medium/-SemiBold/-Bold,
    /// SpaceMono-Regular/-Bold). `arabic` is kept for source compatibility: Readex Pro covers Arabic itself.
    static func postScriptName(weight: Int, arabic: Bool, family: String = "body") -> String {
        let w = min(snapped(weight), 700)   // Readex Pro has no ExtraBold: 800 -> Bold
        if family == "mono" {
            return w >= 600 ? "SpaceMono-Bold" : "SpaceMono-Regular"
        }
        return "ReadexPro-" + suffix(w)
    }

    /// Space Mono eyebrow font (uppercase labels such as "VOTRE CHAUFFEUR", "DEMANDES").
    static func mono(size: CGFloat, bold: Bool = false) -> Font {
        return Font.custom(bold ? "SpaceMono-Bold" : "SpaceMono-Regular", size: size, relativeTo: .caption)
    }

    static func isArabic(_ locale: Locale) -> Bool {
        return locale.identifier.hasPrefix("ar")
    }

    static func font(size: CGFloat, weight: Int, arabic: Bool, family: String = "body") -> Font {
        return Font.custom(postScriptName(weight: weight, arabic: arabic, family: family), size: size, relativeTo: .body)
    }

    /// True when the bundled fonts were registered (useful for diagnostics only).
    static var isRegistered: Bool {
        return UIFont(name: "ReadexPro-Bold", size: 12) != nil && UIFont(name: "SpaceMono-Regular", size: 12) != nil
    }
}

// MARK: - Typography

/// Mirrors Android `BubuType`. Use `Text("…").bubuText(.title)`.
enum BubuTextStyle {
    case displayLg, display, title, heading, section, bodyLg, body, bodySm, caption, label, labelMd, labelSm, button, price, priceSm, status, mono

    /// Purple stage scale: larger text for riders aged 19 to 70 (body 15-16, buttons 16 bold). Sizes that differ from
    /// the generated BubuTypeScale are set here (BubuTokens.swift is generated and is not edited by hand).
    var spec: BubuTextSpec {
        switch self {
        case .displayLg: return BubuTextSpec(size: 42, weight: 700, lineHeight: 44, family: "display")
        case .display: return BubuTextSpec(size: 32, weight: 700, lineHeight: 36, family: "display")
        case .title: return BubuTextSpec(size: 28, weight: 700, lineHeight: 32, family: "display")
        case .heading: return BubuTextSpec(size: 22, weight: 700, lineHeight: 27, family: "display")
        case .section: return BubuTextSpec(size: 18, weight: 700, lineHeight: 23, family: "display")
        case .bodyLg: return BubuTextSpec(size: 17, weight: 500, lineHeight: 24)
        case .body: return BubuTextSpec(size: 15, weight: 400, lineHeight: 22)
        case .bodySm: return BubuTextSpec(size: 13, weight: 400, lineHeight: 18)
        case .caption: return BubuTextSpec(size: 12, weight: 400, lineHeight: 16)
        case .label: return BubuTextSpec(size: 15, weight: 600, lineHeight: 20)
        case .labelMd: return BubuTextSpec(size: 13, weight: 600, lineHeight: 17)
        case .labelSm: return BubuTextSpec(size: 12, weight: 600, lineHeight: 15)
        case .button: return BubuTextSpec(size: 16, weight: 700, lineHeight: 20)
        case .price: return BubuTextSpec(size: 26, weight: 700, lineHeight: 30, family: "display")
        case .priceSm: return BubuTextSpec(size: 18, weight: 700, lineHeight: 22, family: "display")
        case .status: return BubuTextSpec(size: 12, weight: 600, lineHeight: 15)
        case .mono: return BubuTextSpec(size: 12, weight: 400, lineHeight: 16, family: "mono")
        }
    }

    var defaultColor: Color {
        switch self {
        case .bodySm, .caption: return BubuColor.textSecondary
        case .button: return BubuColor.onPrimary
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
        // Arabic marks need a little more line height than Latin in the same Readex Pro face.
        let lineHeight = arabic ? spec.lineHeight * 1.12 : spec.lineHeight
        let extraSpacing = max(0, lineHeight - spec.size * 1.2)
        return content
            .font(BubuFont.font(size: spec.size, weight: spec.weight, arabic: arabic, family: spec.family))
            .foregroundColor(color ?? style.defaultColor)
            .lineSpacing(extraSpacing)
    }
}

extension View {
    func bubuText(_ style: BubuTextStyle = .body, color: Color? = nil) -> some View {
        modifier(BubuTextModifier(style: style, color: color))
    }

    /// Apply once at the root: purple stage (white sheets, deep purple scenes, lilac light, lime for the chosen thing).
    func bubuTheme() -> some View {
        self.preferredColorScheme(.light).tint(BubuColor.stageDeep)
    }
}

// MARK: - Glass helpers (Stitch card metrics)

enum BubuGlassStyle {
    /// Stitch border: solid 1 px white (`border-bubu-white`).
    static var border: Color { Color.white }
    /// Kept for call sites that still ask for a ShapeStyle gradient border (now plain white).
    static var borderGradient: LinearGradient {
        LinearGradient(colors: [Color.white, Color.white], startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

extension View {
    /// Soft blue-tinted shadow. Defaults = Stitch card `0 12px 28px rgba(7,91,255,.12)` (CSS blur 28 ~ SwiftUI radius 14).
    func bubuShadow(color: Color = BubuColor.glassShadow, alpha: Double = BubuElevation.cardAlpha,
                    y: CGFloat = 12, blur: CGFloat = 28) -> some View {
        self.shadow(color: color.opacity(alpha), radius: blur / 2, x: 0, y: y)
    }

    /// Purple stage working surface: white (a touch of thin material behind it), lavender hairline, no grey shadow.
    /// `strong` is kept for source compatibility (both are near-opaque white now).
    func glassSurface<S: InsettableShape>(_ shape: S, strong: Bool = false, shadowed: Bool = true) -> some View {
        return self
            .background(shape.fill(Color.white.opacity(strong ? 0.98 : 0.94)))
            .background(shape.fill(.ultraThinMaterial))
            .overlay(shape.strokeBorder(BubuColor.lavender, lineWidth: 1))
            .clipShape(shape)
            .shadow(color: BubuColor.stageDeep.opacity(shadowed ? 0.06 : 0), radius: 12, x: 0, y: 10)
    }

    /// Mirrors directional glyphs (chevrons, back arrows) under RTL.
    func bubuMirrorInRTL(_ mirror: Bool = true) -> some View {
        self.flipsForRightToLeftLayoutDirection(mirror)
    }
}

/// Press feedback (MOTION_STAGE "Press"): scale 0.97 in 120 ms while pressed, spring back. Reduce Motion: a dim instead.
struct BubuPressStyle: ButtonStyle {
    /// Stage press scale (0.97) unless a caller asks for another value.
    var pressedScale: CGFloat = BubuStageMotion.pressScale

    func makeBody(configuration: Configuration) -> some View {
        BubuPressBody(configuration: configuration, pressedScale: pressedScale)
    }
}

/// Separate view so the press reads @Environment(\.accessibilityReduceMotion) (ButtonStyle itself cannot).
private struct BubuPressBody: View {
    let configuration: ButtonStyleConfiguration
    let pressedScale: CGFloat
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? pressedScale : 1)
            .opacity(configuration.isPressed && reduceMotion ? 0.85 : 1)
            .animation(reduceMotion ? nil : (configuration.isPressed ? BubuStageMotion.press : BubuStageMotion.pop),
                       value: configuration.isPressed)
    }
}

// MARK: - Page background

/// Purple stage working page: white, with the soft lilac light (board `.lightglow`) spreading from the top.
struct BubuBackground<Content: View>: View {
    private let content: Content

    init(@ViewBuilder content: () -> Content) { self.content = content() }

    var body: some View {
        ZStack {
            Color.white.ignoresSafeArea()
            GeometryReader { geo in
                Ellipse()
                    .fill(RadialGradient(colors: [BubuColor.lilac.opacity(0.42), BubuColor.lilac.opacity(0)],
                                         center: .center, startRadius: 0, endRadius: geo.size.width * 0.75))
                    .frame(width: geo.size.width * 1.4, height: 360)
                    .position(x: geo.size.width / 2, y: 110)
            }
            .ignoresSafeArea()
            .allowsHitTesting(false)
            .accessibilityHidden(true)
            content
        }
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

// MARK: - Assets (MS_ Material Symbols, BubuIc_ legacy duotone, BubuIll_ illustrations)

/// Maps the legacy BUBU icon names used by early screens to Material Symbols (twin of Android `BubuSymbolAlias`).
/// A name that is already a Material Symbol passes through unchanged.
enum BubuSymbolAlias {
    private static let map: [String: String] = [
        "back": "arrow_back", "plus": "add", "minus": "remove", "filter": "tune", "filter_admin": "tune",
        "trend_up": "trending_up", "trend_down": "trending_up", "car": "directions_car", "trips": "directions_car",
        "ride": "directions_car", "rides": "directions_car", "motorcycle": "two_wheeler", "delivery": "local_shipping",
        "deliveries": "local_shipping", "food_delivery": "restaurant", "goods_delivery": "inventory_2",
        "parcel": "inventory_2", "parcels": "inventory_2", "profile": "person", "passenger": "person", "driver": "badge",
        "map_pin": "location_on", "pickup_location": "my_location", "destination": "location_on",
        "error_circle": "error", "success_circle": "check_circle", "wallet": "account_balance_wallet",
        "cash": "payments", "payment": "payments", "earnings": "payments", "support": "support_agent",
        "receipt": "receipt_long", "documents": "description", "document": "description", "shield": "verified_user",
        "security": "shield", "language": "translate", "camera": "photo_camera", "upload": "upload_file",
        "tracking": "route", "phone": "call", "offers": "sell", "favorites": "favorite", "online": "radio_button_checked",
        "offline": "wifi_off", "users": "group", "drivers": "local_taxi", "staff": "badge",
        "permissions": "admin_panel_settings", "finance": "account_balance", "commission": "sell",
        "commissions": "sell", "settlements": "account_balance", "pricing": "sell", "configuration": "settings",
        "audit_log": "fact_check", "notifications_admin": "notifications", "pin_code": "pin", "parcel_pin": "pin",
        // names used by the iOS screens
        "clock": "schedule", "trash": "delete", "location_permission": "location_on", "bell_permission": "notifications",
        "cancellation": "cancel", "counteroffer": "sell", "business": "work", "pending_review": "pending_actions",
        "payment_due": "payments", "rejected_doc": "error", "ride_requests": "local_taxi", "success": "check_circle",
        "bell": "notifications", "empty_box": "inventory_2", "edit_profile": "edit", "sync_queue": "sync",
        "chat_bubble": "chat_bubble", "ai": "auto_awesome", "sparkle": "auto_awesome", "map": "map",
    ]
    static func resolve(_ name: String) -> String { map[name] ?? name }
}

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
    /// "directions_car" -> "MS_DirectionsCar" (or "MS_DirectionsCarFill" when `filled`).
    static func symbolAssetName(_ name: String, filled: Bool) -> String {
        "MS_" + pascal(name) + (filled ? "Fill" : "")
    }

    /// Missing assets must never crash: callers check this and render a neutral placeholder.
    static func exists(_ assetName: String) -> Bool {
        return UIImage(named: assetName) != nil
    }
}

/// Stitch icon (Material Symbols Outlined as template SVG imagesets `MS_<Pascal>` / `MS_<Pascal>Fill`).
/// Legacy names are mapped by `BubuSymbolAlias`; names without a symbol fall back to the old duotone
/// `BubuIc_<Pascal>` asset, then to a neutral dot (never crashes).
struct BubuIcon: View {
    let name: String
    var size: CGFloat = BubuSize.icon
    var tint: Color? = nil
    var mirror: Bool = false
    var filled: Bool = false

    init(_ name: String, size: CGFloat = BubuSize.icon, tint: Color? = nil, mirror: Bool = false, filled: Bool = false) {
        self.name = name
        self.size = size
        self.tint = tint
        self.mirror = mirror
        self.filled = filled
    }

    var body: some View {
        let symbol = BubuSymbolAlias.resolve(name)
        let fillAsset = BubuAssets.symbolAssetName(symbol, filled: true)
        let plainAsset = BubuAssets.symbolAssetName(symbol, filled: false)
        let legacy = BubuAssets.iconAssetName(name)
        Group {
            if filled && BubuAssets.exists(fillAsset) {
                Image(fillAsset).renderingMode(.template).resizable().scaledToFit()
                    .foregroundColor(tint ?? BubuColor.navy)
            } else if BubuAssets.exists(plainAsset) {
                Image(plainAsset).renderingMode(.template).resizable().scaledToFit()
                    .foregroundColor(tint ?? BubuColor.navy)
            } else if BubuAssets.exists(legacy) {
                if let tint = tint {
                    Image(legacy).renderingMode(.template).resizable().scaledToFit().foregroundColor(tint)
                } else {
                    Image(legacy).renderingMode(.original).resizable().scaledToFit()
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

/// Soft-3D / photoreal illustration by snake_case name (`BubuIllustration("photo_car_road")` -> `BubuIll_PhotoCarRoad`).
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
