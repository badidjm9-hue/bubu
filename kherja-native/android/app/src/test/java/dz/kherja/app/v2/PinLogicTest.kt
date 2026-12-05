package dz.kherja.app.v2

import dz.kherja.app.data.repository.PinLogic
import dz.kherja.app.data.repository.PinOutcome
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** CONTRACTS_V2 §1 — 6-digit PIN rules, HTTP mapping and offline sync result parsing. */
class PinLogicTest {
    @Test fun lengthComesFromOrderThenKnownPinElseLegacy() {
        assertEquals(6, PinLogic.lengthFor(6))
        assertEquals(4, PinLogic.lengthFor(4))
        assertEquals(6, PinLogic.lengthFor(null, "123456"))
        assertEquals(4, PinLogic.lengthFor(null, null))
        assertEquals(4, PinLogic.lengthFor(5)) // invalid server value → legacy
    }

    @Test fun completeOnlyAtExactLengthAndDigits() {
        assertTrue(PinLogic.isComplete("123456", 6)); assertFalse(PinLogic.isComplete("12345", 6))
        assertTrue(PinLogic.isComplete("1234", 4)); assertFalse(PinLogic.isComplete("12a4", 4)); assertFalse(PinLogic.isComplete("123456", 4))
    }

    @Test fun signingPayloadIsTheContractString() {
        assertEquals("e1|parcel|p9|004512|2026-12-03T10:00:00Z", PinLogic.signingPayload("e1", "parcel", "p9", "004512", "2026-12-03T10:00:00Z"))
    }

    @Test fun httpStatusMapping() {
        assertEquals(PinOutcome.BAD_FORMAT, PinLogic.fromHttp(400, null, null))
        assertEquals(PinOutcome.WRONG, PinLogic.fromHttp(401, null, "Wrong PIN"))
        assertEquals(PinOutcome.LOCKED, PinLogic.fromHttp(409, "CONFLICT", "PIN locked after 5 failed attempts"))
        assertEquals(PinOutcome.ALREADY_DELIVERED, PinLogic.fromHttp(409, "CONFLICT", "Parcel is already delivered"))
        assertEquals(PinOutcome.ALREADY_DELIVERED, PinLogic.fromHttp(409, "ALREADY_DELIVERED", null))
        assertEquals(PinOutcome.EXPIRED, PinLogic.fromHttp(410, "PIN_EXPIRED", null))
        assertEquals(PinOutcome.GENERIC, PinLogic.fromHttp(500, null, null))
    }

    @Test fun syncResultsParseAndMapPerEvent() {
        val body = Json.parseToJsonElement("""{"results":[{"event_id":"a","result":"verified"},{"event_id":"b","result":"rejected_pin"},{"event_id":"c","status":"duplicate"},{"event_id":"d","result":"weird"}]}""")
        val m = PinLogic.parseSyncResults(body)
        assertEquals("VERIFIED", PinLogic.statusFromSyncResult(m["a"]))
        assertEquals("REJECTED_PIN", PinLogic.statusFromSyncResult(m["b"]))
        assertEquals("DUPLICATE", PinLogic.statusFromSyncResult(m["c"]))
        assertEquals("PENDING_SYNC", PinLogic.statusFromSyncResult(m["d"])) // unknown → retry, never "verified"
        assertEquals("PENDING_SYNC", PinLogic.statusFromSyncResult(m["missing"]))
        assertEquals(2, PinLogic.parseSyncResults(Json.parseToJsonElement("""[{"event_id":"x","result":"expired"},{"event_id":"y","result":"locked"}]""")).size)
    }

    @Test fun pendingIsNeverDelivered() {
        assertEquals(PinOutcome.PENDING_SYNC, PinLogic.outcomeOfStored("PENDING_SYNC"))
        assertFalse(PinOutcome.PENDING_SYNC == PinOutcome.VERIFIED)
        assertTrue(PinLogic.outcomeOfStored("REJECTED_SIGNATURE").isRejectedAfterSync)
        assertFalse(PinLogic.outcomeOfStored("DUPLICATE").isRejectedAfterSync)
    }
}
