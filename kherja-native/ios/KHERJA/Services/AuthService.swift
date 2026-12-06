import Foundation

/// Phone + OTP authentication.
///
/// The server is the only source of truth for OTPs: there is NO local
/// demo-code fallback (Phase 2, I9 — the old DEBUG `123456` path is deleted).
/// In local dev the server itself returns the demo OTP when `DEMO_OTP=true`
/// (`OtpSentResponse.demoOtp`); the app never invents or accepts a code
/// locally. A real SMS provider must be wired server-side before launch.
@MainActor
final class AuthService: ObservableObject {
    @Published private(set) var state: AuthState = .signedOut
    @Published var phone = ""
    @Published var otpCode = ""

    enum AuthState: Equatable {
        case signedOut, otpSent(phone: String), authenticated(User), error(String)
    }

    private let api = APIClient.shared

    /// Normalises an Algerian phone to E.164 `+213[567]xxxxxxxx`:
    /// `05/06/07…` → `+2135/6/7…`, `213…` → `+213…`, `+213…` kept.
    /// Returns nil when the number is not a valid Algerian mobile.
    nonisolated static func normalizedPhone(_ raw: String) -> String? {
        let digits = raw.filter(\.isNumber)
        let national: String
        if digits.hasPrefix("213") { national = String(digits.dropFirst(3)) }
        else if digits.hasPrefix("0") { national = String(digits.dropFirst()) }
        else { national = digits }
        guard national.count == 9, let first = national.first, "567".contains(first) else { return nil }
        return "+213" + national
    }

    var isValidAlgerianPhone: Bool { Self.normalizedPhone(phone) != nil }

    /// `purpose` is "login" for returning users and "register" for a new
    /// sign-up (the server sends a register-purpose OTP).
    func requestOTP(purpose: String = "login") async {
        guard let normalized = Self.normalizedPhone(phone) else {
            state = .error(L("auth.phone.invalid"))
            return
        }
        phone = normalized
        do {
            _ = try await api.requestOTP(phone: normalized, purpose: purpose)
            state = .otpSent(phone: normalized)
        } catch {
            state = .error(error.localizedDescription)
        }
    }

    /// Verifies the OTP, passing the chosen role / profile so a driver
    /// sign-up goes through the same call (I6). Returns the SERVER user —
    /// never a locally fabricated one. `email` is the optional signup
    /// email, omitted when blank.
    func verifyOTP(role: UserRole? = nil, fullName: String? = nil,
                   email: String? = nil,
                   language: Language? = nil) async -> User? {
        guard let normalized = Self.normalizedPhone(phone) else {
            state = .error(L("auth.phone.invalid"))
            return nil
        }
        phone = normalized
        do {
            let response = try await api.verifyOTP(phone: normalized, code: otpCode,
                                                   role: role, fullName: fullName, email: email,
                                                   language: language)
            api.authToken = response.accessToken
            api.refreshToken = response.refreshToken
            state = .authenticated(response.user)
            await PushNotifications.shared.registerPendingToken()
            return response.user
        } catch {
            state = .error(error.localizedDescription)
            return nil
        }
    }

    /// Server logout first (`POST /auth/logout`), then clears local tokens.
    /// The local sign-out happens even if the server call fails (e.g. the
    /// token already expired) — the user must never be stuck signed in.
    func signOut() async {
        // Deregister the push token first (needs the auth token, best-effort).
        await PushNotifications.shared.deregisterCurrentToken()
        _ = try? await api.logout()
        api.authToken = nil
        api.refreshToken = nil
        state = .signedOut
    }
}
