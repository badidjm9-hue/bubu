import SwiftUI
#if canImport(UIKit)
import UIKit
#endif

/// BUBU brand colours. Do not change; the BUBU logo and brand colours are fixed.
enum KHERJAColor {
    static let royalBlue = Color(hex: 0x075BFF)
    static let burgundy = Color(hex: 0x85003F)
    static let white = Color.white
    static let lightGray = Color(hex: 0xF7F8FC)
    /// Premium board (2026-12-02, "Move · Deliver · Connect"): dark navy
    /// for premium headers/text, soft blue + light burgundy tints for
    /// tinted surfaces and gradients.
    static let darkNavy = Color(hex: 0x101A3C)
    static let softBlue = Color(hex: 0xEAF1FF)
    static let lightBurgundy = Color(hex: 0xF9EAF1)
    /// Sky gradient (splash + onboarding): the approved light-sky art.
    static let skyTop = Color(hex: 0xEAF6FF)
    static let skyBottom = Color(hex: 0xBFE0F7)
    /// Neutrals (mirror Android Theme.kt): ink text, secondary grey,
    /// 1 pt card-border grey.
    static let ink = Color(hex: 0x111827)
    static let secondaryGray = Color(hex: 0x6B7280)
    static let cardBorderGray = Color(hex: 0xE5E7EB)
    /// Semantic colours — green ONLY for online / verified / success,
    /// burgundy for errors / destructive, orange for pending / warning.
    static let success = Color.green
    static let warning = Color.orange
    static let error = burgundy
    /// BUBU mascot colours (light-blue shy fluffy blob, user-approved 2026-11-29).
    static let bubuFur = Color(hex: 0x8EC5EE)
    static let bubuFace = Color(hex: 0x8FAFFF)
}

extension Color {
    init(hex: UInt, alpha: Double = 1) {
        self.init(.sRGB,
                  red: Double((hex >> 16) & 0xFF) / 255,
                  green: Double((hex >> 8) & 0xFF) / 255,
                  blue: Double(hex & 0xFF) / 255,
                  opacity: alpha)
    }
}

/// Honest offline/sync states. The UI must NEVER present a Pending item as confirmed.
/// - availableOffline: data was cached while online and may be viewed offline.
/// - pendingSync: created offline, stored locally, NOT yet sent to the server.
/// - confirmedOnline: the server acknowledged it.
/// - syncFailed: a send attempt failed; user action / retry is required.
enum SyncState: String, Codable, CaseIterable {
    case availableOffline = "available_offline"
    case pendingSync = "pending_sync"
    case confirmedOnline = "confirmed_online"
    case syncFailed = "sync_failed"

    var labelKey: String {
        switch self {
        case .availableOffline: return "sync.available_offline"
        case .pendingSync: return "sync.pending"
        case .confirmedOnline: return "sync.confirmed"
        case .syncFailed: return "sync.failed"
        }
    }

    var color: Color {
        switch self {
        case .availableOffline: return .secondary
        case .pendingSync: return .orange
        case .confirmedOnline: return .green
        case .syncFailed: return KHERJAColor.burgundy
        }
    }
}

extension View {
    /// Primary action in the premium system: blue-gradient pill
    /// (BubuPrimaryButtonStyle), 52 pt, instead of the old
    /// `.borderedProminent` look. Call sites keep working unchanged;
    /// Phase 3 converts the ones that need loading/success states to
    /// `BubuPrimaryButton` directly.
    func kherjaPrimaryButton() -> some View {
        self.buttonStyle(BubuPrimaryButtonStyle())
    }

    /// Minimum 44pt touch target (Apple HIG) for small controls
    /// (`.controlSize(.small)` buttons, icon-only buttons, Skip).
    /// Applied on top of the small control size so the visual stays
    /// compact while the tappable area meets the guideline.
    func kherjaMinTouchTarget() -> some View {
        self.frame(minWidth: 44, minHeight: 44)
    }
}

/// Minimal localised-string helper. Full strings live in Localizable.xcstrings
/// (ar/fr/en); this keeps code readable and falls back to the key in English.
func L(_ key: String) -> String { NSLocalizedString(key, comment: "") }

