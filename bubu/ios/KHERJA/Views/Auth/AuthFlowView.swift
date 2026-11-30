import SwiftUI

/// Auth flow: phone entry → OTP → profile setup.
/// Screen names match the Android app (PhoneEntry, OTPVerification, ProfileSetup).
struct AuthFlowView: View {
    @StateObject private var viewModel = AuthViewModel()
    @EnvironmentObject private var appState: AppState

    var body: some View {
        NavigationStack {
            switch viewModel.step {
            case .phone:
                PhoneEntryView(viewModel: viewModel)
            case .otp:
                OTPVerificationView(viewModel: viewModel) { user in
                    // Drivers with a complete profile go to vehicle
                    // registration; everyone else signs straight in.
                    if viewModel.step == .driverSetup { return }
                    appState.signIn(user: user)
                }
            case .profileSetup:
                ProfileSetupView(viewModel: viewModel) { user in
                    // A driver who just completed their profile still needs
                    // vehicle registration before signing in.
                    if user.role == .driver {
                        viewModel.step = .driverSetup
                    } else {
                        appState.signIn(user: user)
                    }
                }
            case .driverSetup:
                DriverRegisterView(viewModel: viewModel) { user in
                    appState.signIn(user: user)
                }
            }
        }
    }
}

struct PhoneEntryView: View {
    @ObservedObject var viewModel: AuthViewModel
    var body: some View {
        VStack(spacing: 20) {
            Image("BUBUHero").resizable().scaledToFit().frame(height: 140)
                .accessibilityLabel("BUBU")
            Image("BUBULogo").resizable().scaledToFit().frame(width: 200)
                .accessibilityLabel("BUBU")
            Text(L("auth.phone.prompt")).multilineTextAlignment(.center)
            TextField("+213 5XX XX XX XX", text: $viewModel.phone)
                .keyboardType(.phonePad).textFieldStyle(.roundedBorder)
                .accessibilityLabel(L("auth.phone.prompt"))
            Picker(L("auth.role"), selection: $viewModel.selectedRole) {
                Text(L("profile.role.rider")).tag(UserRole.rider)
                Text(L("profile.role.driver")).tag(UserRole.driver)
            }
            .pickerStyle(.segmented)
            if let error = viewModel.errorMessage { Text(error).foregroundStyle(.red) }
            Button(L("auth.phone.send_otp")) {
                Task { await viewModel.requestOTP() }
            }
            .kherjaPrimaryButton()
            .disabled(!viewModel.canRequestOTP || viewModel.isLoading)
            Spacer()
        }
        .padding()
        .navigationTitle(L("auth.title"))
    }
}

struct OTPVerificationView: View {
    @ObservedObject var viewModel: AuthViewModel
    var onSignedIn: (User) -> Void
    var body: some View {
        VStack(spacing: 20) {
            Text(L("auth.otp.prompt")).multilineTextAlignment(.center)
            TextField("••••••", text: $viewModel.otpCode)
                .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                .multilineTextAlignment(.center)
                .accessibilityLabel(L("auth.otp.title"))
            if let error = viewModel.errorMessage { Text(error).foregroundStyle(.red) }
            Button(L("auth.otp.verify")) {
                Task {
                    if let user = await viewModel.verifyOTP() { onSignedIn(user) }
                }
            }
            .kherjaPrimaryButton()
            // The server requires exactly 6 digits.
            .disabled(viewModel.otpCode.count != 6 || viewModel.isLoading)
            Spacer()
        }
        .padding()
        .navigationTitle(L("auth.otp.title"))
    }
}

struct ProfileSetupView: View {
    @ObservedObject var viewModel: AuthViewModel
    var onSignedIn: (User) -> Void
    var body: some View {
        VStack(spacing: 20) {
            Text(L("auth.profile.prompt"))
            TextField(L("auth.profile.name"), text: $viewModel.fullName)
                .textFieldStyle(.roundedBorder)
            Button(L("auth.profile.continue")) {
                Task {
                    if let user = await viewModel.completeProfile() { onSignedIn(user) }
                }
            }
            .kherjaPrimaryButton()
            .disabled(viewModel.fullName.isEmpty)
            Spacer()
        }
        .padding()
        .navigationTitle(L("auth.profile.title"))
    }
}
