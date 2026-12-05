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
            PriceLine(state, actions.onRetryEstimate)
            BubuButton(stringResource(R.string.rq_parcel_send), actions.onSend, enabled = canSend && state.priceDzd != null && !state.estimateLoading, loading = state.booking, height = 56.dp, trailingIcon = "chevron_right")
        }
    ) {
        OfflineStrip(state.offline)
        PlaceField(state.pickup, stringResource(R.string.rq_from), stringResource(R.string.gp_pickup_hint), "location_on", error = if (state.pickupError) stringResource(R.string.gp_location_required) else null,
            onMyLocation = actions.onMyLocation, myLocationDescription = stringResource(R.string.rq_use_my_location))
        PlaceField(state.dropoff, stringResource(R.string.rq_to), stringResource(R.string.rq_where_hint), "navigation", error = if (state.dropoffError) stringResource(R.string.gp_location_required) else null)
        if (state.dropoff.text.isEmpty()) SavedPlaceChips(state.saved, actions.onSavedPick)
        SectionHeader(stringResource(R.string.gp_parcel_size))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParcelSize.values().forEach { sz -> SizeChoice(sz, sz == state.size, { actions.onSize(sz) }, Modifier.weight(1f)) }
        }
        BubuTextField(state.recipientName, actions.onName, label = stringResource(R.string.gp_recipient_name), placeholder = stringResource(R.string.gp_full_name_hint), leadingIcon = "person", minHeight = 56.dp,
            error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
        BubuTextField(state.recipientPhone, actions.onPhone, label = stringResource(R.string.gp_recipient_phone), placeholder = "05 55 00 00 00", leadingIcon = "call", minHeight = 56.dp,
            error = if (state.phoneError) stringResource(R.string.gp_phone_invalid) else null, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone))
        BubuTextField(state.description, actions.onDescription, label = stringResource(R.string.rq_parcel_content_optional), placeholder = stringResource(R.string.gp_parcel_content_hint), leadingIcon = "inventory_2", minHeight = 56.dp)
        if (state.senderName.isNotBlank()) Text(stringResource(R.string.rq_parcel_sender, state.senderName, state.senderPhone), style = BubuType.bodySm)
        if (state.womenOption) WomenDriverCard(state.preferWomen, actions.onPreferWomen, state.womenNotAllowed)
        BubuNoticeBanner(stringResource(R.string.rq_parcel_pin_note), BubuStatus.Info, icon = "pin")
        BubuTextButton(if (state.activeCount > 0) stringResource(R.string.gs_view_active_parcels_n, state.activeCount) else stringResource(R.string.gs_view_active_parcels), actions.onMyParcels, Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp))
    }
}

@Composable
private fun SizeChoice(sz: ParcelSize, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Md)
    val label = parcelSizeLabel(sz)
    Column(
        modifier.defaultMinSize(minHeight = 72.dp).clip(shape).background(if (selected) BubuColor.LightBlue else Color.White)
            .border(if (selected) 2.dp else 1.dp, if (selected) BubuColor.Blue else BubuColor.OutlineVariant.copy(alpha = 0.6f), shape)
            .pressScale(onClick).semantics(mergeDescendants = true) { contentDescription = label }.padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(label, style = BubuType.label, maxLines = 1)
        Text(parcelSizeHint(sz), style = BubuType.caption, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** The server's price for this parcel (estimate) — loading skeleton, retry on error, nothing invented. */
@Composable
private fun PriceLine(state: ParcelRequestUiState, onRetry: () -> Unit) {
    when {
        state.estimateLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.rq_parcel_price_loading), style = BubuType.bodySm) }
        state.estimateError -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.rq_parcel_price_error), style = BubuType.bodySm.copy(color = BubuColor.Burgundy), modifier = Modifier.weight(1f))
            BubuTextButton(stringResource(R.string.gp_retry), onRetry, Modifier.defaultMinSize(minHeight = 48.dp))
        }
        state.priceDzd != null -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rq_parcel_price), style = BubuType.label)
                Text(stringResource(R.string.rq_pay_cash), style = BubuType.caption)
            }
            Text(money(state.priceDzd), style = BubuType.price.copy(color = BubuColor.Navy))
        }
        else -> Text(stringResource(R.string.rq_parcel_price_hint), style = BubuType.bodySm)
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
    BubuPage(
        stringResource(R.string.gp_parcel_tracking), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), trailingIcon = "support", onTrailing = actions.onSupport,
        footer = { if (!state.loading && !state.error && !state.cancelled) BubuButton(stringResource(R.string.gp_show_pin), actions.onShowPin, leadingIcon = "pin_code") }
    ) {
        OfflineStrip(state.offline)
        if (state.pendingSync) BubuNoticeBanner(stringResource(R.string.gp_parcel_pending_sync), BubuStatus.Warning, icon = "offline")
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 4) }
              state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRefresh)
              state.cancelled -> dz.kherja.app.ui.glass.EmptyState(stringResource(R.string.gp_parcel_cancelled), body = stringResource(R.string.gp_parcel_cancelled_body), illustration = "empty_box")
              else -> {
                  BubuIllustration("photo_courier_panel", Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(BubuRadius.Card)), ContentScale.Crop)
                  GlassCard(Modifier.fillMaxWidth()) {
                      val order = ParcelStage.specDisplayOrder
                      val cur = order.indexOf(state.stage)
                      BubuTimeline(order.mapIndexed { i, st ->
                          TimelineStep(stringResource(dz.kherja.app.ui.shared.parcelStageLabelRes(st)), state.stageTimes[st], done = i <= cur, current = i == cur)
                      })
                  }
                  GlassCard(Modifier.fillMaxWidth()) {
                      BubuRouteCard(state.pickup, state.dropoff)
                      BubuDivider(Modifier.padding(vertical = 6.dp))
                      BubuInfoRow(stringResource(R.string.gp_recipient_name), state.recipient)
                      BubuInfoRow(stringResource(R.string.gp_total), money(state.priceDzd), emphasize = true)
                  }
                  BubuButton(stringResource(R.string.gp_refresh), actions.onRefresh, style = BubuButtonStyle.Glass, height = 48.dp)
                  if (state.canCancel) BubuButton(stringResource(R.string.gp_cancel_parcel), actions.onCancel, style = BubuButtonStyle.Destructive, height = 48.dp, loading = state.cancelling)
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
    // design-reference p45: centred title + pin badge, parcel header card, PIN card, "Copy Delivery PIN".
    // The old sender-side "confirm with the PIN" card is NOT shown: the server only lets the assigned courier
    // confirm (POST …/confirm-delivery returns 403 for the sender), so that form could never succeed.
    StitchPage(
        header = { StitchHeader(actions.onBack, stringResource(R.string.gp_back), title = stringResource(R.string.v2_pin_title), endIcon = "pin", onEnd = {}, endDescription = stringResource(R.string.v2_pin_title)) },
        footer = { if (state.delivered) BubuButton(stringResource(R.string.gp_done), actions.onDone) else BubuButton(stringResource(R.string.gp_track_parcel), actions.onTrack, style = BubuButtonStyle.Glass, leadingIcon = "tracking", height = 48.dp) },
    ) {
        dz.kherja.app.ui.screens.safety.DeliveryPinCard(
            dz.kherja.app.ui.screens.safety.DeliveryPinCardState(if (state.delivered) null else state.pin, state.pinLoading, state.title, state.subtitle),
            onCopy = actions.onCopy, onShare = actions.onShare, onRetry = actions.onRetryPin,
        )
        if (state.delivered) BubuNoticeBanner(stringResource(R.string.gp_pin_confirmed), BubuStatus.Success, icon = "success_circle")
    }
}

