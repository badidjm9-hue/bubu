import SwiftUI

/// BUBU animated splash / intro, shown once on cold start (see RootView).
///
/// Sequence (glass-crack intro, ~4.5 s, then the static splash waits for
/// the user — no auto-advance):
///   1. White screen; the official BUBU logo (`BUBULogo`) fades and
///      scales in, then holds briefly with a slight pulse.
///   2. The blue car (`bubu_car_hero`) approaches from the leading side
///      and the blue motorcycle (`bubu_moto_courier`) from the trailing
///      side, accelerating smoothly (ease-in, ~2 s) toward the center.
///      The engine loop starts when the vehicles begin moving.
///   3. Controlled impact at the center: one horn blast, a small
///      bounce/jolt on both vehicles, a brief white flash, a subtle
///      camera shake, and a glass crack drawn with vector paths
///      (no image asset) fading in from the impact point.
///   4. Crossfade to the static splash screen (design board, row 1
///      screen 1): light sky + the blue car (BUBU driving) + "BuBu"
///      wordmark + "Your smart companion" + Get Started. The intro
///      lands here and waits — tap / Get Started goes to the app.
///
/// The previous video phase was removed: the intro no longer plays a
/// clip (the old video file stays in the repo/bundle, unused, and
/// the video player view is left in place, unused). With Reduce Motion
/// on, only the static splash screen is shown briefly (1 s): no
/// animation, no sound.
struct SplashIntroView: View {
    var onFinished: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private enum Phase { case intro, welcome }

    @State private var phase: Phase = .intro
    @State private var finished = false

    // MARK: - Intro animation state

    /// Logo fade/scale-in, then a slight pulse while it holds.
    @State private var logoOpacity: Double = 0
    @State private var logoScale: CGFloat = 0.85
    @State private var logoPulse: CGFloat = 1

    /// Vehicle approach: far off-screen at rest start, easing in to
    /// their meeting positions either side of the center.
    @State private var carOffset: CGFloat = -1200
    @State private var motoOffset: CGFloat = 1200

    /// Impact jolt: set to a spike at impact, then springs back to 0 so
    /// both vehicles bounce apart slightly and settle.
    @State private var jolt: CGFloat = 0

    /// White flash at impact, and the vector glass crack fading in.
    @State private var flashOpacity: Double = 0
    @State private var crackOpacity: Double = 0

    /// Camera shake: small decaying offsets applied to the whole scene.
    @State private var shakeOffset: CGSize = .zero

    /// Rest positions either side of the center (impact point).
    private static let carRestOffset: CGFloat = -78
    private static let motoRestOffset: CGFloat = 78

