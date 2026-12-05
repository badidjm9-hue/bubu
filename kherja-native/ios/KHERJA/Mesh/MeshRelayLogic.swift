import Foundation

// BUBU Mesh relay core — PURE FOUNDATION (compiled + tested on Linux by ios/LinuxTests).
// Ported 1:1 from Android (android/.../mesh/core/MeshRelay.kt, MeshChunking.kt, MeshRequestState.kt) so both
// platforms speak the same GATT protocol and apply the same relay rules. No CoreBluetooth here:
// MeshBluetoothManager feeds bytes in and out.

// MARK: - Dedup LRU (message_id, expiry-aware)

/// Bounded LRU of message_id → expires_at_utc. A duplicate refreshes recency; expired ids are forgotten (a replay after
/// expiry is rejected by MeshValidator anyway).
struct MeshDedupCache {
    let capacity: Int
    private var expiry: [String: Int64] = [:]
    private var order: [String] = []   // least-recent first

    init(capacity: Int = 2048) { self.capacity = max(1, capacity) }

    var count: Int { expiry.count }

    mutating func contains(_ messageId: String, nowMs: Int64) -> Bool {
        guard let exp = expiry[messageId] else { return false }
        if nowMs >= exp {
            expiry[messageId] = nil
            order.removeAll { $0 == messageId }
            return false
        }
        touch(messageId)
        return true
    }

    /// true when new (and now remembered); false for a duplicate.
    mutating func markIfNew(_ messageId: String, expiresAt: Int64, nowMs: Int64) -> Bool {
        if contains(messageId, nowMs: nowMs) { return false }
        expiry[messageId] = expiresAt
        order.append(messageId)
        while order.count > capacity { expiry[order.removeFirst()] = nil }
        return true
    }

    mutating func purgeExpired(nowMs: Int64) {
        let dead = Set(expiry.filter { nowMs >= $0.value }.map { $0.key })
        guard !dead.isEmpty else { return }
        for k in dead { expiry[k] = nil }
        order.removeAll { dead.contains($0) }
    }

    private mutating func touch(_ k: String) {
        if let i = order.firstIndex(of: k) { order.remove(at: i) }
        order.append(k)
    }
}

// MARK: - Per-peer rate limit

/// Sliding window: at most `limit` events per peer per `windowMs` (contract / m02: 10 packets / minute / peer).
struct MeshRateLimiter {
    let limit: Int
    let windowMs: Int64
    let maxPeers: Int
    private var hits: [String: [Int64]] = [:]
    private var peerOrder: [String] = []

    init(limit: Int = 10, windowMs: Int64 = 60_000, maxPeers: Int = 256) {
        self.limit = limit
        self.windowMs = windowMs
        self.maxPeers = maxPeers
    }

    mutating func tryAcquire(peer: String, nowMs: Int64) -> Bool {
        var q = (hits[peer] ?? []).filter { nowMs - $0 < windowMs }
        if hits[peer] == nil {
            peerOrder.append(peer)
            while peerOrder.count > maxPeers { hits[peerOrder.removeFirst()] = nil }
        }
        guard q.count < limit else {
            hits[peer] = q
            return false
        }
        q.append(nowMs)
        hits[peer] = q
        return true
    }
}

// MARK: - GATT chunking (Android MeshChunker wire format)

/// Self-describing chunk: `[0] magic 0xB1 · [1..4] transfer id (Int32 BE) · [5..6] index (UInt16 BE) ·
/// [7..8] count (UInt16 BE) · [9..12] CRC32 of the whole reassembled payload (BE) · [13..] data`.
/// Usable data per chunk = (ATT MTU − 3) − 13 (iOS: `maximumWriteValueLength(for:)` already excludes the 3-byte header).
enum MeshChunker {
    static let magic: UInt8 = 0xB1
    static let headerSize = 13
    static let maxPayload = 16 * 1024

