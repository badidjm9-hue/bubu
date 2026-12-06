package dz.kherja.app.ui.screens.passenger.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.ai.AiFailure
import dz.kherja.app.data.ai.AiPrefs
import dz.kherja.app.data.ai.AiRepository
import dz.kherja.app.data.ai.AiResult
import dz.kherja.app.data.ai.Routine
import dz.kherja.app.data.ai.RoutineDraft
import dz.kherja.app.data.ai.ScheduledRide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Shared plumbing: every mutation needs internet and shows the server's real answer; a failure never looks like success. */
abstract class AiListViewModel(private val online: () -> Boolean, scope: CoroutineScope?) : ViewModel() {
    protected val sc: CoroutineScope by lazy { scope ?: viewModelScope }
    protected suspend fun <T> guarded(block: suspend () -> AiResult<T>): AiResult<T> = if (!online()) AiResult.Fail(AiFailure.Offline) else block()
}

// ---------------------------------------------------------------------------------------------------------------------
data class ScheduledState(val loading: Boolean = true, val rides: List<ScheduledRide> = emptyList(), val error: AiFailure? = null, val busyId: String? = null, val actionError: AiFailure? = null, val doneNotice: Boolean = false)

class ScheduledRidesViewModel(private val repo: AiRepository, online: () -> Boolean, scope: CoroutineScope? = null) : AiListViewModel(online, scope) {
    private val _s = MutableStateFlow(ScheduledState())
    val state: StateFlow<ScheduledState> = _s.asStateFlow()

    fun load() {
        _s.update { it.copy(loading = true, error = null) }
        sc.launch {
            when (val r = guarded { repo.scheduledRides() }) {
                is AiResult.Ok -> _s.update { it.copy(loading = false, rides = r.value.sortedBy { x -> x.scheduledAt }) }
                is AiResult.Fail -> _s.update { it.copy(loading = false, error = r.failure) }
            }
        }
    }
    fun cancel(id: String) = mutate(id) { repo.cancelRide(id) }
    fun reschedule(id: String, date: String, time: String) = mutate(id) { repo.rescheduleRide(id, date, time) }
    fun clearNotice() = _s.update { it.copy(actionError = null, doneNotice = false) }

