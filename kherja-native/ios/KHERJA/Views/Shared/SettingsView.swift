import SwiftUI
import UIKit

// P62 Settings — glass cards instead of the flat Form. NOT VERIFIED (needs macOS).

struct SettingsView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var appState: AppState
    @AppStorage("bubu.splashStyle") private var splashStyle = "aqua"
    @AppStorage("bubu.splashSound") private var splashSound = true

    private func toggleRow(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) { Text(title).bubuText(.label) }
            .tint(BubuColor.navy)
            .frame(minHeight: 44)
    }

    var body: some View {
        BubuScreen(title: L("settings.title")) {
            // Language
            BubuCapsLabel(L("settings.language"))
            BubuSegmentedTabs(tabs: Language.allCases.map { $0.displayName },
                              selected: Binding(
                                get: { Language.allCases.firstIndex(of: settings.language) ?? 0 },
                                set: { index in
                                    settings.language = Language.allCases[index]
                                    Task { await settings.syncToServer() }
                                }))
            // Splash style picker hidden: the purple stage "curtain up" splash is the default for everyone
            // (RootView no longer reads `bubu.splashStyle`; ClassicSplashView stays in code, unreferenced).
            // BUBU companion
            BubuCapsLabel(L("settings.bubu"))
            BubuWhiteCard {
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
            BubuCapsLabel(L("settings.notifications"))
            BubuWhiteCard {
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
            BubuCapsLabel(L("settings.places_help"))
            NavigationLink { SavedPlacesView() } label: { navRow("favorites", L("places.title")) }
                .buttonStyle(BubuPressStyle())
            NavigationLink { SupportView() } label: { navRow("support", L("support.title")) }
                .buttonStyle(BubuPressStyle())
            // Legal
            BubuCapsLabel(L("settings.legal"))
            // Backend v3: the privacy policy + consent screen (same /legal/privacy doc shown on first run).
            NavigationLink { PrivacyConsentView(requireAcceptance: false) } label: { navRow("privacy", L("legal.privacy_title")) }
                .buttonStyle(BubuPressStyle())
            NavigationLink { TermsView() } label: { navRow("document", L("legal.terms_title")) }
                .buttonStyle(BubuPressStyle())
            // About
            BubuWhiteCard {
                HStack {
                    Text(L("settings.version")).bubuText(.label)
                    Spacer()
                    Text(AppVersion.current).bubuText(.body, color: BubuColor.textSecondary)
                }
                .accessibilityElement(children: .combine)
            }
            if LaunchConfig.offline {
                NavigationLink { PendingSyncListView() } label: { navRow("offline", L("sync.title")) }
                    .buttonStyle(BubuPressStyle())
            }
            NavigationLink { DeleteAccountView() } label: { navRow("trash", L("account.delete_title")) }
                .buttonStyle(BubuPressStyle())
            // Sign-out: tint row with danger text (no grey shadow).
            Button(action: { appState.signOut() }) {
                Text(L("settings.sign_out")).bubuText(.label, color: BubuColor.danger)
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(BubuColor.tint))
                    .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(BubuColor.lavender, lineWidth: 1))
            }
            .buttonStyle(BubuPressStyle())
        }
    }

    private func navRow(_ icon: String, _ title: String) -> some View {
        // Board row: tint card, lavender edge, lavender icon circle, bold title, arrow.
        HStack(spacing: 12) {
            BubuOrb(icon: icon, size: 36)
            Text(title).bubuText(.label, color: BubuColor.ink)
            Spacer()
            BubuIcon("arrow_forward", size: 20, tint: BubuColor.textSecondary, mirror: true)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity)
        .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(BubuColor.tint))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(BubuColor.lavender, lineWidth: 1))
    }
}
