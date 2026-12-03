import SwiftUI
import UIKit

/// Settings: language AR/FR/EN, BUBU on/off + animations, notifications,
/// saved places, privacy/terms, support, and account deletion.
/// Language change applies via the `locale` environment value in KHERJAApp.
///
/// Premium restyle (Phase 3): ScrollView + BubuCard sections instead of
/// Form, BubuListRow navigation, glass toggles. Language is now a proper
/// dedicated screen (LanguageView, below) with the globe art, reached
/// from here — it wires to the same `settings.language` / Localizable
/// mechanism as before (no new localisation plumbing).
struct SettingsView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var appState: AppState

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                BubuSectionHeader(text: L("settings.language"))
                NavigationLink {
                    LanguageView()
                } label: {
                    BubuCard {
                        HStack(spacing: 12) {
                            Image(systemName: "globe")
                                .font(.system(size: 20))
                                .foregroundStyle(KHERJAColor.royalBlue)
                                .frame(width: 40, height: 40)
                                .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(L("settings.language")).font(.system(size: 15, weight: .semibold))
                                Text(settings.language.displayName)
                                    .font(.system(size: 13)).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(.secondary)
                        }
                    }
                }
                .buttonStyle(.plain)

                BubuSectionHeader(text: L("settings.bubu"))
                BubuCard {
                    VStack(spacing: 12) {
                        Toggle(L("settings.bubu.enabled"), isOn: $settings.bubuEnabled)
                        Divider()
                        Toggle(L("settings.bubu.animations"), isOn: Binding(
                            get: { !settings.bubuAnimationsDisabled },
                            set: { settings.bubuAnimationsDisabled = !$0 }))
                        if UIAccessibility.isReduceMotionEnabled {
                            Text(L("settings.reduced_motion_on")).font(.footnote).foregroundStyle(.secondary)
                        }
                    }
                }

                BubuSectionHeader(text: L("settings.notifications"))
                BubuCard {
                    VStack(spacing: 12) {
                        Toggle(L("settings.notifications.enabled"), isOn: $settings.notificationsEnabled)
                            .onChange(of: settings.notificationsEnabled) { _, enabled in
                                if enabled {
                                    Task { await settings.requestNotificationPermission() }
                                }
                                Task { await settings.syncToServer() }
                            }
                        Divider()
                        Toggle(L("notifications.ride_alerts"), isOn: $settings.rideAlertsEnabled)
                        Divider()
                        Toggle(L("notifications.parcel_alerts"), isOn: $settings.parcelAlertsEnabled)
                    }
                }
                NavigationLink(L("notifications.title")) { NotificationsView() }
                    .buttonStyle(BubuSecondaryButtonStyle())

                BubuSectionHeader(text: L("settings.places_help"))
                NavigationLink(L("places.title")) { SavedPlacesView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("support.title")) { SupportView() }
                    .buttonStyle(BubuSecondaryButtonStyle())

                BubuSectionHeader(text: L("settings.legal"))
                NavigationLink(L("legal.privacy_title")) { PrivacyPolicyView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("legal.terms_title")) { TermsView() }
                    .buttonStyle(BubuSecondaryButtonStyle())

                BubuSectionHeader(text: L("settings.about"))
                BubuCard {
                    HStack {
                        Text(L("settings.version"))
                        Spacer()
                        Text(AppVersion.current).foregroundStyle(.secondary)
                    }
                    .accessibilityLabel("\(L("settings.version")) \(AppVersion.current)")
                }

                NavigationLink(L("sync.title")) { PendingSyncListView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("account.delete_title")) { DeleteAccountView() }
                    .buttonStyle(BubuDestructiveButtonStyle())
                BubuDestructiveButton(label: L("settings.sign_out")) { appState.signOut() }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("settings.title"))
    }
}

/// Language selection (Phase 3 — new screen; no standalone screen
/// existed before, only the segmented picker inside Settings).
/// Arabic / French / English, wired to the existing mechanism:
/// `settings.language` (persisted in AppStorage `kherja.language`,
/// applied via the `locale` + `layoutDirection` environment values in
/// KHERJAApp, strings from Localizable.xcstrings via `L()`).
/// Changing the language syncs it to the server like the old picker did.
/// Art: `bubu_language_globe` when the parallel assets builder has
/// delivered it, otherwise the car hero (BubuSafeImage).
struct LanguageView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.dismiss) private var dismiss

    /// Stitch P07: each row shows its writing direction in that
    /// language — English / French left-to-right, Arabic right-to-left.
    private func directionNote(for lang: Language) -> String {
        switch lang {
        case .english: return L("language.direction.en")
        case .french: return L("language.direction.fr")
        case .arabic: return L("language.direction.ar")
        }
    }

    /// Short badge shown on the row (EN / FR / AR).
    private func badge(for lang: Language) -> String {
        switch lang {
        case .english: return "EN"
        case .french: return "FR"
        case .arabic: return "AR"
        }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                BubuSafeImage(name: "bubu_language_globe")
                    .scaledToFit()
                    .frame(height: 180)
                    .accessibilityHidden(true)
                Text(L("settings.language")).font(BubuType.screenTitle)
                Text(L("settings.language.subtitle"))
                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                VStack(spacing: BubuSpacing.cardGap) {
                    ForEach(Language.allCases) { lang in
                        Button {
                            settings.language = lang
                            Task { await settings.syncToServer() }
                        } label: {
                            HStack(spacing: 12) {
                                Text(badge(for: lang))
                                    .font(.system(size: 15, weight: .bold))
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 40, height: 40)
                                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(lang.displayName)
                                        .font(.system(size: 17, weight: .semibold))
                                    Text(directionNote(for: lang))
                                        .font(.system(size: 13)).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if settings.language == lang {
                                    Image(systemName: "checkmark.circle.fill")
                                        .foregroundStyle(KHERJAColor.royalBlue)
                                }
                            }
                            .padding()
                            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                                .stroke(settings.language == lang ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray,
                                        lineWidth: settings.language == lang ? 2 : 1))
                            .bubuSoftShadow()
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("\(lang.displayName) — \(directionNote(for: lang))")
                    }
                }
                // Tapping a row applies the language at once; Continue
                // just goes back (to Settings, or to the flow that opened it).
                BubuPrimaryButton(label: L("common.continue")) { dismiss() }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("settings.language"))
    }
}
