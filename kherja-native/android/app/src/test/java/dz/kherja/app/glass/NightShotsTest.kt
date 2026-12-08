package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuThemeMode
import dz.kherja.app.ui.screens.passenger.glass.PassengerHomeActions
import dz.kherja.app.ui.screens.passenger.glass.PassengerHomeContent
import dz.kherja.app.ui.screens.passenger.glass.PassengerHomeState
import dz.kherja.app.ui.screens.passenger.glass.QuickPlaceUi
import dz.kherja.app.ui.screens.passenger.glass.LoginActions
import dz.kherja.app.ui.screens.passenger.glass.LoginContent
import dz.kherja.app.ui.screens.passenger.glass.LoginUiState
import dz.kherja.app.ui.screens.passenger.glass.OtpActions
import dz.kherja.app.ui.screens.passenger.glass.OtpContent
import dz.kherja.app.ui.screens.passenger.glass.OtpUiState
import dz.kherja.app.ui.screens.driver.glass.DriverDashboardActions
import dz.kherja.app.ui.screens.driver.glass.DriverDashboardContent
import dz.kherja.app.ui.screens.driver.glass.DriverDashboardState
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.unit.dp

/** Night-theme screens, rendered on the JVM (no emulator) to compare with the Stitch "BUBU Night Green" frames. */
class NightShotsTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.NoActionBar")

    private val passengerNav = listOf(
        BubuNavItem("home", "Home", "home"), BubuNavItem("trips", "My Trips", "directions_car"),
        BubuNavItem("deliveries", "Deliveries", "local_shipping"), BubuNavItem("profile", "Profile", "person"),
    )

    @Before fun night() { BubuThemeMode.night = true }
    @After fun aqua() { BubuThemeMode.night = false }

    @Test
    fun night_passenger_home() {
        paparazzi.snapshot {
            BubuTheme {
                Box(Modifier) {
                    PassengerHomeContent(
                        PassengerHomeState("Good evening", "Amine", unreadNotifications = 2, quickPlaces = listOf(QuickPlaceUi("h", "Home", "home"), QuickPlaceUi("w", "Work", "work"))),
                        PassengerHomeActions(), bottomInset = 96.dp
                    )
                    BubuBottomBar(passengerNav, "home", {}, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }

    @Test
    fun night_login() { paparazzi.snapshot { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { LoginContent(LoginUiState(phone = "555123456"), LoginActions()) } } } }

    @Test
    fun night_otp() { paparazzi.snapshot { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { OtpContent(OtpUiState("0555010003", code = "1234", resendSeconds = 23), OtpActions()) } } } }

    @Test
    fun night_driver_dashboard() {
        paparazzi.snapshot {
            BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) {
                DriverDashboardContent(DriverDashboardState(name = "Karim", rating = 4.9, verified = true, todayDzd = 3450.0, weekDzd = 18450.0, ridesToday = 7, commissionWeekDzd = 1240.0, online = true), DriverDashboardActions())
            } }
        }
    }
}
