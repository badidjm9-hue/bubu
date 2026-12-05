package dz.kherja.app.v2

import dz.kherja.app.data.repository.SosChannelState
import dz.kherja.app.data.repository.SosLogic
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** CONTRACTS_V2 §2 — channel honesty, SMS fallback URI, contacts parsing/limits. */
class SosLogicTest {
    @Test fun notConfiguredIsNeverSent() {
        assertEquals(SosChannelState.NOT_CONFIGURED, SosLogic.channelState("not_configured"))
        assertNotEquals(SosChannelState.SENT, SosLogic.channelState("not_configured"))
        assertEquals(SosChannelState.SENT, SosLogic.channelState("sent"))
        assertEquals(SosChannelState.QUEUED, SosLogic.channelState("queued"))
        assertEquals(SosChannelState.FAILED, SosLogic.channelState("failed"))
        assertEquals(SosChannelState.UNKNOWN, SosLogic.channelState(null))
    }

    @Test fun smsUriListsEveryContact() {
        assertEquals("smsto:+213555014892;0555019334", SosLogic.smsUri(listOf("+213 555 014 892", "0555-019-334", "  ")))
    }

    @Test fun coordsAndLinksAreLocaleIndependent() {
        assertEquals("36.75210, 3.04890", SosLogic.coords(36.7521, 3.0489))
        assertEquals("https://maps.google.com/?q=36.75210,3.04890", SosLogic.mapsLink(36.7521, 3.0489))
        assertEquals("17:42 UTC", SosLogic.utcClock("2026-12-03T17:42:10Z"))
    }

    @Test fun contactLimitsAndParsing() {
        assertTrue(SosLogic.canAddContact(4)); assertFalse(SosLogic.canAddContact(5))
        assertTrue(SosLogic.validPhone("+213 555 014 892")); assertFalse(SosLogic.validPhone("12"))
        val arr = SosLogic.parseContacts(Json.parseToJsonElement("""[{"id":"1","name":"N","phone":"+213555","relation":"Sister"}]"""))
        val wrapped = SosLogic.parseContacts(Json.parseToJsonElement("""{"data":[{"id":"1","name":"N","phone":"+213555"},{"id":"2","name":"K","phone":"0555"}]}"""))
        assertEquals(1, arr.size); assertEquals("Sister", arr[0].relation); assertEquals(2, wrapped.size)
    }

    @Test fun holdToConfirmIsDeliberate() { assertTrue(SosLogic.HOLD_MS >= 1000) }
}
