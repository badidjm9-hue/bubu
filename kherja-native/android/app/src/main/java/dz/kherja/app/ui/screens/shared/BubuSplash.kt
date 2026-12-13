package dz.kherja.app.ui.screens.shared

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow

// Splash colours. Fixed on purpose: the splash is brand art on the logo's own navy ground.
private val Navy1 = Color(0xFF5126D8)
private val Navy2 = Color(0xFF4520C2)
private val Navy3 = Color(0xFF3A1AA8)
private val SkyBlue = Color(0xFFB9A4FF)
private val Shell = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private val Decel = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val Pop = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/** The BUBU "B" logo, traced from the brand artwork. Box: 463 x 606. */
private const val LOGO_W = 463f
private const val LOGO_H = 606f
private const val LOGO_D = "M41.0 582.9 L41.0 563.7L52.2 564.4 C70.3 565.6 78.7 567.5 109.0 577.6 C163.4 595.7 186.9 600.4 229.5 601.7 C280.2 603.1 319.3 595.7 359.0 577.3 C383.1 566.0 408.5 546.0 424.5 525.5 C467.5 470.6 470.6 400.8 431.9 354.7 C416.7 336.6 396.0 323.5 369.7 315.6 C333.0 304.5 289.1 304.7 233.2 316.1 C204.2 322.0 204.1 321.6 234.0 322.3 C266.7 323.0 282.6 325.3 305.5 332.7 C336.0 342.5 361.0 362.0 372.3 384.5 C381.4 402.7 382.9 427.0 376.4 449.8 C372.8 462.5 362.4 482.9 353.7 494.6 C326.4 531.1 281.9 557.9 240.0 563.1 C221.7 565.4 208.3 563.0 150.0 546.6 C120.3 538.2 98.9 533.3 82.5 530.9 C78.1 530.3 58.9 529.6 39.8 529.3 L5.0 528.8L5.0 565.4 L5.0 602.0L23.0 602.0 L41.0 602.0L41.0 582.9 Z M23.5 398.2 L40.5 392.4L41.0 379.7 L41.5 366.9L60.0 360.6 C70.2 357.1 92.2 349.4 109.0 343.6 C143.9 331.5 175.4 321.2 259.5 294.5 C332.3 271.5 356.6 259.5 381.6 234.6 C401.4 214.7 413.8 191.3 419.1 163.8 C420.9 154.1 421.2 150.2 420.7 135.5 C420.3 120.9 419.8 116.9 417.2 107.0 C412.1 87.2 405.8 74.4 393.4 58.4 C373.5 32.7 344.6 15.0 309.5 6.9 C297.8 4.3 266.3 3.2 251.0 4.9 C205.6 10.2 146.0 27.9 32.1 69.9 C17.1 75.5 4.6 80.0 4.4 80.0 C4.2 80.0 4.0 103.6 4.0 132.5 L4.0 185.0L6.2 184.5 C7.5 184.2 15.5 181.5 24.0 178.6 L39.5 173.2L40.0 144.5 L40.5 115.7L47.5 113.3 C56.2 110.3 128.2 87.8 148.5 81.7 C206.9 64.1 241.8 56.3 273.0 54.0 C329.5 49.7 365.2 73.3 369.6 117.8 C370.8 131.0 366.8 150.0 359.4 165.5 C357.6 169.3 352.9 176.8 349.0 182.0 C316.3 225.6 253.4 260.3 127.5 304.2 C105.3 311.9 55.6 328.5 45.8 331.5 L41.0 332.9L41.0 313.9 C41.0 303.5 40.8 295.0 40.6 295.0 C39.9 295.0 10.8 305.1 7.3 306.6 L4.0 307.9L4.0 355.9 C4.0 393.7 4.3 404.0 5.2 404.0 C5.9 404.0 14.1 401.4 23.5 398.2 Z"
private val LogoPath: Path by lazy { androidx.compose.ui.graphics.vector.PathParser().parsePathString(LOGO_D).toPath().apply { fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd } }

/** Set by the splash right before it hands over: [SplashWipeHost] then opens the next screen through a growing ring. */
object SplashWipe {
    var pending by mutableStateOf(false)
}

/** Every animated value of the opening. All 1 = the final frame the wipe starts from. */
private class SplashValues(final: Boolean) {
    private val v = if (final) 1f else 0f
    val reveal = Animatable(v); val settle = Animatable(v); val shine = Animatable(v); val halo = Animatable(v)
    val word = Animatable(v); val tag = Animatable(v); val cta = Animatable(v)
}

// Stage geometry (390 x 844 design stage): the B is 210 tall, centred at (195, LOGO_CY).
private const val LOGO_HEIGHT = 210f
private const val LOGO_CY = 350f

