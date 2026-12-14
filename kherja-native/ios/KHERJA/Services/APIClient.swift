import Foundation

/// HTTP client for the BUBU backend — reconciled 2026-11-29 with the REAL
/// server (`backend/openapi.yaml`, 75 paths / 90 operations, implemented in
/// `backend/server/server.js`).
///
/// Base URL: `http://localhost:8080/api/v1` (the local backend) in DEBUG,
/// read from the `KHERJA_API_BASE_URL` Info.plist key. For a RELEASE build
/// the plist value is used ONLY if it is not localhost: a Release build
/// must never silently talk to the dev server, so a localhost plist value
/// (or a missing/invalid one) falls back to the production placeholder
/// `https://api.kherja.dz/api/v1` (Phase 8 fail-closed fix — the old code
/// fell back to localhost unconditionally and the production fallback was
/// dead code behind a `guard` that could never fail). The placeholder host
/// is NOT live yet — set the real BUBU domain in Info.plist and deploy
/// the backend before shipping a Release build (see ios/BUILD.md).
/// Auth: `Authorization: Bearer <token>`. Mutations send an
/// `Idempotency-Key` header. All response models decode the server's
/// snake_case JSON via CodingKeys (see Models/).
///
/// Endpoints used here exist in `openapi.yaml` — no invented paths. The old
/// payment-confirmation replay path never existed in the spec and is gone
/// (see OfflineSyncService); cash is confirmed with
/// `POST /payments/{id}/confirm-cash`.
/// Server error body (flat `{code, message, details, request_id}`).
struct ApiErrorBody: Decodable {
    var code: String?
    var message: String?
    var details: [String: JSONValue]?
}

enum APIError: LocalizedError {
    case offline, unauthorized, server(status: Int), decoding, unknown(String)
    /// Server `code`/`message` surfaced verbatim (e.g. 410 OTP_EXPIRED, 429 RATE_LIMITED).
    case api(code: String, message: String, status: Int, details: [String: JSONValue]? = nil)
    case otpExpired
    /// HTTP 429 (`RATE_LIMITED`): the server's `details.retry_after_seconds`
    /// is carried so the UI can disable sending until that many seconds
    /// have elapsed (Phase 5: BUBU 20/min). `nil` when the server sent no
    /// retry time — callers fall back to 60 s.
    case rateLimited(message: String, retryAfterSeconds: Int? = nil)
    var errorDescription: String? {
        switch self {
        case .offline: return L("error.offline")
        case .unauthorized: return L("error.unauthorized")
        case .server(let s): return "Server error (\(s))"
        case .decoding: return L("error.decoding")
        case .unknown(let m): return m
        case .api(_, let message, _, _): return message
        case .otpExpired: return L("auth.otp.expired")
        case .rateLimited(let message, _): return message
        }
    }
    var code: String? {
        if case .api(let code, _, _, _) = self { return code }
        if case .otpExpired = self { return "OTP_EXPIRED" }
        if case .rateLimited = self { return "RATE_LIMITED" }
        return nil
    }
}

struct EmptyResponse: Codable {}

final class APIClient {
    static let shared = APIClient()
    private let session = URLSession.shared

    /// Production placeholder host (unregistered — NOT live yet). Kept as a
    /// single constant so the Release fallback in `baseURL` below and the
    /// doc comment above cannot drift apart.
    static let productionBaseURL = URL(string: "https://api.kherja.dz/api/v1")!
    /// The server emits `Date.toISOString()` (fractional-second ISO 8601,
    /// e.g. `2026-11-29T17:00:00.000Z`); plain `.iso8601` drops the fraction
    /// and fails, so both variants are tried.
    private let decoder: JSONDecoder = {
        let d = JSONDecoder()
        d.dateDecodingStrategy = .custom { decoder in
            let c = try decoder.singleValueContainer()
            let s = try c.decode(String.self)
            let plain = ISO8601DateFormatter()
            if let date = plain.date(from: s) { return date }
            let fractional = ISO8601DateFormatter()
            fractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            if let date = fractional.date(from: s) { return date }
            throw DecodingError.dataCorruptedError(in: c, debugDescription: "Bad date: \(s)")
        }
        return d
    }()
    private let encoder: JSONEncoder = {
        let e = JSONEncoder(); e.dateEncodingStrategy = .iso8601; return e
    }()

    /// Local backend in DEBUG; production placeholder in RELEASE.
    /// The Info.plist value is the source of truth, except a RELEASE build
    /// never uses a localhost URL: that is always a misconfiguration
    /// (the shipped Info.plist still carries the DEBUG localhost value),
    /// so it falls back to the production placeholder instead.
    /// NOTE: `https://api.kherja.dz/api/v1` is an unregistered placeholder,
    /// not a live host — set the real BUBU domain in Info.plist and deploy
    /// the backend before shipping a Release build (see ios/BUILD.md).
    var baseURL: URL {
        if let raw = Bundle.main.object(forInfoDictionaryKey: "KHERJA_API_BASE_URL") as? String,
           let url = URL(string: raw), url.host != nil {
            #if DEBUG
            return url
            #else
            if url.host == "localhost" || url.host == "127.0.0.1" {
                return Self.productionBaseURL
            }
            return url
            #endif
        }
        #if DEBUG
        return URL(string: "http://localhost:8080/api/v1")!
        #else
        return Self.productionBaseURL
        #endif
    }

    /// Tokens are stored in the Keychain (Phase 2), never in UserDefaults.
    var authToken: String? {
        get { KeychainStore.get("kherja.authToken") }
        set { KeychainStore.set(newValue, for: "kherja.authToken") }
    }
    var refreshToken: String? {
        get { KeychainStore.get("kherja.refreshToken") }
        set { KeychainStore.set(newValue, for: "kherja.refreshToken") }
    }

    // MARK: - Generic request

    /// `allowOffline` skips the reachability guard. It is used ONLY for the
    /// BUBU Offline SMS intake (`POST /offline-requests`), which is a
    /// no-auth endpoint the app must be able to attempt while the monitor
    /// reports offline; the server simulates SMS receipt. Everything else
    /// throws `.offline` when there is no connectivity.
    func request<T: Decodable>(_ path: String, method: String = "GET",
                               query: [String: String] = [:],
                               body: (any Encodable)? = nil,
                               idempotencyKey: String? = nil,
                               allowOffline: Bool = false) async throws -> T {
        try await perform(path, method: method, query: query, body: body,
                          idempotencyKey: idempotencyKey, allowOffline: allowOffline,
                          allowRefreshRetry: true)
    }

