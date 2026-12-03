import Foundation

/// Goods delivery flow (new concept): category picker (food, parcel,
/// clothes, documents), pickup/dropoff, fare, PIN confirmation.
/// Food is a goods category on the server; the restaurant/menu/cart UI
/// (Views/Passenger/FoodViews.swift) checks out through this same
/// endpoint with category `food`.
/// The server generates the 4-digit delivery PIN at creation and returns
/// it once, to the sender; delivery confirmation is PIN-only.
@MainActor
final class GoodsDeliveryViewModel: ObservableObject {
    @Published var category: GoodsCategory = .food
    @Published var pickupAddress: String = "Hay Hydra, Algiers"
    @Published var dropoffAddress: String = "Grande Poste, Algiers"
    @Published var description = ""
    @Published var weightKg: Double = 1.5
    @Published var fare: Int = 500
    @Published var paymentMethod: Payment.Method = .cash
    @Published var createdDelivery: GoodsDelivery?
    @Published var deliveries: [GoodsDelivery] = []
    @Published var errorMessage: String?
    @Published var isSubmitting = false

    private let api = APIClient.shared

    /// Suggested fare for the reference route (server quote is authoritative
    /// when online; the field stays editable).
    var suggestedFare: Int {
        switch category {
        case .food: return 500
        case .parcel: return 450
        case .clothes: return 450
        case .documents: return 400
        }
    }

    func create() async {
        isSubmitting = true
        defer { isSubmitting = false }
        guard NetworkMonitor.shared.isOnline else {
            // Offline: queue the delivery for sync — never claim it created.
            let payload: [String: JSONValue] = [
                "category": .string(category.rawValue),
                "pickup_address": .string(pickupAddress),
                "dropoff_address": .string(dropoffAddress),
                "description": description.isEmpty ? .null : .string(description),
                "weight_kg": .double(weightKg),
                "fare": .null,   // the server prices the delivery
                "payment_method": .string(paymentMethod.rawValue),
            ]
            _ = OfflineSyncService.shared.enqueue(operation: .createGoodsDelivery, payload: payload)
            errorMessage = L("goods.queued_offline")
            return
        }
        do {
            createdDelivery = try await api.createGoodsDelivery(
                category: category, pickupAddress: pickupAddress,
                dropoffAddress: dropoffAddress,
                description: description.isEmpty ? nil : description,
                weightKg: weightKg, fare: nil, paymentMethod: paymentMethod)   // server-side pricing; the app never computes a price
            errorMessage = nil
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func refresh() async {
        guard NetworkMonitor.shared.isOnline else { return }
        deliveries = (try? await api.goodsDeliveries()) ?? []
    }
}
