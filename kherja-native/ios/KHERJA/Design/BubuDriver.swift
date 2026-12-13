import SwiftUI

// BUBU Driver components — rebuilt from the Stitch driver frames (d18, d22, d26, d33, d49, d51, d54, d60).
// Built only from Design/ primitives and tokens. NOT VERIFIED (needs macOS): never compiled or rendered here.

// MARK: - Go Online pill

/// Stitch D18 toggle: white pill, px24 py14, 12 pt status dot + label, shadow `0 12 28 navy .28`.
struct BubuGoOnlinePill: View {
    let title: String
    let isOnline: Bool
    var loading: Bool = false
    var enabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                if loading {
                    BubuSpinner(color: BubuColor.navy, size: 16)
                } else {
                    ZStack {
                        // Online: a soft ring pings around the green dot (hidden with Reduce Motion).
                        if isOnline { BubuRipple(color: BubuColor.success, size: 12) }
                        Circle()
                            .fill(isOnline ? BubuColor.success : BubuColor.textTertiary)
                            .frame(width: 12, height: 12)
                    }
                }
                Text(title).bubuText(.bodyLg, color: BubuColor.navy)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            // White glass pill (it sits on the navy header); the green dot pings while online.
            .background(
                Capsule().fill(LinearGradient(colors: [Color.white, BubuColor.surfaceLow], startPoint: .top, endPoint: .bottom))
                    .opacity(enabled ? 1 : 0.6))
            .overlay(Capsule().strokeBorder(Color.white.opacity(0.9), lineWidth: 1))
            .shadow(color: BubuColor.shadowNavy.opacity(0.22), radius: 14, x: 0, y: 12)
            .animation(BubuMotion.animationsEnabled ? BubuMotionKit.state : nil, value: isOnline)
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled || loading)
        .accessibilityLabel(title)
    }
}

// MARK: - Quick-action tile (2x2 grid on the dashboard)

