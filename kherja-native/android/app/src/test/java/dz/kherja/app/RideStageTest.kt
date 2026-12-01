package dz.kherja.app

import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStage
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.Trip
import dz.kherja.app.data.model.User
import dz.kherja.app.data.model.Vehicle
import dz.kherja.app.data.model.driverDetails
import dz.kherja.app.data.model.rideStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideStageTest {
    private fun ride(driver: DriverProfile?, trip: Trip? = null) =
        RideRequest(pickup = Place("A"), dropoff = Place("B"), driver = driver, trip = trip)

    @Test
    fun counterOfferIsStillMatching() {
        assertEquals(RideStage.MATCHING, rideStage(RideStatus.COUNTER_OFFERED))
    }

    @Test
    fun assignedStatusesAreDriverFoundUntilArrival() {
        listOf(RideStatus.ACCEPTED, RideStatus.MATCHED, RideStatus.DRIVER_EN_ROUTE).forEach {
            assertEquals(RideStage.DRIVER_FOUND, rideStage(it))
        }
        assertEquals(RideStage.DRIVER_ARRIVED, rideStage(RideStatus.ARRIVED))
        assertEquals(RideStage.ON_TRIP, rideStage(RideStatus.IN_PROGRESS))
        assertEquals(RideStage.CANCELLED, rideStage(RideStatus.CANCELLED))
    }

    @Test
    fun noDriverMeansNoDetails() {
        assertNull(driverDetails(ride(null)))
    }

    @Test
    fun blankAndUnratedValuesAreHidden() {
        val details = driverDetails(
            ride(
                DriverProfile(
                    user = User(phone = " ", fullName = ""),
                    vehicle = Vehicle(make = "Renault", model = "Clio", plateNumber = ""),
                    averageRating = 5.0, ratingsCount = 0
                )
            )
        )!!
        assertNull(details.name)
        assertNull(details.phone)
        assertNull(details.plate)
        assertNull(details.rating)
        assertNull(details.latitude)
        assertEquals("Renault Clio", details.vehicle)
    }

    @Test
    fun locationFallsBackToTripAndNeedsBothValues() {
        val details = driverDetails(
            ride(DriverProfile(currentLatitude = 36.0), Trip(driverLatitude = 36.5, driverLongitude = 3.5))
        )!!
        assertEquals(36.5, details.latitude!!, 0.0)
        assertEquals(3.5, details.longitude!!, 0.0)
    }
}