    /// Single attempt (no refresh retry). `isRefreshCall` marks the refresh
    /// endpoint itself so a 401 there never recurses.
    private func perform<T: Decodable>(_ path: String, method: String = "GET",
                                       query: [String: String] = [:],
                                       body: (any Encodable)? = nil,
                                       idempotencyKey: String? = nil,
                                       allowOffline: Bool = false,
                                       allowRefreshRetry: Bool,
                                       isRefreshCall: Bool = false) async throws -> T {
        if !allowOffline {
            let online = await MainActor.run { NetworkMonitor.shared.isOnline }
            guard online else { throw APIError.offline }
        }
        guard let url = URLComponents(url: baseURL.appendingPathComponent(path),
                                      resolvingAgainstBaseURL: false)?
                .applying(query: query).url else { throw APIError.decoding }
        var req = URLRequest(url: url)
        req.httpMethod = method
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.setValue(AppVersion.userAgent, forHTTPHeaderField: "User-Agent")
        // Contract §5: which app sent this (informational; authorization stays role-based on the server).
        req.setValue(AppFlavor.current.headerValue, forHTTPHeaderField: "X-Bubu-App")
        if let token = authToken { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        if let key = idempotencyKey { req.setValue(key, forHTTPHeaderField: "Idempotency-Key") }
        if let body { req.httpBody = try encoder.encode(AnyEncodable(body)) }
        let (data, response) = try await session.data(for: req)
        guard let http = response as? HTTPURLResponse else { throw APIError.unknown("No HTTP response") }
        switch http.statusCode {
        case 200..<300:
            if T.self == EmptyResponse.self, let empty = EmptyResponse() as? T { return empty }
            if T.self == EmptyResponse.self { throw APIError.decoding }
            if data.isEmpty { throw APIError.decoding }
            return try decoder.decode(T.self, from: data)
        case 401:
            // (I1) Refresh once and retry the original call — sessions no
            // longer die every 15 minutes. The refresh call itself never retries.
            if allowRefreshRetry, !isRefreshCall, refreshToken != nil {
                do {
                    let refreshed = try await refreshAccessToken()
                    authToken = refreshed.accessToken
                    refreshToken = refreshed.refreshToken
                    return try await perform(path, method: method, query: query, body: body,
                                             idempotencyKey: idempotencyKey, allowOffline: allowOffline,
                                             allowRefreshRetry: false)
                } catch APIError.unauthorized {
                    // The server rejected the refresh token: the session is over.
                    throw APIError.unauthorized
                } catch {
                    // Offline, timeout or a server that is waking up (5xx): keep the session and surface the real error.
                    throw error
                }
            }
            throw APIError.unauthorized
        default:
            throw Self.apiError(status: http.statusCode, data: data)
        }
    }

    /// Decodes the server's flat `{code, message}` error body; maps the
    /// known codes (410 OTP_EXPIRED, 429 RATE_LIMITED) to dedicated cases.
    static func apiError(status: Int, data: Data) -> APIError {
        if let body = try? JSONDecoder().decode(ApiErrorBody.self, from: data),
           let code = body.code ?? body.message {
            let message = body.message ?? code
            if status == 410 || code == "OTP_EXPIRED" { return .otpExpired }
            // BUBU AI: a daily cap is a 429 too, but it is not a "wait N seconds" case (AI_CONTRACT_V1 section 3).
            if code == "AI_DAILY_CAP" { return .api(code: code, message: message, status: status, details: body.details) }
            if status == 429 || code == "RATE_LIMITED" {
                // `details.retry_after_seconds` (BUBU: seconds until the
                // 20/min window frees a slot). Int or Double in the body.
                var retryAfter: Int?
                // Commission V2 sends `retry_after_sec`; the older endpoints `retry_after_seconds`.
                if let value = body.details?["retry_after_seconds"] ?? body.details?["retry_after_sec"] {
                    switch value {
                    case .int(let n): retryAfter = n
                    case .double(let d): retryAfter = Int(d)
                    default: break
                    }
                }
                return .rateLimited(message: message, retryAfterSeconds: retryAfter)
            }
            return .api(code: code, message: message, status: status, details: body.details)
        }
        return .server(status: status)
    }

    // MARK: - Auth (`/auth/...`)

    func requestOTP(phone: String, purpose: String = "login") async throws -> OtpSentResponse {
        try await request("auth/phone/send-otp", method: "POST",
                          body: ["phone": phone, "purpose": purpose])
    }
    func verifyOTP(phone: String, code: String, role: UserRole? = nil,
                   fullName: String? = nil, email: String? = nil,
                   language: Language? = nil) async throws -> AuthResponse {
        var body: [String: String] = ["phone": phone, "otp": code]
        if let role { body["role"] = role.rawValue }
        if let fullName { body["full_name"] = fullName }
        // Optional email (signup form): omitted when blank — never sent as "".
        // NOTE: the server does not store `email` yet (no users.email
        // column); it is ignored server-side until the backend adds it.
        if let email, !email.trimmingCharacters(in: .whitespaces).isEmpty {
            body["email"] = email.trimmingCharacters(in: .whitespaces)
        }
        if let language { body["language"] = language.rawValue }
        return try await request("auth/phone/verify-otp", method: "POST", body: body)
    }
    func register(phone: String, fullName: String, role: UserRole, language: Language,
                  email: String? = nil) async throws -> AuthResponse {
        var body: [String: String] = ["phone": phone, "full_name": fullName,
                                      "role": role.rawValue, "language": language.rawValue]
        // Optional email (signup form): omitted when blank — never sent as "".
        if let email, !email.trimmingCharacters(in: .whitespaces).isEmpty {
            body["email"] = email.trimmingCharacters(in: .whitespaces)
        }
        return try await request("auth/register", method: "POST", body: body)
    }
    func refreshAccessToken() async throws -> AuthResponse {
        guard let refresh = refreshToken else { throw APIError.unauthorized }
        let response: AuthResponse = try await perform(
            "auth/refresh", method: "POST", body: ["refresh_token": refresh],
            allowRefreshRetry: false, isRefreshCall: true)
        authToken = response.accessToken
        refreshToken = response.refreshToken
        return response
    }
    func logout(allDevices: Bool = false) async throws -> EmptyResponse {
        // Phase 8 (P6): send the refresh token so the server can revoke it.
        // The old body ({all_devices} only) made server logout a no-op for
        // a plain sign-out — the 30-day refresh token stayed valid. The
        // server also revokes via the access token's `rid` claim now, but
        // sending the token is the explicit contract (Android already did).
        var body: [String: AnyEncodableValue] = ["all_devices": .bool(allDevices)]
        if let refresh = refreshToken { body["refresh_token"] = .string(refresh) }
        return try await request("auth/logout", method: "POST", body: body)
    }
    /// Account deletion with OTP re-check (`DELETE /users/me`, body `{otp}`).
    /// The server anonymises the user, revokes tokens and deletes addresses,
    /// devices and OTP codes; anonymised financial records are kept.
    func deleteAccount(otp: String) async throws -> DeleteAccountResponse {
        try await request("users/me", method: "DELETE", body: ["otp": otp],
                          idempotencyKey: UUID().uuidString)
    }

    // MARK: - Users (`/users/me...`)

    func myProfile() async throws -> User { try await request("users/me") }
    func updateProfile(_ user: User) async throws -> User {
        try await request("users/me", method: "PATCH",
                          body: ProfileUpdateRequest(
                            fullName: user.fullName, email: user.email,
                            language: user.language,
                            avatarURL: user.avatarURL?.absoluteString,
                            notificationsEnabled: user.notificationsEnabled))
    }
    func savedAddresses() async throws -> [SavedAddress] {
        let page: SavedAddressListResponse = try await request("users/me/addresses")
        return page.data
    }
    func createSavedAddress(label: SavedAddress.Label, name: String?, addressText: String,
                            latitude: Double?, longitude: Double?) async throws -> SavedAddress {
        try await request("users/me/addresses", method: "POST",
                          body: SavedAddressRequest(label: label, name: name, addressText: addressText,
                                                    latitude: latitude, longitude: longitude),
                          idempotencyKey: UUID().uuidString)
    }
    /// PATCH with only the fields actually supplied — nil fields are omitted,
    /// never sent as "" (they must not wipe the stored value).
    func updateSavedAddress(id: UUID, name: String? = nil, addressText: String? = nil,
                            latitude: Double? = nil, longitude: Double? = nil) async throws -> SavedAddress {
        var body: [String: AnyEncodableValue] = [:]
        if let name { body["name"] = .string(name) }
        if let addressText { body["address_text"] = .string(addressText) }
        if let latitude { body["latitude"] = .double(latitude) }
        if let longitude { body["longitude"] = .double(longitude) }
        return try await request("users/me/addresses/\(id.uuidString)", method: "PATCH", body: body)
    }

    /// Syncs language / notification settings to the server (PATCH /users/me,
    /// only the supplied fields). Called when settings change.
    func updateProfileFields(language: Language? = nil,
                             notificationsEnabled: Bool? = nil) async throws -> User {
        var body: [String: AnyEncodableValue] = [:]
        if let language { body["language"] = .string(language.rawValue) }
        if let notificationsEnabled { body["notifications_enabled"] = .bool(notificationsEnabled) }
        return try await request("users/me", method: "PATCH", body: body)
    }

    /// Self-declared gender for the women-driver option (`PATCH /users/me {gender}`). Sensitive: sent only
    /// when the user answers it; the server audit-logs the change and shows it on the caller's own profile only.
    func updateGender(_ gender: Gender) async throws -> User {
        try await request("users/me", method: "PATCH", body: ["gender": gender.rawValue])
    }
    /// Driver self-declared gender (`PATCH /drivers/me {gender}`). Changing it drops staff verification
    /// until staff re-verify from documents (server behaviour, shown in the UI).
    func updateDriverGender(_ gender: Gender) async throws -> Driver {
        try await request("drivers/me", method: "PATCH", body: ["gender": gender.rawValue])
    }
    func deleteSavedAddress(id: UUID) async throws -> EmptyResponse {
        try await request("users/me/addresses/\(id.uuidString)", method: "DELETE")
    }

    // MARK: - Rides + negotiation (`/rides/...`)

    func estimateFare(pickup: Place, destination: Place, vehicleType: VehicleType) async throws -> [FareEstimate] {
        let response: FareEstimatesResponse = try await request(
            "rides/estimate", method: "POST",
            body: RideEstimateRequest(pickup: pickup, dropoff: destination, vehicleType: vehicleType))
        return response.estimates
    }
    /// Creates a ride request. With `proposedFare` set the ride is created
    /// in status `offered` (passenger proposes a price, inDrive-style);
    /// without it the server estimates the fare and the ride is `searching`.
    /// Creates a ride request. `idempotencyKey` is the record's key: it is
    /// sent as the `Idempotency-Key` header AND in the payload
    /// (`idempotency_key`) so a replayed offline record reuses the same key
    /// and can never create a duplicate ride.
    /// NOTE: there is no `note_for_driver` — the server drops that field, so
    /// it is not sent (a driver note is not part of the V1 contract).
    func createRide(pickup: Place, destination: Place, vehicleType: VehicleType,
                    paymentMethod: Payment.Method, proposedFare: Int?,
                    preferFemaleDriver: Bool = false,
                    idempotencyKey: String = UUID().uuidString) async throws -> Ride {
        try await request("rides", method: "POST",
                          body: RideCreateRequest(pickup: pickup, dropoff: destination,
                                                  vehicleType: vehicleType, paymentMethod: paymentMethod,
                                                  proposedFare: proposedFare,
                                                  idempotencyKey: idempotencyKey,
                                                  clientEventId: idempotencyKey,
                                                  preferFemaleDriver: preferFemaleDriver ? true : nil),
                          idempotencyKey: idempotencyKey)
    }
    func rides() async throws -> [Ride] {
        let page: RideListResponse = try await request("rides")
        return page.data
    }
    func ride(id: UUID) async throws -> Ride { try await request("rides/\(id.uuidString)") }
    func cancelRide(id: UUID, reason: String = "changed_plans", idempotencyKey: String) async throws -> Ride {
        try await request("rides/\(id.uuidString)/cancel", method: "POST",
                          body: ["reason": reason], idempotencyKey: idempotencyKey)
    }
    /// Passenger proposes (or re-proposes) a price for a ride.
    func proposePrice(rideId: UUID, proposedFare: Int) async throws -> RideOffer {
        try await request("rides/\(rideId.uuidString)/offer", method: "POST",
                          body: ["proposed_fare": proposedFare],
                          idempotencyKey: UUID().uuidString)
    }
    /// Driver counters the passenger's price. `driverId` is the driver's
    /// profile id; when called as an authenticated driver the server fills
    /// it in from the session, so callers may pass nil.
    func counterOffer(rideId: UUID, counterFare: Int, driverId: UUID?) async throws -> RideOffer {
        var body: [String: AnyEncodableValue] = ["counter_fare": .int(counterFare)]
        if let driverId { body["driver_id"] = .string(driverId.uuidString) }
        return try await request("rides/\(rideId.uuidString)/counter-offer", method: "POST",
                                 body: body, idempotencyKey: UUID().uuidString)
    }
    func rideOffers(rideId: UUID) async throws -> [RideOffer] {
        let page: RideOffersResponse = try await request("rides/\(rideId.uuidString)/offers")
        return page.data
    }
    /// Accept an offer: rider accepts a driver counter-offer, or a driver
    /// accepts a passenger offer. The ride becomes `accepted` at the agreed fare.
    func acceptOffer(rideId: UUID, offerId: UUID) async throws -> Ride {
        try await request("rides/\(rideId.uuidString)/offers/\(offerId.uuidString)/accept",
                          method: "POST", body: [:] as [String: String],
                          idempotencyKey: UUID().uuidString)
    }
    func declineOffer(rideId: UUID, offerId: UUID,
                      idempotencyKey: String = UUID().uuidString) async throws -> Ride {
        try await request("rides/\(rideId.uuidString)/offers/\(offerId.uuidString)/decline",
                          method: "POST", body: [:] as [String: String],
                          idempotencyKey: idempotencyKey)
    }

    // MARK: - Trips (`/trips/...`)

    func trip(id: UUID) async throws -> Trip { try await request("trips/\(id.uuidString)") }
    func activeTrip() async throws -> Trip? {
        let response: ActiveTripResponse = try await request("trips/active")
        return response.trip
    }
    func updateTripStatus(tripId: UUID, status: Trip.Status,
                          latitude: Double? = nil, longitude: Double? = nil) async throws -> Trip {
        try await request("trips/\(tripId.uuidString)/status", method: "POST",
                          body: TripStatusRequest(status: status, latitude: latitude, longitude: longitude),
                          idempotencyKey: UUID().uuidString)
    }

    // MARK: - Drivers (`/drivers/...`)

    func registerDriver(vehicle: Vehicle, city: String?, wilaya: String?) async throws -> Driver {
        try await request("drivers/register", method: "POST",
                          body: DriverRegisterRequest(vehicle: vehicle, city: city, wilaya: wilaya),
                          idempotencyKey: UUID().uuidString)
    }
    func driverProfile() async throws -> Driver { try await request("drivers/me") }
    func updateDriverProfile(vehicle: Vehicle?, city: String?) async throws -> Driver {
        try await request("drivers/me", method: "PATCH",
                          body: DriverUpdateRequest(vehicle: vehicle, city: city))
    }
    /// Uploads a document as multipart/form-data (`type` + file), as the
    /// server expects. The server stores a placeholder URL in V1 (no object
    /// storage wired yet); review/approval stays an admin action.
    func uploadDocument(kind: DriverDocument.Kind, data: Data, fileName: String,
                        contentType: String = "image/jpeg") async throws -> DriverDocument {
        let online = await MainActor.run { NetworkMonitor.shared.isOnline }
        guard online else { throw APIError.offline }
        let boundary = "KHERJA-\(UUID().uuidString)"
        var body = Data()
        func append(_ string: String) { body.append(Data(string.utf8)) }
        append("--\(boundary)\r\n")
        append("Content-Disposition: form-data; name=\"type\"\r\n\r\n")
        append("\(kind.rawValue)\r\n")
        append("--\(boundary)\r\n")
        append("Content-Disposition: form-data; name=\"file\"; filename=\"\(fileName)\"\r\n")
        append("Content-Type: \(contentType)\r\n\r\n")
        body.append(data)
        append("\r\n--\(boundary)--\r\n")
        var req = URLRequest(url: baseURL.appendingPathComponent("drivers/documents"))
        req.httpMethod = "POST"
        req.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        req.setValue(AppFlavor.current.headerValue, forHTTPHeaderField: "X-Bubu-App")
        if let token = authToken { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        req.setValue(UUID().uuidString, forHTTPHeaderField: "Idempotency-Key")
        let (responseData, response) = try await session.upload(for: req, from: body)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw APIError.server(status: (response as? HTTPURLResponse)?.statusCode ?? 0)
        }
        return try decoder.decode(DriverDocument.self, from: responseData)
    }
    func listDocuments() async throws -> [DriverDocument] {
        let page: DocumentListResponse = try await request("drivers/documents")
        return page.data
    }
    func approvalStatus() async throws -> ApprovalStatusResponse {
        try await request("drivers/approval-status")
    }
    func setDriverOnline(_ online: Bool, latitude: Double? = nil, longitude: Double? = nil,
                         idempotencyKey: String = UUID().uuidString) async throws -> Driver {
        var body: [String: Double] = [:]
        if let latitude { body["latitude"] = latitude }
        if let longitude { body["longitude"] = longitude }
        return try await request(online ? "drivers/online" : "drivers/offline",
                                 method: "POST", body: body, idempotencyKey: idempotencyKey)
    }
    func updateDriverLocation(latitude: Double, longitude: Double) async throws -> EmptyResponse {
        try await request("drivers/location", method: "POST",
                          body: ["latitude": latitude, "longitude": longitude])
    }
    func incomingRequests() async throws -> [DriverRequest] {
        let page: DriverRequestsResponse = try await request("drivers/requests")
        return page.data
    }
    /// Accept a request: returns the created Trip (first accept wins).
    func acceptRequest(id: UUID, idempotencyKey: String) async throws -> Trip {
        try await request("drivers/requests/\(id.uuidString)/accept", method: "POST",
                          body: [:] as [String: String], idempotencyKey: idempotencyKey)
    }
    func declineRequest(id: UUID, idempotencyKey: String) async throws -> EmptyResponse {
        try await request("drivers/requests/\(id.uuidString)/decline", method: "POST",
                          body: [:] as [String: String], idempotencyKey: idempotencyKey)
    }
    func earnings(period: String = "week") async throws -> EarningSummary {
        try await request("drivers/earnings", query: ["period": period])
    }
    func createWithdrawal(amountDZD: Int, method: Withdrawal.Method, accountReference: String?) async throws -> Withdrawal {
        try await request("drivers/withdrawals", method: "POST",
                          body: WithdrawalRequest(amountDZD: amountDZD, method: method,
                                                  accountReference: accountReference),
                          idempotencyKey: UUID().uuidString)
    }
    func listWithdrawals() async throws -> [Withdrawal] {
        let page: WithdrawalListResponse = try await request("drivers/withdrawals")
        return page.data
    }

    /// Submit a weekly-commission payment (`POST /drivers/commission/settlements/{id}/payments`) as
    /// multipart: `method`, `amount_dzd`, `reference`, `proof` file (V2: reference and proof are required for
    /// flexy / baridimob, the caller validates first). `idempotencyKey` is generated once per ATTEMPT by the caller
    /// (CommissionAttempt) and re-sent on a retry so a retry never double-submits.
    func submitCommissionPayment(settlementId: String, method: String, amountDZD: Int, reference: String?,
                                 proof: Data?, proofFileName: String, proofContentType: String,
                                 idempotencyKey: String) async throws -> CommissionPayment {
        var fields: [(name: String, value: String)] = [("method", method), ("amount_dzd", String(amountDZD))]
        if let reference, !reference.isEmpty { fields.append(("reference", reference)) }
        let file = proof.map { (field: "proof", fileName: proofFileName, mime: proofContentType, data: $0) }
        return try await sendMultipart("drivers/commission/settlements/\(settlementId)/payments",
                                       fields: fields, file: file, idempotencyKey: idempotencyKey)
    }

    /// `POST /drivers/commission/payments/{id}/respond` (needs_info answer): a message and/or a new proof, same payment id.
    func respondToCommissionPayment(id: String, message: String, proof: Data?, proofFileName: String,
                                    proofContentType: String, idempotencyKey: String) async throws -> CommissionPayment {
        var fields: [(name: String, value: String)] = []
        if !message.isEmpty { fields.append(("message", message)) }
        let file = proof.map { (field: "proof", fileName: proofFileName, mime: proofContentType, data: $0) }
        return try await sendMultipart("drivers/commission/payments/\(id)/respond",
                                       fields: fields, file: file, idempotencyKey: idempotencyKey)
    }

    /// Shared multipart POST (offline guard, bearer, app header, Idempotency-Key, flat server errors).
    func sendMultipart<T: Decodable>(_ path: String, fields: [(name: String, value: String)],
                                     file: (field: String, fileName: String, mime: String, data: Data)?,
                                     idempotencyKey: String) async throws -> T {
        let online = await MainActor.run { NetworkMonitor.shared.isOnline }
        guard online else { throw APIError.offline }
        let boundary = "KHERJA-\(UUID().uuidString)"
        let body = CommissionMultipart.body(boundary: boundary, fields: fields, file: file)
        var req = URLRequest(url: baseURL.appendingPathComponent(path))
        req.httpMethod = "POST"
        req.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        req.setValue(AppFlavor.current.headerValue, forHTTPHeaderField: "X-Bubu-App")
        if let token = authToken { req.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
        req.setValue(idempotencyKey, forHTTPHeaderField: "Idempotency-Key")
        let (responseData, response) = try await session.upload(for: req, from: body)
        guard let http = response as? HTTPURLResponse else { throw APIError.unknown("No HTTP response") }
        guard (200..<300).contains(http.statusCode) else {
            throw Self.apiError(status: http.statusCode, data: responseData)
        }
        return try decoder.decode(T.self, from: responseData)
    }

    // MARK: - Parcels (`/parcels/...`)

    func estimateParcel(pickup: Place, destination: Place, size: ParcelSize, weightKg: Double) async throws -> ParcelEstimateResponse {
        try await request("parcels/estimate", method: "POST",
                          body: ParcelEstimateRequest(pickup: pickup, dropoff: destination,
                                                      size: size, weightKg: weightKg))
    }
    func createParcel(_ parcel: Parcel, idempotencyKey: String? = nil,
                      preferFemaleDriver: Bool = false) async throws -> Parcel {
        let key = idempotencyKey ?? parcel.idempotencyKey
        return try await request("parcels", method: "POST",
                                 body: ParcelCreateRequest(parcel: parcel, idempotencyKey: key,
                                                           preferFemaleDriver: preferFemaleDriver),
                                 idempotencyKey: key)
    }
    func parcels() async throws -> [Parcel] {
        let page: ParcelListResponse = try await request("parcels")
        return page.data
    }
    func parcel(id: UUID) async throws -> Parcel { try await request("parcels/\(id.uuidString)") }
    func cancelParcel(id: UUID) async throws -> Parcel {
        try await request("parcels/\(id.uuidString)/cancel", method: "POST",
                          body: [:] as [String: String], idempotencyKey: UUID().uuidString)
    }
    func parcelTracking(id: UUID) async throws -> ParcelTracking {
        try await request("parcels/\(id.uuidString)/tracking")
    }
    func createParcelEvent(parcelId: UUID, stage: ParcelStage, note: String?) async throws -> ParcelTrackingEvent {
        try await request("parcels/\(parcelId.uuidString)/events", method: "POST",
                          body: ParcelEventRequest(stage: stage, note: note),
                          idempotencyKey: UUID().uuidString)
    }
    /// PIN-only delivery confirmation. The driver enters the 4-digit PIN the
    /// recipient gives.
    func confirmParcelDelivery(id: UUID, pin: String, idempotencyKey: String) async throws -> Parcel {
        try await request("parcels/\(id.uuidString)/confirm-delivery", method: "POST",
                          body: ["pin": pin], idempotencyKey: idempotencyKey)
    }

    // MARK: - Goods delivery (`/goods-deliveries`)

    /// Categories: food, parcel, clothes, documents. Food orders from
    /// the restaurant UI (Views/Passenger/FoodViews.swift) are NO LONGER
    /// goods deliveries — they use the real food endpoints below
    /// (`GET /restaurants`, `POST /food-orders`).
    func createGoodsDelivery(category: GoodsCategory, pickupAddress: String, dropoffAddress: String,
                             description: String?, weightKg: Double?, fare: Int?,
                             paymentMethod: Payment.Method, preferFemaleDriver: Bool = false,
                             idempotencyKey: String = UUID().uuidString) async throws -> GoodsDelivery {
        try await request("goods-deliveries", method: "POST",
                          body: GoodsDeliveryRequest(category: category, pickupAddress: pickupAddress,
                                                     dropoffAddress: dropoffAddress, description: description,
                                                     weightKg: weightKg, fare: fare, paymentMethod: paymentMethod,
                                                     clientEventId: idempotencyKey,
                                                     preferFemaleDriver: preferFemaleDriver ? true : nil),
                          idempotencyKey: idempotencyKey)
    }
    /// Backend v3: server price estimate for a goods delivery (distance_unknown true when coords are missing).
    func estimateGoods(category: GoodsCategory, pickupAddress: String, dropoffAddress: String) async throws -> GoodsEstimate {
        try await request("goods-deliveries/estimate", method: "POST",
                          body: GoodsEstimateRequest(category: category, pickupAddress: pickupAddress,
                                                     dropoffAddress: dropoffAddress))
    }
    func goodsDeliveries() async throws -> [GoodsDelivery] {
        let page: GoodsDeliveryListResponse = try await request("goods-deliveries")
        return page.data
    }
    func goodsDelivery(id: UUID) async throws -> GoodsDelivery {
        try await request("goods-deliveries/\(id.uuidString)")
    }

    // MARK: - Food (`/restaurants`, `/food-orders`)
    //
    // Real food flow (Phase 9 server): list restaurants, load a menu,
    // place a food order (the server validates every menu_item_id and
    // prices the order: items sum + flat food_delivery_fee_dzd), track it,
    // confirm delivery with the 4-digit PIN. Cash on delivery only —
    // `POST /payments` does not accept reference_type food_order.

    func restaurants(category: String? = nil, query: String? = nil) async throws -> [Restaurant] {
        var q: [String: String] = [:]
        if let category { q["category"] = category }
        if let query { q["q"] = query }
        let page: RestaurantListResponse = try await request("restaurants", query: q)
        return page.data
    }
    func restaurantMenu(restaurantId: String) async throws -> [MenuItem] {
        let page: MenuListResponse = try await request("restaurants/\(restaurantId)/menu")
        return page.data
    }
    /// Places a food order. `items` are (server menu_item_id, quantity)
    /// pairs; the server prices everything and returns the order with the
    /// 4-digit delivery PIN included once.
    func createFoodOrder(restaurantId: String, items: [(menuItemId: String, quantity: Int)],
                         deliveryAddress: String, note: String? = nil) async throws -> FoodOrder {
        try await request("food-orders", method: "POST",
                          body: FoodOrderRequest(
                            restaurantId: restaurantId,
                            items: items.map { FoodOrderItemRequest(menuItemId: $0.menuItemId, quantity: $0.quantity) },
                            deliveryAddress: deliveryAddress, note: note,
                            paymentMethod: "cash"),
                          idempotencyKey: UUID().uuidString)
    }
    func foodOrder(id: UUID) async throws -> FoodOrder {
        try await request("food-orders/\(id.uuidString)")
    }
    /// The courier's assigned food orders (`GET /food-orders?scope=queue`).
    /// Only orders the logged-in courier is assigned to are returned.
    func foodOrdersQueue() async throws -> [FoodOrder] {
        let page: FoodOrderListResponse = try await request("food-orders", query: ["scope": "queue"])
        return page.data
    }
    /// PIN-only delivery confirmation (`POST /food-orders/:id/confirm-delivery`).
    /// Server-side this is courier-only (the assigned courier enters the
    /// PIN the customer reads out); the rider side never calls it.
    func confirmFoodOrderDelivery(id: UUID, pin: String) async throws -> FoodOrder {
        try await request("food-orders/\(id.uuidString)/confirm-delivery", method: "POST",
                          body: ["pin": pin], idempotencyKey: UUID().uuidString)
    }

    // MARK: - Payments (`/payments/...`)

    /// Cash is recorded as a payment intent; digital is a placeholder
    /// (recorded as pending, `provider_reference` null — NO real charge).
    func createPayment(referenceType: String, referenceId: UUID, amountDZD: Int,
                       method: Payment.Method) async throws -> Payment {
        try await request("payments", method: "POST",
                          body: PaymentRequest(referenceType: referenceType, referenceId: referenceId,
                                               amountDZD: amountDZD, method: method),
                          idempotencyKey: UUID().uuidString)
    }
    func payments() async throws -> [Transaction] {
        let page: TransactionListResponse = try await request("payments")
        return page.data
    }
    func payment(id: UUID) async throws -> Payment { try await request("payments/\(id.uuidString)") }
    func paymentReceipt(id: UUID) async throws -> PaymentReceiptResponse {
        try await request("payments/\(id.uuidString)/receipt")
    }
    /// Driver confirms cash was received from the rider/recipient.
    func confirmCashPayment(id: UUID) async throws -> Payment {
        try await request("payments/\(id.uuidString)/confirm-cash", method: "POST",
                          body: [:] as [String: String], idempotencyKey: UUID().uuidString)
    }

    // MARK: - Ratings (`/ratings`)

    func createRating(targetType: String, targetId: UUID, stars: Int, comment: String?,
                      idempotencyKey: String = UUID().uuidString) async throws -> Rating {
        try await request("ratings", method: "POST",
                          body: RatingRequest(targetType: targetType, targetId: targetId,
                                              stars: stars, comment: comment,
                                              idempotencyKey: idempotencyKey),
                          idempotencyKey: idempotencyKey)
    }
    func listRatings(targetType: String, targetId: UUID) async throws -> ([Rating], Double?) {
        let page: RatingListResponse = try await request(
            "ratings", query: ["target_type": targetType, "target_id": targetId.uuidString])
        return (page.data, page.averageStars)
    }

    // MARK: - Notifications (`/notifications...`)

    func notifications(unreadOnly: Bool = false) async throws -> ([AppNotification], Int) {
        let page: NotificationListResponse = try await request(
            "notifications", query: unreadOnly ? ["unread_only": "true"] : [:])
        return (page.data, page.unreadCount)
    }
    func registerPushDevice(token: String) async throws -> DeviceRegistration {
        try await request("notifications/devices", method: "POST",
                          body: ["platform": "ios", "token": token, "app_version": AppVersion.current])
    }

    /// Deregisters a push device token on logout (`DELETE /notifications/devices`,
    /// body `{token}`) so the device stops receiving pushes. Best-effort:
    /// callers ignore failures — local sign-out must never be blocked by it.
    func deregisterPushDevice(token: String) async throws -> EmptyResponse {
        try await request("notifications/devices", method: "DELETE", body: ["token": token])
    }
    func markNotificationRead(id: UUID) async throws -> EmptyResponse {
        try await request("notifications/\(id.uuidString)/read", method: "POST",
                          body: [:] as [String: String])
    }

    // MARK: - Support (`/support/tickets`)

    func createSupportTicket(subject: String, category: SupportTicket.Category,
                             message: String, referenceId: UUID?) async throws -> SupportTicket {
        try await request("support/tickets", method: "POST",
                          body: SupportTicketRequest(subject: subject, category: category,
                                                     message: message, referenceId: referenceId),
                          idempotencyKey: UUID().uuidString)
    }
    func listSupportTickets() async throws -> [SupportTicket] {
        let page: SupportTicketListResponse = try await request("support/tickets")
        return page.data
    }

    // MARK: - Sync (`/sync/...`)

    /// Batch replay of queued offline operations (max 100). Each operation
    /// is `{client_mutation_id, method, path, body, queued_at}`; results are
    /// per-operation (`confirmed` / `conflict` / `failed`).
    func uploadSyncQueue(operations: [SyncOperation]) async throws -> [SyncResult] {
        let response: SyncQueueResponse = try await request(
            "sync/queue", method: "POST", body: SyncQueueRequest(operations: operations))
        return response.results
    }
    func syncStatus(clientMutationId: String) async throws -> ServerSyncRecord {
        try await request("sync/status/\(clientMutationId)")
    }
    func syncRecords() async throws -> [ServerSyncRecord] {
        let page: ServerSyncRecordListResponse = try await request("sync/records")
        return page.data
    }

    // MARK: - BUBU Offline (`/offline-requests`)

    /// SMS intake — no auth, attempted even when the monitor reports offline
    /// (`allowOffline: true`). Stored server-side as `pending_sms`: NEVER a
    /// booking until an online driver accepts and a confirmation SMS is sent.
    /// The SMS gateway itself is a server-side placeholder (receipt simulated,
    /// outbound text logged); a real provider must be wired before launch.
    func createOfflineRequest(phone: String, pickup: String, dropoff: String,
                              vehicleType: VehicleType, proposedFare: Int?) async throws -> OfflineRequest {
        try await request("offline-requests", method: "POST",
                          body: OfflineRequestBody(phone: phone, pickup: pickup, dropoff: dropoff,
                                                   vehicleType: vehicleType, proposedFare: proposedFare,
                                                   channel: "sms"),
                          idempotencyKey: UUID().uuidString, allowOffline: true)
    }
    func offlineRequest(id: UUID) async throws -> OfflineRequest {
        try await request("offline-requests/\(id.uuidString)", allowOffline: true)
    }

    // MARK: - BUBU AI chat (`/bubu/chat`)

    /// Sends a message to BUBU (`POST /bubu/chat`, Bearer auth). The app has
    /// no separate Darija locale, so the app language is sent as-is
    /// ("ar" | "fr" | "en"); the server may still tag a Darija reply "dz"
    /// and the reply is displayed verbatim either way.
    func bubuChat(message: String, language: Language, rideId: String? = nil,
                  parcelId: String? = nil) async throws -> BubuChatResponse {
        try await request("bubu/chat", method: "POST",
                          body: BubuChatRequest(message: message, language: language.rawValue,
                                                rideId: rideId, parcelId: parcelId),
                          idempotencyKey: UUID().uuidString)
    }
    /// Past chat turns, oldest first for display (`GET /bubu/chat/history`).
    func bubuHistory(limit: Int = 50) async throws -> [BubuChatMessage] {
        let page: BubuChatHistoryResponse = try await request(
            "bubu/chat/history", query: ["limit": "\(limit)"])
        return page.data
    }

    // MARK: - Legal (`/privacy`, `/terms`)

    func privacy(lang: Language) async throws -> LegalDocument {
        try await request("privacy", query: ["lang": lang.rawValue], allowOffline: false)
    }
    func terms(lang: Language) async throws -> LegalDocument {
        try await request("terms", query: ["lang": lang.rawValue], allowOffline: false)
    }

    // MARK: - Config (`/config/capabilities`) — backend v3

    /// Real feature flags of this deployment (public, no auth). Apps hide what is false/absent.
    func capabilities() async throws -> AppCapabilities { try await request("config/capabilities") }

    // MARK: - Legal / privacy consent (`/legal/privacy`, `/users/me/consents`) — backend v3

    func legalPrivacy(lang: Language) async throws -> LegalPrivacyDoc {
        try await request("legal/privacy", query: ["lang": lang.rawValue])
    }
    func myConsents() async throws -> ConsentStatusResponse { try await request("users/me/consents") }
    /// Records acceptance of the privacy-policy version (idempotent; 409 CONSENT_VERSION_MISMATCH when stale).
    func recordConsent(version: String) async throws -> EmptyResponse {
        try await request("users/me/consents", method: "POST",
                          body: ["doc": "privacy", "version": version], idempotencyKey: UUID().uuidString)
    }
    /// Asks staff for an export or a deletion (`POST /users/me/data-requests {kind}`).
    func createDataRequest(kind: String, note: String? = nil) async throws -> EmptyResponse {
        var body: [String: String] = ["kind": kind]
        if let note, !note.isEmpty { body["note"] = note }
        return try await request("users/me/data-requests", method: "POST", body: body,
                                 idempotencyKey: UUID().uuidString)
    }

    // MARK: - Active job / request + nearby count — backend v3

    /// The driver's current job across kinds, so the app can resume after a restart (`GET /drivers/jobs/active`).
    func driverActiveJob() async throws -> ActiveJobResponse { try await request("drivers/jobs/active") }
    /// The passenger's newest non-terminal request across kinds (`GET /requests/active`).
    func activeRequest() async throws -> ActiveRequestResponse { try await request("requests/active") }
    /// Count of online approved drivers near a point; `preferFemale` counts only verified women drivers
    /// (allowed only for a female profile; 403 WOMEN_DRIVER_NOT_ALLOWED otherwise).
    func nearbyDriverCount(latitude: Double, longitude: Double, vehicleType: VehicleType? = nil,
                           preferFemale: Bool = false) async throws -> NearbyCountResponse {
        var q = ["latitude": String(latitude), "longitude": String(longitude)]
        if let vehicleType { q["vehicle_type"] = vehicleType.rawValue }
        if preferFemale { q["prefer_female_driver"] = "true" }
        return try await request("drivers/nearby-count", query: q)
    }
}

/// `GET /drivers/jobs/active` — `job` is `{kind, ...}` or null; decoded as opaque JSON (the kind drives the UI).
struct ActiveJobResponse: Decodable {
    var kind: String?
    var others: [String]
    private enum CodingKeys: String, CodingKey { case job, others }
    private enum JobKeys: String, CodingKey { case kind }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        others = (try? c.decodeIfPresent([String].self, forKey: .others)) ?? []
        if let job = try? c.nestedContainer(keyedBy: JobKeys.self, forKey: .job) {
            kind = try? job.decodeIfPresent(String.self, forKey: .kind)
        } else { kind = nil }
    }
    var hasActiveJob: Bool { kind != nil }
}

/// `GET /requests/active` — `request` is null when the passenger has none.
struct ActiveRequestResponse: Decodable {
    var hasRequest: Bool
    var kind: String?
    private enum CodingKeys: String, CodingKey { case request }
    private enum ReqKeys: String, CodingKey { case kind }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        if let req = try? c.nestedContainer(keyedBy: ReqKeys.self, forKey: .request) {
            hasRequest = true
            kind = try? req.decodeIfPresent(String.self, forKey: .kind)
        } else { hasRequest = false; kind = nil }
    }
}