/// Stitch D18 shortcut: radius-24 card p14, 40 pt rounded-16 tinted icon, label-md title + body-sm subtitle.
struct DriverActionTile: View {
    let icon: String
    let title: String
    var subtitle: String? = nil
    var subtitleColor: Color = BubuColor.textSecondary
    var iconBackground: Color = BubuColor.lightBlue
    var iconColor: Color = BubuColor.onLightBlue
    var badge: Int = 0
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        Button(action: action) {
            HStack(spacing: 12) {
                ZStack(alignment: .topTrailing) {
                    ZStack {
                        RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous).fill(iconBackground)
                        BubuIcon(icon, size: 20, tint: iconColor)
                    }
                    .frame(width: 40, height: 40)
                    if badge > 0 {
                        BubuBadge(count: badge).offset(x: 8, y: -8)
                    }
                }
                VStack(alignment: .leading, spacing: 0) {
                    Text(title).bubuText(.labelMd).lineLimit(1)
                    if let subtitle = subtitle {
                        Text(subtitle).bubuText(.bodySm, color: subtitleColor).lineLimit(1)
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(14)
            .frame(maxWidth: .infinity)
            .background(shape.fill(Color.white.opacity(0.90)))
            .overlay(shape.strokeBorder(Color.white, lineWidth: 1))
            .shadow(color: BubuColor.navy.opacity(0.10), radius: 14, x: 0, y: 10)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Route card (pickup -> destination)

/// Stitch D22/D38 route panel: tinted rounded panel, 1 px outline-variant border, blue pickup dot + burgundy drop-off dot,
/// one line per address. The titles are read by VoiceOver only.
struct BubuRouteCard: View {
    let pickupTitle: String
    let pickup: String
    let dropoffTitle: String
    let dropoff: String
    var pickupIcon: String? = nil

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        VStack(alignment: .leading, spacing: 14) {
            HStack(spacing: 12) {
                if let pickupIcon = pickupIcon {
                    BubuIcon(pickupIcon, size: 18, tint: BubuColor.burgundy)
                } else {
                    Circle().fill(BubuColor.navy).frame(width: 12, height: 12)
                }
                Text(pickup).bubuText(.bodyLg).lineLimit(2)
                    .accessibilityLabel(pickupTitle + ": " + pickup)
                Spacer(minLength: 0)
            }
            HStack(spacing: 12) {
                Circle().fill(BubuColor.burgundy).frame(width: 12, height: 12)
                Text(dropoff).bubuText(.bodyLg).lineLimit(2)
                    .accessibilityLabel(dropoffTitle + ": " + dropoff)
                Spacer(minLength: 0)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(shape.fill(BubuColor.surfaceLow))
        .overlay(shape.strokeBorder(BubuColor.outlineVariant.opacity(0.8), lineWidth: 1))
    }
}

// MARK: - Key/value row

struct BubuKeyValueRow: View {
    let label: String
    let value: String
    var emphasized: Bool = false
    var valueColor: Color? = nil

    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(label).bubuText(.body, color: BubuColor.textSecondary)
            Spacer(minLength: 12)
            Text(value).bubuText(emphasized ? .heading : .label, color: valueColor)
                .multilineTextAlignment(.trailing)
        }
    }
}

// MARK: - Request card (ride / delivery / parcel request)

struct BubuRequestCard<Actions: View>: View {
    let icon: String
    let kindLabel: String
    let fare: String
    let pickup: String
    let dropoff: String
    var detail: String? = nil
    var distance: String? = nil
    var secondsLeft: Int? = nil
    /// Length of the offer window, for the countdown ring.
    var countdownTotal: Int = 30
    var onOpen: (() -> Void)? = nil
    private let actions: Actions

    init(icon: String, kindLabel: String, fare: String, pickup: String, dropoff: String,
         detail: String? = nil, distance: String? = nil, secondsLeft: Int? = nil,
         onOpen: (() -> Void)? = nil, @ViewBuilder actions: () -> Actions) {
        self.icon = icon
        self.kindLabel = kindLabel
        self.fare = fare
        self.pickup = pickup
        self.dropoff = dropoff
        self.detail = detail
        self.distance = distance
        self.secondsLeft = secondsLeft
        self.onOpen = onOpen
        self.actions = actions()
    }

    var body: some View {
        GlassCard(strong: true, onTap: onOpen) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    GlassIconTile(icon, size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(kindLabel).bubuText(.label)
                        if let distance = distance { Text(distance).bubuText(.caption) }
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(fare).bubuText(.price, color: BubuColor.navy)
                    }
                    if let secondsLeft = secondsLeft, secondsLeft > 0 {
                        // Countdown ring: drains as the offer window runs out.
                        ZStack {
                            Circle().stroke(BubuColor.outlineVariant, lineWidth: 4)
                            Circle()
                                .trim(from: 0, to: min(1, CGFloat(secondsLeft) / CGFloat(max(countdownTotal, 1))))
                                .stroke(secondsLeft <= 10 ? BubuColor.danger : BubuColor.navy,
                                        style: StrokeStyle(lineWidth: 4, lineCap: .round))
                                .rotationEffect(.degrees(-90))
                                .animation(BubuMotion.animationsEnabled ? .linear(duration: 1) : nil, value: secondsLeft)
                            Text("\(secondsLeft)").bubuText(.labelSm, color: BubuColor.navy)
                                .monospacedDigit()
                        }
                        .frame(width: 40, height: 40)
                        .accessibilityLabel(String(format: "%d:%02d", secondsLeft / 60, secondsLeft % 60))
                    }
                }
                BubuRouteCard(pickupTitle: L("driver.req.pickup"), pickup: pickup,
                              dropoffTitle: L("driver.req.dropoff"), dropoff: dropoff)
                if let detail = detail {
                    Text(detail).bubuText(.bodySm).lineLimit(2)
                }
                actions
            }
        }
        .bubuSheetUp()
    }
}

extension BubuRequestCard where Actions == EmptyView {
    init(icon: String, kindLabel: String, fare: String, pickup: String, dropoff: String,
         detail: String? = nil, distance: String? = nil, secondsLeft: Int? = nil,
         onOpen: (() -> Void)? = nil) {
        self.init(icon: icon, kindLabel: kindLabel, fare: fare, pickup: pickup, dropoff: dropoff,
                  detail: detail, distance: distance, secondsLeft: secondsLeft, onOpen: onOpen) {
            EmptyView()
        }
    }
}

