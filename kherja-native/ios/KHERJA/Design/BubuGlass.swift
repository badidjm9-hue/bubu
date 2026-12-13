import SwiftUI

// BUBU glass components — iOS twin of android ui/glass/BubuGlass.kt (same names, same behaviour).
// Use ONLY these in screens; do not style ad hoc. NOT VERIFIED (needs macOS).

// MARK: - GlassCard

/// Stitch card: white @ 90 %, 1 px white border, radius 24, blue shadow `0 12 28 .12` (flat, no blur material).
struct GlassCard<Content: View>: View {
    var strong: Bool
    var radius: CGFloat
    var padding: CGFloat
    var onTap: (() -> Void)?
    private let content: Content

    init(strong: Bool = false, radius: CGFloat = BubuRadius.card, padding: CGFloat = BubuSpace.lg,
         onTap: (() -> Void)? = nil, @ViewBuilder content: () -> Content) {
        self.strong = strong
        self.radius = radius
        self.padding = padding
        self.onTap = onTap
        self.content = content()
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: radius, style: .continuous)
        let inner = VStack(alignment: .leading, spacing: 0) { content }
            .padding(padding)
            .frame(maxWidth: .infinity, alignment: .leading)
            .glassSurface(shape, strong: strong)
        if let onTap = onTap {
            Button(action: onTap) { inner }
                .buttonStyle(BubuPressStyle())
        } else {
            inner
        }
    }
}

// MARK: - Buttons

enum BubuButtonStyle { case primary, burgundy, glass, destructive, ghost }

struct BubuSpinner: View {
    var color: Color = BubuColor.navy
    var size: CGFloat = 22

    var body: some View {
        ProgressView()
            .progressViewStyle(CircularProgressViewStyle(tint: color))
            .frame(width: size, height: size)
    }
}

/// Stitch pill buttons: solid BUBU blue / burgundy (no gradient), white glass, burgundy-soft destructive, ghost.
/// Full pill, token height 52, press = scale .98.
struct BubuButton: View {
    let title: String
    var style: BubuButtonStyle
    var enabled: Bool
    var loading: Bool
    var leadingIcon: String?
    var trailingIcon: String?
    var height: CGFloat
    let action: () -> Void
    /// Double-tap guard: a second tap inside BubuActionGate.minTapInterval is ignored.
    @State private var lastTap = Date.distantPast
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    init(_ title: String, style: BubuButtonStyle = .primary, enabled: Bool = true, loading: Bool = false,
         leadingIcon: String? = nil, trailingIcon: String? = nil, height: CGFloat = BubuSize.buttonHeight,
         action: @escaping () -> Void) {
        self.title = title
        self.style = style
        self.enabled = enabled
        self.loading = loading
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.height = height
        self.action = action
    }

    private var foreground: Color {
        switch style {
        case .primary, .burgundy: return Color.white
        case .glass: return BubuColor.navy
        case .destructive: return BubuColor.onLightBurgundy
        case .ghost: return BubuColor.navy
        }
    }

    private var glow: Color {
        switch style {
        case .primary: return BubuColor.navy
        case .burgundy: return BubuColor.burgundy
        default: return BubuColor.shadowNavy
        }
    }

    @ViewBuilder private var background: some View {
        switch style {
        case .primary:
            // Navy pill with a faint top highlight (light navy design).
            Capsule().fill(LinearGradient(colors: [BubuColor.navyMid, BubuColor.navy], startPoint: .top, endPoint: .bottom))
                .overlay(Capsule().strokeBorder(LinearGradient(colors: [Color.white.opacity(0.22), Color.white.opacity(0)],
                                                               startPoint: .top, endPoint: .bottom), lineWidth: 1))
        case .burgundy:
            Capsule().fill(BubuColor.burgundy)
        case .glass:
            Capsule().fill(Color.white.opacity(0.92))
                .overlay(Capsule().strokeBorder(Color.white, lineWidth: 1))
        case .destructive:
            Capsule().fill(BubuColor.lightBurgundy)
        case .ghost:
            Capsule().fill(BubuColor.surfaceLow)
                .overlay(Capsule().strokeBorder(BubuColor.hairline, lineWidth: 1))
        }
    }

    private var hasShadow: Bool { style == .primary || style == .burgundy }

