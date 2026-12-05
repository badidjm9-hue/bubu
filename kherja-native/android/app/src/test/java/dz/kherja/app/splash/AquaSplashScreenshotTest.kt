package dz.kherja.app.splash

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.motion.ProvideBubuMotion
import dz.kherja.app.ui.screens.shared.BubuAquaSplash
import org.junit.Rule
import org.junit.Test

/**
 * Aqua splash KEY FRAMES (Paparazzi 1.3.5 cannot advance Compose animations, so the splash takes a pinned time in ms and
 * runs the SAME frame math as at runtime). Timeline: see SplashTimeline. These are stills — NOT video, NOT on-device timing.
 */
class AquaSplashScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    private fun snap(name: String, reduced: Boolean = false, rtl: Boolean = false, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) { BubuTheme { ProvideBubuMotion(reduced) { content() } } }
    }

    @Test fun firstLaunchKeyFrames() {
        listOf(0L, 150L, 350L, 500L, 700L, 1000L, 1100L, 1500L, 1650L, 1850L, 2050L, 2200L).forEach { t ->
            snap("splash_first_t$t") { BubuAquaSplash(firstLaunch = true, driverApp = false, frame = t) }
        }
    }

    @Test fun driverApp() {
        snap("splash_driver_t700") { BubuAquaSplash(firstLaunch = true, driverApp = true, frame = 700) }
        snap("splash_driver_t1500") { BubuAquaSplash(firstLaunch = true, driverApp = true, frame = 1500) }
    }

    @Test fun returningLaunch() {
        listOf(0L, 300L, 600L, 800L).forEach { t -> snap("splash_returning_t$t") { BubuAquaSplash(firstLaunch = false, driverApp = false, frame = t) } }
    }

    @Test fun reduceMotionShowsOneStillFrame() {
        snap("splash_reduced_first", reduced = true) { BubuAquaSplash(firstLaunch = true, driverApp = false) }
        snap("splash_reduced_returning", reduced = true) { BubuAquaSplash(firstLaunch = false, driverApp = false) }
    }

    @Test fun arabicMirrorsTheRoute() {
        snap("splash_ar_rtl_t1100", rtl = true) { BubuAquaSplash(firstLaunch = true, driverApp = false, frame = 1100) }
        snap("splash_ar_rtl_t1500", rtl = true) { BubuAquaSplash(firstLaunch = true, driverApp = false, frame = 1500) }
    }
}

/** Large text: the splash copy must not collide with the route at fontScale 1.3. */
class AquaSplashLargeTextScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = "android:Theme.Material.Light.NoActionBar")

    @Test fun fontScale13() {
        paparazzi.snapshot("splash_font13_t1500") { BubuTheme { BubuAquaSplash(firstLaunch = true, driverApp = false, frame = 1500) } }
    }
}