/// Locale-aware DZD amount: grouping and digits follow the device locale
/// (e.g. 1 250 in fr, ١٬٢٥٠ in ar), with the "DA" suffix the product uses
/// everywhere. Replaces the old `"\(amount) DA"` interpolation, which always
/// rendered Latin digits with no grouping.
func formatDZD(_ amount: Int) -> String {
    let formatter = NumberFormatter()
    formatter.numberStyle = .decimal
    formatter.locale = .current
    formatter.maximumFractionDigits = 0
    return "\(formatter.string(from: NSNumber(value: amount)) ?? "\(amount)") DA"
}

func formatDZD(_ amount: Double) -> String { formatDZD(Int(amount.rounded())) }

/// The real app version from the bundle (`CFBundleShortVersionString`,
/// 1.0.0 in Info.plist) — never a hardcoded string in UI or API calls.
enum AppVersion {
    static var current: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0.0"
    }
    /// Sent as the `User-Agent` on every API request (`BUBU-iOS/1.0.0`).
    static var userAgent: String { "BUBU-iOS/\(current)" }
}

/// Locale-aware date: day/month/year order, digits and calendar follow the
/// device locale (ar-DZ / fr-DZ / en). No hardcoded `dd/MM/yyyy` anywhere.
func formatDate(_ date: Date, dateStyle: DateFormatter.Style = .medium,
                timeStyle: DateFormatter.Style = .none) -> String {
    let formatter = DateFormatter()
    formatter.locale = .current
    formatter.dateStyle = dateStyle
    formatter.timeStyle = timeStyle
    return formatter.string(from: date)
}

/// Server dates arrive as `yyyy-MM-dd` (earnings trips) or ISO 8601.
/// Parsed with a fixed POSIX locale, then rendered with `formatDate(_:)`
/// so the user never sees the wire format. Unparseable input is returned
/// unchanged rather than hidden or replaced.
func formatServerDateString(_ raw: String) -> String {
    let posix = DateFormatter()
    posix.locale = Locale(identifier: "en_US_POSIX")
    posix.dateFormat = "yyyy-MM-dd"
    if let date = posix.date(from: raw) { return formatDate(date) }
    if let date = ISO8601DateFormatter().date(from: raw) { return formatDate(date) }
    return raw
}

// MARK: - BUBU premium design system (Phase 2)
//
// Mirrors Android `ui/theme/KherjaDesign.kt` + `Theme.kt` (spacing,
// corners, shadows, glass, card, buttons, chips, pills, avatar, section
// headers, hero) and the premium board (2026-12-02, "Move · Deliver ·
// Connect"): Apple-inspired, glassmorphism (frosted translucent surfaces,
// fine white borders, soft ambient shadows), rounded cards, floating
// translucent UI, subtle blue/burgundy gradients, generous white space.
// Visual only: components never change behaviour, pricing, auth or data.
// Screens adopt these in Phase 3, screen by screen — this file only
// DEFINES the system (plus the two hardcoded sky gradients it replaces).
// RTL: every HStack/VStack flips automatically via the app's
// `.layoutDirection` environment value; nothing here assumes LTR.

// MARK: Spacing / radius / shadow tokens (mirror Android)

/// Spacing tokens (mirror Android: ScreenPadding 16, SectionGap 20,
/// CardGap 12, InnerGap 8). Replaces the ad-hoc `.padding()` scatter.
enum BubuSpacing {
    /// Screen edge padding.
    static let screen: CGFloat = 16
    /// Gap between sections.
    static let section: CGFloat = 20
    /// Gap between cards in a list.
    static let cardGap: CGFloat = 12
    /// Inner gap inside a card / row.
    static let inner: CGFloat = 8
    /// Primary/secondary/destructive button height (Android 48 dp,
    /// iOS HIG minimum is 44 pt — 52 pt reads premium and stays tappable).
    static let buttonHeight: CGFloat = 52
    /// Minimum 44 pt touch target (Apple HIG).
    static let minTouchTarget: CGFloat = 44
}

