import SwiftUI

// P65 Terms & privacy policy (GET /privacy, /terms). NOT VERIFIED (needs macOS).

struct PrivacyPolicyView: View {
    @StateObject private var vm = LegalViewModel()
    @EnvironmentObject private var settings: SettingsViewModel

    var body: some View {
        LegalDocumentView(title: L("legal.privacy_title"), document: vm.privacy, isLoading: vm.isLoading,
                          errorMessage: vm.errorMessage, onRetry: { Task { await vm.load(.privacy, lang: settings.language) } })
            .task { await vm.load(.privacy, lang: settings.language) }
    }
}

struct TermsView: View {
    @StateObject private var vm = LegalViewModel()
    @EnvironmentObject private var settings: SettingsViewModel

    var body: some View {
        LegalDocumentView(title: L("legal.terms_title"), document: vm.terms, isLoading: vm.isLoading,
                          errorMessage: vm.errorMessage, onRetry: { Task { await vm.load(.terms, lang: settings.language) } })
            .task { await vm.load(.terms, lang: settings.language) }
    }
}

struct LegalDocumentView: View {
    var title: String
    var document: LegalDocument?
    var isLoading: Bool
    var errorMessage: String?
    var onRetry: () -> Void = {}

    var body: some View {
        BubuScreen(title: title) {
            OfflineBanner()
            if let doc = document {
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 10) {
                        Text(doc.title).bubuText(.heading)
                        if let updated = doc.updatedAt {
                            Text("\(L("legal.updated")) \(updated)").bubuText(.caption)
                        }
                        Text(doc.body).bubuText(.body)
                    }
                }
            } else if isLoading {
                SkeletonList(count: 3)
            } else {
                ErrorState(title: L("legal.unavailable"), message: errorMessage, retryTitle: L("common.retry"), onRetry: onRetry)
            }
        }
    }
}
