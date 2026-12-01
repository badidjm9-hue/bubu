package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.LocationService
import dz.kherja.app.data.model.BookingError
import dz.kherja.app.data.model.BookingRules
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.RideStage
import dz.kherja.app.data.model.rideStage
import dz.kherja.app.data.model.PlaceField
import dz.kherja.app.data.model.PlaceSelection
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.PaymentResult
import dz.kherja.app.data.repository.RatingResult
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
    enum class BookingPhase { IDLE, FINDING_DRIVER, ACTIVE_TRIP, PAYMENT, RATING, DONE }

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
        _bookingError.value = null
    }

    private val _bookingError = MutableStateFlow<BookingError?>(null)
    /** Why the last booking attempt did not go through. */
    val bookingError: StateFlow<BookingError?> = _bookingError.asStateFlow()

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

    private val _estimating = MutableStateFlow(false)
    /** Separate from [phase], so pricing a new trip never disturbs a running ride. */
    val estimating: StateFlow<Boolean> = _estimating.asStateFlow()

    /** A fare computed for other places must never stay on screen. */
    private fun clearEstimates() {
        estimateJob?.cancel()
        _estimates.value = emptyList()
        _bookingError.value = null
        _estimating.value = false
    }

    /** Asks the server to price both vehicle types for the current places. */
    fun estimateFare() {
        estimateJob?.cancel()
        val from = _pickup.value
        val to = _destination.value
        if (!PlaceSelection.hasCoordinates(from) || !PlaceSelection.hasCoordinates(to)) {
            clearEstimates()
            return
        }
        estimateJob = viewModelScope.launch {
            _estimating.value = true
            val result = VehicleType.entries.flatMap { repository.estimate(from, to, it) }
            ensureActive()
            _estimates.value = result
            if (result.isNotEmpty()) _bookingError.value = null
            _estimating.value = false
        }
    }

    private var booking = false

    /**
     * Books only with coordinates at both ends and a valid server estimate.
     * [onBooked] runs only when the ride was accepted or queued; otherwise
     * [bookingError] is set and the caller stays where it is.
     */
    fun bookRide(
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        proposedFare: Double? = null,
        onBooked: () -> Unit = {}
    ) {
        if (booking) return
        val from = _pickup.value
        val to = _destination.value
        val type = _vehicleType.value
        val estimate = BookingRules.validEstimate(_estimates.value, type)
        val blocked = BookingRules.check(from, to, estimate, proposedFare)
        if (blocked != null || estimate == null) {
            _bookingError.value = blocked ?: BookingError.NO_ESTIMATE
            return
        }
        booking = true
        _bookingError.value = null
        viewModelScope.launch {
            try {
                val ride = repository.book(
                    pickup = from,
                    destination = to,
                    vehicleType = type,
                    paymentMethod = paymentMethod,
                    fareDzd = proposedFare ?: estimate.fareDzd,
                    proposedFare = proposedFare
                )
                if (ride.syncState == SyncState.SYNC_FAILED) {
                    _bookingError.value = BookingError.REJECTED
                } else {
                    _currentRide.value = ride
                    _paymentConfirmed.value = false
                    _alreadyRated.value = false
                    _paymentError.value = null
                    _rideRefreshFailed.value = false
                    // A queued ride is shown as Pending Synchronization.
                    _phase.value = BookingPhase.FINDING_DRIVER
                    onBooked()
                }
            } finally {
                booking = false
            }
        }
    }

    private val _rideRefreshFailed = MutableStateFlow(false)
    /** True when the shown ride could not be refreshed, so it may be stale. */
    val rideRefreshFailed: StateFlow<Boolean> = _rideRefreshFailed.asStateFlow()

    /**
     * Reads the current ride from the server. Unlike GET /trips/active this
     * also reports completion and cancellation. Queued rides are skipped:
     * the server does not know their local id.
     */
    suspend fun refreshCurrentRide() {
        val ride = _currentRide.value ?: return
        if (ride.syncState != SyncState.CONFIRMED_ONLINE) return
        val fresh = repository.getRide(ride.id)
        // The ride may have been cancelled or replaced while we waited.
        if (_currentRide.value?.id != ride.id) return
        _rideRefreshFailed.value = fresh == null
        if (fresh != null) adoptRide(fresh)
    }

    /** Makes a server-returned ride current and moves the booking phase with it. */
    fun adoptRide(ride: RideRequest) {
        _currentRide.value = ride.copy(syncState = SyncState.CONFIRMED_ONLINE)
        _phase.value = when (rideStage(ride.status)) {
            RideStage.MATCHING -> BookingPhase.FINDING_DRIVER
            RideStage.DRIVER_FOUND, RideStage.DRIVER_ARRIVED -> BookingPhase.ACTIVE_TRIP
            // Keeps the debug-only "complete trip" shortcut from being undone.
            RideStage.ON_TRIP ->
                if (_phase.value == BookingPhase.PAYMENT || _phase.value == BookingPhase.RATING) _phase.value
                else BookingPhase.ACTIVE_TRIP
            // Never step back from rating once payment was confirmed.
            RideStage.COMPLETED ->
                if (_phase.value == BookingPhase.RATING || _phase.value == BookingPhase.DONE) _phase.value
                else BookingPhase.PAYMENT
            RideStage.CANCELLED, RideStage.NO_DRIVER -> BookingPhase.IDLE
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
        if (_confirmingPayment.value) return
        _confirmingPayment.value = true
        viewModelScope.launch {
            try {
                val ride = _currentRide.value ?: run { onDone(false); return@launch }
                val result = repository.confirmCashPaymentForRide(ride)
                // The rider may have moved to another ride while we waited.
                if (_currentRide.value?.id != ride.id) return@launch
                // Paid / AlreadyPaid are both the SERVER's confirmation.
                val ok = result.isConfirmed
                _paymentConfirmed.value = ok
                _paymentError.value = when (result) {
                    is PaymentResult.Paid, is PaymentResult.AlreadyPaid -> null
                    is PaymentResult.NetworkFailure -> "payment_network"
                    is PaymentResult.NotCash -> "payment_not_cash"
                    is PaymentResult.Rejected -> "payment_rejected"
                }
                if (ok) _phase.value = BookingPhase.RATING
                onDone(ok)
            } finally {
                _confirmingPayment.value = false
            }
        }
    }

    private val _paymentError = MutableStateFlow<String?>(null)
    /** payment_network (retry) | payment_rejected | payment_not_cash | null. */
    val paymentError: StateFlow<String?> = _paymentError.asStateFlow()

    private val _confirmingPayment = MutableStateFlow(false)
    val confirmingPayment: StateFlow<Boolean> = _confirmingPayment.asStateFlow()

    private val _alreadyRated = MutableStateFlow(false)
    /** True once the server reports this trip is already rated by the user. */
    val alreadyRated: StateFlow<Boolean> = _alreadyRated.asStateFlow()

    /**
     * Called when the rating screen opens (also on a reopened completed ride):
     * asks the server whether this trip is already rated so a second rating is
     * never offered. Unknown (offline) leaves the form available; the server
     * still rejects a duplicate with 409.
     */
    fun checkAlreadyRated() {
        viewModelScope.launch {
            val ride = _currentRide.value ?: return@launch
            val tripId = tripIdForRide(ride) ?: return@launch
            if (repository.hasRatedTrip(tripId) == true && _currentRide.value?.id == ride.id) {
                _alreadyRated.value = true
            }
        }
    }

    private val _submittingRating = MutableStateFlow(false)
    val submittingRating: StateFlow<Boolean> = _submittingRating.asStateFlow()

    /**
     * Refreshes the current ride. Without a server-known current ride it
     * looks up GET /trips/active. Called from cancellable screen loops.
     */
    fun refreshActiveTrip() {
        viewModelScope.launch {
            if (_currentRide.value?.syncState == SyncState.CONFIRMED_ONLINE) {
                refreshCurrentRide()
                return@launch
            }
            val trip = repository.getActiveTrip() ?: return@launch
            val rideId = trip.rideId ?: return@launch
            repository.getRide(rideId)?.let { adoptRide(it) }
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
        if (_submittingRating.value) return
        _submittingRating.value = true
        viewModelScope.launch {
            try {
                val ride = _currentRide.value ?: run { onDone(false); return@launch }
                val tripId = tripIdForRide(ride)
                if (tripId == null) {
                    _errorMessage.value = "rating_no_trip"
                    onDone(false)
                    return@launch
                }
                _errorMessage.value = null
                when (repository.submitTripRating(tripId, stars, comment)) {
                    is RatingResult.Accepted -> {
                        _phase.value = BookingPhase.DONE
                        onDone(true)
                    }
                    is RatingResult.AlreadyRated -> {
                        // The server already has this user's rating: never a
                        // second one, and not shown as a fresh success.
                        _alreadyRated.value = true
                        onDone(false)
                    }
                    is RatingResult.Queued -> {
                        _errorMessage.value = "rating_queued"
                        onDone(false)
                    }
                    is RatingResult.Rejected -> {
                        _errorMessage.value = "rating_rejected"
                        onDone(false)
                    }
                }
            } finally {
                _submittingRating.value = false
            }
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
        _paymentConfirmed.value = false
        _alreadyRated.value = false
        _paymentError.value = null
        _rideRefreshFailed.value = false
        _phase.value = BookingPhase.IDLE
        adoptRide(ride)
        return dz.kherja.app.ui.navigation.Routes.forRide(ride.status)
    }

    fun refreshHistory() {
        viewModelScope.launch { repository.refreshHistoryFromServer() }
    }
}
