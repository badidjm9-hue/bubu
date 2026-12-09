package dz.kherja.app.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The BUBU mark: an open ring with a car seen from the front inside it and a road that sweeps through.
 * Drawn in code on a 160 x 160 grid so it stays sharp at any size and can animate: [ring] 0..1 draws the ring,
 * [car] 0..1 pops the car, [swoosh] 0..1 slides the road in.
 */
@Composable
fun BubuMark(size: Dp = 96.dp, modifier: Modifier = Modifier, ring: Float = 1f, car: Float = 1f, swoosh: Float = 1f) {
    Canvas(modifier.size(size)) { drawBubuMark(this.size.width / 160f, ring, car, swoosh) }
}

private val MarkNavy = Color(0xFF0B1426)
private val MarkBlue = Color(0xFF4DA3FF)

fun DrawScope.drawBubuMark(k: Float, ring: Float, car: Float, swoosh: Float) {
    scale(k, k, pivot = Offset.Zero) {
        if (ring > 0f) drawArc(Color.White, startAngle = 125f, sweepAngle = 290f * ring.coerceIn(0f, 1f), useCenter = false, topLeft = Offset(18f, 18f), size = Size(124f, 124f), style = Stroke(12f, cap = StrokeCap.Round))
        if (car > 0f) scale(car, car, pivot = Offset(80f, 78f)) {
            drawRoundRect(Color.White, Offset(53f, 66f), Size(54f, 24f), CornerRadius(9f))
            val glass = Path().apply { moveTo(60f, 68f); lineTo(65.5f, 54.5f); quadraticBezierTo(66.5f, 52f, 70f, 52f); lineTo(90f, 52f); quadraticBezierTo(93.5f, 52f, 94.5f, 54.5f); lineTo(100f, 68f); close() }
            drawPath(glass, MarkNavy); drawPath(glass, Color.White, style = Stroke(4f, join = StrokeJoin.Round))
            drawRoundRect(MarkNavy, Offset(57f, 73f), Size(13f, 7f), CornerRadius(3.5f)); drawRoundRect(MarkNavy, Offset(90f, 73f), Size(13f, 7f), CornerRadius(3.5f))
            drawRoundRect(MarkNavy, Offset(72f, 80f), Size(16f, 5f), CornerRadius(2.5f))
            drawRoundRect(Color.White, Offset(58f, 88f), Size(10f, 7f), CornerRadius(2.5f)); drawRoundRect(Color.White, Offset(92f, 88f), Size(10f, 7f), CornerRadius(2.5f))
        }
        if (swoosh > 0f) {
            val dx = (1f - swoosh) * -40f
            val road = Path().apply { moveTo(14f + dx, 134f); cubicTo(52f + dx, 118f, 104f + dx, 98f, 152f + dx, 86f); cubicTo(122f + dx, 102f, 82f + dx, 124f, 36f + dx, 144f); close() }
            drawPath(road, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.15f), Color.White, MarkBlue), Offset(14f, 144f), Offset(152f, 86f)), alpha = swoosh.coerceIn(0f, 1f))
        }
    }
}
