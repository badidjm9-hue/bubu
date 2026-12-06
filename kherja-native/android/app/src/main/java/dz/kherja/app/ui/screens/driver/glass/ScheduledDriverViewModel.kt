package dz.kherja.app.ui.screens.driver.glass

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.SchedCall
import dz.kherja.app.data.repository.ScheduledDriverRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Tomorrow's rides + My accepted rides. All outcomes come from the server; after every write both lists are re-read. */
class ScheduledDriverViewModel(private val repo: ScheduledDriverRepository) : ViewModel() {
    private val _s = MutableStateFlow(SchedState())
    val state: StateFlow<SchedState> = _s.asStateFlow()

    private fun <T> SchedCall<T>.toResult() = when (this) { is SchedCall.Ok -> SchedCallResult(value); is SchedCall.Err -> SchedCallResult<T>(null, failure) }

    fun load() { viewModelScope.launch { reload(initial = _s.value.proposals == null) } }

    private suspend fun reload(initial: Boolean = false) {
        if (initial) _s.update { it.copy(loading = true) }
        val p = viewModelScope.async { repo.proposals().toResult() }
        val r = viewModelScope.async { repo.rides().toResult() }
        val pr = p.await(); val rr = r.await()
        _s.update { SchedReducer.loaded(it, pr, rr) }
    }

    fun setTab(i: Int) = _s.update { it.copy(tab = i, notice = null) }
    fun toggle(id: String) = _s.update { SchedReducer.toggle(it, id) }
    fun dismissNotice() = _s.update { it.copy(notice = null) }

    fun accept(id: String) {
        if (id in _s.value.busy) return
        _s.update { SchedReducer.begin(it, listOf(id), false) }
        viewModelScope.launch { val r = repo.accept(id); _s.update { SchedReducer.accepted(it, listOf(id), false, r) }; reload() }
    }

    fun acceptBundle() {
        val ids = _s.value.selected.toList()
        if (ids.size < 2 || _s.value.bundleBusy) return
        _s.update { SchedReducer.begin(it, ids, true) }
        viewModelScope.launch { val r = repo.acceptBundle(ids); _s.update { SchedReducer.accepted(it, ids, true, r) }; reload() }
    }

    fun decline(id: String) {
        if (id in _s.value.busy) return
        _s.update { SchedReducer.begin(it, listOf(id), false) }
        viewModelScope.launch {
            val r = repo.decline(id)
            _s.update { SchedReducer.declined(it, id, (r as? SchedCall.Err)?.failure) }
            if (r is SchedCall.Err) reload()
        }
    }

    fun ready(id: String) {
        if (id in _s.value.busy) return
        _s.update { SchedReducer.begin(it, listOf(id), false) }
        viewModelScope.launch {
            val r = repo.ready(id)
            _s.update { SchedReducer.readyDone(it, id, (r as? SchedCall.Ok)?.value == true, (r as? SchedCall.Err)?.failure) }
            if (r is SchedCall.Err) reload()
        }
    }

    fun askCancel(id: String) = _s.update { it.copy(confirmCancel = id, notice = null) }
    fun dismissCancel() = _s.update { it.copy(confirmCancel = null) }
    fun confirmCancel() {
        val id = _s.value.confirmCancel ?: return
        if (id in _s.value.busy) return
        _s.update { SchedReducer.begin(it, listOf(id), false) }
        viewModelScope.launch {
            val r = repo.cancel(id)
            _s.update { SchedReducer.cancelDone(it, id, (r as? SchedCall.Ok)?.value, (r as? SchedCall.Err)?.failure) }
            reload()
        }
    }
}
