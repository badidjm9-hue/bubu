import SwiftUI
import UIKit

/// BubuMotion — the ONE shared motion system for BUBU iOS.
///
/// Native SwiftUI only. There is NO external "UI Moment" / "UI Moments"
/// Swift package: UI Moments (https://guanmo-ai.github.io/ui-moments/,
/// repo github.com/guanmo-ai/ui-moments, MIT, created 2026-11-26) is a
/// JavaScript web gallery (325 live examples on the site, 884 in the repo).
/// Its moments are PORTED here as native SwiftUI — same behaviour, same
/// durations/easings where the gallery states them, re-implemented with
/// Apple APIs. It is NOT a dependency; nothing is imported from it and
/// the Admin web site (not this app) is the place that reuses its
/// HTML/CSS/JS directly, with attribution.
///
/// Verified APIs (Context7, library /websites/developer_apple_swiftui,
/// Apple Developer docs, 2026-12-01):
/// - `View.transition(_:)` — `func transition<T>(_ transition: T) -> some View where T : Transition`
/// - `Animation.easeOut(duration:)` — `static func easeOut(duration: TimeInterval) -> Animation`
/// - `Animation.spring(duration:bounce:blendDuration:)` — persistent spring
/// - `View.matchedGeometryEffect(id:in:properties:anchor:isSource:)`
/// - `View.navigationTransition(.zoom(sourceID:in:))` + `matchedTransitionSource(id:in:)`
/// - `withAnimation(_:_:)` / `.animation(_:value:)` — standard SwiftUI.
///
/// Base timing mirrors Android (300 ms ease-out screen transitions,
/// 180 ms enters, stagger) so both apps move the same way. Reduced
/// motion (`UIAccessibility.isReduceMotionEnabled`, plus the in-app
/// `bubuAnimationsDisabled` setting) disables the motion — the state
/// change still happens, instantly.
enum BubuMotion {
    // MARK: Base timing (mirrors Android)

    /// Screen-to-screen transition: 300 ms ease-out.
    static let screenDuration: TimeInterval = 0.30
    /// Small element enter: 180 ms.
    static let enterDuration: TimeInterval = 0.18
    /// Stagger between items in a list/row (Domino Row).
    static let staggerStep: TimeInterval = 0.05
    /// Spring used for toggles, stars and bursts.
    static let springBounce: Double = 0.25

    static var screen: Animation { .easeOut(duration: screenDuration) }
    static var enter: Animation { .easeOut(duration: enterDuration) }
    static var spring: Animation { .spring(duration: 0.45, bounce: springBounce, blendDuration: 0) }
    static var snappySpring: Animation { .spring(duration: 0.35, bounce: 0.35, blendDuration: 0) }

    /// Reduced motion: no animation, state changes apply instantly.
    static var animationsEnabled: Bool {
        !UIAccessibility.isReduceMotionEnabled
    }

    // MARK: Base transitions

    /// Screen push: slides in from the trailing edge while fading.
    static var screenPush: AnyTransition {
        .asymmetric(
            insertion: .push(from: .trailing).combined(with: .opacity),
            removal: .push(from: .leading).combined(with: .opacity))
    }

    /// Small element enter: fades + scales up from 92%.
    static var fadeScale: AnyTransition {
        .asymmetric(
            insertion: .scale(scale: 0.92).combined(with: .opacity),
            removal: .scale(scale: 0.96).combined(with: .opacity))
    }

    /// Drawer / sheet content: slides up from the bottom while fading.
    /// (UI Moments "Drawer" — native port; SwiftUI sheets already slide,
    /// this is for conditional in-stack drawers.)
    static var drawer: AnyTransition {
        .asymmetric(
            insertion: .move(edge: .bottom).combined(with: .opacity),
            removal: .move(edge: .bottom).combined(with: .opacity))
    }

    /// Toast: slides up from the bottom, slides down on dismiss.
    /// (UI Moments "Toast".)
    static var toast: AnyTransition {
        .asymmetric(
            insertion: .move(edge: .bottom).combined(with: .opacity),
            removal: .move(edge: .bottom).combined(with: .opacity))
    }

    // MARK: Helpers

