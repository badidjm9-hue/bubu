import Foundation

/// Food ordering — server models (`GET /restaurants`,
/// `GET /restaurants/:id/menu`, `POST /food-orders`, `GET /food-orders/:id`,
/// `POST /food-orders/:id/confirm-delivery`).
///
/// The catalogue comes from the server. `Restaurant.catalogue` below is
/// only an offline display fallback — it mirrors the server seed (Pizza
/// House / Burger King) so the list can still be browsed with no
/// connection, but its menu ids are local and MUST NOT be checked out:
/// `FoodOrderViewModel` only places orders for server-loaded restaurants,
/// because the server validates every `menu_item_id` and prices the order
/// itself (items sum + flat `food_delivery_fee_dzd`, 150 DZD). Delivery is
/// confirmed with the 4-digit PIN only — no QR/barcode scan anywhere.
enum FoodCategory: String, CaseIterable, Identifiable {
    case all, pizza, burgers, sushi
    var id: String { rawValue }
    var labelKey: String { "food.category.\(rawValue)" }
}

/// Server `restaurantOut`: id, name, category, rating, reviews_count,
/// eta_minutes, image_url, is_active, address, delivery_fee_dzd,
/// created_at, updated_at.
/// `GET /restaurants/:id` additionally embeds `menu: [menuItemOut]`.
/// `address` is null when the server has none; `delivery_fee_dzd` is the
/// flat food delivery fee (150 DZD) the server charges on every order.
struct Restaurant: Identifiable, Equatable, Decodable {
    var id: String
    var name: String
    var category: FoodCategory
    var rating: Double
    var reviewsCount: Int
    var etaMinutes: Int
    var imageURL: URL?
    var isActive: Bool
    var menu: [MenuItem]
    /// Server address (nil when the server sends none). Shown on the
    /// restaurant list and menu screens.
    var address: String?
    /// Flat delivery fee from the server (`delivery_fee_dzd`, 150 DZD).
    /// Shown in the cart before checkout; never edited client-side.
    var deliveryFeeDZD: Int

    /// "12k" style, as on the board (12000 → 12k).
    var reviewsText: String {
        reviewsCount >= 1000 ? "\(reviewsCount / 1000)k" : "\(reviewsCount)"
    }

    /// Board food photo for the restaurant card / menu header
    /// (`food_pizza_margherita` / `food_burger_classic` in the asset
    /// catalog). Nil for any restaurant without a board photo.
    var photoAssetName: String? {
        switch id {
        case "pizza-house": return "food_pizza_margherita"
        case "burger-king": return "food_burger_classic"
        default:
            switch name.lowercased() {
            case "pizza house": return "food_pizza_margherita"
            case "burger king": return "food_burger_classic"
            default: return nil
            }
        }
    }

    enum CodingKeys: String, CodingKey {
        case id, name, category, rating, menu, address
        case reviewsCount = "reviews_count"
        case etaMinutes = "eta_minutes"
        case imageURL = "image_url"
        case isActive = "is_active"
        case deliveryFeeDZD = "delivery_fee_dzd"
    }

    /// Board catalogue: Pizza House 4.7 (12k) 30 min; Burger King 4.6 (9k)
    /// 25 min. Sushi has no restaurant on the board — the category exists
    /// and honestly shows an empty state. OFFLINE DISPLAY ONLY — the menu
    /// ids here are local ("margherita", …) and do not exist on the server.
    static let catalogue: [Restaurant] = [
        Restaurant(
            id: "pizza-house", name: "Pizza House", category: .pizza,
            rating: 4.7, reviewsCount: 12000, etaMinutes: 30,
            imageURL: nil, isActive: true,
            menu: [
                MenuItem(id: "margherita", name: "Margherita", priceDZD: 460),
                MenuItem(id: "pepperoni", name: "Pepperoni", priceDZD: 520),
                MenuItem(id: "coca-cola", name: "Coca Cola", priceDZD: 120),
            ],
            address: "12 Rue Didouche Mourad, Alger Centre",
            deliveryFeeDZD: 150),
        Restaurant(
            id: "burger-king", name: "Burger King", category: .burgers,
            rating: 4.6, reviewsCount: 9000, etaMinutes: 25,
            imageURL: nil, isActive: true,
            menu: [
                MenuItem(id: "classic-burger", name: "Classic Burger", priceDZD: 650),
                MenuItem(id: "cheese-burger", name: "Cheese Burger", priceDZD: 550),
                MenuItem(id: "fries", name: "Fries", priceDZD: 200),
                MenuItem(id: "coca-cola-bk", name: "Coca Cola", priceDZD: 120),
            ],
            address: "24 Rue Hassiba Ben Bouali, Alger",
            deliveryFeeDZD: 150),
    ]
}

