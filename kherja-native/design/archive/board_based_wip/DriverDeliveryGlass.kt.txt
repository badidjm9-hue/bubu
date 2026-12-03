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
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.ui.glass.*

/** Pure rules for the delivery lifecycle (unit-tested). */
object DeliveryLogic {
    enum class Action { ADVANCE, ENTER_PIN, NONE }
    data class Primary(val labelRes: Int, val action: Action, val step: Int)

    /** Maps (kind, server status/stage) to the single next action and the timeline step (0..3). */
    fun primary(kind: String, status: String): Primary = when (kind) {
        "goods" -> when (status) {
            "matched" -> Primary(R.string.gd_job_confirm_pickup, Action.ADVANCE, 0)
            "picked_up" -> Primary(R.string.gd_job_start_delivery, Action.ADVANCE, 1)
            "in_transit" -> Primary(R.string.gd_job_enter_pin, Action.ENTER_PIN, 2)
            else -> Primary(R.string.gd_done, Action.NONE, 3)
        }
        "food" -> when (status) {
            "confirmed" -> Primary(R.string.gd_job_at_restaurant, Action.ADVANCE, 0)
            "preparing" -> Primary(R.string.gd_job_order_ready, Action.ADVANCE, 0)
            "ready" -> Primary(R.string.gd_job_confirm_pickup, Action.ADVANCE, 1)
            "picked_up" -> Primary(R.string.gd_job_enter_pin, Action.ENTER_PIN, 2)
            else -> Primary(R.string.gd_done, Action.NONE, 3)
        }
        else -> when (status) { // parcel: current_stage wire value
            "created" -> Primary(R.string.gd_job_confirm_pickup, Action.ADVANCE, 0)
            "driver_assigned" -> Primary(R.string.gd_job_confirm_pickup, Action.ADVANCE, 0)
            "picked_up" -> Primary(R.string.gd_job_start_delivery, Action.ADVANCE, 1)
            "in_transit", "at_hub" -> Primary(R.string.gd_job_out_for_delivery, Action.ADVANCE, 2)
            "out_for_delivery" -> Primary(R.string.gd_job_enter_pin, Action.ENTER_PIN, 2)
            else -> Primary(R.string.gd_done, Action.NONE, 3)
        }
    }

    fun isValidPin(pin: String) = pin.length == 4 && pin.all { it.isDigit() }
}

@Composable
private fun kindLabel(kind: String) = stringResource(when (kind) { "food" -> R.string.gd_kind_food; "parcel" -> R.string.gd_kind_parcel; else -> R.string.gd_kind_goods })
private fun kindIcon(kind: String) = when (kind) { "food" -> "food_delivery"; "parcel" -> "parcel"; else -> "goods_delivery" }

// ============================================================================ D37 / D45 — delivery & parcel requests
data class DeliveryCardUi(
    val id: String, val kind: String, val title: String, val pickup: String, val dropoff: String, val feeDzd: Double?,
    val distanceKm: Double? = null, val status: String = "", val mine: Boolean = false, val detail: String? = null,
)
data class DeliveryListState(
    val tab: Int = 0, // 0 food, 1 goods, 2 parcels
    val loading: Boolean = false, val error: Boolean = false, val offline: Boolean = false, val items: List<DeliveryCardUi> = emptyList(),
    val blockedDzd: Double? = null, val approval: DriverApprovalStatus = DriverApprovalStatus.APPROVED, val busyId: String? = null, val actionError: String? = null,
)
data class DeliveryListActions(
    val onBack: () -> Unit = {}, val onTab: (Int) -> Unit = {}, val onOpen: (DeliveryCardUi) -> Unit = {}, val onAccept: (DeliveryCardUi) -> Unit = {},
    val onRetry: () -> Unit = {}, val onPay: () -> Unit = {}, val onDocuments: () -> Unit = {},
)

