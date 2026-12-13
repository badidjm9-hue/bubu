package dz.kherja.app.v2

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import dz.kherja.app.ui.glass.BubuMotionSpec
import dz.kherja.app.ui.glass.motion.BubuMotionSpecs
import dz.kherja.app.ui.glass.motion.BubuMotionTokens
import dz.kherja.app.ui.glass.motion.MarkerInterpolator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Motion system: tokens = generated BubuMotionSpec (no hand-typed numbers), Reduce Motion = no motion, marker rule. */
class MotionSpecTest {
    @Test fun tokensComeFromGeneratedSpec() {
        assertEquals(BubuMotionSpec.StateDurationMs.toInt(), BubuMotionTokens.STATE_MS)
        assertEquals(BubuMotionSpec.SurfaceEnterDurationMs.toInt(), BubuMotionTokens.SURFACE_IN_MS)
        assertEquals(BubuMotionSpec.SurfaceExitDurationMs.toInt(), BubuMotionTokens.SURFACE_OUT_MS)
        assertEquals(BubuMotionSpec.PageInDurationMs.toInt(), BubuMotionTokens.PAGE_IN_MS)
        assertEquals(BubuMotionSpec.EnterDurationMs.toInt(), BubuMotionTokens.ENTER_MS)
        assertEquals(BubuMotionSpec.PressDurationMs.toInt(), BubuMotionTokens.PRESS_MS)
        assertEquals(BubuMotionSpec.PressScale, BubuMotionTokens.PRESS_SCALE)
        assertEquals(BubuMotionSpec.RippleDurationMs.toInt(), BubuMotionTokens.RIPPLE_MS)
        assertSame(BubuMotionSpec.PressEasing, BubuMotionTokens.Press)
        assertSame(BubuMotionSpec.PageInEasing, BubuMotionTokens.PageIn)
    }

    @Test fun staggerIsFiftyPlusSeventyPerItemCapped() {
        assertEquals(50, BubuMotionTokens.staggerDelay(0))
        assertEquals(120, BubuMotionTokens.staggerDelay(1))
        assertEquals(330, BubuMotionTokens.staggerDelay(4))
        assertEquals(BubuMotionTokens.staggerDelay(BubuMotionTokens.STAGGER_MAX_ITEMS), BubuMotionTokens.staggerDelay(40))
    }

    @Test fun fullSpecsUseTokens() {
        val s = BubuMotionSpecs.Full.state<Float>() as TweenSpec
        assertEquals(BubuMotionTokens.STATE_MS, s.durationMillis)
        val p = BubuMotionSpecs.Full.pressDown<Float>() as TweenSpec
        assertEquals(BubuMotionTokens.PRESS_MS, p.durationMillis)
        assertSame(BubuMotionTokens.Press, p.easing)
    }

    @Test fun reduceMotionDisablesEverything() {
        val r = BubuMotionSpecs.Reduced
        assertTrue(r.state<Float>() is SnapSpec); assertTrue(r.surfaceIn<Float>() is SnapSpec); assertTrue(r.surfaceOut<Float>() is SnapSpec)
        assertTrue(r.pressDown<Float>() is SnapSpec); assertTrue(r.ripple<Float>() is SnapSpec); assertTrue(r.indicatorSpring<Float>() is SnapSpec)
        assertTrue(r.counter<Float>() is SnapSpec)
        assertSame(EnterTransition.None, r.pageEnter()); assertSame(ExitTransition.None, r.pageExit())
        assertSame(EnterTransition.None, r.cardEnter(3)); assertSame(ExitTransition.None, r.collapseExit())
        assertNull(r.placementSpec()); assertNull(r.fadeInSpec()); assertNull(r.fadeOutSpec())
    }

    @Test fun markerInterpolatesOnlyBetweenRealFixes() {
        val m = MarkerInterpolator(maxGlideMs = 4_000)
        assertNull(m.positionAt(0, 0))
        m.push(MarkerInterpolator.Fix(36.0, 3.0, 1_000))
        assertEquals(36.0, m.positionAt(5_000, 1_000)!!.lat, 1e-9) // first fix: no motion
        m.push(MarkerInterpolator.Fix(36.1, 3.2, 3_000)) // fixes 2 s apart → 2 s glide
        val half = m.positionAt(10_000 + 1_000, 10_000)!!
        assertEquals(36.05, half.lat, 1e-9); assertEquals(3.1, half.lng, 1e-9)
        val end = m.positionAt(10_000 + 9_999, 10_000)!!
        assertEquals(36.1, end.lat, 1e-9) // clamps at the newest fix: never extrapolates
        m.push(MarkerInterpolator.Fix(40.0, 9.0, 2_000)) // older fix ignored
        assertEquals(36.1, m.to!!.lat, 1e-9)
    }
}
