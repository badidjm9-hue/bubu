import Foundation

// Commission payments V2 wire models (contract: design/COMMISSION_PAYMENTS_V2.md sections 3.1-3.6).
// PURE Foundation (compiled by ios/LinuxTests too). Everything decodes leniently: a missing or unknown field never
// fails a screen, and an unknown `status` / thread `kind` is carried as-is and rendered as "waiting" / a plain note.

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
    func bubuBool(_ key: Key) -> Bool? {
        if let b = try? decodeIfPresent(Bool.self, forKey: key) { return b }
        return nil
    }
}

// MARK: - Status

/// Visual tone of a status (the view maps it to BubuStatus).
enum CommissionTone: Equatable { case success, warning, danger, info, neutral }

/// Derived API status of a payment. `needs_info` is NOT final and is the only one that asks the driver to act.
/// An unknown value (a future server status) is treated as "waiting", never as approved or rejected.
enum CommissionStatus: Equatable {
    case pending, needsInfo, approved, rejected, unknown(String)

    init(raw: String?) {
        let value = (raw ?? "").trimmingCharacters(in: .whitespaces).lowercased()
        switch value {
        case "", "pending": self = .pending
        case "needs_info": self = .needsInfo
        case "approved": self = .approved
        case "rejected": self = .rejected
        default: self = .unknown(value)
        }
    }
    var isFinal: Bool { self == .approved || self == .rejected }
    var needsAction: Bool { self == .needsInfo }
    /// Pending, needs_info and unknown payments still reserve their amount on the settlement.
    var reservesAmount: Bool { !isFinal }
    var labelKey: String {
        switch self {
        case .pending: return "driver.commission.payment.pending"
        case .needsInfo: return "driver.commission.status.needs_info"
        case .approved: return "driver.commission.payment.approved"
        case .rejected: return "driver.commission.payment.rejected"
        case .unknown: return "driver.commission.status.unknown"
        }
    }
    var tone: CommissionTone {
        switch self {
        case .approved: return .success
        case .rejected: return .danger
        case .needsInfo, .pending: return .warning
        case .unknown: return .neutral
        }
    }
}

// MARK: - Policy

struct CommissionPolicy: Decodable, Equatable {
    var maxPendingPerSettlement: Int
    var submitPerHour: Int
    var needsInfoExpiryDays: Int
    var reminderDaysBefore: Int
    var reviewSLAHours: Int
    var timezone: String

    /// Contract defaults (section 2.1), used when an older server sends no `policy`.
    static let fallback = CommissionPolicy(maxPendingPerSettlement: 3, submitPerHour: 10, needsInfoExpiryDays: 5,
                                           reminderDaysBefore: 2, reviewSLAHours: 24, timezone: "Africa/Algiers")

    enum CodingKeys: String, CodingKey {
        case timezone
        case maxPendingPerSettlement = "max_pending_per_settlement", submitPerHour = "submit_per_hour"
        case needsInfoExpiryDays = "needs_info_expiry_days", reminderDaysBefore = "reminder_days_before"
        case reviewSLAHours = "review_sla_hours"
    }
}

extension CommissionPolicy {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        func int(_ key: CodingKeys, _ fallback: Int) -> Int {
            let v = c.bubuNumber(key)
            return v > 0 ? Int(v) : fallback
        }
        maxPendingPerSettlement = int(.maxPendingPerSettlement, 3)
        submitPerHour = int(.submitPerHour, 10)
        needsInfoExpiryDays = int(.needsInfoExpiryDays, 5)
        reminderDaysBefore = int(.reminderDaysBefore, 2)
        reviewSLAHours = int(.reviewSLAHours, 24)
        timezone = c.bubuString(.timezone) ?? "Africa/Algiers"
    }
}

// MARK: - Payment instructions (GET /drivers/commission/settlements/:id/payment-instructions)

struct CommissionInstructionMethod: Decodable, Equatable, Identifiable {
    var method: String
    var enabled: Bool
    var holder: String?
    var number: String?
    var rip: String?
    var copyValue: String?
    var copyText: String?
    var requiresProof: Bool
    var id: String { method }

    /// The account identifier to show: Flexy number or BaridiMob RIP.
    var account: String? {
        let value = method.lowercased() == "baridimob" ? (rip ?? number) : (number ?? rip)
        return (value?.isEmpty ?? true) ? nil : value
    }
    /// What the "copy" button puts on the clipboard (server `copy_value`, else the account).
    var copyableAccount: String? { (copyValue?.isEmpty ?? true) ? account : copyValue }

    enum CodingKeys: String, CodingKey {
        case method, enabled, holder, number, rip
        case copyValue = "copy_value", copyText = "copy_text", requiresProof = "requires_proof"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        method = c.bubuString(.method) ?? ""
        enabled = c.bubuBool(.enabled) ?? false
        holder = c.bubuString(.holder)
        number = c.bubuString(.number)
        rip = c.bubuString(.rip)
        copyValue = c.bubuString(.copyValue)
        copyText = c.bubuString(.copyText)
        requiresProof = c.bubuBool(.requiresProof) ?? true
    }
}

