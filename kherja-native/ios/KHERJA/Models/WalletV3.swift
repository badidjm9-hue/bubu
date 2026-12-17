import Foundation

// Driver wallet V3 (design/WALLET_V3.md, design/CONTRACTS_V2.md section 8). PURE Foundation (compiled by ios/LinuxTests too).
// Every number shown comes from the server. The flat per-ride fee is never a field of these models and appears in no string.
// Decoding is lenient: a missing or unknown field never fails a screen.

// MARK: - Lenient list decoding

/// One element that may fail to decode without failing the whole list.
struct WalletLossy<T: Decodable>: Decodable {
    var value: T?
    init(from decoder: Decoder) throws { value = try? T(from: decoder) }
}

private struct WalletAnyKey: CodingKey {
    var stringValue: String
    var intValue: Int? { nil }
    init?(stringValue: String) { self.stringValue = stringValue }
    init?(intValue: Int) { nil }
}

enum WalletListDecoding {
    /// A bare array, or an object whose array sits under one of `keys`.
    static func rows<T: Decodable>(_ type: T.Type, from decoder: Decoder, keys: [String]) -> [T] {
        if let single = try? decoder.singleValueContainer(), let list = try? single.decode([WalletLossy<T>].self) {
            return list.compactMap { $0.value }
        }
        guard let c = try? decoder.container(keyedBy: WalletAnyKey.self) else { return [] }
        for name in keys {
            if let key = WalletAnyKey(stringValue: name), let list = try? c.decode([WalletLossy<T>].self, forKey: key) {
                return list.compactMap { $0.value }
            }
        }
        return []
    }
}

// MARK: - GET /drivers/wallet

struct WalletSummary: Decodable, Equatable {
    var balanceDZD: Double
    var ridesLeft: Int
    var blocked: Bool
    /// "wallet_low" when blocked.
    var blockedReason: String?
    var pendingTopupDZD: Double

    enum CodingKeys: String, CodingKey {
        case balanceDZD = "balance_dzd", ridesLeft = "rides_left", blocked
        case blockedReason = "blocked_reason", pendingTopupDZD = "pending_topup_dzd"
    }

    init(balanceDZD: Double = 0, ridesLeft: Int = 0, blocked: Bool = false, blockedReason: String? = nil,
         pendingTopupDZD: Double = 0) {
        self.balanceDZD = balanceDZD
        self.ridesLeft = ridesLeft
        self.blocked = blocked
        self.blockedReason = blockedReason
        self.pendingTopupDZD = pendingTopupDZD
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        balanceDZD = c.bubuNumber(.balanceDZD)
        ridesLeft = Int(c.bubuNumber(.ridesLeft).rounded(.down))
        blocked = c.bubuBool(.blocked) ?? false
        blockedReason = c.bubuString(.blockedReason)
        pendingTopupDZD = c.bubuNumber(.pendingTopupDZD)
    }
}

// MARK: - GET /drivers/wallet/ledger

/// kind: topup | ride_fee | refund | adjustment (anything else is shown generically). `amountDZD` is signed.
struct WalletLedgerLine: Decodable, Equatable, Identifiable {
    var id: String
    var kind: String
    var amountDZD: Double
    var createdAt: String?
    var labelKey: String?

    enum CodingKeys: String, CodingKey {
        case id, kind
        case amountDZD = "amount_dzd", createdAt = "created_at", labelKey = "label_key"
    }

    init(id: String, kind: String, amountDZD: Double, createdAt: String?, labelKey: String? = nil) {
        self.id = id
        self.kind = kind
        self.amountDZD = amountDZD
        self.createdAt = createdAt
        self.labelKey = labelKey
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? UUID().uuidString
        kind = c.bubuString(.kind) ?? ""
        amountDZD = c.bubuNumber(.amountDZD)
        createdAt = c.bubuString(.createdAt)
        labelKey = c.bubuString(.labelKey)
    }

    /// Localization key of the row label. The server's `label_key` is not trusted as a localization key.
    var titleKey: String {
        switch kind {
        case "topup": return "dp.tx_topup"
        case "ride_fee": return "dp.tx_ride_fee"
        case "refund": return "dp.tx_refund"
        case "adjustment": return "dp.tx_adjustment"
        default: return "dp.tx_other"
        }
    }
}

struct WalletLedgerPage: Decodable, Equatable {
    var lines: [WalletLedgerLine]
    var nextCursor: String?

