import SwiftUI

/// Delete Account: confirmation sheet explaining exactly what is erased,
/// then an OTP re-check, then `DELETE /users/me`. On success the user is
/// signed out. The server anonymises the user row, revokes tokens and
/// deletes addresses, devices and OTP codes; anonymised financial records
/// are kept for accounting.
struct DeleteAccountView: View {
    @StateObject private var vm = AccountViewModel()
    @EnvironmentObject private var appState: AppState
    @Environment(\.dismiss) private var dismiss
    /// Stitch P64: the user must type DELETE before the delete flow
    /// can continue — the OTP re-check + `DELETE /users/me` still follow.
    @State private var typedConfirmation = ""

    var body: some View {
        // ScrollView: the deletion explainer + OTP steps exceed small
        // screens at large Dynamic Type.
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
            switch vm.step {
            case .confirm:
                Image(systemName: "exclamationmark.triangle.fill")
                    .font(.largeTitle).foregroundStyle(KHERJAColor.burgundy)
                Text(L("account.delete_title")).font(.title2).bold()
                Text(L("account.delete_explainer")).font(.body)
                VStack(alignment: .leading, spacing: 6) {
                    Text("• \(L("account.delete_erases_profile"))")
                    Text("• \(L("account.delete_erases_places"))")
                    Text("• \(L("account.delete_erases_sessions"))")
                    Text("• \(L("account.delete_keeps_finance"))")
                }
                .font(.subheadline).foregroundStyle(.secondary)
                .padding().bubuFormCard()
                // Stitch P64: "Type DELETE to confirm". The button stays
                // disabled until the exact word is typed.
                Text(L("account.delete_type")).font(BubuType.section)
                TextField("DELETE", text: $typedConfirmation)
                    .textFieldStyle(BubuTextFieldStyle())
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
                    .accessibilityLabel(L("account.delete_type"))
                Button(L("account.delete_continue")) {
                    Task {
                        await vm.requestDeletionOTP(phone: appState.currentUser?.phone ?? "")
                    }
                }
                .kherjaPrimaryButton()
                .disabled(vm.isWorking || !NetworkMonitor.shared.isOnline
                          || typedConfirmation != "DELETE")
            case .otp:
                Text(L("account.delete_otp_prompt")).font(.title2).bold()
                Text(L("auth.otp.prompt")).font(.subheadline).foregroundStyle(.secondary)
                // Same 4-box OTP as sign-in (Phase 3), bound to the same
                // `vm.otpCode` the delete call reads.
                BubuOTPBoxes(code: $vm.otpCode)
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
                BubuDestructiveButton(label: L("account.delete_confirm"),
                                      action: {
                                          Task {
                                              if await vm.deleteAccount() {
                                                  appState.signOut()
                                                  dismiss()
                                              }
                                          }
                                      },
                                      isEnabled: !vm.isWorking && vm.otpCode.count == 4)
            case .done:
                Text(L("account.delete_done")).font(.title2).bold()
            case .failed:
                Text(L("account.delete_failed")).font(.title2).bold()
                    .foregroundStyle(KHERJAColor.burgundy)
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(.secondary)
                }
                BubuSecondaryButton(label: L("account.delete_retry")) { vm.reset() }
            }
            Spacer()
            }
        }
        .padding()
        .bubuScreenBackground()
        .navigationTitle(L("account.delete_title"))
    }
}
