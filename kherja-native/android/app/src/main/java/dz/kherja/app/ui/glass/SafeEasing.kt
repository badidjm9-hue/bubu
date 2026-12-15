package dz.kherja.app.ui.glass

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * A cubic-bezier easing that can never crash the app.
 *
 * Compose's [CubicBezierEasing] throws IllegalArgumentException("The cubic curve with parameters (...) has no solution at 0.99999994")
 * on some frames (float rounding right at the end of the animation), which kills the app on the main thread. This wrapper returns the
 * exact ends for 0 and 1 and falls back to a straight line if the solver ever gives up.
 */
fun safeBezier(a: Float, b: Float, c: Float, d: Float): Easing {
    val curve = CubicBezierEasing(a, b, c, d)
    return Easing { fraction ->
        when {
            fraction <= 0f -> 0f
            fraction >= 1f -> 1f
            else -> try { curve.transform(fraction) } catch (_: IllegalArgumentException) { fraction }
        }
    }
}
