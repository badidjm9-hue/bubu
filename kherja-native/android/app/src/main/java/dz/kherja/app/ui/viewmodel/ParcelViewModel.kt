package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.Parcel
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.ParcelTrackingResponse
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.repository.ParcelRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Parcel booking + 7-stage tracking (mirrors iOS ParcelViewModel). */
class ParcelViewModel(private val repository: ParcelRepository) : ViewModel() {
    private val _recipientName = MutableStateFlow("")
    val recipientName: StateFlow<String> = _recipientName.asStateFlow()
    fun setRecipientName(v: String) { _recipientName.value = v }

    private val _recipientPhone = MutableStateFlow("")
    val recipientPhone: StateFlow<String> = _recipientPhone.asStateFlow()
    fun setRecipientPhone(v: String) { _recipientPhone.value = v }

    private val _description = MutableStateFlow("")
    val description: StateFlow<String> = _description.asStateFlow()
    fun setDescription(v: String) { _description.value = v }

    private val _weightKg = MutableStateFlow(0.5f)
    val weightKg: StateFlow<Float> = _weightKg.asStateFlow()
    fun setWeightKg(v: Float) { _weightKg.value = v.coerceIn(0.1f, 30f) }

    private val _size = MutableStateFlow(ParcelSize.MEDIUM)
    val size: StateFlow<ParcelSize> = _size.asStateFlow()
    fun setSize(v: ParcelSize) { _size.value = v }

    private val _pickup = MutableStateFlow(Place(""))
    val pickup: StateFlow<Place> = _pickup.asStateFlow()
    fun setPickup(v: Place) { _pickup.value = v }

    private val _destination = MutableStateFlow(Place(""))
    val destination: StateFlow<Place> = _destination.asStateFlow()
    fun setDestination(v: Place) { _destination.value = v }

    /** Server estimate only (POST /parcels/estimate). 0 = no estimate yet — never an invented default price. */
    private val _estimatedPriceDzd = MutableStateFlow(0.0)
    val estimatedPriceDzd: StateFlow<Double> = _estimatedPriceDzd.asStateFlow()

    private val _bookedParcel = MutableStateFlow<Parcel?>(null)
    val bookedParcel: StateFlow<Parcel?> = _bookedParcel.asStateFlow()

    private val _tracking = MutableStateFlow<ParcelTrackingResponse?>(null)
    val tracking: StateFlow<ParcelTrackingResponse?> = _tracking.asStateFlow()

    val parcels = repository.observeParcels()

    private val _serverParcels = MutableStateFlow<List<Parcel>>(emptyList())
    /** Parcels loaded from the server (GET /parcels), not just the Room cache. */
    val serverParcels: StateFlow<List<Parcel>> = _serverParcels.asStateFlow()

