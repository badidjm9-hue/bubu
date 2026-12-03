package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.model.OfflineRequest
import dz.kherja.app.data.model.OfflineRequestStatus
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.RideRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * BUBU Offline: a passenger without internet requests a ride by SMS.
 *
 * Honest states (never "booked" before server confirmation):
 * - PENDING_SYNC — saved on this phone, not sent yet.
 * - PENDING_SMS — received by the server, waiting for an online driver.
 * - MATCHED (+ ride_id) — a driver accepted and the confirmation SMS was
 *   sent; only now is it a booking.
 * - FAILED / EXPIRED — the request did not go through.
 *
 * The SMS text follows the server format: "KHERJA <pickup> > <dropoff>
 * <fare> DA". When the phone is offline the request is queued and the
 * user can also send the text from their own SMS app; the SMS gateway
 * itself is a server-side placeholder (see backend/server/README.md).
 */
class OfflineViewModel(
    private val repository: RideRepository,
    private val db: KherjaDatabase
) : ViewModel() {
    private val _pickup = MutableStateFlow(Place.hayHydra)
    val pickup: StateFlow<Place> = _pickup.asStateFlow()
    fun setPickup(place: Place) { _pickup.value = place }

    private val _dropoff = MutableStateFlow(Place.grandePoste)
    val dropoff: StateFlow<Place> = _dropoff.asStateFlow()
    fun setDropoff(place: Place) { _dropoff.value = place }

    private val _vehicleType = MutableStateFlow(VehicleType.CAR)
    val vehicleType: StateFlow<VehicleType> = _vehicleType.asStateFlow()
    fun setVehicleType(type: VehicleType) { _vehicleType.value = type }

    private val _proposedFare = MutableStateFlow(0.0) // 0 = no proposed fare (the passenger types their own; nothing is invented)
    val proposedFare: StateFlow<Double> = _proposedFare.asStateFlow()
    fun setProposedFare(value: Double) { _proposedFare.value = value.coerceAtLeast(0.0) }

    private val _phone = MutableStateFlow("")
    val phone: StateFlow<String> = _phone.asStateFlow()
    fun setPhone(value: String) { _phone.value = value }

    /** Latest server-known offline request (null while only queued locally). */
    private val _request = MutableStateFlow<OfflineRequest?>(null)
    val request: StateFlow<OfflineRequest?> = _request.asStateFlow()

    /** True once a queued request was stored locally while offline. */
    private val _queuedOffline = MutableStateFlow(false)
    val queuedOffline: StateFlow<Boolean> = _queuedOffline.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val savedRequests = db.offlineRequestDao().observeAll()

    /** The SMS text for the current form, per the server's documented format. */
    fun smsText(): String = OfflineRequest.smsText(
        _pickup.value.placeName ?: _pickup.value.addressText,
        _dropoff.value.placeName ?: _dropoff.value.addressText,
        _proposedFare.value.takeIf { it > 0 }
    )

    fun submit() {
        viewModelScope.launch {
            _error.value = null
            _queuedOffline.value = false
            val phone = _phone.value.trim()
            if (phone.isBlank()) {
                _error.value = "phone_required"
                return@launch
            }
            val result = repository.createOfflineRequest(
                phone = phone,
                pickup = _pickup.value.placeName ?: _pickup.value.addressText,
                dropoff = _dropoff.value.placeName ?: _dropoff.value.addressText,
                vehicleType = _vehicleType.value,
                proposedFare = _proposedFare.value.takeIf { it > 0 }
            )
            if (result != null) {
                _request.value = result
            } else {
                // Offline path: stored on the phone + queued for /sync/queue.
                _queuedOffline.value = true
            }
        }
    }

    /** Polls GET /offline-requests/{id} — only MATCHED + ride_id means booked. */
    fun checkStatus(id: String) {
        viewModelScope.launch {
            repository.getOfflineRequest(id)?.let { _request.value = it }
        }
    }

    /**
     * Opens a saved request (e.g. from the list) as the current one, so its
     * status card shows with Check Status. The stored row is rebuilt into
     * an OfflineRequest (a locally-queued PENDING_SYNC request shows as
     * pending, never as booked), then the server copy is fetched when
     * online — checkStatus keeps the local copy if the fetch fails.
     */
    fun selectSavedRequest(saved: dz.kherja.app.data.local.StoredOfflineRequest) {
        val status = runCatching { OfflineRequestStatus.valueOf(saved.statusRaw) }
            .getOrDefault(OfflineRequestStatus.PENDING_SMS)
        _request.value = OfflineRequest(
            id = saved.id,
            phone = saved.phone,
            pickup = saved.pickup,
            dropoff = saved.dropoff,
            vehicleType = runCatching { VehicleType.valueOf(saved.vehicleType.uppercase()) }
                .getOrDefault(VehicleType.CAR),
            proposedFare = saved.proposedFare,
            smsText = saved.smsText,
            status = status,
            rideId = saved.rideId
        )
        checkStatus(saved.id)
    }

    val isConfirmedBooking: Boolean
        get() = _request.value?.isConfirmedBooking == true

    val currentStatus: OfflineRequestStatus?
        get() = _request.value?.status
}