    static func split(_ data: Data, transferId: Int32, maxChunkBytes: Int) -> [Data] {
        guard maxChunkBytes > headerSize, data.count <= maxPayload else { return [] }
        let per = maxChunkBytes - headerSize
        let bytes = [UInt8](data)
        let count = max(1, (bytes.count + per - 1) / per)
        guard count <= 0xFFFF else { return [] }
        let crc = MeshCRC32.checksum(data)
        let tid = UInt32(bitPattern: transferId)
        var out: [Data] = []
        out.reserveCapacity(count)
        for i in 0..<count {
            let from = i * per
            let to = min(bytes.count, from + per)
            var chunk: [UInt8] = [magic,
                                  UInt8(tid >> 24 & 0xFF), UInt8(tid >> 16 & 0xFF), UInt8(tid >> 8 & 0xFF), UInt8(tid & 0xFF),
                                  UInt8(i >> 8 & 0xFF), UInt8(i & 0xFF),
                                  UInt8(count >> 8 & 0xFF), UInt8(count & 0xFF),
                                  UInt8(crc >> 24 & 0xFF), UInt8(crc >> 16 & 0xFF), UInt8(crc >> 8 & 0xFF), UInt8(crc & 0xFF)]
            if from < to { chunk.append(contentsOf: bytes[from..<to]) }
            out.append(Data(chunk))
        }
        return out
    }
}

/// Reassembles per (sender, transfer id): duplicates ignored, incomplete transfers dropped after `timeoutMs`,
/// CRC mismatch → corrupt, at most `maxTransfers` pending (oldest evicted).
struct MeshReassembler {
    enum Result: Equatable {
        case complete(Data)
        case partial, duplicate, corrupt, malformed
    }

    private struct Pending {
        var count: Int
        var crc: UInt32
        var startedAt: Int64
        var parts: [Int: Data] = [:]
    }

    let timeoutMs: Int64
    let maxTransfers: Int
    private var pending: [String: Pending] = [:]
    private var order: [String] = []
    private(set) var corruptCount = 0

    init(timeoutMs: Int64 = 30_000, maxTransfers: Int = 16) {
        self.timeoutMs = timeoutMs
        self.maxTransfers = maxTransfers
    }

    var pendingCount: Int { pending.count }

    mutating func accept(sender: String, chunk: Data, nowMs: Int64) -> Result {
        expire(nowMs)
        let b = [UInt8](chunk)
        guard b.count >= MeshChunker.headerSize, b[0] == MeshChunker.magic else { return .malformed }
        let tid = UInt32(b[1]) << 24 | UInt32(b[2]) << 16 | UInt32(b[3]) << 8 | UInt32(b[4])
        let idx = Int(b[5]) << 8 | Int(b[6])
        let count = Int(b[7]) << 8 | Int(b[8])
        let crc = UInt32(b[9]) << 24 | UInt32(b[10]) << 16 | UInt32(b[11]) << 8 | UInt32(b[12])
        guard count > 0, idx < count else { return .malformed }
        let key = sender + "#" + String(Int32(bitPattern: tid))
        var p = pending[key]
        if p == nil || p!.count != count || p!.crc != crc {
            if p == nil && pending.count >= maxTransfers, let oldest = order.first {
                pending[oldest] = nil
                order.removeFirst()
            }
            p = Pending(count: count, crc: crc, startedAt: nowMs)
            if !order.contains(key) { order.append(key) }
        }
        guard var entry = p else { return .malformed }
        if entry.parts[idx] != nil {
            pending[key] = entry
            return .duplicate
        }
        entry.parts[idx] = Data(b[MeshChunker.headerSize...])
        let total = entry.parts.values.reduce(0) { $0 + $1.count }
        if total > MeshChunker.maxPayload {
            drop(key)
            return .malformed
        }
        if entry.parts.count < entry.count {
            pending[key] = entry
            return .partial
        }
        drop(key)
        var out = Data(capacity: total)
        for i in 0..<entry.count { out.append(entry.parts[i] ?? Data()) }
        if MeshCRC32.checksum(out) != entry.crc {
            corruptCount += 1
            return .corrupt
        }
        return .complete(out)
    }

