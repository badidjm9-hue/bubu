package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.glass.PassengerSamples as S
import dz.kherja.app.ui.screens.passenger.glass.*
import org.junit.Rule
import org.junit.Test

/** Passenger glass screens (English / LTR). One test method per area; PNGs in app/src/test/snapshots/images. */
class PassengerGlassScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    private fun snap(name: String, content: @androidx.compose.runtime.Composable () -> Unit) = paparazzi.snapshot(name) { BubuTheme { content() } }

    @Test
    fun ride() {
        snap("p15_ride_service") { RideServiceContent(RideServiceUiState(), RideServiceActions()) }
        snap("p15_ride_service_offline") { RideServiceContent(RideServiceUiState(offline = true), RideServiceActions()) }
        snap("p16_pickup") { LocationPickerContent(LocationPickerUiState(LocationKind.PICKUP, "Hay Hydra", S.places, S.popular), LocationPickerActions()) }
        snap("p16_pickup_loading") { LocationPickerContent(LocationPickerUiState(LocationKind.PICKUP, "", loadingSaved = true), LocationPickerActions()) }
        snap("p16_pickup_error") { LocationPickerContent(LocationPickerUiState(LocationKind.PICKUP, "", savedError = true, validationError = true), LocationPickerActions()) }
        snap("p17_destination") { LocationPickerContent(LocationPickerUiState(LocationKind.DESTINATION, "Grande", S.places, S.popular), LocationPickerActions()) }
        snap("p18_route_preview") { RoutePreviewContent(RoutePreviewUiState(S.route), RoutePreviewActions()) }
        snap("p19_vehicle_selection") {
            VehicleSelectionContent(VehicleSelectionUiState(S.route, listOf(VehicleOption(VehicleType.CAR, 850.0, 4), VehicleOption(VehicleType.MOTORCYCLE, 520.0, 3))), VehicleSelectionActions())
        }
        snap("p19_vehicle_selection_loading") { VehicleSelectionContent(VehicleSelectionUiState(S.route, loading = true), VehicleSelectionActions()) }
        snap("p19_vehicle_selection_error") { VehicleSelectionContent(VehicleSelectionUiState(S.route, error = true, offline = true), VehicleSelectionActions()) }
        snap("p20_fare_proposal") { FareProposalContent(FareProposalUiState(S.route, VehicleType.CAR, 850.0, 850.0, etaMinutes = 9), FareProposalActions()) }
        snap("p20_fare_proposal_error") { FareProposalContent(FareProposalUiState(S.route, VehicleType.CAR, 850.0, 850.0, error = true, offline = true), FareProposalActions()) }
        snap("p20_fare_proposal_loading") { FareProposalContent(FareProposalUiState(S.route, VehicleType.CAR, null, 0.0, loadingEstimate = true), FareProposalActions()) }
    }

    @Test
    fun negotiation() {
        val offers = listOf(OfferItem("a", 950.0, true), OfferItem("b", 850.0, false))
        snap("p21_searching") { RideSearchContent(RideSearchUiState(SearchPhase.SEARCHING, S.route, proposedDzd = 850.0), RideSearchActions()) }
        snap("p21_searching_pending_sync") { RideSearchContent(RideSearchUiState(SearchPhase.PENDING_SYNC, S.route, proposedDzd = 850.0, offline = true), RideSearchActions()) }
        snap("p21_searching_failed") { RideSearchContent(RideSearchUiState(SearchPhase.SYNC_FAILED, S.route, proposedDzd = 850.0), RideSearchActions()) }
        snap("p21_no_driver") { RideSearchContent(RideSearchUiState(SearchPhase.NO_DRIVER, S.route, proposedDzd = 850.0), RideSearchActions()) }
        snap("p22_counteroffers") { RideSearchContent(RideSearchUiState(SearchPhase.OFFERS, S.route, proposedDzd = 850.0, offers = offers), RideSearchActions()) }
        snap("p23_counteroffer_response") { CounterOfferResponseContent(CounterOfferUiState(offers[0], 850.0, S.route), CounterOfferActions()) }
        snap("p23_counteroffer_response_error") { CounterOfferResponseContent(CounterOfferUiState(offers[0], 850.0, S.route, error = true), CounterOfferActions()) }
    }

    @Test
    fun trip() {
        fun t(p: TripPhase, eta: Int? = 3, progress: Float = 0.4f, extra: (ActiveTripUiState) -> ActiveTripUiState = { it }) =
            extra(ActiveTripUiState(p, S.driver, "Hay Hydra", "Grande Poste", eta, 850.0, progress))
        snap("p24_driver_found") { ActiveTripContent(t(TripPhase.FOUND, 7, 0.08f), ActiveTripActions()) }
        snap("p25_driver_approaching") { ActiveTripContent(t(TripPhase.APPROACHING), ActiveTripActions()) }
        snap("p26_driver_arrived") { ActiveTripContent(t(TripPhase.ARRIVED, 0, 1f), ActiveTripActions()) }
        snap("p27_ride_started") { ActiveTripContent(t(TripPhase.STARTED, 9, 0.5f), ActiveTripActions()) }
        snap("p28_ride_completed") { ActiveTripContent(t(TripPhase.COMPLETED, null, 1f), ActiveTripActions()) }
        snap("p28_ride_completed_paid") { ActiveTripContent(t(TripPhase.COMPLETED, null, 1f) { it.copy(paymentConfirmed = true) }, ActiveTripActions()) }
        snap("p28_ride_completed_pay_error") { ActiveTripContent(t(TripPhase.COMPLETED, null, 1f) { it.copy(paymentError = true) }, ActiveTripActions()) }
        snap("p25_trip_cancelled") { ActiveTripContent(t(TripPhase.CANCELLED, null, 0f), ActiveTripActions()) }
    }

    @Test
    fun rating_receipt_cancel() {
        snap("p29_rating") { RideRatingContent(RatingUiState("Yassine Benali", 4, listOf("Friendly", "Clean vehicle", "Safe driving", "On time"), setOf("Friendly")), RatingActions()) }
        snap("p29_rating_error") { RideRatingContent(RatingUiState("Yassine Benali", 4, listOf("Friendly", "On time"), errorKey = "rating_no_trip"), RatingActions()) }
        snap("p29_rating_done") { RideRatingContent(RatingUiState("Yassine Benali", submitted = true), RatingActions()) }
        snap("p30_receipt") { RideReceiptContent(ReceiptUiState(receiptNumber = "R-2026-0001", date = "Dec 2, 2026 14:30", pickup = "Hay Hydra", dropoff = "Grande Poste", driverName = "Yassine Benali", vehicle = "Toyota Corolla", fareDzd = 850.0, paymentStatusPaid = true, distanceKm = 5.2), ReceiptActions()) }
        snap("p30_receipt_loading") { RideReceiptContent(ReceiptUiState(loading = true), ReceiptActions()) }
        snap("p30_receipt_error") { RideReceiptContent(ReceiptUiState(error = true), ReceiptActions()) }
        snap("p30_receipt_none") { RideReceiptContent(ReceiptUiState(notAvailable = true), ReceiptActions()) }
        snap("p31_cancel_ride") { CancelRideContent(CancelRideUiState(listOf("a" to "My plans changed", "b" to "Driver is too far", "c" to "I found another ride", "d" to "Wrong pickup location"), "b"), CancelRideActions()) }
    }
}
