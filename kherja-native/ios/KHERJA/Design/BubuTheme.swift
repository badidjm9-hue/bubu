import SwiftUI
import UIKit

// BUBU glass design system — iOS twin of android ui/glass/BubuTheme.kt.
// All values come from Utilities/BubuTokens.swift (generated from design/tokens.json).
// NOT VERIFIED (needs macOS): nothing in Design/ has been compiled or rendered.

// MARK: - Fonts

/// Stitch type system: display = Instrument Sans, body = Plus Jakarta Sans, mono = Red Hat Mono,
/// Arabic (all families) = IBM Plex Sans Arabic (premium Arabic face, the Android pick; paired with the
/// Latin families above). TTFs live in Resources/Fonts and are registered via Info.plist `UIAppFonts`.
/// IBM Plex Sans Arabic ships 400/500/600/700 (no 800), so the Arabic weight is clamped to 700.
/// If a font fails to load, SwiftUI silently falls back to the system font.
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

    /// PostScript names read from the bundled TTF `name` tables (verified with a name-table parser).
    /// Instrument Sans ships 400-700, Red Hat Mono 500/600 only, so weights are clamped per family.
    static func postScriptName(weight: Int, arabic: Bool, family: String = "body") -> String {
        var w = snapped(weight)
        if arabic {
            w = min(w, 700)   // IBM Plex Sans Arabic has no ExtraBold
            return "IBMPlexSansArabic-" + suffix(w)
        }
        switch family {
        case "display":
            w = min(w, 700)
            return "InstrumentSans-" + suffix(w)
        case "mono":
            w = w >= 600 ? 600 : 500
            return "RedHatMono-" + suffix(w)
        default:
            return "PlusJakartaSans-" + suffix(w)
        }
    }

    static func isArabic(_ locale: Locale) -> Bool {
        return locale.identifier.hasPrefix("ar")
    }

    static func font(size: CGFloat, weight: Int, arabic: Bool, family: String = "body") -> Font {
        return Font.custom(postScriptName(weight: weight, arabic: arabic, family: family), size: size, relativeTo: .body)
    }

    /// True when the bundled fonts were registered (useful for diagnostics only).
    static var isRegistered: Bool {
        return UIFont(name: "PlusJakartaSans-Bold", size: 12) != nil && UIFont(name: "InstrumentSans-Bold", size: 12) != nil
    }
}

// MARK: - Typography

/// Mirrors Android `BubuType`. Use `Text("…").bubuText(.title)`.
enum BubuTextStyle {
    case displayLg, display, title, heading, section, bodyLg, body, bodySm, caption, label, labelMd, labelSm, button, price, priceSm, status, mono

    var spec: BubuTextSpec {
        switch self {
        case .displayLg: return BubuTypeScale.displayLg
        case .display: return BubuTypeScale.display
        case .title: return BubuTypeScale.title
        case .heading: return BubuTypeScale.heading
        case .section: return BubuTypeScale.section
        case .bodyLg: return BubuTypeScale.bodyLg
        case .body: return BubuTypeScale.body
        case .bodySm: return BubuTypeScale.bodySm
        case .caption: return BubuTypeScale.caption
        case .label: return BubuTypeScale.label
        case .labelMd: return BubuTypeScale.labelMd
        case .labelSm: return BubuTypeScale.labelSm
        case .button: return BubuTypeScale.button
        case .price: return BubuTypeScale.price
        case .priceSm: return BubuTypeScale.priceSm
        case .status: return BubuTypeScale.status
        case .mono: return BubuTypeScale.monoMd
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
        // Arabic (IBM Plex Sans Arabic) tall ascent/descent needs ~18 % more line height for clean shaping.
        let lineHeight = arabic ? spec.lineHeight * 1.18 : spec.lineHeight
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

    /// Apply once at the root: BUBU is a light white / grey / navy liquid-glass design (no dark mode).
    func bubuTheme() -> some View {
        self.preferredColorScheme(.light).tint(BubuColor.navy)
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

    /// Liquid-glass surface: .ultraThinMaterial under a white tint (82 → 62 %, 95 → 80 % when `strong`),
    /// white hairline edge, soft navy shadow.
    func glassSurface<S: InsettableShape>(_ shape: S, strong: Bool = false, shadowed: Bool = true) -> some View {
        let top = strong ? 0.92 : 0.78
        let bottom = strong ? 0.75 : 0.42
        return self
            .background(shape.fill(LinearGradient(colors: [Color.white.opacity(top), Color.white.opacity(bottom)],
                                                  startPoint: .top, endPoint: .bottom)))
            .background(shape.fill(.ultraThinMaterial))
            // Board .glass: faint violet glow at the bottom edge, white hairline, bright top highlight.
            .overlay(shape.fill(LinearGradient(colors: [BubuColor.navy.opacity(0), BubuColor.navy.opacity(0.05)],
                                               startPoint: .center, endPoint: .bottom)).allowsHitTesting(false))
            .overlay(shape.strokeBorder(Color.white.opacity(0.85), lineWidth: 1))
            .overlay(shape.strokeBorder(LinearGradient(colors: [Color.white, Color.white.opacity(0)],
                                                       startPoint: .top, endPoint: .center), lineWidth: 1.5))
            .clipShape(shape)
            .shadow(color: BubuColor.glassShadow.opacity(shadowed ? 0.14 : 0), radius: 15, x: 0, y: 12)
    }

    /// Mirrors directional glyphs (chevrons, back arrows) under RTL.
    func bubuMirrorInRTL(_ mirror: Bool = true) -> some View {
        self.flipsForRightToLeftLayoutDirection(mirror)
    }
}

/// Press feedback: scale .98 in 45 ms (ease-out), spring back. Disabled under Reduce Motion.
struct BubuPressStyle: ButtonStyle {
    /// Reference press scale (BubuMotionSpec.pressScale = 0.96) unless a caller asks for another value.
    var pressedScale: CGFloat = BubuMotionSpec.pressScale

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
            .animation(reduceMotion ? nil : BubuMotionKit.press, value: configuration.isPressed)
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
                    bloom(BubuColor.navy, alpha: 0.16, radius: geo.size.width * 0.55)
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
