package dz.kherja.app.mesh

import dz.kherja.app.mesh.core.BookingConfirmPayload
import dz.kherja.app.mesh.core.CancelPayload
import dz.kherja.app.mesh.core.DeliveryRequestPayload
import dz.kherja.app.mesh.core.DriverAckPayload
import dz.kherja.app.mesh.core.MeshCrypto
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshEvent
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshPayloads
import dz.kherja.app.mesh.core.MeshPlace
import dz.kherja.app.mesh.core.MeshRequestSnapshot
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.mesh.core.MeshSigner
import dz.kherja.app.mesh.core.MeshStateMachine
import dz.kherja.app.mesh.core.RideRequestPayload
import dz.kherja.app.mesh.core.SosPayload
import dz.kherja.app.mesh.data.MeshOutboxStore
import dz.kherja.app.mesh.data.OutboxRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/** Inputs for a mesh ride request. The fare is the one the PASSENGER proposes (offline there is no server estimate). */
data class MeshRideRequest(
    val vehicle: String, // "car" | "motorcycle"
    val destinationLabel: String,
    val proposedFareDzd: Int,
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val pickupAccuracyM: Int? = null,
    val pickupLabel: String? = null,
)

data class MeshDeliveryRequest(
    val category: String,
    val dropoffLabel: String,
    val proposedFareDzd: Int,
    val pickupLat: Double? = null,
    val pickupLng: Double? = null,
    val pickupAccuracyM: Int? = null,
    val pickupLabel: String? = null,
    val note: String? = null,
)

/** [clientEventId] = the SAME id the online POST /sos used (idempotency across online / SMS / mesh channels). */
data class MeshSos(val latitude: Double?, val longitude: Double?, val accuracyM: Int?, val capturedAt: Long, val rideId: String? = null, val clientEventId: String = UUID.randomUUID().toString())

/**
 * Public API other features call (ride booking, delivery, SOS, driver flow). Everything is persisted (Room
 * `bubu_mesh.db`) and signed with this device's key; the BLE service and the sync worker pick it up from the store.
 *
 * Nothing here books anything: a mesh request becomes a normal backend request only when POST /mesh/sync answers
 * `accepted` (CONFIRMED_BY_BACKEND); negotiation/confirmation then continues online.
 */