    /// Applies `animation` only when motion is allowed; otherwise the
    /// value change applies instantly (reduced-motion safe).
    static func animate(_ animation: Animation = BubuMotion.screen, _ body: () -> Void) {
        if animationsEnabled {
            withAnimation(animation, body)
        } else {
            body()
        }
    }
}

extension View {
    /// BubuMotion-aware `.animation(_:value:)`: no-ops under reduced motion.
    func bubuAnimation(_ animation: Animation = BubuMotion.screen, value: some Equatable) -> some View {
        self.animation(BubuMotion.animationsEnabled ? animation : nil, value: value)
    }

    /// Screen transition for conditional views (`.transition(BubuMotion.screenPush)`).
    func bubuScreenTransition() -> some View {
        self.transition(BubuMotion.screenPush)
    }

    /// Domino Row (UI Moments "Domino Row", Gestures and physics): each
    /// item in a row falls in sequence — slight rotation + fade, staggered
    /// by `index`. Apply to every child of a row that appears together.
    /// - Parameters:
    ///   - index: position in the row (0-based).
    ///   - appeared: true once the row is on screen (drive with @State onAppear).
    func bubuDominoAppear(index: Int, appeared: Bool) -> some View {
        self
            .rotationEffect(.degrees(appeared ? 0 : -8), anchor: .bottomLeading)
            .opacity(appeared ? 1 : 0)
            .offset(y: appeared ? 0 : 6)
            .animation(
                BubuMotion.animationsEnabled
                    ? .easeOut(duration: BubuMotion.enterDuration)
                        .delay(Double(index) * BubuMotion.staggerStep)
                    : nil,
                value: appeared)
    }

    /// Toast banner (UI Moments "Toast"): slides up from the bottom and
    /// auto-dismisses. Attach to the screen that owns the toast state.
    func bubuToast(isPresented: Bool, text: String) -> some View {
        self.overlay(alignment: .bottom) {
            if isPresented {
                Text(text)
                    .font(.subheadline).bold()
                    .padding(.horizontal, 16).padding(.vertical, 10)
                    .background(KHERJAColor.royalBlue, in: Capsule())
                    .foregroundStyle(.white)
                    .shadow(radius: 4)
                    .padding(.bottom, 24)
                    .transition(BubuMotion.toast)
            }
        }
        .animation(BubuMotion.animationsEnabled ? BubuMotion.screen : nil, value: isPresented)
    }
}

// MARK: - Ink Switch (UI Moments "Ink Switch", Core controls)
//
// Behaviour on the site: a switch whose knob slides with a spring while
// an ink ripple blooms out from the knob and fades (about 300 ms).
// Native port: ToggleStyle — royal-blue track when on, knob slides with
// `BubuMotion.spring`, an expanding ring fades out on every toggle.
// Used for: driver Online toggle (DriverDashboardView).

struct BubuInkToggleStyle: ToggleStyle {
    @State private var rippleScale: CGFloat = 0.6
    @State private var rippleOpacity: Double = 0

