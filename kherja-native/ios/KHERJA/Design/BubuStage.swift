import SwiftUI
import UIKit

// BUBU "purple stage" building blocks (approved board bubu-pitch v3 + design/MOTION_STAGE.md).
// Deep purple = scenes and primary buttons, white = working sheets, soft lilac light, lime ONLY for the chosen thing
// and compact actions (dark text on lime), electric purple for prices / numbers / eyebrows.
// Every animation reads Reduce Motion: entrances become a 150 ms crossfade and every loop stops.
// NOT VERIFIED (needs macOS): never compiled against the iOS SDK nor rendered here.

// MARK: - Motion tokens (MOTION_STAGE.md "Tokens")

enum BubuStageMotion {
    /// Every tappable card and button scales to 0.97 while pressed.
    static let pressScale: CGFloat = 0.97
    /// Entrance rise (blocks rise 16 pt and fade in).
    static let rise: CGFloat = 16
    /// 60 ms between blocks, at most 6 blocks.
    static let staggerStep: Double = 0.06
    static let maxStaggerBlocks = 6
    /// "You are here" ring, online ring: every 2.4 s.
    static let pulsePeriod: Double = 2.4
    /// Stage ambience: the lilac light drifts 12 pt back and forth over 6 s.
    static let ambiencePeriod: Double = 6
    static let ambienceDrift: CGFloat = 12

    /// ease.stage = cubic-bezier(0.2, 0.8, 0.2, 1): entrances, route drawing.
    static func stage(_ duration: Double) -> Animation { .timingCurve(0.2, 0.8, 0.2, 1, duration: duration) }
    /// ease.exit = cubic-bezier(0.4, 0, 1, 1): things leaving.
    static func exit(_ duration: Double) -> Animation { .timingCurve(0.4, 0, 1, 1, duration: duration) }
    /// spring.pop: selection, badges, pins.
    static var pop: Animation { .spring(response: 0.38, dampingFraction: 0.72) }
    /// spring.sheet: bottom sheets, nav indicator.
    static var sheet: Animation { .spring(response: 0.5, dampingFraction: 0.82) }
    /// dur.press 120 ms.
    static var press: Animation { .easeOut(duration: 0.12) }
    /// dur.short 220 ms: toggles, chips, focus ring.
    static var short: Animation { stage(0.22) }
    /// dur.medium 360 ms: cards rising.
    static var medium: Animation { stage(0.36) }
    /// dur.long 600 ms: numbers counting, screen entrance total.
    static var long: Animation { stage(0.6) }
    /// Reduce Motion replacement for every entrance.
    static var reducedFade: Animation { .easeInOut(duration: 0.15) }

    /// Block `index` of a screen entrance (60 ms apart, capped at 6 blocks).
    static func entrance(_ index: Int) -> Animation {
        stage(0.36).delay(Double(min(max(index, 0), maxStaggerBlocks)) * staggerStep)
    }

    /// Loops are also off in Low Power Mode (battery saver).
    static var loopsAllowed: Bool { !ProcessInfo.processInfo.isLowPowerModeEnabled }
}

// MARK: - Stage scene background (deep purple + lilac light)

/// Deep purple stage with the lilac light (top leading) and the electric glow (trailing), plus the lilac floor light.
/// The lights drift 12 pt over 6 s ("Stage ambience"); still with Reduce Motion or in Low Power Mode.
struct BubuStageBackground: View {
    var floorLight: Bool = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var drift = false

    var body: some View {
        GeometryReader { geo in
            let w = geo.size.width
            let h = geo.size.height
            let d: CGFloat = drift ? BubuStageMotion.ambienceDrift : -BubuStageMotion.ambienceDrift
            ZStack {
                BubuColor.stageDeep
                glow(BubuColor.lilac, alpha: 0.40, diameter: w * 0.95)
                    .position(x: w * 0.02, y: h * 0.06)
                    .offset(x: d)
                glow(BubuColor.electric, alpha: 0.55, diameter: w * 0.95)
                    .position(x: w * 1.0, y: h * 0.55)
                    .offset(x: -d)
                if floorLight {
                    Ellipse()
                        .fill(RadialGradient(colors: [BubuColor.lilac.opacity(0.55), BubuColor.lilac.opacity(0)],
                                             center: .center, startRadius: 0, endRadius: w * 0.75))
                        .frame(width: w * 1.5, height: 300)
                        .position(x: w / 2, y: h + 40)
                }
            }
        }
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .onAppear {
            guard !reduceMotion, BubuStageMotion.loopsAllowed, !drift else { return }
            withAnimation(.easeInOut(duration: BubuStageMotion.ambiencePeriod / 2).repeatForever(autoreverses: true)) {
                drift = true
            }
        }
    }

