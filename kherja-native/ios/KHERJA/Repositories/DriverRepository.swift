import Foundation

/// Driver-side data: requests, online status, earnings, documents, withdrawals.
/// Accept/decline are idempotent mutations — they go through the sync queue
/// when offline so a request is never double-accepted after a retry.
@MainActor
final class DriverRepository: ObservableObject {
    @Published var requests: [Ride] = []
    @Published var earnings: EarningSummary?
    @Published var documents: [DriverDocument] = []
    @Published var approvalStatus: DriverApprovalStatus = .pendingDocuments
    @Published var missingDocuments: [DriverDocument.Kind] = []
    /// Admin rejection reason (`GET /drivers/approval-status`), shown to
    /// the driver when the status is `rejected`.
    @Published var rejectionReason: String?
    @Published var withdrawals: [Withdrawal] = []
    private let api = APIClient.shared
    private let sync = OfflineSyncService.shared

    /// Incoming ride requests AND parcel requests (driver parcel flow).
    @Published var parcelRequests: [Parcel] = []
    /// The raw incoming-request envelopes (`DriverRequest`), kept so the
    /// UI can show the real offer expiry (`expiresAt`, 120 s from
    /// creation) and distance to pickup — the `[Ride]` list above drops
    /// those fields. Kept in sync with `requests` / `parcelRequests`.
    @Published var incomingRequests: [DriverRequest] = []

    func refreshRequests() async {
        guard NetworkMonitor.shared.isOnline else { return }
        let incoming = (try? await api.incomingRequests()) ?? []
        incomingRequests = incoming
        requests = incoming.compactMap(\.ride)
        parcelRequests = incoming.compactMap(\.parcel)
    }

