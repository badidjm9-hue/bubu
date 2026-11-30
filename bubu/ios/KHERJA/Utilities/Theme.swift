import SwiftUI

/// BUBU brand colours. Do not change; the BUBU logo and brand colours are fixed.
enum KHERJAColor {
    static let royalBlue = Color(hex: 0x075BFF)
    static let burgundy = Color(hex: 0x85003F)
    static let white = Color.white
    static let lightGray = Color(hex: 0xF7F8FC)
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
    func kherjaPrimaryButton() -> some View {
        self.buttonStyle(.borderedProminent)
            .tint(KHERJAColor.royalBlue)
            .controlSize(.large)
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
