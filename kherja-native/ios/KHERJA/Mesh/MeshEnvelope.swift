import Foundation

// BUBU Mesh — envelope BUBU_MESH_V1 (design/CONTRACTS_V2.md §3).
// WIRE-COMPATIBLE with Android (android/.../mesh/core/MeshEnvelope.kt, MeshValidator.kt, MeshPayloads.kt): same JSON
// names, same canonical signing input, same limits. PURE FOUNDATION ON PURPOSE (no UIKit / SwiftUI / CryptoKit /
// CoreBluetooth) so it compiles with swiftc on Linux and is exercised by ios/LinuxTests. Signing: MeshCrypto.swift.

enum MeshMessageType: String, Codable, CaseIterable {
    case rideRequest = "RIDE_REQUEST"
    case deliveryRequest = "DELIVERY_REQUEST"
    case driverAck = "DRIVER_ACK"
    case bookingConfirm = "BOOKING_CONFIRM"
    case sosAlert = "SOS_ALERT"
    case cancel = "CANCEL"

    var isRequest: Bool { self == .rideRequest || self == .deliveryRequest }
}

/// One mesh packet. Times are UTC epoch MILLISECONDS.
///
/// `origin_public_key_spki_b64` (optional, additive — same as Android): offline peers have no key directory, so the
/// origin key travels with the envelope for an OFFLINE INTEGRITY check. The server ignores it and verifies with the key
/// registered via `POST /devices/keys`. It proves "not modified since signed by that key", NOT "a BUBU-verified driver".
/// Confidentiality: v1 payloads are NOT encrypted (contract: TLS on sync + signature; minimal payload). Relays can read
/// them. The UI must never claim end-to-end encryption.
struct MeshEnvelope: Codable, Equatable {
    static let protocolVersion = 1
    static let maxHopsLimit = 5

    var protocolVersion: Int
    var messageId: String
    var requestId: String
    var originDeviceId: String
    var createdAtUtc: Int64
    var expiresAtUtc: Int64
    var hopCount: Int
    var maxHops: Int
    var messageType: MeshMessageType
    /// base64 (standard, padded) of the UTF-8 JSON payload.
    var payload: String
    /// base64 DER ECDSA P-256 / SHA-256 over `signingInput` (empty until signed).
    var signature: String
    var originPublicKey: String?

    enum CodingKeys: String, CodingKey {
        case protocolVersion = "protocol_version"
        case messageId = "message_id"
        case requestId = "request_id"
        case originDeviceId = "origin_device_id"
        case createdAtUtc = "created_at_utc"
        case expiresAtUtc = "expires_at_utc"
        case hopCount = "hop_count"
        case maxHops = "max_hops"
        case messageType = "message_type"
        case payload
        case signature
        case originPublicKey = "origin_public_key_spki_b64"
    }

    /// Unsigned envelope created by this device (hop 0). The lifetime is clamped to the 30-minute cap.
    static func make(type: MeshMessageType, requestId: String, originDeviceId: String, payload: Data,
                     nowMs: Int64, ttlSeconds: Int64 = 600, maxHops: Int = maxHopsLimit,
                     messageId: String = UUID().uuidString.lowercased()) -> MeshEnvelope {
        let ttlMs = min(max(ttlSeconds, 1) * 1000, MeshValidator.maxLifetimeMs)
        return MeshEnvelope(protocolVersion: protocolVersion, messageId: messageId, requestId: requestId,
                            originDeviceId: originDeviceId, createdAtUtc: nowMs, expiresAtUtc: nowMs + ttlMs,
                            hopCount: 0, maxHops: min(max(1, maxHops), maxHopsLimit), messageType: type,
                            payload: payload.base64EncodedString(), signature: "", originPublicKey: nil)
    }

    /// Canonical signing input (UTF-8), identical to Android `MeshCanonical.signingInput`:
    /// `BUBU_MESH_V1|protocol_version|message_id|request_id|origin_device_id|created_at_utc|expires_at_utc|max_hops|message_type|payload`
    /// `hop_count` is EXCLUDED (relays increment it); `signature` and the carried public key are not signed.
    var signingInput: Data {
        Data(["BUBU_MESH_V1", String(protocolVersion), messageId, requestId, originDeviceId, String(createdAtUtc),
              String(expiresAtUtc), String(maxHops), messageType.rawValue, payload].joined(separator: "|").utf8)
    }

    var payloadData: Data? { Data(base64Encoded: payload) }

    /// Contract dup hash: sha256(message_id + request_id), lowercase hex (dedup itself keys on message_id, as Android).
    var dupHash: String { MeshSHA256.hex(Data((messageId + requestId).utf8)) }

    func isExpired(nowMs: Int64) -> Bool { nowMs >= expiresAtUtc }

    func secondsLeft(nowMs: Int64) -> Int {
        let ms = expiresAtUtc - nowMs
        return ms <= 0 ? 0 : Int(ms / 1000)
    }

    // MARK: Wire encoding (JSON, used inside GATT ENVELOPE frames and in POST /mesh/sync)

    func jsonData() throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        return try encoder.encode(self)
    }

    static func decode(_ data: Data) throws -> MeshEnvelope {
        try JSONDecoder().decode(MeshEnvelope.self, from: data)
    }
}

/// Epoch milliseconds helper.
enum MeshClock {
    static func ms(_ date: Date = Date()) -> Int64 { Int64((date.timeIntervalSince1970 * 1000).rounded()) }
}

/// Structural + time checks for every envelope entering this device. Limits = Android MeshValidator.
enum MeshValidator {
    static let maxLifetimeMs: Int64 = 30 * 60_000
    static let maxClockSkewMs: Int64 = 2 * 60_000
    static let maxPayloadB64 = 2048

