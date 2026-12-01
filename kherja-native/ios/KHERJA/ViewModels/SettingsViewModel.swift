import Foundation
import SwiftUI
import UIKit

/// Settings: language (AR/FR/EN), BUBU on/off + animations, reduced motion.
/// Reduced motion is respected via `UIAccessibility.isReduceMotionEnabled`
/// in BUBUCompanionView; this setting adds a manual override.
@MainActor
final class SettingsViewModel: ObservableObject {
    @AppStorage("kherja.language") var languageRaw: String = Language.arabic.rawValue
    @AppStorage("kherja.bubuEnabled") var bubuEnabled = true
    @AppStorage("kherja.bubuAnimationsDisabled") var bubuAnimationsDisabled = false
    @AppStorage("kherja.notificationsEnabled") var notificationsEnabled = true
    @AppStorage("kherja.rideAlertsEnabled") var rideAlertsEnabled = true
    @AppStorage("kherja.parcelAlertsEnabled") var parcelAlertsEnabled = true
    @AppStorage("kherja.promoNotificationsEnabled") var promoNotificationsEnabled = false
    /// First-launch onboarding (Welcome → Move freely → Food → Parcel →
    /// location permission) shown once, before phone entry.
    @AppStorage("kherja.hasSeenOnboarding") var hasSeenOnboarding = false

    var language: Language {
        get { Language(rawValue: languageRaw) ?? .arabic }
        set { languageRaw = newValue.rawValue }
    }

    var locale: Locale { Locale(identifier: language.localeIdentifier) }
    var layoutDirection: LayoutDirection { language.isRTL ? .rightToLeft : .leftToRight }
    var animationsAllowed: Bool { !bubuAnimationsDisabled && !UIAccessibility.isReduceMotionEnabled }

    /// Pushes language + notification settings to the server
    /// (PATCH /users/me) so they survive a reinstall.
    func syncToServer() async {
        guard APIClient.shared.authToken != nil, NetworkMonitor.shared.isOnline else { return }
        _ = try? await APIClient.shared.updateProfileFields(
            language: language, notificationsEnabled: notificationsEnabled)
    }

    /// Requests notification permission (called when the notifications
    /// toggle is turned on in Settings); registers for remote
    /// notifications and sends the APNs token to the server when granted.
    /// `configure()` only sets the delegate — registration happens here,
    /// after the grant, never before the user opts in.
    func requestNotificationPermission() async {
        guard notificationsEnabled else { return }
        let granted = await PushNotifications.requestPermission()
        if granted {
            PushNotifications.shared.configure()
            UIApplication.shared.registerForRemoteNotifications()
            await PushNotifications.shared.registerPendingToken()
        }
    }
}