// MARK: - Delivery PIN entry (6 digits; 4 for legacy orders) — PIN only, never a scan

/// One glass box per digit backed by one hidden numeric field. `length` = DeliveryPinPolicy.length(serverPinLength:).
/// Boxes flex to the screen width (6 x <=52 pt). `error` shows below in burgundy.
struct BubuPinEntry: View {
    @Binding var pin: String
    var length: Int = DeliveryPinPolicy.defaultLength
    var error: String? = nil
    @FocusState private var focused: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack(spacing: 10) {
            ZStack {
                HStack(spacing: length > 4 ? 8 : 12) {
                    ForEach(0..<length, id: \.self) { index in
                        let chars = Array(pin)
                        let filled = index < chars.count
                        let current = index == chars.count && focused
                        ZStack {
                            RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                .fill(BubuColor.surfaceLow)
                            RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                .strokeBorder(current ? BubuColor.navy : (error != nil ? BubuColor.danger : BubuColor.outlineVariant),
                                              lineWidth: current ? 2 : 1)
                            if filled {
                                Text(String(chars[index])).bubuText(.display)
                                    .transition(reduceMotion ? .identity
                                                : .scale(scale: BubuMotionSpec.pageInFromScale).combined(with: .opacity))
                            }
                        }
                        .frame(maxWidth: length > 4 ? 52 : 56)
                        .frame(height: 64)
                    }
                }
                .animation(reduceMotion ? nil : BubuMotionKit.state, value: pin)
                TextField("", text: $pin)
                    .keyboardType(.numberPad)
                    .textContentType(.oneTimeCode)
                    .focused($focused)
                    .opacity(0.02)
                    .frame(maxWidth: .infinity, maxHeight: 68)
                    .onChange(of: pin) { _, newValue in
                        let digits = DeliveryPinPolicy.sanitize(newValue, length: length)
                        if digits != newValue { pin = digits }
                    }
                    .accessibilityLabel(L("parcel.pin.label"))
                    .accessibilityValue(String(format: L("pin.digits_of"), pin.count, length))
            }
            .contentShape(Rectangle())
            .onTapGesture { focused = true }
            if let error = error {
                Text(error).bubuText(.bodySm, color: BubuColor.burgundy).multilineTextAlignment(.center)
            }
        }
        .onAppear { focused = true }
    }
}

// MARK: - Document row

enum BubuDocState { case missing, uploading, pending, approved, rejected }

struct BubuDocumentRow: View {
    let icon: String
    let title: String
    let state: BubuDocState
    var note: String? = nil
    var actionTitle: String? = nil
    var onAction: (() -> Void)? = nil
    var onCamera: (() -> Void)? = nil

    private var badge: (String, BubuStatus) {
        switch state {
        case .missing: return (L("driver.documents.status.missing"), .neutral)
        case .uploading: return (L("driver.documents.uploading"), .info)
        case .pending: return (L("driver.documents.status.pending"), .warning)
        case .approved: return (L("driver.documents.status.approved"), .success)
        case .rejected: return (L("driver.documents.status.rejected"), .danger)
        }
    }

    var body: some View {
        GlassCard(padding: 14) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 12) {
                    GlassIconTile(state == .rejected ? "rejected_doc" : icon, size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).bubuText(.label).lineLimit(2)
                        if let note = note { Text(note).bubuText(.bodySm, color: state == .rejected ? BubuColor.burgundy : BubuColor.textSecondary) }
                    }
                    Spacer(minLength: 6)
                    StatusBadge(badge.0, status: badge.1)
                }
                if state != .approved, let onAction = onAction {
                    HStack(spacing: 10) {
                        BubuButton(actionTitle ?? L("driver.documents.gallery"), style: .glass,
                                   enabled: state != .uploading, loading: state == .uploading,
                                   leadingIcon: "upload", height: 44, action: onAction)
                        if let onCamera = onCamera {
                            BubuButton(L("driver.documents.camera"), style: .glass, enabled: state != .uploading,
                                       leadingIcon: "camera", height: 44, action: onCamera)
                        }
                    }
                }
            }
        }
    }
}

