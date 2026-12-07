package dz.kherja.app

import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.*
import dz.kherja.app.ui.screens.driver.glass.DriverNotifRoute
import dz.kherja.app.ui.screens.driver.glass.NotifDest
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test

/** Manual commission payments V2: validation, partial / overpay, status mapping (needs_info), draft handling, idempotency key reuse, error mapping, timeline, notifications. */
class CommissionPaymentsV2Test {
    private fun pay(status: String, amount: Double = 300.0, at: String = "2026-12-01T10:00:00Z") =
        CommissionPayment("p$status$at", method = "flexy", amountDzd = amount, status = status, createdAt = at)
    private fun summary(outstanding: Double = 500.0, pending: Double = 0.0, pendingCount: Int = 0, blocked: Boolean = false, needsInfo: Int = 0) =
        CommissionSummary(outstandingDzd = outstanding, pendingReviewDzd = pending, pendingReviewCount = pendingCount, blocked = blocked, overdueDzd = if (blocked) outstanding else 0.0, needsInfoCount = needsInfo)

    // ---------------------------------------------------------------- amount
    @Test fun amount_validation_messages() {
        assertEquals(AmountCheck.Empty, CommissionPay.checkAmount("  ", 500.0))
        assertEquals(AmountCheck.NotANumber, CommissionPay.checkAmount("abc", 500.0))
        assertEquals(AmountCheck.NotANumber, CommissionPay.checkAmount("-5", 500.0))
        assertEquals(AmountCheck.NotANumber, CommissionPay.checkAmount("1.234", 500.0))
        assertEquals(AmountCheck.NotPositive, CommissionPay.checkAmount("0", 500.0))
        assertEquals(AmountCheck.TooHigh(500.0), CommissionPay.checkAmount("501", 500.0))
    }

    @Test fun partial_payment_shows_remaining_and_overpay_is_refused() {
        assertEquals(AmountCheck.Ok(200.0, 300.0), CommissionPay.checkAmount("200", 500.0))
        assertEquals(AmountCheck.Ok(500.0, 0.0), CommissionPay.checkAmount("500", 500.0))
        assertEquals(AmountCheck.Ok(99.5, 400.5), CommissionPay.checkAmount("99,5", 500.0))
        assertTrue(CommissionPay.checkAmount("500.01", 500.0) is AmountCheck.TooHigh)
    }

    @Test fun amount_field_and_prefill() {
        assertEquals("300", CommissionPay.amountField(300.0)); assertEquals("299.5", CommissionPay.amountField(299.5)); assertEquals("299.55", CommissionPay.amountField(299.55))
        assertEquals("500", CommissionPay.prefill(500.0)); assertEquals("", CommissionPay.prefill(0.0))
    }

    @Test fun reference_rules_match_the_contract() {
        assertEquals(RefCheck.Empty, CommissionPay.checkReference(" "))
        assertEquals(RefCheck.Ok, CommissionPay.checkReference("FX 889977")); assertEquals(RefCheck.Ok, CommissionPay.checkReference("BM-9104/A"))
        assertEquals(RefCheck.Bad, CommissionPay.checkReference("123")); assertEquals(RefCheck.Bad, CommissionPay.checkReference("-ABC123"))
        assertEquals(RefCheck.Bad, CommissionPay.checkReference("AB ... ")); assertEquals(RefCheck.Bad, CommissionPay.checkReference("A#B#C#D#"))
        assertEquals(RefCheck.Bad, CommissionPay.checkReference("A".repeat(41))); assertEquals(RefCheck.Ok, CommissionPay.checkReference("A".repeat(40)))
    }

    // ---------------------------------------------------------------- status mapping
    @Test fun status_mapping_incl_needs_info_and_unknown_future_values() {
        assertEquals(PayStatus.NEEDS_INFO, PayStatus.of("needs_info")); assertEquals(PayStatus.PENDING, PayStatus.of("pending")); assertEquals(PayStatus.APPROVED, PayStatus.of("APPROVED"))
        assertEquals(PayStatus.UNKNOWN, PayStatus.of("on_hold")); assertEquals(PayStatus.UNKNOWN, PayStatus.of(null))
        assertFalse(PayStatus.NEEDS_INFO.isFinal); assertFalse(PayStatus.UNKNOWN.isFinal); assertTrue(PayStatus.REJECTED.isFinal)
        assertTrue(pay("needs_info").actionRequired); assertFalse(pay("pending").actionRequired)
    }

