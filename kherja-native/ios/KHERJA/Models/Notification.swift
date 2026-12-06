import Foundation

/// Server Notification (`/notifications`): `type` is one of ride_matched,
/// driver_arrived, trip_completed, parcel_update, payment, rating,
/// driver_approved, support_reply, system. `read_at` is null until read;
/// `isRead` is derived from it.
struct AppNotification: Identifiable, Codable, Equatable {
    var id: UUID
    var type: String
    var title: String
    var body: String
    /// Opaque server object — values may be strings, numbers or bools, so
    /// it decodes as generic JSON (never as [String: String], which broke
    /// decoding whenever the server sent a non-string value).
    var data: [String: JSONValue]?
    var isRead: Bool
    var createdAt: Date

    enum CodingKeys: String, CodingKey {
        case id, type, title, body, data
        case createdAt = "created_at"
    }

    /// Local display kind, derived from the server type.
    var kind: Kind {
        switch type {
        case "ride_matched", "driver_arrived", "trip_completed": return .rideUpdate
        case "parcel_update": return .parcelUpdate
        case "payment": return .payment
        default: return .system
        }
    }

    enum Kind: String, Codable { case rideUpdate, parcelUpdate, payment, promo, system }
}

extension AppNotification {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        type = try c.decodeIfPresent(String.self, forKey: .type) ?? "system"
        title = try c.decodeIfPresent(String.self, forKey: .title) ?? ""
        body = try c.decodeIfPresent(String.self, forKey: .body) ?? ""
        data = try? c.decodeIfPresent([String: JSONValue].self, forKey: .data)
        // `read_at` has no stored property (`isRead` is derived from it);
        // it is read through a separate key set so CodingKeys stays
        // one-to-one with stored properties.
        let readContainer = try decoder.container(keyedBy: ReadAtKeys.self)
        isRead = (try? readContainer.decodeIfPresent(String.self, forKey: .readAt)) != nil
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
    }

    private enum ReadAtKeys: String, CodingKey { case readAt = "read_at" }
}

/// Server EarningsSummary (`GET /drivers/earnings?period=today|week|month|all`):
/// gross / commission / net in DZD, trip count, online hours, and the trip
/// breakdown. The old local today/week/month fields are gone — the server
/// returns one summary per requested period.
struct EarningSummary: Codable, Equatable {
    var period: String
    var grossDZD: Int
    var commissionDZD: Int
    var netDZD: Int
    var tripsCount: Int
    var onlineHours: Double
    var currency: String
    var trips: [EarningTrip]
    // Backend v3 (old gross/commission/net stay = ledger). Default to the ledger value for older servers.
    var cashGrossDZD: Int = 0
    var cashCommissionDZD: Int = 0
    var cashNetDZD: Int = 0
    var cashJobsCount: Int = 0
    var totalGrossDZD: Int = 0
    var totalCommissionDZD: Int = 0
    var totalNetDZD: Int = 0

    enum CodingKeys: String, CodingKey {
        case period, currency, trips
        case grossDZD = "gross_dzd"
        case commissionDZD = "commission_dzd"
        case netDZD = "net_dzd"
        case tripsCount = "trips_count"
        case onlineHours = "online_hours"
        case cashGrossDZD = "cash_gross_dzd"
        case cashCommissionDZD = "cash_commission_dzd"
        case cashNetDZD = "cash_net_dzd"
        case cashJobsCount = "cash_jobs_count"
        case totalGrossDZD = "total_gross_dzd"
        case totalCommissionDZD = "total_commission_dzd"
        case totalNetDZD = "total_net_dzd"
    }
}

struct EarningTrip: Identifiable, Codable, Equatable {
    var id: UUID { tripId }
    var tripId: UUID
    var fareDZD: Int
    var date: String

    enum CodingKeys: String, CodingKey {
        case tripId = "trip_id", fareDZD = "fare_dzd", date
    }
}

extension EarningSummary {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        period = try c.decodeIfPresent(String.self, forKey: .period) ?? "week"
        grossDZD = (try c.decodeIfPresent(Double.self, forKey: .grossDZD)).map { Int($0.rounded()) } ?? 0
        commissionDZD = (try c.decodeIfPresent(Double.self, forKey: .commissionDZD)).map { Int($0.rounded()) } ?? 0
        netDZD = (try c.decodeIfPresent(Double.self, forKey: .netDZD)).map { Int($0.rounded()) } ?? 0
        tripsCount = try c.decodeIfPresent(Int.self, forKey: .tripsCount) ?? 0
        onlineHours = try c.decodeIfPresent(Double.self, forKey: .onlineHours) ?? 0
        currency = try c.decodeIfPresent(String.self, forKey: .currency) ?? "DZD"
        trips = try c.decodeIfPresent([EarningTrip].self, forKey: .trips) ?? []
        func intOr(_ key: CodingKeys, _ fallback: Int) -> Int {
            (try? c.decodeIfPresent(Double.self, forKey: key)).flatMap { $0 }.map { Int($0.rounded()) } ?? fallback
        }
        cashGrossDZD = intOr(.cashGrossDZD, 0)
        cashCommissionDZD = intOr(.cashCommissionDZD, 0)
        cashNetDZD = intOr(.cashNetDZD, 0)
        cashJobsCount = try c.decodeIfPresent(Int.self, forKey: .cashJobsCount) ?? 0
        // total_* = ledger + cash; older servers omit them, so fall back to the ledger figures.
        totalGrossDZD = intOr(.totalGrossDZD, grossDZD)
        totalCommissionDZD = intOr(.totalCommissionDZD, commissionDZD)
        totalNetDZD = intOr(.totalNetDZD, netDZD)
    }
}

extension EarningTrip {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        tripId = try c.decode(UUID.self, forKey: .tripId)
        fareDZD = (try c.decodeIfPresent(Double.self, forKey: .fareDZD)).map { Int($0.rounded()) } ?? 0
        date = try c.decodeIfPresent(String.self, forKey: .date) ?? ""
    }
}

struct DailyEarning: Identifiable, Codable, Equatable {
    var id: UUID
    var date: Date
    var amountDZD: Int
    var trips: Int
}
