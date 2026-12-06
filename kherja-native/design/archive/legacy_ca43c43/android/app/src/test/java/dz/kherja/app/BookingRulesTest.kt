package dz.kherja.app

import dz.kherja.app.data.model.BookingError
import dz.kherja.app.data.model.BookingRules
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookingRulesTest {
    private val from = Place("A", 36.7, 3.0)
    private val to = Place("B", 36.8, 3.1)
    private val estimate = FareEstimate(VehicleType.CAR, fareDzd = 600.0, etaMinutes = 4, distanceKm = 7.0)

    @Test
    fun validRequestPasses() {
        assertNull(BookingRules.check(from, to, estimate, 550.0))
        assertNull(BookingRules.check(from, to, estimate, null))
    }

    @Test
    fun missingCoordinatesBlockBooking() {
        assertEquals(BookingError.MISSING_COORDINATES, BookingRules.check(Place("A"), to, estimate, 550.0))
        assertEquals(BookingError.MISSING_COORDINATES, BookingRules.check(from, Place("B", 36.8, null), estimate, 550.0))
    }

    @Test
    fun missingEstimateBlocksBooking() {
        assertEquals(BookingError.NO_ESTIMATE, BookingRules.check(from, to, null, 550.0))
    }

    @Test
    fun samePlaceAndBadFareBlockBooking() {
        assertEquals(BookingError.SAME_PLACE, BookingRules.check(from, from, estimate, 550.0))
        assertEquals(BookingError.INVALID_FARE, BookingRules.check(from, to, estimate, 0.0))
        assertEquals(BookingError.INVALID_FARE, BookingRules.check(from, to, estimate, Double.NaN))
    }

    @Test
    fun estimateMustMatchVehicleAndHaveKnownDistance() {
        assertEquals(estimate, BookingRules.validEstimate(listOf(estimate), VehicleType.CAR))
        assertNull(BookingRules.validEstimate(listOf(estimate), VehicleType.MOTORCYCLE))
        assertNull(BookingRules.validEstimate(listOf(estimate.copy(distanceKm = null)), VehicleType.CAR))
        assertNull(BookingRules.validEstimate(listOf(estimate.copy(distanceUnknown = true)), VehicleType.CAR))
        assertNull(BookingRules.validEstimate(listOf(estimate.copy(fareDzd = 0.0)), VehicleType.CAR))
    }
}
