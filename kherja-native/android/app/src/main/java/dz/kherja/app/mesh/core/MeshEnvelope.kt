package dz.kherja.app.mesh.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Base64
import java.util.UUID

/**
 * BUBU_MESH_V1 envelope (design/CONTRACTS_V2.md §3). Pure Kotlin, JVM-testable.
 *
 * Wire format = JSON with the snake_case names below (identical on BLE GATT and in POST /mesh/sync).
 * Times are UTC epoch MILLISECONDS (Long).
 *
 * `origin_public_key_spki_b64` is an ADDITIVE optional field: offline peers have no key directory, so the origin's
 * public key travels with the envelope so that relays/drivers/passengers can check integrity offline. The server must
 * ignore it and verify with the key registered via POST /devices/keys (a mismatching key simply fails verification).
 *
 * v1 payload is NOT encrypted (contract: "TLS on sync + signature; minimal payload"); relays can read it.
 */
@Serializable
data class MeshEnvelope(
    @SerialName("protocol_version") val protocolVersion: Int = PROTOCOL_VERSION,
    @SerialName("message_id") val messageId: String,
    @SerialName("request_id") val requestId: String,
    @SerialName("origin_device_id") val originDeviceId: String,
    @SerialName("created_at_utc") val createdAtUtc: Long,
    @SerialName("expires_at_utc") val expiresAtUtc: Long,
    @SerialName("hop_count") val hopCount: Int = 0,
    @SerialName("max_hops") val maxHops: Int = MAX_HOPS_LIMIT,
    @SerialName("message_type") val messageType: MeshMessageType,
    /** base64 (standard, padded) of the UTF-8 JSON payload. */
    val payload: String,
    /** base64 DER ECDSA-P256/SHA-256 over [MeshCanonical.signingInput]. */
    val signature: String = "",
    @SerialName("origin_public_key_spki_b64") val originPublicKey: String? = null,
) {
    fun payloadJson(): String = String(Base64.getDecoder().decode(payload), Charsets.UTF_8)

    fun toJson(): String = MeshJson.encodeToString(serializer(), this)

    companion object {
        const val PROTOCOL_VERSION = 1
        const val MAX_HOPS_LIMIT = 5
        fun fromJson(json: String): MeshEnvelope = MeshJson.decodeFromString(serializer(), json)
        fun newMessageId(): String = UUID.randomUUID().toString()
        fun encodePayload(json: String): String = Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
    }
}

@Serializable
enum class MeshMessageType {
    RIDE_REQUEST, DELIVERY_REQUEST, DRIVER_ACK, BOOKING_CONFIRM, SOS_ALERT, CANCEL;

    val isRequest: Boolean get() = this == RIDE_REQUEST || this == DELIVERY_REQUEST
}

val MeshJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/**
 * Canonical signing input (UTF-8 bytes):
 *
 *   BUBU_MESH_V1|protocol_version|message_id|request_id|origin_device_id|created_at_utc|expires_at_utc|max_hops|message_type|payload
 *
 * `hop_count` is deliberately EXCLUDED: relays increment it, so including it would break the origin signature at the
 * first hop. Consequence (documented): a malicious relay can rewrite hop_count; dedup + expiry + rate limits bound the
 * damage. `signature` and `origin_public_key_spki_b64` are not signed either. Fields never contain '|': ids are checked
 * by [MeshValidator] and the payload is base64.
 */
object MeshCanonical {
    const val DOMAIN = "BUBU_MESH_V1"
    fun signingInput(e: MeshEnvelope): ByteArray = listOf(
        DOMAIN, e.protocolVersion.toString(), e.messageId, e.requestId, e.originDeviceId, e.createdAtUtc.toString(),
        e.expiresAtUtc.toString(), e.maxHops.toString(), e.messageType.name, e.payload,
    ).joinToString("|").toByteArray(Charsets.UTF_8)
}