    /// Timeline (nanoseconds). Logo in 0.8 s, hold 0.7 s, approach
    /// 2.0 s, impact + settle 1.0 s — ~4.5 s total before landing.
    private static let logoInNanoseconds: UInt64 = 800_000_000
    private static let logoHoldNanoseconds: UInt64 = 700_000_000
    private static let approachNanoseconds: UInt64 = 2_000_000_000
    private static let impactSettleNanoseconds: UInt64 = 1_000_000_000

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            if reduceMotion || phase == .welcome {
                welcomeView
                    .transition(.opacity)
            } else {
                introView
                    .transition(.opacity)
            }
        }
        .statusBar(hidden: true)
        .onTapGesture { finish() }
        .task {
            if reduceMotion {
                // Reduced motion: static splash only, briefly — no
                // animation, no engine sound.
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                finish()
            } else {
                await runIntro()
            }
        }
    }

    // MARK: - Static splash (welcome)

    /// The static splash (board): light sky, blue car, BuBu wordmark,
    /// tagline, Get Started. Unchanged content — the intro lands here
    /// and waits for the user.
    private var welcomeView: some View {
        ZStack {
            BubuGradient.sky
                .ignoresSafeArea()
            VStack(spacing: 12) {
                Spacer()
                BubuCarHeroCard()
                    .frame(maxWidth: 340)
                    .accessibilityLabel("BUBU")
                Text("BuBu")
                    .font(.system(size: 48, weight: .bold))
                    .foregroundStyle(KHERJAColor.royalBlue)
                Text(L("splash.tagline"))
                    .font(.headline)
                    .foregroundStyle(.secondary)
                Spacer()
                BubuPrimaryButton(label: L("onboarding.get_started")) { finish() }
                    .padding(.horizontal, 24)
                    .padding(.bottom, 32)
            }
        }
    }

    // MARK: - Glass-crack intro

    private var introView: some View {
        GeometryReader { geo in
            ZStack {
                Color.white.ignoresSafeArea()

                VStack(spacing: 0) {
                    Spacer()
                        .frame(height: geo.size.height * 0.16)

                    // Official logo only — fades/scales in, then pulses.
                    Image("BUBULogo")
                        .resizable()
                        .scaledToFit()
                        .frame(width: 180)
                        .opacity(logoOpacity)
                        .scaleEffect(logoScale * logoPulse)
                        .accessibilityLabel("BUBU")

                    Spacer()

                    // Vehicles converge on the center (impact point).
                    ZStack {
                        Image("bubu_car_hero")
                            .resizable()
                            .scaledToFit()
                            .frame(width: 190)
                            .offset(x: carOffset - jolt)
                            .accessibilityHidden(true)
                        Image("bubu_moto_courier")
                            .resizable()
                            .scaledToFit()
                            .frame(width: 150)
                            .offset(x: motoOffset + jolt, y: 10)
                            .accessibilityHidden(true)

                        // Vector glass crack, centered on the impact
                        // point (the middle of the vehicle row).
                        GlassCrackView()
                            .frame(width: 260, height: 260)
                            .opacity(crackOpacity)
                    }
                    .frame(height: 170)

                    Spacer()
                        .frame(height: geo.size.height * 0.20)
                }

                // Brief white flash at impact.
                Color.white
                    .opacity(flashOpacity)
                    .ignoresSafeArea()
            }
            // Camera shake moves the whole scene.
            .offset(shakeOffset)
        }
    }

    // MARK: - Timeline

    private func runIntro() async {
        // 1. Logo fades/scales in on white.
        withAnimation(.easeOut(duration: 0.7)) {
            logoOpacity = 1
            logoScale = 1
        }
        try? await Task.sleep(nanoseconds: Self.logoInNanoseconds)
        guard !finished else { return }

        // 2. Logo holds with a slight pulse.
        withAnimation(.easeInOut(duration: 0.35).repeatCount(1, autoreverses: true)) {
            logoPulse = 1.05
        }
        try? await Task.sleep(nanoseconds: Self.logoHoldNanoseconds)
        guard !finished else { return }

        // 3. Vehicles accelerate in from both sides (ease-in, ~2 s).
        //    The engine loop starts when they begin moving.
        MotoEngineSound.shared.play()
        withAnimation(.easeIn(duration: 2.0)) {
            carOffset = Self.carRestOffset
            motoOffset = Self.motoRestOffset
        }
        try? await Task.sleep(nanoseconds: Self.approachNanoseconds)
        guard !finished else { return }

        // 4. Impact: horn, bounce/jolt, flash, crack, camera shake.
        MotoEngineSound.shared.playHorn()
        jolt = 16
        withAnimation(.spring(response: 0.35, dampingFraction: 0.45)) {
            jolt = 0
        }
        withAnimation(.easeOut(duration: 0.12)) {
            flashOpacity = 0.85
        }
        withAnimation(.easeOut(duration: 0.45).delay(0.1)) {
            flashOpacity = 0
        }
        withAnimation(.easeIn(duration: 0.25)) {
            crackOpacity = 1
        }
        await shakeCamera()
        try? await Task.sleep(nanoseconds: Self.impactSettleNanoseconds)
        guard !finished else { return }

        // 5. Land on the static splash and wait for the user — no
        //    auto-advance. The engine loop stops here; `finish()` (tap /
        //    Get Started) also stops it via the guard above.
        MotoEngineSound.shared.stop()
        withAnimation(.easeInOut(duration: 0.5)) {
            phase = .welcome
        }
    }

    /// Subtle camera shake: small ±4–6 pt offsets decaying to zero
    /// over ~0.5 s (10 × 50 ms steps). Cheap on battery — ten tiny
    /// state updates, then done.
    private func shakeCamera() async {
        for step in 0..<10 {
            let decay = 1.0 - Double(step) / 10.0
            let angle = Double(step) * 2.4
            shakeOffset = CGSize(
                width: 5 * decay * sin(angle * 1.7),
                height: 4 * decay * cos(angle * 1.3)
            )
            try? await Task.sleep(nanoseconds: 50_000_000)
        }
        shakeOffset = .zero
    }

    private func finish() {
        guard !finished else { return }
        finished = true
        MotoEngineSound.shared.stop()
        onFinished()
    }
}