    var body: some View {
        Button(action: {
            let now = Date()
            guard enabled && !loading, now.timeIntervalSince(lastTap) >= BubuActionGate.minTapInterval else { return }
            lastTap = now
            BubuHaptics.tap()
            action()
        }) {
            HStack(spacing: 8) {
                if loading {
                    BubuSpinner(color: foreground)
                        .transition(.opacity)
                } else {
                    if let leadingIcon = leadingIcon {
                        BubuIcon(leadingIcon, size: 20, tint: foreground)
                    }
                    Text(title)
                        .bubuText(.button, color: foreground)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                    if let trailingIcon = trailingIcon {
                        BubuIcon(trailingIcon, size: 18, tint: foreground, mirror: true)
                    }
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(background)
            .clipShape(Capsule())
            .shadow(color: glow.opacity(hasShadow ? 0.28 : 0), radius: 12, x: 0, y: 10)
            .contentShape(Capsule())
            .animation(reduceMotion ? nil : BubuMotionKit.state, value: loading)
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled || loading)
        .opacity(enabled ? 1 : 0.5)
        .accessibilityLabel(title)
    }
}

struct BubuTextButton: View {
    let title: String
    var color: Color = BubuColor.navy
    let action: () -> Void

    init(_ title: String, color: Color = BubuColor.navy, action: @escaping () -> Void) {
        self.title = title
        self.color = color
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Text(title)
                .bubuText(.label, color: color)
                .multilineTextAlignment(.center)
                .padding(.horizontal, 8)
                .frame(minHeight: 44)
        }
        .buttonStyle(BubuPressStyle())
    }
}

/// Stitch `button-icon`: 44 round, white @ 85 %, white border, shadow navy .12 `0 8 20`, 20 pt glyph; optional burgundy dot.
struct GlassIconButton: View {
    let icon: String
    var size: CGFloat
    var badge: Int
    var dot: Bool
    var accessibilityText: String?
    var mirror: Bool
    var tint: Color?
    let action: () -> Void

    init(_ icon: String, size: CGFloat = 44, badge: Int = 0, dot: Bool = false, accessibilityText: String? = nil,
         mirror: Bool = false, tint: Color? = nil, action: @escaping () -> Void) {
        self.icon = icon
        self.size = size
        self.badge = badge
        self.dot = dot
        self.accessibilityText = accessibilityText
        self.mirror = mirror
        self.tint = tint
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            ZStack(alignment: .topTrailing) {
                ZStack {
                    Circle()
                        .fill(Color.white.opacity(0.85))
                        .overlay(Circle().strokeBorder(Color.white, lineWidth: 1))
                        .shadow(color: BubuColor.shadowNavy.opacity(0.12), radius: 10, x: 0, y: 8)
                    BubuIcon(icon, size: 20, tint: tint, mirror: mirror)
                }
                .frame(width: size, height: size)
                if badge > 0 {
                    BubuBadge(count: badge).offset(x: 4, y: -4)
                } else if dot {
                    Circle().fill(BubuColor.burgundy)
                        .frame(width: 10, height: 10)
                        .overlay(Circle().strokeBorder(Color.white, lineWidth: 2))
                        .padding(.top, 10).padding(.trailing, 10)
                }
            }
            .frame(width: max(size, 44), height: max(size, 44))
            .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle(pressedScale: 0.96))
        .accessibilityLabel(accessibilityText ?? icon)
    }
}

// MARK: - Inputs

struct BubuTextField: View {
    let placeholder: String
    @Binding var text: String
    var label: String?
    var leadingIcon: String?
    var error: String?
    var enabled: Bool
    var keyboard: UIKeyboardType
    var contentType: UITextContentType?
    var noAutocapitalization: Bool
    var multiline: Bool
    var minHeight: CGFloat
    var centered: Bool

