import Foundation

@MainActor
final class AuthViewModel: ObservableObject {
    @Published var phone = ""
    @Published var otpCode = ""
    @Published var fullName = ""
    /// Optional email from the signup form (board: Full name / Phone /
    /// Email). Sent as optional `email` in the register request; omitted
    /// when blank. NOTE: the server does not store `email` yet — it is
    /// ignored server-side until the backend adds it.
    @Published var email = ""
    /// Role is fixed by the app flavor (two targets): BUBU = rider, BUBU Driver = driver.
    /// The driver app shows the vehicle registration step after OTP verification.
    @Published var selectedRole: UserRole = .rider // one app: everyone signs up as a rider; "Devenir conducteur" registers the driver profile
    /// Driver sub-role chosen on the "Become a driver" screen (DriverRoleChoiceView):
    /// ride driver vs courier. Local only — the server role stays `driver`.
    @Published var selectedDriverRole: DriverRole = .rideDriver
    /// Vehicle type registered by the driver (car first / moto first in
    /// DriverRegisterView); the document list adapts to it.
    @Published var registeredVehicleType: VehicleType = .car
    /// First step is the board's "Create your account" sign-up; returning
    /// users switch to the phone-only login from there (`.phone`).
    @Published var step: Step = .signup
    @Published var errorMessage: String?
    @Published var isLoading = false
    /// The user returned by the server on OTP verification — profile
    /// completion patches THIS user, never a locally fabricated one.
    @Published private(set) var verifiedUser: User?

    enum Step { case signup, phone, otp, profileSetup, roleChoice, driverSetup, driverDocuments }

    private let auth = AuthService()

    var canRequestOTP: Bool { AuthService.normalizedPhone(phone) != nil }
    /// Sign-up needs a name as well as a valid phone (board: Full name /
    /// Phone number / Email (optional) / Sign up).
    var canSignUp: Bool { canRequestOTP && !fullName.trimmingCharacters(in: .whitespaces).isEmpty }

    /// Purpose of the last OTP request — a resend reuses it, so a
    /// sign-up resend stays "register" instead of falling back to "login".
    private var lastOTPPurpose = "login"

    /// "register" for a new sign-up, "login" for a returning user
    /// (the server sends a register-purpose OTP for sign-ups).
    func requestOTP(purpose: String = "login") async {
        lastOTPPurpose = purpose
        isLoading = true; defer { isLoading = false }
        auth.phone = phone
        await auth.requestOTP(purpose: purpose)
        if case .otpSent = auth.state { step = .otp }
        else if case .error(let msg) = auth.state { errorMessage = msg }
    }

    /// Resend with the same purpose as the original request.
    func resendOTP() async { await requestOTP(purpose: lastOTPPurpose) }

    func verifyOTP() async -> User? {
        isLoading = true; defer { isLoading = false }
        auth.otpCode = otpCode
        if let user = await auth.verifyOTP(role: selectedRole,
                                           fullName: fullName.isEmpty ? nil : fullName,
                                           email: email.trimmingCharacters(in: .whitespaces).isEmpty ? nil : email,
                                           language: .arabic) {
            verifiedUser = user
            if user.fullName.isEmpty {
                step = .profileSetup
            } else if user.role == .driver {
                // Driver: choose the role (ride driver / courier) first,
                // then vehicle registration, then documents.
                step = .roleChoice
            } else {
                step = .phone
            }
            return user
        }
        errorMessage = L("auth.otp.invalid")
        return nil
    }

    /// Patches the verified server user with the entered name (and
    /// optional email) (PATCH /users/me). Returns the updated server user.
    func completeProfile() async -> User? {
        guard let base = verifiedUser else { return nil }
        var user = base
        user.fullName = fullName
        user.email = email.trimmingCharacters(in: .whitespaces).isEmpty ? nil : email
        guard NetworkMonitor.shared.isOnline else { return user }
        do {
            let updated = try await APIClient.shared.updateProfile(user)
            verifiedUser = updated
            return updated
        } catch {
            errorMessage = error.localizedDescription
            return nil
        }
    }
}
