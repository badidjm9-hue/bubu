package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.PaymentResult
import dz.kherja.app.data.repository.RatingResult
import dz.kherja.app.data.repository.RideRepository
import kotlinx.coroutines.ensureActive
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

    // Pickup and destination start EMPTY (no demo places): the pickup is filled from the phone's GPS on the
    // "Where to?" screen, the destination is chosen by the passenger. An empty addressText means "not chosen yet".
    private val _pickup = MutableStateFlow(Place(""))
    val pickup: StateFlow<Place> = _pickup.asStateFlow()
    fun setPickup(place: Place) { _pickup.value = place; _pickupIsGps.value = false }

    private val _pickupIsGps = MutableStateFlow(false)
    /** True while the pickup is the phone's current GPS position (the default) rather than a place the passenger chose. */
    val pickupIsGps: StateFlow<Boolean> = _pickupIsGps.asStateFlow()
    fun setGpsPickup(place: Place) { _pickup.value = place; _pickupIsGps.value = true }

    private val _locating = MutableStateFlow(false)
    /** True while the phone is getting a GPS fix for the pickup. */
    val locating: StateFlow<Boolean> = _locating.asStateFlow()
    private val _locateFailed = MutableStateFlow(false)
    /** True when the last GPS attempt gave no position (no permission, GPS off, no signal). */
    val locateFailed: StateFlow<Boolean> = _locateFailed.asStateFlow()

    /**
     * Fills the pickup from GPS in the ViewModel scope (so leaving the screen does not lose the answer):
     * [fix] returns the raw position (coordinates), [refine] may turn it into a street address — both optional steps
     * are supplied by the UI layer because the ViewModel holds no Context.
     */
    fun locatePickup(fix: suspend () -> Place?, refine: suspend (Place) -> Place? = { null }) {
        viewModelScope.launch {
            _locating.value = true; _locateFailed.value = false
            val p = fix()
            if (p == null) _locateFailed.value = true
            else {
                // Do not overwrite a pickup the passenger chose by hand while we were waiting for the fix.
                val manual = _pickup.value.addressText.isNotBlank() && !_pickupIsGps.value
                if (!manual) { setGpsPickup(p); refine(p)?.let { if (!_pickup.value.addressText.isBlank() && _pickupIsGps.value) setGpsPickup(it) } }
            }
            _locating.value = false
        }
    }

    private val _destination = MutableStateFlow(Place(""))
    val destination: StateFlow<Place> = _destination.asStateFlow()
    fun setDestination(place: Place) { _destination.value = place }

    private val _vehicleType = MutableStateFlow(VehicleType.CAR)
    val vehicleType: StateFlow<VehicleType> = _vehicleType.asStateFlow()
    /** Re-estimates (kept for callers that change the vehicle outside the confirm screen). */
    fun setVehicleType(type: VehicleType) {
        _vehicleType.value = type
        estimateFare()
    }
    /** Switches vehicle WITHOUT a network call: both vehicles are already estimated by [estimateFare]. */
    fun selectVehicle(type: VehicleType) { _vehicleType.value = type }

    /** Starts a clean request: forget the previous destination/estimates/error (the pickup is kept — it is the phone's GPS). */
    fun startNewRequest() {
        estimateJob?.cancel()
        _destination.value = Place("")
        _estimates.value = emptyList()
        _errorMessage.value = null
        if (_phase.value == BookingPhase.ESTIMATING || _phase.value == BookingPhase.IDLE) _phase.value = BookingPhase.IDLE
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

    private var estimateJob: kotlinx.coroutines.Job? = null
    private val _estimateFailed = MutableStateFlow(false)
    /** True when the last estimate came back empty (offline or server error) — the confirm screen shows Retry. */
    val estimateFailed: StateFlow<Boolean> = _estimateFailed.asStateFlow()

    /** Estimates BOTH vehicles for the current pickup → destination (server prices only). Older in-flight calls are cancelled. */
    fun estimateFare() {
        if (_pickup.value.addressText.isBlank() || _destination.value.addressText.isBlank()) return
        estimateJob?.cancel()
        estimateJob = viewModelScope.launch {
            _phase.value = BookingPhase.ESTIMATING
            _estimateFailed.value = false
            val result = repository.estimateAll(_pickup.value, _destination.value)
            kotlinx.coroutines.currentCoroutineContext().ensureActive() // a newer estimate replaced this one
            _estimates.value = result
            _estimateFailed.value = result.isEmpty()
            if (_phase.value == BookingPhase.ESTIMATING) _phase.value = BookingPhase.IDLE
        }
    }

    /**
     * After a process restart [currentRide] is empty although the server still holds an open request: look it up
     * so the passenger never loses a ride that is searching or on its way. No-op when a ride is already held.
     */
    fun restoreActiveRide() {
        if (_currentRide.value != null) return
        viewModelScope.launch {
            val open = repository.refreshHistoryFromServer().firstOrNull { it.status.isActive } ?: return@launch
            if (_currentRide.value == null) {
                _currentRide.value = open.copy(syncState = SyncState.CONFIRMED_ONLINE)
                _phase.value = if (open.status in OPEN_STATUSES) BookingPhase.FINDING_DRIVER else BookingPhase.ACTIVE_TRIP
            }
        }
    }

    companion object {
        /** Statuses in which the request is still looking for a driver (the waiting / offers screen). */
        val OPEN_STATUSES = setOf(dz.kherja.app.data.model.RideStatus.SEARCHING, dz.kherja.app.data.model.RideStatus.OFFERED, dz.kherja.app.data.model.RideStatus.COUNTER_OFFERED)
    }

    fun bookRide(
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        proposedFare: Double? = null,
        preferFemaleDriver: Boolean = false,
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
                proposedFare = proposedFare,
                preferFemaleDriver = preferFemaleDriver
            )
            // Server-rejected (SYNC_FAILED): surface the error instead of
            // failing silently — the FindingDriver screen shows it with a
            // retry. "sync_failed" is a sentinel mapped to a localised
            // string in the UI (ViewModels hold no Context).
            if (_currentRide.value?.syncState == SyncState.SYNC_FAILED) {
                _errorMessage.value = if (_currentRide.value?.errorCode in dz.kherja.app.data.api.ApiCodes.FEMALE_NOT_ALLOWED) "female_not_allowed" else "sync_failed"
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

    /**
     * A ride booked offline sits in the outbox with its local id. Once the outbox entry is gone (the server confirmed it)
     * the real ride is the passenger's newest open one: swap it in. Returns without touching anything while still queued.
     */
    fun resolvePendingRide() {
        val local = _currentRide.value?.takeIf { it.syncState == SyncState.PENDING_SYNC } ?: return
        viewModelScope.launch {
            if (repository.queuedRideFailed(local)) {
                val code = repository.queuedRideError(local)
                _currentRide.value = local.copy(syncState = SyncState.SYNC_FAILED).apply { errorCode = code }
                _errorMessage.value = if (code in dz.kherja.app.data.api.ApiCodes.FEMALE_NOT_ALLOWED) "female_not_allowed" else "sync_failed"
                return@launch
            }
            val real = repository.resolveQueuedRide(local) ?: return@launch
            if (_currentRide.value?.id == local.id) { _currentRide.value = real; _phase.value = if (real.status in OPEN_STATUSES) BookingPhase.FINDING_DRIVER else BookingPhase.ACTIVE_TRIP }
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
        _paymentError.value = null
        _alreadyRated.value = false
        _receipt.value = null
        _receiptState.value = "idle"
        _phase.value = BookingPhase.IDLE
    }

    private val _paymentConfirmed = MutableStateFlow(false)
    /** True only after the server confirms the cash payment for this ride. */
    val paymentConfirmed: StateFlow<Boolean> = _paymentConfirmed.asStateFlow()

    /**
     * Cash payment for the current ride: looks up the payment the server auto-created at trip completion (GET /rides/{id}/payment;
     * creates it only when none exists) and confirms the cash handover (POST /payments/{id}/confirm-cash). The phase advances to
     * RATING only on the SERVER's confirmation (Paid / AlreadyPaid) — rating without a confirmed payment is not possible. Digital
     * rides never count as paid here (digital is "coming soon").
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

    /** Asks the server whether this trip is already rated, so a second rating is never offered (unknown/offline leaves the form open). */
    fun checkAlreadyRated() {
        viewModelScope.launch {
            val ride = _currentRide.value ?: return@launch
            val tripId = tripIdForRide(ride) ?: return@launch
            if (repository.hasRatedTrip(tripId) == true && _currentRide.value?.id == ride.id) _alreadyRated.value = true
        }
    }

    private val _submittingRating = MutableStateFlow(false)
    val submittingRating: StateFlow<Boolean> = _submittingRating.asStateFlow()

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
                // DONE / success only when the SERVER recorded the rating; queued (offline/5xx) and rejected are not successes.
                when (repository.submitTripRating(tripId, stars, comment)) {
                    is RatingResult.Accepted -> { _phase.value = BookingPhase.DONE; onDone(true) }
                    is RatingResult.AlreadyRated -> { _alreadyRated.value = true; _errorMessage.value = "rating_already"; onDone(false) }
                    is RatingResult.Queued -> { _errorMessage.value = "rating_queued"; onDone(false) }
                    is RatingResult.Rejected -> { _errorMessage.value = "rating_rejected"; onDone(false) }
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
