@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.motion.bubuMotion
import dz.kherja.app.ui.glass.motion.orSnap
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text

// ============================================================================ P40–P45 collapsed into ONE request screen
@Composable
fun parcelSizeLabel(s: ParcelSize) = stringResource(when (s) { ParcelSize.SMALL -> R.string.gp_size_small; ParcelSize.MEDIUM -> R.string.gp_size_medium; ParcelSize.LARGE -> R.string.gp_size_large })

@Composable
private fun parcelSizeHint(s: ParcelSize) = stringResource(when (s) { ParcelSize.SMALL -> R.string.rq_size_small_hint; ParcelSize.MEDIUM -> R.string.rq_size_medium_hint; ParcelSize.LARGE -> R.string.rq_size_large_hint })

/**
 * "Send a parcel" — everything on ONE screen (it used to be home + package + sender + recipient + price + confirm = 6 screens):
 * From (GPS by default) · To · size · who receives it · the server's price · ONE button.
 * The sender is the signed-in passenger (shown, never asked again).
 */
data class ParcelRequestUiState(
    val pickup: PlaceFieldController, val dropoff: PlaceFieldController,
    val saved: List<Pair<PlaceItem, dz.kherja.app.data.model.Place>> = emptyList(),
    val recipientName: String = "", val recipientPhone: String = "", val size: ParcelSize = ParcelSize.MEDIUM, val description: String = "",
    val senderName: String = "", val senderPhone: String = "",
    val estimateLoading: Boolean = false, val estimateError: Boolean = false, val priceDzd: Double? = null,
    val pickupError: Boolean = false, val dropoffError: Boolean = false, val nameError: Boolean = false, val phoneError: Boolean = false,
    val booking: Boolean = false, val bookFailed: Boolean = false, val offline: Boolean = false, val activeCount: Int = 0,
    val womenOption: Boolean = false, val preferWomen: Boolean = false, val womenNotAllowed: Boolean = false,
)
data class ParcelRequestActions(
    val onBack: () -> Unit = {}, val onMyLocation: () -> Unit = {}, val onSavedPick: (dz.kherja.app.data.model.Place) -> Unit = {},
    val onName: (String) -> Unit = {}, val onPhone: (String) -> Unit = {}, val onSize: (ParcelSize) -> Unit = {}, val onDescription: (String) -> Unit = {},
    val onRetryEstimate: () -> Unit = {}, val onSend: () -> Unit = {}, val onMyParcels: () -> Unit = {}, val onPreferWomen: (Boolean) -> Unit = {},
)

