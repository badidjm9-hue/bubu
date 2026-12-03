package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.LocationService
import dz.kherja.app.data.model.DocumentType
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.Document
import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.DriverRequest
import dz.kherja.app.data.model.Rating
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.Trip
import dz.kherja.app.data.model.TripStatus
import dz.kherja.app.data.model.VehicleInput
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.repository.DriverRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Driver state (mirrors iOS DriverViewModel). The driver profile starts
 * NULL (loading / empty state) — never invented demo data. Going online is
 * gated on the server approval status: unapproved drivers are refused
 * with an error, and a 403 from POST /drivers/online surfaces the same way.
 */
class DriverViewModel(
    private val repository: DriverRepository,
    private val locationService: LocationService? = null
) : ViewModel() {
    /** Glass redesign: typed-error API access (commission gate). Set by the wiring; null in plain unit/preview use. */
    var work: dz.kherja.app.data.repository.DriverWorkRepository? = null

    private val _commissionOverdue = MutableStateFlow<Double?>(null)
    /** Overdue weekly commission (DZD) when go-online was refused by the commission gate, else null. */
    val commissionOverdue: StateFlow<Double?> = _commissionOverdue.asStateFlow()

    private val _onlineBusy = MutableStateFlow(false)
    val onlineBusy: StateFlow<Boolean> = _onlineBusy.asStateFlow()

    private val _isOnline = MutableStateFlow(false)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _driver = MutableStateFlow<DriverProfile?>(null)
    val driver: StateFlow<DriverProfile?> = _driver.asStateFlow()

    private val _onlineError = MutableStateFlow<String?>(null)
    /** "approval_blocked" when go-online is refused for lack of approval, else null. */
    val onlineError: StateFlow<String?> = _onlineError.asStateFlow()

    private val _driverRatings = MutableStateFlow<List<Rating>>(emptyList())
    /** Ratings received by this driver (shown on the profile screen). */
    val driverRatings: StateFlow<List<Rating>> = _driverRatings.asStateFlow()

    fun loadDriverRatings() {
        viewModelScope.launch {
            val id = _driver.value?.id ?: _driver.value?.userId ?: return@launch
            _driverRatings.value = repository.listRatings(targetType = "driver", targetId = id)
        }
    }

    private val _activeRide = MutableStateFlow<RideRequest?>(null)
    val activeRide: StateFlow<RideRequest?> = _activeRide.asStateFlow()

    private val _activeTrip = MutableStateFlow<Trip?>(null)
    val activeTrip: StateFlow<Trip?> = _activeTrip.asStateFlow()

    /** Set when a trip-status advance is rejected by the server (e.g. an
     * illegal transition, 409). The UI shows it; the trip stays put. */
    private val _tripError = MutableStateFlow<String?>(null)
    val tripError: StateFlow<String?> = _tripError.asStateFlow()

    private val _approvalStatus = MutableStateFlow(DriverApprovalStatus.PENDING_DOCUMENTS)
    val approvalStatus: StateFlow<DriverApprovalStatus> = _approvalStatus.asStateFlow()

    private val _registrationDone = MutableStateFlow(false)
    val registrationDone: StateFlow<Boolean> = _registrationDone.asStateFlow()

    /**
     * Driver approval flow (user 2026-12-01): vehicle type is chosen FIRST
     * in registration, the document list adapts to it, and a human admin
     * reviews the documents manually (ACCEPT / REJECT with a reason).
     * The driver stays PENDING and cannot go online or receive requests
     * until approved; the rejection reason is shown in the app.
     */
    enum class DriverRole { RIDE_DELIVERY, COURIER }

    private val _driverRole = MutableStateFlow(DriverRole.RIDE_DELIVERY)
    val driverRole: StateFlow<DriverRole> = _driverRole.asStateFlow()
    fun setDriverRole(role: DriverRole) { _driverRole.value = role }

    /** Vehicle type picked FIRST in registration; documents adapt to it. */
    private val _registrationVehicleType = MutableStateFlow(VehicleType.CAR)
    val registrationVehicleType: StateFlow<VehicleType> = _registrationVehicleType.asStateFlow()

    /** Driving licence number entered in registration. */
    private val _licenceNumber = MutableStateFlow("")
    val licenceNumber: StateFlow<String> = _licenceNumber.asStateFlow()
    fun setLicenceNumber(value: String) { _licenceNumber.value = value }

    /** Rejection reason from the manual admin review (approval-status). */
    private val _rejectionReason = MutableStateFlow<String?>(null)
    val rejectionReason: StateFlow<String?> = _rejectionReason.asStateFlow()

    /** True once the driver pressed "Submit for review" with all required documents uploaded. */
    private val _submittedForReview = MutableStateFlow(false)
    val submittedForReview: StateFlow<Boolean> = _submittedForReview.asStateFlow()

    /**
     * Required documents for the chosen vehicle (manual admin review).
     * Car: ID + driving licence + vehicle card/registration + insurance.
     * Moto: ID + driving licence + moto registration/card (no car-style
     * insurance requirement). The admin lock is "ALL *required* documents
     * verified" — optional documents never block review.
     */
    fun requiredDocuments(vehicleType: VehicleType): List<DocumentType> = when (vehicleType) {
        VehicleType.CAR -> listOf(
            DocumentType.NATIONAL_ID,
            DocumentType.DRIVING_LICENCE,
            DocumentType.VEHICLE_REGISTRATION,
            DocumentType.INSURANCE
        )
        VehicleType.MOTORCYCLE -> listOf(
            DocumentType.NATIONAL_ID,
            DocumentType.DRIVING_LICENCE,
            DocumentType.VEHICLE_REGISTRATION
        )
    }

    fun optionalDocuments(vehicleType: VehicleType): List<DocumentType> = when (vehicleType) {
        VehicleType.CAR -> listOf(DocumentType.PROFILE_PHOTO)
        VehicleType.MOTORCYCLE -> listOf(DocumentType.INSURANCE, DocumentType.PROFILE_PHOTO)
    }

    fun requiredDocumentsUploaded(documents: List<Document>, vehicleType: VehicleType): Boolean {
        val uploaded = documents.map { it.type }.toSet()
        return requiredDocuments(vehicleType).all { it in uploaded }
    }

    /** Marks the file submitted for manual review and re-reads the status. */
    fun submitForReview() {
        _submittedForReview.value = true
        refreshApproval()
    }

    /** Re-reads GET /drivers/approval-status (status + rejection reason). */
    fun refreshApproval() {
        viewModelScope.launch {
            repository.getApprovalStatus()?.let {
                _approvalStatus.value = it.status
                _rejectionReason.value = it.rejectionReason
            }
            repository.getProfile()?.let {
                _driver.value = it
                if (it.rejectionReason != null) _rejectionReason.value = it.rejectionReason
            }
        }
    }

    val requests = repository.requests
    val earnings = repository.earnings

    /**
     * Approval gate: going online first checks GET /drivers/approval-status.
     * Unapproved drivers are refused (error shown on the dashboard) and the
     * server is never asked. When the status cannot be checked (offline),
     * the toggle still queues the change — the server enforces approval on
     * replay and a 403 surfaces as the same error. The switch flips only
     * when the repository confirms (live or queued).
     */
    fun toggleOnline() {
        viewModelScope.launch {
            val next = !_isOnline.value
            _onlineBusy.value = true
            try {
            if (next) {
                val c = work?.commission()?.okOrNull
                if (c != null && c.blocked) { _commissionOverdue.value = c.overdueDzd; _onlineError.value = null; return@launch }
                _commissionOverdue.value = null
                val approval = repository.getApprovalStatus()
                if (approval != null && approval.status != DriverApprovalStatus.APPROVED) {
                    _approvalStatus.value = approval.status
                    _rejectionReason.value = approval.rejectionReason
                    _onlineError.value = "approval_blocked"
                    return@launch
                }
            }
            val ok = repository.setOnline(next)
            if (ok) {
                _isOnline.value = next
                _onlineError.value = null
                if (next) startLocationTracking() else stopLocationTracking()
            } else {
                // A refused go-online can be the commission gate (403 COMMISSION_OVERDUE) rather than approval.
                val c = if (next) work?.commission()?.okOrNull else null
                if (c != null && c.blocked) { _commissionOverdue.value = c.overdueDzd } else _onlineError.value = "approval_blocked"
            }
            } finally { _onlineBusy.value = false }
        }
    }

    /**
     * Continuous driver location: subscribes to Fused Location Provider
     * updates and sends each fix to POST /drivers/location (best-effort,
     * only while online — the repository guards on connectivity). Call when
     * the driver goes online and location permission is granted.
     */
    fun startLocationTracking() {
        val service = locationService ?: return
        service.startLocationUpdates { location ->
            viewModelScope.launch {
                repository.updateLocation(location.latitude, location.longitude)
            }
        }
    }

    fun stopLocationTracking() {
        locationService?.stopLocationUpdates()
    }

    override fun onCleared() {
        stopLocationTracking()
        super.onCleared()
    }

    fun refresh() {
        viewModelScope.launch {
            repository.refreshRequests()
            repository.refreshEarnings()
            repository.getApprovalStatus()?.let {
                _approvalStatus.value = it.status
                _rejectionReason.value = it.rejectionReason
            }
            repository.getProfile()?.let {
                _driver.value = it
                if (!_onlineBusy.value) _isOnline.value = it.isOnline
                if (it.rejectionReason != null) _rejectionReason.value = it.rejectionReason
            }
            work?.commission()?.okOrNull?.let { _commissionOverdue.value = if (it.blocked) it.overdueDzd else null }
        }
    }

    fun accept(request: DriverRequest) {
        viewModelScope.launch {
            val trip = repository.accept(request)
            // Only set the active ride when the server actually confirmed
            // the accept (trip != null). A failed/offline accept returns
            // null — setting _activeRide then left a stale ride behind
            // while _activeTrip stayed null.
            if (trip != null) {
                _activeRide.value = request.ride
                _activeTrip.value = trip
            }
        }
    }

    private val _tripBusy = MutableStateFlow(false)
    val tripBusy: StateFlow<Boolean> = _tripBusy.asStateFlow()

    /** Adopts a ride the server confirmed as accepted (accept for any kind goes through DriverGlassViewModel). */
    fun adoptAcceptedRide(ride: RideRequest?, trip: Trip) { _activeRide.value = ride; _activeTrip.value = trip; _tripError.value = null }

    /** Restores the in-progress trip after a restart (GET /trips/active + GET /rides/{id}). */
    fun restoreActiveTrip(onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val w = work ?: run { onDone(false); return@launch }
            val t = w.activeTrip().okOrNull
            if (t != null && t.status != TripStatus.COMPLETED && t.status != TripStatus.CANCELLED) {
                _activeTrip.value = t
                _activeRide.value = t.rideId?.let { w.getRide(it).okOrNull }
                onDone(true)
            } else onDone(false)
        }
    }

    /** Walks the server's trip steps until [target] (matched → driver_en_route → arrived → in_progress). Stops on the first refusal. */
    fun advanceTo(target: TripStatus, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            var trip = _activeTrip.value ?: run { onDone(false); return@launch }
            _tripBusy.value = true
            try {
                while (trip.status != target) {
                    val next = nextTripStatus(trip) ?: break
                    val updated = repository.advanceTrip(trip, next) ?: run { _tripError.value = "trip_advance_failed"; onDone(false); return@launch }
                    trip = updated; _activeTrip.value = updated
                }
                _tripError.value = null; onDone(true)
            } finally { _tripBusy.value = false }
        }
    }

    /** Finishes the trip (every remaining server step) and reports success; the local trip is cleared only on success. */
    fun finishTrip(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            var trip = _activeTrip.value ?: run { onDone(false); return@launch }
            _tripBusy.value = true
            try {
                while (true) {
                    val next = nextTripStatus(trip) ?: break
                    val updated = repository.advanceTrip(trip, next) ?: run { _tripError.value = "trip_advance_failed"; onDone(false); return@launch }
                    trip = updated; _activeTrip.value = updated
                }
                _tripError.value = null; _activeRide.value = null; _activeTrip.value = null; onDone(true)
            } finally { _tripBusy.value = false }
        }
    }

    /** Driver cancels the ride (POST /rides/{id}/cancel) and drops the local trip on success. */
    fun cancelActiveRide(onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val id = _activeRide.value?.id ?: _activeTrip.value?.rideId ?: run { onDone(false); return@launch }
            val ok = work?.cancelRide(id) is dz.kherja.app.data.repository.DResult.Ok
            if (ok) { _activeRide.value = null; _activeTrip.value = null }
            onDone(ok)
        }
    }

    fun decline(request: DriverRequest) {
        viewModelScope.launch { repository.decline(request) }
    }

    /** Driver counter-offer on a passenger's proposed price (POST /rides/{id}/counter-offer). */
    fun counterOffer(rideId: String, counterFare: Double, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val offer = repository.counterOffer(rideId, counterFare)
            onDone(offer != null)
        }
    }

    /** Driver accepts the passenger's proposed price as-is (ride becomes `accepted`). */
    fun acceptPassengerOffer(rideId: String, offerId: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ride = repository.acceptPassengerOffer(rideId, offerId)
            if (ride != null) _activeRide.value = ride
            onDone(ride != null)
        }
    }

    fun register(vehicle: VehicleInput) {
        _registrationVehicleType.value = vehicle.type
        viewModelScope.launch {
            val profile = repository.registerDriver(vehicle)
            if (profile != null) {
                _driver.value = profile
                _approvalStatus.value = profile.approvalStatus
                _registrationDone.value = true
            }
        }
    }

    fun advanceTrip(status: TripStatus) {
        viewModelScope.launch {
            val trip = _activeTrip.value ?: return@launch
            // Server rejection (null) must NOT clear the trip: previously
            // the COMPLETED branch cleared the local trip even when the
            // server refused the transition, so the trip vanished while
            // still active server-side.
            val updated = repository.advanceTrip(trip, status)
                ?: run { _tripError.value = "trip_advance_failed"; return@launch }
            _tripError.value = null
            _activeTrip.value = updated
            if (status == TripStatus.COMPLETED) {
                _activeRide.value = null
                _activeTrip.value = null
            }
        }
    }

    fun completeTrip() {
        viewModelScope.launch {
            // Walk the server's step order (matched → driver_en_route →
            // arrived → in_progress → completed), one POST /trips/{id}/status
            // per step — like iOS completeTrip() (Phase 4 R7). A single
            // COMPLETED transition from an early state 409s, so the trip is
            // only cleared after the server confirms every step; the first
            // rejected step leaves the trip at its last confirmed status.
            var trip = _activeTrip.value ?: return@launch
            while (true) {
                val next = nextTripStatus(trip) ?: break
                val updated = repository.advanceTrip(trip, next)
                    ?: run { _tripError.value = "trip_advance_failed"; return@launch }
                trip = updated
                _activeTrip.value = updated
            }
            _tripError.value = null
            _activeRide.value = null
            _activeTrip.value = null
        }
    }

    /** Next trip status after the current one (mirrors iOS nextTripStatus). */
    private fun nextTripStatus(trip: Trip): TripStatus? = when (trip.status) {
        TripStatus.MATCHED -> TripStatus.DRIVER_EN_ROUTE
        TripStatus.DRIVER_EN_ROUTE -> TripStatus.ARRIVED
        TripStatus.ARRIVED -> TripStatus.IN_PROGRESS
        TripStatus.IN_PROGRESS -> TripStatus.COMPLETED
        TripStatus.COMPLETED, TripStatus.CANCELLED -> null
    }

    /** Camera upload: the TakePicturePreview bitmap is compressed to JPEG and uploaded like a gallery file. */
    suspend fun uploadDocumentBitmap(type: DocumentType, bitmap: android.graphics.Bitmap): Boolean {
        return try {
            val stream = java.io.ByteArrayOutputStream()
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, stream)
            repository.uploadDocumentBytes(type, stream.toByteArray()) != null
        } catch (e: Exception) {
            false
        }
    }

    suspend fun uploadDocument(type: DocumentType, uri: android.net.Uri): Boolean =
        repository.uploadDocument(type, uri) != null

    suspend fun listDocuments() = repository.listDocuments()

    suspend fun requestWithdrawal(amountDzd: Double, method: String, accountReference: String?) =
        repository.requestWithdrawal(amountDzd, method, accountReference)
}
