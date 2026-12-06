import Foundation

/// Server role values (`backend/openapi.yaml` User.role): rider / driver / admin.
/// The old local `.passenger` case is gone — the server calls riders `rider`.
enum UserRole: String, Codable, CaseIterable {
    case rider, driver, admin
}

enum Language: String, Codable, CaseIterable, Identifiable {
    case arabic = "ar", french = "fr", english = "en"
    var id: String { rawValue }
    var displayName: String {
        switch self { case .arabic: return "العربية"; case .french: return "Français"; case .english: return "English" }
    }
    var localeIdentifier: String {
        switch self { case .arabic: return "ar_DZ"; case .french: return "fr_DZ"; case .english: return "en_DZ" }
    }
    var isRTL: Bool { self == .arabic }
}

/// The server User object (`GET /users/me`, AuthTokens.user). Decodes the
/// server's snake_case JSON via CodingKeys — `full_name`, `average_rating`,
/// `avatar_url`, `notifications_enabled`, `created_at` — and tolerates
/// missing optional fields so a live response always decodes.
struct User: Identifiable, Codable, Equatable {
    var id: UUID
    var fullName: String
    var phone: String        // E.164, e.g. +213555123456
    /// Optional email from the signup form. The server does not store
    /// `email` yet (no users.email column) — it decodes when present and
    /// is sent on register / PATCH /users/me, ignored server-side until
    /// the backend adds it. Never a required field.
    var email: String? = nil
    var role: UserRole
    var status: String = "active"
    var language: Language
    var avatarURL: URL?
    var rating: Double       // server: average_rating
    var ratingsCount: Int = 0
    var notificationsEnabled: Bool = true
    var createdAt: Date
    /// Self-declared, optional, SENSITIVE (women-driver option only). Present ONLY on the caller's own
    /// profile / auth responses — never on a nested rider/driver object shown to others. nil = unanswered.
    var gender: Gender? = nil
    /// Latest accepted privacy-policy version (own profile only, `privacy_consent.version`). nil = none.
    var privacyConsentVersion: String? = nil

    enum CodingKeys: String, CodingKey {
        case id, phone, role, status, language, gender
        case fullName = "full_name"
        case email
        case avatarURL = "avatar_url"
        case rating = "average_rating"
        case ratingsCount = "ratings_count"
        case notificationsEnabled = "notifications_enabled"
        case createdAt = "created_at"
        case privacyConsent = "privacy_consent"
    }
    private struct PrivacyConsentBlock: Decodable { var version: String? }

    static let demoPassenger = User(
        id: UUID(), fullName: "Samira", phone: "+213555123456",
        role: .rider, language: .arabic, avatarURL: nil, rating: 4.8, createdAt: Date())
    static let demoDriver = User(
        id: UUID(), fullName: "Ahmed B.", phone: "+213555987654",
        role: .driver, language: .french, avatarURL: nil, rating: 4.9, createdAt: Date())
}

/// Server DriverApprovalStatus: pending_documents / under_review / approved /
/// rejected / suspended (spec `DriverApprovalStatus`).
enum DriverApprovalStatus: String, Codable {
    case pendingDocuments = "pending_documents"
    case underReview = "under_review"
    case approved, rejected, suspended
    var labelKey: String { "driver.approval.\(rawValue)" }
}

/// Server DriverProfile (`GET /drivers/me`). `vehicle` is the active vehicle;
/// `totalTrips` / `totalEarningsDZD` are local display fields (earnings come
/// from `GET /drivers/earnings`).
struct Driver: Identifiable, Codable, Equatable {
    var id: UUID
    var user: User
    /// Optional: a driver may have no vehicle registered yet (never fall
    /// back to demo data — the UI shows "no vehicle" instead).
    var vehicle: Vehicle?
    var isOnline: Bool
    var approvalStatus: DriverApprovalStatus
    var rejectionReason: String?
    var documents: [DriverDocument]
    var totalTrips: Int
    var totalEarningsDZD: Int
    /// Women-driver option (driver's own profile only). Self-declared gender; `genderVerified` is set by
    /// staff after document review; `womenDriverEligible` is the server's truth (staff-verified woman).
    var gender: Gender? = nil
    var genderVerified: Bool = false
    var womenDriverEligible: Bool = false

    enum CodingKeys: String, CodingKey {
        case id, user, vehicle, gender
        case isOnline = "is_online"
        case approvalStatus = "approval_status"
        case rejectionReason = "rejection_reason"
        case totalTrips = "total_trips"
        case genderVerified = "gender_verified"
        case womenDriverEligible = "women_driver_eligible"
    }

    static let demo = Driver(
        id: UUID(), user: .demoDriver,
        vehicle: .demo, isOnline: true, approvalStatus: .approved,
        documents: [], totalTrips: 312, totalEarningsDZD: 486_500)
}

