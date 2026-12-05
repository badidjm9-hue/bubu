package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.StoredPinConfirmation
import dz.kherja.app.data.model.DeliveryConfirmationEvent
import dz.kherja.app.data.model.DeviceKeyRequest
import dz.kherja.app.data.model.SyncDeliveryConfirmationsRequest
import dz.kherja.app.data.security.DeviceKeyManager
import dz.kherja.app.data.security.FieldCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import java.time.Instant
import java.util.UUID

/** Order kinds as the contract names them (`order_type`). */
enum class PinOrderType(val wire: String) { PARCEL("parcel"), GOODS("goods"), FOOD("food") }

/** What happened to a PIN confirmation — online answer or offline queue state. Drives the D49 screen. */
enum class PinOutcome {
    NONE, VERIFIED, WRONG, LOCKED, EXPIRED, ALREADY_DELIVERED, BAD_FORMAT,
    /** Stored + signed on the device, NOT delivered yet: "Confirmed offline — waiting for sync". */
    PENDING_SYNC,
    REJECTED_SIGNATURE, DUPLICATE, NETWORK, GENERIC,
    /** The server refused the event itself (order not found / not yours / cancelled / bad body): final, retrying cannot help. */
    INVALID;

    /** Terminal failure of an offline event after sync. */
    val isRejectedAfterSync get() = this in setOf(WRONG, LOCKED, EXPIRED, REJECTED_SIGNATURE, BAD_FORMAT, INVALID)

    /** The delivery is done on the server (first answer or an earlier attempt whose reply was lost). */
    val isDelivered get() = this == VERIFIED || this == DUPLICATE

    /** After this the driver may type the PIN again online (the online confirmation needs no device signature). */
    val canRetryOnline get() = this == WRONG || this == REJECTED_SIGNATURE
}

/** Pure rules for the 6-digit PIN (CONTRACTS_V2 §1) — unit-tested in PinLogicTest. */
object PinLogic {
    const val LEGACY_LENGTH = 4
    const val LENGTH = 6

    /** The order's `pin_length`, else the length of a PIN we already hold, else legacy 4 (old servers have no column). */
    fun lengthFor(pinLength: Int?, knownPin: String? = null): Int =
        pinLength?.takeIf { it == LEGACY_LENGTH || it == LENGTH } ?: knownPin?.length?.takeIf { it == LEGACY_LENGTH || it == LENGTH } ?: LEGACY_LENGTH

    fun isComplete(entered: String, length: Int) = entered.length == length && entered.all(Char::isDigit)

    /** True when the server told us this order's PIN length (4 or 6). Current driver responses omit `pin_length`, so it is often unknown. */
    fun lengthKnown(pinLength: Int?): Boolean = pinLength == LEGACY_LENGTH || pinLength == LENGTH

    /**
     * Entry rule while the length is UNKNOWN: the screen shows 6 boxes (the current standard) and the driver may send 4 (legacy) or 6 digits.
     * Falling back to "4 boxes" here made every 6-digit PIN impossible to type.
     */
    fun isCompleteFlexible(entered: String) = entered.all(Char::isDigit) && (entered.length == LEGACY_LENGTH || entered.length == LENGTH)

    /** Exact string the device signs: `event_id|order_type|order_id|pin|confirmed_at_device`. */
    fun signingPayload(eventId: String, orderType: String, orderId: String, pin: String, confirmedAt: String) =
        "$eventId|$orderType|$orderId|$pin|$confirmedAt"

    /** HTTP answer of `POST …/confirm-delivery` → outcome. 409 is "locked" unless the server says it was already delivered. */
    fun fromHttp(status: Int, code: String?, message: String?): PinOutcome = when (status) {
        400 -> PinOutcome.BAD_FORMAT
        401 -> PinOutcome.WRONG
        409 -> if (code.equals("ALREADY_DELIVERED", true) || message?.contains("already", ignoreCase = true) == true) PinOutcome.ALREADY_DELIVERED else PinOutcome.LOCKED
        410 -> PinOutcome.EXPIRED
        else -> PinOutcome.GENERIC
    }

