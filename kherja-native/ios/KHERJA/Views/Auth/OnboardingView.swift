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
        BubuBackground {
            VStack(spacing: 0) {
                switch stage {
                case .welcome: welcome
                case .page(let index): page(index)
                case .language: languageStep
                case .permissions: permissionsStep
                }
            }
            .padding(.horizontal, BubuSpace.screen)
            .padding(.bottom, 24)
        }
    }

    private func art(_ name: String, height: CGFloat) -> some View {
        BubuIllustration(name, fill: true)
            .frame(maxWidth: .infinity)
            .frame(height: height)
            .clipped()
            .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
            .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 12, x: 0, y: 8)
            .padding(.top, 24)
    }

    // P03
    private var welcome: some View {
        VStack(spacing: 18) {
            art("photo_splash_city", height: 360)
            Image("BUBULogo").resizable().scaledToFit().frame(width: 160).accessibilityLabel("BUBU")
            Text(L("onboarding.welcome.title")).bubuText(.title).multilineTextAlignment(.center)
            Text(L("onboarding.welcome.subtitle")).bubuText(.body, color: BubuColor.textSecondary)
                .multilineTextAlignment(.center)
            Spacer(minLength: 0)
            BubuButton(L("onboarding.get_started"), trailingIcon: "chevron_right") {
                BubuMotion.animate { stage = .page(0) }
            }
            BubuTextButton(L("auth.title"), action: onFinish)
        }
    }

    // P04–P06
    private func page(_ index: Int) -> some View {
        let info = pages[min(max(index, 0), pages.count - 1)]
        return VStack(spacing: 16) {
            art(info.art, height: 330)
            Text(L(info.titleKey)).bubuText(.title).multilineTextAlignment(.center)
            Text(L(info.subtitleKey)).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
            HStack(spacing: 8) {
                ForEach(0..<pages.count, id: \.self) { i in
                    Capsule().fill(i == index ? BubuColor.navy : BubuColor.outlineVariant)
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
            BubuIcon("language", size: 64).padding(.top, 40)
            Text(L("onboarding.language.title")).bubuText(.title).multilineTextAlignment(.center)
            Text(L("onboarding.language.subtitle")).bubuText(.body, color: BubuColor.textSecondary)
                .multilineTextAlignment(.center)
            ForEach(Language.allCases) { option in
                let selected = option == language
                Button(action: {
                    language = option
                    onLanguageChanged()
                }) {
                    HStack {
                        Text(option.displayName).bubuText(.bodyLg)
                        Spacer()
                        if selected { BubuIcon("check", size: 22, tint: BubuColor.navy) }
                    }
                    .padding(.horizontal, 16)
                    .frame(minHeight: 60)
                    .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous), strong: selected)
                    .overlay(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                        .strokeBorder(selected ? BubuColor.navy : Color.clear, lineWidth: 2))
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
        GlassCard(strong: true) {
            HStack(spacing: 14) {
                GlassIconTile(icon, size: BubuSize.iconTile)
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