/// Corner radii (mirror Android: cards 12, buttons 14, sheets 16).
enum BubuRadius {
    /// Cards, fields, list rows.
    static let card: CGFloat = 12
    /// Primary / secondary / destructive buttons.
    static let button: CGFloat = 14
    /// Sheets, dialogs, glass cards.
    static let sheet: CGFloat = 16
    /// Full pill (chips, pills, primary buttons).
    static let pill: CGFloat = 999
}

/// Shadow depths (mirror Android: cards rest at 4 dp, hero art at 12 dp).
enum BubuShadow {
    static let cardRadius: CGFloat = 4
    static let heroRadius: CGFloat = 12
}

// MARK: Typography scale (mirror Android KherjaTypography)
//
// System font, Apple-HIG minimalism — no custom font family. Headings use
// tight tracking so titles read crisp and editorial; body keeps neutral
// spacing. Screen title 24 bold, title 20 bold, section 17 semibold,
// body 15, subheadline 13, caption/label 12.
enum BubuType {
    static let screenTitle = Font.system(size: 24, weight: .bold)
    static let title = Font.system(size: 20, weight: .bold)
    static let section = Font.system(size: 17, weight: .semibold)
    static let body = Font.system(size: 15, weight: .regular)
    static let subheadline = Font.system(size: 13, weight: .regular)
    static let caption = Font.system(size: 12, weight: .regular)
    static let label = Font.system(size: 12, weight: .semibold)
    /// Button label: 15 semibold.
    static let button = Font.system(size: 15, weight: .semibold)
}

// MARK: Gradients (subtle blue / burgundy, per the premium board)

enum BubuGradient {
    /// Primary button / hero accents: royal blue → lighter blue.
    static var blue: LinearGradient {
        LinearGradient(colors: [KHERJAColor.royalBlue, Color(hex: 0x2E7FFF)],
                       startPoint: .topLeading, endPoint: .bottomTrailing)
    }
    /// Destructive accents: burgundy → lighter burgundy.
    static var burgundy: LinearGradient {
        LinearGradient(colors: [KHERJAColor.burgundy, Color(hex: 0xA8004F)],
                       startPoint: .topLeading, endPoint: .bottomTrailing)
    }
    /// Splash + onboarding sky (was hardcoded hex in two screens).
    static var sky: LinearGradient {
        LinearGradient(colors: [KHERJAColor.skyTop, KHERJAColor.skyBottom],
                       startPoint: .top, endPoint: .bottom)
    }
    /// Soft-blue page tint → white (premium section backgrounds).
    static var softBlue: LinearGradient {
        LinearGradient(colors: [KHERJAColor.softBlue, .white],
                       startPoint: .top, endPoint: .bottom)
    }
    /// Success state (green only): solid green → softer green.
    static var success: LinearGradient {
        LinearGradient(colors: [.green, .green.opacity(0.75)],
                       startPoint: .topLeading, endPoint: .bottomTrailing)
    }
}

// MARK: Glass + shadow modifiers

extension View {
    /// Multi-layer soft realistic shadow for cards: a blue-tinted spot
    /// shadow (the light comes from the brand blue) over a faint black
    /// ambient shadow. Mirrors Android `softCardShadow`.
    func bubuSoftShadow(radius: CGFloat = BubuShadow.cardRadius) -> some View {
        self
            .shadow(color: .black.opacity(0.08), radius: radius, x: 0, y: 2)
            .shadow(color: KHERJAColor.royalBlue.opacity(0.10), radius: radius * 2, x: 0, y: radius)
    }

    /// Subtle Liquid Glass: translucent white (`.ultraThinMaterial`) with
    /// a faint white rim and a soft shadow. Use ONLY for small floating
    /// surfaces — chips, badges, pills, map overlays and glass cards —
    /// never for full screens or large solid cards. Text on top stays
    /// fully opaque and legible.
    func bubuGlass(corner: CGFloat = BubuRadius.card) -> some View {
        self
            .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: corner))
            .overlay(RoundedRectangle(cornerRadius: corner)
                .stroke(Color.white.opacity(0.6), lineWidth: 1))
            .bubuSoftShadow()
    }

    /// Solid page background for every screen root: the outgoing screen
    /// can never show through during transitions.
    func bubuScreenBackground() -> some View {
        self.background(KHERJAColor.lightGray)
    }

    /// Premium bottom tab bar: royal-blue accent + frosted glass bar.
    /// Apply to the `TabView` itself (PassengerTabView / DriverTabView,
    /// Phase 3). The bar stays translucent so content scrolls under it.
    func bubuTabBar() -> some View {
        self
            .tint(KHERJAColor.royalBlue)
            .toolbarBackground(.ultraThinMaterial, for: .tabBar)
            .toolbarBackground(.visible, for: .tabBar)
    }
}