    /** Server per-event sync result → stored status. Unknown values stay PENDING_SYNC (retry), never "verified". */
    fun statusFromSyncResult(result: String?): String = when (result?.lowercase()) {
        "verified" -> "VERIFIED"
        "rejected_pin" -> "REJECTED_PIN"
        "rejected_signature" -> "REJECTED_SIGNATURE"
        "duplicate" -> "DUPLICATE"
        "expired" -> "EXPIRED"
        "locked" -> "LOCKED"
        "invalid" -> "INVALID"
        else -> "PENDING_SYNC"
    }

    fun outcomeOfStored(statusRaw: String?): PinOutcome = when (statusRaw) {
        null -> PinOutcome.NONE
        "PENDING_SYNC" -> PinOutcome.PENDING_SYNC
        "VERIFIED" -> PinOutcome.VERIFIED
        "REJECTED_PIN" -> PinOutcome.WRONG
        "REJECTED_SIGNATURE" -> PinOutcome.REJECTED_SIGNATURE
        "DUPLICATE" -> PinOutcome.DUPLICATE
        "EXPIRED" -> PinOutcome.EXPIRED
        "LOCKED" -> PinOutcome.LOCKED
        "INVALID" -> PinOutcome.INVALID
        else -> PinOutcome.GENERIC
    }

    /** Parses `{results:[{event_id, result}]}` (also tolerates `events`/`data` and `status` keys) into eventId → result. */
    fun parseSyncResults(body: JsonElement?): Map<String, String> {
        val root = body as? JsonObject
        val arr = (root?.get("results") ?: root?.get("events") ?: root?.get("data")) as? JsonArray ?: (body as? JsonArray) ?: return emptyMap()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = (o["event_id"] as? JsonPrimitive)?.content ?: return@mapNotNull null
            val r = ((o["result"] ?: o["status"]) as? JsonPrimitive)?.content ?: return@mapNotNull null
            id to r
        }.toMap()
    }
}

/** Pure sync rules for the offline confirmation queue (JVM-tested in OfflinePinSyncTest). */
object PinSync {
    /** `POST /sync/delivery-confirmations` takes 1..50 events; more than that is a 400 that would block the queue forever. */
    const val MAX_BATCH = 50

    fun batches(rows: List<StoredPinConfirmation>): List<List<StoredPinConfirmation>> = rows.sortedBy { it.createdAtMillis }.chunked(MAX_BATCH)

    /** Row after the server's per-event answer. An unknown / missing answer keeps it PENDING_SYNC (retry); a row that already has a final answer is never touched again. */
    fun applyResult(row: StoredPinConfirmation, result: String?, now: Long): StoredPinConfirmation {
        if (row.statusRaw != "PENDING_SYNC") return row
        val status = PinLogic.statusFromSyncResult(result)
        val final = status != "PENDING_SYNC"
        return row.copy(statusRaw = status, attempts = row.attempts + 1, syncedAtMillis = if (final) now else null, detail = result ?: row.detail)
    }

    /** The request itself failed (offline, 5xx, timeout): count the attempt, keep the event pending. */
    fun applyFailure(row: StoredPinConfirmation, message: String?) = if (row.statusRaw != "PENDING_SYNC") row else row.copy(attempts = row.attempts + 1, detail = message)

    /** Stored PIN could not be decrypted (Keystore key lost): it can never be sent, say so instead of "waiting for sync" forever. */
    fun unreadable(row: StoredPinConfirmation, now: Long) = row.copy(statusRaw = "INVALID", attempts = row.attempts + 1, syncedAtMillis = now, detail = "unreadable")
}

/**
 * Sender-side PIN re-display (`GET …/pin`) and the driver's OFFLINE confirmation queue:
 * sign with the Keystore device key → store in Room → `POST /sync/delivery-confirmations` on reconnect.
 * The UI shows "Confirmed offline — waiting for sync" until the server says `verified` — never "Delivered".
 */