extension Restaurant {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        // Server categories are 'pizza' / 'burgers' (seed); anything else
        // (e.g. the generic 'restaurant' default) falls back to `.all` so
        // decoding never fails on a new category.
        let rawCategory = try c.decodeIfPresent(String.self, forKey: .category) ?? ""
        category = FoodCategory(rawValue: rawCategory) ?? .all
        rating = try c.decodeIfPresent(Double.self, forKey: .rating) ?? 0
        reviewsCount = try c.decodeIfPresent(Int.self, forKey: .reviewsCount) ?? 0
        etaMinutes = try c.decodeIfPresent(Int.self, forKey: .etaMinutes) ?? 0
        imageURL = try c.decodeIfPresent(URL.self, forKey: .imageURL)
        isActive = try c.decodeIfPresent(Bool.self, forKey: .isActive) ?? true
        menu = try c.decodeIfPresent([MenuItem].self, forKey: .menu) ?? []
        address = try c.decodeIfPresent(String.self, forKey: .address)
        // Flat food delivery fee from the server (150 DZD). Falls back
        // to the contract fee only when the server omits the field —
        // the client never invents a different fee.
        deliveryFeeDZD = (try c.decodeIfPresent(Double.self, forKey: .deliveryFeeDZD))
            .map { Int($0.rounded()) } ?? 150
    }
}

/// Server `menuItemOut`: id, restaurant_id, name, description, price_dzd,
/// category, is_available, created_at, updated_at. `price_dzd` is REAL on
/// the server, so it is decoded as Double and rounded.
struct MenuItem: Identifiable, Equatable, Decodable {
    var id: String
    var restaurantId: String?
    var name: String
    var description: String?
    var priceDZD: Int
    var category: String?
    var isAvailable: Bool

    init(id: String, restaurantId: String? = nil, name: String,
         description: String? = nil, priceDZD: Int, category: String? = nil,
         isAvailable: Bool = true) {
        self.id = id; self.restaurantId = restaurantId; self.name = name
        self.description = description; self.priceDZD = priceDZD
        self.category = category; self.isAvailable = isAvailable
    }

    enum CodingKeys: String, CodingKey {
        case id, name, description, category
        case restaurantId = "restaurant_id"
        case priceDZD = "price_dzd"
        case isAvailable = "is_available"
    }
}

extension MenuItem {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        restaurantId = try c.decodeIfPresent(String.self, forKey: .restaurantId)
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        description = try c.decodeIfPresent(String.self, forKey: .description)
        priceDZD = (try c.decodeIfPresent(Double.self, forKey: .priceDZD))
            .map { Int($0.rounded()) } ?? 0
        category = try c.decodeIfPresent(String.self, forKey: .category)
        isAvailable = try c.decodeIfPresent(Bool.self, forKey: .isAvailable) ?? true
    }
}

struct CartLine: Identifiable, Equatable {
    var id: String { item.id }
    var item: MenuItem
    var quantity: Int
}

/// One line of a server food order (`foodOrderItems`): id, menu_item_id,
/// name (snapshot), unit_price_dzd, quantity, line_total_dzd.
struct FoodOrderItem: Identifiable, Equatable, Decodable {
    var id: UUID
    var menuItemId: UUID?
    var name: String
    var unitPriceDZD: Int
    var quantity: Int
    var lineTotalDZD: Int

