import Foundation

/// 7-stage parcel tracking (V1 spec, matching `backend/openapi.yaml`
/// `ParcelStage` exactly): created, driver_assigned, picked_up, in_transit,
/// at_hub, out_for_delivery, delivered. Stages advance only on server
/// confirmation (or, offline, stay at the last confirmed stage).
/// Raw values are the server's snake_case strings.
enum ParcelStage: String, Codable, CaseIterable, Identifiable {
    case created, driverAssigned = "driver_assigned", pickedUp = "picked_up",
         inTransit = "in_transit", atHub = "at_hub",
         outForDelivery = "out_for_delivery", delivered
    var id: String { rawValue }
    /// Position in the 7-stage timeline (0-based). Use this for progress
    /// UI; `rawValue` is a server string, not a number.
    var order: Int { Self.allCases.firstIndex(of: self) ?? 0 }
    var labelKey: String { "parcel.stage.\(rawValue)" }
}

/// Parcel size (spec `ParcelSize`): small / medium / large.
enum ParcelSize: String, Codable, CaseIterable, Identifiable {
    case small, medium, large
    var id: String { rawValue }
    var labelKey: String { "parcel.size.\(rawValue)" }
}

/// A parcel (`Parcel` in the spec). Decodes the server's snake_case JSON via
/// CodingKeys — `sender_id`, `dropoff`, `recipient_name`, `recipient_phone`,
/// `weight_kg`, `price_dzd`, `current_stage`, `delivery_pin_hash`,
/// `payment_method`, `sync_state` — with `decodeIfPresent` defaults.
/// The plaintext 4-digit PIN (`delivery_pin`) is returned ONLY at creation,
/// to the sender; afterwards the server only ever sends the hash, which the
/// client never needs to read. Delivery confirmation is PIN-only.
struct Parcel: Identifiable, Codable, Equatable {
    var id: UUID
    var idempotencyKey: String
    var senderId: UUID
    var driverId: UUID?
    var recipientName: String
    var recipientPhone: String
    var pickup: Place
    var destination: Place   // server: dropoff
    var size: ParcelSize
    var description: String
    var weightKg: Double
    var priceDZD: Int        // server: price_dzd
    var status: String
    var stage: ParcelStage   // server: current_stage
    var deliveryPIN: String  // server: delivery_pin (creation only, sender only)
    var deliveryPINHash: String?
    var paymentMethod: Payment.Method
    var syncState: SyncState
    var createdAt: Date
    var deliveredAt: Date?
    /// Contract v2 §1: 6 for new orders, 4 for legacy rows. nil when the server omits it (→ 6).
    var pinLength: Int? = nil
    /// Women-driver option (echoed by the server). true = only verified women drivers see/accept it.
    var preferFemaleDriver: Bool = false

    enum CodingKeys: String, CodingKey {
        case pinLength = "pin_length"
        case preferFemaleDriver = "prefer_female_driver"
        case id, size, status
        case senderId = "sender_id"
        case driverId = "driver_id"
        case recipientName = "recipient_name"
        case recipientPhone = "recipient_phone"
        case pickup
        case destination = "dropoff"
        case description
        case weightKg = "weight_kg"
        case priceDZD = "price_dzd"
        case stage = "current_stage"
        case deliveryPIN = "delivery_pin"
        case deliveryPINHash = "delivery_pin_hash"
        case paymentMethod = "payment_method"
        case syncState = "sync_state"
        case createdAt = "created_at"
        case deliveredAt = "delivered_at"
    }

    var isDelivered: Bool { stage == .delivered }

    static func demo() -> Parcel {
        Parcel(id: UUID(), idempotencyKey: UUID().uuidString,
               senderId: User.demoPassenger.id, driverId: nil, recipientName: "Ahmed B.",
               recipientPhone: "+213555987654", pickup: .hayHydra, destination: .grandePoste,
               size: .medium, description: "Documents", weightKg: 0.5, priceDZD: 450,
               status: "in_transit", stage: .inTransit, deliveryPIN: "4821",
               deliveryPINHash: nil, paymentMethod: .cash,
               syncState: .confirmedOnline, createdAt: Date(), deliveredAt: nil)
    }
}

/// One parcel tracking event (`ParcelTrackingEvent`): a stage, who recorded
/// it, and when. The tracking endpoint returns `current_stage` + `events`.
struct ParcelTrackingEvent: Identifiable, Codable, Equatable {
    var id: UUID
    var parcelId: UUID
    var stage: ParcelStage
    var note: String?
    var recordedBy: String?
    var createdAt: Date

