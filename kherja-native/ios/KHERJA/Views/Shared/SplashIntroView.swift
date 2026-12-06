import SwiftUI

/// P01 splash — 'Aqua Splash' reference (design-reference/png/p01_bubu_animated_splash_aqua_splash.png).
///
/// Two modes (shown once per cold start by RootView):
/// - **Intro** (first launch only, `bubu.hasSeenIntro` == false): aqua ripple behind the logo tile, logo pops in,
///   "BuBu" wordmark rises, tagline, TEMPORARY photo panel (the reference 3D sedan is not exported yet), three
///   pulsing dots + "Preparing your ride…". Tap to skip.
/// - **Normal splash** (every later launch): logo tile + wordmark only, short, no loops, no sound.
/// Reduce Motion: static frame, no ripple / pop / rise / dot pulse; dismissed after a short pause.
/// Every timing comes from BubuMotionSpec through BubuMotionKit. The legacy video intro is no longer played
/// (replaced by this design); SplashVideoPlayer + the mp4 stay in the bundle, unused. NOT VERIFIED (needs macOS).
struct SplashIntroView: View {
    var onFinished: () -> Void

    @AppStorage("bubu.hasSeenIntro") private var hasSeenIntro = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var isIntro = false
    @State private var logoIn = false
    @State private var wordmarkIn = false
    @State private var detailsIn = false
    @State private var routeProgress: CGFloat = 0
    @State private var dotPhase = 0
    @State private var finished = false

    /// First launch <= 2.2 s, returning ~0.8 s (both skippable; Reduce Motion dismisses sooner).
    private var introSeconds: Double {
        reduceMotion ? 0.9 : min(2.2, BubuMotionKit.seconds(BubuMotionSpec.popInDurationMs
                              + BubuMotionSpec.sheetUpDurationMs + BubuMotionSpec.floatPeriodMs * 0.5))
    }
    private var normalSeconds: Double {
        reduceMotion ? 0.5 : min(0.8, BubuMotionKit.seconds(BubuMotionSpec.popInDurationMs
                              + BubuMotionSpec.headerDurationMs))
    }