    @Test fun needs_info_is_an_action_required_state_but_overdue_still_blocks() {
        assertEquals(CommissionState.NEEDS_INFO, CommissionLogic.stateOf(summary(needsInfo = 1), emptyList()))
        assertEquals(CommissionState.NEEDS_INFO, CommissionLogic.stateOf(summary(), listOf(pay("needs_info"))))
        assertEquals(CommissionState.OVERDUE, CommissionLogic.stateOf(summary(blocked = true, needsInfo = 1), listOf(pay("needs_info"))))
        assertEquals(CommissionState.DUE, CommissionLogic.stateOf(summary(), listOf(pay("on_hold"))))
        assertEquals(CommissionState.REJECTED, CommissionLogic.stateOf(summary(), listOf(pay("rejected"))))
    }

    @Test fun payable_uses_the_server_value_and_reserves_needs_info() {
        assertEquals(500.0, CommissionLogic.payable(CommissionSettlement("w", outstandingDzd = 800.0, payableDzd = 500.0)), 0.001)
        val legacy = CommissionSettlement("w", outstandingDzd = 800.0, payments = listOf(pay("pending", 300.0), pay("needs_info", 100.0), pay("rejected", 400.0)))
        assertEquals(400.0, CommissionLogic.payable(legacy), 0.001)
        assertEquals(400.0, CommissionLogic.payableNow(summary(800.0, 400.0, 2), listOf(pay("pending", 300.0), pay("needs_info", 100.0))), 0.001)
        assertEquals(0.0, CommissionLogic.payableNow(summary(300.0, 300.0, 1), listOf(pay("pending", 300.0))), 0.001)
    }

    // ---------------------------------------------------------------- error mapping
    private fun http(status: Int, code: String?, reason: String?, retry: Int? = null) = DriverApiError.Http(status, code, "m", reason, retry)

    @Test fun errors_map_to_plain_causes() {
        assertEquals(PayError.Offline, PayErrors.of(DriverApiError.Offline)); assertEquals(PayError.Network, PayErrors.of(DriverApiError.Network))
        assertEquals(PayError.DuplicateReference, PayErrors.of(http(409, "CONFLICT", "duplicate_reference")))
        assertEquals(PayError.DuplicateProof, PayErrors.of(http(409, "CONFLICT", "duplicate_proof")))
        assertEquals(PayError.TooManyPending, PayErrors.of(http(409, "CONFLICT", "too_many_pending")))
        assertEquals(PayError.AlreadySettled, PayErrors.of(http(409, "CONFLICT", "already_settled")))
        assertEquals(PayError.NotNeedsInfo, PayErrors.of(http(409, "CONFLICT", "not_needs_info")))
        assertEquals(PayError.RateLimited(1800), PayErrors.of(http(429, "RATE_LIMITED", null, 1800)))
        assertEquals(PayError.StorageDown, PayErrors.of(http(503, "STORAGE_NOT_CONFIGURED", null)))
        assertEquals(PayError.Server, PayErrors.of(http(500, null, null)))
        assertEquals(PayError.NotFound, PayErrors.of(http(404, "NOT_FOUND", null)))
        assertTrue(PayErrors.of(http(400, "VALIDATION_ERROR", "amount_too_high")) is PayError.AmountTooHigh)
        assertEquals(PayError.ProofRequired, PayErrors.of(http(400, "VALIDATION_ERROR", "proof_required")))
        assertEquals(PayError.BadReference, PayErrors.of(http(400, "VALIDATION_ERROR", "bad_reference")))
        assertTrue(PayErrors.of(http(400, "VALIDATION_ERROR", null)) is PayError.BadFile) // storage layer: wrong type / size / empty
        assertTrue(PayError.RateLimited(5).transient && PayError.Offline.transient && PayError.Server.transient)
        assertFalse(PayError.DuplicateReference.transient)
    }

