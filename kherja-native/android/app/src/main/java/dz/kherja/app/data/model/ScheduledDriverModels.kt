package dz.kherja.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

// Driver side of the scheduled rides / night dispatch (design/AI_CONTRACT_V1.md §7). Fares are the server ESTIMATE, never a guarantee.

@Serializable
data class SchedPlace(@SerialName("address_text") val addressText: String = "")

/** One scheduled ride as the driver sees it (no passenger name / phone). */
@Serializable
data class SchedRideView(
    val id: String,
    val pickup: SchedPlace = SchedPlace(),
    val dropoff: SchedPlace = SchedPlace(),
    @SerialName("vehicle_type") val vehicleType: String = "car",
    @SerialName("scheduled_at") val scheduledAt: String = "",
    /** "YYYY-MM-DD HH:MM" in the ride's own time zone. */
    @SerialName("when_local") val whenLocal: String = "",
    @SerialName("fare_estimate_dzd") val fareEstimateDzd: Double? = null,
    @SerialName("distance_km") val distanceKm: Double? = null,
    @SerialName("prefer_female_driver") val preferFemaleDriver: Boolean = false,
    val status: String = "",
    val ready: Boolean = false,
) {
    val date: String get() = whenLocal.take(10)
    val time: String get() = if (whenLocal.length >= 16) whenLocal.substring(11, 16) else ""
}

@Serializable
data class SchedProposal(
    val id: String,
    val kind: String = "night",
    val status: String = "proposed",
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("scheduled_ride") val ride: SchedRideView,
    /** Ids of the OTHER proposals of this driver that overlap in time with this one. */
    val conflicts: List<String> = emptyList(),
)

@Serializable data class SchedProposalsResponse(val data: List<SchedProposal> = emptyList(), val guaranteed: Boolean = false)
@Serializable data class SchedRidesResponse(val data: List<SchedRideView> = emptyList())
@Serializable data class AcceptBundleRequest(@SerialName("proposal_ids") val proposalIds: List<String>, @SerialName("allow_partial") val allowPartial: Boolean = false)
@Serializable data class SchedCancelRequest(val reason: String? = null)
@Serializable data class SchedRejected(@SerialName("proposal_id") val proposalId: String = "", @SerialName("scheduled_ride_id") val scheduledRideId: String = "", val reason: String = "")
@Serializable
data class SchedAcceptResponse(
    val accepted: List<SchedRideView> = emptyList(), val rejected: List<SchedRejected> = emptyList(),
    @SerialName("confirmed_by_backend") val confirmedByBackend: Boolean = false,
)
@Serializable data class SchedReadyResponse(val id: String = "", val ready: Boolean = false)
@Serializable data class SchedCancelResponse(val id: String = "", val status: String = "", @SerialName("replacement_proposals") val replacementProposals: Int = 0)

/** Why a ride could not be taken, in terms the driver understands. */
enum class RejectReason { TAKEN, EXPIRED, TIME_CONFLICT, COMMISSION, OTHER;
    companion object {
        fun of(raw: String?): RejectReason = when (raw) { "taken", "lost", "closed" -> TAKEN; "expired" -> EXPIRED; "time_conflict" -> TIME_CONFLICT; "commission_overdue" -> COMMISSION; else -> OTHER }
    }
}

/** Overall failure of an accept / bundle / ready / cancel call. */
enum class DispatchFailure { TAKEN, CONFLICT, UNAVAILABLE, COMMISSION, OFFLINE, NETWORK, GENERIC }

/** Result of accept / accept-bundle. [Confirmed] exists ONLY for a 200 the backend marked `confirmed_by_backend` with the ride in `accepted`. */
sealed class AcceptResult {
    data class Confirmed(val accepted: List<SchedRideView>, val rejected: List<SchedRejected> = emptyList()) : AcceptResult()
    data class Failed(val failure: DispatchFailure, val rejected: List<SchedRejected> = emptyList()) : AcceptResult()
}

object SchedWire {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Backend error code (+ `details.rejected`) -> failure. Unknown 409 = no longer available (never "accepted"). */
    fun failureOf(status: Int, body: String?): AcceptResult.Failed {
        var code: String? = null; var rejected = emptyList<SchedRejected>()
        try {
            val root = json.parseToJsonElement(body ?: "{}") as? JsonObject
            val err = (root?.get("error") as? JsonObject) ?: root
            code = (err?.get("code") as? JsonPrimitive)?.contentOrNull
            val arr = (err?.get("details") as? JsonObject)?.get("rejected") as? JsonArray
            rejected = arr?.map { json.decodeFromJsonElement(SchedRejected.serializer(), it) }.orEmpty()
        } catch (_: Exception) { }
        val f = when {
            code == "SCHEDULE_CONFLICT" -> DispatchFailure.CONFLICT
            code == "SCHEDULED_RIDE_TAKEN" -> DispatchFailure.TAKEN
            code == "COMMISSION_OVERDUE" -> DispatchFailure.COMMISSION
            code == "PROPOSAL_NOT_AVAILABLE" || status == 404 || status == 409 || status == 410 -> DispatchFailure.UNAVAILABLE
            else -> DispatchFailure.GENERIC
        }
        return AcceptResult.Failed(f, rejected)
    }

    /** A 200 is only a confirmation when the server says so AND lists accepted rides; otherwise it is a failure (all rejected / malformed). */
    fun fromResponse(r: SchedAcceptResponse): AcceptResult = when {
        r.confirmedByBackend && r.accepted.isNotEmpty() -> AcceptResult.Confirmed(r.accepted, r.rejected)
        r.rejected.isNotEmpty() -> AcceptResult.Failed(when {
            r.rejected.any { RejectReason.of(it.reason) == RejectReason.TIME_CONFLICT } -> DispatchFailure.CONFLICT
            r.rejected.any { RejectReason.of(it.reason) == RejectReason.TAKEN } -> DispatchFailure.TAKEN
            else -> DispatchFailure.UNAVAILABLE
        }, r.rejected)
        else -> AcceptResult.Failed(DispatchFailure.GENERIC)
    }
}
