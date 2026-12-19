package dz.kherja.app.ui.glass

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.drawTrimmedPath

// =====================================================================================================================
// BUBU violet board (bubu-violet/index.html): lime accent, liquid glass, CAR() / MOTO() / MAP() art and the board motion.
// Everything here is decoration; it never draws a number, a driver or a route that has no data behind it.
// =====================================================================================================================

private fun p(d: String): Path = PathParser().parsePathString(d).toPath()

/** Board `.play` easings. */
object BubuBoardEase {
    /** ease.stage */
    val Up = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.8f, 0.2f, 1f)
    /** spring.pop as an easing (small overshoot) for one-shot progress values */
    val Pop = dz.kherja.app.ui.glass.safeBezier(0.34f, 1.56f, 0.64f, 1f)
    val Spring = dz.kherja.app.ui.glass.safeBezier(0.22f, 1.2f, 0.36f, 1f)
    val Draw = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.8f, 0.2f, 1f)
    val Drive = dz.kherja.app.ui.glass.safeBezier(0.16f, 1f, 0.3f, 1f)
    const val STAGGER_MS = dz.kherja.app.ui.glass.motion.StageMotion.STAGGER_MS
}

/** One-shot 0→1 progress after [delayMs] over [durMs] (Reduce Motion / previews / snapshots: 1 at once). */
@Composable
fun rememberBoardProgress(key: Any? = Unit, delayMs: Int = 0, durMs: Int = 600, easing: androidx.compose.animation.core.Easing = BubuBoardEase.Up): Float {
    val still = nbStill()
    val a = remember(key) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(key) { if (!still) a.animateTo(1f, tween(durMs, delayMs, easing)) }
    return a.value
}

// ============================================================================ liquid glass
private val blurOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Stage white glass (`.orb` / `.gpill` / nav): white 88 %, white hairline, inner top highlight; when [shadow] a soft DEEP
 * PURPLE float shadow (only for things floating over the map — never a grey card shadow).
 */
fun Modifier.whiteGlass(shape: Shape = RoundedCornerShape(24.dp), shadow: Boolean = true): Modifier =
    (if (shadow) this.bubuShadow(y = 12.dp, blur = 26.dp, shape = shape, color = BubuColor.StageDeep, alpha = 0.22f) else this)
        .clip(shape)
        .background(Color.White.copy(alpha = 0.88f))
        .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White, Color.Transparent), endY = 1.5.dp.toPx())) }
        .border(1.dp, Color.White.copy(alpha = 0.95f), shape)

/** Stage deep surface (`.deepc` / active orb): solid deep purple, faint white top line. */
fun Modifier.violetGlass(shape: Shape = RoundedCornerShape(24.dp), shadow: Boolean = true): Modifier =
    (if (shadow) this.bubuShadow(y = 10.dp, blur = 20.dp, shape = shape, color = BubuColor.StageDeep, alpha = 0.30f) else this)
        .clip(shape)
        .background(BubuColor.StageDeep)
        .drawBehind { drawRect(Color.White.copy(alpha = 0.16f), size = Size(size.width, 1.dp.toPx())) }

/** Stage bottom sheet (`.sheet`): white, 32 dp top corners, soft deep purple shadow upward. */
fun Modifier.glassSheet(): Modifier {
    val shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    return this.bubuShadow(y = (-12).dp, blur = 30.dp, shape = shape, color = BubuColor.StageDeep, alpha = 0.18f)
        .clip(shape)
        .background(Color.White)
}

/** Sheet grab handle (`.handle`): 42 x 5 lavender bar. */
@Composable
fun StageHandle(modifier: Modifier = Modifier) {
    Box(modifier.size(width = 42.dp, height = 5.dp).clip(RoundedCornerShape(5.dp)).background(BubuColor.Lavender))
}

/** Android 12+: real RenderEffect blur of the layer itself (used on decorative backdrops behind glass). No-op before S. */
fun Modifier.boardBlur(radius: Dp): Modifier = if (!blurOk) this else this.graphicsLayer {
    renderEffect = android.graphics.RenderEffect.createBlurEffect(radius.toPx(), radius.toPx(), android.graphics.Shader.TileMode.CLAMP).let {
        it.asComposeRenderEffect()
    }
}