@Composable
fun ParcelRequestContent(state: ParcelRequestUiState, actions: ParcelRequestActions) {
    val canSend = !state.booking && !state.offline
    BubuPage(
        stringResource(R.string.gp_send_parcel), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            if (state.bookFailed) BubuInlineError(stringResource(R.string.gp_parcel_book_failed))
            BubuButton(stringResource(R.string.rq_parcel_send), actions.onSend, style = BubuButtonStyle.Primary, enabled = canSend && state.priceDzd != null && !state.estimateLoading, loading = state.booking, height = 60.dp, trailingIcon = "arrow_forward")
        }
    ) {
        OfflineStrip(state.offline)
        BubuEnterItem(0, Modifier.fillMaxWidth()) { NDRouteFields(state.pickup, state.dropoff, state.pickupError, state.dropoffError, state.saved, actions.onMyLocation, actions.onSavedPick) }
        BubuEnterItem(1, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BubuTextField(state.recipientName, actions.onName, label = stringResource(R.string.gp_recipient_name), placeholder = stringResource(R.string.gp_full_name_hint), leadingIcon = "person", minHeight = 56.dp,
                    error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
                BubuTextField(state.recipientPhone, actions.onPhone, label = stringResource(R.string.gp_recipient_phone), placeholder = "05 55 00 00 00", leadingIcon = "call", minHeight = 56.dp,
                    error = if (state.phoneError) stringResource(R.string.gp_phone_invalid) else null, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone))
            }
        }
        BubuEnterItem(2, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NDSectionTitle(stringResource(R.string.gp_parcel_size))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ParcelSize.values().forEach { sz -> SizeChoice(sz, sz == state.size, { actions.onSize(sz) }, Modifier.weight(1f)) }
                }
            }
        }
        BubuEnterItem(3, Modifier.fillMaxWidth()) {
            BubuTextField(state.description, actions.onDescription, label = stringResource(R.string.rq_parcel_content_optional), placeholder = stringResource(R.string.gp_parcel_content_hint), leadingIcon = "inventory_2", minHeight = 56.dp)
        }
        BubuEnterItem(4, Modifier.fillMaxWidth()) { PriceBlock(state, actions.onRetryEstimate) }
        if (state.senderName.isNotBlank()) Text(stringResource(R.string.rq_parcel_sender, state.senderName, state.senderPhone), style = BubuType.caption, modifier = Modifier.padding(horizontal = 4.dp))
        if (state.womenOption) WomenDriverCard(state.preferWomen, actions.onPreferWomen, state.womenNotAllowed)
        Text(stringResource(R.string.rq_parcel_pin_note), style = BubuType.caption, modifier = Modifier.padding(horizontal = 4.dp))
        BubuTextButton(if (state.activeCount > 0) stringResource(R.string.gs_view_active_parcels_n, state.activeCount) else stringResource(R.string.gs_view_active_parcels), actions.onMyParcels, Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp))
    }
}

