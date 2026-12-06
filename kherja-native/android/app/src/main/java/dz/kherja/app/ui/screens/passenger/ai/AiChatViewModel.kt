package dz.kherja.app.ui.screens.passenger.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.ai.AiConversation
import dz.kherja.app.data.ai.AiFailure
import dz.kherja.app.data.ai.AiMessage
import dz.kherja.app.data.ai.AiRepository
import dz.kherja.app.data.ai.AiResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class Gate { LOADING, UNAVAILABLE, OFFLINE, CONSENT, READY }
enum class SendState { SENDING, SENT, FAILED }

data class ChatMsg(
    val id: String = UUID.randomUUID().toString(), val fromUser: Boolean, val text: String,
    val send: SendState = SendState.SENT, val pending: PendingUi? = null, val clientId: String? = null, val viaVoice: Boolean = false,
)

data class AiChatState(
    val gate: Gate = Gate.LOADING, val consentVersion: String = "", val consentBusy: Boolean = false, val consentError: AiFailure? = null,
    val conversationId: String? = null, val messages: List<ChatMsg> = emptyList(), val input: String = "",
    val sending: Boolean = false, val loadingConversation: Boolean = false, val error: AiFailure? = null, val rateSeconds: Int? = null,
    val voiceMode: Boolean = false, val voice: VoiceState = VoiceState(),
    val history: List<AiConversation> = emptyList(), val historyLoading: Boolean = false, val historyError: AiFailure? = null,
) {
    val canSend get() = gate == Gate.READY && !sending && rateSeconds == null
}

/**
 * BUBU AI chat. Text only goes to the backend (STT/TTS are on-device). Nothing is queued: offline = "needs internet".
 * A booking is created only by [confirm] succeeding on the server; the confirmation text is the server's, verbatim.
 */