// ============================================================================ lime
/** Lime badge (board `.lime`): Populaire, Plus proche, Meilleur prix, ✓, +12 %, Validé, Payé en espèces, Terminée. Pops in. */
@Composable
fun LimeBadge(text: String, modifier: Modifier = Modifier, popDelayMs: Int = 700) {
    val k = rememberBoardProgress(text, popDelayMs, 500, BubuBoardEase.Pop)
    Box(
        modifier.graphicsLayer { scaleX = k; scaleY = k; alpha = k.coerceIn(0f, 1f) }
            .clip(RoundedCornerShape(4.dp)).background(BubuColor.Lime).padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BubuType.status.copy(color = BubuColor.Ink, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1) }
}

/** Online dot: lime with a ring that pulses out every 2.4 s. Offline → grey, still. */
@Composable
fun OnlineDot(online: Boolean, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    val still = nbStill() || !online
    val pulse = if (still) 0f else {
        val t = rememberInfiniteTransition(label = "online")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(dz.kherja.app.ui.glass.motion.StageMotion.PULSE_MS, easing = LinearEasing), RepeatMode.Restart), label = "pulse"); 1f - v
    }
    Canvas(modifier.size(size + 14.dp)) {
        val c = center; val r = size.toPx() / 2f
        val col = if (online) BubuColor.Success else BubuColor.Outline
        if (online) {
            drawCircle(Color(0xFFE3F0EC), r + 3.dp.toPx(), c)
            if (pulse > 0f) drawCircle(BubuColor.Success.copy(alpha = 0.35f * pulse), r + 3.dp.toPx() + 4.dp.toPx() * pulse, c)
        }
        drawCircle(col, r, c)
    }
}

/** Security / PIN card on lime (board "Code de sécurité 4827"): text is always #17132B. */
@Composable
fun LimeCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(BubuColor.Lime).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween, content = content,
    )
}

// ============================================================================ motion helpers
/** Former shine sweep: the stage look has no shine, so this draws nothing (kept for call sites). */
fun Modifier.shineSweep(): Modifier = composed {
    if (true) return@composed this
    val t = rememberInfiniteTransition(label = "shine")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, 1200, LinearEasing), RepeatMode.Restart), label = "shine")
    this.drawWithContent {
        drawContent()
        val q = (v / 0.4f).coerceAtMost(1f)
        if (q < 1f) {
            val w = size.width * 0.3f
            val x = -size.width * 0.4f + (size.width * 1.7f) * q
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent), startX = x, endX = x + w), Offset(x, 0f), Size(w, size.height))
        }
    }
}

/** Stage entrance: block [index] rises 16 dp and fades in, 360 ms, ease.stage, 60 ms apart (max 6 blocks). */
fun Modifier.boardStagger(index: Int): Modifier = composed {
    val k = rememberBoardProgress(Unit, dz.kherja.app.ui.glass.motion.StageMotion.staggerDelay(index), dz.kherja.app.ui.glass.motion.StageMotion.MEDIUM_MS, BubuBoardEase.Up)
    this.graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * 16.dp.toPx() }
}

/** Stage sheet: slides up with spring.sheet (damping 0.82, stiffness 300). */
fun Modifier.sheetSpringUp(): Modifier = composed {
    val still = nbStill()
    val a = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) a.animateTo(1f, dz.kherja.app.ui.glass.motion.StageMotion.sheet()) }
    this.graphicsLayer { translationY = (1f - a.value) * size.height }
}

/** Board `nav`: the nav pill floats up 120 % after 200 ms with a spring. */
fun Modifier.navFloatUp(): Modifier = composed {
    val k = rememberBoardProgress(Unit, 200, 700, BubuBoardEase.Spring)
    this.graphicsLayer { translationY = (1f - k) * size.height * 1.2f; alpha = k.coerceIn(0f, 1f) }
}

// ============================================================================ check circle
/** Electric check circle: pops in (spring.pop), then the check stroke draws (stage "Vous êtes arrivé"). */
@Composable
fun GlassCheckCircle(modifier: Modifier = Modifier, size: Dp = 104.dp) {
    val pop = rememberBoardProgress("ck", 100, 500, BubuBoardEase.Pop)
    val draw = rememberBoardProgress("ckd", 450, 400, BubuBoardEase.Up)
    Box(modifier.size(size).graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) }.bubuShadow(y = 10.dp, blur = 20.dp, shape = CircleShape, color = BubuColor.Electric, alpha = 0.45f).clip(CircleShape).background(BubuColor.Electric), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.42f)) {
            val s = this.size.width / 24f
            val path = Path().apply { moveTo(5f * s, 12f * s); lineTo(10f * s, 17f * s); lineTo(19f * s, 7f * s) }
            drawTrimmedPath(path, draw, Color.White, 2.6f * s)
        }
    }
}

