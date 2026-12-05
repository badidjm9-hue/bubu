package dz.kherja.app

import dz.kherja.app.data.api.Capabilities
import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.local.StoredPinConfirmation
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.*
import dz.kherja.app.data.sync.offlineBackoffDelaySeconds
import dz.kherja.app.ui.viewmodel.ConnectionLossTracker
import dz.kherja.app.ui.viewmodel.EarningsLogic
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

/** Women-driver contract, backend v3 fields, active-job parsing and the driver's offline rules — all JVM (no device, no Keystore). */
class DriverWomenOfflineTest {
    private val json = ApiClient.json
    private fun obj(s: String): JsonObject = json.parseToJsonElement(s).jsonObject

    // ---------------------------------------------------------------- women-driver contract
    @Test fun driverProfileReadsGenderFieldsAndToleratesTheirAbsence() {
        val full = json.decodeFromString(DriverProfile.serializer(), """{"id":"d1","gender":"female","gender_verified":true,"women_driver_eligible":true}""")
        assertEquals("female", full.gender); assertTrue(full.genderVerified); assertTrue(full.womenDriverEligible)
        val old = json.decodeFromString(DriverProfile.serializer(), """{"id":"d1"}""")
        assertNull(old.gender); assertFalse(old.genderVerified); assertFalse(old.womenDriverEligible)
    }

    @Test fun womenOnlyComesFromRideParcelOrGoodsAndDefaultsToFalse() {
        val place = """{"address_text":"A"}"""
        val ride = """{"id":"r","pickup":$place,"dropoff":$place,"prefer_female_driver":true}"""
        assertTrue(json.decodeFromString(DriverRequest.serializer(), """{"id":"1","kind":"ride","ride":$ride}""").womenOnly)
        assertFalse(json.decodeFromString(DriverRequest.serializer(), """{"id":"1","kind":"ride","ride":{"id":"r","pickup":$place,"dropoff":$place}}""").womenOnly)
        assertFalse(json.decodeFromString(DriverRequest.serializer(), """{"id":"1","kind":"ride"}""").womenOnly)
        val parcel = """{"id":"p","pickup":$place,"dropoff":$place,"recipient_name":"x","recipient_phone":"1","prefer_female_driver":true}"""
        assertTrue(json.decodeFromString(DriverRequest.serializer(), """{"id":"2","kind":"parcel","parcel":$parcel}""").womenOnly)
        val goods = """{"id":"g","category":"food","pickup_address":"a","dropoff_address":"b","prefer_female_driver":true}"""
        assertTrue(json.decodeFromString(DriverRequest.serializer(), """{"id":"3","kind":"goods","goods":$goods}""").womenOnly)
    }

    @Test fun queueItemReadsPickupEta() {
        assertEquals(4, json.decodeFromString(DriverRequest.serializer(), """{"id":"1","eta_minutes":4}""").etaMinutes)
        assertNull(json.decodeFromString(DriverRequest.serializer(), """{"id":"1"}""").etaMinutes)
    }

    @Test fun updateDriverRequestOmitsNullsAndSendsGender() {
        // {"city":null} is a 400 on the server ("city must be a string"): null fields must not be on the wire.
        assertEquals("""{"gender":"female"}""", json.encodeToString(UpdateDriverRequest.serializer(), UpdateDriverRequest(gender = "female")))
        val v = VehicleInput(VehicleType.CAR, "Dacia", "Logan", 2019, null, "123")
        val body = json.encodeToString(UpdateDriverRequest.serializer(), UpdateDriverRequest(vehicle = v))
        assertFalse(body, body.contains("city")); assertFalse(body, body.contains("gender"))
    }

    // ---------------------------------------------------------------- backend v3: earnings + active job + capabilities
    @Test fun earningsUsesServerTotalsWhenPresentElseKeepsTheEstimate() {
        val v3 = json.decodeFromString(EarningsSummary.serializer(),
            """{"gross_dzd":0,"commission_dzd":0,"net_dzd":0,"cash_gross_dzd":700,"cash_commission_dzd":105,"total_gross_dzd":700,"total_commission_dzd":105,"total_net_dzd":595,"trips":[{"trip_id":"t","fare_dzd":700,"date":"2026-12-04"}]}""")
        val r = EarningsLogic.reconcile(v3, 15)
        assertEquals(700.0, r.gross, 0.0); assertEquals(105.0, r.commission, 0.0); assertEquals(595.0, r.net, 0.0); assertFalse(r.estimated)
        val old = json.decodeFromString(EarningsSummary.serializer(), """{"gross_dzd":0,"commission_dzd":0,"trips":[{"trip_id":"t","fare_dzd":700,"date":"2026-12-04"}]}""")
        val e = EarningsLogic.reconcile(old, 15)
        assertEquals(700.0, e.gross, 0.0); assertEquals(105.0, e.commission, 0.0); assertTrue(e.estimated)
    }