/** Size card: white with a light outline; the selected one gets a 2 dp blue border, light blue fill and a springy scale. */
@Composable
private fun SizeChoice(sz: ParcelSize, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val label = parcelSizeLabel(sz)
    val reduced = bubuMotion().reduced
    val scale by animateFloatAsState(if (selected) 1.04f else 1f, spring<Float>(dampingRatio = 0.45f, stiffness = 420f).orSnap(reduced), label = "sizeScale")
    val iconSize = when (sz) { ParcelSize.SMALL -> 26.dp; ParcelSize.MEDIUM -> 30.dp; ParcelSize.LARGE -> 34.dp }
    Column(
        modifier.heightIn(min = 96.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(shape).background(if (selected) BubuColor.LightBlue else Color.White)
            .border(if (selected) 2.dp else 1.5.dp, if (selected) BubuColor.Blue else BubuColor.OutlineVariant, shape)
            .pressScale(onClick).semantics(mergeDescendants = true) { contentDescription = label; this.selected = selected }.padding(horizontal = 6.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        BubuIcon("inventory_2", size = iconSize, tint = if (selected) BubuColor.Blue else BubuColor.TextSecondary)
        Text(label, style = BubuType.label.copy(fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Bold), maxLines = 1)
        Text(parcelSizeHint(sz), style = BubuType.caption.copy(fontSize = 12.sp), textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** The server's price for this parcel: navy summary card only when there is one; loading / retry otherwise, nothing invented. */
@Composable
private fun PriceBlock(state: ParcelRequestUiState, onRetry: () -> Unit) {
    when {
        state.estimateLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.rq_parcel_price_loading), style = BubuType.bodySm) }
        state.estimateError -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.rq_parcel_price_error), style = BubuType.bodySm.copy(color = BubuColor.Danger), modifier = Modifier.weight(1f))
            BubuTextButton(stringResource(R.string.gp_retry), onRetry, Modifier.defaultMinSize(minHeight = 48.dp))
        }
        state.priceDzd != null -> NDSummaryCard(stringResource(R.string.rq_parcel_price), money(state.priceDzd), stringResource(R.string.rq_pay_cash))
        else -> Text(stringResource(R.string.rq_parcel_price_hint), style = BubuType.bodySm, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

// ============================================================================ P46 — tracking
data class ParcelTrackingUiState(
    val loading: Boolean = false, val error: Boolean = false, val stage: ParcelStage = ParcelStage.CREATED, val stageTimes: Map<ParcelStage, String> = emptyMap(),
    val pickup: String = "", val dropoff: String = "", val recipient: String = "", val priceDzd: Double = 0.0, val canCancel: Boolean = false,
    val pendingSync: Boolean = false, val cancelled: Boolean = false, val offline: Boolean = false, val cancelling: Boolean = false,
)
data class ParcelTrackingActions(val onBack: () -> Unit = {}, val onRefresh: () -> Unit = {}, val onCancel: () -> Unit = {}, val onShowPin: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun ParcelTrackingContent(state: ParcelTrackingUiState, actions: ParcelTrackingActions) {
    val live = !state.loading && !state.error && !state.cancelled
    NDHeroSheetPage(
        onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        trailingIcon = "support", trailingDescription = stringResource(R.string.gp_report_problem), onTrailing = actions.onSupport,
        hero = {
            NDHeroBadge("inventory_2")
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.gp_parcel_tracking), style = BubuType.title.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White), textAlign = TextAlign.Center)
            if (live) Text(stringResource(dz.kherja.app.ui.shared.parcelStageLabelRes(state.stage)), style = BubuType.label.copy(fontSize = 16.sp, color = BubuColor.BlueSoft), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        },
        footer = { if (live) BubuButton(stringResource(R.string.gp_show_pin), actions.onShowPin, height = 58.dp, leadingIcon = "pin") }
    ) {
        OfflineStrip(state.offline)
        if (state.pendingSync) BubuNoticeBanner(stringResource(R.string.gp_parcel_pending_sync), BubuStatus.Warning, icon = "offline")
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 4) }
                state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRefresh)
                state.cancelled -> dz.kherja.app.ui.glass.EmptyState(stringResource(R.string.gp_parcel_cancelled), body = stringResource(R.string.gp_parcel_cancelled_body), illustration = "empty_box")
                else -> {
                    BubuEnterItem(0, Modifier.fillMaxWidth()) {
                        val order = ParcelStage.specDisplayOrder
                        val cur = order.indexOf(state.stage)
                        BubuTimeline(order.mapIndexed { i, st ->
                            TimelineStep(stringResource(dz.kherja.app.ui.shared.parcelStageLabelRes(st)), state.stageTimes[st], done = i <= cur, current = i == cur)
                        })
                    }
                    BubuEnterItem(1, Modifier.fillMaxWidth()) {
                        NDSoftBlock(Modifier.padding(vertical = 0.dp)) {
                            Spacer(Modifier.height(8.dp))
                            NDRouteStatic(state.pickup, state.dropoff, stringResource(R.string.rq_from), stringResource(R.string.rq_to))
                            Spacer(Modifier.height(8.dp))
                            NDSoftRow(stringResource(R.string.gp_recipient_name), state.recipient)
                            NDSoftRow(stringResource(R.string.gp_total), money(state.priceDzd), bold = true)
                        }
                    }
                    BubuEnterItem(2, Modifier.fillMaxWidth()) { NDGreyPill(stringResource(R.string.gp_refresh), actions.onRefresh, icon = "refresh") }
                    if (state.canCancel) BubuButton(stringResource(R.string.gp_cancel_parcel), actions.onCancel, style = BubuButtonStyle.Destructive, height = 56.dp, loading = state.cancelling)
                }
            }
        }
    }
}

// ============================================================================ P47 — PIN (PIN only; never a QR)
enum class PinResult { NONE, CONFIRMED, QUEUED, WRONG }

