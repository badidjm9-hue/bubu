package dz.kherja.app.mesh.data

import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshRequestSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One item this device originated (ride/delivery request, SOS, driver ack, booking confirm, cancel). */
data class OutboxRecord(
    val snapshot: MeshRequestSnapshot,
    val envelope: MeshEnvelope,
    val createdAt: Long,
    val updatedAt: Long,
    val syncAttempts: Int = 0,
    val lastSyncAt: Long? = null,
    /** Message id of the request this item answers/belongs to (ack → request, confirm → request). */
    val parentMessageId: String? = null,
)

enum class HeldSyncState { PENDING, SYNCED, REJECTED }
enum class DriverDecision { ACCEPTED, REJECTED }

/** An envelope received over BLE and carried for others (or addressed to this user). */
data class HeldRecord(
    val envelope: MeshEnvelope,
    val receivedFromPeer: String,
    val receivedAt: Long,
    val forMe: Boolean,
    val syncState: HeldSyncState = HeldSyncState.PENDING,
    val decision: DriverDecision? = null,
)

interface MeshOutboxStore {
    suspend fun upsert(r: OutboxRecord)
    suspend fun get(messageId: String): OutboxRecord?
    suspend fun all(): List<OutboxRecord>
    fun observe(): Flow<List<OutboxRecord>>
}

interface MeshHeldStore {
    suspend fun upsert(r: HeldRecord)
    suspend fun get(messageId: String): HeldRecord?
    suspend fun all(): List<HeldRecord>
    suspend fun delete(messageId: String)
    fun observe(): Flow<List<HeldRecord>>
}

/** In-memory stores (unit tests, previews). The app uses the Room-backed ones in MeshDatabase.kt. */
class InMemoryOutboxStore : MeshOutboxStore {
    private val state = MutableStateFlow<Map<String, OutboxRecord>>(emptyMap())
    override suspend fun upsert(r: OutboxRecord) { state.value = state.value + (r.snapshot.messageId to r) }
    override suspend fun get(messageId: String) = state.value[messageId]
    override suspend fun all() = state.value.values.sortedByDescending { it.createdAt }
    override fun observe(): Flow<List<OutboxRecord>> = kotlinx.coroutines.flow.flow { state.asStateFlow().collect { m -> emit(m.values.sortedByDescending { it.createdAt }) } }
}

class InMemoryHeldStore : MeshHeldStore {
    private val state = MutableStateFlow<Map<String, HeldRecord>>(emptyMap())
    override suspend fun upsert(r: HeldRecord) { state.value = state.value + (r.envelope.messageId to r) }
    override suspend fun get(messageId: String) = state.value[messageId]
    override suspend fun all() = state.value.values.sortedByDescending { it.receivedAt }
    override suspend fun delete(messageId: String) { state.value = state.value - messageId }
    override fun observe(): Flow<List<HeldRecord>> = kotlinx.coroutines.flow.flow { state.asStateFlow().collect { m -> emit(m.values.sortedByDescending { it.receivedAt }) } }
}
