package dz.kherja.app.ui.screens.passenger.glass

import android.content.Context
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * What the app remembers so the NEXT ride takes fewer taps: the vehicle used last and the last few destinations
 * (with their coordinates, so the server can price the real distance). Stored only on this phone.
 *
 * [RecentPlaces] is pure (unit-tested); [RideMemory] is the thin SharedPreferences wrapper around it. Every access is
 * wrapped so a broken/cleared store simply means "remember nothing" — it can never block a request.
 */
object RecentPlaces {
    const val MAX = 5
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Same place = same coordinates (≈10 m) or, without coordinates, the same address text ignoring case/spacing. */
    fun sameAs(a: Place, b: Place): Boolean {
        val la = a.latitude; val lo = a.longitude; val lb = b.latitude; val lob = b.longitude
        if (la != null && lo != null && lb != null && lob != null) return Math.abs(la - lb) < 0.0001 && Math.abs(lo - lob) < 0.0001
        return a.addressText.trim().equals(b.addressText.trim(), ignoreCase = true)
    }

    /** Puts [place] first, drops an earlier copy of it and keeps at most [MAX]. A blank address is never remembered. */
    fun add(list: List<Place>, place: Place, max: Int = MAX): List<Place> {
        if (place.addressText.isBlank()) return list
        return (listOf(place) + list.filterNot { sameAs(it, place) }).take(max)
    }

    fun encode(list: List<Place>): String = json.encodeToString(ListSerializer(Place.serializer()), list)
    fun decode(raw: String?): List<Place> =
        if (raw.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString(ListSerializer(Place.serializer()), raw).filter { it.addressText.isNotBlank() }.take(MAX) }.getOrDefault(emptyList())

    fun vehicleFrom(raw: String?): VehicleType = if (raw == "motorcycle") VehicleType.MOTORCYCLE else VehicleType.CAR
    fun vehicleTo(type: VehicleType): String = if (type == VehicleType.MOTORCYCLE) "motorcycle" else "car"
}

/** Last known saved places (Home / Work / …), so the one-tap chips still work with no network. Pure encode/decode (unit-tested). */
object SavedPlacesCache {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    fun encode(list: List<dz.kherja.app.data.model.SavedAddress>): String = json.encodeToString(ListSerializer(dz.kherja.app.data.model.SavedAddress.serializer()), list)
    fun decode(raw: String?): List<dz.kherja.app.data.model.SavedAddress> =
        if (raw.isNullOrBlank()) emptyList() else runCatching { json.decodeFromString(ListSerializer(dz.kherja.app.data.model.SavedAddress.serializer()), raw) }.getOrDefault(emptyList())
    /** Fresh server list wins; an empty list (not loaded / offline) falls back to the cache. */
    fun effective(fresh: List<dz.kherja.app.data.model.SavedAddress>, cached: List<dz.kherja.app.data.model.SavedAddress>) = fresh.ifEmpty { cached }
}

class RideMemory(context: Context) {
    private val prefs = runCatching { context.applicationContext.getSharedPreferences("bubu_ride_memory", Context.MODE_PRIVATE) }.getOrNull()

    fun lastVehicle(): VehicleType = RecentPlaces.vehicleFrom(runCatching { prefs?.getString("vehicle", null) }.getOrNull())

    fun recents(): List<Place> = RecentPlaces.decode(runCatching { prefs?.getString("recents", null) }.getOrNull())

    /** Called when a ride request was actually sent: remember the vehicle and the destination. */
    fun remember(destination: Place, vehicle: VehicleType) {
        runCatching {
            prefs?.edit()?.putString("vehicle", RecentPlaces.vehicleTo(vehicle))?.putString("recents", RecentPlaces.encode(RecentPlaces.add(recents(), destination)))?.apply()
        }
    }

    fun savedPlaces(): List<dz.kherja.app.data.model.SavedAddress> = SavedPlacesCache.decode(runCatching { prefs?.getString("saved_places", null) }.getOrNull())
    fun cacheSavedPlaces(list: List<dz.kherja.app.data.model.SavedAddress>) { runCatching { prefs?.edit()?.putString("saved_places", SavedPlacesCache.encode(list))?.apply() } }

    /** The "Prefer a woman driver" choice, remembered between requests; callers pass it through [WomenDriver.effective]. */
    fun preferWomen(): Boolean = runCatching { prefs?.getBoolean("prefer_women", false) }.getOrNull() ?: false
    fun setPreferWomen(on: Boolean) { runCatching { prefs?.edit()?.putBoolean("prefer_women", on)?.apply() } }

    fun forget() { runCatching { prefs?.edit()?.clear()?.apply() } }
}
