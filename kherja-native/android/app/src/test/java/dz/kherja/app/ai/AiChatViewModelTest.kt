package dz.kherja.app.ai

import dz.kherja.app.data.ai.*
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.ui.screens.passenger.ai.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.mockito.Mockito

private fun obj(s: String): JsonObject = Json.parseToJsonElement(s).jsonObject

class FakeRepo : AiRepository(Mockito.mock(ApiService::class.java)) {
    var statusRes: AiResult<AiStatus> = AiResult.Ok(AiStatus(configured = true, consentAccepted = true))
    var consentRes: AiResult<AiConsent> = AiResult.Ok(AiConsent("v2", false))
    var giveRes: AiResult<AiConsent> = AiResult.Ok(AiConsent("v2", true))
    var sendRes: AiResult<AiSendResponse> = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "hi")))
    var confirmRes: AiResult<AiActionResponse> = AiResult.Ok(AiActionResponse(PendingStatusDto("p1", "confirmed"), null, AiMessage(role = "assistant", content = "Booked for 2026-12-08 08:30 (server)")))
    var cancelRes: AiResult<AiActionResponse> = AiResult.Ok(AiActionResponse(PendingStatusDto("p1", "cancelled"), null, AiMessage(role = "assistant", content = "Cancelled")))
    var convDetail: AiResult<AiConversationDetail> = AiResult.Ok(AiConversationDetail("c1"))
    val sent = mutableListOf<Triple<String, String, String>>(); var created = 0; var confirmCalls = 0; var cancelCalls = 0; val clientIds = mutableListOf<String>()
    override suspend fun status() = statusRes
    override suspend fun consent() = consentRes
    override suspend fun giveConsent(version: String) = giveRes.also { if (it is AiResult.Ok) consentRes = AiResult.Ok(AiConsent("v2", true)) }
    override suspend fun newConversation(lang: String): AiResult<AiConversation> { created++; return AiResult.Ok(AiConversation("c1", lang)) }
    override suspend fun send(conversationId: String, text: String, lang: String, clientMessageId: String): AiResult<AiSendResponse> { sent += Triple(conversationId, text, lang); clientIds += clientMessageId; return sendRes }
    override suspend fun confirm(actionId: String): AiResult<AiActionResponse> { confirmCalls++; return confirmRes }
    override suspend fun cancelAction(actionId: String): AiResult<AiActionResponse> { cancelCalls++; return cancelRes }
    override suspend fun conversation(id: String) = convDetail
    override suspend fun conversations() = AiResult.Ok(listOf(AiConversation("c1"), AiConversation("c2")))
    override suspend fun deleteConversation(id: String) = AiResult.Ok(Unit)
}

class FakeVoice : VoiceEngine {
    var available = true; var listens = 0; var spoken = mutableListOf<String>(); var stopSpeak = 0
    var onPartial: (String) -> Unit = {}; var onFinal: (String) -> Unit = {}; var onProblem: (VoiceProblem) -> Unit = {}; var onDone: () -> Unit = {}; var tags: List<String> = emptyList()
    override fun recognizerAvailable() = available
    override fun startListening(tags: List<String>, onBegin: () -> Unit, onPartial: (String) -> Unit, onFinal: (String) -> Unit, onProblem: (VoiceProblem) -> Unit) { listens++; this.tags = tags; this.onPartial = onPartial; this.onFinal = onFinal; this.onProblem = onProblem }
    override fun stopListening() {}
    override fun speak(text: String, tags: List<String>, onDone: () -> Unit, onProblem: (VoiceProblem) -> Unit) { spoken += text; this.onDone = onDone }
    override fun stopSpeaking() { stopSpeak++ }
    override fun release() {}
}

private val PENDING = PendingActionDto("p1", "schedule_ride", "pending", "2999-01-01T00:00:00Z", obj("""{"kind":"scheduled_ride","text":"Book it?","when_local":"2026-12-08 08:30","fare_estimate_dzd":640}"""))