// MARK: Cards

/// THE card for every list row, fare, driver, place, parcel, request,
/// earning and ticket row: white surface, 12 pt corners, 1 pt border,
/// soft blue-tinted realistic shadow, 16 pt inner padding.
/// Mirrors Android `KherjaCard`.
struct BubuCard<Content: View>: View {
    var onTap: (() -> Void)? = nil
    @ViewBuilder var content: () -> Content

    var body: some View {
        let inner = VStack(alignment: .leading, spacing: BubuSpacing.inner) { content() }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(BubuSpacing.screen)
            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                .stroke(KHERJAColor.cardBorderGray, lineWidth: 1))
            .bubuSoftShadow()
        if let onTap {
            Button(action: onTap) { inner }.buttonStyle(.plain)
        } else {
            inner
        }
    }
}

/// Liquid Glass card for floating overlays (map chips, driver ETA pill,
/// offline badge): translucent white, 16 pt corners, white rim, soft
/// shadow. Text inside stays fully opaque. Mirrors Android `KherjaGlassCard`.
struct BubuGlassCard<Content: View>: View {
    var onTap: (() -> Void)? = nil
    @ViewBuilder var content: () -> Content

    var body: some View {
        let inner = VStack(alignment: .leading, spacing: BubuSpacing.inner) { content() }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(BubuSpacing.screen)
            .bubuGlass(corner: BubuRadius.sheet)
        if let onTap {
            Button(action: onTap) { inner }.buttonStyle(.plain)
        } else {
            inner
        }
    }
}

/// Small Liquid Glass pill for floating labels over maps and hero art
/// (e.g. ETA, "Offline", price tag): translucent white, royal-blue text,
/// soft shadow. Mirrors Android `KherjaGlassPill`.
struct BubuGlassPill: View {
    var text: String

    var body: some View {
        Text(text)
            .font(BubuType.label).bold()
            .foregroundStyle(KHERJAColor.royalBlue)
            .padding(.horizontal, 12).padding(.vertical, 6)
            .background(.ultraThinMaterial, in: Capsule())
            .overlay(Capsule().stroke(Color.white.opacity(0.6), lineWidth: 1))
            .shadow(color: .black.opacity(0.08), radius: 2, x: 0, y: 1)
    }
}

// MARK: Section header / status pill / chip / avatar / list row

/// Section header: 17 pt semibold + 12 pt top / 8 pt bottom spacing.
/// Mirrors Android `KherjaSectionHeader`.
struct BubuSectionHeader: View {
    var text: String

    var body: some View {
        Text(text)
            .font(BubuType.section)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.top, 12).padding(.bottom, 8)
    }
}

/// Small status pill: tinted background + coloured text (e.g. approval
/// status, ticket status). The colour is the caller's choice: green for
/// approved / verified / success, orange for pending / under review,
/// burgundy for rejected / suspended / errors. Mirrors Android `KherjaStatusPill`.
struct BubuStatusPill: View {
    var text: String
    var color: Color

    var body: some View {
        Text(text)
            .font(BubuType.label).bold()
            .foregroundStyle(color)
            .padding(.horizontal, 8).padding(.vertical, 4)
            .background(color.opacity(0.15), in: Capsule())
    }
}

