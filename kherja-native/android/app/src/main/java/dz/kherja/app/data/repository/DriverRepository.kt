package dz.kherja.app.data.repository

import android.content.Context
import android.net.Uri
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.model.ApprovalStatusResponse
import dz.kherja.app.data.model.CounterOfferRequest
import dz.kherja.app.data.model.CreateWithdrawalRequest
import dz.kherja.app.data.model.DeclineRequest
import dz.kherja.app.data.model.Document
import dz.kherja.app.data.model.DocumentType
import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.DriverRequest
import dz.kherja.app.data.model.EarningsSummary
import dz.kherja.app.data.model.LocationUpdateRequest
import dz.kherja.app.data.model.RegisterDriverRequest
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.Trip
import dz.kherja.app.data.model.UpdateTripStatusRequest
import dz.kherja.app.data.model.VehicleInput
import dz.kherja.app.data.model.Withdrawal
import dz.kherja.app.data.model.wireValue
import dz.kherja.app.data.sync.OfflineSyncService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

/**
 * Driver-side data: registration, documents, online status, requests,
 * earnings, withdrawals (mirrors iOS DriverRepository).
 * Accept/decline are idempotent mutations — they go through the sync queue
 * when offline so a request is never double-accepted after a retry.
 */
class DriverRepository(
    private val context: Context,
    private val api: ApiService,
    private val networkMonitor: NetworkMonitor,
    private val sync: OfflineSyncService
) {
    private val _requests = MutableStateFlow<List<DriverRequest>>(emptyList())
    val requests: StateFlow<List<DriverRequest>> = _requests.asStateFlow()

    private val _earnings = MutableStateFlow<EarningsSummary?>(null)
    val earnings: StateFlow<EarningsSummary?> = _earnings.asStateFlow()

    suspend fun registerDriver(vehicle: VehicleInput): DriverProfile? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.registerDriver(RegisterDriverRequest(vehicle = vehicle))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getProfile(): DriverProfile? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getDriverProfile()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getApprovalStatus(): ApprovalStatusResponse? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getApprovalStatus()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun refreshRequests() {
        if (!networkMonitor.isOnline.value) return
        _requests.value = try {
            api.listDriverRequests().data
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Sets the driver online/offline. Returns true when the server confirmed
     * it OR the change was queued while offline. Returns false on a live
     * failure — including HTTP 403 (driver not approved), which the caller
     * surfaces as the approval gate instead of silently staying offline.
     * The queued go-online entry carries the real [LocationUpdateRequest]
     * JSON, not a synthetic `{"online": true}` body.
     */
    suspend fun setOnline(online: Boolean, latitude: Double? = null, longitude: Double? = null): Boolean {
        val idempotencyKey = UUID.randomUUID().toString()
        // No GPS fix = no position: never invent one (the app used to send the centre of Algiers).
        val location = if (latitude != null && longitude != null) LocationUpdateRequest(latitude, longitude) else null
        sync.enqueue(
            operation = SyncOperationType.UPDATE_DRIVER_STATUS,
            method = "POST",
            path = if (online) "/drivers/online" else "/drivers/offline",
            payloadJson = if (online && location != null) {
                dz.kherja.app.data.api.ApiClient.json.encodeToString(
                    LocationUpdateRequest.serializer(), location
                )
            } else "{}",
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) return true // Queued; replayed on reconnect.
        return try {
            if (!online) api.goOffline() else if (location != null) api.goOnline(location) else api.goOnlineWithoutPosition()
            sync.removeQueued(idempotencyKey)
            true
        } catch (e: retrofit2.HttpException) {
            // 403 = not approved (or not online-eligible): do NOT pretend the
            // driver is online. The queued entry stays for a later retry
            // only if the failure was transient; a 403 is a hard gate, so
            // drop the queued entry to avoid replaying a forbidden request.
            if (e.code() == 403) sync.removeQueued(idempotencyKey)
            false
        } catch (e: Exception) {
            // Queued; the sync service will retry it with the same key.
            true
        }
    }

    /** Fixes taken without a connection (or whose send failed) wait here; [flushLocation] sends the newest one on reconnect. */
    val locationBuffer = LocationBuffer()

    suspend fun updateLocation(latitude: Double, longitude: Double, heading: Double? = null) {
        val fix = LocationUpdateRequest(latitude = latitude, longitude = longitude, heading = heading, recordedAt = java.time.Instant.now().toString())
        if (!networkMonitor.isOnline.value) { locationBuffer.add(fix); return }
        try {
            api.updateDriverLocation(fix)
        } catch (e: Exception) {
            locationBuffer.add(fix) // best-effort: kept for the next flush, never queued as a mutation
        }
    }

    /** Reconnect: the newest buffered fix is the driver's position now (the server stores one position, no track). True when something was sent. */
    suspend fun flushLocation(): Boolean {
        val p = locationBuffer.newest() ?: return false
        if (!networkMonitor.isOnline.value) return false
        return try { api.updateDriverLocation(p); locationBuffer.clear(); true } catch (e: Exception) { false }
    }

    suspend fun advanceTrip(trip: Trip, status: dz.kherja.app.data.model.TripStatus): Trip? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.updateTripStatus(trip.id, UUID.randomUUID().toString(), UpdateTripStatusRequest(status = status))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun refreshEarnings(period: String = "week") {
        if (!networkMonitor.isOnline.value) return
        _earnings.value = try {
            api.getEarnings(period)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun listDocuments(): List<Document> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listDocuments().data
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Uploads a document photo. Requires connectivity; offline the UI must say so. */
    suspend fun uploadDocument(type: DocumentType, fileUri: Uri): Document? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            val bytes = context.contentResolver.openInputStream(fileUri)?.use { it.readBytes() }
                ?: return null
            uploadDocumentBytes(type, bytes)
        } catch (e: Exception) {
            null
        }
    }

    /** Uploads already-read JPEG bytes (camera capture path). */
    suspend fun uploadDocumentBytes(type: DocumentType, jpegBytes: ByteArray): Document? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            val part = MultipartBody.Part.createFormData(
                "file", "document.jpg",
                jpegBytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
            )
            api.uploadDocument(type.wireValue(), part)
        } catch (e: Exception) {
            null
        }
    }

    /** Demo request shown before the backend exists (mirrors iOS demo data). */
    // REMOVED (Phase 2): demo requests were invented data. The list starts
    // empty and is filled only by GET /drivers/requests; see refreshRequests().
}
