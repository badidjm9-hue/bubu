package dz.kherja.app.ui.screens.shared

import androidx.compose.animation.core.Easing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.AquaHeader
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.drawAquaHeader
import dz.kherja.app.ui.glass.BubuMotionSpec
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.drawBubuCar
import dz.kherja.app.ui.glass.drawBubuParcel
import dz.kherja.app.ui.glass.drawBubuScooter
import dz.kherja.app.ui.glass.motion.BubuMotionTokens
import dz.kherja.app.ui.glass.motion.LocalReduceMotion
import dz.kherja.app.ui.screens.safety.AppMark
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Splash timeline (ms). Pure data + math, so the beats are unit-tested (SplashTimelineTest) and Paparazzi can pin any frame.
 *
 * First launch (~2.2 s):
 *   0     system splash hands over: the SAME aqua squircle mark at the same place (res splash_mark = AppMark 120 dp)
 *   0-700 "water drop": impact squash, ripples (BubuMotionSpec.SplashAquaRipple*) + droplets burst from the screen centre,
 *         the logo surfaces up to its resting place (logoSpring)
 *   480+  wordmark rises (SplashWordmarkRise), tagline follows
 *   760+  the route draws; a car → scooter → parcel travels pickup → drop-off along it
 *   1850+ aqua water level rises and washes the screen to the first screen's background (hand-off)
 * Returning launches (~0.8 s): logo settles with ONE ripple, wordmark fades in, the wash hands off.
 * Reduce Motion: one still frame for 0.7 s, no wash.
 */
object SplashTimeline {
    const val FIRST_MS = 2200L
    const val RETURNING_MS = 800L
    const val REDUCED_MS = 700L
    const val SKIP_VISIBLE_MS = 350L

    // first launch beats
    const val RIPPLE_START = 120L
    const val RIPPLE_STAGGER = 300L
    const val RIPPLE_MS = 1200L
    const val RIPPLES = 2
    const val DROPLET_START = 140L
    const val DROPLET_MS = 800L
    const val RISE_START = 260L
    const val RISE_MS = 650L
    const val WORDMARK_START = 480L
    const val TAGLINE_START = 680L
    const val ROUTE_START = 700L
    const val ROUTE_MS = 300L
    const val TRAVEL_START = 760L
    const val TRAVEL_MS = 700L
    const val WIPE_START = 1500L
    const val WIPE_MS = 700L

    // returning beats
    const val RET_RIPPLE_START = 60L
    const val RET_RIPPLE_MS = 640L
    const val RET_WORDMARK_START = 120L
    const val RET_WIPE_START = 520L
    const val RET_WIPE_MS = 280L

    /** The still frame shown under Reduce Motion (everything settled, no ripple/droplet/wipe in flight). */
    const val REDUCED_FIRST_FRAME = 1900L
    const val REDUCED_RETURNING_FRAME = 500L

    fun totalMs(firstLaunch: Boolean, reduced: Boolean): Long = when {
        reduced -> REDUCED_MS
        firstLaunch -> FIRST_MS
        else -> RETURNING_MS
    }

    /** 0..1 progress of [t] inside [start, start+dur) through [easing]. */
    fun p(t: Long, start: Long, dur: Long, easing: Easing): Float = easing.transform(((t - start).toFloat() / dur).coerceIn(0f, 1f))

    /** Vehicle cross-fade weights along the route (0..1): car → scooter at ~1/3, scooter → parcel at ~2/3. */
    fun vehicleWeights(travel: Float): Triple<Float, Float, Float> {
        fun step(a: Float, b: Float) = ((travel - a) / (b - a)).coerceIn(0f, 1f)
        val toScooter = step(0.30f, 0.37f)
        val toParcel = step(0.63f, 0.70f)
        return Triple(1f - toScooter, toScooter - toParcel, toParcel)
    }
}

/** Where everything sits (px). One source for both the Canvas layers and the text/composable layers. */
private class SplashGeometry(val w: Float, val h: Float, val d: Float, val topInset: Float, private val rtl: Boolean) {
    val logoSize = 120f * d
    val startCenterY = h * 0.5f
    val restCenterY = max(h * 0.16f, topInset + 56f * d) + 60f * d
    val textTop = restCenterY + 75f * d + 14f * d
    val routeTop = max(h * 0.56f, textTop + 120f * d)
    val preparingY = routeTop + 160f * d
    val waveBase = h - 66f * d

