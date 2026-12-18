import SwiftUI

// P03 Welcome introduction · P04 Onboarding: Rides · P05 Onboarding: Delivery · P06 Onboarding: Parcels ·
// P07 Language selection · P12 Permissions (location + notifications).
// Visual check: NOT VERIFIED (needs macOS).

enum OnboardingStage: Equatable {
    case welcome
    case page(Int)      // 0 rides, 1 delivery, 2 parcels
    case language
    case permissions
}

struct OnboardingContent: View {
    @Binding var stage: OnboardingStage
    @Binding var language: Language
    let onLanguageChanged: () -> Void
    let onAllowLocation: () -> Void
    let onAllowNotifications: () -> Void
    let onFinish: () -> Void

    private struct PageInfo {
        let art: String
        let titleKey: String
        let subtitleKey: String
    }

    /// Delivery / parcel pages only exist when that product is in the release (LaunchConfig.delivery).
    private var pages: [PageInfo] {
        var list = [PageInfo(art: "photo_car_road", titleKey: "onboarding.move.title", subtitleKey: "onboarding.move.subtitle")]
        if LaunchConfig.delivery {
            list.append(PageInfo(art: "photo_courier_panel", titleKey: "onboarding.food.title", subtitleKey: "onboarding.food.subtitle"))
            list.append(PageInfo(art: "photo_parcel_panel", titleKey: "onboarding.parcel.title", subtitleKey: "onboarding.parcel.subtitle"))
        }
        return list
    }

