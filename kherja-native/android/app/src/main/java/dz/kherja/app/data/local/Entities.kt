package dz.kherja.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.SyncStatus

/**
 * Room is the single persistence store for the Android app (mirrors iOS
 * SwiftData models in Persistence/). All cached/offline data lives here;
 * the server is the source of truth once online.
 *
 * Timestamps are epoch milliseconds. Sync state is stored as the raw
 * OpenAPI string (available_offline / pending_sync / confirmed_online /
 * sync_failed) so the UI can never present a pending item as confirmed.
 */

@Entity(tableName = "stored_rides")
data class StoredRide(
    @PrimaryKey val id: String,
    val pickupName: String,
    val destinationName: String,
    val fareDzd: Double,
    val vehicleType: String,
    val statusRaw: String,
    val syncStateRaw: String,
    val createdAtMillis: Long,
    val driverName: String? = null,
    val paymentMethod: String = "cash"
) {
    val status: RideStatus get() = runCatching { RideStatus.valueOf(statusRaw) }.getOrDefault(RideStatus.SEARCHING)
    val syncState: SyncState get() = runCatching { SyncState.valueOf(syncStateRaw) }.getOrDefault(SyncState.AVAILABLE_OFFLINE)
}

@Entity(tableName = "stored_parcels")
data class StoredParcel(
    @PrimaryKey val id: String,
    val recipientName: String,
    val recipientPhone: String,
    val destinationName: String,
    val priceDzd: Double,
    val stageRaw: String,
    val syncStateRaw: String,
    val createdAtMillis: Long,
    val deliveryPin: String? = null // Sender-side PIN only; never log it.
) {
    val stage: ParcelStage get() = runCatching { ParcelStage.valueOf(stageRaw) }.getOrDefault(ParcelStage.CREATED)
    val syncState: SyncState get() = runCatching { SyncState.valueOf(syncStateRaw) }.getOrDefault(SyncState.AVAILABLE_OFFLINE)
}

@Entity(tableName = "stored_notifications")
data class StoredNotification(
    @PrimaryKey val id: String,
    val kindRaw: String,
    val title: String,
    val body: String,
    val isRead: Boolean,
    val createdAtMillis: Long
)

@Entity(tableName = "stored_sync_records")
data class StoredSyncRecord(
    @PrimaryKey val id: String,
    val idempotencyKey: String,
    val operationRaw: String,
    val method: String,
    val path: String,
    val payloadJson: String,
    val attempts: Int,
    val lastError: String?,
    val stateRaw: String,
    val createdAtMillis: Long,
    val nextRetryAtMillis: Long? = null
) {
    val status: SyncStatus get() = runCatching { SyncStatus.valueOf(stateRaw) }.getOrDefault(SyncStatus.PENDING)
}

/** One queued mutation awaiting the server (mirrors iOS SyncRecord). */
data class SyncRecord(
    val id: String,
    val idempotencyKey: String,
    val operation: SyncOperationType,
    val method: String,
    val path: String,
    val payloadJson: String,
    val attempts: Int = 0,
    val lastError: String? = null,
    val status: SyncStatus = SyncStatus.PENDING,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val nextRetryAtMillis: Long? = null
) {
    val syncState: SyncState
        get() = when (status) {
            SyncStatus.CONFIRMED -> SyncState.CONFIRMED_ONLINE
            SyncStatus.FAILED, SyncStatus.CONFLICT -> SyncState.SYNC_FAILED
            SyncStatus.PENDING -> SyncState.PENDING_SYNC
        }
}

/** Operations the offline queue can replay (mirrors iOS SyncRecord.Operation). */
enum class SyncOperationType(val raw: String) {
    CREATE_RIDE("createRide"),
    CANCEL_RIDE("cancelRide"),
    RATE_RIDE("rateRide"),
    CREATE_PARCEL("createParcel"),
    CONFIRM_PARCEL_DELIVERY("confirmParcelDelivery"),
    UPDATE_DRIVER_STATUS("updateDriverStatus"),
    ACCEPT_REQUEST("acceptRequest"),
    DECLINE_REQUEST("declineRequest"),
    SUBMIT_PAYMENT("submitPayment"),
    CREATE_RATING("createRating"),
    CREATE_SUPPORT_TICKET("createSupportTicket"),
    PROPOSE_OFFER("proposeOffer"),
    ACCEPT_OFFER("acceptOffer"),
    DECLINE_OFFER("declineOffer"),
    COUNTER_OFFER("counterOffer"),
    CREATE_GOODS_DELIVERY("createGoodsDelivery"),
    CONFIRM_GOODS_DELIVERY("confirmGoodsDelivery"),
    CREATE_OFFLINE_REQUEST("createOfflineRequest");

    companion object {
        fun fromRaw(raw: String): SyncOperationType =
            entries.firstOrNull { it.raw == raw } ?: CREATE_RIDE
    }
}

/**
 * Cached privacy policy / terms (GET /privacy, GET /terms), one row per
 * kind+language. The cached copy is shown offline, labelled as cached.
 */
@Entity(tableName = "stored_legal_documents")
data class StoredLegalDocument(
    @PrimaryKey val id: String, // "$kind:$lang", e.g. "privacy:ar"
    val kind: String, // privacy | terms
    val lang: String, // ar | fr | en
    val title: String,
    val updatedAt: String?,
    val body: String,
    val cachedAtMillis: Long
)

/**
 * BUBU Offline request kept on the phone. statusRaw is the server
 * OfflineRequestStatus name (PENDING_SMS …) or PENDING_SYNC while the
 * request has not reached the server yet. It is NEVER shown as booked:
 * only status MATCHED with a ride_id is a confirmed booking.
 */
@Entity(tableName = "stored_offline_requests")
data class StoredOfflineRequest(
    @PrimaryKey val id: String,
    val phone: String,
    val pickup: String,
    val dropoff: String,
    val vehicleType: String, // car | motorcycle
    val proposedFare: Double?,
    val smsText: String,
    val statusRaw: String, // PENDING_SYNC | PENDING_SMS | DISPATCHED | ACCEPTED | MATCHED | EXPIRED | FAILED
    val rideId: String? = null,
    val createdAtMillis: Long
) {
    val isConfirmedBooking: Boolean get() = statusRaw == "MATCHED" && rideId != null
}

/**
 * Offline delivery-PIN confirmation (CONTRACTS_V2 §1), stored until `POST /sync/delivery-confirmations`
 * returns a per-event result. [pinCipher] is AES-GCM ciphertext (Android Keystore key, see FieldCipher);
 * the Room file itself is not encrypted (no SQLCipher in this app — documented limitation).
 * [statusRaw]: PENDING_SYNC | VERIFIED | REJECTED_PIN | REJECTED_SIGNATURE | DUPLICATE | EXPIRED | LOCKED | INVALID.
 */
@Entity(tableName = "stored_pin_confirmations")
data class StoredPinConfirmation(
    @PrimaryKey val eventId: String,
    val orderType: String,
    val orderId: String,
    val pinCipher: String,
    val confirmedAtDevice: String,
    val deviceId: String,
    val signature: String,
    val statusRaw: String,
    val detail: String? = null,
    val attempts: Int = 0,
    val createdAtMillis: Long,
    val syncedAtMillis: Long? = null,
)
