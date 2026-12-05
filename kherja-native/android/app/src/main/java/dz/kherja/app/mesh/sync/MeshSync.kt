package dz.kherja.app.mesh.sync

import dz.kherja.app.mesh.MeshOutbox
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshEvent
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.mesh.data.HeldSyncState
import dz.kherja.app.mesh.data.MeshHeldStore
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------- wire models (CONTRACTS_V2 §3)
@Serializable
data class MeshSyncRequest(val envelopes: List<MeshEnvelope>)

/** Per-envelope result. `status` (alias `result`): accepted | duplicate | expired | bad_signature | invalid. */
@Serializable
data class MeshSyncResult(
    @SerialName("message_id") val messageId: String,
    val status: String? = null,
    val result: String? = null,
    @SerialName("resource_id") val resourceId: String? = null,
    @SerialName("resource_type") val resourceType: String? = null,
    val detail: String? = null,
) { val outcome: String get() = (status ?: result ?: "invalid").lowercase() }

@Serializable
data class MeshSyncResponse(val results: List<MeshSyncResult> = emptyList())

@Serializable
data class DeviceKeyRequest(@SerialName("device_id") val deviceId: String, @SerialName("public_key_spki_b64") val publicKeySpkiB64: String)

@Serializable
data class MeshConsentPatch(@SerialName("mesh_relay_enabled") val meshRelayEnabled: Boolean)

/** Server view of one mesh request (GET /mesh/requests/:request_id). Lenient: only what the client needs. */
@Serializable
data class MeshServerRequest(
    @SerialName("request_id") val requestId: String? = null,
    @SerialName("resource_id") val resourceId: String? = null,
    @SerialName("sync_state") val syncState: String? = null,
    val status: String? = null,
)

/** Thin backend port (Retrofit in [MeshApiFactory]; fakes in unit tests). */
interface MeshBackend {
    suspend fun registerDeviceKey(body: DeviceKeyRequest)
    suspend fun sync(body: MeshSyncRequest): MeshSyncResponse
    /** null when the server does not know the request (404). */
    suspend fun request(requestId: String): MeshServerRequest?
    suspend fun setRelayConsent(enabled: Boolean)
}

enum class MeshSyncOutcome { NOTHING_TO_SYNC, SYNCED, KEY_NOT_REGISTERED, FAILED }

/**
 * POST /mesh/sync with (a) this device's own outbox envelopes and (b) envelopes carried for others, then applies each
 * per-envelope result. Own RIDE/DELIVERY requests that come back `accepted` are now NORMAL backend requests
 * (sync_state pending_sync→confirmed_online): offers, negotiation and confirmation continue online, server-authoritative
 * and passenger-controlled — the app routes to the normal ride/delivery screens with `resource_id`.
 */
