package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.repository.PinOutcome
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.driver.glass.*
import org.junit.Rule
import org.junit.Test

/**
 * Driver simplification pass: the offer screen, the one-screen active trip (3 stages), the counter-offer, the queue with one-tap Accept,
 * the overdue-commission explanation, the PIN screen with unknown length and Home with a waiting request — in
 * English, French (longest strings), Arabic (RTL) and at font scale 1.3 (design/status/driver_flow_audit.md).
 * Sample strings per language are test data, not app data.
 */
private object SimplifyScreens {
    fun render(lang: String, snap: (String, @Composable () -> Unit) -> Unit) {
        val s = SimplifySamples.of(lang)
        snap("offer_ride") { DriverRequestContent(s.ride, DriverRequestActions()) }
        snap("offer_ride_urgent") { DriverRequestContent(s.ride.copy(secondsLeft = 14), DriverRequestActions()) }
        snap("offer_ride_blocked") { DriverRequestContent(s.ride.copy(commissionBlockedDzd = 2100.0), DriverRequestActions()) }
        snap("offer_parcel") { DriverRequestContent(s.parcel, DriverRequestActions()) }
        snap("trip_to_pickup") { DriverTripContent(s.trip, DriverTripActions(onSos = {})) }
        snap("trip_at_pickup") { DriverTripContent(s.trip.copy(stage = TripStage.AT_PICKUP), DriverTripActions(onSos = {})) }
        snap("trip_in_progress") { DriverTripContent(s.trip.copy(stage = TripStage.IN_PROGRESS, elapsed = "06:42"), DriverTripActions(onSos = {})) }
        snap("trip_in_progress_paid_in_app") { DriverTripContent(s.trip.copy(stage = TripStage.IN_PROGRESS, elapsed = "06:42", cash = false), DriverTripActions(onSos = {})) }
        snap("counter_passenger_countered") { DriverCounterContent(s.counter.copy(passengerCounterDzd = 700.0, awaiting = true, secondsLeft = 94), DriverCounterActions()) }
        snap("queue_one_tap_accept") { DriverQueueContent(s.queue, DriverQueueActions(), bottomInset = androidx.compose.ui.unit.Dp(24f)) }
        snap("overdue_how_to_pay") { CommissionOverdueContent(OverdueUi(2100.0, s.deadline), {}, {}, {}) }
        snap("delivery_dropoff") { DriverDeliveryContent(s.delivery, DriverDeliveryActions(onSos = {})) }
        snap("pin_unknown_length") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", s.recipient, "El Biar", "4829", pinLength = 6, pinFlexible = true), DriverPinActions()) }
        snap("pin_offline_pending") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", s.recipient, "El Biar", "048213", offline = true, pinLength = 6, offlineState = PinOutcome.PENDING_SYNC), DriverPinActions()) }
        snap("home_request_waiting") {
            Box(Modifier) { DriverDashboardContent(DriverSamples.dash.copy(name = s.driver, online = true, nearbyRequests = 2), DriverDashboardActions()); BubuBottomBar(driverNavItems(), "home", {}, Modifier.align(Alignment.BottomCenter)) }
        }
        snap("home_blocked") {
            Box(Modifier) { DriverDashboardContent(DriverSamples.dash.copy(name = s.driver, commissionBlockedDzd = 2100.0), DriverDashboardActions()); BubuBottomBar(driverNavItems(), "home", {}, Modifier.align(Alignment.BottomCenter)) }
        }
        snap("earnings_cash_estimated") {
            Box(Modifier) { DriverEarningsContent(DriverSamples.earnings.copy(commissionEstimated = true), DriverEarningsActions()); BubuBottomBar(driverNavItems(), "earnings", {}, Modifier.align(Alignment.BottomCenter)) }
        }
        snap("welcome_vector_hero") { DriverWelcomeContent(DriverRoleUi.RIDE_DELIVERY, {}, {}, null) }
        snap("vehicle_vector_hero") { DriverVehicleContent(DriverSamples.vehicle, {}, {}, {}) }
        snap("documents_under_review") {
            DriverVerificationContent(
                DriverVerificationUi(DriverApprovalStatus.UNDER_REVIEW, listOf(DocRowUi("a", dz.kherja.app.R.string.gd_doc_title_licence, "pending"), DocRowUi("b", dz.kherja.app.R.string.gd_doc_title_registration, "approved")), submitted = true), DriverVerificationActions()
            )
        }
    }
}

