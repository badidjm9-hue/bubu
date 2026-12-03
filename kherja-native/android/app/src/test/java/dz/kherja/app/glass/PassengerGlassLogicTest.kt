package dz.kherja.app.glass

import dz.kherja.app.data.model.OfferDriver
import dz.kherja.app.data.model.OfferEvent
import dz.kherja.app.data.model.PassengerOfferList
import dz.kherja.app.data.model.PassengerOfferThread
import dz.kherja.app.data.model.OfferActionResult
import dz.kherja.app.ui.glass.BubuFormat
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.screens.passenger.glass.OfferMapping
import dz.kherja.app.ui.screens.passenger.glass.offerCountdown
import dz.kherja.app.ui.viewmodel.DriverOffersViewModel
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PassengerGlassLogicTest {
    private fun thread(status: String = "pending", actor: String = "driver", fare: Double = 950.0, exp: String? = null, events: Int = 1) = PassengerOfferThread(
        id = "t1", currentFareDzd = fare, lastActor = actor, status = status, version = 2, expiresAt = exp,
        events = List(events) { OfferEvent("driver", "offer", fare, null) }, driver = OfferDriver(fullName = "Yassine Benali", averageRating = 4.9),
    )

    @Test fun acceptOnlyWhenDriverSpokeLast() {
        assertTrue(DriverOffersViewModel.canAccept(thread("pending", "driver")))
        assertTrue(DriverOffersViewModel.canAccept(thread("driver_accepted", "driver")))
        assertFalse(DriverOffersViewModel.canAccept(thread("countered", "passenger")))
        assertFalse(DriverOffersViewModel.canAccept(thread("expired", "driver")))
        assertFalse(DriverOffersViewModel.canAccept(thread("closed_other_selected", "driver")))
    }

    @Test fun statusMapping() {
        assertEquals("pending", OfferMapping.uiStatus("countered"))
        assertEquals("pending", OfferMapping.uiStatus("driver_accepted"))
        assertEquals("closed_other", OfferMapping.uiStatus("closed_other_selected"))
        assertEquals("withdrawn", OfferMapping.uiStatus("closed_ride_cancelled"))
        assertEquals("expired", OfferMapping.uiStatus("expired"))
    }

    @Test fun expiryCountdownAndAutoExpire() {
        val now = 1_000_000L
        val exp = java.time.Instant.ofEpochMilli(now + 84_000).toString()
        assertEquals(84, OfferMapping.toItem(thread(exp = exp), now, false).expiresInSeconds)
        val past = java.time.Instant.ofEpochMilli(now - 1_000).toString()
        val item = OfferMapping.toItem(thread(exp = past), now, false)
        assertEquals("expired", item.status); assertNull(item.expiresInSeconds)
        assertEquals("1:24", offerCountdown(84)); assertEquals("0:00", offerCountdown(-5))
    }

    @Test fun passengerCounterShowsWaiting() {
        val item = OfferMapping.toItem(thread("countered", "passenger", 900.0, events = 2), 0, false)
        assertEquals("passenger", item.lastActor); assertTrue(item.isCounter)
        assertEquals("driver", OfferMapping.toItem(thread("driver_accepted", "passenger"), 0, false).lastActor)
    }

    @Test fun parsesBackendContract() {
        val json = """{"data":[{"id":"o1","ride_id":"r1","driver_id":"d1","driver":{"id":"d1","full_name":"Karim","average_rating":4.7,"ratings_count":10,"total_trips":300,"vehicle":{"make":"Dacia","model":"Logan"}},
            "current_fare_dzd":900,"last_actor":"driver","status":"pending","version":3,"expires_at":"2026-12-03T10:00:00Z","events":[{"actor_role":"driver","event_type":"offer","fare_dzd":900,"created_at":"x"}]}],
            "ride_status":"offered","passenger_fare_dzd":850,"offer_ttl_sec":90}"""
        val l = Json { ignoreUnknownKeys = true }.decodeFromString(PassengerOfferList.serializer(), json)
        assertEquals(1, l.data.size); assertEquals("Dacia Logan", l.data[0].driver?.vehicleLabel); assertEquals(90, l.offerTtlSec); assertEquals(3, l.data[0].version)
    }

    @Test fun actionResultStale() {
        assertTrue(OfferActionResult(false, 409).stale); assertTrue(OfferActionResult(false, 410).stale)
        assertTrue(OfferActionResult(false, 400).outOfBounds); assertFalse(OfferActionResult(true, 200).stale)
    }

    @Test fun counterRespectsFareBounds() {
        assertEquals(430, FareStepper.min(850.0)); assertEquals(2550, FareStepper.max(850.0))
        assertEquals(430, FareStepper.clamp(100.0, 850.0)); assertFalse(FareStepper.isWithinBounds(3000.0, 850.0))
    }

    @Test fun moneyFormat() {
        fun n(t: String) = t.replace('\u00A0', ' ').replace('\u202F', ' ')
        assertEquals("1,000 DZD", n(BubuFormat.money(1000.0, "en"))); assertEquals("1 000 DA", n(BubuFormat.money(1000.0, "fr")))
    }
}
