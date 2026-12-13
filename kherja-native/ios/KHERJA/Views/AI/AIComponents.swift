import SwiftUI
import UIKit

// BUBU AI shared components (Aqua glass). Reduce Motion safe: every animation checks `accessibilityReduceMotion`.
// NOT VERIFIED: never compiled against the SDK, never rendered.

/// Deblur + fade-in once the content replaces its skeleton (Android `bubuDeblur`). No effect under Reduce Motion.
struct AIDeblurIn: ViewModifier {
    @State private var shown = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        let visible = shown || reduceMotion
        content
            .blur(radius: visible ? 0 : 8)
            .opacity(visible ? 1 : 0)
            .onAppear {
                guard !shown else { return }
                if reduceMotion { shown = true } else { withAnimation(BubuMotionKit.surfaceIn) { shown = true } }
            }
    }
}

extension View {
    func aiDeblurIn() -> some View { modifier(AIDeblurIn()) }
}

/// The BUBU AI sparkle badge.
struct AIAvatar: View {
    var size: CGFloat = 32
    var body: some View {
        ZStack {
            Circle().fill(BubuColor.navy)
            BubuIcon("auto_awesome", size: size * 0.5, tint: .white)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// Three dots that pulse in turn only when motion is allowed; otherwise they sit still.
struct AITypingDots: View {
    @State private var animating = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        HStack(spacing: 4) {
            ForEach(0..<3, id: \.self) { index in
                Circle().fill(BubuColor.textTertiary).frame(width: 7, height: 7)
                    .opacity(!reduceMotion && animating ? 1 : 0.4)
                    .animation(reduceMotion ? nil : .easeInOut(duration: 0.45).repeatForever(autoreverses: true).delay(Double(index) * 0.15),
                               value: animating)
            }
        }
        .onAppear { animating = !reduceMotion }
    }
}

/// Mic orb: ripple only while listening / speaking and only when motion is allowed.
struct AIOrb: View {
    let phase: VoicePhase
    @State private var pulse = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var active: Bool { phase == .listening || phase == .speaking }

    var body: some View {
        ZStack {
            if active && !reduceMotion {
                Circle().fill(BubuColor.aqua.opacity(0.28))
                    .frame(width: 96, height: 96)
                    .scaleEffect(pulse ? 1.3 : 0.85)
                    .opacity(pulse ? 0 : 0.9)
            }
            Circle().fill(phase == .listening ? BubuColor.burgundy : BubuColor.navy)
                .frame(width: 72, height: 72)
                .shadow(color: BubuColor.navy.opacity(0.35), radius: 10, x: 0, y: 8)
            BubuIcon(phase == .speaking ? "graphic_eq" : "mic", size: 30, tint: .white)
        }
        .frame(width: 96, height: 96)
        .onAppear {
            guard !reduceMotion else { return }
            withAnimation(.easeOut(duration: 1.2).repeatForever(autoreverses: false)) { pulse = true }
        }
    }
}

/// One honest line for a failure (never a success look). Dismissible.
struct AIFailureBanner: View {
    let failure: AIFailure
    var onDismiss: (() -> Void)? = nil
    var body: some View {
        BubuNoticeBanner(text: failure.localized, status: failure == .offline ? .warning : .danger,
                         icon: failure == .offline ? "offline" : "warning",
                         actionTitle: onDismiss == nil ? nil : L("ai.dismiss"), action: onDismiss)
    }
}

/// Server `Pending action` confirm card. Booking exists ONLY after the server answered CONFIRMED (PendingMachine).
struct AIPendingCard: View {
    let pending: PendingUi
    /// Text of the assistant message: used when the card was rebuilt from history (no summary text).
    let fallbackText: String
    let onConfirm: () -> Void
    let onChange: () -> Void
    let onCancel: () -> Void

    private var sentence: String { pending.text.isEmpty ? fallbackText : pending.text }

    var body: some View {
        GlassCard(strong: true, padding: 14) {
            VStack(alignment: .leading, spacing: 10) {
                StatusBadge(L(PendingSummary.titleKey(kind: pending.kind)), status: .info)
                Text(sentence).bubuText(.body)
                rows
                footer
            }
        }
        .accessibilityElement(children: .contain)
    }

    @ViewBuilder private var rows: some View {
        let list = PendingSummary.rows(pending.summary)
        if !list.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                ForEach(Array(list.enumerated()), id: \.offset) { _, row in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L(row.labelKey)).bubuText(.labelSm, color: BubuColor.textSecondary)
                        switch row.value {
                        case .text(let t): Text(t).bubuText(.label)
                        case .key(let k): Text(L(k)).bubuText(.label)
                        case .fareDZD(let n):
                            HStack(spacing: 8) {
                                Text(formatDZD(n)).bubuText(.label)
                                // Always flagged: it is the server estimate, never a final price.
                                StatusBadge(L("ai.fare_note"), status: .warning)
                            }
                        }
                    }
                }
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous).fill(BubuColor.lightBlue.opacity(0.55)))
        }
    }

    @ViewBuilder private var footer: some View {
        switch pending.phase {
        case .pending, .failed, .confirming, .cancelling:
            if pending.phase == .failed {
                Text(pending.failure == .offline ? L("ai.st_failed_offline") : L("ai.st_failed"))
                    .bubuText(.bodySm, color: BubuColor.burgundy)
            }
            BubuButton(L("ai.confirm"), enabled: pending.actionable, loading: pending.phase == .confirming,
                       leadingIcon: "check", action: onConfirm)
            HStack(spacing: 8) {
                BubuButton(L("ai.change"), style: .glass, enabled: pending.actionable, leadingIcon: "edit", height: 48, action: onChange)
                BubuButton(L("ai.cancel"), style: .destructive, enabled: pending.actionable,
                           loading: pending.phase == .cancelling, height: 48, action: onCancel)
            }
        case .confirmed: StatusBadge(L("ai.st_confirmed"), status: .success)
        case .cancelled: StatusBadge(L("ai.st_cancelled"), status: .neutral)
        case .expired: StatusBadge(L("ai.st_expired"), status: .warning)
        }
    }
}

