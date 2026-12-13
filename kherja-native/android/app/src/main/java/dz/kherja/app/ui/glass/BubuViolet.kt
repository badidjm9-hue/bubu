package dz.kherja.app.ui.glass

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
    val Up = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)
    val Pop = CubicBezierEasing(0.3f, 1.7f, 0.5f, 1f)
    val Spring = CubicBezierEasing(0.22f, 1.3f, 0.36f, 1f)
    val Draw = CubicBezierEasing(0.6f, 0f, 0.2f, 1f)
    val Drive = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    const val STAGGER_MS = 70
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
 * White liquid glass (board `.glass`): white 78%→42% diagonal gradient, white hairline, inner top highlight,
 * soft violet shadow. Translucent fill only: blurring the backdrop needs the backdrop, so it is not faked here.
 */
fun Modifier.whiteGlass(shape: Shape = RoundedCornerShape(24.dp), shadow: Boolean = true): Modifier =
    (if (shadow) this.bubuShadow(y = 12.dp, blur = 30.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.14f) else this)
        .clip(shape)
        .background(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.78f), Color.White.copy(alpha = 0.42f)), start = Offset(0f, 0f), end = Offset(400f, 900f)))
        .drawBehind {
            // inner top highlight + faint violet floor
            drawRect(Brush.verticalGradient(listOf(Color.White, Color.Transparent), endY = 1.5.dp.toPx()))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, BubuColor.Navy.copy(alpha = 0.05f)), startY = size.height - 16.dp.toPx(), endY = size.height))
        }
        .border(1.dp, Color.White.copy(alpha = 0.85f), shape)

/** Violet liquid glass (board `.glass-v`): earnings card, payment-mode card, check circle, selected tabs. */
fun Modifier.violetGlass(shape: Shape = RoundedCornerShape(24.dp), shadow: Boolean = true): Modifier =
    (if (shadow) this.bubuShadow(y = 14.dp, blur = 30.dp, shape = shape, color = BubuColor.Navy, alpha = 0.38f) else this)
        .clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xEB825CFF), BubuColor.Navy.copy(alpha = 0.88f)), start = Offset.Zero, end = Offset(400f, 900f)))
        .drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), endY = 1.5.dp.toPx())) }
        .border(1.dp, Color.White.copy(alpha = 0.35f), shape)

/** Glass bottom sheet surface over the map (board `.sheet`): white 86%→96%, white top line, 30 dp corners. */
fun Modifier.glassSheet(): Modifier {
    val shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    return this.bubuShadow(y = (-10).dp, blur = 30.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.10f)
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.86f), Color.White.copy(alpha = 0.96f))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0f))), shape)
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
            .clip(RoundedCornerShape(10.dp)).background(BubuColor.Lime).padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = BubuType.status.copy(color = BubuColor.OnLime, fontSize = 11.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1) }
}

/** Online dot: lime with a pale ring that pulses out every 1.8 s. Offline → grey, still. */
@Composable
fun OnlineDot(online: Boolean, modifier: Modifier = Modifier, size: Dp = 12.dp) {
    val still = nbStill() || !online
    val pulse = if (still) 0f else {
        val t = rememberInfiniteTransition(label = "online")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"); v
    }
    Canvas(modifier.size(size + 14.dp)) {
        val c = center; val r = size.toPx() / 2f
        val col = if (online) BubuColor.Lime else BubuColor.Outline
        if (online) {
            drawCircle(Color(0xFFEEF9D2), r + 3.dp.toPx(), c)
            if (pulse > 0f) drawCircle(BubuColor.Lime.copy(alpha = 0.35f * pulse), r + 3.dp.toPx() + 4.dp.toPx() * pulse, c)
        }
        drawCircle(col, r, c)
    }
}

/** Security / PIN card on lime (board "Code de sécurité 4827"): text is always #17132B. */
@Composable
fun LimeCard(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(BubuColor.Lime).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween, content = content,
    )
}

// ============================================================================ motion helpers
/** Board `.btn::before`: a soft white shine sweeps across every 3.2 s (first after 1.2 s). Still → nothing drawn. */
fun Modifier.shineSweep(): Modifier = composed {
    if (nbStill()) return@composed this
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

/** Board stagger: child [index] rises 16 dp and fades in, 600 ms, 70 ms apart. */
fun Modifier.boardStagger(index: Int): Modifier = composed {
    val k = rememberBoardProgress(Unit, index.coerceIn(0, 8) * BubuBoardEase.STAGGER_MS, 600, BubuBoardEase.Up)
    this.graphicsLayer { alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * 16.dp.toPx() }
}

/** Board `sheet` spring: slides up from 100 % with a slight overshoot. */
fun Modifier.sheetSpringUp(): Modifier = composed {
    val k = rememberBoardProgress(Unit, 0, 800, BubuBoardEase.Spring)
    this.graphicsLayer { translationY = (1f - k) * size.height }
}

/** Board `nav`: the nav pill floats up 120 % after 200 ms with a spring. */
fun Modifier.navFloatUp(): Modifier = composed {
    val k = rememberBoardProgress(Unit, 200, 700, BubuBoardEase.Spring)
    this.graphicsLayer { translationY = (1f - k) * size.height * 1.2f; alpha = k.coerceIn(0f, 1f) }
}

// ============================================================================ check circle
/** Violet glass check circle: pops in, then the check stroke draws (board "Vous êtes arrivé !"). */
@Composable
fun GlassCheckCircle(modifier: Modifier = Modifier, size: Dp = 104.dp) {
    val pop = rememberBoardProgress("ck", 100, 600, BubuBoardEase.Pop)
    val draw = rememberBoardProgress("ckd", 550, 500, androidx.compose.animation.core.FastOutSlowInEasing)
    Box(modifier.size(size).graphicsLayer { scaleX = pop; scaleY = pop; alpha = pop.coerceIn(0f, 1f) }.violetGlass(CircleShape), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.42f)) {
            val s = this.size.width / 24f
            val path = Path().apply { moveTo(5f * s, 12f * s); lineTo(10f * s, 17f * s); lineTo(19f * s, 7f * s) }
            drawTrimmedPath(path, draw, Color.White, 2.6f * s)
        }
    }
}