/// Selection chip (vehicle / category / size pickers): selected =
/// royal-blue tint background + royal-blue text + royal-blue border;
/// unselected = light-grey background + ink text. One line, never wrapped
/// mid-word: a squeezed chip used to render "Receipts" as "Receipt s"
/// (build #15) — rows that cannot fit all chips must scroll instead.
/// Mirrors Android `KherjaChip`.
struct BubuChip: View {
    var label: String
    var selected: Bool
    var action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 15, weight: selected ? .semibold : .regular))
                .foregroundStyle(selected ? KHERJAColor.royalBlue : KHERJAColor.ink)
                .lineLimit(1)
                .padding(.horizontal, 12).padding(.vertical, 8)
                .background(selected ? KHERJAColor.royalBlue.opacity(0.12) : KHERJAColor.lightGray,
                            in: RoundedRectangle(cornerRadius: BubuRadius.card))
                .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                    .stroke(selected ? KHERJAColor.royalBlue : .clear, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .frame(minHeight: 40)
    }
}

/// Avatar: 56 pt circle, light-blue tinted background with initials in
/// royal blue. No invented photo. Mirrors Android `KherjaAvatar`.
struct BubuAvatar: View {
    var name: String
    var size: CGFloat = 56

    private var initials: String {
        let parts = name.split(separator: " ").filter { !$0.isEmpty }.prefix(2)
        let letters = parts.compactMap { $0.first }.map { String($0).uppercased() }.joined()
        return letters.isEmpty ? "?" : letters
    }

    var body: some View {
        Text(initials)
            .font(.system(size: size * 0.32, weight: .bold))
            .foregroundStyle(KHERJAColor.royalBlue)
            .frame(width: size, height: size)
            .background(KHERJAColor.bubuFur.opacity(0.35), in: Circle())
    }
}

/// White card row, 56 pt min height: leading icon in a 40 pt light-grey
/// rounded square, title + optional subtitle, chevron trailing when
/// tappable. Replaces every "stack of blue buttons that navigates".
/// Mirrors Android `KherjaListRow`.
struct BubuListRow: View {
    var title: String
    var subtitle: String? = nil
    var systemImage: String? = nil
    var onTap: (() -> Void)? = nil

    var body: some View {
        BubuCard(onTap: onTap) {
            HStack(spacing: 12) {
                if let systemImage {
                    Image(systemName: systemImage)
                        .font(.system(size: 20))
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .frame(width: 40, height: 40)
                        .background(KHERJAColor.lightGray,
                                    in: RoundedRectangle(cornerRadius: 10))
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(.system(size: 15, weight: .semibold))
                    if let subtitle {
                        Text(subtitle).font(.system(size: 13)).foregroundStyle(.secondary)
                    }
                }
                Spacer()
                if onTap != nil {
                    Image(systemName: "chevron.right").foregroundStyle(.secondary)
                }
            }
            .frame(minHeight: 56)
        }
    }
}

// MARK: Hero art

/// The BUBU car hero — the smiling blue 3D car with BUBU driving, on the
/// soft blue sky background with the Algiers city/palm silhouette.
/// Asset `bubu_car_hero` (same art as Android's `bubu_car_hero.webp`).
/// Decorative: hidden from accessibility.
struct BubuCarHero: View {
    var body: some View {
        Image("bubu_car_hero")
            .resizable()
            .scaledToFill()
            .accessibilityHidden(true)
    }
}

/// 3D hero treatment: the car art floats on a soft sky glow (a radial
/// BUBU-blue halo fading to transparent) with a realistic ground shadow
/// under the rounded frame, so the illustration reads as a physical
/// object with depth rather than a flat picture.
/// Mirrors Android `BubuCarHeroCard`.
struct BubuCarHeroCard: View {
    var body: some View {
        ZStack {
            RadialGradient(
                colors: [KHERJAColor.bubuFur.opacity(0.35), KHERJAColor.bubuFur.opacity(0)],
                center: .center, startRadius: 20, endRadius: 220)
            BubuCarHero()
                .padding(6)
                .clipShape(RoundedRectangle(cornerRadius: 24))
                .shadow(color: .black.opacity(0.10), radius: BubuShadow.heroRadius, x: 0, y: 6)
                .shadow(color: KHERJAColor.bubuFur.opacity(0.35), radius: BubuShadow.heroRadius, x: 0, y: 6)
        }
    }
}

// MARK: Button system
//
// Exactly ONE primary action per screen. Primary = blue-gradient pill
// with pressed / loading / disabled / success states. Secondary = frosted
// glass pill, royal-blue text. Destructive = burgundy-gradient pill, only
// for genuinely destructive confirms (Sign out, Delete account, Cancel
// ride). Tertiary = no fill, royal-blue (or burgundy) text.
// NOTE (Phase 2): these components are defined here; screens keep using
// `kherjaPrimaryButton()` until Phase 3 adopts them screen by screen.

