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
    @State private var dotPhase = 0
    @State private var finished = false

    private var introSeconds: Double {
        BubuMotionKit.seconds(BubuMotionSpec.popInDurationMs + BubuMotionSpec.sheetUpDurationMs
                              + BubuMotionSpec.floatPeriodMs * 0.5)
    }
    private var normalSeconds: Double {
        BubuMotionKit.seconds(BubuMotionSpec.popInDurationMs + BubuMotionSpec.headerDurationMs)
    }

    var body: some View {
        ZStack {
            LinearGradient(colors: [BubuColor.aqua.opacity(0.35), BubuColor.backgroundTop, BubuColor.background],
                           startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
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
                        // TEMPORARY photo panel: the reference 3D sedan is unavailable until the owner re-exports it.
                        BubuIllustration("photo_car_road", fill: true)
                            .frame(height: 200)
                            .frame(maxWidth: .infinity)
                            .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
                            .shadow(color: BubuColor.blue.opacity(0.12), radius: 28, x: 0, y: 12)
                            .bubuLoop(.float)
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
            }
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
