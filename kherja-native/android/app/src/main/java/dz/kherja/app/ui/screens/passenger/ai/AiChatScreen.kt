@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.ai

import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.whiteGlass
import dz.kherja.app.ui.glass.violetGlass
import dz.kherja.app.ui.glass.BubuColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.ai.AiFailure
import dz.kherja.app.data.ai.num
import dz.kherja.app.data.ai.place
import dz.kherja.app.data.ai.str
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.motion.LocalReduceMotion

data class AiChatActions(
    val onBack: () -> Unit = {}, val onHistory: () -> Unit = {}, val onNew: () -> Unit = {},
    val onInput: (String) -> Unit = {}, val onSend: () -> Unit = {}, val onChip: (String) -> Unit = {}, val onRetry: (String) -> Unit = {},
    val onConfirm: (String) -> Unit = {}, val onChange: (String) -> Unit = {}, val onCancelAction: (String) -> Unit = {},
    val onSpeak: (String) -> Unit = {}, val onStopSpeaking: () -> Unit = {}, val onMic: () -> Unit = {},
    val onVoiceMode: (Boolean) -> Unit = {}, val onLive: (Boolean) -> Unit = {},
    val onReviewEdit: (String) -> Unit = {}, val onReviewSend: () -> Unit = {}, val onReviewDiscard: () -> Unit = {},
    val onDismissError: () -> Unit = {}, val onRetryGate: () -> Unit = {}, val onAcceptConsent: () -> Unit = {}, val onPrivacy: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
fun aiFailureText(f: AiFailure): String = when (f) {
    AiFailure.Offline -> stringResource(R.string.ai_err_offline)
    AiFailure.Upstream -> stringResource(R.string.ai_err_upstream)
    AiFailure.DailyCap -> stringResource(R.string.ai_err_daily)
    AiFailure.MemoryDisabled -> stringResource(R.string.ai_err_memory)
    is AiFailure.RateLimited -> stringResource(R.string.ai_err_rate, f.seconds)
    is AiFailure.Server -> f.message?.let { stringResource(R.string.ai_err_server, it) } ?: stringResource(R.string.ai_err_generic)
    else -> stringResource(R.string.ai_err_generic)
}

@Composable
fun AiChatContent(state: AiChatState, offline: Boolean, actions: AiChatActions) {
    BubuBackground {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dz.kherja.app.ui.glass.BoardBackOrb(actions.onBack, stringResource(R.string.ai_back))
                dz.kherja.app.ui.glass.BubuOrb("auto_awesome", 40.dp, active = true)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.ai_title), style = BubuType.label.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1)
                    Text(stringResource(R.string.ai_subtitle), style = BubuType.bodySm.copy(fontSize = 12.sp), maxLines = 2)
                }
                if (state.gate == Gate.READY) {
                    GlassIconButton("history", actions.onHistory, contentDescription = stringResource(R.string.ai_history))
                    GlassIconButton("add", actions.onNew, contentDescription = stringResource(R.string.ai_new_chat))
                }
            }
            when (state.gate) {
                Gate.LOADING -> Column(Modifier.padding(BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(12.dp)) { SkeletonCard(); SkeletonCard() }
                Gate.UNAVAILABLE -> EmptyState(stringResource(R.string.ai_unavailable_title), body = stringResource(R.string.ai_unavailable_body))
                Gate.OFFLINE -> EmptyState(stringResource(R.string.ai_offline_title), body = stringResource(R.string.ai_offline_body), actionText = stringResource(R.string.ai_try_again), onAction = actions.onRetryGate)
                Gate.CONSENT -> AiConsentContent(state, actions)
                Gate.READY -> ChatBody(state, offline, actions)
            }
        }
    }
}

@Composable
fun AiMark(size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(BubuColor.BlueSoft, BubuColor.Blue))), contentAlignment = Alignment.Center) {
        BubuIcon("auto_awesome", size = (size / 2).dp, tint = Color.White, filled = true)
    }
}

