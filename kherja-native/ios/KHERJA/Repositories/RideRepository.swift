import Foundation
import SwiftData

/// Rides: online path talks to the API; offline path stores locally and
/// queues a sync record. A ride created offline is returned with
/// `syncState == .pendingSync` — the UI must say so, not "booked".
/// Negotiation: a ride created with a proposed fare is `offered` server-side;
/// drivers counter via `POST /rides/{id}/counter-offer` and the passenger
/// accepts via `POST /rides/{id}/offers/{offerId}/accept`.
@MainActor
final class RideRepository: ObservableObject {
    private let api = APIClient.shared
    private let sync = OfflineSyncService.shared

    /// Server message from the last rejected booking (4xx), if any — the
    /// ViewModel surfaces it instead of showing the ride as pending.
    @Published var lastBookError: String?
    /// Server error `code` from the last rejected booking (e.g. WOMEN_DRIVER_NOT_ALLOWED), for code-specific UI.
    @Published var lastBookErrorCode: String?

    /// `referenceFareDZD` is the board starting fare for the picked tier
    /// (Economy 320 / Comfort 470 / Moto 250). Offline only: the fallback
    /// estimate uses it, so the tier rows keep showing the board fares
    /// with no connection. Online the server estimate is used instead.
    func estimate(pickup: Place, destination: Place, vehicleType: VehicleType,
                  referenceFareDZD: Int? = nil) async -> [FareEstimate] {
        if !NetworkMonitor.shared.isOnline {
            // Offline estimate from the reference fare table only, labelled as such.
            return [FareEstimate(vehicleType: vehicleType,
                                 priceDZD: referenceFareDZD ?? (vehicleType == .car ? 320 : 250),
                                 distanceKm: 6.2, etaMinutes: 4)]
        }
        return (try? await api.estimateFare(pickup: pickup, destination: destination, vehicleType: vehicleType)) ?? []
    }

    /// Books a ride with the passenger's proposed price (nil = server fare).
    /// Returns the server ride (`offered` when a price was proposed) or, when
    /// offline, a local ride marked Pending Synchronization.
    /// A server rejection (4xx: invalid fare, not authorised, …) is NOT
    /// queued and NOT shown as pending: the ride comes back `.syncFailed`
    /// with the server message in `lastBookError`, so the UI can show the
    /// error and offer a retry. Only offline / transient (5xx / network)
    /// failures are queued for sync.
    func book(_ ride: Ride, context: ModelContext) async -> Ride {
        var pending = ride
        if NetworkMonitor.shared.isOnline {
            // The ride's own idempotency key travels with the call (I4).
            do {
                let confirmed = try await api.createRide(
                    pickup: ride.pickup, destination: ride.destination,
                    vehicleType: ride.vehicleType, paymentMethod: ride.paymentMethod,
                    proposedFare: ride.proposedFare, preferFemaleDriver: ride.preferFemaleDriver,
                    idempotencyKey: ride.idempotencyKey)
                context.insert(StoredRide(ride: confirmed)); try? context.save()
                lastBookError = nil; lastBookErrorCode = nil
                return confirmed
            } catch let error as APIError {
                // Hard server rejection (4xx / unauthorised): do not queue
                // (replay would fail the same way) and do not pretend it
                // is pending. Anything else is transient — fall through
                // to the queue below.
                let hardRejection: Bool
                switch error {
                case .api(_, _, let status, _): hardRejection = (400..<500).contains(status)
                case .unauthorized: hardRejection = true
                default: hardRejection = false
                }
                if hardRejection {
                    lastBookError = error.localizedDescription
                    lastBookErrorCode = error.code
                    // A 4xx-refused request must never be written to history or queued (women refusal included).
                    pending.syncState = .syncFailed
                    return pending
                }
            } catch {
                // Network failure — fall through to the queue below.
            }
        }
        // Offline (or the direct call failed transiently): store locally and
        // queue for sync with the SAME key — never enqueue AND send live (I3).
        lastBookError = nil; lastBookErrorCode = nil
        pending.syncState = .pendingSync
        _ = sync.enqueue(operation: .createRide, payload: pending,
                         idempotencyKey: ride.idempotencyKey, context: context)
        context.insert(StoredRide(ride: pending)); try? context.save()
        return pending
    }

    func cancel(_ ride: Ride, context: ModelContext) async {
        let key = UUID().uuidString
        if NetworkMonitor.shared.isOnline {
            if (try? await api.cancelRide(id: ride.id, idempotencyKey: key)) != nil { return }
        }
        // Offline or the direct call failed: queue with the same key (I3).
        _ = sync.enqueue(operation: .cancelRide, payload: ["rideId": ride.id.uuidString],
                         idempotencyKey: key, context: context)
    }

    /// (I12) Fetches server history and merges it into the local cache
    /// (dedupe by id), so a fresh install shows real history, not an empty list.
    func fetchServerHistory(context: ModelContext) async {
        guard NetworkMonitor.shared.isOnline else { return }
        let serverRides = (try? await api.rides()) ?? []
        for ride in serverRides {
            let id = ride.id
            let existing = FetchDescriptor<StoredRide>(predicate: #Predicate { $0.id == id })
            if (try? context.fetch(existing))?.isEmpty ?? true {
                context.insert(StoredRide(ride: ride))
            }
        }
        try? context.save()
    }

    func offers(for rideId: UUID) async -> [RideOffer] {
        guard NetworkMonitor.shared.isOnline else { return [] }
        return (try? await api.rideOffers(rideId: rideId)) ?? []
    }

    func proposePrice(rideId: UUID, fare: Int) async -> RideOffer? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await api.proposePrice(rideId: rideId, proposedFare: fare)
    }

    func acceptOffer(rideId: UUID, offerId: UUID) async -> Ride? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await api.acceptOffer(rideId: rideId, offerId: offerId)
    }

    func declineOffer(rideId: UUID, offerId: UUID) async -> Ride? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await api.declineOffer(rideId: rideId, offerId: offerId,
                                           idempotencyKey: UUID().uuidString)
    }

    func history(context: ModelContext) -> [StoredRide] {
        let descriptor = FetchDescriptor<StoredRide>(sortBy: [SortDescriptor(\.createdAt, order: .reverse)])
        return (try? context.fetch(descriptor)) ?? []
    }
}
