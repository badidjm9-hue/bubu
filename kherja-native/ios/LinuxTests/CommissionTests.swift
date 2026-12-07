import Foundation

// Commission payments V2 pure-logic tests (validation, status mapping, drafts, idempotency, error mapping, JSON models,
// timeline, time display, notification routing, multipart). Counters come from main.swift. Linux only.

private func chk(_ cond: @autoclosure () -> Bool, _ name: String, line: Int = #line) {
    if cond() { passed += 1; print("PASS \(name)") } else { failed += 1; print("FAIL \(name) (line \(line))") }
}
private func dec<T: Decodable>(_ t: T.Type, _ json: String) -> T { try! JSONDecoder().decode(T.self, from: Data(json.utf8)) }

private final class MemoryBacking: CommissionDraftBacking {
    var store: [String: Data] = [:]
    func loadData(forKey key: String) -> Data? { store[key] }
    func storeData(_ data: Data?, forKey key: String) { store[key] = data }
}

func runCommissionTests() {
    // MARK: amount
    chk(CommissionValidation.amount("300", payableDZD: 500) == .ok(300), "amount ok")
    chk(CommissionValidation.amount("500", payableDZD: 500) == .ok(500), "amount equal to payable ok (full)")
    chk(CommissionValidation.amount("501", payableDZD: 500) == .tooHigh(max: 500), "overpay refused with the max")
    chk(CommissionValidation.amount("0", payableDZD: 500) == .invalid, "zero refused")
    chk(CommissionValidation.amount("", payableDZD: 500) == .empty, "empty amount")
    chk(CommissionValidation.amount("12.5", payableDZD: 500) == .invalid, "decimal refused")
    chk(CommissionValidation.amount("-5", payableDZD: 500) == .invalid, "negative refused")
    chk(CommissionValidation.amount("1 200", payableDZD: 2000) == .ok(1200), "space thousands separator ignored")
    chk(CommissionValidation.amount("\u{0663}\u{0660}\u{0660}", payableDZD: 500) == .ok(300), "Arabic-Indic digits accepted")
    chk(CommissionValidation.amount("\u{06F4}\u{06F0}", payableDZD: 500) == .ok(40), "Persian digits accepted")
    chk(CommissionValidation.amount("100", payableDZD: 0) == .nothingPayable, "nothing payable when payable is 0")
    chk(CommissionValidation.amount("99999999999", payableDZD: 500) == .invalid, "absurdly long number invalid")
    chk(CommissionAmountCheck.tooHigh(max: 500).message?.amount == 500, "tooHigh message carries the max")

    // MARK: reference
    chk(CommissionValidation.reference("FX 889977") == .ok("FX 889977"), "reference with space ok")
    chk(CommissionValidation.reference("  FX889977  ") == .ok("FX889977"), "reference trimmed")
    chk(CommissionValidation.reference("") == .empty, "reference empty")
    chk(CommissionValidation.reference("ab1") == .bad, "reference too short")
    chk(CommissionValidation.reference(String(repeating: "A", count: 41)) == .bad, "reference too long")
    chk(CommissionValidation.reference(String(repeating: "A", count: 40)) == .ok(String(repeating: "A", count: 40)), "reference 40 ok")
    chk(CommissionValidation.reference("-FX1234") == .bad, "reference cannot start with punctuation")
    chk(CommissionValidation.reference("FX#1234") == .bad, "reference rejects #")
    chk(CommissionValidation.reference("A.-/.") == .bad, "reference needs 3 letters or digits")
    chk(CommissionValidation.reference("A1.2") == .ok("A1.2"), "reference with dot ok")
    chk(CommissionValidation.reference("\u{0661}\u{0662}\u{0663}\u{0664}") == .bad, "reference is ASCII only (server charset)")

    // MARK: proof
    let jpeg = Data([0xFF, 0xD8, 0xFF, 0xE0, 0, 0, 0, 0, 0, 0, 0, 0])
    let png = Data([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0])
    let webp = Data([0x52, 0x49, 0x46, 0x46, 1, 2, 3, 4, 0x57, 0x45, 0x42, 0x50])
    let pdf = Data("%PDF-1.4 x".utf8)
    let heic = Data([0, 0, 0, 0x18, 0x66, 0x74, 0x79, 0x70, 0x68, 0x65, 0x69, 0x63])
    chk(CommissionProof.sniff(jpeg) == "image/jpeg", "sniff jpeg")
    chk(CommissionProof.sniff(png) == "image/png", "sniff png")
    chk(CommissionProof.sniff(webp) == "image/webp", "sniff webp")
    chk(CommissionProof.sniff(pdf) == "application/pdf", "sniff pdf")
    chk(CommissionProof.sniff(heic) == nil, "HEIC is not accepted as is (view converts to JPEG)")
    chk(CommissionProof.sniff(Data()) == nil, "sniff empty")
    chk(CommissionProof.check(size: nil, mime: nil) == .missing, "proof missing")
    chk(CommissionProof.check(size: 0, mime: "image/jpeg") == .empty, "proof empty file")
    chk(CommissionProof.check(size: 100, mime: "image/heic") == .badType, "proof heic refused")
    chk(CommissionProof.check(size: CommissionProof.maxBytes + 1, mime: "image/png") == .tooLarge, "proof too large")
    chk(CommissionProof.check(size: CommissionProof.maxBytes, mime: "application/pdf") == .ok, "proof at the limit ok")
    chk(CommissionProof.fileName(mime: "application/pdf") == "proof.pdf" && CommissionProof.fileName(mime: "image/jpeg") == "proof.jpg", "proof file names")

    // MARK: form
    var form = CommissionFormInput(method: "flexy", amountText: "300", reference: "FX 889977", proofSize: 1000,
                                   proofMime: "image/jpeg", payableDZD: 500)
    chk(CommissionFormCheck.evaluate(form).isValid, "valid form")
    chk(CommissionFormCheck.evaluate(form).amountDZD == 300 && CommissionFormCheck.evaluate(form).cleanReference == "FX 889977", "form exposes clean values")
    form.proofSize = nil
    chk(!CommissionFormCheck.evaluate(form).isValid && CommissionFormCheck.evaluate(form).proof == .missing, "proof is required")
    form.requiresProof = false
    chk(CommissionFormCheck.evaluate(form).isValid, "proof optional only when the method says so")
    form.requiresProof = true; form.proofSize = 10; form.reference = ""
    chk(!CommissionFormCheck.evaluate(form).isValid, "reference is required")
    form.reference = "FX 889977"; form.amountText = "600"
    chk(!CommissionFormCheck.evaluate(form).isValid, "overpay blocks the form")
    form.amountText = "300"; form.method = ""
    chk(!CommissionFormCheck.evaluate(form).isValid, "method is required")

    chk(CommissionRespondCheck.evaluate(message: "  ", hasProof: false) == .messageRequired, "respond needs message or proof")
    chk(CommissionRespondCheck.evaluate(message: "", hasProof: true) == .ok, "respond with proof only ok")
    chk(CommissionRespondCheck.evaluate(message: "Here is the full receipt", hasProof: false) == .ok, "respond with message ok")
    chk(CommissionRespondCheck.evaluate(message: String(repeating: "x", count: 501), hasProof: false) == .messageTooLong, "respond message max 500")

    // MARK: status mapping
    chk(CommissionStatus(raw: "pending") == .pending && CommissionStatus(raw: nil) == .pending && CommissionStatus(raw: "") == .pending, "pending / missing status")
    chk(CommissionStatus(raw: "needs_info") == .needsInfo && CommissionStatus(raw: "NEEDS_INFO") == .needsInfo, "needs_info status")
    chk(CommissionStatus.needsInfo.needsAction && !CommissionStatus.needsInfo.isFinal && CommissionStatus.needsInfo.reservesAmount, "needs_info = action required, not final, reserves")
    chk(CommissionStatus.approved.isFinal && !CommissionStatus.approved.reservesAmount, "approved is final")
    chk(CommissionStatus(raw: "on_hold") == .unknown("on_hold"), "unknown status kept")
    chk(!CommissionStatus(raw: "on_hold").isFinal && !CommissionStatus(raw: "on_hold").needsAction && CommissionStatus(raw: "on_hold").tone == .neutral, "unknown status = neutral waiting")
    chk(CommissionStatus.approved.tone == .success && CommissionStatus.rejected.tone == .danger && CommissionStatus.pending.tone == .warning, "status tones")

    // MARK: timeline
    chk(CommissionTimeline.steps(for: .pending).map { $0.state } == [.done, .current, .upcoming], "pending timeline")
    chk(CommissionTimeline.steps(for: .needsInfo).contains(CommissionTimelineStep(kind: .needsInfo, state: .action)), "needs_info timeline has an action step")
    chk(CommissionTimeline.steps(for: .approved).last == CommissionTimelineStep(kind: .approved, state: .done), "approved timeline ends done")
    chk(CommissionTimeline.steps(for: .rejected).last == CommissionTimelineStep(kind: .rejected, state: .failed), "rejected timeline ends failed")
    chk(CommissionTimeline.steps(for: .unknown("zzz")) == CommissionTimeline.steps(for: .pending), "unknown status shows as under review")

    // MARK: failure mapping
    func fail(_ s: Int, _ code: String?, _ reason: String?, retry: Int? = nil) -> CommissionFailure {
        CommissionFailure.map(status: s, code: code, reason: reason, message: "Remaining 200 DZD", retryAfterSec: retry)
    }
    chk(fail(0, nil, nil).kind == .offline && fail(0, nil, nil).keepsAttemptKey, "status 0 = offline, keeps key")
    chk(fail(400, "VALIDATION_ERROR", "amount_too_high").kind == .amountTooHigh, "amount_too_high")
    chk(fail(400, "VALIDATION_ERROR", "amount_too_high").serverMessage == "Remaining 200 DZD", "amount_too_high carries the server text")
    chk(fail(400, "VALIDATION_ERROR", "proof_required").kind == .proofRequired, "proof_required")
    chk(fail(400, "VALIDATION_ERROR", "reference_required").kind == .referenceRequired, "reference_required")
    chk(fail(400, "VALIDATION_ERROR", "bad_reference").kind == .badReference, "bad_reference")
    chk(fail(400, "VALIDATION_ERROR", "bad_amount").kind == .badAmount, "bad_amount")
    chk(fail(400, "VALIDATION_ERROR", nil).kind == .badProofFile, "400 without reason = storage layer file problem")
    chk(fail(400, "UPLOAD_REQUIRED", nil).kind == .uploadRequired, "UPLOAD_REQUIRED code")
    chk(fail(404, "NOT_FOUND", nil).kind == .notFound, "404")
    chk(fail(409, "CONFLICT", "already_settled").kind == .alreadySettled, "already_settled")
    chk(fail(409, "CONFLICT", "duplicate_reference").kind == .duplicateReference, "duplicate_reference")
    chk(fail(409, "CONFLICT", "duplicate_proof").kind == .duplicateProof, "duplicate_proof")
    chk(fail(409, "CONFLICT", "too_many_pending").kind == .tooManyPending, "too_many_pending")
    chk(fail(409, "CONFLICT", "not_needs_info").kind == .notNeedsInfo, "not_needs_info")
    chk(fail(409, "CONFLICT", "receipt_not_available").kind == .receiptNotAvailable, "receipt_not_available")
    chk(fail(400, "VALIDATION_ERROR", "message_required").kind == .messageRequired, "message_required")
    chk(fail(429, "RATE_LIMITED", nil, retry: 120).kind == .rateLimited && fail(429, "RATE_LIMITED", nil, retry: 120).retryAfterSec == 120, "429 + retry_after_sec")
    chk(fail(503, "STORAGE_NOT_CONFIGURED", nil).kind == .storageUnavailable, "503 storage")
    chk(fail(500, nil, nil).kind == .server && fail(500, nil, nil).keepsAttemptKey, "500 = server, keeps key")
    chk(fail(401, nil, nil).kind == .unauthorized, "401")
    chk(fail(418, "WEIRD", "never_seen").kind == .generic, "unknown reason = generic")
    chk(!fail(409, "CONFLICT", "duplicate_reference").keepsAttemptKey && !fail(400, "VALIDATION_ERROR", "bad_reference").keepsAttemptKey, "definitive refusal ends the attempt")
    chk(fail(429, "RATE_LIMITED", nil).keepsAttemptKey && fail(503, nil, nil).keepsAttemptKey, "429 / 503 keep the key")
    chk(fail(400, "VALIDATION_ERROR", "bad_reference").messageKey == "driver.commission.err.bad_reference", "message key naming")
    chk(fail(409, "CONFLICT", "duplicate_reference").serverMessage == nil, "server text only for amount_too_high")

    // MARK: idempotency
    var attempt = CommissionAttempt()
    var made = 0
    let fp1 = CommissionAttempt.fingerprint(settlementId: "s1", method: "flexy", amountDZD: 300, reference: "FX1234", proof: jpeg)
    let k1 = attempt.key(for: fp1) { made += 1; return "key-\(made)" }
    chk(k1 == "key-1", "first attempt gets a key")
    attempt.settle(CommissionFailure(kind: .offline))
    chk(attempt.key(for: fp1) { made += 1; return "key-\(made)" } == "key-1", "retry after a network failure re-sends the SAME key")
    attempt.settle(CommissionFailure(kind: .server))
    chk(attempt.key(for: fp1) { made += 1; return "key-\(made)" } == "key-1", "retry after 5xx re-sends the same key")
    let fp2 = CommissionAttempt.fingerprint(settlementId: "s1", method: "flexy", amountDZD: 200, reference: "FX1234", proof: jpeg)
    chk(attempt.key(for: fp2) { made += 1; return "key-\(made)" } == "key-2", "edited form = new attempt = new key")
    attempt.settle(CommissionFailure(kind: .duplicateProof))
    chk(attempt.key(for: fp2) { made += 1; return "key-\(made)" } == "key-3", "definitive refusal ends the attempt")
    attempt.settle(nil)
    chk(attempt.key(for: fp2) { made += 1; return "key-\(made)" } == "key-4", "success ends the attempt")
    let otherProof = Data([0xFF, 0xD8, 0xFF, 0xE0, 9, 9, 9, 9, 9, 9, 9, 9])
    chk(CommissionAttempt.fingerprint(settlementId: "s1", method: "flexy", amountDZD: 300, reference: "FX1234", proof: otherProof) != fp1, "another file changes the fingerprint")
    chk(CommissionAttempt.fingerprint(settlementId: "s1", method: "flexy", amountDZD: 300, reference: "FX1234", proof: jpeg) == fp1, "fingerprint is deterministic")

    // MARK: drafts
    let tmp = FileManager.default.temporaryDirectory.appendingPathComponent("bubu-draft-test-\(UUID().uuidString)")
    let backing = MemoryBacking()
    let store = CommissionDraftStore(backing: backing, proofDirectory: tmp)
    let draft = CommissionDraft(settlementId: "s1", method: "flexy", amountText: "300", reference: "FX 889977",
                                proofFileName: nil, proofMime: nil, savedAt: 1)
    chk(store.save(draft, proof: jpeg), "draft saved")
    chk(store.hasDraft(settlementId: "s1") && !store.hasDraft(settlementId: "s2"), "draft per settlement")
    if let loaded = store.load(settlementId: "s1") {
        chk(loaded.draft.amountText == "300" && loaded.draft.reference == "FX 889977", "draft fields restored")
        chk(loaded.proof == jpeg && loaded.draft.proofMime == "image/jpeg" && loaded.draft.proofFileName == "proof.jpg", "draft proof restored from disk")
    } else { chk(false, "draft loads") }
    var changed = draft; changed.amountText = "250"
    chk(store.save(changed, proof: nil), "draft replaced")
    chk(store.load(settlementId: "s1")?.draft.amountText == "250" && store.load(settlementId: "s1")?.proof == nil, "replace drops the old proof")
    chk(!backing.store.isEmpty && backing.store[CommissionDraftStore.storageKey] != nil, "draft persisted in the backing store")
    store.clear(settlementId: "s1")
    chk(!store.hasDraft(settlementId: "s1") && backing.store[CommissionDraftStore.storageKey] == nil, "clear removes the draft")
    chk(!store.save(CommissionDraft(settlementId: "s3", method: "flexy", amountText: " ", reference: "", proofFileName: nil, proofMime: nil, savedAt: 1), proof: nil) && !store.hasDraft(settlementId: "s3"), "empty draft is dropped")
    let evil = CommissionDraft(settlementId: "../x", method: "flexy", amountText: "5", reference: "ABC123", proofFileName: nil, proofMime: nil, savedAt: 1)
    chk(store.save(evil, proof: jpeg) && store.load(settlementId: "../x")?.proof == nil, "unsafe settlement id never touches the file system")
    try? FileManager.default.removeItem(at: tmp)

    // MARK: JSON models
    let instr = dec(CommissionPaymentInstructions.self, """
    {"settlement_id":"s1","reference_code":"BUBU-3F9A2C71-2026W49","status":"due","due_dzd":1200,"paid_dzd":400,
     "pending_reserved_dzd":300,"payable_dzd":500,"due_date_local":"2026-12-10T01:00:00+01:00","pay_by_local_date":"2026-12-09",
     "methods":[
      {"method":"flexy","enabled":true,"holder":"BUBU SARL","number":"0550123456","copy_value":"0550123456","copy_text":"Flexy 0550123456 - BUBU SARL - 500 DZD - note: BUBU-3F9A2C71-2026W49","requires_proof":true},
      {"method":"baridimob","enabled":true,"holder":"BUBU SARL","rip":"00799999000123456789","copy_value":"00799999000123456789","requires_proof":true},
      {"method":"chargily","enabled":false}],
     "steps":["pay_outside_app","write_reference_code_in_note"],"new_future_field":{"a":1}}
    """)
    chk(instr.referenceCode == "BUBU-3F9A2C71-2026W49" && instr.payableDZD == 500 && instr.pendingReservedDZD == 300, "instructions decode")
    chk(instr.usableMethods.map { $0.method } == ["flexy", "baridimob"], "disabled method hidden")
    chk(instr.methods[0].account == "0550123456" && instr.methods[1].account == "00799999000123456789", "flexy number / baridimob RIP")
    chk(instr.methods[1].copyableAccount == "00799999000123456789" && instr.methods[0].copyText?.contains("note: BUBU-") == true, "copy values")
    let sparse = dec(CommissionPaymentInstructions.self, "{}")
    chk(sparse.payableDZD == 0 && sparse.methods.isEmpty && sparse.usableMethods.isEmpty, "sparse instructions never crash")
    let negative = dec(CommissionPaymentInstructions.self, "{\"payable_dzd\":-5}")
    chk(negative.payableDZD == 0, "negative payable clamps to 0")

    let pay = dec(CommissionPayment.self, """
    {"id":"p1","settlement_id":"s1","settlement_reference_code":"BUBU-X","method":"flexy","amount_dzd":300,"reference":"FX 889977",
     "status":"needs_info","proof_url":null,"rejection_code":null,"rejection_reason":null,
     "info_question":"The receipt is cropped, send the full screenshot","info_requested_at_local":"2026-12-08T10:00:00+01:00",
     "info_expires_at_local":"2026-12-13T10:00:00+01:00","can_respond":true,"reviewer_role":null,"created_at":"2026-12-07T09:00:00.000Z",
     "created_at_local":"2026-12-07T10:00:00+01:00","updated_at":"x"}
    """)
    chk(pay.statusKind == .needsInfo && pay.isActionRequired && pay.infoQuestion?.hasPrefix("The receipt") == true, "needs_info payment decodes")
    chk(pay.amountDZD == 300 && pay.settlementReferenceCode == "BUBU-X", "payment amount / reference code")
    var legacyPay = dec(CommissionPayment.self, "{\"id\":\"p2\",\"status\":\"approved\",\"amount_dzd\":\"250\"}")
    chk(legacyPay.statusKind == .approved && legacyPay.amountDZD == 250 && !legacyPay.canRespond, "legacy payment (string amount, no V2 fields)")
    legacyPay = dec(CommissionPayment.self, "{\"id\":\"p3\",\"status\":\"something_new\"}")
    chk(legacyPay.statusKind == .unknown("something_new") && !legacyPay.isActionRequired, "unknown status payment decodes")
    chk(!dec(CommissionPayment.self, "{\"id\":\"p4\",\"status\":\"needs_info\",\"can_respond\":false}").isActionRequired, "needs_info without can_respond is not answerable")
    chk(dec(CommissionPayment.self, "{}").statusKind == .pending, "empty payment = pending")

    let detail = dec(CommissionPaymentDetail.self, """
    {"id":"p1","status":"pending","amount_dzd":300,"thread":[
      {"id":"e1","kind":"submitted","actor":"driver","message":"","created_at":"2026-12-07T09:00:00.000Z","created_at_local":"2026-12-07T10:00:00+01:00"},
      {"id":"e2","kind":"brand_new_kind","actor":"system","message":"hello"}]}
    """)
    chk(detail.payment.id == "p1" && detail.thread.count == 2, "payment detail + thread")
    chk(detail.thread[0].eventKind == .submitted && detail.thread[1].eventKind == .other("brand_new_kind") && detail.thread[1].eventKind.titleKey == nil, "unknown thread kind handled")
    chk(dec(CommissionPaymentDetail.self, "{\"id\":\"p9\"}").thread.isEmpty, "no thread = empty")

    let receipt = dec(CommissionReceipt.self, """
    {"receipt_no":"BUBU-R-1A2B3C4D","payment_id":"p1","settlement_id":"s1","settlement_reference_code":"BUBU-X",
     "week_start_local":"2026-11-30T00:00:00+01:00","week_end_local":"2026-12-07T00:00:00+01:00","method":"flexy","reference":"FX 889977",
     "amount_dzd":300,"currency":"DZD","submitted_at_local":"2026-12-07T10:00:00+01:00","reviewed_at_local":"2026-12-07T12:00:00+01:00",
     "reviewer_role":"admin","settlement_due_dzd":1200,"settlement_paid_dzd":700,"settlement_outstanding_dzd":500,"settlement_status":"partially_paid"}
    """)
    chk(receipt.receiptNo == "BUBU-R-1A2B3C4D" && receipt.amountDZD == 300 && receipt.settlementOutstandingDZD == 500 && receipt.settlementStatus == "partially_paid", "receipt decodes")
    let policy = dec(CommissionPolicy.self, "{\"max_pending_per_settlement\":3,\"submit_per_hour\":10,\"needs_info_expiry_days\":5,\"reminder_days_before\":2,\"review_sla_hours\":24,\"reject_codes\":[\"other\"],\"timezone\":\"Africa/Algiers\"}")
    chk(policy == CommissionPolicy.fallback, "policy decodes (matches contract defaults)")
    chk(dec(CommissionPolicy.self, "{}") == CommissionPolicy.fallback, "missing policy falls back to defaults")

    // MARK: time
    chk(CommissionTime.displayDateTime(local: "2026-12-10T01:00:00+01:00") == "10/12/2026 01:00", "local date-time shown as written (Algiers)")
    chk(CommissionTime.displayDate(local: "2026-12-09") == "09/12/2026", "date-only local")
    chk(CommissionTime.displayDate(local: "2026-12-10T01:00:00+01:00") == "10/12/2026", "date from local date-time")
    chk(CommissionTime.displayDateTime(local: "garbage") == "garbage" && CommissionTime.displayDateTime(local: nil) == "", "malformed / nil local")
    let created = "2026-12-07T09:00:00.000Z"
    let now = CommissionTime.parseInstant("2026-12-07T10:30:00Z")!
    chk(CommissionAge.minutes(since: created, now: now) == 90, "age in minutes (fractional ISO)")
    chk(CommissionAge.minutes(since: "nope", now: now) == nil, "unparsable created_at")
    chk(CommissionAge.value(minutes: 0).unit == .now && CommissionAge.value(minutes: 5) == CommissionAge.Value(unit: .minutes, count: 5), "age now / minutes")
    chk(CommissionAge.value(minutes: 150) == CommissionAge.Value(unit: .hours, count: 2), "age hours")
    chk(CommissionAge.value(minutes: 60 * 24 * 3) == CommissionAge.Value(unit: .days, count: 3), "age days")
    chk(CommissionAge.isLongerThanUsual(minutes: 24 * 60, slaHours: 24) && !CommissionAge.isLongerThanUsual(minutes: 24 * 60 - 1, slaHours: 24), "past the review SLA")

    // MARK: notifications + deep links
    chk(CommissionNotifications.types.allSatisfy { CommissionNotifications.isCommissionType($0) }, "all contract types are commission types")
    chk(CommissionNotifications.isCommissionType("commission_future_thing") && !CommissionNotifications.isCommissionType("payment"), "prefix match, not the legacy payment type")
    chk(CommissionNotifications.deepLink(type: "commission_payment_needs_info", data: ["payment_id": "p1", "settlement_id": "s1"])
        == .driverCommission(paymentId: "p1", settlementId: "s1", pay: false), "needs_info opens the payment")
    chk(CommissionNotifications.deepLink(type: "commission_overdue", data: ["settlement_id": "s1"])
        == .driverCommission(paymentId: nil, settlementId: "s1", pay: true), "overdue opens the pay flow")
    chk(CommissionNotifications.deepLink(type: "commission_reminder_due_today", data: [:])
        == .driverCommission(paymentId: nil, settlementId: nil, pay: true), "reminder without ids still opens pay")
    chk(CommissionNotifications.deepLink(type: "commission_unblocked", data: ["payment_id": "p1"])
        == .driverCommission(paymentId: nil, settlementId: nil, pay: false), "unblocked opens the overview")
    chk(CommissionNotifications.deepLink(type: "commission_payment_approved", data: ["payment_id": "../../x"])
        == .driverCommission(paymentId: nil, settlementId: nil, pay: false), "unsafe id dropped")
    chk(CommissionNotifications.deepLink(type: "ride_matched", data: [:]) == nil, "non-commission type has no commission link")
    chk(DeepLink.parse(url: URL(string: "bubudriver://commission?payment=p1&settlement=s1")!) == .driverCommission(paymentId: "p1", settlementId: "s1", pay: false), "bubudriver://commission link")
    chk(DeepLink.parse(url: URL(string: "bubudriver://commission?pay=1")!) == .driverCommission(paymentId: nil, settlementId: nil, pay: true), "commission pay link")
    chk(DeepLink.parse(url: URL(string: "kherja://commission?pay=1")!) == nil, "passenger scheme never opens commission")
    chk(CommissionNotifications.icon("commission_payment_needs_info") == "forum" && CommissionNotifications.icon("commission_x") == "payments", "notification icons")

    chk(CommissionRejection.labelKey("wrong_recipient") == "driver.commission.reject.wrong_recipient" && CommissionRejection.labelKey("zzz") == nil && CommissionRejection.labelKey(nil) == nil, "rejection code labels (unknown = nil)")

    // MARK: multipart
    let mp = CommissionMultipart.body(boundary: "B", fields: [(name: "method", value: "flexy"), (name: "amount_dzd", value: "300")],
                                      file: (field: "proof", fileName: "a\"b.jpg", mime: "image/jpeg", data: Data([1, 2, 3])))
    let text = String(decoding: mp, as: UTF8.self)
    chk(text.contains("name=\"method\"\r\n\r\nflexy\r\n") && text.contains("name=\"amount_dzd\"\r\n\r\n300\r\n"), "multipart fields")
    chk(text.contains("name=\"proof\"; filename=\"ab.jpg\"") && text.contains("Content-Type: image/jpeg"), "multipart file part (quote stripped)")
    chk(text.hasSuffix("--B--\r\n"), "multipart terminator")

    // MARK: every dynamic localization key exists in the catalog with en / ar / fr
    let catalog = URL(fileURLWithPath: #filePath).deletingLastPathComponent().deletingLastPathComponent()
        .appendingPathComponent("KHERJA/Localizable.xcstrings")
    if let data = try? Data(contentsOf: catalog),
       let root = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any],
       let strings = root["strings"] as? [String: Any] {
        var missing: [String] = []
        for key in CommissionStrings.dynamicKeys {
            let loc = ((strings[key] as? [String: Any])?["localizations"] as? [String: Any]) ?? [:]
            for lang in ["en", "ar", "fr"] {
                let value = ((loc[lang] as? [String: Any])?["stringUnit"] as? [String: Any])?["value"] as? String
                if (value ?? "").isEmpty { missing.append("\(key)/\(lang)") }
            }
        }
        if !missing.isEmpty { print("MISSING: \(missing)") }
        chk(missing.isEmpty, "all \(CommissionStrings.dynamicKeys.count) dynamic commission keys have en/ar/fr")
    } else {
        chk(false, "Localizable.xcstrings readable from LinuxTests")
    }
}
