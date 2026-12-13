import SwiftUI

/// BUBU splash — the B logo on its navy ground (brand artwork traced to a vector path).
///
/// Same story as Android's BubuSplash: the B is revealed along a diagonal like a road being traced, settles with a
/// small pop inside a soft blue halo, a light glint crosses it, then "BUBU" and the tagline rise beneath.
/// First launch ~2.2 s, returning ~1.3 s, tap to skip. Reduce Motion: the final frame, dismissed after a short pause.
/// NOT VERIFIED (needs macOS).
struct SplashIntroView: View {
    var onFinished: () -> Void

    @AppStorage("bubu.hasSeenIntro") private var hasSeenIntro = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var reveal: CGFloat = 0
    @State private var settled = false
    @State private var halo = false
    @State private var shine: CGFloat = -0.4
    @State private var wordIn = false
    @State private var tagIn = false
    @State private var finished = false

    private static let navy = Color(red: 81 / 255, green: 38 / 255, blue: 216 / 255)
    private static let glow = Color(red: 185 / 255, green: 164 / 255, blue: 1)

    var body: some View {
        ZStack {
            LinearGradient(colors: [Self.navy, Color(red: 69 / 255, green: 32 / 255, blue: 194 / 255), Color(red: 58 / 255, green: 26 / 255, blue: 168 / 255)],
                           startPoint: .top, endPoint: .bottom)
                .ignoresSafeArea()
            VStack(spacing: 0) {
                Spacer()
                ZStack {
                    Circle()
                        .fill(RadialGradient(colors: [Self.glow.opacity(0.32), .clear], center: .center, startRadius: 0, endRadius: 230))
                        .frame(width: 460, height: 460)
                        .opacity(halo || reduceMotion ? 1 : 0)
                    BubuLogoShape()
                        .fill(Color(red: 243 / 255, green: 246 / 255, blue: 1), style: FillStyle(eoFill: true))
                        .overlay(
                            GeometryReader { geo in
                                LinearGradient(colors: [.clear, .white.opacity(0.95), .clear], startPoint: .topLeading, endPoint: .bottomTrailing)
                                    .frame(width: geo.size.width * 0.6)
                                    .offset(x: shine * geo.size.width * 1.6)
                            }
                            .mask(BubuLogoShape().fill(style: FillStyle(eoFill: true)))
                        )
                        .mask(DiagonalReveal(progress: reduceMotion ? 1 : reveal))
                        .frame(width: 160, height: 210)
                        .scaleEffect(settled || reduceMotion ? 1 : 0.86)
                        .accessibilityLabel("BUBU")
                }
                .frame(height: 300)
                Text("BUBU")
                    .font(.system(size: 34, weight: .semibold))
                    .kerning(10)
                    .foregroundStyle(.white)
                    .padding(.top, 20)
                    .offset(y: wordIn || reduceMotion ? 0 : 18)
                    .opacity(wordIn || reduceMotion ? 1 : 0)
                Text(L("splash.tagline"))
                    .font(.system(size: 17, weight: .medium))
                    .foregroundStyle(.white.opacity(0.72))
                    .padding(.top, 10)
                    .offset(y: tagIn || reduceMotion ? 0 : 12)
                    .opacity(tagIn || reduceMotion ? 1 : 0)
                Spacer()
                Spacer()
            }
        }
        .statusBar(hidden: true)
        .contentShape(Rectangle())
        .onTapGesture { finish() }
        .task { await run() }
    }

    private func run() async {
        let first = !hasSeenIntro
        let k = first ? 1.0 : 0.6
        if !reduceMotion {
            withAnimation(.easeOut(duration: 1.4 * k)) { halo = true }
            withAnimation(.timingCurve(0.4, 0, 0.2, 1, duration: 1.1 * k)) { reveal = 1 }
            withAnimation(.spring(response: 0.7 * k, dampingFraction: 0.55)) { settled = true }
            withAnimation(.linear(duration: 0.75 * k).delay(1.15 * k)) { shine = 1.2 }
            withAnimation(.timingCurve(0.16, 1, 0.3, 1, duration: 0.65 * k).delay(1.25 * k)) { wordIn = true }
            withAnimation(.timingCurve(0.16, 1, 0.3, 1, duration: 0.6 * k).delay(1.5 * k)) { tagIn = true }
        }
        let total = reduceMotion ? 0.9 : (first ? 2.6 : 1.6)
        try? await Task.sleep(nanoseconds: UInt64(total * 1_000_000_000))
        finish()
    }

    private func finish() {
        guard !finished else { return }
        finished = true
        hasSeenIntro = true
        onFinished()
    }
}

/// Reveals its content from the bottom-left corner to the top-right, like a road being traced.
private struct DiagonalReveal: Shape {
    var progress: CGFloat
    var animatableData: CGFloat { get { progress } set { progress = newValue } }
    func path(in rect: CGRect) -> Path {
        if progress >= 1 { return Path(rect.insetBy(dx: -20, dy: -20)) }
        let reach = (rect.width + rect.height) * progress
        var p = Path()
        p.move(to: CGPoint(x: rect.minX, y: rect.maxY))
        p.addLine(to: CGPoint(x: rect.minX + reach, y: rect.maxY))
        p.addLine(to: CGPoint(x: rect.minX, y: rect.maxY - reach))
        p.closeSubpath()
        return p
    }
}

