import Foundation

/// Server RideStatus (`backend/openapi.yaml`): searching, offered,
/// counter_offered, accepted, matched, driver_en_route, arrived,
/// in_progress, completed, cancelled, no_driver_found.
/// `offered` / `counter_offered` are the negotiation states (inDrive-style):
/// the passenger proposed a price, or a driver countered it.
enum RideStatus: String, Codable, CaseIterable {
    case searching, offered, counterOffered = "counter_offered", accepted
    case matched, driverEnRoute = "driver_en_route", arrived
    case inProgress = "in_progress", completed, cancelled
    case noDriverFound = "no_driver_found"
    var labelKey: String { "ride.status.\(rawValue)" }
    var isActive: Bool {
        [.searching, .offered, .counterOffered, .accepted, .matched,
         .driverEnRoute, .arrived, .inProgress].contains(self)
    }
    /// True while the price is still being negotiated.
    var isNegotiating: Bool { self == .offered || self == .counterOffered || self == .searching }
}

/// One fare estimate from `POST /rides/estimate`. The server returns a
/// fare range (`fare_min_dzd` / `fare_max_dzd`) plus a point fare.
struct FareEstimate: Codable, Equatable {
    var vehicleType: VehicleType
    var priceDZD: Int
    var fareMinDZD: Int?
    var fareMaxDZD: Int?
    var distanceKm: Double
    var durationMinutes: Int?
    var etaMinutes: Int
    var currency: String = "DZD"
    enum CodingKeys: String, CodingKey {
        case vehicleType = "vehicle_type", priceDZD = "fare_dzd",
             fareMinDZD = "fare_min_dzd", fareMaxDZD = "fare_max_dzd",
             distanceKm = "distance_km", durationMinutes = "duration_minutes",
             etaMinutes = "eta_minutes", currency
    }
}

extension FareEstimate {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        vehicleType = try c.decodeIfPresent(VehicleType.self, forKey: .vehicleType) ?? .car
        // Fares can be fractional (per-km pricing); round to whole dinars.
        priceDZD = (try c.decodeIfPresent(Double.self, forKey: .priceDZD)).map { Int($0.rounded()) } ?? 0
        fareMinDZD = (try c.decodeIfPresent(Double.self, forKey: .fareMinDZD)).map { Int($0.rounded()) }
        fareMaxDZD = (try c.decodeIfPresent(Double.self, forKey: .fareMaxDZD)).map { Int($0.rounded()) }
        distanceKm = try c.decodeIfPresent(Double.self, forKey: .distanceKm) ?? 0
        durationMinutes = try c.decodeIfPresent(Int.self, forKey: .durationMinutes)
        etaMinutes = try c.decodeIfPresent(Int.self, forKey: .etaMinutes) ?? 0
        currency = try c.decodeIfPresent(String.self, forKey: .currency) ?? "DZD"
    }
}

/// A ride request (`RideRequest` in the spec). Decodes the server's
/// snake_case JSON via CodingKeys — `rider_id`, `dropoff`, `proposed_fare`,
/// `counter_fare` (on offers), `fare_dzd`, `vehicle_type`, `sync_state` —
/// with `decodeIfPresent` defaults so live responses always decode.
/// `syncState` is the source of truth for what the user may be told: a ride
/// in `.pendingSync` has NOT been booked on the server yet.
struct Ride: Identifiable, Codable, Equatable {
    var id: UUID
    var idempotencyKey: String
    var riderId: UUID
    var rider: User?
    var driverId: UUID?
    var driver: Driver?
    var vehicleType: VehicleType
    var pickup: Place
    var destination: Place   // server: dropoff
    var fareDZD: Int         // server: fare_dzd (agreed fare once accepted)
    var proposedFare: Int?   // server: proposed_fare (passenger's offer)
    var distanceKm: Double?
    var durationMinutes: Int?
    var etaMinutes: Int?
    var paymentMethod: Payment.Method
    var status: RideStatus
    var syncState: SyncState
    var trip: Trip?
    var createdAt: Date
    var completedAt: Date?
    /// Women-driver option (echoed by the server). true = only verified women drivers see/accept it.
    var preferFemaleDriver: Bool = false

    enum CodingKeys: String, CodingKey {
        case id, status, trip
        case preferFemaleDriver = "prefer_female_driver"
        case riderId = "rider_id"
        case rider
        case driverId = "driver_id"
        case driver
        case vehicleType = "vehicle_type"
        case pickup
        case destination = "dropoff"
        case fareDZD = "fare_dzd"
        case proposedFare = "proposed_fare"
        case distanceKm = "distance_km"
        case durationMinutes = "duration_minutes"
        case etaMinutes = "eta_minutes"
        case paymentMethod = "payment_method"
        case syncState = "sync_state"
        case createdAt = "created_at"
        case completedAt = "completed_at"
    }

    /// The fare the passenger is currently offering (proposed fare while
    /// negotiating, agreed fare once accepted).
    var offeredFareDZD: Int { proposedFare ?? fareDZD }

    static func demo() -> Ride {
        Ride(id: UUID(), idempotencyKey: UUID().uuidString,
             riderId: User.demoPassenger.id, rider: .demoPassenger,
             driverId: Driver.demo.id, driver: .demo,
             vehicleType: .car, pickup: .hayHydra, destination: .grandePoste,
             fareDZD: 320, proposedFare: 320, distanceKm: 5.2, durationMinutes: 14,
             etaMinutes: 2, paymentMethod: .cash, status: .matched,
             syncState: .confirmedOnline, trip: nil, createdAt: Date(), completedAt: nil)
    }
}

