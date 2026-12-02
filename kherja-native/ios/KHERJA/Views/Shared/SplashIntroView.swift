import SwiftUI

/// BUBU animated splash / intro, shown once on cold start (see RootView).
///
/// Sequence:
///   1. The static splash screen (design board, row 1 screen 1): light
///      sky + the blue car (BUBU driving, from `bubu_car_hero`) + "BuBu"
///      wordmark + "Your smart companion" + Get Started (1.5 s, then the
///      video — tap / Get Started skips straight to the app).
///   2. The single-scene video, FULL-SCREEN edge-to-edge — one scene:
///      the camera starts very close on BUBU's blue car (BUBU driving,
///      girl BUBU beside him), then a loud motorcycle horn, the camera
///      pulls back and BUBU's blue motorcycle (helmeted BUBU riding, a
///      second BUBU behind) zooms past at crazy speed — BUBU in the car
///      is startled, then angry, while BUBU on the bike laughs. The clip
///      is portrait 720×1280, 10 s, and plays aspect-fill, so it covers
///      the whole phone screen with no black bars and no padding.
///      The engine loop runs for the whole splash (logo phase + video);
///      the horn sounds when the video starts (see MotoEngineSound).
///   3. The normal app (onboarding / login / home)
///
/// Tap anywhere — or the Skip button — to jump straight to the app. With
/// Reduce Motion on, only the static splash screen is shown briefly (1 s):
/// no video, no sound.
struct SplashIntroView: View {
    var onFinished: () -> Void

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
                // Static splash (board): light sky, blue car, BuBu
                // wordmark, tagline, Get Started. `bubu_car_hero` is
                // the car hero (same art as Android's
                // `bubu_car_hero.webp`).
                LinearGradient(colors: [Color(hex: 0xEAF6FF), Color(hex: 0xBFE0F7)],
                               startPoint: .top, endPoint: .bottom)
                    .ignoresSafeArea()
                VStack(spacing: 12) {
                    Spacer()
                    Image("bubu_car_hero")
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: 340)
                        .accessibilityLabel("BUBU")
                    Text("BuBu")
                        .font(.system(size: 48, weight: .bold))
                        .foregroundStyle(KHERJAColor.royalBlue)
                    Text(L("splash.tagline"))
                        .font(.headline)
                        .foregroundStyle(.secondary)
                    Spacer()
                    Button(L("onboarding.get_started")) { finish() }
                        .kherjaPrimaryButton()
                        .frame(maxWidth: .infinity)
                        .padding(.horizontal, 24)
                        .padding(.bottom, 32)
                }
            case .video:
                if let url = Bundle.main.url(forResource: "bubu-splash-scare-final", withExtension: "mp4") {
                    SplashVideoPlayer(url: url, maxSeconds: Self.videoSeconds) { finish() }
                        .ignoresSafeArea()
                }
            }

            // Skip — video phase only (the static splash already has
            // Get Started); bottom trailing, never blocks the video.
            if phase == .video {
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
        }
        .statusBar(hidden: true)
        .onTapGesture { finish() }
        .task {
            if reduceMotion {
                // Reduced motion: static splash only, briefly — no video,
                // no engine sound.
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                finish()
            } else {
                // The engine loop starts at splash start and runs for the
                // WHOLE splash (logo phase + video) — it used to start
                // only with the video, so the logo phase was silent.
                // `stop()` runs in `finish()`, which every exit path
                // (video end, tap, Skip, safety net below) goes through.
                MotoEngineSound.shared.play()
                try? await Task.sleep(nanoseconds: Self.logoSeconds)
                if !finished {
                    phase = .video
                    MotoEngineSound.shared.playHorn()
                    // Safety net: the video calls `finish()` when it ends,
                    // but if the clip is ever missing the player never
                    // exists — finish anyway so the engine loop always
                    // stops and the intro can never overrun.
                    try? await Task.sleep(nanoseconds: UInt64(Self.videoSeconds * 1_000_000_000))
                    finish()
                }
            }
        }
    }

    private func finish() {
        guard !finished else { return }
        finished = true
        MotoEngineSound.shared.stop()
        onFinished()
    }
}
