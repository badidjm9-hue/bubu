package dz.kherja.app.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.R
import dz.kherja.app.data.model.CommissionState
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.ui.glass.BubuBottomBar
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.driver.glass.*
import org.junit.Rule
import org.junit.Test

/** Driver glass screens (Stitch d07–d68), English / LTR. One PNG per screen state in app/src/test/snapshots/images. */
class DriverGlassScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")
    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { BubuTheme { content() } }
    private fun tab(name: String, key: String, content: @Composable () -> Unit) = snap(name) {
        Box(Modifier) { content(); BubuBottomBar(driverNavItems(), key, {}, Modifier.align(Alignment.BottomCenter)) }
    }

    @Test
    fun d18_dashboard() {
        val s = DriverSamples.dash
        tab("d18_dashboard_offline", "home") { DriverDashboardContent(s, DriverDashboardActions()) }
        tab("d18_dashboard_online", "home") { DriverDashboardContent(s.copy(online = true, nearbyRequests = 3), DriverDashboardActions()) }
        tab("d18_dashboard_blocked", "home") { DriverDashboardContent(s.copy(commissionBlockedDzd = 2100.0), DriverDashboardActions()) }
        tab("d18_dashboard_pending_docs", "home") { DriverDashboardContent(s.copy(approval = DriverApprovalStatus.PENDING_DOCUMENTS, docsVerified = false, verified = false), DriverDashboardActions()) }
        tab("d18_dashboard_under_review", "home") { DriverDashboardContent(s.copy(approval = DriverApprovalStatus.UNDER_REVIEW, verified = false), DriverDashboardActions()) }
        tab("d18_dashboard_rejected", "home") { DriverDashboardContent(s.copy(approval = DriverApprovalStatus.REJECTED, rejectionReason = "Blurry licence photo", verified = false), DriverDashboardActions()) }
        tab("d18_dashboard_loading", "home") { DriverDashboardContent(s.copy(todayDzd = null, weekDzd = null, ridesToday = null, commissionWeekDzd = null, loadingStats = true), DriverDashboardActions()) }
        tab("d18_dashboard_stats_error", "home") { DriverDashboardContent(s.copy(todayDzd = null, statsError = true, offline = true), DriverDashboardActions()) }
        tab("d18_dashboard_active_trip", "home") { DriverDashboardContent(s.copy(online = true, activeJob = 1), DriverDashboardActions()) }
        tab("d18_dashboard_busy", "home") { DriverDashboardContent(s.copy(busy = true), DriverDashboardActions()) }
        snap("d21_map_online") { DriverMapContent(DriverMapState(online = true, openRequests = 3), DriverMapActions()) }
        snap("d20_map_offline") { DriverMapContent(DriverMapState(online = false), DriverMapActions()) }
        snap("d20_map_blocked") { DriverMapContent(DriverMapState(online = false, commissionBlockedDzd = 2100.0), DriverMapActions()) }
    }

    @Test
    fun d22_requests() {
        val r = DriverSamples.ride
        snap("d22_request_ride_new") { DriverRequestContent(r, DriverRequestActions()) }
        snap("d22_request_ride_sending") { DriverRequestContent(r.copy(phase = RequestPhase.SENDING), DriverRequestActions()) }
        snap("d22_request_ride_expired") { DriverRequestContent(r.copy(phase = RequestPhase.EXPIRED, secondsLeft = 0), DriverRequestActions()) }
        snap("d22_request_ride_cancelled") { DriverRequestContent(r.copy(phase = RequestPhase.CANCELLED), DriverRequestActions()) }
        snap("d22_request_ride_taken") { DriverRequestContent(r.copy(phase = RequestPhase.TAKEN), DriverRequestActions()) }
        snap("d22_request_ride_declined") { DriverRequestContent(r.copy(phase = RequestPhase.DECLINED), DriverRequestActions()) }
        snap("d22_request_ride_error") { DriverRequestContent(r.copy(phase = RequestPhase.ERROR, errorText = "Something went wrong. Please try again.", offline = true), DriverRequestActions()) }
        snap("d22_request_ride_blocked") { DriverRequestContent(r.copy(commissionBlockedDzd = 2100.0), DriverRequestActions()) }
        snap("d38_request_food") { DriverRequestContent(DriverSamples.food, DriverRequestActions()) }
        snap("d38_request_food_accepted") { DriverRequestContent(DriverSamples.food.copy(phase = RequestPhase.ACCEPTED), DriverRequestActions()) }
        snap("d46_request_parcel") { DriverRequestContent(DriverSamples.parcel, DriverRequestActions()) }
        snap("d39_request_goods") { DriverRequestContent(DriverSamples.parcel.copy(kind = RequestKind.GOODS, itemLine = "Documents", priceDzd = 350.0), DriverRequestActions()) }
        val rows = listOf(
            DriverQueueRow("t1", RequestKind.RIDE, "Hay Hydra", "Belouizdad", "", 700.0, 84, badge = "Passenger countered", threadRideId = "r1"),
            DriverQueueRow("a", RequestKind.RIDE, "Hay Hydra", "Belouizdad", "1.1 km", 620.0, 18),
            DriverQueueRow("b", RequestKind.PARCEL, "El Biar", "Alger Centre", "6.5 km", 480.0, 15),
            DriverQueueRow("c", RequestKind.FOOD, "Casbah Burger Hub, Kouba", "Bab Ezzouar", "2x Double Smash Meal", 290.0),
        )
        tab("d37_queue_list", "home") { DriverQueueContent(DriverQueueState(rows), DriverQueueActions(), bottomInset = androidx.compose.ui.unit.Dp(110f)) }
        snap("d37_queue_loading") { DriverQueueContent(DriverQueueState(loading = true), DriverQueueActions()) }
        snap("d37_queue_empty") { DriverQueueContent(DriverQueueState(), DriverQueueActions()) }
        snap("d37_queue_offline_driver") { DriverQueueContent(DriverQueueState(online = false), DriverQueueActions()) }
        snap("d37_queue_error") { DriverQueueContent(DriverQueueState(error = "Network problem. Please try again.", offline = true), DriverQueueActions()) }
        snap("d37_queue_blocked") { DriverQueueContent(DriverQueueState(online = false, commissionBlockedDzd = 2100.0), DriverQueueActions()) }
    }

    @Test
    fun d26_negotiation() {
        val c = DriverSamples.counter
        snap("d26_counter_compose") { DriverCounterContent(c, DriverCounterActions()) }
        snap("d26_counter_passenger_countered") { DriverCounterContent(c.copy(passengerCounterDzd = 700.0, awaiting = true, secondsLeft = 94), DriverCounterActions()) }
        snap("d26_counter_sending") { DriverCounterContent(c.copy(phase = CounterUiPhase.SENDING), DriverCounterActions()) }
        snap("d26_counter_error") { DriverCounterContent(c.copy(errorText = "This action is no longer possible (already handled or locked).", offline = true), DriverCounterActions()) }
        snap("d27_waiting_passenger") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.WAITING, secondsLeft = 104), DriverCounterActions()) }
        snap("d27_waiting_confirmation") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.WAITING, awaitingConfirm = true, secondsLeft = 71, myFareDzd = 620.0), DriverCounterActions()) }
        snap("d28_counter_accepted") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.ACCEPTED), DriverCounterActions()) }
        snap("d29_counter_rejected") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.REJECTED), DriverCounterActions()) }
        snap("d29_counter_closed_other") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.CLOSED_OTHER), DriverCounterActions()) }
        snap("d29_counter_expired") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.EXPIRED), DriverCounterActions()) }
        snap("d29_counter_ride_cancelled") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.CANCELLED_RIDE), DriverCounterActions()) }
        snap("d29_counter_failed") { DriverCounterStatusContent(c.copy(phase = CounterUiPhase.FAILED), DriverCounterActions()) }
    }

    @Test
    fun d30_trip() {
        val t = DriverSamples.trip
        snap("d30_navigate_to_pickup") { DriverTripContent(t, DriverTripActions()) }
        snap("d31_arrived_at_pickup") { DriverTripContent(t.copy(stage = TripStage.AT_PICKUP), DriverTripActions()) }
        snap("d33_active_ride") { DriverTripContent(t.copy(stage = TripStage.IN_PROGRESS, elapsed = "06:42", etaMin = 7), DriverTripActions()) }
        snap("d34_complete_confirm") { DriverTripContent(t.copy(stage = TripStage.IN_PROGRESS, elapsed = "06:42", confirmComplete = true), DriverTripActions()) }
        snap("d30_cancel_confirm") { DriverTripContent(t.copy(confirmCancel = true), DriverTripActions()) }
        snap("d30_trip_error") { DriverTripContent(t.copy(errorText = "Could not complete. Check your connection and try again.", offline = true), DriverTripActions()) }
        snap("d35_ride_completed") { DriverCompletedContent(DriverSamples.completed, DriverCompletedActions()) }
        snap("d35_ride_completed_rated") { DriverCompletedContent(DriverSamples.completed.copy(stars = 5, ratingSent = true), DriverCompletedActions()) }
        snap("d36_ride_summary") { DriverCompletedContent(DriverSamples.completed.copy(summary = true, status = "completed", dateText = "2026-12-02"), DriverCompletedActions()) }
        snap("d36_ride_summary_loading") { DriverCompletedContent(DriverCompletedUi(summary = true, loading = true), DriverCompletedActions()) }
    }

    @Test
    fun d41_delivery() {
        val d = DriverSamples.delivery
        snap("d41_delivery_pickup") { DriverDeliveryContent(d, DriverDeliveryActions()) }
        snap("d43_delivery_dropoff") { DriverDeliveryContent(d.copy(atPickup = false, cashDzd = 1850.0, statusText = "Picked Up", statusDone = true, primaryText = "Enter delivery PIN"), DriverDeliveryActions()) }
        snap("d48_parcel_pickup") { DriverDeliveryContent(d.copy(kind = RequestKind.PARCEL, itemTitle = "Medium Box", itemLine = "2.4 kg", cashDzd = null, primaryText = "Mark as picked up"), DriverDeliveryActions()) }
        snap("d43_delivery_busy_error") { DriverDeliveryContent(d.copy(busy = true, errorText = "You are offline. Reconnect and try again.", offline = true), DriverDeliveryActions()) }
        snap("d49_parcel_pin") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "4829"), DriverPinActions()) }
        snap("d49_parcel_pin_empty") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", ""), DriverPinActions()) }
        snap("d49_parcel_pin_wrong") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "1234", PinProblem.WRONG), DriverPinActions()) }
        snap("d49_parcel_pin_locked") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "1234", PinProblem.LOCKED), DriverPinActions()) }
        snap("d49_food_pin_busy") { DriverPinContent(DriverPinUi(RequestKind.FOOD, "DL-1904", null, null, "4829", busy = true), DriverPinActions()) }
        snap("d44_delivery_done") { DriverDeliveryDoneContent(RequestKind.FOOD, "DL-1904", 1850.0, true, {}) }
        snap("d50_parcel_done") { DriverDeliveryDoneContent(RequestKind.PARCEL, "PR-0832", 480.0, false, {}) }
    }

    @Test
    fun d51_earnings() {
        val e = DriverSamples.earnings
        tab("d51_earnings_weekly", "earnings") { DriverEarningsContent(e, DriverEarningsActions()) }
        tab("d52_earnings_daily", "earnings") { DriverEarningsContent(e.copy(period = 0, grossDzd = 3250.0, commissionDzd = 487.0, netDzd = 2763.0, trips = 5, chartValues = emptyList()), DriverEarningsActions()) }
        tab("d53_earnings_empty", "earnings") { DriverEarningsContent(e.copy(trips = 0, grossDzd = 0.0, commissionDzd = 0.0, netDzd = 0.0, chartValues = emptyList()), DriverEarningsActions()) }
        tab("d51_earnings_loading", "earnings") { DriverEarningsContent(e.copy(loading = true, hasData = false), DriverEarningsActions()) }
        tab("d51_earnings_error", "earnings") { DriverEarningsContent(e.copy(error = "Network problem. Please try again.", hasData = false, offline = true), DriverEarningsActions()) }
        snap("d63_wallet_withdraw") {
            DriverWithdrawContent(DriverWithdrawUi("5000", "ccp", "0012345 67", listOf(WithdrawalRow("1", 3000.0, "bank_transfer", "paid", "2026-11-24"), WithdrawalRow("2", 1500.0, "ccp", "requested", "2026-12-01"))), DriverWithdrawActions())
        }
        snap("d63_wallet_error") { DriverWithdrawContent(DriverWithdrawUi("90000", errorText = "amount_dzd exceeds available balance (4200 DZD)", amountInvalid = false), DriverWithdrawActions()) }
        snap("d63_wallet_success") { DriverWithdrawContent(DriverWithdrawUi(success = true), DriverWithdrawActions()) }
        tab("d69_my_trips", "trips") { DriverHistoryContent(DriverSamples.history, DriverHistoryActions()) }
        tab("d69_my_trips_empty", "trips") { DriverHistoryContent(DriverUiEmptyHistory, DriverHistoryActions()) }
        tab("d69_my_trips_loading", "trips") { DriverHistoryContent(DriverUiEmptyHistory.copy(loading = true), DriverHistoryActions()) }
        tab("d69_my_trips_error", "trips") { DriverHistoryContent(DriverUiEmptyHistory.copy(error = "Network problem. Please try again."), DriverHistoryActions()) }
    }

    @Test
    fun d54_commission() {
        val c = DriverSamples.commission
        snap("d54_commission_due") { CommissionDashboardContent(c, CommissionActions()) }
        snap("d54_commission_none") { CommissionDashboardContent(CommissionUi(CommissionState.NONE, 15, recent = emptyList()), CommissionActions()) }
        snap("d54_commission_pending_review") { CommissionDashboardContent(c.copy(state = CommissionState.PENDING_REVIEW, pendingReviewDzd = 2100.0), CommissionActions()) }
        snap("d54_commission_overdue") { CommissionDashboardContent(c.copy(state = CommissionState.OVERDUE, overdueDzd = 2100.0), CommissionActions()) }
        snap("d54_commission_rejected") { CommissionDashboardContent(c.copy(state = CommissionState.REJECTED, rejectionReason = "Blurry receipt"), CommissionActions()) }
        snap("d54_commission_settled") { CommissionDashboardContent(c.copy(state = CommissionState.SETTLED, outstandingDzd = 0.0), CommissionActions()) }
        snap("d54_commission_loading") { CommissionDashboardContent(CommissionUi(loading = true), CommissionActions()) }
        snap("d54_commission_error") { CommissionDashboardContent(CommissionUi(error = "Network problem. Please try again.", offline = true), CommissionActions()) }
        snap("d55_pay_method") { CommissionMethodContent(PayMethodUi(2100.0, listOf(MethodOption("baridimob", true), MethodOption("chargily", true), MethodOption("flexy", true)), "baridimob"), {}, {}, {}) }
        snap("d55_pay_method_unavailable") { CommissionMethodContent(PayMethodUi(2100.0, listOf(MethodOption("baridimob", true), MethodOption("chargily", false), MethodOption("flexy", true)), "flexy"), {}, {}, {}) }
        val i = PayInstructionsUi("baridimob", "00799999 0012345678 12", "BUBU SARL", "2100", 2100.0)
        snap("d56_pay_instructions") { CommissionInstructionsContent(i, PayInstructionsActions()) }
        snap("d57_pay_proof_attached") { CommissionInstructionsContent(i.copy(proofAttached = true, reference = "BM-9104"), PayInstructionsActions()) }
        snap("d57_pay_amount_invalid") { CommissionInstructionsContent(i.copy(amountText = "9000", amountInvalid = true), PayInstructionsActions()) }
        snap("d58_pay_pending") { CommissionResultContent(false, 2100.0, "baridimob", onDone = {}, onHistory = {}) }
        snap("d59_pay_confirmed") { CommissionResultContent(true, 2100.0, "baridimob", onDone = {}, onHistory = {}) }
        snap("d59_pay_rejected") { CommissionResultContent(false, 2100.0, "baridimob", rejected = true, reason = "Blurry receipt", onDone = {}, onHistory = {}) }
        snap("d60_unpaid_commission_warning") { CommissionOverdueContent(OverdueUi(2100.0, "2026-11-27"), {}, {}, {}) }
        snap("d61_settlement_history") { SettlementHistoryContent(DriverSamples.settlements, {}, {}, {}) }
        snap("d61_settlement_weeks") { SettlementHistoryContent(DriverSamples.settlements.copy(tab = 1), {}, {}, {}) }
        snap("d61_settlement_empty") { SettlementHistoryContent(SettlementHistoryUi(), {}, {}, {}) }
    }

    @Test
    fun d02_onboarding() {
        snap("d02_welcome") { DriverWelcomeContent(DriverRoleUi.RIDE_DELIVERY, {}, {}, {}) }
        snap("d03_register_car") { DriverVehicleFormContent(DriverVehicleFormUi(stepText = "Step 2 of 3"), DriverVehicleFormActions()) }
        snap("d10_vehicle_info_filled") { DriverVehicleFormContent(DriverVehicleFormUi(false, "12345678", "Renault", "Symbol", "2022", "White", "00412-116-16"), DriverVehicleFormActions()) }
        snap("d10_vehicle_info_errors") { DriverVehicleFormContent(DriverVehicleFormUi(showErrors = true, errorText = "Something went wrong. Please try again."), DriverVehicleFormActions()) }
        snap("d11_motorcycle_info") { DriverVehicleFormContent(DriverVehicleFormUi(moto = true, licence = "12345678", make = "Yamaha", model = "NMAX"), DriverVehicleFormActions()) }
        val u = DriverDocUploadUi(stepText = "Step 1 of 3")
        snap("d07_driver_license") { DriverDocUploadContent(u, DriverDocUploadActions()) }
        snap("d07_driver_license_uploading") { DriverDocUploadContent(u.copy(slot = DocSlot.UPLOADING), DriverDocUploadActions()) }
        snap("d07_driver_license_uploaded") { DriverDocUploadContent(u.copy(slot = DocSlot.UPLOADED), DriverDocUploadActions()) }
        snap("d07_driver_license_rejected") { DriverDocUploadContent(u.copy(slot = DocSlot.REJECTED, reason = "Blurry photo"), DriverDocUploadActions()) }
        snap("d07_driver_license_error") { DriverDocUploadContent(u.copy(slot = DocSlot.ERROR, offline = true), DriverDocUploadActions()) }
        snap("d08_vehicle_registration") { DriverDocUploadContent(u.copy(titleRes = R.string.gd_doc_title_registration, bodyRes = R.string.gd_doc_body_registration, stepText = "Step 2 of 3"), DriverDocUploadActions()) }
        snap("d09_vehicle_insurance") { DriverDocUploadContent(u.copy(titleRes = R.string.gd_doc_title_insurance, bodyRes = R.string.gd_doc_body_insurance, stepText = "Step 3 of 3", slot = DocSlot.UPLOADED), DriverDocUploadActions()) }
        snap("d12_motorcycle_registration") { DriverDocUploadContent(u.copy(titleRes = R.string.gd_doc_title_registration_moto, bodyRes = R.string.gd_doc_body_registration_moto), DriverDocUploadActions()) }
        snap("d13_motorcycle_license") { DriverDocUploadContent(u.copy(titleRes = R.string.gd_doc_title_licence_moto, bodyRes = R.string.gd_doc_body_licence_moto), DriverDocUploadActions()) }
        val rows = listOf(DocRowUi("a", R.string.gd_doc_title_licence, "approved"), DocRowUi("b", R.string.gd_doc_title_registration, "pending"), DocRowUi("c", R.string.gd_doc_title_insurance, null))
        snap("d14_documents_review") { DriverVerificationContent(DriverVerificationUi(rows = rows, allRequiredUploaded = false), DriverVerificationActions()) }
        snap("d14_documents_ready") { DriverVerificationContent(DriverVerificationUi(rows = rows.map { it.copy(status = "pending") }, allRequiredUploaded = true), DriverVerificationActions()) }
        snap("d15_verification_pending") { DriverVerificationContent(DriverVerificationUi(DriverApprovalStatus.UNDER_REVIEW, rows.take(2)), DriverVerificationActions()) }
        snap("d16_verification_approved") { DriverVerificationContent(DriverVerificationUi(DriverApprovalStatus.APPROVED, rows.map { it.copy(status = "approved") }), DriverVerificationActions()) }
        snap("d17_verification_rejected") { DriverVerificationContent(DriverVerificationUi(DriverApprovalStatus.REJECTED, rows.map { if (it.key == "b") it.copy(status = "rejected", reason = "Blurry photo") else it }, "Blurry photo"), DriverVerificationActions()) }
        snap("d14_documents_loading") { DriverVerificationContent(DriverVerificationUi(loading = true), DriverVerificationActions()) }
    }

    @Test
    fun d64_account() {
        tab("d64_profile", "profile") { DriverProfileContent(DriverSamples.profile, DriverProfileActions()) }
        tab("d64_profile_unverified", "profile") { DriverProfileContent(DriverSamples.profile.copy(verified = false, approvalText = "In Review", docsOk = false, docsLine = "Docs to complete", offline = true), DriverProfileActions()) }
        snap("d68_vehicle_details") { DriverVehicleContent(DriverSamples.vehicle, {}, {}, {}) }
        snap("d68_vehicle_moto") { DriverVehicleContent(DriverSamples.vehicle.copy(moto = true, title = "Yamaha NMAX", subtitle = "2021 • Black"), {}, {}, {}) }
        snap("d68_vehicle_loading") { DriverVehicleContent(DriverVehicleUi(loading = true), {}, {}, {}) }
        snap("d65_vehicle_edit") { DriverVehicleFormContent(DriverVehicleFormUi(false, "", "Renault", "Symbol", "2022", "White", "00412-116-16", edit = true, lockType = true), DriverVehicleFormActions()) }
        snap("d73_language_support") { DriverSupportContent(DriverSupportUi("en"), {}, {}, {}, {}, {}) }
        snap("d75_account_security") { DriverSecurityContent(DriverSecurityUi("+213 551 90 44 12"), {}, {}, {}, {}, {}, {}) }
        snap("d75_sign_out_confirm") { DriverSecurityContent(DriverSecurityUi("+213 551 90 44 12", confirmSignOut = true), {}, {}, {}, {}, {}, {}) }
    }
}

