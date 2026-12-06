package dz.kherja.app

import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.PlaceSelection
import dz.kherja.app.data.model.SavedAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaceSelectionTest {
    @Test
    fun typedPlaceIsTrimmedAndHasNoCoordinates() {
        val place = PlaceSelection.typedPlace("  Bab Ezzouar  ")!!
        assertEquals("Bab Ezzouar", place.addressText)
        assertFalse(PlaceSelection.hasCoordinates(place))
    }

    @Test
    fun typedPlaceEnforcesLengthLimits() {
        assertNull(PlaceSelection.typedPlace("  ab "))
        assertNull(PlaceSelection.typedPlace("a".repeat(501)))
        assertEquals(500, PlaceSelection.typedPlace("a".repeat(500))!!.addressText.length)
    }

    @Test
    fun savedAddressKeepsCoordinatesAndIgnoresBlankName() {
        val place = PlaceSelection.fromSaved(
            SavedAddress(name = " ", addressText = "Kouba", latitude = 36.7, longitude = 3.1)
        )
        assertEquals("Kouba", place.displayName)
        assertEquals(36.7, place.latitude!!, 0.0)
        assertEquals(3.1, place.longitude!!, 0.0)
    }

    @Test
    fun currentLocationFormatsWithDotDecimals() {
        val place = PlaceSelection.currentLocation("Position", 36.745, 3.035)
        assertEquals("Position (36.74500, 3.03500)", place.addressText)
        assertEquals("Position", place.displayName)
    }

    @Test
    fun matchesIsCaseInsensitiveAndEmptyQueryMatchesAll() {
        assertTrue(PlaceSelection.matches("", "x"))
        assertTrue(PlaceSelection.matches("poste", null, "Grande Poste"))
        assertFalse(PlaceSelection.matches("oran", "Grande Poste", null))
    }

    @Test
    fun samePlaceByTextOrCoordinates() {
        assertTrue(PlaceSelection.isSamePlace(Place("Kouba"), Place(" kouba ")))
        assertTrue(PlaceSelection.isSamePlace(Place("A", 1.0, 2.0), Place("B", 1.0, 2.0)))
        assertFalse(PlaceSelection.isSamePlace(Place("A"), Place("B")))
        assertFalse(PlaceSelection.isSamePlace(Place.hayHydra, Place.grandePoste))
    }
}
