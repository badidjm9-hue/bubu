package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import dz.kherja.app.ui.screens.driver.glass.DriverRequestActions
import dz.kherja.app.ui.screens.driver.glass.DriverRequestContent
import dz.kherja.app.ui.screens.driver.glass.DriverRequestUi
import dz.kherja.app.ui.screens.passenger.glass.ProfileActions
import dz.kherja.app.ui.screens.passenger.glass.ProfileContent
import dz.kherja.app.ui.screens.passenger.glass.ProfileUiState
import dz.kherja.app.ui.screens.passenger.glass.SettingsActions
import dz.kherja.app.ui.screens.passenger.glass.SettingsContent
import dz.kherja.app.ui.screens.passenger.glass.SettingsUiState
import androidx.compose.foundation.background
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
    fun pop_passenger_home() {
        BubuThemeMode.night = false; BubuThemeMode.pop = true
        try {
            paparazzi.snapshot {
                BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) {
                    Box(Modifier) {
                        PassengerHomeContent(
                            PassengerHomeState("Good evening", "Amine", unreadNotifications = 2, quickPlaces = listOf(QuickPlaceUi("h", "Home", "home"), QuickPlaceUi("w", "Work", "work"))),
                            PassengerHomeActions(), bottomInset = 96.dp
                        )
                        BubuBottomBar(passengerNav, "home", {}, Modifier.align(Alignment.BottomCenter))
                    }
                } }
            }
        } finally { BubuThemeMode.pop = false }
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

    @Test
    fun night_driver_offer() {
        paparazzi.snapshot {
            BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) {
                DriverRequestContent(DriverRequestUi(id = "r1", distanceKm = 7.8, durationMin = 22, from = "Bab Ezzouar, Rue 11", to = "Hussein Dey, Rue 27", fromHint = "1.2 km", partyName = "Amine M.", partyRating = "4.9", priceDzd = 450.0, secondsLeft = 12, womenOnly = true, pickupEtaMin = 4, canCounter = true), DriverRequestActions())
            } }
        }
    }

    @Test
    fun night_profile() {
        paparazzi.snapshot {
            BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) {
                Box(Modifier) {
                    ProfileContent(ProfileUiState("Amine M.", "+213 555 010 001", rating = 4.9, ratingsCount = 12), ProfileActions())
                    BubuBottomBar(passengerNav, "profile", {}, Modifier.align(Alignment.BottomCenter))
                }
            } }
        }
    }

    @Test
    fun night_settings() {
        paparazzi.snapshot {
            BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) {
                SettingsContent(SettingsUiState("English", true, true, true, true, true, true, "1.1.0", themeKey = "night"), SettingsActions())
            } }
        }
    }

    private fun pop(content: @androidx.compose.runtime.Composable () -> Unit) {
        BubuThemeMode.night = false; BubuThemeMode.pop = true
        try { paparazzi.snapshot { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } } } finally { BubuThemeMode.pop = false }
    }

    @Test fun pop_login() = pop { LoginContent(LoginUiState(phone = "555123456"), LoginActions()) }
    @Test fun pop_driver_offer() = pop { DriverRequestContent(DriverRequestUi(id = "r1", distanceKm = 7.8, durationMin = 22, from = "Bab Ezzouar, Rue 11", to = "Hussein Dey, Rue 27", fromHint = "1.2 km", partyName = "Amine M.", partyRating = "4.9", priceDzd = 450.0, secondsLeft = 12, womenOnly = true, pickupEtaMin = 4, canCounter = true), DriverRequestActions()) }
    @Test fun pop_profile() = pop { Box(Modifier) { ProfileContent(ProfileUiState("Amine M.", "+213 555 010 001", rating = 4.9, ratingsCount = 12), ProfileActions()); BubuBottomBar(passengerNav, "profile", {}, Modifier.align(Alignment.BottomCenter)) } }
    @Test fun pop_driver_dashboard() = pop { DriverDashboardContent(DriverDashboardState(name = "Karim", rating = 4.9, verified = true, todayDzd = 3450.0, weekDzd = 18450.0, ridesToday = 7, commissionWeekDzd = 1240.0, online = true), DriverDashboardActions()) }

    @Test fun pop_bot_moods() = pop { androidx.compose.foundation.layout.Row(Modifier.background(androidx.compose.ui.graphics.Color(0xFFF6F4FF))) {
        dz.kherja.app.ui.glass.BotMood.values().forEach { dz.kherja.app.ui.glass.BubuBot(it, size = 100.dp) } } }
    @Test fun pop_ride_search() = pop { dz.kherja.app.ui.screens.passenger.glass.RideSearchContent(
        dz.kherja.app.ui.screens.passenger.glass.RideSearchUiState(route = dz.kherja.app.ui.screens.passenger.glass.RouteSummary("Bab Ezzouar", "Hussein Dey"), proposedDzd = 450.0),
        dz.kherja.app.ui.screens.passenger.glass.RideSearchActions()) }
    @Test fun pop_ride_completed() = pop { dz.kherja.app.ui.screens.passenger.glass.RideCompletedContent(
        dz.kherja.app.ui.screens.passenger.glass.ActiveTripUiState(phase = dz.kherja.app.ui.screens.passenger.glass.TripPhase.COMPLETED, driver = null, pickup = "Bab Ezzouar", dropoff = "Hussein Dey", fareDzd = 450.0, paymentConfirmed = true, distanceKm = 7.8, durationMin = 22),
        dz.kherja.app.ui.screens.passenger.glass.ActiveTripActions()) }
    @Test fun pop_splash() = pop { dz.kherja.app.ui.screens.shared.BubuPopSplash(onFinished = {}, reduced = true) }
    @Test fun pop_language() = pop { dz.kherja.app.ui.screens.shared.BubuLanguageChooser(dz.kherja.app.data.model.Language.ARABIC, {}, {}) }
}
