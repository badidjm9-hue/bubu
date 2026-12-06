package dz.kherja.app

import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.Trip
import dz.kherja.app.data.model.tripSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripSummaryTest {
    private fun ride(pickup: Place = Place.hayHydra, trip: Trip? = null) = RideRequest(
        pickup = pickup, dropoff = Place.grandePoste, fareDzd = 600.0, distanceKm = 7.5, trip = trip
    )

    @Test
    fun usesTheFinalFareAndCompletionTime() {
        val s = tripSummary(ride(trip = Trip(finalFareDzd = 650.0, completedAt = "2026-12-01T10:00:00Z")))
        assertEquals(650.0, s.fareDzd, 0.0)
        assertEquals(7.5, s.distanceKm!!, 0.0)
        assertEquals("2026-12-01T10:00:00Z", s.completedAt)
    }

    @Test
    fun fallsBackToTheRideFareAndOmitsMissingValues() {
        val s = tripSummary(ride())
        assertEquals(600.0, s.fareDzd, 0.0)
        assertNull(s.completedAt)
    }

    @Test
    fun hidesDistanceWithoutCoordinates() {
        assertNull(tripSummary(ride(pickup = Place(addressText = "Somewhere"))).distanceKm)
    }
}
