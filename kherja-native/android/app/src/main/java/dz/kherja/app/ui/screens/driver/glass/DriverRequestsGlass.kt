package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.ui.viewmodel.CounterPhase
import dz.kherja.app.ui.glass.*

/** One incoming request, already reduced to what the card shows (all values come from GET /drivers/requests). */
data class RequestCardUi(
    val id: String,
    /** ride | parcel | goods */
    val kind: String,
    val pickup: String,
    val dropoff: String,
    val fareDzd: Double?,
    val distanceKm: Double?,
    val vehicle: String? = null,
    val detail: String? = null,
    val secondsLeft: Int? = null,
    val totalSeconds: Int = 120,
    /** ride status when not negotiable any more (cancelled / taken) */
    val unavailable: Boolean = false,
)

@Composable
private fun kindLabel(kind: String) = stringResource(when (kind) { "parcel" -> R.string.gd_kind_parcel; "goods" -> R.string.gd_kind_goods; else -> R.string.gd_kind_ride })
private fun kindIcon(kind: String) = when (kind) { "parcel" -> "parcel"; "goods" -> "goods_delivery"; else -> "incoming_request" }

// ============================================================================ D22 — incoming requests
data class RequestListState(
    val loading: Boolean = false, val error: String? = null, val items: List<RequestCardUi> = emptyList(),
    val blockedDzd: Double? = null, val approval: DriverApprovalStatus = DriverApprovalStatus.APPROVED, val online: Boolean = true,
    val offline: Boolean = false, val busyId: String? = null, val actionError: String? = null,
)
data class RequestListActions(
    val onBack: () -> Unit = {}, val onOpen: (String) -> Unit = {}, val onAccept: (String) -> Unit = {}, val onReject: (String) -> Unit = {},
    val onRetry: () -> Unit = {}, val onPay: () -> Unit = {}, val onDocuments: () -> Unit = {}, val onGoOnline: () -> Unit = {},
)

@Composable
fun DriverRequestsContent(state: RequestListState, actions: RequestListActions) {
    BubuPage(stringResource(R.string.gd_requests_title), onBack = actions.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_requests_sub)) {
        DriverOfflineStrip(state.offline)
        if (state.actionError != null) BubuInlineError(state.actionError)
        when {
            state.blockedDzd != null -> {
                BubuStatusHero("payment_due", stringResource(R.string.gd_blocked_title), body = stringResource(R.string.gd_blocked_body, money(state.blockedDzd)), tone = BubuTone.Danger)
                BubuButton(stringResource(R.string.gd_pay_now), actions.onPay, leadingIcon = "commission")
            }
            state.approval != DriverApprovalStatus.APPROVED -> {
                BubuStatusHero("pending_review", stringResource(R.string.gd_not_approved_title), body = stringResource(R.string.gd_not_approved_body), tone = BubuTone.Warning)
                BubuButton(stringResource(R.string.gd_open_documents), actions.onDocuments, style = BubuButtonStyle.Glass)
            }
            state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
            state.error != null -> ErrorState(stringResource(R.string.gd_load_failed), body = state.error, retryText = stringResource(R.string.gd_retry), onRetry = actions.onRetry)
            !state.online -> EmptyState(stringResource(R.string.gd_requests_offline_title), body = stringResource(R.string.gd_requests_offline_body), actionText = stringResource(R.string.gd_go_online), onAction = actions.onGoOnline)
            state.items.isEmpty() -> EmptyState(stringResource(R.string.gd_requests_empty), body = stringResource(R.string.gd_requests_empty_body), actionText = stringResource(R.string.gd_refresh), onAction = actions.onRetry)
            else -> state.items.forEach { RequestCard(it, state.busyId == it.id, actions) }
        }
    }
}

@Composable
fun RequestCard(r: RequestCardUi, busy: Boolean, actions: RequestListActions) {
    GlassCard(Modifier.fillMaxWidth(), onClick = { actions.onOpen(r.id) }, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassIconTile(kindIcon(r.kind), size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(kindLabel(r.kind), style = BubuType.label)
                if (r.distanceKm != null) Text(stringResource(R.string.gd_away_km, BubuFormat.distanceKm(r.distanceKm, bubuLang())), style = BubuType.caption)
            }
            if (r.fareDzd != null) AmountPill(money(r.fareDzd), positive = true)
        }
        BubuRouteCard(r.pickup, r.dropoff)
        if (r.secondsLeft != null) {
            BubuProgressBar(r.secondsLeft.toFloat() / r.totalSeconds, color = if (r.secondsLeft < 30) BubuColor.Burgundy else BubuColor.Blue)
            Text(stringResource(R.string.gd_expires_in, r.secondsLeft), style = BubuType.caption, modifier = Modifier.padding(top = 4.dp))
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BubuButton(stringResource(R.string.gd_decline), { actions.onReject(r.id) }, Modifier.weight(1f), style = BubuButtonStyle.Destructive, enabled = !busy, height = 48.dp)
            BubuButton(stringResource(R.string.gd_accept), { actions.onAccept(r.id) }, Modifier.weight(1f), loading = busy, height = 48.dp, enabled = !r.unavailable)
        }
    }
}

