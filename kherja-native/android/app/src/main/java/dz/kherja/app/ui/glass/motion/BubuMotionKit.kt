package dz.kherja.app.ui.glass.motion

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.IntOffset

/**
 * BUBU motion system — the ONE source of motion tokens for both apps (passenger + driver).
 *
 * Tokens (design/stitch_reference/bubu_design_system.md "Motion & Micro-interaction" + STITCH_WORKFLOW.md):
 *  - state change   150 ms ease-out
 *  - surface enter  280 ms cubic-bezier(.2, 0, 0, 1)
 *  - surface exit   180 ms cubic-bezier(.3, 0, 1, 1)
 *  - press          scale .98 in 45 ms cubic-bezier(.2, .8, .2, 1); return cubic-bezier(.2, .9, .34, 1.16) (slight overshoot)
 * Only transform / opacity / colour are animated (graphicsLayer), never layout, except list placement
 * (`animateItem`) and expand/collapse of a closed card.
 *
 * Reduce Motion: [LocalReduceMotion] = system "Remove animations" (Settings.Global.ANIMATOR_DURATION_SCALE == 0,
 * also TRANSITION_ANIMATION_SCALE) OR the in-app toggle (Settings ▸ BUBU animations off). When true every
 * spec below collapses to `snap()` / no transition: content still changes, nothing moves.
 * Pure Compose (androidx.compose.animation) — no animation library added.
 */
object BubuMotionTokens {
    private val M = dz.kherja.app.ui.glass.BubuMotionSpec
    val STATE_MS = M.StateDurationMs.toInt()
    val SURFACE_IN_MS = M.SurfaceEnterDurationMs.toInt()
    val SURFACE_OUT_MS = M.SurfaceExitDurationMs.toInt()
    val PAGE_IN_MS = M.PageInDurationMs.toInt()
    val HEADER_MS = M.HeaderDurationMs.toInt()
    val ENTER_MS = M.EnterDurationMs.toInt()
    val ENTER_DELAY_MS = M.EnterDelayMs.toInt()
    val ENTER_STAGGER_MS = M.EnterStaggerMs.toInt()
    val SHEET_MS = M.SheetUpDurationMs.toInt()
    val SHEET_DELAY_MS = M.SheetUpDelayMs.toInt()
    val FOOTER_DELAY_MS = M.FooterDelayMs.toInt()
    val POP_IN_MS = M.PopInDurationMs.toInt()
    val PRESS_MS = M.PressDurationMs.toInt()
    val PRESS_SCALE = M.PressScale
    val RIPPLE_MS = M.RippleDurationMs.toInt()
    // Splash (design-reference p01 CSS). BubuMotionSpec carries the scales/opacities; the durations/delays below are
    // read from p01_bubu_animated_splash_aqua_splash.html because the generated spec does not export them yet.
    const val SPLASH_RIPPLE_MS = 2400
    const val SPLASH_RIPPLE_SECOND_DELAY_MS = 1200
    const val SPLASH_LOGO_MS = 700
    const val SPLASH_WORDMARK_MS = 600
    const val SPLASH_WORDMARK_DELAY_MS = 250
    const val SPLASH_DOT_MS = 1400
    const val SPLASH_DOT_STAGGER_MS = 200

    /** Max items that get an extra stagger delay (later rows enter with the last delay). */
    const val STAGGER_MAX_ITEMS = 6
    /** Minimum gap between two accepted taps on an async action (double-tap protection; behaviour, not a visual token). */
    const val DOUBLE_TAP_GUARD_MS = 600L

    val EaseOut: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f) // CSS ease-out (state-change token)
    val SurfaceIn: Easing = M.SurfaceEnterEasing
    val SurfaceOut: Easing = M.SurfaceExitEasing
    val PageIn: Easing = M.PageInEasing
    val Enter: Easing = M.EnterEasing
    val Sheet: Easing = M.SheetUpEasing
    val Press: Easing = M.PressEasing
    val Ripple: Easing = M.RippleEasing

    /** Reference stagger: 50 + 60·i ms (capped). */
    fun staggerDelay(index: Int) = ENTER_DELAY_MS + index.coerceIn(0, STAGGER_MAX_ITEMS) * ENTER_STAGGER_MS
}

