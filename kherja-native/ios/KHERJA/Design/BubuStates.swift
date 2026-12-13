import SwiftUI

// BUBU glass states, banners, dialogs, sheets — iOS twin of android ui/glass/BubuStates.kt.
// NOT VERIFIED (needs macOS).

// MARK: - Skeletons

struct BubuShimmer: ViewModifier {
    @State private var phase: CGFloat = 0

    func body(content: Content) -> some View {
        content
            .overlay(
                LinearGradient(
                    colors: [Color.white.opacity(0.35), Color.white.opacity(0.85), Color.white.opacity(0.35)],
                    startPoint: UnitPoint(x: phase - 1, y: 0.5), endPoint: UnitPoint(x: phase, y: 0.5))
                    .allowsHitTesting(false))
            .onAppear {
                guard BubuMotion.animationsEnabled else { return }
                withAnimation(.linear(duration: 1.3).repeatForever(autoreverses: false)) { phase = 2 }
            }
    }
}

extension View {
    func bubuShimmer() -> some View { modifier(BubuShimmer()) }
}

/// Loading skeleton block (use several to mimic the real layout, never a lone spinner for lists).
struct SkeletonBox: View {
    var height: CGFloat = 16
    var widthFraction: CGFloat? = nil

    var body: some View {
        RoundedRectangle(cornerRadius: BubuRadius.sm, style: .continuous)
            .fill(Color.white.opacity(0.55))
            .frame(height: height)
            .bubuShimmer()
            .clipShape(RoundedRectangle(cornerRadius: BubuRadius.sm, style: .continuous))
            .frame(maxWidth: .infinity, alignment: .leading)
            .scaleEffect(x: widthFraction ?? 1, y: 1, anchor: .leading)
            .accessibilityHidden(true)
    }
}

struct SkeletonCard: View {
    var lines: Int = 2

    var body: some View {
        GlassCard(padding: 14) {
            HStack(spacing: 12) {
                RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                    .fill(Color.white.opacity(0.55))
                    .frame(width: 44, height: 44)
                    .bubuShimmer()
                    .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
                VStack(alignment: .leading, spacing: 8) {
                    SkeletonBox(height: 14, widthFraction: 0.55)
                    ForEach(0..<max(0, lines - 1), id: \.self) { _ in
                        SkeletonBox(height: 12, widthFraction: 0.8)
                    }
                }
            }
        }
        .accessibilityLabel(L("common.loading"))
    }
}

/// A column of skeleton cards for list screens.
struct SkeletonList: View {
    var count: Int = 4

    var body: some View {
        VStack(spacing: 12) {
            ForEach(0..<count, id: \.self) { _ in SkeletonCard() }
        }
    }
}

// MARK: - Empty / error / success

private struct StateColumn: View {
    let illustration: String
    let title: String
    let message: String?
    let actionTitle: String?
    let action: (() -> Void)?
    let actionStyle: BubuButtonStyle
    var secondaryTitle: String? = nil
    var secondaryAction: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 14) {
            BubuIllustration(illustration)
                .frame(width: 150, height: 150)
            Text(title).bubuText(.heading).multilineTextAlignment(.center)
            if let message = message {
                Text(message).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
            }
            if let actionTitle = actionTitle, let action = action {
                BubuButton(actionTitle, style: actionStyle, action: action).padding(.top, 4)
            }
            if let secondaryTitle = secondaryTitle, let secondaryAction = secondaryAction {
                BubuTextButton(secondaryTitle, action: secondaryAction)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.horizontal, 28)
        .padding(.vertical, 24)
        .accessibilityElement(children: .contain)
    }
}

struct EmptyState: View {
    let title: String
    var message: String? = nil
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil
    var illustration: String = "empty_box"

    var body: some View {
        StateColumn(illustration: illustration, title: title, message: message, actionTitle: actionTitle,
                    action: action, actionStyle: .primary)
    }
}

struct ErrorState: View {
    let title: String
    var message: String? = nil
    var retryTitle: String? = nil
    var onRetry: (() -> Void)? = nil

    var body: some View {
        StateColumn(illustration: "error_cloud", title: title, message: message, actionTitle: retryTitle,
                    action: onRetry, actionStyle: .primary)
    }
}

struct SuccessState: View {
    let title: String
    var message: String? = nil
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil
    var illustration: String = "success_burst"

    var body: some View {
        StateColumn(illustration: illustration, title: title, message: message, actionTitle: actionTitle,
                    action: action, actionStyle: .primary)
    }
}

// MARK: - Notice banner

