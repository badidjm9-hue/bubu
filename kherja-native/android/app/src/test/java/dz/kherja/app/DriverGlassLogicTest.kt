package dz.kherja.app

import dz.kherja.app.data.model.*
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-logic and wire-format tests of the driver glass layer (commission lifecycle, negotiation threads, typed errors). */
class DriverGlassLogicTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun summary(outstanding: Double = 0.0, pending: Double = 0.0, pendingCount: Int = 0, blocked: Boolean = false) =
        CommissionSummary(rate = 0.15, outstandingDzd = outstanding, pendingReviewDzd = pending, pendingReviewCount = pendingCount, blocked = blocked, overdueDzd = if (blocked) outstanding else 0.0)
    private fun pay(status: String, at: String = "2026-12-01T10:00:00Z") = CommissionPayment("p$at$status", method = "baridimob", amountDzd = 2100.0, status = status, createdAt = at)

    @Test fun commissionState_none_due_pending_overdue_rejected_settled() {
        assertEquals(CommissionState.NONE, CommissionLogic.stateOf(summary(), emptyList()))
        assertEquals(CommissionState.DUE, CommissionLogic.stateOf(summary(2100.0), emptyList()))
        assertEquals(CommissionState.PENDING_REVIEW, CommissionLogic.stateOf(summary(2100.0, 2100.0, 1), listOf(pay("pending"))))
        assertEquals(CommissionState.OVERDUE, CommissionLogic.stateOf(summary(2100.0, blocked = true), emptyList()))
        assertEquals(CommissionState.REJECTED, CommissionLogic.stateOf(summary(2100.0), listOf(pay("rejected"))))
        assertEquals(CommissionState.SETTLED, CommissionLogic.stateOf(summary(0.0), listOf(pay("approved"))))
    }

    @Test fun overdueWinsOverPendingReview() {
        assertEquals(CommissionState.OVERDUE, CommissionLogic.stateOf(summary(2100.0, 2100.0, 1, blocked = true), listOf(pay("pending"))))
    }

    @Test fun payableReservesPendingPayments() {
        val s = CommissionSettlement("w", outstandingDzd = 2100.0, payments = listOf(pay("pending").copy(amountDzd = 600.0), pay("rejected")))
        assertEquals(1500.0, CommissionLogic.payable(s), 0.001)
        assertTrue(CommissionLogic.validateAmount(1500.0, 1500.0)); assertFalse(CommissionLogic.validateAmount(1500.01 + 0.01, 1500.0)); assertFalse(CommissionLogic.validateAmount(null, 10.0)); assertFalse(CommissionLogic.validateAmount(0.0, 10.0))
    }

    @Test fun submitRules_proofForFlexyAndBaridimob_chargilyAcceptsReference() {
        val flexy = CommissionPaymentMethodInfo("flexy", true, "0555", requiresProof = true)
        val chargily = CommissionPaymentMethodInfo("chargily", true)
        assertFalse(CommissionLogic.canSubmit(flexy, false, "REF", true)); assertTrue(CommissionLogic.canSubmit(flexy, true, "", true))
        assertTrue(CommissionLogic.canSubmit(chargily, false, "CH-1", true)); assertFalse(CommissionLogic.canSubmit(chargily, false, "", true))
        assertFalse(CommissionLogic.canSubmit(flexy.copy(enabled = false), true, "", true)); assertFalse(CommissionLogic.canSubmit(null, true, "x", true))
    }

    @Test fun commissionSummaryParsesServerShape() {
        val s = json.decodeFromString(CommissionSummary.serializer(), """{"rate":0.15,"current_week":{"week_start":"2026-11-26","jobs":4,"gross_dzd":1000,"accrued_commission_dzd":150},"outstanding_dzd":2100,"overdue_dzd":0,"blocked":false,"next_due_date":"2026-12-03","payment_methods":[{"method":"baridimob","enabled":true,"rip":"0079999900123","holder":"BUBU","requires_proof":true}]}""")
        assertEquals(15, s.ratePercent); assertEquals(150.0, s.currentWeek!!.accruedCommissionDzd, 0.0); assertEquals("0079999900123", s.paymentMethods[0].account)
    }

    @Test fun commissionOverdueErrorIsTyped() {
        val e = DriverApiErrors.parse(403, """{"error":{"code":"COMMISSION_OVERDUE","message":"x","details":{"overdue_dzd":2100}}}""")
        assertTrue(e is DriverApiError.CommissionOverdue); assertEquals(2100.0, (e as DriverApiError.CommissionOverdue).overdueDzd, 0.0)
        assertTrue(DriverApiErrors.parse(409, "{}") is DriverApiError.Http); assertEquals(409, (DriverApiErrors.parse(409, "not json") as DriverApiError.Http).status)
    }

    @Test fun offerThreadParsesAndFollowsTurnTaking() {
        val t = json.decodeFromString(DriverOfferThread.serializer(), """{"id":"o1","ride_id":"r1","current_fare_dzd":700,"last_actor":"passenger","status":"countered","version":3,"expires_at":"2026-12-03T10:02:00.000Z","events":[{"actor_role":"driver","event_type":"offer_created","fare_dzd":750,"created_at":"2026-12-03T10:00:00Z"}]}""")
        assertEquals(3, t.version); assertTrue(OfferLogic.isActive(t)); assertTrue(OfferLogic.canDriverAct(t)); assertEquals(700.0, OfferLogic.passengerCounter(t)!!, 0.0)
        val waiting = t.copy(status = "pending", lastActor = "driver")
        assertFalse(OfferLogic.canDriverAct(waiting)); assertNull(OfferLogic.passengerCounter(waiting))
        assertTrue(OfferLogic.isActive(t.copy(status = "driver_accepted", lastActor = "driver")))
        listOf("accepted", "rejected", "expired", "closed_other_selected", "closed_ride_cancelled").forEach { assertFalse(OfferLogic.isActive(t.copy(status = it))) }
    }

    @Test fun offerCountdownNeverNegative() {
        val exp = "2026-12-03T10:02:00.000Z"; val base = java.time.Instant.parse("2026-12-03T10:00:00Z").toEpochMilli()
        assertEquals(120, OfferLogic.secondsLeft(exp, base)); assertEquals(0, OfferLogic.secondsLeft(exp, base + 500_000)); assertNull(OfferLogic.secondsLeft(null, base)); assertNull(OfferLogic.secondsLeft("garbage", base))
    }

    @Test fun requestsResponseCarriesCommissionBlock() {
        val r = json.decodeFromString(DriverRequestsResponse.serializer(), """{"data":[],"commission_blocked":true,"overdue_dzd":2100,"oldest_due_date":"2026-11-27"}""")
        assertTrue(r.commissionBlocked); assertEquals(2100.0, r.overdueDzd, 0.0)
    }

    @Test fun historyItemParses() {
        val h = json.decodeFromString(PagedList.serializer(DriverHistoryItem.serializer()), """{"data":[{"kind":"ride","id":"a","status":"completed","amount_dzd":620,"pickup":"A","dropoff":"B","at":"2026-12-02T10:00:00Z","commission":{"commission_dzd":93,"rate":0.15}}],"page":1,"page_size":20,"total":1}""")
        assertEquals(93.0, h.data[0].commission!!.commissionDzd, 0.0)
    }
}