    private enum PageKeys: String, CodingKey { case nextCursor = "next_cursor" }

    init(lines: [WalletLedgerLine] = [], nextCursor: String? = nil) {
        self.lines = lines
        self.nextCursor = nextCursor
    }

    init(from decoder: Decoder) throws {
        lines = WalletListDecoding.rows(WalletLedgerLine.self, from: decoder, keys: ["data", "items", "lines"])
        let c = try? decoder.container(keyedBy: PageKeys.self)
        let raw = c?.bubuString(.nextCursor)
        nextCursor = (raw ?? "").isEmpty || raw == "null" ? nil : raw
    }
}

enum WalletLedgerLogic {
    /// ISO date prefix (yyyy-MM-dd) used as the section key; "" when unreadable.
    static func dayKey(_ createdAt: String?) -> String {
        guard let s = createdAt, s.count >= 10 else { return "" }
        let chars = Array(s.prefix(10))
        return chars[4] == "-" && chars[7] == "-" ? String(chars) : ""
    }

    /// dd/MM/yyyy from an ISO timestamp, no time-zone shift (the date the server wrote); "" when unreadable.
    static func shortDate(_ iso: String?) -> String {
        let d = dayKey(iso)
        guard d.count == 10 else { return "" }
        let chars = Array(d)
        return String(chars[8...9]) + "/" + String(chars[5...6]) + "/" + String(chars[0...3])
    }

    /// Newest first, grouped by day, sections in order of first appearance.
    static func grouped(_ lines: [WalletLedgerLine]) -> [(day: String, lines: [WalletLedgerLine])] {
        let sorted = lines.sorted { ($0.createdAt ?? "") > ($1.createdAt ?? "") }
        var out: [(day: String, lines: [WalletLedgerLine])] = []
        for line in sorted {
            let key = dayKey(line.createdAt)
            if let i = out.firstIndex(where: { $0.day == key }) {
                out[i].lines.append(line)
            } else {
                out.append((day: key, lines: [line]))
            }
        }
        return out
    }
}

// MARK: - GET /drivers/wallet/packages

/// A price and the number of rides it buys (both from the server).
struct WalletPackage: Decodable, Equatable, Identifiable {
    var id: String
    var priceDZD: Double
    var rides: Int

    enum CodingKeys: String, CodingKey { case id, priceDZD = "price_dzd", rides }

    init(id: String, priceDZD: Double, rides: Int) {
        self.id = id
        self.priceDZD = priceDZD
        self.rides = rides
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? ""
        priceDZD = c.bubuNumber(.priceDZD)
        rides = Int(c.bubuNumber(.rides).rounded(.down))
    }

    /// Whole dinars sent to the server for this package.
    var amountDZD: Int { Int(priceDZD.rounded()) }
}

struct WalletPackages: Decodable, Equatable {
    var packages: [WalletPackage]
    var minCustomDZD: Int
    var maxCustomDZD: Int

    private enum Keys: String, CodingKey { case customAmount = "custom_amount" }
    private enum RangeKeys: String, CodingKey { case minDZD = "min_dzd", maxDZD = "max_dzd" }

    init(packages: [WalletPackage] = [], minCustomDZD: Int = WalletTopupRules.defaultMin, maxCustomDZD: Int = WalletTopupRules.defaultMax) {
        self.packages = packages
        self.minCustomDZD = minCustomDZD
        self.maxCustomDZD = maxCustomDZD
    }

    init(from decoder: Decoder) throws {
        let all = WalletListDecoding.rows(WalletPackage.self, from: decoder, keys: ["data", "items", "packages"])
        packages = all.filter { $0.priceDZD > 0 && $0.rides > 0 && !$0.id.isEmpty }
        var lo = WalletTopupRules.defaultMin
        var hi = WalletTopupRules.defaultMax
        if let c = try? decoder.container(keyedBy: Keys.self),
           let r = try? c.nestedContainer(keyedBy: RangeKeys.self, forKey: .customAmount) {
            let a = Int(r.bubuNumber(.minDZD).rounded())
            let b = Int(r.bubuNumber(.maxDZD).rounded())
            if a > 0 { lo = a }
            if b >= lo { hi = b }
        }
        minCustomDZD = lo
        maxCustomDZD = hi
    }
}

// MARK: - GET /drivers/wallet/topup-instructions