// ============================================================================ P48 — parcel completed
data class ParcelDoneUiState(val recipient: String, val priceDzd: Double, val dateText: String? = null)
data class ParcelDoneActions(val onDone: () -> Unit = {}, val onRate: () -> Unit = {}, val onDetails: () -> Unit = {})

@Composable
fun ParcelDoneContent(state: ParcelDoneUiState, actions: ParcelDoneActions) {
    BubuPage(stringResource(R.string.gp_parcel_delivered), footer = { BubuButton(stringResource(R.string.gp_back_home), actions.onDone) }) {
        SuccessState(stringResource(R.string.gp_parcel_delivered), body = stringResource(R.string.gp_parcel_delivered_body, state.recipient))
        GlassCard(Modifier.fillMaxWidth()) {
            BubuInfoRow(stringResource(R.string.gp_recipient_name), state.recipient)
            if (state.dateText != null) BubuInfoRow(stringResource(R.string.gp_date), state.dateText)
            BubuInfoRow(stringResource(R.string.gp_total), money(state.priceDzd), emphasize = true)
            BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
        }
        BubuButton(stringResource(R.string.gp_view_details), actions.onDetails, style = BubuButtonStyle.Glass, height = 48.dp)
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
          else -> state.items.forEach { p ->
              GlassListRow(p.title, subtitle = p.subtitle, icon = "parcel", onClick = { actions.onOpen(p.id) }, trailing = {
                  Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) { StatusBadge(p.statusText, p.status); Text(money(p.priceDzd), style = BubuType.priceSm) }
              })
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
        footer = { if (!state.loading && !state.error) BubuButton(stringResource(R.string.gp_track_parcel), actions.onTrack, leadingIcon = "tracking") }) {
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
              state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              else -> {
                  GlassCard(Modifier.fillMaxWidth()) {
                      Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.gp_status), style = BubuType.label, modifier = Modifier.weight(1f)); StatusBadge(state.statusText, state.status) }
                      BubuDivider(Modifier.padding(vertical = 8.dp))
                      BubuRouteCard(state.pickup, state.dropoff)
                  }
                  GlassCard(Modifier.fillMaxWidth()) {
                      BubuInfoRow(stringResource(R.string.gp_recipient_name), state.recipient)
                      BubuInfoRow(stringResource(R.string.gp_recipient_phone), state.recipientPhone)
                      BubuInfoRow(stringResource(R.string.gp_parcel_size), parcelSizeLabel(state.size))
                      BubuInfoRow(stringResource(R.string.gp_parcel_weight), stringResource(R.string.gp_kg_value, state.weightKg.toString()))
                      if (!state.description.isNullOrBlank()) BubuInfoRow(stringResource(R.string.gp_parcel_content), state.description)
                      if (state.created != null) BubuInfoRow(stringResource(R.string.gp_date), state.created)
                      BubuDivider(Modifier.padding(vertical = 6.dp))
                      BubuInfoRow(stringResource(R.string.gp_total), money(state.priceDzd), emphasize = true)
                      BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                  }
                  if (state.canCancel) BubuButton(stringResource(R.string.gp_cancel_parcel), actions.onCancel, style = BubuButtonStyle.Destructive, height = 48.dp, loading = state.cancelling)
                  BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}
