package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.DResult
import dz.kherja.app.data.repository.ProofFile
import dz.kherja.app.data.repository.WalletRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** One server read: the last good value (kept while refreshing), whether a read is running, and the last typed error. */
data class Loaded<T>(val value: T? = null, val loading: Boolean = false, val error: DriverApiError? = null)

/** What the top-up form holds. [attemptKey] is the idempotency key of the current attempt (kept for a retry, renewed after a success). */
data class TopupForm(
    val packageId: String? = null, val custom: String = "", val method: String? = null, val reference: String = "", val proof: ProofFile? = null,
    val submitting: Boolean = false, val error: DriverApiError? = null, val sent: WalletTopup? = null, val attemptKey: String? = null, val showErrors: Boolean = false,
)

/** Wallet state for the driver app. Everything shown is what the server returned; failures keep the last good value and say why. */
class WalletViewModel(private val repo: WalletRepository) : ViewModel() {
    private val _summary = MutableStateFlow(Loaded<WalletSummary>(loading = true)); val summary: StateFlow<Loaded<WalletSummary>> = _summary.asStateFlow()
    private val _ledger = MutableStateFlow(Loaded<List<WalletLedgerLine>>(loading = true)); val ledger: StateFlow<Loaded<List<WalletLedgerLine>>> = _ledger.asStateFlow()
    private val _next = MutableStateFlow<String?>(null); val nextCursor: StateFlow<String?> = _next.asStateFlow()
    private val _packages = MutableStateFlow(Loaded<List<WalletPackage>>(loading = true)); val packages: StateFlow<Loaded<List<WalletPackage>>> = _packages.asStateFlow()
    private val _instructions = MutableStateFlow(Loaded<WalletInstructions>(loading = true)); val instructions: StateFlow<Loaded<WalletInstructions>> = _instructions.asStateFlow()
    private val _topups = MutableStateFlow(Loaded<List<WalletTopup>>(loading = true)); val topups: StateFlow<Loaded<List<WalletTopup>>> = _topups.asStateFlow()
    private val _form = MutableStateFlow(TopupForm()); val form: StateFlow<TopupForm> = _form.asStateFlow()

    private fun <T> MutableStateFlow<Loaded<T>>.begin() = update { it.copy(loading = true, error = null) }
    private fun <T> MutableStateFlow<Loaded<T>>.finish(r: DResult<T>, onOk: (T) -> Unit = {}) = when (r) {
        is DResult.Ok -> { onOk(r.value); value = Loaded(r.value) }
        is DResult.Err -> update { it.copy(loading = false, error = r.error) }
    }

    fun loadSummary() { _summary.begin(); viewModelScope.launch { _summary.finish(repo.summary()) } }
    fun loadLedger() {
        _ledger.begin()
        viewModelScope.launch {
            when (val r = repo.ledger(null)) {
                is DResult.Ok -> { _ledger.value = Loaded(r.value.lines); _next.value = r.value.nextCursor }
                is DResult.Err -> _ledger.update { it.copy(loading = false, error = r.error) }
            }
        }
    }
    fun loadMore() {
        val c = _next.value ?: return
        viewModelScope.launch { val r = repo.ledger(c); if (r is DResult.Ok) { _ledger.update { it.copy(value = it.value.orEmpty() + r.value.lines) }; _next.value = r.value.nextCursor } }
    }
    fun loadPackages() { _packages.begin(); viewModelScope.launch { _packages.finish(repo.packages()) } }
    fun loadInstructions() { _instructions.begin(); viewModelScope.launch { _instructions.finish(repo.instructions()) } }
    fun loadTopups() { _topups.begin(); viewModelScope.launch { _topups.finish(repo.topups()) } }
    fun loadAll() { loadSummary(); loadLedger(); loadTopups() }
    fun loadTopupForm() { loadPackages(); loadInstructions(); loadSummary() }

    fun pickPackage(id: String?) = _form.update { it.copy(packageId = id, custom = if (id != null) "" else it.custom, error = null) }
    fun setCustom(v: String) = _form.update { it.copy(custom = v.filter { c -> c.isDigit() }.take(6), packageId = null, error = null) }
    fun setMethod(m: String) = _form.update { it.copy(method = m, error = null) }
    fun setReference(v: String) = _form.update { it.copy(reference = v.take(40)) }
    fun setProof(p: ProofFile?) = _form.update { it.copy(proof = p, error = null) }
    fun resetForm() { _form.value = TopupForm() }

    fun amount(): Int? { val f = _form.value; return WalletTopupRules.amount(_packages.value.value?.firstOrNull { it.id == f.packageId }, f.custom) }

    fun submit() {
        val f = _form.value
        if (f.submitting) return
        val amt = amount()
        if (!WalletTopupRules.canSubmit(amt, f.method, f.proof != null)) { _form.update { it.copy(showErrors = true) }; return }
        val key = f.attemptKey ?: UUID.randomUUID().toString()
        _form.update { it.copy(submitting = true, error = null, attemptKey = key, showErrors = false) }
        viewModelScope.launch {
            when (val r = repo.submitTopup(key, f.method!!, amt!!, f.packageId, f.reference, f.proof)) {
                is DResult.Ok -> { _form.update { it.copy(submitting = false, sent = r.value ?: WalletTopup(amountDzd = amt.toDouble(), method = f.method)) }; loadSummary(); loadTopups() }
                is DResult.Err -> _form.update { it.copy(submitting = false, error = r.error) }
            }
        }
    }
}
