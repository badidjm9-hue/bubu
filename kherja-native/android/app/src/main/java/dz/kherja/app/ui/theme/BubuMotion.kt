package dz.kherja.app.ui.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * BubuMotion — the ONE shared motion system for BUBU.
 *
 * There is NO external Android library called "UI Moment" (checked
 * 2026-12-01: Context7 resolve for "Jetpack Compose" returned only the
 * official Android animation docs; a web search found only web "Motion
 * UI"). No fake dependency is added. Everything here is native Jetpack
 * Compose animation (`androidx.compose.animation`, already on the
 * classpath via the Compose BOM 2024.09.00 — no new dependency).
 *
 * APIs verified via Context7 before writing (2026-12-01):
 * - resolve-library-id "Jetpack Compose" →
 *   /websites/developer_android_develop_ui_compose_animation
 *   (Jetpack Compose Animation, High reputation, 220 snippets).
 * - query-docs "AnimatedContent enter exit transitions spring tween
 *   animationSpec" → AnimatedContent with
 *   `fadeIn(tween(...)) togetherWith fadeOut(tween(...))`,
 *   slideInVertically/slideOutVertically + fadeIn/fadeOut with
 *   `SizeTransform(clip = false)`, tween/spring/keyframes specs.
 * - query-docs "spring animation spec dampingRatio stiffness
 *   AnimatedVisibility fadeIn slideInVertically" →
 *   `spring(dampingRatio = Spring.DampingRatioHighBouncy,
 *   stiffness = Spring.StiffnessMedium)`; AnimatedVisibility enter =
 *   slideInVertically + expandVertically + fadeIn, exit =
 *   slideOutVertically + shrinkVertically + fadeOut.
 *
 * Shared tokens (single source of truth — screens must use these,
 * never ad-hoc durations):
 * - [SCREEN_MS]: screen push transitions (matches the 250 ms push in
 *   MainActivity / PassengerFlow, rounded to the 300 ms board token).
 * - [ENTER_MS]: small element enters (cards, rows, pills).
 * - [STAGGER_MS]: delay between staggered list-item enters.
 * Reduced motion: callers gate on SettingsViewModel.animationsAllowed
 * (as MainActivity already does) and pass `EnterTransition.None` /
 * skip BubuMotion wrappers when it is false.
 */

/** Screen push transition duration (slide + fade). */
const val BUBU_SCREEN_MS: Int = 300

/** Small element enter duration (fade + slide/scale). */
const val BUBU_ENTER_MS: Int = 180

/** Delay between staggered list-item enters. */
const val BUBU_STAGGER_MS: Int = 40

/** Duration-based ease used by every tween here. */
val BubuEasing = FastOutSlowInEasing

/** Gentle spring for presses / small scale changes: barely bouncy. */
fun <T> bubuSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

/** Screen push enter: slide in from the right + fade (300 ms). */
fun bubuPushEnter(): EnterTransition =
    slideInHorizontally(
        initialOffsetX = { it },
        animationSpec = tween(BUBU_SCREEN_MS, easing = BubuEasing)
    ) + fadeIn(animationSpec = tween(BUBU_SCREEN_MS))

/** Screen push exit: slide out to the left + fade (300 ms). */
fun bubuPushExit(): ExitTransition =
    slideOutHorizontally(
        targetOffsetX = { -it },
        animationSpec = tween(BUBU_SCREEN_MS, easing = BubuEasing)
    ) + fadeOut(animationSpec = tween(BUBU_SCREEN_MS))

/** Screen pop enter: slide in from the left + fade (300 ms). */
fun bubuPopEnter(): EnterTransition =
    slideInHorizontally(
        initialOffsetX = { -it },
        animationSpec = tween(BUBU_SCREEN_MS, easing = BubuEasing)
    ) + fadeIn(animationSpec = tween(BUBU_SCREEN_MS))

/** Screen pop exit: slide out to the right + fade (300 ms). */
fun bubuPopExit(): ExitTransition =
    slideOutHorizontally(
        targetOffsetX = { it },
        animationSpec = tween(BUBU_SCREEN_MS, easing = BubuEasing)
    ) + fadeOut(animationSpec = tween(BUBU_SCREEN_MS))

/**
 * Content switch (e.g. tab state, step state, price change):
 * new content slides up + fades in while the old slides up + fades
 * out (180 ms), no clipping — the Context7-verified AnimatedContent
 * pattern (`togetherWith`, slideInVertically + fadeIn).
 */
@Composable
fun <S> BubuAnimatedContent(
    targetState: S,
    modifier: Modifier = Modifier,
    label: String = "bubu content",
    content: @Composable (S) -> Unit
) {
    AnimatedContent(
        targetState = targetState,
        transitionSpec = {
            (slideInVertically(
                initialOffsetY = { it / 4 },
                animationSpec = tween(BUBU_ENTER_MS, easing = BubuEasing)
            ) + fadeIn(animationSpec = tween(BUBU_ENTER_MS))) togetherWith
                (slideOutVertically(
                    targetOffsetY = { -it / 4 },
                    animationSpec = tween(BUBU_ENTER_MS, easing = BubuEasing)
                ) + fadeOut(animationSpec = tween(BUBU_ENTER_MS)))
        },
        modifier = modifier,
        label = label
    ) { state -> content(state) }
}

/**
 * Staggered list-item enter: fade + slide up, delayed by
 * `index * BUBU_STAGGER_MS` so rows cascade in (40 ms apart).
 * `visible` is normally always true on first composition — the enter
 * runs once when the row appears. Keep the item content inside the
 * AnimatedVisibility so the enter animates the row itself.
 */
@Composable
fun BubuStaggeredItem(
    index: Int,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it / 3 },
            animationSpec = tween(
                durationMillis = BUBU_ENTER_MS,
                delayMillis = index * BUBU_STAGGER_MS,
                easing = BubuEasing
            )
        ) + fadeIn(
            animationSpec = tween(
                durationMillis = BUBU_ENTER_MS,
                delayMillis = index * BUBU_STAGGER_MS,
                easing = BubuEasing
            )
        ),
        exit = fadeOut(animationSpec = tween(BUBU_ENTER_MS)),
        modifier = modifier
    ) {
        Box { content() }
    }
}

/**
 * Press feedback scale: wraps a pressable's content and scales it to
 * 0.97 while pressed. Callers pass their own pressed state (e.g. from
 * `remember { MutableInteractionSource() }` + `collectIsPressedAsState()`).
 * Pure transform — no behaviour change.
 */
@Composable
fun BubuPressScale(
    pressed: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier.graphicsLayer {
            val scale = if (pressed) 0.97f else 1f
            scaleX = scale
            scaleY = scale
        }
    ) { content() }
}