    var body: some View {
        if stage == .welcome {
            // Purple stage opening scene (board "Ouverture").
            StageOpeningView(onCreateAccount: { BubuMotion.animate { stage = .page(0) } }, onSignIn: onFinish)
                .transition(.opacity)
        } else {
            BubuBackground {
                VStack(spacing: 0) {
                    switch stage {
                    case .welcome: EmptyView()
                    case .page(let index): page(index)
                    case .language: languageStep
                    case .permissions: permissionsStep
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 24)
            }
        }
    }

    /// Lavender well with the side-view car and motorcycle (replaces the old photo panels).
    private func art(_ name: String, height: CGFloat) -> some View {
        ZStack {
            RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                .fill(LinearGradient(colors: [BubuColor.tint, BubuColor.lavender], startPoint: .top, endPoint: .bottom))
            Ellipse()
                .fill(RadialGradient(colors: [BubuColor.lilac.opacity(0.8), BubuColor.lilac.opacity(0)],
                                     center: .center, startRadius: 0, endRadius: 140))
                .frame(width: 280, height: 140)
            VStack(spacing: 6) {
                BubuDrivingVehicle(type: .car, width: 220)
                BubuMotoSide().frame(width: 150)
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: height)
        .padding(.top, 24)
        .accessibilityHidden(true)
    }

    // P04–P06
    private func page(_ index: Int) -> some View {
        let info = pages[min(max(index, 0), pages.count - 1)]
        return VStack(spacing: 16) {
            art(info.art, height: 330).bubuEnter(0)
            Text(L(info.titleKey)).bubuText(.title, color: BubuColor.ink).multilineTextAlignment(.center).bubuEnter(1)
            Text(L(info.subtitleKey)).bubuText(.bodyLg, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                .bubuEnter(2)
            HStack(spacing: 8) {
                ForEach(0..<pages.count, id: \.self) { i in
                    Capsule().fill(i == index ? BubuColor.stageDeep : BubuColor.lavender)
                        .frame(width: i == index ? 22 : 8, height: 8)
                }
            }
            .opacity(pages.count > 1 ? 1 : 0)
            .accessibilityHidden(true)
            Spacer(minLength: 0)
            BubuButton(L("onboarding.next"), trailingIcon: "chevron_right") {
                BubuMotion.animate { stage = index >= pages.count - 1 ? .language : .page(index + 1) }
            }
            BubuTextButton(L("common.skip")) { BubuMotion.animate { stage = .language } }
        }
    }

    // P07
    private var languageStep: some View {
        VStack(spacing: 16) {
            BubuOrb(icon: "language", on: true, size: 64).padding(.top, 40)
            Text(L("onboarding.language.title")).bubuText(.title, color: BubuColor.ink).multilineTextAlignment(.center)
            Text(L("onboarding.language.subtitle")).bubuText(.body, color: BubuColor.textSecondary)
                .multilineTextAlignment(.center)
            ForEach(Language.allCases) { option in
                let selected = option == language
                Button(action: {
                    language = option
                    onLanguageChanged()
                }) {
                    HStack {
                        Text(option.displayName).bubuText(.bodyLg, color: BubuColor.ink)
                        Spacer()
                        if selected { BubuSelectionTick() }
                    }
                    .padding(.horizontal, 16)
                    .frame(minHeight: 60)
                    .background(RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .fill(selected ? BubuColor.lime : BubuColor.lavender))
                    .bubuSelectionPop(selected)
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityAddTraits(selected ? [.isSelected] : [])
            }
            Spacer(minLength: 0)
            BubuButton(L("onboarding.next"), trailingIcon: "chevron_right") {
                BubuMotion.animate { stage = .permissions }
            }
        }
    }

    // P12
    private var permissionsStep: some View {
        VStack(spacing: 16) {
            Text(L("onboarding.permissions.title")).bubuText(.title).multilineTextAlignment(.center)
                .padding(.top, 40)
            permissionCard(icon: "location_permission", title: L("onboarding.location.title"),
                           body: L("onboarding.location.subtitle"), action: onAllowLocation)
            permissionCard(icon: "bell_permission", title: L("onboarding.notifications.title"),
                           body: L("onboarding.notifications.subtitle"), action: onAllowNotifications)
            Spacer(minLength: 0)
            BubuButton(L("common.continue"), action: onFinish)
            BubuTextButton(L("onboarding.location.not_now"), action: onFinish)
        }
    }

    private func permissionCard(icon: String, title: String, body: String, action: @escaping () -> Void) -> some View {
        BubuWhiteCard(padding: 16) {
            HStack(spacing: 14) {
                BubuOrb(icon: icon, size: 44)
                VStack(alignment: .leading, spacing: 4) {
                    Text(title).bubuText(.label)
                    Text(body).bubuText(.bodySm)
                    BubuTextButton(L("onboarding.location.allow"), action: action)
                }
                Spacer(minLength: 0)
            }
        }
    }
}

/// Purple stage opening (board screen 1): deep stage with the lilac light, the B lockup, a two-line display title,
/// the "Où allez-vous ?" composer (passenger app), the side-view car driving gently, then "Se connecter" (white
/// capsule) and "Créer un compte" (lime rectangle). Blocks rise in 60 ms apart; Reduce Motion: a 150 ms fade.
struct StageOpeningView: View {
    let onCreateAccount: () -> Void
    let onSignIn: () -> Void

    private var isDriver: Bool { false } // one app: the first-run pages are the passenger ones

    var body: some View {
        ZStack {
            BubuStageBackground()
            VStack(spacing: 0) {
                HStack {
                    BubuLogoLockup(onStage: true)
                    Spacer()
                }
                .padding(.top, 14)
                .bubuEnter(0)
                Spacer(minLength: 24)
                BubuDisplayTitle(line1: L(isDriver ? "stage.driver.ready1" : "stage.opening.title1"),
                                 line2: L(isDriver ? "stage.driver.ready2" : "stage.opening.title2"),
                                 size: 44, alignment: .center)
                    .frame(maxWidth: .infinity)
                    .bubuEnter(1)
                if !isDriver {
                    composer
                        .padding(.top, 30)
                        .bubuEnter(2)
                }
                Text(L(isDriver ? "stage.opening.lead_driver" : "stage.opening.lead"))
                    .bubuText(.bodyLg, color: BubuColor.lavender)
                    .multilineTextAlignment(.center)
                    .padding(.top, 20)
                    .bubuEnter(3)
                BubuDrivingVehicle(type: .car, width: 150)
                    .padding(.top, 14)
                    .bubuEnter(4)
                Spacer(minLength: 24)
                HStack(spacing: 10) {
                    BubuButton(L("stage.opening.sign_in"), style: .white, trailingIcon: "arrow_forward", action: onSignIn)
                    BubuButton(L("stage.opening.create_account"), style: .lime, action: onCreateAccount)
                }
                .padding(.bottom, 12)
                .bubuEnter(5)
            }
            .padding(.horizontal, 20)
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    /// Board `.surround` + `.composer`: tapping it starts the sign-up path (booking needs an account first).
    private var composer: some View {
        Button(action: onCreateAccount) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    BubuIcon("search", size: 22, tint: BubuColor.electric)
                    Text(L("home.where_to")).bubuText(.bodyLg, color: BubuColor.textSecondary).lineLimit(1)
                    Spacer(minLength: 0)
                }
                HStack {
                    HStack(spacing: 0) {
                        Text(L("vehicle.car"))
                            .font(BubuFont.font(size: 14, weight: 700, arabic: false))
                            .foregroundColor(.white)
                            .padding(.horizontal, 15).padding(.vertical, 8)
                            .background(Capsule().fill(BubuColor.stageDeep))
                        Text(L("vehicle.motorcycle"))
                            .font(BubuFont.font(size: 14, weight: 700, arabic: false))
                            .foregroundColor(BubuColor.stageDeep)
                            .padding(.horizontal, 15).padding(.vertical, 8)
                    }
                    .padding(4)
                    .background(Capsule().fill(BubuColor.lavender))
                    Spacer(minLength: 8)
                    ZStack {
                        Circle().fill(BubuColor.stageDeep)
                        BubuIcon("arrow_forward", size: 20, tint: .white, mirror: true)
                    }
                    .frame(width: 42, height: 42)
                }
            }
            .padding(16)
            .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(Color.white))
            .bubuComposerGlow(radius: 16)
            .padding(12)
            .bubuStageGlass(RoundedRectangle(cornerRadius: 24, style: .continuous), opacity: 0.16)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L("home.where_to"))
    }
}

/// Wired onboarding: language changes are applied immediately through SettingsViewModel (same store as
/// Settings); permissions use the existing LocationService / PushNotifications helpers.
struct OnboardingView: View {
    var onFinished: () -> Void
    @EnvironmentObject private var settings: SettingsViewModel
    @StateObject private var location = LocationService()
    @State private var stage: OnboardingStage = .welcome

    var body: some View {
        OnboardingContent(
            stage: $stage,
            language: Binding(get: { settings.language }, set: { settings.language = $0 }),
            onLanguageChanged: { Task { await settings.syncToServer() } },
            onAllowLocation: { location.requestPermission() },
            onAllowNotifications: { Task { _ = await PushNotifications.requestPermission() } },
            onFinish: onFinished)
    }
}
