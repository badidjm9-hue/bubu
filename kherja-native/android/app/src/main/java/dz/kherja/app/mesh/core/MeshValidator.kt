package dz.kherja.app.mesh.core

/** Structural + time + signature checks applied to every envelope that enters this device (from BLE or locally). */
object MeshValidator {
    /** Longest lifetime an envelope may claim (expires - created). */
    const val MAX_LIFETIME_MS = 30 * 60_000L
    /** Tolerated device clock skew for created_at in the future. */
    const val MAX_CLOCK_SKEW_MS = 2 * 60_000L
    /** Base64 payload cap (keeps GATT transfers small; contract: "minimal payload"). */
    const val MAX_PAYLOAD_B64 = 2048
    private val ID = Regex("^[A-Za-z0-9_-]{1,64}$")

    sealed class Result {
        data object Ok : Result()
        data class Invalid(val reason: String) : Result()
        data object Expired : Result()
        data object BadSignature : Result()
    }

    fun validate(e: MeshEnvelope, now: Long): Result {
        if (e.protocolVersion != MeshEnvelope.PROTOCOL_VERSION) return Result.Invalid("protocol_version")
        if (!ID.matches(e.messageId)) return Result.Invalid("message_id")
        if (!ID.matches(e.requestId)) return Result.Invalid("request_id")
        if (!ID.matches(e.originDeviceId)) return Result.Invalid("origin_device_id")
        if (e.maxHops !in 1..MeshEnvelope.MAX_HOPS_LIMIT) return Result.Invalid("max_hops")
        if (e.hopCount < 0 || e.hopCount > e.maxHops) return Result.Invalid("hop_count")
        if (e.expiresAtUtc <= e.createdAtUtc) return Result.Invalid("expiry_order")
        if (e.expiresAtUtc - e.createdAtUtc > MAX_LIFETIME_MS) return Result.Invalid("lifetime")
        if (e.createdAtUtc > now + MAX_CLOCK_SKEW_MS) return Result.Invalid("created_in_future")
        if (e.payload.length > MAX_PAYLOAD_B64) return Result.Invalid("payload_size")
        if (now >= e.expiresAtUtc) return Result.Expired
        if (!MeshCrypto.verifyEnvelope(e)) return Result.BadSignature
        return Result.Ok
    }
}
