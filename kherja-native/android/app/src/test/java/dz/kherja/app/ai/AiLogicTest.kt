package dz.kherja.app.ai

import dz.kherja.app.data.ai.*
import dz.kherja.app.data.api.Capabilities
import dz.kherja.app.ui.screens.passenger.ai.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class PendingMachineTest {
    private val p = PendingUi("a1", text = "Book?")
    @Test fun happyConfirm() {
        var s = PendingMachine.reduce(p, PendingEvent.ConfirmTapped); assertEquals(PendingPhase.CONFIRMING, s.phase)
        s = PendingMachine.reduce(s, PendingEvent.ConfirmOk); assertEquals(PendingPhase.CONFIRMED, s.phase)
        // a confirmed card can never be confirmed or cancelled again from the client
        assertEquals(PendingPhase.CONFIRMED, PendingMachine.reduce(s, PendingEvent.ConfirmTapped).phase)
        assertEquals(PendingPhase.CONFIRMED, PendingMachine.reduce(s, PendingEvent.CancelTapped).phase)
    }
    @Test fun neverConfirmedWithoutTapOrServerOk() {
        assertEquals(PendingPhase.PENDING, PendingMachine.reduce(p, PendingEvent.ConfirmOk).phase)
        assertEquals(PendingPhase.PENDING, PendingMachine.reduce(p, PendingEvent.CancelOk).phase)
    }
    @Test fun offlineFailureIsRetryableAndNotConfirmed() {
        var s = PendingMachine.reduce(p, PendingEvent.ConfirmTapped)
        s = PendingMachine.reduce(s, PendingEvent.Failed(AiFailure.Offline))
        assertEquals(PendingPhase.FAILED, s.phase); assertTrue(s.actionable)
        assertEquals(PendingPhase.CONFIRMING, PendingMachine.reduce(s, PendingEvent.ConfirmTapped).phase)
    }
    @Test fun expiredAndCancelledFromServer() {
        val c = PendingMachine.reduce(p, PendingEvent.ConfirmTapped)
        assertEquals(PendingPhase.EXPIRED, PendingMachine.reduce(c, PendingEvent.Failed(AiFailure.ActionExpired)).phase)
        assertEquals(PendingPhase.CANCELLED, PendingMachine.reduce(c, PendingEvent.Failed(AiFailure.ActionCancelled)).phase)
        assertFalse(PendingMachine.reduce(c, PendingEvent.Failed(AiFailure.ActionExpired)).actionable)
    }
    @Test fun tickExpires() {
        val s = p.copy(expiresAtMs = 1000)
        assertEquals(PendingPhase.PENDING, PendingMachine.reduce(s, PendingEvent.Tick(999)).phase)
        assertEquals(PendingPhase.EXPIRED, PendingMachine.reduce(s, PendingEvent.Tick(1000)).phase)
        // a card already confirming is not expired by the clock (the server decides)
        assertEquals(PendingPhase.CONFIRMING, PendingMachine.reduce(PendingMachine.reduce(s, PendingEvent.ConfirmTapped), PendingEvent.Tick(5000)).phase)
    }
    @Test fun fromDtoKeepsServerTextVerbatim() {
        val dto = PendingActionDto("x", "schedule_ride", "pending", "2026-12-07T08:10:00.000Z", Json.parseToJsonElement("""{"kind":"scheduled_ride","text":"  Book Hydra -> Airport tomorrow 08:30 for ~640 DA ?"}""").jsonObject)
        val u = PendingMachine.from(dto, 0L) { AiChatViewModel.parseIso(it) }
        assertEquals("  Book Hydra -> Airport tomorrow 08:30 for ~640 DA ?", u.text); assertEquals("scheduled_ride", u.kind); assertEquals(PendingPhase.PENDING, u.phase)
        assertEquals(PendingPhase.EXPIRED, PendingMachine.from(dto, Long.MAX_VALUE) { AiChatViewModel.parseIso(it) }.phase)
    }
}

