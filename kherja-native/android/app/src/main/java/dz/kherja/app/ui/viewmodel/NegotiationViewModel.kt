package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.repository.RideRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Price negotiation (inDrive-style): the passenger proposes a price, drivers
 * counter-offer, and accepting an offer fixes the fare — the ride becomes
 * `accepted` at the agreed fare. Offers are polled from
 * GET /rides/{id}/offers while the ride is in `offered` / `counter_offered`.
 */
class NegotiationViewModel(private val repository: RideRepository) : ViewModel() {
    private val _offers = MutableStateFlow<List<RideOffer>>(emptyList())
    val offers: StateFlow<List<RideOffer>> = _offers.asStateFlow()

    private val _agreedRide = MutableStateFlow<RideRequest?>(null)
    val agreedRide: StateFlow<RideRequest?> = _agreedRide.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun loadOffers(rideId: String) {
        viewModelScope.launch { _offers.value = repository.listOffers(rideId) }
    }

    /**
     * Polls GET /rides/{id}/offers every 5s until the caller cancels the
     * coroutine (the FindingDriver screen launches this in a LaunchedEffect
     * keyed on the ride id, so leaving the screen stops the loop). The
     * first poll happens immediately, then after each delay.
     */
    suspend fun pollOffers(rideId: String) {
        while (true) {
            _offers.value = repository.listOffers(rideId)
            kotlinx.coroutines.delay(5_000L)
        }
    }

    /** Passenger (re-)proposes a price, then refreshes the offer list. */
    fun propose(rideId: String, proposedFare: Double) {
        viewModelScope.launch {
            repository.proposeOffer(rideId, proposedFare)
            _offers.value = repository.listOffers(rideId)
        }
    }

    /** Accept a driver counter-offer. On success the ride is agreed. */
    fun acceptOffer(rideId: String, offer: RideOffer) {
        viewModelScope.launch {
            val ride = repository.acceptOffer(rideId, offer.id)
            if (ride != null) {
                _agreedRide.value = ride
                _message.value = "accepted"
            } else {
                _message.value = "failed"
            }
            _offers.value = repository.listOffers(rideId)
        }
    }

    /**
     * Decline a driver counter-offer. The "declined" message is shown ONLY
     * when the server confirms it (`declineOffer` returns null on failure
     * or while offline — the decline is queued for sync, the offer stays
     * pending, and the UI must not report it as declined). Mirrors
     * `acceptOffer`, which already gates its message on a non-null ride.
     * A "failed" message renders as the generic error in the UI.
     */
    fun declineOffer(rideId: String, offer: RideOffer) {
        viewModelScope.launch {
            val ride = repository.declineOffer(rideId, offer.id)
            _offers.value = repository.listOffers(rideId)
            _message.value = if (ride != null) "declined" else "failed"
        }
    }

    fun clearAgreed() {
        _agreedRide.value = null
    }
}
