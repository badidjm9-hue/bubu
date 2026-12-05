import Foundation

// Delivery PIN policy + offline signed confirmation events (design/CONTRACTS_V2.md §1).
// PURE FOUNDATION (compiled + tested on Linux by ios/LinuxTests). Signing is done by DeviceKeyStore (CryptoKit).

/// 6-digit PINs for new orders; legacy rows keep 4 (`pin_length`). PIN only — never a QR / scan.
enum DeliveryPinPolicy {
    static let defaultLength = 6
    static let legacyLength = 4

    /// Length to ask for: the server's `pin_length` when known, else 6.
    static func length(serverPinLength: Int?) -> Int {
        guard let n = serverPinLength, n == legacyLength || n == defaultLength else { return defaultLength }
        return n
    }

    /// Keeps digits only, capped at `length` (paste-safe).
    static func sanitize(_ input: String, length: Int) -> String {
        String(input.filter { ("0"..."9").contains($0) }.prefix(length))
    }

    static func isComplete(_ pin: String, length: Int) -> Bool {
        pin.count == length && pin.allSatisfy { ("0"..."9").contains($0) }
    }
}

enum DeliveryOrderType: String, Codable, CaseIterable {
    case parcel, goods, food
}

/// Server result per event (contract §1) + the local pending state.
enum DeliveryConfirmationStatus: String, Codable, CaseIterable {
    case pendingSync = "pending_sync"
    case verified
    case rejectedPin = "rejected_pin"
    case rejectedSignature = "rejected_signature"
    case duplicate
    case expired
    case locked

    var isFinal: Bool { self != .pendingSync }
    /// `duplicate` means the server already holds this event as verified (idempotent replay).
    var isSuccess: Bool { self == .verified || self == .duplicate }
}

/// One offline confirmation, signed on device. Wire names = contract §1.
struct DeliveryConfirmationEvent: Codable, Equatable, Identifiable {
    var eventId: String
    var orderType: DeliveryOrderType
    var orderId: String
    var pin: String
    /// ISO-8601 UTC with milliseconds, exactly as signed.
    var confirmedAtDevice: String
    var deviceId: String
    /// base64 DER ECDSA P-256 / SHA-256 over `canonicalMessage`.
    var signature: String

    var id: String { eventId }

    enum CodingKeys: String, CodingKey {
        case eventId = "event_id", orderType = "order_type", orderId = "order_id", pin
        case confirmedAtDevice = "confirmed_at_device", deviceId = "device_id", signature
    }

    /// `event_id|order_type|order_id|pin|confirmed_at_device`
    static func canonicalMessage(eventId: String, orderType: DeliveryOrderType, orderId: String,
                                 pin: String, confirmedAtDevice: String) -> Data {
        Data([eventId, orderType.rawValue, orderId, pin, confirmedAtDevice].joined(separator: "|").utf8)
    }

    var canonicalMessage: Data {
        Self.canonicalMessage(eventId: eventId, orderType: orderType, orderId: orderId, pin: pin,
                              confirmedAtDevice: confirmedAtDevice)
    }

    static func timestamp(_ date: Date) -> String {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        f.timeZone = TimeZone(identifier: "UTC")
        return f.string(from: date)
    }
}

/// A queued confirmation + what the UI shows ("Confirmed offline — waiting for sync" until `verified`).
struct PendingDeliveryConfirmation: Codable, Equatable, Identifiable {
    var event: DeliveryConfirmationEvent
    var status: DeliveryConfirmationStatus
    var attempts: Int
    var lastError: String?
    var id: String { event.eventId }
}

/// Durable JSON-file queue (Application Support). Pure Foundation so it is unit-tested on Linux.
/// The PIN is stored until the server answers (the server re-validates it at sync time); the file is written with
/// complete file protection on iOS (`.completeFileProtection` is applied by the caller via `writeOptions`).
final class PendingConfirmationStore {
    private let url: URL
    private let writeOptions: Data.WritingOptions
    private(set) var items: [PendingDeliveryConfirmation] = []

    init(url: URL, writeOptions: Data.WritingOptions = [.atomic]) {
        self.url = url
        self.writeOptions = writeOptions
        load()
    }

    func load() {
        guard let data = try? Data(contentsOf: url),
              let decoded = try? JSONDecoder().decode([PendingDeliveryConfirmation].self, from: data) else {
            items = []
            return
        }
        items = decoded
    }

    private func save() {
        guard let data = try? JSONEncoder().encode(items) else { return }
        try? FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try? data.write(to: url, options: writeOptions)
    }

    /// Adds an event unless the same order already has a pending one (no double confirmation).
    @discardableResult
    func add(_ event: DeliveryConfirmationEvent) -> Bool {
        if items.contains(where: { $0.event.orderId == event.orderId && $0.event.orderType == event.orderType
            && $0.status == .pendingSync }) { return false }
        items.append(PendingDeliveryConfirmation(event: event, status: .pendingSync, attempts: 0, lastError: nil))
        save()
        return true
    }

    var pending: [PendingDeliveryConfirmation] { items.filter { $0.status == .pendingSync } }

    func status(orderType: DeliveryOrderType, orderId: String) -> DeliveryConfirmationStatus? {
        items.last(where: { $0.event.orderType == orderType && $0.event.orderId == orderId })?.status
    }

    /// Applies server results keyed by event_id. Unknown result strings leave the item pending.
    func apply(results: [String: String]) {
        for i in items.indices {
            guard let raw = results[items[i].event.eventId] else { continue }
            if let s = DeliveryConfirmationStatus(rawValue: raw) {
                items[i].status = s
                // The PIN is no longer needed once the server decided: drop it from disk.
                if s.isFinal { items[i].event.pin = "" }
            }
        }
        save()
    }

    func markAttempt(error: String?) {
        for i in items.indices where items[i].status == .pendingSync {
            items[i].attempts += 1
            items[i].lastError = error
        }
        save()
    }

    /// Drops final items older than the newest `keep` (history for the sync screen).
    func prune(keep: Int = 50) {
        let finals = items.filter { $0.status.isFinal }
        guard finals.count > keep else { return }
        let drop = Set(finals.prefix(finals.count - keep).map { $0.id })
        items.removeAll { drop.contains($0.id) }
        save()
    }
}