// ============================================================================ stage vehicles (board #car-side / #moto-side, 150 x 64)
private val carBody by lazy { p("M12 44c0-9 6-14 17-15l16-1 15-14c4-4 8-5 14-5h26c6 0 10 2 14 7l11 12c12 1 19 5 19 13v6c0 3-2 5-5 5H17c-3 0-5-2-5-5z") }
private val carWinFront by lazy { p("M52 28l13-13c2-2 4-3 8-3h12v16z") }
private val carWinBack by lazy { p("M90 12h11c4 0 7 2 10 6l8 10H90z") }
private val motoFrame by lazy { p("M34 46l22-16h36l24 16") }
private val motoTank by lazy { p("M52 30c6-11 24-14 42-9l10 9z") }
private val motoSeat by lazy { p("M40 27l26-5 4 6-28 4z") }

private val BodyTop = Color(0xFF5F646A)
private val GlassTop = Color.White

/** Stage side-view car (board `#car-side`) into a 150 x 64 box at the origin, scaled to [width] px. */
fun DrawScope.drawBoardCar(width: Float) {
    val s = width / 150f
    scale(s, s, pivot = Offset.Zero) {
        drawOval(BubuColor.Ink.copy(alpha = 0.16f), Offset(14f, 53f), Size(124f, 10f))
        drawPath(carBody, Brush.verticalGradient(listOf(BodyTop, BubuColor.StageDeep), startY = 9f, endY = 55f))
        val glass = Brush.linearGradient(listOf(GlassTop, BubuColor.Lilac), start = Offset(52f, 12f), end = Offset(119f, 28f))
        drawPath(carWinFront, glass, alpha = 0.95f)
        drawPath(carWinBack, glass, alpha = 0.95f)
        drawLine(Color.White.copy(alpha = 0.22f), Offset(88f, 30f), Offset(88f, 50f), 1.5f)
        drawLine(Color.White.copy(alpha = 0.28f), Offset(26f, 34f), Offset(132f, 34f), 2f, cap = StrokeCap.Round)
        drawRoundRect(BubuColor.Lime, Offset(134f, 35f), Size(7f, 5f), CornerRadius(2f))
        drawRoundRect(BubuColor.Lilac, Offset(12f, 35f), Size(5f, 5f), CornerRadius(2f))
        for (x in listOf(40f, 116f)) { val c = Offset(x, 50f); drawCircle(BubuColor.Ink, 11f, c); drawCircle(BubuColor.Lilac, 5f, c) }
    }
}

