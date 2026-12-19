import SwiftUI

// BUBU violet board illustrations, ported from the approved HTML board (CAR(), MOTO(), MAP()) as SwiftUI paths,
// plus the board's motion pieces (radar ping, check draw, star sequence, car drive-in + bob, button shine).
// Every animation reads Reduce Motion: the end state is shown at once and loops do not run.
// NOT VERIFIED (needs macOS): never compiled or rendered here.

// MARK: - Shared

/// A path drawn in a fixed SVG viewBox, scaled uniformly (aspect fit, centred) into the shape's rect.
struct BubuViewBoxShape: Shape {
    let viewBox: CGSize
    let build: (inout Path) -> Void

    func path(in rect: CGRect) -> Path {
        var raw = Path()
        build(&raw)
        let scale = min(rect.width / viewBox.width, rect.height / viewBox.height)
        let dx = rect.minX + (rect.width - viewBox.width * scale) / 2
        let dy = rect.minY + (rect.height - viewBox.height * scale) / 2
        let transform = CGAffineTransform(a: scale, b: 0, c: 0, d: scale, tx: dx, ty: dy)
        return raw.applying(transform)
    }
}

enum BubuArtColor {
    static let bodyTop = Color(red: 138 / 255, green: 102 / 255, blue: 255 / 255)   // #8A66FF
    static let violet = Color(red: 81 / 255, green: 38 / 255, blue: 216 / 255)      // #5126D8
    static let bodyBottom = Color(red: 58 / 255, green: 26 / 255, blue: 168 / 255)  // #3A1AA8
    static let glassTop = Color(red: 243 / 255, green: 238 / 255, blue: 255 / 255)  // #F3EEFF
    static let glassBottom = Color(red: 185 / 255, green: 164 / 255, blue: 255 / 255) // #B9A4FF
    static let tyre = Color(red: 28 / 255, green: 23 / 255, blue: 48 / 255)         // #1C1730
    static let frame = Color(red: 60 / 255, green: 54 / 255, blue: 82 / 255)        // #3C3652
    static let hubLight = Color(red: 233 / 255, green: 228 / 255, blue: 247 / 255)  // #E9E4F7
    static let hubMid = Color(red: 154 / 255, green: 147 / 255, blue: 179 / 255)    // #9A93B3
    static let shadow = Color(red: 42 / 255, green: 27 / 255, blue: 102 / 255)      // #2A1B66
    static let tail = Color(red: 255 / 255, green: 180 / 255, blue: 192 / 255)      // #FFB4C0
}

private let artBox = CGSize(width: 160, height: 80)

private func ellipseShape(_ cx: CGFloat, _ cy: CGFloat, _ rx: CGFloat, _ ry: CGFloat) -> BubuViewBoxShape {
    BubuViewBoxShape(viewBox: artBox) { p in
        p.addEllipse(in: CGRect(x: cx - rx, y: cy - ry, width: rx * 2, height: ry * 2))
    }
}

private func roundRectShape(_ x: CGFloat, _ y: CGFloat, _ w: CGFloat, _ h: CGFloat, _ r: CGFloat) -> BubuViewBoxShape {
    BubuViewBoxShape(viewBox: artBox) { p in
        p.addRoundedRect(in: CGRect(x: x, y: y, width: w, height: h), cornerSize: CGSize(width: r, height: r))
    }
}

/// Wheel: dark tyre + radial grey hub.
private struct BubuArtWheel: View {
    let cx: CGFloat
    let cy: CGFloat
    let tyre: CGFloat
    let hub: CGFloat

    var body: some View {
        ZStack {
            ellipseShape(cx, cy, tyre, tyre).fill(BubuArtColor.tyre)
            GeometryReader { geo in
                let scale = min(geo.size.width / artBox.width, geo.size.height / artBox.height)
                ellipseShape(cx, cy, hub, hub)
                    .fill(RadialGradient(colors: [BubuArtColor.hubLight, BubuArtColor.hubMid, BubuArtColor.frame],
                                         center: UnitPoint(x: cx / artBox.width, y: cy / artBox.height),
                                         startRadius: 0, endRadius: hub * scale))
            }
        }
    }
}

// MARK: - CAR()

