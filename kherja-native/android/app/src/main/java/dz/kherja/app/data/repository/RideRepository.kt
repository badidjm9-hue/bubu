package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.apiErrorCode
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.StoredOfflineRequest
import dz.kherja.app.data.local.StoredRide
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.model.CancelRideRequest
import dz.kherja.app.data.model.CreateOfflineRequestRequest
import dz.kherja.app.data.model.CreatePaymentRequest
import dz.kherja.app.data.model.CreateRatingRequest
import dz.kherja.app.data.model.CreateRideRequest
import dz.kherja.app.data.model.EstimateRideRequest
import dz.kherja.app.data.model.FareEstimate
import dz.kherja.app.data.model.OfflineRequest
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.PaymentReceiptResponse
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.PlaceInput
import dz.kherja.app.data.model.ProposeOfferRequest
import dz.kherja.app.data.model.Rating
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.Trip
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.data.sync.OfflineSyncService
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll

/**
 * Rides: online path talks to the API; offline path stores locally and
 * queues a sync record. A ride created offline is returned with
 * `syncState == PENDING_SYNC` — the UI must say so, not "booked"
 * (mirrors iOS RideRepository).
 */
class RideRepository(
    private val api: ApiService,
    private val db: KherjaDatabase,
    private val networkMonitor: NetworkMonitor,
    private val sync: OfflineSyncService
) {
    private val settlement = TripSettlement(
        gateway = object : SettlementGateway {
            override suspend fun createRating(idempotencyKey: String, request: CreateRatingRequest) =
                call { api.createRating(idempotencyKey, request) }
            override suspend fun myRatings(targetType: String, targetId: String) =
                call { api.listRatings(targetType, targetId, mine = true).data }
            override suspend fun ridePayment(rideId: String) = call { api.getRidePayment(rideId) }
            override suspend fun createPayment(idempotencyKey: String, request: CreatePaymentRequest) =
                call { api.createPayment(idempotencyKey, request) }
            override suspend fun getPayment(paymentId: String) = call { api.getPayment(paymentId) }
            override suspend fun confirmCash(paymentId: String, idempotencyKey: String) =
                call { api.confirmCashPayment(paymentId, idempotencyKey) }
        },
        queue = object : SettlementQueue {
            override suspend fun enqueueRating(idempotencyKey: String, request: CreateRatingRequest) {
                sync.enqueue(
                    operation = SyncOperationType.CREATE_RATING,
                    method = "POST",
                    path = "/ratings",
                    payloadJson = ApiClient.json.encodeToString(CreateRatingRequest.serializer(), request),
                    idempotencyKey = idempotencyKey
                )
            }
            override suspend fun removeQueued(idempotencyKey: String) = sync.removeQueued(idempotencyKey)
        },
        isOnline = { networkMonitor.isOnline.value }
    )

    /** Maps Retrofit's HttpException to the Android-free [SettlementHttpException]. */
    private suspend fun <T> call(block: suspend () -> T): T = try {
        block()
    } catch (e: retrofit2.HttpException) {
        throw SettlementHttpException(e.code(), e.message())
    }

    fun observeHistory(): Flow<List<StoredRide>> = db.rideDao().observeAll()

    suspend fun history(): List<StoredRide> = db.rideDao().getAll()

    suspend fun estimate(
        pickup: Place,
        destination: Place,
        vehicleType: VehicleType
    ): List<FareEstimate> {
        // Offline: NO estimate. Fares are priced by the server only; an invented offline fare is never shown.
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.estimateRide(
                EstimateRideRequest(
                    pickup = PlaceInput(pickup.addressText, pickup.latitude, pickup.longitude, pickup.placeName),
                    dropoff = PlaceInput(destination.addressText, destination.latitude, destination.longitude, destination.placeName),
                    vehicleType = vehicleType
                )
            ).estimates
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Server estimates for BOTH vehicles in parallel (the API answers one vehicle per call when `vehicle_type` is
     * sent, and rejects an explicit null). Offline or on failure the list is empty: never an invented number.
     */
    suspend fun estimateAll(pickup: Place, destination: Place): List<FareEstimate> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return kotlinx.coroutines.coroutineScope {
            listOf(VehicleType.CAR, VehicleType.MOTORCYCLE).map { t -> async { estimate(pickup, destination, t).firstOrNull { it.vehicleType == t } } }.awaitAll().filterNotNull()
        }
    }

    suspend fun book(
        pickup: Place,
        destination: Place,
        vehicleType: VehicleType,
        paymentMethod: PaymentMethod,
        fareDzd: Double,
        proposedFare: Double? = null,
        preferFemaleDriver: Boolean = false
    ): RideRequest {
        val idempotencyKey = UUID.randomUUID().toString()
        // inDrive-style: when the passenger proposes a price the server
        // creates the ride in status `offered` at that fare (and records the
        // passenger's offer); without a proposal it estimates the fare and
        // the ride starts in `searching`.
        val request = CreateRideRequest(
            pickup = PlaceInput(pickup.addressText, pickup.latitude, pickup.longitude, pickup.placeName),
            dropoff = PlaceInput(destination.addressText, destination.latitude, destination.longitude, destination.placeName),
            vehicleType = vehicleType,
            paymentMethod = paymentMethod,
            proposedFare = proposedFare,
            preferFemaleDriver = preferFemaleDriver.takeIf { it },
            // Same value as the Idempotency-Key: the server dedupes replays from the offline queue on it too.
            clientEventId = idempotencyKey
        )
        val local = RideRequest(
            // The local row's id IS the outbox key: reconcileOutbox() can tell "still queued" from "already created on the server".
            id = idempotencyKey, pickup = pickup, dropoff = destination, vehicleType = vehicleType,
            status = if (proposedFare != null) RideStatus.OFFERED else RideStatus.SEARCHING,
            fareDzd = fareDzd,
            paymentMethod = paymentMethod, syncState = SyncState.PENDING_SYNC,
            preferFemaleDriver = preferFemaleDriver.takeIf { it }
        ).apply { this.idempotencyKey = idempotencyKey }

        // ONE idempotency key for this mutation: it is enqueued first and
        // reused verbatim for the live call; on live success the queue entry
        // is deleted, so the mutation can never be applied twice.
        sync.enqueue(
            operation = SyncOperationType.CREATE_RIDE,
            method = "POST",
            path = "/rides",
            payloadJson = ApiClient.json.encodeToString(CreateRideRequest.serializer(), request),
            idempotencyKey = idempotencyKey
        )
        if (networkMonitor.isOnline.value) {
            try {
                val confirmed = api.createRide(idempotencyKey, request)
                sync.removeQueued(idempotencyKey)
                storeRide(confirmed.copy(syncState = SyncState.CONFIRMED_ONLINE))
                return confirmed.copy(syncState = SyncState.CONFIRMED_ONLINE)
            } catch (e: retrofit2.HttpException) {
                // 4xx (invalid fare, validation, not authorised): the server
                // will reject the replay too — drop the queued entry and
                // return the ride as SYNC_FAILED so the UI shows the error
                // and a retry instead of "Pending Synchronization".
                if (e.code() in 400..499) {
                    sync.removeQueued(idempotencyKey)
                    val code = e.apiErrorCode()
                    // Refused by the server = never created: it is NOT written to the trip history (no phantom "active" ride).
                    return local.copy(syncState = SyncState.SYNC_FAILED).apply { errorCode = code }
                }
                // 5xx: the queued entry stays and the sync service retries.
            } catch (e: Exception) {
                // Server error / network failure: the queued entry stays and
                // the sync service will retry it with the SAME key.
            }
        }
        storeRide(local)
        return local
    }

    /**
     * The server ride that a queued offline [local] ride became, or null while it is still queued / not found.
     * "Confirmed" = its outbox entry is gone; then the newest open server ride of the passenger is it (one open request at a time).
     */
    suspend fun resolveQueuedRide(local: RideRequest): RideRequest? {
        if (!networkMonitor.isOnline.value || sync.isQueued(local.idempotencyKey)) return null
        return refreshHistoryFromServer().firstOrNull { it.status.isActive }?.copy(syncState = SyncState.CONFIRMED_ONLINE)
            ?.also { runCatching { db.rideDao().deleteById(local.id) } }
    }

    /** The outbox gave up on this queued ride (it was never created on the server). */
    suspend fun queuedRideFailed(local: RideRequest): Boolean = sync.isFailed(local.idempotencyKey)

    /** Why the outbox gave up on [local] (the server's error code when it sent one), else null. */
    suspend fun queuedRideError(local: RideRequest): String? = sync.lastError(local.idempotencyKey)

    suspend fun cancel(ride: RideRequest, reason: String = "changed_plans") {
        val idempotencyKey = UUID.randomUUID().toString()
        val body = CancelRideRequest(reason = reason)
        sync.enqueue(
            operation = SyncOperationType.CANCEL_RIDE,
            method = "POST",
            path = "/rides/${ride.id}/cancel",
            payloadJson = ApiClient.json.encodeToString(CancelRideRequest.serializer(), body),
            idempotencyKey = idempotencyKey
        )
        if (networkMonitor.isOnline.value) {
            try {
                api.cancelRide(ride.id, idempotencyKey, body)
                sync.removeQueued(idempotencyKey)
            } catch (e: Exception) {
                // Queued; the sync service will retry it with the same key.
            }
        }
    }

    /**
     * Rates a trip. Success is reported ONLY from the server's answer: [RatingResult.Accepted] / [RatingResult.AlreadyRated] mean the
     * rating is recorded; [RatingResult.Queued] (offline / 5xx) is queued for retry and is NOT a success.
     */
    suspend fun submitTripRating(tripId: String, stars: Int, comment: String?): RatingResult =
        settlement.submitTripRating(tripId, stars, comment)

    /** True/false from the server, null when unknown (offline / error). */
    suspend fun hasRatedTrip(tripId: String): Boolean? = settlement.hasRatedTrip(tripId)

    /**
     * Local rows created offline (id = outbox key): while the outbox still holds the key they stay "waiting for network";
     * once the key is gone the server created the ride (its own row arrives with the next history refresh) so the local copy goes;
     * when the outbox gave up, the row becomes "not sent" (SYNC_FAILED). Never turns a queued row into a success.
     */
    suspend fun reconcileOutbox() {
        for (row in db.rideDao().getAll().filter { it.syncStateRaw == SyncState.PENDING_SYNC.name }) {
            when {
                sync.isFailed(row.id) -> db.rideDao().insert(row.copy(syncStateRaw = SyncState.SYNC_FAILED.name))
                !sync.isQueued(row.id) -> db.rideDao().deleteById(row.id)
            }
        }
    }

    suspend fun refreshHistoryFromServer(): List<RideRequest> {
        runCatching { reconcileOutbox() }
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            val list = api.listRides(page = 1, pageSize = 20)
            list.data.forEach { storeRide(it.copy(syncState = SyncState.CONFIRMED_ONLINE)) }
            list.data
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------------------------------------------------------------- Negotiation
    /** Passenger proposes (or re-proposes) a price for a ride. */
    suspend fun proposeOffer(rideId: String, proposedFare: Double): RideOffer? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.proposeOffer(rideId, UUID.randomUUID().toString(), ProposeOfferRequest(proposedFare))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun listOffers(rideId: String): List<RideOffer> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listOffers(rideId).data
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Accept an offer (a driver counter-offer, as the rider). Ride becomes `accepted`. */
    suspend fun acceptOffer(rideId: String, offerId: String): RideRequest? {
        val idempotencyKey = UUID.randomUUID().toString()
        sync.enqueue(
            operation = SyncOperationType.ACCEPT_OFFER,
            method = "POST",
            path = "/rides/$rideId/offers/$offerId/accept",
            payloadJson = "{}",
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.acceptOffer(rideId, offerId, idempotencyKey).also {
                sync.removeQueued(idempotencyKey)
                storeRide(it.copy(syncState = SyncState.CONFIRMED_ONLINE))
            }
        } catch (e: Exception) {
            null // Queued; the sync service will retry it with the same key.
        }
    }


    // ---------------------------------------------------------------- Multi-driver negotiation (driver-offers)
    /** GET /rides/{id}/driver-offers; null when offline or on any error (the caller keeps its previous list). */
    suspend fun listDriverOffers(rideId: String): dz.kherja.app.data.model.PassengerOfferList? {
        if (!networkMonitor.isOnline.value) return null
        return try { api.listPassengerDriverOffers(rideId) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
    }

    private suspend fun <T> offerCall(block: suspend () -> T): Pair<T?, Int> {
        if (!networkMonitor.isOnline.value) return null to 0
        return try { block() to 200 } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: retrofit2.HttpException) { null to e.code() } catch (e: Exception) { null to 0 }
    }

    suspend fun counterDriverOffer(threadId: String, fareDzd: Double, expectedVersion: Int?): dz.kherja.app.data.model.OfferActionResult {
        val (r, code) = offerCall { api.counterPassengerOffer(threadId, UUID.randomUUID().toString(), dz.kherja.app.data.model.DriverOfferCounterBody(fareDzd, expectedVersion)) }
        return dz.kherja.app.data.model.OfferActionResult(r != null, code, offer = r)
    }

    /** Passenger confirms the driver's CURRENT price; on success the returned ride is stored (the trip exists). */
    suspend fun acceptDriverOffer(threadId: String): dz.kherja.app.data.model.OfferActionResult {
        val (r, code) = offerCall { api.acceptPassengerOffer(threadId, UUID.randomUUID().toString()) }
        r?.ride?.let { storeRide(it.copy(syncState = SyncState.CONFIRMED_ONLINE)) }
        return dz.kherja.app.data.model.OfferActionResult(r != null, code, ride = r?.ride, offer = r?.offer)
    }

    suspend fun rejectDriverOffer(threadId: String): dz.kherja.app.data.model.OfferActionResult {
        val (r, code) = offerCall { api.rejectPassengerOffer(threadId, UUID.randomUUID().toString()) }
        return dz.kherja.app.data.model.OfferActionResult(r != null, code, offer = r)
    }

    suspend fun declineOffer(rideId: String, offerId: String): RideRequest? {
        val idempotencyKey = UUID.randomUUID().toString()
        sync.enqueue(
            operation = SyncOperationType.DECLINE_OFFER,
            method = "POST",
            path = "/rides/$rideId/offers/$offerId/decline",
            payloadJson = "{}",
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.declineOffer(rideId, offerId).also { sync.removeQueued(idempotencyKey) }
        } catch (e: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- Trip (live polling)
    suspend fun getRide(rideId: String): RideRequest? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getRide(rideId)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun getTrip(tripId: String): Trip? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getTrip(tripId)
        } catch (e: Exception) {
            null
        }
    }

    /** The rider's currently active trip, if any (GET /trips/active). */
    suspend fun getActiveTrip(): Trip? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getActiveTrip().trip
        } catch (e: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------- Payments (cash)
    /**
     * Cash payment for a completed ride: creates the payment and confirms
     * the cash handover server-side. Returns true only when the server
     * confirms. Digital is NOT handled here — digital payment is still
     * "coming soon" and must never be faked as paid.
     */
    suspend fun confirmCashPaymentForRide(ride: RideRequest): PaymentResult {
        val result = settlement.settleCash(ride.id, ride.fareDzd, ride.paymentMethod)
        // The receipt screen loads the payment by id: remember the ride's payment once the server confirmed it.
        if (result.isConfirmed) lastPaymentId = try { api.getRidePayment(ride.id).id } catch (e: Exception) { null }
        return result
    }

    /** Id of the payment created by the last confirmed cash payment (used to load its receipt). */
    var lastPaymentId: String? = null
        private set

    /** GET /payments/{id}/receipt; null when offline or the server has no receipt. */
    suspend fun getReceipt(paymentId: String): PaymentReceiptResponse? {
        if (!networkMonitor.isOnline.value) return null
        return try { api.getPaymentReceipt(paymentId) } catch (e: Exception) { null }
    }

    // ---------------------------------------------------------------- Ratings
    suspend fun listRatings(targetType: String, targetId: String): List<Rating> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listRatings(targetType = targetType, targetId = targetId).data
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------------------------------------------------------------- BUBU Offline (SMS)
    /**
     * Submits an offline SMS ride request. Online: POST /offline-requests
     * (server stores it as `pending_sms` — NOT a booking). Offline: the
     * request is stored on the phone as Pending Synchronization and queued
     * for /sync/queue; the UI must show it as "not booked yet".
     * Returns the stored local row id on the offline path.
     */
    suspend fun createOfflineRequest(
        phone: String,
        pickup: String,
        dropoff: String,
        vehicleType: VehicleType,
        proposedFare: Double?
    ): OfflineRequest? {
        val request = CreateOfflineRequestRequest(
            phone = phone, pickup = pickup, dropoff = dropoff,
            vehicleType = vehicleType, proposedFare = proposedFare, channel = "sms"
        )
        val smsText = OfflineRequest.smsText(pickup, dropoff, proposedFare)
        val localId = UUID.randomUUID().toString()
        if (networkMonitor.isOnline.value) {
            try {
                val confirmed = api.createOfflineRequest(request)
                db.offlineRequestDao().insert(
                    StoredOfflineRequest(
                        id = confirmed.id, phone = phone, pickup = pickup, dropoff = dropoff,
                        vehicleType = vehicleType.name.lowercase(), proposedFare = proposedFare,
                        smsText = confirmed.smsText, statusRaw = confirmed.status.name,
                        rideId = confirmed.rideId, createdAtMillis = System.currentTimeMillis()
                    )
                )
                return confirmed
            } catch (e: Exception) {
                // Fall through to the offline path: queued, pending.
            }
        }
        val payload = ApiClient.json.encodeToString(CreateOfflineRequestRequest.serializer(), request)
        sync.enqueue(
            operation = SyncOperationType.CREATE_OFFLINE_REQUEST,
            method = "POST",
            path = "/offline-requests",
            payloadJson = payload
        )
        db.offlineRequestDao().insert(
            StoredOfflineRequest(
                id = localId, phone = phone, pickup = pickup, dropoff = dropoff,
                vehicleType = vehicleType.name.lowercase(), proposedFare = proposedFare,
                smsText = smsText, statusRaw = "PENDING_SYNC",
                createdAtMillis = System.currentTimeMillis()
            )
        )
        return null
    }

    /** Polls the server for an offline request's status (pending_sms -> matched). */
    suspend fun getOfflineRequest(id: String): OfflineRequest? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getOfflineRequest(id).also { server ->
                db.offlineRequestDao().updateStatus(server.id, server.status.name, server.rideId)
            }
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun storeRide(ride: RideRequest) {
        db.rideDao().insert(
            StoredRide(
                id = ride.id,
                pickupName = ride.pickup.displayName,
                destinationName = ride.dropoff.displayName,
                fareDzd = ride.fareDzd,
                vehicleType = ride.vehicleType.name,
                statusRaw = ride.status.name,
                syncStateRaw = ride.syncState.name,
                createdAtMillis = System.currentTimeMillis(),
                driverName = ride.driver?.user?.fullName,
                paymentMethod = ride.paymentMethod.name
            )
        )
    }
}
