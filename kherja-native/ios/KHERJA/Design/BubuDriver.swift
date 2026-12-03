import SwiftUI

// BUBU Driver components — iOS twin of the driver reference (design/reference/bubu-reference.png, "BUBU Driver").
// Built only from Design/ primitives and tokens. NOT VERIFIED (needs macOS): never compiled or rendered here.

// MARK: - Go Online pill

/// White glass pill with a green status dot: "Go Online" / "Go Offline" (reference dashboard).
struct BubuGoOnlinePill: View {
    let title: String
    let isOnline: Bool
    var loading: Bool = false
    var enabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                if loading {
                    BubuSpinner(color: BubuColor.navy, size: 22)
                } else {
                    Circle()
                        .fill(isOnline ? BubuColor.success : BubuColor.textTertiary)
                        .frame(width: 22, height: 22)
                        .overlay(Circle().strokeBorder(Color.white.opacity(0.8), lineWidth: 2))
                }
                Text(title).bubuText(.heading, color: BubuColor.navy)
            }
            .frame(maxWidth: .infinity)
            .frame(height: 64)
            .background(Capsule().fill(Color.white.opacity(enabled ? 0.96 : 0.6)))
            .overlay(Capsule().strokeBorder(BubuGlassStyle.border, lineWidth: 1))
            .bubuShadow()
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled || loading)
        .accessibilityLabel(title)
    }
}

// MARK: - Quick-action tile (2x2 grid on the dashboard)

struct DriverActionTile: View {
    let icon: String
    let title: String
    var badge: Int = 0
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            VStack(spacing: 10) {
                ZStack(alignment: .topTrailing) {
                    BubuIcon(icon, size: 40)
                    if badge > 0 {
                        BubuBadge(count: badge).offset(x: 12, y: -8)
                    }
                }
                Text(title).bubuText(.label, color: BubuColor.navy)
                    .multilineTextAlignment(.center).lineLimit(2)
            }
            .frame(maxWidth: .infinity, minHeight: 112)
            .padding(.vertical, 10)
            .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
        }
        .buttonStyle(BubuPressStyle())
    }
}

// MARK: - Route card (pickup -> destination)

struct BubuRouteCard: View {
    let pickupTitle: String
    let pickup: String
    let dropoffTitle: String
    let dropoff: String

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            VStack(spacing: 0) {
                Circle().fill(BubuColor.blue).frame(width: 12, height: 12)
                Rectangle().fill(BubuColor.textTertiary.opacity(0.5)).frame(width: 2, height: 34)
                Circle().fill(BubuColor.burgundy).frame(width: 12, height: 12)
            }
            .padding(.top, 4)
            VStack(alignment: .leading, spacing: 14) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(pickupTitle).bubuText(.caption)
                    Text(pickup).bubuText(.label).lineLimit(2)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(dropoffTitle).bubuText(.caption)
                    Text(dropoff).bubuText(.label).lineLimit(2)
                }
            }
            Spacer(minLength: 0)
        }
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
                        Text(fare).bubuText(.price, color: BubuColor.blue)
                        if let secondsLeft = secondsLeft, secondsLeft > 0 {
                            Text(String(format: "%d:%02d", secondsLeft / 60, secondsLeft % 60))
                                .bubuText(.caption, color: BubuColor.burgundy)
                        }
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

// MARK: - 4-digit PIN entry (PIN only — never a scan)

/// Four glass boxes backed by one hidden numeric field. `error` shows below in burgundy.
struct BubuPinEntry: View {
    @Binding var pin: String
    var length: Int = 4
    var error: String? = nil
    @FocusState private var focused: Bool

    var body: some View {
        VStack(spacing: 10) {
            ZStack {
                HStack(spacing: 12) {
                    ForEach(0..<length, id: \.self) { index in
                        let chars = Array(pin)
                        let filled = index < chars.count
                        ZStack {
                            RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                .fill(Color.white.opacity(0.9))
                            RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                .strokeBorder(index == chars.count && focused ? BubuColor.blue
                                              : BubuColor.textTertiary.opacity(0.5),
                                              lineWidth: index == chars.count && focused ? 2 : 1)
                            if filled {
                                Text(String(chars[index])).bubuText(.title)
                            }
                        }
                        .frame(width: 60, height: 68)
                    }
                }
                TextField("", text: $pin)
                    .keyboardType(.numberPad)
                    .textContentType(.oneTimeCode)
                    .focused($focused)
                    .opacity(0.02)
                    .frame(maxWidth: .infinity, maxHeight: 68)
                    .onChange(of: pin) { _, newValue in
                        let digits = String(newValue.filter { $0.isNumber }.prefix(length))
                        if digits != newValue { pin = digits }
                    }
                    .accessibilityLabel(L("parcel.pin.label"))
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
                    .fill(i <= index ? BubuColor.blue : BubuColor.textTertiary.opacity(0.35))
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
                BubuIcon(selected ? "success_circle" : "plus", size: 24, tint: selected ? BubuColor.blue : BubuColor.textTertiary)
                    .opacity(selected ? 1 : 0.0)
            }
            .padding(BubuSpace.lg)
            .frame(maxWidth: .infinity)
            .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous), strong: selected)
            .overlay(
                RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                    .strokeBorder(selected ? BubuColor.blue : Color.clear, lineWidth: 2)
            )
            .opacity(enabled ? 1 : 0.5)
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled)
    }
}
