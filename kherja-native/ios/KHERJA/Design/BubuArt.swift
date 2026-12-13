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

/// The board's violet car (viewBox 160 x 80). Width-driven: height = width / 2.
struct BubuCarArt: View {
    var width: CGFloat = 118

    private var body0: BubuViewBoxShape {
        BubuViewBoxShape(viewBox: artBox) { p in
            p.move(to: CGPoint(x: 14, y: 56))
            p.addCurve(to: CGPoint(x: 28, y: 39), control1: CGPoint(x: 14, y: 47), control2: CGPoint(x: 18, y: 41))
            p.addLine(to: CGPoint(x: 50, y: 35))
            p.addLine(to: CGPoint(x: 68, y: 21))
            p.addCurve(to: CGPoint(x: 83, y: 16), control1: CGPoint(x: 72, y: 18), control2: CGPoint(x: 77, y: 16))
            p.addLine(to: CGPoint(x: 105, y: 16))
            p.addCurve(to: CGPoint(x: 121, y: 23), control1: CGPoint(x: 112, y: 16), control2: CGPoint(x: 117, y: 18))
            p.addLine(to: CGPoint(x: 132, y: 36))
            p.addLine(to: CGPoint(x: 146, y: 39))
            p.addCurve(to: CGPoint(x: 156, y: 53), control1: CGPoint(x: 152, y: 41), control2: CGPoint(x: 156, y: 46))
            p.addLine(to: CGPoint(x: 156, y: 58))
            p.addCurve(to: CGPoint(x: 151, y: 63), control1: CGPoint(x: 156, y: 61), control2: CGPoint(x: 154, y: 63))
            p.addLine(to: CGPoint(x: 19, y: 63))
            p.addCurve(to: CGPoint(x: 14, y: 58), control1: CGPoint(x: 16, y: 63), control2: CGPoint(x: 14, y: 61))
            p.closeSubpath()
        }
    }

    private var window: BubuViewBoxShape {
        BubuViewBoxShape(viewBox: artBox) { p in
            p.move(to: CGPoint(x: 58, y: 35))
            p.addLine(to: CGPoint(x: 72, y: 23))
            p.addCurve(to: CGPoint(x: 82, y: 20), control1: CGPoint(x: 75, y: 21), control2: CGPoint(x: 78, y: 20))
            p.addLine(to: CGPoint(x: 102, y: 20))
            p.addCurve(to: CGPoint(x: 112, y: 25), control1: CGPoint(x: 106, y: 20), control2: CGPoint(x: 110, y: 22))
            p.addLine(to: CGPoint(x: 121, y: 35))
            p.closeSubpath()
        }
    }

    var body: some View {
        let scale = width / artBox.width
        ZStack {
            ellipseShape(80, 72, 66, 5).fill(BubuArtColor.shadow.opacity(0.16))
            body0.fill(LinearGradient(stops: [.init(color: BubuArtColor.bodyTop, location: 0),
                                              .init(color: BubuArtColor.violet, location: 0.55),
                                              .init(color: BubuArtColor.bodyBottom, location: 1)],
                                      startPoint: .top, endPoint: .bottom))
            window.fill(LinearGradient(colors: [BubuArtColor.glassTop, BubuArtColor.glassBottom],
                                       startPoint: .top, endPoint: .bottom))
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 90, y: 20)); p.addLine(to: CGPoint(x: 90, y: 35))
            }
            .stroke(BubuArtColor.violet, lineWidth: 3 * scale)
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 22, y: 45))
                p.addCurve(to: CGPoint(x: 142, y: 44), control1: CGPoint(x: 42, y: 42), control2: CGPoint(x: 112, y: 40))
            }
            .stroke(Color.white.opacity(0.45), style: StrokeStyle(lineWidth: 2 * scale, lineCap: .round))
            roundRectShape(138, 47, 9, 5, 2.5).fill(BubuLime)
            roundRectShape(15, 49, 7, 4, 2).fill(BubuArtColor.tail)
            BubuArtWheel(cx: 44, cy: 63, tyre: 12, hub: 6.5)
            BubuArtWheel(cx: 120, cy: 63, tyre: 12, hub: 6.5)
        }
        .frame(width: width, height: width / 2)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
    }
}

