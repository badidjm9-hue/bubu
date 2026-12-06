import Foundation

// BUBU AI passenger logic: failure mapping, pending-action machine, voice machine, locale tags, chat-state reducer,
// notification routing. PURE Foundation only (compiled + tested on Linux). Port of android ui/screens/passenger/ai/AiLogic.kt.
// Rules: a booking exists ONLY after the server answered CONFIRMED to POST /confirm; nothing is queued offline;
// voice never confirms a booking; confirmation sentences are the server's, shown verbatim.

// MARK: - Failure mapping (HTTP status + `{code,message,details}` -> honest message key)

enum AIFailure: Equatable {
    case offline
    case notConfigured          // 503 AI_NOT_CONFIGURED
    case consentRequired        // 403 AI_CONSENT_REQUIRED
    case consentMismatch        // 409 CONSENT_VERSION_MISMATCH
    case actionExpired          // 409 PENDING_ACTION_EXPIRED
    case actionCancelled        // 409 PENDING_ACTION_CANCELLED
    case rateLimited(seconds: Int)
    case dailyCap               // 429 AI_DAILY_CAP
    case upstream               // 502 AI_UPSTREAM_ERROR: nothing was changed
    case memoryDisabled
    case server(http: Int, code: String?, message: String?)
    case unknown

    static func from(http: Int, code: String?, message: String?, retryAfter: Int? = nil) -> AIFailure {
        switch code {
        case "AI_NOT_CONFIGURED": return .notConfigured
        case "AI_CONSENT_REQUIRED": return .consentRequired
        case "CONSENT_VERSION_MISMATCH": return .consentMismatch
        case "PENDING_ACTION_EXPIRED": return .actionExpired
        case "PENDING_ACTION_CANCELLED": return .actionCancelled
        case "AI_DAILY_CAP": return .dailyCap
        case "AI_UPSTREAM_ERROR": return .upstream
        case "MEMORY_DISABLED": return .memoryDisabled
        default: break
        }
        if http == 502 { return .upstream }
        if http == 429 || code == "RATE_LIMITED" { return .rateLimited(seconds: max(1, retryAfter ?? 30)) }
        if http == 503 { return .notConfigured }
        return .server(http: http, code: code, message: message)
    }

    /// Localisation key for the user-facing sentence (the L() lookup happens in the UI layer).
    var messageKey: String {
        switch self {
        case .offline: return "ai.err_offline"
        case .notConfigured: return "ai.unavailable_title"
        case .consentRequired, .consentMismatch: return "ai.consent_changed"
        case .actionExpired: return "ai.st_expired"
        case .actionCancelled: return "ai.st_cancelled"
        case .rateLimited: return "ai.err_rate"
        case .dailyCap: return "ai.err_daily"
        case .upstream: return "ai.err_upstream"
        case .memoryDisabled: return "ai.err_memory"
        case .server: return "ai.err_server"
        case .unknown: return "ai.err_generic"
        }
    }
    /// `%1$d` argument (seconds) or `%1$@` argument (server message) for [messageKey], when it has one.
    var intArg: Int? { if case .rateLimited(let s) = self { return s }; return nil }
    var textArg: String? { if case .server(_, _, let m) = self { return m ?? "" }; return nil }
}

/// Lets view models carry a failure in `Result<_, AIFailure>`.
extension AIFailure: Error {}

// MARK: - Time

enum AITime {
    /// ISO-8601 with or without fractional seconds -> seconds since 1970.
    static func parseISO(_ s: String?) -> Double? {
        guard let s, !s.isEmpty else { return nil }
        let plain = ISO8601DateFormatter()
        if let d = plain.date(from: s) { return d.timeIntervalSince1970 }
        let frac = ISO8601DateFormatter()
        frac.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return frac.date(from: s)?.timeIntervalSince1970
    }
}

enum AIDates {
    /// "YYYY-MM-DD" for `d` in the server's tz (Africa/Algiers by default; the backend plans in that zone).
    static func ymd(_ d: Date, tz: String = "Africa/Algiers") -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US_POSIX")
        f.timeZone = TimeZone(identifier: tz)
        f.dateFormat = "yyyy-MM-dd"
        return f.string(from: d)
    }
}

