package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.GoodsDelivery
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.repository.GoodsRepository
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Goods delivery flow: category picker (food, parcel, clothes, documents),
 * pickup / dropoff, fare, then PIN confirmation. The delivery PIN is
 * returned ONLY at creation and shown to the sender — confirmation is
 * PIN-only. Offline bookings are queued, never shown as created.
 */
class GoodsViewModel(private val repository: GoodsRepository) : ViewModel() {
    private val _category = MutableStateFlow(GoodsCategory.FOOD)
    val category: StateFlow<GoodsCategory> = _category.asStateFlow()
    fun setCategory(category: GoodsCategory) { _category.value = category }

    private val _pickup = MutableStateFlow(Place(""))
    val pickup: StateFlow<Place> = _pickup.asStateFlow()
    fun setPickup(place: Place) { _pickup.value = place }

    private val _dropoff = MutableStateFlow(Place(""))
    val dropoff: StateFlow<Place> = _dropoff.asStateFlow()
    fun setDropoff(place: Place) { _dropoff.value = place }

    private val _description = MutableStateFlow("")
    val description: StateFlow<String> = _description.asStateFlow()
    fun setDescription(value: String) { _description.value = value }

    private val _weightKg = MutableStateFlow(1.0f)
    val weightKg: StateFlow<Float> = _weightKg.asStateFlow()
    fun setWeightKg(value: Float) { _weightKg.value = value.coerceIn(0.1f, 30f) }

    /** Not sent: the server prices goods deliveries (no invented client default). */
    private val _fare = MutableStateFlow(0.0)
    val fare: StateFlow<Double> = _fare.asStateFlow()
    fun setFare(value: Double) { _fare.value = value.coerceAtLeast(50.0) }

    private val _created = MutableStateFlow<GoodsDelivery?>(null)
    val created: StateFlow<GoodsDelivery?> = _created.asStateFlow()

    val deliveries = repository.deliveries
    val lastPin = repository.lastPin
    val lastError = repository.lastError

    fun book(paymentMethod: PaymentMethod = PaymentMethod.CASH, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _created.value = repository.create(
                category = _category.value,
                pickupAddress = _pickup.value.addressText,
                dropoffAddress = _dropoff.value.addressText,
                pickup = _pickup.value, dropoff = _dropoff.value,
                description = _description.value.ifBlank { null },
                weightKg = _weightKg.value.toDouble(),
                fare = null, // the server prices courier deliveries by distance; no app-side fare
                paymentMethod = paymentMethod
            )
            // `create` returns null on failure: only report completion when
            // a delivery actually exists. (No caller passes onDone today —
            // the UI reads `_created` — but the callback must never claim a
            // failed creation succeeded.)
            if (_created.value != null) onDone()
        }
    }

    fun refresh() {
        viewModelScope.launch { repository.refresh() }
    }

    private val _estimateState = MutableStateFlow("idle") // idle | loading | ok | error
    val estimateState: StateFlow<String> = _estimateState.asStateFlow()
    private val _estimate = MutableStateFlow<dz.kherja.app.data.model.GoodsEstimate?>(null)
    val estimate: StateFlow<dz.kherja.app.data.model.GoodsEstimate?> = _estimate.asStateFlow()
    private var estimateJob: kotlinx.coroutines.Job? = null

    /** Server price for the current form (older in-flight calls are cancelled). */
    fun refreshEstimate() {
        estimateJob?.cancel()
        estimateJob = viewModelScope.launch {
            _estimateState.value = "loading"
            val e = repository.estimate(_category.value, _pickup.value, _dropoff.value, _weightKg.value.toDouble())
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            _estimate.value = e; _estimateState.value = if (e != null) "ok" else "error"
        }
    }

    /** Starts an empty goods request (keeps the pickup, which defaults to the phone's GPS). */
    fun resetForm() {
        _created.value = null; _description.value = ""; _weightKg.value = 1.0f; _dropoff.value = Place(""); _estimate.value = null; _estimateState.value = "idle"
    }

    private val _selected = MutableStateFlow<GoodsDelivery?>(null)
    /** The delivery opened from the list (detail + tracking + PIN confirm). */
    val selected: StateFlow<GoodsDelivery?> = _selected.asStateFlow()

    /** Loads one delivery's detail from the server (GET /goods-deliveries/{id}). */
    fun selectDelivery(delivery: GoodsDelivery) {
        viewModelScope.launch {
            _selected.value = repository.getDelivery(delivery.id) ?: delivery
        }
    }

    fun clearSelected() {
        _selected.value = null
    }

    private val _confirmResult = MutableStateFlow<String?>(null)
    /** "confirmed" | "queued" (offline, will retry) | "failed" (server
     * rejected the PIN) after a PIN confirmation attempt, else null. */
    val confirmResult: StateFlow<String?> = _confirmResult.asStateFlow()

    /**
     * Confirms a goods delivery with its 4-digit PIN (POST
     * /goods-deliveries/{id}/confirm-delivery — live since Phase 2,
     * implemented in GoodsRepository.confirmDelivery). Returns true only
     * on server confirmation.
     */
    fun confirmDelivery(pin: String, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val delivery = _selected.value ?: _created.value ?: run { onDone(false); return@launch }
            val ok = repository.confirmDelivery(delivery.id, pin)
            _confirmResult.value = if (ok) "confirmed"
                else if (repository.lastConfirmQueued) "queued" else "failed"
            if (ok) _selected.value = repository.getDelivery(delivery.id) ?: delivery
            onDone(ok)
        }
    }

    fun clearCreated() {
        _created.value = null
        repository.clearPin()
    }
}
