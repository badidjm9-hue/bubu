package dz.kherja.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalInspectionMode
import kotlin.math.PI
import kotlin.math.sin

/** One-shot burst of brand confetti (blue and white squares and dots) with real gravity. Draws nothing under Reduce Motion. */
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
    val colors = listOf(Color(0xFF4DA3FF), Color.White, Color(0xFF1E6FE0), Color(0xFF9CCBFF))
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