/// Side-view car (purple stage board #car-side, drawn in Design/BubuStage.swift). Width-driven (aspect 150:64).
/// Mirrors in RTL so it faces the reading direction.
struct BubuCarArt: View {
    var width: CGFloat = 118

    var body: some View {
        BubuCarSide()
            .frame(width: width, height: width * 64 / 150)
    }
}

// MARK: - MOTO()

/// Side-view motorcycle (purple stage board #moto-side). Width-driven (aspect 150:64). Mirrors in RTL.
struct BubuMotoArt: View {
    var width: CGFloat = 118

    var body: some View {
        BubuMotoSide()
            .frame(width: width, height: width * 64 / 150)
    }
}

/// Car or moto art for a vehicle type.
struct BubuVehicleArt: View {
    let type: VehicleType
    var width: CGFloat = 118

    var body: some View {
        if type == .motorcycle {
            BubuMotoArt(width: width)
        } else {
            BubuCarArt(width: width)
        }
    }
}

/// Car that drives in from the leading edge, then bobs gently (board "carin" + "bob").
struct BubuCarDriveIn: View {
    var type: VehicleType = .car
    var width: CGFloat = 190
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var arrived = false
    @State private var bob = false

    var body: some View {
        BubuVehicleArt(type: type, width: width)
            .offset(y: bob && !reduceMotion ? -3 : 0)
            .offset(x: arrived || reduceMotion ? 0 : -width * 1.4)
            .onAppear {
                guard !reduceMotion else { arrived = true; return }
                withAnimation(.timingCurve(0.16, 1, 0.3, 1, duration: 1.3).delay(0.2)) { arrived = true }
                withAnimation(.easeInOut(duration: 1.2).delay(1.5).repeatForever(autoreverses: true)) { bob = true }
            }
    }
}

// MARK: - MAP()

/// Route on the decorative map, in the board's 390 x 844 map coordinates (a single cubic, like the board).
struct BubuMapRoute: Equatable {
    var start: CGPoint
    var control1: CGPoint
    var control2: CGPoint
    var end: CGPoint

    /// "Choix du trajet": M90 330 C 150 220, 250 260, 300 120
    static let booking = BubuMapRoute(start: CGPoint(x: 90, y: 330), control1: CGPoint(x: 150, y: 220),
                                      control2: CGPoint(x: 250, y: 260), end: CGPoint(x: 300, y: 120))
    /// "Détail course": M40 700 C 120 420, 260 500, 300 120
    static let detail = BubuMapRoute(start: CGPoint(x: 40, y: 700), control1: CGPoint(x: 120, y: 420),
                                     control2: CGPoint(x: 260, y: 500), end: CGPoint(x: 300, y: 120))
    /// "Nouvelle demande": M90 520 C 150 400, 240 420, 300 120
    static let request = BubuMapRoute(start: CGPoint(x: 90, y: 520), control1: CGPoint(x: 150, y: 400),
                                      control2: CGPoint(x: 240, y: 420), end: CGPoint(x: 300, y: 120))
    /// Driver "Course": M70 560 C 120 430, 240 420, 300 120
    static let trip = BubuMapRoute(start: CGPoint(x: 70, y: 560), control1: CGPoint(x: 120, y: 430),
                                   control2: CGPoint(x: 240, y: 420), end: CGPoint(x: 300, y: 120))
}

/// The board's decorative lavender city map (blocks, parks, white roads, a river). It shows no real positions.
/// With a route: the violet route draws (1.4 s after .35 s), then the dark pin with the lime centre drops in.
struct BubuMapArt: View {
    var route: BubuMapRoute? = nil
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drawn: CGFloat = 0
    @State private var pinIn = false

    private static let box = CGSize(width: 390, height: 844)

    /// Aspect FILL (preserveAspectRatio xMidYMid slice).
    private func transform(_ size: CGSize) -> CGAffineTransform {
        let s = max(size.width / Self.box.width, size.height / Self.box.height)
        let dx = (size.width - Self.box.width * s) / 2
        let dy = (size.height - Self.box.height * s) / 2
        return CGAffineTransform(a: s, b: 0, c: 0, d: s, tx: dx, ty: dy)
    }

    private func routePath(_ r: BubuMapRoute) -> Path {
        var p = Path()
        p.move(to: r.start)
        p.addCurve(to: r.end, control1: r.control1, control2: r.control2)
        return p
    }

