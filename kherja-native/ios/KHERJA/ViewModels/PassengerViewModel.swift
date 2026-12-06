import Foundation
import SwiftData

/// Passenger booking flow: Home → BookRide (propose your price) →
/// FindingDriver (driver offers / counter-offers) → Agreed → ActiveTrip →
/// Payment → Rating. State is explicit so the UI can never show a later
/// step before the earlier one is confirmed by the server (or queued).
/// Negotiation (inDrive-style): the passenger proposes a fare; drivers
/// accept it or counter-offer; the passenger accepts a counter or proposes
/// again. Nothing is "booked" until an offer is accepted.
@MainActor
final class PassengerViewModel: ObservableObject {
    enum BookingPhase { case idle, estimating, findingDriver, activeTrip, payment, rating, done }

    @Published var pickup: Place = .hayHydra
    @Published var destination: Place = .grandePoste
    @Published var vehicleType: VehicleType = .car
    @Published var estimates: [FareEstimate] = []
    /// The passenger's proposed fare in DZD. Defaults to the board
    /// starting fare for the default tier (Economy 320 DA); the
    /// slider/field in BookRide lets the passenger change it, and a live
    /// server estimate replaces it when one is available.
    @Published var proposedFare: Int = 320
    @Published var paymentMethod: Payment.Method = .cash
    /// Women-driver option (backend v3). Set from the confirm screen's toggle; only ever sent for a
    /// female profile (the UI hides the toggle otherwise, and the server rejects it with 403 anyway).
    @Published var preferFemaleDriver = false
    @Published var phase: BookingPhase = .idle
    @Published var currentRide: Ride?
    @Published var offers: [RideOffer] = []
    /// Multi-driver negotiation: one independent thread per driver (GET /rides/:id/driver-offers).
    @Published var threads: [DriverOfferThread] = []
    @Published var threadMessage: String?
    @Published var workingThreadId: String?
    @Published var agreedFare: Int?
    @Published var errorMessage: String?
    /// Latest server view of the active trip (`GET /trips/active`), polled by ActiveTripView.
    @Published var liveTrip: Trip?

    let repository = RideRepository()
    let location = LocationService()

    /// `referenceFareDZD` is the board starting fare for the tier the
    /// passenger picked (Economy 320 / Comfort 470 / Moto 250). It is used
    /// ONLY for the offline fallback estimate — online the server prices
    /// the ride and its estimate wins.
    func estimateFare(referenceFareDZD: Int? = nil) async {
        phase = .estimating
        estimates = await repository.estimate(pickup: pickup, destination: destination,
                                              vehicleType: vehicleType, referenceFareDZD: referenceFareDZD)
        if let estimate = estimates.first(where: { $0.vehicleType == vehicleType }) {
            proposedFare = estimate.priceDZD
        }
        phase = .idle
    }

    func bookRide(riderId: UUID, context: ModelContext) async {
        let ride = Ride(id: UUID(), idempotencyKey: UUID().uuidString,
                        riderId: riderId, rider: nil, driverId: nil, driver: nil,
                        vehicleType: vehicleType, pickup: pickup, destination: destination,
                        fareDZD: proposedFare, proposedFare: proposedFare,
                        distanceKm: nil, durationMinutes: nil, etaMinutes: nil,
                        paymentMethod: paymentMethod, status: .searching,
                        syncState: .confirmedOnline, trip: nil,
                        createdAt: Date(), completedAt: nil,
                        preferFemaleDriver: preferFemaleDriver)
        currentRide = await repository.book(ride, context: context)
        offers = []
        threads = []
        threadMessage = nil
        agreedFare = nil
        // Offline: the ride is Pending Synchronization — FindingDriver shows
        // that honestly instead of pretending a driver is being matched.
        // Server-rejected (syncFailed): surface the server error so the
        // user can fix it and retry, instead of failing silently.
        if currentRide?.syncState == .syncFailed {
            // Women-driver refusal (403): switch the option off and say why; a plain retry sends a normal request.
            if WomenDriver.isRefusal(code: repository.lastBookErrorCode) {
                preferFemaleDriver = false
                errorMessage = L("women.refused")
            } else {
                errorMessage = repository.lastBookError ?? L("ride.sync_failed")
            }
        } else {
            errorMessage = nil
        }
        phase = .findingDriver
        await refreshOffers()
    }

    func cancelRide(context: ModelContext) async {
        guard let ride = currentRide else { return }
        await repository.cancel(ride, context: context)
        currentRide = nil; offers = []; threads = []; agreedFare = nil; phase = .idle
    }

    // MARK: - Negotiation

    func refreshOffers() async {
        guard let ride = currentRide else { return }
        await refreshThreads()
        offers = await repository.offers(for: ride.id)
        if let accepted = offers.first(where: { $0.status == .accepted }) {
            agreedFare = accepted.fareDZD
        }
    }

    // MARK: - Multi-driver threads

    func refreshThreads() async {
        guard let ride = currentRide, ride.syncState != .pendingSync, NetworkMonitor.shared.isOnline else { return }
        if let response = try? await APIClient.shared.rideDriverOffers(rideId: ride.id) {
            threads = response.data
        }
    }

    private func threadError(_ error: Error) {
        if let api = error as? APIError, case .api(let code, _, let status, _) = api {
            if status == 409 || code == "OFFER_EXPIRED" || status == 410 {
                threadMessage = L("negotiation.thread_closed")
            } else {
                threadMessage = L("ride.sync_failed")
            }
        } else {
            threadMessage = L("ride.sync_failed")
        }
    }