    @Test fun activeJobParserHandlesEveryKindAndBadBodies() {
        val place = """{"address_text":"A"}"""
        val parcel = ActiveJobParser.parse(obj("""{"kind":"parcel","parcel":{"id":"p","pickup":$place,"dropoff":$place,"recipient_name":"x","recipient_phone":"1","pin_length":6}}"""))
        assertTrue(parcel is RemoteJob.ParcelJob); assertEquals(6, (parcel as RemoteJob.ParcelJob).parcel.pinLength)
        assertTrue(ActiveJobParser.parse(obj("""{"kind":"goods","goods":{"id":"g","category":"food","pickup_address":"a","dropoff_address":"b"}}""")) is RemoteJob.GoodsJob)
        assertTrue(ActiveJobParser.parse(obj("""{"kind":"ride","ride":{"id":"r","pickup":$place,"dropoff":$place},"trip":{"id":"t"}}""")) is RemoteJob.Ride)
        assertNull(ActiveJobParser.parse(null))
        assertNull(ActiveJobParser.parse(obj("""{"kind":"unknown"}""")))
        assertNull(ActiveJobParser.parse(obj("""{"kind":"parcel"}""")))                // malformed: no parcel -> null, never a crash
        assertNull(ActiveJobParser.parse(obj("""{"kind":"parcel","parcel":{"id":1}}""")))
    }

    @Test fun capabilitiesHideOnlyWhatIsReportedFalse() {
        val c = Capabilities(obj("""{"features":{"food_ordering":false,"driver_withdrawals":"request_only","women_driver_option":true,"mesh_sync":false}}"""))
        assertFalse(c.isAvailable("food_ordering")); assertFalse(c.isAvailable("mesh_sync"))
        assertTrue(c.isAvailable("driver_withdrawals")); assertTrue(c.isAvailable("women_driver_option"))
        assertTrue("absent or unreachable server = nothing hidden", Capabilities().isAvailable("food_ordering"))
    }

    // ---------------------------------------------------------------- offline PIN queue (rules; Keystore signing is device-only)
    private fun row(id: String, status: String = "PENDING_SYNC", at: Long = 0, attempts: Int = 0) =
        StoredPinConfirmation(id, "parcel", "o1", "cipher", "2026-12-04T10:00:00Z", "dev", "sig", status, attempts = attempts, createdAtMillis = at)

    @Test fun queuedIsNeverDeliveredUntilTheServerSaysVerified() {
        assertFalse(PinLogic.outcomeOfStored("PENDING_SYNC").isDelivered)
        assertEquals(PinOutcome.PENDING_SYNC, PinLogic.outcomeOfStored("PENDING_SYNC"))
        assertTrue(PinLogic.outcomeOfStored("VERIFIED").isDelivered)
        assertTrue("a duplicate = the server already processed this event id", PinLogic.outcomeOfStored("DUPLICATE").isDelivered)
        listOf("REJECTED_PIN", "REJECTED_SIGNATURE", "EXPIRED", "LOCKED", "INVALID").forEach { assertFalse(it, PinLogic.outcomeOfStored(it).isDelivered) }
    }

    @Test fun everyServerResultMapsToAStoredState() {
        assertEquals("VERIFIED", PinLogic.statusFromSyncResult("verified")); assertEquals("REJECTED_PIN", PinLogic.statusFromSyncResult("rejected_pin"))
        assertEquals("REJECTED_SIGNATURE", PinLogic.statusFromSyncResult("rejected_signature")); assertEquals("DUPLICATE", PinLogic.statusFromSyncResult("duplicate"))
        assertEquals("EXPIRED", PinLogic.statusFromSyncResult("expired")); assertEquals("LOCKED", PinLogic.statusFromSyncResult("locked"))
        assertEquals("INVALID", PinLogic.statusFromSyncResult("invalid")) // used to stay pending forever
        assertEquals("PENDING_SYNC", PinLogic.statusFromSyncResult("something new")); assertEquals("PENDING_SYNC", PinLogic.statusFromSyncResult(null))
        assertTrue(PinOutcome.INVALID.isRejectedAfterSync); assertTrue(PinOutcome.WRONG.canRetryOnline); assertFalse(PinOutcome.LOCKED.canRetryOnline)
    }

