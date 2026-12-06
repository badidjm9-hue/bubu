import Foundation

/// A price offer on a ride (`RideOffer` in the spec) — the heart of the
/// inDrive-style negotiation. `kind` is `offer` (passenger proposes) or
/// `counter_offer` (driver counters). The server returns both `fare_dzd`
/// and, depending on kind, `proposed_fare` / `counter_fare`; the client
/// reads the fare from `fare_dzd` and keeps the kind-specific fields for
/// display. `status`: pending / accepted / declined.
struct RideOffer: Identifiable, Codable, Equatable {
    enum Kind: String, Codable { case offer, counterOffer = "counter_offer" }
    enum Status: String, Codable { case pending, accepted, declined }
    var id: UUID
    var rideId: UUID
    var offeredByUserId: UUID?
    var driverId: UUID?
    var kind: Kind
    var fareDZD: Int
    var proposedFare: Int?
    var counterFare: Int?
    var status: Status
    var createdAt: Date

    enum CodingKeys: String, CodingKey {
        case id, kind, status
        case rideId = "ride_id"
        case offeredByUserId = "offered_by_user_id"
        case driverId = "driver_id"
        case fareDZD = "fare_dzd"
        case proposedFare = "proposed_fare"
        case counterFare = "counter_fare"
        case createdAt = "created_at"
    }

    /// Who made this offer, for display.
    var isDriverCounter: Bool { kind == .counterOffer }
}

/// Goods delivery category (`GoodsCategory` in the spec). Food is a goods
/// category here — there is no restaurant/menu feature.
enum GoodsCategory: String, Codable, CaseIterable, Identifiable {
    case food, parcel, clothes, documents
    var id: String { rawValue }
    var labelKey: String { "goods.category.\(rawValue)" }
}

/// A goods delivery (`GoodsDelivery` in the spec). The 4-digit
/// `deliveryPIN` is returned ONLY at creation, to the sender; afterwards
/// only the hash exists server-side. Confirmation is PIN-only.
struct GoodsDelivery: Identifiable, Codable, Equatable {
    var id: UUID
    var senderId: UUID?
    var driverId: UUID?
    var category: GoodsCategory
    var pickupAddress: String
    var dropoffAddress: String
    var description: String?
    var weightKg: Double?
    var fareDZD: Int
    var status: String
    var deliveryPIN: String?
    var paymentMethod: Payment.Method
    var createdAt: Date
    /// Contract v2 §1 `pin_length` (6 new / 4 legacy); nil → 6.
    var pinLength: Int? = nil
    /// Women-driver option (echoed by the server).
    var preferFemaleDriver: Bool = false

    enum CodingKeys: String, CodingKey {
        case pinLength = "pin_length"
        case preferFemaleDriver = "prefer_female_driver"
        case id, category, description, status
        case senderId = "sender_id"
        case driverId = "driver_id"
        case pickupAddress = "pickup_address"
        case dropoffAddress = "dropoff_address"
        case weightKg = "weight_kg"
        case fareDZD = "fare_dzd"
        case deliveryPIN = "delivery_pin"
        case paymentMethod = "payment_method"
        case createdAt = "created_at"
    }
}

extension GoodsDelivery {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        senderId = try c.decodeIfPresent(UUID.self, forKey: .senderId)
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        category = try c.decodeIfPresent(GoodsCategory.self, forKey: .category) ?? .parcel
        pickupAddress = try c.decodeIfPresent(String.self, forKey: .pickupAddress) ?? ""
        dropoffAddress = try c.decodeIfPresent(String.self, forKey: .dropoffAddress) ?? ""
        description = try c.decodeIfPresent(String.self, forKey: .description)
        weightKg = try c.decodeIfPresent(Double.self, forKey: .weightKg)
        // The server returns both `fare_dzd` and a `fare` alias; `fare` has
        // no stored property, so it is read through a separate key set.
        let fareContainer = try decoder.container(keyedBy: FareFallbackKeys.self)
        let fare = try c.decodeIfPresent(Double.self, forKey: .fareDZD)
            ?? (try? fareContainer.decodeIfPresent(Double.self, forKey: .fare)) ?? nil
        fareDZD = fare.map { Int($0.rounded()) } ?? 0
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "created"
        deliveryPIN = try c.decodeIfPresent(String.self, forKey: .deliveryPIN)
        paymentMethod = try c.decodeIfPresent(Payment.Method.self, forKey: .paymentMethod) ?? .cash
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
        pinLength = try? c.decodeIfPresent(Int.self, forKey: .pinLength)
        preferFemaleDriver = (try? c.decodeIfPresent(Bool.self, forKey: .preferFemaleDriver)) ?? false
    }

    private enum FareFallbackKeys: String, CodingKey { case fare }
}

