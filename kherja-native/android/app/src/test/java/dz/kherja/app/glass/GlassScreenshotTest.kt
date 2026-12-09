package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.PassengerHomeActions
import dz.kherja.app.ui.screens.passenger.glass.PassengerHomeContent
import dz.kherja.app.ui.screens.passenger.glass.PassengerHomeState
import org.junit.Rule
import org.junit.Test

/** Glass-design screens, rendered on the JVM (no emulator). Output: app/src/test/snapshots/images. */
class GlassScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    private val passengerNav = listOf(
        BubuNavItem("home", "Home", "home"), BubuNavItem("trips", "My Trips", "trips"),
        BubuNavItem("deliveries", "Deliveries", "delivery"), BubuNavItem("profile", "Profile", "profile"),
    )

    @Test
    fun p13_passenger_home() {
        paparazzi.snapshot {
            BubuTheme {
                Box(Modifier) {
                    dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { PassengerHomeContent(PassengerHomeState("Good morning,", "Alex Morgan", unreadNotifications = 2, deliveryPerKmDzd = 90), PassengerHomeActions()) }
                    BubuBottomBar(passengerNav, "home", {}, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}