/** Stage side-view motorcycle (board `#moto-side`) into a 150 x 64 box at the origin, scaled to [width] px. */
fun DrawScope.drawBoardMoto(width: Float) {
    val s = width / 150f
    scale(s, s, pivot = Offset.Zero) {
        drawOval(BubuColor.Ink.copy(alpha = 0.16f), Offset(16f, 53f), Size(116f, 10f))
        for (x in listOf(34f, 116f)) { val c = Offset(x, 46f); drawCircle(BubuColor.Ink, 13f, c, style = Stroke(6f)); drawCircle(BubuColor.Lilac, 4f, c) }
        drawPath(motoFrame, BubuColor.StageDeep, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(motoTank, Brush.verticalGradient(listOf(BodyTop, BubuColor.StageDeep), startY = 19f, endY = 30f))
        drawPath(motoSeat, BubuColor.Ink)
        drawLine(BubuColor.StageDeep, Offset(116f, 46f), Offset(104f, 16f), 5f, cap = StrokeCap.Round)
        drawLine(BubuColor.Ink, Offset(100f, 14f), Offset(112f, 11f), 4f, cap = StrokeCap.Round)
        drawCircle(BubuColor.Lime, 5f, Offset(110f, 23f))
        drawLine(BubuColor.Lilac, Offset(44f, 41f), Offset(72f, 41f), 4f, cap = StrokeCap.Round)
    }
}

/** Stage top-view car (board `#car-top`, 22 x 36) for map markers; [lime] = the assigned driver. Drawn centred on [center], [heightPx] tall. */
fun DrawScope.drawCarTop(center: Offset, heightPx: Float, lime: Boolean = false, rotationDeg: Float = 0f) {
    val k = heightPx / 36f
    rotate(rotationDeg, center) {
        translate(center.x - 11f * k, center.y - 18f * k) {
            scale(k, k, pivot = Offset.Zero) {
                drawRoundRect(BubuColor.StageDeep.copy(alpha = 0.25f), Offset(2f, 3f), Size(18f, 34f), CornerRadius(8f))
                drawRoundRect(if (lime) BubuColor.Lime else BubuColor.StageDeep, Offset(2f, 1f), Size(18f, 34f), CornerRadius(8f))
                val glass = if (lime) BubuColor.StageDeep else BubuColor.Lilac
                drawRoundRect(glass, Offset(5f, 8f), Size(12f, 7f), CornerRadius(3f))
                drawRoundRect(glass.copy(alpha = 0.7f), Offset(5f, 24f), Size(12f, 5f), CornerRadius(2.5f))
                if (!lime) { drawRoundRect(BubuColor.Lime, Offset(4f, 1.5f), Size(4f, 2.5f), CornerRadius(1f)); drawRoundRect(BubuColor.Lime, Offset(14f, 1.5f), Size(4f, 2.5f), CornerRadius(1f)) }
            }
        }
    }
}

enum class BoardVehicle { Car, Moto }

/**
 * Side-view car / motorcycle (stage `#car-side` / `#moto-side`, 150:64). [mirrorRtl] (default) flips it in RTL so the vehicle
 * always drives in the reading direction (board `.flipx`).
 */
@Composable
fun BoardVehicleArt(vehicle: BoardVehicle, modifier: Modifier = Modifier, mirrorRtl: Boolean = true) {
    Canvas((if (mirrorRtl) modifier.mirrorInRtl() else modifier).aspectRatio(150f / 64f)) { if (vehicle == BoardVehicle.Car) drawBoardCar(size.width) else drawBoardMoto(size.width) }
}

/** Stage vehicle well (arrived hero): tint → lavender, with a lilac glow under the vehicle. */
fun Modifier.vehicleWell(shape: Shape = RoundedCornerShape(0.dp)): Modifier = this.clip(shape).drawBehind {
    drawRect(Brush.verticalGradient(listOf(BubuColor.Tint, BubuColor.Lavender)))
    drawOval(Brush.radialGradient(listOf(BubuColor.Lilac.copy(alpha = 0.8f), BubuColor.Lilac.copy(alpha = 0f)), center = Offset(size.width / 2f, size.height * 0.5f), radius = size.width * 0.32f),
        topLeft = Offset(size.width * 0.18f, size.height * 0.18f), size = Size(size.width * 0.64f, size.height * 0.64f))
}

/** The arriving car: drives in from the left (1.3 s), then idles with a 3 dp bob every 2.4 s. */
@Composable
fun BoardArrivingVehicle(vehicle: BoardVehicle, modifier: Modifier = Modifier, key: Any? = Unit) {
    val still = nbStill()
    val drive = rememberBoardProgress(key, 200, 1300, BubuBoardEase.Drive)
    val bob = if (still) 0f else {
        val t = rememberInfiniteTransition(label = "bob")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, 1500, androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), label = "bob"); v
    }
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    BoardVehicleArt(vehicle, modifier.graphicsLayer {
        translationX = (if (rtl) 1f else -1f) * (1f - drive) * size.width * 1.4f
        translationY = -3.dp.toPx() * bob
    })
}

// ============================================================================ MAP() — stage city (board `#map-city`, 360 x 760)
private val cityBlocks = listOf(
    floatArrayOf(14f, 20f, 92f, 110f), floatArrayOf(152f, 26f, 92f, 96f), floatArrayOf(302f, 14f, 70f, 128f),
    floatArrayOf(156f, 196f, 94f, 86f), floatArrayOf(302f, 214f, 70f, 78f),
    floatArrayOf(10f, 326f, 96f, 124f), floatArrayOf(156f, 352f, 96f, 78f), floatArrayOf(304f, 330f, 70f, 112f),
    floatArrayOf(156f, 530f, 94f, 66f), floatArrayOf(10f, 540f, 96f, 62f), floatArrayOf(304f, 606f, 70f, 84f),
    floatArrayOf(10f, 700f, 100f, 70f), floatArrayOf(152f, 700f, 100f, 70f),
)
private val cityParks = listOf(floatArrayOf(20f, 168f, 96f, 104f), floatArrayOf(160f, 446f, 118f, 62f))
private val cityWater by lazy { p("M-10 640C90 610 180 660 370 600v40c-190 60-280 10-380 40z") }
private val cityRoads by lazy {
    listOf(
        p("M-20 150L380 190") to 9f, p("M-20 300c100-20 180 40 280 20s120-60 140-50") to 16f, p("M130-20c-10 180 20 320 5 480s-25 220-10 340") to 16f,
        p("M275-20c-10 140 30 240 15 400s-30 220-10 420") to 10f, p("M-20 515L380 480") to 10f,
    )
}
private val cityDashed by lazy { listOf(cityRoads[1].first, cityRoads[2].first) }

