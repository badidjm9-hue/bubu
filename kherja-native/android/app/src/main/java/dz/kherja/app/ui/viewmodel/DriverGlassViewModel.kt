package dz.kherja.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.AcceptedWork
import dz.kherja.app.data.repository.DResult
import dz.kherja.app.data.repository.DriverWorkRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A loadable value: skeleton while [loading], error+retry when [error] != null, otherwise [value]. */
data class Load<T>(val loading: Boolean = false, val value: T? = null, val error: DriverApiError? = null)

/** The job the driver is currently working on (besides rides, which live in DriverViewModel). */
sealed class ActiveJob {
    data class Goods(val goods: GoodsDelivery) : ActiveJob()
    data class ParcelJob(val parcel: Parcel) : ActiveJob()
    data class Food(val order: FoodOrder) : ActiveJob()
}

enum class CounterPhase { NONE, SENDING, WAITING, ACCEPTED, REJECTED, FAILED }

/** Glass driver state: commission, history, queue (rides/parcels/goods/food), delivery lifecycle and PIN confirmation. */
class DriverGlassViewModel(private val repo: DriverWorkRepository) : ViewModel() {
    val commission = MutableStateFlow(Load<CommissionSummary>(loading = true))
    private val _settlements = MutableStateFlow(Load<List<CommissionSettlement>>(loading = true)); val settlements: StateFlow<Load<List<CommissionSettlement>>> = _settlements.asStateFlow()
    private val _payments = MutableStateFlow(Load<List<CommissionPayment>>(loading = true)); val payments: StateFlow<Load<List<CommissionPayment>>> = _payments.asStateFlow()
    private val _settlement = MutableStateFlow(Load<CommissionSettlement>()); val settlement: StateFlow<Load<CommissionSettlement>> = _settlement.asStateFlow()
    private val _history = MutableStateFlow(Load<List<DriverHistoryItem>>(loading = true)); val history: StateFlow<Load<List<DriverHistoryItem>>> = _history.asStateFlow()
    private val _queue = MutableStateFlow(Load<DriverRequestsResponse>(loading = true)); val queue: StateFlow<Load<DriverRequestsResponse>> = _queue.asStateFlow()
    private val _food = MutableStateFlow(Load<List<FoodOrder>>(loading = true)); val food: StateFlow<Load<List<FoodOrder>>> = _food.asStateFlow()
    private val _earnings = MutableStateFlow(Load<EarningsSummary>(loading = true)); val earnings: StateFlow<Load<EarningsSummary>> = _earnings.asStateFlow()
    private val _withdrawals = MutableStateFlow(Load<List<Withdrawal>>(loading = true)); val withdrawals: StateFlow<Load<List<Withdrawal>>> = _withdrawals.asStateFlow()
    private val _active = MutableStateFlow<ActiveJob?>(null); val active: StateFlow<ActiveJob?> = _active.asStateFlow()
    private val _busy = MutableStateFlow(false); val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _error = MutableStateFlow<DriverApiError?>(null); val error: StateFlow<DriverApiError?> = _error.asStateFlow()
    private val _pinError = MutableStateFlow<String?>(null); val pinError: StateFlow<String?> = _pinError.asStateFlow()
    private val _pinLocked = MutableStateFlow(false); val pinLocked: StateFlow<Boolean> = _pinLocked.asStateFlow()
    private val _completed = MutableStateFlow<ActiveJob?>(null); val completed: StateFlow<ActiveJob?> = _completed.asStateFlow()
    private val _counter = MutableStateFlow(CounterPhase.NONE); val counter: StateFlow<CounterPhase> = _counter.asStateFlow()
    private val _counterFare = MutableStateFlow<Double?>(null); val counterFare: StateFlow<Double?> = _counterFare.asStateFlow()
    private val _submitted = MutableStateFlow<CommissionPayment?>(null); val submitted: StateFlow<CommissionPayment?> = _submitted.asStateFlow()
    private val _submitError = MutableStateFlow<String?>(null); val submitError: StateFlow<String?> = _submitError.asStateFlow()
    private val _today = MutableStateFlow(Load<EarningsSummary>(loading = true)); val today: StateFlow<Load<EarningsSummary>> = _today.asStateFlow()
    private val _week = MutableStateFlow(Load<EarningsSummary>(loading = true)); val week: StateFlow<Load<EarningsSummary>> = _week.asStateFlow()
    private val _unread = MutableStateFlow(0); val unread: StateFlow<Int> = _unread.asStateFlow()
    private val _docs = MutableStateFlow(Load<List<Document>>(loading = true)); val docs: StateFlow<Load<List<Document>>> = _docs.asStateFlow()
    private val _offers = MutableStateFlow<List<RideOffer>>(emptyList()); val offers: StateFlow<List<RideOffer>> = _offers.asStateFlow()
    private val _ratingDone = MutableStateFlow(false); val ratingDone: StateFlow<Boolean> = _ratingDone.asStateFlow()
    private val _threads = MutableStateFlow(Load<List<DriverOfferThread>>(loading = true)); val threads: StateFlow<Load<List<DriverOfferThread>>> = _threads.asStateFlow()
    private val _negoBusy = MutableStateFlow(false); val negoBusy: StateFlow<Boolean> = _negoBusy.asStateFlow()
    private val _negoError = MutableStateFlow<DriverApiError?>(null); val negoError: StateFlow<DriverApiError?> = _negoError.asStateFlow()
    private val _acceptedRide = MutableStateFlow<Trip?>(null); val acceptedRide: StateFlow<Trip?> = _acceptedRide.asStateFlow()