class VoiceMachineTest {
    private fun run(vararg e: VoiceEvent, from: VoiceState = VoiceState()) = e.fold(from) { s, ev -> VoiceMachine.reduce(s, ev) }
    @Test fun pushToTalkFlow() {
        var s = run(VoiceEvent.StartListening, VoiceEvent.Partial("hel"))
        assertEquals(VoicePhase.LISTENING, s.phase); assertEquals("hel", s.partial)
        s = run(VoiceEvent.Final(" hello bubu "), from = s); assertEquals(VoicePhase.REVIEW, s.phase); assertEquals("hello bubu", s.review)
        s = run(VoiceEvent.EditReview("hello bubu to Hydra"), VoiceEvent.Send, from = s); assertEquals(VoicePhase.SENDING, s.phase)
        s = run(VoiceEvent.ReplyReady, from = s); assertEquals(VoicePhase.SPEAKING, s.phase)
        s = run(VoiceEvent.SpokenDone, from = s); assertEquals(VoicePhase.IDLE, s.phase) // not live: stops
    }
    @Test fun cannotSendWithoutReviewOrEmpty() {
        assertEquals(VoicePhase.IDLE, run(VoiceEvent.Send).phase)
        assertEquals(VoicePhase.REVIEW, run(VoiceEvent.StartListening, VoiceEvent.Final("x"), VoiceEvent.EditReview("  "), VoiceEvent.Send).phase)
    }
    @Test fun liveLoopAndBargeIn() {
        var s = run(VoiceEvent.SetLive(true), VoiceEvent.StartListening, VoiceEvent.Final("go"), VoiceEvent.Send, VoiceEvent.ReplyReady)
        assertEquals(VoicePhase.SPEAKING, s.phase)
        assertEquals(VoicePhase.LISTENING, run(VoiceEvent.SpokenDone, from = s).phase) // loop continues
        s = run(VoiceEvent.BargeIn, from = s); assertEquals(VoicePhase.LISTENING, s.phase)
        // barge-in only exists in live mode
        assertEquals(VoicePhase.SPEAKING, run(VoiceEvent.BargeIn, from = run(VoiceEvent.StartListening, VoiceEvent.Final("go"), VoiceEvent.Send, VoiceEvent.ReplyReady)).phase)
    }
    @Test fun stopSpeakingAndProblems() {
        val sp = run(VoiceEvent.StartListening, VoiceEvent.Final("go"), VoiceEvent.Send, VoiceEvent.ReplyReady)
        assertEquals(VoicePhase.IDLE, run(VoiceEvent.StopSpeaking, from = sp).phase)
        val live = run(VoiceEvent.SetLive(true), VoiceEvent.StartListening)
        val denied = run(VoiceEvent.Problem(VoiceProblem.NO_PERMISSION), from = live)
        assertEquals(VoicePhase.IDLE, denied.phase); assertFalse(denied.live); assertEquals(VoiceProblem.NO_PERMISSION, denied.problem)
        assertTrue(run(VoiceEvent.Problem(VoiceProblem.NO_SPEECH), from = live).live) // silence keeps live mode
        assertEquals(VoiceProblem.NO_SPEECH, run(VoiceEvent.StartListening, VoiceEvent.Final("   ")).problem)
        assertEquals(VoicePhase.IDLE, run(VoiceEvent.SendFailed, from = run(VoiceEvent.StartListening, VoiceEvent.Final("a"), VoiceEvent.Send)).phase)
        assertEquals(VoiceState(), run(VoiceEvent.Stop, from = live))
    }
    @Test fun bargeInNeedsRealSpeech() { assertFalse(VoiceMachine.isRealSpeech("uh")); assertTrue(VoiceMachine.isRealSpeech("stop please")); assertTrue(VoiceMachine.isRealSpeech("annuler")) }
}

