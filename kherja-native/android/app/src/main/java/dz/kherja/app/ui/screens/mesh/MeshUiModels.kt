package dz.kherja.app.ui.screens.mesh

import dz.kherja.app.mesh.ble.MeshPeerInfo
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.mesh.core.DriverAckPayload
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshPayloads
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.mesh.core.RideRequestPayload
import dz.kherja.app.mesh.core.DeliveryRequestPayload
import dz.kherja.app.mesh.data.DriverDecision
import dz.kherja.app.mesh.data.HeldRecord
import dz.kherja.app.mesh.data.HeldSyncState
import dz.kherja.app.mesh.data.OutboxRecord

// Pure UI models + mappers for the mesh screens (m01–m06). No Android types except enums from the mesh package,
// so the mapping is unit-tested (MeshUiMappingTest) and the Paparazzi tests feed these states directly.

data class GpsFix(val lat: Double, val lng: Double, val accuracyM: Int, val timeUtc: String? = null)

/** One row of the outbox, already mapped to an honest state. */
data class MeshOutboxRow(
    val messageId: String,
    val requestId: String,
    val type: MeshMessageType,
    val state: MeshRequestState,
    val relayedCount: Int,
    val failureReason: String?,
    val expiresAt: Long,
    val resourceId: String?,
)

enum class MeshVehicle(val wire: String) { CAR("car"), MOTO("motorcycle") }

data class PassengerHubState(
    val online: Boolean = false,
    val radio: MeshRadioStatus = MeshRadioStatus.STOPPED,
    val gps: GpsFix? = null,
    val pickupLabel: String? = null,
    val peers: Int = 0,
    val relayConsent: Boolean = false,
    val vehicle: MeshVehicle = MeshVehicle.CAR,
    val destination: String = "",
    val fareDzd: Int = 0,
    val outbox: List<MeshOutboxRow> = emptyList(),
    val pendingEvents: Int = 0,
    val busy: Boolean = false,
) {
    val canBroadcast: Boolean get() = destination.isNotBlank() && fareDzd > 0 && !busy
}

data class RelayedRequestUi(
    val messageId: String,
    val requestId: String,
    val type: MeshMessageType,
    val hops: Int,
    val maxHops: Int,
    val expiresAt: Long,
    val fareDzd: Int,
    val vehicle: String,
    val pickupLabel: String?,
    val destination: String,
    val lat: Double?,
    val lng: Double?,
    val accuracyM: Int?,
    val decision: DriverDecision? = null,
)

data class DriverHubState(
    val peers: Int = 0,
    val relayed: Int = 0,
    val syncQueue: Int = 0,
    val accepting: Boolean = false,
    val relaying: Boolean = false,
    val radio: MeshRadioStatus = MeshRadioStatus.STOPPED,
    val requests: List<RelayedRequestUi> = emptyList(),
    val now: Long = System.currentTimeMillis(),
)

data class DiscoveryState(val radio: MeshRadioStatus = MeshRadioStatus.STOPPED, val peers: List<MeshPeerInfo> = emptyList())

data class ProgressState(
    val row: MeshOutboxRow,
    val hops: Int,
    val maxHops: Int,
    val pickupLabel: String,
    val relays: List<String>,
    val driverEph: String?,
    val driverHop: Int?,
    val now: Long = System.currentTimeMillis(),
)

data class OfferState(val request: RelayedRequestUi, val accepted: Boolean = false, val now: Long = System.currentTimeMillis())

data class EventRow(val type: MeshMessageType, val shortId: String, val chip: EventChip, val carriedForOthers: Boolean = false)
enum class EventChip { QUEUED, RELAYED, SYNCED, EXPIRED, FAILED }

data class TripUi(val pickup: String, val destination: String, val fareDzd: Int, val driverEph: String, val lastGps: GpsFix?)

data class TripSyncState(val trip: TripUi? = null, val events: List<EventRow> = emptyList(), val online: Boolean = false, val syncing: Boolean = false) {
    val pendingCount: Int get() = events.count { it.chip == EventChip.QUEUED || it.chip == EventChip.RELAYED }
}

object MeshUiMapper {
    fun row(r: OutboxRecord) = MeshOutboxRow(
        r.snapshot.messageId, r.snapshot.requestId, r.snapshot.messageType, r.snapshot.state, r.snapshot.relayedCount,
        r.snapshot.failureReason, r.snapshot.expiresAt, r.snapshot.resourceId,
    )

    /** "MSG-9941A" style short id (first 5 hex of the message id). */
    fun shortMsg(messageId: String) = "MSG-" + messageId.replace("-", "").take(5).uppercase()

