package dz.kherja.app.data.ai

import dz.kherja.app.data.api.ApiService
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

/**
 * Thin port over the AI + scheduling endpoints. No caching and no queue: a chat turn or a booking change exists only as a live
 * server response (offline => the caller gets [AiFailure.Offline] and shows "needs internet"). Declared open for view-model tests.
 */
open class AiRepository(private val api: ApiService) {
    open suspend fun status() = aiCall { api.aiStatus() }
    open suspend fun consent() = aiCall { api.aiConsent() }
    open suspend fun giveConsent(version: String) = aiCall { api.aiGiveConsent(buildJsonObject { put("version", version) }) }
    open suspend fun withdrawConsent() = aiCall { api.aiWithdrawConsent() }
    open suspend fun newConversation(lang: String) = aiCall { api.aiCreateConversation(buildJsonObject { put("lang", lang) }) }
    open suspend fun conversations() = aiCall { api.aiConversations().data }
    open suspend fun conversation(id: String) = aiCall { api.aiConversation(id) }
    open suspend fun deleteConversation(id: String) = aiCall { api.aiDeleteConversation(id); Unit }
    open suspend fun deleteAllConversations() = aiCall { api.aiDeleteAllConversations(); Unit }
    /** [clientMessageId] makes a retry replay-safe (the server returns the stored reply, no second model call). */
    open suspend fun send(conversationId: String, text: String, lang: String, clientMessageId: String = UUID.randomUUID().toString()) =
        aiCall { api.aiSend(conversationId, buildJsonObject { put("text", text); put("lang", lang); put("client_message_id", clientMessageId) }) }
    open suspend fun confirm(actionId: String) = aiCall { api.aiConfirm(actionId) }
    open suspend fun cancelAction(actionId: String) = aiCall { api.aiCancelAction(actionId) }

    open suspend fun prefs() = aiCall { api.aiPrefs() }
    open suspend fun setPref(key: String, value: JsonElement) = aiCall { api.aiSetPref(key, buildJsonObject { put("value", value) }); Unit }
    open suspend fun deletePref(key: String) = aiCall { api.aiDeletePref(key); Unit }
    open suspend fun deleteAllPrefs() = aiCall { api.aiDeleteAllPrefs(); Unit }

    open suspend fun scheduledRides() = aiCall { api.scheduledRides().data }
    open suspend fun scheduledRide(id: String) = aiCall { api.scheduledRide(id) }
    /** [localDate] "YYYY-MM-DD", [localTime] "HH:MM" (server tz, Africa/Algiers by default). */
    open suspend fun rescheduleRide(id: String, localDate: String, localTime: String) =
        aiCall { api.scheduledRidePatch(id, buildJsonObject { put("local", buildJsonObject { put("date", localDate); put("time", localTime) }) }) }
    open suspend fun cancelRide(id: String) = aiCall { api.scheduledRideCancel(id, UUID.randomUUID().toString(), buildJsonObject { put("reason", "changed_plans") }) }

    open suspend fun routines() = aiCall { api.routines().data }
    open suspend fun routine(id: String) = aiCall { api.routine(id) }
    open suspend fun createRoutine(draft: RoutineDraft) = aiCall { api.routineCreate(UUID.randomUUID().toString(), draft.toJson(includeStart = true)) }
    open suspend fun editRoutine(id: String, draft: RoutineDraft) = aiCall { api.routinePatch(id, draft.toJson(includeStart = false)) }
    open suspend fun pauseRoutine(id: String) = aiCall { api.routinePause(id) }
    open suspend fun resumeRoutine(id: String) = aiCall { api.routineResume(id) }
    open suspend fun deleteRoutine(id: String) = aiCall { api.routineDelete(id); Unit }
    open suspend fun skipRoutineDay(id: String, date: String, skip: Boolean) = aiCall { api.routineSkip(id, buildJsonObject { put("date", date); put("skip", skip) }) }
}

/** Simple-form routine. Prices are never part of it (server estimate only). Pure JSON builder: unit-tested. */
data class RoutineDraft(
    val name: String, val pickup: String, val dropoff: String, val vehicleType: String = "car", val paymentMethod: String = "cash",
    val frequency: String = "weekly", val weekdays: Set<Int> = emptySet(), val dayOfMonth: Int? = null, val time: String = "08:00",
    val startDate: String = "", val endDate: String? = null,
) {
    fun toJson(includeStart: Boolean): JsonObject = buildJsonObject {
        if (name.isNotBlank()) put("name", name.trim())
        put("pickup", buildJsonObject { put("address_text", pickup.trim()) })
        put("dropoff", buildJsonObject { put("address_text", dropoff.trim()) })
        put("vehicle_type", vehicleType); put("payment_method", paymentMethod); put("frequency", frequency)
        if (frequency == "weekly") put("weekdays", JsonArray(weekdays.sorted().map { JsonPrimitive(it) }))
        if (frequency == "monthly" && dayOfMonth != null) put("day_of_month", dayOfMonth)
        put("time", time)
        if (includeStart) put("start_date", startDate)
        if (endDate != null) put("end_date", endDate)
    }

    /** Client-side completeness check; the server validates for real. */
    val isValid: Boolean get() = pickup.trim().length >= 2 && dropoff.trim().length >= 2 && Regex("\\d{2}:\\d{2}").matches(time) &&
        (includeStartOk) && (frequency != "weekly" || weekdays.isNotEmpty()) && (frequency != "monthly" || dayOfMonth in 1..31) &&
        (endDate == null || startDate.isEmpty() || endDate >= startDate)
    private val includeStartOk get() = startDate.isEmpty() || Regex("\\d{4}-\\d{2}-\\d{2}").matches(startDate)
}