    @Test fun error_body_keeps_reason_and_retry_after() {
        val e = DriverApiErrors.parse(429, """{"code":"RATE_LIMITED","message":"slow down","details":{"reason":"submit_per_hour","retry_after_sec":1234},"request_id":"r"}""") as DriverApiError.Http
        assertEquals("submit_per_hour", e.reason); assertEquals(1234, e.retryAfterSec)
        val c = DriverApiErrors.parse(409, """{"error":{"code":"CONFLICT","message":"dup","details":{"reason":"duplicate_proof"}}}""") as DriverApiError.Http
        assertEquals("duplicate_proof", c.reason)
    }

    // ---------------------------------------------------------------- draft + idempotency key
    @Test fun attempt_key_is_reused_while_the_form_is_unchanged_and_renewed_after_an_edit() {
        var n = 0
        val d = FormDraft("pay:s1", "flexy", "300", "FX 889977", proofPath = "/p/1.jpg")
        val a = d.withAttemptKey { "k${++n}" }
        val retry = a.withAttemptKey { "k${++n}" }
        assertEquals("k1", a.attemptKey); assertEquals("k1", retry.attemptKey); assertEquals(1, n)
        val edited = a.copy(amountText = "250").withAttemptKey { "k${++n}" }
        assertEquals("k2", edited.attemptKey)
        val newProof = edited.copy(proofPath = "/p/2.jpg").withAttemptKey { "k${++n}" }
        assertEquals("k3", newProof.attemptKey)
    }

    private class MapStorage : DraftStorage {
        val m = mutableMapOf<String, String>()
        override fun get(k: String) = m[k]; override fun put(k: String, v: String) { m[k] = v }; override fun remove(k: String) { m.remove(k) }
    }

    @Test fun draft_survives_a_restart_and_an_empty_draft_is_dropped() {
        val st = MapStorage()
        FormDraftStore(st).save(FormDraft("pay:s1", "baridimob", "200", "BM-9104", proofPath = "/p/x.jpg", proofName = "proof.jpg", proofMime = "image/jpeg", attemptKey = "k", attemptFingerprint = "f"))
        val back = FormDraftStore(st).load("pay:s1")!!
        assertEquals("200", back.amountText); assertEquals("BM-9104", back.reference); assertEquals("/p/x.jpg", back.proofPath); assertEquals("k", back.attemptKey)
        assertNull(FormDraftStore(st).load("pay:other"))
        FormDraftStore(st).save(FormDraft("pay:s1")); assertNull(FormDraftStore(st).load("pay:s1"))
    }

    // ---------------------------------------------------------------- engine (submit / respond)
    private class FakePort(var online: Boolean = true) : CommissionPort {
        val keys = mutableListOf<String>(); var calls = 0; var next: DResult<CommissionPayment> = DResult.Ok(CommissionPayment("pay1", status = "pending", amountDzd = 300.0))
        var reentry: (suspend () -> Unit)? = null
        override fun isOnline() = online
        override suspend fun submit(settlementId: String, idemKey: String, method: String, amount: Double, reference: String, proof: ProofFile?): DResult<CommissionPayment> {
            calls++; keys += idemKey; reentry?.invoke(); return next
        }
        override suspend fun respond(paymentId: String, idemKey: String, message: String, proof: ProofFile?): DResult<CommissionPayment> { calls++; keys += idemKey; return next }
    }
    private fun draft(amount: String = "300", ref: String = "FX 889977", proof: String? = "/p/1.jpg") = FormDraft("pay:s1", "flexy", amount, ref, proofPath = proof, proofName = "proof.jpg", proofMime = "image/jpeg")
    private fun engine(port: CommissionPort, st: DraftStorage = MapStorage()): Pair<CommissionPayEngine, FormDraftStore> {
        var n = 0; val store = FormDraftStore(st); return CommissionPayEngine(port, store) { "key${++n}" } to store
    }

    @Test fun offline_never_fakes_success_and_keeps_the_draft() = runBlocking {
        val port = FakePort(online = false); val (e, store) = engine(port)
        val r = e.submit("s1", draft(), 500.0)
        assertEquals(SubmitState.Failed(PayError.Offline), r); assertEquals(0, port.calls)
        assertEquals("FX 889977", store.load("pay:s1")?.reference)
    }

