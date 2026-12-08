import SwiftUI
import UIKit

// P62 Settings — glass cards instead of the flat Form. NOT VERIFIED (needs macOS).

struct SettingsView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var appState: AppState
    @AppStorage("bubu.splashStyle") private var splashStyle = "aqua"
    @AppStorage("bubu.splashSound") private var splashSound = true
    @AppStorage("bubu.themeStyle") private var themeStyle = "aqua"

    private func toggleRow(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) { Text(title).bubuText(.label) }
            .tint(BubuColor.blue)
            .frame(minHeight: 44)
    }

    var body: some View {
        BubuScreen(title: L("settings.title")) {
            // Language
            SectionHeader(L("settings.language"))
            BubuSegmentedTabs(tabs: Language.allCases.map { $0.displayName },
                              selected: Binding(
                                get: { Language.allCases.firstIndex(of: settings.language) ?? 0 },
                                set: { index in
                                    settings.language = Language.allCases[index]
                                    Task { await settings.syncToServer() }
                                }))
            // Theme: Aqua (default, light) | Night (dark green). Colours are read once at launch, so the change applies after a relaunch.
            SectionHeader(L("settings.theme"))
            BubuSegmentedTabs(tabs: [L("settings.theme.aqua"), L("settings.theme.night")],
                              selected: Binding(
                                get: { themeStyle == "night" ? 1 : 0 },
                                set: { themeStyle = $0 == 1 ? "night" : "aqua" }))
            if (themeStyle == "night") != BubuThemeMode.night {
                Text(L("settings.theme.restart")).bubuText(.caption)
            }
            // Splash style: Aqua (default) | the classic BUBU video; the horn follows the phone's silent switch.
            SectionHeader(L("settings.splash.style"))
            BubuSegmentedTabs(tabs: [L("settings.splash.aqua"), L("settings.splash.classic")],
                              selected: Binding(
                                get: { splashStyle == "classic" ? 1 : 0 },
                                set: { splashStyle = $0 == 1 ? "classic" : "aqua" }))
            if splashStyle == "classic" {
                GlassCard { toggleRow(L("settings.splash.sound"), isOn: $splashSound) }
            }
            // BUBU companion
            SectionHeader(L("settings.bubu"))
            GlassCard {
                VStack(spacing: 4) {
                    toggleRow(L("settings.bubu.enabled"), isOn: $settings.bubuEnabled)
                    toggleRow(L("settings.bubu.animations"), isOn: Binding(
                        get: { !settings.bubuAnimationsDisabled },
                        set: { settings.bubuAnimationsDisabled = !$0 }))
                    if UIAccessibility.isReduceMotionEnabled {
                        Text(L("settings.reduced_motion_on")).bubuText(.caption)
                    }
                }
            }
            // Notifications
            SectionHeader(L("settings.notifications"))
            GlassCard {
                VStack(spacing: 4) {
                    toggleRow(L("settings.notifications.enabled"), isOn: Binding(
                        get: { settings.notificationsEnabled },
                        set: { enabled in
                            settings.notificationsEnabled = enabled
                            if enabled { Task { await settings.requestNotificationPermission() } }
                            Task { await settings.syncToServer() }
                        }))
                    toggleRow(L("notifications.ride_alerts"), isOn: $settings.rideAlertsEnabled)
                    toggleRow(L("notifications.parcel_alerts"), isOn: $settings.parcelAlertsEnabled)
                }
            }
            NavigationLink { NotificationsView() } label: { navRow("notifications", L("notifications.title")) }
                .buttonStyle(BubuPressStyle())
            // Places & help
            SectionHeader(L("settings.places_help"))
            NavigationLink { SavedPlacesView() } label: { navRow("favorites", L("places.title")) }
                .buttonStyle(BubuPressStyle())
            NavigationLink { SupportView() } label: { navRow("support", L("support.title")) }
                .buttonStyle(BubuPressStyle())
            // Legal
            SectionHeader(L("settings.legal"))
            // Backend v3: the privacy policy + consent screen (same /legal/privacy doc shown on first run).
            NavigationLink { PrivacyConsentView(requireAcceptance: false) } label: { navRow("privacy", L("legal.privacy_title")) }
                .buttonStyle(BubuPressStyle())
            NavigationLink { TermsView() } label: { navRow("document", L("legal.terms_title")) }
                .buttonStyle(BubuPressStyle())
            // About
            GlassCard {
                HStack {
                    Text(L("settings.version")).bubuText(.label)
                    Spacer()
                    Text(AppVersion.current).bubuText(.body, color: BubuColor.textSecondary)
                }
                .accessibilityElement(children: .combine)
            }
            NavigationLink { PendingSyncListView() } label: { navRow("offline", L("sync.title")) }
                .buttonStyle(BubuPressStyle())
            NavigationLink { DeleteAccountView() } label: { navRow("trash", L("account.delete_title")) }
                .buttonStyle(BubuPressStyle())
            BubuButton(L("settings.sign_out"), style: .destructive) { appState.signOut() }
        }
    }

    private func navRow(_ icon: String, _ title: String) -> some View {
        HStack(spacing: 12) {
            GlassIconTile(icon, size: BubuSize.iconTileSm)
            Text(title).bubuText(.label)
            Spacer()
            BubuIcon("chevron_right", size: 18, mirror: true)
        }
        .padding(12)
        .frame(maxWidth: .infinity)
        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
    }
}
