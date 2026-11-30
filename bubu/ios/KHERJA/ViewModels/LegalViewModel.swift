import Foundation

/// Privacy policy + terms (`GET /privacy`, `GET /terms`, AR/FR/EN via
/// `?lang=`). Fetched per language and cached in UserDefaults so both
/// documents stay readable offline.
@MainActor
final class LegalViewModel: ObservableObject {
    enum Document: Equatable { case privacy, terms }

    @Published var privacy: LegalDocument?
    @Published var terms: LegalDocument?
    @Published var isLoading = false
    @Published var errorMessage: String?

    private let api = APIClient.shared

    private func cacheKey(_ doc: Document, lang: Language) -> String {
        "kherja.legal.\(doc == .privacy ? "privacy" : "terms").\(lang.rawValue)"
    }

    private func cached(_ doc: Document, lang: Language) -> LegalDocument? {
        guard let data = UserDefaults.standard.data(forKey: cacheKey(doc, lang: lang)),
              let decoded = try? JSONDecoder().decode(LegalDocument.self, from: data) else { return nil }
        return decoded
    }

    func load(_ doc: Document, lang: Language) async {
        // Show the cached copy immediately (Available Offline), then refresh.
        switch doc {
        case .privacy: privacy = cached(doc, lang: lang)
        case .terms: terms = cached(doc, lang: lang)
        }
        guard NetworkMonitor.shared.isOnline else { return }
        isLoading = true
        defer { isLoading = false }
        do {
            let fetched: LegalDocument
            switch doc {
            case .privacy: fetched = try await api.privacy(lang: lang)
            case .terms: fetched = try await api.terms(lang: lang)
            }
            if let data = try? JSONEncoder().encode(fetched) {
                UserDefaults.standard.set(data, forKey: cacheKey(doc, lang: lang))
            }
            switch doc {
            case .privacy: privacy = fetched
            case .terms: terms = fetched
            }
            errorMessage = nil
        } catch {
            errorMessage = error.localizedDescription
        }
    }
}