class DeliveryPinRepository(
    private val api: ApiService,
    private val db: KherjaDatabase,
    private val network: NetworkMonitor,
    private val keys: DeviceKeyManager,
    private val currentUserId: () -> String? = { null },
    /** Called after an offline event is stored: schedule the network-constrained background sync so it also runs when the app is closed. */
    private val onQueued: () -> Unit = {},
) {
    private val mutex = Mutex()
    private fun online() = network.isOnline.value

    /** Owner-only PIN fetch (sender re-shows it to the recipient). Null when not available (delivered/expired/offline). */
    suspend fun fetchPin(type: PinOrderType, id: String): String? = try {
        when (type) {
            PinOrderType.PARCEL -> api.getParcelPin(id)
            PinOrderType.GOODS -> api.getGoodsPin(id)
            PinOrderType.FOOD -> api.getFoodPin(id)
        }.pin.takeIf { it.isNotBlank() }
    } catch (e: Exception) { null }

    fun observeFor(orderId: String): Flow<StoredPinConfirmation?> = db.pinConfirmationDao().observeLatestFor(orderId)
    fun observeAll(): Flow<List<StoredPinConfirmation>> = db.pinConfirmationDao().observeAll()

    /** Store a signed offline confirmation. Returns the event id. */
    suspend fun queueOffline(type: PinOrderType, orderId: String, pin: String): String {
        val eventId = UUID.randomUUID().toString()
        val at = Instant.now().toString()
        val signature = keys.sign(PinLogic.signingPayload(eventId, type.wire, orderId, pin, at))
        db.pinConfirmationDao().insert(
            StoredPinConfirmation(
                eventId = eventId, orderType = type.wire, orderId = orderId, pinCipher = FieldCipher.encrypt(pin),
                confirmedAtDevice = at, deviceId = keys.deviceId, signature = signature, statusRaw = "PENDING_SYNC",
                createdAtMillis = System.currentTimeMillis(),
            )
        )
        try { onQueued() } catch (_: Exception) { }
        return eventId
    }

    /** Registers the device public key once per user+device (needed before the server can verify signatures). */
    suspend fun ensureDeviceKeyRegistered(): Boolean {
        val uid = currentUserId()
        if (keys.isRegisteredFor(uid)) return true
        if (!online()) return false
        return try {
            api.registerDeviceKey(DeviceKeyRequest(keys.deviceId, keys.publicKeySpkiB64()))
            keys.markRegistered(uid); true
        } catch (e: HttpException) { e.code() == 409 /* already active for this device */ } catch (e: Exception) { false }
    }

    /** Sends every PENDING_SYNC event (50 per request); stores each per-event result. Returns how many events got a final answer. */
    suspend fun syncPending(): Int = mutex.withLock {
        if (!online()) return 0
        val dao = db.pinConfirmationDao()
        val pending = dao.pending()
        if (pending.isEmpty()) return 0
        if (!ensureDeviceKeyRegistered()) return 0
        var done = 0
        val now = System.currentTimeMillis()
        for (batch in PinSync.batches(pending)) {
            val sendable = mutableListOf<Pair<StoredPinConfirmation, DeliveryConfirmationEvent>>()
            for (row in batch) {
                val pin = try { FieldCipher.decrypt(row.pinCipher) } catch (e: Exception) { null }
                if (pin == null) { dao.update(PinSync.unreadable(row, now)); done++; continue }
                sendable += row to DeliveryConfirmationEvent(row.eventId, row.orderType, row.orderId, pin, row.confirmedAtDevice, row.deviceId, row.signature)
            }
            if (sendable.isEmpty()) continue
            val results = try { PinLogic.parseSyncResults(api.syncDeliveryConfirmations(SyncDeliveryConfirmationsRequest(sendable.map { it.second }))) } catch (e: Exception) {
                sendable.forEach { dao.update(PinSync.applyFailure(it.first, e.message)) }
                return done
            }
            sendable.forEach { (row, _) ->
                val updated = PinSync.applyResult(row, results[row.eventId], now)
                if (updated.statusRaw != "PENDING_SYNC") done++
                dao.update(updated)
            }
        }
        done
    }
}
