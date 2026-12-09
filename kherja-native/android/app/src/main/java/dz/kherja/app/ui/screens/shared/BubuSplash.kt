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
import dz.kherja.app.ui.glass.drawBubuMark
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.pow

// Night Blue splash colours. Fixed on purpose: the splash is brand art on its own dark ground.
private val Navy1 = Color(0xFF0E1A33)
private val Navy2 = Color(0xFF080F1F)
private val Navy3 = Color(0xFF05080F)
private val SkyBlue = Color(0xFF4DA3FF)
private val Shell = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
private val Decel = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val Pop = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/** Set by the splash right before it hands over: [SplashWipeHost] then opens the next screen through a growing ring. */
object SplashWipe {
    var pending by mutableStateOf(false)
}

/** Every animated value of the opening. All 1 = the final frame the wipe starts from. */
private class SplashValues(final: Boolean) {
    private val v = if (final) 1f else 0f
    val ring = Animatable(v); val car = Animatable(v); val swoosh = Animatable(v); val bg = Animatable(v)
    val left = Animatable(v); val right = Animatable(v); val tag = Animatable(v)
    val sky = Animatable(v); val lit = Animatable(v); val vehicle = Animatable(v); val glow = Animatable(v)
}

private fun DrawScope.drawSkyline(k: Float, lit: Float) {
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

private fun DrawScope.drawCarFront(k: Float, glow: Float) {
    scale(k, k, pivot = Offset.Zero) {
        drawOval(Brush.verticalGradient(listOf(SkyBlue.copy(alpha = 0.30f), Color.Transparent), 139f, 165f), Offset(10f, 139f), Size(340f, 26f))
        drawOval(Color.Black.copy(alpha = 0.35f), Offset(30f, 143f), Size(300f, 14f))
        drawRoundRect(Color(0xFF070B14), Offset(38f, 116f), Size(40f, 36f), CornerRadius(11f)); drawRoundRect(Color(0xFF070B14), Offset(282f, 116f), Size(40f, 36f), CornerRadius(11f))
        val cabin = Path().apply { moveTo(92f, 80f); lineTo(112f, 40f); quadraticBezierTo(116f, 33f, 125f, 33f); lineTo(235f, 33f); quadraticBezierTo(244f, 33f, 248f, 40f); lineTo(268f, 80f); close() }
        drawPath(cabin, Color(0xFFF4F7FC))
        val glass = Path().apply { moveTo(104f, 78f); lineTo(120f, 44f); quadraticBezierTo(122f, 41f, 127f, 41f); lineTo(233f, 41f); quadraticBezierTo(238f, 41f, 240f, 44f); lineTo(256f, 78f); close() }
        drawPath(glass, Brush.verticalGradient(listOf(Color(0xFF1B2A4A), Color(0xFF0B1426)), 41f, 78f))
        val body = Path().apply { moveTo(30f, 118f); cubicTo(30f, 96f, 40f, 83f, 64f, 78f); lineTo(296f, 78f); cubicTo(320f, 83f, 330f, 96f, 330f, 118f); lineTo(330f, 132f); quadraticBezierTo(330f, 138f, 324f, 138f); lineTo(36f, 138f); quadraticBezierTo(30f, 138f, 30f, 132f); close() }
        drawPath(body, Brush.verticalGradient(listOf(Color.White, Color(0xFFEEF2F8), Color(0xFFC9D2E2)), 78f, 138f))
        val hood = Path().apply { moveTo(62f, 78f); lineTo(92f, 63f); lineTo(268f, 63f); lineTo(298f, 78f) }
        drawPath(hood, Color(0xFFD2DAE8), style = Stroke(2f))
        fun light() {
            val p = Path().apply { moveTo(42f, 96f); quadraticBezierTo(74f, 86f, 118f, 95f); lineTo(113f, 109f); quadraticBezierTo(74f, 104f, 44f, 108f); close() }
            drawPath(p, Color.White); drawPath(p, Color(0xFFBCC7DB), style = Stroke(1.5f))
            val q = Path().apply { moveTo(52f, 98f); quadraticBezierTo(78f, 92f, 106f, 98f); lineTo(104f, 103f); quadraticBezierTo(78f, 100f, 53f, 103f); close() }
            drawPath(q, Color(0xFFCFE6FF))
        }
        light(); withTransform({ translate(360f, 0f); scale(-1f, 1f, pivot = Offset.Zero) }) { light() }
        if (glow > 0f) {
            val r = 30f * glow
            listOf(82f, 278f).forEach { cx -> drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.95f), Color(0xFF9CCBFF).copy(alpha = 0.55f), SkyBlue.copy(alpha = 0f)), Offset(cx, 101f), r), r, Offset(cx, 101f)) }
        }
        drawRoundRect(Color(0xFF0F172A), Offset(128f, 100f), Size(104f, 24f), CornerRadius(9f))
        drawCircle(Color(0xFFD5DCE9), 8f, Offset(180f, 94f)); drawCircle(Color(0xFF9AA6BD), 8f, Offset(180f, 94f), style = Stroke(1.5f))
        drawRoundRect(Color.White, Offset(148f, 125f), Size(64f, 15f), CornerRadius(2.5f)); drawRoundRect(Color(0xFF9AA6BD), Offset(148f, 125f), Size(64f, 15f), CornerRadius(2.5f), style = Stroke(1.2f))
    }
}

