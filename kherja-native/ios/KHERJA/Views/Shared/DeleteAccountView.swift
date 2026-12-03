import SwiftUI

// P64 Delete account (DELETE /users/me with an OTP re-check). NOT VERIFIED (needs macOS).

struct DeleteAccountView: View {
    @StateObject private var vm = AccountViewModel()
    @EnvironmentObject private var appState: AppState
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var monitor = NetworkMonitor.shared

    var body: some View {
        BubuScreen(title: L("account.delete_title")) {
            switch vm.step {
            case .confirm:
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 12) {
                        BubuIcon("warning", size: 44)
                        Text(L("account.delete_explainer")).bubuText(.body)
                        ForEach(["account.delete_erases_profile", "account.delete_erases_places",
                                 "account.delete_erases_sessions", "account.delete_keeps_finance"], id: \.self) { key in
                            Text("• \(L(key))").bubuText(.bodySm)
                        }
                    }
                }
                BubuButton(L("account.delete_continue"), style: .burgundy, enabled: monitor.isOnline, loading: vm.isWorking) {
                    Task { await vm.requestDeletionOTP(phone: appState.currentUser?.phone ?? "") }
                }
            case .otp:
                Text(L("account.delete_otp_prompt")).bubuText(.heading)
                Text(L("auth.otp.prompt")).bubuText(.bodySm)
                OTPBoxes(code: $vm.otpCode).frame(maxWidth: .infinity)
                if let error = vm.errorMessage { BubuNoticeBanner(text: error, status: .danger, icon: "error_circle") }
                BubuButton(L("account.delete_confirm"), style: .burgundy, enabled: vm.otpCode.count == 4, loading: vm.isWorking) {
                    Task {
                        if await vm.deleteAccount() {
                            appState.signOut()
                            dismiss()
                        }
                    }
                }
            case .done:
                SuccessState(title: L("account.delete_done"))
            case .failed:
                ErrorState(title: L("account.delete_failed"), message: vm.errorMessage,
                           retryTitle: L("account.delete_retry")) { vm.reset() }
            }
        }
    }
}