    var body: some View {
        GeometryReader { geo in
            let t = transform(geo.size)
            let s = t.a
            ZStack(alignment: .topLeading) {
                Canvas { ctx, size in
                    ctx.concatenate(t)
                    // Purple stage city palette (board #map-city): lavender ground, lilac water, pale lime parks.
                    ctx.fill(Path(CGRect(origin: .zero, size: Self.box)), with: .color(Color(bubuHex: 0xF3F1EC)))
                    // River
                    var river = Path()
                    river.move(to: CGPoint(x: -20, y: 600))
                    river.addCurve(to: CGPoint(x: 240, y: 600), control1: CGPoint(x: 80, y: 560), control2: CGPoint(x: 140, y: 640))
                    river.addCurve(to: CGPoint(x: 420, y: 540), control1: CGPoint(x: 340, y: 560), control2: CGPoint(x: 380, y: 520))
                    river.addLine(to: CGPoint(x: 420, y: 700))
                    river.addCurve(to: CGPoint(x: 200, y: 740), control1: CGPoint(x: 340, y: 690), control2: CGPoint(x: 300, y: 760))
                    river.addCurve(to: CGPoint(x: -20, y: 730), control1: CGPoint(x: 100, y: 720), control2: CGPoint(x: 40, y: 700))
                    river.closeSubpath()
                    ctx.fill(river, with: .color(Color(bubuHex: 0xE7E4DF)))
                    // Parks
                    let park = Color(bubuHex: 0xE3F0EC)
                    ctx.fill(Path(roundedRect: CGRect(x: 230, y: 230, width: 110, height: 98), cornerRadius: 18), with: .color(park))
                    ctx.fill(Path(roundedRect: CGRect(x: 30, y: 330, width: 80, height: 74), cornerRadius: 14), with: .color(park))
                    // Blocks
                    let block = Color(bubuHex: 0xE7E4DF)
                    for i in 0..<22 {
                        let rect = CGRect(x: CGFloat((i * 83) % 360 + 6), y: CGFloat((i * 139) % 800 + 10),
                                          width: CGFloat(34 + (i * 17) % 40), height: CGFloat(26 + (i * 13) % 34))
                        ctx.fill(Path(roundedRect: rect, cornerRadius: 8), with: .color(block))
                    }
                    // Roads
                    var a = Path(); a.move(to: CGPoint(x: -20, y: 230))
                    a.addCurve(to: CGPoint(x: 420, y: 150), control1: CGPoint(x: 120, y: 200), control2: CGPoint(x: 260, y: 190))
                    var b = Path(); b.move(to: CGPoint(x: -20, y: 480))
                    b.addCurve(to: CGPoint(x: 420, y: 420), control1: CGPoint(x: 140, y: 470), control2: CGPoint(x: 260, y: 450))
                    var c = Path(); c.move(to: CGPoint(x: 90, y: -20))
                    c.addCurve(to: CGPoint(x: 70, y: 880), control1: CGPoint(x: 80, y: 300), control2: CGPoint(x: 60, y: 600))
                    var d = Path(); d.move(to: CGPoint(x: 290, y: -20))
                    d.addCurve(to: CGPoint(x: 300, y: 880), control1: CGPoint(x: 300, y: 300), control2: CGPoint(x: 310, y: 600))
                    for road in [a, b, c, d] {
                        ctx.stroke(road, with: .color(.white), style: StrokeStyle(lineWidth: 16, lineCap: .round))
                    }
                    let dash = Color(bubuHex: 0xEFECE6)
                    for road in [a, d] {
                        ctx.stroke(road, with: .color(dash), style: StrokeStyle(lineWidth: 2, dash: [6, 8]))
                    }
                }
                if let r = route {
                    let path = routePath(r).applying(t)
                    path.trim(from: 0, to: drawn)
                        .stroke(BubuColor.electric.opacity(0.22), style: StrokeStyle(lineWidth: 14 * s, lineCap: .round))
                    path.trim(from: 0, to: drawn)
                        .stroke(BubuColor.electric, style: StrokeStyle(lineWidth: 5 * s, lineCap: .round))
                    let start = r.start.applying(t)
                    Circle().fill(Color.white).frame(width: 18 * s, height: 18 * s)
                        .overlay(Circle().strokeBorder(BubuColor.stageDeep, lineWidth: 4 * s))
                        .position(x: start.x, y: start.y)
                    let end = r.end.applying(t)
                    ZStack {
                        Circle().fill(BubuColor.stageDeep).frame(width: 26 * s, height: 26 * s)
                        Circle().fill(BubuLime).frame(width: 10 * s, height: 10 * s)
                    }
                    .offset(y: pinIn ? 0 : -10)
                    .opacity(pinIn ? 1 : 0)
                    .position(x: end.x, y: end.y)
                }
            }
        }
        .clipped()
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
        .onAppear { animate() }
        .onChange(of: route) { _, _ in animate() }
    }

