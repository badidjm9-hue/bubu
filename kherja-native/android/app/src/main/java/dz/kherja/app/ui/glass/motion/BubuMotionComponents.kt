package dz.kherja.app.ui.glass.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.Text

/** Pure frame math of the reference `enter` (shared by runtime + snapshot frames): alpha and translateY (dp) at [elapsedMs]. */
object BubuEnterFrame {
    fun progress(elapsedMs: Long, index: Int): Float {
        val local = (elapsedMs - BubuMotionTokens.staggerDelay(index)).toFloat() / BubuMotionTokens.ENTER_MS
        return BubuMotionTokens.Enter.transform(local.coerceIn(0f, 1f))
    }
    fun alpha(p: Float) = dz.kherja.app.ui.glass.BubuMotionSpec.EnterFromOpacity + (1f - dz.kherja.app.ui.glass.BubuMotionSpec.EnterFromOpacity) * p
    fun translateDp(p: Float) = dz.kherja.app.ui.glass.BubuMotionSpec.EnterFromTranslateY * (1f - p)
}

/**
 * Reference `enter` for a list row / card that appears: opacity 0→1, translateY 14 dp→0, 420 ms, delay 50+60·i ms.
 * Runs ONCE per composition of the key, drawn in graphicsLayer (no relayout). Reduce Motion and inspection/preview
 * render the final frame. [frameMs] pins the elapsed time (snapshot key frames use the same math as runtime).
 */
@Composable
fun BubuEnterItem(index: Int = 0, modifier: Modifier = Modifier, frameMs: Long? = null, content: @Composable () -> Unit) {
    val m = bubuMotion()
    val static = m.reduced || androidx.compose.ui.platform.LocalInspectionMode.current
    val elapsed = remember { Animatable(if (static) 10_000f else 0f) }
    LaunchedEffect(Unit) {
        if (!static) elapsed.animateTo((BubuMotionTokens.staggerDelay(index) + BubuMotionTokens.ENTER_MS).toFloat(), tween(BubuMotionTokens.staggerDelay(index) + BubuMotionTokens.ENTER_MS, easing = LinearEasing))
    }
    val t = frameMs ?: elapsed.value.toLong()
    Box(modifier.graphicsLayer {
        val p = BubuEnterFrame.progress(t, index)
        alpha = BubuEnterFrame.alpha(p); translationY = BubuEnterFrame.translateDp(p) * density
    }) { content() }
}

/** Fade-through for a state change (ride / offer / commission / driver online states). */
@Composable
fun <S> BubuStateContent(target: S, modifier: Modifier = Modifier, label: String = "state", content: @Composable (S) -> Unit) {
    AnimatedContent(target, modifier, transitionSpec = bubuMotion().stateTransform(), contentAlignment = Alignment.TopStart, label = label) { content(it) }
}

/**
 * Odometer for a money amount: when [value] changes the formatted [text] rolls up (higher) or down (lower).
 * Only the text node animates (graphicsLayer via AnimatedContent), never the card layout.
 */
@Composable
fun AnimatedAmount(value: Double, text: String, style: TextStyle, modifier: Modifier = Modifier) {
    // prototype `.price.bump`: on every change the amount hops up 4 dp and grows to 1.06, then settles (350 ms)
    val m = bubuMotion()
    val bump = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(value) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        if (!m.reduced) { bump.snapTo(0f); bump.animateTo(1f, tween(350, easing = LinearEasing)) }
    }
    AnimatedContent(AmountKey(value, text), modifier.graphicsLayer {
        val k = if (bump.value <= 0f || bump.value >= 1f) 0f else kotlin.math.sin(bump.value * Math.PI).toFloat()
        scaleX = 1f + 0.06f * k; scaleY = 1f + 0.06f * k; translationY = -4f * density * k
    }, transitionSpec = m.odometerTransform(), label = "amount") { k ->
        Text(k.text, style = style, maxLines = 1)
    }
}

/** Comparable by value so the odometer knows the direction. */
data class AmountKey(val value: Double, val text: String) : Comparable<AmountKey> {
    override fun compareTo(other: AmountKey) = value.compareTo(other.value)
}

