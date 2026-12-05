package dz.kherja.app.splash

import androidx.compose.animation.core.LinearEasing
import dz.kherja.app.ui.screens.shared.SplashTimeline as T
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Splash beats: first launch ≈ 2.2 s, returning ≈ 0.8 s, Reduce Motion = one short still, skippable early, hand-off last. */
class SplashTimelineTest {
    @Test fun durations() {
        assertEquals(2200L, T.totalMs(firstLaunch = true, reduced = false))
        assertEquals(800L, T.totalMs(firstLaunch = false, reduced = false))
        assertTrue(T.totalMs(true, reduced = true) <= 800L)
        assertTrue(T.totalMs(false, reduced = true) <= 800L)
    }

    @Test fun handOffWipeEndsExactlyWhenTheSplashEnds() {
        assertEquals(T.FIRST_MS, T.WIPE_START + T.WIPE_MS)
        assertEquals(T.RETURNING_MS, T.RET_WIPE_START + T.RET_WIPE_MS)
    }

    @Test fun beatsAreInStoryOrder() {
        assertTrue(T.DROPLET_START >= T.RIPPLE_START)
        assertTrue(T.WORDMARK_START > T.RISE_START)
        assertTrue(T.TAGLINE_START > T.WORDMARK_START)
        assertTrue(T.ROUTE_START >= T.WORDMARK_START)
        assertTrue(T.TRAVEL_START >= T.ROUTE_START)
        assertTrue("vehicle arrives before the wash starts", T.TRAVEL_START + T.TRAVEL_MS <= T.WIPE_START)
        assertTrue("the last ripple finishes around the hand-off", T.RIPPLE_START + (T.RIPPLES - 1) * T.RIPPLE_STAGGER + T.RIPPLE_MS <= T.FIRST_MS + 100)
    }

    @Test fun skipButtonAppearsWellBeforeTheEnd() {
        assertTrue(T.SKIP_VISIBLE_MS < T.FIRST_MS / 2)
    }

    @Test fun reducedFramesAreSettled() {
        // nothing in flight at the still frames: no wash, droplets over, route + vehicle arrived (first launch)
        assertTrue(T.REDUCED_FIRST_FRAME >= T.TRAVEL_START + T.TRAVEL_MS)
        assertTrue(T.REDUCED_FIRST_FRAME >= T.DROPLET_START + T.DROPLET_MS)
        assertTrue(T.REDUCED_FIRST_FRAME < T.WIPE_START + T.WIPE_MS)
    }

    @Test fun progressClampsAndEases() {
        assertEquals(0f, T.p(0, 100, 200, LinearEasing), 0f)
        assertEquals(0.5f, T.p(200, 100, 200, LinearEasing), 1e-6f)
        assertEquals(1f, T.p(999, 100, 200, LinearEasing), 0f)
    }

    @Test fun vehicleWeightsAreACrossFadeCarScooterParcel() {
        for (i in 0..100) {
            val (c, s, p) = T.vehicleWeights(i / 100f)
            assertEquals(1f, c + s + p, 1e-5f)
            assertTrue(c >= 0f && s >= -1e-6f && p >= 0f)
        }
        assertEquals(1f, T.vehicleWeights(0f).first, 0f)
        assertEquals(1f, T.vehicleWeights(0.5f).second, 1e-6f)
        assertEquals(1f, T.vehicleWeights(1f).third, 0f)
    }
}
