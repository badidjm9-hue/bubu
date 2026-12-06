import Foundation

// BUBU AI (passenger + driver) pure-logic tests. Uses the counters from main.swift. Linux only (no SDK, no mic, no Gemini).

private func chk(_ cond: @autoclosure () -> Bool, _ name: String, line: Int = #line) {
    if cond() { passed += 1; print("PASS \(name)") } else { failed += 1; print("FAIL \(name) (line \(line))") }
}
private func dec<T: Decodable>(_ t: T.Type, _ json: String) -> T { try! JSONDecoder().decode(T.self, from: Data(json.utf8)) }

func runAITests() {
    let now = AITime.parseISO("2026-12-07T10:00:00.000Z")!

    // MARK: capabilities strictness
    chk(!AppCapabilities.allAvailable.aiEnabled, "ai hidden when flag absent / not loaded")
    chk(dec(AppCapabilities.self, #"{"features":{"bubu_ai":true}}"#).aiEnabled, "ai shown only on explicit true")
    chk(!dec(AppCapabilities.self, #"{"features":{"bubu_ai":false}}"#).aiEnabled, "ai hidden on false")
    chk(!dec(AppCapabilities.self, #"{"features":{"bubu_ai":"gemini"}}"#).aiEnabled, "ai hidden on a non-bool value (strict)")
    chk(AppCapabilities.allAvailable.nightDispatchVisible, "night dispatch shown when flag absent")
    chk(!dec(AppCapabilities.self, #"{"features":{"night_dispatch":false}}"#).nightDispatchVisible, "night dispatch hidden when false")
    chk(!dec(AppCapabilities.self, #"{"features":{"routines":false,"scheduled_rides":false}}"#).routinesVisible, "routines hidden when false")

    // MARK: gate
    chk(AIGateRules.initial(capabilityOn: false, online: true) == .unavailable, "gate: capability off -> unavailable (no call)")
    chk(AIGateRules.initial(capabilityOn: true, online: false) == .offline, "gate: offline -> needs internet (nothing queued)")
    chk(AIGateRules.initial(capabilityOn: true, online: true) == .loading, "gate: on + online -> status call")
    chk(AIGateRules.afterStatus(AIStatus(configured: false)) == .unavailable, "gate: not configured -> honest unavailable")
    chk(AIGateRules.afterStatus(AIStatus(configured: true, consentAccepted: false)) == nil, "gate: no consent -> load consent version")
    chk(AIGateRules.afterStatus(AIStatus(configured: true, consentAccepted: true)) == .ready, "gate: consent given -> ready")
    chk(AIGateRules.afterConsent(AIConsent(requiredVersion: "v2", accepted: false)) == .consent, "gate: consent screen shown before first use")

    // MARK: failure mapping
    chk(AIFailure.from(http: 503, code: "AI_NOT_CONFIGURED", message: nil) == .notConfigured, "503 AI_NOT_CONFIGURED")
    chk(AIFailure.from(http: 403, code: "AI_CONSENT_REQUIRED", message: nil) == .consentRequired, "403 AI_CONSENT_REQUIRED re-opens consent")
    chk(AIFailure.from(http: 409, code: "CONSENT_VERSION_MISMATCH", message: nil) == .consentMismatch, "409 consent version mismatch")
    chk(AIFailure.from(http: 409, code: "PENDING_ACTION_EXPIRED", message: nil) == .actionExpired, "409 expired")
    chk(AIFailure.from(http: 409, code: "PENDING_ACTION_CANCELLED", message: nil) == .actionCancelled, "409 cancelled")
    chk(AIFailure.from(http: 429, code: "AI_DAILY_CAP", message: nil) == .dailyCap, "daily cap is not a rate limit")
    chk(AIFailure.from(http: 429, code: "RATE_LIMITED", message: nil, retryAfter: 17) == .rateLimited(seconds: 17), "rate limit keeps retry_after")
    chk(AIFailure.from(http: 429, code: nil, message: nil, retryAfter: nil) == .rateLimited(seconds: 30), "rate limit default 30 s")
    chk(AIFailure.from(http: 502, code: nil, message: nil) == .upstream, "502 = upstream, nothing changed")
    chk(AIFailure.from(http: 503, code: nil, message: nil) == .notConfigured, "bare 503 -> not available")
    chk(AIFailure.from(http: 400, code: "VALIDATION_ERROR", message: "bad") == .server(http: 400, code: "VALIDATION_ERROR", message: "bad"), "other errors keep server code")
    chk(AIFailure.rateLimited(seconds: 9).intArg == 9 && AIFailure.server(http: 400, code: nil, message: "x").textArg == "x", "failure args")
    chk(AIFailure.upstream.messageKey == "ai.err_upstream" && AIFailure.unknown.messageKey == "ai.err_generic", "failure keys")

    // MARK: locale tags
    chk(AILocale.speechTags("ar") == ["ar-DZ", "ar-SA", "ar"], "ar -> ar-DZ first")
    chk(AILocale.speechTags("fr-FR").first == "fr-DZ", "fr -> fr-DZ first")
    chk(AILocale.speechTags("en").first == "en-US" && AILocale.speechTags("de").first == "en-US", "en / unknown -> en-US")
    chk(AILocale.apiLang("ar") == "ar" && AILocale.apiLang("fr") == "fr" && AILocale.apiLang("en") == "en" && AILocale.apiLang("xx") == "en", "api lang")

    // MARK: JSON models
    let send = dec(AISendResponse.self, """
    {"user_message":{"id":"u1","role":"user","content":"hi"},
     "assistant_message":{"id":"a1","role":"assistant","content":"Confirm?"},
     "pending_action":{"id":"p1","function":"schedule_ride","status":"pending","expires_at":"2026-12-07T10:10:00.000Z",
       "summary":{"kind":"scheduled_ride","pickup":{"address_text":"Hydra"},"dropoff":{"address_text":"Airport"},
       "vehicle_type":"car","payment_method":"cash","when_local":"2026-12-08 08:30","tz":"Africa/Algiers",
       "fare_estimate_dzd":640,"fare_is_estimate":true,"text":"Book Hydra to Airport?","extra":{"unknown":[1,2]}}}}
    """)
    chk(send.assistantMessage.content == "Confirm?" && send.pendingAction?.id == "p1", "send response decodes pending action")
    let card = PendingMachine.from(send.pendingAction!, now: now)
    chk(card.text == "Book Hydra to Airport?" && card.kind == "scheduled_ride" && card.phase == .pending, "card: server text verbatim, pending")
    let rows = PendingSummary.rows(card.summary)
    chk(rows.map { $0.labelKey } == ["ai.from", "ai.to", "ai.when", "ai.vehicle", "ai.payment", "ai.fare_est"], "card rows from server summary")
    chk(rows.last?.value == .fareDZD(640), "fare row is the server estimate")
    chk(AIChatState().messages.isEmpty && dec(AISendResponse.self, "{}").pendingAction == nil, "empty reply: no pending card invented")
    chk(dec(AIConversationList.self, #"{"data":[{"id":"c1"},{"id":"c2","title":"T"}]}"#).data.count == 2, "tolerant conversation list")
    chk(dec(AIConsent.self, #"{"required_version":"2026-12-06-draft2","accepted":false}"#).requiredVersion == "2026-12-06-draft2", "consent decode")
    chk(dec(AIActionResponse.self, #"{"pending_action":{"id":"p","status":"confirmed"},"assistant_message":{"content":"Booked."}}"#).pendingStatus == "confirmed", "confirm response")
    let prefs = dec(AIPrefs.self, #"{"memory_enabled":true,"data":{"home":{"address_text":"Rue 1"},"preferred_vehicle":"car","proactive_notifications":false,"quiet_hours":{"start":"22:00","end":"07:00"},"usual_destinations":[{"label":"Work","address_text":"x"}]},"allowed_keys":["home"]}"#)
    chk(AIPrefsView.place(prefs, "home") == "Rue 1" && AIPrefsView.bool(prefs, "proactive_notifications") == false, "prefs view")
    chk(AIPrefsView.memoryKeys(prefs) == ["home", "preferred_vehicle", "usual_destinations"], "memory keys exclude settings + quiet hours")
    chk(AIPrefsView.destinations(prefs) == ["Work"] && AIPrefsView.quiet(prefs).start == "22:00", "destinations + read-only quiet hours")

    // MARK: pending machine (booking exists only after server CONFIRMED)
    var p = PendingUi(id: "p1")
    chk(PendingMachine.reduce(p, .confirmOk).phase == .pending, "ConfirmOk without ConfirmTapped is ignored")
    p = PendingMachine.reduce(p, .confirmTapped)
    chk(p.phase == .confirming && p.busy && !p.actionable, "confirm tapped -> confirming")
    chk(PendingMachine.reduce(p, .confirmTapped).phase == .confirming, "double tap ignored")
    chk(PendingMachine.reduce(p, .confirmOk).phase == .confirmed, "server ok -> confirmed")
    let off = PendingMachine.reduce(p, .failed(.offline))
    chk(off.phase == .failed && off.failure == .offline && off.actionable, "offline confirm stays retryable, never confirmed")
    chk(PendingMachine.reduce(off, .confirmTapped).phase == .confirming, "retry after failure allowed")
    chk(PendingMachine.reduce(p, .failed(.actionExpired)).phase == .expired, "409 expired -> expired")
    chk(PendingMachine.reduce(p, .failed(.actionCancelled)).phase == .cancelled, "409 cancelled -> cancelled")
    chk(PendingMachine.reduce(PendingUi(id: "x"), .failed(.upstream)).phase == .pending, "failure without a busy action ignored")
    let c1 = PendingMachine.reduce(PendingMachine.reduce(PendingUi(id: "x"), .cancelTapped), .cancelOk)
    chk(c1.phase == .cancelled, "cancel flow")
    chk(PendingMachine.reduce(PendingMachine.reduce(PendingUi(id: "x"), .confirmTapped), .cancelOk).phase == .confirming, "cancelOk cannot end a confirm")
    var timed = PendingUi(id: "t", expiresAt: now + 60)
    chk(PendingMachine.reduce(timed, .tick(now)).phase == .pending, "tick before expiry keeps pending")
    timed = PendingMachine.reduce(timed, .tick(now + 61))
    chk(timed.phase == .expired, "tick after expiry -> expired")
    chk(PendingMachine.reduce(PendingMachine.reduce(PendingUi(id: "k", expiresAt: now - 1), .tick(now)), .confirmTapped).phase == .expired, "expired card cannot be confirmed")
    let old = AIPendingDTO(id: "o", function: "schedule_ride", expiresAt: "2026-12-07T09:00:00.000Z", summary: nil)
    chk(PendingMachine.from(old, now: now).phase == .expired, "card created already past expiry is expired")
    chk(PendingMachine.fromHistory(id: "h", text: "Q?", createdAt: "2026-12-07T09:55:00Z", now: now)?.phase == .pending, "history card < 10 min stays pending")
    chk(PendingMachine.fromHistory(id: "h", text: "Q?", createdAt: "2026-12-07T09:40:00Z", now: now)?.phase == .expired, "history card > 10 min expired")
    chk(PendingMachine.fromHistory(id: "h", text: "Q?", createdAt: "garbage", now: now) == nil, "history card with bad date dropped")

    // MARK: chat reducer
    var st = AIChatState(); st.gate = .ready
    chk(st.canSend, "ready chat can send")
    let m1 = st.beginSend(text: "book me a ride", viaVoice: false, retrying: nil)
    chk(st.sending && !st.canSend && st.messages.count == 1 && m1.send == .sending && m1.clientId != nil, "send: bubble added, sending")
    st.markFailed(m1.id)
    chk(!st.sending && st.messages[0].send == .failed && st.messages.count == 1, "failed send keeps the bubble, nothing else added")
    let retried = st.beginSend(text: "x", viaVoice: false, retrying: st.messages[0])
    chk(retried.id == m1.id && retried.clientId == m1.clientId && st.messages.count == 1, "retry reuses id and client_message_id (replay-safe)")
    chk(st.messages.allSatisfy { !($0.pending != nil) }, "no pending card without a server pending_action")
    st.received(userId: m1.id, reply: AIMessage(content: "Which time?"), pending: nil, now: now)
    chk(st.messages.count == 2 && st.messages[0].send == .sent && st.messages[1].pending == nil, "plain reply has no booking card")
    st.received(userId: m1.id, reply: AIMessage(content: "Confirm?"), pending: send.pendingAction, now: now)
    let cardMsg = st.messages.last!
    chk(cardMsg.pending?.phase == .pending, "server pending_action -> card, still NOT confirmed")
    st.updatePending(cardMsg.id) { PendingMachine.reduce($0, .confirmTapped) }
    chk(st.messages.last!.pending?.phase == .confirming, "confirming")
    st.updatePending(cardMsg.id) { PendingMachine.reduce($0, .confirmOk) }
    st.appendServerText("Your ride is booked.")
    chk(st.messages.last!.text == "Your ride is booked." && st.messages.last!.pending == nil, "follow-up text is the server's")
    st.appendServerText("  ")
    chk(st.messages.count == 4, "blank server text not appended")
    st.rateSeconds = 12
    chk(!st.canSend, "rate limit blocks sending")
    st.rateSeconds = nil; st.gate = .consent
    chk(!st.canSend, "no sending before consent")
    var h = AIChatState()
    h.loadMessages([AIMessage(id: "1", role: "user", content: "a", createdAt: "2026-12-07T09:58:00Z"),
                    AIMessage(id: "2", role: "assistant", content: "Confirm A?", pendingActionId: "pa", createdAt: "2026-12-07T09:58:01Z"),
                    AIMessage(id: "3", role: "assistant", content: "Confirm B?", pendingActionId: "pb", createdAt: "2026-12-07T09:59:00Z")], now: now)
    chk(h.messages[1].pending == nil && h.messages[2].pending?.id == "pb" && h.messages[2].pending?.summary == nil, "history: only the last card, text only")
    h.tick(now: now + 700)
    chk(h.messages[2].pending?.phase == .expired, "history card expires by tick")

    // MARK: voice machine
    var v = VoiceState()
    v = VoiceMachine.reduce(v, .startListening)
    chk(v.phase == .listening, "mic tap -> listening")
    v = VoiceMachine.reduce(v, .partial("hello wor"))
    chk(v.partial == "hello wor", "partial transcript shown")
    v = VoiceMachine.reduce(v, .final("  book a ride  "))
    chk(v.phase == .review && v.review == "book a ride", "final -> editable review (not sent)")
    v = VoiceMachine.reduce(v, .editReview("book a ride at 8"))
    chk(v.review == "book a ride at 8", "review is editable")
    chk(VoiceMachine.reduce(v, .discardReview).phase == .idle, "discard returns to idle")
    chk(VoiceMachine.reduce(VoiceState(phase: .review, review: "  "), .send).phase == .review, "blank review cannot be sent")
    v = VoiceMachine.reduce(v, .send)
    chk(v.phase == .sending, "send from review")
    chk(VoiceMachine.reduce(v, .startListening).phase == .sending, "cannot start listening while sending")
    chk(VoiceMachine.reduce(v, .sendFailed).phase == .idle, "send failure -> idle")
    v = VoiceMachine.reduce(v, .replyReady)
    chk(v.phase == .speaking, "reply -> speaking")
    chk(VoiceMachine.reduce(v, .spokenDone).phase == .idle, "spoken (non-live) -> idle")
    chk(VoiceMachine.reduce(v, .bargeIn).phase == .speaking, "barge-in ignored outside live mode")
    var live = VoiceMachine.reduce(v, .setLive(true))
    chk(VoiceMachine.reduce(live, .spokenDone).phase == .listening, "live: spoken -> listens again")
    live = VoiceMachine.reduce(live, .bargeIn)
    chk(live.phase == .listening && live.partial.isEmpty, "live: barge-in interrupts speech and listens")
    chk(VoiceMachine.isRealSpeech("book a") && VoiceMachine.isRealSpeech("bonjour") && !VoiceMachine.isRealSpeech("uh"), "barge-in needs real speech, not an echo syllable")
    let empty = VoiceMachine.reduce(VoiceMachine.reduce(VoiceState(), .startListening), .final("   "))
    chk(empty.phase == .idle && empty.problem == .noSpeech, "empty final -> no speech")
    let noPerm = VoiceMachine.reduce(VoiceState(phase: .listening, live: true), .problem(.noPermission))
    chk(noPerm.phase == .idle && noPerm.problem == .noPermission && !noPerm.live, "permission problem ends live mode, text still works")
    chk(VoiceMachine.reduce(VoiceState(phase: .listening, live: true), .problem(.noSpeech)).live, "silence keeps live mode")
    chk(VoiceMachine.reduce(live, .stop) == VoiceState(), "stop resets everything")
    chk(VoiceProblem.noRecognizer.messageKey == "ai.vp_norec" && VoiceProblem.none.messageKey == nil, "voice problem keys")
    // voice and text share one conversation id: the chat state has ONE conversationId and the voice path uses beginSend
    var shared = AIChatState(); shared.gate = .ready; shared.conversationId = "conv1"
    _ = shared.beginSend(text: "hi", viaVoice: true, retrying: nil)
    chk(shared.conversationId == "conv1" && shared.messages[0].viaVoice, "voice turn lands in the same conversation as text")

    // MARK: dates (Algiers is UTC+1 all year)
    chk(AIDates.ymd(Date(timeIntervalSince1970: AITime.parseISO("2026-12-07T23:30:00Z")!)) == "2026-12-08", "date in Algiers tz (23:30Z is already tomorrow)")
    chk(AIDates.ymd(Date(timeIntervalSince1970: AITime.parseISO("2026-12-07T10:00:00Z")!), tz: "UTC") == "2026-12-07", "date with explicit tz")

    // MARK: scheduled rides / routines
    chk(AIRideRules.stage(status: "scheduled", assignment: "none") == .searching, "stage searching")
    chk(AIRideRules.stage(status: "scheduled", assignment: "assigned") == .assigned, "stage assigned via assignment")
    chk(AIRideRules.stage(status: "activating", assignment: "assigned") == .active, "stage active")
    chk(AIRideRules.stage(status: "no_driver", assignment: "none") == .noDriver, "stage no_driver")
    chk(AIRideRules.editable(.searching) && AIRideRules.editable(.assigned) && !AIRideRules.editable(.completed) && !AIRideRules.editable(.cancelled), "edit rules")
    chk(AIRideRules.splitWhenLocal("2026-12-08 08:30")?.time == "08:30" && AIRideRules.splitWhenLocal("garbage") == nil, "split local time")
    chk(AIRideRules.isDate("2026-12-08") && !AIRideRules.isDate("8/12/2026") && AIRideRules.isTime("08:30") && !AIRideRules.isTime("8:3"), "date/time format")
    let ride = dec(AIScheduledRide.self, """
    {"id":"s1","status":"assigned","pickup":{"address_text":"A"},"dropoff":{"address_text":"B"},"scheduled_at":"2026-12-08T07:30:00.000Z",
     "when_local":"2026-12-08 08:30","fare_estimate_dzd":640,"fare_is_estimate":true,"assignment":"assigned",
     "driver":{"id":"d","name":"Karim","rating":4.8,"vehicle":{"make":"Dacia","model":"Logan","plate_number":"123"}}}
    """)
    chk(ride.driverBrief?.name == "Karim" && ride.driverBrief?.vehicle == "Dacia Logan 123" && ride.driverBrief?.rating == 4.8, "driver brief from tolerant object")
    chk(dec(AIScheduledRide.self, #"{"id":"s2","driver":{"name":"X","vehicle":"Kia"}}"#).driverBrief?.vehicle == "Kia", "driver vehicle as a plain string")
    chk(dec(AIScheduledRide.self, #"{"id":"s3"}"#).driverBrief == nil, "no driver -> none (nothing invented)")
    let routine = dec(AIRoutine.self, """
    {"id":"r1","name":"Work","status":"paused","frequency":"weekly","weekdays":[1,2,3],"time":"07:45","pickup":{"address_text":"Home"},
     "dropoff":{"address_text":"Office"},"vehicle_type":"car","payment_method":"cash","start_date":"2026-12-07","exceptions":["2026-12-10"],
     "upcoming":[{"occurrence_date":"2026-12-08","status":"generated"}]}
    """)
    chk(routine.isPaused && routine.upcoming.first?.date == "2026-12-08" && routine.exceptions == ["2026-12-10"], "routine decode")
    var d = routine.draft
    chk(d.isValid && d.weekdays == [1, 2, 3], "routine -> draft")
    let body = d.body(includeStart: true)
    chk(body["frequency"]?.str == "weekly" && body["start_date"]?.str == "2026-12-07" && body["weekdays"]?.arr?.count == 3, "routine JSON weekly")
    chk(body["fare"] == nil && body["price"] == nil && body["pickup"]?["address_text"]?.str == "Home", "routine JSON has no price field")
    chk(d.body(includeStart: false)["start_date"] == nil, "edit JSON omits start_date")
    d.frequency = "monthly"; d.dayOfMonth = nil
    chk(!d.isValid, "monthly needs a day of month")
    d.dayOfMonth = 31
    chk(d.isValid && d.body(includeStart: true)["day_of_month"]?.number == 31 && d.body(includeStart: true)["weekdays"] == nil, "monthly JSON")
    d.frequency = "weekly"; d.weekdays = []
    chk(!d.isValid, "weekly needs weekdays")
    d.weekdays = [1]; d.endDate = "2026-12-01"
    chk(!d.isValid, "end before start invalid")
    d.endDate = nil; d.time = "8:00"
    chk(!d.isValid, "bad time invalid")
    let enc = String(data: try! JSONEncoder().encode(AIRoutineDraft(pickup: "Home", dropoff: "Work", weekdays: [2, 1], startDate: "2026-12-07").body(includeStart: true)), encoding: .utf8)!
    chk(enc.contains("\"weekdays\":[1,2]") && enc.contains("\"address_text\":\"Home\""), "encodes weekdays sorted + nested address")

    // MARK: notifications
    chk(AINotifications.passengerTypes.count == 8 && AINotifications.driverTypes.count == 10, "all 8 passenger + 10 driver types known")
    chk(AINotifications.route(type: "scheduled_driver_assigned", data: ["scheduled_ride_id": "s1"], driver: false) == .scheduledRide("s1"), "passenger: driver assigned -> ride")
    chk(AINotifications.route(type: "scheduled_searching", data: [:], driver: false) == .scheduledRide(nil), "passenger: type-only fallback")
    chk(AINotifications.route(type: "routine_generated", data: ["routine_id": "r1"], driver: false) == .routine("r1"), "passenger: routine")
    chk(AINotifications.route(type: "payment", data: [:], driver: false) == .none, "unrelated type -> none")
    chk(AINotifications.route(type: "night_dispatch_available", data: [:], driver: true) == .driverProposals, "driver: tomorrow rides -> proposals list")
    chk(AINotifications.route(type: "scheduled_ready_check", data: [:], driver: true) == .driverAccepted, "driver: ready-check -> accepted list")
    chk(AINotifications.route(type: "scheduled_ride_reminder", data: [:], driver: true) == .driverAccepted
        && AINotifications.route(type: "scheduled_ride_reminder", data: [:], driver: false) == .scheduledRide(nil), "reminder routes per app")
    chk(AINotifications.route(type: "scheduled_proposal_lost", data: [:], driver: true) == .driverProposals, "driver: proposal lost -> proposals")
    chk(AINotifications.route(type: "scheduled_ride_reminder", data: [:], driver: true) != .none && AINotifications.route(type: "ai_booking_confirmed", data: [:], driver: true) == .none, "passenger-only type ignored by the driver app")
    chk(AINotifications.driverTypes.allSatisfy { AINotifications.route(type: $0, data: [:], driver: true) != .none }, "every driver type routes to a LIST (never an action)")
    chk(AINotifications.passengerTypes.allSatisfy { AINotifications.route(type: $0, data: [:], driver: false) != .none }, "every passenger type routes")
    chk((AINotifications.passengerTypes + AINotifications.driverTypes).allSatisfy { AINotifications.icon($0) != "notifications" }, "every AI type has its own icon")
    chk(AINotifications.isAIType("SCHEDULED_SEARCHING") && !AINotifications.isAIType("payment"), "isAIType")

    // MARK: deep links
    chk(DeepLink.parse(url: URL(string: "kherja://scheduled/abc-1")!) == .scheduled("abc-1"), "deep link scheduled/{id}")
    chk(DeepLink.parse(url: URL(string: "kherja://scheduled")!) == .scheduled(nil), "deep link scheduled")
    chk(DeepLink.parse(url: URL(string: "kherja://routines")!) == .routines, "deep link routines")
    chk(DeepLink.parse(url: URL(string: "bubudriver://tomorrow")!) == .driverTomorrow, "driver deep link tomorrow")
    chk(DeepLink.parse(url: URL(string: "bubudriver://accepted")!) == .driverAccepted, "driver deep link accepted")
    chk(DeepLink.parse(url: URL(string: "kherja://tomorrow")!) == nil && DeepLink.parse(url: URL(string: "bubudriver://routines")!) == nil, "scheme-scoped links")
    chk(DeepLink.parse(url: URL(string: "kherja://bubu")!) == .bubu, "bubu link unchanged")

    runDriverTests()
}

// MARK: - Driver night dispatch

private func prop(_ id: String, _ t: String, conflicts: [String] = []) -> SchedProposal {
    SchedProposal(id: id, ride: SchedRideView(id: "r" + id, whenLocal: "2026-12-08 " + t, scheduledAt: "2026-12-08T" + t + ":00Z"), conflicts: conflicts)
}

private func runDriverTests() {
    let wire = dec(SchedProposalsResponse.self, """
    {"data":[{"id":"p1","kind":"night","status":"proposed","expires_at":"2026-12-07T20:00:00Z",
      "scheduled_ride":{"id":"s1","pickup":{"address_text":"A"},"dropoff":{"address_text":"B"},"vehicle_type":"car",
      "scheduled_at":"2026-12-08T07:30:00Z","when_local":"2026-12-08 08:30","fare_estimate_dzd":640,"distance_km":7.2},"conflicts":["p2"]}],"guaranteed":false}
    """)
    chk(wire.data.first?.ride.time == "08:30" && wire.data.first?.conflicts == ["p2"] && wire.data.first?.ride.fareEstimateDZD == 640, "proposal decode")
    chk(dec(SchedProposalsResponse.self, "{}").data.isEmpty, "empty proposals tolerant")

    var s = SchedState(proposals: [prop("p1", "08:00", conflicts: ["p2"]), prop("p2", "08:30", conflicts: ["p1"]), prop("p3", "12:00")], rides: [])
    s.loading = false
    s = SchedReducer.toggle(s, "p1")
    chk(s.selected == ["p1"], "select p1")
    s = SchedReducer.toggle(s, "p2")
    chk(s.selected == ["p1"], "overlapping ride cannot join the set")
    s = SchedReducer.toggle(s, "p3")
    chk(s.selected == ["p1", "p3"], "non-overlapping ride joins the set")
    s = SchedReducer.toggle(s, "p3")
    chk(s.selected == ["p1"], "deselect")

    // accept one: only a confirmed 200 moves it to accepted
    let okResp = SchedAcceptResponse(accepted: [SchedRideView(id: "rp1", whenLocal: "2026-12-08 08:00", scheduledAt: "2026-12-08T08:00:00Z")], rejected: [], confirmedByBackend: true)
    let res = SchedWire.fromResponse(okResp)
    var a = SchedReducer.begin(s, ids: ["p1"], bundle: false)
    chk(a.busy == ["p1"], "begin marks busy")
    a = SchedReducer.accepted(a, ids: ["p1"], bundle: false, result: res)
    chk(a.rides?.map { $0.id } == ["rp1"] && a.proposals?.map { $0.id } == ["p2", "p3"] && a.notice?.kind == .accepted && a.busy.isEmpty, "confirmed accept -> accepted list, proposal removed")
    let noConfirm = SchedWire.fromResponse(SchedAcceptResponse(accepted: [SchedRideView(id: "x")], rejected: [], confirmedByBackend: false))
    chk(noConfirm == .failed(.generic, rejected: []), "200 without confirmed_by_backend is NOT an acceptance")
    chk(SchedWire.fromResponse(SchedAcceptResponse(accepted: [], rejected: [], confirmedByBackend: true)) == .failed(.generic, rejected: []), "200 confirmed but empty is NOT an acceptance")
    let fail = SchedReducer.accepted(SchedReducer.begin(s, ids: ["p1"], bundle: false), ids: ["p1"], bundle: false, result: noConfirm)
    chk((fail.rides ?? []).isEmpty && fail.notice?.kind == .failed, "failed accept never touches accepted list")

    // errors
    chk(SchedWire.failure(http: 409, code: "SCHEDULED_RIDE_TAKEN") == .failed(.taken, rejected: []), "409 taken")
    chk(SchedWire.failure(http: 409, code: "SCHEDULE_CONFLICT") == .failed(.conflict, rejected: []), "409 conflict")
    chk(SchedWire.failure(http: 403, code: "COMMISSION_OVERDUE") == .failed(.commission, rejected: []), "403 commission")
    chk(SchedWire.failure(http: 409, code: "WHATEVER") == .failed(.unavailable, rejected: []), "unknown 409 = unavailable, never accepted")
    chk(SchedWire.failure(http: 404, code: nil) == .failed(.unavailable, rejected: []), "404 unavailable")
    chk(SchedWire.failure(http: 500, code: nil) == .failed(.generic, rejected: []), "500 generic")
    let details = dec(AIJSON.self, #"{"rejected":[{"proposal_id":"p1","scheduled_ride_id":"s1","reason":"time_conflict"},{"proposal_id":"p3","reason":"taken"}]}"#)
    let rej = SchedWire.rejected(from: details)
    chk(rej.count == 2 && rej[0].reason == "time_conflict", "details.rejected parsed")
    var b = SchedReducer.begin(s, ids: ["p1", "p3"], bundle: true)
    b = SchedReducer.accepted(b, ids: ["p1", "p3"], bundle: true, result: SchedWire.failure(http: 409, code: "SCHEDULE_CONFLICT", rejected: rej))
    chk(b.notice?.failure == .conflict && b.notice?.lines.count == 2 && !b.bundleBusy, "bundle conflict shows per-ride reasons")
    chk(b.proposals?.map { $0.id } == ["p1", "p2"], "taken ride leaves the list, clashing ride stays (all-or-nothing)")
    chk((b.rides ?? []).isEmpty, "all-or-nothing: nothing accepted on conflict")
    let bundleOk = SchedWire.fromResponse(SchedAcceptResponse(accepted: [SchedRideView(id: "a1", scheduledAt: "1"), SchedRideView(id: "a2", scheduledAt: "2")], confirmedByBackend: true))
    let bo = SchedReducer.accepted(SchedReducer.begin(s, ids: ["p1", "p3"], bundle: true), ids: ["p1", "p3"], bundle: true, result: bundleOk)
    chk(bo.notice?.kind == .bundleAccepted && bo.notice?.count == 2 && bo.selected.isEmpty, "bundle accepted")
    let taken = SchedReducer.accepted(SchedReducer.begin(s, ids: ["p2"], bundle: false), ids: ["p2"], bundle: false, result: .failed(.taken, rejected: []))
    chk(taken.proposals?.contains { $0.id == "p2" } == false, "single ride taken by another driver leaves the list")

    // decline / ready / cancel
    let dc = SchedReducer.declined(SchedReducer.begin(s, ids: ["p3"], bundle: false), id: "p3", failure: nil)
    chk(dc.proposals?.map { $0.id } == ["p1", "p2"] && dc.notice?.kind == .declined, "decline removes proposal")
    let dcFail = SchedReducer.declined(SchedReducer.begin(s, ids: ["p3"], bundle: false), id: "p3", failure: .network)
    chk(dcFail.proposals?.count == 3 && dcFail.notice?.failure == .network, "failed decline keeps proposal")
    var mine = SchedState(rides: [SchedRideView(id: "m1", whenLocal: "2026-12-08 09:00", scheduledAt: "2026-12-08T09:00:00Z")])
    mine = SchedReducer.readyDone(SchedReducer.begin(mine, ids: ["m1"], bundle: false), id: "m1", ok: true, failure: nil)
    chk(mine.rides?.first?.ready == true && mine.notice?.kind == .ready, "ready-check answered")
    let rdFail = SchedReducer.readyDone(mine, id: "m1", ok: false, failure: .offline)
    chk(rdFail.notice?.failure == .offline, "ready offline honest")
    var cc = mine; cc.confirmCancel = "m1"
    let cdone = SchedReducer.cancelDone(cc, id: "m1", replacement: 3, failure: nil)
    chk(cdone.rides?.isEmpty == true && cdone.notice?.kind == .cancelled && cdone.notice?.replacement == 3 && cdone.confirmCancel == nil, "confirmed cancel releases the ride")
    let cfail = SchedReducer.cancelDone(cc, id: "m1", replacement: nil, failure: .network)
    chk(cfail.rides?.count == 1 && cfail.notice?.kind == .failed, "failed cancel keeps the ride")

    // loading
    let l = SchedReducer.loaded(SchedState(), proposals: SchedCallResult(value: [prop("p9", "10:00"), prop("p8", "09:00")], failure: nil),
                                rides: SchedCallResult(value: nil, failure: .offline))
    chk(l.proposals?.map { $0.id } == ["p8", "p9"] && l.loadError == .offline && !l.loading, "loaded: sorted, rides error shown")
    chk(SchedSummary.of([]) == nil, "no summary for empty programme")
    let sm = SchedSummary.of([SchedRideView(id: "a", whenLocal: "2026-12-08 08:30", scheduledAt: "2026-12-08T08:30Z"), SchedRideView(id: "b", whenLocal: "2026-12-08 12:00", scheduledAt: "2026-12-08T12:00Z")])
    chk(sm?.count == 2 && sm?.first == "08:30" && sm?.last == "12:00", "programme summary")
    chk(RejectReason.of("lost") == .taken && RejectReason.of("commission_overdue") == .commission && RejectReason.of("zzz") == .other, "reject reasons")
}