// MARK: - Step dots for onboarding

struct BubuStepDots: View {
    let count: Int
    let index: Int

    var body: some View {
        HStack(spacing: 6) {
            ForEach(0..<count, id: \.self) { i in
                Capsule()
                    .fill(i <= index ? BubuColor.navy : BubuColor.textTertiary.opacity(0.35))
                    .frame(width: i == index ? 28 : 10, height: 6)
            }
        }
        .accessibilityHidden(true)
    }
}

// MARK: - Selectable option row (role / vehicle type / payment method)

struct BubuOptionCard: View {
    let icon: String
    let title: String
    var subtitle: String? = nil
    let selected: Bool
    var enabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 14) {
                GlassIconTile(icon, size: BubuSize.iconTile, tint: selected ? BubuColor.lightBlue : nil)
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).bubuText(.heading)
                    if let subtitle = subtitle { Text(subtitle).bubuText(.bodySm) }
                }
                Spacer(minLength: 8)
                BubuIcon("check_circle", size: 24, tint: BubuColor.navy, filled: true)
                    .opacity(selected ? 1 : 0.0)
            }
            .padding(BubuSpace.lg)
            .frame(maxWidth: .infinity)
            .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous), strong: selected)
            .overlay(
                RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                    .strokeBorder(selected ? BubuColor.navy : Color.clear, lineWidth: 2)
            )
            .opacity(enabled ? 1 : 0.5)
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled)
    }
}

// MARK: - Stitch driver building blocks

/// Deep-blue gradient card used for balances (D51 earnings, D54 commission). navyDeep -> blueDeep, radius 24, p20.
struct BubuBlueCard<Content: View>: View {
    private let content: Content
    init(@ViewBuilder content: () -> Content) { self.content = content() }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        VStack(alignment: .leading, spacing: 16) { content }
            .padding(20)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(LinearGradient(colors: [BubuColor.navyMid, BubuColor.navy],
                                                  startPoint: .topLeading, endPoint: .bottomTrailing)))
            .shadow(color: BubuColor.shadowNavy.opacity(0.25), radius: 16, x: 0, y: 12)
    }
}

/// One KPI cell on a blue card: caption over a value.
struct BubuBlueKpi: View {
    let label: String
    let value: String
    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).bubuText(.bodySm, color: Color.white.opacity(0.85)).lineLimit(1)
            BubuCountUpText(text: value, style: .bodyLg, color: .white).lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

/// Tinted inner panel with an outline-variant border (D22 passenger/fare panel, D26 history, D33 stats).
struct BubuPanel<Content: View>: View {
    var tint: Color = BubuColor.surfaceLow
    var borderColor: Color = BubuColor.outlineVariant
    private let content: Content
    init(tint: Color = BubuColor.surfaceLow, borderColor: Color = BubuColor.outlineVariant,
         @ViewBuilder content: () -> Content) {
        self.tint = tint
        self.borderColor = borderColor
        self.content = content()
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        VStack(alignment: .leading, spacing: 10) { content }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(tint))
            .overlay(shape.strokeBorder(borderColor.opacity(0.8), lineWidth: 1))
    }
}

/// Small rounded chip (countdown "18s", "620 DZD Cash", "15% Rate").
struct BubuChip: View {
    let text: String
    var background: Color = BubuColor.lightBlue
    var foreground: Color = BubuColor.onLightBlue
    var icon: String? = nil

    var body: some View {
        HStack(spacing: 4) {
            if let icon = icon { BubuIcon(icon, size: 14, tint: foreground) }
            Text(text).bubuText(.labelMd, color: foreground).lineLimit(1)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
        .background(Capsule().fill(background))
    }
}

/// Map-backed screen frame (D22/D26/D33/D38/D43/D46): full-bleed content (map) behind a white bottom sheet with 24 pt top radius.
struct BubuMapSheet<MapContent: View, Sheet: View, Overlay: View>: View {
    private let map: MapContent
    private let sheet: Sheet
    private let overlay: Overlay