    enum CodingKeys: String, CodingKey {
        case id, name, quantity
        case menuItemId = "menu_item_id"
        case unitPriceDZD = "unit_price_dzd"
        case lineTotalDZD = "line_total_dzd"
    }
}

extension FoodOrderItem {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(UUID.self, forKey: .id) ?? UUID()
        menuItemId = try c.decodeIfPresent(UUID.self, forKey: .menuItemId)
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        unitPriceDZD = (try c.decodeIfPresent(Double.self, forKey: .unitPriceDZD))
            .map { Int($0.rounded()) } ?? 0
        quantity = try c.decodeIfPresent(Int.self, forKey: .quantity) ?? 0
        lineTotalDZD = (try c.decodeIfPresent(Double.self, forKey: .lineTotalDZD))
            .map { Int($0.rounded()) } ?? unitPriceDZD * quantity
    }
}

/// Server `foodOrderOut` (`POST /food-orders` returns it with
/// `delivery_pin` included once; `GET /food-orders/:id` omits the PIN):
/// id, user_id, restaurant_id, restaurant, driver_id, status
/// (placed → confirmed → preparing → ready → picked_up → delivered,
/// cancelled), items, items_total_dzd, delivery_fee_dzd, total_dzd,
/// delivery_address, delivery_location, note, payment_method (cash),
/// created_at, updated_at. Totals are REAL on the server, decoded as
/// Double and rounded.
struct FoodOrder: Identifiable, Equatable, Decodable {
    var id: UUID
    var restaurantId: String
    var restaurant: Restaurant?
    var driverId: UUID?
    var status: String
    var items: [FoodOrderItem]
    var itemsTotalDZD: Int
    var deliveryFeeDZD: Int
    var totalDZD: Int
    var deliveryAddress: String
    var note: String?
    var paymentMethod: String
    /// Present ONLY on the create response — shown once to the customer,
    /// who reads it to the courier. Never stored or re-fetched.
    var deliveryPIN: String?
    var createdAt: Date
    /// Contract v2 §1 `pin_length` (6 new / 4 legacy); nil → 6.
    var pinLength: Int? = nil

    enum CodingKeys: String, CodingKey {
        case pinLength = "pin_length"
        case id, restaurant, status, items, note
        case restaurantId = "restaurant_id"
        case driverId = "driver_id"
        case itemsTotalDZD = "items_total_dzd"
        case deliveryFeeDZD = "delivery_fee_dzd"
        case totalDZD = "total_dzd"
        case deliveryAddress = "delivery_address"
        case paymentMethod = "payment_method"
        case deliveryPIN = "delivery_pin"
        case createdAt = "created_at"
    }
}

extension FoodOrder {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        restaurantId = try c.decodeIfPresent(String.self, forKey: .restaurantId) ?? ""
        restaurant = try c.decodeIfPresent(Restaurant.self, forKey: .restaurant)
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "placed"
        items = try c.decodeIfPresent([FoodOrderItem].self, forKey: .items) ?? []
        itemsTotalDZD = (try c.decodeIfPresent(Double.self, forKey: .itemsTotalDZD))
            .map { Int($0.rounded()) } ?? 0
        deliveryFeeDZD = (try c.decodeIfPresent(Double.self, forKey: .deliveryFeeDZD))
            .map { Int($0.rounded()) } ?? 0
        totalDZD = (try c.decodeIfPresent(Double.self, forKey: .totalDZD))
            .map { Int($0.rounded()) } ?? 0
        deliveryAddress = try c.decodeIfPresent(String.self, forKey: .deliveryAddress) ?? ""
        note = try c.decodeIfPresent(String.self, forKey: .note)
        paymentMethod = try c.decodeIfPresent(String.self, forKey: .paymentMethod) ?? "cash"
        deliveryPIN = try c.decodeIfPresent(String.self, forKey: .deliveryPIN)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
        pinLength = try? c.decodeIfPresent(Int.self, forKey: .pinLength)
    }
}
