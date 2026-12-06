import Foundation
import Combine

/// App-wide feature-flag + privacy-consent state (backend v3).
/// Loads `GET /config/capabilities` once at launch; until then everything is available (nothing hidden),
/// so an offline cold start or an endpoint that is down never hides a working feature.
/// The accepted privacy-policy version is stored locally (UserDefaults) and compared to the server's.
/// NOT VERIFIED on a device (no Xcode): behaviour is covered only by the pure rules in Models/BubuV3.swift.
@MainActor
final class CapabilitiesStore: ObservableObject {
    static let shared = CapabilitiesStore()

    @Published private(set) var capabilities: AppCapabilities = .allAvailable
    /// True once the real flags have loaded from the server (before that, defaults hide nothing).
    @Published private(set) var loaded = false

    private let acceptedKey = "bubu.privacyConsentVersion"

    /// The privacy-policy version this device last accepted (nil = never).
    var acceptedPrivacyVersion: String? {
        get { UserDefaults.standard.string(forKey: acceptedKey) }
        set {
            if let v = newValue { UserDefaults.standard.set(v, forKey: acceptedKey) }
            else { UserDefaults.standard.removeObject(forKey: acceptedKey) }
        }
    }

    /// Loads the deployment's real feature flags. Keeps the defaults (hide nothing) when offline or on error.
    func load() async {
        guard NetworkMonitor.shared.isOnline else { return }
        if let caps = try? await APIClient.shared.capabilities() {
            capabilities = caps
            loaded = true
        }
    }

    /// True when the server's current policy version differs from the one stored locally.
    func needsPrivacyConsent(currentVersion: String?) -> Bool {
        ConsentPolicy.needsConsent(acceptedVersion: acceptedPrivacyVersion, currentVersion: currentVersion)
    }
    func markConsentAccepted(version: String) { acceptedPrivacyVersion = version }
}
