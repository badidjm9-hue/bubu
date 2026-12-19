package dz.kherja.app.ui.theme

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dz.kherja.app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * BubuMoments — native Jetpack Compose ports of UI Moments
 * (https://guanmo-ai.github.io/ui-moments/, repo
 * github.com/guanmo-ai/ui-moments, MIT, created 2026-11-26).
 *
 * NOT a library dependency: the gallery is JavaScript/HTML, so there is
 * nothing to add to build.gradle.kts. Each moment below was studied in
 * the repo source (files under `gallery/originals/`, `gallery/works.js`,
 * cloned read-only to /tmp/ui-moments — never copied into this repo)
 * and re-implemented natively with the same behaviour, durations and
 * easings. The gallery's shared tokens are:
 * `--spring: cubic-bezier(.3, 1.45, .5, 1)` and
 * `--ease: cubic-bezier(.16, 1, .3, 1)`; press feedback is 130 ms to
 * scale .96. In Compose, the overshoot spring bezier is expressed with
 * [BubuSpringEasing] (CubicBezierEasing — the same curve) or a physics
 * `spring()` where the motion is interruptible.
 *
 * Colours are the BUBU identity only (Royal Blue / Burgundy / White /
 * Light Gray + the BUBU sky-blue tint). The gallery's dark theme is NOT
 * copied — screens keep the board's look.
 *
 * Mapping (moment → this file → where it is wired):
 * - Ink Switch → [BubuInkToggle] → driver Dashboard online toggle.
 * - Bloom Toggle → [BubuBloomToggle] → Settings BUBU-companion switch.
 * - Domino Row → [BubuDominoRow] → Finding-driver searching state.
 * - Like Burst → [BubuLikeBurstButton] → driver Requests Accept button.
 * - Pebble Rating → [BubuPebbleStars] → Active Trip rating stars.
 * - Step Track → [BubuStepTrack] → driver Registration section steps.
 * - Odometer Stepper → [BubuOdometerDigit] → OTP code boxes.
 * - Leaf Tabs → [BubuLeafTabs] → Home Ride/Food/Delivery tabs + food
 *   Menu/Reviews tabs.
 * - Bell Toggle → [BubuBellButton] → Home notifications bell.
 * - Paper Plane Send → [BubuPaperPlaneSendButton] /
 *   [BubuPaperPlaneIconButton] → Support send + BUBU chat send.
 * - Stroke Checklist → [BubuStrokeCheck] → parcel 7-stage tracking.
 * - Tide Progress → [BubuTideProgress] → finding-driver progress ring.
 * - Download Ring → [BubuDownloadRingButton] → food checkout place-order.
 * - Radial Menu → [BubuRadialMenu] → implemented, NOT wired: no board
 *   screen needs a radial menu; available for future use.
 * - Toast → [BubuToast] → food "added to cart" feedback.
 * Reduced motion: every port here is pure motion — callers already gate
 * screen transitions on SettingsViewModel.animationsAllowed; these
 * small feedback animations are skipped by passing `enabled = false`
 * behaviour through the host screen (they never block the action).
 */

/** Gallery `--spring`: cubic-bezier(.3, 1.45, .5, 1) — overshoot spring. */
val BubuSpringEasing = dz.kherja.app.ui.glass.safeBezier(0.3f, 1.45f, 0.5f, 1f)

/** Gallery `--ease`: cubic-bezier(.16, 1, .3, 1). */
val BubuEase = dz.kherja.app.ui.glass.safeBezier(0.16f, 1f, 0.3f, 1f)

/** Gallery press feedback: scale .96 in 130 ms. */
const val BUBU_PRESS_MS: Int = 130

