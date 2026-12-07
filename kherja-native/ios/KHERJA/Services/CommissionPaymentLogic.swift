import Foundation

// Commission payments V2: PURE logic (no SwiftUI / UIKit; compiled by ios/LinuxTests).
// Validation mirrors the server rules of design/COMMISSION_PAYMENTS_V2.md section 3.2 (the server stays the authority:
// this only avoids a wasted upload and gives plain messages). Nothing here ever claims a payment succeeded.

/// A localized message: `key` + optional DZD amount to format into it.
struct CommissionMessage: Equatable {
    var key: String
    var amount: Int? = nil
}

// MARK: - Validation

enum CommissionAmountCheck: Equatable {
    case ok(Int)
    case empty
    case invalid
    /// More than the server will accept now (`payable_dzd`): refused with the plain "at most X" message.
    case tooHigh(max: Int)
    case nothingPayable

    var message: CommissionMessage? {
        switch self {
        case .ok: return nil
        case .empty: return CommissionMessage(key: "driver.commission.err.amount_empty")
        case .invalid: return CommissionMessage(key: "driver.commission.err.amount_invalid")
        case .tooHigh(let max): return CommissionMessage(key: "driver.commission.err.amount_too_high_local", amount: max)
        case .nothingPayable: return CommissionMessage(key: "driver.commission.err.nothing_payable")
        }
    }
}

enum CommissionReferenceCheck: Equatable {
    case ok(String)
    case empty
    case bad

    var message: CommissionMessage? {
        switch self {
        case .ok: return nil
        case .empty: return CommissionMessage(key: "driver.commission.err.reference_required")
        case .bad: return CommissionMessage(key: "driver.commission.err.bad_reference")
        }
    }
}

enum CommissionProofCheck: Equatable {
    case ok, missing, empty, tooLarge, badType

    var message: CommissionMessage? {
        switch self {
        case .ok: return nil
        case .missing: return CommissionMessage(key: "driver.commission.err.proof_required")
        case .empty, .badType: return CommissionMessage(key: "driver.commission.err.bad_proof_file")
        case .tooLarge: return CommissionMessage(key: "driver.commission.err.proof_too_large")
        }
    }
}

enum CommissionValidation {
    /// Eastern Arabic (U+0660..) and Persian (U+06F0..) digits to ASCII, so an Arabic keyboard works.
    static func normalizeDigits(_ text: String) -> String {
        var out = ""
        for scalar in text.unicodeScalars {
            switch scalar.value {
            case 0x0660...0x0669: out.unicodeScalars.append(Unicode.Scalar(scalar.value - 0x0660 + 0x30)!)
            case 0x06F0...0x06F9: out.unicodeScalars.append(Unicode.Scalar(scalar.value - 0x06F0 + 0x30)!)
            default: out.unicodeScalars.append(scalar)
            }
        }
        return out
    }

    /// Whole DZD only. Spaces and thousands separators are ignored; a decimal part is invalid.
    static func amount(_ text: String, payableDZD: Int) -> CommissionAmountCheck {
        if payableDZD <= 0 { return .nothingPayable }
        let separators: Set<Character> = [" ", "\u{00A0}", "\u{202F}", "\u{066C}", ","]
        let cleaned = normalizeDigits(text).filter { !separators.contains($0) }
        if cleaned.isEmpty { return .empty }
        guard cleaned.allSatisfy({ $0 >= "0" && $0 <= "9" }), cleaned.count <= 9, let value = Int(cleaned), value > 0 else {
            return .invalid
        }
        return value > payableDZD ? .tooHigh(max: payableDZD) : .ok(value)
    }

    /// Operator receipt / transaction number: 4-40 chars of `[A-Za-z0-9 ._/-]`, starting with a letter or digit,
    /// containing at least 3 letters or digits (server rule, section 3.2).
    static func reference(_ text: String) -> CommissionReferenceCheck {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.isEmpty { return .empty }
        let scalars = Array(trimmed.unicodeScalars)
        guard scalars.count >= 4, scalars.count <= 40 else { return .bad }
        func alnum(_ s: Unicode.Scalar) -> Bool {
            (s.value >= 0x30 && s.value <= 0x39) || (s.value >= 0x41 && s.value <= 0x5A) || (s.value >= 0x61 && s.value <= 0x7A)
        }
        let punctuation: Set<UInt32> = [0x20, 0x2E, 0x5F, 0x2F, 0x2D]   // space . _ / -
        guard scalars.allSatisfy({ alnum($0) || punctuation.contains($0.value) }), alnum(scalars[0]) else { return .bad }
        return scalars.filter(alnum).count >= 3 ? .ok(trimmed) : .bad
    }
}