// MARK: - Vector glass crack

/// Jagged radial crack lines drawn from the impact point (the center
/// of this view). Fixed deterministic geometry — no randomness, so the
/// crack is identical on every redraw. Thin white lines over a faint
/// wider light-grey under-stroke for a subtle frosted-crack look.
/// No image asset.
private struct GlassCrackView: View {
    /// Each spoke is a jagged polyline from the center, as points in a
    /// 260 × 260 box (center 130, 130).
    private static let spokes: [[CGPoint]] = [
        [CGPoint(x: 130, y: 130), CGPoint(x: 118, y: 96), CGPoint(x: 126, y: 62), CGPoint(x: 112, y: 28)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 152, y: 102), CGPoint(x: 168, y: 76), CGPoint(x: 186, y: 44)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 160, y: 128), CGPoint(x: 192, y: 138), CGPoint(x: 224, y: 130)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 152, y: 158), CGPoint(x: 172, y: 186), CGPoint(x: 190, y: 214)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 138, y: 162), CGPoint(x: 128, y: 196), CGPoint(x: 136, y: 230)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 106, y: 156), CGPoint(x: 88, y: 182), CGPoint(x: 66, y: 208)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 98, y: 132), CGPoint(x: 66, y: 140), CGPoint(x: 34, y: 132)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 104, y: 104), CGPoint(x: 82, y: 80), CGPoint(x: 58, y: 54)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 124, y: 110), CGPoint(x: 112, y: 84), CGPoint(x: 118, y: 58)],
        [CGPoint(x: 130, y: 130), CGPoint(x: 142, y: 146), CGPoint(x: 158, y: 168), CGPoint(x: 168, y: 196)],
        // Short branches off the main spokes, for a cracked-glass feel.
        [CGPoint(x: 118, y: 96), CGPoint(x: 100, y: 88), CGPoint(x: 84, y: 92)],
        [CGPoint(x: 160, y: 128), CGPoint(x: 176, y: 112), CGPoint(x: 196, y: 112)],
        [CGPoint(x: 106, y: 156), CGPoint(x: 92, y: 140), CGPoint(x: 70, y: 138)],
        [CGPoint(x: 138, y: 162), CGPoint(x: 156, y: 178), CGPoint(x: 172, y: 176)],
    ]

    var body: some View {
        Canvas { context, _ in
            // Faint wide under-stroke (frosted look).
            var under = Path()
            for spoke in Self.spokes {
                guard let first = spoke.first else { continue }
                under.move(to: first)
                for point in spoke.dropFirst() { under.addLine(to: point) }
            }
            context.stroke(
                under,
                with: .color(.gray.opacity(0.30)),
                lineWidth: 3
            )
            // Thin crisp white crack lines.
            context.stroke(
                under,
                with: .color(.white.opacity(0.85)),
                lineWidth: 1.25
            )
            // Small bright starburst at the impact point.
            var burst = Path()
            for angle in stride(from: 0.0, to: Double.pi * 2, by: Double.pi / 6) {
                let end = CGPoint(
                    x: 130 + cos(angle) * 10,
                    y: 130 + sin(angle) * 10
                )
                burst.move(to: CGPoint(x: 130, y: 130))
                burst.addLine(to: end)
            }
            context.stroke(
                burst,
                with: .color(.white.opacity(0.9)),
                lineWidth: 1.5
            )
        }
        .accessibilityHidden(true)
    }
}
