package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiClient
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.model.CreateGoodsDeliveryRequest
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.GoodsDelivery
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.sync.OfflineSyncService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Goods delivery: food, parcels, clothes, documents (POST /goods-deliveries).
 * Food is a goods-delivery category; there is no restaurant/menu feature.
 * The 4-digit delivery PIN is returned ONLY at creation (delivery_pin) and
 * is held in memory for the sender to share at handover — it is never
 * logged and never sent back to the server. Confirmation is PIN-only.
 */
class GoodsRepository(
    private val api: ApiService,
    private val db: KherjaDatabase,
    private val networkMonitor: NetworkMonitor,
    private val sync: OfflineSyncService
) {
    private val _deliveries = MutableStateFlow<List<GoodsDelivery>>(emptyList())
    val deliveries: StateFlow<List<GoodsDelivery>> = _deliveries.asStateFlow()

    private val _lastPin = MutableStateFlow<String?>(null)
    /** The PIN of the most recently created delivery (sender-side only). */
    val lastPin: StateFlow<String?> = _lastPin.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    suspend fun create(
        category: GoodsCategory,
        pickupAddress: String,
        dropoffAddress: String,
        description: String?,
        weightKg: Double?,
        fare: Double?,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        pickup: dz.kherja.app.data.model.Place? = null,
        dropoff: dz.kherja.app.data.model.Place? = null
    ): GoodsDelivery? {
        val idempotencyKey = UUID.randomUUID().toString()
        // With coordinates the server prices the REAL distance; without them it falls back to a default one.
        val request = CreateGoodsDeliveryRequest(
            category = category,
            pickupAddress = pickupAddress,
            dropoffAddress = dropoffAddress,
            pickup = pickup?.takeIf { it.latitude != null }?.let { dz.kherja.app.data.model.PlaceInput(it.addressText, it.latitude, it.longitude, it.placeName) },
            dropoff = dropoff?.takeIf { it.latitude != null }?.let { dz.kherja.app.data.model.PlaceInput(it.addressText, it.latitude, it.longitude, it.placeName) },
            description = description,
            weightKg = weightKg,
            fare = fare,
            paymentMethod = paymentMethod,
            clientEventId = idempotencyKey
        )
        // ONE idempotency key: enqueued first, reused for the live call,
        // deleted from the queue on live success.
        sync.enqueue(
            operation = SyncOperationType.CREATE_GOODS_DELIVERY,
            method = "POST",
            path = "/goods-deliveries",
            payloadJson = ApiClient.json.encodeToString(CreateGoodsDeliveryRequest.serializer(), request),
            idempotencyKey = idempotencyKey
        )
        if (!networkMonitor.isOnline.value) {
            // Offline: queued for /sync/queue; the delivery is NOT created yet.
            _lastError.value = "offline_queued"
            return null
        }
        return try {
            val created = api.createGoodsDelivery(idempotencyKey, request)
            sync.removeQueued(idempotencyKey)
            _lastPin.value = created.deliveryPin
            _lastError.value = null
            _deliveries.value = listOf(created) + _deliveries.value
            created
        } catch (e: retrofit2.HttpException) {
            // 4xx: the server will refuse the replay too — never keep it in the outbox.
            if (e.code() in 400..499) sync.removeQueued(idempotencyKey)
            _lastError.value = e.message
            null
        } catch (e: Exception) {
            _lastError.value = e.message
            null
        }
    }

    /** Server price for the real request (null offline / on error: never invented). */
    suspend fun estimate(category: GoodsCategory, pickup: dz.kherja.app.data.model.Place, dropoff: dz.kherja.app.data.model.Place, weightKg: Double?): dz.kherja.app.data.model.GoodsEstimate? {
        if (!networkMonitor.isOnline.value) return null
        fun place(p: dz.kherja.app.data.model.Place) = p.takeIf { it.latitude != null }?.let { dz.kherja.app.data.model.PlaceInput(it.addressText, it.latitude, it.longitude, it.placeName) }
        return try {
            api.estimateGoods(CreateGoodsDeliveryRequest(category = category, pickupAddress = pickup.addressText, dropoffAddress = dropoff.addressText, pickup = place(pickup), dropoff = place(dropoff), weightKg = weightKg))
        } catch (e: Exception) { null }
    }

    suspend fun refresh() {
        if (!networkMonitor.isOnline.value) return
        try {
            _deliveries.value = api.listGoodsDeliveries().data
        } catch (e: Exception) {
            // Offline: keep the last list.
        }
    }

    suspend fun getDelivery(id: String): GoodsDelivery? {
        if (!networkMonitor.isOnline.value) return null
        return try {
            api.getGoodsDelivery(id)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * PIN-only delivery confirmation (POST /goods-deliveries/{id}/confirm-delivery).
     * Offline it queues the serialized ConfirmDeliveryRequest and returns
     * false (NOT confirmed). A wrong PIN returns false (server 401).
     */
    /** Goods-delivery PIN confirmation. Same contract as parcels: a wrong
     * PIN (HTTP 4xx) is never queued for replay; only offline / transient
     * failures are queued. */
    var lastConfirmQueued: Boolean = false
        private set

    suspend fun confirmDelivery(id: String, pin: String): Boolean {
        val idempotencyKey = UUID.randomUUID().toString()
        val body = dz.kherja.app.data.model.ConfirmDeliveryRequest(pin)
        if (!networkMonitor.isOnline.value) {
            sync.enqueue(
                operation = SyncOperationType.CONFIRM_GOODS_DELIVERY,
                method = "POST",
                path = "/goods-deliveries/$id/confirm-delivery",
                payloadJson = ApiClient.json.encodeToString(
                    dz.kherja.app.data.model.ConfirmDeliveryRequest.serializer(), body
                ),
                idempotencyKey = idempotencyKey
            )
            lastConfirmQueued = true
            return false
        }
        return try {
            val confirmed = api.confirmGoodsDelivery(id, idempotencyKey, body)
            _deliveries.value = _deliveries.value.map { if (it.id == id) confirmed else it }
            lastConfirmQueued = false
            true
        } catch (e: retrofit2.HttpException) {
            lastConfirmQueued = false
            false
        } catch (e: Exception) {
            sync.enqueue(
                operation = SyncOperationType.CONFIRM_GOODS_DELIVERY,
                method = "POST",
                path = "/goods-deliveries/$id/confirm-delivery",
                payloadJson = ApiClient.json.encodeToString(
                    dz.kherja.app.data.model.ConfirmDeliveryRequest.serializer(), body
                ),
                idempotencyKey = idempotencyKey
            )
            lastConfirmQueued = true
            false
        }
    }

    fun clearPin() {
        _lastPin.value = null
    }
}
