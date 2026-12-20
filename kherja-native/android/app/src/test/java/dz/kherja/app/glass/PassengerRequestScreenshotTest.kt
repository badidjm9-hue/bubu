package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection as ResDirection
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuNavItem
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/** Sample text per language (tests only). */
internal class Txt(
    val greeting: String, val name: String, val pickup: String, val dest: String, val home: String, val work: String, val recent: String,
    val driverA: String, val carA: String, val driverB: String, val carB: String, val typed: String, val result: String, val resultAddr: String,
    val recipient: String, val bar: List<BubuNavItem>,
)

internal val EN = Txt("Good morning,", "Amine Boudiaf", "Hay Hydra, Algiers", "Grande Poste, Algiers", "Home", "Work", "Aéroport Houari Boumediene", "Yassine Benali", "Renault Clio", "Karim Haddad", "Dacia Logan",
    "grande po", "Grande Poste", "Rue Larbi Ben M'hidi, Alger", "Samira Haddad",
    listOf(BubuNavItem("home", "Home", "home"), BubuNavItem("trips", "My Trips", "s_trips"), BubuNavItem("deliveries", "Deliveries", "local_shipping"), BubuNavItem("profile", "Profile", "person")))
internal val AR = Txt("صباح الخير،", "أمين بوضياف", "حيدرة، الجزائر", "البريد المركزي، الجزائر", "المنزل", "العمل", "مطار هواري بومدين", "ياسين بن علي", "رينو كليو", "كريم حداد", "داسيا لوغان",
    "البريد", "البريد المركزي", "شارع العربي بن مهيدي، الجزائر", "سميرة حداد",
    listOf(BubuNavItem("home", "الرئيسية", "home"), BubuNavItem("trips", "رحلاتي", "s_trips"), BubuNavItem("deliveries", "التوصيلات", "local_shipping"), BubuNavItem("profile", "الملف", "person")))
internal val FR = Txt("Bonjour,", "Amine Boudiaf", "Hydra, Alger", "Grande Poste, Alger", "Domicile", "Travail", "Aéroport Houari Boumediene", "Yassine Benali", "Renault Clio", "Karim Haddad", "Dacia Logan",
    "grande po", "Grande Poste", "Rue Larbi Ben M'hidi, Alger", "Samira Haddad",
    listOf(BubuNavItem("home", "Accueil", "home"), BubuNavItem("trips", "Mes courses", "s_trips"), BubuNavItem("deliveries", "Livraisons", "local_shipping"), BubuNavItem("profile", "Profil", "person")))

/** Renders the simplified request flows for one language / font scale. Concrete subclasses below pick EN, AR (RTL), FR and fontScale 1.3. */
internal abstract class PassengerRequestShots(private val t: Txt, private val tag: String) {
    abstract val paparazzi: Paparazzi

