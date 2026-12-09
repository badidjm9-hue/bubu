package dz.kherja.app.splash

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.shared.BubuSplash
import org.junit.Rule
import org.junit.Test

/** The Night Blue opening at its final frame (the frame the ring wipe starts from). */
class BubuSplashScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar")
    @Test fun splash_final() { paparazzi.snapshot { BubuTheme { BubuSplash(onFinished = {}, reduced = true) } } }
}
