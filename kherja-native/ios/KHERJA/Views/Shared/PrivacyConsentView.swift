import SwiftUI

// Privacy consent (backend v3: GET /legal/privacy, POST /users/me/consents). EN/AR/FR.
// Shown on first run / when the accepted version is stale; also reachable from Settings (read-only there).
// Honest: the policy is a DRAFT pending legal review — the UI says so. Accepted version is stored locally
// (CapabilitiesStore) and sent to the server when signed in. NOT VERIFIED on a device (no Xcode).
struct PrivacyConsentView: View {
    /// When true the screen is a consent gate (Accept button); when false it is a read-only view from Settings.
    var requireAcceptance: Bool = true
    var onAccepted: () -> Void = {}
    var onDismiss: (() -> Void)? = nil

    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @Environment(\.dismiss) private var dismiss

    @State private var doc: LegalPrivacyDoc?
    @State private var loading = true
    @State private var saving = false

    private var version: String { doc?.version ?? capabilities.capabilities.privacyPolicyVersion ?? "" }

    var body: some View {
        VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    Text(doc?.title ?? L("privacy.title")).bubuText(.title)
                    if doc?.isDraft ?? false {
                        Text(L("privacy.draft_note")).bubuText(.caption, color: BubuColor.burgundy)
                    }
                    if loading {
                        ProgressView().frame(maxWidth: .infinity).padding(.vertical, 24)
                    } else {
                        Text(doc?.body ?? L("privacy.body")).bubuText(.body, color: BubuColor.textSecondary)
                    }
                    if let urlString = doc?.htmlURL, let url = URL(string: urlString) {
                        Link(L("privacy.read_full"), destination: url).bubuText(.body, color: BubuColor.blue)
                    }
                }
                .padding(BubuSpace.screen)
            }
            if requireAcceptance {
                VStack(spacing: 10) {
                    BubuButton(L("privacy.accept"), loading: saving) { Task { await accept() } }
                    Button(L("common.later")) { (onDismiss ?? { dismiss() })() }
                        .bubuText(.body, color: BubuColor.textSecondary)
                        .frame(minHeight: 44)
                }
                .padding(BubuSpace.screen)
            }
        }
        .bubuPageBackground()
        .task { await loadDoc() }
    }

    private func loadDoc() async {
        loading = true
        doc = try? await APIClient.shared.legalPrivacy(lang: settings.language)
        loading = false
    }

    private func accept() async {
        guard !version.isEmpty else { onAccepted(); return }
        saving = true
        // Store locally first so the gate never blocks on the network; push to the server best-effort.
        capabilities.markConsentAccepted(version: version)
        if APIClient.shared.authToken != nil {
            _ = try? await APIClient.shared.recordConsent(version: version)
        }
        saving = false
        onAccepted()
    }
}
