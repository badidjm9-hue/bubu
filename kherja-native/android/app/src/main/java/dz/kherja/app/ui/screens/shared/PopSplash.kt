package dz.kherja.app.ui.screens.shared

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.BotMood
import dz.kherja.app.ui.glass.BubuBot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Colours of the Fresh Pop motion film. Fixed on purpose: the splash is brand art, not a themed surface.
private val Violet = Color(0xFF5B3DF5)
private val VioletD = Color(0xFF4328C9)
private val VioletL = Color(0xFF8C74FF)
private val Lime = Color(0xFFC7F25E)
private val Ink = Color(0xFF1E1A3C)
private val Mute = Color(0xFF5E5A80)
private val Shell = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/** Set by the splash right before it hands over: [PopWipeHost] then opens the next screen through a B-shaped hole. */
object PopWipe {
    var pending by mutableStateOf(false)
}

/** Every animated value of the opening. All 1 = the final frame the wipe starts from. */
private class SplashValues(final: Boolean) {
    private val v = if (final) 1f else 0f
    val blobMove = Animatable(v)
    val blobOut = Animatable(v)
    val tile = Animatable(v)
    val tileDown = Animatable(v)
    val bot = Animatable(v)
    val letters = List(4) { Animatable(v) }
    val tag = Animatable(v)
}

/**
 * The opening of the BUBU motion film on its 390 x 844 stage, scaled to the screen width: three blobs travel together and melt
 * into one drop, the B tile springs in untwisting, BUBU the robot rises with a squash and waves, the word BUBU pops in letter by
 * letter, then the tagline fades up.
 */
@Composable
private fun PopSplashScene(v: SplashValues) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val s = maxWidth.value / 390f
        val top = (maxHeight.value - 844f * s) / 2f
        val d = LocalDensity.current.density

        // gooey blobs: blur, then an alpha threshold = metaballs (API 31+; plain circles below that)
        val goo = remember(d) {
            if (Build.VERSION.SDK_INT >= 31) {
                val blur = android.graphics.RenderEffect.createBlurEffect(12f * d, 12f * d, android.graphics.Shader.TileMode.DECAL)
                val matrix = android.graphics.ColorMatrix(floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 24f, -10f * 255f))
                val threshold = android.graphics.RenderEffect.createColorFilterEffect(android.graphics.ColorMatrixColorFilter(matrix))
                android.graphics.RenderEffect.createChainEffect(threshold, blur).asComposeRenderEffect()
            } else null
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { renderEffect = goo; compositingStrategy = CompositingStrategy.Offscreen }) {
            val m = v.blobMove.value
            val out = v.blobOut.value
            if (out < 1f) {
                fun blob(cx: Float, cy: Float, r: Float, tx: Float, ty: Float, sc: Float, c: Color) {
                    drawCircle(
                        c.copy(alpha = 1f - out),
                        radius = r * s * d * (1f + m * (sc - 1f)) * (1f - out),
                        center = Offset((cx + m * tx) * s * d, (top + (cy + m * ty) * s) * d)
                    )
                }
                blob(50f, 50f, 110f, 150f, 320f, .75f, Violet)
                blob(360f, 780f, 90f, -160f, -330f, .8f, Lime)
                blob(360f, 100f, 60f, -170f, 280f, .7f, VioletL)
            }
        }

        // the B tile (film: left 131, top 300, 128 square, radius 40)
        val tileScale = v.tile.value * (1f - v.tileDown.value * (1f - .42f))
        Box(
            Modifier.offset((131f * s).dp, (top + 300f * s).dp).size((128f * s).dp)
                .graphicsLayer {
                    scaleX = tileScale; scaleY = tileScale
                    rotationZ = (1f - v.tile.value) * -24f
                    translationY = v.tileDown.value * 86f * s * d
                }
                .shadow((14f * s).dp, RoundedCornerShape((40f * s).dp), ambientColor = Violet, spotColor = Violet)
                .background(Brush.linearGradient(listOf(VioletL, VioletD)), RoundedCornerShape((40f * s).dp)),
            contentAlignment = Alignment.Center
        ) { Text("B", color = Color.White, fontSize = (74f * s).sp, fontWeight = FontWeight.ExtraBold) }

        // BUBU the robot (film: top 240, 159 tall, centred)
        BubuBot(
            BotMood.Wave, size = (159f * s).dp,
            modifier = Modifier.offset((195f * s - 159f * s * 0.88f / 2f).dp, (top + 240f * s).dp)
                .graphicsLayer {
                    val x = 1f - v.bot.value
                    alpha = v.bot.value.coerceIn(0f, 1f)
                    translationY = x * 80f * s * d
                    scaleX = 1f + x * .15f; scaleY = 1f - x * .15f
                }
        )

        // the word and the tagline (film: top 470 / 512)
        Row(Modifier.align(Alignment.TopCenter).offset(y = (top + 466f * s).dp)) {
            "BUBU".forEachIndexed { i, ch ->
                Text(
                    ch.toString(), color = Ink, fontSize = (34f * s).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6f * s).sp,
                    modifier = Modifier.graphicsLayer {
                        val a = v.letters[i].value
                        alpha = a.coerceIn(0f, 1f)
                        translationY = (1f - a) * 18f * s * d
                        rotationZ = (1f - a) * 8f
                    }
                )
            }
        }
        Text(
            "Move. Deliver. Enjoy.", color = Mute, fontSize = (15f * s).sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.align(Alignment.TopCenter).offset(y = (top + 516f * s).dp)
                .graphicsLayer { alpha = v.tag.value; translationY = (1f - v.tag.value) * 10f * s * d }
        )
    }
}

