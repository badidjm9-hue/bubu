package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.RideRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Passenger booking flow: Home → BookRide → FindingDriver → ActiveTrip →
 * Payment → Rating (mirrors iOS PassengerViewModel). State is explicit so
 * the UI can never show a later step before the earlier one is confirmed
 * by the server (or queued as Pending Synchronization).
 */
class PassengerViewModel(private val repository: RideRepository) : ViewModel() {
    enum class BookingPhase { IDLE, ESTIMATING, FINDING_DRIVER, ACTIVE_TRIP, PAYMENT, RATING, DONE }

    private val _pickup = MutableStateFlow(Place.hayHydra)
    val pickup: StateFlow<Place> = _pickup.asStateFlow()
    fun setPickup(place: Place) { _pickup.value = place }

    private val _destination = MutableStateFlow(Place.grandePoste)
    val destination: StateFlow<Place> = _destination.asStateFlow()
    fun setDestination(place: Place) { _destination.value = place }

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

    fun estimateFare() {
        viewModelScope.launch {
            _phase.value = BookingPhase.ESTIMATING
            _estimates.value = repository.estimate(_pickup.value, _destination.value, _vehicleType.value)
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
                ?: 0.0 // unknown: the server prices the ride; no app-side fare is invented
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

    fun cancelRide(reason: String = "changed_plans", onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _currentRide.value?.let { repository.cancel(it, reason) }
            _currentRide.value = null
            _phase.value = BookingPhase.IDLE
            onDone()
        }
    }

    private val _receipt = MutableStateFlow<dz.kherja.app.data.model.PaymentReceiptResponse?>(null)
    /** Receipt of the last confirmed cash payment (GET /payments/{id}/receipt). */
    val receipt: StateFlow<dz.kherja.app.data.model.PaymentReceiptResponse?> = _receipt.asStateFlow()

    private val _receiptState = MutableStateFlow("idle")
    /** idle | loading | loaded | none | error */
    val receiptState: StateFlow<String> = _receiptState.asStateFlow()

    fun loadReceipt() {
        viewModelScope.launch {
            val id = repository.lastPaymentId
            if (id == null) { _receiptState.value = "none"; return@launch }
            _receiptState.value = "loading"
            val r = repository.getReceipt(id)
            _receipt.value = r
            _receiptState.value = if (r != null) "loaded" else "error"
        }
    }

    /** Makes an accepted/agreed ride the current ride and moves to the trip phase (glass negotiation flow). */
    fun adoptRide(ride: RideRequest) {
        _currentRide.value = ride.copy(syncState = SyncState.CONFIRMED_ONLINE)
        _phase.value = BookingPhase.ACTIVE_TRIP
    }

    /** Clears the finished ride so a new booking starts clean. */
    fun finishRide() {
        _currentRide.value = null
        _paymentConfirmed.value = false
        _receipt.value = null
        _receiptState.value = "idle"
        _phase.value = BookingPhase.IDLE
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
