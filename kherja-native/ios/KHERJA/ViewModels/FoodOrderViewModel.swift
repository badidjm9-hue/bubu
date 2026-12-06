import Foundation

/// Food ordering: cart + checkout against the REAL food backend
/// (`GET /restaurants`, `GET /restaurants/:id/menu`,
/// `POST /food-orders`, `GET /food-orders/:id`). The cart is local;
/// checkout creates a real food order — the server validates every
/// menu item, prices the order (items + flat delivery fee) and returns
/// the 4-digit delivery PIN once; the courier confirms delivery with
/// that PIN only (`POST /food-orders/:id/confirm-delivery`).
/// Offline the catalogue can still be browsed (local seed fallback),
/// but an order is NEVER placed or queued offline — checkout needs the
/// server, and nothing is presented as ordered before it confirms.
@MainActor
final class FoodOrderViewModel: ObservableObject {
    @Published var restaurants: [Restaurant] = []
    @Published var restaurant: Restaurant?
    @Published var lines: [CartLine] = []
    /// Dedicated FOOD delivery address, entered in the food checkout.
    /// This is NOT the goods-delivery dropoff (`GoodsDeliveryViewModel`
    /// owns that one) — food orders send this as `delivery_address`.
    @Published var deliveryAddress = ""
    @Published var placedOrder: FoodOrder?
    @Published var errorMessage: String?
    @Published var isSubmitting = false
    @Published var isLoadingCatalogue = false
    @Published var isLoadingMenu = false
    /// The courier's assigned food orders (`GET /food-orders?scope=queue`).
    /// Server delivery quote for the typed address (`POST /food-orders/estimate`); nil until fetched. Never computed client-side.
    @Published var estimate: FoodDeliveryEstimate?
    @Published var isEstimating = false
    @Published var estimateFailed = false
    @Published var courierQueue: [FoodOrder] = []
    @Published var isLoadingCourierQueue = false
    @Published var courierMessage: String?
    /// True only when the current list/menu came from the server. The
    /// local catalogue fallback has local menu ids that do not exist on
    /// the server, so checkout is refused while this is false.
    @Published private(set) var isServerCatalogue = false

    var totalDZD: Int { lines.reduce(0) { $0 + $1.item.priceDZD * $1.quantity } }
    var itemCount: Int { lines.reduce(0) { $0 + $1.quantity } }

    func add(_ item: MenuItem) {
        if let i = lines.firstIndex(where: { $0.item.id == item.id }) {
            lines[i].quantity += 1
        } else {
            lines.append(CartLine(item: item, quantity: 1))
        }
    }

    func remove(_ item: MenuItem) {
        guard let i = lines.firstIndex(where: { $0.item.id == item.id }) else { return }
        if lines[i].quantity > 1 {
            lines[i].quantity -= 1
        } else {
            lines.remove(at: i)
        }
    }

    func quantity(of item: MenuItem) -> Int {
        lines.first(where: { $0.item.id == item.id })?.quantity ?? 0
    }

    /// Loads the restaurant list from `GET /restaurants`. Offline (or on
    /// a server failure) the local seed catalogue is shown for browsing
    /// only — `isServerCatalogue` stays false and checkout is refused.
    func loadRestaurants() async {
        guard restaurants.isEmpty else { return }
        isLoadingCatalogue = true
        defer { isLoadingCatalogue = false }
        if NetworkMonitor.shared.isOnline,
           let server = try? await APIClient.shared.restaurants() {
            // Board list is Pizza House + Burger King ONLY — any other
            // restaurant the server returns (e.g. a stale "Sushi Zen"
            // seed) is dropped here, never shown. The server seed
            // already matches the board; this is the guard.
            restaurants = server.filter { ["Pizza House", "Burger King"].contains($0.name) }
            isServerCatalogue = true
        } else {
            restaurants = Restaurant.catalogue
            isServerCatalogue = false
        }
    }

    /// Loads a server restaurant's menu (`GET /restaurants/:id/menu`).
    /// No-op when the menu is already embedded (catalogue fallback) or
    /// when offline.
    func loadMenu(for restaurant: Restaurant) async {
        guard restaurant.menu.isEmpty, isServerCatalogue else { return }
        guard NetworkMonitor.shared.isOnline else { return }
        isLoadingMenu = true
        defer { isLoadingMenu = false }
        guard let menu = try? await APIClient.shared.restaurantMenu(restaurantId: restaurant.id) else { return }
        // Board menus only: drop "Frites" (and any other non-board item
        // on the Pizza House menu — the board shows Margherita 460,
        // Pepperoni 520, Coca Cola 120). Other restaurants keep the
        // server menu as-is (the board shows no menu for them).
        let boardMenu = menu.filter { item in
            guard item.name.lowercased() != "frites" else { return false }
            if restaurant.id == "pizza-house" || restaurant.name == "Pizza House" {
                return ["margherita", "pepperoni", "coca cola"].contains(item.name.lowercased())
            }
            return true
        }
        if let i = restaurants.firstIndex(where: { $0.id == restaurant.id }) {
            restaurants[i].menu = boardMenu
        }
        if self.restaurant?.id == restaurant.id {
            self.restaurant?.menu = boardMenu
        }
    }