    /** Loads the parcel list from the server into [serverParcels]. */
    fun refreshParcels() {
        viewModelScope.launch {
            _serverParcels.value = try {
                // An unstubbed Mockito mock of a suspend function returns
                // null at runtime (the JVM return type is Object), despite
                // the non-null Kotlin signature — never assign it raw to a
                // non-nullable StateFlow: in Paparazzi a crashing effect
                // disposes the composition and the snapshot comes out as a
                // blank white PNG (build #15 parcel_booking).
                (repository.listParcels() as List<Parcel>?) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    /** Cancels a parcel server-side; returns true only on server confirmation. */
    suspend fun cancelParcel(parcel: Parcel): Boolean {
        val cancelled = repository.cancelParcel(parcel.id) ?: return false
        _bookedParcel.value = cancelled
        refreshParcels()
        return true
    }

    private val _estimateState = MutableStateFlow("idle")
    /** idle | loading | ok | error — the price is only meaningful when "ok" (server estimate). */
    val estimateState: StateFlow<String> = _estimateState.asStateFlow()

    private var estimateJob: kotlinx.coroutines.Job? = null

    fun refreshEstimate() {
        estimateJob?.cancel()
        estimateJob = viewModelScope.launch {
            _estimateState.value = "loading"
            val estimate = repository.estimate(_pickup.value, _destination.value, _size.value, _weightKg.value.toDouble())
            if (estimate != null) { _estimatedPriceDzd.value = estimate.priceDzd; _estimateState.value = "ok" }
            else _estimateState.value = "error"
        }
    }

    /** Clears the form for a new parcel. */
    fun resetForm() {
        _recipientName.value = ""; _recipientPhone.value = ""; _description.value = ""; _weightKg.value = 0.5f
        _destination.value = Place(""); _size.value = ParcelSize.MEDIUM; _estimateState.value = "idle"; _estimatedPriceDzd.value = 0.0; _bookedParcel.value = null; _tracking.value = null
    }

    private val _booking = MutableStateFlow(false)
    val booking: StateFlow<Boolean> = _booking.asStateFlow()
    private val _bookFailed = MutableStateFlow(false)
    val bookFailed: StateFlow<Boolean> = _bookFailed.asStateFlow()

    private val _cancelling = MutableStateFlow(false)
    val cancelling: StateFlow<Boolean> = _cancelling.asStateFlow()
    fun setCancelling(v: Boolean) { _cancelling.value = v }

    private val _womenNotAllowed = MutableStateFlow(false)
    /** The server refused the women-driver option (403): the form shows why and switches it off. */
    val womenNotAllowed: StateFlow<Boolean> = _womenNotAllowed.asStateFlow()
    fun clearWomenNotAllowed() { _womenNotAllowed.value = false }

    fun book(preferFemaleDriver: Boolean = false, onBooked: () -> Unit = {}) {
        viewModelScope.launch {
            // Price must come from the server estimate: never book on a client-side default.
            if (_estimateState.value != "ok" || _estimatedPriceDzd.value <= 0.0) { _bookFailed.value = true; return@launch }
            _booking.value = true; _bookFailed.value = false
            _bookedParcel.value = repository.book(
                pickup = _pickup.value,
                destination = _destination.value,
                recipientName = _recipientName.value,
                recipientPhone = _recipientPhone.value,
                size = _size.value,
                weightKg = _weightKg.value.toDouble(),
                description = _description.value.ifBlank { null },
                priceDzd = _estimatedPriceDzd.value,
                preferFemaleDriver = preferFemaleDriver
            )
            _booking.value = false
            if (_bookedParcel.value?.syncState == dz.kherja.app.data.model.SyncState.SYNC_FAILED) {
                if (_bookedParcel.value?.errorCode in dz.kherja.app.data.api.ApiCodes.FEMALE_NOT_ALLOWED) _womenNotAllowed.value = true else _bookFailed.value = true
                return@launch
            }
            onBooked()
        }
    }

    /**
     * Deep-link target (Phase 5): loads a parcel by id and makes it the
     * tracked parcel. Returns false when it cannot be loaded (unknown id
     * / offline) — the caller then stays on the parcel screen.
     */
    suspend fun openParcel(id: String): Boolean {
        val parcel = repository.getParcel(id) ?: return false
        _bookedParcel.value = parcel
        refreshTracking()
        return true
    }

    fun refreshTracking() {
        viewModelScope.launch {
            val id = _bookedParcel.value?.id ?: return@launch
            _tracking.value = repository.tracking(id)
        }
    }

    /**
     * Returns true only when the server confirms the PIN. Offline returns
     * false and queues the confirmation — delivery is NOT claimed.
     * `pinConfirmQueued` tells the UI which failure it was: queued (offline)
     * vs rejected (wrong PIN online).
     */
    val pinConfirmQueued: Boolean get() = repository.lastConfirmQueued

    suspend fun confirmDelivery(pin: String): Boolean {
        val id = _bookedParcel.value?.id ?: return false
        return repository.confirmDelivery(id, pin)
    }
}