    private fun <T> MutableStateFlow<Load<T>>.set(r: DResult<T>) {
        value = when (r) { is DResult.Ok -> Load(false, r.value, null); is DResult.Err -> Load(false, value.value, r.error) }
    }
    private fun <T> MutableStateFlow<Load<T>>.start() { update { it.copy(loading = it.value == null, error = null) } }

    fun loadCommission() = viewModelScope.launch { commission.start(); commission.set(repo.commission()) }
    fun loadSettlements() = viewModelScope.launch { _settlements.start(); _settlements.set(repo.settlements()) }
    fun loadPayments() = viewModelScope.launch { _payments.start(); _payments.set(repo.commissionPayments()) }
    fun loadSettlement(id: String) = viewModelScope.launch { _settlement.value = Load(loading = true); _settlement.set(repo.settlement(id)) }
    fun loadDashboard() {
        loadCommission(); loadQueue()
        viewModelScope.launch { _today.start(); _today.set(repo.earnings("today")) }
        viewModelScope.launch { _week.start(); _week.set(repo.earnings("week")) }
        viewModelScope.launch { repo.unreadCount().okOrNull?.let { _unread.value = it } }
    }
    fun loadDocs() = viewModelScope.launch { _docs.start(); _docs.set(repo.documents()) }
    fun loadOffers(rideId: String) = viewModelScope.launch { repo.offers(rideId).okOrNull?.let { _offers.value = it } }
    fun rateRider(tripId: String, stars: Int) = viewModelScope.launch {
        when (val r = repo.rateRider(tripId, stars)) { is DResult.Ok -> _ratingDone.value = true; is DResult.Err -> _error.value = r.error }
    }
    fun resetRating() { _ratingDone.value = false }
    fun clearAcceptedRide() { _acceptedRide.value = null }
    // ---- negotiation threads (GET /driver-offers/mine, polled by the screens every ~2.5 s)
    fun loadThreads() = viewModelScope.launch { _threads.start(); _threads.set(repo.myOffers()) }
    fun clearNegoError() { _negoError.value = null }

    private fun applyThread(t: DriverOfferThread) {
        _threads.update { l -> val cur = l.value.orEmpty(); l.copy(loading = false, error = null, value = listOf(t.copy(ride = t.ride ?: cur.firstOrNull { it.id == t.id }?.ride)) + cur.filterNot { it.id == t.id }) }
    }
    private fun negoDone(r: DResult<DriverOfferThread>, onOk: (DriverOfferThread) -> Unit) {
        when (r) { is DResult.Ok -> { _negoError.value = null; applyThread(r.value); onOk(r.value) }; is DResult.Err -> _negoError.value = r.error }
    }
    /** Offer on a ride: [fare] null = accept the passenger's fare as-is (driver_accepted), otherwise a counter-offer (pending). */
    fun openOffer(rideId: String, fare: Double?, onOk: (DriverOfferThread) -> Unit = {}) = viewModelScope.launch {
        _negoBusy.value = true; negoDone(repo.openOffer(rideId, fare), onOk); _negoBusy.value = false
    }
    fun counterThread(t: DriverOfferThread, fare: Double) = viewModelScope.launch {
        _negoBusy.value = true; negoDone(repo.counterThread(t.id, fare, t.version)) {}; _negoBusy.value = false
    }
    fun acceptThread(t: DriverOfferThread) = viewModelScope.launch {
        _negoBusy.value = true; negoDone(repo.acceptThread(t.id, t.version)) {}; _negoBusy.value = false
    }
    fun rejectThread(t: DriverOfferThread, onOk: () -> Unit = {}) = viewModelScope.launch {
        _negoBusy.value = true; negoDone(repo.rejectThread(t.id, t.version)) { onOk() }; _negoBusy.value = false
    }