    init(_ placeholder: String, text: Binding<String>, label: String? = nil, leadingIcon: String? = nil,
         error: String? = nil, enabled: Bool = true, keyboard: UIKeyboardType = .default,
         contentType: UITextContentType? = nil, noAutocapitalization: Bool = false,
         multiline: Bool = false, minHeight: CGFloat = BubuSize.inputHeight, centered: Bool = false) {
        self.placeholder = placeholder
        self._text = text
        self.label = label
        self.leadingIcon = leadingIcon
        self.error = error
        self.enabled = enabled
        self.keyboard = keyboard
        self.contentType = contentType
        self.noAutocapitalization = noAutocapitalization
        self.multiline = multiline
        self.minHeight = minHeight
        self.centered = centered
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.input, style: .continuous)
        VStack(alignment: .leading, spacing: 6) {
            if let label = label {
                Text(label)
                    .bubuText(.label, color: BubuColor.textSecondary)
                    .padding(.horizontal, 4)
            }
            HStack(spacing: 10) {
                if let leadingIcon = leadingIcon {
                    BubuIcon(leadingIcon, size: 22)
                }
                field
                    .keyboardType(keyboard)
                    .textContentType(contentType)
                    .textInputAutocapitalization(noAutocapitalization ? TextInputAutocapitalization.never : nil)
                    .autocorrectionDisabled(noAutocapitalization)
                    .disabled(!enabled)
                    .multilineTextAlignment(centered ? .center : .leading)
                    .bubuText(.bodyLg)
                    .accessibilityLabel(label ?? placeholder)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, multiline ? 12 : 0)
            .frame(minHeight: minHeight)
            .background(shape.fill(Color.white.opacity(0.78)))
            .overlay(shape.strokeBorder(error != nil ? BubuColor.burgundy : Color.white.opacity(0.9), lineWidth: 1))
            .clipShape(shape)
            .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 7, x: 0, y: 4)
            .opacity(enabled ? 1 : 0.55)
            if let error = error {
                HStack(spacing: 6) {
                    BubuIcon("error_circle", size: 16)
                    Text(error).bubuText(.caption, color: BubuColor.burgundy)
                }
                .padding(.horizontal, 4)
            }
        }
    }

    @ViewBuilder private var field: some View {
        if multiline {
            TextField("", text: $text, prompt: Text(placeholder).foregroundColor(BubuColor.textTertiary), axis: .vertical)
                .lineLimit(3...6)
        } else {
            TextField("", text: $text, prompt: Text(placeholder).foregroundColor(BubuColor.textTertiary))
        }
    }
}

/// Stitch search: full pill, h44, white @ 90 %, white border, 20 pt search glyph, optional 44 pt tune button.
struct BubuSearchBar: View {
    @Binding var text: String
    let placeholder: String
    var onFilter: (() -> Void)?

    init(text: Binding<String>, placeholder: String, onFilter: (() -> Void)? = nil) {
        self._text = text
        self.placeholder = placeholder
        self.onFilter = onFilter
    }

    var body: some View {
        HStack(spacing: 10) {
            HStack(spacing: 10) {
                BubuIcon("search", size: 20, tint: BubuColor.textSecondary)
                TextField("", text: $text, prompt: Text(placeholder).foregroundColor(BubuColor.textSecondary))
                    .bubuText(.body)
                    .accessibilityLabel(placeholder)
            }
            .padding(.horizontal, 16)
            .frame(height: 44)
            .background(Capsule().fill(Color.white.opacity(0.90)))
            .overlay(Capsule().strokeBorder(Color.white, lineWidth: 1))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 12, x: 0, y: 8)
            if let onFilter = onFilter {
                GlassIconButton("tune", size: 44, accessibilityText: placeholder, action: onFilter)
            }
        }
    }
}

/// Read-only search pill that launches a flow when tapped (home screen), with the optional 44 pt tune button.
struct BubuSearchLauncher: View {
    let placeholder: String
    var onFilter: (() -> Void)? = nil
    let action: () -> Void

    var body: some View {
        HStack(spacing: 10) {
            Button(action: action) {
                HStack(spacing: 10) {
                    BubuIcon("search", size: 20, tint: BubuColor.textSecondary)
                    Text(placeholder).bubuText(.body, color: BubuColor.textSecondary).lineLimit(1)
                    Spacer(minLength: 0)
                }
                .padding(.horizontal, 16)
                .frame(height: 44)
                .background(Capsule().fill(Color.white.opacity(0.90)))
                .overlay(Capsule().strokeBorder(Color.white, lineWidth: 1))
                .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 12, x: 0, y: 8)
                .contentShape(Capsule())
            }
            .buttonStyle(BubuPressStyle())
            .accessibilityLabel(placeholder)
            if let onFilter = onFilter {
                GlassIconButton("tune", size: 44, accessibilityText: placeholder, action: onFilter)
            }
        }
    }
}

// MARK: - Tiles, badges, rows

/// Icon tiles are ~15 % smaller than the token size (light navy design).
enum BubuTileMetrics {
    static let scale: CGFloat = 0.85
}