struct NearbyCountResponse: Decodable {
    var count: Int
    var radiusKm: Double?
    var womenOnly: Bool
    enum CodingKeys: String, CodingKey {
        case count
        case radiusKm = "radius_km"
        case womenOnly = "women_only"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        count = (try? c.decodeIfPresent(Int.self, forKey: .count)) ?? 0
        radiusKm = try? c.decodeIfPresent(Double.self, forKey: .radiusKm)
        womenOnly = (try? c.decodeIfPresent(Bool.self, forKey: .womenOnly)) ?? false
    }
}

// MARK: - Response / request shapes (server snake_case)

struct AuthResponse: Codable {
    var accessToken: String
    var refreshToken: String
    var tokenType: String?
    var expiresIn: Int?
    var user: User
    enum CodingKeys: String, CodingKey {
        case user
        case accessToken = "access_token"
        case refreshToken = "refresh_token"
        case tokenType = "token_type"
        case expiresIn = "expires_in"
    }
}

struct OtpSentResponse: Codable {
    var expiresInSeconds: Int?
    var demoOtp: String?
    enum CodingKeys: String, CodingKey {
        case expiresInSeconds = "expires_in_seconds"
        case demoOtp = "demo_otp"
    }
}

struct DeleteAccountResponse: Codable { var deleted: Bool }