    private func glow(_ color: Color, alpha: Double, diameter: CGFloat) -> some View {
        Circle()
            .fill(RadialGradient(colors: [color.opacity(alpha), color.opacity(0)],
                                 center: .center, startRadius: 0, endRadius: diameter / 2))
            .frame(width: diameter, height: diameter)
    }
}

// MARK: - Vehicles (board SVG symbols #car-side, #moto-side, #car-top; viewBox 150 x 64 / 22 x 36)

private enum BubuVehicleDrawing {
    static let sideBox = CGSize(width: 150, height: 64)
    static let bodyTop = Color(bubuHex: 0x6A3FE6)

    /// Aspect-fit the viewBox into `size` (centred), like preserveAspectRatio xMidYMid meet.
    static func fit(_ ctx: inout GraphicsContext, _ size: CGSize, box: CGSize) {
        let s = min(size.width / box.width, size.height / box.height)
        ctx.translateBy(x: (size.width - box.width * s) / 2, y: (size.height - box.height * s) / 2)
        ctx.scaleBy(x: s, y: s)
    }

    static func bodyShading(top: CGFloat, bottom: CGFloat) -> GraphicsContext.Shading {
        .linearGradient(Gradient(colors: [bodyTop, BubuColor.stageDeep]),
                        startPoint: CGPoint(x: 0, y: top), endPoint: CGPoint(x: 0, y: bottom))
    }

    static func glassShading(_ from: CGPoint, _ to: CGPoint) -> GraphicsContext.Shading {
        .linearGradient(Gradient(colors: [Color.white.opacity(0.95), BubuColor.lilac.opacity(0.95)]),
                        startPoint: from, endPoint: to)
    }

