package dz.kherja.app.glass

import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.screens.passenger.glass.QuickPlaces
import dz.kherja.app.ui.screens.passenger.glass.RecentPlaces
import dz.kherja.app.ui.screens.passenger.glass.PlaceFieldController
import dz.kherja.app.ui.screens.passenger.glass.orderedSaved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure logic behind the two-screen ride request: remembered places/vehicle, one-tap places, price bounds, address field. */
class RideRequestLogicTest {
    private val a = Place("Hay Hydra, Alger", 36.745, 3.035, "Hay Hydra")
    private val b = Place("Grande Poste, Alger", 36.773, 3.059, "Grande Poste")
    private val c = Place("Aéroport Houari Boumediene", 36.691, 3.215, "Aéroport")

    @Test fun recentsPutNewestFirstAndDeduplicate() {
        var l = emptyList<Place>()
        l = RecentPlaces.add(l, a); l = RecentPlaces.add(l, b); l = RecentPlaces.add(l, a.copy(placeName = "Hydra"))
        assertEquals(listOf("Hay Hydra, Alger", "Grande Poste, Alger"), l.map { it.addressText })
        assertEquals("Hydra", l.first().placeName) // the newest copy wins
    }

    @Test fun recentsAreLimitedAndBlankIsNeverRemembered() {
        var l = emptyList<Place>()
        repeat(9) { i -> l = RecentPlaces.add(l, Place("P$i", 36.0 + i * 0.01, 3.0)) }
        assertEquals(RecentPlaces.MAX, l.size)
        assertEquals("P8", l.first().addressText)
        assertEquals(l, RecentPlaces.add(l, Place("  ")))
    }

    @Test fun recentsSurviveEncodingAndBrokenStorageMeansNothingRemembered() {
        val l = listOf(a, b)
        assertEquals(l, RecentPlaces.decode(RecentPlaces.encode(l)))
        assertTrue(RecentPlaces.decode("{not json").isEmpty())
        assertTrue(RecentPlaces.decode(null).isEmpty())
    }

    @Test fun samePlaceByCoordinatesOrByTextWhenThereAreNone() {
        assertTrue(RecentPlaces.sameAs(a, a.copy(addressText = "other text", latitude = 36.74504)))
        assertFalse(RecentPlaces.sameAs(a, b))
        assertTrue(RecentPlaces.sameAs(Place(" grande poste "), Place("Grande Poste")))
    }

    @Test fun lastVehicleIsRemembered() {
        assertEquals(VehicleType.MOTORCYCLE, RecentPlaces.vehicleFrom(RecentPlaces.vehicleTo(VehicleType.MOTORCYCLE)))
        assertEquals(VehicleType.CAR, RecentPlaces.vehicleFrom(null)) // default = car
        assertEquals(VehicleType.CAR, RecentPlaces.vehicleFrom("garbage"))
    }

    @Test fun quickPlacesAreHomeWorkThenRecentMaxThreeWithoutDuplicates() {
        val saved = listOf(
            SavedAddress("3", label = "other", name = "Gym", addressText = "Gym", latitude = 1.0, longitude = 1.0),
            SavedAddress("2", label = "work", addressText = b.addressText, latitude = b.latitude, longitude = b.longitude),
            SavedAddress("1", label = "home", addressText = a.addressText, latitude = a.latitude, longitude = a.longitude),
        )
        val q = QuickPlaces.build(orderedSaved(saved), listOf(b, c, a))
        assertEquals(3, q.size)
        assertEquals(listOf("home", "work", "history"), q.map { it.icon })
        assertEquals(c.addressText, q.last().place.addressText) // b and a are already there as Work / Home
    }

    @Test fun quickPlacesAreEmptyForANewUser() {
        assertTrue(QuickPlaces.build(emptyList(), emptyList()).isEmpty())
    }

    @Test fun ownPriceStartsAtServerEstimateAndStaysInsideServerBounds() {
        val est = 400.0
        assertEquals(400, FareStepper.clamp(est, est))
        assertEquals(410, FareStepper.step(400.0, true, est))
        assertEquals(390, FareStepper.step(400.0, false, est))
        assertEquals(FareStepper.min(est), FareStepper.clamp(1.0, est))
        assertEquals(FareStepper.max(est), FareStepper.clamp(99_999.0, est))
        assertFalse(FareStepper.canDecrease(FareStepper.min(est).toDouble(), est))
        assertFalse(FareStepper.canIncrease(FareStepper.max(est).toDouble(), est))
    }

    @Test fun fractionalServerEstimateStillSteps() { // the server answers e.g. 401.2
        val est = 401.2
        assertEquals(401, FareStepper.clamp(est, est)) // starts at the rounded server estimate
        assertEquals(410, FareStepper.step(401.0, true, est)); assertEquals(400, FareStepper.step(401.0, false, est)) // then snaps to 10s
        assertTrue(FareStepper.isWithinBounds(FareStepper.clamp(est, est).toDouble(), est))
    }

    @Test fun addressFieldKeepsCoordinatesOnlyWhenASuggestionWasChosen() {
        val f = PlaceFieldController()
        assertNull(f.resolved())
        f.onTyped("  Grande Poste ")
        assertEquals(Place("Grande Poste"), f.resolved()) // typed: no coordinates
        f.select(b)
        assertEquals(b, f.resolved()); assertEquals("Grande Poste", f.text)
        f.onTyped("Grande Postes") // editing after a choice drops the coordinates again
        assertNull(f.place)
    }
}