    @Test fun syncSendsAtMost50EventsPerRequestOldestFirst() {
        val rows = (1..120).map { row("e$it", at = (200 - it).toLong()) }
        val b = PinSync.batches(rows)
        assertEquals(listOf(50, 50, 20), b.map { it.size })
        assertEquals("e120", b.first().first().eventId) // smallest createdAt first
        assertTrue(PinSync.batches(emptyList()).isEmpty())
    }

    @Test fun resultsAreAppliedPerEventAndFinalRowsNeverChangeAgain() {
        val v = PinSync.applyResult(row("a"), "verified", now = 99)
        assertEquals("VERIFIED", v.statusRaw); assertEquals(1, v.attempts); assertEquals(99L, v.syncedAtMillis)
        // replay safety: a late "duplicate" / failure for an already final row is ignored
        assertEquals(v, PinSync.applyResult(v, "duplicate", 200)); assertEquals(v, PinSync.applyFailure(v, "timeout"))
        val unknown = PinSync.applyResult(row("b"), null, 99)
        assertEquals("PENDING_SYNC", unknown.statusRaw); assertNull(unknown.syncedAtMillis); assertEquals(1, unknown.attempts)
        assertEquals("REJECTED_PIN", PinSync.applyResult(row("c"), "rejected_pin", 1).statusRaw)
    }

    @Test fun transportFailureKeepsTheEventPendingAndCountsAttempts() {
        var r = row("a")
        repeat(7) { r = PinSync.applyFailure(r, "HTTP 503") }
        assertEquals("PENDING_SYNC", r.statusRaw); assertEquals(7, r.attempts); assertEquals("HTTP 503", r.detail)
        // an unreadable stored PIN can never be sent: final INVALID, not "waiting for sync" forever
        assertEquals("INVALID", PinSync.unreadable(r, 5).statusRaw)
    }

    @Test fun backoffCurveDoublesFrom2sAndCapsAt60s() {
        assertEquals(listOf(2L, 2L, 4L, 8L, 16L, 32L, 60L, 60L), listOf(0, 1, 2, 3, 4, 5, 6, 12).map { offlineBackoffDelaySeconds(it) })
    }

    /** End to end on the rules: queue offline -> reconnect with a lost reply -> retry answered "duplicate" -> delivered, exactly once. */
    @Test fun offlineQueueRetryAfterLostReplyEndsDeliveredOnce() {
        var stored = row("evt-1")
        assertFalse(PinLogic.outcomeOfStored(stored.statusRaw).isDelivered)            // queued offline
        stored = PinSync.applyFailure(stored, "timeout")                                // first sync: reply lost
        assertEquals(PinOutcome.PENDING_SYNC, PinLogic.outcomeOfStored(stored.statusRaw))
        stored = PinSync.applyResult(stored, "duplicate", 10)                           // retry: server saw the event id before
        assertTrue(PinLogic.outcomeOfStored(stored.statusRaw).isDelivered); assertEquals(2, stored.attempts)
    }

    // ---------------------------------------------------------------- connection loss + location buffer
    @Test fun connectionLossIsOnlyReportedForAnOnlineDriverAndReconnectFiresOnce() {
        val t = ConnectionLossTracker()
        assertFalse(t.onChange(online = false, markedOnline = false)); assertFalse(t.lost)  // offline driver: nothing to lose
        assertFalse(t.onChange(online = false, markedOnline = true)); assertTrue(t.lost)
        assertFalse(t.onChange(online = false, markedOnline = true)); assertTrue(t.lost)
        assertTrue(t.onChange(online = true, markedOnline = true)); assertFalse(t.lost)       // back: flush + re-read
        assertFalse(t.onChange(online = true, markedOnline = true))                           // no second flush
    }

    @Test fun locationBufferIsBoundedAndKeepsTheNewestFix() {
        val b = LocationBuffer(capacity = 3)
        assertNull(b.newest())
        (1..5).forEach { b.add(LocationUpdateRequest(36.0 + it, 3.0)) }
        assertEquals(3, b.size()); assertEquals(41.0, b.newest()!!.latitude, 0.0)
        b.clear(); assertEquals(0, b.size())
    }
}