// MARK: - Locale tags

enum AILocale {
    /// App language -> recogniser / TTS locale identifiers, tried in order.
    static func speechTags(_ lang: String) -> [String] {
        switch String(lang.lowercased().prefix(2)) {
        case "ar": return ["ar-DZ", "ar-SA", "ar"]
        case "fr": return ["fr-DZ", "fr-FR", "fr"]
        default: return ["en-US", "en-GB", "en"]
        }
    }
    /// Language value sent to the backend (`ar|dz|fr|en`); the app has no Darija locale.
    static func apiLang(_ lang: String) -> String {
        switch String(lang.lowercased().prefix(2)) {
        case "ar": return "ar"
        case "fr": return "fr"
        default: return "en"
        }
    }
}

// MARK: - Pending-action state machine

enum PendingPhase: Equatable { case pending, confirming, confirmed, cancelling, cancelled, expired, failed }

struct PendingUi: Equatable {
    var id: String
    var phase: PendingPhase = .pending
    var kind: String = ""
    var summary: AIJSON?
    /// Server-built confirmation sentence, shown verbatim. May be empty for a card rebuilt from history (the message text is used).
    var text: String = ""
    var expiresAt: Double?
    var failure: AIFailure?
    var busy: Bool { phase == .confirming || phase == .cancelling }
    var actionable: Bool { phase == .pending || phase == .failed }
}

enum PendingEvent: Equatable {
    case confirmTapped, cancelTapped, confirmOk, cancelOk
    case failed(AIFailure)
    case tick(Double)
}

enum PendingMachine {
    static func from(_ d: AIPendingDTO, now: Double) -> PendingUi {
        var ui = PendingUi(id: d.id, kind: d.summary.str("kind") ?? d.function, summary: d.summary,
                           text: d.summary.str("text") ?? "", expiresAt: AITime.parseISO(d.expiresAt))
        if let e = ui.expiresAt, e <= now { ui.phase = .expired }
        return ui
    }

    /// History carries no summary (no GET endpoint): the message text is the server's sentence; 10 min expiry assumed.
    static func fromHistory(id: String, text: String, createdAt: String, now: Double) -> PendingUi? {
        guard let created = AITime.parseISO(createdAt) else { return nil }
        let exp = created + 600
        return PendingUi(id: id, phase: exp <= now ? .expired : .pending, text: text, expiresAt: exp)
    }

    static func reduce(_ s: PendingUi, _ e: PendingEvent) -> PendingUi {
        var n = s
        switch e {
        case .confirmTapped: if s.actionable { n.phase = .confirming; n.failure = nil }
        case .cancelTapped: if s.actionable { n.phase = .cancelling; n.failure = nil }
        case .confirmOk: if s.phase == .confirming { n.phase = .confirmed }
        case .cancelOk: if s.phase == .cancelling { n.phase = .cancelled }
        case .failed(let f):
            guard s.busy else { return s }
            switch f {
            case .actionExpired: n.phase = .expired; n.failure = f
            case .actionCancelled: n.phase = .cancelled; n.failure = f
            // offline / 5xx: nothing is claimed; the user may retry (server confirm is idempotent)
            default: n.phase = .failed; n.failure = f
            }
        case .tick(let now):
            if s.actionable, let e = s.expiresAt, e <= now { n.phase = .expired }
        }
        return n
    }
}

/// One row of the server `summary` on the confirm card.
struct PendingRow: Equatable {
    enum Value: Equatable { case text(String), key(String), fareDZD(Int) }
    var labelKey: String
    var value: Value
}