// MARK: - MOTO()

/// The board's violet motorcycle (viewBox 160 x 80).
struct BubuMotoArt: View {
    var width: CGFloat = 118

    var body: some View {
        let scale = width / artBox.width
        ZStack {
            ellipseShape(80, 73, 58, 4.5).fill(BubuArtColor.shadow.opacity(0.16))
            BubuArtWheel(cx: 40, cy: 58, tyre: 15, hub: 8)
            BubuArtWheel(cx: 122, cy: 58, tyre: 15, hub: 8)
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 40, y: 58))
                p.addLine(to: CGPoint(x: 58, y: 36))
                p.addLine(to: CGPoint(x: 92, y: 36))
                p.addLine(to: CGPoint(x: 106, y: 44))
                p.addLine(to: CGPoint(x: 122, y: 58))
            }
            .stroke(BubuArtColor.frame, style: StrokeStyle(lineWidth: 5 * scale, lineCap: .round, lineJoin: .round))
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 56, y: 38))
                p.addCurve(to: CGPoint(x: 86, y: 24), control1: CGPoint(x: 60, y: 28), control2: CGPoint(x: 70, y: 24))
                p.addLine(to: CGPoint(x: 98, y: 24))
                p.addCurve(to: CGPoint(x: 108, y: 33), control1: CGPoint(x: 104, y: 24), control2: CGPoint(x: 108, y: 28))
                p.addLine(to: CGPoint(x: 108, y: 38))
                p.addLine(to: CGPoint(x: 60, y: 38))
                p.closeSubpath()
            }
            .fill(LinearGradient(colors: [BubuArtColor.bodyTop, BubuArtColor.bodyBottom], startPoint: .top, endPoint: .bottom))
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 60, y: 28))
                p.addCurve(to: CGPoint(x: 94, y: 26), control1: CGPoint(x: 70, y: 24), control2: CGPoint(x: 84, y: 24))
            }
            .stroke(Color.white.opacity(0.5), style: StrokeStyle(lineWidth: 2 * scale, lineCap: .round))
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 108, y: 24))
                p.addLine(to: CGPoint(x: 118, y: 14))
                p.addLine(to: CGPoint(x: 128, y: 14))
            }
            .stroke(BubuArtColor.frame, style: StrokeStyle(lineWidth: 4 * scale, lineCap: .round))
            roundRectShape(124, 12, 9, 5, 2.5).fill(BubuLime)
            BubuViewBoxShape(viewBox: artBox) { p in
                p.move(to: CGPoint(x: 62, y: 34)); p.addLine(to: CGPoint(x: 90, y: 34))
            }
            .stroke(BubuLime, style: StrokeStyle(lineWidth: 3 * scale, lineCap: .round))
        }
        .frame(width: width, height: width / 2)
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityHidden(true)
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
                    ctx.fill(Path(CGRect(origin: .zero, size: Self.box)),
                             with: .color(Color(red: 237 / 255, green: 232 / 255, blue: 248 / 255)))
                    // River
                    var river = Path()
                    river.move(to: CGPoint(x: -20, y: 600))
                    river.addCurve(to: CGPoint(x: 240, y: 600), control1: CGPoint(x: 80, y: 560), control2: CGPoint(x: 140, y: 640))
                    river.addCurve(to: CGPoint(x: 420, y: 540), control1: CGPoint(x: 340, y: 560), control2: CGPoint(x: 380, y: 520))
                    river.addLine(to: CGPoint(x: 420, y: 700))
                    river.addCurve(to: CGPoint(x: 200, y: 740), control1: CGPoint(x: 340, y: 690), control2: CGPoint(x: 300, y: 760))
                    river.addCurve(to: CGPoint(x: -20, y: 730), control1: CGPoint(x: 100, y: 720), control2: CGPoint(x: 40, y: 700))
                    river.closeSubpath()
                    ctx.fill(river, with: .color(Color(red: 220 / 255, green: 211 / 255, blue: 250 / 255)))
                    // Parks
                    let park = Color(red: 230 / 255, green: 247 / 255, blue: 201 / 255)
                    ctx.fill(Path(roundedRect: CGRect(x: 230, y: 230, width: 110, height: 98), cornerRadius: 18), with: .color(park))
                    ctx.fill(Path(roundedRect: CGRect(x: 30, y: 330, width: 80, height: 74), cornerRadius: 14), with: .color(park))
                    // Blocks
                    let block = Color(red: 247 / 255, green: 244 / 255, blue: 254 / 255)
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
                    let dash = Color(red: 226 / 255, green: 218 / 255, blue: 246 / 255)
                    for road in [a, d] {
                        ctx.stroke(road, with: .color(dash), style: StrokeStyle(lineWidth: 2, dash: [6, 8]))
                    }
                }
                if let r = route {
                    let path = routePath(r).applying(t)
                    path.stroke(BubuArtColor.violet.opacity(0.25), style: StrokeStyle(lineWidth: 16 * s, lineCap: .round))
                    path.trim(from: 0, to: drawn)
                        .stroke(BubuArtColor.violet, style: StrokeStyle(lineWidth: 6 * s, lineCap: .round))
                    let end = r.end.applying(t)
                    ZStack {
                        Circle().fill(BubuColor.textPrimary).frame(width: 26 * s, height: 26 * s)
                        Circle().fill(BubuLime).frame(width: 10 * s, height: 10 * s)
                    }
                    .offset(y: pinIn ? 0 : -30)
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
        withAnimation(.timingCurve(0.6, 0, 0.2, 1, duration: 1.4).delay(0.35)) { drawn = 1 }
        withAnimation(.spring(response: 0.45, dampingFraction: 0.55).delay(1.6)) { pinIn = true }
    }
}