// ============================================================================ D23 — request details (+ D24 accept / D25 reject / D26 counter actions)
data class RequestDetailState(val request: RequestCardUi? = null, val busy: Boolean = false, val error: String? = null, val offline: Boolean = false, val canCounter: Boolean = true)
data class RequestDetailActions(val onBack: () -> Unit = {}, val onAccept: () -> Unit = {}, val onReject: () -> Unit = {}, val onCounter: () -> Unit = {})

@Composable
fun DriverRequestDetailContent(state: RequestDetailState, actions: RequestDetailActions) {
    val r = state.request
    BubuPage(
        stringResource(R.string.gd_request_details), onBack = actions.onBack, backDescription = stringResource(R.string.gd_back),
        footer = if (r == null) null else {
            {
                BubuButton(stringResource(R.string.gd_accept_fare, if (r.fareDzd != null) money(r.fareDzd) else ""), actions.onAccept, loading = state.busy, enabled = !r.unavailable && !state.offline)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.canCounter && r.kind == "ride") BubuButton(stringResource(R.string.gd_counter_offer), actions.onCounter, Modifier.weight(1f), style = BubuButtonStyle.Glass, leadingIcon = "counteroffer", height = 48.dp, enabled = !state.offline)
                    BubuButton(stringResource(R.string.gd_decline), actions.onReject, Modifier.weight(1f), style = BubuButtonStyle.Destructive, height = 48.dp, enabled = !state.busy)
                }
            }
        }
    ) {
        DriverOfflineStrip(state.offline)
        if (r == null) { SkeletonCard(lines = 4); return@BubuPage }
        if (state.error != null) BubuInlineError(state.error)
        if (r.unavailable) BubuNoticeBanner(stringResource(R.string.gd_request_unavailable), BubuStatus.Warning, icon = "warning")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(kindLabel(r.kind), style = BubuType.heading); if (r.vehicle != null) Text(r.vehicle, style = BubuType.bodySm) }
                if (r.fareDzd != null) Text(money(r.fareDzd), style = BubuType.price.copy(color = BubuColor.Blue))
            }
            BubuRouteCard(r.pickup, r.dropoff, pickupLabel = stringResource(R.string.gd_pickup), dropoffLabel = stringResource(R.string.gd_dropoff))
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            if (r.distanceKm != null) BubuInfoRow(stringResource(R.string.gd_distance_to_pickup), BubuFormat.distanceKm(r.distanceKm, bubuLang()))
            BubuInfoRow(stringResource(R.string.gd_payment), stringResource(R.string.gd_cash))
            if (r.detail != null) BubuInfoRow(stringResource(R.string.gd_details), r.detail)
            if (r.secondsLeft != null) BubuInfoRow(stringResource(R.string.gd_time_left), stringResource(R.string.gd_seconds, r.secondsLeft))
        }
        BubuNoticeBanner(stringResource(R.string.gd_cash_commission_note), BubuStatus.Info, icon = "info")
    }
}

// ============================================================================ D24 / D25 — result of accept / reject (and expired / cancelled)
enum class RequestOutcome { ACCEPTED, REJECTED, EXPIRED, CANCELLED, TAKEN }
data class RequestResultState(val outcome: RequestOutcome)
data class RequestResultActions(val onPrimary: () -> Unit = {}, val onSecondary: () -> Unit = {})

@Composable
fun DriverRequestResultContent(state: RequestResultState, actions: RequestResultActions) {
    val (icon, title, body, tone) = when (state.outcome) {
        RequestOutcome.ACCEPTED -> Quad("success_circle", R.string.gd_res_accepted, R.string.gd_res_accepted_body, BubuTone.Success)
        RequestOutcome.REJECTED -> Quad("reject", R.string.gd_res_rejected, R.string.gd_res_rejected_body, BubuTone.Neutral)
        RequestOutcome.EXPIRED -> Quad("clock", R.string.gd_res_expired, R.string.gd_res_expired_body, BubuTone.Warning)
        RequestOutcome.CANCELLED -> Quad("cancellation", R.string.gd_res_cancelled, R.string.gd_res_cancelled_body, BubuTone.Danger)
        RequestOutcome.TAKEN -> Quad("warning", R.string.gd_res_taken, R.string.gd_res_taken_body, BubuTone.Warning)
    }
    BubuPage(stringResource(R.string.gd_requests_title)) {
        Box(Modifier.height(40.dp))
        BubuStatusHero(icon, stringResource(title), body = stringResource(body), tone = tone)
        Box(Modifier.height(16.dp))
        if (state.outcome == RequestOutcome.ACCEPTED) BubuButton(stringResource(R.string.gd_go_to_pickup), actions.onPrimary, trailingIcon = "chevron_right")
        else BubuButton(stringResource(R.string.gd_back_to_requests), actions.onPrimary)
        BubuButton(stringResource(R.string.gd_home), actions.onSecondary, style = BubuButtonStyle.Glass)
    }
}
private data class Quad(val a: String, val b: Int, val c: Int, val d: BubuTone) { operator fun component1() = a; operator fun component2() = b; operator fun component3() = c; operator fun component4() = d }

