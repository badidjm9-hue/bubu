package dz.kherja.app.mesh.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dz.kherja.app.mesh.core.MeshEnvelope
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRequestSnapshot
import dz.kherja.app.mesh.core.MeshRequestState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Separate small Room database `bubu_mesh.db` (does not touch kherja.db, so no migration of the main DB is needed).
 * Stored in app-private storage; not SQLCipher-encrypted (documented limitation — payloads are minimal and signed, and
 * the same data travels unencrypted over BLE in v1).
 */
@Entity(tableName = "mesh_outbox", indices = [Index("requestId")])
data class MeshOutboxEntity(
    @PrimaryKey val messageId: String,
    val requestId: String,
    val messageType: String,
    val envelopeJson: String,
    val state: String,
    val relayedPeersCsv: String,
    val ackMessageId: String?,
    val ackEnvelopeJson: String?,
    val resourceId: String?,
    val failureReason: String?,
    val parentMessageId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val expiresAt: Long,
    val syncAttempts: Int,
    val lastSyncAt: Long?,
)

@Entity(tableName = "mesh_held", indices = [Index("requestId")])
data class MeshHeldEntity(
    @PrimaryKey val messageId: String,
    val requestId: String,
    val messageType: String,
    val envelopeJson: String,
    val receivedFromPeer: String,
    val receivedAt: Long,
    val expiresAt: Long,
    val forMe: Boolean,
    val syncState: String,
    val decision: String?,
)

@Dao
interface MeshDao {
    @Upsert suspend fun upsertOutbox(e: MeshOutboxEntity)
    @Query("SELECT * FROM mesh_outbox WHERE messageId = :id") suspend fun outbox(id: String): MeshOutboxEntity?
    @Query("SELECT * FROM mesh_outbox ORDER BY createdAt DESC") suspend fun allOutbox(): List<MeshOutboxEntity>
    @Query("SELECT * FROM mesh_outbox ORDER BY createdAt DESC") fun observeOutbox(): Flow<List<MeshOutboxEntity>>

    @Upsert suspend fun upsertHeld(e: MeshHeldEntity)
    @Query("SELECT * FROM mesh_held WHERE messageId = :id") suspend fun held(id: String): MeshHeldEntity?
    @Query("SELECT * FROM mesh_held ORDER BY receivedAt DESC") suspend fun allHeld(): List<MeshHeldEntity>
    @Query("SELECT * FROM mesh_held ORDER BY receivedAt DESC") fun observeHeld(): Flow<List<MeshHeldEntity>>
    @Query("DELETE FROM mesh_held WHERE messageId = :id") suspend fun deleteHeld(id: String)
}

@Database(entities = [MeshOutboxEntity::class, MeshHeldEntity::class], version = 1, exportSchema = false)
abstract class MeshDatabase : RoomDatabase() {
    abstract fun dao(): MeshDao

    companion object {
        @Volatile private var instance: MeshDatabase? = null
        fun get(context: Context): MeshDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, MeshDatabase::class.java, "bubu_mesh.db").build().also { instance = it }
        }
    }
}

internal fun OutboxRecord.toEntity() = MeshOutboxEntity(
    messageId = snapshot.messageId, requestId = snapshot.requestId, messageType = snapshot.messageType.name, envelopeJson = envelope.toJson(),
    state = snapshot.state.name, relayedPeersCsv = snapshot.relayedPeers.joinToString(","), ackMessageId = snapshot.ackMessageId,
    ackEnvelopeJson = snapshot.ackEnvelopeJson, resourceId = snapshot.resourceId, failureReason = snapshot.failureReason,
    parentMessageId = parentMessageId, createdAt = createdAt, updatedAt = updatedAt, expiresAt = snapshot.expiresAt,
    syncAttempts = syncAttempts, lastSyncAt = lastSyncAt,
)

internal fun MeshOutboxEntity.toRecord() = OutboxRecord(
    snapshot = MeshRequestSnapshot(
        messageId = messageId, requestId = requestId, messageType = MeshMessageType.valueOf(messageType), expiresAt = expiresAt,
        state = MeshRequestState.valueOf(state), relayedPeers = relayedPeersCsv.split(',').filter { it.isNotBlank() }.toSet(),
        ackMessageId = ackMessageId, ackEnvelopeJson = ackEnvelopeJson, resourceId = resourceId, failureReason = failureReason,
    ),
    envelope = MeshEnvelope.fromJson(envelopeJson), createdAt = createdAt, updatedAt = updatedAt, syncAttempts = syncAttempts,
    lastSyncAt = lastSyncAt, parentMessageId = parentMessageId,
)

internal fun HeldRecord.toEntity() = MeshHeldEntity(
    messageId = envelope.messageId, requestId = envelope.requestId, messageType = envelope.messageType.name, envelopeJson = envelope.toJson(),
    receivedFromPeer = receivedFromPeer, receivedAt = receivedAt, expiresAt = envelope.expiresAtUtc, forMe = forMe,
    syncState = syncState.name, decision = decision?.name,
)

internal fun MeshHeldEntity.toRecord() = HeldRecord(
    envelope = MeshEnvelope.fromJson(envelopeJson), receivedFromPeer = receivedFromPeer, receivedAt = receivedAt, forMe = forMe,
    syncState = HeldSyncState.valueOf(syncState), decision = decision?.let { DriverDecision.valueOf(it) },
)

class RoomOutboxStore(private val dao: MeshDao) : MeshOutboxStore {
    override suspend fun upsert(r: OutboxRecord) = dao.upsertOutbox(r.toEntity())
    override suspend fun get(messageId: String) = dao.outbox(messageId)?.toRecord()
    override suspend fun all() = dao.allOutbox().map { it.toRecord() }
    override fun observe() = dao.observeOutbox().map { l -> l.map { it.toRecord() } }
}

class RoomHeldStore(private val dao: MeshDao) : MeshHeldStore {
    override suspend fun upsert(r: HeldRecord) = dao.upsertHeld(r.toEntity())
    override suspend fun get(messageId: String) = dao.held(messageId)?.toRecord()
    override suspend fun all() = dao.allHeld().map { it.toRecord() }
    override suspend fun delete(messageId: String) = dao.deleteHeld(messageId)
    override fun observe() = dao.observeHeld().map { l -> l.map { it.toRecord() } }
}