    private func animate() {
        guard route != nil else { return }
        if reduceMotion { drawn = 1; pinIn = true; return }
        drawn = 0
        pinIn = false
        // MOTION_STAGE "Route draw": 900 ms ease.stage, then the pin drops 10 pt with spring.pop.
        withAnimation(BubuStageMotion.stage(0.9).delay(0.2)) { drawn = 1 }
        withAnimation(BubuStageMotion.pop.delay(1.1)) { pinIn = true }
    }
}

// MARK: - Motion pieces

/// Three violet rings pinging out from a point (board "ring" a/b/c, 2.4 s, .8 s apart). Hidden with Reduce Motion.
struct BubuRadarPing: View {
    var color: Color = BubuColor.electric
    var size: CGFloat = 240
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            if !reduceMotion {
                ForEach(0..<3, id: \.self) { i in
                    BubuPingRing(color: color, size: size, delay: Double(i) * 0.8)
                }
            }
        }
        .frame(width: size, height: size)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

private struct BubuPingRing: View {
    let color: Color
    let size: CGFloat
    let delay: Double
    @State private var on = false

    var body: some View {
        Circle()
            .fill(color.opacity(0.08))
            .overlay(Circle().strokeBorder(color.opacity(0.45), lineWidth: 2))
            .frame(width: size, height: size)
            .scaleEffect(on ? 1 : 0.15)
            .opacity(on ? 0 : 0.9)
            .onAppear {
                withAnimation(.easeOut(duration: 2.4).delay(delay).repeatForever(autoreverses: false)) { on = true }
            }
    }
}

/// Electric disc that pops in (spring.pop), then a white check draws (board "Arrivé").
struct BubuCheckBadge: View {
    var size: CGFloat = 104
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var popped = false
    @State private var drawn: CGFloat = 0

    var body: some View {
        ZStack {
            Circle().fill(BubuColor.electric)
                .shadow(color: BubuColor.electric.opacity(0.5), radius: 10, x: 0, y: 10)
            BubuViewBoxShape(viewBox: CGSize(width: 24, height: 24)) { p in
                p.move(to: CGPoint(x: 5, y: 12))
                p.addLine(to: CGPoint(x: 10, y: 17))
                p.addLine(to: CGPoint(x: 19, y: 7))
            }
            .trim(from: 0, to: drawn)
            .stroke(Color.white, style: StrokeStyle(lineWidth: 2.6 * size * 0.44 / 24, lineCap: .round, lineJoin: .round))
            .frame(width: size * 0.44, height: size * 0.44)
        }
        .frame(width: size, height: size)
        .scaleEffect(popped || reduceMotion ? 1 : 0)
        .accessibilityHidden(true)
        .onAppear {
            if reduceMotion { popped = true; drawn = 1; return }
            withAnimation(BubuStageMotion.pop.delay(0.1)) { popped = true }
            withAnimation(BubuStageMotion.stage(0.36).delay(0.4)) { drawn = 1 }
        }
    }
}

/// Pops a view in after `delay` (board "pop": lime badges, stars in sequence).
struct BubuPopModifier: ViewModifier {
    var delay: Double
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown = false

    func body(content: Content) -> some View {
        content
            .scaleEffect(shown || reduceMotion ? 1 : 0.01)
            .opacity(shown || reduceMotion ? 1 : 0)
            .onAppear {
                guard !shown, !reduceMotion else { return }
                withAnimation(BubuStageMotion.pop.delay(delay)) { shown = true }
            }
    }
}