    fun loadAllCommission() { loadCommission(); loadSettlements(); loadPayments() }
    fun loadHistory(kind: String) = viewModelScope.launch { _history.value = Load(loading = true); _history.set(repo.history(kind)) }
    fun loadQueue() = viewModelScope.launch { _queue.start(); _queue.set(repo.requests()) }
    fun loadFood() = viewModelScope.launch { _food.start(); _food.set(repo.foodQueue()) }
    fun loadEarnings(period: String) = viewModelScope.launch { _earnings.value = Load(loading = true); _earnings.set(repo.earnings(period)) }
    fun loadWithdrawals() = viewModelScope.launch { _withdrawals.start(); _withdrawals.set(repo.withdrawals()) }
    fun clearError() { _error.value = null; _pinError.value = null }
    fun clearSubmit() { _submitted.value = null; _submitError.value = null }
    fun clearCompleted() { _completed.value = null }

    private suspend fun <T> guarded(r: DResult<T>, onOk: (T) -> Unit) {
        when (r) { is DResult.Ok -> { _error.value = null; onOk(r.value) }; is DResult.Err -> _error.value = r.error }
    }

    /** Accepts any request kind. Rides go to [acceptedRide] (the ride/trip screens), parcels/goods become the active job. */
    fun accept(req: DriverRequest, onRide: (Trip) -> Unit = {}) = viewModelScope.launch {
        _busy.value = true
        guarded(repo.acceptAny(req)) { w ->
            when (w) {
                is AcceptedWork.RideTrip -> { _acceptedRide.value = w.trip; onRide(w.trip) }
                is AcceptedWork.ParcelJob -> _active.value = ActiveJob.ParcelJob(w.parcel)
                is AcceptedWork.GoodsJob -> _active.value = ActiveJob.Goods(w.goods)
            }
            _queue.update { q -> q.copy(value = q.value?.copy(data = q.value.data.filterNot { it.id == req.id })) }
        }
        _busy.value = false
    }

    fun decline(req: DriverRequest) = viewModelScope.launch {
        guarded(repo.decline(req.id)) { _queue.update { q -> q.copy(value = q.value?.copy(data = q.value.data.filterNot { it.id == req.id })) } }
    }

    fun acceptFood(o: FoodOrder) = viewModelScope.launch {
        _busy.value = true
        guarded(repo.acceptFood(o.id)) { _active.value = ActiveJob.Food(it); loadFood() }
        _busy.value = false
    }

    fun openJob(job: ActiveJob?) { _active.value = job; _pinError.value = null }

    /** Advance the active delivery one legal step (goods: picked_up → in_transit; food: confirmed → preparing → ready → picked_up; parcel: ordered stages). */
    fun advance() = viewModelScope.launch {
        val job = _active.value ?: return@launch
        _busy.value = true
        when (job) {
            is ActiveJob.Goods -> nextGoods(job.goods.status)?.let { n -> guarded(repo.goodsStatus(job.goods.id, n)) { _active.value = ActiveJob.Goods(it) } }
            is ActiveJob.Food -> nextFood(job.order.status)?.let { n -> guarded(repo.foodStatus(job.order.id, n)) { _active.value = ActiveJob.Food(it); loadFood() } }
            is ActiveJob.ParcelJob -> nextParcelStage(job.parcel.currentStage)?.let { st ->
                guarded(repo.parcelEvent(job.parcel.id, st)) { _active.value = ActiveJob.ParcelJob(job.parcel.copy(currentStage = st)) }
            }
        }
        _busy.value = false
    }

