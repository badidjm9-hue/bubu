import Foundation

// DRIVER side of BUBU night dispatch / scheduled programme (AI_CONTRACT_V1 section 7). PURE Foundation (Linux-tested).
// Port of android ScheduledDriverState.kt + SchedWire. Rules:
//  - a ride moves to "accepted" ONLY from a 200 with `confirmed_by_backend: true` AND the ride in `accepted`;
//  - every other outcome leaves the lists as the server last said and shows an honest reason;
//  - fares are labelled "expected", never guaranteed; a notification never accepts anything.

/// Why a ride could not be taken, in terms the driver understands.
enum RejectReason: Equatable {
    case taken, expired, timeConflict, commission, other
    static func of(_ raw: String?) -> RejectReason {
        switch raw {
        case "taken", "lost", "closed": return .taken
        case "expired": return .expired
        case "time_conflict": return .timeConflict
        case "commission_overdue": return .commission
        default: return .other
        }
    }
    var messageKey: String {
        switch self {
        case .taken: return "sd.r_taken"
        case .expired: return "sd.r_expired"
        case .timeConflict: return "sd.r_conflict"
        case .commission: return "sd.r_commission"
        case .other: return "sd.r_other"
        }
    }
}

/// Overall failure of an accept / bundle / ready / cancel call.
enum DispatchFailure: Equatable {
    case taken, conflict, unavailable, commission, offline, network, generic
    var messageKey: String {
        switch self {
        case .taken: return "sd.f_taken"
        case .conflict: return "sd.f_conflict"
        case .unavailable: return "sd.f_unavailable"
        case .commission: return "sd.f_commission"
        case .offline: return "sd.f_offline"
        case .network: return "sd.f_network"
        case .generic: return "sd.f_generic"
        }
    }
}

enum AcceptResult: Equatable {
    case confirmed(accepted: [SchedRideView], rejected: [SchedRejected])
    case failed(DispatchFailure, rejected: [SchedRejected])
}

enum SchedWire {
    /// Backend error code (+ `details.rejected`) -> failure. Unknown 409 = no longer available (never "accepted").
    static func failure(http: Int, code: String?, rejected: [SchedRejected] = []) -> AcceptResult {
        let f: DispatchFailure
        if code == "SCHEDULE_CONFLICT" { f = .conflict }
        else if code == "SCHEDULED_RIDE_TAKEN" { f = .taken }
        else if code == "COMMISSION_OVERDUE" { f = .commission }
        else if code == "PROPOSAL_NOT_AVAILABLE" || http == 404 || http == 409 || http == 410 { f = .unavailable }
        else { f = .generic }
        return .failed(f, rejected: rejected)
    }

    /// `details.rejected` out of a generic error `details` object.
    static func rejected(from details: AIJSON?) -> [SchedRejected] {
        (details?["rejected"]?.arr ?? []).map {
            SchedRejected(proposalId: $0["proposal_id"]?.str ?? "", scheduledRideId: $0["scheduled_ride_id"]?.str ?? "",
                          reason: $0["reason"]?.str ?? "")
        }
    }

    /// A 200 is only a confirmation when the server says so AND lists accepted rides; otherwise it is a failure.
    static func fromResponse(_ r: SchedAcceptResponse) -> AcceptResult {
        if r.confirmedByBackend && !r.accepted.isEmpty { return .confirmed(accepted: r.accepted, rejected: r.rejected) }
        if !r.rejected.isEmpty {
            let reasons = r.rejected.map { RejectReason.of($0.reason) }
            let f: DispatchFailure = reasons.contains(.timeConflict) ? .conflict : (reasons.contains(.taken) ? .taken : .unavailable)
            return .failed(f, rejected: r.rejected)
        }
        return .failed(.generic, rejected: [])
    }
}

enum NoticeKind: Equatable { case accepted, bundleAccepted, ready, cancelled, declined, failed }

/// One ride of a refused bundle, with the reason, so the driver sees WHICH ride clashes and why.
struct RejectLine: Equatable { var time: String; var route: String; var reason: RejectReason }

struct SchedNotice: Equatable {
    var kind: NoticeKind
    var failure: DispatchFailure?
    var lines: [RejectLine] = []
    var count = 0
    var replacement = 0
    var success: Bool { kind != .failed }
}

struct SchedState: Equatable {
    var tab = 0
    var proposals: [SchedProposal]?
    var rides: [SchedRideView]?
    var loading = true
    var loadError: DispatchFailure?
    var selected: Set<String> = []
    var busy: Set<String> = []
    var bundleBusy = false
    var notice: SchedNotice?
    var confirmCancel: String?
}

struct SchedCallResult<T> {
    var value: T?
    var failure: DispatchFailure?
}

enum SchedReducer {
    private static func line(_ p: SchedProposal, _ r: RejectReason) -> RejectLine {
        RejectLine(time: p.ride.time, route: p.ride.pickup.addressText + " -> " + p.ride.dropoff.addressText, reason: r)
    }

    /// Overlap hint from the server's own `conflicts` (either direction). Travel-time clashes are decided by the server on accept.
    static func clashes(_ a: SchedProposal, _ b: SchedProposal) -> Bool { a.conflicts.contains(b.id) || b.conflicts.contains(a.id) }

