import SwiftUI

// BUBU glass components — iOS twin of android ui/glass/BubuGlass.kt (same names, same behaviour).
// Use ONLY these in screens; do not style ad hoc. NOT VERIFIED (needs macOS).

// MARK: - GlassCard

/// Frosted glass card: ultra-thin material + translucent white fill + gradient border + blue-tinted shadow.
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
    var color: Color = BubuColor.blue
    var size: CGFloat = 22

    var body: some View {
        ProgressView()
            .progressViewStyle(CircularProgressViewStyle(tint: color))
            .frame(width: size, height: size)
    }
}

/// Pill buttons from the reference: blue gradient (Next / Share Ride), burgundy (Book a Ride),
/// white glass (Go Online), burgundy-soft (Decline), ghost/text. 56 pt high, full pill.
struct BubuButton: View {
    let title: String
    var style: BubuButtonStyle
    var enabled: Bool
    var loading: Bool
    var leadingIcon: String?
    var trailingIcon: String?
    var height: CGFloat
    let action: () -> Void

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
        case .destructive: return BubuColor.burgundy
        case .ghost: return BubuColor.blue
        }
    }

    private var glow: Color {
        switch style {
        case .primary: return BubuColor.blue
        case .burgundy: return BubuColor.burgundy
        default: return BubuColor.glassShadow
        }
    }

    @ViewBuilder private var background: some View {
        switch style {
        case .primary:
            Capsule().fill(BubuGradient.primary)
        case .burgundy:
            Capsule().fill(BubuGradient.burgundy)
        case .glass:
            Capsule().fill(LinearGradient(colors: [Color.white.opacity(0.95), Color.white.opacity(0.78)],
                                          startPoint: .top, endPoint: .bottom))
                .overlay(Capsule().strokeBorder(BubuGlassStyle.border, lineWidth: 1))
        case .destructive:
            Capsule().fill(BubuColor.lightBurgundy)
                .overlay(Capsule().strokeBorder(BubuColor.burgundy.opacity(0.18), lineWidth: 1))
        case .ghost:
            Capsule().fill(Color.clear)
        }
    }

    private var hasShadow: Bool { style == .primary || style == .burgundy || style == .glass }

    var body: some View {
        Button(action: {
            if enabled && !loading { action() }
        }) {
            HStack(spacing: 10) {
                if loading {
                    BubuSpinner(color: foreground)
                } else {
                    if let leadingIcon = leadingIcon {
                        BubuIcon(leadingIcon, size: 22, tint: style == .primary || style == .burgundy ? foreground : nil)
                    }
                    Text(title)
                        .bubuText(.button, color: foreground)
                        .lineLimit(1)
                        .minimumScaleFactor(0.8)
                    if let trailingIcon = trailingIcon {
                        BubuIcon(trailingIcon, size: 20, tint: foreground, mirror: true)
                    }
                }
            }
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .background(background)
            .overlay(sheen)
            .clipShape(Capsule())
            .shadow(color: glow.opacity(hasShadow ? BubuElevation.buttonAlpha : 0),
                    radius: BubuElevation.buttonBlur / 2, x: 0, y: BubuElevation.buttonY)
            .contentShape(Capsule())
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled || loading)
        .opacity(enabled ? 1 : 0.5)
        .accessibilityLabel(title)
    }

    /// Top sheen: the 3D "lit from above" highlight on gradient buttons.
    @ViewBuilder private var sheen: some View {
        if style == .primary || style == .burgundy {
            Capsule()
                .fill(LinearGradient(colors: [Color.white.opacity(0.22), Color.clear],
                                     startPoint: .top, endPoint: .center))
                .allowsHitTesting(false)
        }
    }
}

struct BubuTextButton: View {
    let title: String
    var color: Color = BubuColor.blue
    let action: () -> Void