@Composable
private fun ColumnScope.ChatBody(state: AiChatState, offline: Boolean, a: AiChatActions) {
    val list = rememberLazyListState()
    LaunchedEffect(state.messages.size, state.sending) { if (state.messages.isNotEmpty()) list.animateScrollToItem(state.messages.size) }
    if (offline) Box(Modifier.padding(horizontal = BubuSpace.Screen)) { BubuNoticeBanner(stringResource(R.string.ai_err_offline), BubuStatus.Warning, icon = "offline") }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = BubuSpace.Screen, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (state.loadingConversation) item { SkeletonCard() }
        if (state.messages.isEmpty() && !state.loadingConversation) item(key = "hello") { Bubble(fromUser = false, text = stringResource(R.string.ai_greeting), id = null, a = a) }
        items(state.messages, key = { it.id }) { m ->
            val isNewest = m.id == state.messages.lastOrNull()?.id
            val body: @Composable () -> Unit = { if (m.pending != null) PendingCard(m, a) else Bubble(m.fromUser, m.text, m.id, a, send = m.send) }
            if (isNewest) BubuEnterItem(0) { body() } else body()
        }
        if (state.sending) item(key = "typing") { TypingBubble() }
    }
    if (state.messages.isEmpty() && state.gate == Gate.READY) {
        val chips = listOf(R.string.ai_chip_book, R.string.ai_chip_upcoming, R.string.ai_chip_estimate, R.string.ai_chip_routine).map { stringResource(it) }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = BubuSpace.Screen, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { c -> BubuChoiceChip(c, false, { a.onChip(c) }) }
        }
    }
    val err = state.error?.takeIf { state.rateSeconds == null }?.let { aiFailureText(it) } ?: state.rateSeconds?.let { stringResource(R.string.ai_err_rate, it) }
    if (err != null) Box(Modifier.padding(horizontal = BubuSpace.Screen, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        BubuNoticeBanner(err, BubuStatus.Danger, icon = "error_circle", actionText = if (state.error != null) stringResource(R.string.ai_dismiss) else null, onAction = if (state.error != null) a.onDismissError else null)
    }
    if (state.voiceMode) VoicePanel(state, a) else InputBar(state, a)
}

@Composable
private fun Bubble(fromUser: Boolean, text: String, id: String?, a: AiChatActions, send: SendState = SendState.SENT) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Column(Modifier.fillMaxWidth(0.84f), horizontalAlignment = if (fromUser) Alignment.End else Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val shape = if (fromUser) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)
            // board bubbles: you = violet glass, BUBU = white glass
            val bg = if (fromUser) Modifier.violetGlass(shape, shadow = false) else Modifier.whiteGlass(shape)
            Box(Modifier.then(bg).alpha(if (send == SendState.SENDING) 0.7f else 1f).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text(text, style = BubuType.bodyLg.copy(color = if (fromUser) Color.White else BubuColor.TextPrimary, textDirection = TextDirection.Content))
            }
            if (send == SendState.FAILED && id != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ai_not_sent), style = BubuType.caption.copy(color = BubuColor.Danger))
                BubuTextButton(stringResource(R.string.ai_retry), { a.onRetry(id) }, color = BubuColor.Blue)
            }
            val speakDesc = stringResource(R.string.ai_speak)
            if (!fromUser && id != null) Box(Modifier.size(width = 48.dp, height = 36.dp).pressScale({ a.onSpeak(id) }).semantics { contentDescription = speakDesc }, contentAlignment = Alignment.CenterStart) {
                BubuIcon("graphic_eq", size = 18.dp, tint = BubuColor.TextTertiary)
            }
        }
    }
}

