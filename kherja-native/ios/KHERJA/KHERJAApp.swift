import SwiftUI
import SwiftData
import UIKit

/// BUBU — Algerian ride-hailing + parcel delivery (V1).
/// Entry point. SwiftData is the single persistence store (see Persistence/).
@main
struct KHERJAApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @StateObject private var appState = AppState()
    @StateObject private var settings = SettingsViewModel()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(appState)
                .environmentObject(settings)
                .environment(\.locale, settings.locale)
                // RTL: Arabic layout direction is applied here, not just locale.
                .environment(\.layoutDirection, settings.layoutDirection)
                .onOpenURL { url in appState.handleDeepLink(url) }
                .modelContainer(for: [StoredRide.self, StoredParcel.self, StoredSyncRecord.self, StoredNotification.self,
                                     StoredMeshEnvelope.self])
        }
    }
}

/// Global navigation / session state. Kept deliberately small;
/// feature state lives in the feature ViewModels.
final class AppState: ObservableObject {
    /// `.wrongApp`: the signed-in account belongs to the other app (two targets, contract §5).
    enum Flow { case auth, passenger, driver, wrongApp }
    @Published var flow: Flow = .auth
    @Published var isAuthenticated = false
    @Published var currentUser: User?
    @Published var role: UserRole = .rider
    @Published var showBUBU = true
    /// Active ride / parcel ids, passed into BUBU chat so it has context.
    @Published var activeRideId: String?
    @Published var activeParcelId: String?
    /// Deep link waiting to be routed (`kherja://…`, Phase 5). Set by
    /// `handleDeepLink(_:)` when signed in; the visible tab view consumes
    /// it (switches tab / opens BUBU) and clears it.
    @Published var pendingDeepLink: DeepLink?
    /// Deep link received while signed out — promoted to `pendingDeepLink`
    /// by `signIn(_:)`, never dropped.
    @Published var deferredDeepLink: DeepLink?
    /// Set by the tab views when a `kherja://bubu` link is routed; the
    /// BUBU companion opens the chat sheet and clears it.
    @Published var openBubuChat = false

    /// Routes a `kherja://…` URL: immediately when signed in, deferred
    /// until sign-in otherwise. Unknown schemes / malformed links are ignored.
    func handleDeepLink(_ url: URL) {
        guard let link = DeepLink.parse(url: url) else { return }
        if isAuthenticated {
            pendingDeepLink = link
        } else {
            deferredDeepLink = link
        }
    }

    func signIn(user: User) {
        currentUser = user
        role = user.role
        isAuthenticated = true
        // Each target serves ONE role; the other role sees the wrong-app screen (never the other role's UI).
        if AppFlavor.current.accepts(serverRole: user.role.rawValue) {
            flow = AppFlavor.current == .driver ? .driver : .passenger
        } else {
            flow = .wrongApp
            return
        }
        if let deferred = deferredDeepLink {
            deferredDeepLink = nil
            pendingDeepLink = deferred
        }
        Task { await PushNotifications.shared.registerPendingToken() }
        // Notification permission: once, after onboarding (see
        // PushNotifications.requestPermissionAfterOnboarding).
        Task { await PushNotifications.shared.requestPermissionAfterOnboarding() }
    }

    /// Deregister the push token first (needs the auth token), then server
    /// logout (`POST /auth/logout`), then clears local state. Called from
    /// buttons — the async work runs in a Task.
    func signOut() {
        Task {
            // Deregister first (best-effort); local state clears even if it fails.
            await PushNotifications.shared.deregisterCurrentToken()
            // Server logout next; local state clears even if it fails.
            _ = try? await APIClient.shared.logout()
            APIClient.shared.authToken = nil
            APIClient.shared.refreshToken = nil
            await MainActor.run {
                self.currentUser = nil
                self.isAuthenticated = false
                self.flow = .auth
                self.activeRideId = nil
                self.activeParcelId = nil
            }
        }
    }
}

struct RootView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.modelContext) private var context

    /// Animated splash intro — true only on cold start. RootView is created
    /// once per process launch and its @State survives returning from
    /// background, so the intro never replays on resume.
    @State private var showIntro = true

    var body: some View {
        ZStack {
            Group {
                switch appState.flow {
                case .auth:
                    AuthFlowView()
                case .passenger:
                    #if APP_DRIVER
                    WrongAppView()
                    #else
                    PassengerTabView()
                    #endif
                case .driver:
                    #if APP_DRIVER
                    DriverTabView()
                    #else
                    WrongAppView()
                    #endif
                case .wrongApp:
                    WrongAppView()
                }
            }
            .overlay(alignment: .bottomTrailing) {
                if appState.showBUBU && settings.bubuEnabled && appState.flow != .wrongApp {
                    BUBUCompanionView()
                        .padding()
                        .padding(.bottom, appState.flow == .auth ? 0 : 88)
                }
            }
            if showIntro {
                SplashIntroView { showIntro = false }
                    .zIndex(1)
            }
        }
        .bubuTheme()
        .task {
            // Bind the offline queue on launch: load persisted records and
            // auto-sync if online (I2).
            await OfflineSyncService.shared.bind(context: context)
            PushNotifications.shared.configure()
            // Contracts v2: offline signed PIN confirmations + mesh outbox sync on launch / reconnect.
            DeliveryConfirmationService.shared.start()
            MeshCoordinator.shared.bind(context: context)
        }
    }
}
