import Foundation

/// One queued mutation awaiting the server. The idempotency key is sent as
/// the `Idempotency-Key` header so a retried request is never applied twice.
struct SyncRecord: Identifiable, Codable, Equatable {
    enum Operation: String, Codable {
        case createRide, cancelRide, rateRide, createParcel, confirmParcelDelivery
        case updateDriverStatus, acceptRequest, declineRequest
        case createGoodsDelivery, createSupportTicket, createSavedAddress
        // NOTE: there is deliberately NO payment operation here. The old
        // `submitPayment` case replayed a payment-confirmation path that
        // never existed in `backend/openapi.yaml` (removed 2026-11-29).
        // Payments are created with `POST /payments` and cash is confirmed
        // with `POST /payments/{id}/confirm-cash` (see APIClient).
    }
    var id: UUID
    var idempotencyKey: String
    var operation: Operation
    var payload: Data        // JSON-encoded request body
    var attempts: Int
    var lastError: String?
    var state: SyncState
    var createdAt: Date
    var nextRetryAt: Date?

    init(operation: Operation, payload: Data, idempotencyKey: String? = nil) {
        self.id = UUID()
        self.idempotencyKey = idempotencyKey ?? UUID().uuidString
        self.operation = operation
        self.payload = payload
        self.attempts = 0
        self.lastError = nil
        self.state = .pendingSync
        self.createdAt = Date()
        self.nextRetryAt = nil
    }
}