    static func canSelect(_ s: SchedState, _ id: String) -> Bool {
        let all = s.proposals ?? []
        guard let p = all.first(where: { $0.id == id }) else { return false }
        if s.selected.contains(id) { return true }
        return !all.contains { s.selected.contains($0.id) && $0.id != id && clashes($0, p) }
    }

    static func toggle(_ s: SchedState, _ id: String) -> SchedState {
        var n = s
        if s.selected.contains(id) { n.selected.remove(id); n.notice = nil }
        else if canSelect(s, id) { n.selected.insert(id); n.notice = nil }
        return n
    }

    static func begin(_ s: SchedState, ids: [String], bundle: Bool) -> SchedState {
        var n = s
        n.busy.formUnion(ids)
        n.bundleBusy = bundle
        n.notice = nil
        return n
    }

    static func loaded(_ s: SchedState, proposals: SchedCallResult<[SchedProposal]>?, rides: SchedCallResult<[SchedRideView]>?) -> SchedState {
        var n = s
        n.loading = false
        if let r = proposals {
            if let v = r.value {
                n.proposals = v.sorted { $0.ride.scheduledAt < $1.ride.scheduledAt }
                n.selected = n.selected.filter { id in v.contains { $0.id == id } }
                n.loadError = nil
            } else { n.loadError = r.failure }
        }
        if let r = rides {
            if let v = r.value { n.rides = v.sorted { $0.scheduledAt < $1.scheduledAt } }
            else { n.loadError = r.failure }
        }
        return n
    }

    static func accepted(_ s: SchedState, ids: [String], bundle: Bool, result: AcceptResult) -> SchedState {
        var n = s
        n.busy.subtract(ids)
        n.bundleBusy = false
        let props = s.proposals ?? []
        switch result {
        case .confirmed(let accepted, _):
            let rideIds = Set(accepted.map { $0.id })
            let merged = ((s.rides ?? []).filter { !rideIds.contains($0.id) } + accepted).sorted { $0.scheduledAt < $1.scheduledAt }
            n.rides = merged
            n.proposals = props.filter { !rideIds.contains($0.ride.id) && !ids.contains($0.id) }
            n.selected.subtract(ids)
            n.notice = SchedNotice(kind: bundle ? .bundleAccepted : .accepted, failure: nil, count: accepted.count)
        case .failed(let failure, let rejected):
            let lines: [RejectLine] = rejected.compactMap { r in
                props.first(where: { $0.id == r.proposalId }).map { line($0, RejectReason.of(r.reason)) }
            }
            // Rides gone for good leave the list at once; a pure schedule clash stays (the driver may pick another set).
            var gone = Set(rejected.filter { [.taken, .expired].contains(RejectReason.of($0.reason)) }.map { $0.proposalId })
            if !bundle && (failure == .taken || failure == .unavailable) { gone.formUnion(ids) }
            n.proposals = props.filter { !gone.contains($0.id) }
            n.selected.subtract(gone)
            n.notice = SchedNotice(kind: .failed, failure: failure, lines: lines)
        }
        return n
    }

    static func declined(_ s: SchedState, id: String, failure: DispatchFailure?) -> SchedState {
        var n = s
        n.busy.remove(id)
        if failure == nil {
            n.selected.remove(id)
            n.proposals = s.proposals?.filter { $0.id != id }
            n.notice = SchedNotice(kind: .declined, failure: nil)
        } else {
            n.notice = SchedNotice(kind: .failed, failure: failure)
        }
        return n
    }

    static func readyDone(_ s: SchedState, id: String, ok: Bool, failure: DispatchFailure?) -> SchedState {
        var n = s
        n.busy.remove(id)
        if ok {
            n.rides = s.rides?.map { var r = $0; if r.id == id { r.ready = true }; return r }
            n.notice = SchedNotice(kind: .ready, failure: nil)
        } else {
            n.notice = SchedNotice(kind: .failed, failure: failure ?? .generic)
        }
        return n
    }

    static func cancelDone(_ s: SchedState, id: String, replacement: Int?, failure: DispatchFailure?) -> SchedState {
        var n = s
        n.busy.remove(id)
        n.confirmCancel = nil
        if let rep = replacement {
            n.rides = s.rides?.filter { $0.id != id }
            n.notice = SchedNotice(kind: .cancelled, failure: nil, replacement: rep)
        } else {
            n.notice = SchedNotice(kind: .failed, failure: failure ?? .generic)
        }
        return n
    }
}

/// Programme summary of the accepted list.
struct SchedSummary: Equatable {
    var count: Int
    var first: String
    var last: String
    var distanceKm: Double
    var fareDZD: Int

    static func of(_ rides: [SchedRideView]) -> SchedSummary? {
        guard !rides.isEmpty else { return nil }
        let sorted = rides.sorted { $0.scheduledAt < $1.scheduledAt }
        return SchedSummary(count: rides.count, first: sorted.first?.time ?? "", last: sorted.last?.time ?? "",
                            distanceKm: rides.reduce(0) { $0 + ($1.distanceKm ?? 0) },
                            fareDZD: Int(rides.reduce(0.0) { $0 + ($1.fareEstimateDZD ?? 0) }.rounded()))
    }
}
