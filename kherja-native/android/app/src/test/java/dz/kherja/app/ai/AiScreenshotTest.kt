package dz.kherja.app.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.LayoutDirection as ResDirection
import dz.kherja.app.data.ai.*
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.screens.passenger.ai.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.Test

internal class AiT(val me: String, val reply: String, val pickup: String, val dropoff: String, val whenL: String, val server: String, val conv: String, val routine: String)
internal val AI_EN = AiT("Book me a ride to the airport tomorrow at 8:30", "I prepared this ride. Please check it.", "Hydra, Algiers", "Houari Boumediene Airport", "2026-12-08 08:30",
    "Book a car from Hydra to Houari Boumediene Airport on 2026-12-08 at 08:30 for about 640 DA (estimate)?", "Airport tomorrow", "Work commute")
internal val AI_AR = AiT("احجز لي رحلة إلى المطار غدا على الساعة 8:30", "جهّزت هذه الرحلة. يرجى التحقق منها.", "حيدرة، الجزائر", "مطار هواري بومدين", "2026-12-08 08:30",
    "هل تريد حجز سيارة من حيدرة إلى مطار هواري بومدين يوم 2026-12-08 على الساعة 08:30 بحوالي 640 دج (تقدير)؟", "المطار غدا", "التنقل إلى العمل")
internal val AI_FR = AiT("Réserve-moi une course pour l'aéroport demain à 8h30", "J'ai préparé cette course. Merci de vérifier.", "Hydra, Alger", "Aéroport Houari Boumediene", "2026-12-08 08:30",
    "Réserver une voiture de Hydra à l'aéroport Houari Boumediene le 2026-12-08 à 08:30 pour environ 640 DA (estimation) ?", "Aéroport demain", "Trajet travail")

private fun pend(t: AiT, phase: PendingPhase = PendingPhase.PENDING) = PendingUi("p", phase, "scheduled_ride", Json.parseToJsonElement(
    """{"kind":"scheduled_ride","pickup":{"address_text":"${t.pickup}"},"dropoff":{"address_text":"${t.dropoff}"},"vehicle_type":"car","payment_method":"cash","when_local":"${t.whenL}","fare_estimate_dzd":640}""").jsonObject, t.server)
private fun msgs(t: AiT, phase: PendingPhase = PendingPhase.PENDING) = listOf(ChatMsg("1", true, t.me), ChatMsg("2", false, t.reply), ChatMsg("3", false, t.server, pending = pend(t, phase)))
private fun ride(t: AiT, status: String, assign: String, driver: Boolean = false) = ScheduledRide("r$status", status, AiPlace(t.pickup), AiPlace(t.dropoff), whenLocal = t.whenL, fareEstimateDzd = 640.0, assignment = assign,
    driver = if (driver) Json.parseToJsonElement("""{"name":"Yassine Benali","rating":4.8,"vehicle":{"make":"Renault","model":"Clio","plate_number":"16-123-45"}}""").jsonObject else null)
private fun routine(t: AiT, paused: Boolean = false) = Routine("rt", t.routine, if (paused) "paused" else "active", "weekly", listOf(1, 2, 3, 4, 5), null, "07:45", pickup = AiPlace(t.pickup), dropoff = AiPlace(t.dropoff), startDate = "2026-12-08",
    upcoming = listOf(RoutineOccurrence("2026-12-08", "generated"), RoutineOccurrence("2026-12-09", "skipped"), RoutineOccurrence("2026-12-10", "generated")))