/// One manual payment method (BaridiMob RIP or Flexy number).
struct WalletMethod: Decodable, Equatable, Identifiable {
    var method: String
    var enabled: Bool
    var rip: String?
    var number: String?
    var holder: String?
    var copyValue: String?
    var requiresProof: Bool

    var id: String { method }

    enum CodingKeys: String, CodingKey {
        case method, enabled, rip, number, holder
        case copyValue = "copy_value", requiresProof = "requires_proof"
    }

    init(method: String, enabled: Bool = true, rip: String? = nil, number: String? = nil, holder: String? = nil,
         copyValue: String? = nil, requiresProof: Bool = true) {
        self.method = method
        self.enabled = enabled
        self.rip = rip
        self.number = number
        self.holder = holder
        self.copyValue = copyValue
        self.requiresProof = requiresProof
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        method = c.bubuString(.method) ?? ""
        enabled = c.bubuBool(.enabled) ?? false
        rip = c.bubuString(.rip)
        number = c.bubuString(.number)
        holder = c.bubuString(.holder)
        copyValue = c.bubuString(.copyValue)
        requiresProof = c.bubuBool(.requiresProof) ?? true
    }

    /// The account to pay (Flexy number or BaridiMob RIP).
    var account: String? {
        let a = (number ?? rip)?.trimmingCharacters(in: .whitespaces)
        return (a ?? "").isEmpty ? nil : a
    }
    /// Exactly what the copy button puts on the clipboard (the server's string).
    var toCopy: String? {
        let v = (copyValue ?? account)?.trimmingCharacters(in: .whitespaces)
        return (v ?? "").isEmpty ? nil : v
    }
}

struct WalletInstructions: Decodable, Equatable {
    var methods: [WalletMethod]
    var steps: [String]
    var minAmountDZD: Int
    var maxAmountDZD: Int

    private enum Keys: String, CodingKey {
        case methods, steps
        case paymentMethods = "payment_methods", minAmount = "min_amount_dzd", maxAmount = "max_amount_dzd"
    }

    init(methods: [WalletMethod] = [], steps: [String] = [], minAmountDZD: Int = WalletTopupRules.defaultMin,
         maxAmountDZD: Int = WalletTopupRules.defaultMax) {
        self.methods = methods
        self.steps = steps
        self.minAmountDZD = minAmountDZD
        self.maxAmountDZD = maxAmountDZD
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: Keys.self)
        let a = (try? c.decode([WalletLossy<WalletMethod>].self, forKey: .methods))
            ?? (try? c.decode([WalletLossy<WalletMethod>].self, forKey: .paymentMethods)) ?? []
        methods = a.compactMap { $0.value }
        steps = (try? c.decodeIfPresent([String].self, forKey: .steps)) ?? []
        let lo = Int(c.bubuNumber(.minAmount).rounded())
        let hi = Int(c.bubuNumber(.maxAmount).rounded())
        minAmountDZD = lo > 0 ? lo : WalletTopupRules.defaultMin
        maxAmountDZD = hi >= minAmountDZD ? hi : WalletTopupRules.defaultMax
    }

    /// Only the manual methods of this flow, and only the configured ones.
    var usable: [WalletMethod] {
        methods.filter { $0.enabled && ($0.method == "flexy" || $0.method == "baridimob") }
    }
}

/// The server's step keys (`wallet.step.*`) mapped to local localization keys; free text is shown as it is.
enum WalletSteps {
    static let known: [String: String] = [
        "wallet.step.pay_outside_app": "dp.wstep.pay_outside_app",
        "wallet.step.note_your_name": "dp.wstep.note_your_name",
        "wallet.step.photo_of_receipt": "dp.wstep.photo_of_receipt",
        "wallet.step.upload_with_receipt_number": "dp.wstep.upload_with_receipt_number",
        "wallet.step.wait_for_review": "dp.wstep.wait_for_review",
    ]
    static var localKeys: [String] { known.values.sorted() }

    enum Resolved: Equatable { case key(String), text(String), skip }

    static func resolve(_ step: String) -> Resolved {
        let s = step.trimmingCharacters(in: .whitespaces)
        if s.isEmpty { return .skip }
        if let local = known[s] { return .key(local) }
        if s.hasPrefix("wallet.step.") { return .skip }   // an unknown key must never be shown raw
        return .text(s)
    }

    /// The four local steps used when the server sends none.
    static let fallbackKeys = ["dp.step_1", "dp.step_2", "dp.step_3", "dp.step_4"]
}

