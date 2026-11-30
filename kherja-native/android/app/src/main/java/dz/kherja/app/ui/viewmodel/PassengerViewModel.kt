package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.LocationService
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.PlaceField
import dz.kherja.app.data.model.PlaceSelection
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.RideRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Passenger booking flow: Home → BookRide → FindingDriver → ActiveTrip →
 * Payment → Rating (mirrors iOS PassengerViewModel). State is explicit so
 * the UI can never show a later step before the earlier one is confirmed
 * by the server (or queued as Pending Synchronization).
 */
class PassengerViewModel(
    private val repository: RideRepository,
    private val locationService: LocationService? = null
) : ViewModel() {
    enum class BookingPhase { IDLE, ESTIMATING, FINDING_DRIVER, ACTIVE_TRIP, PAYMENT, RATING, DONE }

    private val _pickup = MutableStateFlow(Place.hayHydra)
    val pickup: StateFlow<Place> = _pickup.asStateFlow()
    fun setPickup(place: Place) {
        if (place != _pickup.value) clearEstimates()
        _pickup.value = place
    }

    private val _destination = MutableStateFlow(Place.grandePoste)
    val destination: StateFlow<Place> = _destination.asStateFlow()
    fun setDestination(place: Place) {
        if (place != _destination.value) clearEstimates()
        _destination.value = place
    }

    /** Sets one end of the trip; refused (false) when it equals the other end. */
    fun selectPlace(field: PlaceField, place: Place): Boolean {
        val other = if (field == PlaceField.PICKUP) _destination.value else _pickup.value
        if (PlaceSelection.isSamePlace(place, other)) return false
        if (field == PlaceField.PICKUP) setPickup(place) else setDestination(place)
        return true
    }

    fun swapPlaces() {
        val from = _pickup.value
        val to = _destination.value
        clearEstimates()
        _pickup.value = to
        _destination.value = from
    }

    /** The device's position as a place; null when no fix arrives within 15 s. */
    suspend fun currentLocationPlace(label: String): Place? {
        val fix = withTimeoutOrNull(15_000L) { locationService?.requestCurrentLocation() }
            ?: return null
        return PlaceSelection.currentLocation(label, fix.latitude, fix.longitude)
    }

    private val _vehicleType = MutableStateFlow(VehicleType.CAR)
    val vehicleType: StateFlow<VehicleType> = _vehicleType.asStateFlow()
    fun setVehicleType(type: VehicleType) {
        _vehicleType.value = type
        estimateFare()
    }

    private val _estimates = MutableStateFlow<List<FareEstimate>>(emptyList())
    val estimates: StateFlow<List<FareEstimate>> = _estimates.asStateFlow()

    private val _phase = MutableStateFlow(BookingPhase.IDLE)
    val phase: StateFlow<BookingPhase> = _phase.asStateFlow()
    fun setPhase(phase: BookingPhase) { _phase.value = phase }

    private val _currentRide = MutableStateFlow<RideRequest?>(null)
    val currentRide: StateFlow<RideRequest?> = _currentRide.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val history = repository.observeHistory()

    private var estimateJob: Job? = null

    /** A fare computed for other places must never stay on screen. */
    private fun clearEstimates() {
        estimateJob?.cancel()
        _estimates.value = emptyList()
        if (_phase.value == BookingPhase.ESTIMATING) _phase.value = BookingPhase.IDLE
    }

    fun estimateFare() {
        estimateJob?.cancel()
        estimateJob = viewModelScope.launch {
            _phase.value = BookingPhase.ESTIMATING
            val result = repository.estimate(_pickup.value, _destination.value, _vehicleType.value)
            ensureActive()
            _estimates.value = result
            if (_phase.value == BookingPhase.ESTIMATING) _phase.value = BookingPhase.IDLE
        }
    }

    fun bookRide(
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        proposedFare: Double? = null,
        onBooked: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val fare = proposedFare
                ?: _estimates.value.firstOrNull { it.vehicleType == _vehicleType.value }?.fareDzd
                ?: if (_vehicleType.value == VehicleType.CAR) 850.0 else 400.0
            _currentRide.value = repository.book(
                pickup = _pickup.value,
                destination = _destination.value,
                vehicleType = _vehicleType.value,
                paymentMethod = paymentMethod,
                fareDzd = fare,
                proposedFare = proposedFare
            )
            // Server-rejected (SYNC_FAILED): surface the error instead of
            // failing silently — the FindingDriver screen shows it with a
            // retry. "sync_failed" is a sentinel mapped to a localised
            // string in the UI (ViewModels hold no Context).
            if (_currentRide.value?.syncState == SyncState.SYNC_FAILED) {
                _errorMessage.value = "sync_failed"
            } else {
                _errorMessage.value = null
            }
            // Offline: the ride is Pending Synchronization — FindingDriver shows
            // that honestly instead of pretending a driver is being matched.
            // Online with a proposed price: the ride is `offered` and drivers
            // counter-offer; without one it is `searching`.
            _phase.value = BookingPhase.FINDING_DRIVER
            onBooked()
        }
    }

    fun cancelRide() {
        viewModelScope.launch {
            _currentRide.value?.let { repository.cancel(it) }
            _currentRide.value = null
            _phase.value = BookingPhase.IDLE
        }
    }

    private val _paymentConfirmed = MutableStateFlow(false)
    /** True only after the server confirms the cash payment for this ride. */
    val paymentConfirmed: StateFlow<Boolean> = _paymentConfirmed.asStateFlow()

    /**
     * Cash payment for the current ride: creates the payment and confirms
     * the cash handover server-side (POST /payments, then
     * POST /payments/{id}/confirm-cash). The phase advances to RATING only
     * on server confirmation — rating without a confirmed payment is not
     * possible. Digital rides return false here (digital is "coming soon").
     */
    fun confirmCashPayment(onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ride = _currentRide.value ?: run { onDone(false); return@launch }
            val ok = repository.confirmCashPaymentForRide(ride)
            _paymentConfirmed.value = ok
            if (ok) _phase.value = BookingPhase.RATING
            onDone(ok)
        }
    }

    /**
     * Polls GET /trips/active, then GET /rides/{rideId} for the live ride
     * state (driver, status, fare). Called in a cancellable loop by the
     * ActiveTrip screen; a single call is a no-op offline.
     */
    fun refreshActiveTrip() {
        viewModelScope.launch {
            val trip = repository.getActiveTrip() ?: return@launch
            val rideId = trip.rideId ?: return@launch
            repository.getRide(rideId)?.let {
                _currentRide.value = it.copy(syncState = SyncState.CONFIRMED_ONLINE)
                if (_phase.value == BookingPhase.FINDING_DRIVER) {
                    _phase.value = BookingPhase.ACTIVE_TRIP
                }
            }
        }
    }

    private val _myRatings = MutableStateFlow<List<dz.kherja.app.data.model.Rating>>(emptyList())
    /** Ratings received by the signed-in rider (shown on the profile screen). */
    val myRatings: StateFlow<List<dz.kherja.app.data.model.Rating>> = _myRatings.asStateFlow()

    fun loadMyRatings(userId: String) {
        viewModelScope.launch {
            _myRatings.value = repository.listRatings(targetType = "rider", targetId = userId)
        }
    }

    /**
     * Resolves the REAL trip id for a ride (the ride's embedded trip, the
     * active trip, or `GET /rides/{id}`) — never the ride id itself.
     * Ports iOS `PassengerViewModel.tripId(for:)` (Phase 4 R1): rating a
     * ride id as if it were a trip id targets the wrong object.
     */
    suspend fun tripIdForRide(ride: RideRequest): String? {
        ride.trip?.id?.let { return it }
        repository.getActiveTrip()
            ?.takeIf { it.rideId == ride.id }?.id?.let { return it }
        return repository.getRide(ride.id)?.trip?.id
    }

    /**
     * Submits a trip rating with the real trip id. When no trip id can be
     * resolved the rating is NOT sent (and not queued against a wrong id):
     * `onDone(false)` leaves the user on the rating screen with the
     * `rating_no_trip` error instead of showing a false "done".
     */
    fun submitRating(stars: Int, comment: String?, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ride = _currentRide.value ?: run { onDone(false); return@launch }
            val tripId = tripIdForRide(ride)
            if (tripId == null) {
                _errorMessage.value = "rating_no_trip"
                onDone(false)
                return@launch
            }
            _errorMessage.value = null
            repository.submitRating(
                targetType = "trip",
                targetId = tripId,
                stars = stars,
                comment = comment
            )
            _phase.value = BookingPhase.DONE
            onDone(true)
        }
    }

    /**
     * Deep-link target (Phase 5): loads a ride by id and returns the
     * screen for it — the active trip when it has a trip, the
     * finding-driver screen when it is still searching, null when the
     * ride cannot be loaded (unknown id / offline). The ride becomes the
     * current ride so the screen shows its live state.
     */
    suspend fun openRide(id: String): String? {
        val ride = repository.getRide(id) ?: return null
        _currentRide.value = ride
        return if (ride.trip != null) {
            _phase.value = BookingPhase.ACTIVE_TRIP
            dz.kherja.app.ui.navigation.Routes.ACTIVE_TRIP
        } else {
            _phase.value = BookingPhase.FINDING_DRIVER
            dz.kherja.app.ui.navigation.Routes.FINDING_DRIVER
        }
    }

    fun refreshHistory() {
        viewModelScope.launch { repository.refreshHistoryFromServer() }
    }
}
