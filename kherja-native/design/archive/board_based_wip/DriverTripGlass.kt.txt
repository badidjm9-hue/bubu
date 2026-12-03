package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.*

/** The four working stages of a ride for the driver (trip status matched/en_route → arrived → in_progress → completed). */
enum class DriverTripStep { TO_PICKUP, EN_ROUTE, ARRIVED, IN_PROGRESS }

data class DriverTripState(
    val step: DriverTripStep = DriverTripStep.TO_PICKUP,
    val pickup: String = "", val dropoff: String = "", val fareDzd: Double = 0.0, val passengerName: String? = null,
    val passengerPhone: String? = null, val etaMinutes: Int? = null, val distanceKm: Double? = null,
    val busy: Boolean = false, val error: Boolean = false, val offline: Boolean = false, val confirmComplete: Boolean = false,
)
data class DriverTripActions(
    val onBack: () -> Unit = {}, val onPrimary: () -> Unit = {}, val onNavigate: () -> Unit = {}, val onCall: () -> Unit = {},
    val onMessage: () -> Unit = {}, val onConfirmComplete: () -> Unit = {}, val onDismissComplete: () -> Unit = {}, val onSupport: () -> Unit = {},
)

/** D30 navigate to pickup · D31 arrived · D32 start ride · D33 active ride · D34 complete ride (confirmation). */
@Composable
fun DriverTripContent(state: DriverTripState, actions: DriverTripActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val progress = when (state.step) { DriverTripStep.TO_PICKUP -> 0.1f; DriverTripStep.EN_ROUTE -> 0.4f; DriverTripStep.ARRIVED -> 0.6f; DriverTripStep.IN_PROGRESS -> 0.85f }
    val titleRes = when (state.step) {
        DriverTripStep.TO_PICKUP -> R.string.gd_trip_to_pickup; DriverTripStep.EN_ROUTE -> R.string.gd_trip_to_pickup
        DriverTripStep.ARRIVED -> R.string.gd_trip_arrived; DriverTripStep.IN_PROGRESS -> R.string.gd_trip_active
    }
    val primaryRes = when (state.step) {
        DriverTripStep.TO_PICKUP -> R.string.gd_trip_btn_head; DriverTripStep.EN_ROUTE -> R.string.gd_trip_btn_arrived
        DriverTripStep.ARRIVED -> R.string.gd_trip_btn_start; DriverTripStep.IN_PROGRESS -> R.string.gd_trip_btn_complete
    }
    BubuMapSheetLayout(
        onBack = actions.onBack, backDescription = stringResource(R.string.gd_back),
        topEndIcon = "support", onTopEnd = actions.onSupport, topEndDescription = stringResource(R.string.gd_support),
        map = { m -> BubuMapView(m, progress = progress, previewChip = stringResource(R.string.gd_map_preview), liveMap = liveMap) },
    ) {
        DriverOfflineStrip(state.offline)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(titleRes), style = BubuType.heading, modifier = Modifier.weight(1f))
            if (state.etaMinutes != null && state.step != DriverTripStep.ARRIVED) StatusBadge(stringResource(R.string.gd_minutes, state.etaMinutes), BubuStatus.Info)
        }
        if (state.passengerName != null) BubuDriverCard(
            state.passengerName, stringResource(R.string.gd_passenger), onCall = state.passengerPhone?.let { actions.onCall }, onMessage = state.passengerPhone?.let { actions.onMessage },
            callDescription = stringResource(R.string.gd_call), messageDescription = stringResource(R.string.gd_message)
        )
        BubuRouteCard(state.pickup, state.dropoff, pickupLabel = stringResource(R.string.gd_pickup), dropoffLabel = stringResource(R.string.gd_dropoff))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.gd_collect_cash), style = BubuType.label, modifier = Modifier.weight(1f))
            Text(money(state.fareDzd), style = BubuType.price.copy(color = BubuColor.Blue))
        }
        if (state.error) BubuInlineError(stringResource(R.string.gd_trip_advance_failed))
        BubuButton(stringResource(primaryRes), actions.onPrimary, loading = state.busy, enabled = !state.offline)
        if (state.step == DriverTripStep.TO_PICKUP || state.step == DriverTripStep.EN_ROUTE || state.step == DriverTripStep.IN_PROGRESS)
            BubuButton(stringResource(R.string.gd_open_maps), actions.onNavigate, style = BubuButtonStyle.Glass, leadingIcon = "navigation", height = 48.dp)
    }
    if (state.confirmComplete) BubuDialog(
        stringResource(R.string.gd_complete_title), onDismiss = actions.onDismissComplete, message = stringResource(R.string.gd_complete_body, money(state.fareDzd)),
        icon = "cash", confirmText = stringResource(R.string.gd_complete_confirm), onConfirm = actions.onConfirmComplete, dismissText = stringResource(R.string.gd_not_yet)
    )
}