/// The BUBU "B" logo traced from the brand artwork (box 463 x 606), scaled to fit its frame. Fill with eoFill.
struct BubuLogoShape: Shape {
    private static let w: CGFloat = 463, h: CGFloat = 606
    private static let d = "M41.0 582.9 L41.0 563.7L52.2 564.4 C70.3 565.6 78.7 567.5 109.0 577.6 C163.4 595.7 186.9 600.4 229.5 601.7 C280.2 603.1 319.3 595.7 359.0 577.3 C383.1 566.0 408.5 546.0 424.5 525.5 C467.5 470.6 470.6 400.8 431.9 354.7 C416.7 336.6 396.0 323.5 369.7 315.6 C333.0 304.5 289.1 304.7 233.2 316.1 C204.2 322.0 204.1 321.6 234.0 322.3 C266.7 323.0 282.6 325.3 305.5 332.7 C336.0 342.5 361.0 362.0 372.3 384.5 C381.4 402.7 382.9 427.0 376.4 449.8 C372.8 462.5 362.4 482.9 353.7 494.6 C326.4 531.1 281.9 557.9 240.0 563.1 C221.7 565.4 208.3 563.0 150.0 546.6 C120.3 538.2 98.9 533.3 82.5 530.9 C78.1 530.3 58.9 529.6 39.8 529.3 L5.0 528.8L5.0 565.4 L5.0 602.0L23.0 602.0 L41.0 602.0L41.0 582.9 Z M23.5 398.2 L40.5 392.4L41.0 379.7 L41.5 366.9L60.0 360.6 C70.2 357.1 92.2 349.4 109.0 343.6 C143.9 331.5 175.4 321.2 259.5 294.5 C332.3 271.5 356.6 259.5 381.6 234.6 C401.4 214.7 413.8 191.3 419.1 163.8 C420.9 154.1 421.2 150.2 420.7 135.5 C420.3 120.9 419.8 116.9 417.2 107.0 C412.1 87.2 405.8 74.4 393.4 58.4 C373.5 32.7 344.6 15.0 309.5 6.9 C297.8 4.3 266.3 3.2 251.0 4.9 C205.6 10.2 146.0 27.9 32.1 69.9 C17.1 75.5 4.6 80.0 4.4 80.0 C4.2 80.0 4.0 103.6 4.0 132.5 L4.0 185.0L6.2 184.5 C7.5 184.2 15.5 181.5 24.0 178.6 L39.5 173.2L40.0 144.5 L40.5 115.7L47.5 113.3 C56.2 110.3 128.2 87.8 148.5 81.7 C206.9 64.1 241.8 56.3 273.0 54.0 C329.5 49.7 365.2 73.3 369.6 117.8 C370.8 131.0 366.8 150.0 359.4 165.5 C357.6 169.3 352.9 176.8 349.0 182.0 C316.3 225.6 253.4 260.3 127.5 304.2 C105.3 311.9 55.6 328.5 45.8 331.5 L41.0 332.9L41.0 313.9 C41.0 303.5 40.8 295.0 40.6 295.0 C39.9 295.0 10.8 305.1 7.3 306.6 L4.0 307.9L4.0 355.9 C4.0 393.7 4.3 404.0 5.2 404.0 C5.9 404.0 14.1 401.4 23.5 398.2 Z"
    func path(in rect: CGRect) -> Path {
        let sc = min(rect.width / Self.w, rect.height / Self.h)
        let ox = rect.minX + (rect.width - Self.w * sc) / 2, oy = rect.minY + (rect.height - Self.h * sc) / 2
        func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: ox + x * sc, y: oy + y * sc) }
        var p = Path()
        var cmd: Character = "M"
        var nums: [CGFloat] = []
        func flush() {
            switch cmd {
            case "M": if nums.count >= 2 { p.move(to: pt(nums[0], nums[1])) }
            case "L": if nums.count >= 2 { p.addLine(to: pt(nums[0], nums[1])) }
            case "C": if nums.count >= 6 { p.addCurve(to: pt(nums[4], nums[5]), control1: pt(nums[0], nums[1]), control2: pt(nums[2], nums[3])) }
            case "Z": p.closeSubpath()
            default: break
            }
            nums.removeAll()
        }
        var token = ""
        for ch in Self.d {
            if "MLCZ".contains(ch) {
                if !token.isEmpty, let v = Double(token) { nums.append(CGFloat(v)) }
                token = ""
                flush(); cmd = ch
            } else if ch == " " || ch == "," {
                if !token.isEmpty, let v = Double(token) { nums.append(CGFloat(v)) }
                token = ""
            } else { token.append(ch) }
        }
        if !token.isEmpty, let v = Double(token) { nums.append(CGFloat(v)) }
        flush()
        return p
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
