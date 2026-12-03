package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.PassengerOfferThread
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.repository.RideRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Passenger side of the multi-driver negotiation: polls GET /rides/{id}/driver-offers every 2.5 s and answers each driver's
 * thread independently (accept / counter / reject). The first successful accept makes the ride agreed ([agreedRide]);
 * a 409/410 simply refreshes the list.
 */
class DriverOffersViewModel(private val repository: RideRepository) : ViewModel() {
    private val _threads = MutableStateFlow<List<PassengerOfferThread>>(emptyList())
    val threads: StateFlow<List<PassengerOfferThread>> = _threads.asStateFlow()
    private val _rideStatus = MutableStateFlow<String?>(null)
    val rideStatus: StateFlow<String?> = _rideStatus.asStateFlow()
    private val _passengerFare = MutableStateFlow<Double?>(null)
    val passengerFare: StateFlow<Double?> = _passengerFare.asStateFlow()
    private val _busyThreads = MutableStateFlow<Set<String>>(emptySet())
    val busyThreads: StateFlow<Set<String>> = _busyThreads.asStateFlow()
    private val _agreedRide = MutableStateFlow<RideRequest?>(null)
    val agreedRide: StateFlow<RideRequest?> = _agreedRide.asStateFlow()
    /** Last action outcome for the UI: "stale" (list refreshed), "bounds" (fare out of 50-300%), "failed", or null. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() { _message.value = null }
    fun clearAgreed() { _agreedRide.value = null }

    /** Poll until the caller's coroutine is cancelled (LaunchedEffect on the ride id). */
    suspend fun poll(rideId: String, everyMs: Long = 2_500L) {
        while (true) {
            refresh(rideId)
            delay(everyMs)
        }
    }

    suspend fun refresh(rideId: String) {
        try {
            val r = repository.listDriverOffers(rideId) ?: return
            _threads.value = r.data
            _rideStatus.value = r.rideStatus
            _passengerFare.value = r.passengerFareDzd
        } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }

    private fun mark(id: String, busy: Boolean) { _busyThreads.value = if (busy) _busyThreads.value + id else _busyThreads.value - id }

    fun accept(rideId: String, thread: PassengerOfferThread) = act(rideId, thread.id) {
        val r = repository.acceptDriverOffer(thread.id)
        if (r.ok) { _agreedRide.value = r.ride; _message.value = null } else _message.value = if (r.stale) "stale" else "failed"
    }

    fun counter(rideId: String, thread: PassengerOfferThread, fareDzd: Double) = act(rideId, thread.id) {
        val r = repository.counterDriverOffer(thread.id, fareDzd, thread.version)
        _message.value = when { r.ok -> null; r.stale -> "stale"; r.outOfBounds -> "bounds"; else -> "failed" }
    }

    fun reject(rideId: String, thread: PassengerOfferThread) = act(rideId, thread.id) {
        val r = repository.rejectDriverOffer(thread.id)
        _message.value = when { r.ok -> null; r.stale -> "stale"; else -> "failed" }
    }

    private fun act(rideId: String, id: String, block: suspend () -> Unit) {
        if (id in _busyThreads.value) return
        viewModelScope.launch { mark(id, true); try { block() } finally { mark(id, false); refresh(rideId) } }
    }

    companion object {
        /** Thread statuses where the passenger can still act. */
        fun isOpen(status: String) = status == "pending" || status == "countered" || status == "driver_accepted"
        /** Accept is allowed only when the DRIVER spoke last (a driver_accepted thread included). */
        fun canAccept(t: PassengerOfferThread) = isOpen(t.status) && (t.lastActor == "driver" || t.status == "driver_accepted")
    }
}