/** Stage map palette: day (lavender, white roads) and night (inside a deep purple stage card). */
data class StageMapColors(val bg: Color, val block: Color, val park: Color, val water: Color, val road: Color, val line: Color) {
    companion object {
        val Day = StageMapColors(Color(0xFFF3F1EC), Color(0xFFE7E4DF), Color(0xFFE3F0EC), Color(0xFFE7E4DF), Color.White, Color(0xFFE7E4DF))
        val Night = StageMapColors(Color(0xFF1B2024), Color(0xFF1B2024), Color(0xFF2B3137), Color(0xFF111416), Color(0xFF2B3137), Color(0xFF5F646A))
    }
}

/** Draws the stage city into a 360 x 760 artboard at the scope origin (caller scales / translates). */
fun DrawScope.drawStageCity(c: StageMapColors = StageMapColors.Day) {
    drawRect(c.bg, Offset(-400f, -400f), Size(1160f, 1560f))
    cityBlocks.forEach { b -> drawRoundRect(c.block, Offset(b[0], b[1]), Size(b[2], b[3]), CornerRadius(12f)) }
    cityParks.forEach { b -> drawRoundRect(c.park, Offset(b[0], b[1]), Size(b[2], b[3]), CornerRadius(24f)) }
    drawPath(cityWater, c.water)
    cityRoads.forEach { (path, w) -> drawPath(path, c.road, style = Stroke(w, cap = StrokeCap.Round)) }
    cityDashed.forEach { drawPath(it, c.line, style = Stroke(1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 7f)))) }
}

/** Default stage route ("Choix du trajet"), in the 390 x 844 artboard of [BoardMap]. */
const val BOARD_ROUTE = "M90 330 C 150 220, 250 260, 300 120"
const val BOARD_ROUTE_DRIVER = "M90 520 C 150 400, 240 420, 300 120"
const val BOARD_ROUTE_DETAIL = "M40 700 C 120 420, 260 500, 300 120"
const val BOARD_ROUTE_TRIP = "M70 560 C 120 430, 240 420, 300 120"

/**
 * Decorative stage map (slice-fit): the board city (lavender blocks, lime parks, lilac water, white roads with dashed centre
 * lines); optional electric route that draws over 900 ms (ease.stage), then a deep pin with a lime centre that drops 10 dp
 * with spring.pop at (300,120). [night] = the deep purple variant. Not a real map: only where a screen had a decorative
 * backdrop (the real map is OsmMapView); never draws a driver or a price.
 */
@Composable
fun BoardMap(modifier: Modifier = Modifier, route: String? = null, key: Any? = Unit, night: Boolean = false) {
    val routePath = remember(route) { route?.let(::p) }
    val draw = rememberBoardProgress(key, 300, dz.kherja.app.ui.glass.motion.StageMotion.ROUTE_MS, BubuBoardEase.Draw)
    val drop = rememberBoardProgress(key, 300 + dz.kherja.app.ui.glass.motion.StageMotion.ROUTE_MS, 500, BubuBoardEase.Pop)
    val colors = if (night) StageMapColors.Night else StageMapColors.Day
    Canvas(modifier.background(colors.bg)) {
        val k = maxOf(size.width / 390f, size.height / 844f)
        val ox = (size.width - 390f * k) / 2f
        val oy = boardMapOffsetY(size.width, size.height, routePath)
        clipRect {
            translate(ox, oy) {
                scale(k, k, pivot = Offset.Zero) {
                    scale(390f / 360f, 844f / 760f, pivot = Offset.Zero) { drawStageCity(colors) }
                    if (routePath != null) {
                        drawTrimmedPath(routePath, draw, BubuColor.Electric.copy(alpha = 0.18f), 14f)
                        drawTrimmedPath(routePath, draw, BubuColor.Electric, 5f)
                        val a = drop.coerceIn(0f, 1.2f)
                        if (a > 0f) {
                            val c = Offset(300f, 120f - dz.kherja.app.ui.glass.motion.StageMotion.PIN_DROP_DP * (1f - drop))
                            drawCircle(BubuColor.StageDeep.copy(alpha = a.coerceAtMost(1f)), 13f, c)
                            drawCircle(BubuColor.Lime.copy(alpha = a.coerceAtMost(1f)), 5f, c)
                        }
                    }
                }
            }
        }
    }
}