    static func circle(_ cx: CGFloat, _ cy: CGFloat, _ r: CGFloat) -> Path {
        Path(ellipseIn: CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2))
    }

    static func car(_ ctx: inout GraphicsContext, _ size: CGSize) {
        fit(&ctx, size, box: sideBox)
        // Ground shadow
        ctx.fill(Path(ellipseIn: CGRect(x: 14, y: 53, width: 124, height: 10)), with: .color(BubuColor.ink.opacity(0.16)))
        // Body: M12 44c0-9 6-14 17-15l16-1 15-14c4-4 8-5 14-5h26c6 0 10 2 14 7l11 12c12 1 19 5 19 13v6c0 3-2 5-5 5H17c-3 0-5-2-5-5z
        let body = Path { p in
            p.move(to: CGPoint(x: 12, y: 44))
            p.addCurve(to: CGPoint(x: 29, y: 29), control1: CGPoint(x: 12, y: 35), control2: CGPoint(x: 18, y: 30))
            p.addLine(to: CGPoint(x: 45, y: 28))
            p.addLine(to: CGPoint(x: 60, y: 14))
            p.addCurve(to: CGPoint(x: 74, y: 9), control1: CGPoint(x: 64, y: 10), control2: CGPoint(x: 68, y: 9))
            p.addLine(to: CGPoint(x: 100, y: 9))
            p.addCurve(to: CGPoint(x: 114, y: 16), control1: CGPoint(x: 106, y: 9), control2: CGPoint(x: 110, y: 11))
            p.addLine(to: CGPoint(x: 125, y: 28))
            p.addCurve(to: CGPoint(x: 144, y: 41), control1: CGPoint(x: 137, y: 29), control2: CGPoint(x: 144, y: 33))
            p.addLine(to: CGPoint(x: 144, y: 47))
            p.addCurve(to: CGPoint(x: 139, y: 52), control1: CGPoint(x: 144, y: 50), control2: CGPoint(x: 142, y: 52))
            p.addLine(to: CGPoint(x: 17, y: 52))
            p.addCurve(to: CGPoint(x: 12, y: 47), control1: CGPoint(x: 14, y: 52), control2: CGPoint(x: 12, y: 50))
            p.closeSubpath()
        }
        ctx.fill(body, with: bodyShading(top: 9, bottom: 52))
        // Rear window: M52 28l13-13c2-2 4-3 8-3h12v16z
        let rear = Path { p in
            p.move(to: CGPoint(x: 52, y: 28))
            p.addLine(to: CGPoint(x: 65, y: 15))
            p.addCurve(to: CGPoint(x: 73, y: 12), control1: CGPoint(x: 67, y: 13), control2: CGPoint(x: 69, y: 12))
            p.addLine(to: CGPoint(x: 85, y: 12))
            p.addLine(to: CGPoint(x: 85, y: 28))
            p.closeSubpath()
        }
        ctx.fill(rear, with: glassShading(CGPoint(x: 52, y: 12), CGPoint(x: 85, y: 28)))
        // Front window: M90 12h11c4 0 7 2 10 6l8 10H90z
        let front = Path { p in
            p.move(to: CGPoint(x: 90, y: 12))
            p.addLine(to: CGPoint(x: 101, y: 12))
            p.addCurve(to: CGPoint(x: 111, y: 18), control1: CGPoint(x: 105, y: 12), control2: CGPoint(x: 108, y: 14))
            p.addLine(to: CGPoint(x: 119, y: 28))
            p.addLine(to: CGPoint(x: 90, y: 28))
            p.closeSubpath()
        }
        ctx.fill(front, with: glassShading(CGPoint(x: 90, y: 12), CGPoint(x: 119, y: 28)))
        // Door line and side highlight
        ctx.stroke(Path { p in p.move(to: CGPoint(x: 88, y: 30)); p.addLine(to: CGPoint(x: 88, y: 50)) },
                   with: .color(Color.white.opacity(0.22)), lineWidth: 1.5)
        ctx.stroke(Path { p in p.move(to: CGPoint(x: 26, y: 34)); p.addLine(to: CGPoint(x: 132, y: 34)) },
                   with: .color(Color.white.opacity(0.28)), style: StrokeStyle(lineWidth: 2, lineCap: .round))
        // Head light (lime) and tail light (lilac)
        ctx.fill(Path(roundedRect: CGRect(x: 134, y: 35, width: 7, height: 5), cornerRadius: 2), with: .color(BubuColor.lime))
        ctx.fill(Path(roundedRect: CGRect(x: 12, y: 35, width: 5, height: 5), cornerRadius: 2), with: .color(BubuColor.lilac))
        // Wheels
        for cx in [CGFloat(40), CGFloat(116)] {
            ctx.fill(circle(cx, 50, 11), with: .color(BubuColor.ink))
            ctx.fill(circle(cx, 50, 5), with: .color(BubuColor.lilac))
        }
    }

    static func moto(_ ctx: inout GraphicsContext, _ size: CGSize) {
        fit(&ctx, size, box: sideBox)
        ctx.fill(Path(ellipseIn: CGRect(x: 16, y: 53, width: 116, height: 10)), with: .color(BubuColor.ink.opacity(0.16)))
        // Wheels
        for cx in [CGFloat(34), CGFloat(116)] {
            ctx.stroke(circle(cx, 46, 13), with: .color(BubuColor.ink), lineWidth: 6)
            ctx.fill(circle(cx, 46, 4), with: .color(BubuColor.lilac))
        }
        // Frame: M34 46l22-16h36l24 16
        ctx.stroke(Path { p in
            p.move(to: CGPoint(x: 34, y: 46))
            p.addLine(to: CGPoint(x: 56, y: 30))
            p.addLine(to: CGPoint(x: 92, y: 30))
            p.addLine(to: CGPoint(x: 116, y: 46))
        }, with: .color(BubuColor.stageDeep), style: StrokeStyle(lineWidth: 5, lineCap: .round, lineJoin: .round))
        // Tank: M52 30c6-11 24-14 42-9l10 9z
        let tank = Path { p in
            p.move(to: CGPoint(x: 52, y: 30))
            p.addCurve(to: CGPoint(x: 94, y: 21), control1: CGPoint(x: 58, y: 19), control2: CGPoint(x: 76, y: 16))
            p.addLine(to: CGPoint(x: 104, y: 30))
            p.closeSubpath()
        }
        ctx.fill(tank, with: bodyShading(top: 17, bottom: 30))
        // Seat: M40 27l26-5 4 6-28 4z
        ctx.fill(Path { p in
            p.move(to: CGPoint(x: 40, y: 27))
            p.addLine(to: CGPoint(x: 66, y: 22))
            p.addLine(to: CGPoint(x: 70, y: 28))
            p.addLine(to: CGPoint(x: 42, y: 32))
            p.closeSubpath()
        }, with: .color(BubuColor.ink))
        // Fork, handlebar, head light, lilac side stripe
        ctx.stroke(Path { p in p.move(to: CGPoint(x: 116, y: 46)); p.addLine(to: CGPoint(x: 104, y: 16)) },
                   with: .color(BubuColor.stageDeep), style: StrokeStyle(lineWidth: 5, lineCap: .round))
        ctx.stroke(Path { p in p.move(to: CGPoint(x: 100, y: 14)); p.addLine(to: CGPoint(x: 112, y: 11)) },
                   with: .color(BubuColor.ink), style: StrokeStyle(lineWidth: 4, lineCap: .round))
        ctx.fill(circle(110, 23, 5), with: .color(BubuColor.lime))
        ctx.stroke(Path { p in p.move(to: CGPoint(x: 44, y: 41)); p.addLine(to: CGPoint(x: 72, y: 41)) },
                   with: .color(BubuColor.lilac), style: StrokeStyle(lineWidth: 4, lineCap: .round))
    }

    /// Top-down car marker (#car-top / #car-top-lime), viewBox 22 x 36.
    static func carTop(_ ctx: inout GraphicsContext, _ size: CGSize, lime: Bool) {
        fit(&ctx, size, box: CGSize(width: 22, height: 36))
        let bodyColor = lime ? BubuColor.lime : BubuColor.stageDeep
        let glassColor = lime ? BubuColor.stageDeep : BubuColor.lilac
        ctx.fill(Path(roundedRect: CGRect(x: 2, y: 1, width: 18, height: 34), cornerRadius: 8), with: .color(bodyColor))
        ctx.fill(Path(roundedRect: CGRect(x: 5, y: 8, width: 12, height: 7), cornerRadius: 3), with: .color(glassColor))
        ctx.fill(Path(roundedRect: CGRect(x: 5, y: 24, width: 12, height: 5), cornerRadius: 2.5),
                 with: .color(glassColor.opacity(0.7)))
        if !lime {
            ctx.fill(Path(roundedRect: CGRect(x: 4, y: 1.5, width: 4, height: 2.5), cornerRadius: 1), with: .color(BubuColor.lime))
            ctx.fill(Path(roundedRect: CGRect(x: 14, y: 1.5, width: 4, height: 2.5), cornerRadius: 1), with: .color(BubuColor.lime))
        }
    }
}