@Composable
fun DriverDeliveryListContent(s: DeliveryListState, a: DeliveryListActions) {
    BubuPage(stringResource(R.string.gd_deliveries_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back), subtitle = stringResource(R.string.gd_deliveries_sub)) {
        BubuSegmentedTabs(listOf(stringResource(R.string.gd_kind_food), stringResource(R.string.gd_kind_goods), stringResource(R.string.gd_kind_parcel)), s.tab, a.onTab)
        DriverOfflineStrip(s.offline)
        if (s.actionError != null) BubuInlineError(s.actionError)
        when {
            s.blockedDzd != null -> {
                BubuStatusHero("payment_due", stringResource(R.string.gd_blocked_title), body = stringResource(R.string.gd_blocked_body, money(s.blockedDzd)), tone = BubuTone.Danger)
                BubuButton(stringResource(R.string.gd_pay_now), a.onPay, leadingIcon = "commission")
            }
            s.approval != DriverApprovalStatus.APPROVED -> {
                BubuStatusHero("pending_review", stringResource(R.string.gd_not_approved_title), body = stringResource(R.string.gd_not_approved_body), tone = BubuTone.Warning)
                BubuButton(stringResource(R.string.gd_open_documents), a.onDocuments, style = BubuButtonStyle.Glass)
            }
            s.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
            s.error -> ErrorState(stringResource(R.string.gd_load_failed), retryText = stringResource(R.string.gd_retry), onRetry = a.onRetry)
            s.items.isEmpty() -> EmptyState(stringResource(R.string.gd_deliveries_empty), body = stringResource(R.string.gd_deliveries_empty_body), actionText = stringResource(R.string.gd_refresh), onAction = a.onRetry, illustration = "parcel_box")
            else -> s.items.forEach { c ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { a.onOpen(c) }, contentPadding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassIconTile(kindIcon(c.kind), size = 44.dp)
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text(c.title, style = BubuType.label.copy(fontSize = androidx.compose.ui.unit.TextUnit(15f, androidx.compose.ui.unit.TextUnitType.Sp)), maxLines = 1)
                            if (c.distanceKm != null) Text(stringResource(R.string.gd_away_km, BubuFormat.distanceKm(c.distanceKm, bubuLang())), style = BubuType.caption)
                        }
                        if (c.feeDzd != null) AmountPill(money(c.feeDzd), positive = true)
                    }
                    BubuRouteCard(c.pickup, c.dropoff)
                    BubuButton(stringResource(if (c.mine) R.string.gd_continue_job else R.string.gd_accept), { if (c.mine) a.onOpen(c) else a.onAccept(c) }, loading = s.busyId == c.id, height = 48.dp, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

// ============================================================================ D38 / D39 / D46 — delivery details (food / goods / parcel)
data class DeliveryDetailState(val card: DeliveryCardUi? = null, val busy: Boolean = false, val error: String? = null, val offline: Boolean = false, val extraRows: List<Pair<String, String>> = emptyList())
data class DeliveryDetailActions(val onBack: () -> Unit = {}, val onAccept: () -> Unit = {}, val onDecline: () -> Unit = {})

@Composable
fun DriverDeliveryDetailContent(s: DeliveryDetailState, a: DeliveryDetailActions) {
    val c = s.card
    BubuPage(
        if (c != null) kindLabel(c.kind) else stringResource(R.string.gd_request_details), onBack = a.onBack, backDescription = stringResource(R.string.gd_back),
        footer = if (c == null) null else { { BubuButton(stringResource(if (c.mine) R.string.gd_continue_job else R.string.gd_accept), a.onAccept, loading = s.busy, enabled = !s.offline) } }
    ) {
        DriverOfflineStrip(s.offline)
        if (c == null) { SkeletonCard(lines = 4); return@BubuPage }
        if (s.error != null) BubuInlineError(s.error)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassIconTile(kindIcon(c.kind), size = 52.dp)
                Text(c.title, style = BubuType.heading, modifier = Modifier.weight(1f), maxLines = 2)
                if (c.feeDzd != null) Text(money(c.feeDzd), style = BubuType.price.copy(color = BubuColor.Blue))
            }
            BubuRouteCard(c.pickup, c.dropoff, pickupLabel = stringResource(R.string.gd_pickup), dropoffLabel = stringResource(R.string.gd_dropoff))
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            if (c.distanceKm != null) BubuInfoRow(stringResource(R.string.gd_distance_to_pickup), BubuFormat.distanceKm(c.distanceKm, bubuLang()))
            s.extraRows.forEach { (k, v) -> BubuInfoRow(k, v) }
            if (c.detail != null) BubuInfoRow(stringResource(R.string.gd_details), c.detail)
            BubuInfoRow(stringResource(R.string.gd_payment), stringResource(R.string.gd_cash))
        }
        BubuNoticeBanner(stringResource(R.string.gd_pin_only_note), BubuStatus.Info, icon = "pin_code")
    }
}

// ============================================================================ D41 / D42 / D43 — navigate / pickup / active delivery
data class ActiveDeliveryState(
    val card: DeliveryCardUi, val primary: DeliveryLogic.Primary, val busy: Boolean = false, val error: Boolean = false, val offline: Boolean = false,
    val recipient: String? = null, val recipientPhone: String? = null,
)
data class ActiveDeliveryActions(
    val onBack: () -> Unit = {}, val onPrimary: () -> Unit = {}, val onNavigate: () -> Unit = {}, val onCall: () -> Unit = {}, val onSupport: () -> Unit = {},
)

@Composable
fun DriverActiveDeliveryContent(s: ActiveDeliveryState, a: ActiveDeliveryActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val step = s.primary.step
    BubuMapSheetLayout(
        onBack = a.onBack, backDescription = stringResource(R.string.gd_back), topEndIcon = "support", onTopEnd = a.onSupport, topEndDescription = stringResource(R.string.gd_support),
        map = { m -> BubuMapView(m, progress = 0.2f + step * 0.25f, previewChip = stringResource(R.string.gd_map_preview), liveMap = liveMap) },
    ) {
        DriverOfflineStrip(s.offline)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(if (step == 0) R.string.gd_job_to_pickup else if (step == 1) R.string.gd_job_to_customer else R.string.gd_job_arriving), style = BubuType.heading, modifier = Modifier.weight(1f))
            if (s.card.feeDzd != null) AmountPill(money(s.card.feeDzd), positive = true)
        }
        if (s.recipient != null) BubuDriverCard(s.recipient, stringResource(R.string.gd_recipient), onCall = s.recipientPhone?.let { a.onCall }, callDescription = stringResource(R.string.gd_call))
        BubuRouteCard(s.card.pickup, s.card.dropoff, pickupLabel = stringResource(R.string.gd_pickup), dropoffLabel = stringResource(R.string.gd_dropoff))
        BubuTimeline(listOf(
            TimelineStep(stringResource(R.string.gd_tl_accepted), done = true),
            TimelineStep(stringResource(R.string.gd_tl_pickup), done = step > 0, current = step == 0),
            TimelineStep(stringResource(R.string.gd_tl_transit), done = step > 1, current = step == 1),
            TimelineStep(stringResource(R.string.gd_tl_pin), done = step > 2, current = step == 2),
        ))
        if (s.error) BubuInlineError(stringResource(R.string.gd_job_advance_failed))
        if (s.primary.action != DeliveryLogic.Action.NONE) BubuButton(stringResource(s.primary.labelRes), a.onPrimary, loading = s.busy, enabled = !s.offline, leadingIcon = if (s.primary.action == DeliveryLogic.Action.ENTER_PIN) "pin_code" else null)
        BubuButton(stringResource(R.string.gd_open_maps), a.onNavigate, style = BubuButtonStyle.Glass, leadingIcon = "navigation", height = 48.dp)
    }
}

