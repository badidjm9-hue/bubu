package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.DedupCache
import dz.kherja.app.mesh.core.HeldEnvelope
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshPeer
import dz.kherja.app.mesh.core.MeshRelayEngine
import dz.kherja.app.mesh.core.MeshValidator
import dz.kherja.app.mesh.core.PeerRateLimiter
import dz.kherja.app.mesh.core.RelayPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshRelayPolicyTest {
    private val clock = TestClock()
    private val peer = MeshPeer("aaaaaa", null)

    // ------------------------------------------------------------------ dedup
    @Test fun dedupRejectsSecondSighting() {
        val d = DedupCache(8)
        assertTrue(d.markIfNew("m1", clock.now + 1000, clock.now))
        assertFalse(d.markIfNew("m1", clock.now + 1000, clock.now))
    }

    @Test fun dedupForgetsAfterExpiry() {
        val d = DedupCache(8)
        d.markIfNew("m1", clock.now + 1000, clock.now)
        assertFalse(d.contains("m1", clock.now + 1000))
        assertTrue(d.markIfNew("m1", clock.now + 5000, clock.now + 1001))
    }

    @Test fun dedupIsBoundedLru() {
        val d = DedupCache(3)
        for (i in 1..5) d.markIfNew("m$i", clock.now + 60_000, clock.now)
        assertEquals(3, d.size())
        assertFalse(d.contains("m1", clock.now))
        assertTrue(d.contains("m5", clock.now))
    }

    @Test fun engineDropsDuplicateFromSecondPeer() {
        val eng = MeshRelayEngine("me")
        val e = MeshFixtures.signedEnvelope(clock)
        assertTrue(eng.ingest(e, "p1", clock.now, true) { false } is MeshRelayEngine.Ingest.Accepted)
        assertEquals(MeshRelayEngine.Ingest.Duplicate, eng.ingest(e.copy(hopCount = 2), "p2", clock.now, true) { false })
    }

    // ------------------------------------------------------------------ TTL / hops
    @Test fun expiredEnvelopeNotAcceptedNorForwarded() {
        val eng = MeshRelayEngine("me")
        val e = MeshFixtures.signedEnvelope(clock, ttlMs = 60_000)
        val later = clock.now + 60_000
        assertEquals(MeshRelayEngine.Ingest.Rejected(MeshValidator.Result.Expired), eng.ingest(e, "p1", later, true) { false })
        assertFalse(RelayPolicy.canForward(HeldEnvelope(e, "p1"), peer, emptySet(), later))
    }

    @Test fun forwardOnlyWhileHopCountBelowMaxAndIncrements() {
        val eng = MeshRelayEngine("me")
        val atLimit = MeshFixtures.signedEnvelope(clock, hop = 5, maxHops = 5)
        val below = MeshFixtures.signedEnvelope(clock, hop = 4, maxHops = 5)
        val out = eng.outgoingFor(peer, listOf(HeldEnvelope(atLimit, "x"), HeldEnvelope(below, "x")), clock.now)
        assertEquals(1, out.size)
        assertEquals(below.messageId, out[0].messageId)
        assertEquals(5, out[0].hopCount)
        assertTrue(MeshCrypto.verifyEnvelope(out[0])) // still valid after increment
    }

    @Test fun maxHopsAboveFiveIsInvalid() {
        val e = MeshFixtures.signedEnvelope(clock, maxHops = 9)
        assertTrue(MeshValidator.validate(e, clock.now) is MeshValidator.Result.Invalid)
        assertFalse(RelayPolicy.canForward(HeldEnvelope(e, null), peer, emptySet(), clock.now))
    }

    @Test fun neverForwardBackToSenderOrOrigin() {
        val e = MeshFixtures.signedEnvelope(clock, origin = "dev_origin")
        assertFalse(RelayPolicy.canForward(HeldEnvelope(e, "aaaaaa"), peer, emptySet(), clock.now))
        val originPeer = MeshPeer("bbbbbb", MeshCrypto.deviceTag("dev_origin"))
        assertFalse(RelayPolicy.canForward(HeldEnvelope(e, "cccccc"), originPeer, emptySet(), clock.now))
        assertTrue(RelayPolicy.canForward(HeldEnvelope(e, "cccccc"), MeshPeer("bbbbbb", MeshCrypto.deviceTag("someone_else")), emptySet(), clock.now))
    }

    @Test fun forwardEachMessageAtMostOncePerPeer() {
        val eng = MeshRelayEngine("me")
        val h = HeldEnvelope(MeshFixtures.signedEnvelope(clock), "x")
        assertEquals(1, eng.outgoingFor(peer, listOf(h), clock.now).size)
        assertEquals(0, eng.outgoingFor(peer, listOf(h), clock.now + 1000).size)
        assertEquals(1, eng.outgoingFor(MeshPeer("dddddd", null), listOf(h), clock.now).size)
    }

    @Test fun ownMessageEchoIsDropped() {
        val eng = MeshRelayEngine("dev_origin")
        val e = MeshFixtures.signedEnvelope(clock, origin = "dev_origin")
        assertEquals(MeshRelayEngine.Ingest.OwnMessage, eng.ingest(e, "p1", clock.now, true) { false })
    }

    @Test fun withoutConsentOnlyMessagesForMeAreKept() {
        val eng = MeshRelayEngine("me")
        val other = MeshFixtures.signedEnvelope(clock)
        assertEquals(MeshRelayEngine.Ingest.NotRelaying, eng.ingest(other, "p1", clock.now, false) { false })
        val forMe = MeshFixtures.signedEnvelope(clock)
        val r = eng.ingest(forMe, "p1", clock.now, false) { true }
        assertTrue(r is MeshRelayEngine.Ingest.Accepted && r.forMe)
    }

    // ------------------------------------------------------------------ rate limiting
    @Test fun rateLimiterTenPerMinutePerPeer() {
        val rl = PeerRateLimiter()
        repeat(10) { assertTrue(rl.tryAcquire("p", clock.now + it)) }
        assertFalse(rl.tryAcquire("p", clock.now + 100))
        assertTrue(rl.tryAcquire("q", clock.now + 100)) // other peers unaffected
        assertTrue(rl.tryAcquire("p", clock.now + 60_000)) // window slid
    }

    @Test fun inboundFloodIsRateLimited() {
        val eng = MeshRelayEngine("me")
        val results = (1..15).map { eng.ingest(MeshFixtures.signedEnvelope(clock), "flooder", clock.now, true) { false } }
        assertEquals(10, results.count { it is MeshRelayEngine.Ingest.Accepted })
        assertEquals(5, results.count { it == MeshRelayEngine.Ingest.RateLimited })
    }

    @Test fun outboundLimitedToTenPerPeerPerMinute() {
        val eng = MeshRelayEngine("me")
        val held = (1..14).map { HeldEnvelope(MeshFixtures.signedEnvelope(clock), "x") }
        assertEquals(10, eng.outgoingFor(peer, held, clock.now).size)
        assertEquals(4, eng.outgoingFor(peer, held, clock.now + 60_000).size)
    }

    @Test fun sosIsForwardedFirst() {
        val eng = MeshRelayEngine("me")
        val ride = HeldEnvelope(MeshFixtures.signedEnvelope(clock), "x")
        val sos = HeldEnvelope(MeshFixtures.signedEnvelope(clock, type = dz.kherja.app.mesh.core.MeshMessageType.SOS_ALERT), "x")
        assertEquals(sos.envelope.messageId, eng.outgoingFor(peer, listOf(ride, sos), clock.now).first().messageId)
    }
}
