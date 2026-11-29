import SwiftUI
import UIKit

/// Settings: language AR/FR/EN, BUBU on/off + animations, notifications,
/// saved places, privacy/terms, support, and account deletion.
/// Language change applies via the `locale` environment value in KHERJAApp.
struct SettingsView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var appState: AppState

    var body: some View {
        Form {
            Section(L("settings.language")) {
                Picker(L("settings.language"), selection: $settings.language) {
                    ForEach(Language.allCases) { lang in
                        Text(lang.displayName).tag(lang)
                    }
                }
                .pickerStyle(.segmented)
                .onChange(of: settings.language) { Task { await settings.syncToServer() } }
            }
            Section(L("settings.bubu")) {
                Toggle(L("settings.bubu.enabled"), isOn: $settings.bubuEnabled)
                Toggle(L("settings.bubu.animations"), isOn: Binding(
                    get: { !settings.bubuAnimationsDisabled },
                    set: { settings.bubuAnimationsDisabled = !$0 }))
                if UIAccessibility.isReduceMotionEnabled {
                    Text(L("settings.reduced_motion_on")).font(.footnote).foregroundStyle(.secondary)
                }
            }
            Section(L("settings.notifications")) {
                Toggle(L("settings.notifications.enabled"), isOn: $settings.notificationsEnabled)
                    .onChange(of: settings.notificationsEnabled) { _, enabled in
                        if enabled {
                            Task { await settings.requestNotificationPermission() }
                        }
                        Task { await settings.syncToServer() }
                    }
                Toggle(L("notifications.ride_alerts"), isOn: $settings.rideAlertsEnabled)
                Toggle(L("notifications.parcel_alerts"), isOn: $settings.parcelAlertsEnabled)
                NavigationLink(L("notifications.title")) { NotificationsView() }
            }
            Section(L("settings.places_help")) {
                NavigationLink(L("places.title")) { SavedPlacesView() }
                NavigationLink(L("support.title")) { SupportView() }
            }
            Section(L("settings.legal")) {
                NavigationLink(L("legal.privacy_title")) { PrivacyPolicyView() }
                NavigationLink(L("legal.terms_title")) { TermsView() }
            }
            Section(L("settings.about")) {
                HStack {
                    Text(L("settings.version"))
                    Spacer()
                    Text(AppVersion.current).foregroundStyle(.secondary)
                }
                .accessibilityLabel("\(L("settings.version")) \(AppVersion.current)")
            }
            Section {
                NavigationLink(L("sync.title")) { PendingSyncListView() }
                NavigationLink(L("account.delete_title")) { DeleteAccountView() }
                    .foregroundStyle(KHERJAColor.burgundy)
                Button(L("settings.sign_out"), role: .destructive) { appState.signOut() }
            }
        }
        .navigationTitle(L("settings.title"))
    }
}