/// Side-view car (board #car-side). Aspect 150:64; give it a width or a height. Mirrors in RTL (faces the reading way).
struct BubuCarSide: View {
    var body: some View {
        Canvas { ctx, size in BubuVehicleDrawing.car(&ctx, size) }
            .aspectRatio(150.0 / 64.0, contentMode: .fit)
            .flipsForRightToLeftLayoutDirection(true)
            .accessibilityHidden(true)
    }
}

/// Side-view motorcycle (board #moto-side). Aspect 150:64. Mirrors in RTL.
struct BubuMotoSide: View {
    var body: some View {
        Canvas { ctx, size in BubuVehicleDrawing.moto(&ctx, size) }
            .aspectRatio(150.0 / 64.0, contentMode: .fit)
            .flipsForRightToLeftLayoutDirection(true)
            .accessibilityHidden(true)
    }
}

/// Car or motorcycle side view for a vehicle type.
struct BubuVehicleSide: View {
    let type: VehicleType

    var body: some View {
        if type == .motorcycle {
            BubuMotoSide()
        } else {
            BubuCarSide()
        }
    }
}

/// Top-down car marker for maps (22 x 36). `lime` = the rider's own driver.
struct BubuCarTop: View {
    var lime: Bool = false

    var body: some View {
        Canvas { ctx, size in BubuVehicleDrawing.carTop(&ctx, size, lime: lime) }
            .frame(width: 20, height: 33)
            .shadow(color: BubuColor.stageDeep.opacity(0.4), radius: 3, x: 0, y: 5)
            .accessibilityHidden(true)
    }
}

/// Car that drives gently back and forth (board `.drive`, 6 s). Still with Reduce Motion / Low Power Mode.
struct BubuDrivingVehicle: View {
    var type: VehicleType = .car
    var width: CGFloat = 150
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var forward = false

    var body: some View {
        BubuVehicleSide(type: type)
            .frame(width: width)
            .offset(x: forward ? 10 : -10)
            .onAppear {
                guard !reduceMotion, BubuStageMotion.loopsAllowed, !forward else { return }
                withAnimation(.easeInOut(duration: 3).repeatForever(autoreverses: true)) { forward = true }
            }
    }
}

// MARK: - Logo lockup

/// Board `.logo`: lime rounded tile with the BUBU B mark in deep purple + the "bubu" wordmark.
struct BubuLogoLockup: View {
    /// White wordmark on a stage scene, deep purple on a white sheet.
    var onStage: Bool = true
    var tile: CGFloat = 30

    var body: some View {
        HStack(spacing: 8) {
            ZStack {
                RoundedRectangle(cornerRadius: tile / 3, style: .continuous).fill(BubuColor.lime)
                BubuLogoShape()
                    .fill(BubuColor.stageDeep, style: FillStyle(eoFill: true))
                    .padding(tile * 0.2)
            }
            .frame(width: tile, height: tile)
            Text("bubu")
                .font(BubuFont.font(size: tile * 0.7, weight: 700, arabic: false))
                .foregroundColor(onStage ? .white : BubuColor.stageDeep)
        }
        .environment(\.layoutDirection, .leftToRight)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("BUBU")
    }
}

// MARK: - Type pieces

/// Space Mono uppercase eyebrow ("VOTRE CHAUFFEUR", "DEMANDES"). Arabic falls back to Readex Pro (no Arabic in Space Mono).
struct BubuEyebrow: View {
    let text: String
    var color: Color = BubuColor.electric
    var size: CGFloat = 12
    @Environment(\.locale) private var locale

    init(_ text: String, color: Color = BubuColor.electric, size: CGFloat = 12) {
        self.text = text
        self.color = color
        self.size = size
    }

