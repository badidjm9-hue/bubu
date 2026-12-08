package dz.kherja.app.ui.glass

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.ui.glass.motion.bubuMotion

/**
 * Aqua curved header (vector): the organic wave shape the splash sweeps in and that then BECOMES the header of the
 * language / welcome / login / OTP screens (same path, same gradient -> the hand-off is continuous).
 */
object AquaHeader {
    /** Header height below the status bar and the logo centre (dp). */
    const val HeightDp = 200f
    const val LogoCenterDp = 96f
    const val LogoScale = 0.53f

    fun path(w: Float, h: Float): Path = Path().apply {
        moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * 0.80f)
        cubicTo(w * 0.72f, h * 1.02f, w * 0.38f, h * 0.62f, 0f, h * 0.92f)
        close()
    }

    fun brush(h: Float) = if (BubuThemeMode.night) Brush.verticalGradient(listOf(BubuColor.BlueDeep, BubuColor.BackgroundTop), 0f, h)
        else Brush.verticalGradient(listOf(BubuColor.Blue, BubuColor.BlueSoft), 0f, h)
}

/** Draws the header shape of height [h] px (gradient + two soft white wave highlights). */
fun DrawScope.drawAquaHeader(h: Float) {
    drawPath(AquaHeader.path(size.width, h), AquaHeader.brush(h))
    drawPath(AquaHeader.path(size.width, h * 0.86f), Color.White.copy(alpha = if (BubuThemeMode.night) 0.04f else 0.10f))
    drawPath(AquaHeader.path(size.width, h * 0.62f), Color.White.copy(alpha = if (BubuThemeMode.night) 0.03f else 0.08f))
}

@Composable
fun AquaCurveHeader(modifier: Modifier = Modifier) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Canvas(modifier.fillMaxWidth().height(top + AquaHeader.HeightDp.dp)) { drawAquaHeader(size.height) }
}

/** Loading -> content reveal: content is blurred + faded while [loading] and de-blurs (150-280 ms state/surface tokens) when ready. API < 31 ignores blur (fade only). */
@Composable
fun Modifier.bubuDeblur(loading: Boolean): Modifier {
    val m = bubuMotion()
    val r: Dp by animateDpAsState(if (loading) 14.dp else 0.dp, if (m.reduced) tween(0) else tween(280), label = "deblur")
    return if (r > 0.dp) this.blur(r) else this
}

/** Bottom sheet / status card that slides up with a spring (damping .85, no visible overshoot); Reduce Motion = plain fade. */
@Composable
fun BubuSheetSlideUp(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val m = bubuMotion()
    AnimatedVisibility(
        visible, modifier,
        enter = if (m.reduced) fadeIn(tween(0)) else slideInVertically(spring(0.85f, Spring.StiffnessMediumLow)) { it } + fadeIn(tween(150)),
        exit = if (m.reduced) fadeOut(tween(0)) else slideOutVertically(tween(180)) { it } + fadeOut(tween(180)),
    ) { content() }
}
