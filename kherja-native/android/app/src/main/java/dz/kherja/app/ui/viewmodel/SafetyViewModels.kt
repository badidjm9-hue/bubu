package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.LocationService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.model.DriverApiError
import dz.kherja.app.data.model.EmergencyContact
import dz.kherja.app.data.model.SosRequest
import dz.kherja.app.data.repository.DResult
import dz.kherja.app.data.repository.SosLogic
import dz.kherja.app.data.repository.SosMeshBridge
import dz.kherja.app.data.repository.SosRepository
import dz.kherja.app.ui.screens.safety.EmergencyContactsUiState
import dz.kherja.app.ui.screens.safety.SosFix
import dz.kherja.app.ui.screens.safety.SosPhase
import dz.kherja.app.ui.screens.safety.SosUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.UUID

/**
 * SOS flow (CONTRACTS_V2 §2). One `client_event_id` per screen visit → `POST /sos` is idempotent, so a retry or the
 * automatic resend after reconnect never creates a second alert. Channel statuses come ONLY from the server response
 * (`not_configured` is shown as such, never as sent). Offline: the alert is kept here and re-sent when the network
 * returns while the screen is open; the user is offered the SMS fallback (they press Send themselves) and the mesh hook.
 */
class SosViewModel(
    private val repo: SosRepository,
    private val location: LocationService,
    private val network: NetworkMonitor,
    private val rideId: String?,
    private val tripId: String?,
) : ViewModel() {
    private val clientEventId = UUID.randomUUID().toString()
    private val _state = MutableStateFlow(SosUiState(eventLabel = "sos_" + clientEventId.take(8), offline = !network.isOnline.value))
    val state: StateFlow<SosUiState> = _state.asStateFlow()
    private val _contacts = MutableStateFlow(repo.cachedContacts())
    val contacts: StateFlow<List<EmergencyContact>> = _contacts.asStateFlow()
    private var serverId: String? = null
    private var pending: SosRequest? = null

    init {
        _state.update { it.copy(contactsCount = _contacts.value.size, meshAvailable = SosMeshBridge.enqueueSos != null) }
        viewModelScope.launch { (repo.contacts() as? DResult.Ok)?.value?.let { l -> _contacts.value = l; _state.update { it.copy(contactsCount = l.size) } } }
        refreshFix()
        viewModelScope.launch {
            network.isOnline.collect { online ->
                _state.update { it.copy(offline = !online) }
                val p = pending
                if (online && p != null && _state.value.phase == SosPhase.OFFLINE_STORED) post(p.copy(source = "online"))
            }
        }
    }

    fun refreshFix() = viewModelScope.launch {
        _state.update { it.copy(locating = true) }
        val loc = withTimeoutOrNull(8_000) { location.requestCurrentLocation() } ?: location.lastLocation.value
        _state.update {
            it.copy(locating = false, fix = loc?.let { l -> SosFix(l.latitude, l.longitude, l.accuracy.toInt(), Instant.ofEpochMilli(l.time).toString()) })
        }
    }

    private fun request(source: String): SosRequest {
        val f = _state.value.fix
        return SosRequest(f?.lat, f?.lng, f?.accuracyM?.toDouble(), f?.capturedAtIso ?: Instant.now().toString(), rideId, tripId, source, clientEventId)
    }

    /** Called by the hold-to-confirm button. */
    fun send() {
        if (_state.value.phase == SosPhase.SENDING) return
        val req = request("online")
        if (!repo.isOnline()) { storeOffline(req); return }
        viewModelScope.launch { post(req) }
    }

    private fun storeOffline(req: SosRequest) {
        pending = req
        val meshOk = SosMeshBridge.enqueueSos?.invoke(req.copy(source = "mesh")) == true
        _state.update { it.copy(phase = SosPhase.OFFLINE_STORED, meshQueued = meshOk) }
    }

    private suspend fun post(req: SosRequest) {
        _state.update { it.copy(phase = SosPhase.SENDING) }
        when (val r = repo.send(req)) {
            is DResult.Ok -> { serverId = r.value.id; pending = null; _state.update { it.copy(phase = SosPhase.SENT, channels = r.value.channels, eventLabel = r.value.id) } }
            is DResult.Err -> if (r.error is DriverApiError.Offline || r.error is DriverApiError.Network) storeOffline(req) else _state.update { it.copy(phase = SosPhase.FAILED) }
        }
    }

    /** Marks the SMS fallback as handed to the SMS app (we cannot know whether the user pressed Send). */
    fun smsOpened() = _state.update { it.copy(smsOpened = true) }

    fun cancel() {
        val id = serverId ?: return
        viewModelScope.launch {
            _state.update { it.copy(cancelling = true) }
            val r = repo.cancel(id)
            _state.update { s -> if (r is DResult.Ok) s.copy(cancelling = false, phase = SosPhase.CANCELLED, channels = r.value.channels.ifEmpty { s.channels }) else s.copy(cancelling = false) }
        }
    }

    /** SMS phones for the fallback. */
    fun phones(): List<String> = _contacts.value.map { it.phone }
}

/** Emergency contacts (m08): list / add (max 5) / delete; falls back to the on-device cache offline. */
class EmergencyContactsViewModel(private val repo: SosRepository) : ViewModel() {
    private val _state = MutableStateFlow(EmergencyContactsUiState(loading = true, contacts = repo.cachedContacts()))
    val state: StateFlow<EmergencyContactsUiState> = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = false) }
        when (val r = repo.contacts()) {
            is DResult.Ok -> _state.update { it.copy(loading = false, contacts = r.value, offlineCached = false) }
            is DResult.Err -> _state.update { it.copy(loading = false, error = r.error !is DriverApiError.Offline, offlineCached = r.error is DriverApiError.Offline) }
        }
    }

    fun openSheet() = _state.update { it.copy(showAddSheet = true, showErrors = false, serverError = null) }
    fun closeSheet() = _state.update { it.copy(showAddSheet = false, name = "", phone = "", relation = "") }
    fun setName(v: String) = _state.update { it.copy(name = v) }
    fun setPhone(v: String) = _state.update { it.copy(phone = v) }
    fun setRelation(v: String) = _state.update { it.copy(relation = v) }

    fun save() {
        val s = _state.value
        if (s.adding) return
        if (s.name.trim().length < 2 || !SosLogic.validPhone(s.phone)) { _state.update { it.copy(showErrors = true) }; return }
        if (!SosLogic.canAddContact(s.contacts.size)) return
        viewModelScope.launch {
            _state.update { it.copy(adding = true, serverError = null) }
            when (val r = repo.addContact(s.name, s.phone, s.relation)) {
                is DResult.Ok -> { _state.update { it.copy(adding = false, showAddSheet = false, name = "", phone = "", relation = "", contacts = it.contacts + r.value) }; load() }
                is DResult.Err -> _state.update { it.copy(adding = false, serverError = (r.error as? DriverApiError.Http)?.message ?: "error") }
            }
        }
    }

    fun delete(c: EmergencyContact) = viewModelScope.launch {
        _state.update { it.copy(deletingId = c.id) }
        val r = repo.deleteContact(c.id)
        _state.update { it.copy(deletingId = null, contacts = if (r is DResult.Ok) it.contacts.filterNot { x -> x.id == c.id } else it.contacts) }
    }
}