data class ParcelPinUiState(
    val pin: String?, val entered: String = "", val submitting: Boolean = false, val result: PinResult = PinResult.NONE, val delivered: Boolean = false,
    /** p45 header: "Parcel #REF" + "area • price"; [pinLoading] while GET /parcels/:id/pin runs. */
    val title: String? = null, val subtitle: String? = null, val pinLoading: Boolean = false, val pinLength: Int = 4,
)
data class ParcelPinActions(
    val onBack: () -> Unit = {}, val onEntered: (String) -> Unit = {}, val onConfirm: () -> Unit = {}, val onDone: () -> Unit = {}, val onTrack: () -> Unit = {},
    val onCopy: () -> Unit = {}, val onShare: () -> Unit = {}, val onRetryPin: () -> Unit = {},
)

@Composable
fun ParcelPinContent(state: ParcelPinUiState, actions: ParcelPinActions) {
    // The old sender-side "confirm with the PIN" card is NOT shown: the server only lets the assigned courier
    // confirm (POST …/confirm-delivery returns 403 for the sender), so that form could never succeed.
    BubuPage(
        stringResource(R.string.v2_pin_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { if (state.delivered) BubuButton(stringResource(R.string.gp_done), actions.onDone, height = 58.dp, trailingIcon = "arrow_forward") else NDGreyPill(stringResource(R.string.gp_track_parcel), actions.onTrack, icon = "route") },
    ) {
        BubuEnterItem(0, Modifier.fillMaxWidth()) {
            dz.kherja.app.ui.screens.safety.DeliveryPinCard(
                dz.kherja.app.ui.screens.safety.DeliveryPinCardState(if (state.delivered) null else state.pin, state.pinLoading, state.title, state.subtitle),
                onCopy = actions.onCopy, onShare = actions.onShare, onRetry = actions.onRetryPin,
            )
        }
        if (state.delivered) BubuNoticeBanner(stringResource(R.string.gp_pin_confirmed), BubuStatus.Success, icon = "success_circle")
    }
}

// ============================================================================ P48 — parcel completed
data class ParcelDoneUiState(val recipient: String, val priceDzd: Double, val dateText: String? = null)
data class ParcelDoneActions(val onDone: () -> Unit = {}, val onRate: () -> Unit = {}, val onDetails: () -> Unit = {})

@Composable
fun ParcelDoneContent(state: ParcelDoneUiState, actions: ParcelDoneActions) {
    NDHeroSheetPage(
        onBack = null, backDescription = null,
        hero = {
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                NDSuccessRing()
                BubuConfetti(Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.gp_parcel_delivered), style = BubuType.title.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White), textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            NDMoney(money(state.priceDzd), 44.sp, 22.sp, Color.White, BubuColor.BlueSoft)
            Text(stringResource(R.string.gp_pay_cash), style = BubuType.body.copy(fontSize = 14.sp, color = NDMuted), modifier = Modifier.padding(top = 6.dp))
        },
        footer = { BubuButton(stringResource(R.string.gp_back_home), actions.onDone, height = 58.dp, trailingIcon = "arrow_forward") }
    ) {
        BubuEnterItem(0, Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF80868C), Color(0xFF111416)))), contentAlignment = Alignment.Center) {
                    BubuIcon("inventory_2", size = 26.dp, tint = Color.White)
                }
                Text(stringResource(R.string.gp_parcel_delivered_body, state.recipient), style = BubuType.body.copy(fontSize = 14.sp, color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
            }
        }
        BubuEnterItem(1, Modifier.fillMaxWidth()) {
            NDSoftBlock {
                NDSoftRow(stringResource(R.string.gp_recipient_name), state.recipient)
                if (state.dateText != null) NDSoftRow(stringResource(R.string.gp_date), state.dateText)
                NDSoftRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                NDSoftRow(stringResource(R.string.gp_total), money(state.priceDzd), bold = true)
            }
        }
        BubuEnterItem(2, Modifier.fillMaxWidth()) { NDGreyPill(stringResource(R.string.gp_view_details), actions.onDetails) }
    }
}