    init(@ViewBuilder map: () -> MapContent, @ViewBuilder overlay: () -> Overlay, @ViewBuilder sheet: () -> Sheet) {
        self.map = map()
        self.overlay = overlay()
        self.sheet = sheet()
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            map.ignoresSafeArea()
            VStack {
                overlay
                    .padding(.horizontal, BubuSpace.screen)
                    .padding(.top, 8)
                Spacer()
            }
            let shape = UnevenRoundedRectangle(topLeadingRadius: BubuRadius.card, topTrailingRadius: BubuRadius.card,
                                               style: .continuous)
            VStack(alignment: .leading, spacing: 16) {
                Capsule().fill(BubuColor.outlineVariant).frame(width: 38, height: 5).frame(maxWidth: .infinity)
                sheet
            }
                .padding(.horizontal, BubuSpace.screen)
                .padding(.top, 14)
                .padding(.bottom, 16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    ZStack {
                        shape.fill(.ultraThinMaterial)
                        shape.fill(LinearGradient(colors: [Color.white.opacity(0.92), Color.white.opacity(0.80)],
                                                  startPoint: .top, endPoint: .bottom))
                    }
                    .ignoresSafeArea(edges: .bottom))
                .overlay(shape.strokeBorder(Color.white.opacity(0.9), lineWidth: 1).ignoresSafeArea(edges: .bottom))
                .shadow(color: BubuColor.shadowNavy.opacity(0.10), radius: 16, x: 0, y: -4)
                // Glass sheet springs up over the map.
                .bubuSheetUp()
        }
    }
}

// MARK: - Route draw + moving car (driver active trip)

/// Decorative trip progress: the route line draws in, then a navy car glides to `progress` (0...1).
/// Shows no map positions (those come from the real map above). Reduce Motion: drawn and placed at once.
struct BubuRouteDrive: View {
    var progress: CGFloat
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drawn: CGFloat = 0
    @State private var carAt: CGFloat = 0