/// Soft glass tile: white-to-grey radial fill with a soft top highlight (no strong gloss); selected = navy with a white glyph.
struct GlassTile<Content: View>: View {
    var size: CGFloat
    var tint: Color?
    var selected: Bool
    var onTap: (() -> Void)?
    private let content: Content

    init(size: CGFloat = BubuSize.iconTile, tint: Color? = nil, selected: Bool = false,
         onTap: (() -> Void)? = nil, @ViewBuilder content: () -> Content) {
        self.size = size
        self.tint = tint
        self.selected = selected
        self.onTap = onTap
        self.content = content()
    }

    private var tileFill: RadialGradient {
        let colors: [Color]
        if selected {
            colors = [BubuColor.navyMid, BubuColor.navy, BubuColor.navyDeep]
        } else if let tint = tint {
            colors = [tint.opacity(0.70), tint.opacity(0.50), tint.opacity(0.35)]
        } else {
            colors = [Color.white, BubuColor.surfaceLow, BubuColor.surfaceHigh]
        }
        return RadialGradient(colors: colors, center: UnitPoint(x: 0.3, y: 0.2),
                              startRadius: 0, endRadius: size * BubuTileMetrics.scale * 1.1)
    }

    var body: some View {
        let side = size * BubuTileMetrics.scale
        let shape = RoundedRectangle(cornerRadius: min(BubuRadius.tile, side / 2), style: .continuous)
        let fill = tileFill
        let tile = ZStack { content }
            .frame(width: side, height: side)
            .background(shape.fill(fill))
            // Soft top highlight (a small fading ellipse), not a full gloss.
            .overlay(alignment: .top) {
                Ellipse()
                    .fill(LinearGradient(colors: [Color.white.opacity(selected ? 0.22 : 0.85), Color.white.opacity(0)],
                                         startPoint: .top, endPoint: .bottom))
                    .frame(width: side * 0.48, height: side * 0.26)
                    .padding(.top, side * 0.09)
                    .allowsHitTesting(false)
            }
            .overlay(shape.strokeBorder(Color.white.opacity(selected ? 0.15 : 0.9), lineWidth: 1))
            .clipShape(shape)
            .shadow(color: BubuColor.shadowNavy.opacity(selected ? 0.22 : 0.10), radius: 5, x: 0, y: 3)
        if let onTap = onTap {
            Button(action: onTap) { tile }.buttonStyle(BubuPressStyle())
        } else {
            tile
        }
    }
}

struct GlassIconTile: View {
    let icon: String
    var size: CGFloat = BubuSize.iconTile
    var tint: Color? = nil
    var selected: Bool = false
    var onTap: (() -> Void)? = nil

    init(_ icon: String, size: CGFloat = BubuSize.iconTile, tint: Color? = nil, selected: Bool = false,
         onTap: (() -> Void)? = nil) {
        self.icon = icon
        self.size = size
        self.tint = tint
        self.selected = selected
        self.onTap = onTap
    }

    var body: some View {
        if let asset = Bubu3D.name(for: icon) {
            // Night theme: the 3D glass icon IS the tile (no second glass frame behind it).
            if let onTap {
                Button(action: onTap) { Bubu3DImage(asset: asset, size: size) }.buttonStyle(.plain)
            } else {
                Bubu3DImage(asset: asset, size: size)
            }
        } else {
            GlassTile(size: size, tint: tint, selected: selected, onTap: onTap) {
                BubuIcon(icon, size: size * BubuTileMetrics.scale * 0.48, tint: selected ? Color.white : BubuColor.navy)
            }
        }
    }
}

/// Service shortcut (Rides / Delivery / Parcels / Business): photoreal tile art clipped by a rounded
/// rectangle (scaledToFill, like the reference) with a caption below.
struct ServiceTile: View {
    let label: String
    let illustration: String
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.tile, style: .continuous)
        Button(action: action) {
            VStack(spacing: 8) {
                BubuIllustration(illustration, fill: true)
                    .frame(maxWidth: .infinity)
                    .frame(height: 72)
                    .clipped()
                    .clipShape(shape)
                    .overlay(shape.strokeBorder(BubuGlassStyle.border, lineWidth: 1))
                    .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 9, x: 0, y: 6)
                Text(label)
                    .bubuText(.label)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(label)
    }
}

enum BubuStatus { case success, warning, danger, info, neutral, burgundy }

struct StatusBadge: View {
    let text: String
    let status: BubuStatus

    init(_ text: String, status: BubuStatus) {
        self.text = text
        self.status = status
    }