    init(_ title: String, color: Color = BubuColor.blue, action: @escaping () -> Void) {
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

/// Round glass icon button (bell, back, headset, call, chat).
struct GlassIconButton: View {
    let icon: String
    var size: CGFloat
    var badge: Int
    var accessibilityText: String?
    var mirror: Bool
    var tint: Color?
    let action: () -> Void

    init(_ icon: String, size: CGFloat = 44, badge: Int = 0, accessibilityText: String? = nil,
         mirror: Bool = false, tint: Color? = nil, action: @escaping () -> Void) {
        self.icon = icon
        self.size = size
        self.badge = badge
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
                        .fill(LinearGradient(colors: [Color.white.opacity(0.97), Color.white.opacity(0.80)],
                                             startPoint: .top, endPoint: .bottom))
                        .overlay(Circle().strokeBorder(BubuGlassStyle.border, lineWidth: 1))
                        .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 7, x: 0, y: 4)
                    BubuIcon(icon, size: size * 0.52, tint: tint, mirror: mirror)
                }
                .frame(width: size, height: size)
                if badge > 0 {
                    BubuBadge(count: badge).offset(x: 4, y: -4)
                }
            }
            .frame(width: max(size, 44), height: max(size, 44))
            .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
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

/// Reference search pill ("Search in BUBU…").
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
            BubuTextField(placeholder, text: $text, leadingIcon: "search", minHeight: 52)
            if let onFilter = onFilter {
                GlassIconButton("filter", size: 52, accessibilityText: placeholder, action: onFilter)
            }
        }
    }
}

/// Read-only search pill that launches a flow when tapped (home screen).
struct BubuSearchLauncher: View {
    let placeholder: String
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.input, style: .continuous)
        Button(action: action) {
            HStack(spacing: 10) {
                BubuIcon("search", size: 22)
                Text(placeholder).bubuText(.bodyLg, color: BubuColor.textTertiary)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 16)
            .frame(minHeight: 52)
            .glassSurface(shape, strong: true)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(placeholder)
    }
}

// MARK: - Tiles, badges, rows