    @Test fun local_validation_blocks_before_any_request() = runBlocking {
        val port = FakePort(); val (e, _) = engine(port)
        assertEquals(SubmitState.Failed(PayError.AmountTooHigh(null)), e.submit("s1", draft(amount = "600"), 500.0))
        assertEquals(SubmitState.Failed(PayError.BadAmount), e.submit("s1", draft(amount = "0"), 500.0))
        assertEquals(SubmitState.Failed(PayError.ReferenceRequired), e.submit("s1", draft(ref = ""), 500.0))
        assertEquals(SubmitState.Failed(PayError.BadReference), e.submit("s1", draft(ref = "12"), 500.0))
        assertEquals(SubmitState.Failed(PayError.ProofRequired), e.submit("s1", draft(proof = null), 500.0))
        assertEquals(0, port.calls)
    }

    @Test fun success_clears_the_draft() = runBlocking {
        val port = FakePort(); val (e, store) = engine(port)
        val r = e.submit("s1", draft(), 500.0)
        assertTrue(r is SubmitState.Success); assertNull(store.load("pay:s1")); assertEquals(listOf("key1"), port.keys)
    }

    @Test fun a_retry_after_a_lost_reply_reuses_the_same_key_and_an_edit_gets_a_new_one() = runBlocking {
        val port = FakePort(); val (e, store) = engine(port)
        port.next = DResult.Err(DriverApiError.Network)
        assertEquals(SubmitState.Failed(PayError.Network), e.submit("s1", draft(), 500.0))
        port.next = DResult.Err(DriverApiError.Http(500, null, "x"))
        assertEquals(SubmitState.Failed(PayError.Server), e.submit("s1", store.load("pay:s1")!!, 500.0)) // the saved draft carries the key
        port.next = DResult.Ok(CommissionPayment("pay1", status = "pending"))
        assertTrue(e.submit("s1", store.load("pay:s1") ?: draft(), 500.0) is SubmitState.Success)
        assertEquals(listOf("key1", "key1", "key1"), port.keys)
        // a different form is a different attempt
        port.next = DResult.Err(DriverApiError.Network); e.submit("s1", draft(amount = "100"), 500.0); e.submit("s1", draft(amount = "100", ref = "FX 889978"), 500.0)
        assertEquals(listOf("key1", "key1", "key1", "key2", "key3"), port.keys)
    }

    @Test fun server_refusals_are_mapped_and_the_draft_is_kept() = runBlocking {
        val port = FakePort(); val (e, store) = engine(port)
        port.next = DResult.Err(DriverApiError.Http(409, "CONFLICT", "dup", "duplicate_reference"))
        assertEquals(SubmitState.Failed(PayError.DuplicateReference), e.submit("s1", draft(), 500.0))
        port.next = DResult.Err(DriverApiError.Http(429, "RATE_LIMITED", "slow", "rate", 600))
        assertEquals(SubmitState.Failed(PayError.RateLimited(600)), e.submit("s1", draft(), 500.0))
        assertNotNull(store.load("pay:s1"))
    }

    @Test fun a_second_tap_while_uploading_is_ignored() = runBlocking {
        val port = FakePort(); val (e, _) = engine(port)
        var inner: SubmitState? = null
        port.reentry = { inner = e.submit("s1", draft(), 500.0) }
        e.submit("s1", draft(), 500.0)
        assertEquals(SubmitState.Uploading, inner); assertEquals(1, port.calls)
    }

    @Test fun respond_needs_text_or_proof_and_goes_online_only() = runBlocking {
        val port = FakePort(); val (e, _) = engine(port)
        val empty = FormDraft("respond:p1")
        assertEquals(SubmitState.Failed(PayError.MessageRequired), e.respond("p1", empty))
        port.online = false
        assertEquals(SubmitState.Failed(PayError.Offline), e.respond("p1", empty.copy(message = "full screenshot attached")))
        port.online = true
        assertTrue(e.respond("p1", empty.copy(message = "full screenshot attached")) is SubmitState.Success)
        assertEquals(1, port.calls)
    }

