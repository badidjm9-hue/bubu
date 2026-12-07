package dz.kherja.app.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** State of the manual payment flow (instructions -> form -> payment status -> receipt) and the needs_info reply. Thin: the rules live in [CommissionPay] / [CommissionPayEngine]. */
class CommissionPayViewModel(
    private val repo: DriverWorkRepository,
    private val store: FormDraftStore,
    /** Copies a picked file into app storage (Android only; tests pass a fake). */
    private val prepare: (Uri) -> ProofResult,
    private val engine: CommissionPayEngine = CommissionPayEngine(repo, store),
) : ViewModel() {
    val submit: StateFlow<SubmitState> = engine.state

    private val _instructions = MutableStateFlow(Load<PaymentInstructions>(loading = true)); val instructions = _instructions.asStateFlow()
    private val _form = MutableStateFlow(FormDraft("pay:")); val form = _form.asStateFlow()
    private val _payment = MutableStateFlow(Load<CommissionPayment>(loading = true)); val payment = _payment.asStateFlow()
    private val _reply = MutableStateFlow(FormDraft("respond:")); val reply = _reply.asStateFlow()
    private val _receipt = MutableStateFlow(Load<PaymentReceipt>(loading = true)); val receipt = _receipt.asStateFlow()
    private val _settlementReceipt = MutableStateFlow(Load<SettlementReceipt>(loading = true)); val settlementReceipt = _settlementReceipt.asStateFlow()
    private val _proofBusy = MutableStateFlow(false); val proofBusy = _proofBusy.asStateFlow()
    private val _proofError = MutableStateFlow<ProofResult?>(null); val proofError = _proofError.asStateFlow()
    private val _justSubmitted = MutableStateFlow<CommissionPayment?>(null); val justSubmitted = _justSubmitted.asStateFlow()
    private var instructionsFor: String? = null

    private fun <T> MutableStateFlow<Load<T>>.set(r: DResult<T>) {
        value = when (r) { is DResult.Ok -> Load(false, r.value, null); is DResult.Err -> Load(false, value.value, r.error) }
    }

    // ---- pay form
    fun openPay(settlementId: String, method: String?) {
        val key = "pay:$settlementId"
        engine.reset(); _justSubmitted.value = null; _proofError.value = null
        if (_form.value.key != key) _form.value = store.load(key) ?: FormDraft(key)
        if (method != null && _form.value.method != method) edit { it.copy(method = method) }
    }
    fun loadInstructions(settlementId: String, force: Boolean = false) {
        if (!force && instructionsFor == settlementId && _instructions.value.value != null) return
        instructionsFor = settlementId
        viewModelScope.launch { _instructions.value = Load(loading = _instructions.value.value == null); _instructions.set(repo.instructions(settlementId)) }
    }
    private fun edit(f: (FormDraft) -> FormDraft) { _form.value = f(_form.value).also { store.save(it) }; engine.reset() }
    fun setMethod(m: String) = edit { it.copy(method = m) }
    fun setAmount(t: String) = edit { it.copy(amountText = t.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10)) }
    fun setReference(t: String) = edit { it.copy(reference = t.take(40)) }
    fun prefillAmount(payable: Double) { if (_form.value.amountText.isBlank()) edit { it.copy(amountText = CommissionPay.prefill(payable)) } }
    fun attachProof(uri: Uri?) = attach(uri, reply = false)
    fun clearProof() { ProofPrep.delete(_form.value.proofPath); edit { it.copy(proofPath = null, proofName = null, proofMime = null) } }
    fun pay(payable: Double) {
        val s = _form.value.key.removePrefix("pay:")
        viewModelScope.launch {
            val r = engine.submit(s, _form.value, payable)
            if (r is SubmitState.Success) { ProofPrep.delete(_form.value.proofPath); _justSubmitted.value = r.payment; _form.value = FormDraft(_form.value.key) }
        }
    }
    /** Resubmit after a rejection: same method and amount, new receipt number and proof. */
    fun prefillFrom(p: CommissionPayment) { edit { it.copy(method = p.method, amountText = CommissionPay.amountField(p.amountDzd)) } }

    // ---- payment detail / needs_info reply
    fun loadPayment(id: String) {
        if (_reply.value.key != "respond:$id") { engine.reset(); _reply.value = store.load("respond:$id") ?: FormDraft("respond:$id") }
        viewModelScope.launch { if (_payment.value.value?.id != id) _payment.value = Load(loading = true); _payment.set(repo.commissionPayment(id)) }
    }
    private fun editReply(f: (FormDraft) -> FormDraft) { _reply.value = f(_reply.value).also { store.save(it) }; engine.reset() }
    fun setReplyMessage(t: String) = editReply { it.copy(message = t.take(500)) }
    fun attachReplyProof(uri: Uri?) = attach(uri, reply = true)
    fun clearReplyProof() { ProofPrep.delete(_reply.value.proofPath); editReply { it.copy(proofPath = null, proofName = null, proofMime = null) } }
    fun sendReply() {
        val id = _reply.value.key.removePrefix("respond:")
        viewModelScope.launch {
            val r = engine.respond(id, _reply.value)
            if (r is SubmitState.Success) { ProofPrep.delete(_reply.value.proofPath); _payment.value = Load(false, r.payment, null); _reply.value = FormDraft(_reply.value.key) }
        }
    }

    private fun attach(uri: Uri?, reply: Boolean) {
        if (uri == null) return
        viewModelScope.launch {
            _proofBusy.value = true; _proofError.value = null
            val r = withContext(Dispatchers.IO) { prepare(uri) }
            if (r is ProofResult.Ok) {
                val old = if (reply) _reply.value.proofPath else _form.value.proofPath
                val set = { d: FormDraft -> d.copy(proofPath = r.file.path, proofName = r.file.name, proofMime = r.file.mime) }
                if (reply) editReply(set) else edit(set)
                if (old != r.file.path) ProofPrep.delete(old)
            } else _proofError.value = r
            _proofBusy.value = false
        }
    }

    // ---- receipts
    fun loadReceipt(id: String) = viewModelScope.launch { _receipt.value = Load(loading = true); _receipt.set(repo.paymentReceipt(id)) }
    fun loadSettlementReceipt(id: String) = viewModelScope.launch { _settlementReceipt.value = Load(loading = true); _settlementReceipt.set(repo.settlementReceipt(id)) }
}