/// Primary button style — blue-gradient pill, white text, 52 pt min
/// height, soft lift; pressed = 0.98 scale + dimmed, disabled = faded.
/// Success renders the green gradient instead of blue.
struct BubuPrimaryButtonStyle: ButtonStyle {
    var isSuccess: Bool = false

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(BubuType.button)
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .frame(minHeight: BubuSpacing.buttonHeight)
            .padding(.horizontal, 24)
            .background(isSuccess ? BubuGradient.success : BubuGradient.blue, in: Capsule())
            .opacity(configuration.isPressed ? 0.88 : 1)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .shadow(color: KHERJAColor.royalBlue.opacity(0.25),
                    radius: configuration.isPressed ? 8 : 4,
                    x: 0, y: configuration.isPressed ? 4 : 2)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

/// Secondary button style — frosted glass pill (`.ultraThinMaterial` +
/// white rim), royal-blue text, 52 pt min height. For the second action
/// on a screen (Goods / Offline on Home, View trip, Retry).
struct BubuSecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(BubuType.button)
            .foregroundStyle(KHERJAColor.royalBlue)
            .frame(maxWidth: .infinity)
            .frame(minHeight: BubuSpacing.buttonHeight)
            .padding(.horizontal, 20)
            .background(.ultraThinMaterial, in: Capsule())
            .overlay(Capsule().stroke(KHERJAColor.royalBlue.opacity(0.4), lineWidth: 1.5))
            .opacity(configuration.isPressed ? 0.8 : 1)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

/// Destructive button style — burgundy-gradient pill, white text, same
/// lift as the primary. Only for genuinely destructive confirms.
struct BubuDestructiveButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(BubuType.button)
            .foregroundStyle(.white)
            .frame(maxWidth: .infinity)
            .frame(minHeight: BubuSpacing.buttonHeight)
            .padding(.horizontal, 24)
            .background(BubuGradient.burgundy, in: Capsule())
            .opacity(configuration.isPressed ? 0.88 : 1)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

/// Primary button — blue-gradient pill with pressed / loading / disabled /
/// success states. Loading shows a spinner and blocks re-taps; success
/// shows a green gradient + checkmark. Exactly ONE per screen.
struct BubuPrimaryButton: View {
    var label: String
    var action: () -> Void
    var isLoading: Bool = false
    var isSuccess: Bool = false
    var isEnabled: Bool = true

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if isLoading {
                    ProgressView().tint(.white)
                } else if isSuccess {
                    Image(systemName: "checkmark").bold()
                }
                Text(label)
            }
            .frame(maxWidth: .infinity)
        }
        .buttonStyle(BubuPrimaryButtonStyle(isSuccess: isSuccess))
        .disabled(!isEnabled || isLoading)
        .opacity(isEnabled && !isLoading ? 1 : 0.45)
    }
}

/// Secondary button — frosted glass pill, royal-blue text.
struct BubuSecondaryButton: View {
    var label: String
    var action: () -> Void
    var isEnabled: Bool = true

    var body: some View {
        Button(label, action: action)
            .buttonStyle(BubuSecondaryButtonStyle())
            .disabled(!isEnabled)
            .opacity(isEnabled ? 1 : 0.45)
    }
}

/// Destructive button — burgundy-gradient pill, white text. Only for
/// genuinely destructive confirms (Sign out, Delete account, Cancel ride).
struct BubuDestructiveButton: View {
    var label: String
    var action: () -> Void
    var isEnabled: Bool = true

    var body: some View {
        Button(label, action: action)
            .buttonStyle(BubuDestructiveButtonStyle())
            .disabled(!isEnabled)
            .opacity(isEnabled ? 1 : 0.45)
    }
}

/// Tertiary action — no fill, royal-blue text (Cancel, Mark read).
struct BubuTextButton: View {
    var label: String
    var action: () -> Void
    var isEnabled: Bool = true