    // ---------------------------------------------------------------- timeline / SLA
    @Test fun timeline_pending_ends_with_a_current_review_step() {
        val t = PaymentTimeline.build(CommissionPayment("p", status = "pending", createdAtLocal = "2026-12-07T10:00:00+01:00"))
        assertEquals(listOf("submitted", "review"), t.map { it.kind }); assertTrue(t.last().current)
    }

    @Test fun timeline_needs_info_shows_the_staff_question_as_the_current_step() {
        val t = PaymentTimeline.build(CommissionPayment("p", status = "needs_info", infoQuestion = "Send the full screenshot", infoRequestedAtLocal = "2026-12-07T12:00:00+01:00", createdAtLocal = "2026-12-07T10:00:00+01:00"))
        assertEquals(listOf("submitted", "info_requested"), t.map { it.kind }); assertEquals("Send the full screenshot", t.last().message); assertTrue(t.last().current)
    }

    @Test fun timeline_uses_the_server_thread_and_survives_unknown_kinds_and_a_missing_closing_event() {
        val thread = listOf(PaymentThreadEvent("1", "submitted"), PaymentThreadEvent("2", "info_requested", "staff", "Why?"), PaymentThreadEvent("3", "info_provided", "driver", "Here"), PaymentThreadEvent("4", "escalated"))
        val t = PaymentTimeline.build(CommissionPayment("p", status = "approved", thread = thread, reviewedAtLocal = "2026-12-08T09:00:00+01:00"))
        assertEquals(listOf("submitted", "info_requested", "info_provided", "unknown", "approved"), t.map { it.kind })
        assertEquals(listOf("submitted", "rejected"), PaymentTimeline.build(CommissionPayment("p", status = "rejected", rejectionReason = "blurry")).map { it.kind })
        assertEquals("unknown", PaymentTimeline.build(CommissionPayment("p", status = "on_hold")).last().kind)
    }

    @Test fun age_and_sla_use_the_local_timestamps() {
        val now = java.time.OffsetDateTime.parse("2026-12-07T15:00:00+01:00").toInstant().toEpochMilli()
        assertEquals(300L, CommissionPay.minutesSince("2026-12-07T10:00:00+01:00", now)); assertNull(CommissionPay.minutesSince("garbage", now)); assertNull(CommissionPay.minutesSince(null, now))
        assertFalse(CommissionPay.slaBreached(300, 24)); assertTrue(CommissionPay.slaBreached(24 * 60 + 1L, 24)); assertFalse(CommissionPay.slaBreached(null, 24))
        assertEquals(60L, CommissionPay.minutesUntil("2026-12-07T16:00:00+01:00", now))
    }

    // ---------------------------------------------------------------- wire format
    @Test fun payment_v2_decodes_and_an_unknown_future_status_does_not_break_it() {
        val p = ApiClient.json.decodeFromString(CommissionPayment.serializer(), """{"id":"1","settlement_id":"s","method":"flexy","amount_dzd":300,"reference":"FX 889977","status":"awaiting_bank",
            "info_question":"q","can_respond":true,"created_at_local":"2026-12-07T10:00:00+01:00","reviewer_role":"admin","thread":[{"id":"e","kind":"submitted","actor":"driver","created_at_local":"x","extra":1}],"new_field":{"a":1}}""")
        assertEquals(PayStatus.UNKNOWN, p.payStatus); assertEquals(1, p.thread.size); assertTrue(p.canRespond)
    }

    @Test fun instructions_decode_and_only_enabled_manual_methods_are_usable() {
        val i = ApiClient.json.decodeFromString(PaymentInstructions.serializer(), """{"settlement_id":"s","reference_code":"BUBU-3F9A2C71-2026W49","status":"due","due_dzd":1200,"paid_dzd":400,"pending_reserved_dzd":300,"payable_dzd":500,
            "due_date_local":"2026-12-10T01:00:00+01:00","pay_by_local_date":"2026-12-09","methods":[
            {"method":"flexy","enabled":true,"holder":"BUBU SARL","number":"0550123456","copy_value":"0550123456","copy_text":"Flexy 0550123456 - BUBU SARL - 500 DZD - note: BUBU-3F9A2C71-2026W49","requires_proof":true},
            {"method":"baridimob","enabled":false},{"method":"chargily","enabled":true}],"steps":["pay_outside_app"]}""")
        assertEquals(listOf("flexy"), i.usable.map { it.method }); assertEquals("0550123456", i.usable[0].toCopy); assertEquals(500.0, i.payableDzd, 0.0)
        assertEquals("BUBU-3F9A2C71-2026W49", i.referenceCode)
    }