class MeshSyncService(
    private val backend: MeshBackend,
    private val outbox: MeshOutbox,
    private val held: MeshHeldStore,
    private val deviceId: String,
    private val publicKeySpkiB64: () -> String,
    private val isKeyRegistered: () -> Boolean,
    private val markKeyRegistered: () -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
    private val batchSize: Int = 50,
) {
    suspend fun syncOnce(): MeshSyncOutcome {
        outbox.expireDue()
        if (!isKeyRegistered()) {
            val ok = runCatching { backend.registerDeviceKey(DeviceKeyRequest(deviceId, publicKeySpkiB64())) }.isSuccess
            if (!ok) return MeshSyncOutcome.KEY_NOT_REGISTERED
            markKeyRegistered()
        }
        val now = clock()
        // BOOKING_CONFIRM is mesh-only: the server's BOOKING_CONFIRM needs payload.offer_id, which only exists once the
        // DRIVER_ACK has been synced (driver_offers row). Offline the passenger cannot know it, so the final confirmation
        // happens online in the normal offers screen (server-authoritative, passenger-controlled).
        val own = outbox.all().filter { !it.snapshot.state.terminal && it.envelope.messageType != MeshMessageType.BOOKING_CONFIRM }
        val carried = held.all().filter { it.syncState == HeldSyncState.PENDING && it.envelope.messageType != MeshMessageType.BOOKING_CONFIRM }
        // Requests first, then answers that refer to them (the server resolves a DRIVER_ACK / CANCEL by request_id).
        val envelopes = (own.map { it.envelope } + carried.map { it.envelope })
            .distinctBy { it.messageId }
            .sortedBy { uploadOrder(it.messageType) }
        if (envelopes.isEmpty()) return MeshSyncOutcome.NOTHING_TO_SYNC
        val ownIds = own.map { it.snapshot.messageId }.toSet()
        var failed = false
        for (batch in envelopes.chunked(batchSize)) {
            batch.filter { it.messageId in ownIds }.forEach { outbox.markSyncAttempt(it.messageId) }
            val resp = runCatching { backend.sync(MeshSyncRequest(batch)) }.getOrElse { failed = true; null } ?: continue
            for (r in resp.results) apply(r, ownIds, now)
        }
        return if (failed) MeshSyncOutcome.FAILED else MeshSyncOutcome.SYNCED
    }

    private suspend fun apply(r: MeshSyncResult, ownIds: Set<String>, now: Long) {
        if (r.messageId in ownIds) {
            when (r.outcome) {
                "accepted" -> outbox.apply(r.messageId, MeshEvent.BackendAccepted(r.resourceId))
                "duplicate" -> {
                    // Already accepted (by us earlier or via a relay). The server names the resource; if it does not,
                    // ask GET /mesh/requests/:id instead of assuming.
                    if (r.resourceId != null) { outbox.apply(r.messageId, MeshEvent.BackendAccepted(r.resourceId)); return }
                    val rec = outbox.all().firstOrNull { it.snapshot.messageId == r.messageId } ?: return
                    val srv = runCatching { backend.request(rec.snapshot.requestId) }.getOrNull()
                    if (srv != null) outbox.apply(r.messageId, MeshEvent.BackendAccepted(srv.resourceId))
                }
                "expired" -> {
                    // Server clock is authoritative: if our clock disagrees, still end the item (as FAILED "expired").
                    val after = outbox.apply(r.messageId, MeshEvent.Expired)
                    if (after != null && !after.snapshot.state.terminal) outbox.apply(r.messageId, MeshEvent.BackendRejected("expired"))
                }
                "bad_signature" -> outbox.apply(r.messageId, MeshEvent.BackendRejected("bad_signature"))
                else -> outbox.apply(r.messageId, MeshEvent.BackendRejected((r.outcome + (r.detail?.let { ": $it" } ?: "")).take(120)))
            }
        } else {
            val h = held.get(r.messageId) ?: return
            val state = when (r.outcome) { "accepted", "duplicate" -> HeldSyncState.SYNCED; else -> HeldSyncState.REJECTED }
            held.upsert(h.copy(syncState = state))
        }
    }

    private fun uploadOrder(t: MeshMessageType) = when (t) {
        MeshMessageType.SOS_ALERT -> 0
        MeshMessageType.RIDE_REQUEST, MeshMessageType.DELIVERY_REQUEST -> 1
        MeshMessageType.DRIVER_ACK -> 2
        MeshMessageType.CANCEL -> 3
        MeshMessageType.BOOKING_CONFIRM -> 4
    }

    /** Polls GET /mesh/requests/:id for own requests still waiting (a relay may have delivered them). */
    suspend fun refreshWaiting() {
        outbox.all().filter { it.envelope.messageType.isRequest && !it.snapshot.state.terminal && it.snapshot.state != MeshRequestState.CREATED_LOCALLY }
            .forEach { rec ->
                val srv = runCatching { backend.request(rec.snapshot.requestId) }.getOrNull() ?: return@forEach
                if (srv.resourceId != null || srv.syncState == "confirmed_online") outbox.apply(rec.snapshot.messageId, MeshEvent.BackendAccepted(srv.resourceId))
            }
    }
}