    var body: some View {
        ZStack {
            LinearGradient(colors: [BubuColor.aqua.opacity(0.35), BubuColor.backgroundTop, BubuColor.background],
                           startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            // Curved aqua header — the same shape the language/welcome screen opens with, so the splash
            // hands off into it instead of cutting. Settles down as the intro finishes.
            SplashCurvedHeader()
                .fill(LinearGradient(colors: [BubuColor.aqua.opacity(0.9), BubuColor.blue.opacity(0.85)],
                                     startPoint: .topLeading, endPoint: .bottomTrailing))
                .frame(height: 260)
                .frame(maxHeight: .infinity, alignment: .top)
                .opacity(logoIn || reduceMotion ? 1 : 0)
                .ignoresSafeArea()
                .accessibilityHidden(true)
            VStack(spacing: 0) {
                Spacer().frame(height: 96)
                ZStack {
                    if isIntro {
                        BubuRipple(color: BubuColor.aqua, size: 160)
                        BubuRipple(color: BubuColor.aqua, size: 120)
                    }
                    RoundedRectangle(cornerRadius: 40, style: .continuous)
                        .fill(Color.white)
                        .frame(width: 118, height: 118)
                        .shadow(color: BubuColor.blue.opacity(0.18), radius: 24, x: 0, y: 12)
                    Image("BubuAppLogo")
                        .resizable()
                        .scaledToFit()
                        .frame(width: 58, height: 58)
                        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                        .accessibilityLabel("BUBU")
                }
                .scaleEffect(logoIn || reduceMotion ? 1 : BubuMotionSpec.splashAquaRippleFromScale)
                .opacity(logoIn || reduceMotion ? 1 : 0)
                VStack(spacing: 8) {
                    Text("BuBu").bubuText(.displayLg, color: BubuColor.textPrimary)
                    Text(L("splash.tagline")).bubuText(.bodyLg, color: BubuColor.navyMid)
                }
                .padding(.top, 20)
                .offset(y: wordmarkIn || reduceMotion ? 0 : BubuMotionSpec.splashWordmarkRiseFromTranslateY)
                .opacity(wordmarkIn || reduceMotion ? 1 : BubuMotionSpec.splashWordmarkRiseFromOpacity)
                Spacer()
                if isIntro {
                    VStack(spacing: 20) {
                        // Vector-drawn route line (pickup -> dropoff) that draws itself in — no photo asset.
                        SplashRouteCard(progress: reduceMotion ? 1 : routeProgress)
                            .frame(height: 150)
                            .frame(maxWidth: .infinity)
                        HStack(spacing: 10) {
                            ForEach(0..<3, id: \.self) { i in
                                Circle()
                                    .fill(i == 1 ? BubuColor.blue : BubuColor.aqua)
                                    .frame(width: 10, height: 10)
                                    .opacity(reduceMotion ? 1 : (dotPhase == i ? 1 : 0.45))
                                    .scaleEffect(reduceMotion ? 1 : (dotPhase == i ? 1.15 : 0.85))
                            }
                        }
                        .accessibilityHidden(true)
                        Text(L("splash.preparing")).bubuText(.body, color: BubuColor.textSecondary)
                    }
                    .padding(.horizontal, BubuSpace.screen)
                    .padding(.bottom, 32)
                    .offset(y: detailsIn || reduceMotion ? 0 : BubuMotionSpec.sheetUpFromTranslateY)
                    .opacity(detailsIn || reduceMotion ? 1 : 0)
                }
            }
        }
        .statusBar(hidden: true)
        .contentShape(Rectangle())
        .onTapGesture { finish() }
        .task { await run() }
    }

    private func run() async {
        isIntro = !hasSeenIntro
        if !reduceMotion {
            withAnimation(BubuMotionKit.popIn) { logoIn = true }
            withAnimation(BubuMotionKit.header.delay(BubuMotionKit.seconds(BubuMotionSpec.popInDelayMs))) { wordmarkIn = true }
            if isIntro {
                withAnimation(BubuMotionKit.sheetUp.delay(BubuMotionKit.seconds(BubuMotionSpec.sheetUpDelayMs))) { detailsIn = true }
                withAnimation(BubuMotionKit.header.delay(BubuMotionKit.seconds(BubuMotionSpec.sheetUpDelayMs))) { routeProgress = 1 }
            }
        } else {
            routeProgress = 1
        }
        let total = isIntro ? introSeconds : normalSeconds
        if isIntro && !reduceMotion {
            let step = BubuMotionKit.seconds(BubuMotionSpec.stateDurationMs * 2)
            var elapsed = 0.0
            while elapsed < total && !finished {
                try? await Task.sleep(nanoseconds: UInt64(step * 1_000_000_000))
                elapsed += step
                withAnimation(BubuMotionKit.state) { dotPhase = (dotPhase + 1) % 3 }
            }
        } else {
            try? await Task.sleep(nanoseconds: UInt64(total * 1_000_000_000))
        }
        finish()
    }

    private func finish() {
        guard !finished else { return }
        finished = true
        hasSeenIntro = true
        onFinished()
    }
}

/// The curved bottom edge of the top aqua band (hands off into the welcome / language screen's header).
private struct SplashCurvedHeader: Shape {
    func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: CGPoint(x: rect.minX, y: rect.minY))
        p.addLine(to: CGPoint(x: rect.maxX, y: rect.minY))
        p.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY - rect.height * 0.28))
        p.addQuadCurve(to: CGPoint(x: rect.minX, y: rect.maxY - rect.height * 0.28),
                       control: CGPoint(x: rect.midX, y: rect.maxY + rect.height * 0.12))
        p.closeSubpath()
        return p
    }
}