/// Frosted rounded-square tile that holds a glyph or 3D service art.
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

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.tile, style: .continuous)
        let fill: LinearGradient
        if let tint = tint {
            fill = LinearGradient(colors: [tint.opacity(0.55), tint.opacity(0.30)], startPoint: .top, endPoint: .bottom)
        } else {
            fill = LinearGradient(colors: [Color.white.opacity(0.92), Color.white.opacity(0.55)],
                                  startPoint: .top, endPoint: .bottom)
        }
        let tile = ZStack { content }
            .frame(width: size, height: size)
            .background(shape.fill(fill))
            .background(.ultraThinMaterial, in: shape)
            .overlay(
                shape.strokeBorder(selected ? AnyShapeStyle(BubuColor.blue) : AnyShapeStyle(BubuGlassStyle.border),
                                   lineWidth: selected ? 2 : 1))
            .clipShape(shape)
            .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 9, x: 0, y: 6)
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
    var onTap: (() -> Void)? = nil

    init(_ icon: String, size: CGFloat = BubuSize.iconTile, tint: Color? = nil, onTap: (() -> Void)? = nil) {
        self.icon = icon
        self.size = size
        self.tint = tint
        self.onTap = onTap
    }

    var body: some View {
        GlassTile(size: size, tint: tint, onTap: onTap) {
            BubuIcon(icon, size: size * 0.55)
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
        case .warning: return (BubuColor.warningSoft, Color(bubuHex: 0x9A6A00))
        case .danger, .burgundy: return (BubuColor.dangerSoft, BubuColor.burgundy)
        case .info: return (BubuColor.lightBlue, BubuColor.blue)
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
                    .foregroundColor(BubuColor.blue)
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
                        Text(actionTitle).bubuText(.label, color: BubuColor.blue)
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

// MARK: - Hero & finance cards

/// "Ride Smart — You set the fare" card: sky-blue gradient, headline, burgundy CTA, 3D art on the trailing edge.
struct BubuHeroCard: View {
    let title: String
    var subtitle: String?
    var ctaTitle: String?
    var onCta: (() -> Void)?
    var illustration: String
    var height: CGFloat

    @Environment(\.layoutDirection) private var layoutDirection

    init(title: String, subtitle: String? = nil, ctaTitle: String? = nil, onCta: (() -> Void)? = nil,
         illustration: String = "photo_car_road", height: CGFloat = 168) {
        self.title = title
        self.subtitle = subtitle
        self.ctaTitle = ctaTitle
        self.onCta = onCta
        self.illustration = illustration
        self.height = height
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        let rtl = layoutDirection == .rightToLeft
        ZStack(alignment: .leading) {
            shape.fill(BubuGradient.heroCard)
            BubuIllustration(illustration, fill: true)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .clipped()
                .environment(\.layoutDirection, .leftToRight)
            LinearGradient(colors: [Color.white.opacity(0.55), Color.white.opacity(0)],
                           startPoint: rtl ? .trailing : .leading, endPoint: rtl ? .leading : .trailing)
            VStack(alignment: .leading, spacing: 10) {
                Text(title).bubuText(.heading)
                if let subtitle = subtitle {
                    Text(subtitle).bubuText(.bodySm)
                }
                if let ctaTitle = ctaTitle, let onCta = onCta {
                    BubuButton(ctaTitle, style: .burgundy, trailingIcon: "chevron_right", height: 44, action: onCta)
                        .frame(maxWidth: 190)
                }
            }
            .padding(BubuSpace.lg)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .frame(height: height)
        .clipShape(shape)
        .overlay(shape.strokeBorder(BubuGlassStyle.border, lineWidth: 1))
        .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: BubuElevation.cardBlur / 2,
                x: 0, y: BubuElevation.cardY)
    }
}

/// Blue wallet-style balance card with the white "+" button (reference "Balance 3,250 DZD").
struct BubuBalanceCard: View {
    let label: String
    let amount: String
    var actionIcon: String = "plus"
    var onAction: (() -> Void)? = nil

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        HStack {
            VStack(alignment: .leading, spacing: 4) {
                Text(label).bubuText(.bodyLg, color: Color.white.opacity(0.92))
                Text(amount).bubuText(.display, color: .white)
            }
            Spacer()
            if let onAction = onAction {
                GlassIconButton(actionIcon, size: 56, accessibilityText: label, action: onAction)
            }
        }
        .padding(20)
        .frame(maxWidth: .infinity)
        .background(shape.fill(BubuGradient.walletCard))
        .overlay(
            shape.fill(LinearGradient(colors: [Color.white.opacity(0.20), Color.clear], startPoint: .top, endPoint: .center))
                .allowsHitTesting(false))
        .clipShape(shape)
        .shadow(color: BubuColor.blue.opacity(0.30), radius: 12, x: 0, y: 8)
    }
}

/// Driver header block: navy→blue gradient sheet with a frosted card inside.
struct BubuNavyHeader<Content: View>: View {
    private let content: Content

    init(@ViewBuilder content: () -> Content) { self.content = content() }

    var body: some View {
        let shape = UnevenRoundedRectangle(bottomLeadingRadius: BubuRadius.sheet, bottomTrailingRadius: BubuRadius.sheet,
                                           style: .continuous)
        VStack(alignment: .leading, spacing: 14) { content }
            .padding(.horizontal, BubuSpace.screen)
            .padding(.vertical, BubuSpace.lg)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(BubuGradient.navyHeaderVertical))
    }
}

/// Frosted-on-navy card ("Today Earnings 3,250 DZD" + chart glyph).
struct BubuEarningsCard: View {
    let label: String
    let amount: String
    var icon: String = "analytics"

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(label).bubuText(.bodyLg, color: Color.white.opacity(0.9))
                Text(amount).bubuText(.display, color: .white)
            }
            Spacer()
            ZStack {
                RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous).fill(Color.white.opacity(0.18))
                BubuIcon(icon, size: 28, tint: .white)
            }
            .frame(width: 52, height: 52)
        }
        .padding(18)
        .background(shape.fill(Color.white.opacity(0.14)))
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
            Text(value).bubuText(.title).padding(.top, 6)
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
    var color: Color = BubuColor.blue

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
                    linePath(pts).stroke(color, style: StrokeStyle(lineWidth: 3, lineCap: .round))
                }
            }
        }
        .frame(height: height)
    }
}