struct ProfileUpdateRequest: Encodable {
    var fullName: String
    /// Optional email (signup form): nil is omitted by the synthesized
    /// encoder — never sent as "" and never wipes a stored value.
    /// NOTE: the server does not store `email` yet; it is ignored
    /// server-side until the backend adds a users.email column.
    var email: String?
    var language: Language
    var avatarURL: String?
    var notificationsEnabled: Bool
    enum CodingKeys: String, CodingKey {
        case language
        case fullName = "full_name"
        case email
        case avatarURL = "avatar_url"
        case notificationsEnabled = "notifications_enabled"
    }
}

struct RestaurantListResponse: Decodable { var data: [Restaurant] }
struct MenuListResponse: Decodable { var data: [MenuItem] }
struct FoodOrderListResponse: Decodable { var data: [FoodOrder] }
struct FoodOrderItemRequest: Encodable {
    var menuItemId: String
    var quantity: Int
    enum CodingKeys: String, CodingKey {
        case quantity
        case menuItemId = "menu_item_id"
    }
}
struct FoodOrderRequest: Encodable {
    var restaurantId: String
    var items: [FoodOrderItemRequest]
    var deliveryAddress: String
    var note: String?
    var paymentMethod: String
    enum CodingKeys: String, CodingKey {
        case items, note
        case restaurantId = "restaurant_id"
        case deliveryAddress = "delivery_address"
        case paymentMethod = "payment_method"
    }
}