/** Draws the B at stage scale [k]: revealed along a diagonal "road" sweep, settling with a pop, then a light glint crosses it. */
private fun DrawScope.drawLogo(k: Float, v: SplashValues) {
    val sc = LOGO_HEIGHT / LOGO_H * k
    val w = LOGO_W * sc; val h = LOGO_H * sc
    val cx = 195f * k; val cy = LOGO_CY * k
    // soft blue halo behind the mark
    val ha = v.halo.value.coerceIn(0f, 1f)
    if (ha > 0f) drawCircle(Brush.radialGradient(listOf(SkyBlue.copy(alpha = 0.32f * ha), Color.Transparent), Offset(cx, cy), 230f * k), 230f * k, Offset(cx, cy))
    val st = 0.86f + 0.14f * v.settle.value
    withTransform({ scale(st, st, pivot = Offset(cx, cy)); translate(cx - w / 2f, cy - h / 2f); scale(sc, sc, pivot = Offset.Zero) }) {
        // diagonal reveal: bottom-left to top-right, like a road being traced
        val r = v.reveal.value.coerceIn(0f, 1f)
        val reach = (LOGO_W + LOGO_H) * r
        val clip = Path().apply { moveTo(0f, LOGO_H); lineTo(reach, LOGO_H); lineTo(0f, LOGO_H - reach); close()
            if (r >= 1f) { reset(); addRect(androidx.compose.ui.geometry.Rect(-10f, -10f, LOGO_W + 10f, LOGO_H + 10f)) } }
        clipPath(clip) {
            drawPath(LogoPath, Color(0xFFF3F6FF))
            // leading edge glow while revealing
            if (r in 0.01f..0.99f) drawPath(LogoPath, Brush.linearGradient(listOf(Color.Transparent, SkyBlue, Color.White), Offset(reach - 140f, LOGO_H), Offset(reach, LOGO_H - 0f)))
        }
        // glint crossing the finished mark
        val sh = v.shine.value
        if (sh > 0f && sh < 1f) {
            val x = -200f + (LOGO_W + 400f) * sh
            drawPath(LogoPath, Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.95f), Color.Transparent), Offset(x - 90f, 0f), Offset(x + 90f, 120f)))
        }
    }
}

internal fun DrawScope.drawSkyline(k: Float, lit: Float) {
    val b = listOf(floatArrayOf(6f, 90f, 44f), floatArrayOf(56f, 60f, 30f), floatArrayOf(92f, 108f, 40f), floatArrayOf(138f, 40f, 34f), floatArrayOf(178f, 96f, 46f), floatArrayOf(230f, 70f, 36f), floatArrayOf(272f, 112f, 42f), floatArrayOf(320f, 52f, 32f), floatArrayOf(356f, 100f, 40f))
    scale(k, k, pivot = Offset.Zero) {
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF2D6BD8).copy(alpha = 0.55f)), 0f, 230f), size = Size(390f, 230f))
        b.forEach { r -> drawRect(Color(0xFF0A1224), Offset(r[0], r[1]), Size(r[2], 230f - r[1])) }
        b.forEachIndexed { bi, r ->
            var y = r[1] + 10f
            while (y < 218f) {
                var x = r[0] + 6f
                while (x < r[0] + r[2] - 6f) {
                    val h = ((x * 7f + y * 13f + bi * 5f).toInt() % 5)
                    if (h < 2) {
                        val order = (((x * 3f + y * 11f).toInt()) % 97) / 97f
                        val a = ((lit - order) * 8f).coerceIn(0f, 1f) * 0.9f
                        if (a > 0f) drawRect((if (bi % 2 == 0) Color(0xFFFFD98A) else Color(0xFF9CCBFF)).copy(alpha = a), Offset(x, y), Size(4f, 6f))
                    }
                    x += 10f
                }
                y += 14f
            }
        }
    }
}

/**
 * The opening on its 390 x 844 stage, scaled to the screen width: the B is traced in along a diagonal like a road,
 * settles with a small pop inside a blue halo, a glint crosses it, then BUBU and the tagline rise beneath.
 */
