package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.JcaMeshSigner
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRelayEngine
import dz.kherja.app.mesh.data.InMemoryHeldStore
import dz.kherja.app.mesh.data.InMemoryOutboxStore

/** Mutable test clock (ms). */
class TestClock(var now: Long = 1_796_261_400_000L) { fun advance(ms: Long) { now += ms } }

object MeshFixtures {
    fun signedEnvelope(
        clock: TestClock,
        signer: JcaMeshSigner = JcaMeshSigner(),
        origin: String = "dev_origin",
        type: MeshMessageType = MeshMessageType.RIDE_REQUEST,
        ttlMs: Long = 10 * 60_000L,
        hop: Int = 0,
        maxHops: Int = 5,
        payloadJson: String = """{"vehicle":"car","destination_label":"Grande Poste","proposed_fare_dzd":850}""",
        requestId: String = "req_offline_test1",
    ): MeshEnvelope = MeshCrypto.sign(
        MeshEnvelope(messageId = MeshEnvelope.newMessageId(), requestId = requestId, originDeviceId = origin, createdAtUtc = clock.now,
            expiresAtUtc = clock.now + ttlMs, hopCount = hop, maxHops = maxHops, messageType = type, payload = MeshEnvelope.encodePayload(payloadJson)),
        signer)
}

/** One simulated phone: stores + outbox + node, no radio. */
class SimPhone(val deviceId: String, val clock: TestClock, var relay: Boolean = true, var driver: Boolean = false) {
    val signer = JcaMeshSigner()
    val outboxStore = InMemoryOutboxStore()
    val heldStore = InMemoryHeldStore()
    val outbox = MeshOutbox(outboxStore, signer, deviceId, { clock.now })
    val node = MeshNode(deviceId, MeshRelayEngine(deviceId), outbox, heldStore, { MeshNodeSettings(relay, driver) }, { clock.now })
    val eph = deviceId.takeLast(6)
    suspend fun peerView() = dz.kherja.app.mesh.core.MeshPeer(eph, node.hello(eph).deviceTag)

    /** Simulates one GATT exchange A→B then B→A (what MeshGattClient/Server do over the air). */
    suspend fun exchangeWith(other: SimPhone) {
        val me = peerView(); val them = other.peerView()
        for (e in node.outgoingFor(them)) { other.node.onReceived(e, eph); node.onSent(e, them) }
        for (e in other.node.outgoingFor(me)) { node.onReceived(e, other.eph); other.node.onSent(e, me) }
        node.refreshCaches(); other.node.refreshCaches()
    }
}
