package dz.kherja.app.ui.screens.passenger.ai

import dz.kherja.app.data.ai.AiFailure
import dz.kherja.app.data.ai.PendingActionDto
import dz.kherja.app.data.ai.str
import kotlinx.serialization.json.JsonObject

// ---------------------------------------------------------------------------------------------------------------------
// Pending-action state machine. A booking exists ONLY after the server answered CONFIRMED to POST /confirm.
// ---------------------------------------------------------------------------------------------------------------------
enum class PendingPhase { PENDING, CONFIRMING, CONFIRMED, CANCELLING, CANCELLED, EXPIRED, FAILED }

data class PendingUi(
    val id: String, val phase: PendingPhase = PendingPhase.PENDING, val kind: String = "", val summary: JsonObject? = null,
    /** Server-built confirmation sentence, shown verbatim. May be empty for a card rebuilt from history (the message text is used then). */
    val text: String = "", val expiresAtMs: Long? = null, val failure: AiFailure? = null,
) {
    val busy get() = phase == PendingPhase.CONFIRMING || phase == PendingPhase.CANCELLING
    val actionable get() = phase == PendingPhase.PENDING || phase == PendingPhase.FAILED
}

sealed interface PendingEvent {
    data object ConfirmTapped : PendingEvent
    data object CancelTapped : PendingEvent
    data object ConfirmOk : PendingEvent
    data object CancelOk : PendingEvent
    data class Failed(val failure: AiFailure) : PendingEvent
    data class Tick(val nowMs: Long) : PendingEvent
}

object PendingMachine {
    fun from(d: PendingActionDto, nowMs: Long, parseIso: (String?) -> Long?): PendingUi =
        PendingUi(d.id, kind = (d.summary.strOf("kind")) ?: d.function, summary = d.summary, text = d.summary.strOf("text").orEmpty(), expiresAtMs = parseIso(d.expiresAt))
            .let { if (it.expiresAtMs != null && it.expiresAtMs <= nowMs) it.copy(phase = PendingPhase.EXPIRED) else it }

    fun reduce(s: PendingUi, e: PendingEvent): PendingUi = when (e) {
        PendingEvent.ConfirmTapped -> if (s.actionable) s.copy(phase = PendingPhase.CONFIRMING, failure = null) else s
        PendingEvent.CancelTapped -> if (s.actionable) s.copy(phase = PendingPhase.CANCELLING, failure = null) else s
        PendingEvent.ConfirmOk -> if (s.phase == PendingPhase.CONFIRMING) s.copy(phase = PendingPhase.CONFIRMED) else s
        PendingEvent.CancelOk -> if (s.phase == PendingPhase.CANCELLING) s.copy(phase = PendingPhase.CANCELLED) else s
        is PendingEvent.Failed -> if (!s.busy) s else when (e.failure) {
            AiFailure.ActionExpired -> s.copy(phase = PendingPhase.EXPIRED, failure = e.failure)
            AiFailure.ActionCancelled -> s.copy(phase = PendingPhase.CANCELLED, failure = e.failure)
            // offline / 5xx: nothing is claimed; the user may retry (server confirm is idempotent)
            else -> s.copy(phase = PendingPhase.FAILED, failure = e.failure)
        }
        is PendingEvent.Tick -> if (s.actionable && s.expiresAtMs != null && s.expiresAtMs <= e.nowMs) s.copy(phase = PendingPhase.EXPIRED) else s
    }
    private fun JsonObject?.strOf(k: String) = this.str(k)
}

// ---------------------------------------------------------------------------------------------------------------------
// Voice state machine (pure). Android SpeechRecognizer/TextToSpeech are driven by VoiceController; this decides what happens.
// ---------------------------------------------------------------------------------------------------------------------
enum class VoicePhase { IDLE, LISTENING, REVIEW, SENDING, SPEAKING }
enum class VoiceProblem { NONE, NO_PERMISSION, NO_RECOGNIZER, OFFLINE, NO_SPEECH, ERROR, NO_TTS }

data class VoiceState(
    val phase: VoicePhase = VoicePhase.IDLE, val live: Boolean = false, val partial: String = "", val review: String = "",
    val problem: VoiceProblem = VoiceProblem.NONE,
)

sealed interface VoiceEvent {
    data object StartListening : VoiceEvent
    data class Partial(val text: String) : VoiceEvent
    data class Final(val text: String) : VoiceEvent
    data class Problem(val p: VoiceProblem) : VoiceEvent
    data class EditReview(val text: String) : VoiceEvent
    data object Send : VoiceEvent              // user taps Send, or the live auto-send timer fires
    data object DiscardReview : VoiceEvent
    data object ReplyReady : VoiceEvent         // assistant text arrived (voice turn)
    data object SendFailed : VoiceEvent
    data object SpokenDone : VoiceEvent
    data object StopSpeaking : VoiceEvent
    data object BargeIn : VoiceEvent            // user speech while TTS is speaking
    data class SetLive(val on: Boolean) : VoiceEvent
    data object Stop : VoiceEvent               // leave voice mode / cancel everything
}

