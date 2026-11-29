package dz.kherja.app.data.api

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Looper
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * GPS via the Fused Location Provider (mirrors iOS CoreLocation wrapper).
 * Location permission must be granted by the user (requested from the UI);
 * every call here is guarded and returns null without permission — the app
 * never crashes on a missing permission.
 *
 * Map rendering itself is a placeholder (MapPlaceholder in ui/shared);
 * a live Google Map replaces it once a Maps API key is added (see README).
 */
class LocationService(context: Context) {
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

    private val _lastLocation = MutableStateFlow<Location?>(null)
    val lastLocation: StateFlow<Location?> = _lastLocation.asStateFlow()

    private val _locationError = MutableStateFlow<String?>(null)
    val locationError: StateFlow<String?> = _locationError.asStateFlow()

    /** Algiers centre — the default region used by the map placeholder. */
    val defaultLatitude: Double = 36.7538
    val defaultLongitude: Double = 3.0588

    @SuppressLint("MissingPermission")
    suspend fun requestCurrentLocation(): Location? {
        return try {
            val location = suspendCancellableCoroutine { cont ->
                val tokenSource = CancellationTokenSource()
                cont.invokeOnCancellation { tokenSource.cancel() }
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token
                ).addOnSuccessListener { result -> cont.resume(result) }
                    .addOnFailureListener { e ->
                        _locationError.value = e.message
                        cont.resume(null)
                    }
            }
            _lastLocation.value = location
            location
        } catch (e: SecurityException) {
            _locationError.value = e.message
            null
        }
    }

    /**
     * Continuous high-accuracy updates (every ~10s, fastest 5s) for the
     * driver-online flow: each fix is published on [lastLocation] AND passed
     * to [onLocation], which the DriverViewModel uses to call
     * POST /drivers/location. Call [stopLocationUpdates] when the driver
     * goes offline. Guarded: without the runtime location permission the
     * request throws SecurityException, which is caught and reported on
     * [locationError] instead of crashing.
     */
    @SuppressLint("MissingPermission")
    fun startLocationUpdates(onLocation: (Location) -> Unit = {}) {
        stopLocationUpdates()
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L)
            .setMinUpdateIntervalMillis(5_000L)
            .build()
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.lastLocation?.let { location ->
                    _lastLocation.value = location
                    onLocation(location)
                }
            }
        }
        locationCallback = callback
        try {
            fusedLocationClient.requestLocationUpdates(
                request, callback, Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            _locationError.value = e.message
            locationCallback = null
        }
    }

    fun stopLocationUpdates() {
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        locationCallback = null
    }

    private var locationCallback: LocationCallback? = null
}