    enum Result: Equatable {
        case ok
        case invalid(String)
        case expired
        case badSignature
    }

    static func isValidId(_ s: String) -> Bool {
        guard !s.isEmpty, s.count <= 64 else { return false }
        return s.unicodeScalars.allSatisfy { c in
            (c >= "a" && c <= "z") || (c >= "A" && c <= "Z") || (c >= "0" && c <= "9") || c == "_" || c == "-"
        }
    }

    /// `verify` checks the origin signature against the carried key (CryptoKit on iOS; injected in Linux tests).
    static func validate(_ e: MeshEnvelope, nowMs: Int64, verify: (MeshEnvelope) -> Bool) -> Result {
        if e.protocolVersion != MeshEnvelope.protocolVersion { return .invalid("protocol_version") }
        if !isValidId(e.messageId) { return .invalid("message_id") }
        if !isValidId(e.requestId) { return .invalid("request_id") }
        if !isValidId(e.originDeviceId) { return .invalid("origin_device_id") }
        if e.maxHops < 1 || e.maxHops > MeshEnvelope.maxHopsLimit { return .invalid("max_hops") }
        if e.hopCount < 0 || e.hopCount > e.maxHops { return .invalid("hop_count") }
        if e.expiresAtUtc <= e.createdAtUtc { return .invalid("expiry_order") }
        if e.expiresAtUtc - e.createdAtUtc > maxLifetimeMs { return .invalid("lifetime") }
        if e.createdAtUtc > nowMs + maxClockSkewMs { return .invalid("created_in_future") }
        if e.payload.count > maxPayloadB64 { return .invalid("payload_size") }
        if nowMs >= e.expiresAtUtc { return .expired }
        if e.signature.isEmpty || e.originPublicKey == nil || !verify(e) { return .badSignature }
        return .ok
    }
}

// MARK: - Payloads (identical JSON to Android MeshPayloads.kt; minimal: no names, no phone numbers)

struct MeshRideRequestPayload: Codable, Equatable {
    var vehicle: String                 // "car" | "motorcycle"
    var pickupLat: Double?
    var pickupLng: Double?
    var pickupAccuracyM: Int?
    var pickupLabel: String?
    var destinationLabel: String
    var proposedFareDzd: Int            // what the PASSENGER proposes — never an invented price
    var paymentMethod: String = "cash"

    enum CodingKeys: String, CodingKey {
        case vehicle, pickupLat = "pickup_lat", pickupLng = "pickup_lng", pickupAccuracyM = "pickup_accuracy_m"
        case pickupLabel = "pickup_label", destinationLabel = "destination_label"
        case proposedFareDzd = "proposed_fare_dzd", paymentMethod = "payment_method"
    }
}

struct MeshDeliveryRequestPayload: Codable, Equatable {
    var category: String
    var pickupLat: Double?
    var pickupLng: Double?
    var pickupAccuracyM: Int?
    var pickupLabel: String?
    var dropoffLabel: String
    var proposedFareDzd: Int
    var note: String?

    enum CodingKeys: String, CodingKey {
        case category, pickupLat = "pickup_lat", pickupLng = "pickup_lng", pickupAccuracyM = "pickup_accuracy_m"
        case pickupLabel = "pickup_label", dropoffLabel = "dropoff_label", proposedFareDzd = "proposed_fare_dzd", note
    }
}

/// Mirrors POST /sos with source = mesh. `captured_at` = epoch ms (as Android).
struct MeshSOSPayload: Codable, Equatable {
    var latitude: Double?
    var longitude: Double?
    var accuracyM: Int?
    var capturedAt: Int64
    var rideId: String?
    var clientEventId: String
    var source: String = "mesh"

    enum CodingKeys: String, CodingKey {
        case latitude, longitude, accuracyM = "accuracy_m", capturedAt = "captured_at", rideId = "ride_id"
        case clientEventId = "client_event_id", source
    }
}

struct MeshDriverAckPayload: Codable, Equatable {
    var requestMessageId: String
    var fareDzd: Int
    var vehicle: String
    var driverEphemeralId: String

    enum CodingKeys: String, CodingKey {
        case requestMessageId = "request_message_id", fareDzd = "fare_dzd", vehicle
        case driverEphemeralId = "driver_ephemeral_id"
    }
}

struct MeshBookingConfirmPayload: Codable, Equatable {
    var requestMessageId: String
    var ackMessageId: String
    var fareDzd: Int

    enum CodingKeys: String, CodingKey {
        case requestMessageId = "request_message_id", ackMessageId = "ack_message_id", fareDzd = "fare_dzd"
    }
}

struct MeshCancelPayload: Codable, Equatable {
    var requestMessageId: String
    var reason: String = "passenger_cancelled"

    enum CodingKeys: String, CodingKey { case requestMessageId = "request_message_id", reason }
}

enum MeshPayloadCodec {
    /// Coordinates rounded to 4 decimals (~11 m), as Android.
    static func round4(_ v: Double?) -> Double? { v.map { ($0 * 10_000).rounded() / 10_000 } }

    static func encode<T: Encodable>(_ value: T) -> Data {
        let e = JSONEncoder()
        e.outputFormatting = [.sortedKeys, .withoutEscapingSlashes]
        return (try? e.encode(value)) ?? Data()
    }

    static func decode<T: Decodable>(_ type: T.Type, from envelope: MeshEnvelope) -> T? {
        guard let data = envelope.payloadData else { return nil }
        return try? JSONDecoder().decode(type, from: data)
    }
}