    var body: some View {
        Group {
            if BubuFont.isArabic(locale) {
                Text(text).font(BubuFont.font(size: size + 1, weight: 600, arabic: true))
            } else {
                Text(text.uppercased()).font(BubuFont.mono(size: size)).tracking(0.3)
            }
        }
        .foregroundColor(color)
        .lineLimit(1)
        .accessibilityAddTraits(.isHeader)
    }
}

/// Board `.display`: big two-line title, the second line in lilac (or `accent`).
struct BubuDisplayTitle: View {
    let line1: String
    var line2: String? = nil
    var size: CGFloat = 40
    var color: Color = .white
    var accent: Color = BubuColor.lilac
    var alignment: TextAlignment = .leading

    var body: some View {
        VStack(alignment: alignment == .center ? .center : .leading, spacing: 0) {
            Text(line1)
            if let line2 = line2 {
                Text(line2).foregroundColor(accent)
            }
        }
        .font(BubuFont.font(size: size, weight: 700, arabic: false))
        .foregroundColor(color)
        .multilineTextAlignment(alignment)
        .lineLimit(3)
        .minimumScaleFactor(0.7)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

// MARK: - Surfaces

extension View {
    /// Floating white glass (board `.orb` / `.gpill`): white 84 %, thin material, white edge, soft deep purple float.
    func bubuFloatingGlass<S: InsettableShape>(_ shape: S, opacity: Double = 0.84) -> some View {
        self
            .background(shape.fill(Color.white.opacity(opacity)))
            .background(shape.fill(.ultraThinMaterial))
            .overlay(shape.strokeBorder(Color.white.opacity(0.95), lineWidth: 1))
            .clipShape(shape)
            .shadow(color: BubuColor.stageDeep.opacity(0.26), radius: 13, x: 0, y: 12)
    }

    /// Translucent card on a stage scene (board rgba(255,255,255,.12-.18) with a white hairline).
    func bubuStageGlass<S: InsettableShape>(_ shape: S, opacity: Double = 0.14) -> some View {
        self
            .background(shape.fill(Color.white.opacity(opacity)))
            .overlay(shape.strokeBorder(Color.white.opacity(0.18), lineWidth: 1))
    }

    /// The search / composer focus treatment: 2 pt lilac outline 2 pt outside + soft lilac glow.
    /// `focused` grows the ring from 0 to 2 pt offset and widens the glow (220 ms, MOTION_STAGE "Composer focus").
    func bubuComposerGlow(radius: CGFloat, focused: Bool = true) -> some View {
        modifier(BubuComposerGlow(radius: radius, focused: focused, idleGlow: true))
    }

    /// Text fields: the lilac ring + glow only while `on` (focused); nothing at rest.
    func bubuComposerGlowIf(_ on: Bool, radius: CGFloat) -> some View {
        modifier(BubuComposerGlow(radius: radius, focused: on, idleGlow: false))
    }
}

private struct BubuComposerGlow: ViewModifier {
    let radius: CGFloat
    let focused: Bool
    let idleGlow: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func body(content: Content) -> some View {
        content
            .overlay(
                RoundedRectangle(cornerRadius: radius + (focused ? 4 : 0), style: .continuous)
                    .stroke(BubuColor.lilac, lineWidth: 2)
                    .padding(focused ? -4 : 0)
                    .opacity(focused ? 1 : 0)
                    .allowsHitTesting(false))
            .shadow(color: BubuColor.lilac.opacity(focused ? 0.55 : (idleGlow ? 0.3 : 0)), radius: focused ? 22 : 12,
                    x: 0, y: focused ? 18 : 10)
            .animation(reduceMotion ? nil : BubuStageMotion.short, value: focused)
    }
}

/// Small sheet grip (board `.handle`).
struct BubuSheetHandle: View {
    var body: some View {
        Capsule().fill(BubuColor.lavender)
            .frame(width: 42, height: 5)
            .frame(maxWidth: .infinity)
            .accessibilityHidden(true)
    }
}

/// White working sheet with 32 pt top corners over a map / scene. Slides up with spring.sheet on first appearance.
struct BubuStageSheet<Content: View>: View {
    var showsHandle: Bool = true
    private let content: Content
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var shown = false

    init(showsHandle: Bool = true, @ViewBuilder content: () -> Content) {
        self.showsHandle = showsHandle
        self.content = content()
    }

    var body: some View {
        let shape = UnevenRoundedRectangle(topLeadingRadius: 32, topTrailingRadius: 32, style: .continuous)
        VStack(alignment: .leading, spacing: 12) {
            if showsHandle { BubuSheetHandle() }
            content
        }
        .padding(.horizontal, 18)
        .padding(.top, 10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(shape.fill(Color.white).ignoresSafeArea(edges: .bottom))
        .shadow(color: BubuColor.stageDeep.opacity(0.22), radius: 25, x: 0, y: -12)
        .offset(y: shown || reduceMotion ? 0 : 320)
        .opacity(shown || !reduceMotion ? 1 : 0)
        .onAppear {
            guard !shown else { return }
            if reduceMotion {
                withAnimation(BubuStageMotion.reducedFade) { shown = true }
            } else {
                withAnimation(BubuStageMotion.sheet) { shown = true }
            }
        }
    }
}

// MARK: - Buttons

/// Round icon button (board `.circ`): lavender (default), deep purple, or translucent on a stage scene.
enum BubuCircleStyle { case lavender, deep, stage, white }

struct BubuCircleButton: View {
    let icon: String
    var style: BubuCircleStyle = .lavender
    var size: CGFloat = 42
    var mirror: Bool = false
    var accessibilityText: String
    let action: () -> Void

    init(_ icon: String, style: BubuCircleStyle = .lavender, size: CGFloat = 42, mirror: Bool = false,
         accessibilityText: String, action: @escaping () -> Void) {
        self.icon = icon
        self.style = style
        self.size = size
        self.mirror = mirror
        self.accessibilityText = accessibilityText
        self.action = action
    }

    private var fill: Color {
        switch style {
        case .lavender: return BubuColor.lavender
        case .deep: return BubuColor.stageDeep
        case .stage: return Color.white.opacity(0.18)
        case .white: return Color.white
        }
    }

    private var glyph: Color {
        switch style {
        case .lavender, .white: return BubuColor.stageDeep
        case .deep, .stage: return .white
        }
    }

    var body: some View {
        Button(action: {
            BubuHaptics.tap()
            action()
        }) {
            ZStack {
                Circle().fill(fill)
                if style == .stage {
                    Circle().strokeBorder(Color.white.opacity(0.22), lineWidth: 1)
                }
                BubuIcon(icon, size: size * 0.46, tint: glyph, mirror: mirror)
            }
            .frame(width: size, height: size)
            .frame(minWidth: 44, minHeight: 44)
            .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(accessibilityText)
    }
}

/// Floating "BUBU AI" deep capsule with the lilac spark circle (home, over the map).
struct BubuAICapsule: View {
    let action: () -> Void

    var body: some View {
        Button(action: {
            BubuHaptics.tap()
            action()
        }) {
            HStack(spacing: 10) {
                ZStack {
                    Circle().fill(BubuColor.lilac)
                    BubuIcon("auto_awesome", size: 17, tint: BubuColor.stageDeep)
                }
                .frame(width: 36, height: 36)
                Text(L("ai.title"))
                    .font(BubuFont.font(size: 14, weight: 700, arabic: false))
                    .foregroundColor(.white)
                    .lineLimit(1)
            }
            .padding(.leading, 6)
            .padding(.trailing, 16)
            .frame(height: 48)
            .background(Capsule().fill(BubuColor.stageDeep))
            .overlay(Capsule().strokeBorder(Color.white.opacity(0.18), lineWidth: 1))
            .shadow(color: BubuColor.stageDeep.opacity(0.45), radius: 13, x: 0, y: 12)
            .contentShape(Capsule())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L("ai.fab"))
    }
}

// MARK: - Selection pieces

/// Deep purple tick with a lime check (board `.tile .tick`); scales in from 0 with spring.pop.
struct BubuSelectionTick: View {
    var size: CGFloat = 24

    var body: some View {
        ZStack {
            Circle().fill(BubuColor.stageDeep)
            BubuIcon("check", size: size * 0.62, tint: BubuColor.lime)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// Runs the MOTION_STAGE "Selection pop": the card springs from 0.97 to 1 when it becomes selected.
private struct BubuSelectionPop: ViewModifier {
    let selected: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var scale: CGFloat = 1

    func body(content: Content) -> some View {
        content
            .scaleEffect(scale)
            .onChange(of: selected) { _, isSelected in
                guard isSelected, !reduceMotion else { return }
                var t = SwiftUI.Transaction()
                t.disablesAnimations = true
                withTransaction(t) { scale = 0.97 }
                withAnimation(BubuStageMotion.pop) { scale = 1 }
            }
    }
}

extension View {
    /// Selection pop (card springs 0.97 -> 1 when `selected` turns true). Nothing with Reduce Motion.
    func bubuSelectionPop(_ selected: Bool) -> some View { modifier(BubuSelectionPop(selected: selected)) }
}

/// Home tile: side-view vehicle, bold title, caption. Selected = lime with the deep tick; otherwise lavender.
struct BubuVehicleTile: View {
    let type: VehicleType
    let title: String
    var caption: String? = nil
    let selected: Bool
    let action: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        Button(action: action) {
            VStack(alignment: .leading, spacing: 2) {
                BubuVehicleSide(type: type)
                    .frame(height: 46)
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, 6)
                Text(title)
                    .font(BubuFont.font(size: 17, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.ink)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                if let caption = caption {
                    Text(caption).bubuText(.bodySm, color: selected ? BubuColor.ink : BubuColor.textSecondary).lineLimit(1)
                }
            }
            .padding(12)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(selected ? BubuColor.lime : BubuColor.lavender))
            .overlay(alignment: .topTrailing) {
                if selected {
                    BubuSelectionTick()
                        .padding(10)
                        .transition(reduceMotion ? .opacity : .scale(scale: 0.01).combined(with: .opacity))
                }
            }
            .contentShape(shape)
            .animation(reduceMotion ? nil : BubuStageMotion.short, value: selected)
            .bubuSelectionPop(selected)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(title)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

/// Saved place chip (board `.place`): tint capsule, white icon circle, name.
struct BubuPlaceChip: View {
    let icon: String
    var title: String? = nil
    var accessibilityText: String? = nil
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                ZStack {
                    Circle().fill(Color.white)
                    Circle().strokeBorder(BubuColor.lavender, lineWidth: 1)
                    BubuIcon(icon, size: 16, tint: BubuColor.electric)
                }
                .frame(width: 30, height: 30)
                if let title = title {
                    Text(title).bubuText(.label, color: BubuColor.ink).lineLimit(1)
                }
            }
            .padding(.leading, 6)
            .padding(.trailing, title == nil ? 6 : 16)
            .frame(height: 42)
            .background(Capsule().fill(BubuColor.tint))
            .overlay(Capsule().strokeBorder(BubuColor.lavender, lineWidth: 1))
            .contentShape(Capsule())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(title ?? accessibilityText ?? "")
    }
}

/// Filter / sort chip: deep purple when on, lavender when off (driver requests, earnings periods).
struct BubuFilterChip: View {
    let title: String
    let on: Bool
    let action: () -> Void

    var body: some View {
        Button(action: {
            BubuHaptics.tap()
            action()
        }) {
            Text(title)
                .bubuText(.labelMd, color: on ? .white : BubuColor.stageDeep)
                .lineLimit(1)
                .padding(.horizontal, 12)
                .frame(height: 36)
                .background(Capsule().fill(on ? BubuColor.stageDeep : BubuColor.lavender))
                .contentShape(Capsule())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityAddTraits(on ? [.isSelected] : [])
    }
}

// MARK: - Search field (home sheet)

/// Board `.search`: white field, lilac 2 pt outline + soft electric glow, electric search glyph, deep "go" circle.
struct BubuSearchField: View {
    let placeholder: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 12) {
                BubuIcon("search", size: 22, tint: BubuColor.electric)
                Text(placeholder)
                    .bubuText(.bodyLg, color: BubuColor.textSecondary)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                ZStack {
                    Circle().fill(BubuColor.stageDeep)
                    BubuIcon("arrow_forward", size: 18, tint: .white, mirror: true)
                }
                .frame(width: 42, height: 42)
            }
            .padding(.leading, 18)
            .padding(.trailing, 8)
            .frame(height: 58)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(Color.white))
            .bubuComposerGlow(radius: 18)
            .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(placeholder)
    }
}

// MARK: - Online switch (driver)

/// Expanding ring used by the online switch and the "you are here" dot (every 2.4 s). Only inserted when motion is on.
struct BubuPulseRing: View {
    var color: Color
    var size: CGFloat
    /// How far the ring travels outside `size` (pt per side).
    var spread: CGFloat
    var filled: Bool = false
    var startOpacity: Double = 0.65
    @State private var on = false

    var body: some View {
        Group {
            if filled {
                Circle().fill(color)
            } else {
                Circle().stroke(color, lineWidth: 2)
            }
        }
        .frame(width: size, height: size)
        .scaleEffect(on ? (size + spread * 2) / max(size, 1) : 1)
        .opacity(on ? 0 : startOpacity)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
        .onAppear {
            guard !on else { return }
            withAnimation(.easeOut(duration: BubuStageMotion.pulsePeriod).repeatForever(autoreverses: false)) { on = true }
        }
    }
}

/// Driver online switch (board): lime track + deep knob when online, with a lime ring pulsing every 2.4 s.
/// The knob springs across (spring.pop). Reduce Motion / Low Power Mode: no ring, the knob still moves (no spring).
struct BubuStageSwitch: View {
    let isOn: Bool
    /// On a stage scene the off track is translucent white; on a white sheet it is lavender.
    var onStage: Bool = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack(alignment: isOn ? .trailing : .leading) {
            Capsule().fill(isOn ? BubuColor.lime : (onStage ? Color.white.opacity(0.22) : BubuColor.lavender))
            ZStack {
                if isOn && !reduceMotion && BubuStageMotion.loopsAllowed {
                    BubuPulseRing(color: BubuColor.lime, size: 26, spread: 8)
                }
                Circle().fill(isOn ? BubuColor.stageDeep : Color.white).frame(width: 26, height: 26)
            }
            .padding(3)
        }
        .frame(width: 54, height: 32)
        .animation(reduceMotion ? nil : BubuStageMotion.pop, value: isOn)
        .accessibilityHidden(true)
    }
}

// MARK: - Map life

/// "You are here": electric dot with a white edge and a ring pulsing 0 -> 22 pt, alpha 0.35 -> 0, every 2.4 s.
struct BubuYouAreHereDot: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            if !reduceMotion && BubuStageMotion.loopsAllowed {
                BubuPulseRing(color: BubuColor.electric, size: 22, spread: 22, filled: true, startOpacity: 0.35)
            }
            Circle().fill(BubuColor.electric).frame(width: 22, height: 22)
                .overlay(Circle().strokeBorder(Color.white, lineWidth: 4))
                .shadow(color: BubuColor.stageDeep.opacity(0.4), radius: 7, x: 0, y: 6)
        }
        .frame(width: 66, height: 66)
        .accessibilityHidden(true)
    }
}