/** Arabic / RTL renders of the priority driver screens (dashboard, request, counter-offer, commission payment, earnings). */
class DriverGlassArabicScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = com.android.resources.LayoutDirection.RTL),
        theme = "android:Theme.Material.Light.NoActionBar", supportsRtl = true,
    )
    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { BubuTheme { content() } }
    private fun tab(name: String, key: String, content: @Composable () -> Unit) = snap(name) {
        Box(Modifier) { content(); BubuBottomBar(driverNavItems(), key, {}, Modifier.align(Alignment.BottomCenter)) }
    }

    @Test
    fun arabic() {
        tab("ar_d18_dashboard", "home") { DriverDashboardContent(DriverSamples.dash.copy(name = "ياسين بن علي", online = true), DriverDashboardActions()) }
        tab("ar_d18_dashboard_blocked", "home") { DriverDashboardContent(DriverSamples.dash.copy(name = "ياسين بن علي", commissionBlockedDzd = 2100.0), DriverDashboardActions()) }
        snap("ar_d22_request") { DriverRequestContent(DriverSamples.ride.copy(partyName = "أليكس مورغان"), DriverRequestActions()) }
        snap("ar_d26_counter") { DriverCounterContent(DriverSamples.counter.copy(passengerCounterDzd = 700.0), DriverCounterActions()) }
        snap("ar_d27_waiting") { DriverCounterStatusContent(DriverSamples.counter.copy(phase = CounterUiPhase.WAITING, secondsLeft = 90), DriverCounterActions()) }
        snap("ar_d54_commission") { CommissionDashboardContent(DriverSamples.commission, CommissionActions()) }
        snap("ar_d55_pay_method") { CommissionMethodContent(PayMethodUi(2100.0, listOf(MethodOption("baridimob", true), MethodOption("chargily", true), MethodOption("flexy", true)), "baridimob"), {}, {}, {}) }
        snap("ar_d56_pay_instructions") { CommissionInstructionsContent(PayInstructionsUi("baridimob", "00799999 0012345678 12", "BUBU", "2100", 2100.0), PayInstructionsActions()) }
        snap("ar_d60_overdue") { CommissionOverdueContent(OverdueUi(2100.0, "2026-11-27"), {}, {}, {}) }
        tab("ar_d51_earnings", "earnings") { DriverEarningsContent(DriverSamples.earnings, DriverEarningsActions()) }
        snap("ar_d49_pin") { DriverPinContent(DriverPinUi(RequestKind.PARCEL, "PR-0832", "Amine K.", "El Biar", "4829"), DriverPinActions()) }
        tab("ar_d64_profile", "profile") { DriverProfileContent(DriverSamples.profile.copy(name = "ياسين بن علي"), DriverProfileActions()) }
    }
}

