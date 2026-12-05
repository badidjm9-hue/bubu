package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.apiErrorCode
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.StoredParcel
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.model.AssignParcelRequest
import dz.kherja.app.data.model.ConfirmDeliveryRequest
import dz.kherja.app.data.model.CreateParcelRequest
import dz.kherja.app.data.model.CreateTrackingEventRequest
import dz.kherja.app.data.model.EstimateParcelRequest
import dz.kherja.app.data.model.EstimateParcelResponse
import dz.kherja.app.data.model.Parcel
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.ParcelTrackingEvent
import dz.kherja.app.data.model.ParcelTrackingResponse
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.PlaceInput
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.sync.OfflineSyncService
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Parcels: same offline contract as rides. A parcel is only "delivered"
 * after the recipient PIN is confirmed by the server (mirrors iOS
 * ParcelRepository). The 4-digit delivery PIN comes ONLY from the server
 * (`delivery_pin`, returned at creation); the client never generates one —
 * a client-generated PIN would be rejected by the server, which stores
 * only its own hash. The PIN is shown to the sender only and is never
 * logged.
 */
class ParcelRepository(
    private val api: ApiService,
    private val db: KherjaDatabase,
    private val networkMonitor: NetworkMonitor,
    private val sync: OfflineSyncService
) {
    fun observeParcels(): Flow<List<StoredParcel>> = db.parcelDao().observeAll()

    suspend fun estimate(
        pickup: Place,
        destination: Place,
        size: ParcelSize,
        weightKg: Double
    ): EstimateParcelResponse? {
        if (!networkMonitor.isOnline.value) {
            // Offline: no estimate (the server prices parcels; an invented fare is never shown).
            return null
        }
        return try {
            api.estimateParcel(
                EstimateParcelRequest(
                    pickup = PlaceInput(pickup.addressText, pickup.latitude, pickup.longitude, pickup.placeName),
                    dropoff = PlaceInput(destination.addressText, destination.latitude, destination.longitude, destination.placeName),
                    size = size,
                    weightKg = weightKg
                )
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Books a parcel. Returns the parcel with the SERVER-issued delivery PIN (sender only). */
    suspend fun book(
        pickup: Place,
        destination: Place,
        recipientName: String,
        recipientPhone: String,
        size: ParcelSize,
        weightKg: Double,
        description: String?,
        priceDzd: Double,
        preferFemaleDriver: Boolean = false
    ): Parcel {
        val idempotencyKey = UUID.randomUUID().toString()
        val request = CreateParcelRequest(
            pickup = PlaceInput(pickup.addressText, pickup.latitude, pickup.longitude, pickup.placeName),
            dropoff = PlaceInput(destination.addressText, destination.latitude, destination.longitude, destination.placeName),
            recipientName = recipientName,
            recipientPhone = recipientPhone,
            size = size,
            weightKg = weightKg,
            description = description,
            paymentMethod = PaymentMethod.CASH,
            preferFemaleDriver = preferFemaleDriver.takeIf { it },
            clientEventId = idempotencyKey
        )
        val local = Parcel(
            pickup = pickup, dropoff = destination,
            recipientName = recipientName, recipientPhone = recipientPhone,
            size = size, weightKg = weightKg, description = description,
            priceDzd = priceDzd, syncState = SyncState.PENDING_SYNC
        ).apply { this.idempotencyKey = idempotencyKey }
        // ONE idempotency key: enqueued first, reused for the live call,
        // deleted from the queue on live success. A parcel created offline
        // has NO delivery PIN yet — the server issues it at creation.
        sync.enqueue(
            operation = SyncOperationType.CREATE_PARCEL,
            method = "POST",
            path = "/parcels",
            payloadJson = ApiClient.json.encodeToString(CreateParcelRequest.serializer(), request),
            idempotencyKey = idempotencyKey
        )
        if (networkMonitor.isOnline.value) {
            try {
                val confirmed = api.createParcel(idempotencyKey, request)
                sync.removeQueued(idempotencyKey)
                // The PIN is the server-returned one (delivery_pin, creation
                // only) — never a locally generated value.
                val withPin = confirmed.copy(syncState = SyncState.CONFIRMED_ONLINE)
                storeParcel(withPin)
                return withPin
            } catch (e: retrofit2.HttpException) {
                // 4xx: the server will refuse the replay too (e.g. 403 women-driver option) — drop it, report failure, never retry forever.
                if (e.code() in 400..499) {
                    sync.removeQueued(idempotencyKey)
                    return local.copy(syncState = SyncState.SYNC_FAILED).apply { errorCode = e.apiErrorCode() }
                }
            } catch (e: Exception) {
                // Server error: the queued entry stays and the sync service
                // will retry it with the SAME key.
            }
        }
        storeParcel(local)
        return local
    }

    /** Server parcel list (GET /parcels), newest first. Empty offline. */
    suspend fun listParcels(status: dz.kherja.app.data.model.ParcelStatus? = null): List<Parcel> {
        if (!networkMonitor.isOnline.value) return emptyList()
        return try {
            api.listParcels(status = status).data
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun getParcel(parcelId: String): Parcel? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getParcel(parcelId)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun cancelParcel(parcelId: String): Parcel? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.cancelParcel(parcelId, UUID.randomUUID().toString())
        } catch (e: Exception) {
            null
        }
    }

    /** Assigns a parcel to a driver (admin / dispatcher path). */
    suspend fun assignParcel(parcelId: String, driverId: String): Parcel? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.assignParcel(parcelId, AssignParcelRequest(driverId))
        } catch (e: Exception) {
            null
        }
    }

    suspend fun tracking(parcelId: String): ParcelTrackingResponse? {
        // Offline: the last cached stage only (Room) — never invent progress.
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getParcelTracking(parcelId)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Returns true only when the server confirms the PIN. Offline returns
     * false and queues it. A wrong PIN (HTTP 4xx) is NOT queued: the queued
     * entry would be replayed forever against a code the server will never
     * accept, and the UI must say "PIN not confirmed", not "queued".
     * `lastConfirmQueued` tells the caller which failure it was.
     */
    var lastConfirmQueued: Boolean = false
        private set

    suspend fun confirmDelivery(parcelId: String, pin: String): Boolean {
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
            return false // NOT confirmed — queued only; UI must say "Pending Synchronization".
        }
        return try {
            api.confirmParcelDelivery(parcelId, idempotencyKey, body)
            lastConfirmQueued = false
            true
        } catch (e: retrofit2.HttpException) {
            // 4xx (wrong PIN, not found, not authorised): never queue.
            lastConfirmQueued = false
            false
        } catch (e: Exception) {
            // Transient / network failure while online: queue for retry.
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

    suspend fun advanceStage(parcelId: String, stage: ParcelStage, note: String? = null): ParcelTrackingEvent? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.createTrackingEvent(
                parcelId, UUID.randomUUID().toString(),
                CreateTrackingEventRequest(stage = stage, note = note)
            )
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun storeParcel(parcel: Parcel) {
        db.parcelDao().insert(
            StoredParcel(
                id = parcel.id,
                recipientName = parcel.recipientName,
                recipientPhone = parcel.recipientPhone,
                destinationName = parcel.dropoff.displayName,
                priceDzd = parcel.priceDzd,
                stageRaw = parcel.currentStage.name,
                syncStateRaw = parcel.syncState.name,
                createdAtMillis = System.currentTimeMillis(),
                deliveryPin = parcel.deliveryPin
            )
        )
    }
}