// ============================================================================ D26 — counteroffer
data class CounterOfferState(val passengerFare: Double, val fare: Double, val sending: Boolean = false, val error: String? = null, val offline: Boolean = false, val route: Pair<String, String>? = null)
data class CounterOfferActions(val onBack: () -> Unit = {}, val onMinus: () -> Unit = {}, val onPlus: () -> Unit = {}, val onSend: () -> Unit = {})

@Composable
fun DriverCounterOfferContent(state: CounterOfferState, actions: CounterOfferActions) {
    BubuPage(
        stringResource(R.string.gd_counter_title), onBack = actions.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_counter_sub),
        footer = { BubuButton(stringResource(R.string.gd_counter_send), actions.onSend, loading = state.sending, enabled = !state.offline && FareStepper.isWithinBounds(state.fare, state.passengerFare), leadingIcon = "counteroffer") }
    ) {
        DriverOfflineStrip(state.offline)
        if (state.route != null) GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) { BubuRouteCard(state.route.first, state.route.second) }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            Text(stringResource(R.string.gd_passenger_offer), style = BubuType.bodySm)
            Text(money(state.passengerFare), style = BubuType.heading, modifier = Modifier.padding(bottom = 14.dp))
            BubuStepper(
                money(state.fare), actions.onMinus, actions.onPlus, canMinus = FareStepper.canDecrease(state.fare, state.passengerFare), canPlus = FareStepper.canIncrease(state.fare, state.passengerFare),
                minusDescription = stringResource(R.string.gd_decrease), plusDescription = stringResource(R.string.gd_increase),
                caption = stringResource(R.string.gd_counter_range, money(FareStepper.min(state.passengerFare).toDouble()), money(FareStepper.max(state.passengerFare).toDouble()))
            )
        }
        if (state.error != null) BubuInlineError(state.error)
        BubuNoticeBanner(stringResource(R.string.gd_counter_hint), BubuStatus.Info, icon = "info")
    }
}

// ============================================================================ D27 / D28 / D29 — waiting / accepted / rejected
data class CounterStatusState(val phase: CounterPhase, val fare: Double?, val error: String? = null)
data class CounterStatusActions(val onPrimary: () -> Unit = {}, val onSecondary: () -> Unit = {})

@Composable
fun DriverCounterStatusContent(state: CounterStatusState, actions: CounterStatusActions) {
    BubuPage(stringResource(R.string.gd_counter_title)) {
        Box(Modifier.height(32.dp))
        when (state.phase) {
            CounterPhase.ACCEPTED -> {
                BubuStatusHero("success_circle", stringResource(R.string.gd_counter_accepted), body = stringResource(R.string.gd_counter_accepted_body), tone = BubuTone.Success)
                if (state.fare != null) GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) { BubuInfoRow(stringResource(R.string.gd_agreed_fare), money(state.fare), emphasize = true) }
                BubuButton(stringResource(R.string.gd_go_to_pickup), actions.onPrimary, trailingIcon = "chevron_right")
            }
            CounterPhase.REJECTED -> {
                BubuStatusHero("reject", stringResource(R.string.gd_counter_rejected), body = stringResource(R.string.gd_counter_rejected_body), tone = BubuTone.Danger)
                BubuButton(stringResource(R.string.gd_back_to_requests), actions.onPrimary)
            }
            CounterPhase.FAILED -> {
                BubuStatusHero("error_circle", stringResource(R.string.gd_counter_failed), body = state.error ?: stringResource(R.string.gd_err_generic), tone = BubuTone.Danger)
                BubuButton(stringResource(R.string.gd_retry), actions.onPrimary)
            }
            else -> {
                BubuStatusHero("clock", stringResource(R.string.gd_counter_waiting), body = stringResource(R.string.gd_counter_waiting_body), tone = BubuTone.Info)
                if (state.fare != null) GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) { BubuInfoRow(stringResource(R.string.gd_your_offer), money(state.fare), emphasize = true) }
                BubuSpinnerRow()
                BubuButton(stringResource(R.string.gd_back_to_requests), actions.onPrimary, style = BubuButtonStyle.Glass)
            }
        }
        if (state.phase == CounterPhase.ACCEPTED || state.phase == CounterPhase.REJECTED) BubuButton(stringResource(R.string.gd_home), actions.onSecondary, style = BubuButtonStyle.Glass)
    }
}

@Composable
private fun BubuSpinnerRow() { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BubuSpinner(size = 30.dp) } }