struct SavedAddressListResponse: Decodable { var data: [SavedAddress] }
struct SavedAddressRequest: Encodable {
    var label: SavedAddress.Label
    var name: String?
    var addressText: String
    var latitude: Double?
    var longitude: Double?
    enum CodingKeys: String, CodingKey {
        case label, name, latitude, longitude
        case addressText = "address_text"
    }
}

struct FareEstimatesResponse: Decodable { var estimates: [FareEstimate] }
struct RideEstimateRequest: Encodable {
    var pickup: Place
    var dropoff: Place
    var vehicleType: VehicleType
    enum CodingKeys: String, CodingKey {
        case pickup, dropoff, vehicleType = "vehicle_type"
    }
}
struct RideCreateRequest: Encodable {
    var pickup: Place
    var dropoff: Place
    var vehicleType: VehicleType
    var paymentMethod: Payment.Method
    var proposedFare: Int?
    var idempotencyKey: String?
    /// Backend v3: replay-safe create — the server returns the same object for a repeat (8-64 chars).
    var clientEventId: String?
    /// Women-driver option: encoded ONLY when true (nil otherwise, so a non-female profile never sends it).
    var preferFemaleDriver: Bool?
    enum CodingKeys: String, CodingKey {
        case pickup, dropoff
        case vehicleType = "vehicle_type"
        case paymentMethod = "payment_method"
        case proposedFare = "proposed_fare"
        case idempotencyKey = "idempotency_key"
        case clientEventId = "client_event_id"
        case preferFemaleDriver = "prefer_female_driver"
    }
}
struct RideListResponse: Decodable {
    var data: [Ride]
    var page: Int?
    var pageSize: Int?
    var total: Int?
    enum CodingKeys: String, CodingKey {
        case data, page, total
        case pageSize = "page_size"
    }
}
struct RideOffersResponse: Decodable { var data: [RideOffer] }
struct ActiveTripResponse: Decodable { var trip: Trip? }
struct TripStatusRequest: Encodable {
    var status: Trip.Status
    var latitude: Double?
    var longitude: Double?
}