    /// Advances a parcel one stage (`POST /parcels/{id}/events`).
    func advanceParcelStage(_ parcel: Parcel) async -> ParcelStage? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        let stages = ParcelStage.allCases
        guard let index = stages.firstIndex(of: parcel.stage), index + 1 < stages.count else { return nil }
        let next = stages[index + 1]
        guard (try? await api.createParcelEvent(parcelId: parcel.id, stage: next, note: nil)) != nil else { return nil }
        parcelRequests.removeAll { $0.id == parcel.id && next == .delivered }
        return next
    }

    /// Driver-side PIN confirmation for a parcel handover.
    func confirmParcelDelivery(parcelId: UUID, pin: String) async -> Bool {
        if NetworkMonitor.shared.isOnline {
            return (try? await api.confirmParcelDelivery(id: parcelId, pin: pin,
                                                         idempotencyKey: UUID().uuidString)) != nil
        }
        _ = sync.enqueue(operation: .confirmParcelDelivery,
                         payload: ["parcelId": parcelId.uuidString, "pin": pin])
        return false
    }

    /// Confirms cash received for a ride's payment (driver side, after
    /// handover), given the payment id (e.g. from the passenger's receipt).
    func confirmCashPayment(paymentId: UUID) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { return false }
        return (try? await api.confirmCashPayment(id: paymentId)) != nil
    }

    /// Confirms cash for a ride by finding its payment in the transaction
    /// list (the server auto-creates the ride payment on trip completion).
    /// Returns false when no matching payment is visible to this driver —
    /// the driver then confirms with the payment id from the receipt
    /// (`confirmCashPayment(paymentId:)`) instead of guessing.
    func confirmCashForRide(_ rideId: UUID) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { return false }
        let transactions = (try? await api.payments()) ?? []
        guard let paymentId = transactions.first(where: {
            $0.paymentId != nil && ($0.description?.contains(rideId.uuidString) == true)
        })?.paymentId else { return false }
        return await confirmCashPayment(paymentId: paymentId)
    }

    func accept(_ ride: Ride) async -> Trip? {
        let key = UUID().uuidString
        if NetworkMonitor.shared.isOnline {
            do {
                let trip = try await api.acceptRequest(id: ride.id, idempotencyKey: key)
                requests.removeAll { $0.id == ride.id }
                incomingRequests.removeAll { $0.ride?.id == ride.id }
                return trip
            } catch {
                // Live failure (e.g. another driver took it, 409): the
                // request STAYS listed so the driver can retry by tapping
                // Accept again — nothing is queued for a server rejection,
                // replaying a rejected accept cannot succeed. (Android
                // parity: its repository also removes a request only on a
                // confirmed accept.)
                return nil
            }
        }
        // Offline: queue with the same key (I3) and KEEP the request listed
        // — the queued replay owns it until the server confirms; a refresh
        // drops it once the accept is confirmed server-side. (Not
        // enqueue-first like Android: this OfflineSyncService has no
        // remove-by-key, so a queued entry could not be dropped after a
        // live success and would replay a stale accept.)
        _ = sync.enqueue(operation: .acceptRequest, payload: ["rideId": ride.id.uuidString],
                         idempotencyKey: key)
        return nil
    }

    func decline(_ ride: Ride) async {
        let key = UUID().uuidString
        if NetworkMonitor.shared.isOnline {
            if (try? await api.declineRequest(id: ride.id, idempotencyKey: key)) != nil {
                requests.removeAll { $0.id == ride.id }
                incomingRequests.removeAll { $0.ride?.id == ride.id }
                return
            }
        }
        _ = sync.enqueue(operation: .declineRequest, payload: ["rideId": ride.id.uuidString],
                         idempotencyKey: key)
        requests.removeAll { $0.id == ride.id }
        incomingRequests.removeAll { $0.ride?.id == ride.id }
    }

    /// Sets the driver online/offline. Returns true when the server
    /// confirmed it OR the change was queued while offline. Returns false
    /// on a live failure that queuing cannot fix — 403 (not approved) or
    /// 401 (session dead) — mirroring Android `DriverRepository.setOnline`.
    /// A transient failure is queued for replay (same idempotency key) and
    /// returns true.
    func setOnline(_ online: Bool, latitude: Double? = nil, longitude: Double? = nil) async -> Bool {
        let key = UUID().uuidString
        guard NetworkMonitor.shared.isOnline else {
            _ = sync.enqueue(operation: .updateDriverStatus, payload: ["online": online],
                             idempotencyKey: key)
            return true
        }
        do {
            _ = try await api.setDriverOnline(online, latitude: latitude, longitude: longitude,
                                              idempotencyKey: key)
            return true
        } catch let error as APIError {
            if case .api(_, _, let status) = error, status == 403 { return false }
            if error == .unauthorized { return false }
            _ = sync.enqueue(operation: .updateDriverStatus, payload: ["online": online],
                             idempotencyKey: key)
            return true
        } catch {
            _ = sync.enqueue(operation: .updateDriverStatus, payload: ["online": online],
                             idempotencyKey: key)
            return true
        }
    }

    func refreshEarnings(period: String = "week") async {
        guard NetworkMonitor.shared.isOnline else { return }
        earnings = try? await api.earnings(period: period)
    }

    /// Counter-offer on a ride the driver was offered: the driver proposes
    /// their own price; the passenger accepts or declines it.
    func counterOffer(rideId: UUID, fare: Int) async -> RideOffer? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await api.counterOffer(rideId: rideId, counterFare: fare, driverId: nil)
    }

    func refreshDocuments() async {
        guard NetworkMonitor.shared.isOnline else { return }
        documents = (try? await api.listDocuments()) ?? []
        if let status = try? await api.approvalStatus() {
            approvalStatus = status.status
            missingDocuments = status.missingDocuments
            rejectionReason = status.rejectionReason
        }
    }

    /// Filename + Content-Type come from the picked asset (Phase 2): the
    /// caller passes the real extension / MIME type, never a hardcoded .jpg.
    func uploadDocument(kind: DriverDocument.Kind, data: Data,
                        fileName: String, contentType: String) async -> DriverDocument? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        let doc = try? await api.uploadDocument(kind: kind, data: data,
                                                fileName: fileName, contentType: contentType)
        if doc != nil { await refreshDocuments() }
        return doc
    }

    func refreshWithdrawals() async {
        guard NetworkMonitor.shared.isOnline else { return }
        withdrawals = (try? await api.listWithdrawals()) ?? []
    }

    /// Withdrawal request. The payout method is recorded; the transfer
    /// itself is a V1 placeholder (no real money moves yet).
    func requestWithdrawal(amountDZD: Int, method: Withdrawal.Method,
                           accountReference: String?) async -> Withdrawal? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        let withdrawal = try? await api.createWithdrawal(amountDZD: amountDZD, method: method,
                                                         accountReference: accountReference)
        if withdrawal != nil { await refreshWithdrawals() }
        return withdrawal
    }

    /// Advances a trip: matched → driver_en_route → arrived → in_progress →
    /// completed. The server enforces the order (illegal transitions are 409).
    func advanceTrip(_ trip: Trip, to status: Trip.Status) async -> Trip? {
        guard NetworkMonitor.shared.isOnline else { return nil }
        return try? await api.updateTripStatus(tripId: trip.id, status: status)
    }
}
