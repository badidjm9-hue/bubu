package dz.kherja.app.mesh.core

/**
 * Lifecycle of one item in the mesh outbox (honest states — the UI shows exactly these):
 *
 *   CREATED_LOCALLY → WAITING_FOR_PEERS → RELAYED(n peers) → DRIVER_ACK_RECEIVED → WAITING_FOR_SYNC
 *        → CONFIRMED_BY_BACKEND | EXPIRED | FAILED
 *
 *  - RELAYED(n): handed to n distinct nearby devices. It does NOT mean a driver saw it.
 *  - DRIVER_ACK_RECEIVED: only after a DRIVER_ACK for this request_id arrived AND its signature verified.
 *    Ride/delivery requests only.
 *  - WAITING_FOR_SYNC: the passenger confirmed the driver's response locally; nothing is booked until the backend says so.
 *  - CONFIRMED_BY_BACKEND: POST /mesh/sync answered `accepted` (the server created the normal request — negotiation and
 *    confirmation continue online, server-authoritative), or GET /mesh/requests/:id found it after a relay synced it.
 *  - EXPIRED / FAILED are terminal. Passenger cancel → FAILED("cancelled").
 */
enum class MeshRequestState { CREATED_LOCALLY, WAITING_FOR_PEERS, RELAYED, DRIVER_ACK_RECEIVED, WAITING_FOR_SYNC, CONFIRMED_BY_BACKEND, EXPIRED, FAILED;
    val terminal: Boolean get() = this == CONFIRMED_BY_BACKEND || this == EXPIRED || this == FAILED
}

data class MeshRequestSnapshot(
    val messageId: String,
    val requestId: String,
    val messageType: MeshMessageType,
    val expiresAt: Long,
    val state: MeshRequestState = MeshRequestState.CREATED_LOCALLY,
    val relayedPeers: Set<String> = emptySet(),
    val ackMessageId: String? = null,
    val ackEnvelopeJson: String? = null,
    val resourceId: String? = null,
    val failureReason: String? = null,
) {
    val relayedCount: Int get() = relayedPeers.size
}

sealed class MeshEvent {
    data object Queued : MeshEvent()
    data class HandedToPeer(val peerEphemeralId: String) : MeshEvent()
    /** Built only by [MeshEvent.driverAck] after a successful signature check. */
    class DriverAckVerified internal constructor(val ack: MeshEnvelope) : MeshEvent()
    data object PassengerConfirmed : MeshEvent()
    data class BackendAccepted(val resourceId: String?) : MeshEvent()
    data class BackendRejected(val reason: String) : MeshEvent()
    data object Expired : MeshEvent()
    data object Cancelled : MeshEvent()

    companion object {
        /** Returns null unless [ack] is a DRIVER_ACK whose signature verifies. */
        fun driverAck(ack: MeshEnvelope): DriverAckVerified? =
            if (ack.messageType == MeshMessageType.DRIVER_ACK && MeshCrypto.verifyEnvelope(ack)) DriverAckVerified(ack) else null
    }
}

object MeshStateMachine {
    /** Applies [e]; transitions not allowed from the current state leave the snapshot unchanged. */
    fun reduce(s: MeshRequestSnapshot, e: MeshEvent, now: Long): MeshRequestSnapshot {
        if (s.state.terminal) return s
        if (e !is MeshEvent.BackendAccepted && e !is MeshEvent.Expired && now >= s.expiresAt) return s.copy(state = MeshRequestState.EXPIRED)
        return when (e) {
            MeshEvent.Queued -> if (s.state == MeshRequestState.CREATED_LOCALLY) s.copy(state = MeshRequestState.WAITING_FOR_PEERS) else s
            is MeshEvent.HandedToPeer -> {
                val peers = s.relayedPeers + e.peerEphemeralId
                when (s.state) {
                    MeshRequestState.CREATED_LOCALLY, MeshRequestState.WAITING_FOR_PEERS, MeshRequestState.RELAYED -> s.copy(state = MeshRequestState.RELAYED, relayedPeers = peers)
                    else -> s.copy(relayedPeers = peers)
                }
            }
            is MeshEvent.DriverAckVerified -> {
                val ok = s.messageType.isRequest && e.ack.requestId == s.requestId &&
                    (s.state == MeshRequestState.WAITING_FOR_PEERS || s.state == MeshRequestState.RELAYED || s.state == MeshRequestState.CREATED_LOCALLY)
                if (ok) s.copy(state = MeshRequestState.DRIVER_ACK_RECEIVED, ackMessageId = e.ack.messageId, ackEnvelopeJson = e.ack.toJson()) else s
            }
            MeshEvent.PassengerConfirmed -> if (s.state == MeshRequestState.DRIVER_ACK_RECEIVED) s.copy(state = MeshRequestState.WAITING_FOR_SYNC) else s
            is MeshEvent.BackendAccepted -> s.copy(state = MeshRequestState.CONFIRMED_BY_BACKEND, resourceId = e.resourceId)
            is MeshEvent.BackendRejected -> s.copy(state = MeshRequestState.FAILED, failureReason = e.reason)
            MeshEvent.Expired -> if (now >= s.expiresAt) s.copy(state = MeshRequestState.EXPIRED) else s
            MeshEvent.Cancelled -> s.copy(state = MeshRequestState.FAILED, failureReason = "cancelled")
        }
    }
}