struct DriverRegisterRequest: Encodable {
    var vehicle: Vehicle
    var city: String?
    var wilaya: String?
}
struct DriverUpdateRequest: Encodable {
    var vehicle: Vehicle?
    var city: String?
}
struct DocumentListResponse: Decodable { var data: [DriverDocument] }
struct ApprovalStatusResponse: Decodable {
    var status: DriverApprovalStatus
    var missingDocuments: [DriverDocument.Kind]
    var rejectionReason: String?
    var reviewedAt: Date?
    enum CodingKeys: String, CodingKey {
        case status
        case missingDocuments = "missing_documents"
        case rejectionReason = "rejection_reason"
        case reviewedAt = "reviewed_at"
    }
}
struct DriverRequestsResponse: Decodable { var data: [DriverRequest] }
struct WithdrawalRequest: Encodable {
    var amountDZD: Int
    var method: Withdrawal.Method
    var accountReference: String?
    enum CodingKeys: String, CodingKey {
        case method
        case amountDZD = "amount_dzd"
        case accountReference = "account_reference"
    }
}
struct WithdrawalListResponse: Decodable { var data: [Withdrawal] }

struct ParcelEstimateRequest: Encodable {
    var pickup: Place
    var dropoff: Place
    var size: ParcelSize
    var weightKg: Double
    enum CodingKeys: String, CodingKey {
        case pickup, dropoff, size
        case weightKg = "weight_kg"
    }
}
struct ParcelEstimateResponse: Decodable {
    var priceDZD: Double
    var etaMinutes: Int?
    var distanceKm: Double?
    var currency: String?
    enum CodingKeys: String, CodingKey {
        case priceDZD = "price_dzd"
        case etaMinutes = "eta_minutes"
        case distanceKm = "distance_km"
        case currency
    }
}
struct ParcelCreateRequest: Encodable {
    var pickup: Place
    var dropoff: Place
    var recipientName: String
    var recipientPhone: String
    var size: ParcelSize
    var weightKg: Double?
    var description: String?
    var paymentMethod: Payment.Method
    var idempotencyKey: String?
    var clientEventId: String?
    var preferFemaleDriver: Bool?
    enum CodingKeys: String, CodingKey {
        case pickup, dropoff, size, description
        case recipientName = "recipient_name"
        case recipientPhone = "recipient_phone"
        case weightKg = "weight_kg"
        case paymentMethod = "payment_method"
        case idempotencyKey = "idempotency_key"
        case clientEventId = "client_event_id"
        case preferFemaleDriver = "prefer_female_driver"
    }
    init(parcel: Parcel, idempotencyKey: String? = nil, preferFemaleDriver: Bool = false) {
        pickup = parcel.pickup; dropoff = parcel.destination
        recipientName = parcel.recipientName; recipientPhone = parcel.recipientPhone
        size = parcel.size; weightKg = parcel.weightKg; description = parcel.description
        paymentMethod = parcel.paymentMethod
        let key = idempotencyKey ?? parcel.idempotencyKey
        self.idempotencyKey = key
        self.clientEventId = key
        self.preferFemaleDriver = preferFemaleDriver ? true : nil
    }
}
struct ParcelListResponse: Decodable { var data: [Parcel] }
struct ParcelEventRequest: Encodable {
    var stage: ParcelStage
    var note: String?
}