/** Deterministic sample states for the Paparazzi renders. NOT app data. */
object DriverSamples {
    val dash = DriverDashboardState(
        name = "Yassine Benali", rating = 4.9, verified = true, todayDzd = 3250.0, weekDzd = 18400.0, ridesToday = 14, commissionWeekDzd = 2100.0,
        approval = DriverApprovalStatus.APPROVED, nearbyRequests = 3, zone = "Algiers", docsVerified = true, unread = 1,
    )
    val ride = DriverRequestUi(
        RequestKind.RIDE, "r1", 4.8, 9, "Hay Hydra", "Belouizdad, Algiers", "1.1 km away", "Alex Morgan", "4.9", priceDzd = 620.0, secondsLeft = 18, canCounter = true,
    )
    val food = DriverRequestUi(
        RequestKind.FOOD, "f1", 3.2, null, "Casbah Burger Hub, Kouba", "Bab Ezzouar, Algiers", itemLine = "2x Double Smash Meal", itemSub = "Collect 1,850 DZD cash", priceDzd = 290.0, secondsLeft = 16,
    )
    val parcel = DriverRequestUi(
        RequestKind.PARCEL, "p1", 6.5, null, "El Biar, Place Kennedy", "Alger Centre, Grande Poste", itemLine = "Medium Box (2.4 kg)", itemSub = "PIN required at drop-off", priceDzd = 480.0, secondsLeft = 15,
    )
    val counter = DriverCounterUi(
        passengerFareDzd = 620.0, from = "Hay Hydra", to = "Belouizdad", myFareDzd = 750.0, minDzd = 310.0, maxDzd = 1860.0, quick = listOf(600.0, 700.0, 750.0),
        history = listOf(NegotiationEntry("17:50", "Passenger proposed 620 DZD"), NegotiationEntry("17:51", "You proposed 750 DZD"), NegotiationEntry("17:52", "Passenger countered 700 DZD", true)),
    )
    val trip = DriverTripUi(TripStage.TO_PICKUP, "Alex Morgan", "Hay Hydra, Rue Bouadou", "Belouizdad, Algiers", 620.0, 3, 1.1, canCall = true, canMessage = true)
    val completed = DriverCompletedUi("Hay Hydra", "Belouizdad", "BU-4821", 620.0, 4.8, 11, commissionRate = 0.12, passengerName = "Alex Morgan")
    val delivery = DriverDeliveryUi(
        RequestKind.FOOD, "DL-1904", true, "Casbah Burger Hub, Kouba", "Bab Ezzouar, Algiers", "Casbah Burger Hub", "2x Double Smash Meal", null, "Preparing", false, "Order is ready", canCall = true,
    )
    val earnings = DriverEarningsUi(
        1, null, 18400.0, 2760.0, 15640.0, 42, 15, listOf(2100f, 3400f, 2800f, 4100f, 1900f, 2600f, 1500f), listOf("11/26", "11/27", "11/28", "11/29", "11/30", "12/01", "12/02"),
    )
    val history = DriverHistoryUi(
        0, listOf(
            HistoryRow("1", "ride", "Hay Hydra → Belouizdad", "2026-12-02 • Ride", 620.0, "completed", 74.0),
            HistoryRow("2", "food", "Food #DL1904", "2026-12-02 • Food", 290.0, "delivered", null),
            HistoryRow("3", "parcel", "El Biar → Alger Centre", "2026-12-01 • Parcel", 480.0, "delivered", 72.0),
            HistoryRow("4", "ride", "Bab Ezzouar → Dar El Beida", "2026-11-30 • Ride", 900.0, "cancelled", null),
        )
    )
    val commission = CommissionUi(
        CommissionState.DUE, 15, 2100.0, 4200.0, 2100.0, 0.0, 0.0, "2026-12-03", null,
        listOf(PaymentRowUi("p1", "baridimob", 2100.0, "approved", "2026-11-28", "BM-9041", null)),
    )
    val settlements = SettlementHistoryUi(
        listOf(
            PaymentRowUi("1", "baridimob", 2100.0, "pending", "2026-12-01", "BM-9104", null), PaymentRowUi("2", "chargily", 2450.0, "approved", "2026-11-24", "CH-4412", null),
            PaymentRowUi("3", "flexy", 1900.0, "approved", "2026-11-17", "FX-1098", null), PaymentRowUi("4", "baridimob", 1850.0, "rejected", "2026-11-10", null, "Blurry receipt"),
        ),
        listOf(SettlementRowUi("w1", "11/26 – 12/02", 2100.0, 2100.0, "due"), SettlementRowUi("w2", "11/19 – 11/25", 2450.0, 0.0, "paid"), SettlementRowUi("w3", "11/12 – 11/18", 1900.0, 900.0, "overdue")),
    )
    val profile = DriverProfileUi(
        "Yassine Benali", "+213 551 90 44 12", 4.9, 1240, true, "Verified Driver", "Renault Symbol • 00412-116-16", "License, Carte Grise & Insurance OK", true,
        "2,100 DZD", "English, Français, العربية", unread = 2,
    )
    val vehicle = DriverVehicleUi(
        "Renault Symbol", "2022 • White", "00412-116-16", false,
        listOf(VehicleDocRow(R.string.gd_doc_title_licence, "approved"), VehicleDocRow(R.string.gd_doc_title_registration, "approved"), VehicleDocRow(R.string.gd_doc_title_insurance, "pending")),
    )
}

private val DriverUiEmptyHistory = DriverHistoryUi()
