import Foundation

// BUBU driver weekly-commission + history models.
// Wire format: backend/server/commission.js (driverSummary / settlementOut / paymentOut)
// and GET /drivers/history in backend/server/server.js. Everything is decoded leniently so
// a missing optional field never fails a whole screen. NOT VERIFIED against a live server here.

extension KeyedDecodingContainer {
    /// Number that tolerates Int/Double/String JSON values (server mixes them).
    func bubuNumber(_ key: Key) -> Double {
        if let d = try? decodeIfPresent(Double.self, forKey: key) { return d }
        if let s = try? decodeIfPresent(String.self, forKey: key), let d = Double(s) { return d }
        return 0
    }
    func bubuString(_ key: Key) -> String? {
        if let s = try? decodeIfPresent(String.self, forKey: key) { return s }
        return nil
    }
}

/// Date helper for the ISO strings the commission endpoints return (kept as strings).
enum BubuServerDate {
    private static func parse(_ raw: String) -> Date? {
        let frac = ISO8601DateFormatter()
        frac.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let d = frac.date(from: raw) { return d }
        let plain = ISO8601DateFormatter()
        if let d = plain.date(from: raw) { return d }
        let posix = DateFormatter()
        posix.locale = Locale(identifier: "en_US_POSIX")
        posix.dateFormat = "yyyy-MM-dd"
        return posix.date(from: String(raw.prefix(10)))
    }
    /// Locale-aware medium date ("3 Dec 2026"); falls back to the raw string.
    static func short(_ raw: String?) -> String {
        guard let raw = raw, !raw.isEmpty else { return "" }
        guard let d = parse(raw) else { return raw }
        let f = DateFormatter()
        f.locale = .current
        f.dateStyle = .medium
        f.timeStyle = .none
        return f.string(from: d)
    }
    static func dateTime(_ raw: String?) -> String {
        guard let raw = raw, !raw.isEmpty else { return "" }
        guard let d = parse(raw) else { return raw }
        let f = DateFormatter()
        f.locale = .current
        f.dateStyle = .medium
        f.timeStyle = .short
        return f.string(from: d)
    }
    /// Whole seconds from now until the ISO instant (<= 0 when passed / unparsable).
    static func secondsUntil(_ raw: String?) -> Int {
        guard let raw = raw, let d = parse(raw) else { return 0 }
        return Int(d.timeIntervalSinceNow.rounded(.down))
    }
}

/// Flexy / BaridiMob / Chargily instructions (`payment_methods[]` in GET /drivers/commission).
struct CommissionPaymentMethod: Decodable, Identifiable, Equatable {
    var method: String
    var enabled: Bool
    var number: String?
    var rip: String?
    var holder: String?
    var requiresProof: Bool
    var id: String { method }

    enum CodingKeys: String, CodingKey {
        case method, enabled, number, rip, holder
        case requiresProof = "requires_proof"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        method = c.bubuString(.method) ?? ""
        enabled = (try? c.decodeIfPresent(Bool.self, forKey: .enabled)) ?? false
        number = c.bubuString(.number)
        rip = c.bubuString(.rip)
        holder = c.bubuString(.holder)
        requiresProof = (try? c.decodeIfPresent(Bool.self, forKey: .requiresProof)) ?? true
    }
}

struct CommissionCurrentWeek: Decodable, Equatable {
    var weekStart: String?
    var weekEnd: String?
    var jobs: Int
    var grossDZD: Double
    var accruedCommissionDZD: Double

    enum CodingKeys: String, CodingKey {
        case jobs
        case weekStart = "week_start", weekEnd = "week_end"
        case grossDZD = "gross_dzd", accruedCommissionDZD = "accrued_commission_dzd"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        weekStart = c.bubuString(.weekStart)
        weekEnd = c.bubuString(.weekEnd)
        jobs = Int(c.bubuNumber(.jobs))
        grossDZD = c.bubuNumber(.grossDZD)
        accruedCommissionDZD = c.bubuNumber(.accruedCommissionDZD)
    }
}

/// `GET /drivers/commission`.
struct DriverCommissionSummary: Decodable, Equatable {
    var rate: Double
    var rateIsOverride: Bool
    var currentWeek: CommissionCurrentWeek?
    var totalDueDZD: Double
    var totalPaidDZD: Double
    var outstandingDZD: Double
    var pendingReviewDZD: Double
    var pendingReviewCount: Int
    var nextDueDate: String?
    var blocked: Bool
    var overdueDZD: Double
    var blockedSince: String?
    var graceDays: Int
    var paymentMethods: [CommissionPaymentMethod]