private data class SimplifySamples(
    val ride: DriverRequestUi, val parcel: DriverRequestUi, val trip: DriverTripUi, val counter: DriverCounterUi, val queue: DriverQueueState,
    val delivery: DriverDeliveryUi, val deadline: String, val recipient: String, val driver: String,
) {
    companion object {
        fun of(lang: String): SimplifySamples {
            val (hydra, belouiz, pax, fromHint, driver, recipient) = when (lang) {
                "ar" -> listOf("حيدرة، شارع بوعداد", "بلوزداد، الجزائر", "أليكس مورغان", "1.4 كم", "ياسين بن علي", "أمين ك.")
                "fr" -> listOf("Hydra, Rue Bouadou", "Belouizdad, Alger", "Alexandre Morgan", "1,4 km", "Yassine Benali", "Amine K.")
                else -> listOf("Hay Hydra, Rue Bouadou", "Belouizdad, Algiers", "Alex Morgan", "1.4 km", "Yassine Benali", "Amine K.")
            }
            val ride = DriverRequestUi(RequestKind.RIDE, "r1", 4.8, 9, hydra, belouiz, fromHint, pax, "4.9", priceDzd = 620.0, secondsLeft = 112, canCounter = true)
            return SimplifySamples(
                ride = ride,
                parcel = DriverRequestUi(RequestKind.PARCEL, "p1", 6.5, null, hydra, belouiz, itemLine = "2.4 kg", priceDzd = 480.0, secondsLeft = 95),
                trip = DriverTripUi(TripStage.TO_PICKUP, pax, hydra, belouiz, 620.0, 3, 1.1, canCall = true),
                counter = DriverCounterUi(
                    passengerFareDzd = 620.0, from = hydra, to = belouiz, myFareDzd = 750.0, minDzd = 310.0, maxDzd = 1860.0, quick = listOf(600.0, 700.0, 750.0),
                    history = listOf(NegotiationEntry("17:50", "620"), NegotiationEntry("17:52", "700", true)),
                ),
                queue = DriverQueueState(
                    listOf(
                        DriverQueueRow("t1", RequestKind.RIDE, hydra, belouiz, "", 700.0, 84, badge = "…", threadRideId = "r1"),
                        DriverQueueRow("a", RequestKind.RIDE, hydra, belouiz, fromHint, 620.0, 112, canAccept = true),
                        DriverQueueRow("b", RequestKind.PARCEL, hydra, belouiz, "6.5 km", 480.0, 95),
                    )
                ),
                delivery = DriverDeliveryUi(RequestKind.FOOD, "DL-1904", false, hydra, belouiz, "Casbah Burger Hub", "2x Double Smash Meal", 1850.0, "…", true, "…", canCall = true),
                deadline = "2026-11-27", recipient = recipient, driver = driver,
            )
        }
    }
}
private operator fun <T> List<T>.component6(): T = this[5]

private const val THEME = "android:Theme.Material.Light.NoActionBar"

private fun Paparazzi.snap(name: String, content: @Composable () -> Unit) = snapshot(name) { BubuTheme { dz.kherja.app.ui.glass.motion.ProvideBubuMotion(true) { content() } } }

class DriverSimplifyEnScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = THEME)
    @Test fun en() = SimplifyScreens.render("en") { n, c -> paparazzi.snap("en_$n", c) }
}

class DriverSimplifyEnLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = THEME)
    @Test fun en_fs13() = SimplifyScreens.render("en") { n, c -> paparazzi.snap("en_fs13_$n", c) }
}

class DriverSimplifyFrScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = THEME)
    @Test fun fr() = SimplifyScreens.render("fr") { n, c -> paparazzi.snap("fr_$n", c) }
}

class DriverSimplifyFrLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr", fontScale = 1.3f), theme = THEME)
    @Test fun fr_fs13() = SimplifyScreens.render("fr") { n, c -> paparazzi.snap("fr_fs13_$n", c) }
}

class DriverSimplifyArScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = com.android.resources.LayoutDirection.RTL), theme = THEME, supportsRtl = true,
    )
    @Test fun ar() = SimplifyScreens.render("ar") { n, c -> paparazzi.snap("ar_$n", c) }
}

class DriverSimplifyArLargeScreenshotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = com.android.resources.LayoutDirection.RTL, fontScale = 1.3f), theme = THEME, supportsRtl = true,
    )
    @Test fun ar_fs13() = SimplifyScreens.render("ar") { n, c -> paparazzi.snap("ar_fs13_$n", c) }
}