// ============================================================================ CAR() / MOTO()
private val carBody by lazy { p("M14 56c0-9 4-15 14-17l22-4 18-14c4-3 9-5 15-5h22c7 0 12 2 16 7l11 13 14 3c6 2 10 7 10 14v5c0 3-2 5-5 5H19c-3 0-5-2-5-5z") }
private val carWin by lazy { p("M58 35l14-12c3-2 6-3 10-3h20c4 0 8 2 10 5l9 10z") }
private val carLine by lazy { p("M22 45c20-3 90-5 120-1") }
private val motoFrame by lazy { p("M40 58l18-22h34l14 8 16 14") }
private val motoTank by lazy { p("M56 38c4-10 14-14 30-14h12c6 0 10 4 10 9v5H60z") }
private val motoHi by lazy { p("M60 28c10-4 24-4 34-2") }
private val motoBar by lazy { p("M108 24l10-10h10") }

private val Ink = Color(0xFF1C1730)
private val Steel = Color(0xFF3C3652)
private fun rim(c: Offset, r: Float) = Brush.radialGradient(listOf(Color(0xFFE9E4F7), Color(0xFF9A93B3), Steel), c, r)

/** Draws the board CAR() into the 160 x 80 box at the scope origin, scaled to [width] px. */
fun DrawScope.drawBoardCar(width: Float) {
    val s = width / 160f
    scale(s, s, pivot = Offset.Zero) {
        drawOval(BubuColor.ShadowNavy.copy(alpha = 0.16f), Offset(14f, 67f), Size(132f, 10f))
        drawPath(carBody, Brush.verticalGradient(0f to Color(0xFF8A66FF), 0.55f to BubuColor.Navy, 1f to Color(0xFF3A1AA8), startY = 16f, endY = 71f))
        drawPath(carWin, Brush.verticalGradient(listOf(Color(0xFFF3EEFF), Color(0xFFB9A4FF)), startY = 20f, endY = 35f))
        drawLine(BubuColor.Navy, Offset(90f, 20f), Offset(90f, 35f), 3f)
        drawPath(carLine, Color.White.copy(alpha = 0.45f), style = Stroke(2f, cap = StrokeCap.Round))
        drawRoundRect(BubuColor.Lime, Offset(138f, 47f), Size(9f, 5f), CornerRadius(2.5f))
        drawRoundRect(Color(0xFFFFB4C0), Offset(15f, 49f), Size(7f, 4f), CornerRadius(2f))
        for (x in listOf(44f, 120f)) { val c = Offset(x, 63f); drawCircle(Ink, 12f, c); drawCircle(rim(c, 6.5f), 6.5f, c) }
    }
}

