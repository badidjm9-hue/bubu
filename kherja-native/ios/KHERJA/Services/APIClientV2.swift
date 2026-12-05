import Foundation

// Contracts v2 endpoints (design/CONTRACTS_V2.md §1–§3). Same APIClient / base URL / auth for BOTH targets.
// Response envelopes that the contract does not spell out are decoded leniently (bare array OR {data|items|…}).
// NOT VERIFIED against a live server from iOS.

/// Decodes either `[T]` or `{ "<any of keys>": [T] }`.
struct LenientList<T: Decodable>: Decodable {
    var items: [T]
    private struct AnyKey: CodingKey {
        var stringValue: String
        var intValue: Int? { nil }
        init?(stringValue: String) { self.stringValue = stringValue }
        init?(intValue: Int) { nil }
    }
    init(from decoder: Decoder) throws {
        if let list = try? decoder.singleValueContainer().decode([T].self) {
            items = list
            return
        }
        let c = try decoder.container(keyedBy: AnyKey.self)
        for name in ["data", "items", "contacts", "results", "events", "envelopes"] {
            if let key = AnyKey(stringValue: name), let list = try? c.decode([T].self, forKey: key) {
                items = list
                return
            }
        }
        items = []
    }
}

private struct DeviceKeyBody: Encodable {
    var deviceId: String
    var publicKeySpkiB64: String
    enum CodingKeys: String, CodingKey { case deviceId = "device_id", publicKeySpkiB64 = "public_key_spki_b64" }
}

private struct ConfirmationsBody: Encodable { var events: [DeliveryConfirmationEvent] }

/// One per-event result of `POST /sync/delivery-confirmations` (`result` or `status`).
struct DeliveryConfirmationResult: Decodable {
    var eventId: String
    var result: String
    enum CodingKeys: String, CodingKey { case eventId = "event_id", result, status }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        eventId = try c.decode(String.self, forKey: .eventId)
        result = (try? c.decode(String.self, forKey: .result)) ?? (try? c.decode(String.self, forKey: .status)) ?? ""
    }
}

private struct MeshSyncBody: Encodable { var envelopes: [MeshEnvelope] }

/// One per-envelope result of `POST /mesh/sync`: accepted(resource_id) | duplicate | expired | bad_signature | invalid.
struct MeshSyncResult: Decodable {
    var messageId: String
    var result: String
    var resourceId: String?
    enum CodingKeys: String, CodingKey { case messageId = "message_id", result, status, resourceId = "resource_id" }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        messageId = try c.decode(String.self, forKey: .messageId)
        result = (try? c.decode(String.self, forKey: .result)) ?? (try? c.decode(String.self, forKey: .status)) ?? ""
        resourceId = try? c.decodeIfPresent(String.self, forKey: .resourceId)
    }
}

/// `GET /mesh/requests/:request_id` (originator).
struct MeshServerRequest: Decodable {
    var requestId: String?
    var status: String?
    var syncState: String?
    var resourceId: String?
    enum CodingKeys: String, CodingKey {
        case requestId = "request_id", status, syncState = "sync_state", resourceId = "resource_id"
    }
}

private struct MeshConsentBody: Encodable {
    var meshRelayEnabled: Bool
    enum CodingKeys: String, CodingKey { case meshRelayEnabled = "mesh_relay_enabled" }
}

extension APIClient {
    // MARK: §1 device keys + offline delivery confirmations

    func registerDeviceKey(deviceId: String, publicKeySPKIBase64: String) async throws {
        let _: EmptyResponse = try await request("devices/keys", method: "POST",
                                                 body: DeviceKeyBody(deviceId: deviceId, publicKeySpkiB64: publicKeySPKIBase64),
                                                 idempotencyKey: "devkey-\(deviceId)-\(publicKeySPKIBase64.suffix(16))")
    }

    func syncDeliveryConfirmations(_ events: [DeliveryConfirmationEvent]) async throws -> [DeliveryConfirmationResult] {
        let list: LenientList<DeliveryConfirmationResult> = try await request(
            "sync/delivery-confirmations", method: "POST", body: ConfirmationsBody(events: events),
            idempotencyKey: "dc-" + events.map(\.eventId).joined(separator: ",").prefix(200))
        return list.items
    }

    /// Owner-only re-show of the delivery PIN while not delivered / expired (contract §1).
    func ownerDeliveryPin(orderType: DeliveryOrderType, id: UUID) async throws -> String {
        struct PinResponse: Decodable { var pin: String }
        let path: String
        switch orderType {
        case .parcel: path = "parcels/\(id.uuidString)/pin"
        case .goods: path = "goods-deliveries/\(id.uuidString)/pin"
        case .food: path = "food-orders/\(id.uuidString)/pin"
        }
        let response: PinResponse = try await request(path)
        return response.pin
    }

    // MARK: §2 emergency contacts + SOS

    func emergencyContacts() async throws -> [EmergencyContact] {
        let list: LenientList<EmergencyContact> = try await request("users/me/emergency-contacts")
        return list.items
    }

    func addEmergencyContact(_ contact: NewEmergencyContact) async throws -> EmergencyContact {
        try await request("users/me/emergency-contacts", method: "POST", body: contact, idempotencyKey: UUID().uuidString)
    }

    /// ASSUMPTION (contract lists DELETE on the collection): DELETE /users/me/emergency-contacts/:id.
    func deleteEmergencyContact(id: String) async throws {
        let _: EmptyResponse = try await request("users/me/emergency-contacts/\(id)", method: "DELETE")
    }

    /// Idempotent on `client_event_id` (safe to replay after an offline SOS).
    func sendSOS(_ body: SOSRequestBody) async throws -> SOSIncident {
        try await request("sos", method: "POST", body: body, idempotencyKey: body.clientEventId)
    }

    func sosIncident(id: String) async throws -> SOSIncident { try await request("sos/\(id)") }

    func cancelSOS(id: String) async throws -> SOSIncident {
        try await request("sos/\(id)/cancel", method: "POST", idempotencyKey: "sos-cancel-\(id)")
    }

    // MARK: §3 mesh

    func setMeshRelayConsent(_ enabled: Bool) async throws {
        let _: EmptyResponse = try await request("users/me", method: "PATCH", body: MeshConsentBody(meshRelayEnabled: enabled))
    }

    func syncMeshEnvelopes(_ envelopes: [MeshEnvelope]) async throws -> [MeshSyncResult] {
        let list: LenientList<MeshSyncResult> = try await request("mesh/sync", method: "POST",
                                                                  body: MeshSyncBody(envelopes: envelopes))
        return list.items
    }

    func meshRequest(requestId: String) async throws -> MeshServerRequest {
        try await request("mesh/requests/\(requestId)")
    }
}
