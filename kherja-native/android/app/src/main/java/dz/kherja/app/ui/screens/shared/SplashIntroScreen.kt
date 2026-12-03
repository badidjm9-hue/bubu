package dz.kherja.app.ui.screens.shared

import android.app.Activity
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dz.kherja.app.R
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.MotoEngineSound
import dz.kherja.app.ui.theme.BubuCarHeroCard
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class Phase { INTRO, WELCOME }

/**
 * BUBU animated splash / intro, shown once on cold start (see RootScreen
 * in MainActivity).
 *
 * Sequence (~4.5 s), then the welcome screen waits for the user:
 *   1. White screen; the official BUBU logo fades/scales in (~0.6 s).
 *   2. Logo holds briefly with a slight pulse (~0.5 s).
 *   3. The blue car approaches from the left and the blue motorcycle
 *      from the right, accelerating (easeIn) over ~2 s and converging
 *      toward the centre. The engine loop starts when they begin moving.
 *   4. Controlled impact at the centre: one loud horn blast, a small
 *      bounce/jolt on both vehicles, a brief white flash.
 *   5. Subtle camera shake (~0.5 s) + a glass-crack visual drawn with
 *      vector lines (Canvas) radiating from the impact point.
 *   6. Crossfade to the welcome screen — the existing static splash
 *      (sky gradient, car hero, "BuBu" wordmark, tagline, Get Started)
 *      — which waits for the user. No auto-advance.
 *
 * The old scare video is gone from the launch sequence (the asset
 * stays in the repo, unused). System bars are hidden (immersive mode)
 * while the intro is on screen. Tap anywhere — or Get Started — to
 * finish the intro. When the user has animations turned off (animator
 * duration scale 0 — Android's closest equivalent to Reduce Motion),
 * only the static welcome screen is shown briefly (1 s): no animation,
 * no sound.
 *
 * Battery-conscious: every animated value is an Animatable read inside
 * graphicsLayer / Canvas draw lambdas, so frames invalidate only the
 * affected layer instead of recomposing the tree.
 */
@Composable
fun SplashIntroScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    var phase by remember { mutableStateOf(if (reduceMotion) Phase.WELCOME else Phase.INTRO) }
    var finished by remember { mutableStateOf(false) }
    val sound = remember { MotoEngineSound(context) }

    fun finish() {
        if (finished) return
        finished = true
        sound.stop()
        onFinished()
    }

    // Immersive mode for the whole intro: hide status + navigation bars,
    // restore them when the intro leaves.
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            sound.stop()
        }
    }

    // --- Animation state (INTRO phase only; all read inside
    // graphicsLayer / Canvas lambdas, so no recomposition storms). ---
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.85f) }
    val approach = remember { Animatable(0f) } // 0 = off-screen, 1 = impact point
    val jolt = remember { Animatable(0f) } // -1..1, outward bounce at impact
    val shake = remember { Animatable(0f) } // 0..1 over the shake, decaying
    val flashAlpha = remember { Animatable(0f) }
    val crackAlpha = remember { Animatable(0f) }
    val welcomeAlpha = remember { Animatable(if (reduceMotion) 1f else 0f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            // Reduced motion: static welcome screen only, briefly — no
            // animation, no engine sound.
            delay(1000)
            finish()
            return@LaunchedEffect
        }
        // 1. Logo fades/scales in (~0.6 s).
        launch { logoAlpha.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
        logoScale.animateTo(1f, tween(600, easing = FastOutSlowInEasing))
        if (finished) return@LaunchedEffect
        // 2. Logo holds with a slight pulse (~0.5 s).
        logoScale.animateTo(1.04f, tween(250, easing = FastOutSlowInEasing))
        logoScale.animateTo(1f, tween(250, easing = FastOutSlowInEasing))
        if (finished) return@LaunchedEffect
        // 3. Vehicles accelerate in from both sides (~2 s, easeIn).
        // The engine loop starts the moment they begin moving.
        sound.play()
        launch { logoAlpha.animateTo(0f, tween(600)) }
        approach.animateTo(1f, tween(2000, easing = EaseIn))
        if (finished) return@LaunchedEffect
        // 4. Controlled impact: horn, jolt, flash; crack fades in.
        sound.playHorn()
        launch {
            flashAlpha.animateTo(0.85f, tween(80))
            flashAlpha.animateTo(0f, tween(300))
        }
        launch { crackAlpha.animateTo(1f, tween(200)) }
        launch {
            jolt.animateTo(
                0f,
                keyframes {
                    durationMillis = 350
                    0f at 0
                    -1f at 90
                    0.45f at 200
                    0f at 350
                }
            )
        }
        // 5. Camera shake (~0.5 s), then a beat before the welcome screen.
        shake.animateTo(1f, tween(500, easing = LinearEasing))
        if (finished) return@LaunchedEffect
        delay(200)
        if (finished) return@LaunchedEffect
        // 6. Crossfade to the welcome screen; it waits for the user.
        phase = Phase.WELCOME
        welcomeAlpha.animateTo(1f, tween(500, easing = FastOutSlowInEasing))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .clickable { finish() }
    ) {
        // The intro layer stays composed while the welcome screen fades
        // in on top of it (it fades itself out via welcomeAlpha), so the
        // handover is a true crossfade instead of a hard cut.
        if (!reduceMotion) {
            IntroAnimation(
                logoAlpha = logoAlpha,
                logoScale = logoScale,
                approach = approach,
                jolt = jolt,
                shake = shake,
                flashAlpha = flashAlpha,
                crackAlpha = crackAlpha,
                welcomeAlpha = welcomeAlpha
            )
        }
        if (phase == Phase.WELCOME) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = welcomeAlpha.value }
            ) {
                WelcomeContent(onGetStarted = { finish() })
            }
        }
    }
}