object VoiceMachine {
    fun reduce(s: VoiceState, e: VoiceEvent): VoiceState = when (e) {
        VoiceEvent.StartListening -> if (s.phase == VoicePhase.SENDING) s else s.copy(phase = VoicePhase.LISTENING, partial = "", review = "", problem = VoiceProblem.NONE)
        is VoiceEvent.Partial -> if (s.phase == VoicePhase.LISTENING) s.copy(partial = e.text) else s
        is VoiceEvent.Final -> when {
            s.phase != VoicePhase.LISTENING -> s
            e.text.isBlank() -> s.copy(phase = VoicePhase.IDLE, problem = VoiceProblem.NO_SPEECH, partial = "")
            else -> s.copy(phase = VoicePhase.REVIEW, review = e.text.trim(), partial = "")
        }
        is VoiceEvent.Problem -> s.copy(phase = VoicePhase.IDLE, problem = e.p, partial = "", live = if (e.p == VoiceProblem.NO_SPEECH) s.live else false)
        is VoiceEvent.EditReview -> if (s.phase == VoicePhase.REVIEW) s.copy(review = e.text) else s
        VoiceEvent.Send -> if (s.phase == VoicePhase.REVIEW && s.review.isNotBlank()) s.copy(phase = VoicePhase.SENDING) else s
        VoiceEvent.DiscardReview -> if (s.phase == VoicePhase.REVIEW) s.copy(phase = VoicePhase.IDLE, review = "") else s
        VoiceEvent.ReplyReady -> if (s.phase == VoicePhase.SENDING) s.copy(phase = VoicePhase.SPEAKING, review = "") else s
        VoiceEvent.SendFailed -> if (s.phase == VoicePhase.SENDING) s.copy(phase = VoicePhase.IDLE, live = false) else s
        VoiceEvent.SpokenDone -> if (s.phase == VoicePhase.SPEAKING) (if (s.live) s.copy(phase = VoicePhase.LISTENING, partial = "") else s.copy(phase = VoicePhase.IDLE)) else s
        VoiceEvent.StopSpeaking -> if (s.phase == VoicePhase.SPEAKING) s.copy(phase = VoicePhase.IDLE) else s
        VoiceEvent.BargeIn -> if (s.phase == VoicePhase.SPEAKING && s.live) s.copy(phase = VoicePhase.LISTENING, partial = "") else s
        is VoiceEvent.SetLive -> s.copy(live = e.on)
        VoiceEvent.Stop -> VoiceState()
    }
    /** A partial result of at least two words (or 6 chars) counts as real barge-in, not speaker echo of one syllable. */
    fun isRealSpeech(partial: String) = partial.trim().let { it.length >= 6 || it.split(Regex("\\s+")).size >= 2 }
}

/** App language -> recogniser / TTS locale tags (tried in order). Pure: unit-tested. */
object AiLocale {
    fun speechTags(lang: String): List<String> = when (lang.lowercase().take(2)) {
        "ar" -> listOf("ar-DZ", "ar")
        "fr" -> listOf("fr-DZ", "fr-FR", "fr")
        else -> listOf("en-US", "en")
    }
    /** Language value sent to the backend (`ar|dz|fr|en`); the app has no Darija locale. */
    fun apiLang(lang: String): String = when (lang.lowercase().take(2)) { "ar" -> "ar"; "fr" -> "fr"; else -> "en" }
}

/** "Algiers" wire time `2026-12-08 08:30` stays as the server wrote it; this only splits it for the form. */
fun splitWhenLocal(w: String): Pair<String, String>? = w.trim().split(" ").takeIf { it.size == 2 && it[0].length == 10 && it[1].length >= 4 }?.let { it[0] to it[1].take(5) }

/** Booking states shown strictly from server fields (never inferred client-side). */
enum class RideStage { SEARCHING, ASSIGNED, ACTIVE, COMPLETED, CANCELLED, NO_DRIVER, PROPOSED }
fun rideStage(status: String, assignment: String): RideStage = when (status) {
    "assigned" -> RideStage.ASSIGNED
    "active", "activating" -> RideStage.ACTIVE
    "completed" -> RideStage.COMPLETED
    "cancelled" -> RideStage.CANCELLED
    "no_driver" -> RideStage.NO_DRIVER
    else -> if (assignment == "assigned") RideStage.ASSIGNED else RideStage.SEARCHING
}
fun rideEditable(stage: RideStage) = stage == RideStage.SEARCHING || stage == RideStage.ASSIGNED

/** Where a notification tap goes. [id] may be null (cached list without data). */
sealed interface NotifTarget { data class Ride(val id: String?) : NotifTarget; data class RoutineT(val id: String?) : NotifTarget; data object None : NotifTarget }
fun notifTarget(type: String, data: JsonObject?): NotifTarget {
    val ride = data.str("scheduled_ride_id")
    val routine = data.str("routine_id")
    return when (type.lowercase()) {
        "routine_generated" -> NotifTarget.RoutineT(routine)
        "ai_booking_confirmed", "scheduled_ride_reminder", "scheduled_driver_assigned", "scheduled_driver_lost", "scheduled_no_replacement", "scheduled_searching", "scheduled_no_driver" -> NotifTarget.Ride(ride)
        else -> NotifTarget.None
    }
}
