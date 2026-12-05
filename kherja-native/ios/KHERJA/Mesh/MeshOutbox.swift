import Foundation
import SwiftData

/// Durable mesh storage (SwiftData, iOS 17): this device's own envelopes (outbox, with the originator state machine
/// snapshot) and envelopes carried for others (held, until expiry or synced). Survives app restarts and termination;
/// pending items sync on reconnect (`POST /mesh/sync`). NOT VERIFIED (needs macOS): SwiftData schema/migration.
@Model
final class StoredMeshEnvelope {
    @Attribute(.unique) var messageId: String
    var requestId: String
    var messageTypeRaw: String
    /// JSON of the MeshEnvelope exactly as sent/received (wire format).
    var envelopeJSON: Data
    /// JSON of MeshRequestSnapshot (own items only).
    var snapshotJSON: Data?
    var isOwn: Bool
    var receivedFromPeer: String?
    var forMe: Bool
    /// pending | synced | rejected (server result for carried/own envelopes).
    var syncStateRaw: String
    var expiresAt: Int64
    var createdAt: Date

    init(envelope: MeshEnvelope, isOwn: Bool, receivedFromPeer: String?, forMe: Bool, snapshot: MeshRequestSnapshot?) {
        messageId = envelope.messageId
        requestId = envelope.requestId
        messageTypeRaw = envelope.messageType.rawValue
        envelopeJSON = (try? envelope.jsonData()) ?? Data()
        snapshotJSON = snapshot.flatMap { try? JSONEncoder().encode($0) }
        self.isOwn = isOwn
        self.receivedFromPeer = receivedFromPeer
        self.forMe = forMe
        syncStateRaw = "pending"
        expiresAt = envelope.expiresAtUtc
        createdAt = Date()
    }

    var envelope: MeshEnvelope? { try? MeshEnvelope.decode(envelopeJSON) }

    var snapshot: MeshRequestSnapshot? {
        get { snapshotJSON.flatMap { try? JSONDecoder().decode(MeshRequestSnapshot.self, from: $0) } }
        set { snapshotJSON = newValue.flatMap { try? JSONEncoder().encode($0) } }
    }
}

/// Thin store over a ModelContext (main actor; MeshCoordinator owns it).
@MainActor
struct MeshOutboxStore {
    let context: ModelContext

    func all() -> [StoredMeshEnvelope] {
        (try? context.fetch(FetchDescriptor<StoredMeshEnvelope>(sortBy: [SortDescriptor(\.createdAt)]))) ?? []
    }

    func get(_ messageId: String) -> StoredMeshEnvelope? {
        let d = FetchDescriptor<StoredMeshEnvelope>(predicate: #Predicate { $0.messageId == messageId })
        return try? context.fetch(d).first
    }

    func insert(_ item: StoredMeshEnvelope) {
        context.insert(item)
        save()
    }

    func delete(_ item: StoredMeshEnvelope) {
        context.delete(item)
        save()
    }

    func save() { try? context.save() }
}
