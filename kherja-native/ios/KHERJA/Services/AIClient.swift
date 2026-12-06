import Foundation

// BUBU AI + scheduling + driver night dispatch endpoints (design/AI_CONTRACT_V1.md). Thin: no cache, no queue, no retry.
// A chat turn or a booking change exists only as a live server response (offline => `.offline`, "needs internet").
// NOT VERIFIED against a live backend or real Gemini (shapes from the contract + Android parity).

extension APIClient {
    // MARK: Consent + status

    func aiStatus() async throws -> AIStatus { try await request("ai/status") }
    func aiConsent() async throws -> AIConsent { try await request("ai/consent") }
    func aiGiveConsent(version: String) async throws -> AIConsent {
        try await request("ai/consent", method: "POST", body: ["version": version])
    }
    func aiWithdrawConsent() async throws { let _: EmptyResponse = try await request("ai/consent", method: "DELETE") }

    // MARK: Conversations

    func aiCreateConversation(lang: String) async throws -> AIConversation {
        try await request("ai/conversations", method: "POST", body: ["lang": lang])
    }
    func aiConversations() async throws -> [AIConversation] {
        let list: AIConversationList = try await request("ai/conversations", query: ["limit": "50"])
        return list.data
    }
    func aiConversation(id: String) async throws -> AIConversationDetail { try await request("ai/conversations/\(id)") }
    func aiDeleteConversation(id: String) async throws { let _: EmptyResponse = try await request("ai/conversations/\(id)", method: "DELETE") }
    func aiDeleteAllConversations() async throws { let _: EmptyResponse = try await request("ai/conversations", method: "DELETE") }

    /// `clientMessageId` makes a retry replay-safe (the server returns the stored reply: no second model call, no second action).
    func aiSend(conversationId: String, text: String, lang: String, clientMessageId: String) async throws -> AISendResponse {
        try await request("ai/conversations/\(conversationId)/messages", method: "POST",
                          body: ["text": text, "lang": lang, "client_message_id": clientMessageId])
    }
    func aiConfirm(actionId: String) async throws -> AIActionResponse {
        try await request("ai/pending-actions/\(actionId)/confirm", method: "POST", body: [String: String]())
    }
    func aiCancelAction(actionId: String) async throws -> AIActionResponse {
        try await request("ai/pending-actions/\(actionId)/cancel", method: "POST", body: [String: String]())
    }

    // MARK: Memory

    func aiPrefs() async throws -> AIPrefs { try await request("ai/prefs") }
    func aiSetPref(key: String, value: AIJSON) async throws {
        let _: EmptyResponse = try await request("ai/prefs/\(key)", method: "PUT", body: ["value": value])
    }
    func aiDeletePref(key: String) async throws { let _: EmptyResponse = try await request("ai/prefs/\(key)", method: "DELETE") }
    func aiDeleteAllPrefs() async throws { let _: EmptyResponse = try await request("ai/prefs", method: "DELETE") }

    // MARK: Scheduled rides + routines (passenger)

    func scheduledRides() async throws -> [AIScheduledRide] {
        let list: AIScheduledRideList = try await request("scheduled-rides", query: ["page_size": "50"])
        return list.data
    }
    /// `date` "YYYY-MM-DD", `time` "HH:MM" (the server's tz, Africa/Algiers by default).
    func rescheduleRide(id: String, date: String, time: String) async throws -> AIScheduledRide {
        try await request("scheduled-rides/\(id)", method: "PATCH",
                          body: ["local": AIJSON.object(["date": .string(date), "time": .string(time)])])
    }
    func cancelScheduledRide(id: String) async throws -> AIScheduledRide {
        try await request("scheduled-rides/\(id)/cancel", method: "POST", body: ["reason": "changed_plans"],
                          idempotencyKey: UUID().uuidString)
    }

    func routines() async throws -> [AIRoutine] {
        let list: AIRoutineList = try await request("routines")
        return list.data
    }
    func routine(id: String) async throws -> AIRoutine { try await request("routines/\(id)") }
    func createRoutine(_ draft: AIRoutineDraft) async throws -> AIRoutine {
        try await request("routines", method: "POST", body: draft.body(includeStart: true), idempotencyKey: UUID().uuidString)
    }
    func editRoutine(id: String, draft: AIRoutineDraft) async throws -> AIRoutine {
        try await request("routines/\(id)", method: "PATCH", body: draft.body(includeStart: false))
    }
    func pauseRoutine(id: String) async throws -> AIRoutine {
        try await request("routines/\(id)/pause", method: "POST", body: [String: String]())
    }
    func resumeRoutine(id: String) async throws -> AIRoutine {
        try await request("routines/\(id)/resume", method: "POST", body: [String: String]())
    }
    func deleteRoutine(id: String) async throws { let _: EmptyResponse = try await request("routines/\(id)", method: "DELETE") }
    func skipRoutineDay(id: String, date: String, skip: Bool) async throws -> AIRoutine {
        try await request("routines/\(id)/skip", method: "POST", body: ["date": AIJSON.string(date), "skip": AIJSON.bool(skip)])
    }

