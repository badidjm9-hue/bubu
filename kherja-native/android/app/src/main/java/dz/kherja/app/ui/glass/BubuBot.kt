package dz.kherja.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** What BUBU the robot is doing. Each mood is one clear state (waiting, greeting, searching, celebrating). */
enum class BotMood { Idle, Wave, Search, Happy }

private val Violet = Color(0xFF5B3DF5)
private val VioletLight = Color(0xFF8C74FF)
private val VioletDeep = Color(0xFF4A2FE0)
private val Lime = Color(0xFFC7F25E)
private val Face = Color(0xFF1B1640)
private val FaceTop = Color(0xFF2A2358)
private val Ink = Color(0xFF1E1A3C)
private val Shell = Color(0xFFE7E2FB)
private val Cheek = Color(0xCCFF8FB8)

/**
 * The BUBU mascot, drawn in code (no image asset, crisp at any size, follows the Fresh Pop palette).
 * Idle: floats, blinks, antenna sways. Wave: waves the right arm. Search: eyes scan left/right and sonar rings pulse.
 * Happy: squash-and-stretch jump with smiling eyes. Reduce Motion / previews: a still pose of the same mood.
 */
@Composable
fun BubuBot(mood: BotMood, modifier: Modifier = Modifier, size: Dp = 160.dp, contentDescription: String? = null) {
    val still = dz.kherja.app.ui.glass.motion.bubuMotion().reduced || LocalInspectionMode.current
    val t = rememberInfiniteTransition(label = "bot")
    val float by if (still) remember { androidx.compose.runtime.mutableFloatStateOf(0f) } else t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "float")
    val blink by if (still) remember { androidx.compose.runtime.mutableFloatStateOf(1f) } else t.animateFloat(1f, 1f, infiniteRepeatable(keyframes { durationMillis = 4200; 1f at 3900; 0.1f at 4000; 1f at 4120 }), label = "blink")
    val wave by if (still || mood != BotMood.Wave) remember { androidx.compose.runtime.mutableFloatStateOf(if (mood == BotMood.Wave) -140f else 0f) }
        else t.animateFloat(-118f, -168f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "wave")
    val scan by if (still || mood != BotMood.Search) remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        else t.animateFloat(-1f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scan")
    val ring by if (still || mood != BotMood.Search) remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
        else t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "ring")
    // Happy: one physical jump on entry, then a gentle bounce loop.
    val jump = remember { Animatable(0f) }
    LaunchedEffect(mood, still) {
        if (mood == BotMood.Happy && !still) {
            jump.snapTo(0f)
            jump.animateTo(1f, keyframes { durationMillis = 900; 0.35f at 300; 0.6f at 540; 0.82f at 740 })
        }
    }
    val bounce by if (still || mood != BotMood.Happy) remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        else t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "bounce")

    Box(modifier.size(size).aspectRatio(300f / 340f).semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.width / 300f
            val floatY = if (still) 0f else (sin(float * 2 * PI).toFloat() * 7f)
            // jump path: down (squash) -> up -> down (squash) -> rest
            val j = jump.value
            val jumpY = when { j < .35f -> j / .35f * 8f; j < .6f -> 8f - (j - .35f) / .25f * 70f; j < .82f -> -62f + (j - .6f) / .22f * 70f; else -> 8f - (j - .82f) / .18f * 8f }
            val squash = when { j in .2f..0.4f -> 0.92f; j in .45f..0.6f -> 1.06f; j in .78f..0.9f -> 0.93f; else -> 1f }
            val happyLoop = if (mood == BotMood.Happy && j >= 1f) -kotlin.math.abs(sin(bounce * PI).toFloat()) * 14f else 0f
            scale(s, s, Offset.Zero) {
                if (mood == BotMood.Search) for (k in 0 until 3) {
                    val p = (ring + k / 3f) % 1f
                    drawCircle(Violet.copy(alpha = (1f - p) * .55f), radius = 40f + p * 150f, center = Offset(150f, 170f), style = Stroke(4f))
                }
                // floor shadow follows the height
                val lift = -(floatY + jumpY + happyLoop)
                drawOval(Ink.copy(alpha = (0.14f - lift / 900f).coerceIn(0.04f, 0.16f)), Offset(150f - 90f * (1f - lift / 300f), 316f), Size(180f * (1f - lift / 300f), 20f))
                translate(0f, floatY + jumpY + happyLoop) {
                    scale(1f / squash, squash, Offset(150f, 316f)) { drawBot(this, mood, blink, wave, scan) }
                }
            }
        }
    }
}