// MARK: - Motion pieces

/// Three violet rings pinging out from a point (board "ring" a/b/c, 2.4 s, .8 s apart). Hidden with Reduce Motion.
struct BubuRadarPing: View {
    var color: Color = BubuColor.navy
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

/// Violet glass disc that pops in, then a white check draws (board "bounce" + "ckpath").
struct BubuCheckBadge: View {
    var size: CGFloat = 104
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var popped = false
    @State private var drawn: CGFloat = 0

    var body: some View {
        ZStack {
            Circle().fill(Color.clear).bubuVioletGlass(Circle())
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
            withAnimation(.spring(response: 0.5, dampingFraction: 0.55).delay(0.1)) { popped = true }
            withAnimation(.easeOut(duration: 0.5).delay(0.55)) { drawn = 1 }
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
                withAnimation(.spring(response: 0.42, dampingFraction: 0.5).delay(delay)) { shown = true }
            }
    }
}

extension View {
    /// Board "pop" (scale 0 -> 1 with overshoot) after `delay` seconds.
    func bubuPop(delay: Double = 0.7) -> some View { modifier(BubuPopModifier(delay: delay)) }
}

/// Five star buttons that pop in sequence (board .st, 80 ms apart from .9 s). Selected stars are violet glass orbs.
struct BubuStarRating: View {
    @Binding var rating: Int
    var size: CGFloat = 44

    var body: some View {
        HStack(spacing: 8) {
            ForEach(1...5, id: \.self) { i in
                Button(action: {
                    BubuHaptics.tap()
                    rating = i
                }) {
                    BubuOrb(icon: "star", on: i <= rating, size: size, filled: i <= rating)
                }
                .buttonStyle(BubuPressStyle(pressedScale: 0.9))
                .accessibilityLabel("\(i)")
                .accessibilityAddTraits(i == rating ? [.isSelected] : [])
                .bubuPop(delay: 0.9 + Double(i - 1) * 0.08)
            }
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
