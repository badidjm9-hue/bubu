import SwiftUI

/// Auth flow: onboarding → create account (sign-up) → OTP → profile
/// setup → (drivers) role choice → vehicle registration → document
/// upload → sign-in (PENDING until an admin approves). Returning users
/// use the phone-only login instead of sign-up.
/// Screen names match the Android app (PhoneEntry, OTPVerification, ProfileSetup).
///
/// Premium restyle (Phase 3): soft-blue page background, white form
/// cards, blue-gradient primary pill, frosted secondary pill, BubuType
/// scale. The OTP screen uses the board's 4-box OTP (BubuOTPBoxes).
/// No "Continue with Google": there is no Google OAuth client ID.
struct AuthFlowView: View {
    @StateObject private var viewModel = AuthViewModel()
    @StateObject private var driverVM = DriverViewModel()
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel

    /// Step-track labels for the auth progress (BubuMotion Step Track).
    private var stepLabels: [String] {
        switch viewModel.step {
        case .signup: return [L("auth.step.signup"), L("auth.step.otp"), L("auth.step.profile")]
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
        case .signup: return 0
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
                    case .signup:
                        CreateAccountView(viewModel: viewModel)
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
                .bubuScreenBackground()
            }
        }
    }
}

/// Create your account (board, row 1): Full name / Phone number /
/// Email (optional) / Sign up. Sends a register-purpose OTP
/// (`POST /auth/phone/send-otp`, purpose "register"), then the existing
/// 4-digit OTP verify screen, then profile completion when the server
/// user still has no name. NO "Continue with Google": there is no Google
/// OAuth client ID — a fake Google button is forbidden. Returning users
/// sign in from the phone-only login instead.
struct CreateAccountView: View {
    @ObservedObject var viewModel: AuthViewModel
    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                VStack(spacing: 4) {
                    Text(L("auth.signup.title")).font(BubuType.screenTitle)
                    Text(L("auth.signup.subtitle")).font(BubuType.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                VStack(spacing: BubuSpacing.cardGap) {
                    TextField(L("auth.profile.name"), text: $viewModel.fullName)
                        .textFieldStyle(BubuTextFieldStyle())
                        .textContentType(.name)
                    TextField("+213 5XX XX XX XX", text: $viewModel.phone)
                        .keyboardType(.phonePad).textFieldStyle(BubuTextFieldStyle())
                        .textContentType(.telephoneNumber)
                        .accessibilityLabel(L("auth.phone.prompt"))
                    // Optional email (board signup: Full name / Phone / Email).
                    // Sent as optional `email` in the register request; omitted
                    // when blank. NOTE: the server does not store `email` yet, so
                    // it is ignored server-side until the backend adds it.
                    TextField(L("auth.profile.email"), text: $viewModel.email)
                        .keyboardType(.emailAddress)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                        .textFieldStyle(BubuTextFieldStyle())
                        .textContentType(.emailAddress)
                    Picker(L("auth.role"), selection: $viewModel.selectedRole) {
                        Text(L("profile.role.rider")).tag(UserRole.rider)
                        Text(L("profile.role.driver")).tag(UserRole.driver)
                    }
                    .pickerStyle(.segmented)
                }
                if let error = viewModel.errorMessage {
                    BubuFeedbackView(state: .error, message: error)
                }
                BubuPrimaryButton(label: L("auth.signup.submit"),
                                  action: { Task { await viewModel.requestOTP(purpose: "register") } },
                                  isLoading: viewModel.isLoading,
                                  isEnabled: viewModel.canSignUp)
                BubuSecondaryButton(label: L("auth.signup.have_account")) {
                    viewModel.step = .phone
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("auth.signup.title"))
    }
}

struct PhoneEntryView: View {
    @ObservedObject var viewModel: AuthViewModel
    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                // Phase 3: the legacy BUBUHero art (old BUBU design: white
                // face/belly, burgundy cap) is replaced by the approved
                // `bubu_car_hero` art — same hero as splash/onboarding.
                BubuCarHeroCard()
                    .frame(height: 170)
                Image("BUBULogo").resizable().scaledToFit().frame(width: 200)
                    .accessibilityLabel("BUBU")
                Text(L("auth.phone.prompt")).font(BubuType.body)
                    .multilineTextAlignment(.center)
                VStack(spacing: BubuSpacing.cardGap) {
                    // Stitch P08: the +213 country prefix is a fixed chip
                    // in front of the number field (the number itself is
                    // entered without the prefix).
                    HStack(spacing: 8) {
                        Text("+213")
                            .font(BubuType.section)
                            .foregroundStyle(KHERJAColor.royalBlue)
                            .padding(.horizontal, 12).padding(.vertical, 10)
                            .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                        TextField("+213 5XX XX XX XX", text: $viewModel.phone)
                            .keyboardType(.phonePad).textFieldStyle(BubuTextFieldStyle())
                            .accessibilityLabel(L("auth.phone.prompt"))
                    }
                    Picker(L("auth.role"), selection: $viewModel.selectedRole) {
                        Text(L("profile.role.rider")).tag(UserRole.rider)
                        Text(L("profile.role.driver")).tag(UserRole.driver)
                    }
                    .pickerStyle(.segmented)
                }
                if let error = viewModel.errorMessage {
                    BubuFeedbackView(state: .error, message: error)
                }
                BubuPrimaryButton(label: L("auth.phone.send_otp"),
                                  action: { Task { await viewModel.requestOTP(purpose: "login") } },
                                  isLoading: viewModel.isLoading,
                                  isEnabled: viewModel.canRequestOTP)
                // Returning users land here from sign-up; new users go back.
                BubuSecondaryButton(label: L("auth.signup.no_account")) {
                    viewModel.step = .signup
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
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
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                Text(L("auth.otp.prompt")).font(BubuType.body)
                    .multilineTextAlignment(.center)
                // Board: "Sent via SMS to +213…" — show the number
                // the code was sent to, so the user can check it.
                // Stitch P10 says "6-digit" — the real code is 4 digits
                // (demo 1234), and the prompt already says so.
                if !viewModel.phone.isEmpty {
                    Text(String(format: L("auth.otp.sent_to"), viewModel.phone))
                        .font(BubuType.subheadline).bold()
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                // Board's 4-box OTP (Phase 3): four digit boxes bound to
                // the same `viewModel.otpCode` the verify call reads.
                // Digits only, auto-advance, paste spreads across boxes.
                BubuOTPBoxes(code: $viewModel.otpCode)
                if let error = viewModel.errorMessage {
                    BubuFeedbackView(state: .error, message: error)
                }
                BubuPrimaryButton(label: L("auth.otp.verify"),
                                  action: {
                                      Task {
                                          if let user = await viewModel.verifyOTP() { onSignedIn(user) }
                                      }
                                  },
                                  isLoading: viewModel.isLoading,
                                  // The server requires exactly 4 digits
                                  // (the demo OTP is '1234' — see AuthService).
                                  isEnabled: viewModel.otpCode.count == 4)
                // Resend with a 30 s cooldown, counting down live.
                if resendSeconds > 0 {
                    Text(String(format: L("auth.otp.resend_in"), String(format: "00:%02d", resendSeconds)))
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                } else {
                    BubuSecondaryButton(label: L("auth.otp.resend")) {
                        resendSeconds = 30
                        Task { await viewModel.resendOTP() }
                    }
                    .disabled(viewModel.isLoading)
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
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
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                Text(L("auth.profile.prompt")).font(BubuType.body)
                    .frame(maxWidth: .infinity, alignment: .leading)
                VStack(spacing: BubuSpacing.cardGap) {
                    TextField(L("auth.profile.name"), text: $viewModel.fullName)
                        .textFieldStyle(BubuTextFieldStyle())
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
                        .textFieldStyle(BubuTextFieldStyle())
                }
                BubuPrimaryButton(label: L("auth.profile.continue"),
                                  action: {
                                      Task {
                                          if let user = await viewModel.completeProfile() { onSignedIn(user) }
                                      }
                                  },
                                  isEnabled: !viewModel.fullName.isEmpty)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("auth.profile.title"))
    }
}
