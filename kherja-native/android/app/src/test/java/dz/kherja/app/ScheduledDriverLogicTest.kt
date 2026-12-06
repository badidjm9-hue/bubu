package dz.kherja.app

import dz.kherja.app.data.model.*
import dz.kherja.app.ui.screens.driver.glass.*
import org.junit.Assert.*
import org.junit.Test

class ScheduledDriverLogicTest {
    private fun ride(id: String, at: String, time: String) = SchedRideView(id, SchedPlace("Hydra"), SchedPlace("Belouizdad"), "car", at, "2026-12-07 $time", 800.0, 5.0)
    private fun prop(id: String, rid: String, time: String, conflicts: List<String> = emptyList()) = SchedProposal(id, "night", "proposed", null, ride(rid, "2026-12-07T$time:00Z", time), conflicts)
    private val a = prop("pa", "ra", "08:00"); private val b = prop("pb", "rb", "08:30", listOf("pc")); private val c = prop("pc", "rc", "08:45", listOf("pb"))
    private fun st() = SchedState(proposals = listOf(a, b, c), rides = emptyList(), loading = false)

    @Test fun acceptOnlyAfterServerConfirms() {
        val s0 = SchedReducer.begin(st(), listOf("pa"), false)
        assertTrue(s0.rides!!.isEmpty()); assertNull(s0.notice)           // pending: nothing shown as accepted
        val s1 = SchedReducer.accepted(s0, listOf("pa"), false, AcceptResult.Confirmed(listOf(a.ride.copy(status = "assigned"))))
        assertEquals(listOf("ra"), s1.rides!!.map { it.id }); assertEquals(NoticeKind.ACCEPTED, s1.notice!!.kind)
        assertEquals(listOf("pb", "pc"), s1.proposals!!.map { it.id }); assertTrue(s1.busy.isEmpty())
    }
    @Test fun takenIsNeverAccepted() {
        val r = SchedWire.failureOf(409, """{"error":{"code":"SCHEDULED_RIDE_TAKEN","message":"x"}}""")
        val s = SchedReducer.accepted(SchedReducer.begin(st(), listOf("pa"), false), listOf("pa"), false, r)
        assertTrue(s.rides!!.isEmpty()); assertEquals(DispatchFailure.TAKEN, s.notice!!.failure); assertFalse(s.notice!!.success)
        assertEquals(listOf("pb", "pc"), s.proposals!!.map { it.id })     // gone for good: removed
    }
    @Test fun bundleConflictKeepsRidesAndListsWhy() {
        val body = """{"code":"SCHEDULE_CONFLICT","message":"m","details":{"rejected":[{"proposal_id":"pc","scheduled_ride_id":"rc","reason":"time_conflict"}]}}"""
        val r = SchedWire.failureOf(409, body)
        assertEquals(DispatchFailure.CONFLICT, r.failure)
        val s = SchedReducer.accepted(st().copy(selected = setOf("pa", "pc")), listOf("pa", "pc"), true, r)
        assertTrue(s.rides!!.isEmpty()); assertEquals(3, s.proposals!!.size)
        assertEquals(RejectReason.TIME_CONFLICT, s.notice!!.lines.single().reason); assertEquals("08:45", s.notice!!.lines.single().time)
    }
    @Test fun okWithoutBackendConfirmationIsNotAcceptance() {
        assertTrue(SchedWire.fromResponse(SchedAcceptResponse(accepted = listOf(a.ride), confirmedByBackend = false)) is AcceptResult.Failed)
        assertTrue(SchedWire.fromResponse(SchedAcceptResponse(accepted = emptyList(), confirmedByBackend = true)) is AcceptResult.Failed)
        assertTrue(SchedWire.fromResponse(SchedAcceptResponse(listOf(a.ride), emptyList(), true)) is AcceptResult.Confirmed)
        val f = SchedWire.fromResponse(SchedAcceptResponse(rejected = listOf(SchedRejected("pa", "ra", "taken")))) as AcceptResult.Failed
        assertEquals(DispatchFailure.TAKEN, f.failure)
    }
    @Test fun errorMapping() {
        fun f(st: Int, code: String?) = SchedWire.failureOf(st, code?.let { """{"error":{"code":"$it"}}""" }).failure
        assertEquals(DispatchFailure.UNAVAILABLE, f(409, "PROPOSAL_NOT_AVAILABLE")); assertEquals(DispatchFailure.COMMISSION, f(403, "COMMISSION_OVERDUE"))
        assertEquals(DispatchFailure.UNAVAILABLE, f(404, null)); assertEquals(DispatchFailure.GENERIC, f(500, null)); assertEquals(DispatchFailure.GENERIC, SchedWire.failureOf(500, "not json").failure)
    }
    @Test fun selectionBlocksOverlap() {
        var s = SchedReducer.toggle(st(), "pb")
        assertEquals(setOf("pb"), s.selected); assertFalse(SchedReducer.canSelect(s, "pc"))   // pc overlaps pb (either direction)
        s = SchedReducer.toggle(s, "pc"); assertEquals(setOf("pb"), s.selected)
        s = SchedReducer.toggle(s, "pa"); assertEquals(setOf("pa", "pb"), s.selected)
    }
    @Test fun readyAndCancel() {
        val s = st().copy(rides = listOf(a.ride, b.ride))
        val r = SchedReducer.readyDone(s, "ra", true, null); assertTrue(r.rides!!.first { it.id == "ra" }.ready); assertFalse(r.rides!!.first { it.id == "rb" }.ready)
        val bad = SchedReducer.readyDone(s, "ra", false, DispatchFailure.UNAVAILABLE); assertFalse(bad.rides!!.first { it.id == "ra" }.ready); assertFalse(bad.notice!!.success)
        val c = SchedReducer.cancelDone(s.copy(confirmCancel = "ra"), "ra", 2, null); assertEquals(listOf("rb"), c.rides!!.map { it.id }); assertNull(c.confirmCancel); assertEquals(NoticeKind.CANCELLED, c.notice!!.kind)
        val cf = SchedReducer.cancelDone(s.copy(confirmCancel = "ra"), "ra", null, DispatchFailure.UNAVAILABLE); assertEquals(2, cf.rides!!.size)
    }
    @Test fun notificationRouting() {
        assertEquals(NotifTarget.PROPOSALS, DriverNotifRoute.target(NotificationType.NIGHT_DISPATCH_AVAILABLE))
        assertEquals(NotifTarget.MINE, DriverNotifRoute.target(NotificationType.SCHEDULED_READY_CHECK))
        assertEquals(NotifTarget.MINE, DriverNotifRoute.target(NotificationType.SCHEDULED_PASSENGER_CANCELLED))
        assertEquals(NotifTarget.NONE, DriverNotifRoute.target(NotificationType.PAYMENT))
        val n = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }.decodeFromString(NotificationsResponse.serializer(), """{"data":[{"id":"1","type":"scheduled_rescheduled","title":"t","body":"b"}],"unread_count":1}""")
        assertEquals(NotificationType.SCHEDULED_RESCHEDULED, n.data.single().type)
    }
    @Test fun summary() {
        val m = programmeSummary(listOf(b.ride, a.ride))!!; assertEquals(2, m.count); assertEquals("08:00", m.first); assertEquals("08:30", m.last); assertEquals(1600.0, m.fare, 0.0)
        assertNull(programmeSummary(emptyList()))
    }
}
