import Combine
import Foundation
import SwiftData

/// Offline-first sync queue.
///
/// Rules (V1 spec, non-negotiable):
/// 1. Every mutation made offline is stored locally (SwiftData) with its
///    original idempotency key and shown as Pending Synchronization — never
///    as confirmed. The queue survives a restart (Phase 2, I2).
/// 2. When connectivity returns, records are sent in creation order with
///    their original idempotency key, so a retry is never applied twice.
///    Replay prefers the batch endpoint `POST /sync/queue`
///    (`uploadSyncQueue`); records the batch does not confirm fall back to
///    the individual endpoint.
/// 3. Retry uses exponential backoff (2s, 4s, 8s … capped at 60s) and stops
///    after 5 attempts, marking the record Synchronization Failed.
/// 4. Reads (history, saved places) work from the SwiftData cache offline
///    and are labelled Available Offline.
@MainActor
final class OfflineSyncService: ObservableObject {
    static let shared = OfflineSyncService()
    @Published private(set) var pending: [SyncRecord] = []
    @Published private(set) var isSyncing = false

    private let api = APIClient.shared
    private let maxAttempts = 5
    private let baseDelaySeconds = 2.0
    private var cancellables = Set<AnyCancellable>()
    /// The ModelContext the queue persists into; bound by KHERJAApp on launch.
    private var boundContext: ModelContext?

    private init() {
        // Auto-sync on reconnect (I2): when the monitor flips to online,
        // replay the persisted queue if a context is bound yet.
        NetworkMonitor.shared.$isOnline
            .dropFirst()
            .sink { [weak self] online in
                guard let self else { return }
                if online, let context = self.boundContext {
                    Task { await self.syncAll(context: context) }
                }
            }
            .store(in: &cancellables)
    }

    /// Binds the SwiftData context (call from KHERJAApp on launch), loads
    /// any queue persisted by a previous run, and syncs if online.
    func bind(context: ModelContext) async {
        boundContext = context
        loadPending(from: context)
        await syncAll(context: context)
    }

    func loadPending(from context: ModelContext) {
        // #Predicate cannot refer to an enum case: the macro turns
        // `SyncState.pendingSync` into an illegal `\.pendingSync` key path,
        // so capture the raw values as plain locals first.
        let pendingRaw = SyncState.pendingSync.rawValue
        let failedRaw = SyncState.syncFailed.rawValue
        let descriptor = FetchDescriptor<StoredSyncRecord>(
            predicate: #Predicate { $0.stateRaw == pendingRaw || $0.stateRaw == failedRaw },
            sortBy: [SortDescriptor(\.createdAt)])
        pending = (try? context.fetch(descriptor))?.map(\.asSyncRecord) ?? []
    }

    /// Enqueues a mutation AND persists it immediately (SwiftData), so it
    /// survives a restart. Callers must enqueue ONLY when offline or when
    /// the direct call failed — never both (I3).
    @discardableResult
    func enqueue(operation: SyncRecord.Operation, payload: some Encodable,
                 idempotencyKey: String? = nil, context: ModelContext? = nil) -> SyncRecord {
        let data = (try? JSONEncoder().encode(payload)) ?? Data()
        let record = SyncRecord(operation: operation, payload: data, idempotencyKey: idempotencyKey)
        pending.append(record)
        persist(record, in: context ?? boundContext)
        return record
    }

    func backoffDelay(for attempts: Int) -> TimeInterval {
        min(baseDelaySeconds * pow(2.0, Double(max(0, attempts - 1))), 60)
    }

    /// Sends every pending record, in order. Safe to call on reconnect.
    /// Batch first (`POST /sync/queue`); anything the batch leaves
    /// unconfirmed is replayed individually.
    func syncAll(context: ModelContext) async {
        boundContext = context
        guard NetworkMonitor.shared.isOnline, !isSyncing else { return }
        loadPending(from: context)
        guard !pending.isEmpty else { return }
        isSyncing = true
        defer { isSyncing = false }
        await syncViaBatch(context: context)
        for record in pending.sorted(by: { $0.createdAt < $1.createdAt }) {
            await sync(record, context: context)
        }
        refreshPending(from: context)
    }

    /// Batch replay via `POST /sync/queue` (max 100 ops). Per-operation
    /// results: `confirmed` records are removed, `conflict` records are
    /// marked failed (the server already applied / rejected them — replaying
    /// would be wrong), `failed` records stay pending for individual retry.
    func syncViaBatch(context: ModelContext) async {
        let records = pending.sorted(by: { $0.createdAt < $1.createdAt })
        guard !records.isEmpty else { return }
        let operations = records.compactMap { syncOperation(for: $0) }
        guard !operations.isEmpty else { return }
        do {
            let results = try await api.uploadSyncQueue(operations: operations)
            for result in results {
                guard let index = pending.firstIndex(where: { $0.idempotencyKey == result.clientMutationId }) else { continue }
                var record = pending[index]
                switch result.status {
                case "confirmed":
                    pending.remove(at: index)
                    deletePersisted(record, in: context)
                case "conflict":
                    record.state = .syncFailed
                    record.lastError = result.conflictReason ?? "Conflict — already applied server-side"
                    pending[index] = record
                    persist(record, in: context)
                default:
                    record.lastError = "Batch replay failed (HTTP \(result.httpStatus ?? 0))"
                    pending[index] = record
                    persist(record, in: context)
                }
            }
        } catch {
            // Batch unavailable: individual replay below handles the records.
        }
    }

