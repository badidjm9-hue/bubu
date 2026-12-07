import Foundation

// Offline = local DRAFT only. A draft is what the driver typed (and the proof file) kept on this phone until the
// connection is back; it is never shown as sent, never queued silently, and has no Idempotency-Key (that belongs to a
// real send attempt, see CommissionAttempt). PURE Foundation (compiled by ios/LinuxTests).

struct CommissionDraft: Codable, Equatable {
    var settlementId: String
    var method: String
    var amountText: String
    var reference: String
    /// File name of the proof inside the draft directory (nil = no proof attached yet).
    var proofFileName: String?
    var proofMime: String?
    var savedAt: Double

    /// A draft with nothing worth keeping is dropped instead of stored.
    var isEmpty: Bool {
        amountText.trimmingCharacters(in: .whitespaces).isEmpty && reference.trimmingCharacters(in: .whitespaces).isEmpty
            && proofFileName == nil
    }
}

/// Key-value persistence seam (UserDefaults in the app, a dictionary in the tests).
protocol CommissionDraftBacking {
    func loadData(forKey key: String) -> Data?
    func storeData(_ data: Data?, forKey key: String)
}

struct UserDefaultsDraftBacking: CommissionDraftBacking {
    var defaults: UserDefaults = .standard
    func loadData(forKey key: String) -> Data? { defaults.data(forKey: key) }
    func storeData(_ data: Data?, forKey key: String) {
        if let data = data { defaults.set(data, forKey: key) } else { defaults.removeObject(forKey: key) }
    }
}

final class CommissionDraftStore {
    static let storageKey = "bubu.commission.drafts.v1"

    private let backing: CommissionDraftBacking
    private let proofDirectory: URL?

    init(backing: CommissionDraftBacking, proofDirectory: URL?) {
        self.backing = backing
        self.proofDirectory = proofDirectory
    }

    /// App wiring: UserDefaults for the fields, Application Support/commission-drafts for the proof file.
    static func standard() -> CommissionDraftStore {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
        return CommissionDraftStore(backing: UserDefaultsDraftBacking(),
                                    proofDirectory: base?.appendingPathComponent("commission-drafts", isDirectory: true))
    }

    private func all() -> [String: CommissionDraft] {
        guard let data = backing.loadData(forKey: Self.storageKey),
              let map = try? JSONDecoder().decode([String: CommissionDraft].self, from: data) else { return [:] }
        return map
    }
    private func write(_ map: [String: CommissionDraft]) {
        let data: Data? = map.isEmpty ? nil : (try? JSONEncoder().encode(map))
        backing.storeData(data, forKey: Self.storageKey)
    }
    private func proofURL(_ settlementId: String, _ fileName: String) -> URL? {
        guard let dir = proofDirectory, let safeId = DeepLink.safeId(settlementId) else { return nil }
        return dir.appendingPathComponent("\(safeId)-\(fileName)")
    }

    /// Saves (replaces) the draft of a settlement. `proof` is written to disk; returns false when an empty draft was dropped.
    @discardableResult
    func save(_ draft: CommissionDraft, proof: Data?) -> Bool {
        var draft = draft
        removeProofFile(for: draft.settlementId)
        if let proof = proof, !proof.isEmpty, let mime = draft.proofMime ?? CommissionProof.sniff(proof) {
            let name = CommissionProof.fileName(mime: mime)
            if let url = proofURL(draft.settlementId, name), let dir = proofDirectory {
                try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
                if (try? proof.write(to: url, options: .atomic)) != nil {
                    draft.proofFileName = name
                    draft.proofMime = mime
                } else {
                    draft.proofFileName = nil
                }
            } else {
                draft.proofFileName = nil
            }
        } else {
            draft.proofFileName = nil
        }
        var map = all()
        if draft.isEmpty {
            map[draft.settlementId] = nil
            write(map)
            return false
        }
        map[draft.settlementId] = draft
        write(map)
        return true
    }

    func load(settlementId: String) -> (draft: CommissionDraft, proof: Data?)? {
        guard let draft = all()[settlementId] else { return nil }
        var proof: Data?
        if let name = draft.proofFileName, let url = proofURL(settlementId, name) { proof = try? Data(contentsOf: url) }
        return (draft, proof)
    }

    func hasDraft(settlementId: String) -> Bool { all()[settlementId] != nil }

    func clear(settlementId: String) {
        removeProofFile(for: settlementId)
        var map = all()
        map[settlementId] = nil
        write(map)
    }

    private func removeProofFile(for settlementId: String) {
        guard let draft = all()[settlementId], let name = draft.proofFileName,
              let url = proofURL(settlementId, name) else { return }
        try? FileManager.default.removeItem(at: url)
    }
}
