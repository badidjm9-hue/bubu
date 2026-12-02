import SwiftUI

/// Onboarding (design board, row 1 screen 2): blue car on a sky visual +
/// "Welcome to BuBu" + "Ride, order and deliver with ease" + Get Started,
/// then Allow location access. Shown once, before sign-up, on first launch
/// (`hasSeenOnboarding` in SettingsViewModel). The car visual is
/// `bubu_car_hero` (BUBU driving the blue car, same art as Android's
/// `bubu_car_hero.webp`). No pager: the board's first onboarding screen is
/// the whole flow, and the large empty gap of the old 4-page pager is gone.
struct OnboardingView: View {
    var onFinished: () -> Void
    @State private var showLocation = false
    @StateObject private var location = LocationService()

    var body: some View {
        NavigationStack {
            ZStack {
                LinearGradient(colors: [Color(hex: 0xEAF6FF), Color(hex: 0xBFE0F7)],
                               startPoint: .top, endPoint: .bottom)
                    .ignoresSafeArea()
                if showLocation {
                    // Allow location access (board, row 1 last screen).
                    VStack(spacing: 16) {
                        Spacer()
                        Image(systemName: "location.fill")
                            .font(.system(size: 64))
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("onboarding.location.title")).font(.title2).bold()
                        Text(L("onboarding.location.subtitle"))
                            .font(.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        Spacer()
                        Button(L("onboarding.location.allow")) {
                            location.requestPermission()
                            onFinished()
                        }
                        .kherjaPrimaryButton()
                        .frame(maxWidth: .infinity)
                        Button(L("onboarding.location.not_now")) { onFinished() }
                            .buttonStyle(.bordered)
                    }
                    .padding()
                } else {
                    VStack(spacing: 12) {
                        Spacer()
                        Image("bubu_car_hero").resizable().scaledToFit().frame(maxWidth: 340)
                            .accessibilityLabel("BUBU")
                        Text(L("onboarding.welcome.title")).font(.title).bold()
                            .multilineTextAlignment(.center)
                        Text(L("onboarding.welcome.subtitle"))
                            .font(.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        Spacer()
                        Button(L("onboarding.get_started")) {
                            BubuMotion.animate { showLocation = true }
                        }
                        .kherjaPrimaryButton()
                        .frame(maxWidth: .infinity)
                        .padding(.bottom, 16)
                    }
                    .padding()
                }
            }
        }
    }
}