    mutating func clear(sender: String) {
        for k in pending.keys where k.hasPrefix(sender + "#") { drop(k) }
    }

    private mutating func drop(_ key: String) {
        pending[key] = nil
        order.removeAll { $0 == key }
    }

    private mutating func expire(_ nowMs: Int64) {
        for (k, v) in pending where nowMs - v.startedAt > timeoutMs { drop(k) }
    }
}

// MARK: - Frames inside a transfer (Android MeshFrame): 1 type byte + UTF-8 JSON body

enum MeshFrame {
    static let hello: UInt8 = 1
    static let envelope: UInt8 = 2
    static let done: UInt8 = 3

    static func encode(type: UInt8, body: Data) -> Data { Data([type]) + body }
    static func type(_ frame: Data) -> UInt8 { frame.first ?? 0 }
    static func body(_ frame: Data) -> Data { frame.count > 1 ? frame.subdata(in: 1..<frame.count) : Data() }
}

/// HELLO body: anonymous ephemeral id, role and relay consent. `dt` (device tag) only while own envelopes are live.
struct MeshHello: Codable, Equatable {
    var v: Int = 1
    var eph: String
    var deviceTag: String?
    var driver: Bool = false
    var relay: Bool = false
    var platform: String = "ios"

    enum CodingKeys: String, CodingKey { case v, eph, deviceTag = "dt", driver, relay, platform }

    init(eph: String, deviceTag: String?, driver: Bool, relay: Bool, platform: String = "ios") {
        self.eph = eph
        self.deviceTag = deviceTag
        self.driver = driver
        self.relay = relay
        self.platform = platform
    }

    /// Lenient decode: Android omits defaulted fields only if configured to; accept missing ones.
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        v = (try? c.decode(Int.self, forKey: .v)) ?? 1
        eph = try c.decode(String.self, forKey: .eph)
        deviceTag = try? c.decodeIfPresent(String.self, forKey: .deviceTag)
        driver = (try? c.decode(Bool.self, forKey: .driver)) ?? false
        relay = (try? c.decode(Bool.self, forKey: .relay)) ?? false
        platform = (try? c.decode(String.self, forKey: .platform)) ?? "unknown"
    }

    static func newEphemeralId() -> String {
        (0..<3).map { _ in String(format: "%02x", UInt8.random(in: 0...255)) }.joined()
    }
}

// MARK: - Relay policy + engine (Android MeshRelay.kt)

struct MeshPeer: Equatable {
    var ephemeralId: String
    var deviceTag: String?
}

struct MeshHeldEnvelope: Equatable {
    var envelope: MeshEnvelope
    var receivedFromPeer: String?
}

enum MeshRelayPolicy {
    /// Forward only while hop_count < max_hops (≤ 5) and not expired; never back to the peer it came from nor to its
    /// origin (device tag); at most once per peer.
    static func canForward(_ h: MeshHeldEnvelope, to peer: MeshPeer, alreadySentTo: Set<String>, nowMs: Int64) -> Bool {
        let e = h.envelope
        if nowMs >= e.expiresAtUtc { return false }
        if e.hopCount >= e.maxHops { return false }
        if e.maxHops > MeshEnvelope.maxHopsLimit { return false }
        if let from = h.receivedFromPeer, from == peer.ephemeralId { return false }
        if let tag = peer.deviceTag, tag == MeshSHA256.deviceTag(e.originDeviceId) { return false }
        if alreadySentTo.contains(peer.ephemeralId) { return false }
        return true
    }
}