struct GoodsDeliveryRequest: Encodable {
    var category: GoodsCategory
    var pickupAddress: String
    var dropoffAddress: String
    var description: String?
    var weightKg: Double?
    var fare: Int?
    var paymentMethod: Payment.Method
    var clientEventId: String?
    var preferFemaleDriver: Bool?
    enum CodingKeys: String, CodingKey {
        case category, description, fare
        case pickupAddress = "pickup_address"
        case dropoffAddress = "dropoff_address"
        case weightKg = "weight_kg"
        case paymentMethod = "payment_method"
        case clientEventId = "client_event_id"
        case preferFemaleDriver = "prefer_female_driver"
    }
}

/// `POST /goods-deliveries/estimate` body (subset the app sends; server prices it).
struct GoodsEstimateRequest: Encodable {
    var category: GoodsCategory
    var pickupAddress: String
    var dropoffAddress: String
    enum CodingKeys: String, CodingKey {
        case category
        case pickupAddress = "pickup_address"
        case dropoffAddress = "dropoff_address"
    }
}
struct GoodsDeliveryListResponse: Decodable { var data: [GoodsDelivery] }

struct PaymentRequest: Encodable {
    var referenceType: String
    var referenceId: UUID
    var amountDZD: Int
    var method: Payment.Method
    enum CodingKeys: String, CodingKey {
        case method
        case referenceType = "reference_type"
        case referenceId = "reference_id"
        case amountDZD = "amount_dzd"
    }
}
struct Transaction: Identifiable, Codable, Equatable {
    var id: UUID
    var kind: String
    var amountDZD: Int
    var currency: String?
    var paymentId: UUID?
    var description: String?
    var createdAt: Date?
    enum CodingKeys: String, CodingKey {
        case id, kind, currency, description
        case amountDZD = "amount_dzd"
        case paymentId = "payment_id"
        case createdAt = "created_at"
    }
}

extension Transaction {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(UUID.self, forKey: .id)
        kind = try c.decodeIfPresent(String.self, forKey: .kind) ?? ""
        // Amounts can be fractional (commission = 15% of the fare).
        amountDZD = (try c.decodeIfPresent(Double.self, forKey: .amountDZD)).map { Int($0.rounded()) } ?? 0
        currency = try c.decodeIfPresent(String.self, forKey: .currency)
        paymentId = try c.decodeIfPresent(UUID.self, forKey: .paymentId)
        description = try c.decodeIfPresent(String.self, forKey: .description)
        createdAt = try c.decodeIfPresent(Date.self, forKey: .createdAt)
    }
}
struct TransactionListResponse: Decodable { var data: [Transaction] }
struct PaymentReceiptResponse: Decodable {
    var receiptNumber: String
    var payment: Payment
    var issuedAt: Date?
    enum CodingKeys: String, CodingKey {
        case payment
        case receiptNumber = "receipt_number"
        case issuedAt = "issued_at"
    }
}

struct RatingRequest: Encodable {
    var targetType: String
    var targetId: UUID
    var stars: Int
    var comment: String?
    var idempotencyKey: String?
    enum CodingKeys: String, CodingKey {
        case targetType = "target_type", targetId = "target_id", stars, comment
        case idempotencyKey = "idempotency_key"
    }
}
struct RatingListResponse: Decodable {
    var data: [Rating]
    var averageStars: Double?
    enum CodingKeys: String, CodingKey {
        case data
        case averageStars = "average_stars"
    }
}