    private func sync(_ record: SyncRecord, context: ModelContext) async {
        var mutable = record
        mutable.attempts += 1
        do {
            try await send(mutable)
            mutable.state = .confirmedOnline
            pending.removeAll { $0.id == record.id }
            deletePersisted(mutable, in: context)
        } catch {
            mutable.lastError = error.localizedDescription
            if mutable.attempts >= maxAttempts {
                mutable.state = .syncFailed
            } else {
                mutable.state = .pendingSync
                mutable.nextRetryAt = Date().addingTimeInterval(backoffDelay(for: mutable.attempts))
            }
            if let idx = pending.firstIndex(where: { $0.id == record.id }) { pending[idx] = mutable }
            persist(mutable, in: context)
        }
    }

    /// Maps one queued record to its batch `SyncOperation` (bare API path +
    /// JSON body). Returns nil for records whose payload cannot be decoded —
    /// those are replayed individually instead.
    func syncOperation(for record: SyncRecord) -> SyncOperation? {
        let decoder = JSONDecoder()
        let body: [String: JSONValue]?
        let method = "POST"
        let path: String
        switch record.operation {
        case .createRide:
            guard let ride = try? decoder.decode(Ride.self, from: record.payload) else { return nil }
            let request = RideCreateRequest(pickup: ride.pickup, dropoff: ride.destination,
                                            vehicleType: ride.vehicleType, paymentMethod: ride.paymentMethod,
                                            proposedFare: ride.proposedFare,
                                            idempotencyKey: record.idempotencyKey)
            body = Self.jsonObject(request); path = "/rides"
        case .cancelRide:
            guard let dict = try? decoder.decode([String: String].self, from: record.payload),
                  let id = dict["rideId"] else { return nil }
            body = ["reason": .string("changed_plans")]; path = "/rides/\(id)/cancel"
        case .rateRide:
            guard let rating = try? decoder.decode(Rating.self, from: record.payload) else { return nil }
            let request = RatingRequest(targetType: rating.targetType, targetId: rating.targetId,
                                        stars: rating.stars, comment: rating.comment,
                                        idempotencyKey: record.idempotencyKey)
            body = Self.jsonObject(request); path = "/ratings"
        case .createParcel:
            guard let parcel = try? decoder.decode(Parcel.self, from: record.payload) else { return nil }
            body = Self.jsonObject(ParcelCreateRequest(parcel: parcel, idempotencyKey: record.idempotencyKey))
            path = "/parcels"
        case .confirmParcelDelivery:
            guard let dict = try? decoder.decode([String: String].self, from: record.payload),
                  let id = dict["parcelId"] else { return nil }
            body = ["pin": .string(dict["pin"] ?? "")]; path = "/parcels/\(id)/confirm-delivery"
        case .updateDriverStatus:
            guard let dict = try? decoder.decode([String: Bool].self, from: record.payload) else { return nil }
            body = [:]; path = (dict["online"] ?? false) ? "/drivers/online" : "/drivers/offline"
        case .acceptRequest:
            guard let dict = try? decoder.decode([String: String].self, from: record.payload),
                  let id = dict["rideId"] else { return nil }
            body = [:]; path = "/drivers/requests/\(id)/accept"
        case .declineRequest:
            guard let dict = try? decoder.decode([String: String].self, from: record.payload),
                  let id = dict["rideId"] else { return nil }
            body = [:]; path = "/drivers/requests/\(id)/decline"
        case .createGoodsDelivery:
            guard let dict = try? decoder.decode([String: JSONValue].self, from: record.payload) else { return nil }
            body = dict; path = "/goods-deliveries"
        case .createSupportTicket:
            guard let dict = try? decoder.decode([String: JSONValue].self, from: record.payload) else { return nil }
            body = dict; path = "/support/tickets"
        case .createSavedAddress:
            guard let dict = try? decoder.decode([String: JSONValue].self, from: record.payload) else { return nil }
            body = dict; path = "/users/me/addresses"
        }
        return SyncOperation(clientMutationId: record.idempotencyKey, method: method,
                             path: path, body: body, queuedAt: record.createdAt)
    }

    /// Encodes a request struct to a `[String: JSONValue]` object for the
    /// batch queue (nil fields are dropped by the encoder's `encodeIfPresent`
    /// behaviour of the structs' synthesized encoding where applicable).
    static func jsonObject(_ value: some Encodable) -> [String: JSONValue]? {
        guard let data = try? JSONEncoder().encode(value),
              let object = try? JSONDecoder().decode([String: JSONValue].self, from: data) else { return nil }
        return object
    }

