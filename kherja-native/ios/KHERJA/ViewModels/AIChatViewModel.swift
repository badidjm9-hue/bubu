import Foundation
import Combine

/// BUBU AI chat (passenger app). Text only goes to the backend (speech <-> text is on device). Nothing is queued: offline = "needs
/// internet". A booking exists only after `confirm` succeeded on the server; the confirmation text is the server's, verbatim.
/// All rules live in the pure `AIChatState` / `PendingMachine` / `VoiceMachine` (Linux-tested); this class only does I/O.
/// NOT VERIFIED: never compiled against the SDK, never run against a backend or Gemini.
@MainActor
final class AIChatViewModel: ObservableObject {
    @Published private(set) var s = AIChatState()

    private let api = APIClient.shared
    private let voice: AIVoiceEngine?
    private let capabilityOn: () -> Bool
    private let lang: () -> String
    private var rateTask: Task<Void, Never>?
    private var autoTask: Task<Void, Never>?
    /// Live mode: the recognised text stays editable for this long, then is sent.
    private let autoSendSeconds: Double = 2.5

    init(lang: @escaping () -> String, capabilityOn: @escaping () -> Bool, voice: AIVoiceEngine? = AIVoiceFactory.make()) {
        self.lang = lang
        self.capabilityOn = capabilityOn
        self.voice = voice
        voice?.isOnline = { NetworkMonitor.shared.isOnline }
    }

    var voiceAvailable: Bool { voice != nil }
    private var online: Bool { NetworkMonitor.shared.isOnline }
    private var tags: [String] { AILocale.speechTags(lang()) }
    private func now() -> Double { Date().timeIntervalSince1970 }

    func setInput(_ t: String) { s.input = String(t.prefix(1000)) }
    func dismissError() { s.error = nil }

    // MARK: Gate

    func open() {
        s.gate = AIGateRules.initial(capabilityOn: capabilityOn(), online: online)
        s.consentError = nil
        guard s.gate == .loading else { return }
        Task { await loadStatus() }
    }

    private func loadStatus() async {
        do {
            let status = try await api.aiStatus()
            if let g = AIGateRules.afterStatus(status) { s.gate = g } else { await loadConsent() }
        } catch { fail(AIFailure.map(error), gateOnly: true) }
    }

    private func loadConsent() async {
        do {
            let c = try await api.aiConsent()
            s.consentVersion = c.requiredVersion
            s.gate = AIGateRules.afterConsent(c)
        } catch { fail(AIFailure.map(error), gateOnly: true) }
    }

    func acceptConsent() {
        guard !s.consentBusy else { return }
        s.consentBusy = true
        s.consentError = nil
        Task {
            do {
                _ = try await api.aiGiveConsent(version: s.consentVersion)
                s.consentBusy = false
                s.gate = .ready
            } catch {
                let f = AIFailure.map(error)
                s.consentBusy = false
                s.consentError = f
                if f == .consentMismatch { await loadConsent() }   // policy version moved on: show the new one
            }
        }
    }

    private func fail(_ f: AIFailure, gateOnly: Bool = false) {
        switch f {
        case .notConfigured:
            s.gate = .unavailable; s.sending = false
        case .consentRequired:
            s.sending = false
            Task { await loadConsent() }
        case .offline:
            s.sending = false
            if gateOnly { s.gate = .offline } else { s.error = f }
        case .rateLimited(let sec):
            s.sending = false; s.error = nil
            startRate(sec)
        default:
            s.sending = false
            if gateOnly { s.gate = .unavailable } else { s.error = f }
        }
    }

    private func startRate(_ sec: Int) {
        rateTask?.cancel()
        s.rateSeconds = sec
        rateTask = Task { [weak self] in
            var r = sec
            while r > 0 {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                if Task.isCancelled { return }
                r -= 1
                self?.s.rateSeconds = r > 0 ? r : nil
            }
        }
    }

    // MARK: Messaging

    func sendInput() {
        let t = s.input.trimmingCharacters(in: .whitespacesAndNewlines)
        if !t.isEmpty { _ = send(t, viaVoice: false, retrying: nil) }
    }

    func retry(_ msgId: String) {
        guard let m = s.messages.first(where: { $0.id == msgId && $0.send == .failed }) else { return }
        _ = send(m.text, viaVoice: m.viaVoice, retrying: m)
    }

