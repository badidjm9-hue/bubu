import Foundation

// BUBU backend v3 (2026-12-05) — capabilities, women-driver gender, privacy consent, offline outbox rules.
// PURE Foundation only (no SwiftUI/UIKit/CryptoKit/SwiftData) so ios/LinuxTests can compile + run it.
// Contract: design/CONTRACTS_V2.md §7 and backend/openapi.yaml (/config/capabilities, /legal/privacy,
// /users/me/consents, prefer_female_driver, gender). Decoded leniently; a missing field never fails a screen.

// MARK: - Capabilities (GET /config/capabilities)
//
// Response: {version, privacy_policy_version, features:{name: bool|string|number}}.
// Rule (same as Android `Capabilities`): a feature is AVAILABLE unless it is present AND falsey.
// So an old server, an endpoint that is down, or an unknown flag hides nothing.

enum CapabilityValue: Decodable, Equatable {
    case bool(Bool), string(String), number(Double), null

    /// "false", "none", "off", "", 0, false, null are falsey; any other value (e.g. "request_only",
    /// "rule_based", true, 1) is truthy — the server advertises a real but limited feature as a string.
    var isTruthy: Bool {
        switch self {
        case .bool(let b): return b
        case .number(let n): return n != 0
        case .null: return false
        case .string(let s):
            let v = s.lowercased()
            return !v.isEmpty && v != "false" && v != "none" && v != "off" && v != "0"
        }
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null; return }
        if let b = try? c.decode(Bool.self) { self = .bool(b); return }
        if let n = try? c.decode(Double.self) { self = .number(n); return }
        if let s = try? c.decode(String.self) { self = .string(s); return }
        self = .null
    }
}

/// Feature flag keys the apps gate on (names from backend/openapi.yaml `getCapabilities`).
enum CapabilityKey: String {
    case bubuAssistant = "bubu_assistant"
    case bubuAI = "bubu_ai"            // older server name for the assistant card
    case offlineSmsIntake = "offline_sms_intake"
    case sosSmsToContacts = "sos_sms_to_contacts"
    case meshSync = "mesh_sync"
    case foodOrdering = "food_ordering"
    case womenDriverOption = "women_driver_option"
    case driverWithdrawals = "driver_withdrawals"
    case goodsEstimate = "goods_estimate"
    case digitalPaymentsProvider = "digital_payments_provider"
    case digitalPaymentsManual = "digital_payments_manual"
    case scheduledRides = "scheduled_rides"   // AI_CONTRACT_V1 section 1
    case routines = "routines"
    case nightDispatch = "night_dispatch"
}

struct AppCapabilities: Decodable, Equatable {
    var version: Int
    var privacyPolicyVersion: String?
    var features: [String: CapabilityValue]

    /// Default used before the real flags load / when the endpoint is unreachable: nothing hidden.
    static let allAvailable = AppCapabilities(version: 0, privacyPolicyVersion: nil, features: [:])

    enum CodingKeys: String, CodingKey {
        case version, features
        case privacyPolicyVersion = "privacy_policy_version"
    }

    init(version: Int = 0, privacyPolicyVersion: String? = nil, features: [String: CapabilityValue] = [:]) {
        self.version = version
        self.privacyPolicyVersion = privacyPolicyVersion
        self.features = features
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        version = (try? c.decodeIfPresent(Int.self, forKey: .version)) ?? 0
        privacyPolicyVersion = try? c.decodeIfPresent(String.self, forKey: .privacyPolicyVersion)
        features = (try? c.decodeIfPresent([String: CapabilityValue].self, forKey: .features)) ?? [:]
    }

    /// Available unless the flag is present AND falsey.
    func isAvailable(_ key: CapabilityKey) -> Bool {
        guard let v = features[key.rawValue] else { return true }
        return v.isTruthy
    }

    /// The assistant card is hidden only if either name is present and false.
    var assistantAvailable: Bool { isAvailable(.bubuAssistant) && isAvailable(.bubuAI) }
    var womenOptionAvailable: Bool { LaunchConfig.womenDriver && isAvailable(.womenDriverOption) }
    var smsIntakeAvailable: Bool { LaunchConfig.offline && isAvailable(.offlineSmsIntake) }
    var meshAvailable: Bool { LaunchConfig.offline && isAvailable(.meshSync) }
    /// Goods delivery and parcels (passenger booking + driver delivery jobs).
    var deliveryAvailable: Bool { LaunchConfig.delivery }
    /// Restaurant ordering is not part of the first release: its entries are removed whatever the server says.
    static let foodAtLaunch = LaunchConfig.foodOrdering
    var foodAvailable: Bool { Self.foodAtLaunch && isAvailable(.foodOrdering) }
    var withdrawalsAvailable: Bool { isAvailable(.driverWithdrawals) }
    var goodsEstimateAvailable: Bool { isAvailable(.goodsEstimate) }
    var testerMode: Bool { features["tester_mode"]?.isTruthy ?? false }
}