// MARK: - Expiry bar (driver requests)

/// Thin bar that shrinks linearly as a request expires (electric on a white track).
struct BubuExpiryBar: View {
    /// 1 = full time left, 0 = expired.
    let fraction: CGFloat
    var track: Color = .white
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(track)
                Capsule().fill(BubuColor.electric)
                    .frame(width: geo.size.width * min(max(fraction, 0), 1))
            }
        }
        .frame(height: 6)
        .animation(reduceMotion ? nil : .linear(duration: 1), value: fraction)
        .accessibilityHidden(true)
    }
}

// MARK: - Stars (rating)

/// Board star glyph (24 x 24 path).
struct BubuStarShape: Shape {
    func path(in rect: CGRect) -> Path {
        let s = min(rect.width, rect.height) / 24
        let ox = rect.minX + (rect.width - 24 * s) / 2
        let oy = rect.minY + (rect.height - 24 * s) / 2
        let pts: [(CGFloat, CGFloat)] = [(12, 3), (14.7, 8.6), (20.8, 9.5), (16.4, 13.8), (17.4, 19.9), (12, 17),
                                         (6.6, 19.9), (7.6, 13.8), (3.2, 9.5), (9.3, 8.6)]
        var p = Path()
        for (i, pt) in pts.enumerated() {
            let point = CGPoint(x: ox + pt.0 * s, y: oy + pt.1 * s)
            if i == 0 { p.move(to: point) } else { p.addLine(to: point) }
        }
        p.closeSubpath()
        return p
    }
}