enum CommissionProof {
    /// Server default `STORAGE_MAX_FILE_BYTES` (10 MiB). The server remains the authority.
    static let maxBytes = 10 * 1024 * 1024
    static let allowedMimes: Set<String> = ["image/jpeg", "image/png", "image/webp", "application/pdf"]

    /// Real type from the magic bytes (the server checks them too); nil = not jpeg/png/webp/pdf (e.g. HEIC).
    static func sniff(_ data: Data) -> String? {
        let b = [UInt8](data.prefix(12))
        if b.count >= 3, b[0] == 0xFF, b[1] == 0xD8, b[2] == 0xFF { return "image/jpeg" }
        if b.count >= 8, b[0] == 0x89, b[1] == 0x50, b[2] == 0x4E, b[3] == 0x47 { return "image/png" }
        if b.count >= 12, b[0] == 0x52, b[1] == 0x49, b[2] == 0x46, b[3] == 0x46,
           b[8] == 0x57, b[9] == 0x45, b[10] == 0x42, b[11] == 0x50 { return "image/webp" }
        if b.count >= 4, b[0] == 0x25, b[1] == 0x50, b[2] == 0x44, b[3] == 0x46 { return "application/pdf" }
        return nil
    }

    static func fileName(mime: String) -> String {
        switch mime {
        case "image/png": return "proof.png"
        case "image/webp": return "proof.webp"
        case "application/pdf": return "proof.pdf"
        default: return "proof.jpg"
        }
    }

    static func check(size: Int?, mime: String?) -> CommissionProofCheck {
        guard let size = size else { return .missing }
        if size <= 0 { return .empty }
        guard let mime = mime, allowedMimes.contains(mime) else { return .badType }
        return size > maxBytes ? .tooLarge : .ok
    }
}

/// Everything the pay form knows; `check` says what blocks the submit button and why.
struct CommissionFormInput: Equatable {
    var method: String
    var amountText: String
    var reference: String
    var proofSize: Int?
    var proofMime: String?
    var payableDZD: Int
    var requiresProof: Bool = true
}

struct CommissionFormCheck: Equatable {
    var methodChosen: Bool
    var amount: CommissionAmountCheck
    var reference: CommissionReferenceCheck
    var proof: CommissionProofCheck

    var isValid: Bool {
        guard methodChosen, case .ok = amount, case .ok = reference else { return false }
        return proof == .ok
    }
    var amountDZD: Int? { if case .ok(let v) = amount { return v } else { return nil } }
    var cleanReference: String? { if case .ok(let v) = reference { return v } else { return nil } }

    static func evaluate(_ input: CommissionFormInput) -> CommissionFormCheck {
        var proof = CommissionProof.check(size: input.proofSize, mime: input.proofMime)
        if !input.requiresProof && proof == .missing { proof = .ok }
        return CommissionFormCheck(methodChosen: !input.method.isEmpty,
                                   amount: CommissionValidation.amount(input.amountText, payableDZD: input.payableDZD),
                                   reference: CommissionValidation.reference(input.reference),
                                   proof: proof)
    }
}

/// Reply to a needs_info question: a message (1-500 chars) or a new proof, at least one (section 3.5).
enum CommissionRespondCheck: Equatable {
    case ok, messageRequired, messageTooLong

    static let maxMessage = 500
    static func evaluate(message: String, hasProof: Bool) -> CommissionRespondCheck {
        let trimmed = message.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.count > maxMessage { return .messageTooLong }
        return (trimmed.isEmpty && !hasProof) ? .messageRequired : .ok
    }
    var message: CommissionMessage? {
        switch self {
        case .ok: return nil
        case .messageRequired: return CommissionMessage(key: "driver.commission.err.message_required")
        case .messageTooLong: return CommissionMessage(key: "driver.commission.err.message_too_long")
        }
    }
}

// MARK: - Error mapping (section 3.2 table)

enum CommissionFailureKind: String, Equatable {
    case offline, unauthorized, server, generic
    case notFound = "not_found"
    case amountTooHigh = "amount_too_high", badAmount = "bad_amount", alreadySettled = "already_settled"
    case proofRequired = "proof_required", badProofFile = "bad_proof_file", uploadRequired = "upload_required"
    case referenceRequired = "reference_required", badReference = "bad_reference"
    case duplicateReference = "duplicate_reference", duplicateProof = "duplicate_proof"
    case tooManyPending = "too_many_pending", rateLimited = "rate_limited", storageUnavailable = "storage_unavailable"
    case notNeedsInfo = "not_needs_info", messageRequired = "message_required", receiptNotAvailable = "receipt_not_available"
}