enum PendingSummary {
    static func rows(_ s: AIJSON?) -> [PendingRow] {
        var r: [PendingRow] = []
        if let v = s.place("pickup") { r.append(PendingRow(labelKey: "ai.from", value: .text(v))) }
        if let v = s.place("dropoff") { r.append(PendingRow(labelKey: "ai.to", value: .text(v))) }
        if let v = s.str("when_local") { r.append(PendingRow(labelKey: "ai.when", value: .text(v))) }
        switch s.str("vehicle_type") {
        case "car"?: r.append(PendingRow(labelKey: "ai.vehicle", value: .key("ai.car")))
        case "motorcycle"?: r.append(PendingRow(labelKey: "ai.vehicle", value: .key("ai.moto")))
        default: break
        }
        switch s.str("payment_method") {
        case "cash"?: r.append(PendingRow(labelKey: "ai.payment", value: .key("ai.cash")))
        case "digital"?: r.append(PendingRow(labelKey: "ai.payment", value: .key("ai.digital")))
        default: break
        }
        if let f = s.num("fare_estimate_dzd") { r.append(PendingRow(labelKey: "ai.fare_est", value: .fareDZD(Int(f.rounded())))) }
        return r
    }
    /// Title key of the card from the summary kind.
    static func titleKey(kind: String) -> String {
        switch kind {
        case "scheduled_ride": return "ai.pending_scheduled"
        case "ride", "book_ride_now": return "ai.pending_ride"
        case "routine": return "ai.pending_routine"
        default: return "ai.pending_other"
        }
    }
}

// MARK: - Voice state machine

enum VoicePhase: Equatable { case idle, listening, review, sending, speaking }
enum VoiceProblem: Equatable {
    case none, noPermission, noRecognizer, offline, noSpeech, error, noTTS
    var messageKey: String? {
        switch self {
        case .none: return nil
        case .noPermission: return "ai.vp_perm"
        case .noRecognizer: return "ai.vp_norec"
        case .offline: return "ai.vp_offline"
        case .noSpeech: return "ai.vp_nospeech"
        case .error: return "ai.vp_error"
        case .noTTS: return "ai.vp_notts"
        }
    }
}

struct VoiceState: Equatable {
    var phase: VoicePhase = .idle
    var live = false
    var partial = ""
    var review = ""
    var problem: VoiceProblem = .none
}

enum VoiceEvent: Equatable {
    case startListening
    case partial(String)
    case final(String)
    case problem(VoiceProblem)
    case editReview(String)
    case send                 // user taps Send, or the live auto-send timer fires
    case discardReview
    case replyReady           // assistant text arrived for a voice turn
    case sendFailed
    case spokenDone
    case stopSpeaking
    case bargeIn              // user speech while TTS is speaking
    case setLive(Bool)
    case stop                 // leave voice mode / cancel everything
}

enum VoiceMachine {
    static func reduce(_ s: VoiceState, _ e: VoiceEvent) -> VoiceState {
        var n = s
        switch e {
        case .startListening:
            if s.phase != .sending { n.phase = .listening; n.partial = ""; n.review = ""; n.problem = .none }
        case .partial(let t):
            if s.phase == .listening { n.partial = t }
        case .final(let t):
            guard s.phase == .listening else { return s }
            if t.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                n.phase = .idle; n.problem = .noSpeech; n.partial = ""
            } else {
                n.phase = .review; n.review = t.trimmingCharacters(in: .whitespacesAndNewlines); n.partial = ""
            }
        case .problem(let p):
            n.phase = .idle; n.problem = p; n.partial = ""
            n.live = p == .noSpeech ? s.live : false
        case .editReview(let t):
            if s.phase == .review { n.review = t }
        case .send:
            if s.phase == .review && !s.review.trimmingCharacters(in: .whitespaces).isEmpty { n.phase = .sending }
        case .discardReview:
            if s.phase == .review { n.phase = .idle; n.review = "" }
        case .replyReady:
            if s.phase == .sending { n.phase = .speaking; n.review = "" }
        case .sendFailed:
            if s.phase == .sending { n.phase = .idle; n.live = false }
        case .spokenDone:
            if s.phase == .speaking { n.phase = s.live ? .listening : .idle; if s.live { n.partial = "" } }
        case .stopSpeaking:
            if s.phase == .speaking { n.phase = .idle }
        case .bargeIn:
            if s.phase == .speaking && s.live { n.phase = .listening; n.partial = "" }
        case .setLive(let on):
            n.live = on
        case .stop:
            n = VoiceState()
        }
        return n
    }

    /// A partial of >= 2 words (or >= 6 chars) is real barge-in, not speaker echo of one syllable.
    static func isRealSpeech(_ partial: String) -> Bool {
        let t = partial.trimmingCharacters(in: .whitespacesAndNewlines)
        return t.count >= 6 || t.split(whereSeparator: { $0 == " " || $0 == "\n" }).count >= 2
    }
}