/**
 * Plays the opening, then flags [PopWipe] so the next screen opens through the B-shaped hole (not under Reduce Motion).
 * [fast] is for returning users: the same story, about 40 % shorter.
 */
@Composable
fun BubuPopSplash(onFinished: () -> Unit, fast: Boolean = false, reduced: Boolean = dz.kherja.app.ui.glass.motion.bubuMotion().reduced, animateInPreview: Boolean = false) {
    val still = reduced || (LocalInspectionMode.current && !animateInPreview)
    val v = remember { SplashValues(final = still) }
    LaunchedEffect(Unit) {
        if (still) { delay(900); onFinished(); return@LaunchedEffect }
        val k = if (fast) 0.6f else 1f
        fun ms(x: Int) = (x * k).toInt()
        launch { v.blobMove.animateTo(1f, tween(ms(1100), easing = Shell)) }
        delay(ms(900).toLong())
        launch { v.blobOut.animateTo(1f, tween(ms(420), easing = FastOutLinearInEasing)) }
        v.tile.animateTo(1f, spring(dampingRatio = 0.39f, stiffness = 320f))
        launch { v.tileDown.animateTo(1f, tween(ms(520), easing = Shell)) }
        launch { v.bot.animateTo(1f, spring(dampingRatio = 0.40f, stiffness = 260f)) }
        delay(ms(380).toLong())
        v.letters.forEachIndexed { i, a -> launch { delay((i * 70).toLong()); a.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 520f)) } }
        launch { delay(ms(380).toLong()); v.tag.animateTo(1f, tween(ms(500), easing = FastOutSlowInEasing)) }
        delay(ms(1500).toLong())
        PopWipe.pending = true
        onFinished()
    }
    PopSplashScene(v)
}

/** The film's B-wipe path: a rounded square with the B tile's proportions (corner 31 % of the side) that untwists as it grows. */
private fun bPath(cx: Float, cy: Float, h: Float, r0: Float, deg: Float): Path {
    val a = deg * PI.toFloat() / 180f
    val c = cos(a); val sn = sin(a)
    fun p(x: Float, y: Float) = Offset(cx + x * c - y * sn, cy + x * sn + y * c)
    val r = min(r0, h); val k = h - r
    return Path().apply {
        val a0 = p(-k, -h); moveTo(a0.x, a0.y)
        val a1 = p(k, -h); lineTo(a1.x, a1.y)
        val q1 = p(h, -h); val a2 = p(h, -k); quadraticBezierTo(q1.x, q1.y, a2.x, a2.y)
        val a3 = p(h, k); lineTo(a3.x, a3.y)
        val q2 = p(h, h); val a4 = p(k, h); quadraticBezierTo(q2.x, q2.y, a4.x, a4.y)
        val a5 = p(-k, h); lineTo(a5.x, a5.y)
        val q3 = p(-h, h); val a6 = p(-h, k); quadraticBezierTo(q3.x, q3.y, a6.x, a6.y)
        val a7 = p(-h, -k); lineTo(a7.x, a7.y)
        val q4 = p(-h, -h); quadraticBezierTo(q4.x, q4.y, a0.x, a0.y)
        close()
    }
}

/**
 * Sits above the whole app. While [PopWipe.pending] it draws the splash's final frame with a B-shaped hole that grows from the
 * tile's place (1 s, cubic ease-out, untwisting), so whatever screen follows is revealed through the B.
 */
@Composable
fun PopWipeHost() {
    if (!PopWipe.pending) return
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        p.animateTo(1f, tween(1000, easing = LinearEasing))
        PopWipe.pending = false
    }
    PopWipeFrame { p.value }
}

/** One frame of the wipe at [progress] (0..1). Internal so the snapshot tests can look at single frames. */
@Composable
internal fun PopWipeFrame(progress: () -> Float) {
    val scene = remember { SplashValues(final = true) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val s = maxWidth.value / 390f
        val top = (maxHeight.value - 844f * s) / 2f
        val d = LocalDensity.current.density
        Box(Modifier.fillMaxSize().drawWithContent {
            val t = progress()
            val e = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)   // cubic ease-out: the B stays readable for ~300 ms instead of flashing past
            val h = (6f + e * 800f) * s * d
            val path = bPath(195f * s * d, (top + 450f * s) * d, h, h * .31f * (1f - e * .55f), -28f * (1f - e))
            clipPath(path, clipOp = ClipOp.Difference) { this@drawWithContent.drawContent() }
        }) { PopSplashScene(scene) }
    }
}