struct CommissionFailure: Equatable {
    var kind: CommissionFailureKind
    var retryAfterSec: Int? = nil
    /// Server text: only used for `amountTooHigh` (it states the remaining payable amount).
    var serverMessage: String? = nil

    var messageKey: String { "driver.commission.err.\(kind.rawValue)" }

    /// True when the SAME attempt may be re-sent with the SAME Idempotency-Key (transport, 429, 5xx):
    /// a definitive refusal (4xx) ends the attempt, so a corrected form gets a new key.
    var keepsAttemptKey: Bool {
        switch kind {
        case .offline, .rateLimited, .storageUnavailable, .server, .generic: return true
        default: return false
        }
    }

    static let allKinds: [CommissionFailureKind] = [
        .offline, .unauthorized, .notFound, .server, .generic, .amountTooHigh, .badAmount, .alreadySettled,
        .proofRequired, .badProofFile, .uploadRequired, .referenceRequired, .badReference, .duplicateReference,
        .duplicateProof, .tooManyPending, .rateLimited, .storageUnavailable, .notNeedsInfo, .messageRequired,
        .receiptNotAvailable,
    ]

    /// `status` 0 = no HTTP response (offline / transport). `reason` = `details.reason`.
    static func map(status: Int, code: String?, reason: String?, message: String? = nil, retryAfterSec: Int? = nil) -> CommissionFailure {
        if status == 0 { return CommissionFailure(kind: .offline) }
        let r = (reason ?? "").lowercased()
        let c = (code ?? "").uppercased()
        var kind: CommissionFailureKind
        switch r {
        case "amount_too_high": kind = .amountTooHigh
        case "bad_amount": kind = .badAmount
        case "already_settled": kind = .alreadySettled
        case "proof_required": kind = .proofRequired
        case "reference_required": kind = .referenceRequired
        case "bad_reference": kind = .badReference
        case "duplicate_reference": kind = .duplicateReference
        case "duplicate_proof": kind = .duplicateProof
        case "too_many_pending": kind = .tooManyPending
        case "not_needs_info": kind = .notNeedsInfo
        case "message_required": kind = .messageRequired
        case "receipt_not_available": kind = .receiptNotAvailable
        case "upload_required": kind = .uploadRequired
        default: kind = .generic
        }
        if kind == .generic {
            if c == "UPLOAD_REQUIRED" { kind = .uploadRequired }
            else if status == 429 || c == "RATE_LIMITED" { kind = .rateLimited }
            else if status == 503 || c == "STORAGE_NOT_CONFIGURED" { kind = .storageUnavailable }
            else if status == 401 { kind = .unauthorized }
            else if status == 404 { kind = .notFound }
            else if c == "VALIDATION_ERROR" || status == 400 { kind = .badProofFile }   // storage layer: wrong type / size / empty
            else if status >= 500 { kind = .server }
        }
        return CommissionFailure(kind: kind, retryAfterSec: retryAfterSec,
                                 serverMessage: kind == .amountTooHigh ? message : nil)
    }
}

// MARK: - Idempotency (one key per attempt)

/// One Idempotency-Key per submit ATTEMPT. A retry of the identical form after a transport/5xx/429 failure re-sends the
/// same key (the server then returns the same payment, no double payment); an edited form, a success or a definitive
/// refusal starts a new attempt.
struct CommissionAttempt: Equatable {
    private(set) var key: String?
    private(set) var fingerprint: String?

    mutating func key(for fingerprint: String, make: () -> String = { UUID().uuidString }) -> String {
        if let key = key, self.fingerprint == fingerprint { return key }
        let fresh = make()
        self.key = fresh
        self.fingerprint = fingerprint
        return fresh
    }

    /// `nil` = success.
    mutating func settle(_ failure: CommissionFailure?) {
        if let failure = failure, failure.keepsAttemptKey { return }
        key = nil
        fingerprint = nil
    }