    // MARK: Driver: tomorrow's proposals + programme

    func schedProposals() async throws -> [SchedProposal] {
        let r: SchedProposalsResponse = try await request("drivers/scheduled-proposals")
        return r.data
    }
    func schedRides() async throws -> [SchedRideView] {
        let r: SchedRidesResponse = try await request("drivers/scheduled-rides")
        return r.data
    }
    func schedAccept(id: String) async throws -> SchedAcceptResponse {
        try await request("drivers/scheduled-proposals/\(id)/accept", method: "POST", body: [String: String](),
                          idempotencyKey: UUID().uuidString)
    }
    /// All-or-nothing (`allow_partial: false`): either every ride is assigned or none.
    func schedAcceptBundle(ids: [String]) async throws -> SchedAcceptResponse {
        try await request("drivers/scheduled-proposals/accept-bundle", method: "POST",
                          body: ["proposal_ids": AIJSON.array(ids.map { .string($0) }), "allow_partial": AIJSON.bool(false)],
                          idempotencyKey: UUID().uuidString)
    }
    func schedDecline(id: String) async throws {
        let _: EmptyResponse = try await request("drivers/scheduled-proposals/\(id)/decline", method: "POST", body: [String: String]())
    }
    func schedReady(id: String) async throws -> SchedReadyResponse {
        try await request("drivers/scheduled-rides/\(id)/ready", method: "POST", body: [String: String]())
    }
    func schedCancel(id: String) async throws -> SchedCancelResponse {
        try await request("drivers/scheduled-rides/\(id)/cancel", method: "POST", body: [String: String](),
                          idempotencyKey: UUID().uuidString)
    }
}

// MARK: - Error mapping (APIError / URLError -> pure failure types)

extension AIFailure {
    static func map(_ error: Error) -> AIFailure {
        if let api = error as? APIError {
            switch api {
            case .offline: return .offline
            case .rateLimited(_, let retry): return .from(http: 429, code: "RATE_LIMITED", message: nil, retryAfter: retry)
            case .api(let code, let message, let status, _): return .from(http: status, code: code, message: message)
            case .server(let status): return .from(http: status, code: nil, message: nil)
            case .unauthorized, .decoding, .otpExpired, .unknown: return .unknown
            }
        }
        if error is URLError { return .offline }
        return .unknown
    }

    /// Sentence for the UI (localised in the view layer).
    var localized: String {
        if let n = intArg { return String(format: L(messageKey), n) }
        if let t = textArg { return String(format: L(messageKey), t) }
        return L(messageKey)
    }
}

extension DispatchFailure {
    /// Transport / reachability errors on a non-accept call (ready, decline, cancel, lists).
    static func map(_ error: Error) -> DispatchFailure {
        if let api = error as? APIError {
            switch api {
            case .offline: return .offline
            case .api(let code, _, let status, _):
                if case .failed(let f, _) = SchedWire.failure(http: status, code: code) { return f }
                return .generic
            case .server(let status):
                if case .failed(let f, _) = SchedWire.failure(http: status, code: nil) { return f }
                return .generic
            case .rateLimited, .unauthorized, .decoding, .otpExpired, .unknown: return .generic
            }
        }
        // A lost reply is NOT a success: callers re-read the server lists to learn the truth.
        if error is URLError { return .network }
        return .generic
    }
}

/// Result of an accept / bundle call: the pure `AcceptResult`, built only from the server's answer.
enum SchedAccepting {
    static func result(_ block: () async throws -> SchedAcceptResponse) async -> AcceptResult {
        do { return SchedWire.fromResponse(try await block()) }
        catch let APIError.api(code, _, status, details) {
            return SchedWire.failure(http: status, code: code, rejected: SchedWire.rejected(from: details.map { AIJSON.object($0.mapValues(AIJSON.init(json:))) }))
        } catch APIError.offline {
            return .failed(.offline, rejected: [])
        } catch {
            return .failed(DispatchFailure.map(error), rejected: [])
        }
    }
}

extension AIJSON {
    /// Bridges the app-wide `JSONValue` (APIError.details) into the pure JSON type.
    init(json: JSONValue) {
        switch json {
        case .string(let s): self = .string(s)
        case .int(let i): self = .int(i)
        case .double(let d): self = .double(d)
        case .bool(let b): self = .bool(b)
        case .null: self = .null
        case .array(let a): self = .array(a.map { AIJSON(json: $0) })
        case .object(let o): self = .object(o.mapValues { AIJSON(json: $0) })
        }
    }
}