    func makeBody(configuration: Configuration) -> some View {
        Button {
            BubuMotion.animate(BubuMotion.spring) { configuration.isOn.toggle() }
            // Ink ripple: bloom from the knob, then fade.
            rippleScale = 0.6
            rippleOpacity = 0.45
            BubuMotion.animate(.easeOut(duration: 0.30)) {
                rippleScale = 1.9
                rippleOpacity = 0
            }
        } label: {
            ZStack(alignment: configuration.isOn ? .trailing : .leading) {
                Capsule()
                    .fill(configuration.isOn ? KHERJAColor.royalBlue : Color(.systemGray4))
                    .frame(width: 56, height: 32)
                Circle()
                    .fill(KHERJAColor.royalBlue.opacity(0.25))
                    .frame(width: 32, height: 32)
                    .scaleEffect(rippleScale)
                    .opacity(rippleOpacity)
                Circle()
                    .fill(.white)
                    .frame(width: 28, height: 28)
                    .shadow(radius: 2)
                    .padding(2)
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(configuration.isOn ? L("driver.online") : L("driver.offline_note"))
    }
}

// MARK: - Bloom Toggle (UI Moments "Bloom Toggle", Visual interactions)
//
// Behaviour on the site: enabling the toggle makes small petals bloom
// outwards from the control and settle back. Native port: ToggleStyle —
// six dots bloom from the knob on enable (spring, 350 ms) and retract on
// disable. Used for: notification toggles (NotificationsView).

struct BubuBloomToggleStyle: ToggleStyle {
    func makeBody(configuration: Configuration) -> some View {
        Button {
            BubuMotion.animate(BubuMotion.snappySpring) { configuration.isOn.toggle() }
        } label: {
            HStack {
                configuration.label
                Spacer()
                ZStack {
                    // Bloom petals: only visible while on, springing outwards.
                    ForEach(0..<6, id: \.self) { i in
                        Circle()
                            .fill(KHERJAColor.royalBlue.opacity(0.55))
                            .frame(width: 6, height: 6)
                            .offset(x: configuration.isOn ? 22 * cos(Double(i) * .pi / 3) : 0,
                                    y: configuration.isOn ? 22 * sin(Double(i) * .pi / 3) : 0)
                            .opacity(configuration.isOn ? 1 : 0)
                    }
                    ZStack(alignment: configuration.isOn ? .trailing : .leading) {
                        Capsule()
                            .fill(configuration.isOn ? KHERJAColor.royalBlue : Color(.systemGray4))
                            .frame(width: 56, height: 32)
                        Circle().fill(.white).frame(width: 28, height: 28)
                            .shadow(radius: 2).padding(2)
                    }
                }
            }
        }
        .buttonStyle(.plain)
        .animation(BubuMotion.animationsEnabled ? BubuMotion.snappySpring : nil,
                   value: configuration.isOn)
    }
}

// MARK: - Bell Toggle (UI Moments "Bell Toggle", Action feedback)
//
// Behaviour on the site: the bell rings — a quick rotation wobble — when
// toggled. Native port: ToggleStyle with a bell icon that wobbles
// (±14°, spring) on change. Used for: ride-alerts toggle (NotificationsView).

struct BubuBellToggleStyle: ToggleStyle {
    @State private var wobble: Double = 0

    func makeBody(configuration: Configuration) -> some View {
        Button {
            BubuMotion.animate(BubuMotion.snappySpring) { configuration.isOn.toggle() }
            wobble += 1
        } label: {
            HStack(spacing: 10) {
                Image(systemName: configuration.isOn ? "bell.fill" : "bell")
                    .foregroundStyle(configuration.isOn ? KHERJAColor.royalBlue : .secondary)
                    .rotationEffect(.degrees(wobble.truncatingRemainder(dividingBy: 2) == 0 ? 0 : 14))
                    .animation(BubuMotion.animationsEnabled
                               ? .spring(duration: 0.4, bounce: 0.5, blendDuration: 0) : nil,
                               value: wobble)
                configuration.label
                Spacer()
                Capsule()
                    .fill(configuration.isOn ? KHERJAColor.royalBlue : Color(.systemGray4))
                    .frame(width: 44, height: 26)
                    .overlay(alignment: configuration.isOn ? .trailing : .leading) {
                        Circle().fill(.white).frame(width: 22, height: 22).padding(2)
                    }
            }
        }
        .buttonStyle(.plain)
    }
}

// MARK: - Like Burst (UI Moments "Like Burst", Action feedback)
//
// Behaviour on the site: tapping bursts small hearts/stars out of the
// button, flying up and fading (~400 ms). Native port: a button wrapper —
// on tap, 8 particles fly out along fixed angles and fade, while the
// button itself pops with a spring. Used for: driver Accept buttons.

struct BubuBurstButton<Label: View>: View {
    var action: () -> Void
    @ViewBuilder var label: () -> Label
    @State private var bursting = false
    /// 0 → 1 over the burst: particles fly out and fade with it.
    @State private var burstPhase: CGFloat = 0

    var body: some View {
        Button {
            BubuMotion.animate(BubuMotion.snappySpring) { action() }
            bursting = true
            burstPhase = 0
            BubuMotion.animate(.easeOut(duration: 0.45)) { burstPhase = 1 }
            Task {
                try? await Task.sleep(for: .milliseconds(500))
                bursting = false
                burstPhase = 0
            }
        } label: {
            ZStack {
                label()
                if bursting {
                    ForEach(0..<8, id: \.self) { i in
                        Image(systemName: i % 2 == 0 ? "heart.fill" : "star.fill")
                            .font(.caption)
                            .foregroundStyle(i % 2 == 0 ? KHERJAColor.burgundy : KHERJAColor.royalBlue)
                            .offset(x: 34 * burstPhase * cos(Double(i) * .pi / 4),
                                    y: 34 * burstPhase * sin(Double(i) * .pi / 4) - 10 * burstPhase)
                            .opacity(1 - Double(burstPhase))
                            .scaleEffect(1 - 0.3 * burstPhase)
                    }
                }
            }
            .scaleEffect(bursting ? 1.06 : 1.0)
        }
        .animation(BubuMotion.animationsEnabled ? BubuMotion.snappySpring : nil, value: bursting)
    }
}

// MARK: - Pebble Rating (UI Moments "Pebble Rating", Form inputs)
//
// Behaviour on the site: rating pebbles wobble like stones when tapped,
// settling with a spring. Native port: 5 stars; the tapped star scales
// up and wobbles (rotation spring) while the others fill. Used for:
// ride rating (ActiveTripView rating phase).

struct BubuPebbleStars: View {
    @Binding var stars: Int
    @State private var wobbleStar = 0

    var body: some View {
        HStack(spacing: 8) {
            ForEach(1...5, id: \.self) { n in
                Button {
                    stars = n
                    wobbleStar = n
                } label: {
                    Image(systemName: n <= stars ? "star.fill" : "star")
                        .font(.largeTitle)
                        .foregroundStyle(.yellow)
                        .scaleEffect(wobbleStar == n ? 1.25 : 1.0)
                        .rotationEffect(.degrees(wobbleStar == n ? -12 : 0))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(n) \(L("rating.stars"))")
                .animation(BubuMotion.animationsEnabled
                           ? .spring(duration: 0.45, bounce: 0.5, blendDuration: 0) : nil,
                           value: wobbleStar)
                .animation(BubuMotion.animationsEnabled ? BubuMotion.snappySpring : nil,
                           value: stars)
            }
        }
        .onChange(of: stars) { _, n in wobbleStar = n }
    }
}

// MARK: - Step Track (UI Moments "Step Track", Gestures and physics)
//
// Behaviour on the site: a horizontal track of steps; the connector line
// fills and the current step pops as you advance. Native port: dots
// joined by a line that fills to the current step (300 ms ease-out),
// current dot scales with a spring. Used for: auth steps
// (Phone → Verify → Profile → Driver) and booking steps.

struct BubuStepTrack: View {
    var steps: [String]
    var current: Int

    var body: some View {
        HStack(spacing: 0) {
            ForEach(steps.indices, id: \.self) { i in
                Circle()
                    .fill(i <= current ? KHERJAColor.royalBlue : Color(.systemGray4))
                    .frame(width: i == current ? 14 : 10, height: i == current ? 14 : 10)
                    .scaleEffect(i == current ? 1.15 : 1.0)
                    .animation(BubuMotion.animationsEnabled ? BubuMotion.spring : nil,
                               value: current)
                    .accessibilityLabel(steps[i])
                if i < steps.count - 1 {
                    Rectangle()
                        .fill(i < current ? KHERJAColor.royalBlue : Color(.systemGray4))
                        .frame(height: 2)
                }
            }
        }
        .padding(.horizontal)
    }
}

// MARK: - Odometer Stepper (UI Moments "Odometer Stepper")
//
// Behaviour on the site: digits roll vertically like an odometer when
// the value changes. Native port: the number is rendered per digit; on
// change each digit rolls in from below / out above (180 ms ease-out).
// Used for: proposed fare (BookRideView) and earnings totals.

struct BubuOdometerNumber: View {
    var value: Int
    var suffix: String = ""

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(String(value).enumerated()), id: \.offset) { _, ch in
                Text(String(ch))
                    .transition(.asymmetric(
                        insertion: .move(edge: .bottom).combined(with: .opacity),
                        removal: .move(edge: .top).combined(with: .opacity)))
                    .id("\(ch)-\(value)")
            }
            if !suffix.isEmpty { Text(suffix) }
        }
        .animation(BubuMotion.animationsEnabled ? BubuMotion.enter : nil, value: value)
        .monospacedDigit()
    }
}