    /// Cheap content fingerprint (size + FNV-1a over head and tail): enough to tell "same proof" from "another file".
    static func fingerprint(settlementId: String, method: String, amountDZD: Int, reference: String, proof: Data?) -> String {
        var hash: UInt64 = 0xcbf29ce484222325
        func mix(_ bytes: Data) { for b in bytes { hash = (hash ^ UInt64(b)) &* 0x100000001b3 } }
        if let proof = proof { mix(proof.prefix(4096)); mix(proof.suffix(4096)) }
        return "\(settlementId)|\(method)|\(amountDZD)|\(reference)|\(proof?.count ?? 0)|\(hash)"
    }
}

// MARK: - Multipart

enum CommissionMultipart {
    static func clean(_ text: String) -> String {
        String(text.unicodeScalars.filter { $0 != "\"" && $0 != "\r" && $0 != "\n" })
    }

    static func body(boundary: String, fields: [(name: String, value: String)],
                     file: (field: String, fileName: String, mime: String, data: Data)?) -> Data {
        var body = Data()
        func append(_ string: String) { body.append(Data(string.utf8)) }
        for f in fields {
            append("--\(boundary)\r\n")
            append("Content-Disposition: form-data; name=\"\(clean(f.name))\"\r\n\r\n")
            append("\(f.value)\r\n")
        }
        if let file = file {
            append("--\(boundary)\r\n")
            append("Content-Disposition: form-data; name=\"\(clean(file.field))\"; filename=\"\(clean(file.fileName))\"\r\n")
            append("Content-Type: \(clean(file.mime))\r\n\r\n")
            body.append(file.data)
            append("\r\n")
        }
        append("--\(boundary)--\r\n")
        return body
    }
}

// MARK: - Status timeline

enum CommissionStepKind: String, Equatable {
    case submitted, underReview = "under_review", needsInfo = "needs_info", approved, rejected, decision
    var titleKey: String { "driver.commission.step.\(rawValue)" }
}
enum CommissionStepState: Equatable { case done, current, action, failed, upcoming }
struct CommissionTimelineStep: Equatable {
    var kind: CommissionStepKind
    var state: CommissionStepState
}

enum CommissionTimeline {
    /// Steps for the status. Unknown statuses read as "under review" (never as a final state).
    static func steps(for status: CommissionStatus) -> [CommissionTimelineStep] {
        let submitted = CommissionTimelineStep(kind: .submitted, state: .done)
        switch status {
        case .pending, .unknown:
            return [submitted, .init(kind: .underReview, state: .current), .init(kind: .decision, state: .upcoming)]
        case .needsInfo:
            return [submitted, .init(kind: .underReview, state: .done), .init(kind: .needsInfo, state: .action),
                    .init(kind: .decision, state: .upcoming)]
        case .approved:
            return [submitted, .init(kind: .underReview, state: .done), .init(kind: .approved, state: .done)]
        case .rejected:
            return [submitted, .init(kind: .underReview, state: .done), .init(kind: .rejected, state: .failed)]
        }
    }
}

// MARK: - Time

enum CommissionTime {
    static func parseInstant(_ raw: String?) -> Date? {
        guard let raw = raw, !raw.isEmpty else { return nil }
        let frac = ISO8601DateFormatter()
        frac.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        if let d = frac.date(from: raw) { return d }
        let plain = ISO8601DateFormatter()
        plain.formatOptions = [.withInternetDateTime]
        return plain.date(from: raw)
    }

    /// Shows the server's `_local` (Algiers) value as written, NOT converted: "2026-12-10T01:00:00+01:00" -> "10/12/2026 01:00".
    static func displayDateTime(local: String?) -> String {
        guard let raw = local, !raw.isEmpty else { return "" }
        let parts = raw.split(separator: "T", maxSplits: 1, omittingEmptySubsequences: false)
        guard let date = dmy(String(parts[0])) else { return raw }
        guard parts.count == 2 else { return date }
        let time = String(parts[1].prefix(5))
        return time.count == 5 && time.contains(":") ? "\(date) \(time)" : date
    }
    static func displayDate(local: String?) -> String {
        guard let raw = local, !raw.isEmpty else { return "" }
        return dmy(String(raw.prefix(10))) ?? raw
    }
    private static func dmy(_ ymd: String) -> String? {
        let p = ymd.split(separator: "-")
        guard p.count == 3, p[0].count == 4, p[1].count == 2, p[2].count == 2, ymd.allSatisfy({ $0.isNumber || $0 == "-" }) else { return nil }
        return "\(p[2])/\(p[1])/\(p[0])"
    }
}

enum CommissionAge {
    enum Unit: String, Equatable { case now, minutes, hours, days }
    struct Value: Equatable {
        var unit: Unit
        var count: Int
        var key: String { "driver.commission.age.\(unit.rawValue)" }
    }