/**
 * The opening of the BUBU film on its 390 x 844 stage, scaled to the screen width: the ring draws itself, the car pops inside it
 * and the road sweeps through, BU and BU slide in from both sides, the skyline rises and lights its windows one by one, and the
 * white car drives in and lights its headlights.
 */
@Composable
private fun SplashScene(v: SplashValues) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Navy1, Navy2, Navy3)))) {
        val s = maxWidth.value / 390f
        val top = (maxHeight.value - 844f * s) / 2f
        val d = LocalDensity.current.density
        val tag = stringResource(R.string.brand_tagline)
        Canvas(Modifier.fillMaxSize()) {
            val k = s * d
            // diagonal road glow behind everything
            val sw = Path().apply { moveTo(-20f, 620f); cubicTo(120f, 560f, 260f, 470f, 410f, 380f); lineTo(410f, 430f); cubicTo(270f, 520f, 130f, 600f, -20f, 680f); close() }
            withTransform({ translate(0f, top * d); scale(k, k, pivot = Offset.Zero) }) { drawPath(sw, Brush.linearGradient(listOf(Color(0xFF1E6FE0).copy(alpha = 0f), SkyBlue.copy(alpha = 0.55f)), Offset(-20f, 680f), Offset(410f, 380f)), alpha = v.bg.value.coerceIn(0f, 1f)) }
            // mark
            withTransform({ translate(115f * k, (top + 96f * s) * d) }) { drawBubuMark(k, v.ring.value, v.car.value, v.swoosh.value) }
            // skyline + car
            withTransform({ translate(0f, (top + 440f * s + (1f - v.sky.value) * 110f * s) * d) }) { drawSkyline(k, v.lit.value) }
            withTransform({ translate((-14f - (1f - v.vehicle.value) * 470f) * k, (top + 520f * s) * d) }) { drawCarFront(418f / 360f * k, v.glow.value) }
        }
        Row(Modifier.align(Alignment.TopCenter).offset(y = (top + 262f * s).dp)) {
            Text("BU", color = Color.White, fontSize = (72f * s).sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, letterSpacing = (-2f * s).sp,
                modifier = Modifier.graphicsLayer { alpha = v.left.value.coerceIn(0f, 1f); translationX = (1f - v.left.value) * -70f * s * d })
            Text("BU", color = SkyBlue, fontSize = (72f * s).sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic, letterSpacing = (-2f * s).sp,
                modifier = Modifier.graphicsLayer { alpha = v.right.value.coerceIn(0f, 1f); translationX = (1f - v.right.value) * 70f * s * d })
        }
        Text(tag, color = Color.White, fontSize = (19f * s).sp, fontWeight = FontWeight.Medium,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = (top + 352f * s).dp).graphicsLayer { alpha = v.tag.value; translationY = (1f - v.tag.value) * 12f * s * d })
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
        launch { v.bg.animateTo(1f, tween(ms(1200), easing = Shell)) }
        launch { v.ring.animateTo(1f, tween(ms(1000), easing = FastOutSlowInEasing)) }
        launch { delay(ms(420).toLong()); v.car.animateTo(1f, tween(ms(600), easing = Pop)) }
        launch { delay(ms(700).toLong()); v.swoosh.animateTo(1f, tween(ms(800), easing = FastOutSlowInEasing)) }
        launch { delay(ms(800).toLong()); v.left.animateTo(1f, tween(ms(700), easing = FastOutSlowInEasing)) }
        launch { delay(ms(800).toLong()); v.right.animateTo(1f, tween(ms(700), easing = FastOutSlowInEasing)) }
        launch { delay(ms(1350).toLong()); v.tag.animateTo(1f, tween(ms(600), easing = FastOutSlowInEasing)) }
        launch { delay(ms(900).toLong()); v.sky.animateTo(1f, tween(ms(1000), easing = Shell)) }
        launch { delay(ms(1500).toLong()); v.lit.animateTo(1.2f, tween(ms(1100), easing = LinearEasing)) }
        launch { delay(ms(1100).toLong()); v.vehicle.animateTo(1f, tween(ms(1300), easing = Decel)) }
        launch { delay(ms(2100).toLong()); v.glow.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 120f)) }
        delay(ms(3500).toLong())
        SplashWipe.pending = true
        onFinished()
    }
    SplashScene(v)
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
            val c = Offset(195f * s * d, (top + 176f * s) * d)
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
