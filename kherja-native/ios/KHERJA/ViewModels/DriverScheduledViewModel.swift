import Foundation
import Combine

/// Driver: "Tomorrow's rides" proposals + "My accepted rides". Every outcome comes from the server; after every write both lists are
/// re-read. A ride moves to "accepted" ONLY from a confirmed server answer (see SchedReducer / SchedWire, Linux-tested).
/// NOT VERIFIED: never compiled against the SDK, never run against a backend.
@MainActor
final class DriverScheduledViewModel: ObservableObject {
    @Published private(set) var s = SchedState()
    private let api = APIClient.shared

    private func call<T>(_ block: () async throws -> T) async -> SchedCallResult<T> {
        guard NetworkMonitor.shared.isOnline else { return SchedCallResult(value: nil, failure: .offline) }
        do { return SchedCallResult(value: try await block(), failure: nil) }
        catch { return SchedCallResult(value: nil, failure: DispatchFailure.map(error)) }
    }

    func load() async { await reload(initial: s.proposals == nil) }

    private func reload(initial: Bool = false) async {
        if initial { s.loading = true }
        let pr = await call { try await api.schedProposals() }
        let rr = await call { try await api.schedRides() }
        s = SchedReducer.loaded(s, proposals: pr, rides: rr)
    }

    func setTab(_ i: Int) { s.tab = i; s.notice = nil }
    func toggle(_ id: String) { s = SchedReducer.toggle(s, id) }
    func dismissNotice() { s.notice = nil }

    func accept(_ id: String) async {
        guard !s.busy.contains(id) else { return }
        s = SchedReducer.begin(s, ids: [id], bundle: false)
        let result = await accepting { try await self.api.schedAccept(id: id) }
        s = SchedReducer.accepted(s, ids: [id], bundle: false, result: result)
        await reload()
    }

    func acceptBundle() async {
        let ids = Array(s.selected)
        guard ids.count >= 2, !s.bundleBusy else { return }
        s = SchedReducer.begin(s, ids: ids, bundle: true)
        let result = await accepting { try await self.api.schedAcceptBundle(ids: ids) }
        s = SchedReducer.accepted(s, ids: ids, bundle: true, result: result)
        await reload()
    }

    private func accepting(_ block: () async throws -> SchedAcceptResponse) async -> AcceptResult {
        guard NetworkMonitor.shared.isOnline else { return .failed(.offline, rejected: []) }
        return await SchedAccepting.result(block)
    }

    func decline(_ id: String) async {
        guard !s.busy.contains(id) else { return }
        s = SchedReducer.begin(s, ids: [id], bundle: false)
        let r = await call { try await api.schedDecline(id: id) }
        s = SchedReducer.declined(s, id: id, failure: r.failure)
        if r.failure != nil { await reload() }
    }

    func ready(_ id: String) async {
        guard !s.busy.contains(id) else { return }
        s = SchedReducer.begin(s, ids: [id], bundle: false)
        let r = await call { try await api.schedReady(id: id).ready }
        s = SchedReducer.readyDone(s, id: id, ok: r.value == true, failure: r.failure)
        if r.failure != nil { await reload() }
    }

    func askCancel(_ id: String) { s.confirmCancel = id; s.notice = nil }
    func dismissCancel() { s.confirmCancel = nil }

    func confirmCancel() async {
        guard let id = s.confirmCancel, !s.busy.contains(id) else { return }
        s = SchedReducer.begin(s, ids: [id], bundle: false)
        let r = await call { try await api.schedCancel(id: id).replacementProposals }
        s = SchedReducer.cancelDone(s, id: id, replacement: r.value, failure: r.failure)
        await reload()
    }
}
