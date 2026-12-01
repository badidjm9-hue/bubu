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
    /// Role chosen at sign-up (rider by default; driver shows the vehicle
    /// registration step after OTP verification).
    @Published var selectedRole: UserRole = .rider
    /// Driver sub-role chosen on the "Become a driver" screen (DriverRoleChoiceView):
    /// ride driver vs courier. Local only — the server role stays `driver`.
    @Published var selectedDriverRole: DriverRole = .rideDriver
    /// Vehicle type registered by the driver (car first / moto first in
    /// DriverRegisterView); the document list adapts to it.
    @Published var registeredVehicleType: VehicleType = .car
    @Published var step: Step = .phone
    @Published var errorMessage: String?
    @Published var isLoading = false
    /// The user returned by the server on OTP verification — profile
    /// completion patches THIS user, never a locally fabricated one.
    @Published private(set) var verifiedUser: User?

    enum Step { case phone, otp, profileSetup, roleChoice, driverSetup, driverDocuments }

    private let auth = AuthService()

    var canRequestOTP: Bool { AuthService.normalizedPhone(phone) != nil }

    func requestOTP() async {
        isLoading = true; defer { isLoading = false }
        auth.phone = phone
        await auth.requestOTP()
        if case .otpSent = auth.state { step = .otp }
        else if case .error(let msg) = auth.state { errorMessage = msg }
    }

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