/** True = no motion (system Remove animations or in-app toggle). Default false (Paparazzi / previews). */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Reads the system animator scale. 0 ⇒ the user disabled animations (Accessibility ▸ Remove animations). */
fun systemReduceMotion(context: Context): Boolean = try {
    val cr = context.contentResolver
    Settings.Global.getFloat(cr, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
        Settings.Global.getFloat(cr, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
} catch (e: Exception) { false }

/** Provide the effective Reduce-Motion flag to everything below (MainActivity root). */
@Composable
fun ProvideBubuMotion(reduceMotion: Boolean, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalReduceMotion provides reduceMotion, content = content)

/** Spec factory bound to the current Reduce-Motion flag. Immutable → stable for Compose. */
@Immutable
class BubuMotionSpecs(val reduced: Boolean) {
    fun <T> state(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(BubuMotionTokens.STATE_MS, easing = BubuMotionTokens.EaseOut)
    fun <T> surfaceIn(delay: Int = 0): FiniteAnimationSpec<T> = if (reduced) snap() else tween(BubuMotionTokens.SURFACE_IN_MS, delay, BubuMotionTokens.SurfaceIn)
    fun <T> surfaceOut(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)
    fun <T> pressDown(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(BubuMotionTokens.PRESS_MS, easing = BubuMotionTokens.Press)
    fun <T> pressReturn(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(BubuMotionTokens.PRESS_MS, easing = BubuMotionTokens.Press)
    fun <T> ripple(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(BubuMotionTokens.RIPPLE_MS, easing = BubuMotionTokens.Ripple)
    /** Prototype sheet rise: cubic-bezier(.22,1.25,.36,1) -> a slightly under-damped spring. */
    fun <T> sheetSpring(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.72f, stiffness = 170f)
    /** Bottom-bar indicator / selection glide. */
    fun <T> indicatorSpring(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    /** For numbers / progress (earnings counters, countdown ring). */
    fun <T> counter(durationMs: Int = 600): FiniteAnimationSpec<T> = if (reduced) snap() else tween(durationMs, easing = BubuMotionTokens.SurfaceIn)

    /** Fade-through for a state change (ride / offer / commission state): new content rises 8 dp + fades in. */
    fun <S> stateTransform(): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        if (reduced) EnterTransition.None togetherWith ExitTransition.None
        else (fadeIn(tween(BubuMotionTokens.SURFACE_IN_MS, BubuMotionTokens.STATE_MS / 3, BubuMotionTokens.SurfaceIn)) +
            slideInVertically(tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn)) { it / 12 }) togetherWith
            fadeOut(tween(BubuMotionTokens.STATE_MS, easing = BubuMotionTokens.SurfaceOut)) using SizeTransform(clip = false) { _, _ -> tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn) }
    }

    /** Odometer: digits roll up when the value grows, down when it shrinks. */
    fun <S : Comparable<S>> odometerTransform(): AnimatedContentTransitionScope<S>.() -> ContentTransform = {
        if (reduced) EnterTransition.None togetherWith ExitTransition.None
        else {
            val up = targetState > initialState
            (slideInVertically(tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn)) { h -> if (up) h else -h } + fadeIn(tween(BubuMotionTokens.STATE_MS))) togetherWith
                (slideOutVertically(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)) { h -> if (up) -h else h } + fadeOut(tween(BubuMotionTokens.STATE_MS))) using SizeTransform(clip = true)
        }
    }

    /** Card / banner arrival (offer card, incoming request, notice): reference `enter` — opacity 0→1, translateY 14 dp→0, 420 ms, delay 50+60·i. */
    fun cardEnter(index: Int = 0, density: androidx.compose.ui.unit.Density? = null): EnterTransition = if (reduced) EnterTransition.None else {
        val d = BubuMotionTokens.staggerDelay(index)
        val dy = ((density?.density ?: 2.75f) * dz.kherja.app.ui.glass.BubuMotionSpec.EnterFromTranslateY).toInt()
        fadeIn(tween(BubuMotionTokens.ENTER_MS, d, BubuMotionTokens.Enter)) + slideInVertically(tween(BubuMotionTokens.ENTER_MS, d, BubuMotionTokens.Enter)) { dy }
    }

    /** Reference `sheetUp` (bottom sheets, map sheets): 440 ms, delay 120, from translateY 28 dp. */
    fun sheetEnter(density: androidx.compose.ui.unit.Density? = null): EnterTransition = if (reduced) EnterTransition.None else {
        val dy = ((density?.density ?: 2.75f) * dz.kherja.app.ui.glass.BubuMotionSpec.SheetUpFromTranslateY).toInt()
        fadeIn(tween(BubuMotionTokens.SHEET_MS, BubuMotionTokens.SHEET_DELAY_MS, BubuMotionTokens.Sheet)) + slideInVertically(spring(dampingRatio = 0.72f, stiffness = 170f, visibilityThreshold = IntOffset(1, 1))) { dy * 4 }
    }
    fun sheetExit(): ExitTransition = if (reduced) ExitTransition.None else
        fadeOut(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)) + slideOutVertically(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)) { it / 4 }

    /** App language is RTL (Arabic): horizontal motion mirrors so "forward" always travels with the reading direction. */
    private fun dir(): Int = if (androidx.core.text.TextUtilsCompat.getLayoutDirectionFromLocale(java.util.Locale.getDefault()) == androidx.core.view.ViewCompat.LAYOUT_DIRECTION_RTL) -1 else 1

    /** Shared-axis page enter (NavHost enter / popEnter): reference `pageIn` (fade + scale .992 -> 1, 360 ms) plus a small x-axis travel (w/20) in the reading direction. Starts once the old page is half gone. */
    fun pageEnter(): EnterTransition = if (reduced) EnterTransition.None else {
        val d = dir()
        fadeIn(tween(BubuMotionTokens.PAGE_IN_MS, BubuMotionTokens.SURFACE_OUT_MS / 2, BubuMotionTokens.PageIn)) +
            scaleIn(tween(BubuMotionTokens.PAGE_IN_MS, BubuMotionTokens.SURFACE_OUT_MS / 2, BubuMotionTokens.PageIn), initialScale = dz.kherja.app.ui.glass.BubuMotionSpec.PageInFromScale) +
            slideInHorizontally(tween(BubuMotionTokens.PAGE_IN_MS, BubuMotionTokens.SURFACE_OUT_MS / 2, BubuMotionTokens.PageIn)) { w -> d * w / 20 }
    }
    /** Leaving page: surface-exit fade (180 ms) + a short drift against the travel direction (w/40); finishes before the new page is half in. */
    fun pageExit(): ExitTransition = if (reduced) ExitTransition.None else {
        val d = dir()
        // prototype `.scr.out`: the old screen recedes (scale .96) while it fades
        fadeOut(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)) +
            androidx.compose.animation.scaleOut(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut), targetScale = 0.96f) +
            slideOutHorizontally(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)) { w -> -d * w / 40 }
    }

    /** Collapse of a card that closed (e.g. "closed — passenger chose another driver"). */
    fun collapseExit(): ExitTransition = if (reduced) ExitTransition.None else
        fadeOut(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)) + shrinkVertically(tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut))
    fun expandEnter(): EnterTransition = if (reduced) EnterTransition.None else
        fadeIn(tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn)) + expandVertically(tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn))

    /** List placement for LazyColumn `Modifier.animateItem(...)`; null = no animation. */
    fun placementSpec(): FiniteAnimationSpec<IntOffset>? = if (reduced) null else tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn)
    fun fadeInSpec(): FiniteAnimationSpec<Float>? = if (reduced) null else tween(BubuMotionTokens.SURFACE_IN_MS, easing = BubuMotionTokens.SurfaceIn)
    fun fadeOutSpec(): FiniteAnimationSpec<Float>? = if (reduced) null else tween(BubuMotionTokens.SURFACE_OUT_MS, easing = BubuMotionTokens.SurfaceOut)

    companion object {
        val Full = BubuMotionSpecs(false)
        val Reduced = BubuMotionSpecs(true)
    }
}

/** The specs for the current composition (respects Reduce Motion). */
@Composable
@ReadOnlyComposable
fun bubuMotion(): BubuMotionSpecs = if (LocalReduceMotion.current) BubuMotionSpecs.Reduced else BubuMotionSpecs.Full

/** Generic float spec helper for one-offs. */
fun <T> AnimationSpec<T>.orSnap(reduced: Boolean): AnimationSpec<T> = if (reduced) snap() else this
