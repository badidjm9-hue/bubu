import Foundation

@MainActor
final class DriverViewModel: ObservableObject {
    @Published var isOnline = false
    /// No demo driver: nil until the real profile loads from the server.
    @Published var driver: Driver?
    @Published var activeRide: Ride?
    @Published var activeTrip: Trip?
    @Published var approvalStatus: DriverApprovalStatus = .pendingDocuments
    @Published var missingDocuments: [DriverDocument.Kind] = []
    @Published var registrationDone = false
    @Published var cashConfirmMessage: String?
    /// Set when going online/offline is refused by the server (e.g. the
    /// driver is not approved yet); the switch does NOT flip. Mirrors
    /// Android `DriverViewModel.onlineError` ("approval_blocked").
    @Published var onlineError: String?
    /// Set when accepting a request is refused by the server; the request
    /// stays listed so the driver can retry (R4).
    @Published var acceptError: String?

    let repository = DriverRepository()
    let location = LocationService()

    /// The 5 documents the server requires before a driver can be
    /// reviewed (`REQUIRED_DOCS` in backend/server/server.js). Uploading
    /// all 5 moves the profile to `under_review`; an admin then manually
    /// accepts or rejects. Approval needs every document VERIFIED
    /// (approved), not merely uploaded.
    static let requiredDocumentKinds: [DriverDocument.Kind] = [
        .nationalId, .drivingLicence, .vehicleRegistration, .insurance, .profilePhoto,
    ]

    /// Kinds the driver has uploaded (any status). True when the server
    /// has all 5 — the profile is then `under_review` (or further).
    var allRequiredDocumentsUploaded: Bool {
        let uploaded = Set(repository.documents.map(\.kind))
        return Self.requiredDocumentKinds.allSatisfy { uploaded.contains($0) }
    }

    /// Whether a document kind is verified (approved) by an admin —
    /// read from the uploaded documents themselves, so it is correct
    /// even before the approval-status call returns.
    func isDocumentVerified(_ kind: DriverDocument.Kind) -> Bool {
        repository.documents.contains { $0.kind == kind && $0.status == .approved }
    }

    /// Flips the online switch ONLY when the server confirms (or the
    /// change is queued offline). A live rejection leaves the switch where
    /// it was and surfaces the error on the dashboard.
    func toggleOnline() async {
        let next = !isOnline
        onlineError = nil
        guard await repository.setOnline(next, latitude: location.lastLocation?.coordinate.latitude,
                                         longitude: location.lastLocation?.coordinate.longitude) else {
            onlineError = approvalStatus == .approved
                ? L("driver.online.failed") : L("driver.online.not_approved")
            return
        }
        isOnline = next
        if next {
            location.startDriverLocationPosting()
        } else {
            location.stopDriverLocationPosting()
        }
    }

    func refresh() async {
        await repository.refreshRequests()
        await repository.refreshEarnings()
        await repository.refreshDocuments()
        approvalStatus = repository.approvalStatus
        missingDocuments = repository.missingDocuments
        if let profile = try? await APIClient.shared.driverProfile() {
            driver = profile
            isOnline = profile.isOnline
            approvalStatus = profile.approvalStatus
        }
    }

    func accept(_ ride: Ride) async {
        acceptError = nil
        guard let trip = await repository.accept(ride) else {
            // Refused by the server: the request stays listed (retry by
            // tapping Accept again). Offline the accept is queued, not
            // failed, so no error is shown.
            if NetworkMonitor.shared.isOnline { acceptError = L("driver.requests.accept_failed") }
            return
        }
        activeTrip = trip
        activeRide = ride
        location.startDriverLocationPosting()
    }

    func decline(_ ride: Ride) async { await repository.decline(ride) }

    /// Cancels the active ride (`POST /rides/{id}/cancel`, D30). Clears
    /// the active trip state on success.
    func cancelActiveRide() async -> Bool {
        guard let ride = activeRide else { return false }
        guard NetworkMonitor.shared.isOnline else { return false }
        guard (try? await APIClient.shared.cancelRide(id: ride.id,
                                                      idempotencyKey: UUID().uuidString)) != nil else { return false }
        activeRide = nil
        activeTrip = nil
        location.stopDriverLocationPosting()
        return true
    }