class AiChatViewModelTest {
    lateinit var repo: FakeRepo; var online = true; var caps = true; var clock = 1_000L
    lateinit var voice: FakeVoice
    @Before fun setUp() { repo = FakeRepo(); online = true; caps = true; voice = FakeVoice() }
    private fun vm(v: VoiceEngine? = null, lang: String = "fr") = AiChatViewModel(repo, { caps }, { online }, { lang }, v, { clock }, 0L, CoroutineScope(Dispatchers.Unconfined))
    private fun ready(v: VoiceEngine? = null, lang: String = "fr") = vm(v, lang).also { it.open() }
    private val AiChatViewModel.s get() = state.value

    @Test fun hiddenWhenCapabilityOffOrNotConfigured() {
        caps = false; assertEquals(Gate.UNAVAILABLE, vm().also { it.open() }.s.gate)
        caps = true; repo.statusRes = AiResult.Ok(AiStatus(configured = false)); assertEquals(Gate.UNAVAILABLE, vm().also { it.open() }.s.gate)
        repo.statusRes = AiResult.Fail(AiFailure.NotConfigured); assertEquals(Gate.UNAVAILABLE, vm().also { it.open() }.s.gate)
    }
    @Test fun offlineGateAndNoCalls() { online = false; val v = vm(); v.open(); assertEquals(Gate.OFFLINE, v.s.gate); v.setInput("x"); v.sendInput(); assertEquals(0, repo.sent.size) }
    @Test fun consentBeforeFirstUse() {
        repo.statusRes = AiResult.Ok(AiStatus(configured = true, consentAccepted = false))
        val v = ready(); assertEquals(Gate.CONSENT, v.s.gate); assertEquals("v2", v.s.consentVersion)
        v.setInput("hello"); v.sendInput(); assertEquals(0, repo.sent.size); assertEquals(0, repo.created) // no AI call before consent
        v.acceptConsent(); assertEquals(Gate.READY, v.s.gate)
    }
    @Test fun consentVersionMismatchReloadsPolicy() {
        repo.statusRes = AiResult.Ok(AiStatus(configured = true, consentAccepted = false)); repo.giveRes = AiResult.Fail(AiFailure.ConsentMismatch); repo.consentRes = AiResult.Ok(AiConsent("v3", false))
        val v = ready(); v.acceptConsent(); assertEquals(Gate.CONSENT, v.s.gate); assertEquals("v3", v.s.consentVersion); assertEquals(AiFailure.ConsentMismatch, v.s.consentError)
    }
    @Test fun sendKeepsOneConversationAndLangHint() {
        val v = ready(lang = "ar"); v.setInput("a"); v.sendInput(); v.setInput("b"); v.sendInput()
        assertEquals(1, repo.created); assertEquals(listOf("c1", "c1"), repo.sent.map { it.first }); assertEquals("ar", repo.sent.first().third)
        assertEquals(listOf("a", "hi", "b", "hi"), v.s.messages.map { it.text }); assertFalse(v.s.sending)
    }
    @Test fun failedSendKeepsTextAndRetryReusesClientId() {
        val v = ready(); repo.sendRes = AiResult.Fail(AiFailure.Upstream); v.setInput("book"); v.sendInput()
        assertEquals(SendState.FAILED, v.s.messages.single().send); assertEquals(AiFailure.Upstream, v.s.error)
        repo.sendRes = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "ok"))); v.retry(v.s.messages.single().id)
        assertEquals(2, repo.clientIds.size); assertEquals(repo.clientIds[0], repo.clientIds[1]) // replay-safe
        assertEquals(listOf(SendState.SENT), v.s.messages.filter { it.fromUser }.map { it.send }); assertEquals("ok", v.s.messages.last().text)
    }
    @Test fun offlineSendIsNotQueued() { val v = ready(); online = false; v.setInput("x"); v.sendInput(); assertEquals(0, repo.sent.size); assertEquals(AiFailure.Offline, v.s.error); assertTrue(v.s.messages.isEmpty()) }
    @Test fun rateLimitDisablesSending() {
        val v = ready(); repo.sendRes = AiResult.Fail(AiFailure.RateLimited(30)); v.setInput("x"); v.sendInput()
        assertEquals(30, v.s.rateSeconds); assertFalse(v.s.canSend); v.setInput("y"); v.sendInput(); assertEquals(1, repo.sent.size)
    }
    @Test fun noBookingWithoutConfirm() {
        repo.sendRes = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "Book it?"), PENDING))
        val v = ready(); v.setInput("book tomorrow 8:30"); v.sendInput()
        val card = v.s.messages.last(); assertEquals(PendingPhase.PENDING, card.pending!!.phase); assertEquals("Book it?", card.pending!!.text); assertEquals(0, repo.confirmCalls)
    }
    @Test fun confirmShowsServerTextOnlyAfterServerOk() {
        repo.sendRes = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "Book it?"), PENDING)); val v = ready(); v.setInput("x"); v.sendInput()
        v.confirm(v.s.messages.last().id)
        assertEquals(1, repo.confirmCalls); assertEquals(PendingPhase.CONFIRMED, v.s.messages.first { it.pending != null }.pending!!.phase)
        assertEquals("Booked for 2026-12-08 08:30 (server)", v.s.messages.last().text)
        v.confirm(v.s.messages.first { it.pending != null }.id); assertEquals(1, repo.confirmCalls) // no second call
    }
    @Test fun confirmOfflineOrFailureNeverClaimsSuccess() {
        repo.sendRes = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "Book it?"), PENDING)); val v = ready(); v.setInput("x"); v.sendInput(); val id = v.s.messages.last().id
        online = false; v.confirm(id); assertEquals(PendingPhase.FAILED, v.s.messages.last().pending!!.phase); assertEquals(0, repo.confirmCalls)
        online = true; repo.confirmRes = AiResult.Fail(AiFailure.Server(409, "SCHEDULE_IN_PAST", "too soon")); v.confirm(id)
        assertEquals(PendingPhase.FAILED, v.s.messages.first { it.pending != null }.pending!!.phase); assertTrue(v.s.messages.none { it.text.contains("Booked") })
        repo.confirmRes = AiResult.Fail(AiFailure.ActionExpired); v.confirm(id); assertEquals(PendingPhase.EXPIRED, v.s.messages.first { it.pending != null }.pending!!.phase)
    }
    @Test fun cancelActionUsesServer() {
        repo.sendRes = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "Book it?"), PENDING)); val v = ready(); v.setInput("x"); v.sendInput()
        v.cancelAction(v.s.messages.last().id); assertEquals(1, repo.cancelCalls); assertEquals(PendingPhase.CANCELLED, v.s.messages.first { it.pending != null }.pending!!.phase)
    }
    @Test fun tickExpiresLocalCard() {
        repo.sendRes = AiResult.Ok(AiSendResponse(AiMessage("a", "assistant", "q"), PENDING.copy(expiresAt = "1970-01-01T00:00:10Z"))); val v = ready(); v.setInput("x"); v.sendInput()
        assertEquals(PendingPhase.PENDING, v.s.messages.last().pending!!.phase); clock = 20_000; v.tick(); assertEquals(PendingPhase.EXPIRED, v.s.messages.last().pending!!.phase)
    }
    @Test fun historyOnlyLastPendingIsActionableAndOldOnesExpired() {
        val msgs = listOf(AiMessage("1", "user", "go", null, "2026-12-06T10:00:00Z"), AiMessage("2", "assistant", "Book?", "p1", "2026-12-06T10:00:01Z"))
        repo.convDetail = AiResult.Ok(AiConversationDetail("c1", msgs))
        clock = AiChatViewModel.parseIso("2026-12-06T10:05:00Z")!!; val v = ready(); v.openConversation("c1")
        assertEquals(PendingPhase.PENDING, v.s.messages.last().pending!!.phase); assertEquals("Book?", v.s.messages.last().pending!!.text)
        clock = AiChatViewModel.parseIso("2026-12-06T10:30:00Z")!!; v.openConversation("c1"); assertEquals(PendingPhase.EXPIRED, v.s.messages.last().pending!!.phase)
        v.newConversation(); assertNull(v.s.conversationId); assertTrue(v.s.messages.isEmpty())
    }
    @Test fun deleteConversationRemovesFromHistory() { val v = ready(); v.loadHistory(); assertEquals(2, v.s.history.size); v.deleteConversation("c1"); assertEquals(listOf("c2"), v.s.history.map { it.id }) }

    // ---- voice
    @Test fun voiceReviewBeforeSendAndSpeaksReply() {
        val v = ready(voice, "fr"); v.setVoiceMode(true); v.micTapped()
        assertEquals(VoicePhase.LISTENING, v.s.voice.phase); assertEquals("fr-DZ", voice.tags.first())
        voice.onPartial("aller à"); assertEquals("aller à", v.s.voice.partial)
        voice.onFinal("aller à l'aéroport"); assertEquals(VoicePhase.REVIEW, v.s.voice.phase); assertEquals(0, repo.sent.size) // nothing sent before the user confirms the text
        v.editReview("aller à la Grande Poste"); v.sendReview()
        assertEquals("aller à la Grande Poste", repo.sent.single().second); assertEquals(VoicePhase.SPEAKING, v.s.voice.phase); assertEquals(listOf("hi"), voice.spoken)
        voice.onDone(); assertEquals(VoicePhase.IDLE, v.s.voice.phase)
        assertEquals("c1", repo.sent.single().first) // same conversation as text mode
        v.setVoiceMode(false); v.setInput("typed"); v.sendInput(); assertEquals("c1", repo.sent.last().first)
    }
    @Test fun voiceDiscardSendsNothing() { val v = ready(voice); v.setVoiceMode(true); v.micTapped(); voice.onFinal("misheard"); v.discardReview(); assertEquals(0, repo.sent.size); assertEquals(VoicePhase.IDLE, v.s.voice.phase) }
    @Test fun liveLoopAutoSendsSpeaksThenListensAgain() {
        val v = ready(voice); v.setVoiceMode(true); v.setLive(true); v.micTapped(); assertEquals(1, voice.listens)
        voice.onFinal("bonjour"); assertEquals(1, repo.sent.size); assertEquals(VoicePhase.SPEAKING, v.s.voice.phase)
        val during = voice.listens; assertTrue(during >= 2) // barge-in recogniser runs while speaking
        voice.onDone(); assertEquals(VoicePhase.LISTENING, v.s.voice.phase); assertTrue(voice.listens > during)
    }
    @Test fun bargeInInterruptsTts() {
        val v = ready(voice); v.setVoiceMode(true); v.setLive(true); v.micTapped(); voice.onFinal("salut")
        voice.onPartial("uh"); assertEquals(VoicePhase.SPEAKING, v.s.voice.phase)
        voice.onPartial("annuler la course"); assertEquals(VoicePhase.LISTENING, v.s.voice.phase); assertEquals(1, voice.stopSpeak)
        voice.onFinal("annuler la course"); assertEquals("annuler la course", repo.sent.last().second) // live: reviewed (0 ms here) then sent
    }
    @Test fun voiceProblemsFallBackToText() {
        val noRec = FakeVoice().also { it.available = false }; val a = ready(noRec); a.setVoiceMode(true); a.micTapped(); assertEquals(VoiceProblem.NO_RECOGNIZER, a.s.voice.problem)
        val b = ready(voice); b.setVoiceMode(true); online = false; b.micTapped(); assertEquals(VoiceProblem.OFFLINE, b.s.voice.problem); online = true
        b.micTapped(); voice.onProblem(VoiceProblem.NO_PERMISSION); assertEquals(VoiceProblem.NO_PERMISSION, b.s.voice.problem); assertEquals(VoicePhase.IDLE, b.s.voice.phase)
        b.stopVoice(); assertFalse(b.s.voiceMode); b.setInput("typing still works"); b.sendInput(); assertEquals(1, repo.sent.size)
    }
}