    enum CodingKeys: String, CodingKey {
        case id, stage, note
        case parcelId = "parcel_id"
        case recordedBy = "recorded_by"
        case createdAt = "created_at"
    }
}

struct ParcelTracking: Decodable {
    var parcelId: UUID
    var currentStage: ParcelStage
    var events: [ParcelTrackingEvent]
    enum CodingKeys: String, CodingKey {
        case parcelId = "parcel_id", currentStage = "current_stage", events
    }
}

/// A payment (`Payment` in the spec). `method` is cash or digital — digital
/// is a placeholder (recorded as pending, no real charge; see README).
/// Cash is the working method; a driver confirms cash with
/// `POST /payments/{id}/confirm-cash`.
struct Payment: Identifiable, Codable, Equatable {
    enum Method: String, Codable, CaseIterable { case cash, digital }
    enum Status: String, Codable { case pending, paid, failed, refunded }
    var id: UUID
    var referenceType: String   // ride | parcel
    var referenceId: UUID
    var payerId: UUID?
    var amountDZD: Int          // server: amount_dzd
    var method: Method
    var status: Status
    var providerReference: String?
    var cashConfirmedAt: Date?
    var createdAt: Date

    enum CodingKeys: String, CodingKey {
        case id, method, status
        case referenceType = "reference_type"
        case referenceId = "reference_id"
        case payerId = "payer_id"
        case amountDZD = "amount_dzd"
        case providerReference = "provider_reference"
        case cashConfirmedAt = "cash_confirmed_at"
        case createdAt = "created_at"
    }
}

// Lenient decoding in extensions so memberwise initializers are kept.
extension Parcel {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        idempotencyKey = UUID().uuidString
        senderId = try c.decodeIfPresent(UUID.self, forKey: .senderId) ?? UUID()
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        recipientName = try c.decodeIfPresent(String.self, forKey: .recipientName) ?? ""
        recipientPhone = try c.decodeIfPresent(String.self, forKey: .recipientPhone) ?? ""
        pickup = try c.decodeIfPresent(Place.self, forKey: .pickup) ?? .hayHydra
        destination = try c.decodeIfPresent(Place.self, forKey: .destination) ?? .grandePoste
        size = try c.decodeIfPresent(ParcelSize.self, forKey: .size) ?? .medium
        description = try c.decodeIfPresent(String.self, forKey: .description) ?? ""
        weightKg = try c.decodeIfPresent(Double.self, forKey: .weightKg) ?? 0
        priceDZD = (try c.decodeIfPresent(Double.self, forKey: .priceDZD)).map { Int($0.rounded()) } ?? 0
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "created"
        stage = try c.decodeIfPresent(ParcelStage.self, forKey: .stage) ?? .created
        deliveryPIN = try c.decodeIfPresent(String.self, forKey: .deliveryPIN) ?? ""
        deliveryPINHash = try c.decodeIfPresent(String.self, forKey: .deliveryPINHash)
        paymentMethod = try c.decodeIfPresent(Payment.Method.self, forKey: .paymentMethod) ?? .cash
        syncState = try c.decodeIfPresent(SyncState.self, forKey: .syncState) ?? .confirmedOnline
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
        deliveredAt = try c.decodeIfPresent(Date.self, forKey: .deliveredAt)
        pinLength = try? c.decodeIfPresent(Int.self, forKey: .pinLength)
        preferFemaleDriver = (try? c.decodeIfPresent(Bool.self, forKey: .preferFemaleDriver)) ?? false
    }
}

extension ParcelTrackingEvent {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        parcelId = try c.decodeIfPresent(UUID.self, forKey: .parcelId) ?? UUID()
        stage = try c.decodeIfPresent(ParcelStage.self, forKey: .stage) ?? .created
        note = try c.decodeIfPresent(String.self, forKey: .note)
        recordedBy = try c.decodeIfPresent(String.self, forKey: .recordedBy)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
    }
}

extension Payment {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        referenceType = try c.decodeIfPresent(String.self, forKey: .referenceType) ?? "ride"
        referenceId = try c.decodeIfPresent(UUID.self, forKey: .referenceId) ?? UUID()
        payerId = try c.decodeIfPresent(UUID.self, forKey: .payerId)
        amountDZD = (try c.decodeIfPresent(Double.self, forKey: .amountDZD)).map { Int($0.rounded()) } ?? 0
        method = try c.decodeIfPresent(Method.self, forKey: .method) ?? .cash
        status = try c.decodeIfPresent(Status.self, forKey: .status) ?? .pending
        providerReference = try c.decodeIfPresent(String.self, forKey: .providerReference)
        cashConfirmedAt = try c.decodeIfPresent(Date.self, forKey: .cashConfirmedAt)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
    }
}
