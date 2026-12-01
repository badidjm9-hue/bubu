import SwiftUI

/// Onboarding (design board, row 1): Welcome to BuBu → Move freely →
/// Delicious food → Send anything, then Allow location access.
/// Shown once, before phone entry, on first launch (`hasSeenOnboarding`
/// in SettingsViewModel). Uses the BUBU hero art + BU logo already in
/// the asset catalog; pages slide with BubuMotion screen transitions.
struct OnboardingView: View {
    var onFinished: () -> Void
    @State private var page = 0
    @State private var showLocation = false
    @StateObject private var location = LocationService()

    private var pages: [(titleKey: String, subtitleKey: String, systemImage: String)] {
        [
            ("onboarding.welcome.title", "onboarding.welcome.subtitle", "car.fill"),
            ("onboarding.move.title", "onboarding.move.subtitle", "bicycle"),
            ("onboarding.food.title", "onboarding.food.subtitle", "fork.knife"),
            ("onboarding.parcel.title", "onboarding.parcel.subtitle", "shippingbox.fill"),
        ]
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 24) {
                if showLocation {
                    // Allow location access (board, row 1 last screen).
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
                    Button(L("onboarding.location.not_now")) { onFinished() }
                        .buttonStyle(.bordered)
                    Spacer()
                } else {
                    Spacer()
                    Image("BUBUHero").resizable().scaledToFit().frame(height: 180)
                        .accessibilityLabel("BUBU")
                    Image("BUBULogo").resizable().scaledToFit().frame(width: 160)
                        .accessibilityLabel("BUBU")
                    VStack(spacing: 8) {
                        Image(systemName: pages[page].systemImage)
                            .font(.largeTitle).foregroundStyle(KHERJAColor.royalBlue)
                        Text(L(pages[page].titleKey)).font(.title2).bold()
                            .multilineTextAlignment(.center)
                        Text(L(pages[page].subtitleKey)).font(.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    }
                    .transition(BubuMotion.fadeScale)
                    .id(page)
                    BubuStepTrack(steps: pages.map { L($0.titleKey) }, current: page)
                    Spacer()
                    Button(page == pages.count - 1
                           ? L("onboarding.get_started") : L("onboarding.next")) {
                        if page == pages.count - 1 {
                            BubuMotion.animate { showLocation = true }
                        } else {
                            BubuMotion.animate { page += 1 }
                        }
                    }
                    .kherjaPrimaryButton()
                    Spacer()
                }
            }
            .padding()
            .navigationTitle("BUBU")
        }
    }
}
