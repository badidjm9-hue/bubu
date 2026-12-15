package dz.kherja.app.ui.glass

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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate

/**
 * Compose-drawn BUBU vehicle art (Aqua palette) — resolution independent, so it is razor sharp at any density and size
 * (no bitmaps, nothing to blur or upscale). Used by the splash route animation and the onboarding scenes.
 *
 * Every function draws into a unit box (see [CAR_W]/[CAR_H] …) centred on the DrawScope origin, scaled to [width] px.
 * [alpha] multiplies every colour (cross-fades between vehicles), [wheelDeg] spins the wheels.
 */
const val CAR_W = 200f
const val CAR_H = 100f
const val SCOOTER_W = 200f
const val SCOOTER_H = 100f
const val PARCEL_W = 100f
const val PARCEL_H = 100f

private inline fun DrawScope.unitBox(boxW: Float, boxH: Float, width: Float, crossinline block: DrawScope.() -> Unit) {
    val s = width / boxW
    translate(-width / 2f, -boxH * s / 2f) { scale(s, s, pivot = Offset.Zero) { block() } }
}

private fun Color.a(alpha: Float) = copy(alpha = this.alpha * alpha)

private fun DrawScope.wheel(c: Offset, r: Float, deg: Float, alpha: Float) {
    drawCircle(BubuColor.Navy.a(alpha), r, c)
    drawCircle(Color(0xFFCFE9F1).a(alpha), r * 0.58f, c)
    rotate(deg, c) {
        for (k in 0 until 5) {
            rotate(k * 72f, c) {
                drawLine(BubuColor.TextTertiary.a(alpha), c, Offset(c.x, c.y - r * 0.55f), strokeWidth = r * 0.12f, cap = StrokeCap.Round)
            }
        }
    }
    drawCircle(BubuColor.Navy.a(alpha), r * 0.16f, c)
}

/** Side-view BUBU sedan facing +x (right). */
fun DrawScope.drawBubuCar(width: Float, wheelDeg: Float = 0f, alpha: Float = 1f) = translate(-width / 2f, -width * 32f / 150f) { drawBoardCar(width) }
@Suppress("unused") private fun DrawScope.legacyCar(width: Float, wheelDeg: Float = 0f, alpha: Float = 1f) = unitBox(CAR_W, CAR_H, width) {
    // ground shadow
    drawOval(BubuColor.ShadowNavy.a(0.14f * alpha), Offset(22f, 86f), Size(156f, 10f))
    val body = Brush.verticalGradient(listOf(BubuColor.BlueSoft.a(alpha), BubuColor.Blue.a(alpha)), startY = 26f, endY = 86f)
    // cabin
    val cabin = Path().apply {
        moveTo(46f, 56f); cubicTo(52f, 40f, 66f, 25f, 82f, 24f); lineTo(122f, 24f)
        cubicTo(138f, 25f, 148f, 40f, 156f, 56f); close()
    }
    drawPath(cabin, body)
    // windows
    val glass = Color(0xFFE6F8FD).a(alpha)
    drawPath(Path().apply { moveTo(60f, 52f); cubicTo(64f, 41f, 72f, 32f, 82f, 31f); lineTo(97f, 31f); lineTo(97f, 52f); close() }, glass)
    drawPath(Path().apply { moveTo(104f, 31f); lineTo(121f, 31f); cubicTo(132f, 32f, 140f, 42f, 146f, 52f); lineTo(104f, 52f); close() }, glass)
    // lower body
    drawRoundRect(body, Offset(8f, 50f), Size(184f, 36f), CornerRadius(16f, 16f))
    // belt line highlight + door seam
    drawLine(Color.White.a(0.42f * alpha), Offset(22f, 62f), Offset(178f, 62f), strokeWidth = 2.4f, cap = StrokeCap.Round)
    drawLine(BubuColor.BlueDeep.a(0.45f * alpha), Offset(100f, 54f), Offset(100f, 80f), strokeWidth = 1.6f, cap = StrokeCap.Round)
    // lights
    drawRoundRect(BubuColor.Star.a(alpha), Offset(180f, 58f), Size(11f, 8f), CornerRadius(3f, 3f))
    drawRoundRect(BubuColor.Danger.a(alpha), Offset(9f, 58f), Size(8f, 8f), CornerRadius(3f, 3f))
    // wheels
    wheel(Offset(50f, 86f), 15f, wheelDeg, alpha)
    wheel(Offset(150f, 86f), 15f, wheelDeg, alpha)
}

