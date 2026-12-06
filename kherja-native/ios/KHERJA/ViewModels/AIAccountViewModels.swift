import Foundation
import Combine

// Scheduled rides, routines and memory & preferences (passenger). Every mutation needs internet and shows the SERVER's answer:
// lists are replaced by the object the server returns, a failure never looks like success, nothing is queued offline.
// NOT VERIFIED: never compiled against the SDK, never run against a backend.

@MainActor
private func guarded<T>(_ block: () async throws -> T) async -> Result<T, AIFailure> {
    guard NetworkMonitor.shared.isOnline else { return .failure(.offline) }
    do { return .success(try await block()) } catch { return .failure(AIFailure.map(error)) }
}

// MARK: Scheduled rides

@MainActor
final class ScheduledRidesViewModel: ObservableObject {
    @Published private(set) var loading = true
    @Published private(set) var rides: [AIScheduledRide] = []
    @Published private(set) var error: AIFailure?
    @Published private(set) var busyId: String?
    @Published var actionError: AIFailure?
    @Published var doneNotice = false
    private let api = APIClient.shared

    func load() async {
        loading = true; error = nil
        switch await guarded({ try await api.scheduledRides() }) {
        case .success(let list): rides = list.sorted { $0.scheduledAt < $1.scheduledAt }
        case .failure(let f): error = f
        }
        loading = false
    }

    func cancel(_ id: String) async { await mutate(id) { try await self.api.cancelScheduledRide(id: id) } }
    func reschedule(_ id: String, date: String, time: String) async {
        await mutate(id) { try await self.api.rescheduleRide(id: id, date: date, time: time) }
    }

    // The list is replaced by the server's returned ride: the state shown is always the server's.
    private func mutate(_ id: String, _ call: () async throws -> AIScheduledRide) async {
        guard busyId == nil else { return }
        busyId = id; actionError = nil; doneNotice = false
        switch await guarded(call) {
        case .success(let ride):
            rides = rides.map { $0.id == id ? ride : $0 }
            doneNotice = true
        case .failure(let f): actionError = f
        }
        busyId = nil
    }
}

// MARK: Routines

@MainActor
final class RoutinesViewModel: ObservableObject {
    @Published private(set) var loading = true
    @Published private(set) var routines: [AIRoutine] = []
    @Published private(set) var error: AIFailure?
    @Published private(set) var busyId: String?
    @Published var actionError: AIFailure?
    @Published private(set) var saving = false
    @Published var saved = false
    private let api = APIClient.shared

    func load() async {
        loading = true; error = nil
        switch await guarded({ try await api.routines() }) {
        case .success(let list):
            routines = list
            loading = false
            // The list endpoint has no per-occurrence state; the detail endpoint does.
            for r in list { if case .success(let d) = await guarded({ try await api.routine(id: r.id) }) { replace(d) } }
        case .failure(let f):
            error = f; loading = false
        }
    }

    private func replace(_ r: AIRoutine) { routines = routines.map { $0.id == r.id ? r : $0 } }

    func pause(_ id: String) async { await mutate(id) { try await self.api.pauseRoutine(id: id) } }
    func resume(_ id: String) async { await mutate(id) { try await self.api.resumeRoutine(id: id) } }
    func skipDay(_ id: String, date: String, skip: Bool) async { await mutate(id) { try await self.api.skipRoutineDay(id: id, date: date, skip: skip) } }

    func delete(_ id: String) async {
        guard busyId == nil else { return }
        busyId = id; actionError = nil
        switch await guarded({ try await api.deleteRoutine(id: id) }) {
        case .success: routines.removeAll { $0.id == id }
        case .failure(let f): actionError = f
        }
        busyId = nil
    }

    private func mutate(_ id: String, _ call: () async throws -> AIRoutine) async {
        guard busyId == nil else { return }
        busyId = id; actionError = nil
        switch await guarded(call) {
        case .success(let r): replace(r)
        case .failure(let f): actionError = f
        }
        busyId = nil
    }

    /// Create (id == nil) or edit. `saved` flips true only after the server accepted it.
    func save(_ id: String?, _ draft: AIRoutineDraft) async {
        guard !saving, draft.isValid else { return }
        saving = true; actionError = nil; saved = false
        let result: Result<AIRoutine, AIFailure>
        if let id { result = await guarded({ try await api.editRoutine(id: id, draft: draft) }) }
        else { result = await guarded({ try await api.createRoutine(draft) }) }
        switch result {
        case .success(let r):
            if routines.contains(where: { $0.id == r.id }) { replace(r) } else { routines.insert(r, at: 0) }
            saved = true
        case .failure(let f): actionError = f
        }
        saving = false
    }
}

// MARK: Memory & preferences

@MainActor
final class MemoryViewModel: ObservableObject {
    @Published private(set) var loading = true
    @Published private(set) var prefs = AIPrefs()
    @Published private(set) var error: AIFailure?
    @Published private(set) var busy = false
    @Published var actionError: AIFailure?
    @Published private(set) var consentWithdrawn = false
    private let api = APIClient.shared

    func load() async {
        loading = true; error = nil
        switch await guarded({ try await api.aiPrefs() }) {
        case .success(let p): prefs = p
        case .failure(let f): error = f
        }
        loading = false
    }

    func setMemory(_ on: Bool) async { await write { try await self.api.aiSetPref(key: "memory_enabled", value: .bool(on)) } }
    func setProactive(_ on: Bool) async { await write { try await self.api.aiSetPref(key: "proactive_notifications", value: .bool(on)) } }
    func setPref(_ key: String, _ value: AIJSON) async { await write { try await self.api.aiSetPref(key: key, value: value) } }
    func forget(_ key: String) async { await write { try await self.api.aiDeletePref(key: key) } }
    func forgetAll() async { await write { try await self.api.aiDeleteAllPrefs() } }

    func withdrawConsent() async {
        switch await guarded({ try await api.aiWithdrawConsent() }) {
        case .success: consentWithdrawn = true
        case .failure(let f): actionError = f
        }
    }

    /// After every write the screen shows what the server now stores (re-read), not what we assumed.
    private func write(_ call: () async throws -> Void) async {
        guard !busy else { return }
        busy = true; actionError = nil
        switch await guarded(call) {
        case .failure(let f): actionError = f
        case .success:
            switch await guarded({ try await api.aiPrefs() }) {
            case .success(let p): prefs = p
            case .failure(let f): actionError = f
            }
        }
        busy = false
    }
}
