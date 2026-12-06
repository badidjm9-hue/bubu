import Foundation

// Multi-driver competitive negotiation (backend 'Multi-driver competitive negotiation', openapi /driver-offers).
// One independent thread per driver on a ride. Decoded leniently. NOT VERIFIED against a live server from here.

struct DriverOfferDriver: Decodable, Equatable {
    var id: String
    var fullName: String
    var averageRating: Double
    var ratingsCount: Int
    var totalTrips: Int
    var vehicle: Vehicle?

    enum CodingKeys: String, CodingKey {
        case id, vehicle
        case fullName = "full_name", averageRating = "average_rating", ratingsCount = "ratings_count", totalTrips = "total_trips"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? ""
        fullName = c.bubuString(.fullName) ?? ""
        averageRating = c.bubuNumber(.averageRating)
        ratingsCount = Int(c.bubuNumber(.ratingsCount))
        totalTrips = Int(c.bubuNumber(.totalTrips))
        vehicle = try? c.decodeIfPresent(Vehicle.self, forKey: .vehicle)
    }
}

struct DriverOfferEvent: Decodable, Equatable, Identifiable {
    var actorRole: String
    var eventType: String
    var fareDZD: Int?
    var createdAt: String?
    var id: String { "\(createdAt ?? "")|\(eventType)|\(actorRole)|\(fareDZD ?? 0)" }

    enum CodingKeys: String, CodingKey {
        case actorRole = "actor_role", eventType = "event_type", fareDZD = "fare_dzd", createdAt = "created_at"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        actorRole = c.bubuString(.actorRole) ?? ""
        eventType = c.bubuString(.eventType) ?? ""
        fareDZD = (try? c.decodeIfPresent(Double.self, forKey: .fareDZD)).flatMap { $0 }.map { Int($0.rounded()) }
        createdAt = c.bubuString(.createdAt)
    }
}

/// `status`: pending | countered | driver_accepted | accepted | rejected | expired | closed_other_selected | closed_ride_cancelled.
struct DriverOfferThread: Identifiable, Decodable, Equatable {
    var id: String
    var rideId: String
    var driverId: String
    var driver: DriverOfferDriver?
    var currentFareDZD: Int
    var lastActor: String
    var status: String
    var version: Int
    var expiresAt: String?
    var events: [DriverOfferEvent]
    /// Present on `GET /driver-offers/mine`.
    var ride: Ride?
    /// Backend v3: minutes + km to pickup (null when positions are unknown).
    var etaMinutes: Int?
    var distanceToPickupKm: Double?

    enum CodingKeys: String, CodingKey {
        case id, driver, status, version, events, ride
        case rideId = "ride_id", driverId = "driver_id", currentFareDZD = "current_fare_dzd", lastActor = "last_actor"
        case expiresAt = "expires_at"
        case etaMinutes = "eta_minutes"
        case distanceToPickupKm = "distance_to_pickup_km"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        rideId = c.bubuString(.rideId) ?? ""
        driverId = c.bubuString(.driverId) ?? ""
        driver = try? c.decodeIfPresent(DriverOfferDriver.self, forKey: .driver)
        currentFareDZD = Int(c.bubuNumber(.currentFareDZD).rounded())
        lastActor = c.bubuString(.lastActor) ?? ""
        status = c.bubuString(.status) ?? "pending"
        version = Int(c.bubuNumber(.version))
        expiresAt = c.bubuString(.expiresAt)
        events = (try? c.decodeIfPresent([DriverOfferEvent].self, forKey: .events)) ?? []
        ride = try? c.decodeIfPresent(Ride.self, forKey: .ride)
        let eta = c.bubuNumber(.etaMinutes)
        etaMinutes = eta > 0 ? Int(eta.rounded()) : nil
        let km = c.bubuNumber(.distanceToPickupKm)
        distanceToPickupKm = km > 0 ? km : nil
    }

    /// Women-only ride (echoed on the embedded ride); the server already filtered, the app only badges it.
    var isWomenOnly: Bool { ride?.preferFemaleDriver == true }
    var isActive: Bool { status == "pending" || status == "countered" || status == "driver_accepted" }
    /// The passenger may accept only when the driver made the last move.
    var passengerCanAccept: Bool { isActive && lastActor == "driver" }
    var passengerCanCounter: Bool { isActive && lastActor == "driver" }
    /// The driver may accept / counter only when the passenger made the last move.
    var driverCanRespond: Bool { isActive && lastActor == "passenger" }
    var secondsLeft: Int { BubuServerDate.secondsUntil(expiresAt) }
}

struct DriverOffersResponse: Decodable {
    var data: [DriverOfferThread]
    var rideStatus: String?
    var passengerFareDZD: Int?
    var offerTTLSec: Int?
    enum CodingKeys: String, CodingKey {
        case data, rideStatus = "ride_status", passengerFareDZD = "passenger_fare_dzd", offerTTLSec = "offer_ttl_sec"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = (try? c.decodeIfPresent([DriverOfferThread].self, forKey: .data)) ?? []
        rideStatus = c.bubuString(.rideStatus)
        let fare = c.bubuNumber(.passengerFareDZD)
        passengerFareDZD = fare > 0 ? Int(fare.rounded()) : nil
        let ttl = c.bubuNumber(.offerTTLSec)
        offerTTLSec = ttl > 0 ? Int(ttl) : nil
    }
}

/// Passenger accept response: the confirmed ride (+ the winning thread).
struct DriverOfferAcceptResponse: Decodable {
    var ride: Ride
    var offer: DriverOfferThread?
}