    private func curve(in size: CGSize) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: 10, y: size.height - 10))
        p.addCurve(to: CGPoint(x: size.width - 10, y: 10),
                   control1: CGPoint(x: size.width * 0.35, y: size.height - 4),
                   control2: CGPoint(x: size.width * 0.55, y: 6))
        return p
    }

    var body: some View {
        GeometryReader { geo in
            let path = curve(in: geo.size)
            ZStack(alignment: .topLeading) {
                path.stroke(BubuColor.outlineVariant, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                path.trim(from: 0, to: drawn)
                    .stroke(BubuColor.navy, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                Circle().fill(Color.white).frame(width: 14, height: 14)
                    .overlay(Circle().strokeBorder(BubuColor.navy, lineWidth: 4))
                    .position(x: 10, y: geo.size.height - 10)
                Circle().fill(BubuColor.navy).frame(width: 16, height: 16)
                    .overlay(Circle().fill(Color.white).frame(width: 6, height: 6))
                    .position(x: geo.size.width - 10, y: 10)
                ZStack {
                    Circle().fill(BubuColor.navy)
                    BubuIcon("directions_car", size: 16, tint: .white)
                }
                .frame(width: 30, height: 30)
                .shadow(color: BubuColor.shadowNavy.opacity(0.3), radius: 6, x: 0, y: 4)
                .modifier(BubuFollowPath(path: path, t: carAt))
            }
        }
        .frame(height: 70)
        .accessibilityHidden(true)
        .onAppear { animate() }
        .onChange(of: progress) { _, _ in animate() }
    }

    private func animate() {
        let target = min(max(progress, 0), 1)
        if reduceMotion { drawn = 1; carAt = target; return }
        withAnimation(BubuMotionKit.surfaceIn) { drawn = 1 }
        withAnimation(.easeInOut(duration: 1.2).delay(0.3)) { carAt = target }
    }
}

/// Places a view at fraction `t` along `path` (animatable, so the car glides along the curve).
private struct BubuFollowPath: GeometryEffect {
    let path: Path
    var t: CGFloat
    var animatableData: CGFloat {
        get { t }
        set { t = newValue }
    }
    func effectValue(size: CGSize) -> ProjectionTransform {
        let clamped = min(max(t, 0.001), 1)
        let point = path.trimmedPath(from: 0, to: clamped).currentPoint ?? .zero
        return ProjectionTransform(CGAffineTransform(translationX: point.x - size.width / 2, y: point.y - size.height / 2))
    }
}

/// Dashed upload zone (D07-D09): 24 pt radius, dashed outline, tinted camera circle, title + hint.
struct BubuUploadZone: View {
    let title: String
    let hint: String
    var state: BubuDocState = .missing
    var accent: Color = BubuColor.navy
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        Button(action: action) {
            VStack(spacing: 8) {
                ZStack {
                    Circle().fill(BubuColor.lightBlue)
                    if state == .uploading {
                        BubuSpinner(color: accent, size: 22)
                    } else {
                        BubuIcon(state == .approved || state == .pending ? "check_circle" : "add_a_photo",
                                 size: 24, tint: BubuColor.navy)
                    }
                }
                .frame(width: 48, height: 48)
                Text(title).bubuText(.bodyLg).multilineTextAlignment(.center)
                Text(hint).bubuText(.bodySm, color: BubuColor.textSecondary).multilineTextAlignment(.center)
            }
            .padding(.vertical, 24)
            .padding(.horizontal, 16)
            .frame(maxWidth: .infinity)
            .background(shape.fill(Color.white.opacity(0.90)))
            .overlay(shape.strokeBorder(state == .rejected ? BubuColor.burgundy : accent.opacity(0.45),
                                        style: StrokeStyle(lineWidth: 1.5, dash: [6, 5])))
        }
        .buttonStyle(BubuPressStyle())
        .disabled(state == .uploading)
        .accessibilityElement(children: .combine)
    }
}

/// Amount stepper (D26): round -/+ buttons around a big number + "DZD"; quick-pick chips below.
struct BubuAmountStepper: View {
    @Binding var value: Int
    var step: Int = 50
    var minValue: Int = 0
    var currency: String = "DZD"
    var quickPicks: [Int] = []

    var body: some View {
        VStack(spacing: 16) {
            HStack {
                Button(action: { value = max(minValue, value - step) }) {
                    ZStack {
                        Circle().fill(BubuColor.lightBlue)
                        BubuIcon("remove", size: 24, tint: BubuColor.onLightBlue)
                    }
                    .frame(width: 48, height: 48)
                }
                .buttonStyle(BubuPressStyle(pressedScale: 0.96))
                .accessibilityLabel("-\(step)")
                Spacer()
                HStack(alignment: .lastTextBaseline, spacing: 6) {
                    Text("\(value)").bubuText(.displayLg).lineLimit(1).minimumScaleFactor(0.6)
                        .bubuPriceTransition(value)
                        .bubuPriceTransition(value)
                    Text(currency).bubuText(.bodyLg, color: BubuColor.textSecondary)
                }
                Spacer()
                Button(action: { value += step }) {
                    ZStack {
                        Circle().fill(BubuColor.navy)
                        BubuIcon("add", size: 24, tint: .white)
                    }
                    .frame(width: 48, height: 48)
                    .shadow(color: BubuColor.shadowNavy.opacity(0.28), radius: 8, x: 0, y: 6)
                }
                .buttonStyle(BubuPressStyle(pressedScale: 0.96))
                .accessibilityLabel("+\(step)")
            }
            if !quickPicks.isEmpty {
                HStack(spacing: 8) {
                    ForEach(quickPicks, id: \.self) { amount in
                        Button(action: { value = amount }) {
                            Text("\(amount) \(currency)").bubuText(.labelMd, color: BubuColor.onLightBlue)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 12)
                                .background(Capsule().fill(BubuColor.surfaceLow))
                        }
                        .buttonStyle(BubuPressStyle())
                    }
                }
            }
        }
    }
}
