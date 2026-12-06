import Foundation
import SwiftData

/// Parcels: same offline contract as rides. A parcel is only "delivered"
/// after the recipient PIN is confirmed by the server (PIN-only).
/// The server generates the delivery PIN at creation and returns it once,
/// to the sender; the client never invents one.
@MainActor
final class ParcelRepository: ObservableObject {
    private let api = APIClient.shared
    private let sync = OfflineSyncService.shared

    func estimate(pickup: Place, destination: Place, size: ParcelSize, weightKg: Double) async -> Int? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        let response = try? await api.estimateParcel(pickup: pickup, destination: destination,
                                                     size: size, weightKg: weightKg)
        return response.map { Int($0.priceDZD.rounded()) }
    }

    func book(_ parcel: Parcel, context: ModelContext) async -> Parcel {
        var pending = parcel
        if NetworkMonitor.shared.isOnline,
           let confirmed = try? await api.createParcel(parcel, idempotencyKey: parcel.idempotencyKey,
                                                       preferFemaleDriver: parcel.preferFemaleDriver) {
            context.insert(StoredParcel(parcel: confirmed)); try? context.save()
            return confirmed
        }
        pending.syncState = .pendingSync
        _ = sync.enqueue(operation: .createParcel, payload: pending,
                         idempotencyKey: parcel.idempotencyKey, context: context)
        context.insert(StoredParcel(parcel: pending)); try? context.save()
        return pending
    }

    /// (I12) Fetches server parcel history and merges it into the local cache.
    func fetchServerHistory(context: ModelContext) async {
        guard NetworkMonitor.shared.isOnline else { return }
        let serverParcels = (try? await api.parcels()) ?? []
        for parcel in serverParcels {
            let id = parcel.id
            let existing = FetchDescriptor<StoredParcel>(predicate: #Predicate { $0.id == id })
            if (try? context.fetch(existing))?.isEmpty ?? true {
                context.insert(StoredParcel(parcel: parcel))
            }
        }
        try? context.save()
    }

    /// The parcel itself (current stage included). Offline: nil — the UI
    /// shows the last cached stage only.
    func tracking(id: UUID) async -> Parcel? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await api.parcel(id: id)
    }

    /// The 7-stage tracking timeline for a parcel.
    func trackingEvents(id: UUID) async -> [ParcelTrackingEvent] {
        guard NetworkMonitor.shared.isOnline else { return [] }
        return (try? await api.parcelTracking(id: id))?.events ?? []
    }

    func confirmDelivery(parcelId: UUID, pin: String) async -> Bool {
        // Contract v2 §1: offline = signed event (PENDING_SYNC), never claimed as delivered.
        let outcome = await DeliveryConfirmationService.shared.confirm(orderType: .parcel, orderId: parcelId, pin: pin) {
            _ = try await self.api.confirmParcelDelivery(id: parcelId, pin: pin, idempotencyKey: UUID().uuidString)
        }
        return outcome == .confirmed
    }
}
