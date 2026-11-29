import Foundation
import UIKit
import UserNotifications

/// APNs plumbing (Phase 2, reworked Phase 8 / P4): sends the device token
/// to `POST /notifications/devices` via `APIClient.registerPushDevice` on
/// sign-in / token refresh, and deregisters it on logout
/// (`DELETE /notifications/devices`).
///
/// PERMISSION TRIGGER (documented): notification permission is requested
/// exactly ONCE, from `AppState.signIn(_:)` — i.e. AFTER onboarding /
/// profile setup, once the user has reached the home screen and seen the
/// app's value — never on a cold launch and never before sign-in.
/// `configure()` deliberately does NOT call
/// `registerForRemoteNotifications()`; registration happens only after the
/// user grants permission (`requestPermissionAfterOnboarding()` or the
/// Settings toggle), so the system prompt is never shown before value.
/// NOTE: APNs delivery cannot be verified on this Linux VM — no Xcode, no
/// device, no APNs sandbox. The wiring is in place; verify the token round
/// trip in Xcode on a real device / simulator with a push entitlement.
final class PushNotifications: NSObject, UNUserNotificationCenterDelegate {
    static let shared = PushNotifications()
    private var pendingToken: String?

    /// The APNs token most recently issued, if any. Kept so logout can
    /// deregister it (`DELETE /notifications/devices`).
    var currentToken: String? { pendingToken }

    /// True once the post-onboarding permission prompt has been shown.
    /// Stored so the prompt is offered exactly once, on first sign-in.
    private static var permissionAsked: Bool {
        get { UserDefaults.standard.bool(forKey: "kherja.notificationPermissionAsked") }
        set { UserDefaults.standard.set(newValue, forKey: "kherja.notificationPermissionAsked") }
    }

    /// Sets the notification-center delegate only. Does NOT register for
    /// remote notifications — that happens only after permission is granted.
    func configure() {
        UNUserNotificationCenter.current().delegate = self
    }

    /// Hex device token from `didRegisterForRemoteNotifications`.
    func didRegister(deviceToken: Data) {
        let token = deviceToken.map { String(format: "%02.2hhx", $0) }.joined()
        pendingToken = token
        Task { await registerPendingToken() }
    }

    func didFailToRegister(error: Error) {
        // Push is best-effort; in-app notifications still work.
        print("[KHERJA] APNs registration failed: \(error.localizedDescription)")
    }

    /// Called on sign-in (and after token refresh): sends the stored APNs
    /// token to the server if we have one and are authenticated.
    func registerPendingToken() async {
        guard let token = pendingToken, APIClient.shared.authToken != nil else { return }
        _ = try? await APIClient.shared.registerPushDevice(token: token)
    }

    /// Post-onboarding permission prompt (see the header comment for the
    /// trigger). Asks once; if granted, registers for remote notifications
    /// and sends the token to the server. If denied, nothing is registered
    /// and in-app notifications remain the only channel.
    func requestPermissionAfterOnboarding() async {
        guard !Self.permissionAsked else { return }
        Self.permissionAsked = true
        guard await Self.requestPermission() else { return }
        // Registration touches UIApplication: main thread only.
        await MainActor.run { UIApplication.shared.registerForRemoteNotifications() }
        await registerPendingToken()
    }

    /// Deregisters the stored APNs token with the server (logout).
    /// Best-effort; the stored token is cleared regardless so a later
    /// sign-in never re-registers a token belonging to the old session.
    func deregisterCurrentToken() async {
        if let token = pendingToken {
            _ = try? await APIClient.shared.deregisterPushDevice(token: token)
        }
        pendingToken = nil
    }

    /// Asks the user for notification permission; returns whether granted.
    static func requestPermission() async -> Bool {
        do {
            return try await UNUserNotificationCenter.current()
                .requestAuthorization(options: [.alert, .badge, .sound])
        } catch { return false }
    }

    // MARK: UNUserNotificationCenterDelegate
    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                willPresent notification: UNNotification) async
    -> UNNotificationPresentationOptions { [.banner, .sound] }
}

/// UIApplicationDelegate adaptor so the @main App struct can receive APNs callbacks.
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,
                     didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        PushNotifications.shared.didRegister(deviceToken: deviceToken)
    }
    func application(_ application: UIApplication,
                     didFailToRegisterForRemoteNotificationsWithError error: Error) {
        PushNotifications.shared.didFailToRegister(error: error)
    }
}