// MARK: - Top-up requests

/// A top-up request: status pending | approved | rejected | needs_info (others are shown as a generic status).
struct WalletTopup: Decodable, Equatable, Identifiable {
    var id: String
    var method: String
    var amountDZD: Double
    var packageId: String?
    var reference: String?
    var status: String
    var needsInfoQuestion: String?
    var rejectionReason: String?
    var hasProof: Bool
    var createdAt: String?

    enum CodingKeys: String, CodingKey {
        case id, method, reference, status
        case amountDZD = "amount_dzd", packageId = "package_id", needsInfoQuestion = "needs_info_question"
        case rejectionReason = "rejection_reason", hasProof = "has_proof", createdAt = "created_at"
    }

    init(id: String = "", method: String = "", amountDZD: Double = 0, status: String = "pending", createdAt: String? = nil) {
        self.id = id
        self.method = method
        self.amountDZD = amountDZD
        self.packageId = nil
        self.reference = nil
        self.status = status
        self.needsInfoQuestion = nil
        self.rejectionReason = nil
        self.hasProof = false
        self.createdAt = createdAt
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.bubuString(.id) ?? ""
        method = c.bubuString(.method) ?? ""
        amountDZD = c.bubuNumber(.amountDZD)
        packageId = c.bubuString(.packageId)
        reference = c.bubuString(.reference)
        status = c.bubuString(.status) ?? "pending"
        needsInfoQuestion = c.bubuString(.needsInfoQuestion)
        rejectionReason = c.bubuString(.rejectionReason)
        hasProof = c.bubuBool(.hasProof) ?? false
        createdAt = c.bubuString(.createdAt)
    }

    var statusKey: String {
        switch status {
        case "approved": return "dp.st_approved"
        case "rejected": return "dp.st_rejected"
        case "needs_info": return "dp.st_needs_info"
        case "pending": return "dp.st_pending"
        default: return "dp.st_other"
        }
    }
}

/// Page of top-ups (`{data:[...]}` or a bare array).
struct WalletTopupList: Decodable, Equatable {
    var topups: [WalletTopup]
    init(topups: [WalletTopup] = []) { self.topups = topups }
    init(from decoder: Decoder) throws {
        topups = WalletListDecoding.rows(WalletTopup.self, from: decoder, keys: ["data", "items", "topups"])
    }
}

// MARK: - Top-up form rules

/// The server has the final say; these only stop an obviously empty or unreadable submit.
/// A custom amount is whole dinars between the server's min and max (default 100 to 100 000).
enum WalletTopupRules {
    static let defaultMin = 100
    static let defaultMax = 100_000

    static func customAmount(_ text: String, min: Int = defaultMin, max: Int = defaultMax) -> Int? {
        let digits = CommissionValidation.normalizeDigits(text).filter { $0 >= "0" && $0 <= "9" }
        guard !digits.isEmpty, digits.count <= 7, let v = Int(digits) else { return nil }
        return v >= min && v <= max ? v : nil
    }

    /// The amount to send: the chosen package's price, else the valid custom amount, else nil.
    static func amount(package: WalletPackage?, custom: String, min: Int = defaultMin, max: Int = defaultMax) -> Int? {
        if let p = package { return p.amountDZD }
        return customAmount(custom, min: min, max: max)
    }

    static func canSubmit(amount: Int?, method: String?, hasProof: Bool, reference: String) -> Bool {
        guard amount != nil, method != nil, hasProof else { return false }
        if case .ok = CommissionValidation.reference(reference) { return true }
        return false
    }
}

// MARK: - Top-up failures

/// `details.reason` values of POST /drivers/wallet/topups (CONTRACTS_V2 section 8) mapped to a localization key.
/// Shared reasons reuse the commission messages; wallet-only reasons have their own `dp.err.*` strings.
enum WalletTopupFailure {
    static func messageKey(status: Int, code: String?, reason: String?) -> String {
        switch (reason ?? "").lowercased() {
        case "bad_method": return "dp.err.bad_method"
        case "method_unavailable": return "dp.err.method_unavailable"
        case "bad_package": return "dp.err.bad_package"
        case "amount_mismatch": return "dp.err.amount_mismatch"
        case "bad_amount": return "dp.err.bad_amount"
        case "too_many_pending": return "dp.err.too_many_pending"
        default:
            return CommissionFailure.map(status: status, code: code, reason: reason).messageKey
        }
    }