/// `POST /goods-deliveries/estimate` response (backend v3). `distanceUnknown` is true when coordinates
/// are missing, so the UI can say the price is approximate rather than invent a number.
struct GoodsEstimate: Decodable, Equatable {
    var fareDZD: Int
    var distanceKm: Double?
    var distanceUnknown: Bool
    var etaMinutes: Int?
    var currency: String
    var category: String?
    var pricingWilaya: String?

    enum CodingKeys: String, CodingKey {
        case currency, category
        case fareDZD = "fare_dzd"
        case distanceKm = "distance_km"
        case distanceUnknown = "distance_unknown"
        case etaMinutes = "eta_minutes"
        case pricingWilaya = "pricing_wilaya"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        fareDZD = (try? c.decodeIfPresent(Double.self, forKey: .fareDZD)).flatMap { $0 }.map { Int($0.rounded()) } ?? 0
        distanceKm = try? c.decodeIfPresent(Double.self, forKey: .distanceKm)
        distanceUnknown = (try? c.decodeIfPresent(Bool.self, forKey: .distanceUnknown)) ?? (distanceKm == nil)
        etaMinutes = try? c.decodeIfPresent(Int.self, forKey: .etaMinutes)
        currency = (try? c.decodeIfPresent(String.self, forKey: .currency)) ?? "DZD"
        category = try? c.decodeIfPresent(String.self, forKey: .category)
        pricingWilaya = try? c.decodeIfPresent(String.self, forKey: .pricingWilaya)
    }
}

extension RideOffer {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        rideId = try c.decodeIfPresent(UUID.self, forKey: .rideId) ?? UUID()
        offeredByUserId = try c.decodeIfPresent(UUID.self, forKey: .offeredByUserId)
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        kind = try c.decodeIfPresent(Kind.self, forKey: .kind) ?? .offer
        fareDZD = (try c.decodeIfPresent(Double.self, forKey: .fareDZD)).map { Int($0.rounded()) } ?? 0
        proposedFare = (try c.decodeIfPresent(Double.self, forKey: .proposedFare)).map { Int($0.rounded()) }
        counterFare = (try c.decodeIfPresent(Double.self, forKey: .counterFare)).map { Int($0.rounded()) }
        status = try c.decodeIfPresent(Status.self, forKey: .status) ?? .pending
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
    }
}

/// A BUBU Offline request (`OfflineRequest` in the spec). Status
/// `pending_sms` means "received by SMS, NOT booked". It only becomes
/// `matched` after an online driver accepts and a confirmation SMS is sent.
/// The client must never present a pending_sms request as booked.
struct OfflineRequest: Identifiable, Codable, Equatable {
    var id: UUID
    var phone: String
    var pickup: String
    var dropoff: String
    var vehicleType: VehicleType
    var proposedFare: Int?
    var channel: String
    var status: String        // pending_sms | dispatched | accepted | matched | expired | failed
    var smsText: String?
    var confirmationSMSText: String?
    var rideId: UUID?
    var createdAt: Date?

    enum CodingKeys: String, CodingKey {
        case id, phone, pickup, dropoff, status, channel
        case vehicleType = "vehicle_type"
        case proposedFare = "proposed_fare"
        case smsText = "sms_text"
        case confirmationSMSText = "confirmation_sms_text"
        case rideId = "ride_id"
        case createdAt = "created_at"
    }