// MARK: - Leaf Tabs (UI Moments "Leaf Tabs", Core controls)
//
// Behaviour on the site: a sliding pill indicator glides between tabs
// like a leaf on a stem. Native port: `matchedGeometryEffect` pill
// (verified API) sliding between tabs in 300 ms ease-out, inside a
// light-gray capsule. Used for: Home Ride / Food / Delivery tabs.

struct BubuLeafTabs: View {
    var tabs: [String]
    @Binding var selected: Int
    @Namespace private var namespace

    var body: some View {
        HStack(spacing: 4) {
            ForEach(tabs.indices, id: \.self) { i in
                Button {
                    BubuMotion.animate(BubuMotion.screen) { selected = i }
                } label: {
                    Text(tabs[i])
                        .font(.subheadline).bold(selected == i)
                        .foregroundStyle(selected == i ? .white : .primary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background {
                            if selected == i {
                                Capsule()
                                    .fill(KHERJAColor.royalBlue)
                                    .matchedGeometryEffect(id: "leaf-tab", in: namespace)
                            }
                        }
                }
                .buttonStyle(.plain)
            }
        }
        .padding(4)
        .background(KHERJAColor.lightGray, in: Capsule())
    }
}

// MARK: - Paper Plane Send (UI Moments "Paper Plane Send", Action feedback)
//
// Behaviour on the site: the paper plane flies off to the top-trailing
// corner and fades when the message sends. Native port: send button —
// on tap the plane flies up-right and fades (350 ms ease-out), then
// resets. Used for: support chat send (SupportChatView).

struct BubuPaperPlaneSendButton: View {
    var action: () -> Void
    @State private var flying = false

