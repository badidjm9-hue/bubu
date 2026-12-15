import SwiftUI
import UIKit

// BUBU motion layer — purple stage motion (design/MOTION_STAGE.md, tokens in Design/BubuStage.swift BubuStageMotion).
// Some legacy numbers still come from Utilities/BubuMotionSpec.swift (generated). Every modifier reads
// @Environment(\.accessibilityReduceMotion): with Reduce Motion entrances become a 150 ms crossfade and
// looping animations (float / pulse / radar / breathe) do not run. NOT VERIFIED (needs macOS).

enum BubuMotionKit {
    static func seconds(_ ms: Double) -> Double { ms / 1000 }

    static var state: Animation { .easeOut(duration: seconds(BubuMotionSpec.stateDurationMs)) }
    static var surfaceIn: Animation { BubuMotionSpec.surfaceEnterEasing(duration: seconds(BubuMotionSpec.surfaceEnterDurationMs)) }
    static var surfaceOut: Animation { BubuMotionSpec.surfaceExitEasing(duration: seconds(BubuMotionSpec.surfaceExitDurationMs)) }
    static var pageIn: Animation {
        BubuMotionSpec.pageInEasing(duration: seconds(BubuMotionSpec.pageInDurationMs))
            .delay(seconds(BubuMotionSpec.pageInDelayMs))
    }
    static var header: Animation {
        BubuMotionSpec.headerEasing(duration: seconds(BubuMotionSpec.headerDurationMs))
            .delay(seconds(BubuMotionSpec.headerDelayMs))
    }
    /// Stage stagger: 60 ms between blocks, at most 6 blocks.
    static let boardStaggerMs: Double = 60

    /// Screen entrance block: rise 16 pt + fade, 360 ms, ease.stage, 60 ms apart (capped at 6 blocks).
    static func enter(index: Int) -> Animation { BubuStageMotion.entrance(index) }
    /// spring.sheet (response 0.5, damping 0.82).
    static var sheetUp: Animation { BubuStageMotion.sheet }
    /// Sheets rise from below the fold.
    static let sheetRise: CGFloat = 260
    static var footer: Animation {
        BubuMotionSpec.footerEasing(duration: seconds(BubuMotionSpec.footerDurationMs))
            .delay(seconds(BubuMotionSpec.footerDelayMs))
    }
    /// spring.pop (badges, success marks, pins).
    static var popIn: Animation { BubuStageMotion.pop.delay(0.08) }
    /// dur.press 120 ms.
    static var press: Animation { BubuStageMotion.press }
    static var ripple: Animation { BubuMotionSpec.rippleEasing(duration: seconds(BubuMotionSpec.rippleDurationMs)) }

    /// Insert = slide in from the top with spring.pop, remove = collapse + fade 260 ms (requests, offers, messages).
    static var listItem: AnyTransition {
        .asymmetric(
            insertion: .move(edge: .top).combined(with: .opacity).animation(BubuStageMotion.pop),
            removal: .opacity.combined(with: .scale(scale: 0.96, anchor: .top)).animation(BubuStageMotion.exit(0.26)))
    }

    /// In-stack sheet: slides up from the bottom (sheetUp), leaves with surface-out.
    static var sheet: AnyTransition {
        .asymmetric(
            insertion: .move(edge: .bottom).combined(with: .opacity).animation(sheetUp),
            removal: .move(edge: .bottom).combined(with: .opacity).animation(surfaceOut))
    }
}

// MARK: - Haptics

/// Success / error / impact feedback. Haptics are not motion, so they also play with Reduce Motion
/// (the system silences them when the user disables System Haptics).
enum BubuHaptics {
    static func tap() { UIImpactFeedbackGenerator(style: .light).impactOccurred() }
    static func impact() { UIImpactFeedbackGenerator(style: .medium).impactOccurred() }
    static func success() {
        UIImpactFeedbackGenerator(style: .rigid).impactOccurred(intensity: 0.7)
        UINotificationFeedbackGenerator().notificationOccurred(.success)
    }
    static func error() {
        UIImpactFeedbackGenerator(style: .heavy).impactOccurred()
        UINotificationFeedbackGenerator().notificationOccurred(.error)
    }
    static func warning() { UINotificationFeedbackGenerator().notificationOccurred(.warning) }
}

// MARK: - Entrance modifiers

private struct BubuAppearModifier: ViewModifier {
    enum Kind { case page, header, enter(Int), sheetUp, footer, popIn }
    let kind: Kind
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown = false

    private var animation: Animation {
        switch kind {
        case .page: return BubuStageMotion.stage(0.36)
        case .header: return BubuStageMotion.stage(0.36)
        case .enter(let i): return BubuMotionKit.enter(index: i)
        case .sheetUp: return BubuMotionKit.sheetUp
        case .footer: return BubuStageMotion.entrance(3)
        case .popIn: return BubuMotionKit.popIn
        }
    }