class AiChatViewModel(
    private val repo: AiRepository,
    private val capabilityOn: () -> Boolean,
    private val online: () -> Boolean,
    private val lang: () -> String,
    private val voiceEngine: VoiceEngine? = null,
    private val now: () -> Long = System::currentTimeMillis,
    private val autoSendMs: Long = 2500L,
    scope: CoroutineScope? = null,
) : ViewModel() {
    private val sc: CoroutineScope by lazy { scope ?: viewModelScope }
    private val _s = MutableStateFlow(AiChatState())
    val state: StateFlow<AiChatState> = _s.asStateFlow()
    private var rateJob: Job? = null
    private var autoJob: Job? = null

    // ------------------------------------------------------------------ gate
    fun open() {
        if (!capabilityOn()) { _s.update { it.copy(gate = Gate.UNAVAILABLE) }; return }
        if (!online()) { _s.update { it.copy(gate = Gate.OFFLINE) }; return }
        _s.update { it.copy(gate = Gate.LOADING, consentError = null) }
        sc.launch {
            when (val st = repo.status()) {
                is AiResult.Fail -> fail(st.failure, gateOnly = true)
                is AiResult.Ok -> when {
                    !st.value.configured -> _s.update { it.copy(gate = Gate.UNAVAILABLE) }
                    !st.value.consentAccepted -> loadConsent()
                    else -> _s.update { it.copy(gate = Gate.READY) }
                }
            }
        }
    }

    private suspend fun loadConsent() {
        when (val c = repo.consent()) {
            is AiResult.Ok -> _s.update { if (c.value.accepted) it.copy(gate = Gate.READY) else it.copy(gate = Gate.CONSENT, consentVersion = c.value.requiredVersion) }
            is AiResult.Fail -> fail(c.failure, gateOnly = true)
        }
    }

    fun acceptConsent() {
        if (_s.value.consentBusy) return
        _s.update { it.copy(consentBusy = true, consentError = null) }
        sc.launch {
            when (val r = repo.giveConsent(_s.value.consentVersion)) {
                is AiResult.Ok -> _s.update { it.copy(consentBusy = false, gate = Gate.READY) }
                is AiResult.Fail -> {
                    _s.update { it.copy(consentBusy = false, consentError = r.failure) }
                    if (r.failure == AiFailure.ConsentMismatch) loadConsent() // policy version moved on: show the new one
                }
            }
        }
    }

    private fun fail(f: AiFailure, gateOnly: Boolean = false) {
        when (f) {
            AiFailure.NotConfigured -> _s.update { it.copy(gate = Gate.UNAVAILABLE, sending = false) }
            AiFailure.ConsentRequired -> { _s.update { it.copy(sending = false) }; sc.launch { loadConsent() } }
            AiFailure.Offline -> _s.update { it.copy(sending = false, gate = if (gateOnly) Gate.OFFLINE else it.gate, error = if (gateOnly) null else f) }
            is AiFailure.RateLimited -> { _s.update { it.copy(sending = false, error = null) }; startRate(f.seconds) }
            else -> _s.update { it.copy(sending = false, gate = if (gateOnly) Gate.UNAVAILABLE else it.gate, error = f) }
        }
    }

    private fun startRate(sec: Int) {
        rateJob?.cancel()
        _s.update { it.copy(rateSeconds = sec) }
        rateJob = sc.launch { var r = sec; while (r > 0) { delay(1000); r--; _s.update { it.copy(rateSeconds = r.takeIf { x -> x > 0 }) } } }
    }

    fun dismissError() = _s.update { it.copy(error = null) }
    fun setInput(t: String) = _s.update { it.copy(input = t.take(1000)) }

    // ------------------------------------------------------------------ messaging
    fun sendInput() { val t = _s.value.input.trim(); if (t.isNotEmpty()) { send(t, false, null); } }
    fun retry(msgId: String) { _s.value.messages.firstOrNull { it.id == msgId && it.send == SendState.FAILED }?.let { send(it.text, it.viaVoice, it, msgId) } }

    /** Returns false (nothing sent) when the turn cannot start. */
    private fun send(text: String, viaVoice: Boolean, failedMsg: ChatMsg?, replaceId: String? = null): Boolean {
        val st = _s.value
        if (!st.canSend) return false
        if (!online()) { _s.update { it.copy(error = AiFailure.Offline) }; return false }
        val clientId = failedMsg?.clientId ?: UUID.randomUUID().toString()
        val userMsg = (failedMsg ?: ChatMsg(fromUser = true, text = text, clientId = clientId, viaVoice = viaVoice)).copy(send = SendState.SENDING)
        _s.update { s -> s.copy(sending = true, error = null, input = if (failedMsg == null) "" else s.input,
            messages = if (replaceId != null) s.messages.map { if (it.id == replaceId) userMsg else it } else s.messages + userMsg) }
        sc.launch {
            val convId = _s.value.conversationId ?: when (val c = repo.newConversation(AiLocale.apiLang(lang()))) {
                is AiResult.Ok -> c.value.id.also { id -> _s.update { it.copy(conversationId = id) } }
                is AiResult.Fail -> { markFailed(userMsg.id); fail(c.failure); voiceSendFailed(); return@launch }
            }
            when (val r = repo.send(convId, text, AiLocale.apiLang(lang()), clientId)) {
                is AiResult.Fail -> { markFailed(userMsg.id); fail(r.failure); voiceSendFailed() }
                is AiResult.Ok -> {
                    val a = r.value.assistantMessage
                    val pending = r.value.pendingAction?.let { PendingMachine.from(it, now(), ::parseIso) }
                    val reply = ChatMsg(fromUser = false, text = a.content, pending = pending)
                    _s.update { s -> s.copy(sending = false, messages = s.messages.map { if (it.id == userMsg.id) it.copy(send = SendState.SENT) else it } + reply) }
                    if (_s.value.voiceMode && viaVoice) speakReply(a.content)
                }
            }
        }
        return true
    }
    private fun markFailed(id: String) = _s.update { s -> s.copy(messages = s.messages.map { if (it.id == id) it.copy(send = SendState.FAILED) else it }) }

    // ------------------------------------------------------------------ pending actions
    fun confirm(msgId: String) = act(msgId, true)
    fun cancelAction(msgId: String) = act(msgId, false)
    fun tick() { val t = now(); _s.update { s -> s.copy(messages = s.messages.map { m -> m.pending?.let { m.copy(pending = PendingMachine.reduce(it, PendingEvent.Tick(t))) } ?: m }) } }

    private fun act(msgId: String, confirm: Boolean) {
        val p = _s.value.messages.firstOrNull { it.id == msgId }?.pending ?: return
        if (!p.actionable) return
        if (!online()) { setPending(msgId) { PendingMachine.reduce(it, PendingEvent.ConfirmTapped).let { b -> PendingMachine.reduce(b, PendingEvent.Failed(AiFailure.Offline)) } }; return }
        setPending(msgId) { PendingMachine.reduce(it, if (confirm) PendingEvent.ConfirmTapped else PendingEvent.CancelTapped) }
        sc.launch {
            val res = if (confirm) repo.confirm(p.id) else repo.cancelAction(p.id)
            when (res) {
                is AiResult.Fail -> { setPending(msgId) { PendingMachine.reduce(it, PendingEvent.Failed(res.failure)) }; if (res.failure !is AiFailure.ActionExpired && res.failure !is AiFailure.ActionCancelled) fail(res.failure) }
                is AiResult.Ok -> {
                    setPending(msgId) { PendingMachine.reduce(it, if (confirm) PendingEvent.ConfirmOk else PendingEvent.CancelOk) }
                    // server-built text from the REAL result (confirm) / cancel note; shown verbatim, never composed here
                    res.value.assistantMessage?.content?.takeIf { it.isNotBlank() }?.let { c -> _s.update { it.copy(messages = it.messages + ChatMsg(fromUser = false, text = c)) } }
                }
            }
        }
    }
    private fun setPending(msgId: String, f: (PendingUi) -> PendingUi) = _s.update { s -> s.copy(messages = s.messages.map { m -> if (m.id == msgId && m.pending != null) m.copy(pending = f(m.pending)) else m }) }

    // ------------------------------------------------------------------ conversations
    fun newConversation() { stopVoice(); _s.update { it.copy(conversationId = null, messages = emptyList(), input = "", error = null) } }

    fun openConversation(id: String) {
        stopVoice()
        _s.update { it.copy(loadingConversation = true, conversationId = id, messages = emptyList(), error = null) }
        sc.launch {
            when (val r = repo.conversation(id)) {
                is AiResult.Fail -> { _s.update { it.copy(loadingConversation = false, conversationId = null) }; fail(r.failure) }
                is AiResult.Ok -> {
                    val last = r.value.messages.lastOrNull { it.pendingActionId != null }
                    val msgs = r.value.messages.map { m -> ChatMsg(id = m.id.ifBlank { UUID.randomUUID().toString() }, fromUser = m.role == "user", text = m.content, pending = if (m === last && m.role != "user") historyPending(m) else null) }
                    _s.update { it.copy(loadingConversation = false, messages = msgs) }
                }
            }
        }
    }
    /** History carries no summary: the message text is the server's confirmation sentence; a 10 min old card is already expired (server enforces too). */
    private fun historyPending(m: AiMessage): PendingUi? {
        val created = parseIso(m.createdAt) ?: return null
        val exp = created + 10 * 60_000L
        return PendingUi(m.pendingActionId!!, phase = if (exp <= now()) PendingPhase.EXPIRED else PendingPhase.PENDING, text = m.content, expiresAtMs = exp)
    }

    fun loadHistory() {
        if (!online()) { _s.update { it.copy(historyError = AiFailure.Offline) }; return }
        _s.update { it.copy(historyLoading = true, historyError = null) }
        sc.launch {
            when (val r = repo.conversations()) {
                is AiResult.Ok -> _s.update { it.copy(history = r.value, historyLoading = false) }
                is AiResult.Fail -> { _s.update { it.copy(historyLoading = false, historyError = r.failure) }; if (r.failure == AiFailure.NotConfigured || r.failure == AiFailure.ConsentRequired) fail(r.failure) }
            }
        }
    }
    fun deleteConversation(id: String) = sc.launch {
        when (val r = repo.deleteConversation(id)) {
            is AiResult.Ok -> _s.update { s -> s.copy(history = s.history.filter { it.id != id }, conversationId = s.conversationId.takeIf { it != id }, messages = if (s.conversationId == id) emptyList() else s.messages) }
            is AiResult.Fail -> _s.update { it.copy(historyError = r.failure) }
        }
    }
    fun deleteAll() = sc.launch {
        when (val r = repo.deleteAllConversations()) {
            is AiResult.Ok -> _s.update { it.copy(history = emptyList(), conversationId = null, messages = emptyList()) }
            is AiResult.Fail -> _s.update { it.copy(historyError = r.failure) }
        }
    }

    // ------------------------------------------------------------------ voice (same conversation_id as text)
    private fun v(e: VoiceEvent) = _s.update { it.copy(voice = VoiceMachine.reduce(it.voice, e)) }

    fun setVoiceMode(on: Boolean) { if (on) _s.update { it.copy(voiceMode = true) } else stopVoice() }
    fun stopVoice() { autoJob?.cancel(); voiceEngine?.stopListening(); voiceEngine?.stopSpeaking(); _s.update { it.copy(voiceMode = false, voice = VoiceState()) } }
    fun setLive(on: Boolean) { v(VoiceEvent.SetLive(on)); if (!on && _s.value.voice.phase == VoicePhase.LISTENING) { voiceEngine?.stopListening(); v(VoiceEvent.Stop) } }
    fun voiceProblem(p: VoiceProblem) { v(VoiceEvent.Problem(p)) }

    /** UI calls this once RECORD_AUDIO is granted (it requests the permission itself). */
    fun micTapped() {
        val vs = _s.value.voice
        val eng = voiceEngine
        when {
            eng == null || !eng.recognizerAvailable() -> v(VoiceEvent.Problem(VoiceProblem.NO_RECOGNIZER))
            vs.phase == VoicePhase.LISTENING -> { eng.stopListening(); v(VoiceEvent.Problem(VoiceProblem.NONE)) }
            vs.phase == VoicePhase.SPEAKING -> stopSpeaking()
            vs.phase == VoicePhase.SENDING -> Unit
            !online() -> v(VoiceEvent.Problem(VoiceProblem.OFFLINE))
            else -> { autoJob?.cancel(); listen() }
        }
    }

    private fun listen() {
        val eng = voiceEngine ?: return
        v(VoiceEvent.StartListening)
        eng.startListening(AiLocale.speechTags(lang()), onBegin = {}, onPartial = { v(VoiceEvent.Partial(it)) }, onFinal = { onFinal(it) }, onProblem = { p ->
            if (_s.value.voice.phase != VoicePhase.SPEAKING) { v(VoiceEvent.Problem(p)) }
        })
    }

    private fun onFinal(text: String) {
        v(VoiceEvent.Final(text))
        val vs = _s.value.voice
        // Live mode: still shows the recognised text and lets the user edit/discard during the short delay before it is sent.
        if (vs.phase == VoicePhase.REVIEW && vs.live) { autoJob?.cancel(); autoJob = sc.launch { delay(autoSendMs); sendReview() } }
    }

    fun editReview(t: String) { autoJob?.cancel(); v(VoiceEvent.EditReview(t)) }
    fun discardReview() { autoJob?.cancel(); v(VoiceEvent.DiscardReview) }
    fun sendReview() {
        autoJob?.cancel()
        val t = _s.value.voice.review.trim()
        if (_s.value.voice.phase != VoicePhase.REVIEW || t.isEmpty()) return
        v(VoiceEvent.Send)
        if (!send(t, true, null)) v(VoiceEvent.SendFailed)
    }
    private fun voiceSendFailed() { if (_s.value.voice.phase == VoicePhase.SENDING) v(VoiceEvent.SendFailed) }

    private fun speakReply(text: String) {
        val eng = voiceEngine
        if (eng == null || text.isBlank()) { v(VoiceEvent.ReplyReady); v(VoiceEvent.StopSpeaking); return }
        v(VoiceEvent.ReplyReady)
        speakNow(text)
    }
    private fun speakNow(text: String) {
        val eng = voiceEngine ?: return
        eng.speak(text, AiLocale.speechTags(lang()), onDone = { onSpoken() }, onProblem = { p -> v(VoiceEvent.StopSpeaking); v(VoiceEvent.Problem(p)); })
        // barge-in: in live mode the recogniser listens while speaking; real speech interrupts the voice
        if (_s.value.voice.live && eng.recognizerAvailable()) eng.startListening(AiLocale.speechTags(lang()), onBegin = {},
            onPartial = { p -> if (_s.value.voice.phase == VoicePhase.SPEAKING && VoiceMachine.isRealSpeech(p)) { eng.stopSpeaking(); v(VoiceEvent.BargeIn); v(VoiceEvent.Partial(p)) } else if (_s.value.voice.phase == VoicePhase.LISTENING) v(VoiceEvent.Partial(p)) },
            onFinal = { if (_s.value.voice.phase == VoicePhase.LISTENING) onFinal(it) }, onProblem = { p -> if (_s.value.voice.phase == VoicePhase.LISTENING) v(VoiceEvent.Problem(p)) })
    }
    private fun onSpoken() {
        if (_s.value.voice.phase != VoicePhase.SPEAKING) return // already interrupted (barge-in / stop)
        voiceEngine?.stopListening(); v(VoiceEvent.SpokenDone)
        if (_s.value.voice.phase == VoicePhase.LISTENING) listen()
    }
    fun stopSpeaking() { voiceEngine?.stopSpeaking(); voiceEngine?.stopListening(); v(VoiceEvent.StopSpeaking) }
    /** Speaker button on an assistant bubble (text mode too). */
    fun speak(msgId: String) {
        val t = _s.value.messages.firstOrNull { it.id == msgId }?.text ?: return
        if (voiceEngine == null) { v(VoiceEvent.Problem(VoiceProblem.NO_TTS)); return }
        stopSpeaking(); _s.update { it.copy(voice = it.voice.copy(phase = VoicePhase.SPEAKING, problem = VoiceProblem.NONE)) }; speakNow(t)
    }

    override fun onCleared() { autoJob?.cancel(); rateJob?.cancel(); voiceEngine?.release() }

    companion object {
        fun parseIso(s: String?): Long? = try { if (s.isNullOrBlank()) null else java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() } catch (_: Exception) { null }
    }
}