// MARK: - Chat state + reducer (UI-free; the view model only calls these)

enum AIGate: Equatable { case loading, unavailable, offline, consent, ready }
enum AISendState: Equatable { case sending, sent, failed }

struct AIChatMsg: Identifiable, Equatable {
    var id: String = UUID().uuidString
    var fromUser: Bool
    var text: String
    var send: AISendState = .sent
    var pending: PendingUi?
    var clientId: String?
    var viaVoice = false
}

struct AIChatState: Equatable {
    var gate: AIGate = .loading
    var consentVersion = ""
    var consentBusy = false
    var consentError: AIFailure?
    var conversationId: String?
    var messages: [AIChatMsg] = []
    var input = ""
    var sending = false
    var loadingConversation = false
    var error: AIFailure?
    var rateSeconds: Int?
    var voiceMode = false
    var voice = VoiceState()
    var history: [AIConversation] = []
    var historyLoading = false
    var historyError: AIFailure?

    var canSend: Bool { gate == .ready && !sending && rateSeconds == nil }
}

enum AIGateRules {
    /// Entry gate before any network call: capability off -> unavailable, offline -> offline, else needs the status call.
    static func initial(capabilityOn: Bool, online: Bool) -> AIGate {
        if !capabilityOn { return .unavailable }
        if !online { return .offline }
        return .loading
    }
    /// After `GET /ai/status`: nil means "ask /ai/consent for the version to show".
    static func afterStatus(_ s: AIStatus) -> AIGate? {
        if !s.configured { return .unavailable }
        return s.consentAccepted ? .ready : nil
    }
    static func afterConsent(_ c: AIConsent) -> AIGate { c.accepted ? .ready : .consent }
}

extension AIChatState {
    /// Adds the user bubble in `.sending`. A failed message being retried keeps its id AND client_message_id (replay-safe).
    mutating func beginSend(text: String, viaVoice: Bool, retrying: AIChatMsg?) -> AIChatMsg {
        var msg = retrying ?? AIChatMsg(fromUser: true, text: text, clientId: UUID().uuidString, viaVoice: viaVoice)
        msg.send = .sending
        sending = true
        error = nil
        if retrying == nil { input = "" }
        if retrying != nil, let i = messages.firstIndex(where: { $0.id == msg.id }) { messages[i] = msg } else { messages.append(msg) }
        return msg
    }

    mutating func markFailed(_ id: String) {
        sending = false
        if let i = messages.firstIndex(where: { $0.id == id }) { messages[i].send = .failed }
    }

    /// Server answered: user bubble sent, assistant bubble added (with a pending card only if the SERVER sent one).
    mutating func received(userId: String, reply: AIMessage, pending: AIPendingDTO?, now: Double) {
        sending = false
        if let i = messages.firstIndex(where: { $0.id == userId }) { messages[i].send = .sent }
        messages.append(AIChatMsg(fromUser: false, text: reply.content, pending: pending.map { PendingMachine.from($0, now: now) }))
    }

    mutating func updatePending(_ msgId: String, _ f: (PendingUi) -> PendingUi) {
        if let i = messages.firstIndex(where: { $0.id == msgId }), let p = messages[i].pending { messages[i].pending = f(p) }
    }

    mutating func tick(now: Double) {
        for i in messages.indices {
            if let p = messages[i].pending { messages[i].pending = PendingMachine.reduce(p, .tick(now)) }
        }
    }