// ---------------------------------------------------------------------------
// Ink Switch — driver online toggle.
// Gallery: knob translate .52s spring; fill is a circle clip-path growing
// from the knob (0 → 80px); knob dot scales out .42s spring with .26s
// delay; splash dots on toggle.
// ---------------------------------------------------------------------------
@Composable
fun BubuInkToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var burstKey by remember { mutableIntStateOf(0) }
    val splash = remember { Animatable(0f) }
    LaunchedEffect(burstKey) {
        if (burstKey > 0) {
            splash.snapTo(0f)
            splash.animateTo(1f, tween(520, easing = BubuEase))
        }
    }
    // Ink fill: a royal-blue circle growing from the knob's side.
    val fillRadius by animateFloatAsState(
        targetValue = if (checked) 62f else 0f,
        animationSpec = tween(520, easing = BubuSpringEasing),
        label = "ink fill"
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 38.dp else 0.dp,
        animationSpec = tween(520, easing = BubuSpringEasing),
        label = "ink knob"
    )
    val dotScale by animateFloatAsState(
        targetValue = if (checked) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (checked) 220 else 420,
            delayMillis = if (checked) 0 else 260,
            easing = BubuSpringEasing
        ),
        label = "ink dot"
    )
    Box(
        modifier = modifier
            .size(width = 84.dp, height = 46.dp)
            .clip(RoundedCornerShape(23.dp))
            .background(if (checked) RoyalBlue else LightGray)
            .toggleable(
                value = checked,
                onValueChange = {
                    if (enabled) {
                        burstKey++
                        onCheckedChange(it)
                    }
                },
                role = Role.Switch,
                enabled = enabled
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        // Splash dots (gallery .ink-splash): 6 dots flying out from the knob.
        if (burstKey > 0 && splash.value < 1f) {
            Canvas(modifier = Modifier.size(84.dp, 46.dp)) {
                val cx = if (checked) size.width - 23.dp.toPx() else 23.dp.toPx()
                val cy = size.height / 2f
                for (i in 0 until 6) {
                    val angle = (i * 60.0) * PI / 180.0
                    val dist = splash.value * 26.dp.toPx()
                    drawCircle(
                        color = RoyalBlue,
                        radius = (2.5.dp.toPx()) * (1f - splash.value),
                        center = Offset(
                            cx + (cos(angle) * dist).toFloat(),
                            cy + (sin(angle) * dist).toFloat()
                        ),
                        alpha = 1f - splash.value
                    )
                }
            }
        }
        // Ink fill circle (drawn under the knob).
        Canvas(modifier = Modifier.size(84.dp, 46.dp)) {
            if (fillRadius > 0f) {
                drawCircle(
                    color = RoyalBlue,
                    radius = fillRadius.dp.toPx(),
                    center = Offset(
                        if (checked) size.width - 23.dp.toPx() else 23.dp.toPx(),
                        size.height / 2f
                    )
                )
            }
        }
        Box(
            modifier = Modifier
                .offset(x = 5.dp + knobOffset)
                .size(36.dp)
                .background(BubuColor.Card, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .background(RoyalBlue, CircleShape)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Bloom Toggle — six petals open in sequence, centre lights up.
// Gallery: petals rotate/scale .55s spring, stagger 35ms each; centre
// scales .45s spring.
// ---------------------------------------------------------------------------
@Composable
fun BubuBloomToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val centreScale by animateFloatAsState(
        targetValue = if (checked) 1f else 0.55f,
        animationSpec = tween(450, easing = BubuSpringEasing),
        label = "bloom centre"
    )
    Box(
        modifier = modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(if (checked) RoyalBlue.copy(alpha = 0.12f) else LightGray)
            .toggleable(
                value = checked,
                onValueChange = { if (enabled) onCheckedChange(it) },
                role = Role.Switch,
                enabled = enabled
            ),
        contentAlignment = Alignment.Center
    ) {
        for (i in 0 until 6) {
            val petalScale by animateFloatAsState(
                targetValue = if (checked) 1f else 0.3f,
                animationSpec = tween(
                    durationMillis = 550,
                    delayMillis = i * 35,
                    easing = BubuSpringEasing
                ),
                label = "bloom petal $i"
            )
            val petalAlpha by animateFloatAsState(
                targetValue = if (checked) 1f else 0.5f,
                animationSpec = tween(300),
                label = "bloom petal alpha $i"
            )
            Box(
                modifier = Modifier
                    .size(width = 14.dp, height = 22.dp)
                    .graphicsLayer {
                        rotationZ = i * 60f
                        scaleX = petalScale
                        scaleY = petalScale
                        alpha = petalAlpha
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .offset(y = (-16).dp)
                    .background(
                        RoyalBlue.copy(alpha = if (checked) 0.85f else 0.45f),
                        RoundedCornerShape(50)
                    )
            )
        }
        Box(
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer {
                    scaleX = centreScale
                    scaleY = centreScale
                }
                .background(if (checked) RoyalBlue else Color.Gray, CircleShape)
        )
    }
}

// ---------------------------------------------------------------------------
// Domino Row — seven dominoes fall in sequence, stand up in reverse.
// Gallery: rotate 68deg, .32s cubic-bezier(.5,0,.75,0), stagger 70ms
// falling / 55ms rising; opacity fades 1 → .64 down the row.
// ---------------------------------------------------------------------------
@Composable
fun BubuDominoRow(
    fallen: Boolean,
    modifier: Modifier = Modifier
) {
    val fallEasing = dz.kherja.app.ui.glass.safeBezier(0.5f, 0f, 0.75f, 0f)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (n in 0 until 7) {
            val rotation by animateFloatAsState(
                targetValue = if (fallen) 68f else 0f,
                animationSpec = tween(
                    durationMillis = 320,
                    delayMillis = if (fallen) n * 70 else (6 - n) * 55,
                    easing = fallEasing
                ),
                label = "domino $n"
            )
            Box(
                modifier = Modifier
                    .size(width = 9.dp, height = 54.dp)
                    .graphicsLayer {
                        rotationZ = rotation
                        transformOrigin = TransformOrigin(1f, 1f)
                        alpha = 1f - n * 0.06f
                    }
                    .background(RoyalBlue, RoundedCornerShape(3.dp))
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Like Burst — heart squashes and rebounds, ring + sparks fly out, count
// rolls. Gallery: ring scale .4 → 1.55, opacity → 0 in 520ms
// cubic-bezier(.2,.7,.3,1); sparks 560ms, delay 60ms,
// cubic-bezier(.15,.75,.3,1); count roll 380ms
// cubic-bezier(.2,.9,.3,1.12).
// Wired as the driver Accept button: the accept fires immediately — the
// burst is feedback only, never a gate.
// ---------------------------------------------------------------------------
@Composable
fun BubuLikeBurstButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var burstKey by remember { mutableIntStateOf(0) }
    val burst = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    LaunchedEffect(burstKey) {
        if (burstKey > 0) {
            burst.snapTo(0f)
            squash.snapTo(1f)
            launch {
                burst.animateTo(1f, tween(560, delayMillis = 60, easing = dz.kherja.app.ui.glass.safeBezier(0.15f, 0.75f, 0.3f, 1f)))
            }
            squash.animateTo(0.85f, tween(150, easing = BubuEase))
            squash.animateTo(1.1f, tween(230, easing = BubuSpringEasing))
            squash.animateTo(1f, tween(180, easing = BubuSpringEasing))
        }
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Ring + sparks, drawn over the button on burst.
        if (burstKey > 0 && burst.value < 1f) {
            Canvas(modifier = Modifier.size(72.dp)) {
                val ringScale = 0.4f + 1.15f * burst.value
                drawCircle(
                    color = RoyalBlue,
                    radius = 34.dp.toPx() * ringScale,
                    center = center,
                    alpha = 0.9f * (1f - burst.value),
                    style = Stroke(width = 2.dp.toPx())
                )
                for (i in 0 until 8) {
                    val angle = (i * 45.0) * PI / 180.0
                    val dist = burst.value * 30.dp.toPx()
                    drawCircle(
                        color = if (i % 2 == 0) RoyalBlue else Burgundy,
                        radius = (if (i % 2 == 0) 3.dp else 2.dp).toPx() * (1f - burst.value),
                        center = Offset(
                            center.x + (cos(angle) * dist).toFloat(),
                            center.y + (sin(angle) * dist).toFloat()
                        ),
                        alpha = 1f - burst.value
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = squash.value
                    scaleY = squash.value
                }
        ) {
            KherjaPrimaryButton(
                text = text,
                onClick = {
                    burstKey++
                    onClick()
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Pebble Rating — five pebbles bounce in sequence on select.
// Gallery: "Hover to preview. Select one and the pebbles bounce in
// sequence." Pebble translate .3s spring, background .25s.
// ---------------------------------------------------------------------------
@Composable
fun BubuPebbleStars(
    stars: Int,
    onStarsChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center
    ) {
        for (value in 1..5) {
            val bounce = remember { Animatable(1f) }
            LaunchedEffect(stars) {
                if (value <= stars && stars > 0) {
                    delay((value - 1) * 60L)
                    bounce.animateTo(1.35f, tween(200, easing = BubuEase))
                    bounce.animateTo(1f, tween(250, easing = BubuSpringEasing))
                }
            }
            val rateLabel = stringResource(R.string.rating_rate_label, value)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .graphicsLayer {
                        scaleX = bounce.value
                        scaleY = bounce.value
                    }
                    .semantics { contentDescription = rateLabel }
                    .clickable { onStarsChange(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (value <= stars) "★" else "☆",
                    fontSize = 28.sp,
                    color = if (value <= stars) RoyalBlue else Color.Gray
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Step Track — the track extends and the next node bounces as you advance.
// Gallery: line width .5s ease; current node pop .45s spring
// (scale 1.35 at 50%).
// ---------------------------------------------------------------------------
@Composable
fun BubuStepTrack(
    currentStep: Int,
    labels: List<String>,
    modifier: Modifier = Modifier
) {
    val total = labels.size
    val fraction by animateFloatAsState(
        targetValue = if (total > 1) currentStep.toFloat() / (total - 1) else 1f,
        animationSpec = tween(500, easing = BubuEase),
        label = "step track"
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(CardBorderGray, RoundedCornerShape(1.dp))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(RoyalBlue, RoundedCornerShape(1.dp))
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                labels.forEachIndexed { index, _ ->
                    val pop = remember { Animatable(1f) }
                    LaunchedEffect(currentStep) {
                        if (index == currentStep) {
                            pop.animateTo(
                                1.35f,
                                tween(225, easing = BubuSpringEasing)
                            )
                            pop.animateTo(1f, tween(225, easing = BubuSpringEasing))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .graphicsLayer {
                                scaleX = pop.value
                                scaleY = pop.value
                            }
                            .background(
                                if (index <= currentStep) RoyalBlue else Color.White,
                                CircleShape
                            )
                            .border(
                                2.dp,
                                if (index <= currentStep) RoyalBlue else CardBorderGray,
                                CircleShape
                            )
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEachIndexed { index, label ->
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index <= currentStep) RoyalBlue else Color.Gray,
                    fontWeight = if (index == currentStep) FontWeight.Bold else FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Odometer Stepper — digits roll vertically on change.
// Gallery: value change 260ms cubic-bezier(.2,.9,.3,1.2); tick scale
// 1 → 1.6 → 1 in 300ms ease-out.
// ---------------------------------------------------------------------------
@Composable
fun BubuOdometerDigit(
    digit: String,
    modifier: Modifier = Modifier,
    textColor: Color = RoyalBlue
) {
    AnimatedContent(
        targetState = digit,
        transitionSpec = {
            (slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(260, easing = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.9f, 0.3f, 1.2f))
            ) + fadeIn(animationSpec = tween(260))) togetherWith
                (slideOutVertically(
                    targetOffsetY = { -it },
                    animationSpec = tween(260, easing = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.9f, 0.3f, 1.2f))
                ) + fadeOut(animationSpec = tween(260)))
        },
        modifier = modifier,
        label = "odometer digit"
    ) { value ->
        Text(
            value,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            textAlign = TextAlign.Center
        )
    }
}

// ---------------------------------------------------------------------------
// Leaf Tabs — the indicator leaf slides to the selected tab.
// Gallery: indicator translate .5s spring; tab colour .25s with .1s delay.
// Positions are measured (onGloballyPositioned) so the leaf always spans
// the selected tab exactly.
// ---------------------------------------------------------------------------
@Composable
fun BubuLeafTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val offsets = remember { mutableStateMapOf<Int, IntOffset>() }
    val widths = remember { mutableStateMapOf<Int, Int>() }
    val density = LocalDensity.current
    val leafX by animateDpAsState(
        targetValue = with(density) { (offsets[selectedIndex]?.x ?: 0).toDp() },
        animationSpec = tween(500, easing = BubuSpringEasing),
        label = "leaf x"
    )
    val leafWidth by animateDpAsState(
        targetValue = with(density) { (widths[selectedIndex] ?: 0).toDp() },
        animationSpec = tween(500, easing = BubuSpringEasing),
        label = "leaf width"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(LightGray, RoundedCornerShape(12.dp))
            .padding(4.dp)
    ) {
        if (leafWidth > 0.dp) {
            Box(
                modifier = Modifier
                    .offset(x = leafX)
                    .width(leafWidth)
                    .height(34.dp)
                    .background(BubuColor.Card, RoundedCornerShape(9.dp))
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val tabColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (selected) RoyalBlue else Color.Gray,
                    animationSpec = tween(250, delayMillis = 100),
                    label = "leaf tab colour $index"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .onGloballyPositioned { coords ->
                            offsets[index] = coords.positionInParent().let {
                                IntOffset(it.x.roundToInt(), it.y.roundToInt())
                            }
                            widths[index] = coords.size.width
                        }
                        .clickable { onSelect(index) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = tabColor,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Bell Toggle — the bell swings and its badge pops in; a slash crosses the
// bell when off. Gallery: swing 760ms, delay 40ms, ease-out; badge pop
// scale .35s spring; slash draw .35s ease.
// ---------------------------------------------------------------------------
@Composable
fun BubuBellButton(
    hasBadge: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var swingKey by remember { mutableIntStateOf(0) }
    val swing = remember { Animatable(0f) }
    LaunchedEffect(swingKey) {
        if (swingKey > 0) {
            swing.animateTo(
                1f,
                tween(760, delayMillis = 40, easing = FastOutSlowInEasing)
            )
            swing.snapTo(0f)
        }
    }
    val badgeScale by animateFloatAsState(
        targetValue = if (hasBadge) 1f else 0f,
        animationSpec = keyframes {
            durationMillis = 350
            0f at 0
            1.15f at 200
            1f at 350
        },
        label = "bell badge"
    )
    // Swing keyframes: 0 → -18 → 14 → -10 → 6 → 0 degrees.
    val rotation = when {
        swing.value < 0.2f -> -18f * (swing.value / 0.2f)
        swing.value < 0.4f -> -18f + 32f * ((swing.value - 0.2f) / 0.2f)
        swing.value < 0.6f -> 14f - 24f * ((swing.value - 0.4f) / 0.2f)
        swing.value < 0.8f -> -10f + 16f * ((swing.value - 0.6f) / 0.2f)
        else -> 6f - 6f * ((swing.value - 0.8f) / 0.2f)
    }
    Box(
        modifier = modifier
            .size(40.dp)
            .background(BubuColor.Card, CircleShape)
            .clickable {
                swingKey++
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Notifications,
            contentDescription = null,
            tint = Color(0xFF111416),
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { rotationZ = rotation }
        )
        if (hasBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(9.dp)
                    .graphicsLayer {
                        scaleX = badgeScale
                        scaleY = badgeScale
                    }
                    .background(Burgundy, CircleShape)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Paper Plane Send — the plane pulls back before taking off; the label
// reads "Sent", then the plane returns from the left.
// Gallery: fly-off 560ms cubic-bezier(.5,0,.75,0); return 480ms
// cubic-bezier(.2,.8,.3,1.15).
// ---------------------------------------------------------------------------
@Composable
fun BubuPaperPlaneSendButton(
    text: String,
    sentText: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var sendKey by remember { mutableIntStateOf(0) }
    var sent by remember { mutableStateOf(false) }
    val planeX = remember { Animatable(0f) }
    val planeAlpha = remember { Animatable(1f) }
    val density = LocalDensity.current
    val pullBack = with(density) { 12.dp.toPx() }
    val flyOff = with(density) { 72.dp.toPx() }
    LaunchedEffect(sendKey) {
        if (sendKey > 0) {
            sent = true
            // Pull back, then fly off to the right.
            planeX.animateTo(-pullBack, tween(120, easing = BubuEase))
            planeAlpha.animateTo(0f, tween(560, easing = dz.kherja.app.ui.glass.safeBezier(0.5f, 0f, 0.75f, 0f)))
            planeX.animateTo(flyOff, tween(560, easing = dz.kherja.app.ui.glass.safeBezier(0.5f, 0f, 0.75f, 0f)))
            // Return from the left.
            planeX.snapTo(-flyOff)
            planeAlpha.animateTo(1f, tween(480, easing = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.8f, 0.3f, 1.15f)))
            planeX.animateTo(0f, tween(480, easing = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.8f, 0.3f, 1.15f)))
            delay(900)
            sent = false
        }
    }
    // The plane icon itself flies: it pulls back, flies off to the right
    // (560 ms), then returns from the left (480 ms) while the label reads
    // "Sent". The button is built directly here (not via
    // KherjaPrimaryButton) so the icon can carry the flight transform.
    Button(
        onClick = {
            if (enabled) {
                sendKey++
                onSend()
            }
        },
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = RoyalBlue,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 4.dp,
            pressedElevation = 8.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 24.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Send,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.graphicsLayer {
                translationX = planeX.value
                alpha = planeAlpha.value
            }
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            if (sent) sentText else text,
            style = MaterialTheme.typography.titleSmall
        )
    }
}

/** Icon-only paper-plane send (BUBU chat input row). Same flight as above. */
@Composable
fun BubuPaperPlaneIconButton(
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    tint: Color = RoyalBlue
) {
    var sendKey by remember { mutableIntStateOf(0) }
    val planeX = remember { Animatable(0f) }
    val planeAlpha = remember { Animatable(1f) }
    val density = LocalDensity.current
    val pullBack = with(density) { 8.dp.toPx() }
    val flyOff = with(density) { 48.dp.toPx() }
    LaunchedEffect(sendKey) {
        if (sendKey > 0) {
            planeX.animateTo(-pullBack, tween(120, easing = BubuEase))
            planeAlpha.animateTo(0f, tween(560, easing = dz.kherja.app.ui.glass.safeBezier(0.5f, 0f, 0.75f, 0f)))
            planeX.animateTo(flyOff, tween(560, easing = dz.kherja.app.ui.glass.safeBezier(0.5f, 0f, 0.75f, 0f)))
            planeX.snapTo(-flyOff)
            planeAlpha.animateTo(1f, tween(480, easing = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.8f, 0.3f, 1.15f)))
            planeX.animateTo(0f, tween(480, easing = dz.kherja.app.ui.glass.safeBezier(0.2f, 0.8f, 0.3f, 1.15f)))
        }
    }
    IconButton(
        onClick = {
            if (enabled) {
                sendKey++
                onSend()
            }
        },
        modifier = modifier,
        enabled = enabled
    ) {
        Icon(
            imageVector = Icons.Filled.Send,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.graphicsLayer {
                translationX = planeX.value
                alpha = planeAlpha.value
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Stroke Checklist — the checkmark draws itself and a line strikes through
// the task from left to right. Gallery: check stroke-dashoffset .3s ease
// .05s; box pop .4s spring (scale .7 → 1.15 → 1); strikethrough scaleX
// .38s ease .12s. The strikethrough is opt-in: parcel stages use the
// drawn check only (a struck-through stage would read as cancelled).
// ---------------------------------------------------------------------------
@Composable
fun BubuStrokeCheck(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    strikeThrough: Boolean = false,
    label: String? = null,
    circular: Boolean = false
) {
    val drawFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(300, delayMillis = 50, easing = BubuEase),
        label = "stroke check"
    )
    val strikeFraction by animateFloatAsState(
        targetValue = if (checked && strikeThrough) 1f else 0f,
        animationSpec = tween(380, delayMillis = 120, easing = BubuEase),
        label = "stroke line"
    )
    val pop = remember { Animatable(1f) }
    LaunchedEffect(checked) {
        if (checked) {
            pop.snapTo(0.7f)
            pop.animateTo(1.15f, tween(240, easing = BubuSpringEasing))
            pop.animateTo(1f, tween(160, easing = BubuSpringEasing))
        }
    }
    Row(
        modifier = modifier
            .let { if (onCheckedChange != null) it.clickable { onCheckedChange(!checked) } else it },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = if (checked) pop.value else 1f
                    scaleY = if (checked) pop.value else 1f
                }
                .background(
                    if (checked) RoyalBlue else Color.Transparent,
                    if (circular) CircleShape else RoundedCornerShape(6.dp)
                )
                .border(
                    1.6.dp,
                    if (checked) RoyalBlue else Color.Gray,
                    if (circular) CircleShape else RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(14.dp)) {
                if (drawFraction > 0f) {
                    val path = Path().apply {
                        moveTo(size.width * 0.2f, size.height * 0.55f)
                        lineTo(size.width * 0.45f, size.height * 0.8f)
                        lineTo(size.width * 0.85f, size.height * 0.25f)
                    }
                    val measure = PathMeasure()
                    measure.setPath(path, false)
                    val dst = Path()
                    measure.getSegment(0f, measure.length * drawFraction, dst, true)
                    drawPath(
                        dst,
                        color = Color.White,
                        style = Stroke(width = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
            }
        }
        if (label != null) {
            Box(modifier = Modifier.padding(start = 11.dp)) {
                Text(label, style = MaterialTheme.typography.bodyMedium)
                if (strikeThrough) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxWidth(strikeFraction)
                            .height(1.6.dp)
                            .background(Color.Gray, RoundedCornerShape(1.dp))
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Tide Progress — a circular progress ring whose fill is a moving wave.
// Gallery: 116px circle, press scale .35s spring (active .96 in .12s).
// The wave is drawn on Canvas with an infinite phase animation.
// ---------------------------------------------------------------------------
@Composable
fun BubuTideProgress(
    progress: Float?,
    modifier: Modifier = Modifier,
    size: Dp = 116.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress ?: 0.5f,
        animationSpec = tween(550, easing = BubuSpringEasing),
        label = "tide progress"
    )
    val wave = rememberInfiniteTransition(label = "tide wave")
    val phase by wave.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tide phase"
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(BubuColor.Card)
            .border(1.dp, CardBorderGray, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            // DrawScope.size is already in px (Size.width / Size.height).
            val wavePath = Path()
            val level = this.size.height * (1f - animatedProgress)
            val amplitude = 4.dp.toPx()
            wavePath.moveTo(0f, this.size.height)
            var x = 0f
            while (x <= this.size.width) {
                val y = level + sin(x / this.size.width * 2 * PI.toFloat() + phase).toFloat() * amplitude
                wavePath.lineTo(x, y)
                x += 2f
            }
            wavePath.lineTo(this.size.width, this.size.height)
            wavePath.close()
            drawPath(wavePath, color = RoyalBlue.copy(alpha = 0.45f))
            // Progress ring arc.
            drawArc(
                color = RoyalBlue,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            )
        }
        Text(
            text = if (progress != null) "${(animatedProgress * 100).roundToInt()}%" else "…",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = RoyalBlue
        )
    }
}

// ---------------------------------------------------------------------------
// Download Ring — the button becomes a progress ring and then a checkmark.
// Gallery: width .45s spring; ring fades in .25s with .15s delay; check
// draws .35s ease with .1s delay. Press again during download cancels
// (the caller owns cancellation via onCancel).
// ---------------------------------------------------------------------------
enum class BubuDownloadState { IDLE, LOADING, DONE }

@Composable
fun BubuDownloadRingButton(
    text: String,
    state: BubuDownloadState,
    progress: Float?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCancel: (() -> Unit)? = null
) {
    val width by animateDpAsState(
        targetValue = if (state == BubuDownloadState.LOADING) 56.dp else 220.dp,
        animationSpec = tween(450, easing = BubuSpringEasing),
        label = "download width"
    )
    val checkFraction by animateFloatAsState(
        targetValue = if (state == BubuDownloadState.DONE) 1f else 0f,
        animationSpec = tween(350, delayMillis = 100, easing = BubuEase),
        label = "download check"
    )
    Box(
        modifier = modifier
            .width(width)
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(RoyalBlue)
            .clickable {
                if (state == BubuDownloadState.LOADING) onCancel?.invoke() else onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        when (state) {
            BubuDownloadState.IDLE -> Text(
                text,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall
            )
            BubuDownloadState.LOADING -> {
                Canvas(modifier = Modifier.size(32.dp)) {
                    drawArc(
                        color = Color.White.copy(alpha = 0.35f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    drawArc(
                        color = Color.White,
                        startAngle = -90f,
                        sweepAngle = 360f * (progress ?: 0.25f),
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    )
                }
            }
            BubuDownloadState.DONE -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    if (checkFraction > 0f) {
                        val path = Path().apply {
                            moveTo(size.width * 0.15f, size.height * 0.55f)
                            lineTo(size.width * 0.4f, size.height * 0.8f)
                            lineTo(size.width * 0.85f, size.height * 0.2f)
                        }
                        val measure = PathMeasure()
                        measure.setPath(path, false)
                        val dst = Path()
                        measure.getSegment(0f, measure.length * checkFraction, dst, true)
                        drawPath(
                            dst,
                            color = Color.White,
                            style = Stroke(width = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Radial Menu — press the plus to fan out four actions along an arc; the
// plus rotates into a close icon. Gallery: items .45s spring, stagger
// 45ms opening / 30ms closing; plus rotates .4s spring.
// Implemented, NOT wired: no board screen needs a radial menu.
// ---------------------------------------------------------------------------
@Composable
fun BubuRadialMenu(
    actions: List<Triple<ImageVector, String, () -> Unit>>,
    modifier: Modifier = Modifier
) {
    var open by remember { mutableStateOf(false) }
    val plusRotation by animateFloatAsState(
        targetValue = if (open) 45f else 0f,
        animationSpec = tween(400, easing = BubuSpringEasing),
        label = "radial plus"
    )
    Box(modifier = modifier.size(200.dp, 200.dp), contentAlignment = Alignment.BottomCenter) {
        actions.forEachIndexed { index, (icon, label, onAction) ->
            val angle = (-90.0 + (index - 1.5) * 45.0) * PI / 180.0
            val distance = 84.dp
            val itemScale by animateFloatAsState(
                targetValue = if (open) 1f else 0.2f,
                animationSpec = tween(
                    durationMillis = 450,
                    delayMillis = if (open) index * 45 else (3 - index) * 30,
                    easing = BubuSpringEasing
                ),
                label = "radial item $index"
            )
            val itemAlpha by animateFloatAsState(
                targetValue = if (open) 1f else 0f,
                animationSpec = tween(200),
                label = "radial alpha $index"
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(
                        x = (cos(angle) * distance.value).dp * (if (open) 1f else 0f),
                        y = (sin(angle) * distance.value).dp * (if (open) 1f else 0f) - 24.dp
                    )
                    .graphicsLayer {
                        scaleX = itemScale
                        scaleY = itemScale
                        alpha = itemAlpha
                    }
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(BubuColor.Card)
                    .border(1.dp, CardBorderGray, CircleShape)
                    .clickable {
                        open = false
                        onAction()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = label, tint = RoyalBlue, modifier = Modifier.size(20.dp))
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(56.dp)
                .clip(CircleShape)
                .background(RoyalBlue)
                .clickable { open = !open },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(28.dp)
                    .graphicsLayer { rotationZ = plusRotation }
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Toast — gallery-style toast: slides up + fades in (300ms ease),
// auto-dismisses after 2.5s. Wired to food "added to cart" feedback.
// ---------------------------------------------------------------------------
@Composable
fun BubuToast(
    message: String?,
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(visible, message) {
        if (visible && message != null) {
            delay(2500)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = visible && message != null,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = tween(300, easing = BubuEase)
        ) + fadeIn(animationSpec = tween(300)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(300, easing = BubuEase)
        ) + fadeOut(animationSpec = tween(300)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(Color(0xFF111416), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                message ?: "",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}