    /// Dispatches one record to the matching endpoint, reusing the record's
    /// original idempotency key (I4) — a retry is never applied twice.
    private func send(_ record: SyncRecord) async throws {
        let decoder = JSONDecoder()
        switch record.operation {
        case .createRide:
            let ride = try decoder.decode(Ride.self, from: record.payload)
            _ = try await api.createRide(pickup: ride.pickup, destination: ride.destination,
                                         vehicleType: ride.vehicleType, paymentMethod: ride.paymentMethod,
                                         proposedFare: ride.proposedFare,
                                         idempotencyKey: record.idempotencyKey)
        case .cancelRide:
            let body = try decoder.decode([String: String].self, from: record.payload)
            guard let id = UUID(uuidString: body["rideId"] ?? "") else { throw APIError.decoding }
            _ = try await api.cancelRide(id: id, idempotencyKey: record.idempotencyKey)
        case .rateRide:
            let rating = try decoder.decode(Rating.self, from: record.payload)
            _ = try await api.createRating(targetType: rating.targetType, targetId: rating.targetId,
                                           stars: rating.stars, comment: rating.comment,
                                           idempotencyKey: record.idempotencyKey)
        case .createParcel:
            let parcel = try decoder.decode(Parcel.self, from: record.payload)
            _ = try await api.createParcel(parcel, idempotencyKey: record.idempotencyKey)
        case .confirmParcelDelivery:
            let body = try decoder.decode([String: String].self, from: record.payload)
            guard let id = UUID(uuidString: body["parcelId"] ?? "") else { throw APIError.decoding }
            _ = try await api.confirmParcelDelivery(id: id, pin: body["pin"] ?? "", idempotencyKey: record.idempotencyKey)
        case .updateDriverStatus:
            let body = try decoder.decode([String: Bool].self, from: record.payload)
            _ = try await api.setDriverOnline(body["online"] ?? false, idempotencyKey: record.idempotencyKey)
        case .acceptRequest:
            let body = try decoder.decode([String: String].self, from: record.payload)
            guard let id = UUID(uuidString: body["rideId"] ?? "") else { throw APIError.decoding }
            _ = try await api.acceptRequest(id: id, idempotencyKey: record.idempotencyKey)
        case .declineRequest:
            let body = try decoder.decode([String: String].self, from: record.payload)
            guard let id = UUID(uuidString: body["rideId"] ?? "") else { throw APIError.decoding }
            _ = try await api.declineRequest(id: id, idempotencyKey: record.idempotencyKey)
        case .createGoodsDelivery:
            let body = try decoder.decode([String: JSONValue].self, from: record.payload)
            _ = try await api.createGoodsDelivery(
                category: GoodsCategory(rawValue: body["category"]?.stringValue ?? "parcel") ?? .parcel,
                pickupAddress: body["pickup_address"]?.stringValue ?? "",
                dropoffAddress: body["dropoff_address"]?.stringValue ?? "",
                description: body["description"]?.stringValue,
                weightKg: body["weight_kg"]?.doubleValue,
                fare: body["fare"]?.intValue,
                paymentMethod: Payment.Method(rawValue: body["payment_method"]?.stringValue ?? "cash") ?? .cash)
        case .createSupportTicket:
            let body = try decoder.decode([String: JSONValue].self, from: record.payload)
            _ = try await api.createSupportTicket(
                subject: body["subject"]?.stringValue ?? "",
                category: SupportTicket.Category(rawValue: body["category"]?.stringValue ?? "other") ?? .other,
                message: body["message"]?.stringValue ?? "",
                referenceId: body["reference_id"]?.stringValue.flatMap(UUID.init(uuidString:)))
        case .createSavedAddress:
            let body = try decoder.decode([String: JSONValue].self, from: record.payload)
            _ = try await api.createSavedAddress(
                label: SavedAddress.Label(rawValue: body["label"]?.stringValue ?? "other") ?? .other,
                name: body["name"]?.stringValue,
                addressText: body["address_text"]?.stringValue ?? "",
                latitude: body["latitude"]?.doubleValue,
                longitude: body["longitude"]?.doubleValue)
        }
    }

    private func persist(_ record: SyncRecord, in context: ModelContext?) {
        guard let context else { return }
        let id = record.id
        let existing = FetchDescriptor<StoredSyncRecord>(predicate: #Predicate { $0.id == id })
        (try? context.fetch(existing))?.forEach { context.delete($0) }
        context.insert(StoredSyncRecord(record: record))
        try? context.save()
    }

    private func deletePersisted(_ record: SyncRecord, in context: ModelContext) {
        let id = record.id
        let existing = FetchDescriptor<StoredSyncRecord>(predicate: #Predicate { $0.id == id })
        (try? context.fetch(existing))?.forEach { context.delete($0) }
        try? context.save()
    }

    private func refreshPending(from context: ModelContext) {
        loadPending(from: context)
    }
}

extension JSONValue {
    var stringValue: String? { if case .string(let v) = self { return v }; return nil }
    var intValue: Int? {
        switch self {
        case .int(let v): return v
        case .double(let v): return Int(v.rounded())
        default: return nil
        }
    }
    var doubleValue: Double? {
        switch self {
        case .double(let v): return v
        case .int(let v): return Double(v)
        default: return nil
        }
    }
}