/// A glass card with a pickup dot, a curved route and a destination pin, drawn as vectors.
/// `progress` (0...1) trims the route so it draws itself in; the end pin fades in with it.
private struct SplashRouteCard: View {
    var progress: CGFloat

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width, h = geo.size.height
            let start = CGPoint(x: w * 0.12, y: h * 0.78)
            let end = CGPoint(x: w * 0.88, y: h * 0.26)
            ZStack {
                SplashRoutePath(start: start, end: end)
                    .trim(from: 0, to: progress)
                    .stroke(LinearGradient(colors: [BubuColor.aqua, BubuColor.blue],
                                           startPoint: .leading, endPoint: .trailing),
                            style: StrokeStyle(lineWidth: 4, lineCap: .round, dash: [2, 10]))
                Circle().fill(BubuColor.aqua)
                    .frame(width: 16, height: 16)
                    .overlay(Circle().strokeBorder(Color.white, lineWidth: 3))
                    .position(start)
                BubuIcon("location_on", size: 28, tint: BubuColor.burgundy, filled: true)
                    .position(end)
                    .opacity(Double(progress))
                    .scaleEffect(0.6 + 0.4 * progress)
            }
        }
        .padding(18)
        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
        .accessibilityHidden(true)
    }
}

private struct SplashRoutePath: Shape {
    var start: CGPoint
    var end: CGPoint
    func path(in rect: CGRect) -> Path {
        var p = Path()
        p.move(to: start)
        p.addCurve(to: end,
                   control1: CGPoint(x: rect.width * 0.4, y: rect.height * 0.95),
                   control2: CGPoint(x: rect.width * 0.55, y: rect.height * 0.08))
        return p
    }
}

/// OPTIONAL classic intro (Settings > Splash style > Classic BUBU video): the original ca43c43 intro — logo 1.5 s, then the 10 s portrait video
/// (aspect fill) with the horn. Aqua stays the default. Restored from remote ca43c43; NOT VERIFIED (needs macOS / device).
struct ClassicSplashView: View {
    var withSound: Bool
    var onFinished: () -> Void
    /// Called instead of onFinished when the video cannot be played (missing/unplayable file): the caller shows the Aqua splash.
    var onFallback: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private enum Phase { case logo, video }

    @State private var phase: Phase = .logo
    @State private var finished = false

    /// The single-scene clip is 10 s; the cap is a safety net only, so the
    /// intro can never overrun even if the player misbehaves.
    private static let logoSeconds: UInt64 = 1_500_000_000 // 1.5 s
    private static let videoSeconds: TimeInterval = 10.5

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()

            switch phase {
            case .logo:
                Color.white.ignoresSafeArea()
                Image("BUBULogo")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 220)
                    .accessibilityHidden(true)
            case .video:
                if let url = Bundle.main.url(forResource: "bubu-splash-scare-final", withExtension: "mp4") {
                    SplashVideoPlayer(url: url, maxSeconds: Self.videoSeconds) { finish() }
                        .ignoresSafeArea()
                } else {
                    Color.clear.onAppear { fallBack() }
                }
            }

            // Skip — bottom trailing, never blocks the video itself.
            VStack {
                Spacer()
                HStack {
                    Spacer()
                    Button(action: finish) {
                        Text(L("common.skip"))
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 16)
                            .padding(.vertical, 8)
                            .background(.black.opacity(0.45), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .kherjaMinTouchTarget()
                    .padding([.trailing, .bottom], 20)
                    .accessibilityLabel(L("common.skip"))
                }
            }
        }
        .statusBar(hidden: true)
        .onTapGesture { finish() }
        .task {
            if reduceMotion {
                // Reduced motion: no video, no sound — the Aqua splash (which handles Reduce Motion itself) is shown instead.
                fallBack()
            } else {
                try? await Task.sleep(nanoseconds: Self.logoSeconds)
                if !finished {
                    phase = .video
                    // AVAudioPlayer uses the soloAmbient session: the hardware silent switch mutes the horn.
                    if withSound { MotoEngineSound.shared.play(); MotoEngineSound.shared.playHorn() }
                }
            }
        }
    }

    private func fallBack() {
        guard !finished else { return }
        finished = true
        MotoEngineSound.shared.stop()
        onFallback()
    }

    private func finish() {
        guard !finished else { return }
        finished = true
        MotoEngineSound.shared.stop()
        onFinished()
    }
}
