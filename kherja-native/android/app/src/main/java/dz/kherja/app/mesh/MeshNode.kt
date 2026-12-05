package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.CancelPayload
import dz.kherja.app.mesh.core.HeldEnvelope
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshEvent
import dz.kherja.app.mesh.core.MeshHello
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshPayloads
import dz.kherja.app.mesh.core.MeshPeer
import dz.kherja.app.mesh.core.MeshRelayEngine
import dz.kherja.app.mesh.data.HeldRecord
import dz.kherja.app.mesh.data.HeldSyncState
import dz.kherja.app.mesh.data.MeshHeldStore

/** Settings the radio layer needs at each exchange. */
data class MeshNodeSettings(val relayForOthers: Boolean, val driverMode: Boolean)

/**
 * Glue between the pure relay engine, the outbox and the store of envelopes carried for others. The BLE layer calls
 * [outgoingFor] / [onSent] / [onReceived] for each GATT exchange; tests call them directly (no radio).
 */
class MeshNode(
    val deviceId: String,
    private val engine: MeshRelayEngine,
    val outbox: MeshOutbox,
    val held: MeshHeldStore,
    private val settings: () -> MeshNodeSettings,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /** Re-seeds dedup after a restart so stored messages are not re-ingested. */
    suspend fun restore() {
        val now = clock()
        held.all().forEach { engine.remember(it.envelope, now) }
        outbox.all().forEach { engine.remember(it.envelope, now) }
    }

    suspend fun hello(ephemeralId: String): MeshHello {
        val s = settings()
        val now = clock()
        val ownLive = outbox.all().any { !it.snapshot.state.terminal && now < it.snapshot.expiresAt }
        return MeshHello(eph = ephemeralId, deviceTag = if (ownLive) MeshCrypto.deviceTag(deviceId) else null, driver = s.driverMode, relay = s.relayForOthers)
    }

    suspend fun hasSomethingToSend(): Boolean {
        val now = clock()
        if (outbox.all().any { !it.snapshot.state.terminal && now < it.snapshot.expiresAt }) return true
        return settings().relayForOthers && held.all().any { now < it.envelope.expiresAtUtc && it.envelope.hopCount < it.envelope.maxHops }
    }

    suspend fun outgoingFor(peer: MeshPeer): List<MeshEnvelope> {
        val now = clock()
        val own = outbox.all().filter { !it.snapshot.state.terminal || it.snapshot.messageType == MeshMessageType.CANCEL }
            .filter { now < it.envelope.expiresAtUtc }.map { HeldEnvelope(it.envelope, null) }
        val carried = if (settings().relayForOthers) held.all().filter { now < it.envelope.expiresAtUtc && it.syncState != HeldSyncState.REJECTED }.map { HeldEnvelope(it.envelope, it.receivedFromPeer) } else emptyList()
        return engine.outgoingFor(peer, own + carried, now)
    }

    /** A GATT write/notify of [sent] to [peer] completed. Own items advance to RELAYED(n). */
    suspend fun onSent(sent: MeshEnvelope, peer: MeshPeer) {
        if (sent.originDeviceId == deviceId) outbox.apply(sent.messageId, MeshEvent.HandedToPeer(peer.ephemeralId))
    }

    suspend fun onReceived(e: MeshEnvelope, fromPeer: String): MeshRelayEngine.Ingest {
        val now = clock()
        val s = settings()
        val mine = outbox.all()
        val ownRequestIds = mine.filter { it.envelope.messageType.isRequest }.map { it.snapshot.requestId }.toSet()
        val ackedRequestIds = mine.filter { it.envelope.messageType == MeshMessageType.DRIVER_ACK }.map { it.snapshot.requestId }.toSet()
        val r = engine.ingest(e, fromPeer, now, s.relayForOthers) { env ->
            when (env.messageType) {
                MeshMessageType.RIDE_REQUEST, MeshMessageType.DELIVERY_REQUEST -> s.driverMode
                MeshMessageType.DRIVER_ACK -> env.requestId in ownRequestIds
                MeshMessageType.BOOKING_CONFIRM, MeshMessageType.CANCEL -> env.requestId in ackedRequestIds || (s.driverMode && heldHasRequest(env.requestId))
                MeshMessageType.SOS_ALERT -> false
            }
        }
        if (r is MeshRelayEngine.Ingest.Accepted) {
            held.upsert(HeldRecord(e, fromPeer, now, r.forMe))
            when (e.messageType) {
                MeshMessageType.DRIVER_ACK -> outbox.onDriverAck(e)
                MeshMessageType.CANCEL -> MeshPayloads.decode<CancelPayload>(e)?.let { c ->
                    // Drop the cancelled request we carry, but only when the CANCEL comes from the same origin device.
                    val req = held.get(c.requestMessageId)
                    if (req != null && req.envelope.originDeviceId == e.originDeviceId) held.upsert(req.copy(syncState = HeldSyncState.REJECTED))
                }
                else -> Unit
            }
        }
        return r
    }

    private var heldRequestCache: Set<String> = emptySet()
    private fun heldHasRequest(requestId: String) = requestId in heldRequestCache
    suspend fun refreshCaches() { heldRequestCache = held.all().filter { it.envelope.messageType.isRequest }.map { it.envelope.requestId }.toSet() }

    /** Housekeeping: expire own items, drop expired carried envelopes that were already synced or are long dead. */
    suspend fun housekeeping() {
        val now = clock()
        outbox.expireDue()
        held.all().filter { now >= it.envelope.expiresAtUtc && (it.syncState != HeldSyncState.PENDING || now - it.envelope.expiresAtUtc > 24 * 3600_000L) }
            .forEach { held.delete(it.envelope.messageId) }
        engine.purge(now, (held.all().map { it.envelope.messageId } + outbox.all().map { it.snapshot.messageId }).toSet())
        refreshCaches()
    }
}