    /// Returns false (nothing sent) when the turn cannot start.
    @discardableResult
    private func send(_ text: String, viaVoice: Bool, retrying: AIChatMsg?) -> Bool {
        guard s.canSend else { return false }
        guard online else { s.error = .offline; return false }
        let userMsg = s.beginSend(text: text, viaVoice: viaVoice, retrying: retrying)
        let clientId = userMsg.clientId ?? UUID().uuidString
        let apiLang = AILocale.apiLang(lang())
        Task {
            do {
                var convId = s.conversationId
                if convId == nil {
                    let c = try await api.aiCreateConversation(lang: apiLang)
                    s.conversationId = c.id
                    convId = c.id
                }
                let r = try await api.aiSend(conversationId: convId ?? "", text: text, lang: apiLang, clientMessageId: clientId)
                s.received(userId: userMsg.id, reply: r.assistantMessage, pending: r.pendingAction, now: now())
                if s.voiceMode && viaVoice { speakReply(r.assistantMessage.content) }
            } catch {
                s.markFailed(userMsg.id)
                fail(AIFailure.map(error))
                if s.voice.phase == .sending { v(.sendFailed) }
            }
        }
        return true
    }

    // MARK: Pending actions

    func confirm(_ msgId: String) { act(msgId, confirm: true) }
    func cancelAction(_ msgId: String) { act(msgId, confirm: false) }
    func tick() { s.tick(now: now()) }

    private func act(_ msgId: String, confirm: Bool) {
        guard let p = s.messages.first(where: { $0.id == msgId })?.pending, p.actionable else { return }
        if !online {
            s.updatePending(msgId) { PendingMachine.reduce(PendingMachine.reduce($0, .confirmTapped), .failed(.offline)) }
            return
        }
        s.updatePending(msgId) { PendingMachine.reduce($0, confirm ? .confirmTapped : .cancelTapped) }
        Task {
            do {
                let r: AIActionResponse
                if confirm { r = try await api.aiConfirm(actionId: p.id) } else { r = try await api.aiCancelAction(actionId: p.id) }
                s.updatePending(msgId) { PendingMachine.reduce($0, confirm ? .confirmOk : .cancelOk) }
                // Server-built text from the REAL result / cancel note: shown verbatim, never composed here.
                s.appendServerText(r.assistantMessage?.content)
            } catch {
                let f = AIFailure.map(error)
                s.updatePending(msgId) { PendingMachine.reduce($0, .failed(f)) }
                if f != .actionExpired && f != .actionCancelled { fail(f) }
            }
        }
    }

    /// "Change" = cancel the server action, then prefill the input so the user describes the change (the backend has no
    /// in-place edit of a pending action).
    func change(_ msgId: String, prefix: String) {
        cancelAction(msgId)
        s.input = prefix
    }

    // MARK: Conversations

    func newConversation() {
        stopVoice()
        s.conversationId = nil; s.messages = []; s.input = ""; s.error = nil
    }

    func openConversation(_ id: String) {
        stopVoice()
        s.loadingConversation = true; s.conversationId = id; s.messages = []; s.error = nil
        Task {
            do {
                let d = try await api.aiConversation(id: id)
                s.loadMessages(d.messages, now: now())
            } catch {
                s.loadingConversation = false; s.conversationId = nil
                fail(AIFailure.map(error))
            }
        }
    }

    func loadHistory() {
        guard online else { s.historyError = .offline; return }
        s.historyLoading = true; s.historyError = nil
        Task {
            do {
                s.history = try await api.aiConversations()
                s.historyLoading = false
            } catch {
                let f = AIFailure.map(error)
                s.historyLoading = false; s.historyError = f
                if f == .notConfigured || f == .consentRequired { fail(f) }
            }
        }
    }

    func deleteConversation(_ id: String) {
        Task {
            do {
                try await api.aiDeleteConversation(id: id)
                s.history.removeAll { $0.id == id }
                if s.conversationId == id { s.conversationId = nil; s.messages = [] }
            } catch { s.historyError = AIFailure.map(error) }
        }
    }

    func deleteAll() {
        Task {
            do {
                try await api.aiDeleteAllConversations()
                s.history = []; s.conversationId = nil; s.messages = []
            } catch { s.historyError = AIFailure.map(error) }
        }
    }

    // MARK: Voice (same conversation_id as text)

    private func v(_ e: VoiceEvent) { s.voice = VoiceMachine.reduce(s.voice, e) }

    func setVoiceMode(_ on: Bool) { if on { s.voiceMode = true } else { stopVoice() } }