/** Side-view delivery scooter with a rear box, facing +x. */
fun DrawScope.drawBubuScooter(width: Float, wheelDeg: Float = 0f, alpha: Float = 1f) = translate(-width / 2f, -width * 32f / 150f) { drawBoardMoto(width) }
@Suppress("unused") private fun DrawScope.legacyScooter(width: Float, wheelDeg: Float = 0f, alpha: Float = 1f) = unitBox(SCOOTER_W, SCOOTER_H, width) {
    drawOval(BubuColor.ShadowNavy.a(0.14f * alpha), Offset(26f, 86f), Size(148f, 10f))
    // delivery box (amber accent)
    val box = Brush.verticalGradient(listOf(BubuColor.BurgundySoft.a(alpha), BubuColor.Burgundy.a(alpha)), startY = 14f, endY = 46f)
    drawRoundRect(box, Offset(10f, 14f), Size(50f, 32f), CornerRadius(7f, 7f))
    drawLine(Color.White.a(0.55f * alpha), Offset(16f, 24f), Offset(54f, 24f), strokeWidth = 2.4f, cap = StrokeCap.Round)
    // seat + rear body
    drawRoundRect(BubuColor.Navy.a(alpha), Offset(38f, 46f), Size(50f, 9f), CornerRadius(4.5f, 4.5f))
    val body = Brush.verticalGradient(listOf(BubuColor.BlueSoft.a(alpha), BubuColor.Blue.a(alpha)), startY = 50f, endY = 80f)
    drawPath(Path().apply {
        moveTo(30f, 56f); lineTo(92f, 56f); cubicTo(104f, 56f, 108f, 64f, 112f, 74f); lineTo(36f, 74f); cubicTo(30f, 70f, 28f, 62f, 30f, 56f); close()
    }, body)
    // floorboard + front body
    drawRoundRect(body, Offset(60f, 70f), Size(72f, 9f), CornerRadius(4.5f, 4.5f))
    drawPath(Path().apply { moveTo(126f, 76f); cubicTo(124f, 60f, 130f, 46f, 138f, 36f); lineTo(148f, 40f); cubicTo(144f, 52f, 146f, 64f, 150f, 76f); close() }, body)
    // handlebar + headlight + fender
    drawLine(BubuColor.Navy.a(alpha), Offset(138f, 36f), Offset(136f, 26f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawLine(BubuColor.Navy.a(alpha), Offset(128f, 25f), Offset(150f, 25f), strokeWidth = 5f, cap = StrokeCap.Round)
    drawCircle(BubuColor.Star.a(alpha), 5.5f, Offset(152f, 40f))
    drawRoundRect(BubuColor.BlueDeep.a(alpha), Offset(140f, 66f), Size(26f, 5f), CornerRadius(2.5f, 2.5f))
    wheel(Offset(52f, 82f), 13f, wheelDeg, alpha)
    wheel(Offset(150f, 82f), 13f, wheelDeg, alpha)
}

/** Isometric parcel box with tape + a verified badge. */
fun DrawScope.drawBubuParcel(width: Float, alpha: Float = 1f) = unitBox(PARCEL_W, PARCEL_H, width) {
    drawOval(BubuColor.ShadowNavy.a(0.14f * alpha), Offset(10f, 86f), Size(84f, 9f))
    val front = Path().apply { moveTo(10f, 38f); lineTo(66f, 38f); lineTo(66f, 88f); lineTo(10f, 88f); close() }
    val side = Path().apply { moveTo(66f, 38f); lineTo(92f, 26f); lineTo(92f, 76f); lineTo(66f, 88f); close() }
    val top = Path().apply { moveTo(10f, 38f); lineTo(36f, 26f); lineTo(92f, 26f); lineTo(66f, 38f); close() }
    drawPath(front, BubuColor.BurgundySoft.a(alpha))
    drawPath(side, BubuColor.Burgundy.a(alpha))
    drawPath(top, Color(0xFFD9944A).a(alpha))
    // tape
    drawPath(Path().apply { moveTo(34f, 38f); lineTo(46f, 38f); lineTo(46f, 88f); lineTo(34f, 88f); close() }, Color.White.a(0.55f * alpha))
    drawPath(Path().apply { moveTo(34f, 38f); lineTo(60f, 26f); lineTo(72f, 26f); lineTo(46f, 38f); close() }, Color.White.a(0.7f * alpha))
    // verified badge
    drawCircle(Color.White.a(alpha), 12f, Offset(78f, 20f))
    drawCircle(BubuColor.Success.a(alpha), 9f, Offset(78f, 20f))
    drawPath(Path().apply { moveTo(73.5f, 20.5f); lineTo(77f, 24f); lineTo(83f, 16.5f) }, Color.White.a(alpha), style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