    enum CodingKeys: String, CodingKey {
        case rate, blocked
        case rateIsOverride = "rate_is_override", currentWeek = "current_week"
        case totalDueDZD = "total_due_dzd", totalPaidDZD = "total_paid_dzd"
        case outstandingDZD = "outstanding_dzd", pendingReviewDZD = "pending_review_dzd"
        case pendingReviewCount = "pending_review_count", nextDueDate = "next_due_date"
        case overdueDZD = "overdue_dzd", blockedSince = "blocked_since", graceDays = "grace_days"
        case paymentMethods = "payment_methods"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        rate = c.bubuNumber(.rate)
        rateIsOverride = (try? c.decodeIfPresent(Bool.self, forKey: .rateIsOverride)) ?? false
        currentWeek = try? c.decodeIfPresent(CommissionCurrentWeek.self, forKey: .currentWeek)
        totalDueDZD = c.bubuNumber(.totalDueDZD)
        totalPaidDZD = c.bubuNumber(.totalPaidDZD)
        outstandingDZD = c.bubuNumber(.outstandingDZD)
        pendingReviewDZD = c.bubuNumber(.pendingReviewDZD)
        pendingReviewCount = Int(c.bubuNumber(.pendingReviewCount))
        nextDueDate = c.bubuString(.nextDueDate)
        blocked = (try? c.decodeIfPresent(Bool.self, forKey: .blocked)) ?? false
        overdueDZD = c.bubuNumber(.overdueDZD)
        blockedSince = c.bubuString(.blockedSince)
        graceDays = Int(c.bubuNumber(.graceDays))
        paymentMethods = (try? c.decodeIfPresent([CommissionPaymentMethod].self, forKey: .paymentMethods)) ?? []
    }

    /// The single commission state the D54-D61 screens branch on (real data only).
    enum State: Equatable { case none, due, pendingReview, overdueBlocked }
    var state: State {
        if blocked { return .overdueBlocked }
        if pendingReviewCount > 0 && outstandingDZD - pendingReviewDZD < 0.5 { return .pendingReview }
        if outstandingDZD > 0.5 { return .due }
        return .none
    }
}

/// One weekly settlement (`settlementOut`). `status`: due | partially_paid | overdue | paid | waived.
struct CommissionSettlement: Identifiable, Decodable, Equatable {
    var id: String
    var weekStart: String?
    var weekEnd: String?
    var dueDZD: Double
    var paidDZD: Double
    var outstandingDZD: Double
    var status: String
    var dueDate: String?
    var waivedReason: String?
    var accruals: [CommissionAccrual]
    var payments: [CommissionPayment]

    enum CodingKeys: String, CodingKey {
        case id, status, accruals, payments
        case weekStart = "week_start", weekEnd = "week_end"
        case dueDZD = "due_dzd", paidDZD = "paid_dzd", outstandingDZD = "outstanding_dzd"
        case dueDate = "due_date", waivedReason = "waived_reason"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        weekStart = c.bubuString(.weekStart)
        weekEnd = c.bubuString(.weekEnd)
        dueDZD = c.bubuNumber(.dueDZD)
        paidDZD = c.bubuNumber(.paidDZD)
        outstandingDZD = c.bubuNumber(.outstandingDZD)
        status = c.bubuString(.status) ?? "due"
        dueDate = c.bubuString(.dueDate)
        waivedReason = c.bubuString(.waivedReason)
        accruals = (try? c.decodeIfPresent([CommissionAccrual].self, forKey: .accruals)) ?? []
        payments = (try? c.decodeIfPresent([CommissionPayment].self, forKey: .payments)) ?? []
    }
    var isOpen: Bool { status != "paid" && status != "waived" }
}

struct CommissionAccrual: Identifiable, Decodable, Equatable {
    var id: String
    var sourceType: String
    var grossDZD: Double
    var rate: Double
    var commissionDZD: Double
    var createdAt: String?
    enum CodingKeys: String, CodingKey {
        case id, rate
        case sourceType = "source_type", grossDZD = "gross_dzd", commissionDZD = "commission_dzd"
        case createdAt = "created_at"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        sourceType = c.bubuString(.sourceType) ?? ""
        grossDZD = c.bubuNumber(.grossDZD)
        rate = c.bubuNumber(.rate)
        commissionDZD = c.bubuNumber(.commissionDZD)
        createdAt = c.bubuString(.createdAt)
    }
}