/** Vertical offset of the slice-fit 390 x 844 artboard: centred, or on short strips centred on the route with the pin kept in view. */
fun boardMapOffsetY(w: Float, h: Float, route: Path?): Float {
    val k = maxOf(w / 390f, h / 844f)
    if (route == null) return (h - 844f * k) / 2f
    val r = route.getBounds()
    val mid = -((r.top + r.bottom) / 2f) * k + h / 2f
    val pinTop = -(r.top - 40f) * k
    return maxOf(mid, pinTop).coerceIn(h - 844f * k, 0f)
}

// ============================================================================ radar
/** Radar: three violet rings ping out every 2.4 s (0.8 s apart) from a violet dot with a white ring. Still → static rings. */
@Composable
fun BoardRadar(modifier: Modifier = Modifier, active: Boolean = true, color: Color = BubuColor.Electric, dot: Boolean = true) {
    val still = nbStill() || !active
    val t = if (still) 0f else {
        val tr = rememberInfiniteTransition(label = "radar")
        val v by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "ping"); v
    }
    Canvas(modifier) {
        val c = center; val maxR = minOf(size.width, size.height) / 2f
        for (i in 0..2) {
            val q = if (still) (0.35f + i * 0.3f) else (t + i / 3f) % 1f
            val s = 0.15f + 0.85f * q; val a = 0.9f * (1f - q)
            drawCircle(color.copy(alpha = 0.08f * a / 0.9f + if (still) 0.04f else 0f), maxR * s, c)
            drawCircle(color.copy(alpha = 0.45f * a / 0.9f + if (still) 0.1f else 0f), maxR * s, c, style = Stroke(2.dp.toPx()))
        }
        if (dot) { drawCircle(Color.White, 14.dp.toPx(), c); drawCircle(color, 10.dp.toPx(), c) }
    }
}

// ============================================================================ page ground
/** Stage page ground (`.white` + `.lightglow`): white with a soft lilac light across the top. */
@Composable
fun BoardBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(Color.White).drawBehind { drawStageLight() }, content = content)
}

/** The lilac light of a white page: an ellipse of lilac 42 % fading out, across the top 360 dp. */
fun DrawScope.drawStageLight() {
    val h = 360.dp.toPx().coerceAtMost(size.height)
    drawOval(
        Brush.radialGradient(listOf(BubuColor.Lilac.copy(alpha = 0.42f), BubuColor.Lilac.copy(alpha = 0f)), center = Offset(size.width / 2f, h * 0.3f), radius = size.width * 0.85f),
        topLeft = Offset(-size.width * 0.2f, -h * 0.25f), size = Size(size.width * 1.4f, h),
    )
}

/**
 * Deep purple stage scene (`.stage`): deep fill, a lilac light top-start and an electric light bottom-end; the lilac light
 * drifts 12 dp back and forth over 6 s (stage ambience), off with Reduce Motion.
 */
@Composable
fun StageBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val still = nbStill()
    val drift = if (still) 0f else {
        val t = rememberInfiniteTransition(label = "ambience")
        val v by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(dz.kherja.app.ui.glass.motion.StageMotion.AMBIENCE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), label = "drift"); v
    }
    Box(modifier.fillMaxSize().background(BubuColor.StageDeep).drawBehind { drawStageGlows(drift * dz.kherja.app.ui.glass.motion.StageMotion.AMBIENCE_DP.dp.toPx()) }, content = content)
}

