package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.mesh.data.DriverDecision
import dz.kherja.app.ui.screens.mesh.EventChip
import dz.kherja.app.ui.screens.mesh.MeshUiMapper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshUiMappingTest {
    private val clock = TestClock()
    private val ride = MeshRideRequest("car", "Grande Poste", 850, 36.748, 3.042, 8, "Hay Hydra")

    @Test fun ttlAndShortId() {
        assertEquals("04:18", MeshUiMapper.ttl(1_000 + 258_000, 1_000))
        assertEquals("00:00", MeshUiMapper.ttl(0, 5_000))
        assertEquals("MSG-9941A", MeshUiMapper.shortMsg("9941a2c0-7c1b"))
    }

    @Test fun chipsAreHonest() {
        assertEquals(EventChip.QUEUED, MeshUiMapper.chip(MeshRequestState.WAITING_FOR_PEERS))
        assertEquals(EventChip.RELAYED, MeshUiMapper.chip(MeshRequestState.DRIVER_ACK_RECEIVED))
        assertEquals(EventChip.RELAYED, MeshUiMapper.chip(MeshRequestState.WAITING_FOR_SYNC)) // NOT synced until the server says so
        assertEquals(EventChip.SYNCED, MeshUiMapper.chip(MeshRequestState.CONFIRMED_BY_BACKEND))
    }

    @Test fun driverSeesOnlyLiveUnrejectedRequestsAddressedToIt() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val drv = SimPhone("dev_driver_1", clock, driver = true)
        pax.outbox.enqueueRideRequest(ride)
        pax.exchangeWith(drv)
        var list = MeshUiMapper.driverRequests(drv.heldStore.all(), clock.now)
        assertEquals(1, list.size)
        assertEquals(850, list[0].fareDzd)
        assertEquals(1, list[0].hops)
        val h = drv.heldStore.all().single()
        drv.heldStore.upsert(h.copy(decision = DriverDecision.REJECTED))
        assertTrue(MeshUiMapper.driverRequests(drv.heldStore.all(), clock.now).isEmpty())
        drv.heldStore.upsert(h)
        clock.advance(MeshOutbox.REQUEST_TTL_MS)
        list = MeshUiMapper.driverRequests(drv.heldStore.all(), clock.now)
        assertTrue(list.isEmpty())
    }

    @Test fun progressAndTripOnlyAfterVerifiedAckAndConfirm() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val drv = SimPhone("dev_driver_1", clock, driver = true)
        val req = pax.outbox.enqueueRideRequest(ride)
        pax.exchangeWith(drv)
        assertNull(MeshUiMapper.progress(pax.outbox.all().first(), "Hay Hydra", clock.now).driverEph)
        drv.outbox.enqueueDriverAck(drv.heldStore.all().single().envelope, 850, "car", "49a2b7")
        drv.exchangeWith(pax)
        val rec = pax.outbox.all().first { it.snapshot.messageId == req.snapshot.messageId }
        val p = MeshUiMapper.progress(rec, "Hay Hydra", clock.now)
        assertEquals("49a2b7", p.driverEph)
        assertNull(MeshUiMapper.trip(pax.outbox.all(), null, "GPS")) // not confirmed yet
        pax.outbox.confirmBooking(req.snapshot.messageId)
        val trip = MeshUiMapper.trip(pax.outbox.all(), null, "GPS")
        assertNotNull(trip)
        assertEquals("drv_49a2b7", trip!!.driverEph)
        assertEquals(850, trip.fareDzd)
        val events = MeshUiMapper.events(pax.outbox.all(), pax.heldStore.all(), clock.now)
        assertTrue(events.any { it.type == MeshMessageType.BOOKING_CONFIRM && it.chip == EventChip.QUEUED })
    }
}