    var body: some View {
        Button(label, action: action)
            .font(BubuType.button)
            .foregroundStyle(KHERJAColor.royalBlue)
            .frame(minHeight: BubuSpacing.minTouchTarget)
            .padding(.horizontal, 12)
            .disabled(!isEnabled)
            .opacity(isEnabled ? 1 : 0.45)
    }
}

/// Tertiary destructive action — no fill, burgundy text (Decline, Delete).
struct BubuDestructiveTextButton: View {
    var label: String
    var action: () -> Void
    var isEnabled: Bool = true

    var body: some View {
        Button(label, action: action)
            .font(BubuType.button)
            .foregroundStyle(KHERJAColor.burgundy)
            .frame(minHeight: BubuSpacing.minTouchTarget)
            .padding(.horizontal, 12)
            .disabled(!isEnabled)
            .opacity(isEnabled ? 1 : 0.45)
    }
}

// MARK: Loading / success / error feedback

/// Inline feedback state: loading spinner, success check (green) or
/// error mark (burgundy) + message, in a glass card. For inline form
/// feedback (not toasts — see `bubuToast` in BubuMotion.swift).
enum BubuFeedbackState {
    case loading
    case success
    case error
}

struct BubuFeedbackView: View {
    var state: BubuFeedbackState
    var message: String

    var body: some View {
        HStack(spacing: 10) {
            switch state {
            case .loading:
                ProgressView()
            case .success:
                Image(systemName: "checkmark.circle.fill")
                    .foregroundStyle(KHERJAColor.success)
            case .error:
                Image(systemName: "exclamationmark.circle.fill")
                    .foregroundStyle(KHERJAColor.error)
            }
            Text(message).font(.subheadline)
            Spacer()
        }
        .padding()
        .bubuGlass(corner: BubuRadius.card)
    }
}

// MARK: - Phase 3 additions (passenger restyle)
//
// Added in Phase 3 for the passenger restyle. Visual only: no behaviour,
// pricing, auth or data changes.

// MARK: Form card modifier

extension View {
    /// White form card: the BubuCard look as a modifier for existing
    /// VStack/HStack sections (replaces the old light-grey
    /// `.background(KHERJAColor.lightGray, in: RoundedRectangle(12))`
    /// blocks). White surface, 12 pt corners, 1 pt border, soft shadow.
    func bubuFormCard() -> some View {
        self
            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                .stroke(KHERJAColor.cardBorderGray, lineWidth: 1))
            .bubuSoftShadow()
    }
}

// MARK: Premium text field

/// Premium text field: white surface, 12 pt corners, 1 pt border.
/// Replaces `.textFieldStyle(.roundedBorder)` on restyled screens.
struct BubuTextFieldStyle: TextFieldStyle {
    func _body(configuration: TextField<Self._Label>) -> some View {
        configuration
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                .stroke(KHERJAColor.cardBorderGray, lineWidth: 1))
    }
}

// MARK: Compact buttons (inline actions inside rows/cards)

/// Compact primary style: blue-gradient pill sized to its content
/// (no maxWidth, 40 pt min height) for inline actions — Accept in an
/// offer row, Call/Message on a driver card, Add to Cart in a menu row.
struct BubuCompactPrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(.white)
            .padding(.horizontal, 16)
            .frame(minHeight: 40)
            .background(BubuGradient.blue, in: Capsule())
            .opacity(configuration.isPressed ? 0.88 : 1)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

/// Compact secondary style: frosted glass pill sized to its content,
/// royal-blue text, for inline secondary actions.
struct BubuCompactSecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(KHERJAColor.royalBlue)
            .padding(.horizontal, 16)
            .frame(minHeight: 40)
            .background(.ultraThinMaterial, in: Capsule())
            .overlay(Capsule().stroke(KHERJAColor.royalBlue.opacity(0.4), lineWidth: 1.5))
            .opacity(configuration.isPressed ? 0.8 : 1)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

/// Compact destructive style: burgundy-gradient pill sized to its content.
struct BubuCompactDestructiveButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.system(size: 14, weight: .semibold))
            .foregroundStyle(.white)
            .padding(.horizontal, 16)
            .frame(minHeight: 40)
            .background(BubuGradient.burgundy, in: Capsule())
            .opacity(configuration.isPressed ? 0.88 : 1)
            .scaleEffect(configuration.isPressed ? 0.98 : 1)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