    static func value(minutes: Int) -> Value {
        let m = max(0, minutes)
        if m < 1 { return Value(unit: .now, count: 0) }
        if m < 60 { return Value(unit: .minutes, count: m) }
        if m < 60 * 48 { return Value(unit: .hours, count: m / 60) }
        return Value(unit: .days, count: m / (60 * 24))
    }
    static func minutes(since createdAt: String?, now: Date) -> Int? {
        guard let start = CommissionTime.parseInstant(createdAt) else { return nil }
        return max(0, Int(now.timeIntervalSince(start) / 60))
    }
    /// Past the review SLA: the screen says it is taking longer than usual (it never promises a time).
    static func isLongerThanUsual(minutes: Int, slaHours: Int) -> Bool { slaHours > 0 && minutes >= slaHours * 60 }
}

// MARK: - Rejection reasons

enum CommissionRejection {
    static let codes = ["proof_unreadable", "amount_mismatch", "reference_not_found", "wrong_recipient",
                        "duplicate_proof", "suspected_fraud", "other", "info_timeout"]
    /// nil = unknown / absent code: the screen shows only the staff's free text.
    static func labelKey(_ code: String?) -> String? {
        guard let code = code?.lowercased(), codes.contains(code) else { return nil }
        return "driver.commission.reject.\(code)"
    }
}

// MARK: - Notifications (section 5)

enum CommissionNotifications {
    static let types = ["commission_payment_submitted", "commission_payment_approved", "commission_unblocked",
                        "commission_payment_rejected", "commission_payment_needs_info", "commission_reminder_due_soon",
                        "commission_reminder_due_today", "commission_overdue"]

    /// Any `commission_*` type (also future ones) is rendered; unknown ones just open the commission overview.
    static func isCommissionType(_ type: String) -> Bool { type.lowercased().hasPrefix("commission_") }

    static func icon(_ type: String) -> String {
        switch type.lowercased() {
        case "commission_payment_submitted": return "pending_actions"
        case "commission_payment_approved", "commission_unblocked": return "check_circle"
        case "commission_payment_rejected", "commission_overdue": return "warning"
        case "commission_payment_needs_info": return "forum"
        case "commission_reminder_due_soon", "commission_reminder_due_today": return "schedule"
        default: return "payments"
        }
    }

    /// Where a tap goes. A notification only OPENS a screen; it never pays or approves anything.
    static func deepLink(type: String, data: [String: String]) -> DeepLink? {
        guard isCommissionType(type) else { return nil }
        let pid = DeepLink.safeId(data["payment_id"]), sid = DeepLink.safeId(data["settlement_id"])
        switch type.lowercased() {
        case "commission_payment_submitted", "commission_payment_approved", "commission_payment_rejected",
             "commission_payment_needs_info":
            return .driverCommission(paymentId: pid, settlementId: sid, pay: false)
        case "commission_reminder_due_soon", "commission_reminder_due_today", "commission_overdue":
            return .driverCommission(paymentId: nil, settlementId: sid, pay: true)
        default:
            return .driverCommission(paymentId: nil, settlementId: nil, pay: false)
        }
    }
}

// MARK: - Localization keys that are built dynamically (verified against Localizable.xcstrings by the Linux tests)

enum CommissionStrings {
    static var dynamicKeys: [String] {
        var keys = CommissionFailure.allKinds.map { CommissionFailure(kind: $0).messageKey }
        let statuses: [CommissionStatus] = [.pending, .needsInfo, .approved, .rejected, .unknown("x")]
        keys += statuses.map { $0.labelKey }
        let thread: [CommissionThreadKind] = [.submitted, .infoRequested, .infoProvided, .approved, .rejected, .expired]
        keys += thread.compactMap { $0.titleKey }
        keys += [CommissionStepKind.submitted, .underReview, .needsInfo, .approved, .rejected, .decision].map { $0.titleKey }
        keys += [CommissionAge.Unit.now, .minutes, .hours, .days].map { CommissionAge.Value(unit: $0, count: 1).key }
        keys += CommissionRejection.codes.compactMap { CommissionRejection.labelKey($0) }
        keys += ["driver.commission.err.amount_empty", "driver.commission.err.amount_invalid",
                 "driver.commission.err.amount_too_high_local", "driver.commission.err.nothing_payable",
                 "driver.commission.err.message_too_long", "driver.commission.err.proof_too_large"]
        return keys
    }
}
