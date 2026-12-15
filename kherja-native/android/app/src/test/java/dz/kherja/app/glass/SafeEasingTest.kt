package dz.kherja.app.glass

import dz.kherja.app.ui.glass.safeBezier
import org.junit.Test
import org.junit.Assert.assertEquals

class SafeEasingTest {
    // The curve and the exact fraction from the crash report seen on a phone.
    @Test fun overshootCurveNeverThrowsNearTheEnd() {
        val pop = safeBezier(0.34f, 1.56f, 0.64f, 1f)
        for (f in floatArrayOf(0.99999994f, 0.9999999f, 0.99999f, 1f, 0f, 0.5f)) pop.transform(f)
        assertEquals(1f, pop.transform(1f))
        assertEquals(0f, pop.transform(0f))
    }

    @Test fun everyEasingUsedByTheAppSurvivesAFineSweep() {
        val curves = listOf(
            safeBezier(0.34f, 1.56f, 0.64f, 1f), safeBezier(0.3f, 1.45f, 0.5f, 1f), safeBezier(0.22f, 1.2f, 0.36f, 1f),
            safeBezier(0.2f, 0.9f, 0.3f, 1.2f), safeBezier(0.2f, 0.8f, 0.3f, 1.15f), safeBezier(0.2f, 0.8f, 0.2f, 1f),
            safeBezier(0.16f, 1f, 0.3f, 1f), safeBezier(0.5f, 0f, 0.75f, 0f), safeBezier(0.4f, 0f, 1f, 1f),
        )
        for (c in curves) {
            var f = 0f
            while (f <= 1f) { c.transform(f); f += 1f / 20000f }
            c.transform(Math.nextDown(1f))
        }
    }
}
