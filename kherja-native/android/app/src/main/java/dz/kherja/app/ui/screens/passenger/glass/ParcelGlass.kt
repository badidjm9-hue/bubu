@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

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

// ============================================================================ P40 — parcel home (Stitch p40_parcel_home)
data class ParcelHomeUiState(val activeCount: Int = 0, val offline: Boolean = false)
data class ParcelHomeActions(val onBack: () -> Unit = {}, val onSend: () -> Unit = {}, val onMyParcels: () -> Unit = {})

@Composable
fun ParcelHomeContent(state: ParcelHomeUiState, actions: ParcelHomeActions) {
    StitchPage(
        gap = 16.dp,
        header = { StitchHeader(actions.onBack, stringResource(R.string.gp_back), title = stringResource(R.string.gp_parcels_title)) },
        footer = { BubuTextButton(if (state.activeCount > 0) stringResource(R.string.gs_view_active_parcels_n, state.activeCount) else stringResource(R.string.gs_view_active_parcels), actions.onMyParcels, modifier = Modifier.fillMaxWidth()) },
    ) {
        OfflineStrip(state.offline)
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            BubuIllustration("photo_parcel_panel", Modifier.fillMaxWidth().height(192.dp).clip(RoundedCornerShape(BubuRadius.Lg)), ContentScale.Crop)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.gs_parcels_hero_title), style = BubuType.heading, textAlign = TextAlign.Center)
                Text(stringResource(R.string.gs_parcels_hero_sub), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            BubuButton(stringResource(R.string.gp_send_parcel), actions.onSend, trailingIcon = "arrow_forward")
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StitchIconBox("pin", size = 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.gs_pin_handover_title), style = BubuType.section.copy(fontSize = 17.sp))
                    Text(stringResource(R.string.gs_pin_handover_body), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                }
            }
        }
    }
}

// ============================================================================ P41 — package + route
data class ParcelPackageUiState(
    val pickup: String = "", val dropoff: String = "", val size: ParcelSize = ParcelSize.MEDIUM, val weightKg: Double = 0.5,
    val description: String = "", val pickupError: Boolean = false, val dropoffError: Boolean = false,
)
data class ParcelPackageActions(
    val onBack: () -> Unit = {}, val onPickup: (String) -> Unit = {}, val onDropoff: (String) -> Unit = {}, val onSize: (ParcelSize) -> Unit = {},
    val onWeightMinus: () -> Unit = {}, val onWeightPlus: () -> Unit = {}, val onDescription: (String) -> Unit = {}, val onNext: () -> Unit = {},
)

@Composable
fun parcelSizeLabel(s: ParcelSize) = stringResource(when (s) { ParcelSize.SMALL -> R.string.gp_size_small; ParcelSize.MEDIUM -> R.string.gp_size_medium; ParcelSize.LARGE -> R.string.gp_size_large })

@Composable
fun ParcelPackageContent(state: ParcelPackageUiState, actions: ParcelPackageActions) {
    BubuPage(
        stringResource(R.string.gp_send_parcel), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_step_n_of, 1, 4),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, trailingIcon = "chevron_right") }
    ) {
        BubuTextField(state.pickup, actions.onPickup, label = stringResource(R.string.gp_pickup_title), placeholder = stringResource(R.string.gp_pickup_hint), leadingIcon = "pickup_location", error = if (state.pickupError) stringResource(R.string.gp_location_required) else null)
        BubuTextField(state.dropoff, actions.onDropoff, label = stringResource(R.string.gp_dropoff_title), placeholder = stringResource(R.string.gp_destination_hint), leadingIcon = "destination", error = if (state.dropoffError) stringResource(R.string.gp_location_required) else null)
        SectionHeader(stringResource(R.string.gp_parcel_size))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ParcelSize.values().forEach { BubuChoiceChip(parcelSizeLabel(it), it == state.size, { actions.onSize(it) }) } }
        SectionHeader(stringResource(R.string.gp_parcel_weight))
        BubuStepper(stringResource(R.string.gp_kg_value, state.weightKg.toString()), actions.onWeightMinus, actions.onWeightPlus, canMinus = state.weightKg > 0.1, canPlus = state.weightKg < 30.0)
        BubuTextField(state.description, actions.onDescription, label = stringResource(R.string.gp_parcel_content), placeholder = stringResource(R.string.gp_parcel_content_hint), leadingIcon = "parcel")
    }
}

