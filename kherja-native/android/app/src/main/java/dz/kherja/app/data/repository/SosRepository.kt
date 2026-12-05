package dz.kherja.app.data.repository

import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.model.CreateEmergencyContactRequest
import dz.kherja.app.data.model.DriverApiError
import dz.kherja.app.data.model.DriverApiErrors
import dz.kherja.app.data.model.EmergencyContact
import dz.kherja.app.data.model.SosAlert
import dz.kherja.app.data.model.SosRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import retrofit2.HttpException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Hook for the BLE mesh relay (CONTRACTS_V2 §3, SOS_ALERT envelope). The mesh agent owns
 * `dz.kherja.app.mesh.*`; when its `MeshOutbox.enqueueSos(...)` exists it sets [enqueueSos] at startup.
 * TODO(mesh): MeshOutbox.enqueueSos is not in the tree yet — until it is, the mesh channel shows "Not available".
 */
object SosMeshBridge {
    @Volatile var enqueueSos: ((SosRequest) -> Boolean)? = null
}

/** UI category of one SOS delivery channel. `not_configured` is NEVER shown as sent. */
enum class SosChannelState { QUEUED, SENT, NOT_CONFIGURED, FAILED, UNKNOWN }

/** Pure SOS rules — unit-tested in SosLogicTest. */
object SosLogic {
    const val MAX_CONTACTS = 5
    /** Hold-to-confirm duration for the SOS button (avoids pocket / accidental triggers). */
    const val HOLD_MS = 1500

    fun channelState(status: String?): SosChannelState = when (status?.lowercase()) {
        "queued" -> SosChannelState.QUEUED
        "sent" -> SosChannelState.SENT
        "not_configured" -> SosChannelState.NOT_CONFIGURED
        "failed" -> SosChannelState.FAILED
        else -> SosChannelState.UNKNOWN
    }

    fun coords(lat: Double, lng: Double) = String.format(Locale.US, "%.5f, %.5f", lat, lng)
    fun mapsLink(lat: Double, lng: Double) = String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", lat, lng)
    fun utcClock(iso: String): String = try {
        DateTimeFormatter.ofPattern("HH:mm 'UTC'", Locale.US).withZone(ZoneOffset.UTC).format(Instant.parse(iso))
    } catch (e: Exception) { iso }

    /** `smsto:` URI for ACTION_SENDTO with every contact (the user still presses Send in their SMS app). */
    fun smsUri(phones: List<String>): String = "smsto:" + phones.map { p -> p.filter { it.isDigit() || it == '+' } }.filter { it.isNotEmpty() }.joinToString(";")

    fun canAddContact(count: Int) = count < MAX_CONTACTS
    fun validPhone(p: String) = p.count(Char::isDigit) in 9..15

    /** `GET /users/me/emergency-contacts` → list (accepts a bare array or `{data:[…]}` / `{contacts:[…]}`). */
    fun parseContacts(body: JsonElement?, json: Json = Json { ignoreUnknownKeys = true }): List<EmergencyContact> {
        val arr = (body as? JsonArray) ?: ((body as? JsonObject)?.let { it["data"] ?: it["contacts"] } as? JsonArray) ?: return emptyList()
        return arr.mapNotNull { runCatching { json.decodeFromJsonElement(EmergencyContact.serializer(), it) }.getOrNull() }
    }
}

/** Last-known emergency contacts, kept on the device so the SMS fallback works with no network. */
interface EmergencyContactsCache {
    fun load(): List<EmergencyContact>
    fun save(list: List<EmergencyContact>)
}

/** App-private SharedPreferences cache (JSON). Cleared with the app data; never synced anywhere. */
class PrefsEmergencyContactsCache(context: android.content.Context) : EmergencyContactsCache {
    private val prefs = context.applicationContext.getSharedPreferences("bubu_emergency_contacts", android.content.Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = kotlinx.serialization.builtins.ListSerializer(EmergencyContact.serializer())
    override fun load(): List<EmergencyContact> = runCatching { json.decodeFromString(ser, prefs.getString("v1", null) ?: "[]") }.getOrDefault(emptyList())
    override fun save(list: List<EmergencyContact>) { prefs.edit().putString("v1", json.encodeToString(ser, list)).apply() }
}

/** `/users/me/emergency-contacts` + `/sos` (CONTRACTS_V2 §2). Typed errors, offline-aware. */
class SosRepository(private val api: ApiService, private val network: NetworkMonitor?, private val cache: EmergencyContactsCache? = null) {
    fun cachedContacts(): List<EmergencyContact> = cache?.load().orEmpty()
    private fun online() = network?.isOnline?.value != false

    private suspend fun <T> call(block: suspend () -> T): DResult<T> {
        if (!online()) return DResult.Err(DriverApiError.Offline)
        return try { DResult.Ok(block()) } catch (e: HttpException) {
            DResult.Err(DriverApiErrors.parse(e.code(), try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }))
        } catch (e: java.io.IOException) { DResult.Err(DriverApiError.Network) } catch (e: Exception) { DResult.Err(DriverApiError.Http(0, null, e.message)) }
    }

    suspend fun contacts() = call { SosLogic.parseContacts(api.listEmergencyContacts()).also { cache?.save(it) } }
    suspend fun addContact(name: String, phone: String, relation: String?) = call { api.addEmergencyContact(CreateEmergencyContactRequest(name.trim(), phone.trim(), relation?.trim()?.ifBlank { null })) }
    suspend fun deleteContact(id: String) = call { api.deleteEmergencyContact(id); Unit }
    suspend fun send(req: SosRequest): DResult<SosAlert> = call { api.createSos(req) }
    suspend fun refresh(id: String) = call { api.getSos(id) }
    suspend fun cancel(id: String) = call { api.cancelSos(id) }
    fun isOnline() = online()
}