@Composable
private fun TypingBubble() {
    val reduced = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "ai-typing")
    val label = stringResource(R.string.ai_thinking)
    Row(Modifier.whiteGlass(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp)).padding(horizontal = 16.dp, vertical = 14.dp).semantics { contentDescription = label; liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val al = if (reduced) 0.6f else t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(450, delayMillis = i * 150), RepeatMode.Reverse), label = "d$i").value
            Box(Modifier.size(8.dp).clip(CircleShape).background(BubuColor.Blue.copy(alpha = al)))
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Structured confirmation card. The sentence is the server's, verbatim; the rows are the server's summary fields.
// ---------------------------------------------------------------------------------------------------------------------
@Composable
fun PendingCard(m: ChatMsg, a: AiChatActions) {
    val p = m.pending ?: return
    val s = p.summary
    val kind = stringResource(when (p.kind) { "scheduled_ride", "schedule_ride" -> R.string.ai_pending_scheduled; "ride", "book_ride_now" -> R.string.ai_pending_ride; "routine", "create_routine" -> R.string.ai_pending_routine; else -> R.string.ai_pending_other })
    GlassCard(Modifier.fillMaxWidth(), strong = true, contentPadding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AiMark(28); Text(kind, style = BubuType.section, modifier = Modifier.weight(1f), maxLines = 2)
                when (p.phase) {
                    PendingPhase.CONFIRMED -> StatusBadge(stringResource(R.string.ai_st_confirmed), BubuStatus.Success)
                    PendingPhase.CANCELLED -> StatusBadge(stringResource(R.string.ai_cancel), BubuStatus.Neutral)
                    PendingPhase.EXPIRED -> StatusBadge(stringResource(R.string.ai_st_expired).substringBefore("."), BubuStatus.Warning)
                    else -> {}
                }
            }
            Text(p.text.ifBlank { m.text }, style = BubuType.bodyLg.copy(textDirection = TextDirection.Content))
            s.place("pickup")?.let { CardRow(stringResource(R.string.ai_from), it) }
            s.place("dropoff")?.let { CardRow(stringResource(R.string.ai_to), it) }
            s.str("when_local")?.let { CardRow(stringResource(R.string.ai_when), it) }
            val veh = s.str("vehicle_type")?.let { stringResource(if (it == "motorcycle") R.string.ai_moto else R.string.ai_car) }
            val pay = s.str("payment_method")?.let { stringResource(if (it == "digital") R.string.ai_digital else R.string.ai_cash) }
            listOfNotNull(veh, pay).takeIf { it.isNotEmpty() }?.let { Text(it.joinToString(" · "), style = BubuType.bodySm) }
            s.num("fare_estimate_dzd")?.let { CardRow(stringResource(R.string.ai_fare_est), money(it) + " · " + stringResource(R.string.ai_fare_note), strong = true) }
            when (p.phase) {
                PendingPhase.PENDING, PendingPhase.CONFIRMING, PendingPhase.CANCELLING, PendingPhase.FAILED -> {
                    if (p.phase == PendingPhase.FAILED) Text(stringResource(if (p.failure == AiFailure.Offline) R.string.ai_st_failed_offline else R.string.ai_st_failed), style = BubuType.bodySm.copy(color = BubuColor.Danger))
                    BubuButton(stringResource(R.string.ai_confirm), { a.onConfirm(m.id) }, enabled = !p.busy, loading = p.phase == PendingPhase.CONFIRMING, height = 52.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BubuButton(stringResource(R.string.ai_change), { a.onChange(m.id) }, Modifier.weight(1f), style = BubuButtonStyle.Glass, enabled = !p.busy, height = 48.dp)
                        BubuButton(stringResource(R.string.ai_cancel), { a.onCancelAction(m.id) }, Modifier.weight(1f), style = BubuButtonStyle.Ghost, enabled = !p.busy, loading = p.phase == PendingPhase.CANCELLING, height = 48.dp)
                    }
                }
                PendingPhase.EXPIRED -> Text(stringResource(R.string.ai_st_expired), style = BubuType.bodySm.copy(color = BubuColor.Warning))
                PendingPhase.CANCELLED -> Text(stringResource(R.string.ai_st_cancelled), style = BubuType.bodySm)
                PendingPhase.CONFIRMED -> {}
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Input bar + voice panel
// ---------------------------------------------------------------------------------------------------------------------
@Composable
private fun InputBar(state: AiChatState, a: AiChatActions) {
    val canSend = state.input.isNotBlank() && state.canSend
    val send = stringResource(R.string.ai_send); val mic = stringResource(R.string.ai_mic)
    Row(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = BubuSpace.Screen, vertical = 10.dp).whiteGlass(RoundedCornerShape(28.dp)).padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f).heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) {
            if (state.input.isEmpty()) Text(stringResource(R.string.ai_placeholder), style = BubuType.body.copy(color = BubuA11y.TextHint))
            BasicTextField(state.input, a.onInput, maxLines = 4, textStyle = BubuType.bodyLg.copy(textDirection = TextDirection.Content), cursorBrush = SolidColor(BubuColor.Blue), modifier = Modifier.fillMaxWidth())
        }
        RoundBtn("mic", mic, BubuColor.LightBlue, BubuColor.Blue, true, a.onMic)
        RoundBtn("arrow_upward", send, BubuColor.Navy, Color.White, canSend, a.onSend, mirror = false)
    }
}