// ============================================================================ P42 — sender
data class ParcelSenderUiState(val name: String, val phone: String, val pickup: String)
data class ParcelSenderActions(val onBack: () -> Unit = {}, val onNext: () -> Unit = {}, val onEditPickup: () -> Unit = {})

@Composable
fun ParcelSenderContent(state: ParcelSenderUiState, actions: ParcelSenderActions) {
    BubuPage(
        stringResource(R.string.gp_sender_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_step_n_of, 2, 4),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, trailingIcon = "chevron_right") }
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BubuAvatar(state.name, size = 56.dp)
                Column { Text(state.name, style = BubuType.section); Text(state.phone, style = BubuType.bodySm) }
            }
        }
        GlassCard(Modifier.fillMaxWidth()) { BubuInfoRow(stringResource(R.string.gp_pickup_title), state.pickup) }
        BubuTextButton(stringResource(R.string.gp_change_pickup), actions.onEditPickup)
        BubuNoticeBanner(stringResource(R.string.gp_sender_note), BubuStatus.Info, icon = "info")
    }
}

// ============================================================================ P43 — recipient
data class ParcelRecipientUiState(val name: String = "", val phone: String = "", val nameError: Boolean = false, val phoneError: Boolean = false)
data class ParcelRecipientActions(val onBack: () -> Unit = {}, val onName: (String) -> Unit = {}, val onPhone: (String) -> Unit = {}, val onNext: () -> Unit = {})

@Composable
fun ParcelRecipientContent(state: ParcelRecipientUiState, actions: ParcelRecipientActions) {
    BubuPage(
        stringResource(R.string.gp_recipient_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_step_n_of, 3, 4),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, trailingIcon = "chevron_right") }
    ) {
        BubuTextField(state.name, actions.onName, label = stringResource(R.string.gp_recipient_name), placeholder = stringResource(R.string.gp_full_name_hint), leadingIcon = "profile", error = if (state.nameError) stringResource(R.string.gp_name_invalid) else null)
        BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gp_recipient_phone), placeholder = "05 55 00 00 00", leadingIcon = "phone", error = if (state.phoneError) stringResource(R.string.gp_phone_invalid) else null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone))
        BubuNoticeBanner(stringResource(R.string.gp_recipient_note), BubuStatus.Info, icon = "pin_code")
    }
}