    private var colors: (Color, Color) {
        switch status {
        case .success: return (BubuColor.successSoft, BubuColor.success)
        case .warning: return (BubuColor.warningSoft, BubuColor.onWarningSoft)
        case .danger, .burgundy: return (BubuColor.dangerSoft, BubuColor.burgundy)
        case .info: return (BubuColor.lightBlue, BubuColor.navy)
        case .neutral: return (Color.white.opacity(0.8), BubuColor.textSecondary)
        }
    }

    var body: some View {
        Text(text)
            .bubuText(.status, color: colors.1)
            .lineLimit(1)
            .padding(.horizontal, 12)
            .padding(.vertical, 5)
            .background(Capsule().fill(colors.0))
    }
}

/// Burgundy counter dot used on bells / nav items.
struct BubuBadge: View {
    let count: Int

    var body: some View {
        Text(count > 99 ? "99+" : "\(count)")
            .font(BubuFont.font(size: 10, weight: 700, arabic: false))
            .foregroundColor(.white)
            .padding(.horizontal, 4)
            .frame(minWidth: 18, minHeight: 18)
            .background(Capsule().fill(BubuColor.burgundy))
            .overlay(Capsule().strokeBorder(Color.white, lineWidth: 1.5))
            .accessibilityHidden(true)
    }
}

/// Round avatar with the blue ring of the reference (initials fallback).
struct BubuAvatar: View {
    let name: String
    var size: CGFloat = BubuSize.avatar
    var imageName: String? = nil

    private var initials: String {
        let parts = name.split(separator: " ").prefix(2)
        let letters = parts.compactMap { $0.first }.map { String($0).uppercased() }.joined()
        return letters.isEmpty ? "B" : letters
    }

    var body: some View {
        ZStack {
            Circle().fill(BubuColor.lightBlue)
            if let imageName = imageName {
                BubuIllustration(imageName, fill: true).clipShape(Circle())
            } else {
                Text(initials)
                    .font(BubuFont.font(size: size * 0.36, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.navy)
            }
        }
        .frame(width: size - 6, height: size - 6)
        .padding(3)
        .background(Circle().fill(BubuGradient.primary))
        .frame(width: size, height: size)
        .accessibilityLabel(name)
    }
}

struct SectionHeader: View {
    let title: String
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    init(_ title: String, actionTitle: String? = nil, action: (() -> Void)? = nil) {
        self.title = title
        self.actionTitle = actionTitle
        self.action = action
    }

    var body: some View {
        HStack {
            Text(title).bubuText(.section)
            Spacer()
            if let actionTitle = actionTitle, let action = action {
                Button(action: action) {
                    HStack(spacing: 2) {
                        Text(actionTitle).bubuText(.label, color: BubuColor.navy)
                        BubuIcon("chevron_right", size: 14, tint: BubuColor.burgundy, mirror: true)
                    }
                    .frame(minHeight: 44)
                }
                .buttonStyle(BubuPressStyle())
            }
        }
    }
}

/// Reference transaction / list row: glass tile icon, title + subtitle, trailing amount pill or chevron.
struct GlassListRow<Trailing: View>: View {
    let title: String
    var subtitle: String?
    var icon: String?
    var showChevron: Bool
    var onTap: (() -> Void)?
    private let trailing: Trailing

    init(title: String, subtitle: String? = nil, icon: String? = nil, showChevron: Bool = false,
         onTap: (() -> Void)? = nil, @ViewBuilder trailing: () -> Trailing) {
        self.title = title
        self.subtitle = subtitle
        self.icon = icon
        self.showChevron = showChevron
        self.onTap = onTap
        self.trailing = trailing()
    }

    var body: some View {
        GlassCard(padding: 12, onTap: onTap) {
            HStack(spacing: 12) {
                if let icon = icon {
                    GlassIconTile(icon, size: BubuSize.iconTileSm)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).bubuText(.label).lineLimit(1)
                    if let subtitle = subtitle {
                        Text(subtitle).bubuText(.bodySm).lineLimit(2)
                    }
                }
                Spacer(minLength: 8)
                trailing
                if showChevron {
                    BubuIcon("chevron_right", size: 18, mirror: true)
                }
            }
        }
    }
}

extension GlassListRow where Trailing == EmptyView {
    init(title: String, subtitle: String? = nil, icon: String? = nil, showChevron: Bool = false,
         onTap: (() -> Void)? = nil) {
        self.init(title: title, subtitle: subtitle, icon: icon, showChevron: showChevron, onTap: onTap) {
            EmptyView()
        }
    }
}