// ============================================================================ P53 / P54 — my parcels + details
data class ParcelListItem(val id: String, val title: String, val subtitle: String, val statusText: String, val status: BubuStatus, val priceDzd: Double)
data class ParcelListUiState(val loading: Boolean = false, val error: Boolean = false, val items: List<ParcelListItem> = emptyList(), val offline: Boolean = false)
data class ParcelListActions(val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {}, val onSend: () -> Unit = {})

@Composable
fun ParcelListBody(state: ParcelListUiState, actions: ParcelListActions) {
    OfflineStrip(state.offline)
    Reveal(state.loading) {
        when {
            state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
            state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
            state.items.isEmpty() -> EmptyState(stringResource(R.string.gp_parcels_empty), body = stringResource(R.string.gp_parcels_empty_body), actionText = stringResource(R.string.gp_send_parcel), onAction = actions.onSend, illustration = "parcels_stack")
            else -> state.items.forEachIndexed { i, p ->
                BubuEnterItem(i, Modifier.fillMaxWidth()) {
                    NDListCard(p.title, p.subtitle, "inventory_2", onClick = { actions.onOpen(p.id) }, trailing = {
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            StatusBadge(p.statusText, p.status)
                            Text(money(p.priceDzd), style = BubuType.label.copy(fontSize = 14.sp))
                        }
                    })
                }
            }
        }
    }
}

data class ParcelDetailsUiState(
    val loading: Boolean = false, val error: Boolean = false, val pickup: String = "", val dropoff: String = "", val recipient: String = "", val recipientPhone: String = "",
    val size: ParcelSize = ParcelSize.MEDIUM, val weightKg: Double = 0.0, val description: String? = null, val priceDzd: Double = 0.0, val statusText: String = "", val status: BubuStatus = BubuStatus.Info,
    val created: String? = null, val canCancel: Boolean = false, val cancelling: Boolean = false,
)
data class ParcelDetailsActions(val onBack: () -> Unit = {}, val onTrack: () -> Unit = {}, val onCancel: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun ParcelDetailsContent(state: ParcelDetailsUiState, actions: ParcelDetailsActions) {
    BubuPage(stringResource(R.string.gp_parcel_details), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { if (!state.loading && !state.error) BubuButton(stringResource(R.string.gp_track_parcel), actions.onTrack, height = 58.dp, trailingIcon = "arrow_forward") }) {
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
                state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                else -> {
                    BubuEnterItem(0, Modifier.fillMaxWidth()) {
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(stringResource(R.string.gp_status), style = BubuType.section.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.weight(1f))
                                StatusBadge(state.statusText, state.status)
                            }
                            Spacer(Modifier.height(14.dp))
                            NDRouteStatic(state.pickup, state.dropoff, stringResource(R.string.rq_from), stringResource(R.string.rq_to))
                        }
                    }
                    BubuEnterItem(1, Modifier.fillMaxWidth()) {
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                            NDSoftRow(stringResource(R.string.gp_recipient_name), state.recipient)
                            NDSoftRow(stringResource(R.string.gp_recipient_phone), state.recipientPhone)
                            NDSoftRow(stringResource(R.string.gp_parcel_size), parcelSizeLabel(state.size))
                            NDSoftRow(stringResource(R.string.gp_parcel_weight), stringResource(R.string.gp_kg_value, state.weightKg.toString()))
                            if (!state.description.isNullOrBlank()) NDSoftRow(stringResource(R.string.gp_parcel_content), state.description)
                            if (state.created != null) NDSoftRow(stringResource(R.string.gp_date), state.created)
                            NDSoftRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                        }
                    }
                    BubuEnterItem(2, Modifier.fillMaxWidth()) { NDSummaryCard(stringResource(R.string.gp_total), money(state.priceDzd), null) }
                    if (state.canCancel) BubuButton(stringResource(R.string.gp_cancel_parcel), actions.onCancel, style = BubuButtonStyle.Destructive, height = 56.dp, loading = state.cancelling)
                    BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
