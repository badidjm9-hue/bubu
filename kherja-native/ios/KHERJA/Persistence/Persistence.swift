import Foundation
import SwiftData

/// SwiftData is the single persistence store for the iOS app (chosen over
/// CoreData for its SwiftUI-native integration). All cached/offline data
/// lives here; the server is the source of truth once online.
@Model
final class StoredRide {
    @Attribute(.unique) var id: UUID
    var pickupName: String
    var destinationName: String
    var fareDZD: Int
    var statusRaw: String
    var syncStateRaw: String
    var createdAt: Date
    var driverName: String?

    init(ride: Ride) {
        id = ride.id; pickupName = ride.pickup.name; destinationName = ride.destination.name
        fareDZD = ride.fareDZD; statusRaw = ride.status.rawValue
        syncStateRaw = ride.syncState.rawValue; createdAt = ride.createdAt
        driverName = ride.driver?.user.fullName
    }
    var syncState: SyncState { SyncState(rawValue: syncStateRaw) ?? .availableOffline }
}

@Model
final class StoredParcel {
    @Attribute(.unique) var id: UUID
    var recipientName: String
    var destinationName: String
    var priceDZD: Int
    var stageRaw: String
    var syncStateRaw: String
    var createdAt: Date

    init(parcel: Parcel) {
        id = parcel.id; recipientName = parcel.recipientName
        destinationName = parcel.destination.name; priceDZD = parcel.priceDZD
        stageRaw = parcel.stage.rawValue; syncStateRaw = parcel.syncState.rawValue
        createdAt = parcel.createdAt
    }
    var stage: ParcelStage { ParcelStage(rawValue: stageRaw) ?? .created }
    var syncState: SyncState { SyncState(rawValue: syncStateRaw) ?? .availableOffline }
}

@Model
final class StoredNotification {
    @Attribute(.unique) var id: UUID
    var kindRaw: String
    var title: String
    var body: String
    var isRead: Bool
    var createdAt: Date

    init(_ n: AppNotification) {
        id = n.id; kindRaw = n.type; title = n.title; body = n.body
        isRead = n.isRead; createdAt = n.createdAt
    }
}

/// SwiftData mirror of `SyncRecord` (the domain struct in Models/).
/// `SyncRecord` itself is kept as a plain Codable struct so the queue logic
/// stays testable without a ModelContext.
@Model
final class StoredSyncRecord {
    @Attribute(.unique) var id: UUID
    var idempotencyKey: String
    var operationRaw: String
    var payload: Data
    var attempts: Int
    var lastError: String?
    var stateRaw: String
    var createdAt: Date

    init(record: SyncRecord) {
        id = record.id; idempotencyKey = record.idempotencyKey
        operationRaw = record.operation.rawValue; payload = record.payload
        attempts = record.attempts; lastError = record.lastError
        stateRaw = record.state.rawValue; createdAt = record.createdAt
    }
    var asSyncRecord: SyncRecord {
        var r = SyncRecord(operation: SyncRecord.Operation(rawValue: operationRaw) ?? .createRide, payload: payload)
        r.id = id; r.idempotencyKey = idempotencyKey; r.attempts = attempts
        r.lastError = lastError; r.state = SyncState(rawValue: stateRaw) ?? .pendingSync
        r.createdAt = createdAt
        return r
    }
}
