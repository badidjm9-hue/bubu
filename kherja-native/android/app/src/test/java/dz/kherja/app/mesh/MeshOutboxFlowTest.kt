package dz.kherja.app.mesh

import dz.kherja.app.mesh.ble.MeshAdvert
import dz.kherja.app.mesh.ble.MeshBatteryPolicy
import dz.kherja.app.mesh.core.DriverAckPayload
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshPayloads
import dz.kherja.app.mesh.core.MeshRequestState as S
import dz.kherja.app.mesh.core.RideRequestPayload
import dz.kherja.app.mesh.data.HeldSyncState
import dz.kherja.app.mesh.sync.DeviceKeyRequest
import dz.kherja.app.mesh.sync.MeshBackend
import dz.kherja.app.mesh.sync.MeshServerRequest
import dz.kherja.app.mesh.sync.MeshSyncOutcome
import dz.kherja.app.mesh.sync.MeshSyncRequest
import dz.kherja.app.mesh.sync.MeshSyncResponse
import dz.kherja.app.mesh.sync.MeshSyncResult
import dz.kherja.app.mesh.sync.MeshSyncService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Multi-phone store-carry-forward SIMULATED on the JVM (no radio): passenger → relay → relay → driver and back. */
class MeshOutboxFlowTest {
    private val clock = TestClock()
    private val ride = MeshRideRequest("car", "Grande Poste, Alger Centre", 850, 36.74812, 3.04231, 8, "Hay Hydra")

    @Test fun outboxCreatesSignedMinimalEnvelope() = runBlocking {
        val p = SimPhone("dev_passenger", clock)
        val rec = p.outbox.enqueueRideRequest(ride)
        assertEquals(S.WAITING_FOR_PEERS, rec.snapshot.state)
        assertTrue(MeshCrypto.verifyEnvelope(rec.envelope))
        assertEquals(0, rec.envelope.hopCount)
        assertEquals(5, rec.envelope.maxHops)
        val payload = MeshPayloads.decode<RideRequestPayload>(rec.envelope)!!
        assertEquals(36.7481, payload.pickupLat!!, 1e-9) // rounded to 4 decimals
        assertEquals(850, payload.proposedFareDzd)
        assertFalse(rec.envelope.payloadJson().contains("phone"))
    }

    @Test fun fourPhoneRelayAndSignedAckBack() = runBlocking {
        val pax = SimPhone("dev_passenger", clock, relay = false)
        val r1 = SimPhone("dev_relay_1", clock)
        val r2 = SimPhone("dev_relay_2", clock)
        val drv = SimPhone("dev_driver_1", clock, relay = false, driver = true)
        val req = pax.outbox.enqueueRideRequest(ride)

        pax.exchangeWith(r1)
        assertEquals(S.RELAYED, pax.outbox.all().first().snapshot.state)
        assertEquals(1, pax.outbox.all().first().snapshot.relayedCount)
        assertEquals(1, r1.heldStore.all().single().envelope.hopCount)

        r1.exchangeWith(r2)
        assertEquals(2, r2.heldStore.all().single().envelope.hopCount)
        r1.exchangeWith(r2) // nothing re-sent
        assertEquals(1, r2.heldStore.all().size)

        r2.exchangeWith(drv)
        val got = drv.heldStore.all().single()
        assertTrue(got.forMe)
        assertEquals(3, got.envelope.hopCount)

        // Driver accepts → signed DRIVER_ACK travels back the same way.
        drv.outbox.enqueueDriverAck(got.envelope, 850, "car", "49a2b7")
        drv.exchangeWith(r2); r2.exchangeWith(r1); r1.exchangeWith(pax)
        val mine = pax.outbox.all().first { it.snapshot.messageId == req.snapshot.messageId }
        assertEquals(S.DRIVER_ACK_RECEIVED, mine.snapshot.state)
        val ack = MeshEnvelope.fromJson(mine.snapshot.ackEnvelopeJson!!)
        assertEquals(850, MeshPayloads.decode<DriverAckPayload>(ack)!!.fareDzd)

        // Passenger explicitly confirms → BOOKING_CONFIRM queued, request waits for the backend.
        assertTrue(pax.outbox.confirmBooking(req.snapshot.messageId) != null)
        assertEquals(S.WAITING_FOR_SYNC, pax.outbox.all().first { it.snapshot.messageId == req.snapshot.messageId }.snapshot.state)
        assertTrue(pax.outbox.all().any { it.envelope.messageType == MeshMessageType.BOOKING_CONFIRM })
    }