/** Counts a number up/down to [value] (earnings counters). Reduce Motion → jumps. */
@Composable
fun AnimatedCounter(value: Double, format: (Double) -> String, style: TextStyle, modifier: Modifier = Modifier) {
    val v by animateFloatAsState(value.toFloat(), bubuMotion().counter(), label = "counter")
    Text(format(v.toDouble()), style = style, modifier = modifier, maxLines = 1)
}

/**
 * Countdown ring (driver incoming request: 18 s window). The arc follows [secondsLeft] smoothly — each
 * second is a linear 1 s tween, so the ring moves continuously without inventing time. [fraction] override for snapshots.
 */
@Composable
fun CountdownRing(secondsLeft: Int, totalSeconds: Int, modifier: Modifier = Modifier, size: Dp = 44.dp, color: Color = BubuColor.Blue, textStyle: TextStyle? = null, fraction: Float? = null) {
    val m = bubuMotion()
    val target = (secondsLeft.coerceAtLeast(0).toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, if (m.reduced) tween(0) else tween(1000, easing = LinearEasing), label = "ring")
    val f = fraction ?: animated
    val urgent = secondsLeft <= 5
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = 3.5.dp.toPx()
            drawCircle(color.copy(alpha = 0.15f), style = Stroke(w))
            drawArc(if (urgent) BubuColor.Danger else color, -90f, 360f * f, false, style = Stroke(w, cap = StrokeCap.Round))
        }
        if (textStyle != null) Text("${secondsLeft.coerceAtLeast(0)}", style = textStyle.copy(color = if (urgent) BubuColor.Danger else textStyle.color))
    }
}

/** Draws [path] trimmed to [fraction] (0..1) — route draw-in on maps. */
fun DrawScope.drawTrimmedPath(path: Path, fraction: Float, color: Color, width: Float) {
    if (fraction >= 0.999f) { drawPath(path, color, style = Stroke(width, cap = StrokeCap.Round)); return }
    val measure = PathMeasure().apply { setPath(path, false) }
    val out = Path()
    measure.getSegment(0f, measure.length * fraction.coerceIn(0f, 1f), out, true)
    drawPath(out, color, style = Stroke(width, cap = StrokeCap.Round))
}

/** Route draw-in progress: 0→1 once per [key] over surface-in·3 (840 ms); Reduce Motion → 1 at once. */
@Composable
fun rememberRouteDraw(key: Any?): Float {
    val m = bubuMotion()
    val a = remember(key) { Animatable(if (m.reduced) 1f else 0f) }
    LaunchedEffect(key) { if (!m.reduced) a.animateTo(1f, tween(BubuMotionTokens.SURFACE_IN_MS * 3, easing = BubuMotionTokens.SurfaceIn)) }
    return a.value
}

/**
 * Marker interpolation between REAL consecutive server positions (no invented movement):
 * when a new fix arrives, the marker glides from the previous fix to the new one over the interval at which fixes
 * have been arriving (capped), then stops exactly on the newest fix. Never extrapolates past the last fix.
 */
class MarkerInterpolator(private val maxGlideMs: Long = 4_000L) {
    data class Fix(val lat: Double, val lng: Double, val atMs: Long)

    var from: Fix? = null; private set
    var to: Fix? = null; private set
    private var glideMs: Long = 0

    /** Feed each server position (ordered by time). Older or duplicate fixes are ignored. */
    fun push(fix: Fix) {
        val last = to
        if (last != null && fix.atMs <= last.atMs) return
        from = last ?: fix
        to = fix
        glideMs = if (last == null) 0 else (fix.atMs - last.atMs).coerceIn(0, maxGlideMs)
    }

    /** Position to draw at wall-clock [nowMs], where [receivedAtMs] is when the newest fix arrived on the device. */
    fun positionAt(nowMs: Long, receivedAtMs: Long): Fix? {
        val a = from ?: return null; val b = to ?: return null
        if (glideMs <= 0) return b
        val t = ((nowMs - receivedAtMs).toDouble() / glideMs).coerceIn(0.0, 1.0)
        return Fix(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t, b.atMs)
    }
}