internal abstract class AiShots(private val t: AiT, private val tag: String) {
    abstract val paparazzi: Paparazzi
    private val rtl get() = tag.startsWith("ar")
    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot("${tag}_$name") {
        CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) { BubuTheme { content() } }
    }
    private val a = AiChatActions()
    private fun ready(m: List<ChatMsg>, f: (AiChatState) -> AiChatState = { it }) = f(AiChatState(gate = Gate.READY, messages = m, conversationId = "c"))

    @Test fun chat() {
        snap("chat_confirm") { AiChatContent(ready(msgs(t)), false, a) }
        snap("chat_typing_error") { AiChatContent(ready(listOf(ChatMsg("1", true, t.me, SendState.SENDING))) { it.copy(sending = true, error = AiFailure.Upstream) }, false, a) }
        snap("chat_empty") { AiChatContent(ready(emptyList()), false, a) }
        snap("chat_offline_failed") { AiChatContent(ready(listOf(ChatMsg("1", true, t.me, SendState.FAILED))) { it.copy(error = AiFailure.Offline) }, true, a) }
    }
    @Test fun confirmStates() {
        snap("confirm_confirming") { AiChatContent(ready(msgs(t, PendingPhase.CONFIRMING)), false, a) }
        snap("confirm_done") { AiChatContent(ready(msgs(t, PendingPhase.CONFIRMED) + ChatMsg("4", false, t.reply)), false, a) }
        snap("confirm_expired") { AiChatContent(ready(msgs(t, PendingPhase.EXPIRED)), false, a) }
        snap("confirm_failed_offline") { AiChatContent(ready(msgs(t, PendingPhase.FAILED).map { m -> m.pending?.let { m.copy(pending = it.copy(failure = AiFailure.Offline)) } ?: m }), true, a) }
    }
    @Test fun voice() {
        snap("voice_listening") { AiChatContent(ready(msgs(t).take(2)) { it.copy(voiceMode = true, voice = VoiceState(VoicePhase.LISTENING, partial = t.me.take(18))) }, false, a) }
        snap("voice_review") { AiChatContent(ready(msgs(t).take(1)) { it.copy(voiceMode = true, voice = VoiceState(VoicePhase.REVIEW, live = true, review = t.me)) }, false, a) }
        snap("voice_speaking_perm") { AiChatContent(ready(msgs(t).take(2)) { it.copy(voiceMode = true, voice = VoiceState(VoicePhase.SPEAKING, live = true, problem = VoiceProblem.NO_PERMISSION)) }, false, a) }
    }
    @Test fun gates() {
        snap("gate_consent") { AiChatContent(AiChatState(gate = Gate.CONSENT, consentVersion = "v"), false, a) }
        snap("gate_unavailable") { AiChatContent(AiChatState(gate = Gate.UNAVAILABLE), false, a) }
        snap("gate_offline") { AiChatContent(AiChatState(gate = Gate.OFFLINE), true, a) }
        snap("history") { AiHistoryContent(AiChatState(gate = Gate.READY, history = listOf(AiConversation("1", title = t.conv, updatedAt = "2026-12-06T09:30:00Z"), AiConversation("2", updatedAt = "2026-12-05T18:02:00Z"))), false, {}, {}, {}, {}, {}, {}) }
    }
    @Test fun scheduled() {
        snap("scheduled_list") { ScheduledRidesContent(ScheduledState(false, listOf(ride(t, "scheduled", "none"), ride(t, "assigned", "assigned", true), ride(t, "no_driver", "none"))), false, null, {}, {}, {}, {}, { _, _, _ -> }) }
        snap("scheduled_empty") { ScheduledRidesContent(ScheduledState(false), true, null, {}, {}, {}, {}, { _, _, _ -> }) }
    }
    @Test fun routines() {
        snap("routines_list") { RoutinesContent(RoutinesState(false, listOf(routine(t), routine(t, true))), false, {}, {}, {}, {}, {}, {}, { _, _, _ -> }, {}, {}) }
        snap("routines_empty") { RoutinesContent(RoutinesState(false), false, {}, {}, {}, {}, {}, {}, { _, _, _ -> }, {}, {}) }
        snap("routine_form") { RoutineFormContent(false, RoutineDraft(t.routine, t.pickup, t.dropoff, weekdays = setOf(1, 2, 3, 4, 5), time = "07:45", startDate = "2026-12-08"), false, null, false, {}, {}, {}) }
    }
    @Test fun memory() {
        val prefs = AiPrefs(true, Json.parseToJsonElement("""{"home":{"address_text":"${t.pickup}"},"preferred_vehicle":"car","preferred_payment":"cash","proactive_notifications":true}""").jsonObject)
        snap("memory_on") { MemoryContent(MemoryState(false, prefs), false, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}) }
        snap("memory_off") { MemoryContent(MemoryState(false, AiPrefs(false)), false, {}, {}, {}, {}, { _, _ -> }, {}, {}, {}) }
    }
}

private val theme = "android:Theme.Material.Light.NoActionBar"
internal class AiShotsEn : AiShots(AI_EN, "en") { @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = theme) }
internal class AiShotsAr : AiShots(AI_AR, "ar") { @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = ResDirection.RTL), theme = theme) }
internal class AiShotsFr : AiShots(AI_FR, "fr") { @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "fr"), theme = theme) }
internal class AiShotsEnLarge : AiShots(AI_EN, "en_x13") { @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(fontScale = 1.3f), theme = theme) }
internal class AiShotsArLarge : AiShots(AI_AR, "ar_x13") { @get:Rule override val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(locale = "ar", layoutDirection = ResDirection.RTL, fontScale = 1.3f), theme = theme) }