/// `paymentOut`. `status`: pending | approved | rejected.
struct CommissionPayment: Identifiable, Decodable, Equatable {
    var id: String
    var settlementId: String?
    var method: String
    var amountDZD: Double
    var reference: String?
    var proofURL: String?
    var status: String
    var rejectionReason: String?
    var reviewedAt: String?
    var createdAt: String?
    enum CodingKeys: String, CodingKey {
        case id, method, reference, status
        case settlementId = "settlement_id", amountDZD = "amount_dzd", proofURL = "proof_url"
        case rejectionReason = "rejection_reason", reviewedAt = "reviewed_at", createdAt = "created_at"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        settlementId = c.bubuString(.settlementId)
        method = c.bubuString(.method) ?? ""
        amountDZD = c.bubuNumber(.amountDZD)
        reference = c.bubuString(.reference)
        proofURL = c.bubuString(.proofURL)
        status = c.bubuString(.status) ?? "pending"
        rejectionReason = c.bubuString(.rejectionReason)
        reviewedAt = c.bubuString(.reviewedAt)
        createdAt = c.bubuString(.createdAt)
    }
}

struct CommissionListResponse<T: Decodable>: Decodable { var data: [T] }

/// One finished job from `GET /drivers/history` (kind: ride | parcel | goods | food).
struct DriverHistoryItem: Identifiable, Decodable, Equatable {
    var id: String
    var kind: String
    var status: String
    var amountDZD: Double
    var pickup: String?
    var dropoff: String?
    var at: String?
    var commissionDZD: Double?
    var commissionRate: Double?

    enum CodingKeys: String, CodingKey {
        case id, kind, status, pickup, dropoff, at, commission
        case amountDZD = "amount_dzd"
    }
    private struct Commission: Decodable {
        var commissionDZD: Double
        var rate: Double
        enum CodingKeys: String, CodingKey { case commissionDZD = "commission_dzd", rate }
        init(from decoder: Decoder) throws {
            let c = try decoder.container(keyedBy: CodingKeys.self)
            commissionDZD = c.bubuNumber(.commissionDZD)
            rate = c.bubuNumber(.rate)
        }
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        kind = c.bubuString(.kind) ?? "ride"
        status = c.bubuString(.status) ?? ""
        amountDZD = c.bubuNumber(.amountDZD)
        pickup = c.bubuString(.pickup)
        dropoff = c.bubuString(.dropoff)
        at = c.bubuString(.at)
        let com = try? c.decodeIfPresent(Commission.self, forKey: .commission)
        commissionDZD = com?.commissionDZD
        commissionRate = com?.rate
    }
    var isRide: Bool { kind == "ride" }
    var isParcel: Bool { kind == "parcel" }
    var isDelivery: Bool { kind == "goods" || kind == "food" }
    var completed: Bool { status == "completed" || status == "delivered" }
}

/// `GET /drivers/requests` page: items + the commission block flag.
struct DriverRequestsPage: Decodable {
    var data: [DriverQueueItem]
    var commissionBlocked: Bool
    var overdueDZD: Double
    var oldestDueDate: String?
    enum CodingKeys: String, CodingKey {
        case data
        case commissionBlocked = "commission_blocked", overdueDZD = "overdue_dzd", oldestDueDate = "oldest_due_date"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = (try? c.decodeIfPresent([DriverQueueItem].self, forKey: .data)) ?? []
        commissionBlocked = (try? c.decodeIfPresent(Bool.self, forKey: .commissionBlocked)) ?? false
        overdueDZD = c.bubuNumber(.overdueDZD)
        oldestDueDate = c.bubuString(.oldestDueDate)
    }
}

/// A queue entry of kind ride | parcel | goods. `DriverRequest` (Negotiation.swift) lacks `goods`,
/// so the redesigned screens decode this richer item instead.
struct DriverQueueItem: Identifiable, Decodable, Equatable {
    var id: UUID
    var kind: String
    var ride: Ride?
    var parcel: Parcel?
    var goods: GoodsDelivery?
    var expiresAt: String?
    var distanceToPickupKm: Double?

    enum CodingKeys: String, CodingKey {
        case id, kind, ride, parcel, goods
        case expiresAt = "expires_at", distanceToPickupKm = "distance_to_pickup_km"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        kind = c.bubuString(.kind) ?? "ride"
        ride = try? c.decodeIfPresent(Ride.self, forKey: .ride)
        parcel = try? c.decodeIfPresent(Parcel.self, forKey: .parcel)
        goods = try? c.decodeIfPresent(GoodsDelivery.self, forKey: .goods)
        expiresAt = c.bubuString(.expiresAt)
        let km = c.bubuNumber(.distanceToPickupKm)
        distanceToPickupKm = (try? c.decodeIfPresent(Double.self, forKey: .distanceToPickupKm)) == nil ? nil : km
    }
}