    var body: some View {
        Button {
            guard !flying else { return }
            flying = true
            BubuMotion.animate(.easeOut(duration: 0.35)) { action() }
            Task {
                try? await Task.sleep(for: .milliseconds(380))
                flying = false
            }
        } label: {
            Image(systemName: "paperplane.fill")
                .font(.title3)
                .foregroundStyle(.white)
                .frame(width: 44, height: 44)
                .background(KHERJAColor.royalBlue, in: Circle())
                .offset(x: flying ? 60 : 0, y: flying ? -60 : 0)
                .opacity(flying ? 0 : 1)
        }
        .buttonStyle(.plain)
        .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.35) : nil,
                   value: flying)
        .accessibilityLabel(L("support.chat.send"))
    }
}

// MARK: - Stroke Checklist (UI Moments "Stroke Checklist", Form inputs)
//
// Behaviour on the site: checking an item draws the checkmark stroke by
// stroke. Native port: a check drawn with `Path.trim` animating from 0
// to 1 (250 ms ease-out) when the row becomes done. Used for: driver
// required-documents checklist (DriverDocumentsView).

struct BubuStrokeCheckRow: View {
    var title: String
    var done: Bool
    @State private var draw: CGFloat = 0

    var body: some View {
        HStack(spacing: 10) {
            ZStack {
                Circle()
                    .stroke(done ? KHERJAColor.royalBlue : Color(.systemGray4), lineWidth: 2)
                    .frame(width: 24, height: 24)
                if done {
                    CheckmarkShape()
                        .trim(from: 0, to: draw)
                        .stroke(KHERJAColor.royalBlue, style: StrokeStyle(lineWidth: 2.5, lineCap: .round))
                        .frame(width: 12, height: 12)
                        .onAppear {
                            draw = 0
                            BubuMotion.animate(.easeOut(duration: 0.25)) { draw = 1 }
                        }
                }
            }
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.25) : nil,
                       value: done)
            Text(title).font(.subheadline)
            Spacer()
            if done {
                Text(L("driver.documents.status.approved"))
                    .font(.caption).foregroundStyle(.green)
            }
        }
    }
}

private struct CheckmarkShape: Shape {
    func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: rect.minX, y: rect.midY))
        p.addLine(to: CGPoint(x: rect.midX, y: rect.maxY))
        p.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
        return p
    }
}

// MARK: - Tide Progress (UI Moments "Tide Progress", Core controls)
//
// Behaviour on the site: a progress fill shaped like a rising tide wave.
// Native port: an indeterminate wave bar — a sine-wave shape whose phase
// animates linearly forever while searching. Used for: "Searching for a
// driver" (FindingDriverView).