struct NotificationListResponse: Decodable {
    var data: [AppNotification]
    var unreadCount: Int
    enum CodingKeys: String, CodingKey {
        case data
        case unreadCount = "unread_count"
    }
}
struct DeviceRegistration: Decodable {
    var deviceId: UUID
    enum CodingKeys: String, CodingKey { case deviceId = "device_id" }
}

struct SupportTicketRequest: Encodable {
    var subject: String
    var category: SupportTicket.Category
    var message: String
    var referenceId: UUID?
    enum CodingKeys: String, CodingKey {
        case subject, category, message
        case referenceId = "reference_id"
    }
}
struct SupportTicketListResponse: Decodable { var data: [SupportTicket] }

struct SyncOperation: Encodable {
    var clientMutationId: String
    var method: String
    var path: String
    var body: [String: JSONValue]?
    var queuedAt: Date?
    enum CodingKeys: String, CodingKey {
        case method, path, body
        case clientMutationId = "client_mutation_id"
        case queuedAt = "queued_at"
    }
}
struct SyncResult: Decodable {
    var clientMutationId: String
    var status: String
    var httpStatus: Int?
    var resourceId: UUID?
    var conflictReason: String?
    enum CodingKeys: String, CodingKey {
        case status
        case clientMutationId = "client_mutation_id"
        case httpStatus = "http_status"
        case resourceId = "resource_id"
        case conflictReason = "conflict_reason"
    }
}
struct SyncQueueRequest: Encodable { var operations: [SyncOperation] }
struct SyncQueueResponse: Decodable { var results: [SyncResult] }
struct ServerSyncRecord: Identifiable, Decodable {
    var id: UUID
    var clientMutationId: String
    var method: String
    var path: String
    var status: String
    var httpStatus: Int?
    var resourceId: UUID?
    var errorMessage: String?
    var createdAt: Date?
    var resolvedAt: Date?
    enum CodingKeys: String, CodingKey {
        case id, method, path, status
        case clientMutationId = "client_mutation_id"
        case httpStatus = "http_status"
        case resourceId = "resource_id"
        case errorMessage = "error_message"
        case createdAt = "created_at"
        case resolvedAt = "resolved_at"
    }
}
struct ServerSyncRecordListResponse: Decodable { var data: [ServerSyncRecord] }

struct OfflineRequestBody: Encodable {
    var phone: String
    var pickup: String
    var dropoff: String
    var vehicleType: VehicleType
    var proposedFare: Int?
    var channel: String
    enum CodingKeys: String, CodingKey {
        case phone, pickup, dropoff, channel
        case vehicleType = "vehicle_type"
        case proposedFare = "proposed_fare"
    }
}

/// A JSON value holder for heterogeneous request bodies (e.g. counter-offer,
/// where `driver_id` is optional). Only the cases used by this client.
enum AnyEncodableValue: Encodable {
    case string(String), int(Int), double(Double), bool(Bool)
    func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .string(let v): try c.encode(v)
        case .int(let v): try c.encode(v)
        case .double(let v): try c.encode(v)
        case .bool(let v): try c.encode(v)
        }
    }
}

// MARK: - BUBU AI chat (`POST /bubu/chat`, `GET /bubu/chat/history`)
// Contract (backend, added in parallel): request
// `{message, language?: "ar"|"dz"|"fr"|"en", ride_id?, parcel_id?}`;
// response `{reply, language, intents, actions, ticket_id, data, created_at}`;
// history `{data: [{id, role: "user"|"bubu", message, language, intent,
// ticket_id, created_at}]}` oldest-first. `data` is an opaque server object,
// decoded as generic JSON so unknown fields never break decoding.

struct BubuChatRequest: Encodable {
    var message: String
    var language: String?
    var rideId: String?
    var parcelId: String?
    enum CodingKeys: String, CodingKey {
        case message, language
        case rideId = "ride_id"
        case parcelId = "parcel_id"
    }
}

struct BubuChatAction: Codable, Equatable {
    var type: String
    var label: String
    var rideId: String?
    var parcelId: String?
    enum CodingKeys: String, CodingKey {
        case type, label
        case rideId = "ride_id"
        case parcelId = "parcel_id"
    }
}

struct BubuChatResponse: Decodable {
    var reply: String
    var language: String?
    var intents: [String]
    var actions: [BubuChatAction]
    var ticketId: String?
    var data: [String: JSONValue]?
    var createdAt: String?
    enum CodingKeys: String, CodingKey {
        case reply, language, intents, actions, data
        case ticketId = "ticket_id"
        case createdAt = "created_at"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        reply = try c.decodeIfPresent(String.self, forKey: .reply) ?? ""
        language = try c.decodeIfPresent(String.self, forKey: .language)
        intents = try c.decodeIfPresent([String].self, forKey: .intents) ?? []
        actions = try c.decodeIfPresent([BubuChatAction].self, forKey: .actions) ?? []
        ticketId = try c.decodeIfPresent(String.self, forKey: .ticketId)
        data = try c.decodeIfPresent([String: JSONValue].self, forKey: .data)
        createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt)
    }
}

struct BubuChatMessage: Identifiable, Decodable, Equatable {
    enum Role: String, Decodable { case user, bubu }
    var id: String
    var role: Role
    var message: String
    var language: String?
    var intent: String?
    var ticketId: String?
    var createdAt: String?
    enum CodingKeys: String, CodingKey {
        case id, role, message, language, intent
        case ticketId = "ticket_id"
        case createdAt = "created_at"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        // The server id may be a UUID string or another string id; decode
        // leniently so a history row never fails the whole list.
        if let uuid = try? c.decode(UUID.self, forKey: .id) {
            id = uuid.uuidString
        } else {
            id = (try? c.decode(String.self, forKey: .id)) ?? UUID().uuidString
        }
        role = try c.decodeIfPresent(Role.self, forKey: .role) ?? .bubu
        message = try c.decodeIfPresent(String.self, forKey: .message) ?? ""
        language = try c.decodeIfPresent(String.self, forKey: .language)
        intent = try c.decodeIfPresent(String.self, forKey: .intent)
        ticketId = try c.decodeIfPresent(String.self, forKey: .ticketId)
        createdAt = try c.decodeIfPresent(String.self, forKey: .createdAt)
    }
}

struct BubuChatHistoryResponse: Decodable {
    var data: [BubuChatMessage]
}

/// Minimal generic JSON value, for opaque server objects such as the
/// `data` field of a BUBU reply. Unknown shapes decode instead of failing.
enum JSONValue: Codable, Equatable {
    case string(String), int(Int), double(Double), bool(Bool), null
    case array([JSONValue]), object([String: JSONValue])
    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null; return }
        if let v = try? c.decode(Bool.self) { self = .bool(v); return }
        if let v = try? c.decode(Int.self) { self = .int(v); return }
        if let v = try? c.decode(Double.self) { self = .double(v); return }
        if let v = try? c.decode(String.self) { self = .string(v); return }
        if let v = try? c.decode([JSONValue].self) { self = .array(v); return }
        if let v = try? c.decode([String: JSONValue].self) { self = .object(v); return }
        self = .null
    }
    func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .string(let v): try c.encode(v)
        case .int(let v): try c.encode(v)
        case .double(let v): try c.encode(v)
        case .bool(let v): try c.encode(v)
        case .null: try c.encodeNil()
        case .array(let v): try c.encode(v)
        case .object(let v): try c.encode(v)
        }
    }
}

extension URLComponents {
    /// Returns a copy with the given query items appended (nil values dropped).
    func applying(query: [String: String]) -> URLComponents {
        var copy = self
        if !query.isEmpty {
            copy.queryItems = query.map { URLQueryItem(name: $0.key, value: $0.value) }
        }
        return copy
    }
}

/// Type-erased Encodable wrapper for the generic request body.
private struct AnyEncodable: Encodable {
    private let encode: (Encoder) throws -> Void
    init(_ value: any Encodable) { encode = { try value.encode(to: $0) } }
    func encode(to encoder: Encoder) throws { try encode(encoder) }
}
