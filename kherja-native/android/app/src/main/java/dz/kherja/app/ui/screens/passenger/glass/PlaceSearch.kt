package dz.kherja.app.ui.screens.passenger.glass

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import dz.kherja.app.data.model.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Place search and reverse lookup through the platform [Geocoder] (real results only — nothing is invented).
 * Results are biased to Algeria. Every call is guarded: with no geocoder, no network or a timeout the result is empty,
 * and the UI falls back to "use what you typed" (the server then says the distance is unknown).
 */
object PlaceSearch {
    // Algeria bounding box (south, west, north, east).
    private const val S = 18.9; private const val W = -8.7; private const val N = 37.2; private const val E = 12.0
    private const val TIMEOUT_MS = 6_000L

    /** Short display line for a result: "feature, locality" without repeating the full country line. */
    fun labelOf(a: Address): String {
        val head = a.featureName?.takeIf { it.isNotBlank() && !it.all { c -> c.isDigit() } } ?: a.thoroughfare ?: a.getAddressLine(0)?.substringBefore(",")
        val area = a.locality ?: a.subAdminArea ?: a.adminArea
        return listOfNotNull(head, area).distinct().joinToString(", ").ifBlank { a.getAddressLine(0).orEmpty() }
    }

    fun toPlace(a: Address): Place? {
        if (!a.hasLatitude() || !a.hasLongitude()) return null
        val line = a.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: labelOf(a)
        if (line.isBlank()) return null
        return Place(line, a.latitude, a.longitude, labelOf(a).takeIf { it.isNotBlank() })
    }

    suspend fun search(context: Context, query: String, max: Int = 5): List<Place> {
        val q = query.trim()
        if (q.length < 2 || !Geocoder.isPresent()) return emptyList()
        return withTimeoutOrNull(TIMEOUT_MS) { runCatching { lookup(context, q, max) }.getOrDefault(emptyList()) }.orEmpty()
    }

    suspend fun reverse(context: Context, lat: Double, lng: Double): Place? {
        if (!Geocoder.isPresent()) return null
        return withTimeoutOrNull(TIMEOUT_MS) { runCatching { reverseLookup(context, lat, lng) }.getOrNull() }
    }

    @Suppress("DEPRECATION")
    private suspend fun lookup(context: Context, q: String, max: Int): List<Place> {
        val g = Geocoder(context, Locale.getDefault())
        val list: List<Address> = if (Build.VERSION.SDK_INT >= 33) suspendCancellableCoroutine { c ->
            g.getFromLocationName(q, max, S, W, N, E, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) { c.resume(addresses) }
                override fun onError(errorMessage: String?) { c.resume(emptyList()) }
            })
        } else withContext(Dispatchers.IO) { g.getFromLocationName(q, max, S, W, N, E).orEmpty() }
        return list.mapNotNull(::toPlace).distinctBy { it.addressText }
    }

    @Suppress("DEPRECATION")
    private suspend fun reverseLookup(context: Context, lat: Double, lng: Double): Place? {
        val g = Geocoder(context, Locale.getDefault())
        val list: List<Address> = if (Build.VERSION.SDK_INT >= 33) suspendCancellableCoroutine { c ->
            g.getFromLocation(lat, lng, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) { c.resume(addresses) }
                override fun onError(errorMessage: String?) { c.resume(emptyList()) }
            })
        } else withContext(Dispatchers.IO) { g.getFromLocation(lat, lng, 1).orEmpty() }
        val a = list.firstOrNull() ?: return null
        return Place(a.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: labelOf(a), lat, lng, labelOf(a).takeIf { it.isNotBlank() })
    }
}