/// Dedup + inbound/outbound rate limits + at-most-once-per-peer forwarding. `relayForOthers` = the user's consent:
/// when false the engine still accepts envelopes addressed to this user but never stores/forwards anyone else's.
struct MeshRelayEngine {
    enum Ingest: Equatable {
        case accepted(store: Bool, forMe: Bool)
        case duplicate, rateLimited, ownMessage, notRelaying
        case rejected(MeshValidator.Result)
    }

    let ownDeviceId: String
    private var dedup = MeshDedupCache()
    private var inbound = MeshRateLimiter()
    private var outbound = MeshRateLimiter()
    private var sent: [String: Set<String>] = [:]

    init(ownDeviceId: String) { self.ownDeviceId = ownDeviceId }

    mutating func remember(_ e: MeshEnvelope, nowMs: Int64) {
        _ = dedup.markIfNew(e.messageId, expiresAt: e.expiresAtUtc, nowMs: nowMs)
    }

    mutating func ingest(_ e: MeshEnvelope, fromPeer: String, nowMs: Int64, relayForOthers: Bool,
                         verify: (MeshEnvelope) -> Bool, isForMe: (MeshEnvelope) -> Bool) -> Ingest {
        if !inbound.tryAcquire(peer: fromPeer, nowMs: nowMs) { return .rateLimited }
        if dedup.contains(e.messageId, nowMs: nowMs) { return .duplicate }
        let v = MeshValidator.validate(e, nowMs: nowMs, verify: verify)
        if v != .ok { return .rejected(v) }
        if e.originDeviceId == ownDeviceId {
            _ = dedup.markIfNew(e.messageId, expiresAt: e.expiresAtUtc, nowMs: nowMs)
            return .ownMessage
        }
        let mine = isForMe(e)
        if !mine && !relayForOthers { return .notRelaying }
        _ = dedup.markIfNew(e.messageId, expiresAt: e.expiresAtUtc, nowMs: nowMs)
        return .accepted(store: true, forMe: mine)
    }

    /// Envelopes to send to `peer` now, each already carrying hop_count + 1; marks them as sent to that peer.
    mutating func outgoing(for peer: MeshPeer, candidates: [MeshHeldEnvelope], nowMs: Int64) -> [MeshEnvelope] {
        let sorted = candidates.sorted {
            let a = Self.priority($0.envelope.messageType), b = Self.priority($1.envelope.messageType)
            return a != b ? a < b : $0.envelope.createdAtUtc < $1.envelope.createdAtUtc
        }
        var out: [MeshEnvelope] = []
        for h in sorted {
            let already = sent[h.envelope.messageId] ?? []
            guard MeshRelayPolicy.canForward(h, to: peer, alreadySentTo: already, nowMs: nowMs) else { continue }
            guard outbound.tryAcquire(peer: peer.ephemeralId, nowMs: nowMs) else { break }
            sent[h.envelope.messageId, default: []].insert(peer.ephemeralId)
            var copy = h.envelope
            copy.hopCount += 1
            out.append(copy)
        }
        return out
    }

    func peersSentTo(_ messageId: String) -> Set<String> { sent[messageId] ?? [] }

    mutating func purge(nowMs: Int64, liveIds: Set<String>) {
        dedup.purgeExpired(nowMs: nowMs)
        sent = sent.filter { liveIds.contains($0.key) }
    }

    private static func priority(_ t: MeshMessageType) -> Int {
        switch t {
        case .sosAlert: return 0
        case .driverAck, .bookingConfirm, .cancel: return 1
        default: return 2
        }
    }
}

// MARK: - Originator request state (m01 / m04 / m06) — Android MeshStateMachine

