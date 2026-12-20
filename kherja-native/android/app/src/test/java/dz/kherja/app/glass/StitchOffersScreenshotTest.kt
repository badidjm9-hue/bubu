package dz.kherja.app.glass

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/** Multi-driver offer list states, on a tall device so every card is visible. */
class StitchOffersScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3000), theme = "android:Theme.Material.Light.NoActionBar")
    private fun snap(name: String, content: @androidx.compose.runtime.Composable () -> Unit) = paparazzi.snapshot(name) { androidx.compose.runtime.CompositionLocalProvider(dz.kherja.app.ui.screens.passenger.glass.LocalEnterFrame provides 2_000L) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } } }

    @Test
    fun offers() {
        val route = RouteSummary("Hay Hydra, Algiers", "Grande Poste, Alger Centre", 5.4, 11)
        fun o(id: String, name: String, price: Double, rating: Double, veh: String, actor: String = "driver", status: String = "pending", exp: Int? = 84) =
            OfferItem(id, price, actor == "passenger" || price != 850.0, name, rating, veh, actor, status, exp)
        val one = listOf(o("a", "Yassine Benali", 950.0, 4.9, "Renault Clio"))
        val three = listOf(
            o("a", "Yassine Benali", 950.0, 4.9, "Renault Clio"),
            o("b", "Karim Haddad", 900.0, 4.7, "Dacia Logan", actor = "passenger"),
            o("c", "Samir Messaoud", 850.0, 4.8, "Toyota Yaris", status = "pending", exp = 31),
            o("d", "Nabil Cherif", 1000.0, 4.5, "Hyundai i10", status = "expired", exp = null),
        )
        snap("s_p22_offers_one") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = one), RideSearchActions()) }
        snap("s_p22_offers_three") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = three), RideSearchActions()) }
        snap("s_p22_offers_closed_other") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = three.map { if (it.id == "c") it.copy(status = "accepted", expiresInSeconds = null) else it.copy(status = "closed_other", expiresInSeconds = null) }), RideSearchActions()) }
        snap("s_p22_counter_sheet") { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { CounterSheetBody(three[0], RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 850.0, offers = three, counterFor = three[0], counterDzd = 900.0), RideSearchActions()) } }
        snap("s_p21_searching") { RideSearchContent(RideSearchUiState(SearchPhase.SEARCHING, route, proposedDzd = 850.0), RideSearchActions()) }
    }
}
