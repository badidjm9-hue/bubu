import Foundation

/// Account deletion (`DELETE /users/me` with an OTP re-check in the body).
/// Flow: read the confirmation sheet → request a fresh OTP → enter it →
/// delete → sign out on success. The server anonymises the user row,
/// revokes tokens and deletes addresses, devices and OTP codes; anonymised
/// financial records are kept for accounting.
@MainActor
final class AccountViewModel: ObservableObject {
    enum Step { case confirm, otp, done, failed }
    @Published var step: Step = .confirm
    @Published var otpCode = ""
    @Published var errorMessage: String?
    @Published var isWorking = false

    private let api = APIClient.shared

    func requestDeletionOTP(phone: String) async {
        isWorking = true
        defer { isWorking = false }
        do {
            _ = try await api.requestOTP(phone: phone, purpose: "reset")
            step = .otp
            errorMessage = nil
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    /// Deletes the account server-side. Returns true only on a confirmed
    /// server response; the caller signs out on success.
    func deleteAccount() async -> Bool {
        guard otpCode.count == 6 else {
            errorMessage = L("auth.otp.invalid")
            return false
        }
        isWorking = true
        defer { isWorking = false }
        do {
            let response = try await api.deleteAccount(otp: otpCode)
            if response.deleted {
                step = .done
                return true
            }
            step = .failed
            return false
        } catch {
            errorMessage = error.localizedDescription
            step = .failed
            return false
        }
    }

    func reset() {
        step = .confirm
        otpCode = ""
        errorMessage = nil
    }
}