@Composable
private fun RoundBtn(icon: String, desc: String, bg: Color, fg: Color, enabled: Boolean, onClick: () -> Unit, mirror: Boolean = false) {
    Box(Modifier.size(48.dp).alpha(if (enabled) 1f else 0.45f).clip(CircleShape).background(bg).pressScale(onClick, enabled = enabled).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        BubuIcon(icon, size = 22.dp, tint = fg, mirror = mirror)
    }
}

@Composable
private fun VoicePanel(state: AiChatState, a: AiChatActions) {
    val v = state.voice
    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = BubuSpace.Screen, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val status = when (v.phase) {
            VoicePhase.LISTENING -> R.string.ai_voice_listening; VoicePhase.SENDING -> R.string.ai_voice_sending; VoicePhase.SPEAKING -> R.string.ai_voice_speaking
            VoicePhase.REVIEW -> R.string.ai_voice_review; VoicePhase.IDLE -> R.string.ai_voice_idle
        }
        Text(stringResource(status), style = BubuType.label, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (v.phase == VoicePhase.LISTENING && v.partial.isNotBlank()) Text(v.partial, style = BubuType.bodyLg.copy(textDirection = TextDirection.Content), maxLines = 3)
        if (v.phase == VoicePhase.REVIEW) GlassCard(Modifier.fillMaxWidth(), strong = true, contentPadding = 12.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BubuTextField(v.review, a.onReviewEdit, singleLine = false, minHeight = 56.dp)
                if (v.live) Text(stringResource(R.string.ai_voice_review_live), style = BubuType.caption)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BubuButton(stringResource(R.string.ai_voice_discard), a.onReviewDiscard, Modifier.weight(1f), style = BubuButtonStyle.Glass, height = 48.dp)
                    BubuButton(stringResource(R.string.ai_send), a.onReviewSend, Modifier.weight(1f), height = 48.dp, enabled = v.review.isNotBlank())
                }
            }
        }
        if (v.phase != VoicePhase.REVIEW) VoiceOrb(v.phase, onClick = if (v.phase == VoicePhase.SPEAKING) a.onStopSpeaking else a.onMic,
            desc = stringResource(if (v.phase == VoicePhase.SPEAKING) R.string.ai_stop_speaking else R.string.ai_mic))
        val problem = when (v.problem) {
            VoiceProblem.NO_PERMISSION -> R.string.ai_vp_perm; VoiceProblem.NO_RECOGNIZER -> R.string.ai_vp_norec; VoiceProblem.OFFLINE -> R.string.ai_vp_offline
            VoiceProblem.NO_SPEECH -> R.string.ai_vp_nospeech; VoiceProblem.ERROR -> R.string.ai_vp_error; VoiceProblem.NO_TTS -> R.string.ai_vp_notts; VoiceProblem.NONE -> null
        }
        if (problem != null) BubuNoticeBanner(stringResource(problem), BubuStatus.Warning, icon = "wifi_off",
            actionText = if (v.problem == VoiceProblem.NO_PERMISSION) stringResource(R.string.ai_open_settings) else null, onAction = if (v.problem == VoiceProblem.NO_PERMISSION) a.onOpenSettings else null)
        Text(stringResource(R.string.ai_voice_confirm_tap), style = BubuType.caption)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BubuChoiceChip(stringResource(R.string.ai_voice_live), v.live, { a.onLive(!v.live) }, icon = "graphic_eq")
            BubuChoiceChip(stringResource(R.string.ai_voice_to_text), false, { a.onVoiceMode(false) }, icon = "edit")
        }
        if (v.live) Text(stringResource(R.string.ai_voice_live_hint), style = BubuType.caption)
    }
}