    func refreshEstimate() async {
        guard let restaurant, isServerCatalogue, NetworkMonitor.shared.isOnline else { return }
        let address = deliveryAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !address.isEmpty else { estimate = nil; return }
        isEstimating = true
        defer { isEstimating = false }
        do {
            estimate = try await APIClient.shared.estimateFoodDelivery(restaurantId: restaurant.id, deliveryAddress: address)
            estimateFailed = false
        } catch {
            estimateFailed = true
        }
    }

    /// Places the order as a real food order (`POST /food-orders`). The
    /// server prices it and returns the delivery PIN once.
    func checkout() async {
        guard let restaurant else { return }
        guard isServerCatalogue else {
            // The catalogue fallback has local-only menu ids — the server
            // would reject every line. Say so; never claim it ordered.
            errorMessage = L("error.offline")
            return
        }
        guard NetworkMonitor.shared.isOnline else {
            errorMessage = L("error.offline")
            return
        }
        // The server 400s an empty delivery address — refuse it in the UI
        // first, so the user is never left wondering why it failed.
        let address = deliveryAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !address.isEmpty else {
            errorMessage = L("food.delivery_address.empty")
            return
        }
        isSubmitting = true
        defer { isSubmitting = false }
        errorMessage = nil
        do {
            placedOrder = try await APIClient.shared.createFoodOrder(
                restaurantId: restaurant.id,
                items: lines.map { (menuItemId: $0.item.id, quantity: $0.quantity) },
                deliveryAddress: address)
            lines = []
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    /// Re-reads the placed order from the server (`GET /food-orders/:id`)
    /// so the tracking screen shows the live status.
    func refreshOrder() async {
        guard let order = placedOrder else { return }
        guard NetworkMonitor.shared.isOnline else { return }
        if let fresh = try? await APIClient.shared.foodOrder(id: order.id) {
            // The re-read has no PIN (the server only returns it on
            // create) — keep the PIN from the create response.
            var merged = fresh
            merged.deliveryPIN = order.deliveryPIN
            placedOrder = merged
        }
    }

    // MARK: - Courier queue (driver side)

    /// Loads the courier's assigned food orders
    /// (`GET /food-orders?scope=queue`). Online only — a courier never
    /// confirms a delivery from a stale offline list.
    func loadCourierQueue() async {
        guard NetworkMonitor.shared.isOnline else { return }
        isLoadingCourierQueue = true
        defer { isLoadingCourierQueue = false }
        courierQueue = (try? await APIClient.shared.foodOrdersQueue()) ?? []
    }

    /// Confirms delivery of an assigned food order with the 4-digit PIN
    /// the customer reads out (`POST /food-orders/:id/confirm-delivery`,
    /// courier-only, PIN-only — no scan). Returns true on success; the
    /// confirmed order leaves the queue.
    func confirmFoodDelivery(order: FoodOrder, pin: String) async -> Bool {
        // Online: direct call. Offline: signed event queued (contract v2 §1), shown as waiting for sync.
        let outcome = await DeliveryConfirmationService.shared.confirm(orderType: .food, orderId: order.id, pin: pin) {
            _ = try await APIClient.shared.confirmFoodOrderDelivery(id: order.id, pin: pin)
        }
        switch outcome {
        case .confirmed:
            courierQueue.removeAll { $0.id == order.id }
            courierMessage = L("food.courier.confirmed")
            return true
        case .pendingSync:
            courierMessage = L("pin.offline.pending")
            return false
        case .failed(let message):
            courierMessage = message
            return false
        }
    }

    /// Courier claims an unassigned order (`POST /food-orders/:id/accept`). A 403 COMMISSION_OVERDUE sets `commissionBlocked`.
    @Published var commissionBlocked = false
    func acceptFood(order: FoodOrder) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { courierMessage = L("error.offline"); return false }
        do {
            let updated = try await APIClient.shared.acceptFoodOrder(id: order.id)
            if let i = courierQueue.firstIndex(where: { $0.id == order.id }) { courierQueue[i] = updated }
            courierMessage = nil
            return true
        } catch {
            if let api = error as? APIError, case .api(let code, _, _, _) = api, code == "COMMISSION_OVERDUE" {
                commissionBlocked = true
                courierMessage = L("driver.commission.blocked_banner")
            } else {
                courierMessage = L("driver.requests.accept_failed")
            }
            return false
        }
    }

    /// Courier status step (ready -> picked_up). Delivery itself is PIN-only.
    func markPickedUp(order: FoodOrder) async -> Bool {
        guard NetworkMonitor.shared.isOnline else { courierMessage = L("error.offline"); return false }
        if let updated = try? await APIClient.shared.foodOrderStatus(id: order.id, status: "picked_up") {
            if let i = courierQueue.firstIndex(where: { $0.id == order.id }) { courierQueue[i] = updated }
            return true
        }
        courierMessage = L("driver.trip.advance_failed")
        return false
    }
}
