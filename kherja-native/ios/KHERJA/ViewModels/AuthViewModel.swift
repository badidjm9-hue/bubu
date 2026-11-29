import Foundation

@MainActor
final class AuthViewModel: ObservableObject {
    @Published var phone = ""
    @Published var otpCode = ""
    @Published var fullName = ""
    /// Role chosen at sign-up (rider by default; driver shows the vehicle
    /// registration step after OTP verification).
    @Published var selectedRole: UserRole = .rider
    @Published var step: Step = .phone
    @Published var errorMessage: String?
    @Published var isLoading = false
    /// The user returned by the server on OTP verification — profile
    /// completion patches THIS user, never a locally fabricated one.
    @Published private(set) var verifiedUser: User?

    enum Step { case phone, otp, profileSetup, driverSetup }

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
                                           language: .arabic) {
            verifiedUser = user
            if user.fullName.isEmpty {
                step = .profileSetup
            } else if user.role == .driver {
                step = .driverSetup
            } else {
                step = .phone
            }
            return user
        }
        errorMessage = L("auth.otp.invalid")
        return nil
    }

    /// Patches the verified server user with the entered name (PATCH
    /// /users/me). Returns the updated server user.
    func completeProfile() async -> User? {
        guard let base = verifiedUser else { return nil }
        var user = base
        user.fullName = fullName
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
