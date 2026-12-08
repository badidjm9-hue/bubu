@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text

// ============================================================================ X01 — BUBU assistant chat
data class ChatMessageUi(val id: String, val fromUser: Boolean, val text: String, val pending: Boolean = false, val offlineCached: Boolean = false, val ticketId: String? = null, val actions: List<Pair<String, String>> = emptyList())
data class ChatUiState(
    val messages: List<ChatMessageUi> = emptyList(), val input: String = "", val typing: Boolean = false, val loadingHistory: Boolean = false, val offline: Boolean = false,
    val chips: List<String> = emptyList(), val rateLimitSeconds: Int? = null, val errorKey: String? = null,
)
data class ChatActions(val onBack: () -> Unit = {}, val onInput: (String) -> Unit = {}, val onSend: () -> Unit = {}, val onChip: (String) -> Unit = {}, val onAction: (String) -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun BubuChatContent(state: ChatUiState, actions: ChatActions) {
    BubuBackground {
        Column(Modifier.fillMaxSize()) {
            BubuTopBar(stringResource(R.string.gs_ask_bubu), onBack = actions.onBack, subtitle = stringResource(R.string.gs_chat_sub), backDescription = stringResource(R.string.gp_back))
            if (state.offline) Box(Modifier.padding(horizontal = BubuSpace.Screen)) { BubuNoticeBanner(stringResource(R.string.gs_chat_offline), BubuStatus.Warning, icon = "offline") }
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)) {
                if (state.loadingHistory) item { SkeletonCard(lines = 2) }
                items(state.messages, key = { it.id }) { m -> ChatBubble(m, actions.onAction) }
                if (state.typing) item { Row(Modifier.padding(start = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(3) { Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(BubuColor.Blue.copy(alpha = 0.4f + it * 0.2f))) } } }
                if (state.errorKey != null) item { BubuInlineError(stringResource(R.string.error_generic)) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = BubuSpace.Screen, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.chips.forEach { BubuChoiceChip(it, false, { actions.onChip(it) }) }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = BubuSpace.Screen, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BubuTextField(state.input, actions.onInput, Modifier.weight(1f), placeholder = stringResource(R.string.gs_chat_hint), enabled = state.rateLimitSeconds == null)
                GlassIconButton("chevron_right", { if (state.input.isNotBlank()) actions.onSend() }, size = 56.dp, contentDescription = stringResource(R.string.gs_send), mirror = true)
            }
            if (state.rateLimitSeconds != null) Text(stringResource(R.string.gs_chat_rate_limit, state.rateLimitSeconds), style = BubuType.caption, modifier = Modifier.padding(horizontal = BubuSpace.Screen))
        }
    }
}

@Composable
private fun ChatBubble(m: ChatMessageUi, onAction: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Column(Modifier.fillMaxWidth(0.82f), horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val shape = RoundedCornerShape(20.dp, 20.dp, if (m.fromUser) 6.dp else 20.dp, if (m.fromUser) 20.dp else 6.dp)
            Box(
                Modifier.clip(shape).let { if (m.fromUser) it.background(BubuGradient.primary()) else it.background(BubuColor.Card.copy(alpha = 0.9f)).border(1.dp, GlassBorderBrush, shape) }.padding(horizontal = 14.dp, vertical = 10.dp)
            ) { Text(m.text, style = BubuType.body.copy(color = if (m.fromUser) Color.White else BubuColor.Navy)) }
            if (m.offlineCached) Text(stringResource(R.string.bubu_chat_offline_cached), style = BubuType.caption)
            if (m.pending) Text(stringResource(R.string.sync_pending), style = BubuType.caption.copy(color = BubuColor.Warning))
            if (m.ticketId != null) Text(stringResource(R.string.bubu_chat_ticket, m.ticketId), style = BubuType.caption)
            m.actions.forEach { (key, label) -> BubuChoiceChip(label, false, { onAction(key) }) }
        }
    }
}

// ============================================================================ X02 — offline SMS ride request
data class OfflineSmsUiState(
    val phone: String = "", val pickup: String = "", val dropoff: String = "", val vehicle: VehicleType = VehicleType.CAR, val fareText: String = "", val smsPreview: String = "",
    val phoneError: Boolean = false, val pickupError: Boolean = false, val dropoffError: Boolean = false, val submitting: Boolean = false, val queuedOffline: Boolean = false,
    val statusText: String? = null, val statusBooked: Boolean = false, val gatewayKnown: Boolean = false, val savedCount: Int = 0,
)
data class OfflineSmsActions(
    val onBack: () -> Unit = {}, val onPhone: (String) -> Unit = {}, val onPickup: (String) -> Unit = {}, val onDropoff: (String) -> Unit = {}, val onVehicle: (VehicleType) -> Unit = {},
    val onFare: (String) -> Unit = {}, val onSubmit: () -> Unit = {}, val onOpenSms: () -> Unit = {}, val onCheckStatus: () -> Unit = {},
)

@Composable
fun OfflineSmsContent(state: OfflineSmsUiState, actions: OfflineSmsActions) {
    BubuPage(stringResource(R.string.gp_offline_sms_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gs_offline_sms_screen_sub),
        footer = {
            BubuButton(stringResource(R.string.offline_submit), actions.onSubmit, loading = state.submitting)
            BubuButton(stringResource(R.string.offline_send_sms), actions.onOpenSms, style = BubuButtonStyle.Glass, height = 50.dp, leadingIcon = "chat")
        }) {
        BubuNoticeBanner(stringResource(R.string.gs_offline_sms_honest), BubuStatus.Info, icon = "info")
        BubuTextField(state.phone, actions.onPhone, label = stringResource(R.string.gs_phone), leadingIcon = "phone", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Phone), error = if (state.phoneError) stringResource(R.string.gp_phone_invalid) else null)
        BubuTextField(state.pickup, actions.onPickup, label = stringResource(R.string.gp_pickup_title), leadingIcon = "pickup_location", error = if (state.pickupError) stringResource(R.string.gp_location_required) else null)
        BubuTextField(state.dropoff, actions.onDropoff, label = stringResource(R.string.gp_destination_title), leadingIcon = "destination", error = if (state.dropoffError) stringResource(R.string.gp_location_required) else null)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { VehicleType.values().forEach { BubuChoiceChip(vehicleLabel(it), it == state.vehicle, { actions.onVehicle(it) }) } }
        BubuTextField(state.fareText, actions.onFare, label = stringResource(R.string.gs_offline_fare_optional), placeholder = "DZD", leadingIcon = "cash", keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number))
        SectionHeader(stringResource(R.string.offline_sms_preview))
        GlassCard(Modifier.fillMaxWidth()) { Text(state.smsPreview, style = BubuType.bodyLg.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)) }
        if (!state.gatewayKnown) Text(stringResource(R.string.gs_offline_gateway_unknown), style = BubuType.caption)
        if (state.queuedOffline) BubuNoticeBanner(stringResource(R.string.offline_request_saved), BubuStatus.Warning, icon = "offline")
        if (state.statusText != null) GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.gp_status), style = BubuType.label, modifier = Modifier.weight(1f)); StatusBadge(state.statusText, if (state.statusBooked) BubuStatus.Success else BubuStatus.Warning) }
            Spacer(Modifier.height(8.dp)); BubuButton(stringResource(R.string.gp_refresh), actions.onCheckStatus, style = BubuButtonStyle.Glass, height = 44.dp)
        }
    }
}