/**
 * The glass-crack animation: white screen, logo in + pulse, car from
 * the left and motorcycle from the right accelerating to the centre,
 * impact (horn + jolt + flash + crack + shake). The welcome screen
 * fades in on top via [welcomeAlpha]; this layer fades out with it
 * (alpha = 1 - welcomeAlpha) so the handover is a true crossfade.
 */
@Composable
private fun IntroAnimation(
    logoAlpha: Animatable<Float, *>,
    logoScale: Animatable<Float, *>,
    approach: Animatable<Float, *>,
    jolt: Animatable<Float, *>,
    shake: Animatable<Float, *>,
    flashAlpha: Animatable<Float, *>,
    crackAlpha: Animatable<Float, *>,
    welcomeAlpha: Animatable<Float, *>
) {
    val density = LocalDensity.current
    val screenWidthPx = with(density) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }
    val carWidthPx = with(density) { 180.dp.toPx() }
    val motoWidthPx = with(density) { 140.dp.toPx() }
    val joltPx = with(density) { 12.dp.toPx() }
    val shakeXPx = with(density) { 6.dp.toPx() }
    val shakeYPx = with(density) { 4.dp.toPx() }
    val gapPx = with(density) { 10.dp.toPx() }
    // Start fully off-screen; end just off-centre so the two vehicles
    // meet at the impact point in the middle.
    val carStartX = -(screenWidthPx / 2f + carWidthPx)
    val carEndX = -carWidthPx / 2f - gapPx
    val motoStartX = screenWidthPx / 2f + motoWidthPx
    val motoEndX = motoWidthPx / 2f + gapPx

    // Jagged radial crack lines from the impact point, generated once
    // with a fixed seed so the pattern is stable across frames.
    // Coordinates are relative to the impact point (centre), in px.
    val cracks = remember(density) {
        val random = Random(42)
        buildList {
            repeat(11) { i ->
                var angle = (i / 11f) * 360f + random.nextFloat() * 18f - 9f
                var x = 0f
                var y = 0f
                repeat(3) {
                    val len = with(density) { (18 + random.nextFloat() * 30).dp.toPx() }
                    val rad = Math.toRadians(angle.toDouble())
                    val nx = x + cos(rad).toFloat() * len
                    val ny = y + sin(rad).toFloat() * len
                    add(Offset(x, y) to Offset(nx, ny))
                    x = nx
                    y = ny
                    angle += (random.nextFloat() - 0.5f) * 55f
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .graphicsLayer {
                // Whole-scene crossfade out as the welcome screen fades in.
                alpha = 1f - welcomeAlpha.value
                // Subtle camera shake: small decaying ±4–6 dp offsets.
                val decay = 1f - shake.value
                translationX = sin(shake.value * PI * 6).toFloat() * decay * shakeXPx
                translationY = cos(shake.value * PI * 5).toFloat() * decay * shakeYPx
            },
        contentAlignment = Alignment.Center
    ) {
        // Official BUBU logo: fade/scale in, then a slight pulse.
        Image(
            painter = painterResource(R.drawable.bubu_logo_bu),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(120.dp)
                .graphicsLayer {
                    alpha = logoAlpha.value
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                }
        )
        // Car from the left, motorcycle from the right — accelerating
        // (easeIn) toward the centre; jolt pushes them slightly apart
        // at impact (car left, moto right), then settles.
        Image(
            painter = painterResource(R.drawable.bubu_car_hero),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(180.dp)
                .graphicsLayer {
                    translationX =
                        lerp(carStartX, carEndX, approach.value) + jolt.value * joltPx
                }
        )
        Image(
            painter = painterResource(R.drawable.bubu_moto_courier),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width(140.dp)
                .graphicsLayer {
                    translationX =
                        lerp(motoStartX, motoEndX, approach.value) - jolt.value * joltPx
                }
        )
        // Glass crack at the impact point (centre): thin white /
        // light-grey jagged radial lines, fading in at impact.
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (crackAlpha.value > 0f) {
                val centre = Offset(size.width / 2f, size.height / 2f)
                for ((start, end) in cracks) {
                    drawLine(
                        color = Color.LightGray.copy(alpha = 0.35f * crackAlpha.value),
                        start = centre + start,
                        end = centre + end,
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.9f * crackAlpha.value),
                        start = centre + start,
                        end = centre + end,
                        strokeWidth = 1.5f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        // Brief white flash at impact.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .graphicsLayer { alpha = flashAlpha.value }
        )
    }
}

/**
 * The welcome screen (unchanged static splash): light sky background,
 * the blue car hero, the "BuBu" wordmark, the "Your smart companion"
 * tagline and a blue Get Started button. It waits for the user — no
 * auto-advance.
 */
@Composable
private fun WelcomeContent(onGetStarted: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        SoftBlue,
                        Color.White
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(32.dp)
        ) {
            Spacer(modifier = Modifier.weight(1f))
            BubuCarHeroCard(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "BuBu",
                color = RoyalBlue,
                fontSize = 44.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.splash_companion),
                color = SecondaryGray,
                fontSize = 16.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.weight(1f))
            BubuPrimaryButton(
                text = stringResource(R.string.common_get_started),
                onClick = onGetStarted
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