/// Server Document (`/drivers/documents`). `type` values are the spec's
/// DocumentType: driving_licence, vehicle_registration, insurance,
/// national_id, profile_photo. `verified` is derived from the review status.
struct DriverDocument: Identifiable, Codable, Equatable {
    enum Kind: String, Codable, CaseIterable {
        case drivingLicence = "driving_licence"
        case vehicleRegistration = "vehicle_registration"
        case insurance
        case nationalId = "national_id"
        case profilePhoto = "profile_photo"
    }
    enum Status: String, Codable { case pending, approved, rejected }
    var id: UUID
    var kind: Kind
    var fileURL: URL?
    var status: Status
    var rejectionReason: String?
    var uploadedAt: Date?

    var verified: Bool { status == .approved }

    enum CodingKeys: String, CodingKey {
        case id
        case kind = "type"
        case fileURL = "file_url"
        case status
        case rejectionReason = "rejection_reason"
        case uploadedAt = "uploaded_at"
    }
}

// MARK: - Lenient server decoding
//
// `init(from:)` lives in extensions (not in the struct bodies) so the
// memberwise initializers used by demo data and view models are kept.
// Every field is decoded with `decodeIfPresent` + a default, so a live
// server response decodes even when an optional field is absent.
extension User {
    /// Hand-written because `privacy_consent` is a read-only server block (no stored property to synthesize from).
    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(fullName, forKey: .fullName)
        try c.encode(phone, forKey: .phone)
        try c.encodeIfPresent(email, forKey: .email)
        try c.encode(role, forKey: .role)
        try c.encode(status, forKey: .status)
        try c.encode(language, forKey: .language)
        try c.encodeIfPresent(avatarURL, forKey: .avatarURL)
        try c.encode(rating, forKey: .rating)
        try c.encode(ratingsCount, forKey: .ratingsCount)
        try c.encode(notificationsEnabled, forKey: .notificationsEnabled)
        try c.encode(createdAt, forKey: .createdAt)
        try c.encodeIfPresent(gender, forKey: .gender)
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        fullName = try c.decodeIfPresent(String.self, forKey: .fullName) ?? ""
        phone = try c.decodeIfPresent(String.self, forKey: .phone) ?? ""
        email = try c.decodeIfPresent(String.self, forKey: .email)
        role = try c.decodeIfPresent(UserRole.self, forKey: .role) ?? .rider
        status = try c.decodeIfPresent(String.self, forKey: .status) ?? "active"
        language = try c.decodeIfPresent(Language.self, forKey: .language) ?? .arabic
        avatarURL = try c.decodeIfPresent(URL.self, forKey: .avatarURL)
        rating = try c.decodeIfPresent(Double.self, forKey: .rating) ?? 0
        ratingsCount = try c.decodeIfPresent(Int.self, forKey: .ratingsCount) ?? 0
        notificationsEnabled = try c.decodeIfPresent(Bool.self, forKey: .notificationsEnabled) ?? true
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt) ?? Date()
        // Gender decodes only on the caller's own profile; an unknown/absent value stays nil (never guessed).
        gender = try? c.decodeIfPresent(Gender.self, forKey: .gender)
        privacyConsentVersion = (try? c.decodeIfPresent(PrivacyConsentBlock.self, forKey: .privacyConsent))??.version
    }
}

extension Driver {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        user = try c.decode(User.self, forKey: .user)
        vehicle = try c.decodeIfPresent(Vehicle.self, forKey: .vehicle)
        isOnline = try c.decodeIfPresent(Bool.self, forKey: .isOnline) ?? false
        approvalStatus = try c.decodeIfPresent(DriverApprovalStatus.self, forKey: .approvalStatus) ?? .pendingDocuments
        rejectionReason = try c.decodeIfPresent(String.self, forKey: .rejectionReason)
        documents = []
        totalTrips = try c.decodeIfPresent(Int.self, forKey: .totalTrips) ?? 0
        totalEarningsDZD = 0
        gender = try? c.decodeIfPresent(Gender.self, forKey: .gender)
        genderVerified = (try? c.decodeIfPresent(Bool.self, forKey: .genderVerified)) ?? false
        womenDriverEligible = (try? c.decodeIfPresent(Bool.self, forKey: .womenDriverEligible)) ?? false
    }
}

extension DriverDocument {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        kind = try c.decode(Kind.self, forKey: .kind)
        fileURL = try c.decodeIfPresent(URL.self, forKey: .fileURL)
        status = try c.decodeIfPresent(Status.self, forKey: .status) ?? .pending
        rejectionReason = try c.decodeIfPresent(String.self, forKey: .rejectionReason)
        uploadedAt = try c.decodeIfPresent(Date.self, forKey: .uploadedAt)
    }
}