private fun drawBot(d: DrawScope, mood: BotMood, blink: Float, waveDeg: Float, scan: Float) = with(d) {
    val shellBrush = Brush.verticalGradient(listOf(Color.White, Shell))
    val bodyBrush = Brush.verticalGradient(listOf(VioletLight, VioletDeep), startY = 178f, endY = 298f)
    // left arm
    drawPath(Path().apply { moveTo(82f, 198f); cubicTo(54f, 204f, 40f, 232f, 48f, 260f) }, shellBrush, style = Stroke(30f, cap = StrokeCap.Round))
    // right arm (waves around the shoulder)
    rotate(waveDeg, Offset(218f, 198f)) {
        drawPath(Path().apply { moveTo(218f, 198f); cubicTo(246f, 204f, 260f, 232f, 252f, 260f) }, shellBrush, style = Stroke(30f, cap = StrokeCap.Round))
    }
    drawRoundRect(bodyBrush, Offset(84f, 178f), Size(132f, 120f), CornerRadius(56f))
    drawRoundRect(Color.White.copy(alpha = .95f), Offset(112f, 208f), Size(76f, 52f), CornerRadius(18f))
    drawContext.canvas.nativeCanvas.drawText("B", 150f, 248f, android.graphics.Paint().apply {
        color = android.graphics.Color.rgb(0x5B, 0x3D, 0xF5); textSize = 36f; textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true; isAntiAlias = true
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
    })
    drawRoundRect(shellBrush, Offset(104f, 282f), Size(34f, 34f), CornerRadius(16f))
    drawRoundRect(shellBrush, Offset(162f, 282f), Size(34f, 34f), CornerRadius(16f))
    // head: tilts while scanning
    rotate(scan * 6f, Offset(150f, 196f)) {
        drawRoundRect(shellBrush, Offset(147f, 2f), Size(6f, 30f), CornerRadius(3f))
        drawCircle(Lime, 13f, Offset(150f + scan * 3f, 8f))
        drawRoundRect(shellBrush, Offset(42f, 28f), Size(216f, 168f), CornerRadius(84f))
        drawRoundRect(bodyBrush, Offset(30f, 86f), Size(26f, 62f), CornerRadius(13f))
        drawRoundRect(bodyBrush, Offset(244f, 86f), Size(26f, 62f), CornerRadius(13f))
        drawRoundRect(Brush.verticalGradient(listOf(FaceTop, Face), startY = 52f, endY = 172f), Offset(62f, 52f), Size(176f, 120f), CornerRadius(58f))
        if (mood == BotMood.Happy) {
            for (cx in listOf(112f, 188f)) drawPath(Path().apply { moveTo(cx - 20f, 112f); quadraticTo(cx, 82f, cx + 20f, 112f) }, Color.White, style = Stroke(8f, cap = StrokeCap.Round))
        } else {
            for (cx in listOf(112f, 188f)) {
                val h = 50f * blink
                drawOval(Brush.radialGradient(listOf(Color.White, Color(0xFFCFF7FF)), Offset(cx, 98f), 30f), Offset(cx - 19f, 104f - h / 2f), Size(38f, h))
                if (blink > .5f) {
                    val px = cx + 6f + scan * 9f
                    drawCircle(Ink, 9f, Offset(px, 98f)); drawCircle(Color.White, 3f, Offset(px + 3f, 94f))
                }
            }
        }
        drawOval(Cheek, Offset(76f, 132f), Size(20f, 12f)); drawOval(Cheek, Offset(204f, 132f), Size(20f, 12f))
        val mouth = Path().apply {
            if (mood == BotMood.Happy) { moveTo(128f, 136f); quadraticTo(150f, 166f, 172f, 136f) } else if (mood == BotMood.Search) { moveTo(138f, 146f); lineTo(162f, 146f) } else { moveTo(130f, 138f); quadraticTo(150f, 156f, 170f, 138f) }
        }
        drawPath(mouth, Lime, style = Stroke(7f, cap = StrokeCap.Round))
    }
}

/** One-shot burst of brand confetti (violet/lime/pink squares and dots) with real gravity. Draws nothing under Reduce Motion. */
@Composable
fun BubuConfetti(modifier: Modifier = Modifier, key: Any? = Unit, pieces: Int = 36) {
    val still = dz.kherja.app.ui.glass.motion.bubuMotion().reduced || LocalInspectionMode.current
    if (still) return
    val progress = remember(key) { Animatable(0f) }
    val seeds = remember(key) {
        val r = java.util.Random(7L + (key?.hashCode() ?: 0))
        List(pieces) { floatArrayOf((-PI / 2 + (r.nextFloat() - .5f) * 2.2f).toFloat(), 420f + r.nextFloat() * 380f, (r.nextFloat() - .5f) * 900f, (it % 4).toFloat(), if (it % 3 == 0) 1f else 0f) }
    }
    LaunchedEffect(key) { progress.snapTo(0f); progress.animateTo(1f, tween(1800, easing = LinearEasing)) }
    val colors = listOf(Violet, Lime, Color(0xFFFF8FB8), VioletLight)
    Canvas(modifier) {
        val t = progress.value * 1.6f
        if (progress.value >= 1f) return@Canvas
        val origin = Offset(size.width / 2f, size.height * 0.42f)
        val dpx = density
        seeds.forEach { s ->
            val vx = kotlin.math.cos(s[0]) * s[1]; val vy = sin(s[0]) * s[1]
            val x = origin.x + vx * t * .6f * dpx / 2.6f
            val y = origin.y + (vy * t + .5f * 1300f * t * t) * dpx / 2.6f
            val alpha = if (progress.value > .75f) (1f - progress.value) / .25f else 1f
            rotate(s[2] * t, Offset(x, y)) {
                val c = colors[s[3].toInt()].copy(alpha = alpha)
                if (s[4] > 0f) drawRoundRect(c, Offset(x - 7 * dpx, y - 7 * dpx), Size(14 * dpx, 14 * dpx), CornerRadius(4 * dpx))
                else drawCircle(c, 4.5f * dpx, Offset(x, y))
            }
        }
    }
}
