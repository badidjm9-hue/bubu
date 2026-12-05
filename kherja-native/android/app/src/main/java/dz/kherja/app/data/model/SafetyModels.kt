package dz.kherja.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ============================================================================
// design/CONTRACTS_V2.md §1 (6-digit delivery PIN + offline confirmation) and
// §2 (SOS + emergency contacts). Wire names are exactly the contract's.
// ============================================================================

/** `GET /parcels/:id/pin`, `/goods-deliveries/:id/pin`, `/food-orders/:id/pin` (owner only). */
@Serializable
data class DeliveryPinResponse(val pin: String)

/** `POST /devices/keys` — one active key per user+device. */
@Serializable
data class DeviceKeyRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("public_key_spki_b64") val publicKeySpkiB64: String,
)

/** One offline delivery confirmation, signed with the device key (ECDSA P-256 / SHA-256, base64 DER). */
@Serializable
data class DeliveryConfirmationEvent(
    @SerialName("event_id") val eventId: String,
    @SerialName("order_type") val orderType: String, // parcel | goods | food
    @SerialName("order_id") val orderId: String,
    val pin: String,
    @SerialName("confirmed_at_device") val confirmedAtDevice: String,
    @SerialName("device_id") val deviceId: String,
    val signature: String,
)

@Serializable
data class SyncDeliveryConfirmationsRequest(val events: List<DeliveryConfirmationEvent>)

/** Emergency contact (`GET/POST/DELETE /users/me/emergency-contacts`, max 5). */
@Serializable
data class EmergencyContact(
    val id: String,
    val name: String,
    val phone: String,
    val relation: String? = null,
)

@Serializable
data class CreateEmergencyContactRequest(val name: String, val phone: String, val relation: String? = null)

/** `POST /sos` — idempotent on [clientEventId]. */
@Serializable
data class SosRequest(
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("accuracy_m") val accuracyM: Double? = null,
    @SerialName("captured_at") val capturedAt: String,
    @SerialName("ride_id") val rideId: String? = null,
    @SerialName("trip_id") val tripId: String? = null,
    val source: String, // online | sms_fallback | mesh
    @SerialName("client_event_id") val clientEventId: String,
)

@Serializable
data class SosChannel(
    val channel: String, // push_contacts | sms_contacts | admin_queue
    val status: String, // queued | sent | not_configured | failed
    val detail: String? = null,
)

@Serializable
data class SosAlert(
    val id: String,
    val status: String,
    val channels: List<SosChannel> = emptyList(),
)