    /// Server confirm/cancel text (from the REAL result), shown verbatim as a new assistant bubble.
    mutating func appendServerText(_ text: String?) {
        guard let t = text, !t.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return }
        messages.append(AIChatMsg(fromUser: false, text: t))
    }

    /// Opening an old conversation: only the LAST assistant message that has a pending action becomes a card.
    mutating func loadMessages(_ list: [AIMessage], now: Double) {
        let lastIdx = list.lastIndex(where: { $0.pendingActionId != nil })
        messages = list.enumerated().map { (i, m) in
            var card: PendingUi?
            if i == lastIdx, m.role != "user", let pid = m.pendingActionId {
                card = PendingMachine.fromHistory(id: pid, text: m.content, createdAt: m.createdAt, now: now)
            }
            return AIChatMsg(id: m.id.isEmpty ? UUID().uuidString : m.id, fromUser: m.role == "user", text: m.content, pending: card)
        }
        loadingConversation = false
    }
}

// MARK: - Notifications (AI_CONTRACT_V1 section 8)

enum AINotifRoute: Equatable {
    case scheduledRide(String?)
    case routine(String?)
    case driverProposals
    case driverAccepted
    case none
}

enum AINotifications {
    static let passengerTypes = ["ai_booking_confirmed", "scheduled_ride_reminder", "scheduled_driver_assigned", "scheduled_driver_lost",
                                 "scheduled_no_replacement", "scheduled_searching", "scheduled_no_driver", "routine_generated"]
    static let driverTypes = ["scheduled_direct_request", "night_dispatch_available", "scheduled_programme_accepted",
                              "scheduled_ride_reminder", "scheduled_ready_check", "scheduled_passenger_cancelled",
                              "scheduled_rescheduled", "scheduled_assignment_lost", "scheduled_replacement_needed",
                              "scheduled_proposal_lost"]

    static func isAIType(_ type: String) -> Bool {
        let t = type.lowercased()
        return passengerTypes.contains(t) || driverTypes.contains(t)
    }

    /// Where a tap goes. A notification NEVER accepts anything: the driver routes only open a list. `data` carries ids
    /// (`scheduled_ride_id`, `routine_id`); a cached notification may lack them (type-only fallback).
    static func route(type: String, data: [String: String], driver: Bool) -> AINotifRoute {
        let t = type.lowercased()
        if driver {
            switch t {
            case "scheduled_direct_request", "night_dispatch_available", "scheduled_replacement_needed", "scheduled_proposal_lost":
                return .driverProposals
            case "scheduled_programme_accepted", "scheduled_ride_reminder", "scheduled_ready_check", "scheduled_passenger_cancelled",
                 "scheduled_rescheduled", "scheduled_assignment_lost":
                return .driverAccepted
            default: return .none
            }
        }
        switch t {
        case "routine_generated": return .routine(data["routine_id"])
        case "ai_booking_confirmed", "scheduled_ride_reminder", "scheduled_driver_assigned", "scheduled_driver_lost",
             "scheduled_no_replacement", "scheduled_searching", "scheduled_no_driver":
            return .scheduledRide(data["scheduled_ride_id"])
        default: return .none
        }
    }

    /// Material-symbol name (all present in Assets.xcassets) per type.
    static func icon(_ type: String) -> String {
        switch type.lowercased() {
        case "ai_booking_confirmed", "scheduled_programme_accepted": return "check_circle"
        case "scheduled_ride_reminder": return "schedule"
        case "scheduled_driver_assigned": return "verified"
        case "scheduled_driver_lost", "scheduled_no_replacement", "scheduled_assignment_lost", "scheduled_proposal_lost": return "warning"
        case "scheduled_searching", "scheduled_replacement_needed": return "my_location"
        case "scheduled_no_driver", "scheduled_passenger_cancelled": return "cancel"
        case "routine_generated": return "history"
        case "scheduled_direct_request", "night_dispatch_available": return "directions_car"
        case "scheduled_ready_check": return "hourglass_top"
        case "scheduled_rescheduled": return "edit"
        default: return "notifications"
        }
    }
}