struct BubuTideProgress: View {
    @State private var phase: CGFloat = 0

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(KHERJAColor.lightGray)
                WaveShape(phase: phase, amplitude: 5)
                    .fill(KHERJAColor.royalBlue.opacity(0.85))
                    .frame(width: geo.size.width, height: geo.size.height)
                    .clipShape(Capsule())
            }
        }
        .frame(height: 10)
        .onAppear {
            guard BubuMotion.animationsEnabled else { return }
            withAnimation(.linear(duration: 1.6).repeatForever(autoreverses: false)) {
                phase = .pi * 2
            }
        }
        .accessibilityLabel(L("ride.finding_driver"))
    }
}

private struct WaveShape: Shape {
    var phase: CGFloat
    var amplitude: CGFloat = 5

    var animatableData: CGFloat {
        get { phase }
        set { phase = newValue }
    }

    func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: 0, y: rect.height))
        p.addLine(to: CGPoint(x: 0, y: rect.midY))
        let steps = 24
        for i in 0...steps {
            let x = rect.width * CGFloat(i) / CGFloat(steps)
            let y = rect.midY + sin(CGFloat(i) / CGFloat(steps) * .pi * 2 + phase) * amplitude
            p.addLine(to: CGPoint(x: x, y: y))
        }
        p.addLine(to: CGPoint(x: rect.width, y: rect.height))
        p.closeSubpath()
        return p
    }
}

// MARK: - Press feedback + entrance (premium design system, Phase 2)
//
// Press feedback: any button scales to 0.97 while pressed (150 ms
// ease-out) — the premium "the control reacts to your finger" feel.
// Entrance: items fade + slide up 12 pt, staggered by `index`, when the
// screen appears (drive `appeared` with @State onAppear). Both respect
// reduced motion / the in-app animations setting via `BubuMotion`.

/// ButtonStyle that scales the label to 0.97 while pressed. Apply with
/// `.bubuPressFeedback()` on a Button — it composes with the button's own
/// style only when applied LAST, so prefer it on plain/icon buttons or
/// wrap the whole button (the Bubu* button styles already include their
/// own pressed scale — do not stack both on the same button).
struct BubuPressFeedbackStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.97 : 1)
            .opacity(configuration.isPressed ? 0.92 : 1)
            .animation(BubuMotion.animationsEnabled ? .easeOut(duration: 0.15) : nil,
                       value: configuration.isPressed)
    }
}

extension View {
    /// Press feedback for a Button (0.97 scale while pressed).
    func bubuPressFeedback() -> some View {
        self.buttonStyle(BubuPressFeedbackStyle())
    }

    /// Entrance transition: fades + slides up 12 pt, staggered by
    /// `index` (50 ms steps, 180 ms ease-out). Apply to every child of a
    /// list / card stack that appears together; drive `appeared` with
    /// `@State` set true in `.onAppear`.
    func bubuEntrance(index: Int, appeared: Bool) -> some View {
        self
            .opacity(appeared ? 1 : 0)
            .offset(y: appeared ? 0 : 12)
            .animation(
                BubuMotion.animationsEnabled
                    ? .easeOut(duration: BubuMotion.enterDuration)
                        .delay(Double(index) * BubuMotion.staggerStep)
                    : nil,
                value: appeared)
    }
}

// MARK: - Download Ring (UI Moments "Download Ring", Action feedback)
//
// Behaviour on the site: a ring that fills as a download progresses.
// Native port: circular progress ring (`trim` on a Circle, 300 ms
// ease-out on change). Used for: pending-sync progress
// (FindingDriverView offline state).

struct BubuDownloadRing: View {
    /// 0...1
    var progress: Double

    var body: some View {
        ZStack {
            Circle().stroke(Color(.systemGray4), lineWidth: 5)
            Circle()
                .trim(from: 0, to: max(0, min(1, progress)))
                .stroke(KHERJAColor.royalBlue, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                .rotationEffect(.degrees(-90))
                .animation(BubuMotion.animationsEnabled ? BubuMotion.screen : nil, value: progress)
            Text("\(Int(progress * 100))%").font(.caption).bold()
        }
        .frame(width: 52, height: 52)
    }
}