    /** "04:18" (mm:ss) remaining, never negative. */
    fun ttl(expiresAt: Long, now: Long): String {
        val s = ((expiresAt - now) / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(s / 60, s % 60)
    }

    fun relayedRequest(h: HeldRecord): RelayedRequestUi? {
        val e = h.envelope
        return when (e.messageType) {
            MeshMessageType.RIDE_REQUEST -> MeshPayloads.decode<RideRequestPayload>(e)?.let { p ->
                RelayedRequestUi(e.messageId, e.requestId, e.messageType, e.hopCount, e.maxHops, e.expiresAtUtc, p.proposedFareDzd, p.vehicle,
                    p.pickupLabel, p.destinationLabel, p.pickupLat, p.pickupLng, p.pickupAccuracyM, h.decision)
            }
            MeshMessageType.DELIVERY_REQUEST -> MeshPayloads.decode<DeliveryRequestPayload>(e)?.let { p ->
                RelayedRequestUi(e.messageId, e.requestId, e.messageType, e.hopCount, e.maxHops, e.expiresAtUtc, p.proposedFareDzd, p.category,
                    p.pickupLabel, p.dropoffLabel, p.pickupLat, p.pickupLng, p.pickupAccuracyM, h.decision)
            }
            else -> null
        }
    }

    /** Requests a driver may review: addressed to this driver, not expired, not rejected/cancelled. */
    fun driverRequests(held: List<HeldRecord>, now: Long): List<RelayedRequestUi> = held
        .filter { it.forMe && it.envelope.messageType.isRequest && now < it.envelope.expiresAtUtc && it.syncState != HeldSyncState.REJECTED && it.decision != DriverDecision.REJECTED }
        .mapNotNull { relayedRequest(it) }

    fun progress(r: OutboxRecord, pickupLabel: String, now: Long): ProgressState {
        val ack = r.snapshot.ackEnvelopeJson?.let { runCatching { MeshEnvelope.fromJson(it) }.getOrNull() }
        val ackPayload = ack?.let { MeshPayloads.decode<DriverAckPayload>(it) }
        // Hop count shown = hops the driver's answer travelled (what we can actually observe); before that, 1 hop if handed over.
        val hops = ack?.hopCount ?: if (r.snapshot.relayedCount > 0) 1 else 0
        return ProgressState(row(r), hops, r.envelope.maxHops, pickupLabel, r.snapshot.relayedPeers.sorted().take(3),
            ackPayload?.driverEphemeralId, ack?.hopCount, now)
    }

    fun chip(state: MeshRequestState): EventChip = when (state) {
        MeshRequestState.CREATED_LOCALLY, MeshRequestState.WAITING_FOR_PEERS -> EventChip.QUEUED
        MeshRequestState.RELAYED, MeshRequestState.DRIVER_ACK_RECEIVED, MeshRequestState.WAITING_FOR_SYNC -> EventChip.RELAYED
        MeshRequestState.CONFIRMED_BY_BACKEND -> EventChip.SYNCED
        MeshRequestState.EXPIRED -> EventChip.EXPIRED
        MeshRequestState.FAILED -> EventChip.FAILED
    }

    fun events(outbox: List<OutboxRecord>, held: List<HeldRecord>, now: Long): List<EventRow> =
        outbox.map { EventRow(it.snapshot.messageType, it.snapshot.messageId.replace("-", "").take(8), chip(it.snapshot.state)) } +
            held.filter { !it.forMe }.map { h ->
                val chip = when {
                    h.syncState == HeldSyncState.SYNCED -> EventChip.SYNCED
                    h.syncState == HeldSyncState.REJECTED -> EventChip.FAILED
                    now >= h.envelope.expiresAtUtc -> EventChip.EXPIRED
                    else -> EventChip.QUEUED
                }
                EventRow(h.envelope.messageType, h.envelope.messageId.replace("-", "").take(8), chip, carriedForOthers = true)
            }

    /** The confirmed offline agreement (passenger side), if any: request in WAITING_FOR_SYNC with a verified ack. */
    fun trip(outbox: List<OutboxRecord>, lastGps: GpsFix?, pickupFallback: String): TripUi? {
        val r = outbox.firstOrNull { it.snapshot.state == MeshRequestState.WAITING_FOR_SYNC && it.snapshot.ackEnvelopeJson != null } ?: return null
        val req = MeshPayloads.decode<RideRequestPayload>(r.envelope)
        val ack = runCatching { MeshEnvelope.fromJson(r.snapshot.ackEnvelopeJson!!) }.getOrNull()?.let { MeshPayloads.decode<DriverAckPayload>(it) } ?: return null
        return TripUi(req?.pickupLabel ?: pickupFallback, req?.destinationLabel ?: "", ack.fareDzd, "drv_" + ack.driverEphemeralId, lastGps)
    }
}
