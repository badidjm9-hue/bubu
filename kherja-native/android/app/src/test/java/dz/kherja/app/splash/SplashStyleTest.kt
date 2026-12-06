package dz.kherja.app.splash

import dz.kherja.app.ui.screens.shared.SplashChoice
import dz.kherja.app.ui.screens.shared.SplashPlan
import dz.kherja.app.ui.screens.shared.SplashStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class SplashStyleTest {
    @Test fun missingOrUnknownPreferenceIsAqua() {
        assertEquals(SplashStyle.AQUA, SplashStyle.fromKey(null))
        assertEquals(SplashStyle.AQUA, SplashStyle.fromKey(""))
        assertEquals(SplashStyle.AQUA, SplashStyle.fromKey("garbage"))
    }

    @Test fun preferenceKeysRoundTrip() {
        for (s in SplashStyle.entries) assertEquals(s, SplashStyle.fromKey(s.key))
        assertEquals("classic", SplashStyle.CLASSIC.key)
    }

    @Test fun aquaIsTheDefaultPlan() {
        assertEquals(SplashPlan.Aqua, SplashChoice.plan(SplashStyle.AQUA, false, true, true, false))
    }

    @Test fun classicPlaysWithSoundWhenAllowed() {
        assertEquals(SplashPlan.Classic(true), SplashChoice.plan(SplashStyle.CLASSIC, false, true, true, false))
    }

    @Test fun soundOffOrDeviceSilentKeepsTheVideoButMutesTheHorn() {
        assertEquals(SplashPlan.Classic(false), SplashChoice.plan(SplashStyle.CLASSIC, false, true, false, false))
        assertEquals(SplashPlan.Classic(false), SplashChoice.plan(SplashStyle.CLASSIC, false, true, true, true))
    }

    @Test fun reducedMotionOrMissingVideoFallsBackToAqua() {
        assertEquals(SplashPlan.Aqua, SplashChoice.plan(SplashStyle.CLASSIC, true, true, true, false))
        assertEquals(SplashPlan.Aqua, SplashChoice.plan(SplashStyle.CLASSIC, false, false, true, false))
    }
}