// MARK: - Numbers

/// Electric number that counts up over 600 ms with tabular digits (MOTION_STAGE "Numbers").
/// Thin wrapper over BubuCountUpText with the stage display font.
struct BubuStageNumber: View {
    let text: String
    var size: CGFloat = 50
    var color: Color = BubuColor.electric

    var body: some View {
        BubuCountUpText(text: text, style: .displayLg, color: color, fontSize: size)
            .lineLimit(1)
            .minimumScaleFactor(0.5)
    }
}


// MARK: - Mode switch (passenger side <-> driver side of one account)

/// The button that moves the one account between its passenger side and its driver side. A rider who is not a driver yet
/// sees "Devenir conducteur", which starts the vehicle registration.
struct BubuModeSwitchPill: View {
    @EnvironmentObject private var appState: AppState
    var onDark: Bool = false

    var body: some View {
        let driverSide = appState.side == .driver
        let hasDriver = appState.currentUser.map { AppFlavor.hasDriverProfile(serverRole: $0.role.rawValue) } ?? false
        let title = driverSide ? L("mode.passenger") : (hasDriver ? L("mode.driver") : L("mode.become_driver"))
        Button(action: {
            BubuHaptics.tap()
            appState.requestSwitch(toDriver: !driverSide)
        }) {
            HStack(spacing: 10) {
                ZStack {
                    Circle().fill(onDark ? BubuColor.lime : BubuColor.stageDeep)
                    BubuIcon(driverSide ? "person" : "directions_car", size: 18, tint: onDark ? BubuColor.ink : Color.white)
                }
                .frame(width: 36, height: 36)
                Text(title)
                    .font(BubuFont.font(size: 14, weight: 700, arabic: false))
                    .foregroundColor(onDark ? Color.white : BubuColor.stageDeep)
                    .lineLimit(1)
            }
            .padding(.leading, 6)
            .padding(.trailing, 16)
            .frame(height: 48)
            .background(Capsule().fill(onDark ? Color.white.opacity(0.18) : Color.white.opacity(0.88)))
            .overlay(Capsule().strokeBorder(Color.white.opacity(onDark ? 0.22 : 0.9), lineWidth: 1))
            .shadow(color: BubuColor.stageDeep.opacity(onDark ? 0 : 0.25), radius: 13, x: 0, y: 12)
            .contentShape(Capsule())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(title)
    }
}