    private fun snap(name: String, rtl: Boolean, content: @Composable () -> Unit) = paparazzi.snapshot("${tag}_$name") {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr, dz.kherja.app.ui.screens.passenger.glass.LocalEnterFrame provides 2_000L) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } }
    }
    private val rtl get() = tag.startsWith("ar")
    private val route get() = RouteSummary(t.pickup, t.dest, 3.8, 11)
    private fun field(p: Place? = null) = PlaceFieldController(p)

    @Test fun home() {
        snap("home", rtl) { Box(Modifier) { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { PassengerHomeContent(PassengerHomeState(t.greeting, t.name, 1, quickPlaces = listOf(QuickPlaceUi("a", t.home, "home"), QuickPlaceUi("b", t.work, "work"), QuickPlaceUi("c", t.recent, "history"))), PassengerHomeActions()) }; BubuBottomBar(t.bar, "home", {}, Modifier.align(Alignment.BottomCenter)) } }
        snap("home_open_request", rtl) { Box(Modifier) { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { PassengerHomeContent(PassengerHomeState(t.greeting, t.name, 0, activeRide = ActiveRideUi(t.dest, true)), PassengerHomeActions()) }; BubuBottomBar(t.bar, "home", {}, Modifier.align(Alignment.BottomCenter)) } }
    }

    @Test fun whereTo() {
        val saved = listOf(PlaceItem("s1", t.home, t.pickup, "home"), PlaceItem("s2", t.work, t.dest, "work"))
        val recents = listOf(PlaceItem("r1", t.recent, t.dest, "history"))
        snap("whereto_gps", rtl) { WhereToContent(WhereToUiState(pickupMode = PickupMode.GPS, pickupText = t.pickup, saved = saved, recents = recents, canPickOnMap = true), WhereToActions()) }
        snap("whereto_locating", rtl) { WhereToContent(WhereToUiState(pickupMode = PickupMode.LOCATING, loadingSaved = true), WhereToActions()) }
        snap("whereto_typing", rtl) { WhereToContent(WhereToUiState(query = t.typed, pickupMode = PickupMode.GPS, pickupText = t.pickup, results = listOf(PlaceItem("q_0", t.result, t.resultAddr, "location_on"))), WhereToActions()) }
        snap("whereto_offline_no_location", rtl) { WhereToContent(WhereToUiState(query = t.typed, pickupMode = PickupMode.NEEDS_PERMISSION, offline = true, noResults = true), WhereToActions()) }
        snap("whereto_pickup", rtl) { WhereToContent(WhereToUiState(kind = LocationKind.PICKUP, pickupMode = PickupMode.GPS, saved = saved, recents = recents), WhereToActions()) }
    }

    @Test fun confirm() {
        val both = listOf(VehicleOption(VehicleType.CAR, 401.0, 4), VehicleOption(VehicleType.MOTORCYCLE, 301.0, 3))
        snap("confirm", rtl) { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.CAR, 401.0, pickupIsGps = true), RideConfirmActions()) }
        snap("confirm_own_price", rtl) { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.MOTORCYCLE, 270.0, pickupIsGps = true), RideConfirmActions()) }
        snap("confirm_loading", rtl) { RideConfirmContent(RideConfirmUiState(route, loading = true, pickupIsGps = true), RideConfirmActions()) }
        snap("confirm_offline", rtl) { RideConfirmContent(RideConfirmUiState(route, error = true, offline = true, pickupIsGps = true), RideConfirmActions()) }
        snap("confirm_unknown_distance", rtl) { RideConfirmContent(RideConfirmUiState(RouteSummary(t.pickup, t.typed), both, VehicleType.CAR, 250.0, distanceUnknown = true, pickupMissing = true), RideConfirmActions()) }
        snap("confirm_submitting", rtl) { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.CAR, 401.0, submitting = true, pickupIsGps = true), RideConfirmActions()) }
        snap("confirm_failed", rtl) { RideConfirmContent(RideConfirmUiState(route, both, VehicleType.CAR, 401.0, requestFailed = true, pickupIsGps = true), RideConfirmActions()) }
    }

    @Test fun waiting() {
        snap("waiting", rtl) { RideSearchContent(RideSearchUiState(SearchPhase.SEARCHING, route, proposedDzd = 401.0), RideSearchActions()) }
        val offers = listOf(OfferItem("a", 401.0, false, t.driverA, 4.9, t.carA, "driver", "pending", 84), OfferItem("b", 450.0, true, t.driverB, 4.7, t.carB, "passenger", "pending", 60))
        snap("offers", rtl) { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 401.0, offers = offers), RideSearchActions()) }
        // Cards drawn directly (the list wrapper fades them in, which a still frame would catch at alpha 0).
        snap("offer_cards", rtl) {
            androidx.compose.foundation.layout.Column(Modifier.androidx_pad(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                offers.forEach { OfferCard(it, 401.0, false, RideSearchActions()) }
                OfferCard(offers[0].copy(id = "c", status = "expired", expiresInSeconds = null), 401.0, false, RideSearchActions())
            }
        }
        snap("offers_counter_sheet", rtl) { androidx.compose.foundation.layout.Column { CounterSheetBody(offers[0], RideSearchUiState(SearchPhase.OFFERS, route, proposedDzd = 401.0, offers = offers, counterFor = offers[0], counterDzd = 420.0), RideSearchActions()) } }
        snap("waiting_no_driver", rtl) { RideSearchContent(RideSearchUiState(SearchPhase.NO_DRIVER, route, proposedDzd = 401.0), RideSearchActions()) }
    }

    @Test fun parcel() {
        snap("parcel_empty", rtl) { ParcelRequestContent(ParcelRequestUiState(field(Place(t.pickup, 36.7, 3.0)), field(), recipientName = "", size = ParcelSize.MEDIUM, senderName = t.name, senderPhone = "+213 555 123 456"), ParcelRequestActions()) }
        snap("parcel_ready", rtl) {
            ParcelRequestContent(ParcelRequestUiState(field(Place(t.pickup, 36.7, 3.0)), field(Place(t.dest, 36.77, 3.06)), recipientName = t.recipient, recipientPhone = "0555123456", size = ParcelSize.SMALL, description = "",
                senderName = t.name, senderPhone = "+213 555 123 456", priceDzd = 227.0), ParcelRequestActions())
        }
        snap("parcel_errors", rtl) {
            ParcelRequestContent(ParcelRequestUiState(field(Place(t.pickup)), field(), recipientName = "", recipientPhone = "12", dropoffError = true, nameError = true, phoneError = true, senderName = t.name, senderPhone = "+213 555 123 456", offline = true), ParcelRequestActions())
        }
    }

    @Test fun goodsAndFood() {
        snap("goods", rtl) { GoodsRequestContent(GoodsRequestUiState(GoodsCategory.PARCEL, field(Place(t.pickup, 36.7, 3.0)), field(), "", dropoffError = true), GoodsRequestActions()) }
        val lines = listOf(MenuItemUi("1", "Pizza Margherita", "", 800.0, 2), MenuItemUi("2", "Tacos", "", 450.0, 1))
        snap("food_order", rtl) { FoodReviewContent(FoodReviewUiState("Pizza House", lines, 2050.0, field(Place(t.pickup, 36.7, 3.0)), deliveryFee = 130.0, distanceKm = 1.4), FoodReviewActions()) }
        snap("food_order_no_address", rtl) { FoodReviewContent(FoodReviewUiState("Pizza House", lines, 2050.0, field(), addressError = true), FoodReviewActions()) }
    }
}

internal class PassengerRequestShotsEn : PassengerRequestShots(EN, "en") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")
}
internal class PassengerRequestShotsAr : PassengerRequestShots(AR, "ar") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = ResDirection.RTL), theme = "android:Theme.Material.Light.NoActionBar")
}
internal class PassengerRequestShotsFr : PassengerRequestShots(FR, "fr") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = "android:Theme.Material.Light.NoActionBar")
}
/** Accessibility: the whole request flow at system font scale 1.3 (buttons must stay reachable, nothing clipped). */
internal class PassengerRequestShotsEnLarge : PassengerRequestShots(EN, "en_x13") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = "android:Theme.Material.Light.NoActionBar")
}
internal class PassengerRequestShotsArLarge : PassengerRequestShots(AR, "ar_x13") {
    @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = ResDirection.RTL, fontScale = 1.3f), theme = "android:Theme.Material.Light.NoActionBar")
}

private fun Modifier.androidx_pad() = this.padding(16.dp)
