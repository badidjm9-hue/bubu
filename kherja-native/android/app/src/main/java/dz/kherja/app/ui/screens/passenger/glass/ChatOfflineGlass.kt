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
import dz.kherja.app.ui.glass.NBChatBackdrop
import dz.kherja.app.ui.glass.NBChatBubble
import dz.kherja.app.ui.glass.NBChatChip
import dz.kherja.app.ui.glass.NBChatHeader
import dz.kherja.app.ui.glass.NBChatInput
import dz.kherja.app.ui.glass.NBMuted
import dz.kherja.app.ui.glass.NBTypingBubble

// ============================================================================ X01 — BUBU assistant chat
data class ChatMessageUi(val id: String, val fromUser: Boolean, val text: String, val pending: Boolean = false, val offlineCached: Boolean = false, val ticketId: String? = null, val actions: List<Pair<String, String>> = emptyList())
data class ChatUiState(
    val messages: List<ChatMessageUi> = emptyList(), val input: String = "", val typing: Boolean = false, val loadingHistory: Boolean = false, val offline: Boolean = false,
    val chips: List<String> = emptyList(), val rateLimitSeconds: Int? = null, val errorKey: String? = null,
)
data class ChatActions(val onBack: () -> Unit = {}, val onInput: (String) -> Unit = {}, val onSend: () -> Unit = {}, val onChip: (String) -> Unit = {}, val onAction: (String) -> Unit = {}, val onRetry: () -> Unit = {},
    /** Round mic button of the input bar; null hides it (no voice input wired). */
    val onMic: (() -> Unit)? = null)

@Composable
fun BubuChatContent(state: ChatUiState, actions: ChatActions) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(state.messages.size, state.typing) {
        val last = state.messages.size + (if (state.typing) 1 else 0) + (if (state.loadingHistory) 1 else 0) - 1
        if (last >= 0) listState.scrollToItem(last)
    }
    NBChatBackdrop {
        Column(Modifier.fillMaxSize()) {
            NBChatHeader(
                stringResource(R.string.gs_ask_bubu), stringResource(if (state.offline) R.string.gs_chat_offline else R.string.nbr_online), !state.offline,
                stringResource(R.string.gp_back), actions.onBack,
            )
            if (state.offline) Box(Modifier.padding(horizontal = 18.dp).padding(top = 10.dp)) { BubuNoticeBanner(stringResource(R.string.gs_chat_offline), BubuStatus.Warning, icon = "offline") }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 18.dp), state = listState, verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 18.dp, bottom = 12.dp),
            ) {
                if (state.loadingHistory) item { SkeletonCard(lines = 2) }
                items(state.messages, key = { it.id }) { m -> ChatBubble(m, actions.onAction) }
                if (state.typing) item { NBTypingBubble(stringResource(R.string.bubu_chat_typing)) }
                if (state.errorKey != null) item { BubuInlineError(stringResource(R.string.error_generic)) }
            }
            if (state.chips.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { state.chips.forEach { NBChatChip(it, { actions.onChip(it) }) } }
            if (state.rateLimitSeconds != null) Text(stringResource(R.string.gs_chat_rate_limit, state.rateLimitSeconds), style = BubuType.caption.copy(color = NBMuted), modifier = Modifier.padding(horizontal = 22.dp))
            NBChatInput(
                state.input, actions.onInput, stringResource(R.string.gs_chat_hint), stringResource(R.string.gs_send), actions.onSend,
                Modifier.navigationBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 10.dp),
                enabled = state.rateLimitSeconds == null, canSend = state.input.isNotBlank() && state.rateLimitSeconds == null,
                onMic = actions.onMic, micDescription = stringResource(R.string.nbr_mic),
            )
        }
    }
}

@Composable
private fun ChatBubble(m: ChatMessageUi, onAction: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Column(Modifier.fillMaxWidth(0.88f), horizontalAlignment = if (m.fromUser) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NBChatBubble(m.text, m.fromUser)
            if (m.offlineCached) Text(stringResource(R.string.bubu_chat_offline_cached), style = BubuType.caption.copy(color = NBMuted))
            if (m.pending) Text(stringResource(R.string.sync_pending), style = BubuType.caption.copy(color = Color(0xFFFBE3D9)))
            if (m.ticketId != null) Text(stringResource(R.string.bubu_chat_ticket, m.ticketId), style = BubuType.caption.copy(color = NBMuted))
            m.actions.forEach { (key, label) -> NBChatChip(label, { onAction(key) }) }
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