/// "-850 DZD" burgundy / "+2,000 DZD" green capsule.
struct AmountPill: View {
    let text: String
    let positive: Bool

    var body: some View {
        Text(text)
            .bubuText(.priceSm, color: positive ? BubuColor.success : BubuColor.burgundy)
            .padding(.horizontal, 14)
            .padding(.vertical, 9)
            .background(Capsule().fill(Color.white.opacity(0.92)))
            .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 5, x: 0, y: 3)
    }
}

// MARK: - Home components (lifted 1:1 from the Stitch P13 frame; twin of Android BubuStitch.kt)

/// "Ask BUBU AI" entry: radius-24 card, 40 pt blue circle with sparkle, title + caption, light-blue "Open ->" chip.
struct BubuAiEntryCard: View {
    let title: String
    let caption: String
    let openTitle: String
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        Button(action: action) {
            HStack(spacing: 12) {
                ZStack {
                    Circle().fill(BubuColor.navy)
                    BubuIcon("auto_awesome", size: 20, tint: .white)
                }
                .frame(width: 40, height: 40)
                .shadow(color: BubuColor.navy.opacity(0.40), radius: 9, x: 0, y: 8)
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).bubuText(.label)
                    Text(caption).bubuText(.bodySm, color: BubuColor.textSecondary).lineLimit(2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                HStack(spacing: 4) {
                    Text(openTitle).bubuText(.labelSm, color: BubuColor.onLightBlue)
                    BubuIcon("arrow_forward", size: 14, tint: BubuColor.onLightBlue, mirror: true)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(Capsule().fill(BubuColor.lightBlue))
            }
            .padding(14)
            .background(shape.fill(Color.white.opacity(0.90)))
            .overlay(shape.strokeBorder(Color.white, lineWidth: 1))
            .shadow(color: BubuColor.navy.opacity(0.14), radius: 14, x: 0, y: 12)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel(title)
    }
}

/// Core service shortcut: radius-20 card p10, 48 pt rounded-16 art, label-md caption (grid of 4, gap 12).
struct BubuServiceShortcut: View {
    let label: String
    let art: String
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous)
        Button(action: action) {
            VStack(spacing: 8) {
                BubuIllustration(art, fill: true)
                    .frame(width: 48, height: 48)
                    .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
                Text(label).bubuText(.labelMd).lineLimit(1).minimumScaleFactor(0.8)
            }
            .padding(10)
            .frame(maxWidth: .infinity)
            .background(shape.fill(Color.white.opacity(0.85)))
            .overlay(shape.strokeBorder(Color.white, lineWidth: 1))
            .shadow(color: BubuColor.navy.opacity(0.10), radius: 12, x: 0, y: 10)
        }
        .buttonStyle(BubuPressStyle(pressedScale: 0.96))
        .accessibilityLabel(label)
    }
}