    @Test fun summary_and_settlement_v2_fields_decode() {
        val s = ApiClient.json.decodeFromString(CommissionSummary.serializer(), """{"rate":0.15,"outstanding_dzd":500,"needs_info_count":2,"policy":{"max_pending_per_settlement":3,"review_sla_hours":24,"reject_codes":["other"],"timezone":"Africa/Algiers"}}""")
        assertEquals(2, s.needsInfoCount); assertEquals(24, s.policy?.reviewSlaHours)
        val w = ApiClient.json.decodeFromString(CommissionSettlement.serializer(), """{"id":"w","due_dzd":1200,"paid_dzd":400,"outstanding_dzd":800,"payable_dzd":500,"reference_code":"BUBU-1","week_start_local":"2026-11-30T00:00:00+01:00","status":"partially_paid"}""")
        assertEquals(500.0, CommissionLogic.payable(w), 0.0); assertEquals("BUBU-1", w.referenceCode)
    }

    @Test fun receipts_decode() {
        val r = ApiClient.json.decodeFromString(SettlementReceipt.serializer(), """{"receipt_no":"BUBU-S-1","settlement_id":"s","reference_code":"BUBU-1","due_dzd":1200,"paid_dzd":700,"outstanding_dzd":500,"status":"partially_paid","fully_paid":false,"currency":"DZD",
            "payments":[{"receipt_no":"BUBU-R-1","payment_id":"p","settlement_id":"s","method":"flexy","reference":"FX 1","amount_dzd":300,"reviewed_at_local":"2026-12-08T09:00:00+01:00"}]}""")
        assertEquals(1, r.payments.size); assertFalse(r.fullyPaid); assertEquals(500.0, r.outstandingDzd, 0.0)
    }

    // ---------------------------------------------------------------- notifications
    @Test fun new_notification_types_decode_and_an_unknown_one_falls_back_to_system() {
        val list = ApiClient.json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(AppNotification.serializer()), """[
            {"id":"1","type":"commission_payment_needs_info","title":"t","body":"b","data":{"payment_id":"p1","settlement_id":"s1","proactive":true}},
            {"id":"2","type":"commission_reminder_due_today","title":"t","body":"b"},{"id":"3","type":"brand_new_type","title":"t","body":"b"}]""")
        assertEquals(NotificationType.COMMISSION_PAYMENT_NEEDS_INFO, list[0].type); assertEquals(NotificationType.COMMISSION_REMINDER_DUE_TODAY, list[1].type); assertEquals(NotificationType.SYSTEM, list[2].type)
    }

    @Test fun commission_notifications_deep_link_to_the_payment_or_settlement() {
        val data = buildJsonObject { put("payment_id", JsonPrimitive("p1")); put("settlement_id", JsonPrimitive("s1")) }
        assertEquals(NotifDest.Payment("p1"), DriverNotifRoute.commissionDest(NotificationType.COMMISSION_PAYMENT_NEEDS_INFO, data))
        assertEquals(NotifDest.Payment("p1"), DriverNotifRoute.commissionDest(NotificationType.COMMISSION_PAYMENT_APPROVED, data))
        assertEquals(NotifDest.Pay("s1"), DriverNotifRoute.commissionDest(NotificationType.COMMISSION_REMINDER_DUE_SOON, data))
        assertEquals(NotifDest.Overdue, DriverNotifRoute.commissionDest(NotificationType.COMMISSION_OVERDUE, data))
        assertEquals(NotifDest.Commission, DriverNotifRoute.commissionDest(NotificationType.COMMISSION_PAYMENT_REJECTED, null))
        assertEquals(NotifDest.Commission, DriverNotifRoute.commissionDest(NotificationType.COMMISSION_UNBLOCKED, data))
        assertTrue(DriverNotifRoute.isCommission(NotificationType.COMMISSION_UNBLOCKED)); assertFalse(DriverNotifRoute.isCommission(NotificationType.PAYMENT))
    }
}