/** The two stage glows (lilac top-start, electric bottom-end), shifted by [dx] px. */
fun DrawScope.drawStageGlows(dx: Float = 0f) {
    val r1 = 210.dp.toPx(); val r2 = 220.dp.toPx()
    drawCircle(Brush.radialGradient(listOf(BubuColor.Lilac.copy(alpha = 0.40f), BubuColor.Lilac.copy(alpha = 0f)), center = Offset(dx + 20.dp.toPx(), 60.dp.toPx()), radius = r1), r1, Offset(dx + 20.dp.toPx(), 60.dp.toPx()))
    val c2 = Offset(size.width - 10.dp.toPx() - dx, size.height * 0.62f)
    drawCircle(Brush.radialGradient(listOf(BubuColor.Electric.copy(alpha = 0.55f), BubuColor.Electric.copy(alpha = 0f)), center = c2, radius = r2), r2, c2)
}

// ============================================================================ B logo
private val bLogo by lazy { p("M41.0 582.9 L41.0 563.7L52.2 564.4 C70.3 565.6 78.7 567.5 109.0 577.6 C163.4 595.7 186.9 600.4 229.5 601.7 C280.2 603.1 319.3 595.7 359.0 577.3 C383.1 566.0 408.5 546.0 424.5 525.5 C467.5 470.6 470.6 400.8 431.9 354.7 C416.7 336.6 396.0 323.5 369.7 315.6 C333.0 304.5 289.1 304.7 233.2 316.1 C204.2 322.0 204.1 321.6 234.0 322.3 C266.7 323.0 282.6 325.3 305.5 332.7 C336.0 342.5 361.0 362.0 372.3 384.5 C381.4 402.7 382.9 427.0 376.4 449.8 C372.8 462.5 362.4 482.9 353.7 494.6 C326.4 531.1 281.9 557.9 240.0 563.1 C221.7 565.4 208.3 563.0 150.0 546.6 C120.3 538.2 98.9 533.3 82.5 530.9 C78.1 530.3 58.9 529.6 39.8 529.3 L5.0 528.8L5.0 565.4 L5.0 602.0L23.0 602.0 L41.0 602.0L41.0 582.9 Z M23.5 398.2 L40.5 392.4L41.0 379.7 L41.5 366.9L60.0 360.6 C70.2 357.1 92.2 349.4 109.0 343.6 C143.9 331.5 175.4 321.2 259.5 294.5 C332.3 271.5 356.6 259.5 381.6 234.6 C401.4 214.7 413.8 191.3 419.1 163.8 C420.9 154.1 421.2 150.2 420.7 135.5 C420.3 120.9 419.8 116.9 417.2 107.0 C412.1 87.2 405.8 74.4 393.4 58.4 C373.5 32.7 344.6 15.0 309.5 6.9 C297.8 4.3 266.3 3.2 251.0 4.9 C205.6 10.2 146.0 27.9 32.1 69.9 C17.1 75.5 4.6 80.0 4.4 80.0 C4.2 80.0 4.0 103.6 4.0 132.5 L4.0 185.0L6.2 184.5 C7.5 184.2 15.5 181.5 24.0 178.6 L39.5 173.2L40.0 144.5 L40.5 115.7L47.5 113.3 C56.2 110.3 128.2 87.8 148.5 81.7 C206.9 64.1 241.8 56.3 273.0 54.0 C329.5 49.7 365.2 73.3 369.6 117.8 C370.8 131.0 366.8 150.0 359.4 165.5 C357.6 169.3 352.9 176.8 349.0 182.0 C316.3 225.6 253.4 260.3 127.5 304.2 C105.3 311.9 55.6 328.5 45.8 331.5 L41.0 332.9L41.0 313.9 C41.0 303.5 40.8 295.0 40.6 295.0 C39.9 295.0 10.8 305.1 7.3 306.6 L4.0 307.9L4.0 355.9 C4.0 393.7 4.3 404.0 5.2 404.0 C5.9 404.0 14.1 401.4 23.5 398.2 Z") }

/** The BUBU "B" mark from the board (463 x 606 artboard), filled with [color]. */
@Composable
fun BubuBLogo(height: Dp, modifier: Modifier = Modifier, color: Color = Color.White) {
    Canvas(modifier.size(width = height * (463f / 606f), height = height)) {
        val k = size.height / 606f
        scale(k, k, pivot = Offset.Zero) { drawPath(bLogo, color) }
    }
}

/** Board round glass back button (`.orb`): 40 dp white glass disc, violet glyph, 48 dp touch target. */
@Composable
fun BoardBackOrb(onBack: () -> Unit, description: String?, modifier: Modifier = Modifier) {
    GlassIconButton("arrow_back", onBack, modifier, size = 40.dp, mirror = true, contentDescription = description)
}