// ============================================================================ P44 — price (server estimate only)
data class ParcelPriceUiState(
    val pickup: String, val dropoff: String, val size: ParcelSize, val weightKg: Double,
    val loading: Boolean = false, val error: Boolean = false, val priceDzd: Double? = null, val offline: Boolean = false,
)
data class ParcelPriceActions(val onBack: () -> Unit = {}, val onNext: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun ParcelPriceContent(state: ParcelPriceUiState, actions: ParcelPriceActions) {
    BubuPage(
        stringResource(R.string.gp_price_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_step_n_of, 4, 4),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, enabled = state.priceDzd != null && !state.loading, trailingIcon = "chevron_right") }
    ) {
        OfflineStrip(state.offline)
        when {
            state.loading -> { SkeletonCard(lines = 3) }
            state.error || state.priceDzd == null -> ErrorState(stringResource(R.string.gp_parcel_price_error), body = stringResource(R.string.gp_parcel_price_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
            else -> {
                BubuBalanceCard(stringResource(R.string.gp_parcel_price_label), money(state.priceDzd))
                GlassCard(Modifier.fillMaxWidth()) {
                    BubuRouteCard(state.pickup, state.dropoff)
                    BubuDivider(Modifier.padding(vertical = 6.dp))
                    BubuInfoRow(stringResource(R.string.gp_parcel_size), parcelSizeLabel(state.size))
                    BubuInfoRow(stringResource(R.string.gp_parcel_weight), stringResource(R.string.gp_kg_value, state.weightKg.toString()))
                    BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                }
                Text(stringResource(R.string.gp_parcel_price_note), style = BubuType.caption)
            }
        }
    }
}

// ============================================================================ P45 — confirmation
data class ParcelConfirmUiState(
    val pickup: String, val dropoff: String, val recipient: String, val recipientPhone: String, val size: ParcelSize, val weightKg: Double,
    val priceDzd: Double, val submitting: Boolean = false, val error: Boolean = false, val offline: Boolean = false,
)
data class ParcelConfirmActions(val onBack: () -> Unit = {}, val onConfirm: () -> Unit = {}, val onEdit: () -> Unit = {})

@Composable
fun ParcelConfirmContent(state: ParcelConfirmUiState, actions: ParcelConfirmActions) {
    BubuPage(
        stringResource(R.string.gp_confirm_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gp_confirm_parcel), actions.onConfirm, loading = state.submitting, trailingIcon = "chevron_right") }
    ) {
        OfflineStrip(state.offline)
        GlassCard(Modifier.fillMaxWidth()) {
            BubuRouteCard(state.pickup, state.dropoff)
            BubuDivider(Modifier.padding(vertical = 6.dp))
            BubuInfoRow(stringResource(R.string.gp_recipient_name), state.recipient)
            BubuInfoRow(stringResource(R.string.gp_recipient_phone), state.recipientPhone)
            BubuInfoRow(stringResource(R.string.gp_parcel_size), parcelSizeLabel(state.size))
            BubuInfoRow(stringResource(R.string.gp_parcel_weight), stringResource(R.string.gp_kg_value, state.weightKg.toString()))
            BubuDivider(Modifier.padding(vertical = 6.dp))
            BubuInfoRow(stringResource(R.string.gp_total), money(state.priceDzd), emphasize = true)
        }
        BubuNoticeBanner(stringResource(R.string.gp_pin_notice), BubuStatus.Info, icon = "pin_code")
        BubuTextButton(stringResource(R.string.gp_edit_details), actions.onEdit, modifier = Modifier.fillMaxWidth())
        if (state.error) BubuInlineError(stringResource(R.string.gp_parcel_book_failed))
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

// ============================================================================ P47 — PIN (PIN only; never a QR)
enum class PinResult { NONE, CONFIRMED, QUEUED, WRONG }

data class ParcelPinUiState(val pin: String?, val entered: String = "", val submitting: Boolean = false, val result: PinResult = PinResult.NONE, val delivered: Boolean = false)
data class ParcelPinActions(val onBack: () -> Unit = {}, val onEntered: (String) -> Unit = {}, val onConfirm: () -> Unit = {}, val onDone: () -> Unit = {}, val onTrack: () -> Unit = {})

@Composable
fun ParcelPinContent(state: ParcelPinUiState, actions: ParcelPinActions) {
    BubuPage(stringResource(R.string.gp_pin_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back)) {
        GlassCard(Modifier.fillMaxWidth(), strong = true) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassIconTile("pin_code", size = 56.dp)
                Text(stringResource(R.string.gp_pin_your), style = BubuType.section)
                if (state.pin != null) BubuPinDisplay(state.pin)
                else Text(stringResource(R.string.gp_pin_unavailable), style = BubuType.bodySm, textAlign = TextAlign.Center)
                Text(stringResource(R.string.gp_pin_explain), style = BubuType.bodySm, textAlign = TextAlign.Center)
            }
        }
        if (!state.delivered) {
            GlassCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.gp_pin_enter), style = BubuType.label)
                Spacer(Modifier.height(10.dp))
                BubuCodeBoxes(state.entered, actions.onEntered, error = state.result == PinResult.WRONG)
                Spacer(Modifier.height(12.dp))
                BubuButton(stringResource(R.string.gp_pin_confirm), actions.onConfirm, enabled = BubuValidation.pin(state.entered), loading = state.submitting)
                when (state.result) {
                    PinResult.WRONG -> BubuInlineError(stringResource(R.string.gp_pin_wrong), Modifier.padding(top = 8.dp))
                    PinResult.QUEUED -> BubuNoticeBanner(stringResource(R.string.gp_pin_queued), BubuStatus.Warning, Modifier.padding(top = 8.dp), icon = "offline")
                    PinResult.CONFIRMED -> BubuNoticeBanner(stringResource(R.string.gp_pin_confirmed), BubuStatus.Success, Modifier.padding(top = 8.dp), icon = "success_circle")
                    PinResult.NONE -> {}
                }
            }
            BubuButton(stringResource(R.string.gp_track_parcel), actions.onTrack, style = BubuButtonStyle.Glass, leadingIcon = "tracking")
        } else BubuButton(stringResource(R.string.gp_done), actions.onDone)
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