/// Popular-service card: radius-24 p14, 96 pt art, label title, body-sm caption, tinted price + 28 pt "+" circle.
struct BubuServiceCard: View {
    let title: String
    let caption: String
    let price: String
    let art: String
    var accent: Color = BubuColor.navy
    var accentSoft: Color = BubuColor.lightBlue
    var onAccentSoft: Color = BubuColor.onLightBlue
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        Button(action: action) {
            VStack(alignment: .leading, spacing: 0) {
                BubuIllustration(art, fill: true)
                    .frame(maxWidth: .infinity)
                    .frame(height: 96)
                    .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
                Text(title).bubuText(.label).lineLimit(1).padding(.top, 12)
                Text(caption).bubuText(.bodySm, color: BubuColor.textSecondary).lineLimit(1)
                HStack {
                    Text(price).bubuText(.labelMd, color: accent).lineLimit(1)
                    Spacer(minLength: 4)
                    ZStack {
                        Circle().fill(accentSoft)
                        BubuIcon("add", size: 16, tint: onAccentSoft)
                    }
                    .frame(width: 28, height: 28)
                }
                .padding(.top, 8)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(Color.white.opacity(0.90)))
            .overlay(shape.strokeBorder(Color.white, lineWidth: 1))
            .shadow(color: BubuColor.navy.opacity(0.12), radius: 14, x: 0, y: 12)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Hero & finance cards

/// Stitch hero card: radius 24, p20, white @ 85 %, shadow `0 16 36 blue .16`; headline + body + burgundy pill CTA on the
/// leading 7/12, art (112 pt, radius 20) on the trailing 5/12. `height` is accepted for source compatibility only.
struct BubuHeroCard: View {
    let title: String
    var subtitle: String?
    var ctaTitle: String?
    var onCta: (() -> Void)?
    var illustration: String
    var height: CGFloat

    init(title: String, subtitle: String? = nil, ctaTitle: String? = nil, onCta: (() -> Void)? = nil,
         illustration: String = "photo_car_road", height: CGFloat = 112) {
        self.title = title
        self.subtitle = subtitle
        self.ctaTitle = ctaTitle
        self.onCta = onCta
        self.illustration = illustration
        self.height = height
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).bubuText(.heading)
                    if let subtitle = subtitle {
                        Text(subtitle).bubuText(.bodyLg, color: BubuColor.textSecondary)
                    }
                }
                if let ctaTitle = ctaTitle, let onCta = onCta {
                    Button(action: onCta) {
                        HStack(spacing: 6) {
                            Text(ctaTitle).bubuText(.labelMd, color: .white).lineLimit(1)
                            BubuIcon("arrow_forward", size: 16, tint: .white, mirror: true)
                        }
                        .padding(.horizontal, 16)
                        .padding(.vertical, 10)
                        .background(Capsule().fill(BubuColor.burgundy))
                        .shadow(color: BubuColor.burgundy.opacity(0.35), radius: 12, x: 0, y: 10)
                    }
                    .buttonStyle(BubuPressStyle())
                    .accessibilityLabel(ctaTitle)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            BubuIllustration(illustration, fill: true)
                .frame(width: 128, height: 112)
                .clipShape(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous))
                .shadow(color: BubuColor.shadowNavy.opacity(0.12), radius: 10, x: 0, y: 8)
                .environment(\.layoutDirection, .leftToRight)
        }
        .padding(20)
        .background(shape.fill(Color.white.opacity(0.85)))
        .overlay(shape.strokeBorder(Color.white, lineWidth: 1))
        .shadow(color: BubuColor.navy.opacity(0.16), radius: 18, x: 0, y: 16)
    }
}

/// Blue balance-style card (P55 wallet header). Solid BUBU blue, white "+" action.
struct BubuBalanceCard: View {
    let label: String
    let amount: String
    var actionIcon: String = "add"
    var onAction: (() -> Void)? = nil

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text(label).bubuText(.body, color: Color.white.opacity(0.90))
                BubuCountUpText(text: amount, style: .display, color: .white)
            }
            Spacer()
            if let onAction = onAction {
                GlassIconButton(actionIcon, size: 44, accessibilityText: label, action: onAction)
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity)
        .background(shape.fill(BubuColor.navy))
        .shadow(color: BubuColor.shadowNavy.opacity(0.30), radius: 14, x: 0, y: 12)
    }
}

/// Driver home header block (Stitch D18): diagonal navyDeep -> blueDeep -> BUBU blue, rounded bottom 24, blue glow.
struct BubuNavyHeader<Content: View>: View {
    private let content: Content

    init(@ViewBuilder content: () -> Content) { self.content = content() }

    var body: some View {
        let shape = UnevenRoundedRectangle(bottomLeadingRadius: BubuRadius.card, bottomTrailingRadius: BubuRadius.card,
                                           style: .continuous)
        VStack(alignment: .leading, spacing: 20) { content }
            .padding(.horizontal, BubuSpace.screen)
            .padding(.top, 24)
            .padding(.bottom, 32)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                shape.fill(LinearGradient(colors: [BubuColor.navyDeep, BubuColor.navy, BubuColor.navyMid],
                                          startPoint: .topLeading, endPoint: .bottomTrailing))
                    .ignoresSafeArea(edges: .top))
            .shadow(color: BubuColor.shadowNavy.opacity(0.28), radius: 20, x: 0, y: 18)
    }
}

