import SwiftUI

/// Privacy policy + terms screens. Both documents come from the server
/// (`GET /privacy`, `GET /terms`) in the current language (AR/FR/EN) and
/// are cached offline, so they stay readable without connectivity.
struct PrivacyPolicyView: View {
    @StateObject private var vm = LegalViewModel()
    @EnvironmentObject private var settings: SettingsViewModel

    var body: some View {
        LegalDocumentView(
            title: L("legal.privacy_title"),
            document: vm.privacy,
            isLoading: vm.isLoading,
            errorMessage: vm.errorMessage)
        .task { await vm.load(.privacy, lang: settings.language) }
    }
}

struct TermsView: View {
    @StateObject private var vm = LegalViewModel()
    @EnvironmentObject private var settings: SettingsViewModel

    var body: some View {
        LegalDocumentView(
            title: L("legal.terms_title"),
            document: vm.terms,
            isLoading: vm.isLoading,
            errorMessage: vm.errorMessage)
        .task { await vm.load(.terms, lang: settings.language) }
    }
}

struct LegalDocumentView: View {
    var title: String
    var document: LegalDocument?
    var isLoading: Bool
    var errorMessage: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            OfflineBanner()
            if let doc = document {
                Text(doc.title).font(.title2).bold()
                if let updated = doc.updatedAt {
                    Text("\(L("legal.updated")) \(updated)")
                        .font(.caption).foregroundStyle(.secondary)
                }
                ScrollView {
                    Text(doc.body).font(.body)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            } else if isLoading {
                ProgressView()
            } else {
                Text(errorMessage ?? L("legal.unavailable"))
                    .font(.subheadline).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            Spacer()
        }
        .padding(BubuSpacing.screen)
        .bubuScreenBackground()
        .navigationTitle(title)
    }
}