struct CommissionPaymentInstructions: Decodable, Equatable {
    var settlementId: String
    var referenceCode: String
    var status: String
    var dueDZD: Int
    var paidDZD: Int
    var pendingReservedDZD: Int
    /// Maximum `amount_dzd` the server accepts right now (outstanding minus pending/needs_info reservations).
    var payableDZD: Int
    var dueDateLocal: String?
    var payByLocalDate: String?
    var methods: [CommissionInstructionMethod]
    var steps: [String]

    /// Methods the driver can actually use (enabled and with an account to pay to).
    var usableMethods: [CommissionInstructionMethod] { methods.filter { $0.enabled && $0.account != nil } }

    enum CodingKeys: String, CodingKey {
        case status, methods, steps
        case settlementId = "settlement_id", referenceCode = "reference_code"
        case dueDZD = "due_dzd", paidDZD = "paid_dzd", pendingReservedDZD = "pending_reserved_dzd"
        case payableDZD = "payable_dzd", dueDateLocal = "due_date_local", payByLocalDate = "pay_by_local_date"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        settlementId = c.bubuString(.settlementId) ?? ""
        referenceCode = c.bubuString(.referenceCode) ?? ""
        status = c.bubuString(.status) ?? ""
        dueDZD = Int(c.bubuNumber(.dueDZD).rounded())
        paidDZD = Int(c.bubuNumber(.paidDZD).rounded())
        pendingReservedDZD = Int(c.bubuNumber(.pendingReservedDZD).rounded())
        payableDZD = max(0, Int(c.bubuNumber(.payableDZD).rounded()))
        dueDateLocal = c.bubuString(.dueDateLocal)
        payByLocalDate = c.bubuString(.payByLocalDate)
        methods = (try? c.decodeIfPresent([CommissionInstructionMethod].self, forKey: .methods)) ?? []
        steps = (try? c.decodeIfPresent([String].self, forKey: .steps)) ?? []
    }
}

// MARK: - Payment (driver view, section 3.4) + thread (3.3)

/// `paymentOut` (driver view). `status` stays the raw string; `statusKind` is the safe interpretation.
struct CommissionPayment: Identifiable, Decodable, Equatable {
    var id: String
    var settlementId: String?
    var settlementReferenceCode: String?
    var method: String
    var amountDZD: Double
    var reference: String?
    var proofURL: String?
    var status: String
    var rejectionCode: String?
    var rejectionReason: String?
    var infoQuestion: String?
    var infoRequestedAtLocal: String?
    var infoExpiresAtLocal: String?
    var canRespond: Bool
    var reviewerRole: String?
    var reviewedAt: String?
    var reviewedAtLocal: String?
    var createdAt: String?
    var createdAtLocal: String?

    var statusKind: CommissionStatus { CommissionStatus(raw: status) }
    /// Needs-info is only answerable while the server says so (`can_respond`) AND the status is needs_info.
    var isActionRequired: Bool { statusKind.needsAction && canRespond }

    enum CodingKeys: String, CodingKey {
        case id, method, reference, status
        case settlementId = "settlement_id", settlementReferenceCode = "settlement_reference_code"
        case amountDZD = "amount_dzd", proofURL = "proof_url"
        case rejectionCode = "rejection_code", rejectionReason = "rejection_reason"
        case infoQuestion = "info_question", infoRequestedAtLocal = "info_requested_at_local"
        case infoExpiresAtLocal = "info_expires_at_local", canRespond = "can_respond"
        case reviewerRole = "reviewer_role", reviewedAt = "reviewed_at", reviewedAtLocal = "reviewed_at_local"
        case createdAt = "created_at", createdAtLocal = "created_at_local"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        settlementId = c.bubuString(.settlementId)
        settlementReferenceCode = c.bubuString(.settlementReferenceCode)
        method = c.bubuString(.method) ?? ""
        amountDZD = c.bubuNumber(.amountDZD)
        reference = c.bubuString(.reference)
        proofURL = c.bubuString(.proofURL)
        status = c.bubuString(.status) ?? "pending"
        rejectionCode = c.bubuString(.rejectionCode)
        rejectionReason = c.bubuString(.rejectionReason)
        infoQuestion = c.bubuString(.infoQuestion)
        infoRequestedAtLocal = c.bubuString(.infoRequestedAtLocal)
        infoExpiresAtLocal = c.bubuString(.infoExpiresAtLocal)
        canRespond = c.bubuBool(.canRespond) ?? false
        reviewerRole = c.bubuString(.reviewerRole)
        reviewedAt = c.bubuString(.reviewedAt)
        reviewedAtLocal = c.bubuString(.reviewedAtLocal)
        createdAt = c.bubuString(.createdAt)
        createdAtLocal = c.bubuString(.createdAtLocal)
    }
}