    private fun x(f: Float) = if (rtl) w * (1f - f) else w * f
    val start = Offset(x(0.12f), routeTop + 70f * d)
    val end = Offset(x(0.88f), routeTop + 30f * d)
    val route: Path = Path().apply {
        moveTo(start.x, start.y)
        cubicTo(x(0.34f), routeTop - 14f * d, x(0.52f), routeTop + 120f * d, end.x, end.y)
    }
    val measure = PathMeasure().apply { setPath(route, false) }
    val length = measure.length
}

private val BgBrush = Brush.verticalGradient(listOf(Color(0xFFA8E6F3), Color(0xFFE6F8FD), BubuColor.Background))

/**
 * BUBU animated splash (Aqua Splash). [firstLaunch] = the full ~2.2 s intro, else a ~0.8 s settle. [frame] pins a time
 * (ms) for Paparazzi key frames (no timers run). Tap anywhere or the Skip pill → [onFinished] at once.
 * Everything is drawn in Compose (Canvas + the launcher-icon vectors): no bitmaps, so nothing can look blurry.
 */
@Composable
fun BubuAquaSplash(
    firstLaunch: Boolean,
    driverApp: Boolean = dz.kherja.app.AppFlavor.IS_DRIVER_APP,
    onFinished: () -> Unit = {},
    frame: Long? = null,
) {
    val reduced = LocalReduceMotion.current
    val finish by rememberUpdatedState(onFinished)
    var done by remember { mutableStateOf(false) }
    val doFinish = { if (!done) { done = true; finish() } }

    // One frame clock drives every layer (so a pinned frame is exact).
    val still = if (reduced) (if (firstLaunch) SplashTimeline.REDUCED_FIRST_FRAME else SplashTimeline.REDUCED_RETURNING_FRAME) else null
    val clock = produceState(initialValue = frame ?: still ?: 0L, frame, reduced) {
        if (frame != null || reduced) return@produceState
        val t0 = withFrameMillis { it }
        while (true) withFrameMillis { value = it - t0 }
    }
    if (frame == null) {
        LaunchedEffect(firstLaunch, reduced) {
            delay(SplashTimeline.totalMs(firstLaunch, reduced))
            doFinish()
        }
    }
    val t = clock.value
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val T = BubuMotionTokens
    val M = BubuMotionSpec
    val density = LocalDensity.current.density
    val topInset = with(LocalDensity.current) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
    val brand = stringResource(R.string.app_name)

    BoxWithConstraints(
        Modifier.fillMaxSize().background(BgBrush)
            .semantics { contentDescription = brand }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { doFinish() }
    ) {
        val g = remember(constraints.maxWidth, constraints.maxHeight, density, topInset, rtl) {
            SplashGeometry(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat(), density, topInset, rtl)
        }
        val first = firstLaunch
        // ---- beats -------------------------------------------------------------------------------------------------
        val rise = if (first) SplashTimeline.p(t, SplashTimeline.RISE_START, SplashTimeline.RISE_MS, M.HeaderEasing) else 1f
        val logoDy = (1f - rise) * (g.startCenterY - g.restCenterY)
        val logoScale = if (first) keyframeScale(t) else if (t < 300) 1f - 0.06f * (1f - SplashTimeline.p(t, 0, 300, M.HeaderEasing)) else 1f
        val tileAlpha = if (first) SplashTimeline.p(t, 200, 400, M.SurfaceEnterEasing) else 1f
        val wordP = if (first) SplashTimeline.p(t, SplashTimeline.WORDMARK_START, T.SPLASH_WORDMARK_MS.toLong(), M.HeaderEasing)
        else SplashTimeline.p(t, SplashTimeline.RET_WORDMARK_START, 330, M.SurfaceEnterEasing)
        val tagP = if (first) SplashTimeline.p(t, SplashTimeline.TAGLINE_START, 420, M.SurfaceEnterEasing) else wordP
        val routeP = if (first) SplashTimeline.p(t, SplashTimeline.ROUTE_START, SplashTimeline.ROUTE_MS, M.SurfaceEnterEasing) else 0f
        val travel = if (first) SplashTimeline.p(t, SplashTimeline.TRAVEL_START, SplashTimeline.TRAVEL_MS, M.SurfaceEnterEasing) else 0f
        val wipeStart = if (first) SplashTimeline.WIPE_START else SplashTimeline.RET_WIPE_START
        val wipeDur = if (first) SplashTimeline.WIPE_MS else SplashTimeline.RET_WIPE_MS
        // first launch: aqua mass sweeps up from the bottom corner (A, 350 ms) then recedes to the shared curved header while the logo
        // shrinks into it (B, 400 ms, no overshoot). Returning: the old water-level wash.
        val wipe = if (reduced) 0f else SplashTimeline.p(t, wipeStart, if (first) 350L else wipeDur, M.SurfaceEnterEasing)
        val toHeader = if (first && !reduced) SplashTimeline.p(t, SplashTimeline.WIPE_START + 300, 400, M.HeaderEasing) else 0f
        val groupCenterY = g.restCenterY + 15f * density
        val logoFinalDy = topInset + AquaHeader.LogoCenterDp * density - groupCenterY

        // ---- layer 1: water (glow, ripples, droplets, idle waves, route, vehicles) ----------------------------------
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val d = g.d
            val ox = size.width / 2f
            val oy = g.startCenterY
            // soft glow where the "drop" lands
            drawCircle(Brush.radialGradient(listOf(BubuColor.Aqua.copy(alpha = 0.28f), Color.Transparent), Offset(ox, oy), 260f * d), 260f * d, Offset(ox, oy))
            // ripples (spec: scale .85 → 1.65, opacity .65 → 0)
            val rippleCount = if (first) SplashTimeline.RIPPLES else 1
            for (k in 0 until rippleCount) {
                val start = if (first) SplashTimeline.RIPPLE_START + k * SplashTimeline.RIPPLE_STAGGER else SplashTimeline.RET_RIPPLE_START
                val dur = if (first) SplashTimeline.RIPPLE_MS else SplashTimeline.RET_RIPPLE_MS
                if (t < start || t > start + dur) continue
                val rp = SplashTimeline.p(t, start, dur, M.SurfaceEnterEasing)
                val s = M.SplashAquaRippleFromScale + (M.SplashAquaRippleToScale - M.SplashAquaRippleFromScale) * rp
                val a = M.SplashAquaRippleFromOpacity + (M.SplashAquaRippleToOpacity - M.SplashAquaRippleFromOpacity) * rp
                val r = 118f * d * s * (if (first) 1.25f else 1f)
                drawCircle(BubuColor.Aqua.copy(alpha = 0.10f * a), r, Offset(ox, oy))
                drawCircle(BubuColor.Aqua.copy(alpha = a), r, Offset(ox, oy), style = Stroke(width = (3.2f - 2f * rp) * d))
            }
            // droplets
            if (first) {
                val tau = (t - SplashTimeline.DROPLET_START) / 1000f
                val life = SplashTimeline.DROPLET_MS / 1000f
                if (tau in 0f..life) {
                    for (i in 0 until 10) {
                        val ang = -(25f + i * (130f / 9f)) * (PI.toFloat() / 180f)
                        val v = (300f + ((i * 53) % 5) * 45f) * d
                        val x = ox + cos(ang) * v * tau
                        val y = oy + sin(ang) * v * tau + 0.5f * 1400f * d * tau * tau
                        val fade = 1f - tau / life
                        val c = when (i % 3) { 0 -> Color.White; 1 -> BubuColor.Aqua; else -> BubuColor.BlueSoft }
                        drawCircle(c.copy(alpha = fade), (3.6f + (i % 3) * 1.6f) * d * (1f - 0.4f * (tau / life)), Offset(x, y))
                    }
                }
            }
            // idle water at the foot of the screen (two drifting layers)
            val phase = t * 0.0045f
            waveLayer(g.waveBase, 9f * d, phase, BubuColor.Aqua.copy(alpha = 0.20f), 1.0f)
            waveLayer(g.waveBase + 14f * d, 7f * d, -phase * 1.3f + 1.7f, BubuColor.Blue.copy(alpha = 0.14f), 1.4f)

            if (first) {
                // route: glass road + dashed aqua progress line + pickup / drop-off nodes
                val seg = Path()
                g.measure.getSegment(0f, g.length * routeP, seg, true)
                drawPath(seg, BubuColor.Blue.copy(alpha = 0.10f), style = Stroke(width = 20f * d, cap = StrokeCap.Round))
                drawPath(seg, Color.White.copy(alpha = 0.9f), style = Stroke(width = 14f * d, cap = StrokeCap.Round))
                if (travel > 0f) {
                    val done = Path()
                    g.measure.getSegment(0f, g.length * travel, done, true)
                    drawPath(done, BubuColor.Aqua, style = Stroke(width = 3.5f * d, cap = StrokeCap.Round, pathEffect = if (travel >= 1f) null else PathEffect.dashPathEffect(floatArrayOf(11f * d, 9f * d))))
                }
                if (routeP > 0f) {
                    drawCircle(Color.White, 10f * d, g.start); drawCircle(BubuColor.Aqua, 10f * d, g.start, style = Stroke(3f * d)); drawCircle(BubuColor.Aqua, 3.5f * d, g.start)
                    val arrived = SplashTimeline.p(t, SplashTimeline.TRAVEL_START + SplashTimeline.TRAVEL_MS - 120, 520, M.SurfaceEnterEasing)
                    if (arrived in 0.01f..0.99f) drawCircle(BubuColor.Aqua.copy(alpha = 0.5f * (1f - arrived)), 12f * d + 44f * d * arrived, g.end, style = Stroke(2.5f * d))
                    drawCircle(BubuColor.Blue.copy(alpha = 0.18f), 17f * d, g.end)
                    drawCircle(BubuColor.Blue, 12f * d, g.end); drawCircle(Color.White, 4.6f * d, g.end)
                }
                if (routeP > 0.98f) drawVehicle(g, travel, rtl)
            }
        }

        if (first && wipe > 0f) androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val hh = topInset + AquaHeader.HeightDp * g.d
            val full = size.height * 1.7f // header shape tall enough that its wave bottom edge is below the screen
            if (toHeader <= 0f) {
                val amp = 22f * g.d
                drawPath(wavePath(size.width, size.height, (size.height + amp * 2f) * (1f - wipe) - amp, amp, t * 0.006f, 0.9f), AquaHeader.brush(full))
            } else {
                drawRect(Brush.verticalGradient(listOf(BubuColor.BackgroundTop, BubuColor.BackgroundBottom)))
                drawAquaHeader(full + (hh - full) * toHeader)
            }
        }

        // ---- layer 2: logo, wordmark, tagline, status, skip ---------------------------------------------------------
        val logoDp = 120.dp
        Box(
            Modifier.align(Alignment.TopCenter).offset { IntOffset(0, (g.restCenterY - g.logoSize / 2f).roundToInt()) }
                .graphicsLayer { translationY = logoDy + toHeader * logoFinalDy; val sc = logoScale * (1f - (1f - AquaHeader.LogoScale) * toHeader); scaleX = sc; scaleY = sc },
            contentAlignment = Alignment.Center
        ) {
            // the white glass tile of the reference p01 fades in around the mark (the mark itself matches the system splash)
            Box(
                Modifier.size(150.dp).graphicsLayer { alpha = tileAlpha }
                    .bubuShadow(y = 16.dp, blur = 40.dp, shape = RoundedCornerShape(42.dp), color = BubuColor.Blue, alpha = 0.18f)
                    .clip(RoundedCornerShape(42.dp)).background(BubuColor.Card.copy(alpha = 0.94f))
            )
            AppMark(driver = driverApp, size = logoDp)
        }
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().offset { IntOffset(0, g.textTop.roundToInt()) }.padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                if (driverApp) "BUBU Driver" else "BUBU", style = BubuType.display.copy(color = BubuColor.TextPrimary, fontSize = 36.sp, letterSpacing = (10f * (1f - wordP)).sp),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = wordP * (1f - (if (first) wipe else 0f)); translationY = (1f - wordP) * M.SplashWordmarkRiseFromTranslateY * density }
            )
            Text(
                stringResource(R.string.splash_tagline_services), style = BubuType.bodyLg.copy(color = BubuColor.NavyMid), textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer { alpha = tagP * (1f - (if (first) wipe else 0f)); translationY = (1f - tagP) * M.SplashWordmarkRiseFromTranslateY * density }
            )
        }
        if (first) {
            Text(
                stringResource(if (driverApp) R.string.v2_splash_preparing_driver else R.string.v2_splash_preparing),
                style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 24.dp).offset { IntOffset(0, g.preparingY.roundToInt()) }
                    .graphicsLayer { alpha = routeP * (1f - wipe) }
            )
            // Skip: a visible 48 dp button (tap-anywhere is only a shortcut, never the only way)
            val skipAlpha = SplashTimeline.p(t, SplashTimeline.SKIP_VISIBLE_MS, 200, M.SurfaceEnterEasing) * (1f - wipe)
            if (skipAlpha > 0.01f) {
                val skipLabel = stringResource(R.string.gs_skip)
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = with(LocalDensity.current) { topInset.toDp() } + 8.dp, end = 12.dp)
                        .graphicsLayer { alpha = skipAlpha }
                        .heightIn(min = 48.dp).widthIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp)).background(BubuColor.Card.copy(alpha = 0.85f))
                        .clickable(role = Role.Button, onClickLabel = skipLabel) { doFinish() }
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center
                ) { Text(skipLabel, style = BubuType.labelMd.copy(color = BubuColor.OnLightBlue)) }
            }
        }

        // ---- layer 3: hand-off — the aqua water level rises and settles on the next screen's background --------------
        if (!first && wipe > 0f) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val amp = 16f * g.d
                val level = (size.height + amp * 2f) * (1f - wipe) - amp
                // a lighter aqua crest just ahead of the solid fill
                waveLayer(level - 10f * g.d, amp, t * 0.006f + 2f, BubuColor.Aqua.copy(alpha = 0.35f * (1f - wipe)), 1.1f)
                waveLayer(level, amp, t * 0.006f, BubuColor.Background, 1.1f)
            }
        }
    }
}