@Composable
private fun SplashScene(v: SplashValues) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Navy1, Navy2, Navy3)))) {
        val s = maxWidth.value / 390f
        val top = (maxHeight.value - 844f * s) / 2f
        val d = LocalDensity.current.density
        val tag = stringResource(R.string.brand_tagline)
        Canvas(Modifier.fillMaxSize()) {
            withTransform({ translate(0f, top * d) }) { drawLogo(s * d, v) }
        }
        Text("BUBU", color = Color.White, fontSize = (34f * s).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (10f * s).sp,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = (top + 490f * s).dp)
                .graphicsLayer { alpha = v.word.value.coerceIn(0f, 1f); translationY = (1f - v.word.value) * 18f * s * d })
        Text(tag, color = Color.White.copy(alpha = 0.72f), fontSize = (17f * s).sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = (top + 545f * s).dp)
                .graphicsLayer { alpha = v.tag.value.coerceIn(0f, 1f); translationY = (1f - v.tag.value) * 12f * s * d })
    }
}

/**
 * Plays the opening, then (unless Reduce Motion) flags [SplashWipe] so the next screen opens through a growing ring.
 * [fast] is for returning users: the same story, about 40 % shorter.
 */
@Composable
fun BubuSplash(onFinished: () -> Unit, fast: Boolean = false, reduced: Boolean = dz.kherja.app.ui.glass.motion.bubuMotion().reduced, animateInPreview: Boolean = false) {
    val still = reduced || (LocalInspectionMode.current && !animateInPreview)
    val v = remember { SplashValues(final = still) }
    LaunchedEffect(Unit) {
        if (still) { delay(900); onFinished(); return@LaunchedEffect }
        val k = if (fast) 0.6f else 1f
        fun ms(x: Int) = (x * k).toInt()
        launch { v.halo.animateTo(1f, tween(ms(1400), easing = Shell)) }
        launch { v.reveal.animateTo(1f, tween(ms(1100), easing = FastOutSlowInEasing)) }
        launch { v.settle.animateTo(1f, tween(ms(900), easing = Pop)) }
        launch { delay(ms(1150).toLong()); v.shine.animateTo(1f, tween(ms(750), easing = LinearEasing)) }
        launch { delay(ms(1250).toLong()); v.word.animateTo(1f, tween(ms(650), easing = Decel)) }
        launch { delay(ms(1500).toLong()); v.tag.animateTo(1f, tween(ms(600), easing = Decel)) }
        if (fast) {
            delay(ms(2600).toLong())
            SplashWipe.pending = true
            onFinished()
        } else {
            delay(2000)
            launch { v.cta.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 300f)) }
        }
    }
    Box(Modifier.fillMaxSize()) {
        SplashScene(v)
        // First launch (reference): an outlined "Get started" pill and the page dots; the user starts the app, the splash never times out on them.
        if (!fast) {
            val label = stringResource(R.string.gs_get_started)
            androidx.compose.foundation.layout.Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp)
                    .graphicsLayer { alpha = v.cta.value.coerceIn(0f, 1f); translationY = (1f - v.cta.value) * 40f },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp)).background(Color.White)
                        
                        .clickable(enabled = v.cta.value > 0.5f, onClickLabel = label) { SplashWipe.pending = true; onFinished() },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                ) {
                    Text(label, color = Navy1, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
                    dz.kherja.app.ui.glass.BubuIcon("arrow_forward", size = 24.dp, tint = Navy1, mirror = true)
                }
                Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    repeat(3) { i -> Box(Modifier.size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (i == 0) Color.White else Color(0xFF3A4766))) }
                }
            }
        }
    }
}

/** Sits above the whole app. While [SplashWipe.pending] it draws the splash's final frame with a circular hole that grows from the mark. */
@Composable
fun SplashWipeHost() {
    if (!SplashWipe.pending) return
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(1000, easing = LinearEasing))
        SplashWipe.pending = false
    }
    SplashWipeFrame { p.value }
}

/** One frame of the wipe at [progress] (0..1): the final splash with a growing circular hole and a bright ring on its edge. */
@Composable
internal fun SplashWipeFrame(progress: () -> Float) {
    val scene = remember { SplashValues(final = true) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val s = maxWidth.value / 390f
        val top = (maxHeight.value - 844f * s) / 2f
        val d = LocalDensity.current.density
        Box(Modifier.fillMaxSize().drawWithContent {
            val t = progress().coerceIn(0f, 1f)
            val e = 1f - (1f - t).pow(3)
            val r = (4f + e * 1100f) * s * d
            val c = Offset(195f * s * d, (top + LOGO_CY * s) * d)
            val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
            clipPath(hole, clipOp = ClipOp.Difference) { this@drawWithContent.drawContent() }
            val a = (1f - ((t - 0.75f) / 0.25f).coerceIn(0f, 1f)) * 0.9f
            if (a > 0f) {
                drawCircle(SkyBlue.copy(alpha = a * 0.35f), r, c, style = Stroke(26f * d))
                drawCircle(SkyBlue.copy(alpha = a), r, c, style = Stroke(5f * d))
            }
        }) { SplashScene(scene) }
    }
}