extension View {
    /// Board "pop" (scale 0 -> 1 with overshoot) after `delay` seconds.
    func bubuPop(delay: Double = 0.7) -> some View { modifier(BubuPopModifier(delay: delay)) }
}

/// Five rating stars (MOTION_STAGE "Stars"): on tap the stars fill one after another, 50 ms apart, each with a small
/// spring (spring.pop). Filled = electric, empty = lavender. Reduce Motion: they fill at once.
struct BubuStarRating: View {
    @Binding var rating: Int
    var size: CGFloat = 34
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown: Int? = nil
    @State private var bumped = 0
    @State private var fillTask: Task<Void, Never>? = nil

    private var filled: Int { shown ?? rating }

    var body: some View {
        HStack(spacing: 10) {
            ForEach(1...5, id: \.self) { i in
                Button(action: { tap(i) }) {
                    BubuStarShape()
                        .fill(i <= filled ? BubuColor.electric : BubuColor.lavender)
                        .overlay(BubuStarShape().stroke(i <= filled ? BubuColor.electric : BubuColor.lavender,
                                                        style: StrokeStyle(lineWidth: 2, lineJoin: .round)))
                        .frame(width: size, height: size)
                        .scaleEffect(bumped == i && !reduceMotion ? 1.18 : 1)
                        .frame(minWidth: 44, minHeight: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(BubuPressStyle(pressedScale: 0.9))
                .accessibilityLabel("\(i)")
                .accessibilityAddTraits(i == rating ? [.isSelected] : [])
            }
        }
        .onDisappear { fillTask?.cancel() }
    }

    private func tap(_ i: Int) {
        BubuHaptics.tap()
        let from = filled
        fillTask?.cancel()
        // Hold the current fill so the new stars can light up one by one.
        if !reduceMotion && i > from { shown = from }
        rating = i
        guard !reduceMotion, i > from else {
            shown = nil
            bumped = 0
            return
        }
        fillTask = Task { @MainActor in
            for k in (from + 1)...i {
                if Task.isCancelled { return }
                withAnimation(BubuStageMotion.pop) {
                    shown = k
                    bumped = k
                }
                try? await Task.sleep(for: .milliseconds(50))
            }
            withAnimation(BubuStageMotion.pop) { bumped = 0 }
            shown = nil
        }
    }
}

/// Moving white shine across a primary button (board .btn::before, 3.2 s loop from 1.2 s). Off with Reduce Motion.
struct BubuShine: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var x: CGFloat = -0.4

    var body: some View {
        GeometryReader { geo in
            if !reduceMotion {
                LinearGradient(colors: [Color.white.opacity(0), Color.white.opacity(0.35), Color.white.opacity(0)],
                               startPoint: .leading, endPoint: .trailing)
                    .frame(width: geo.size.width * 0.3)
                    .rotationEffect(.degrees(15))
                    .offset(x: geo.size.width * x)
                    .onAppear {
                        // 40 % of the 3.2 s cycle moves, the rest rests off-screen.
                        withAnimation(.easeInOut(duration: 1.28).delay(1.2)
                            .repeatForever(autoreverses: false).speed(1)) { x = 1.3 }
                    }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Lime online dot with the board's soft pulse ring (1.8 s). Grey and still when offline or with Reduce Motion.
struct BubuOnlineDot: View {
    var online: Bool
    var size: CGFloat = 12
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var pulse = false

    var body: some View {
        ZStack {
            if online && !reduceMotion {
                Circle().fill(BubuLime.opacity(0.35))
                    .frame(width: size + 14, height: size + 14)
                    .scaleEffect(pulse ? 1 : size / (size + 14))
                    .opacity(pulse ? 1 : 0)
            }
            Circle().fill(online ? BubuLime : BubuColor.textTertiary.opacity(0.6))
                .frame(width: size, height: size)
                .overlay(Circle().strokeBorder(online ? BubuLimeSoft : Color.clear, lineWidth: 3).padding(-3))
        }
        .frame(width: size + 14, height: size + 14)
        .accessibilityHidden(true)
        .onAppear { start() }
        .onChange(of: online) { _, _ in start() }
    }

    private func start() {
        guard online, !reduceMotion else { pulse = false; return }
        withAnimation(.easeInOut(duration: 0.9).repeatForever(autoreverses: true)) { pulse = true }
    }
}
