package dz.kherja.app.glass

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection as ResDirection
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/**
 * Regression shots for the Home overlap (open-request banner vs sheet), the Profile sign-out row hidden behind the floating nav,
 * the clipped "Mes courses" tab label, and the nearby-drivers pill (3 / 7 / 12). Every shot draws the REAL nav pill under the content.
 */
internal abstract class HomeOverlapShots(private val tag: String, private val places: Pair<String, String>, private val dest: String, private val name: String) {
    abstract val paparazzi: Paparazzi

    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot("${tag}_$name") {
        BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } }
    }

    @Composable private fun androidx.compose.foundation.layout.BoxScope.Nav(selected: String) {
        val items = listOf(
            BubuNavItem("home", stringResource(R.string.glass_nav_home), "home"), BubuNavItem("trips", stringResource(R.string.glass_nav_trips), "directions_car"),
            BubuNavItem("wallet", stringResource(R.string.gd_wallet_title), "account_balance_wallet"), BubuNavItem("profile", stringResource(R.string.glass_nav_profile), "person"),
        )
        BubuBottomBar(items, selected, {}, Modifier.align(Alignment.BottomCenter))
    }

    private fun home(state: PassengerHomeState): @Composable () -> Unit = { Box(Modifier.fillMaxSize()) { PassengerHomeContent(state, PassengerHomeActions()); Nav("home") } }
    private val saved get() = listOf(QuickPlaceUi("a", places.first, "home"), QuickPlaceUi("b", places.second, "work"))

    @Test fun home_order() = snap("home_order", home(PassengerHomeState("", name, 2, quickPlaces = saved, nearbyDrivers = 7)))
    @Test fun home_order_no_places_moto() = snap("home_order_moto", home(PassengerHomeState("", name, 0, selectedVehicle = VehicleType.MOTORCYCLE, nearbyDrivers = 3)))
    @Test fun home_open_request() = snap("home_open_request", home(PassengerHomeState("", name, 2, quickPlaces = saved, activeRide = ActiveRideUi(dest, true), nearbyDrivers = 7)))
    @Test fun home_ride_on_its_way() = snap("home_on_its_way", home(PassengerHomeState("", name, 0, activeRide = ActiveRideUi(dest, false))))
    @Test fun nearby_3() = snap("nearby_3", home(PassengerHomeState("", name, 0, nearbyDrivers = 3)))
    @Test fun nearby_12() = snap("nearby_12", home(PassengerHomeState("", name, 0, quickPlaces = saved, nearbyDrivers = 12)))
    @Test fun nearby_hidden_zero() = snap("nearby_zero_hidden", home(PassengerHomeState("", name, 0, nearbyDrivers = 0)))

    @Test fun profile_bottom() = snap("profile_bottom") {
        Box(Modifier.fillMaxSize()) {
            ProfileContent(ProfileUiState(name, "+213555010003", unread = 1), ProfileActions(onEmergencyContacts = {}), scrollState = ScrollState(Int.MAX_VALUE))
            Nav("profile")
        }
    }
}

private const val CFG_THEME = "android:Theme.Material.Light.NoActionBar"
internal class HomeOverlapEn : HomeOverlapShots("en", "Home (Residence Les Jasmins, Hydra)" to "Work (Business Park, Bab Ezzouar)", "Open the ride to Houari Boumediene Airport, Terminal 1, Algiers", "Tester Passenger F") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = CFG_THEME)
}
internal class HomeOverlapFr : HomeOverlapShots("fr", "Home (Résidence Les Jasmins, Hydra)" to "Work (Business Park, Bab Ezzouar)", "Aéroport Houari Boumediene, Terminal 1, Alger", "Tester Passenger F") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = CFG_THEME)
}
internal class HomeOverlapAr : HomeOverlapShots("ar", "المنزل (إقامة الياسمين، حيدرة، الجزائر)" to "العمل (المنطقة التجارية، باب الزوار)", "مطار هواري بومدين الدولي، المحطة الأولى، الجزائر", "أمين بوضياف") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = ResDirection.RTL), theme = CFG_THEME)
}
internal class HomeOverlapFrLarge : HomeOverlapShots("fr_x13", "Home (Résidence Les Jasmins, Hydra)" to "Work (Business Park, Bab Ezzouar)", "Aéroport Houari Boumediene, Terminal 1, Alger", "Tester Passenger F") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr", fontScale = 1.3f), theme = CFG_THEME)
}