    private var fromOffset: CGFloat {
        switch kind {
        case .header: return -10
        case .enter, .footer: return BubuStageMotion.rise
        case .sheetUp: return BubuMotionKit.sheetRise
        case .page, .popIn: return 0
        }
    }

    private var fromScale: CGFloat {
        switch kind {
        case .popIn: return 0.86
        default: return 1
        }
    }

    func body(content: Content) -> some View {
        // Reduce Motion: no rise / scale, only a 150 ms crossfade.
        let moved = !shown && !reduceMotion
        content
            .opacity(shown ? 1 : 0)
            .offset(y: moved ? fromOffset : 0)
            .scaleEffect(moved ? fromScale : 1)
            .onAppear {
                guard !shown else { return }
                withAnimation(reduceMotion ? BubuStageMotion.reducedFade : animation) { shown = true }
            }
    }
}

extension View {
    /// Screen content fade + 0.992 scale (pageIn).
    func bubuPageIn() -> some View { modifier(BubuAppearModifier(kind: .page)) }
    /// Top bar / header slides down 10 pt (header).
    func bubuHeaderIn() -> some View { modifier(BubuAppearModifier(kind: .header)) }
    /// Staggered list/card entrance (enter, 60 ms stagger).
    func bubuEnter(_ index: Int) -> some View { modifier(BubuAppearModifier(kind: .enter(index))) }
    /// Bottom sheet / card rising 28 pt (sheetUp).
    func bubuSheetUp() -> some View { modifier(BubuAppearModifier(kind: .sheetUp)) }
    /// Footer CTA rising after the content (footer).
    func bubuFooterIn() -> some View { modifier(BubuAppearModifier(kind: .footer)) }
    /// Badge / success mark popping in (popIn).
    func bubuPopIn() -> some View { modifier(BubuAppearModifier(kind: .popIn)) }

    /// Price changes roll digit by digit (iOS 17 numericText). Reduce Motion: plain swap.
    func bubuPriceTransition(_ value: Int) -> some View { modifier(BubuPriceTransition(value: Double(value))) }

    /// Animates insert/remove of a keyed list (offers, requests, relayed envelopes).
    func bubuListAnimation<V: Equatable>(value: V) -> some View { modifier(BubuListAnimation(value: value)) }
}

private struct BubuPriceTransition: ViewModifier {
    let value: Double
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func body(content: Content) -> some View {
        content
            .contentTransition(reduceMotion ? .identity : .numericText(value: value))
            .animation(reduceMotion ? nil : BubuMotionKit.state, value: value)
    }
}

private struct BubuListAnimation<V: Equatable>: ViewModifier {
    let value: V
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    func body(content: Content) -> some View {
        content.animation(reduceMotion ? nil : BubuMotionKit.surfaceIn, value: value)
    }
}

// MARK: - Loops (float / pulse / breathe / radar)

struct BubuLoopModifier: ViewModifier {
    enum Kind { case float, pulseSoft, aiBreathe, radar }
    let kind: Kind
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var phase = false

    private var periodSeconds: Double {
        switch kind {
        case .float: return BubuMotionKit.seconds(BubuMotionSpec.floatPeriodMs)
        case .pulseSoft: return BubuMotionKit.seconds(BubuMotionSpec.pulseSoftPeriodMs)
        case .aiBreathe: return BubuMotionKit.seconds(BubuMotionSpec.aiBreathePeriodMs)
        case .radar: return BubuMotionKit.seconds(BubuMotionSpec.radarPeriodMs)
        }
    }

    func body(content: Content) -> some View {
        let active = phase && !reduceMotion
        let scale: CGFloat
        switch kind {
        case .float: scale = 1
        case .pulseSoft: scale = active ? BubuMotionSpec.pulseSoftScale : 1
        case .aiBreathe: scale = active ? BubuMotionSpec.aiBreatheScale : 1
        case .radar: scale = active ? BubuMotionSpec.radarScale : 1
        }
        return content
            .offset(y: kind == .float && active ? BubuMotionSpec.floatAmplitudeY : 0)
            .scaleEffect(scale)
            .onAppear {
                guard !reduceMotion else { return }
                // Half period each way, autoreverse = one full period per cycle.
                withAnimation(.easeInOut(duration: periodSeconds / 2).repeatForever(autoreverses: true)) { phase = true }
            }
    }
}

extension View {
    func bubuLoop(_ kind: BubuLoopModifier.Kind) -> some View { modifier(BubuLoopModifier(kind: kind)) }
}

/// Expanding ring (tap ripple / radar ping / splash aquaRipple). Hidden with Reduce Motion.
struct BubuRipple: View {
    var color: Color = BubuColor.aqua
    var size: CGFloat = BubuMotionSpec.rippleSizeDp
    var repeats: Bool = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var expanded = false