    /** PIN-only confirmation (4 digits). The server locks after 5 wrong attempts (409). */
    fun confirmPin(pin: String) = viewModelScope.launch {
        val job = _active.value ?: return@launch
        _busy.value = true; _pinError.value = null
        val r: DResult<ActiveJob> = when (job) {
            is ActiveJob.Goods -> repo.confirmGoods(job.goods.id, pin).let { if (it is DResult.Ok) DResult.Ok(ActiveJob.Goods(it.value)) else it as DResult.Err }
            is ActiveJob.Food -> repo.confirmFood(job.order.id, pin).let { if (it is DResult.Ok) DResult.Ok(ActiveJob.Food(it.value)) else it as DResult.Err }
            is ActiveJob.ParcelJob -> repo.confirmParcel(job.parcel.id, pin).let { if (it is DResult.Ok) DResult.Ok(ActiveJob.ParcelJob(it.value)) else it as DResult.Err }
        }
        when (r) {
            is DResult.Ok -> { _completed.value = r.value; _active.value = null; _pinLocked.value = false }
            is DResult.Err -> {
                val e = r.error
                if (e is DriverApiError.Http && e.status == 409) { _pinLocked.value = true; _pinError.value = "locked" }
                else if (e is DriverApiError.Http && e.status == 401) _pinError.value = "wrong"
                else _error.value = e
            }
        }
        _busy.value = false
    }

    // ---- counter offer (D26–D29): send, then poll the ride's offers for the passenger's answer
    fun sendCounter(rideId: String, fare: Double) = viewModelScope.launch {
        _counter.value = CounterPhase.SENDING; _counterFare.value = fare
        when (val r = repo.counterOffer(rideId, fare)) {
            is DResult.Err -> { _error.value = r.error; _counter.value = CounterPhase.FAILED }
            is DResult.Ok -> {
                _counter.value = CounterPhase.WAITING
                val myId = r.value.id
                repeat(60) {
                    delay(3000)
                    val offers = repo.offers(rideId).okOrNull ?: return@repeat
                    val mine = offers.firstOrNull { it.id == myId }
                    when (mine?.status) {
                        "accepted" -> { _counter.value = CounterPhase.ACCEPTED; return@launch }
                        "declined", "rejected" -> { _counter.value = CounterPhase.REJECTED; return@launch }
                    }
                }
            }
        }
    }
    fun resetCounter() { _counter.value = CounterPhase.NONE; _counterFare.value = null }

    // ---- commission payment (D55–D58)
    fun submitPayment(settlementId: String, method: String, amount: Double, reference: String?, proof: Uri?) = viewModelScope.launch {
        _busy.value = true; _submitError.value = null
        when (val r = repo.submitCommissionPayment(settlementId, method, amount, reference, proof)) {
            is DResult.Ok -> { _submitted.value = r.value; loadAllCommission() }
            is DResult.Err -> _submitError.value = when (val e = r.error) { is DriverApiError.Http -> e.message ?: "error"; DriverApiError.Offline -> "offline"; else -> "network" }
        }
        _busy.value = false
    }

    fun requestWithdrawal(amount: Double, method: String, ref: String?, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        _busy.value = true
        val r = repo.withdraw(amount, method, ref)
        if (r is DResult.Ok) loadWithdrawals() else if (r is DResult.Err) _error.value = r.error
        _busy.value = false
        onDone(r is DResult.Ok)
    }

    companion object {
        fun nextGoods(s: String) = when (s) { "matched" -> "picked_up"; "picked_up" -> "in_transit"; else -> null }
        fun nextFood(s: String) = when (s) { "confirmed" -> "preparing"; "preparing" -> "ready"; "ready" -> "picked_up"; else -> null }
        fun nextParcelStage(s: ParcelStage): ParcelStage? = when (s) {
            ParcelStage.CREATED -> ParcelStage.DRIVER_ASSIGNED
            ParcelStage.DRIVER_ASSIGNED -> ParcelStage.PICKED_UP
            ParcelStage.PICKED_UP -> ParcelStage.IN_TRANSIT
            ParcelStage.IN_TRANSIT, ParcelStage.AT_HUB -> ParcelStage.OUT_FOR_DELIVERY
            else -> null
        }
    }
}
