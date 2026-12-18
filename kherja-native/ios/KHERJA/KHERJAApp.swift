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
    @StateObject private var capabilities = CapabilitiesStore.shared

    init() {
        // Night theme must be decided before any BubuColor is read.
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(appState)
                .environmentObject(settings)
                .environmentObject(capabilities)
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
    /// The side the app is on (passenger or driver); mirrors AppFlavor.current so views refresh when it changes.
    @Published var side: AppFlavor = AppFlavor.current
    /// True while the signed-in rider is registering as a driver ("Devenir conducteur").
    @Published var showBecomeDriver = false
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

    private static let cachedUserKey = "kherja.cachedUser"

    /// Keeps a copy of the signed-in user (Keychain) so the next cold start can open the app at once.
    private func cacheUser(_ user: User) {
        if let data = try? JSONEncoder().encode(user), let json = String(data: data, encoding: .utf8) {
            KeychainStore.set(json, for: Self.cachedUserKey)
        }
    }

    /// Cold start: the tokens survive the app being closed, so restore the session instead of showing the sign-in again.
    /// Opens from the cached user at once, then re-checks with the server. The session ends only when the server rejects the
    /// refresh token; being offline or a server that is waking up never signs the user out.
    @MainActor func restoreSession() async {
        guard !isAuthenticated, APIClient.shared.refreshToken != nil else { return }
        if let json = KeychainStore.get(Self.cachedUserKey), let data = json.data(using: .utf8),
           let cached = try? JSONDecoder().decode(User.self, from: data) {
            signIn(user: cached)
            do {
                let fresh = try await APIClient.shared.myProfile()
                cacheUser(fresh)
                currentUser = fresh
            } catch APIError.unauthorized {
                endLocalSession()
            } catch {
                // offline / timeout / 5xx: keep the session
            }
            return
        }
        var wait: UInt64 = 2_000_000_000
        for _ in 0..<5 {
            do {
                let user = try await APIClient.shared.myProfile()
                signIn(user: user)
                return
            } catch APIError.unauthorized {
                endLocalSession()
                return
            } catch {
                try? await Task.sleep(nanoseconds: wait)
                wait = min(wait * 2, 15_000_000_000)
            }
        }
    }

    /// The server ended the session: clear everything locally, without calling the server.
    @MainActor private func endLocalSession() {
        APIClient.shared.authToken = nil
        APIClient.shared.refreshToken = nil
        KeychainStore.set(nil, for: Self.cachedUserKey)
        currentUser = nil
        isAuthenticated = false
        flow = .auth
        activeRideId = nil
        activeParcelId = nil
    }

    func signIn(user: User) {
        currentUser = user
        role = user.role
        isAuthenticated = true
        cacheUser(user)
        // One app, two sides: a driver account opens on the side it last used, a rider account on the passenger side.
        let openSide = AppFlavor.sideAfterSignIn(serverRole: user.role.rawValue)
        side = openSide
        flow = openSide == .driver ? .driver : .passenger
        if let deferred = deferredDeepLink {
            deferredDeepLink = nil
            pendingDeepLink = deferred
        }
        Task { await PushNotifications.shared.registerPendingToken() }
        // Notification permission: once, after onboarding (see
        // PushNotifications.requestPermissionAfterOnboarding).
        Task { await PushNotifications.shared.requestPermissionAfterOnboarding() }
    }

    /// The switch button: the passenger side or the driver side of the same account. A rider who is not a driver yet starts registration.
    @MainActor func requestSwitch(toDriver: Bool) {
        if toDriver {
            if let user = currentUser, AppFlavor.hasDriverProfile(serverRole: user.role.rawValue) { switchSide(to: .driver) }
            else { showBecomeDriver = true }
        } else {
            switchSide(to: .passenger)
        }
    }

    @MainActor func switchSide(to newSide: AppFlavor) {
        AppFlavor.setCurrent(newSide)
        side = newSide
        flow = newSide == .driver ? .driver : .passenger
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
            KeychainStore.set(nil, for: Self.cachedUserKey)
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
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @Environment(\.modelContext) private var context

    /// Animated splash intro — true only on cold start. RootView is created
    /// once per process launch and its @State survives returning from
    /// background, so the intro never replays on resume.
    @State private var showIntro = true
    @State private var classicSplashFailed = false
    @AppStorage("bubu.splashStyle") private var splashStyle = "aqua"
    @AppStorage("bubu.splashSound") private var splashSound = true
    @Environment(\.accessibilityReduceMotion) private var reduceMotionForSplash
    /// First-run language chooser, shown once before anything else (persisted in @AppStorage).
    @AppStorage("bubu.hasChosenLanguage") private var hasChosenLanguage = false
    /// Consent accepted this session (so it does not re-appear after the user taps Accept).
    @State private var consentAccepted = false

    /// Backend v3: show the privacy consent gate when the server's current policy version differs from
    /// the one stored locally. Unknown version (endpoint down / old server) -> no gate.
    private var needsConsent: Bool {
        !consentAccepted
        && capabilities.needsPrivacyConsent(currentVersion: capabilities.capabilities.privacyPolicyVersion)
    }

    var body: some View {
        ZStack {
            Group {
                switch appState.flow {
                case .auth:
                    AuthFlowView()
                case .passenger:
                    PassengerTabView()
                case .driver:
                    DriverTabView()
                case .wrongApp:
                    WrongAppView()
                }
            }
            // BUBU AI entry (PASSENGER app only, strict `bubu_ai == true`) now lives in PassengerTabView: the home tab
            // shows the floating "BUBU AI" capsule over the map, the other tabs keep the round AIFab.
            if showIntro {
                // Purple stage: the "curtain up" splash is the default for everyone. The classic video intro
                // (ClassicSplashView, Settings > Splash style) is kept in code but no longer offered.
                SplashIntroView {
                    withAnimation(reduceMotionForSplash ? BubuStageMotion.reducedFade : BubuStageMotion.stage(0.36)) {
                        showIntro = false
                    }
                }
                .transition(.opacity)
                .zIndex(3)
            } else if !hasChosenLanguage {
                LanguageChooserView(firstRun: true) { hasChosenLanguage = true }
                    .transition(.opacity)
                    .zIndex(2)
            } else if needsConsent {
                PrivacyConsentView(onAccepted: { consentAccepted = true })
                    .transition(.opacity)
                    .zIndex(1)
            }
        }
        .bubuTheme()
        .fullScreenCover(isPresented: $appState.showBecomeDriver) {
            BecomeDriverFlowView()
        }
        .task {
            // Restore the stored session first, so a closed-and-reopened app does not ask to sign in again.
            await appState.restoreSession()
        }
        .task {
            // Bind the offline queue on launch: load persisted records and
            // auto-sync if online (I2).
            await OfflineSyncService.shared.bind(context: context)
            // Backend v3: load real feature flags so the UI can hide what this deployment does not offer.
            await CapabilitiesStore.shared.load()
            PushNotifications.shared.configure()
            // Contracts v2: offline signed PIN confirmations + mesh outbox sync on launch / reconnect.
            DeliveryConfirmationService.shared.start()
            MeshCoordinator.shared.bind(context: context)
        }
    }
}