    func stopVoice() {
        autoTask?.cancel()
        voice?.stopListening(); voice?.stopSpeaking()
        s.voiceMode = false; s.voice = VoiceState()
    }

    func setLive(_ on: Bool) {
        v(.setLive(on))
        if !on && s.voice.phase == .listening { voice?.stopListening(); v(.stop) }
    }

    func micTapped() {
        guard let eng = voice else { v(.problem(.noRecognizer)); return }
        switch s.voice.phase {
        case .listening: eng.stopListening(); v(.problem(.none))
        case .speaking: stopSpeaking()
        case .sending: break
        default:
            // A voice turn is only text on the wire, and nothing is queued: it needs internet to be SENT.
            guard online else { v(.problem(.offline)); return }
            guard eng.recognizerAvailable(tags: tags) else { v(.problem(.noRecognizer)); return }
            eng.requestPermission { [weak self] problem in
                guard let self else { return }
                if problem == .none { self.autoTask?.cancel(); self.listen() } else { self.v(.problem(problem)) }
            }
        }
    }

    private func listen() {
        guard let eng = voice else { return }
        v(.startListening)
        eng.startListening(tags: tags,
                           onPartial: { [weak self] t in self?.v(.partial(t)) },
                           onFinal: { [weak self] t in self?.onFinal(t) },
                           onProblem: { [weak self] p in
                               guard let self else { return }
                               if self.s.voice.phase != .speaking { self.v(.problem(p)) }
                           })
    }

    private func onFinal(_ text: String) {
        v(.final(text))
        let vs = s.voice
        // Live mode: the recognised text stays visible and editable for a short delay before it is sent.
        if vs.phase == .review && vs.live {
            autoTask?.cancel()
            let delay = autoSendSeconds
            autoTask = Task { [weak self] in
                try? await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000))
                if Task.isCancelled { return }
                self?.sendReview()
            }
        }
    }

    func editReview(_ t: String) { autoTask?.cancel(); v(.editReview(t)) }
    func discardReview() { autoTask?.cancel(); v(.discardReview) }

    func sendReview() {
        autoTask?.cancel()
        let t = s.voice.review.trimmingCharacters(in: .whitespacesAndNewlines)
        guard s.voice.phase == .review, !t.isEmpty else { return }
        v(.send)
        if !send(t, viaVoice: true, retrying: nil) { v(.sendFailed) }
    }

    private func speakReply(_ text: String) {
        v(.replyReady)
        guard voice != nil, !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { v(.stopSpeaking); return }
        speakNow(text)
    }

    private func speakNow(_ text: String) {
        guard let eng = voice else { return }
        eng.speak(text, tags: tags,
                  onDone: { [weak self] in self?.onSpoken() },
                  onProblem: { [weak self] p in self?.v(.stopSpeaking); self?.v(.problem(p)) })
        // Barge-in: in live mode the recogniser listens while the voice speaks; real speech interrupts it.
        if s.voice.live && eng.recognizerAvailable(tags: tags) {
            eng.startListening(tags: tags,
                               onPartial: { [weak self] p in
                                   guard let self else { return }
                                   if self.s.voice.phase == .speaking && VoiceMachine.isRealSpeech(p) {
                                       eng.stopSpeaking(); self.v(.bargeIn); self.v(.partial(p))
                                   } else if self.s.voice.phase == .listening { self.v(.partial(p)) }
                               },
                               onFinal: { [weak self] t in
                                   if self?.s.voice.phase == .listening { self?.onFinal(t) }
                               },
                               onProblem: { [weak self] p in
                                   if self?.s.voice.phase == .listening { self?.v(.problem(p)) }
                               })
        }
    }

    private func onSpoken() {
        guard s.voice.phase == .speaking else { return }   // already interrupted (barge-in / stop)
        voice?.stopListening()
        v(.spokenDone)
        if s.voice.phase == .listening { listen() }
    }

    func stopSpeaking() { voice?.stopSpeaking(); voice?.stopListening(); v(.stopSpeaking) }

    /// Speaker button on an assistant bubble (text mode too).
    func speak(_ msgId: String) {
        guard let t = s.messages.first(where: { $0.id == msgId })?.text else { return }
        guard voice != nil else { v(.problem(.noTTS)); return }
        stopSpeaking()
        s.voice.phase = .speaking; s.voice.problem = .none
        speakNow(t)
    }

    func shutdown() {
        autoTask?.cancel(); rateTask?.cancel()
        voice?.releaseAudio()
    }
}
