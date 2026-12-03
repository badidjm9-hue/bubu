package dz.kherja.app.data.repository

import android.content.Context
import android.net.Uri
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.model.ApprovalStatusResponse
import dz.kherja.app.data.model.CancelRideRequest
import dz.kherja.app.data.model.ConfirmDeliveryRequest
import dz.kherja.app.data.model.CounterOfferRequest
import dz.kherja.app.data.model.CreateRatingRequest
import dz.kherja.app.data.model.CreateWithdrawalRequest
import dz.kherja.app.data.model.DeclineRequest
import dz.kherja.app.data.model.Document
import dz.kherja.app.data.model.DocumentType
import dz.kherja.app.data.model.DriverProfile
import dz.kherja.app.data.model.DriverRequest
import dz.kherja.app.data.model.EarningsSummary
import dz.kherja.app.data.model.LocationUpdateRequest
import dz.kherja.app.data.model.Rating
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

    /** Updates the registered vehicle (D08 Carte Grise step). */
    suspend fun updateVehicle(vehicle: VehicleInput): DriverProfile? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.updateDriverProfile(dz.kherja.app.data.model.UpdateDriverRequest(vehicle = vehicle))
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

    suspend fun accept(request: DriverRequest): Trip? {
        val idempotencyKey = UUID.randomUUID().toString()
        sync.enqueue(
            operation = SyncOperationType.ACCEPT_REQUEST,
            method = "POST",
            path = "/drivers/requests/${request.id}/accept",
            payloadJson = "{}",
            idempotencyKey = idempotencyKey
        )
        val trip = if (networkMonitor.isOnline.value) {
            try {
                api.acceptRequest(request.id, idempotencyKey)
            } catch (e: Exception) {
                null // Queued; the sync service will retry it with the same key.
            }
        } else {
            null
        }
        // The request leaves the list ONLY on a confirmed accept. Offline or
        // failed accepts stay visible — the queued replay still owns them.
        if (trip != null) {
            sync.removeQueued(idempotencyKey)
            _requests.value = _requests.value.filterNot { it.id == request.id }
        }
        return trip
    }

    suspend fun decline(request: DriverRequest): Boolean {
        val idempotencyKey = UUID.randomUUID().toString()
        sync.enqueue(
            operation = SyncOperationType.DECLINE_REQUEST,
            method = "POST",
            path = "/drivers/requests/${request.id}/decline",
            payloadJson = "{}",
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) return false
        return try {
            api.declineRequest(request.id, DeclineRequest())
            sync.removeQueued(idempotencyKey)
            _requests.value = _requests.value.filterNot { it.id == request.id }
            true
        } catch (e: Exception) {
            // Queued; the request stays visible until the replay confirms.
            false
        }
    }

    /**
     * Driver counter-offer (inDrive-style): POST /rides/{id}/counter-offer.
     * The ride becomes `counter_offered`; the passenger accepts or declines.
     * The server resolves driver_id from the authenticated driver profile
     * when it is not supplied, so a null id is fine.
     */
    suspend fun counterOffer(rideId: String, counterFare: Double): RideOffer? {
        val idempotencyKey = UUID.randomUUID().toString()
        val driverId = try {
            getProfile()?.id
        } catch (e: Exception) {
            null
        }
        sync.enqueue(
            operation = SyncOperationType.COUNTER_OFFER,
            method = "POST",
            path = "/rides/$rideId/counter-offer",
            payloadJson = "{\"counter_fare\":$counterFare}",
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.counterOffer(rideId, idempotencyKey, CounterOfferRequest(counterFare, driverId))
                .also { sync.removeQueued(idempotencyKey) }
        } catch (e: Exception) {
            null // Queued; the sync service will retry it with the same key.
        }
    }

    /** Driver accepts a passenger's proposed price: the ride becomes `accepted` at that fare. */
    suspend fun acceptPassengerOffer(rideId: String, offerId: String): RideRequest? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.acceptOffer(rideId, offerId, UUID.randomUUID().toString())
        } catch (e: Exception) {
            null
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
        val location = LocationUpdateRequest(latitude ?: 36.7538, longitude ?: 3.0588)
        sync.enqueue(
            operation = SyncOperationType.UPDATE_DRIVER_STATUS,
            method = "POST",
            path = if (online) "/drivers/online" else "/drivers/offline",
            payloadJson = if (online) {
                dz.kherja.app.data.api.ApiClient.json.encodeToString(
                    LocationUpdateRequest.serializer(), location
                )
            } else "{}",
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) return true // Queued; replayed on reconnect.
        return try {
            if (online) api.goOnline(location) else api.goOffline()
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

    suspend fun updateLocation(latitude: Double, longitude: Double, heading: Double? = null) {
        if (!networkMonitor.isOnline.value) return
        try {
            api.updateDriverLocation(
                LocationUpdateRequest(latitude = latitude, longitude = longitude, heading = heading)
            )
        } catch (e: Exception) {
            // Location updates are best-effort and never queued.
        }
    }

    suspend fun advanceTrip(trip: Trip, status: dz.kherja.app.data.model.TripStatus): Trip? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.updateTripStatus(
                trip.id, UUID.randomUUID().toString(),
                UpdateTripStatusRequest(status = status)
            )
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

    suspend fun requestWithdrawal(amountDzd: Double, method: String, accountReference: String?): Withdrawal? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.createWithdrawal(
                UUID.randomUUID().toString(),
                CreateWithdrawalRequest(amountDzd = amountDzd, method = method, accountReference = accountReference)
            )
        } catch (e: Exception) {
            null
        }
    }

    suspend fun listWithdrawals(): List<Withdrawal> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listWithdrawals().data
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Ratings received by a driver (GET /ratings?target_type=driver&target_id=…). */
    suspend fun listRatings(targetType: String, targetId: String): List<dz.kherja.app.data.model.Rating> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listRatings(targetType = targetType, targetId = targetId).data
        } catch (e: Exception) {
            emptyList()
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

    /** Real negotiation history for a ride (GET /rides/{id}/offers). */
    suspend fun listOffers(rideId: String): List<RideOffer> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listOffers(rideId).data
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Driver rates the passenger after a completed trip (POST /ratings, target_type=rider). */
    suspend fun submitRating(targetId: String, stars: Int, comment: String?): Rating? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.createRating(
                UUID.randomUUID().toString(),
                CreateRatingRequest(targetType = "rider", targetId = targetId, stars = stars, comment = comment)
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Driver cancels an active ride (POST /rides/{id}/cancel). */
    suspend fun cancelRide(rideId: String): RideRequest? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.cancelRide(rideId, UUID.randomUUID().toString(), CancelRideRequest())
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parcel PIN confirmation, driver-side (POST /parcels/{id}/confirm-delivery).
     * Returns true only when the server confirms the PIN. Offline (or a
     * transient failure while online) queues the confirmation and returns
     * false with [lastConfirmQueued] true — delivery is NOT claimed.
     * A 4xx (wrong PIN) never queues.
     */
    var lastConfirmQueued: Boolean = false
        private set

    suspend fun confirmParcelDelivery(parcelId: String, pin: String): Boolean {
        val idempotencyKey = UUID.randomUUID().toString()
        val body = ConfirmDeliveryRequest(pin)
        if (!networkMonitor.isOnline.value) {
            sync.enqueue(
                operation = SyncOperationType.CONFIRM_PARCEL_DELIVERY,
                method = "POST",
                path = "/parcels/$parcelId/confirm-delivery",
                payloadJson = ApiClient.json.encodeToString(ConfirmDeliveryRequest.serializer(), body),
                idempotencyKey = idempotencyKey
            )
            lastConfirmQueued = true
            return false
        }
        return try {
            api.confirmParcelDelivery(parcelId, idempotencyKey, body)
            lastConfirmQueued = false
            true
        } catch (e: retrofit2.HttpException) {
            lastConfirmQueued = false
            false
        } catch (e: Exception) {
            sync.enqueue(
                operation = SyncOperationType.CONFIRM_PARCEL_DELIVERY,
                method = "POST",
                path = "/parcels/$parcelId/confirm-delivery",
                payloadJson = ApiClient.json.encodeToString(ConfirmDeliveryRequest.serializer(), body),
                idempotencyKey = idempotencyKey
            )
            lastConfirmQueued = true
            false
        }
    }

    /** Demo request shown before the backend exists (mirrors iOS demo data). */
    // REMOVED (Phase 2): demo requests were invented data. The list starts
    // empty and is filled only by GET /drivers/requests; see refreshRequests().
}