    /// Localization keys that may be returned by `messageKey` (checked against the catalog by the Linux tests).
    static var ownKeys: [String] {
        ["dp.err.bad_method", "dp.err.method_unavailable", "dp.err.bad_package", "dp.err.amount_mismatch", "dp.err.bad_amount",
         "dp.err.too_many_pending"]
    }
}

// MARK: - Blocked state (403 COMMISSION_OVERDUE, details.reason "wallet_low")

struct WalletBlock: Equatable {
    var reason: String
    var balanceDZD: Double
    var ridesLeft: Int

    /// True for the 403 the server sends when the balance is too low to go online, counter-offer or accept.
    static func isWalletBlock(code: String?, status: Int) -> Bool {
        status == 403 && (code ?? "") == "COMMISSION_OVERDUE"
    }

    /// Decodes a raw error body `{"code":"COMMISSION_OVERDUE","details":{"reason":"wallet_low","balance_dzd":0,"rides_left":0}}`.
    static func decode(body: Data) -> WalletBlock? {
        struct Body: Decodable {
            var code: String?
            var details: Details?
            struct Details: Decodable {
                var reason: String?
                var balanceDZD: Double?
                var ridesLeft: Int?
                enum CodingKeys: String, CodingKey { case reason, balanceDZD = "balance_dzd", ridesLeft = "rides_left" }
                init(from decoder: Decoder) throws {
                    let c = try decoder.container(keyedBy: CodingKeys.self)
                    reason = c.bubuString(.reason)
                    balanceDZD = c.bubuNumber(.balanceDZD)
                    ridesLeft = Int(c.bubuNumber(.ridesLeft))
                }
            }
        }
        guard let b = try? JSONDecoder().decode(Body.self, from: body), b.code == "COMMISSION_OVERDUE" else { return nil }
        return WalletBlock(reason: b.details?.reason ?? "wallet_low", balanceDZD: b.details?.balanceDZD ?? 0,
                           ridesLeft: b.details?.ridesLeft ?? 0)
    }
}

// MARK: - Rides left

/// "N rides left": the plural category of the app language picks the localization key (`dp.rides_left.one` ...).
/// ar has six categories, fr has one / other (0 and 1 are "one"), en has one / other.
enum WalletRides {
    static func category(_ n: Int, lang: String) -> String {
        let count = max(n, 0)
        switch lang.lowercased().prefix(2) {
        case "ar":
            if count == 0 { return "zero" }
            if count == 1 { return "one" }
            if count == 2 { return "two" }
            let r = count % 100
            if r >= 3 && r <= 10 { return "few" }
            if r >= 11 && r <= 99 { return "many" }
            return "other"
        case "fr":
            return count <= 1 ? "one" : "other"
        default:
            return count == 1 ? "one" : "other"
        }
    }

    /// `base` = "dp.rides_left" (balance card) or "dp.rides_n" (package line).
    static func key(_ base: String, n: Int, lang: String) -> String { base + "." + category(n, lang: lang) }

    static let categories = ["zero", "one", "two", "few", "many", "other"]
    static var allKeys: [String] {
        ["dp.rides_left", "dp.rides_n"].flatMap { base in categories.map { base + "." + $0 } }
    }
}

// MARK: - Counter suggestions (request detail)

/// Suggested counter prices from the proposed price only: +5 %, +10 %, +15 %, each rounded to the nearest 5 DA,
/// capped at `maxDZD` (3x the proposal in the app), distinct, strictly above the proposal.
enum CounterSuggestions {
    static let percents = [5, 10, 15]
    static let maxMultiple = 3.0

    static func of(proposed: Double, maxDZD: Double = Double.greatestFiniteMagnitude) -> [Double] {
        if proposed <= 0 { return [] }
        var out: [Double] = []
        for p in percents {
            var v = (proposed * Double(100 + p) / 100.0 / 5.0).rounded() * 5.0
            if v > maxDZD { v = maxDZD }
            if v > proposed && !out.contains(v) { out.append(v) }
        }
        return out
    }

    /// Whole-dinar helper used by the request detail: cap = 3x the proposal.
    static func forFare(_ proposedDZD: Int) -> [Int] {
        of(proposed: Double(proposedDZD), maxDZD: Double(proposedDZD) * maxMultiple).map { Int($0) }
    }
}