    func counterThread(_ thread: DriverOfferThread, fare: Int) async {
        workingThreadId = thread.id
        defer { workingThreadId = nil }
        do {
            _ = try await APIClient.shared.counterDriverOffer(id: thread.id, fareDZD: fare, expectedVersion: thread.version)
            threadMessage = nil
        } catch { threadError(error) }
        await refreshThreads()
    }

    /// Passenger confirms ONE driver's current price: the server creates the trip and closes the other threads.
    func acceptThread(_ thread: DriverOfferThread) async {
        workingThreadId = thread.id
        defer { workingThreadId = nil }
        do {
            let response = try await APIClient.shared.passengerAcceptsOffer(id: thread.id, expectedVersion: thread.version)
            currentRide = response.ride
            agreedFare = response.ride.fareDZD
            threadMessage = nil
            phase = .activeTrip
        } catch { threadError(error) }
        await refreshThreads()
    }

    func rejectThread(_ thread: DriverOfferThread) async {
        workingThreadId = thread.id
        defer { workingThreadId = nil }
        do {
            _ = try await APIClient.shared.rejectDriverOffer(id: thread.id, expectedVersion: thread.version)
            threadMessage = nil
        } catch { threadError(error) }
        await refreshThreads()
    }

    /// Propose a (new) price for the current ride.
    func proposePrice(_ fare: Int) async {
        guard let ride = currentRide else { return }
        proposedFare = fare
        if let offer = await repository.proposePrice(rideId: ride.id, fare: fare) {
            offers.append(offer)
            currentRide?.status = .offered
            currentRide?.proposedFare = fare
            errorMessage = nil
        } else if NetworkMonitor.shared.isOnline {
            // Online and the server refused (or the call failed): say so —
            // previously the tap silently did nothing.
            errorMessage = L("ride.sync_failed")
        }
    }

    /// Accept a driver counter-offer. The ride becomes `accepted` at the
    /// agreed fare and the trip can start.
    func acceptOffer(_ offer: RideOffer) async {
        guard let ride = currentRide else { return }
        if let updated = await repository.acceptOffer(rideId: ride.id, offerId: offer.id) {
            currentRide = updated
            agreedFare = offer.fareDZD
            errorMessage = nil
            phase = .activeTrip
        } else if NetworkMonitor.shared.isOnline {
            errorMessage = L("ride.sync_failed")
        }
        await refreshOffers()
    }

    func declineOffer(_ offer: RideOffer) async {
        guard let ride = currentRide else { return }
        _ = await repository.declineOffer(rideId: ride.id, offerId: offer.id)
        await refreshOffers()
    }

    /// Re-reads the active trip so the UI can show approaching / arrived / started / completed.
    /// Only applied when the trip belongs to the current ride; failures keep the last known state.
    func refreshTrip() async {
        guard let ride = currentRide else { return }
        guard let trip = try? await APIClient.shared.activeTrip(), trip.rideId == ride.id else { return }
        liveTrip = trip
        currentRide?.trip = trip
    }

    // MARK: - Payment + rating

    /// Records a cash payment for the current ride (`POST /payments`).
    /// Digital is a placeholder and is never charged here.
    func createCashPayment() async -> Payment? {
        guard let ride = currentRide else { return nil }
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await APIClient.shared.createPayment(
            referenceType: "ride", referenceId: ride.id,
            amountDZD: agreedFare ?? ride.fareDZD, method: .cash)
    }

    /// Resolves the REAL trip id for a ride (the ride's embedded trip, the
    /// active trip, or `GET /rides/{id}`) — never the ride id itself.
    func tripId(for ride: Ride) async -> UUID? {
        if let tripId = ride.trip?.id { return tripId }
        if let trip = try? await APIClient.shared.activeTrip(),
           trip.rideId == ride.id { return trip.id }
        if let refreshed = try? await APIClient.shared.ride(id: ride.id) { return refreshed.trip?.id }
        return nil
    }

    /// Submits a trip rating with the real trip id, then a driver rating
    /// (target_type driver) when the driver is known. Offline (or a failed
    /// direct call) the rating is queued with its original idempotency key
    /// — never both sent live and queued (I3/I4).
    /// Returns false only when the rating could not be sent OR queued
    /// (no trip id could be resolved) — the caller must not show "thanks".
    func submitRating(stars: Int, comment: String?, context: ModelContext) async -> Bool {
        guard let ride = currentRide else { return false }
        let key = UUID().uuidString
        guard let tripId = await tripId(for: ride) else {
            // No trip id could be resolved (server unreachable / ride not
            // accepted yet): previously the tap silently did nothing.
            if NetworkMonitor.shared.isOnline { errorMessage = L("ride.sync_failed") }
            return false
        }
        let rating = Rating(id: UUID(), raterId: ride.riderId, targetType: "trip",
                            targetId: tripId, stars: stars, comment: comment, createdAt: Date())
        if NetworkMonitor.shared.isOnline {
            if (try? await APIClient.shared.createRating(
                targetType: "trip", targetId: tripId, stars: stars, comment: comment,
                idempotencyKey: key)) != nil {
                // Driver rating too (target_type driver, same stars/comment).
                if let driverId = ride.driverId {
                    _ = try? await APIClient.shared.createRating(
                        targetType: "driver", targetId: driverId, stars: stars, comment: comment,
                        idempotencyKey: UUID().uuidString)
                }
                phase = .done
                return true
            }
        }
        _ = OfflineSyncService.shared.enqueue(operation: .rateRide, payload: rating,
                                              idempotencyKey: key, context: context)
        phase = .done
        return true
    }
}