/** Draws the board MOTO() into the 160 x 80 box at the scope origin, scaled to [width] px. */
fun DrawScope.drawBoardMoto(width: Float) {
    val s = width / 160f
    scale(s, s, pivot = Offset.Zero) {
        drawOval(BubuColor.ShadowNavy.copy(alpha = 0.16f), Offset(22f, 68.5f), Size(116f, 9f))
        for (x in listOf(40f, 122f)) { val c = Offset(x, 58f); drawCircle(Ink, 15f, c); drawCircle(rim(c, 8f), 8f, c) }
        drawPath(motoFrame, Steel, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(motoTank, Brush.verticalGradient(listOf(Color(0xFF8A66FF), Color(0xFF3A1AA8)), startY = 24f, endY = 38f))
        drawPath(motoHi, Color.White.copy(alpha = 0.5f), style = Stroke(2f, cap = StrokeCap.Round))
        drawPath(motoBar, Steel, style = Stroke(4f, cap = StrokeCap.Round))
        drawRoundRect(BubuColor.Lime, Offset(124f, 12f), Size(9f, 5f), CornerRadius(2.5f))
        drawLine(BubuColor.Lime, Offset(62f, 34f), Offset(90f, 34f), 3f, cap = StrokeCap.Round)
    }
}

enum class BoardVehicle { Car, Moto }

/** Side-view violet sedan / motorbike (board CAR() / MOTO()), 2:1. */
@Composable
fun BoardVehicleArt(vehicle: BoardVehicle, modifier: Modifier = Modifier) {
    Canvas(modifier.aspectRatio(2f)) { if (vehicle == BoardVehicle.Car) drawBoardCar(size.width) else drawBoardMoto(size.width) }
}

/** Lavender radial well the vehicle sits in (board `.veh .im` and the arriving / vehicle hero). */
fun Modifier.vehicleWell(shape: Shape = RoundedCornerShape(0.dp)): Modifier = this.clip(shape).drawBehind {
    drawRect(Color(0xFFF1ECFE))
    drawRect(Brush.radialGradient(listOf(Color(0xFFDCD0FF), Color(0xFFF1ECFE)), center = Offset(size.width / 2f, size.height), radius = size.width * 0.9f))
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
    BoardVehicleArt(vehicle, modifier.graphicsLayer {
        translationX = -(1f - drive) * size.width * 1.4f
        translationY = -3.dp.toPx() * bob
    })
}

// ============================================================================ MAP()
private val boardRoads by lazy {
    listOf("M-20 230C120 200 260 190 420 150", "M-20 480C140 470 260 450 420 420", "M90 -20C80 300 60 600 70 880", "M290 -20C300 300 310 600 300 880").map(::p)
}
private val boardDashed by lazy { listOf(boardRoads[0], boardRoads[3]) }
private val boardRiver by lazy { p("M-20 600C80 560 140 640 240 600S380 520 420 540V700C340 690 300 760 200 740S40 700 -20 730z") }
private val boardParks by lazy { listOf(p("M230 230h110v80c0 10-8 18-18 18h-74c-10 0-18-8-18-18z"), p("M30 330h80v60c0 8-6 14-14 14H44c-8 0-14-6-14-14z")) }

/** Default board route ("Choix du trajet"). */
const val BOARD_ROUTE = "M90 330 C 150 220, 250 260, 300 120"
const val BOARD_ROUTE_DRIVER = "M90 520 C 150 400, 240 420, 300 120"
const val BOARD_ROUTE_DETAIL = "M40 700 C 120 420, 260 500, 300 120"
const val BOARD_ROUTE_TRIP = "M70 560 C 120 430, 240 420, 300 120"

/**
 * Decorative board map (390 x 844 artboard, slice-fit): lavender ground, lavender river, lime-tinted parks, light blocks,
 * white curved roads with dashed centre lines; optional violet route with a glow that draws, then a dark pin with a
 * lime centre that drops with a bounce at (300,120). Not a real map: use only where the screen had a decorative backdrop.
 */
@Composable
fun BoardMap(modifier: Modifier = Modifier, route: String? = null, key: Any? = Unit) {
    val routePath = remember(route) { route?.let(::p) }
    val draw = rememberBoardProgress(key, 350, 1400, BubuBoardEase.Draw)
    val drop = rememberBoardProgress(key, 1600, 600, BubuBoardEase.Pop)
    Canvas(modifier.background(Color(0xFFEDE8F8))) {
        val k = maxOf(size.width / 390f, size.height / 844f)
        val ox = (size.width - 390f * k) / 2f
        val oy = boardMapOffsetY(size.width, size.height, routePath)
        clipRect {
            translate(ox, oy) {
                scale(k, k, pivot = Offset.Zero) {
                    drawPath(boardRiver, Color(0xFFDCD3FA))
                    boardParks.forEach { drawPath(it, Color(0xFFE6F7C9)) }
                    for (i in 0 until 22) {
                        drawRoundRect(Color(0xFFF7F4FE), Offset(((i * 83) % 360 + 6).toFloat(), ((i * 139) % 800 + 10).toFloat()),
                            Size((34 + (i * 17) % 40).toFloat(), (26 + (i * 13) % 34).toFloat()), CornerRadius(8f))
                    }
                    boardRoads.forEach { drawPath(it, Color.White, style = Stroke(16f, cap = StrokeCap.Round)) }
                    boardDashed.forEach { drawPath(it, Color(0xFFE2DAF6), style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))) }
                    if (routePath != null) {
                        drawTrimmedPath(routePath, draw, BubuColor.Navy.copy(alpha = 0.25f), 16f)
                        drawTrimmedPath(routePath, draw, BubuColor.Navy, 6f)
                        val a = drop.coerceIn(0f, 1.2f)
                        if (a > 0f) {
                            val c = Offset(300f, 120f - 30f * (1f - drop))
                            drawCircle(BubuColor.TextPrimary.copy(alpha = a.coerceAtMost(1f)), 13f, c)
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
fun BoardRadar(modifier: Modifier = Modifier, active: Boolean = true, color: Color = BubuColor.Navy, dot: Boolean = true) {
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
/** Board phone ground: lavender radial glow top-right fading to #F6F3FC. */
@Composable
fun BoardBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(BubuColor.Background).drawBehind {
        drawRect(Brush.radialGradient(listOf(Color(0xFFE6DCFF), BubuColor.Background), center = Offset(size.width * 0.8f, 0f), radius = size.width * 1.2f))
    }, content = content)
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