// ============================================================================ D49 — PIN verification (PIN ONLY, never QR)
data class DeliveryPinState(val pin: String = "", val busy: Boolean = false, val wrong: Boolean = false, val locked: Boolean = false, val offline: Boolean = false, val recipient: String? = null)
data class DeliveryPinActions(val onBack: () -> Unit = {}, val onPin: (String) -> Unit = {}, val onConfirm: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun DriverDeliveryPinContent(s: DeliveryPinState, a: DeliveryPinActions) {
    BubuPage(
        stringResource(R.string.gd_pin_title), onBack = a.onBack, backDescription = stringResource(R.string.gd_back),
        footer = { BubuButton(stringResource(R.string.gd_pin_confirm), a.onConfirm, loading = s.busy, enabled = DeliveryLogic.isValidPin(s.pin) && !s.locked && !s.offline, leadingIcon = "verified") }
    ) {
        DriverOfflineStrip(s.offline)
        Box(Modifier.height(8.dp))
        BubuStatusHero("parcel_pin", stringResource(R.string.gd_pin_headline), body = stringResource(R.string.gd_pin_body), tone = BubuTone.Info)
        BubuCodeBoxes(s.pin, a.onPin, error = s.wrong || s.locked, enabled = !s.locked)
        if (s.wrong) BubuInlineError(stringResource(R.string.gd_pin_wrong))
        if (s.locked) {
            BubuNoticeBanner(stringResource(R.string.gd_pin_locked), BubuStatus.Danger, icon = "lock", actionText = stringResource(R.string.gd_support), onAction = a.onSupport)
        }
        BubuNoticeBanner(stringResource(R.string.gd_pin_attempts), BubuStatus.Info, icon = "info")
    }
}

// ============================================================================ D44 / D50 — delivery / parcel completed
data class DeliveryCompletedState(val kind: String, val feeDzd: Double?, val title: String? = null)
data class DeliveryCompletedActions(val onHome: () -> Unit = {}, val onHistory: () -> Unit = {})

@Composable
fun DriverDeliveryCompletedContent(s: DeliveryCompletedState, a: DeliveryCompletedActions) {
    BubuPage(stringResource(if (s.kind == "parcel") R.string.gd_parcel_completed else R.string.gd_delivery_completed)) {
        Box(Modifier.height(24.dp))
        BubuStatusHero("success_circle", stringResource(if (s.kind == "parcel") R.string.gd_parcel_completed else R.string.gd_delivery_completed), body = stringResource(R.string.gd_delivery_completed_body), tone = BubuTone.Success)
        if (s.feeDzd != null) BubuBalanceCard(stringResource(R.string.gd_you_earned), money(s.feeDzd))
        BubuNoticeBanner(stringResource(R.string.gd_cash_commission_note), BubuStatus.Info, icon = "commission")
        BubuButton(stringResource(R.string.gd_home), a.onHome)
        BubuButton(stringResource(R.string.gd_tab_deliveries), a.onHistory, style = BubuButtonStyle.Glass)
    }
}

/** Parcel stage helper for display (wire value). */
fun parcelStageWire(s: ParcelStage): String = when (s) {
    ParcelStage.CREATED -> "created"; ParcelStage.DRIVER_ASSIGNED -> "driver_assigned"; ParcelStage.PICKED_UP -> "picked_up"
    ParcelStage.IN_TRANSIT -> "in_transit"; ParcelStage.AT_HUB -> "at_hub"; ParcelStage.OUT_FOR_DELIVERY -> "out_for_delivery"; ParcelStage.DELIVERED -> "delivered"
}