// MARK: - Launch scope

/// Launch switches that no server flag can turn back on (twin of Android `LaunchConfig` in PassengerFeatures.kt).
/// First release = rides only (car or motorcycle) + BUBU AI. Delivery, parcels, restaurants, offline (SMS / Bluetooth mesh)
/// and the women-driver option are removed from the passenger and driver UI, never greyed out.
enum LaunchConfig {
    static let foodOrdering = false
    static let delivery = true // courier delivery (parcels) is back on at the owner's request
    static let offline = false
    static let womenDriver = false
}

// MARK: - Gender (women-driver option; self-declared, optional, sensitive)

enum Gender: String, Codable, CaseIterable, Identifiable {
    case female, male, unspecified
    var id: String { rawValue }
    /// Localised label key (gender.female / gender.male / gender.unspecified).
    var labelKey: String { "gender.\(rawValue)" }
}

/// Women-driver eligibility rules shared by both apps (pure, unit-tested).
enum WomenDriver {
    /// The passenger-side toggle is shown ONLY for a female profile and when the capability is on.
    static func showPreferenceToggle(gender: Gender?, capabilityOn: Bool) -> Bool {
        gender == .female && capabilityOn
    }
    /// `prefer_female_driver` goes in the request body only when the toggle is on AND the profile is female.
    static func sendPreferFemale(toggleOn: Bool, gender: Gender?) -> Bool {
        toggleOn && gender == .female
    }
    /// Server codes that mean "women-driver option not allowed / refused" (draft name also accepted).
    static let refusedCodes: Set<String> = ["WOMEN_DRIVER_NOT_ALLOWED", "FEMALE_PREFERENCE_NOT_ALLOWED",
                                            "WOMEN_ONLY_REQUEST"]
    static func isRefusal(code: String?) -> Bool {
        guard let code else { return false }
        return refusedCodes.contains(code)
    }
}

// MARK: - Privacy consent (GET /legal/privacy, GET/POST /users/me/consents)

struct LegalPrivacyDoc: Decodable, Equatable {
    var lang: String?
    var title: String?
    var version: String?
    var updatedAt: String?
    var status: String?
    var body: String?
    var htmlURL: String?

    enum CodingKeys: String, CodingKey {
        case lang, title, version, status, body
        case updatedAt = "updated_at"
        case htmlURL = "html_url"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        lang = try? c.decodeIfPresent(String.self, forKey: .lang)
        title = try? c.decodeIfPresent(String.self, forKey: .title)
        version = try? c.decodeIfPresent(String.self, forKey: .version)
        updatedAt = try? c.decodeIfPresent(String.self, forKey: .updatedAt)
        status = try? c.decodeIfPresent(String.self, forKey: .status)
        body = try? c.decodeIfPresent(String.self, forKey: .body)
        htmlURL = try? c.decodeIfPresent(String.self, forKey: .htmlURL)
    }
    /// The policy is still a draft (needs legal review); the UI says so honestly.
    var isDraft: Bool { (status ?? "").lowercased() == "draft" }
}

struct ConsentStatusResponse: Decodable {
    var currentVersion: String?
    enum CodingKeys: String, CodingKey { case currentVersion = "current_version" }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        currentVersion = try? c.decodeIfPresent(String.self, forKey: .currentVersion)
    }
}

/// When to show the consent screen (pure rule, unit-tested).
enum ConsentPolicy {
    /// Needs (re-)consent when there is a current version and it is not the one stored locally.
    static func needsConsent(acceptedVersion: String?, currentVersion: String?) -> Bool {
        guard let current = currentVersion, !current.isEmpty else { return false }
        return acceptedVersion != current
    }
}

// MARK: - Offline outbox rules (passenger; same policy as Android `OutboxRules`)

enum OutboxKind: String { case ride, parcel, goods }

enum OutboxRules {
    /// A ride older than 10 min is never replayed (a driver must not be sent to a passenger who left).
    static let rideMaxAgeSeconds = 600
    /// A parcel / goods order may be replayed for up to 60 min.
    static let deliveryMaxAgeSeconds = 3600

    static func maxAgeSeconds(_ kind: OutboxKind) -> Int {
        kind == .ride ? rideMaxAgeSeconds : deliveryMaxAgeSeconds
    }
    static func isStale(_ kind: OutboxKind, ageSeconds: Int) -> Bool {
        ageSeconds > maxAgeSeconds(kind)
    }
    /// Replay a queued create only on a transport error (nil) or 5xx; a 4xx answer is final — drop it.
    static func shouldReplay(httpStatus: Int?) -> Bool {
        guard let s = httpStatus else { return true }
        return s >= 500
    }
    /// `client_event_id` must be 8-64 chars (backend bound). A plain UUID hex (32 chars) satisfies it.
    static func newClientEventId() -> String { UUID().uuidString }
    static func isValid(clientEventId id: String) -> Bool { (8...64).contains(id.count) }
}
