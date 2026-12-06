package dz.kherja.app.ui.screens.driver.glass

import dz.kherja.app.data.model.*

/** Why a notice is on screen. SUCCESS kinds exist only after the server confirmed. */
enum class NoticeKind { ACCEPTED, BUNDLE_ACCEPTED, READY, CANCELLED, DECLINED, FAILED }

/** One ride of a refused bundle, with the reason, so the driver sees WHICH ride clashes and why. */
data class RejectLine(val time: String, val route: String, val reason: RejectReason)

data class SchedNotice(val kind: NoticeKind, val failure: DispatchFailure? = null, val lines: List<RejectLine> = emptyList(), val count: Int = 0, val replacement: Int = 0) {
    val success: Boolean get() = kind != NoticeKind.FAILED
}

data class SchedState(
    val tab: Int = 0,
    val proposals: List<SchedProposal>? = null,
    val rides: List<SchedRideView>? = null,
    val loading: Boolean = true,
    val loadError: DispatchFailure? = null,
    val selected: Set<String> = emptySet(),
    val busy: Set<String> = emptySet(),
    val bundleBusy: Boolean = false,
    val notice: SchedNotice? = null,
    val confirmCancel: String? = null,
)

/**
 * The proposal / bundle / ready / cancel state machine, pure and unit-tested. Rule: a ride is added to "accepted" ONLY from a
 * server-confirmed [AcceptResult.Confirmed]; every other outcome leaves the lists as the server last said and shows why.
 */
object SchedReducer {
    private fun key(p: SchedProposal) = p.ride.scheduledAt
    private fun line(p: SchedProposal, r: RejectReason) = RejectLine(p.ride.time, p.ride.pickup.addressText + " -> " + p.ride.dropoff.addressText, r)

    /** Overlap hint from the server's own `conflicts` (either direction). Travel-time clashes are decided by the server on accept. */
    fun clashes(a: SchedProposal, b: SchedProposal) = b.id in a.conflicts || a.id in b.conflicts

    fun canSelect(s: SchedState, id: String): Boolean {
        val all = s.proposals.orEmpty(); val p = all.firstOrNull { it.id == id } ?: return false
        return id in s.selected || all.none { it.id in s.selected && it.id != id && clashes(it, p) }
    }

    fun toggle(s: SchedState, id: String): SchedState =
        if (id in s.selected) s.copy(selected = s.selected - id, notice = null) else if (canSelect(s, id)) s.copy(selected = s.selected + id, notice = null) else s

    fun begin(s: SchedState, ids: List<String>, bundle: Boolean) = s.copy(busy = s.busy + ids, bundleBusy = bundle, notice = null)

    fun loaded(s: SchedState, proposals: SchedCallResult<List<SchedProposal>>?, rides: SchedCallResult<List<SchedRideView>>?): SchedState {
        var n = s.copy(loading = false)
        proposals?.let { r -> n = r.value?.let { v -> n.copy(proposals = v.sortedBy(::key), selected = n.selected.filter { id -> v.any { it.id == id } }.toSet(), loadError = null) } ?: n.copy(loadError = r.failure) }
        rides?.let { r -> n = r.value?.let { v -> n.copy(rides = v.sortedBy { it.scheduledAt }) } ?: n.copy(loadError = r.failure) }
        return n
    }

    fun accepted(s: SchedState, ids: List<String>, bundle: Boolean, result: AcceptResult): SchedState {
        val done = s.copy(busy = s.busy - ids.toSet(), bundleBusy = false)
        val props = s.proposals.orEmpty()
        return when (result) {
            is AcceptResult.Confirmed -> {
                val rideIds = result.accepted.map { it.id }.toSet()
                val merged = (s.rides.orEmpty().filter { it.id !in rideIds } + result.accepted).sortedBy { it.scheduledAt }
                done.copy(
                    rides = merged, proposals = props.filter { it.ride.id !in rideIds && it.id !in ids }, selected = s.selected - ids.toSet(),
                    notice = SchedNotice(if (bundle) NoticeKind.BUNDLE_ACCEPTED else NoticeKind.ACCEPTED, count = result.accepted.size),
                )
            }
            is AcceptResult.Failed -> {
                val lines = result.rejected.mapNotNull { r -> props.firstOrNull { it.id == r.proposalId }?.let { line(it, RejectReason.of(r.reason)) } }
                // Rides that are gone for good leave the list at once; a pure schedule clash stays (the driver may pick another set).
                val gone = result.rejected.filter { RejectReason.of(it.reason).let { r -> r == RejectReason.TAKEN || r == RejectReason.EXPIRED } }.map { it.proposalId }.toMutableSet()
                if (!bundle && (result.failure == DispatchFailure.TAKEN || result.failure == DispatchFailure.UNAVAILABLE)) gone += ids
                done.copy(proposals = props.filter { it.id !in gone }, selected = s.selected - gone, notice = SchedNotice(NoticeKind.FAILED, result.failure, lines))
            }
        }
    }

    fun declined(s: SchedState, id: String, failure: DispatchFailure?) =
        if (failure == null) s.copy(busy = s.busy - id, selected = s.selected - id, proposals = s.proposals?.filter { it.id != id }, notice = SchedNotice(NoticeKind.DECLINED))
        else s.copy(busy = s.busy - id, notice = SchedNotice(NoticeKind.FAILED, failure))

    fun readyDone(s: SchedState, id: String, ok: Boolean, failure: DispatchFailure?) =
        if (ok) s.copy(busy = s.busy - id, rides = s.rides?.map { if (it.id == id) it.copy(ready = true) else it }, notice = SchedNotice(NoticeKind.READY))
        else s.copy(busy = s.busy - id, notice = SchedNotice(NoticeKind.FAILED, failure ?: DispatchFailure.GENERIC))

    fun cancelDone(s: SchedState, id: String, replacement: Int?, failure: DispatchFailure?) =
        if (replacement != null) s.copy(busy = s.busy - id, confirmCancel = null, rides = s.rides?.filter { it.id != id }, notice = SchedNotice(NoticeKind.CANCELLED, replacement = replacement))
        else s.copy(busy = s.busy - id, confirmCancel = null, notice = SchedNotice(NoticeKind.FAILED, failure ?: DispatchFailure.GENERIC))
}

/** Value or failure of one read (kept separate from SchedCall so the reducer stays Android-free). */
data class SchedCallResult<T>(val value: T?, val failure: DispatchFailure? = null)