class LocaleAndMappingTest {
    @Test fun speechTags() {
        assertEquals("ar-DZ", AiLocale.speechTags("ar").first()); assertEquals("fr-DZ", AiLocale.speechTags("fr").first()); assertEquals("en-US", AiLocale.speechTags("en").first())
        assertEquals("en-US", AiLocale.speechTags("de").first()); assertEquals("ar-DZ", AiLocale.speechTags("AR").first())
        assertEquals("ar", AiLocale.apiLang("ar-DZ")); assertEquals("fr", AiLocale.apiLang("fr")); assertEquals("en", AiLocale.apiLang("it"))
    }
    @Test fun httpErrors() {
        assertEquals(AiFailure.NotConfigured, AiErrors.fromHttp(503, """{"code":"AI_NOT_CONFIGURED","message":"x"}"""))
        assertEquals(AiFailure.ConsentRequired, AiErrors.fromHttp(403, """{"error":{"code":"AI_CONSENT_REQUIRED"}}"""))
        assertEquals(AiFailure.ConsentMismatch, AiErrors.fromHttp(409, """{"code":"CONSENT_VERSION_MISMATCH"}"""))
        assertEquals(AiFailure.ActionExpired, AiErrors.fromHttp(409, """{"code":"PENDING_ACTION_EXPIRED"}"""))
        assertEquals(AiFailure.DailyCap, AiErrors.fromHttp(429, """{"code":"AI_DAILY_CAP"}"""))
        assertEquals(AiFailure.RateLimited(17), AiErrors.fromHttp(429, """{"code":"RATE_LIMITED","details":{"retry_after_seconds":17}}"""))
        assertEquals(AiFailure.RateLimited(9), AiErrors.fromHttp(429, "{}", 9))
        assertEquals(AiFailure.Upstream, AiErrors.fromHttp(502, """{"code":"AI_UPSTREAM_ERROR"}"""))
        assertEquals(AiFailure.NotConfigured, AiErrors.fromHttp(503, null))
        assertEquals(AiFailure.Server(409, "SCHEDULE_IN_PAST", "too soon"), AiErrors.fromHttp(409, """{"code":"SCHEDULE_IN_PAST","message":"too soon"}"""))
        assertEquals(AiFailure.Offline, AiErrors.map(java.net.UnknownHostException()))
    }
    @Test fun capabilityIsStrict() {
        fun caps(j: String) = Capabilities(Json.parseToJsonElement(j).jsonObject)
        assertFalse(Capabilities().isEnabled("bubu_ai")); assertFalse(caps("""{"features":{"bubu_ai":false}}""").isEnabled("bubu_ai"))
        assertTrue(caps("""{"features":{"bubu_ai":true}}""").isEnabled("bubu_ai"))
        assertFalse(dz.kherja.app.ui.screens.passenger.glass.PassengerFeatures(Capabilities()).assistant)
        assertTrue(dz.kherja.app.ui.screens.passenger.glass.PassengerFeatures(caps("""{"features":{"bubu_ai":true}}""")).assistant)
    }
    @Test fun stagesComeFromServerFields() {
        assertEquals(RideStage.SEARCHING, rideStage("scheduled", "none")); assertEquals(RideStage.SEARCHING, rideStage("scheduled", "proposed"))
        assertEquals(RideStage.ASSIGNED, rideStage("assigned", "assigned")); assertEquals(RideStage.NO_DRIVER, rideStage("no_driver", "none"))
        assertTrue(rideEditable(RideStage.ASSIGNED)); assertFalse(rideEditable(RideStage.ACTIVE)); assertFalse(rideEditable(RideStage.CANCELLED))
    }
    @Test fun notificationTargets() {
        val d = Json.parseToJsonElement("""{"scheduled_ride_id":"s1","routine_id":"r1"}""").jsonObject
        assertEquals(NotifTarget.Ride("s1"), notifTarget("SCHEDULED_DRIVER_ASSIGNED", d)); assertEquals(NotifTarget.RoutineT("r1"), notifTarget("routine_generated", d))
        assertEquals(NotifTarget.None, notifTarget("PAYMENT", d)); assertEquals(NotifTarget.Ride(null), notifTarget("ai_booking_confirmed", null))
        assertEquals("scheduled_rides?focus=s1", aiNotificationRoute("scheduled_ride_reminder", d)); assertEquals("routines", aiNotificationRoute("routine_generated", null))
    }
    @Test fun routineDraftJson() {
        val d = RoutineDraft("Work", "Hydra", "Grande Poste", frequency = "weekly", weekdays = setOf(3, 1), time = "08:15", startDate = "2026-12-08")
        assertTrue(d.isValid)
        val j = d.toJson(true)
        assertEquals(JsonArray(listOf(JsonPrimitive(1), JsonPrimitive(3))), j["weekdays"]); assertEquals("2026-12-08", (j["start_date"] as JsonPrimitive).content)
        assertFalse(j.containsKey("end_date")); assertFalse(j.containsKey("fare")); assertFalse(j.containsKey("price")) // never a price
        assertFalse(d.toJson(false).containsKey("start_date"))
        assertFalse(d.copy(weekdays = emptySet()).isValid); assertFalse(d.copy(time = "8h").isValid); assertFalse(d.copy(frequency = "monthly", dayOfMonth = null).isValid)
        assertFalse(d.copy(endDate = "2026-12-01").isValid)
    }
    @Test fun decodesTolerantlyAndDriverBrief() {
        val r = dz.kherja.app.data.api.ApiClient.json.decodeFromString<ScheduledRide>("""{"id":"1","status":"assigned","pickup":{"address_text":"A"},"dropoff":{"address_text":"B"},"scheduled_at":"2026-12-08T07:30:00.000Z","when_local":"2026-12-08 08:30","fare_estimate_dzd":640,"fare_is_estimate":true,"assignment":"assigned","driver":{"id":"d","name":"Yassine","rating":4.8,"vehicle":{"make":"Renault","model":"Clio","plate_number":"123"}},"unknown":1}""")
        assertEquals("Yassine", r.driverBrief()?.name); assertEquals("Renault Clio 123", r.driverBrief()?.vehicle); assertEquals(640.0, r.fareEstimateDzd!!, 0.0)
        assertEquals("2026-12-08" to "08:30", splitWhenLocal(r.whenLocal))
        assertNull(dz.kherja.app.data.api.ApiClient.json.decodeFromString<ScheduledRide>("""{"id":"2"}""").driverBrief())
        val n = dz.kherja.app.data.api.ApiClient.json.decodeFromString<dz.kherja.app.data.model.AppNotification>("""{"id":"n","type":"scheduled_driver_assigned","title":"t","body":"b","data":{"scheduled_ride_id":"s"}}""")
        assertEquals(dz.kherja.app.data.model.NotificationType.SCHEDULED_DRIVER_ASSIGNED, n.type)
    }
    @Test fun prefsView() {
        val p = Json.parseToJsonElement("""{"memory_enabled":true,"data":{"home":{"address_text":"Hydra"},"preferred_vehicle":"car","proactive_notifications":false,"usual_destinations":[{"label":"Gym","address_text":"x"}],"quiet_hours":{"start":"23:00","end":"06:00"}},"allowed_keys":[]}""")
        val prefs = dz.kherja.app.data.api.ApiClient.json.decodeFromJsonElement(AiPrefs.serializer(), p)
        assertEquals("Hydra", PrefsView.place(prefs, "home")); assertEquals(false, PrefsView.bool(prefs, "proactive_notifications")); assertEquals(listOf("Gym"), PrefsView.destinations(prefs))
        assertEquals("23:00" to "06:00", PrefsView.quiet(prefs)); assertEquals(listOf("home", "preferred_vehicle", "usual_destinations"), PrefsView.memoryKeys(prefs).sorted())
    }
}