    // The list is replaced by the server's returned ride: state shown is always the server's.
    private fun mutate(id: String, call: suspend () -> AiResult<ScheduledRide>) {
        if (_s.value.busyId != null) return
        _s.update { it.copy(busyId = id, actionError = null, doneNotice = false) }
        sc.launch {
            when (val r = guarded { call() }) {
                is AiResult.Ok -> _s.update { s -> s.copy(busyId = null, doneNotice = true, rides = s.rides.map { if (it.id == id) r.value else it }) }
                is AiResult.Fail -> _s.update { it.copy(busyId = null, actionError = r.failure) }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
data class RoutinesState(val loading: Boolean = true, val routines: List<Routine> = emptyList(), val error: AiFailure? = null, val busyId: String? = null, val actionError: AiFailure? = null,
    val saving: Boolean = false, val saved: Boolean = false)

class RoutinesViewModel(private val repo: AiRepository, online: () -> Boolean, scope: CoroutineScope? = null) : AiListViewModel(online, scope) {
    private val _s = MutableStateFlow(RoutinesState())
    val state: StateFlow<RoutinesState> = _s.asStateFlow()

    fun load() {
        _s.update { it.copy(loading = true, error = null) }
        sc.launch {
            when (val r = guarded { repo.routines() }) {
                is AiResult.Ok -> { _s.update { it.copy(loading = false, routines = r.value) }; r.value.forEach { detail(it.id) } }
                is AiResult.Fail -> _s.update { it.copy(loading = false, error = r.failure) }
            }
        }
    }
    /** The list endpoint has no per-occurrence state; the detail endpoint does. */
    private fun detail(id: String) = sc.launch { (guarded { repo.routine(id) } as? AiResult.Ok)?.let { r -> replace(r.value) } }
    private fun replace(r: Routine) = _s.update { s -> s.copy(routines = s.routines.map { if (it.id == r.id) r else it }) }

    fun pause(id: String) = mutate(id) { repo.pauseRoutine(id) }
    fun resume(id: String) = mutate(id) { repo.resumeRoutine(id) }
    fun skipDay(id: String, date: String, skip: Boolean) = mutate(id) { repo.skipRoutineDay(id, date, skip) }
    fun delete(id: String) {
        if (_s.value.busyId != null) return
        _s.update { it.copy(busyId = id, actionError = null) }
        sc.launch { when (val r = guarded { repo.deleteRoutine(id) }) {
            is AiResult.Ok -> _s.update { s -> s.copy(busyId = null, routines = s.routines.filter { it.id != id }) }
            is AiResult.Fail -> _s.update { it.copy(busyId = null, actionError = r.failure) }
        } }
    }
    private fun mutate(id: String, call: suspend () -> AiResult<Routine>) {
        if (_s.value.busyId != null) return
        _s.update { it.copy(busyId = id, actionError = null) }
        sc.launch { when (val r = guarded { call() }) {
            is AiResult.Ok -> { replace(r.value); _s.update { it.copy(busyId = null) } }
            is AiResult.Fail -> _s.update { it.copy(busyId = null, actionError = r.failure) }
        } }
    }
    /** Create (id == null) or edit. `saved` flips true only after the server accepted it. */
    fun save(id: String?, draft: RoutineDraft) {
        if (_s.value.saving || !draft.isValid) return
        _s.update { it.copy(saving = true, actionError = null, saved = false) }
        sc.launch { when (val r = guarded { if (id == null) repo.createRoutine(draft) else repo.editRoutine(id, draft) }) {
            is AiResult.Ok -> _s.update { s -> s.copy(saving = false, saved = true, routines = if (s.routines.any { it.id == r.value.id }) s.routines.map { if (it.id == r.value.id) r.value else it } else listOf(r.value) + s.routines) }
            is AiResult.Fail -> _s.update { it.copy(saving = false, actionError = r.failure) }
        } }
    }
    fun clearNotice() = _s.update { it.copy(actionError = null, saved = false) }
}

// ---------------------------------------------------------------------------------------------------------------------
data class MemoryState(val loading: Boolean = true, val prefs: AiPrefs = AiPrefs(), val error: AiFailure? = null, val busy: Boolean = false, val actionError: AiFailure? = null, val consentWithdrawn: Boolean = false)

class MemoryViewModel(private val repo: AiRepository, online: () -> Boolean, scope: CoroutineScope? = null) : AiListViewModel(online, scope) {
    private val _s = MutableStateFlow(MemoryState())
    val state: StateFlow<MemoryState> = _s.asStateFlow()

    fun load() {
        _s.update { it.copy(loading = true, error = null) }
        sc.launch { when (val r = guarded { repo.prefs() }) {
            is AiResult.Ok -> _s.update { it.copy(loading = false, prefs = r.value) }
            is AiResult.Fail -> _s.update { it.copy(loading = false, error = r.failure) }
        } }
    }
    fun setMemory(on: Boolean) = write { repo.setPref("memory_enabled", JsonPrimitive(on)) }
    fun setProactive(on: Boolean) = write { repo.setPref("proactive_notifications", JsonPrimitive(on)) }
    fun setPref(key: String, value: JsonElement) = write { repo.setPref(key, value) }
    fun forget(key: String) = write { repo.deletePref(key) }
    fun forgetAll() = write { repo.deleteAllPrefs() }
    fun withdrawConsent() { sc.launch { when (val r = guarded { repo.withdrawConsent() }) {
        is AiResult.Ok -> _s.update { it.copy(consentWithdrawn = true) }
        is AiResult.Fail -> _s.update { it.copy(actionError = r.failure) }
    } } }
    fun clearNotice() = _s.update { it.copy(actionError = null) }

    /** After every write the screen shows what the server now stores (re-read), not what we assumed. */
    private fun write(call: suspend () -> AiResult<Unit>) {
        if (_s.value.busy) return
        _s.update { it.copy(busy = true, actionError = null) }
        sc.launch {
            val r = guarded { call() }
            if (r is AiResult.Fail) _s.update { it.copy(busy = false, actionError = r.failure) }
            else when (val p = repo.prefs()) {
                is AiResult.Ok -> _s.update { it.copy(busy = false, prefs = p.value) }
                is AiResult.Fail -> _s.update { it.copy(busy = false, actionError = p.failure) }
            }
        }
    }
}

/** Display helpers for the preferences JSON (pure, unit-tested). */
object PrefsView {
    fun bool(p: AiPrefs, key: String): Boolean? = (p.data[key] as? JsonPrimitive)?.content?.toBooleanStrictOrNull()
    fun text(p: AiPrefs, key: String): String? = (p.data[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
    fun place(p: AiPrefs, key: String): String? = ((p.data[key] as? JsonObject)?.get("address_text") as? JsonPrimitive)?.content
    fun destinations(p: AiPrefs): List<String> = (p.data["usual_destinations"] as? JsonArray)?.mapNotNull { e -> ((e as? JsonObject)?.get("label") as? JsonPrimitive)?.content } ?: emptyList()
    fun quiet(p: AiPrefs): Pair<String, String> = (p.data["quiet_hours"] as? JsonObject)?.let { q -> ((q["start"] as? JsonPrimitive)?.content ?: "22:00") to ((q["end"] as? JsonPrimitive)?.content ?: "07:00") } ?: ("22:00" to "07:00")
    fun placeValue(address: String): JsonObject = buildJsonObject { put("address_text", address.trim()) }
    /** Remembered items (everything that is not one of the two direct settings). */
    fun memoryKeys(p: AiPrefs): List<String> = p.data.keys.filter { it !in setOf("memory_enabled", "proactive_notifications", "quiet_hours") }
}

fun Routine.toDraft() = RoutineDraft(name.orEmpty(), pickup.addressText, dropoff.addressText, vehicleType, paymentMethod, frequency, weekdays?.toSet() ?: emptySet(), dayOfMonth, time, startDate, endDate)