// MARK: Rating displays (SF Symbols, never "★" glyphs)

/// One filled star icon + the numeric rating (e.g. "4.9") — for driver
/// cards, restaurant rows and profile headers.
struct BubuRatingLabel: View {
    var rating: Double

    var body: some View {
        HStack(spacing: 4) {
            Image(systemName: "star.fill")
                .font(.system(size: 13))
                .foregroundStyle(.yellow)
            Text(String(format: "%.1f", rating))
                .font(.subheadline)
        }
        .accessibilityLabel("\(String(format: "%.1f", rating)) \(L("rating.stars"))")
    }
}

/// Five star icons, filled up to `stars` — display-only (no tap),
/// for the ratings list. Interactive rating uses BubuPebbleStars.
struct BubuStarsRow: View {
    var stars: Int

    var body: some View {
        HStack(spacing: 2) {
            ForEach(1...5, id: \.self) { n in
                Image(systemName: n <= stars ? "star.fill" : "star")
                    .font(.system(size: 14))
                    .foregroundStyle(.yellow)
            }
        }
        .accessibilityLabel("\(stars) \(L("rating.stars"))")
    }
}

// MARK: 4-box OTP (board)

/// The board's 4-box OTP: four digit boxes bound to a single code string
/// (kept in sync both ways, so the existing `viewModel.otpCode` /
/// `vm.otpCode` wiring works unchanged). Digits only, auto-advance,
/// backspace moves back, paste distributes across the boxes.
struct BubuOTPBoxes: View {
    @Binding var code: String
    @State private var digits: [String] = ["", "", "", ""]
    @FocusState private var focused: Int?

    var body: some View {
        HStack(spacing: 12) {
            ForEach(0..<4, id: \.self) { i in
                TextField("", text: $digits[i])
                    .keyboardType(.numberPad)
                    .multilineTextAlignment(.center)
                    .font(.system(size: 24, weight: .bold))
                    .monospacedDigit()
                    .frame(width: 56, height: 60)
                    .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                    .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                        .stroke(focused == i ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray,
                                lineWidth: focused == i ? 2 : 1))
                    .focused($focused, equals: i)
                    .onChange(of: digits[i]) { _, newValue in
                        let filtered = newValue.filter(\.isNumber)
                        if filtered.count > 1 {
                            // Paste: spread the digits over this box onwards.
                            let chars = Array(filtered.prefix(4 - i))
                            for (offset, ch) in chars.enumerated() {
                                digits[i + offset] = String(ch)
                            }
                            focused = min(i + chars.count, 3)
                        } else {
                            digits[i] = String(filtered.prefix(1))
                            if !filtered.isEmpty {
                                if i < 3 { focused = i + 1 }
                            } else if i > 0 {
                                // Backspace on an empty box: step back.
                                focused = i - 1
                            }
                        }
                        code = digits.joined()
                    }
            }
        }
        .onAppear {
            let chars = Array(code.filter(\.isNumber).prefix(4))
            for (i, ch) in chars.enumerated() { digits[i] = String(ch) }
            if focused == nil { focused = chars.count < 4 ? chars.count : 3 }
        }
        .onChange(of: code) { _, newValue in
            // External clear (e.g. after a failed verify the caller
            // resets the code): clear the boxes too.
            if newValue.isEmpty && digits.joined() != "" {
                digits = ["", "", "", ""]
            }
        }
    }
}

// MARK: Safe asset image (parallel-asset fallback)

/// Image from an asset name that may not exist yet (the parallel assets
/// builder is still creating `bubu_searching_radar` /
/// `bubu_language_globe`): falls back to `bubu_car_hero` when the named
/// imageset is missing, so the screen never renders a blank hole.
/// Callers flag the fallback in the Phase 3 report when it fires.
struct BubuSafeImage: View {
    var name: String
    var fallback: String = "bubu_car_hero"

    var body: some View {
        Group {
            if UIImage(named: name) != nil {
                Image(name).resizable()
            } else {
                Image(fallback).resizable()
            }
        }
    }
}