/** Mic button with a state indicator: listening = expanding rings, sending = rotating arc, speaking = bouncing bars. Static under Reduce Motion. */
@Composable
fun VoiceOrb(phase: VoicePhase, onClick: () -> Unit, desc: String, modifier: Modifier = Modifier) {
    val reduced = LocalReduceMotion.current
    val t = rememberInfiniteTransition(label = "ai-orb")
    val p = if (reduced) 0.5f else t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart), label = "p").value
    Box(modifier.size(112.dp).pressScale(onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center; val r = size.minDimension / 2
            when (phase) {
                VoicePhase.LISTENING -> for (i in 0..1) { val q = (p + i * 0.5f) % 1f; drawCircle(BubuColor.BlueSoft.copy(alpha = (1f - q) * 0.45f), radius = r * (0.55f + 0.45f * q)) }
                VoicePhase.SENDING -> drawArc(BubuColor.Blue, startAngle = p * 360f, sweepAngle = 100f, useCenter = false, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round), topLeft = Offset(c.x - r * 0.8f, c.y - r * 0.8f), size = Size(r * 1.6f, r * 1.6f))
                VoicePhase.SPEAKING -> for (i in listOf(-2, -1, 1, 2)) { val h = r * (0.18f + 0.2f * kotlin.math.abs(kotlin.math.sin((p * 2 * Math.PI + i).toFloat()))); drawRoundRect(BubuColor.BlueSoft.copy(alpha = 0.7f), Offset(c.x + i * 16.dp.toPx() + (if (i < 0) -34 else 28).dp.toPx() - 3.dp.toPx(), c.y - h), Size(6.dp.toPx(), h * 2), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())) }
                else -> {}
            }
        }
        Box(Modifier.size(72.dp).clip(CircleShape).background(if (phase == VoicePhase.LISTENING) BubuColor.Blue else BubuColor.BlueDeep), contentAlignment = Alignment.Center) {
            BubuIcon(if (phase == VoicePhase.SPEAKING) "close" else "mic", size = 30.dp, tint = Color.White, filled = true)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Consent
// ---------------------------------------------------------------------------------------------------------------------
@Composable
private fun ColumnScope.AiConsentContent(state: AiChatState, a: AiChatActions) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassCard(Modifier.fillMaxWidth(), strong = true) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { AiMark(40); Text(stringResource(R.string.ai_consent_title), style = BubuType.heading, modifier = Modifier.weight(1f)) }
                Text(stringResource(R.string.ai_consent_body), style = BubuType.body)
                listOf(R.string.ai_consent_p1, R.string.ai_consent_p2, R.string.ai_consent_p3).forEach { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { BubuIcon("check_circle", size = 20.dp, tint = BubuColor.Success); Text(stringResource(r), style = BubuType.body, modifier = Modifier.weight(1f)) }
                }
            }
        }
        if (state.consentError == AiFailure.ConsentMismatch) BubuNoticeBanner(stringResource(R.string.ai_consent_changed), BubuStatus.Warning, icon = "info")
        else if (state.consentError != null) BubuNoticeBanner(aiFailureText(state.consentError), BubuStatus.Danger, icon = "error_circle")
        BubuTextButton(stringResource(R.string.ai_consent_privacy), a.onPrivacy)
    }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = BubuSpace.Screen, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BubuButton(stringResource(R.string.ai_consent_accept), a.onAcceptConsent, loading = state.consentBusy)
        BubuButton(stringResource(R.string.ai_consent_not_now), a.onBack, style = BubuButtonStyle.Glass, height = 48.dp)
    }
}

/** Label above/beside value without a fixed split: wraps cleanly at large font scales. */
@Composable
private fun CardRow(label: String, value: String, strong: Boolean = false) {
    Column { Text(label, style = BubuType.caption); Text(value, style = if (strong) BubuType.label.copy(color = BubuColor.Navy) else BubuType.label.copy(textDirection = TextDirection.Content)) }
}
