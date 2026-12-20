import SwiftUI

// The one screen before sign-in: language, what BUBU is, Continue.
// There is no separate consent step and no carousel — continuing IS the acceptance, exactly as the
// line above the button says, and it is recorded with the policy version the server reports.
// Visual check: NOT VERIFIED (needs macOS).
struct WelcomeView: View {
    var onDone: () -> Void = {}

    @EnvironmentObject private var settings: SettingsViewModel
    @StateObject private var capabilities = CapabilitiesStore.shared
    @AppStorage("bubu.hasChosenLanguage") private var hasChosen = false
    @State private var readingPolicy = false
    @State private var saving = false

    private var policyVersion: String { capabilities.capabilities.privacyPolicyVersion ?? "" }

    var body: some View {
        VStack(spacing: 20) {
            Spacer().frame(height: 40)
            Image("BubuAppLogo")
                .resizable().scaledToFit()
                .frame(width: 64, height: 64)
                .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                .accessibilityHidden(true)

            VStack(spacing: 4) {
                Text(L("language.choose.title")).bubuText(.section)
                Text(L("language.choose.subtitle")).bubuText(.caption, color: BubuColor.textSecondary)
            }

            VStack(spacing: 10) {
                ForEach(Language.allCases) { lang in
                    Button {
                        withAnimation(BubuMotionKit.state) { settings.language = lang }
                        Task { await settings.syncToServer() }
                    } label: {
                        HStack {
                            Text(lang.displayName).bubuText(.section)
                            Spacer()
                            if settings.language == lang {
                                BubuIcon("success_circle", size: 22, tint: BubuColor.ink)
                            }
                        }
                        .padding(.vertical, 14).padding(.horizontal, 18)
                        .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
                        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous),
                                      strong: settings.language == lang)
                    }
                    .buttonStyle(BubuPressStyle())
                }
            }
            .padding(.horizontal, BubuSpace.screen)

            // what the app is, in one line — the three carousel pages collapsed into the sentence that matters
            VStack(alignment: .leading, spacing: 4) {
                Text(L("welcome.value.title")).bubuText(.section)
                Text(L("welcome.value.body")).bubuText(.caption, color: BubuColor.textSecondary)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, BubuSpace.screen)

            Spacer()

            VStack(spacing: 6) {
                Text(L("welcome.legal"))
                    .bubuText(.caption, color: BubuColor.textSecondary)
                    .multilineTextAlignment(.center)
                Button(L("privacy.read_full")) { readingPolicy = true }
                    .bubuText(.caption, color: BubuColor.ink)
                    .frame(minHeight: 44)
                BubuButton(L("common.continue"), loading: saving) { Task { await accept() } }
            }
            .padding(.horizontal, BubuSpace.screen)
            .padding(.bottom, BubuSpace.screen)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .bubuPageBackground()
        .sheet(isPresented: $readingPolicy) {
            NavigationStack { PrivacyConsentView(requireAcceptance: false, onDismiss: { readingPolicy = false }) }
        }
    }

    private func accept() async {
        hasChosen = true
        guard !policyVersion.isEmpty else { onDone(); return }
        saving = true
        // Store locally first so the gate never blocks on the network; push to the server best-effort.
        capabilities.markConsentAccepted(version: policyVersion)
        if APIClient.shared.authToken != nil {
            _ = try? await APIClient.shared.recordConsent(version: policyVersion)
        }
        saving = false
        onDone()
    }
}
