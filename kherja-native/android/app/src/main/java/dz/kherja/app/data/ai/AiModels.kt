package dz.kherja.app.data.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** BUBU AI wire models (design/AI_CONTRACT_V1.md). Every field has a default: the app never crashes on a missing/extra key. */
@Serializable data class AiStatus(val configured: Boolean = false, @SerialName("consent_accepted") val consentAccepted: Boolean = false, @SerialName("memory_enabled") val memoryEnabled: Boolean = false)
@Serializable data class AiConsent(@SerialName("required_version") val requiredVersion: String = "", val accepted: Boolean = false, @SerialName("accepted_at") val acceptedAt: String? = null)
@Serializable data class AiConversation(val id: String, val lang: String? = null, val title: String? = null, @SerialName("created_at") val createdAt: String = "", @SerialName("updated_at") val updatedAt: String = "")
@Serializable data class AiConversationList(val data: List<AiConversation> = emptyList())
@Serializable data class AiMessage(
    val id: String = "", val role: String = "assistant", val content: String = "",
    @SerialName("pending_action_id") val pendingActionId: String? = null, @SerialName("created_at") val createdAt: String = "",
)
@Serializable data class AiConversationDetail(val id: String, val messages: List<AiMessage> = emptyList())

/** `summary` is the server-built object; `summary.text` is the confirmation sentence that is shown verbatim. */
@Serializable data class PendingActionDto(val id: String, val function: String = "", val status: String = "pending", @SerialName("expires_at") val expiresAt: String? = null, val summary: JsonObject? = null)
@Serializable data class AiSendResponse(
    @SerialName("assistant_message") val assistantMessage: AiMessage = AiMessage(),
    @SerialName("pending_action") val pendingAction: PendingActionDto? = null,
    val data: JsonObject? = null,
)
@Serializable data class PendingStatusDto(val id: String = "", val status: String = "")
@Serializable data class AiActionResponse(
    @SerialName("pending_action") val pendingAction: PendingStatusDto = PendingStatusDto(),
    val result: JsonObject? = null,
    @SerialName("assistant_message") val assistantMessage: AiMessage? = null,
)

@Serializable data class AiPrefs(@SerialName("memory_enabled") val memoryEnabled: Boolean = false, val data: JsonObject = JsonObject(emptyMap()), @SerialName("allowed_keys") val allowedKeys: List<String> = emptyList())

@Serializable data class AiPlace(@SerialName("address_text") val addressText: String = "", val latitude: Double? = null, val longitude: Double? = null)
@Serializable data class ScheduledRide(
    val id: String, val status: String = "scheduled", val pickup: AiPlace = AiPlace(), val dropoff: AiPlace = AiPlace(),
    @SerialName("vehicle_type") val vehicleType: String = "car", @SerialName("payment_method") val paymentMethod: String = "cash",
    @SerialName("scheduled_at") val scheduledAt: String = "", @SerialName("when_local") val whenLocal: String = "", val tz: String? = null,
    @SerialName("fare_estimate_dzd") val fareEstimateDzd: Double? = null, val driver: JsonObject? = null, val assignment: String = "none",
    @SerialName("routine_id") val routineId: String? = null, @SerialName("ride_id") val rideId: String? = null,
    @SerialName("cancel_reason") val cancelReason: String? = null,
)
@Serializable data class ScheduledRideList(val data: List<ScheduledRide> = emptyList())
@Serializable data class RoutineOccurrence(@SerialName("occurrence_date") val date: String = "", val status: String = "", @SerialName("scheduled_ride_id") val scheduledRideId: String? = null)
@Serializable data class Routine(
    val id: String, val name: String? = null, val status: String = "active", val frequency: String = "daily", val weekdays: List<Int>? = null,
    @SerialName("day_of_month") val dayOfMonth: Int? = null, val time: String = "", val tz: String? = null, val pickup: AiPlace = AiPlace(), val dropoff: AiPlace = AiPlace(),
    @SerialName("vehicle_type") val vehicleType: String = "car", @SerialName("payment_method") val paymentMethod: String = "cash",
    @SerialName("start_date") val startDate: String = "", @SerialName("end_date") val endDate: String? = null,
    val exceptions: List<String> = emptyList(), val upcoming: List<RoutineOccurrence> = emptyList(),
)
@Serializable data class RoutineList(val data: List<Routine> = emptyList())

/** Driver display fields out of the tolerant `driver` object (name, rating, vehicle). */
data class DriverBrief(val name: String, val rating: Double?, val vehicle: String?)
fun ScheduledRide.driverBrief(): DriverBrief? {
    val d = driver ?: return null
    fun s(o: JsonObject?, k: String) = (o?.get(k) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    val name = s(d, "name") ?: s(d, "full_name") ?: return null
    val v = d["vehicle"]
    val vehicle = when (v) {
        is JsonPrimitive -> v.contentOrNull
        is JsonObject -> listOfNotNull(s(v, "make"), s(v, "model"), s(v, "color"), s(v, "plate_number") ?: s(v, "plate")).joinToString(" ").ifBlank { null }
        else -> null
    }
    return DriverBrief(name, (d["rating"] as? JsonPrimitive)?.doubleOrNull, vehicle)
}

/** Read a string at [key] from a server `summary` / `result` object, or null. */
fun JsonObject?.str(key: String): String? = ((this?.get(key)) as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
fun JsonObject?.num(key: String): Double? = ((this?.get(key)) as? JsonPrimitive)?.doubleOrNull
fun JsonObject?.place(key: String): String? = (this?.get(key) as? JsonObject).str("address_text")