enum CommissionThreadKind: Equatable {
    case submitted, infoRequested, infoProvided, approved, rejected, expired, other(String)
    init(raw: String?) {
        switch (raw ?? "").lowercased() {
        case "submitted": self = .submitted
        case "info_requested": self = .infoRequested
        case "info_provided": self = .infoProvided
        case "approved": self = .approved
        case "rejected": self = .rejected
        case "expired": self = .expired
        case let other: self = .other(other)
        }
    }
    /// nil = unknown kind: the view shows only the message (no invented title).
    var titleKey: String? {
        switch self {
        case .submitted: return "driver.commission.thread.submitted"
        case .infoRequested: return "driver.commission.thread.info_requested"
        case .infoProvided: return "driver.commission.thread.info_provided"
        case .approved: return "driver.commission.thread.approved"
        case .rejected: return "driver.commission.thread.rejected"
        case .expired: return "driver.commission.thread.expired"
        case .other: return nil
        }
    }
}

struct CommissionThreadEvent: Identifiable, Decodable, Equatable {
    var id: String
    var kind: String
    var actor: String
    var message: String?
    var createdAt: String?
    var createdAtLocal: String?
    var eventKind: CommissionThreadKind { CommissionThreadKind(raw: kind) }

    enum CodingKeys: String, CodingKey {
        case id, kind, actor, message
        case createdAt = "created_at", createdAtLocal = "created_at_local"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        kind = c.bubuString(.kind) ?? ""
        actor = c.bubuString(.actor) ?? ""
        message = c.bubuString(.message)
        createdAt = c.bubuString(.createdAt)
        createdAtLocal = c.bubuString(.createdAtLocal)
    }
}

/// `GET /drivers/commission/payments/:id`: the payment fields plus the driver-visible thread.
struct CommissionPaymentDetail: Decodable, Equatable {
    var payment: CommissionPayment
    var thread: [CommissionThreadEvent]

    enum CodingKeys: String, CodingKey { case thread }
    init(from decoder: Decoder) throws {
        payment = try CommissionPayment(from: decoder)
        let c = try decoder.container(keyedBy: CodingKeys.self)
        thread = (try? c.decodeIfPresent([CommissionThreadEvent].self, forKey: .thread)) ?? []
    }
}

// MARK: - Receipt (section 3.6)

struct CommissionReceipt: Decodable, Equatable {
    var receiptNo: String
    var paymentId: String
    var settlementId: String
    var settlementReferenceCode: String?
    var weekStartLocal: String?
    var weekEndLocal: String?
    var method: String
    var reference: String?
    var amountDZD: Int
    var currency: String
    var submittedAtLocal: String?
    var reviewedAtLocal: String?
    var reviewerRole: String?
    var settlementDueDZD: Int
    var settlementPaidDZD: Int
    var settlementOutstandingDZD: Int
    var settlementStatus: String

    enum CodingKeys: String, CodingKey {
        case method, reference, currency
        case receiptNo = "receipt_no", paymentId = "payment_id", settlementId = "settlement_id"
        case settlementReferenceCode = "settlement_reference_code"
        case weekStartLocal = "week_start_local", weekEndLocal = "week_end_local"
        case amountDZD = "amount_dzd", submittedAtLocal = "submitted_at_local", reviewedAtLocal = "reviewed_at_local"
        case reviewerRole = "reviewer_role", settlementDueDZD = "settlement_due_dzd"
        case settlementPaidDZD = "settlement_paid_dzd", settlementOutstandingDZD = "settlement_outstanding_dzd"
        case settlementStatus = "settlement_status"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        receiptNo = c.bubuString(.receiptNo) ?? ""
        paymentId = c.bubuString(.paymentId) ?? ""
        settlementId = c.bubuString(.settlementId) ?? ""
        settlementReferenceCode = c.bubuString(.settlementReferenceCode)
        weekStartLocal = c.bubuString(.weekStartLocal)
        weekEndLocal = c.bubuString(.weekEndLocal)
        method = c.bubuString(.method) ?? ""
        reference = c.bubuString(.reference)
        amountDZD = Int(c.bubuNumber(.amountDZD).rounded())
        currency = c.bubuString(.currency) ?? "DZD"
        submittedAtLocal = c.bubuString(.submittedAtLocal)
        reviewedAtLocal = c.bubuString(.reviewedAtLocal)
        reviewerRole = c.bubuString(.reviewerRole)
        settlementDueDZD = Int(c.bubuNumber(.settlementDueDZD).rounded())
        settlementPaidDZD = Int(c.bubuNumber(.settlementPaidDZD).rounded())
        settlementOutstandingDZD = Int(c.bubuNumber(.settlementOutstandingDZD).rounded())
        settlementStatus = c.bubuString(.settlementStatus) ?? ""
    }
}