/// Thin glass strip for offline / info / warning notices (sync pending, validation…).
struct BubuNoticeBanner: View {
    let text: String
    var status: BubuStatus = .info
    var icon: String? = nil
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    private var colors: (Color, Color) {
        switch status {
        case .danger, .burgundy: return (BubuColor.lightBurgundy, BubuColor.burgundy)
        case .warning: return (BubuColor.warningSoft, BubuColor.onWarningSoft)
        case .success: return (BubuColor.successSoft, BubuColor.onSuccessSoft)
        default: return (BubuColor.lightBlue, BubuColor.onLightBlue)
        }
    }

    var body: some View {
        HStack(spacing: 10) {
            if let icon = icon { BubuIcon(icon, size: 22, tint: colors.1) }
            Text(text).bubuText(.bodySm, color: colors.1).frame(maxWidth: .infinity, alignment: .leading)
            if let actionTitle = actionTitle, let action = action {
                BubuTextButton(actionTitle, color: colors.1, action: action)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .background(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous).fill(colors.0))
        .overlay(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
            .strokeBorder(colors.1.opacity(0.25), lineWidth: 1))
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Dialog

/// Glass confirmation dialog. Attach with `.bubuDialog(isPresented:…)`.
struct BubuDialogModifier: ViewModifier {
    @Binding var isPresented: Bool
    let title: String
    let message: String?
    let icon: String?
    let confirmTitle: String
    let dismissTitle: String?
    let destructive: Bool
    let onConfirm: () -> Void

    func body(content: Content) -> some View {
        content.overlay(
            ZStack {
                if isPresented {
                    Color.black.opacity(BubuAlpha.scrim)
                        .ignoresSafeArea()
                        .onTapGesture { isPresented = false }
                        .accessibilityHidden(true)
                    GlassCard(strong: true, radius: BubuRadius.sheet, padding: 22) {
                        VStack(spacing: 12) {
                            if let icon = icon {
                                GlassIconTile(icon, size: 64, tint: destructive ? BubuColor.lightBurgundy : BubuColor.lightBlue)
                            }
                            Text(title).bubuText(.heading).multilineTextAlignment(.center)
                            if let message = message {
                                Text(message).bubuText(.body, color: BubuColor.textSecondary)
                                    .multilineTextAlignment(.center)
                            }
                            BubuButton(confirmTitle, style: destructive ? .burgundy : .primary) {
                                isPresented = false
                                onConfirm()
                            }
                            .padding(.top, 4)
                            if let dismissTitle = dismissTitle {
                                BubuButton(dismissTitle, style: .glass, height: 48) { isPresented = false }
                            }
                        }
                        .frame(maxWidth: .infinity)
                    }
                    .padding(.horizontal, 28)
                    .transition(.scale(scale: 0.94).combined(with: .opacity))
                    .accessibilityAddTraits(.isModal)
                }
            }
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.2) : nil, value: isPresented)
        )
    }
}

extension View {
    func bubuDialog(isPresented: Binding<Bool>, title: String, message: String? = nil, icon: String? = nil,
                    confirmTitle: String, dismissTitle: String? = nil, destructive: Bool = false,
                    onConfirm: @escaping () -> Void) -> some View {
        modifier(BubuDialogModifier(isPresented: isPresented, title: title, message: message, icon: icon,
                                    confirmTitle: confirmTitle, dismissTitle: dismissTitle,
                                    destructive: destructive, onConfirm: onConfirm))
    }

    /// Glass bottom sheet (system sheet, detents + drag handle + 32 pt corners).
    func bubuSheet<SheetContent: View>(isPresented: Binding<Bool>,
                                       @ViewBuilder content: @escaping () -> SheetContent) -> some View {
        self.sheet(isPresented: isPresented) {
            BubuSheetBody(content: content)
        }
    }
}

struct BubuSheetBody<SheetContent: View>: View {
    let content: () -> SheetContent

    var body: some View {
        VStack(alignment: .leading, spacing: 14) { content() }
            .padding(.horizontal, BubuSpace.screen)
            .padding(.top, 24)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
            .presentationDetents([.medium, .large])
            .presentationDragIndicator(.visible)
            .background(Color.white.opacity(0.62).ignoresSafeArea())
            .presentationCornerRadius(BubuRadius.sheet)
            // Glass sheet: thin material with a white tint (the background above).
            .presentationBackground(.ultraThinMaterial)
    }
}

/// Honest "coming soon" sheet (features with no backend, e.g. BUBU Business).
struct BubuComingSoonSheet: View {
    let title: String
    let message: String
    var illustration: String = "business_bag"
    let onClose: () -> Void

    var body: some View {
        VStack(spacing: 14) {
            BubuIllustration(illustration).frame(width: 130, height: 130)
            StatusBadge(L("common.coming_soon"), status: .info)
            Text(title).bubuText(.heading).multilineTextAlignment(.center)
            Text(message).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
            BubuButton(L("common.got_it"), action: onClose).padding(.top, 6)
        }
    }
}