class MeshOutbox(
    private val store: MeshOutboxStore,
    private val signer: MeshSigner,
    private val deviceId: String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onEnqueued: () -> Unit = {},
) {
    companion object {
        const val REQUEST_TTL_MS = 10 * 60_000L
        const val SOS_TTL_MS = 30 * 60_000L
        const val ACK_TTL_MS = 10 * 60_000L
        const val MAX_HOPS = 5
    }

    private val mutex = Mutex()

    fun observe(): Flow<List<OutboxRecord>> = store.observe()
    fun observe(requestId: String): Flow<List<OutboxRecord>> = store.observe().map { l -> l.filter { it.snapshot.requestId == requestId } }
    fun observeStates(): Flow<Map<String, MeshRequestState>> = store.observe().map { l -> l.associate { it.snapshot.messageId to it.snapshot.state } }

    suspend fun enqueueRideRequest(r: MeshRideRequest): OutboxRecord {
        require(r.proposedFareDzd > 0) { "fare must be set by the passenger" }
        require(r.destinationLabel.isNotBlank())
        val lat = MeshPayloads.round4(r.pickupLat); val lng = MeshPayloads.round4(r.pickupLng)
        val p = RideRequestPayload(
            pickup = MeshPlace(r.pickupLabel?.take(80)?.takeIf { it.isNotBlank() } ?: MeshPayloads.gpsAddress(lat, lng), lat, lng),
            dropoff = MeshPlace(r.destinationLabel.trim().take(80)),
            vehicle = r.vehicle, proposedFareDzd = r.proposedFareDzd, pickupAccuracyM = r.pickupAccuracyM,
        )
        return create(MeshMessageType.RIDE_REQUEST, newRequestId(), MeshPayloads.encode(p), REQUEST_TTL_MS)
    }

    suspend fun enqueueDeliveryRequest(r: MeshDeliveryRequest): OutboxRecord {
        require(r.proposedFareDzd > 0)
        val lat = MeshPayloads.round4(r.pickupLat); val lng = MeshPayloads.round4(r.pickupLng)
        val p = DeliveryRequestPayload(
            category = r.category,
            pickup = MeshPlace(r.pickupLabel?.take(80)?.takeIf { it.isNotBlank() } ?: MeshPayloads.gpsAddress(lat, lng), lat, lng),
            dropoff = MeshPlace(r.dropoffLabel.trim().take(80)), proposedFareDzd = r.proposedFareDzd, note = r.note?.take(120),
            pickupAccuracyM = r.pickupAccuracyM,
        )
        return create(MeshMessageType.DELIVERY_REQUEST, newRequestId(), MeshPayloads.encode(p), REQUEST_TTL_MS)
    }

    suspend fun enqueueSos(s: MeshSos): OutboxRecord {
        val p = SosPayload(MeshPayloads.round4(s.latitude), MeshPayloads.round4(s.longitude), s.accuracyM, java.time.Instant.ofEpochMilli(s.capturedAt).toString(), s.rideId, s.clientEventId)
        return create(MeshMessageType.SOS_ALERT, "sos_" + shortId(), MeshPayloads.encode(p), SOS_TTL_MS)
    }

    /** Driver accepts a relayed request: a signed DRIVER_ACK travels back over the mesh (and to the server on sync). */
    suspend fun enqueueDriverAck(request: MeshEnvelope, fareDzd: Int, vehicle: String, driverEphemeralId: String): OutboxRecord {
        require(request.messageType.isRequest)
        val p = DriverAckPayload(request.messageId, fareDzd, vehicle, driverEphemeralId)
        return create(MeshMessageType.DRIVER_ACK, request.requestId, MeshPayloads.encode(p), ACK_TTL_MS, parent = request.messageId,
            expiresCap = request.expiresAtUtc)
    }

    /** Passenger locks the offline agreement after a VERIFIED driver ack → BOOKING_CONFIRM goes out, request → WAITING_FOR_SYNC. */
    suspend fun confirmBooking(requestMessageId: String): OutboxRecord? = mutex.withLock {
        val rec = store.get(requestMessageId) ?: return null
        if (rec.snapshot.state != MeshRequestState.DRIVER_ACK_RECEIVED) return null
        val ack = rec.snapshot.ackEnvelopeJson?.let { MeshEnvelope.fromJson(it) } ?: return null
        val fare = MeshPayloads.decode<DriverAckPayload>(ack)?.fareDzd ?: return null
        applyLocked(rec, MeshEvent.PassengerConfirmed)
        createLocked(MeshMessageType.BOOKING_CONFIRM, rec.snapshot.requestId,
            MeshPayloads.encode(BookingConfirmPayload(requestMessageId, ack.messageId, fare)), REQUEST_TTL_MS, requestMessageId, rec.envelope.expiresAtUtc)
    }

    /** Cancels locally (→ FAILED "cancelled") and relays a signed CANCEL so drivers/relays can drop it. */
    suspend fun cancel(requestMessageId: String): Boolean = mutex.withLock {
        val rec = store.get(requestMessageId) ?: return false
        if (rec.snapshot.state.terminal) return false
        applyLocked(rec, MeshEvent.Cancelled)
        createLocked(MeshMessageType.CANCEL, rec.snapshot.requestId, MeshPayloads.encode(CancelPayload(requestMessageId)), REQUEST_TTL_MS,
            requestMessageId, rec.envelope.expiresAtUtc)
        true
    }

    /** Applies a lifecycle event to a stored item (BLE hand-off, verified ack, sync result, expiry). */
    suspend fun apply(messageId: String, event: MeshEvent): OutboxRecord? = mutex.withLock {
        val rec = store.get(messageId) ?: return null
        applyLocked(rec, event)
    }

    /** Called for every DRIVER_ACK that reaches this device: moves the matching own request to DRIVER_ACK_RECEIVED
     *  only when the ack's signature verifies. Returns the updated record, or null when nothing matched. */
    suspend fun onDriverAck(ack: MeshEnvelope): OutboxRecord? {
        val verified = MeshEvent.driverAck(ack) ?: return null
        val payload = MeshPayloads.decode<DriverAckPayload>(ack) ?: return null
        return mutex.withLock {
            val rec = store.get(payload.requestMessageId) ?: return@withLock null
            if (rec.snapshot.requestId != ack.requestId) return@withLock null
            applyLocked(rec, verified).takeIf { it.snapshot.state == MeshRequestState.DRIVER_ACK_RECEIVED }
        }
    }

    suspend fun expireDue() = mutex.withLock {
        val now = clock()
        store.all().filter { !it.snapshot.state.terminal && now >= it.snapshot.expiresAt }.forEach { applyLocked(it, MeshEvent.Expired) }
    }

    suspend fun all(): List<OutboxRecord> = store.all()

    suspend fun markSyncAttempt(messageId: String) = mutex.withLock {
        store.get(messageId)?.let { store.upsert(it.copy(syncAttempts = it.syncAttempts + 1, lastSyncAt = clock())) }
    }

    // ------------------------------------------------------------------ internals
    private suspend fun create(t: MeshMessageType, requestId: String, payloadB64: String, ttl: Long, parent: String? = null, expiresCap: Long? = null) =
        mutex.withLock { createLocked(t, requestId, payloadB64, ttl, parent, expiresCap) }

    private suspend fun createLocked(t: MeshMessageType, requestId: String, payloadB64: String, ttl: Long, parent: String?, expiresCap: Long?): OutboxRecord {
        val now = clock()
        val expires = (now + ttl).let { if (expiresCap != null && expiresCap > now) minOf(it, expiresCap) else it }
        val env = MeshCrypto.sign(
            MeshEnvelope(messageId = MeshEnvelope.newMessageId(), requestId = requestId, originDeviceId = deviceId, createdAtUtc = now,
                expiresAtUtc = expires, hopCount = 0, maxHops = MAX_HOPS, messageType = t, payload = payloadB64), signer)
        var snap = MeshRequestSnapshot(env.messageId, requestId, t, expires)
        snap = MeshStateMachine.reduce(snap, MeshEvent.Queued, now)
        val rec = OutboxRecord(snap, env, now, now, parentMessageId = parent)
        store.upsert(rec)
        onEnqueued()
        return rec
    }

    private suspend fun applyLocked(rec: OutboxRecord, e: MeshEvent): OutboxRecord {
        val now = clock()
        val next = MeshStateMachine.reduce(rec.snapshot, e, now)
        if (next == rec.snapshot) return rec
        val updated = rec.copy(snapshot = next, updatedAt = now)
        store.upsert(updated)
        return updated
    }

    private fun newRequestId() = "req_offline_" + shortId()
    private fun shortId() = UUID.randomUUID().toString().replace("-", "").take(12)
}
