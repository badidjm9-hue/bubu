package dz.kherja.app.data.model

import java.util.Locale

/** Which end of the trip a place is being chosen for. */
enum class PlaceField { PICKUP, DESTINATION }

/**
 * Pure rules behind the pickup / destination picker. No Android code, so
 * they are unit-testable. There is no geocoding service: a typed address
 * carries no coordinates, and none are ever guessed.
 */
object PlaceSelection {
    const val MIN_ADDRESS_LENGTH = 3

    /** Same limit the server applies to `address_text`. */
    const val MAX_ADDRESS_LENGTH = 500

    /** A free-text place, or null when the text is too short or too long. */
    fun typedPlace(text: String): Place? {
        val clean = text.trim()
        if (clean.length !in MIN_ADDRESS_LENGTH..MAX_ADDRESS_LENGTH) return null
        return Place(addressText = clean)
    }

    fun fromSaved(address: SavedAddress): Place = Place(
        addressText = address.addressText,
        latitude = address.latitude,
        longitude = address.longitude,
        placeName = address.name?.takeIf { it.isNotBlank() }
    )

    /** A GPS fix. The text states the coordinates: there is no reverse geocoding. */
    fun currentLocation(label: String, latitude: Double, longitude: Double): Place = Place(
        addressText = String.format(Locale.US, "%s (%.5f, %.5f)", label, latitude, longitude),
        latitude = latitude,
        longitude = longitude,
        placeName = label
    )

    fun matches(query: String, vararg fields: String?): Boolean {
        val needle = query.trim()
        return needle.isEmpty() || fields.any { it?.contains(needle, ignoreCase = true) == true }
    }

    fun hasCoordinates(place: Place): Boolean = place.latitude != null && place.longitude != null

    /** Same address text, or the same coordinates. */
    fun isSamePlace(a: Place, b: Place): Boolean {
        if (a.addressText.trim().equals(b.addressText.trim(), ignoreCase = true)) return true
        return hasCoordinates(a) && hasCoordinates(b) &&
            a.latitude == b.latitude && a.longitude == b.longitude
    }
}
