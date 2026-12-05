import Foundation

// SOS + emergency contacts models (design/CONTRACTS_V2.md §2). PURE FOUNDATION (tested on Linux by ios/LinuxTests).
// BUBU SOS notifies emergency contacts and BUBU Safety. It does NOT replace official emergency services
// (14 civil protection / 17 police / 1548 gendarmerie) — every SOS screen says so.

struct EmergencyContact: Codable, Equatable, Identifiable, Hashable {
    var id: String
    var name: String
    var phone: String
    var relation: String?

    static let maxCount = 5
}

struct NewEmergencyContact: Codable, Equatable {
    var name: String
    var phone: String
    var relation: String?
}

enum SOSSource: String, Codable {
    case online
    case smsFallback = "sms_fallback"
    case mesh
}

/// `POST /sos` body.
struct SOSRequestBody: Codable, Equatable {
    var latitude: Double?
    var longitude: Double?
    var accuracyM: Double?
    var capturedAt: String
    var rideId: String?
    var tripId: String?
    var source: SOSSource
    var clientEventId: String

    enum CodingKeys: String, CodingKey {
        case latitude, longitude, accuracyM = "accuracy_m", capturedAt = "captured_at"
        case rideId = "ride_id", tripId = "trip_id", source, clientEventId = "client_event_id"
    }
}

struct SOSChannelStatus: Codable, Equatable, Identifiable {
    enum Channel: String, Codable { case pushContacts = "push_contacts", smsContacts = "sms_contacts", adminQueue = "admin_queue" }
    enum Status: String, Codable { case queued, sent, notConfigured = "not_configured", failed }

    var channel: Channel
    var status: Status
    var detail: String?
    var id: String { channel.rawValue }

    /// Honest label key: `not_configured` is never shown as sent (contract §2).
    var labelKey: String {
        switch status {
        case .queued: return "sos.status.queued"
        case .sent: return "sos.status.sent"
        case .notConfigured: return "sos.status.not_configured"
        case .failed: return "sos.status.failed"
        }
    }
}

/// `POST /sos` 201 / `GET /sos/:id`.
struct SOSIncident: Codable, Equatable {
    var id: String
    var status: String
    var channels: [SOSChannelStatus]
}

/// Local, per-channel picture of one SOS attempt on this phone (m07 "Actual delivery status").
struct SOSLocalChannels: Equatable {
    enum Server: Equatable { case notSent, sending, accepted, storedOffline, failed(String) }
    enum SMS: Equatable { case notStarted, noContacts, unavailable, composerOpen, userSent, userCancelled, failed }
    enum Mesh: Equatable { case off, queued, relayed }

    var server: Server = .notSent
    var sms: SMS = .notStarted
    var mesh: Mesh = .off
}

enum SOSMessageBuilder {
    /// SMS body for the fallback composer: coordinates link + time + trip id. The user must still tap Send.
    static func smsBody(latitude: Double?, longitude: Double?, accuracyM: Double?, capturedAt: String,
                        tripId: String?, template: String) -> String {
        var location = "-"
        if let lat = latitude, let lng = longitude {
            let latS = String(format: "%.5f", lat), lngS = String(format: "%.5f", lng)
            location = "https://maps.apple.com/?ll=\(latS),\(lngS)"
            if let acc = accuracyM { location += " (±\(Int(acc.rounded())) m)" }
        }
        return template
            .replacingOccurrences(of: "{location}", with: location)
            .replacingOccurrences(of: "{time}", with: capturedAt)
            .replacingOccurrences(of: "{trip}", with: tripId ?? "-")
    }

    /// Algerian numbers: keep a leading + and digits.
    static func normalizedRecipient(_ phone: String) -> String {
        var out = ""
        for (i, ch) in phone.enumerated() where ch.isNumber || (ch == "+" && i == 0) { out.append(ch) }
        return out
    }
}