/// Honest states shown in the UI. RELAYED(n) = handed to n nearby devices, NOT seen by a driver. A driver ACK alone
/// never books anything; WAITING_FOR_SYNC = passenger confirmed locally; CONFIRMED = the BACKEND accepted it.
enum MeshRequestState: String, Codable, CaseIterable {
    case createdLocally = "CREATED_LOCALLY"
    case waitingForPeers = "WAITING_FOR_PEERS"
    case relayed = "RELAYED"
    case driverAckReceived = "DRIVER_ACK_RECEIVED"
    case waitingForSync = "WAITING_FOR_SYNC"
    case confirmedByBackend = "CONFIRMED_BY_BACKEND"
    case expired = "EXPIRED"
    case failed = "FAILED"

    var isTerminal: Bool { self == .confirmedByBackend || self == .expired || self == .failed }

    var labelKey: String {
        switch self {
        case .createdLocally: return "mesh.state.created_locally"
        case .waitingForPeers: return "mesh.state.waiting_for_nearby"
        case .relayed: return "mesh.state.relayed"
        case .driverAckReceived: return "mesh.state.acked_by_driver"
        case .waitingForSync: return "mesh.state.waiting_for_sync"
        case .confirmedByBackend: return "mesh.state.confirmed"
        case .expired: return "mesh.state.expired"
        case .failed: return "mesh.state.failed"
        }
    }
}

struct MeshRequestSnapshot: Codable, Equatable {
    var messageId: String
    var requestId: String
    var messageType: MeshMessageType
    var expiresAt: Int64
    var state: MeshRequestState = .createdLocally
    var relayedPeers: Set<String> = []
    var ackMessageId: String?
    var ackFareDzd: Int?
    var resourceId: String?
    var failureReason: String?

    var relayedCount: Int { relayedPeers.count }
}

enum MeshEvent {
    case queued
    case handedToPeer(String)
    /// Only build after the DRIVER_ACK signature verified (MeshCrypto).
    case driverAckVerified(MeshEnvelope)
    case passengerConfirmed
    case backendAccepted(String?)
    case backendRejected(String)
    case expired
    case cancelled
}

enum MeshStateMachine {
    /// Applies `event`; transitions not allowed from the current state leave the snapshot unchanged.
    static func reduce(_ s: MeshRequestSnapshot, _ event: MeshEvent, nowMs: Int64) -> MeshRequestSnapshot {
        if s.state.isTerminal { return s }
        var n = s
        switch event {
        case .backendAccepted, .expired: break
        default:
            if nowMs >= s.expiresAt { n.state = .expired; return n }
        }
        switch event {
        case .queued:
            if s.state == .createdLocally { n.state = .waitingForPeers }
        case .handedToPeer(let peer):
            n.relayedPeers.insert(peer)
            if [.createdLocally, .waitingForPeers, .relayed].contains(s.state) { n.state = .relayed }
        case .driverAckVerified(let ack):
            let ok = s.messageType.isRequest && ack.requestId == s.requestId && ack.messageType == .driverAck
                && [.waitingForPeers, .relayed, .createdLocally].contains(s.state)
            if ok {
                n.state = .driverAckReceived
                n.ackMessageId = ack.messageId
                n.ackFareDzd = MeshPayloadCodec.decode(MeshDriverAckPayload.self, from: ack)?.fareDzd
            }
        case .passengerConfirmed:
            if s.state == .driverAckReceived { n.state = .waitingForSync }
        case .backendAccepted(let resourceId):
            n.state = .confirmedByBackend
            n.resourceId = resourceId
        case .backendRejected(let reason):
            n.state = .failed
            n.failureReason = reason
        case .expired:
            if nowMs >= s.expiresAt { n.state = .expired }
        case .cancelled:
            n.state = .failed
            n.failureReason = "cancelled"
        }
        return n
    }

    /// POST /mesh/sync per-envelope result → event (contract §3).
    static func event(forSyncResult result: String, resourceId: String?) -> MeshEvent? {
        switch result {
        case "accepted", "duplicate": return .backendAccepted(resourceId)
        case "expired": return .expired
        case "bad_signature", "invalid": return .backendRejected(result)
        default: return nil
        }
    }
}
