package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.JcaMeshSigner
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshEvent
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRequestSnapshot
import dz.kherja.app.mesh.core.MeshRequestState as S
import dz.kherja.app.mesh.core.MeshStateMachine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MeshStateMachineTest {
    private val clock = TestClock()
    private fun snap(type: MeshMessageType = MeshMessageType.RIDE_REQUEST) =
        MeshRequestSnapshot("m1", "req_offline_test1", type, clock.now + 600_000)
    private fun ack(requestId: String = "req_offline_test1", signer: JcaMeshSigner = JcaMeshSigner()) =
        MeshFixtures.signedEnvelope(clock, signer, origin = "dev_driver", type = MeshMessageType.DRIVER_ACK, requestId = requestId)
    private fun r(s: MeshRequestSnapshot, e: MeshEvent) = MeshStateMachine.reduce(s, e, clock.now)

    @Test fun happyPath() {
        var s = snap()
        assertEquals(S.CREATED_LOCALLY, s.state)
        s = r(s, MeshEvent.Queued); assertEquals(S.WAITING_FOR_PEERS, s.state)
        s = r(s, MeshEvent.HandedToPeer("aaaaaa")); assertEquals(S.RELAYED, s.state); assertEquals(1, s.relayedCount)
        s = r(s, MeshEvent.HandedToPeer("bbbbbb")); assertEquals(2, s.relayedCount)
        s = r(s, MeshEvent.HandedToPeer("aaaaaa")); assertEquals(2, s.relayedCount) // distinct peers
        s = r(s, MeshEvent.driverAck(ack())!!); assertEquals(S.DRIVER_ACK_RECEIVED, s.state)
        s = r(s, MeshEvent.PassengerConfirmed); assertEquals(S.WAITING_FOR_SYNC, s.state)
        s = r(s, MeshEvent.BackendAccepted("ride_123")); assertEquals(S.CONFIRMED_BY_BACKEND, s.state); assertEquals("ride_123", s.resourceId)
    }

    @Test fun ackOnlyWhenSignedAckArrives() {
        val a = ack()
        assertNull(MeshEvent.driverAck(a.copy(payload = MeshEnvelope.encodePayload("{}")))) // tampered
        assertNull(MeshEvent.driverAck(a.copy(signature = "")))
        assertNull(MeshEvent.driverAck(MeshFixtures.signedEnvelope(clock, type = MeshMessageType.RIDE_REQUEST))) // not an ack
        assertNotNull(MeshEvent.driverAck(a))
    }

    @Test fun ackForAnotherRequestIgnored() {
        val s = r(r(snap(), MeshEvent.Queued), MeshEvent.driverAck(ack(requestId = "req_offline_other"))!!)
        assertEquals(S.WAITING_FOR_PEERS, s.state)
    }

    @Test fun sosHasNoAckState() {
        val s = r(r(snap(MeshMessageType.SOS_ALERT), MeshEvent.Queued), MeshEvent.driverAck(ack())!!)
        assertEquals(S.WAITING_FOR_PEERS, s.state)
    }

    @Test fun confirmRequiresAck() {
        val s = r(r(snap(), MeshEvent.Queued), MeshEvent.PassengerConfirmed)
        assertEquals(S.WAITING_FOR_PEERS, s.state)
    }

    @Test fun expiry() {
        var s = r(snap(), MeshEvent.Queued)
        assertEquals(S.WAITING_FOR_PEERS, r(s, MeshEvent.Expired).state) // not yet
        clock.advance(600_000)
        s = r(s, MeshEvent.HandedToPeer("x")) // any event after expiry → EXPIRED
        assertEquals(S.EXPIRED, s.state)
    }

    @Test fun terminalStatesAreFinal() {
        val failed = r(r(snap(), MeshEvent.Queued), MeshEvent.BackendRejected("bad_signature"))
        assertEquals(S.FAILED, failed.state)
        assertEquals(S.FAILED, r(failed, MeshEvent.BackendAccepted("x")).state)
        val cancelled = r(r(snap(), MeshEvent.Queued), MeshEvent.Cancelled)
        assertEquals("cancelled", cancelled.failureReason)
        val confirmed = r(snap(), MeshEvent.BackendAccepted("r"))
        assertEquals(S.CONFIRMED_BY_BACKEND, r(confirmed, MeshEvent.Cancelled).state)
    }

    @Test fun backendAcceptanceWinsEvenFromWaitingForPeers() {
        // The originator came online itself: the server is the authority, no ack needed.
        assertEquals(S.CONFIRMED_BY_BACKEND, r(r(snap(), MeshEvent.Queued), MeshEvent.BackendAccepted("ride_9")).state)
    }
}
