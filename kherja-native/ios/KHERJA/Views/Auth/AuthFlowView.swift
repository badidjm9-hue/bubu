import SwiftUI

/// Auth flow: onboarding → phone entry → OTP → profile setup →
/// (drivers) role choice → vehicle registration → document upload →
/// sign-in (PENDING until an admin approves).
/// Screen names match the Android app (PhoneEntry, OTPVerification, ProfileSetup).
struct AuthFlowView: View {
    @StateObject private var viewModel = AuthViewModel()
    @StateObject private var driverVM = DriverViewModel()
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel

    /// Step-track labels for the auth progress (BubuMotion Step Track).
    private var stepLabels: [String] {
        switch viewModel.step {
        case .phone: return [L("auth.step.phone"), L("auth.step.otp"), L("auth.step.profile")]
        case .otp: return [L("auth.step.phone"), L("auth.step.otp"), L("auth.step.profile")]
        case .profileSetup: return [L("auth.step.phone"), L("auth.step.otp"), L("auth.step.profile")]
        case .roleChoice: return [L("auth.step.phone"), L("auth.step.otp"), L("driver.role.title"), L("driver.documents.title")]
        case .driverSetup: return [L("auth.step.phone"), L("auth.step.otp"), L("driver.role.title"), L("driver.documents.title")]
        case .driverDocuments: return [L("auth.step.phone"), L("auth.step.otp"), L("driver.role.title"), L("driver.documents.title")]
        }
    }

    private var stepIndex: Int {
        switch viewModel.step {
        case .phone: return 0
        case .otp: return 1
        case .profileSetup: return 2
        case .roleChoice: return 2
        case .driverSetup: return 2
        case .driverDocuments: return 3
        }
    }

    var body: some View {
        NavigationStack {
            if !settings.hasSeenOnboarding {
                OnboardingView { settings.hasSeenOnboarding = true }
            } else {
                VStack(spacing: 0) {
                    BubuStepTrack(steps: stepLabels, current: stepIndex)
                        .padding(.top, 8)
                    switch viewModel.step {
                    case .phone:
                        PhoneEntryView(viewModel: viewModel)
                    case .otp:
                        OTPVerificationView(viewModel: viewModel) { user in
                            // Drivers with a complete profile go to role
                            // choice; everyone else signs straight in.
                            if viewModel.step == .roleChoice { return }
                            appState.signIn(user: user)
                        }
                    case .profileSetup:
                        ProfileSetupView(viewModel: viewModel) { user in
                            // A driver who just completed their profile
                            // chooses their role next.
                            if user.role == .driver {
                                viewModel.step = .roleChoice
                            } else {
                                appState.signIn(user: user)
                            }
                        }
                    case .roleChoice:
                        DriverRoleChoiceView { role in
                            viewModel.selectedDriverRole = role
                            viewModel.step = .driverSetup
                        }
                    case .driverSetup:
                        DriverRegisterView(viewModel: viewModel) { vehicleType in
                            viewModel.registeredVehicleType = vehicleType
                            viewModel.step = .driverDocuments
                        }
                    case .driverDocuments:
                        DriverDocumentsView(vehicleType: viewModel.registeredVehicleType) {
                            // Documents submitted for review — sign in now;
                            // the driver stays PENDING (cannot go online)
                            // until an admin approves.
                            if let user = viewModel.verifiedUser {
                                appState.signIn(user: user)
                            }
                        }
                        .environmentObject(driverVM)
                    }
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
    /// Resend cooldown (board: "Resend code (00:30)").
    @State private var resendSeconds = 30
    @State private var timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        VStack(spacing: 20) {
            Text(L("auth.otp.prompt")).multilineTextAlignment(.center)
            TextField("••••", text: $viewModel.otpCode)
                .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                .multilineTextAlignment(.center)
                .accessibilityLabel(L("auth.otp.title"))
                .onChange(of: viewModel.otpCode) { _, newValue in
                    // 4 digits only: strip non-digits and truncate pastes.
                    let digits = newValue.filter(\.isNumber)
                    if digits.count > 4 || digits != newValue {
                        viewModel.otpCode = String(digits.prefix(4))
                    }
                }
            if let error = viewModel.errorMessage { Text(error).foregroundStyle(.red) }
            Button(L("auth.otp.verify")) {
                Task {
                    if let user = await viewModel.verifyOTP() { onSignedIn(user) }
                }
            }
            .kherjaPrimaryButton()
            // The server requires exactly 4 digits (the board shows 4
            // boxes; the demo OTP is '1234' — see AuthService).
            .disabled(viewModel.otpCode.count != 4 || viewModel.isLoading)
            // Resend with a 30 s cooldown, counting down live.
            if resendSeconds > 0 {
                Text(String(format: L("auth.otp.resend_in"), String(format: "00:%02d", resendSeconds)))
                    .font(.subheadline).foregroundStyle(.secondary)
            } else {
                Button(L("auth.otp.resend")) {
                    resendSeconds = 30
                    Task { await viewModel.requestOTP() }
                }
                .buttonStyle(.bordered)
                .disabled(viewModel.isLoading)
            }
            Spacer()
        }
        .padding()
        .navigationTitle(L("auth.otp.title"))
        .onReceive(timer) { _ in
            if resendSeconds > 0 { resendSeconds -= 1 }
        }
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
            // Optional email (board signup: Full name / Phone / Email).
            // Sent as optional `email` in the register request; omitted
            // when blank. No verification and NO "Continue with Google":
            // there is no Google OAuth client — a fake Google button is
            // forbidden. NOTE: the server does not store `email` yet, so
            // it is ignored server-side until the backend adds it.
            TextField(L("auth.profile.email"), text: $viewModel.email)
                .keyboardType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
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