/** Logo scale keyframes (first launch): 1 → impact squash .90 → surfacing overshoot 1.06 → 1.0 (logoSpring feel). */
private fun keyframeScale(t: Long): Float = when {
    t < 120 -> 1f - 0.10f * SplashTimeline.p(t, 0, 120, BubuMotionSpec.SurfaceExitEasing)
    t < 420 -> 0.90f + 0.16f * SplashTimeline.p(t, 120, 300, BubuMotionSpec.HeaderEasing)
    else -> 1.06f - 0.06f * SplashTimeline.p(t, 420, 300, BubuMotionSpec.HeaderEasing)
}

/** Region below a sine wave at height [y] down to the bottom edge. */
private fun wavePath(w: Float, h: Float, y: Float, amp: Float, phase: Float, freq: Float): Path = Path().apply {
    moveTo(0f, h + 4f)
    lineTo(0f, y)
    var x = 0f
    val step = max(w / 48f, 4f)
    while (x <= w + step) {
        lineTo(x, y + amp * sin(2f * PI.toFloat() * freq * (x / w) + phase))
        x += step
    }
    lineTo(w + step, h + 4f)
    close()
}

private fun DrawScope.waveLayer(y: Float, amp: Float, phase: Float, color: Color, freq: Float) =
    drawPath(wavePath(size.width, size.height, y, amp, phase, freq), color, style = Fill)

/** The travelling vehicle (car → scooter → parcel), tilted along the route, wheels turning with the distance. */
private fun DrawScope.drawVehicle(g: SplashGeometry, travel: Float, rtl: Boolean) {
    val dist = g.length * travel
    val pos = g.measure.getPosition(dist)
    val tan = g.measure.getTangent(dist)
    val deg = (kotlin.math.atan2(tan.y, tan.x) * 180f / PI.toFloat()).let { a -> if (!rtl) a else if (a - 180f < -180f) a + 180f else a - 180f }.coerceIn(-28f, 28f)
    val (wc, ws, wp) = SplashTimeline.vehicleWeights(travel)
    val spin = dist / (14f * g.d) * 57.3f
    val lift = 26f * g.d // vehicle sits on top of the road, not in it
    translate(pos.x, pos.y - lift) {
        rotate(deg, Offset.Zero) {
            val mirror = if (rtl) -1f else 1f
            scale(mirror, 1f, pivot = Offset.Zero) {
                if (wc > 0.01f) drawBubuCar(78f * g.d, spin, wc)
                if (ws > 0.01f) drawBubuScooter(78f * g.d, spin, ws)
                if (wp > 0.01f) drawBubuParcel(56f * g.d, wp)
            }
        }
    }
}