    var body: some View {
        Circle()
            .fill(color.opacity(BubuMotionSpec.rippleColorAlpha))
            .frame(width: size, height: size)
            .scaleEffect(expanded ? BubuMotionSpec.rippleToScale : 1)
            .opacity(reduceMotion ? 0 : (expanded ? 0 : BubuMotionSpec.rippleFromOpacity))
            .onAppear {
                guard !reduceMotion else { return }
                let base = BubuMotionKit.ripple
                withAnimation(repeats ? base.delay(0.2).repeatForever(autoreverses: false) : base) { expanded = true }
            }
            .accessibilityHidden(true)
    }
}

// MARK: - Async button guard

/// Tracks an in-flight async action so a button shows its spinner and ignores double taps until it finishes.
@MainActor
final class BubuActionGate: ObservableObject {
    @Published private(set) var running = false
    private var lastTap = Date.distantPast
    /// Minimum gap between two accepted taps even for sync actions (double-tap guard).
    nonisolated static let minTapInterval: TimeInterval = BubuMotionSpec.pressDurationMs * 2 / 1000

    func run(_ work: @escaping @MainActor () async -> Void) {
        let now = Date()
        guard !running, now.timeIntervalSince(lastTap) >= Self.minTapInterval else { return }
        lastTap = now
        running = true
        Task { @MainActor in
            await work()
            running = false
        }
    }
}

/// BubuButton bound to an async action: loading-in-button + double-tap guard + success/error haptic.
/// `action` returns true on success, false on failure (drives the haptic).
struct BubuAsyncButton: View {
    let title: String
    var style: BubuButtonStyle = .primary
    var enabled: Bool = true
    var leadingIcon: String? = nil
    var trailingIcon: String? = nil
    var height: CGFloat = BubuSize.buttonHeight
    let action: @MainActor () async -> Bool
    @StateObject private var gate = BubuActionGate()

    init(_ title: String, style: BubuButtonStyle = .primary, enabled: Bool = true, leadingIcon: String? = nil,
         trailingIcon: String? = nil, height: CGFloat = BubuSize.buttonHeight,
         action: @escaping @MainActor () async -> Bool) {
        self.title = title
        self.style = style
        self.enabled = enabled
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.height = height
        self.action = action
    }

    var body: some View {
        BubuButton(title, style: style, enabled: enabled, loading: gate.running, leadingIcon: leadingIcon,
                   trailingIcon: trailingIcon, height: height) {
            gate.run {
                let ok = await action()
                if ok { BubuHaptics.success() } else { BubuHaptics.error() }
            }
        }
    }
}

// MARK: - Count-up numbers

/// Animated number for earnings / fares (MOTION_STAGE "Numbers"): the first number inside `text` counts up from 0
/// over 600 ms (ease-out, rolling digits via numericText, tabular digits so nothing jumps) and the exact original
/// string is shown at the end. Reduce Motion: the final text is shown at once. Text with no digits is shown as is.
struct BubuCountUpText: View {
    let text: String
    var style: BubuTextStyle = .title
    var color: Color? = nil
    /// Overrides the style's size (stage display numbers: 28-52 pt) keeping its weight and family.
    var fontSize: CGFloat? = nil
    @Environment(\.locale) private var locale
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown: Int? = nil

    /// Range of the first digit run (spaces, dots, commas and narrow spaces allowed between digits).
    private var numberRange: Range<String.Index>? {
        text.range(of: "[0-9](?:[0-9 \u{00A0}\u{202F},.]*[0-9])?", options: .regularExpression)
    }

    private var target: Int {
        guard let r = numberRange else { return 0 }
        let digits = text[r].filter { $0.isNumber }
        return Int(String(digits.prefix(12))) ?? 0
    }

    private var display: String {
        guard let value = shown, let r = numberRange else { return text }
        return text.replacingCharacters(in: r, with: String(value))
    }

    var body: some View {
        let digits = Text(display).monospacedDigit()
        Group {
            if let size = fontSize {
                digits
                    .font(BubuFont.font(size: size, weight: style.spec.weight, arabic: BubuFont.isArabic(locale),
                                        family: style.spec.family))
                    .foregroundColor(color ?? style.defaultColor)
            } else {
                digits.bubuText(style, color: color)
            }
        }
            .contentTransition(reduceMotion ? .identity : .numericText(value: Double(shown ?? target)))
            .accessibilityLabel(text)
            .task(id: text) { await run() }
    }

    private func run() async {
        let goal = target
        guard !reduceMotion, goal > 0 else { shown = nil; return }
        let steps = 15
        for i in 0...steps {
            if Task.isCancelled { return }
            let p = Double(i) / Double(steps)
            shown = Int((Double(goal) * (1 - pow(1 - p, 3))).rounded())
            try? await Task.sleep(for: .milliseconds(40))
        }
        shown = nil
    }
}