/// Frosted-on-blue earnings card: navyDeep @ 35 %, white @ 25 % border, "Today's earnings" + chart tile + 3 KPIs.
struct BubuEarningsCard: View {
    let label: String
    let amount: String
    var icon: String = "bar_chart"
    var kpis: [(String, String)] = []

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        VStack(alignment: .leading, spacing: 16) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(label).bubuText(.bodySm, color: Color.white.opacity(0.9))
                    BubuCountUpText(text: amount, style: .displayLg, color: .white).lineLimit(1).minimumScaleFactor(0.6)
                }
                Spacer()
                ZStack {
                    RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous).fill(Color.white.opacity(0.20))
                    BubuIcon(icon, size: 22, tint: .white)
                }
                .frame(width: 40, height: 40)
            }
            if !kpis.isEmpty {
                Rectangle().fill(Color.white.opacity(0.20)).frame(height: 1)
                HStack(alignment: .top, spacing: 8) {
                    ForEach(Array(kpis.enumerated()), id: \.offset) { _, kpi in
                        VStack(alignment: .leading, spacing: 0) {
                            Text(kpi.0).bubuText(.bodySm, color: Color.white.opacity(0.9)).lineLimit(1)
                            BubuCountUpText(text: kpi.1, style: .label, color: .white).lineLimit(1).minimumScaleFactor(0.7)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                }
            }
        }
        .padding(20)
        .background(shape.fill(BubuColor.navyDeep.opacity(0.35)))
        .overlay(shape.strokeBorder(Color.white.opacity(0.25), lineWidth: 1))
    }
}

/// KPI card: label, big number, green/burgundy delta.
struct BubuStatCard: View {
    let label: String
    let value: String
    var delta: String? = nil
    var positive: Bool = true
    var icon: String? = nil

    var body: some View {
        GlassCard(padding: 16) {
            HStack {
                Text(label).bubuText(.label).lineLimit(1)
                Spacer()
                if let icon = icon { BubuIcon(icon, size: 22) }
            }
            BubuCountUpText(text: value, style: .title).padding(.top, 6)
            if let delta = delta {
                HStack(spacing: 4) {
                    BubuIcon(positive ? "trend_up" : "trend_down", size: 16)
                    Text(delta).bubuText(.label, color: positive ? BubuColor.success : BubuColor.burgundy)
                }
                .padding(.top, 4)
            }
        }
    }
}

/// Smooth area line chart. Values are drawn left → right.
struct BubuLineChart: View {
    let values: [Double]
    var height: CGFloat = 140
    var color: Color = BubuColor.navy
    @State private var drawn = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private func points(in size: CGSize) -> [CGPoint] {
        guard values.count >= 2 else { return [] }
        let maxV = max(values.max() ?? 1, 1)
        let minV = values.min() ?? 0
        let range = max(maxV - minV, 1)
        let stepX = size.width / CGFloat(values.count - 1)
        return values.enumerated().map { index, value in
            let normalized = CGFloat((value - minV) / range)
            return CGPoint(x: CGFloat(index) * stepX,
                           y: size.height - normalized * size.height * 0.82 - size.height * 0.08)
        }
    }

    private func linePath(_ pts: [CGPoint]) -> Path {
        var path = Path()
        guard let first = pts.first else { return path }
        path.move(to: first)
        for i in 1..<pts.count {
            let p0 = pts[i - 1]
            let p1 = pts[i]
            let mx = (p0.x + p1.x) / 2
            path.addCurve(to: p1, control1: CGPoint(x: mx, y: p0.y), control2: CGPoint(x: mx, y: p1.y))
        }
        return path
    }

    var body: some View {
        GeometryReader { geo in
            let pts = points(in: geo.size)
            ZStack {
                ForEach(0..<4, id: \.self) { g in
                    Path { p in
                        let y = geo.size.height * CGFloat(g) / 3
                        p.move(to: CGPoint(x: 0, y: y))
                        p.addLine(to: CGPoint(x: geo.size.width, y: y))
                    }
                    .stroke(BubuColor.textTertiary.opacity(0.18), lineWidth: 1)
                }
                if pts.count >= 2 {
                    Path { p in
                        p.addPath(linePath(pts))
                        p.addLine(to: CGPoint(x: geo.size.width, y: geo.size.height))
                        p.addLine(to: CGPoint(x: 0, y: geo.size.height))
                        p.closeSubpath()
                    }
                    .fill(LinearGradient(colors: [color.opacity(0.30), color.opacity(0.02)], startPoint: .top, endPoint: .bottom))
                    linePath(pts).trim(from: 0, to: drawn ? 1 : 0)
                        .stroke(color, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                }
            }
        }
        .frame(height: height)
        // The line draws in left → right (route draw); Reduce Motion: shown at once.
        .onAppear {
            if reduceMotion { drawn = true } else { withAnimation(BubuMotionKit.surfaceIn.delay(0.1)) { drawn = true } }
        }
    }
}
