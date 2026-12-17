import SwiftUI
import Combine

// P08 Login · P09 Registration · P10 OTP verification · P11 Profile creation (+ driver steps, unchanged).
// Wired to AuthViewModel (phone → OTP → profile). No fake "Continue with Google": there is no OAuth client.
// Visual check: NOT VERIFIED (needs macOS).

struct AuthFlowView: View {
    @StateObject private var viewModel = AuthViewModel()
    @StateObject private var driverVM = DriverViewModel()
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel

    private var stepCount: Int {
        switch viewModel.step {
        case .roleChoice, .driverSetup, .driverDocuments: return 4
        default: return 3
        }
    }

    private var stepIndex: Int {
        switch viewModel.step {
        case .signup, .phone: return 0
        case .otp: return 1
        case .profileSetup, .roleChoice, .driverSetup: return 2
        case .driverDocuments: return 3
        }
    }

    var body: some View {
        NavigationStack {
            if !settings.hasSeenOnboarding {
                OnboardingView { settings.hasSeenOnboarding = true }
            } else {
                VStack(spacing: 0) {
                    switch viewModel.step {
                    case .signup:
                        CreateAccountView(viewModel: viewModel, stepCount: stepCount, stepIndex: stepIndex)
                    case .phone:
                        PhoneEntryView(viewModel: viewModel, stepCount: stepCount, stepIndex: stepIndex)
                    case .otp:
                        OTPVerificationView(viewModel: viewModel, stepCount: stepCount, stepIndex: stepIndex) { user in
                            // Drivers with a complete profile go to role choice; everyone else signs straight in.
                            if viewModel.step == .roleChoice { return }
                            appState.signIn(user: user)
                        }
                    case .profileSetup:
                        ProfileSetupView(viewModel: viewModel, stepCount: stepCount, stepIndex: stepIndex) { user in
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
                        // Driver pages V3: the nine-page vehicle wizard replaces the old vehicle form + documents step.
                        // It registers the vehicle (page 4), uploads the certificate photo and the review lists the other
                        // required documents (documents screen). Finishing signs the driver in as PENDING until staff approve.
                        DriverVehicleWizardView(
                            onRegistered: { vehicleType in viewModel.registeredVehicleType = vehicleType },
                            onFinished: {
                                if let user = viewModel.verifiedUser { appState.signIn(user: user) }
                            },
                            onExit: { viewModel.step = .roleChoice })
                        .environmentObject(driverVM)
                    case .driverDocuments:
                        DriverDocumentsView(vehicleType: viewModel.registeredVehicleType) {
                            // Documents submitted for review — sign in now; the driver stays PENDING until approved.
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

// MARK: - Shared auth pieces

/// Step dots replacing the old step track (glass look).
struct AuthStepDots: View {
    let count: Int
    let current: Int

    var body: some View {
        HStack(spacing: 8) {
            ForEach(0..<count, id: \.self) { i in
                Capsule().fill(i <= current ? BubuColor.stageDeep : BubuColor.lavender)
                    .frame(width: i == current ? 26 : 10, height: 8)
            }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(current + 1)/\(count)")
    }
}

/// Role is decided by the app (BUBU vs BUBU Driver), never toggled in auth: this shows which app it is.
private struct AuthRoleSwitch: View {
    @ObservedObject var viewModel: AuthViewModel

    var body: some View {
        HStack(spacing: 8) {
            BubuIcon(AppFlavor.current == .driver ? "directions_car" : "person", size: 18, tint: BubuColor.electric)
            Text(AppFlavor.current == .driver ? L("app.flavor.driver") : L("app.flavor.passenger"))
                .bubuText(.label, color: BubuColor.stageDeep)
            Spacer()
        }
        .accessibilityElement(children: .combine)
    }
}

/// "I am": passenger / driver cards. The role follows the installed app, so the current one is shown selected
/// (violet glass) and the other is informative only.
private struct AuthRoleCards: View {
    var body: some View {
        let isDriver = AppFlavor.current == .driver
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 12) {
                card(icon: "person", title: L("app.flavor.passenger"), on: !isDriver)
                card(icon: "directions_car", title: L("app.flavor.driver"), on: isDriver)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(isDriver ? L("app.flavor.driver") : L("app.flavor.passenger"))
    }

    @ViewBuilder private func card(icon: String, title: String, on: Bool) -> some View {
        // Purple stage: the current app is the chosen thing (lime + deep tick), the other one is lavender.
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        VStack(spacing: 6) {
            BubuIcon(icon, size: 28, tint: BubuColor.stageDeep)
            Text(title).bubuText(.label, color: BubuColor.ink)
        }
        .padding(16)
        .frame(maxWidth: .infinity)
        .background(shape.fill(on ? BubuColor.lime : BubuColor.lavender))
        .overlay(alignment: .topTrailing) {
            if on { BubuSelectionTick(size: 22).padding(8) }
        }
    }
}

private func phoneError(_ phone: String) -> String? {
    let trimmed = phone.trimmingCharacters(in: .whitespaces)
    if trimmed.isEmpty { return nil }
    return AuthService.normalizedPhone(trimmed) == nil ? L("auth.phone.invalid") : nil
}

// MARK: - P09 Registration

struct CreateAccountView: View {
    @ObservedObject var viewModel: AuthViewModel
    var stepCount: Int = 3
    var stepIndex: Int = 0

    var body: some View {
        BubuScreen(showsBack: false) {
            AuthStepDots(count: stepCount, current: stepIndex)
            // Violet board "Inscription": left title, glass pill fields, "JE SUIS" role cards.
            VStack(alignment: .leading, spacing: 4) {
                Text(L("auth.signup.title")).bubuText(.title, color: BubuColor.ink)
                Text(L("auth.signup.subtitle")).bubuText(.body, color: BubuColor.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .bubuEnter(0)
            VStack(spacing: 12) {
                VStack(spacing: 12) {
                    BubuTextField(L("auth.profile.name"), text: $viewModel.fullName, label: L("auth.profile.name"),
                                  leadingIcon: "profile", contentType: .name)
                    BubuTextField("+213 5XX XX XX XX", text: $viewModel.phone, label: L("auth.phone.prompt.short"),
                                  leadingIcon: "phone", error: phoneError(viewModel.phone), keyboard: .phonePad,
                                  contentType: .telephoneNumber)
                    // Optional email — sent only when filled (the server does not store it yet).
                    BubuTextField(L("auth.profile.email"), text: $viewModel.email, label: L("auth.profile.email"),
                                  leadingIcon: "document", keyboard: .emailAddress, contentType: .emailAddress,
                                  noAutocapitalization: true)
                }
            }
            .bubuEnter(1)
            AuthRoleCards().bubuEnter(2)
            if let error = viewModel.errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
            BubuButton(L("auth.signup.submit"), enabled: viewModel.canSignUp, loading: viewModel.isLoading) {
                Task { await viewModel.requestOTP(purpose: "register") }
            }
            BubuTextButton(L("auth.signup.have_account")) { viewModel.step = .phone }
                .frame(maxWidth: .infinity)
        }
    }
}

// MARK: - P08 Login

struct PhoneEntryView: View {
    @ObservedObject var viewModel: AuthViewModel
    var stepCount: Int = 3
    var stepIndex: Int = 0

    var body: some View {
        BubuScreen(showsBack: false) {
            AuthStepDots(count: stepCount, current: stepIndex)
            // Purple stage "Connexion": a small deep stage card with the lime B lockup and the side-view car.
            VStack(spacing: 14) {
                BubuLogoLockup(onStage: true, tile: 40)
                BubuDrivingVehicle(type: .car, width: 150)
            }
            .padding(.vertical, 26)
            .frame(maxWidth: .infinity)
            .background(BubuStageBackground(floorLight: true)
                .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)))
            .accessibilityElement(children: .ignore)
            .accessibilityLabel("BUBU")
            .bubuEnter(0)
            VStack(spacing: 6) {
                Text(L("auth.title")).bubuText(.title, color: BubuColor.ink)
                Text(L("auth.phone.prompt")).bubuText(.body, color: BubuColor.textSecondary)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .bubuEnter(1)
            GlassCard(strong: true) {
                VStack(spacing: 14) {
                    BubuTextField("+213 5XX XX XX XX", text: $viewModel.phone, label: L("auth.phone.prompt.short"),
                                  leadingIcon: "phone", error: phoneError(viewModel.phone), keyboard: .phonePad,
                                  contentType: .telephoneNumber)
                    AuthRoleSwitch(viewModel: viewModel)
                }
            }
            if let error = viewModel.errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
            BubuButton(L("auth.phone.send_otp"), enabled: viewModel.canRequestOTP, loading: viewModel.isLoading) {
                Task { await viewModel.requestOTP(purpose: "login") }
            }
            // Returning users land here from sign-up; new users go back.
            BubuTextButton(L("auth.signup.no_account")) { viewModel.step = .signup }
                .frame(maxWidth: .infinity)
        }
    }
}

// MARK: - P10 OTP verification

/// Four digit boxes backed by one hidden numeric field.
struct OTPBoxes: View {
    @Binding var code: String
    @FocusState private var focused: Bool
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            TextField("", text: $code)
                .keyboardType(.numberPad)
                .textContentType(.oneTimeCode)
                .focused($focused)
                .opacity(0.02)
                .accessibilityLabel(L("auth.otp.title"))
                .onChange(of: code) { _, newValue in
                    // 4 digits only: strip non-digits and truncate pastes.
                    let digits = newValue.filter(\.isNumber)
                    if digits.count > 4 || digits != newValue { code = String(digits.prefix(4)) }
                }
            HStack(spacing: 12) {
                ForEach(0..<4, id: \.self) { i in
                    let chars = Array(code)
                    let digit = i < chars.count ? String(chars[i]) : ""
                    let active = focused && i == min(chars.count, 3)
                    // Focused digit lifts with a navy edge (prototype "Code SMS"); Reduce Motion: no lift.
                    Text(digit.isEmpty ? " " : digit)
                        .bubuText(.title, color: BubuColor.electric)
                        .frame(width: 60, height: 68)
                        // Purple stage "Code SMS": tint boxes, the active one turns white with the lilac ring + glow.
                        .background(RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .fill(active ? Color.white : BubuColor.tint))
                        .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous)
                            .strokeBorder(BubuColor.lavender, lineWidth: 1))
                        .bubuComposerGlowIf(active, radius: 18)
                        .offset(y: active && !reduceMotion ? -2 : 0)
                        .animation(reduceMotion ? nil : BubuMotionKit.state, value: active)
                        .bubuEnter(i)
                }
            }
            .allowsHitTesting(false)
            .accessibilityHidden(true)
        }
        .contentShape(Rectangle())
        .onTapGesture { focused = true }
        .onAppear { focused = true }
    }
}

struct OTPVerificationView: View {
    @ObservedObject var viewModel: AuthViewModel
    var stepCount: Int = 3
    var stepIndex: Int = 1
    var onSignedIn: (User) -> Void
    @State private var resendSeconds = 30
    @State private var timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        BubuScreen(showsBack: false) {
            AuthStepDots(count: stepCount, current: stepIndex)
            BubuOrb(icon: "lock", on: true, size: 64, tint: BubuColor.lime).frame(maxWidth: .infinity).bubuPopIn()
            VStack(spacing: 6) {
                Text(L("auth.otp.title")).bubuText(.title, color: BubuColor.ink)
                Text(L("auth.otp.prompt")).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                // Show the number the code was sent to, so the user can check it.
                if !viewModel.phone.isEmpty {
                    Text(viewModel.phone).bubuText(.label)
                }
            }
            .frame(maxWidth: .infinity)
            OTPBoxes(code: $viewModel.otpCode).frame(maxWidth: .infinity)
            if let error = viewModel.errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
            BubuButton(L("auth.otp.verify"), enabled: viewModel.otpCode.count == 4, loading: viewModel.isLoading) {
                Task {
                    if let user = await viewModel.verifyOTP() { onSignedIn(user) }
                }
            }
            // Resend with a 30 s cooldown, counting down live.
            if resendSeconds > 0 {
                Text(String(format: L("auth.otp.resend_in"), String(format: "00:%02d", resendSeconds)))
                    .bubuText(.bodySm).frame(maxWidth: .infinity)
            } else {
                BubuTextButton(L("auth.otp.resend")) {
                    resendSeconds = 30
                    Task { await viewModel.resendOTP() }
                }
                .frame(maxWidth: .infinity)
            }
            BubuTextButton(L("auth.otp.change_number")) { viewModel.otpCode = ""; viewModel.step = .phone }
                .frame(maxWidth: .infinity)
        }
        .onReceive(timer) { _ in
            if resendSeconds > 0 { resendSeconds -= 1 }
        }
    }
}

// MARK: - P11 Profile creation

struct ProfileSetupView: View {
    @ObservedObject var viewModel: AuthViewModel
    var stepCount: Int = 3
    var stepIndex: Int = 2
    var onSignedIn: (User) -> Void

    var body: some View {
        BubuScreen(showsBack: false) {
            AuthStepDots(count: stepCount, current: stepIndex)
            BubuAvatar(name: viewModel.fullName, size: 96).frame(maxWidth: .infinity).bubuPopIn()
            VStack(spacing: 6) {
                Text(L("auth.profile.title")).bubuText(.title, color: BubuColor.ink)
                Text(L("auth.profile.prompt")).bubuText(.body, color: BubuColor.textSecondary)
            }
            .frame(maxWidth: .infinity)
            GlassCard(strong: true) {
                VStack(spacing: 14) {
                    BubuTextField(L("auth.profile.name"), text: $viewModel.fullName, label: L("auth.profile.name"),
                                  leadingIcon: "profile", contentType: .name)
                    BubuTextField(L("auth.profile.email"), text: $viewModel.email, label: L("auth.profile.email"),
                                  leadingIcon: "document", keyboard: .emailAddress, contentType: .emailAddress,
                                  noAutocapitalization: true)
                }
            }
            if let error = viewModel.errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
            BubuButton(L("auth.profile.continue"), enabled: !viewModel.fullName.isEmpty, loading: viewModel.isLoading) {
                Task {
                    if let user = await viewModel.completeProfile() { onSignedIn(user) }
                }
            }
        }
    }
}