    /// Counter-offer on a ride: the driver proposes their price instead of
    /// accepting the passenger's. The passenger then accepts or declines.
    func counterOffer(_ ride: Ride, fare: Int) async -> RideOffer? {
        await repository.counterOffer(rideId: ride.id, fare: fare)
    }

    /// Next trip status after the current one (matched → driver_en_route →
    /// arrived → in_progress → completed).
    var nextTripStatus: Trip.Status? {
        guard let trip = activeTrip else { return nil }
        switch trip.status {
        case .matched: return .driverEnRoute
        case .driverEnRoute: return .arrived
        case .arrived: return .inProgress
        case .inProgress: return .completed
        case .completed: return nil
        }
    }

    /// Advances the active trip one step (matched → driver_en_route →
    /// arrived → in_progress → completed). Returns false if the server
    /// rejects the transition.
    func advanceTrip(to status: Trip.Status) async -> Bool {
        guard let trip = activeTrip else { return false }
        guard let updated = await repository.advanceTrip(trip, to: status) else { return false }
        activeTrip = updated
        if status == .completed {
            activeRide = nil; activeTrip = nil
            location.stopDriverLocationPosting()
        }
        return true
    }

    /// (I5) Completes the trip step by step through `advanceTrip(to:)`,
    /// calling `POST /trips/{id}/status` for every transition — the trip is
    /// only done when the server says so. Returns false at the first
    /// rejected step (the trip stays at the last confirmed status).
    func completeTrip() async -> Bool {
        while let next = nextTripStatus {
            guard await advanceTrip(to: next) else { return false }
        }
        return activeTrip == nil
    }

    /// Driver-side vehicle registration (driver sign-up path, I6).
    func registerDriver(vehicle: Vehicle, city: String?, wilaya: String?) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { return false }
        do {
            driver = try await APIClient.shared.registerDriver(vehicle: vehicle, city: city, wilaya: wilaya)
            registrationDone = true
            return true
        } catch {
            return false
        }
    }

    /// Updates the registered vehicle (`PATCH /drivers/me`, D65). The
    /// driver profile is refreshed on success so the new vehicle shows
    /// everywhere immediately.
    func updateVehicle(_ vehicle: Vehicle) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { return false }
        do {
            driver = try await APIClient.shared.updateDriverProfile(vehicle: vehicle, city: nil)
            return true
        } catch {
            return false
        }
    }

    // MARK: - Driver parcel flow

    /// Advances a parcel one stage (driver side).
    func advanceParcelStage(_ parcel: Parcel) async -> ParcelStage? {
        await repository.advanceParcelStage(parcel)
    }

    /// Confirms a parcel delivery with the recipient PIN (driver side).
    /// `lastPinConfirmQueued` mirrors ParcelViewModel: offline the
    /// confirmation is queued (not failed); online a rejection is a failure.
    @Published var lastPinConfirmQueued = false

    func confirmParcelDelivery(parcelId: UUID, pin: String) async -> Bool {
        lastPinConfirmQueued = !NetworkMonitor.shared.isOnline
        return await repository.confirmParcelDelivery(parcelId: parcelId, pin: pin)
    }

    /// Driver rates the rider after a completed ride (`POST /ratings`,
    /// target_type "rider"). Real rating, same endpoint as the passenger
    /// rating the driver — no invented review.
    func rateRider(ride: Ride, stars: Int, comment: String?) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { return false }
        return (try? await APIClient.shared.createRating(
            targetType: "rider", targetId: ride.riderId, stars: stars,
            comment: comment)) != nil
    }

    /// Confirms cash received for a ride (driver side, after handover).
    func confirmCashForRide(_ rideId: UUID) async -> Bool {
        let ok = await repository.confirmCashForRide(rideId)
        cashConfirmMessage = ok ? L("payment.cash_confirmed") : L("payment.cash_not_found")
        return ok
    }

    func confirmCashPayment(paymentId: UUID) async -> Bool {
        await repository.confirmCashPayment(paymentId: paymentId)
    }
}