// ============================================================================ D35 — ride completed
data class RideCompletedState(val fareDzd: Double, val commissionPercent: Int? = null)
data class RideCompletedActions(val onSummary: () -> Unit = {}, val onHome: () -> Unit = {})

@Composable
fun DriverRideCompletedContent(state: RideCompletedState, actions: RideCompletedActions) {
    BubuPage(stringResource(R.string.gd_ride_completed)) {
        Box(Modifier.height(24.dp))
        BubuStatusHero("completed_ride", stringResource(R.string.gd_ride_completed), body = stringResource(R.string.gd_ride_completed_body), tone = BubuTone.Success)
        BubuBalanceCard(stringResource(R.string.gd_cash_to_collect), money(state.fareDzd))
        if (state.commissionPercent != null) BubuNoticeBanner(stringResource(R.string.gd_commission_accrues, state.commissionPercent), BubuStatus.Info, icon = "commission")
        BubuButton(stringResource(R.string.gd_ride_summary), actions.onSummary, trailingIcon = "chevron_right")
        BubuButton(stringResource(R.string.gd_home), actions.onHome, style = BubuButtonStyle.Glass)
    }
}

// ============================================================================ D36 — ride summary
data class RideSummaryState(
    val pickup: String = "", val dropoff: String = "", val fareDzd: Double = 0.0, val distanceKm: Double? = null,
    val durationMinutes: Int? = null, val date: String = "", val commissionPercent: Int? = null, val commissionDzd: Double? = null,
    val loading: Boolean = false,
)
data class RideSummaryActions(val onBack: () -> Unit = {}, val onDone: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun DriverRideSummaryContent(state: RideSummaryState, actions: RideSummaryActions) {
    BubuPage(stringResource(R.string.gd_ride_summary), onBack = actions.onBack, backDescription = stringResource(R.string.gd_back), footer = { BubuButton(stringResource(R.string.gd_done), actions.onDone) }) {
        if (state.loading) { SkeletonCard(lines = 4); return@BubuPage }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) { BubuRouteCard(state.pickup, state.dropoff, pickupLabel = stringResource(R.string.gd_pickup), dropoffLabel = stringResource(R.string.gd_dropoff)) }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            if (state.date.isNotBlank()) BubuInfoRow(stringResource(R.string.gd_date), state.date)
            if (state.distanceKm != null) BubuInfoRow(stringResource(R.string.gd_distance), BubuFormat.distanceKm(state.distanceKm, bubuLang()))
            if (state.durationMinutes != null) BubuInfoRow(stringResource(R.string.gd_duration), stringResource(R.string.gd_minutes, state.durationMinutes))
            BubuInfoRow(stringResource(R.string.gd_payment), stringResource(R.string.gd_cash))
            BubuDivider()
            BubuInfoRow(stringResource(R.string.gd_fare), money(state.fareDzd), emphasize = true)
            if (state.commissionPercent != null) BubuInfoRow(stringResource(R.string.gd_commission_rate), "${state.commissionPercent}%")
            if (state.commissionDzd != null) BubuInfoRow(stringResource(R.string.gd_commission_owed), money(state.commissionDzd), valueColor = BubuColor.Burgundy)
        }
        BubuNoticeBanner(stringResource(R.string.gd_cash_commission_note), BubuStatus.Info, icon = "info")
        BubuButton(stringResource(R.string.gd_help_with_trip), actions.onSupport, style = BubuButtonStyle.Glass, leadingIcon = "support", height = 48.dp)
    }
}

/** Shown when the driver has no ride in progress (My Trips tab → active). */
@Composable
fun DriverNoActiveTripContent(onHome: () -> Unit, onRequests: () -> Unit) {
    BubuPage(stringResource(R.string.gd_trip_active)) {
        EmptyState(stringResource(R.string.gd_no_trip), body = stringResource(R.string.gd_no_trip_body), actionText = stringResource(R.string.gd_view_requests_plain), onAction = onRequests)
        BubuButton(stringResource(R.string.gd_home), onHome, style = BubuButtonStyle.Glass)
    }
}