    @Test fun forgedAckDoesNotAdvanceState() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val req = pax.outbox.enqueueRideRequest(ride)
        val drv = SimPhone("dev_driver_1", clock, driver = true)
        val real = drv.outbox.enqueueDriverAck(req.envelope, 850, "car", "49a2b7").envelope
        val forged = real.copy(payload = MeshPayloads.encode(DriverAckPayload(req.snapshot.messageId, 85, "car", "49a2b7")))
        assertNull(pax.outbox.onDriverAck(forged))
        assertEquals(S.WAITING_FOR_PEERS, pax.outbox.all().first().snapshot.state)
    }

    @Test fun relayWithoutConsentDoesNotCarryOthers() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val bystander = SimPhone("dev_bystander", clock, relay = false)
        pax.outbox.enqueueRideRequest(ride)
        pax.exchangeWith(bystander)
        assertTrue(bystander.heldStore.all().isEmpty())
    }

    @Test fun originNeverGetsItsOwnMessageBack() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val r1 = SimPhone("dev_relay_1", clock)
        pax.outbox.enqueueRideRequest(ride)
        pax.exchangeWith(r1)
        assertTrue(r1.node.outgoingFor(pax.peerView()).isEmpty())
    }

    @Test fun cancelEndsRequestAndRelaysCancel() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val req = pax.outbox.enqueueRideRequest(ride)
        assertTrue(pax.outbox.cancel(req.snapshot.messageId))
        val r = pax.outbox.all()
        assertEquals(S.FAILED, r.first { it.snapshot.messageId == req.snapshot.messageId }.snapshot.state)
        assertTrue(r.any { it.envelope.messageType == MeshMessageType.CANCEL })
    }

    @Test fun expireDueMovesToExpired() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        pax.outbox.enqueueRideRequest(ride)
        clock.advance(MeshOutbox.REQUEST_TTL_MS)
        pax.outbox.expireDue()
        assertEquals(S.EXPIRED, pax.outbox.all().first().snapshot.state)
    }

    @Test fun sosHasLongerTtlAndPriority() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val sos = pax.outbox.enqueueSos(MeshSos(36.7, 3.0, 10, clock.now))
        assertEquals(MeshOutbox.SOS_TTL_MS, sos.envelope.expiresAtUtc - sos.envelope.createdAtUtc)
        assertEquals(MeshMessageType.SOS_ALERT, sos.envelope.messageType)
    }

    // ------------------------------------------------------------------ /mesh/sync
    private class FakeBackend : MeshBackend {
        val keys = mutableListOf<DeviceKeyRequest>()
        val synced = mutableListOf<MeshSyncRequest>()
        var answer: (MeshEnvelope) -> MeshSyncResult = { MeshSyncResult(it.messageId, "accepted", resourceId = "res_" + it.messageId.take(4)) }
        var known: MeshServerRequest? = null
        var failSync = false
        override suspend fun registerDeviceKey(body: DeviceKeyRequest) { keys += body }
        override suspend fun sync(body: MeshSyncRequest): MeshSyncResponse { if (failSync) error("offline"); synced += body; return MeshSyncResponse(body.envelopes.map(answer)) }
        override suspend fun request(requestId: String) = known
        override suspend fun setRelayConsent(enabled: Boolean) = Unit
    }

    private fun syncFor(p: SimPhone, b: FakeBackend): MeshSyncService {
        var registered = false
        return MeshSyncService(b, p.outbox, p.heldStore, p.deviceId, { p.signer.publicKeySpkiB64 }, { registered }, { registered = true }, { clock.now })
    }

    @Test fun syncRegistersKeyThenUploadsOwnAndCarriedEnvelopes() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val relay = SimPhone("dev_relay_1", clock)
        pax.outbox.enqueueRideRequest(ride)
        val other = SimPhone("dev_other", clock)
        other.outbox.enqueueRideRequest(ride.copy(proposedFareDzd = 500))
        other.exchangeWith(relay)
        val b = FakeBackend()
        // passenger online
        assertEquals(MeshSyncOutcome.SYNCED, syncFor(pax, b).syncOnce())
        assertEquals(pax.signer.publicKeySpkiB64, b.keys.single().publicKeySpkiB64)
        assertEquals(S.CONFIRMED_BY_BACKEND, pax.outbox.all().first().snapshot.state)
        assertTrue(pax.outbox.all().first().snapshot.resourceId!!.startsWith("res_"))
        // relay online: uploads what it carries for others
        assertEquals(MeshSyncOutcome.SYNCED, syncFor(relay, b).syncOnce())
        assertEquals(HeldSyncState.SYNCED, relay.heldStore.all().single().syncState)
        assertTrue(MeshCrypto.verifyEnvelope(b.synced.last().envelopes.single()))
    }

    @Test fun syncResultsMapToHonestStates() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        val a = pax.outbox.enqueueRideRequest(ride)
        val c = pax.outbox.enqueueRideRequest(ride)
        val d = pax.outbox.enqueueRideRequest(ride)
        val b = FakeBackend()
        b.answer = { e -> when (e.messageId) { a.snapshot.messageId -> MeshSyncResult(e.messageId, "bad_signature"); c.snapshot.messageId -> MeshSyncResult(e.messageId, result = "expired"); else -> MeshSyncResult(e.messageId, "duplicate") } }
        syncFor(pax, b).syncOnce()
        val by = pax.outbox.all().associateBy { it.snapshot.messageId }
        assertEquals(S.FAILED, by[a.snapshot.messageId]!!.snapshot.state)
        assertEquals(S.FAILED, by[c.snapshot.messageId]!!.snapshot.state) // server says expired, local clock disagrees → FAILED("expired")
        assertEquals("expired", by[c.snapshot.messageId]!!.snapshot.failureReason)
        // duplicate + server does not know it → stays waiting (never assumes success)
        assertEquals(S.WAITING_FOR_PEERS, by[d.snapshot.messageId]!!.snapshot.state)
        b.known = MeshServerRequest(requestId = d.snapshot.requestId, resourceId = "ride_77", syncState = "pending_sync")
        syncFor(pax, b).syncOnce()
        assertEquals(S.CONFIRMED_BY_BACKEND, pax.outbox.all().first { it.snapshot.messageId == d.snapshot.messageId }.snapshot.state)
    }

    @Test fun syncFailureKeepsItemsQueued() = runBlocking {
        val pax = SimPhone("dev_passenger", clock)
        pax.outbox.enqueueRideRequest(ride)
        val b = FakeBackend().apply { failSync = true }
        assertEquals(MeshSyncOutcome.FAILED, syncFor(pax, b).syncOnce())
        assertEquals(S.WAITING_FOR_PEERS, pax.outbox.all().first().snapshot.state)
        assertEquals(1, pax.outbox.all().first().syncAttempts)
    }

    // ------------------------------------------------------------------ BLE pure helpers
    @Test fun advertCodecRoundTrip() {
        val eph = MeshAdvert.newEphemeralId()
        val d = MeshAdvert.decode(MeshAdvert.encode(eph, relay = true, driver = false, hasData = true))!!
        assertEquals(eph, d.eph); assertTrue(d.relay); assertFalse(d.driver); assertTrue(d.hasData); assertFalse(d.ios)
        assertEquals(4, MeshAdvert.encode(eph, true, true, true).size)
        assertNull(MeshAdvert.decode(byteArrayOf(1, 2)))
    }

    @Test fun batteryPolicyNeverStartsMoreThanOneScanPer30s() {
        for (lvl in listOf(5, 15, 50, 100)) for (ch in listOf(true, false)) for (ps in listOf(true, false)) for (ui in listOf(true, false))
            for (own in listOf(true, false)) for (sos in listOf(true, false)) {
                val s = MeshBatteryPolicy.schedule(lvl, ch, ps, ui, own, sos)
                assertTrue(s.cycleMs >= 30_000)
                assertTrue(s.scanWindowMs < s.cycleMs)
            }
        assertTrue(MeshBatteryPolicy.schedule(10, false, false, false, false, false).paused)
        assertFalse(MeshBatteryPolicy.schedule(10, false, false, false, false, true).paused) // SOS always runs
        assertEquals(MeshBatteryPolicy.ScanMode.LOW_POWER, MeshBatteryPolicy.schedule(60, false, true, true, true, false).mode)
    }
}