/// A live trip (the execution of a confirmed ride). Server `Trip`:
/// `ride_id`, `rider_id`, `driver_id`, `status` (matched → driver_en_route →
/// arrived → in_progress → completed), `final_fare_dzd`, driver coordinates.
struct Trip: Identifiable, Codable, Equatable {
    /// Ride cancellation is the separate `POST /rides/{id}/cancel` endpoint;
    /// a trip itself has no `cancelled` status (Phase 2).
    enum Status: String, Codable {
        case matched, driverEnRoute = "driver_en_route", arrived
        case inProgress = "in_progress", completed
    }
    var id: UUID
    var rideId: UUID
    var riderId: UUID?
    var driverId: UUID?
    var status: Status
    var finalFareDZD: Int?
    var driverLatitude: Double?
    var driverLongitude: Double?
    var etaMinutes: Int?
    var startedAt: Date?
    var arrivedAt: Date?
    var completedAt: Date?
    var createdAt: Date?

    enum CodingKeys: String, CodingKey {
        case id, status
        case rideId = "ride_id"
        case riderId = "rider_id"
        case driverId = "driver_id"
        case finalFareDZD = "final_fare_dzd"
        case driverLatitude = "driver_latitude"
        case driverLongitude = "driver_longitude"
        case startedAt = "started_at"
        case arrivedAt = "arrived_at"
        case completedAt = "completed_at"
        case createdAt = "created_at"
    }
}

/// A rating (`POST /ratings`): `target_type` trip/parcel/driver/rider,
/// `target_id`, 1–5 stars, optional comment.
struct Rating: Identifiable, Codable, Equatable {
    var id: UUID
    var raterId: UUID?
    var targetType: String   // trip | parcel | driver | rider
    var targetId: UUID
    var stars: Int           // 1...5
    var comment: String?
    var createdAt: Date

    enum CodingKeys: String, CodingKey {
        case id, stars, comment
        case raterId = "rater_id"
        case targetType = "target_type"
        case targetId = "target_id"
        case createdAt = "created_at"
    }
}

// Lenient decoding in extensions so memberwise initializers are kept.
extension Ride {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        idempotencyKey = UUID().uuidString
        riderId = try c.decodeIfPresent(UUID.self, forKey: .riderId) ?? UUID()
        rider = try c.decodeIfPresent(User.self, forKey: .rider)
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        driver = try c.decodeIfPresent(Driver.self, forKey: .driver)
        vehicleType = try c.decodeIfPresent(VehicleType.self, forKey: .vehicleType) ?? .car
        pickup = try c.decodeIfPresent(Place.self, forKey: .pickup) ?? .hayHydra
        destination = try c.decodeIfPresent(Place.self, forKey: .destination) ?? .grandePoste
        fareDZD = (try c.decodeIfPresent(Double.self, forKey: .fareDZD)).map { Int($0.rounded()) } ?? 0
        proposedFare = (try c.decodeIfPresent(Double.self, forKey: .proposedFare)).map { Int($0.rounded()) }
        distanceKm = try c.decodeIfPresent(Double.self, forKey: .distanceKm)
        durationMinutes = try c.decodeIfPresent(Int.self, forKey: .durationMinutes)
        etaMinutes = try c.decodeIfPresent(Int.self, forKey: .etaMinutes)
        paymentMethod = try c.decodeIfPresent(Payment.Method.self, forKey: .paymentMethod) ?? .cash
        status = try c.decodeIfPresent(RideStatus.self, forKey: .status) ?? .searching
        syncState = try c.decodeIfPresent(SyncState.self, forKey: .syncState) ?? .confirmedOnline
        trip = try c.decodeIfPresent(Trip.self, forKey: .trip)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
        completedAt = try c.decodeIfPresent(Date.self, forKey: .completedAt)
        preferFemaleDriver = (try? c.decodeIfPresent(Bool.self, forKey: .preferFemaleDriver)) ?? false
    }
}

extension Trip {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        rideId = try c.decodeIfPresent(UUID.self, forKey: .rideId) ?? UUID()
        riderId = try c.decodeIfPresent(UUID.self, forKey: .riderId)
        driverId = try c.decodeIfPresent(UUID.self, forKey: .driverId)
        status = try c.decodeIfPresent(Status.self, forKey: .status) ?? .matched
        finalFareDZD = (try c.decodeIfPresent(Double.self, forKey: .finalFareDZD)).map { Int($0.rounded()) }
        driverLatitude = try c.decodeIfPresent(Double.self, forKey: .driverLatitude)
        driverLongitude = try c.decodeIfPresent(Double.self, forKey: .driverLongitude)
        etaMinutes = nil
        startedAt = try c.decodeIfPresent(Date.self, forKey: .startedAt)
        arrivedAt = try c.decodeIfPresent(Date.self, forKey: .arrivedAt)
        completedAt = try c.decodeIfPresent(Date.self, forKey: .completedAt)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}

extension Rating {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        raterId = try c.decodeIfPresent(UUID.self, forKey: .raterId)
        targetType = try c.decodeIfPresent(String.self, forKey: .targetType) ?? "trip"
        targetId = try c.decodeIfPresent(UUID.self, forKey: .targetId) ?? UUID()
        stars = try c.decodeIfPresent(Int.self, forKey: .stars) ?? 5
        comment = try c.decodeIfPresent(String.self, forKey: .comment)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
    }
}