/// One chat bubble. User = Aqua fill; assistant = white glass with the BUBU AI badge and a speaker button.
struct AIBubble: View {
    let msg: AIChatMsg
    var showSpeaker: Bool = false
    var onSpeak: () -> Void = {}
    var onRetry: () -> Void = {}

    var body: some View {
        HStack(alignment: .bottom, spacing: 8) {
            if !msg.fromUser { AIAvatar() }
            VStack(alignment: msg.fromUser ? .trailing : .leading, spacing: 4) {
                Text(msg.text)
                    .bubuText(.body, color: msg.fromUser ? .white : BubuColor.textPrimary)
                    .padding(.horizontal, 14).padding(.vertical, 10)
                    // Violet board BUBU AI: user = violet glass (tail bottom-trailing), assistant = white glass (tail bottom-leading).
                    .background {
                        let shape = UnevenRoundedRectangle(topLeadingRadius: 20,
                                                           bottomLeadingRadius: msg.fromUser ? 20 : 6,
                                                           bottomTrailingRadius: msg.fromUser ? 6 : 20,
                                                           topTrailingRadius: 20, style: .continuous)
                        if msg.fromUser {
                            Color.clear.bubuVioletGlass(shape, glow: false)
                        } else {
                            Color.clear.glassSurface(shape)
                        }
                    }
                if msg.fromUser && msg.send == .failed {
                    HStack(spacing: 6) {
                        BubuIcon("warning", size: 14, tint: BubuColor.burgundy)
                        Text(L("ai.not_sent")).bubuText(.labelSm, color: BubuColor.burgundy)
                        BubuTextButton(L("ai.retry"), color: BubuColor.burgundy, action: onRetry)
                    }
                }
                if !msg.fromUser && showSpeaker && msg.pending == nil {
                    Button(action: onSpeak) {
                        BubuIcon("graphic_eq", size: 18, tint: BubuColor.navy)
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(BubuPressStyle())
                    .accessibilityLabel(L("ai.speak"))
                }
            }
            if msg.fromUser == false { Spacer(minLength: 24) }
        }
        .frame(maxWidth: .infinity, alignment: msg.fromUser ? .trailing : .leading)
    }
}
