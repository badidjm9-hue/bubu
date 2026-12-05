package dz.kherja.app.mesh.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

/**
 * Minimal payloads (relays can read them in v1): coordinates rounded to 4 decimals (~11 m), free-text place labels the
 * user typed, the fare the PASSENGER proposes (never an invented price), anonymous ephemeral ids. No names, no phones.
 */
/** A place as the server's createRideCore / createGoodsCore read it (`placeIn`): address_text required, coords optional. */
@Serializable
data class MeshPlace(@SerialName("address_text") val addressText: String, val latitude: Double? = null, val longitude: Double? = null)

/** RIDE_REQUEST payload = the body of POST /rides (server runs createRideCore on it): pickup, dropoff, vehicle_type,
 *  proposed_fare (bounded server-side to 50–300 % of its estimate), payment_method. Extra keys are ignored by the server. */
@Serializable
data class RideRequestPayload(
    val pickup: MeshPlace,
    val dropoff: MeshPlace,
    @SerialName("vehicle_type") val vehicle: String, // "car" | "motorcycle"
    @SerialName("proposed_fare") val proposedFareDzd: Int,
    @SerialName("payment_method") val paymentMethod: String = "cash",
    @SerialName("pickup_accuracy_m") val pickupAccuracyM: Int? = null,
) {
    val pickupLat: Double? get() = pickup.latitude
    val pickupLng: Double? get() = pickup.longitude
    val pickupLabel: String get() = pickup.addressText
    val destinationLabel: String get() = dropoff.addressText
}

/** DELIVERY_REQUEST payload = the body of POST /goods-deliveries (kind "goods"; server runs createGoodsCore). */
@Serializable
data class DeliveryRequestPayload(
    val kind: String = "goods",
    val category: String, // food | grocery | shopping | parcel | documents | clothes (CONTRACTS_V2 §4)
    val pickup: MeshPlace,
    val dropoff: MeshPlace,
    @SerialName("fare") val proposedFareDzd: Int,
    @SerialName("description") val note: String? = null,
    @SerialName("payment_method") val paymentMethod: String = "cash",
    @SerialName("pickup_accuracy_m") val pickupAccuracyM: Int? = null,
) {
    val pickupLat: Double? get() = pickup.latitude
    val pickupLng: Double? get() = pickup.longitude
    val pickupLabel: String get() = pickup.addressText
    val dropoffLabel: String get() = dropoff.addressText
}

/** Mirrors POST /sos (CONTRACTS_V2 §2) with source = mesh. */
@Serializable
data class SosPayload(
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("accuracy_m") val accuracyM: Int? = null,
    /** ISO-8601 UTC (the server's createSosCore requires ISO here, unlike the envelope's epoch-ms times). */
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("client_event_id") val clientEventId: String,
    val source: String = "mesh",
)

@Serializable
data class DriverAckPayload(
    @SerialName("request_message_id") val requestMessageId: String,
    @SerialName("fare_dzd") val fareDzd: Int,
    val vehicle: String,
    @SerialName("driver_ephemeral_id") val driverEphemeralId: String,
)

@Serializable
data class BookingConfirmPayload(
    @SerialName("request_message_id") val requestMessageId: String,
    @SerialName("ack_message_id") val ackMessageId: String,
    @SerialName("fare_dzd") val fareDzd: Int,
)

@Serializable
data class CancelPayload(@SerialName("request_message_id") val requestMessageId: String, val reason: String = "passenger_cancelled")

object MeshPayloads {
    /** address_text for a pickup the passenger did not name: the (rounded) GPS fix, never an invented address. */
    fun gpsAddress(lat: Double?, lng: Double?): String =
        if (lat != null && lng != null) "GPS %.4f, %.4f".format(java.util.Locale.US, lat, lng) else "GPS position unavailable"
    fun round4(v: Double?): Double? = v?.let { (it * 10_000).roundToLong() / 10_000.0 }
    inline fun <reified T> encode(p: T): String = MeshEnvelope.encodePayload(MeshJson.encodeToString(kotlinx.serialization.serializer<T>(), p))
    inline fun <reified T> decode(e: MeshEnvelope): T? = runCatching { MeshJson.decodeFromString(kotlinx.serialization.serializer<T>(), e.payloadJson()) }.getOrNull()
}
