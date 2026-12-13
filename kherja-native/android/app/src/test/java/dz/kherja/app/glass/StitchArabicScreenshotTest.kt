package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.glass.PassengerSamples as S
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/** Arabic / RTL renders (locale ar, layout direction RTL): home, fare proposal, offers, tracking, profile, login. */
class StitchArabicScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = LayoutDirection.RTL), theme = "android:Theme.Material.Light.NoActionBar")
    private fun snap(name: String, content: @androidx.compose.runtime.Composable () -> Unit) = paparazzi.snapshot(name) { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl) { androidx.compose.runtime.CompositionLocalProvider(dz.kherja.app.ui.screens.passenger.glass.LocalEnterFrame provides 2_000L) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } } } }
    private val nav = listOf(BubuNavItem("home", "الرئيسية", "home"), BubuNavItem("trips", "رحلاتي", "directions_car"), BubuNavItem("deliveries", "التوصيلات", "local_shipping"), BubuNavItem("profile", "حسابي", "person"))
    private val route = RouteSummary("حيدرة، الجزائر", "البريد المركزي، وسط الجزائر", 5.4, 11)

    @Test
    fun arabic() {
        snap("ar_p13_home") { Box(Modifier) { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { PassengerHomeContent(PassengerHomeState("صباح الخير،", "أمين بوضياف", 2), PassengerHomeActions()) }; BubuBottomBar(nav, "home", {}, Modifier.align(Alignment.BottomCenter)) } }
        snap("ar_p22_offers") {
            RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = listOf(
                OfferItem("a", 950.0, true, "ياسين بن علي", 4.9, "رينو كليو", "driver", "pending", 84),
                OfferItem("b", 900.0, true, "كريم حداد", 4.7, "داسيا لوغان", "passenger", "pending", 60),
            )), RideSearchActions())
        }
        snap("ar_p25_tracking") { ActiveTripContent(ActiveTripUiState(TripPhase.APPROACHING, S.driver, "حيدرة", "البريد المركزي", 3, 950.0, 0.4f), ActiveTripActions()) }
        snap("ar_p28_completed") { ActiveTripContent(ActiveTripUiState(TripPhase.COMPLETED, S.driver, "حيدرة", "البريد المركزي", null, 950.0, 1f, paymentConfirmed = true, distanceKm = 5.4, durationMin = 12), ActiveTripActions()) }
        snap("ar_p58_profile") { Box(Modifier) { ProfileContent(ProfileUiState("أمين بوضياف", "+213 555 123 456", 4.9, 12, 2), ProfileActions()); BubuBottomBar(nav, "profile", {}, Modifier.align(Alignment.BottomCenter)) } }
        snap("ar_p08_login") { LoginContent(LoginUiState(), LoginActions()) }
    }
}
