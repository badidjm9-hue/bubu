package dz.kherja.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Multi-driver competitive negotiation (backend "driver-offers"): every driver owns an independent thread on the ride; the
 * passenger answers each one separately. See backend/openapi.yaml `/rides/{rideId}/driver-offers` and `/driver-offers/{id}/counter|accept|reject`.
 */
@Serializable
data class OfferDriver(
    val id: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("average_rating") val averageRating: Double? = null,
    @SerialName("ratings_count") val ratingsCount: Int? = null,
    @SerialName("total_trips") val totalTrips: Int? = null,
    val vehicle: JsonObject? = null,
) {
    /** "Make Model" from the free-form vehicle object (null when the server sent none). */
    val vehicleLabel: String? get() = vehicle?.let { v ->
        listOfNotNull(v["make"]?.str(), v["model"]?.str()).joinToString(" ").ifBlank { null } ?: v["name"]?.str()
    }
    private fun kotlinx.serialization.json.JsonElement.str(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

@Serializable
data class OfferEvent(
    @SerialName("actor_role") val actorRole: String? = null,
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("fare_dzd") val fareDzd: Double? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class PassengerOfferThread(
    val id: String,
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("driver_id") val driverId: String? = null,
    val driver: OfferDriver? = null,
    @SerialName("current_fare_dzd") val currentFareDzd: Double,
    @SerialName("last_actor") val lastActor: String = "driver", // driver | passenger
    val status: String = "pending", // pending|countered|driver_accepted|accepted|rejected|expired|closed_other_selected|closed_ride_cancelled
    val version: Int = 0,
    @SerialName("expires_at") val expiresAt: String? = null,
    val events: List<OfferEvent> = emptyList(),
    /** Driver -> pickup estimate from the server (v3); null = unknown, never invented. `eta_min` is the alias. */
    @SerialName("eta_minutes") val etaMinutes: Int? = null,
    @SerialName("eta_min") val etaMin: Int? = null,
    @SerialName("distance_to_pickup_km") val distanceToPickupKm: Double? = null,
)

@Serializable
data class PassengerOfferList(
    val data: List<PassengerOfferThread> = emptyList(),
    @SerialName("ride_status") val rideStatus: String? = null,
    @SerialName("passenger_fare_dzd") val passengerFareDzd: Double? = null,
    @SerialName("offer_ttl_sec") val offerTtlSec: Int? = null,
)

@Serializable
data class DriverOfferCounterBody(@SerialName("fare_dzd") val fareDzd: Double, @SerialName("expected_version") val expectedVersion: Int? = null)

@Serializable
data class DriverOfferAccepted(val ride: RideRequest? = null, val offer: PassengerOfferThread? = null)

/** Outcome of a passenger action on one thread: [code] is the HTTP status (409/410 = stale, refresh the list). */
data class OfferActionResult(val ok: Boolean, val code: Int = 200, val ride: RideRequest? = null, val offer: PassengerOfferThread? = null) {
    val stale: Boolean get() = code == 409 || code == 410
    val outOfBounds: Boolean get() = code == 400
}