    /// True only once a driver accepted AND the confirmation SMS went out.
    var isConfirmed: Bool { status == "matched" || status == "accepted" }
    /// The honest, user-facing state for this request.
    var syncState: SyncState {
        switch status {
        case "matched", "accepted": return .confirmedOnline
        case "failed", "expired": return .syncFailed
        default: return .pendingSync
        }
    }

    /// The exact SMS text the passenger would send:
    /// `KHERJA <pickup> > <dropoff> <fare> DA`
    var smsTextToSend: String {
        "BUBU \(pickup) > \(dropoff)" + (proposedFare.map { " \($0) DA" } ?? "")
    }
}

extension OfflineRequest {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        phone = try c.decodeIfPresent(String.self, forKey: .phone) ?? ""
        pickup = try c.decodeIfPresent(String.self, forKey: .pickup) ?? ""
        dropoff = try c.decodeIfPresent(String.self, forKey: .dropoff) ?? ""
        vehicleType = try c.decodeIfPresent(VehicleType.self, forKey: .vehicleType) ?? .car
        proposedFare = (try c.decodeIfPresent(Double.self, forKey: .proposedFare)).map { Int($0.rounded()) }
        channel = try c.decodeIfPresent(String.self, forKey: .channel) ?? "sms"
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "pending_sms"
        smsText = try c.decodeIfPresent(String.self, forKey: .smsText)
        confirmationSMSText = try c.decodeIfPresent(String.self, forKey: .confirmationSMSText)
        rideId = try c.decodeIfPresent(UUID.self, forKey: .rideId)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}

/// Privacy policy / terms document (`GET /privacy`, `GET /terms`).
/// Served in AR/FR/EN via `?lang=`; the client caches the body offline.
struct LegalDocument: Codable, Equatable {
    var lang: String
    var title: String
    var updatedAt: String?
    var body: String

    enum CodingKeys: String, CodingKey {
        case lang, title, body
        case updatedAt = "updated_at"
    }
}

/// A saved address (`SavedAddress` in the spec, `GET /users/me/addresses`).
/// `label`: home / work / other.
struct SavedAddress: Identifiable, Codable, Equatable {
    enum Label: String, Codable, CaseIterable, Identifiable {
        case home, work, other
        var id: String { rawValue }
        var labelKey: String { "places.label.\(rawValue)" }
    }
    var id: UUID
    var label: Label
    var name: String?
    var addressText: String
    var latitude: Double?
    var longitude: Double?
    var createdAt: Date?

    enum CodingKeys: String, CodingKey {
        case id, label, name
        case addressText = "address_text"
        case latitude, longitude
        case createdAt = "created_at"
    }
}

extension SavedAddress {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        label = try c.decodeIfPresent(Label.self, forKey: .label) ?? .other
        name = try c.decodeIfPresent(String.self, forKey: .name)
        addressText = try c.decodeIfPresent(String.self, forKey: .addressText) ?? ""
        latitude = try c.decodeIfPresent(Double.self, forKey: .latitude)
        longitude = try c.decodeIfPresent(Double.self, forKey: .longitude)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}

/// A support ticket (`SupportTicket` in the spec).
struct SupportTicket: Identifiable, Codable, Equatable {
    enum Category: String, Codable, CaseIterable, Identifiable {
        case ride, parcel, payment, account, driver, other
        var id: String { rawValue }
        var labelKey: String { "support.category.\(rawValue)" }
    }
    var id: UUID
    var subject: String
    var category: Category
    var status: String
    /// Localised status label (`open|in_progress|resolved|closed` per
    /// openapi.yaml). Unknown values fall back to the raw string so a new
    /// server status is never silently hidden.
    var statusLabel: String {
        switch status {
        case "open": return L("support.status.open")
        case "in_progress": return L("support.status.in_progress")
        case "resolved": return L("support.status.resolved")
        case "closed": return L("support.status.closed")
        default: return status
        }
    }
    var referenceId: UUID?
    var messages: [SupportMessage]
    var createdAt: Date?

