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

    // MARK: - Redesign state (queue incl. goods, commission, active delivery)

    /// Unified queue (rides + parcels + goods) from `GET /drivers/requests`.
    @Published var queue: [DriverQueueItem] = []
    /// Server `commission_blocked` (wallet V3: the balance is too low, `blocked_reason: "wallet_low"`): blocks the queue,
    /// going online, counter-offers and accepting. Name kept from the weekly commission model.
    @Published var commissionBlocked = false
    /// Prepaid wallet (`GET /drivers/wallet`): balance, rides left, blocked. nil until loaded (never invented).
    @Published var wallet: WalletSummary?
    @Published var overdueDZD: Double = 0
    @Published var commission: DriverCommissionSummary?
    @Published var isLoadingQueue = false
    @Published var queueLoaded = false
    /// The parcel / goods delivery this driver accepted (the server has no driver-scoped list
    /// for these, so the accept response is held here until it is delivered).
    @Published var activeParcel: Parcel?
    @Published var activeGoods: GoodsDelivery?
    @Published var deliveryMessage: String?
    /// Multi-driver negotiation: this driver's own threads (`GET /driver-offers/mine`).
    @Published var myThreads: [DriverOfferThread] = []
    @Published var negotiationMessage: String?
    /// Today's net earnings (`GET /drivers/earnings?period=today`); nil until loaded (never invented).
    @Published var todayNet: Int?
    @Published var lastCompletedFare: Int?
    @Published var lastCompletedRoute: String?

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
            await refreshWallet()
            if approvalStatus == .approved && commissionBlocked {
                onlineError = L("dp.blocked_msg")
            } else {
                onlineError = approvalStatus == .approved
                    ? L("driver.online.failed") : L("driver.online.not_approved")
            }
            return
        }
        isOnline = next
        if next {
            location.startDriverLocationPosting()
        } else {
            location.stopDriverLocationPosting()
        }
    }

    func refreshToday() async {
        guard NetworkMonitor.shared.isOnline else { return }
        if let today = try? await APIClient.shared.earnings(period: "today") { todayNet = today.netDZD }
    }

    func refreshQueue() async {
        guard NetworkMonitor.shared.isOnline else { return }
        isLoadingQueue = true
        defer { isLoadingQueue = false; queueLoaded = true }
        if let page = try? await APIClient.shared.incomingRequestsPage() {
            queue = page.data
            commissionBlocked = page.commissionBlocked
            overdueDZD = page.overdueDZD
        }
    }

    /// Wallet V3: balance, rides left and the block flag. Replaces the weekly commission read in `refresh()`.
    func refreshWallet() async {
        guard NetworkMonitor.shared.isOnline else { return }
        if let summary = try? await APIClient.shared.walletSummary() {
            wallet = summary
            commissionBlocked = summary.blocked
        }
    }

    /// Weekly commission (old model, kept but no longer reachable from the UI or called by `refresh()`).
    func refreshCommission() async {
        guard NetworkMonitor.shared.isOnline else { return }
        if let summary = try? await APIClient.shared.driverCommission() {
            commission = summary
            commissionBlocked = summary.blocked
            overdueDZD = summary.overdueDZD
        }
    }

    /// Accept a parcel / goods queue item (rides keep using `accept(_:)`).
    func acceptDelivery(_ item: DriverQueueItem) async -> Bool {
        deliveryMessage = nil
        do {
            _ = try await APIClient.shared.acceptQueuedDelivery(id: item.id, idempotencyKey: UUID().uuidString)
            if var parcel = item.parcel {
                parcel.stage = .driverAssigned
                activeParcel = parcel
            }
            if var goods = item.goods {
                goods.status = "matched"
                activeGoods = goods
            }
            queue.removeAll { $0.id == item.id }
            return true
        } catch {
            deliveryMessage = commissionOverdue(error) ? L("dp.blocked_msg")
                : L("driver.requests.accept_failed")
            return false
        }
    }

    /// True when the server refused with 403 COMMISSION_OVERDUE (wallet V3: `details.reason == "wallet_low"`, the balance is
    /// too low to go online, counter-offer or accept). The driver is then sent to the wallet.
    func commissionOverdue(_ error: Error) -> Bool {
        if let api = error as? APIError, case .api(let code, _, let status, _) = api,
           WalletBlock.isWalletBlock(code: code, status: status) {
            commissionBlocked = true
            return true
        }
        return false
    }

    func advanceActiveParcel() async -> Bool {
        guard let parcel = activeParcel, let next = await repository.advanceParcelStage(parcel) else { return false }
        var updated = parcel
        updated.stage = next
        activeParcel = updated
        return true
    }

    func advanceActiveGoods() async -> Bool {
        guard let goods = activeGoods else { return false }
        let next: String
        switch goods.status {
        case "matched": next = "picked_up"
        case "picked_up": next = "in_transit"
        default: return false
        }
        guard let updated = try? await APIClient.shared.goodsDeliveryStatus(id: goods.id, status: next) else { return false }
        activeGoods = updated
        return true
    }

    /// Goods PIN confirmation through DeliveryConfirmationService: online direct call, offline signed event
    /// (PENDING_SYNC, never shown as delivered until the server verifies it).
    func confirmGoodsDelivery(pin: String) async -> Bool {
        guard let goods = activeGoods else { return false }
        let outcome = await DeliveryConfirmationService.shared.confirm(orderType: .goods, orderId: goods.id, pin: pin) {
            _ = try await APIClient.shared.confirmGoodsDelivery(id: goods.id, pin: pin)
        }
        lastPinOutcome = outcome
        lastPinConfirmQueued = outcome == .pendingSync
        guard outcome == .confirmed else { return false }
        lastCompletedFare = goods.fareDZD
        lastCompletedRoute = "\(goods.pickupAddress) → \(goods.dropoffAddress)"
        activeGoods = nil
        return true
    }

    func finishParcel(_ parcel: Parcel) {
        lastCompletedFare = parcel.priceDZD
        lastCompletedRoute = "\(parcel.pickup.name) → \(parcel.destination.name)"
        activeParcel = nil
    }

    func refresh() async {
        await refreshToday()
        await refreshQueue()
        await refreshWallet()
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
            if NetworkMonitor.shared.isOnline {
                acceptError = L("driver.requests.accept_failed")
                await refreshQueue()
                if commissionBlocked { acceptError = L("dp.blocked_msg") }
            }
            return
        }
        activeTrip = trip
        activeRide = ride
        queue.removeAll { $0.id == ride.id }
        location.startDriverLocationPosting()
    }

    func decline(_ ride: Ride) async { await repository.decline(ride) }

    // MARK: - Multi-driver negotiation (POST /rides/:id/driver-offers, /driver-offers/:id/...)

    func thread(for rideId: UUID) -> DriverOfferThread? {
        myThreads.first(where: { $0.rideId.lowercased() == rideId.uuidString.lowercased() })
    }

    private func negotiationError(_ error: Error) {
        if commissionOverdue(error) {
            negotiationMessage = L("dp.blocked_msg")
        } else if let api = error as? APIError, case .api(_, let message, let status, _) = api, status == 409 || status == 410 {
            negotiationMessage = message
        } else {
            negotiationMessage = L("negotiation.counter_failed")
        }
    }

    /// Open a thread: `fare == nil` agrees to the passenger's fare as-is (thread -> driver_accepted; the ride is NOT confirmed).
    @discardableResult
    func offer(_ ride: Ride, fare: Int?) async -> DriverOfferThread? {
        negotiationMessage = nil
        do {
            let thread = try await APIClient.shared.createDriverOffer(rideId: ride.id, fareDZD: fare)
            upsert(thread)
            return thread
        } catch {
            negotiationError(error)
            return nil
        }
    }

    func counter(_ thread: DriverOfferThread, fare: Int) async -> Bool {
        negotiationMessage = nil
        do {
            upsert(try await APIClient.shared.counterDriverOffer(id: thread.id, fareDZD: fare, expectedVersion: thread.version))
            return true
        } catch { negotiationError(error); return false }
    }

    /// Driver agrees to the passenger's counter (-> driver_accepted).
    func agree(_ thread: DriverOfferThread) async -> Bool {
        negotiationMessage = nil
        do {
            upsert(try await APIClient.shared.driverAcceptsOffer(id: thread.id, expectedVersion: thread.version))
            return true
        } catch { negotiationError(error); return false }
    }

    func withdraw(_ thread: DriverOfferThread) async -> Bool {
        negotiationMessage = nil
        do {
            upsert(try await APIClient.shared.rejectDriverOffer(id: thread.id, expectedVersion: thread.version))
            return true
        } catch { negotiationError(error); return false }
    }

    private func upsert(_ thread: DriverOfferThread) {
        if let i = myThreads.firstIndex(where: { $0.id == thread.id }) {
            var merged = thread
            if merged.ride == nil { merged.ride = myThreads[i].ride }
            myThreads[i] = merged
        } else {
            myThreads.insert(thread, at: 0)
        }
    }

    /// Polls the driver's threads; when the passenger confirmed one (`accepted`) the trip is adopted so the active-trip screen opens.
    func refreshMyOffers() async {
        guard NetworkMonitor.shared.isOnline, let threads = try? await APIClient.shared.myDriverOffers() else { return }
        myThreads = threads
        if activeTrip == nil, let won = threads.first(where: { $0.status == "accepted" }), let trip = try? await APIClient.shared.activeTrip() {
            activeTrip = trip
            if var ride = won.ride {
                ride.fareDZD = won.currentFareDZD
                activeRide = ride
            }
            location.startDriverLocationPosting()
        }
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
            lastCompletedFare = activeRide?.fareDZD
            lastCompletedRoute = activeRide.map { "\($0.pickup.name) → \($0.destination.name)" }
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

    // MARK: - Driver parcel flow

    /// Advances a parcel one stage (driver side).
    func advanceParcelStage(_ parcel: Parcel) async -> ParcelStage? {
        await repository.advanceParcelStage(parcel)
    }

    /// Confirms a parcel delivery with the recipient PIN (driver side).
    /// `lastPinConfirmQueued` mirrors ParcelViewModel: offline the
    /// confirmation is queued (not failed); online a rejection is a failure.
    @Published var lastPinConfirmQueued = false
    /// Last PIN outcome (confirmed / pendingSync / failed(message)) for honest UI copy.
    @Published var lastPinOutcome: DeliveryConfirmationService.Outcome?

    func confirmParcelDelivery(parcelId: UUID, pin: String) async -> Bool {
        let outcome = await DeliveryConfirmationService.shared.confirm(orderType: .parcel, orderId: parcelId, pin: pin) {
            _ = try await APIClient.shared.confirmParcelDelivery(id: parcelId, pin: pin, idempotencyKey: UUID().uuidString)
        }
        lastPinOutcome = outcome
        lastPinConfirmQueued = outcome == .pendingSync
        return outcome == .confirmed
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
