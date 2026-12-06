import Foundation
import SwiftData

/// Parcel booking + 7-stage tracking. The server generates the delivery PIN
/// at creation and returns it once, to the sender; the client never invents
/// one (the old random local PIN is gone). Confirmation is PIN-only.
@MainActor
final class ParcelViewModel: ObservableObject {
    @Published var recipientName = ""
    @Published var recipientPhone = ""
    @Published var description = ""
    @Published var weightKg = 0.5
    @Published var size: ParcelSize = .medium
    @Published var pickup: Place = .hayHydra
    @Published var destination: Place = .grandePoste
    @Published var bookedParcel: Parcel?
    @Published var tracking: Parcel?
    @Published var trackingEvents: [ParcelTrackingEvent] = []
    @Published var estimatedPriceDZD: Int? = 450
    /// The delivery PIN as returned ONCE at creation, kept separately: a
    /// later `refreshTracking()` must never overwrite (or clear) it.
    @Published private(set) var creationPIN: String?
    @Published var paymentMethod: Payment.Method = .cash
    @Published var createdPayment: Payment?
    /// Women-driver option (backend v3); only sent for a female profile (toggle hidden otherwise).
    @Published var preferFemaleDriver = false

    let repository = ParcelRepository()
    let location = LocationService()

    func refreshEstimate() async {
        estimatedPriceDZD = await repository.estimate(
            pickup: pickup, destination: destination, size: size, weightKg: weightKg)
            ?? estimatedPriceDZD
    }

    func book(senderId: UUID, context: ModelContext) async {
        let parcel = Parcel(id: UUID(), idempotencyKey: UUID().uuidString,
                            senderId: senderId, driverId: nil, recipientName: recipientName,
                            recipientPhone: AuthService.normalizedPhone(recipientPhone) ?? recipientPhone,
                            pickup: pickup,
                            destination: destination, size: size, description: description,
                            weightKg: weightKg, priceDZD: estimatedPriceDZD ?? 450,
                            status: "created", stage: .created, deliveryPIN: "",
                            deliveryPINHash: nil, paymentMethod: paymentMethod,
                            syncState: .confirmedOnline, createdAt: Date(), deliveredAt: nil,
                            preferFemaleDriver: preferFemaleDriver)
        bookedParcel = await repository.book(parcel, context: context)
        // Capture the creation PIN once; refreshTracking() never touches it.
        if let pin = bookedParcel?.deliveryPIN, !pin.isEmpty { creationPIN = pin }
        tracking = bookedParcel
        // Parcel payment (`POST /payments`, reference_type parcel).
        if let booked = bookedParcel, booked.syncState == .confirmedOnline,
           NetworkMonitor.shared.isOnline {
            createdPayment = try? await APIClient.shared.createPayment(
                referenceType: "parcel", referenceId: booked.id,
                amountDZD: booked.priceDZD, method: paymentMethod)
        }
        await refreshTracking()
    }

    func refreshTracking() async {
        guard let id = bookedParcel?.id else { return }
        // The refreshed parcel has no PIN (server only returns it at
        // creation) — `creationPIN` above is the only copy and is kept.
        tracking = await repository.tracking(id: id) ?? bookedParcel
        trackingEvents = await repository.trackingEvents(id: id)
        // Contract v2 §1: the sender can re-show the PIN (GET /parcels/:id/pin, owner only) while undelivered.
        if creationPIN == nil, tracking?.isDelivered == false, NetworkMonitor.shared.isOnline,
           let pin = try? await APIClient.shared.ownerDeliveryPin(orderType: .parcel, id: id), !pin.isEmpty {
            creationPIN = pin
        }
    }

    /// Returns true only when the server confirms the PIN. Offline returns
    /// false and queues the confirmation — delivery is NOT claimed.
    /// `lastPinConfirmQueued` tells the caller which it was, so the UI can
    /// say "queued" offline and "PIN not confirmed" when the server
    /// rejected the code online (previously both showed "queued").
    @Published var lastPinConfirmQueued = false

    func confirmDelivery(pin: String) async -> Bool {
        guard let id = bookedParcel?.id else { return false }
        lastPinConfirmQueued = !NetworkMonitor.shared.isOnline
        return await repository.confirmDelivery(parcelId: id, pin: pin)
    }
}