    enum CodingKeys: String, CodingKey {
        case id, subject, category, status, messages
        case referenceId = "reference_id"
        case createdAt = "created_at"
    }
}

struct SupportMessage: Identifiable, Codable, Equatable {
    var id: UUID
    var author: String
    var message: String
    var createdAt: Date?

    enum CodingKeys: String, CodingKey {
        case author, message
        case createdAt = "created_at"
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        // Messages have no server id; use a local one.
        id = UUID()
        author = try c.decodeIfPresent(String.self, forKey: .author) ?? "user"
        message = try c.decodeIfPresent(String.self, forKey: .message) ?? ""
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}

extension SupportTicket {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        subject = try c.decodeIfPresent(String.self, forKey: .subject) ?? ""
        category = try c.decodeIfPresent(Category.self, forKey: .category) ?? .other
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "open"
        referenceId = try c.decodeIfPresent(UUID.self, forKey: .referenceId)
        messages = try c.decodeIfPresent([SupportMessage].self, forKey: .messages) ?? []
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}

/// A driver withdrawal request (`Withdrawal` in the spec).
/// Payout itself is a placeholder in V1 (method recorded, no real transfer).
struct Withdrawal: Identifiable, Codable, Equatable {
    enum Method: String, Codable, CaseIterable, Identifiable {
        case bankTransfer = "bank_transfer", ccp, cashPickup = "cash_pickup"
        var id: String { rawValue }
        var labelKey: String { "withdrawal.method.\(rawValue)" }
    }
    var id: UUID
    var driverId: UUID?
    var amountDZD: Int
    var method: Method
    var status: String
    /// Localised status label (`requested|processing|paid|rejected` per
    /// openapi.yaml). Unknown values fall back to the raw string.
    var statusLabel: String {
        switch status {
        case "requested": return L("withdrawal.status.requested")
        case "processing": return L("withdrawal.status.processing")
        case "paid": return L("withdrawal.status.paid")
        case "rejected": return L("withdrawal.status.rejected")
        default: return status
        }
    }
    var createdAt: Date?

    enum CodingKeys: String, CodingKey {
        case id, method, status
        case driverId = "driver_id"
        case amountDZD = "amount_dzd"
        case createdAt = "created_at"
    }
}

extension Withdrawal {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        amountDZD = (try c.decodeIfPresent(Double.self, forKey: .amountDZD)).map { Int($0.rounded()) } ?? 0
        method = try c.decodeIfPresent(Method.self, forKey: .method) ?? .ccp
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "requested"
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}

/// An incoming request offered to a driver (`DriverRequest` in the spec):
/// a ride (or parcel) plus offer expiry. The request id IS the ride id for
/// accept/decline (`POST /drivers/requests/{requestId}/accept`).
struct DriverRequest: Identifiable, Codable, Equatable {
    var id: UUID
    var kind: String
    var ride: Ride?
    var parcel: Parcel?
    var offeredAt: Date?
    var expiresAt: Date?
    var distanceToPickupKm: Double?
    /// Backend v3: minutes to pickup (null when positions are unknown).
    var etaMinutes: Int?
    /// Backend v3: women-driver request (may be sent top-level or carried on the ride/parcel).
    var preferFemaleDriver: Bool?

    enum CodingKeys: String, CodingKey {
        case id, kind, ride, parcel
        case offeredAt = "offered_at"
        case expiresAt = "expires_at"
        case distanceToPickupKm = "distance_to_pickup_km"
        case etaMinutes = "eta_minutes"
        case preferFemaleDriver = "prefer_female_driver"
    }

    /// Minutes to pickup from the queue field or the embedded ride (alias eta_min is tolerated by the server).
    var pickupEtaMinutes: Int? { etaMinutes ?? ride?.etaMinutes }
    /// A women-only request: the server already filtered it to verified women drivers; the app only shows a badge.
    var isWomenOnly: Bool {
        preferFemaleDriver == true || ride?.preferFemaleDriver == true || parcel?.preferFemaleDriver == true
    }
}
