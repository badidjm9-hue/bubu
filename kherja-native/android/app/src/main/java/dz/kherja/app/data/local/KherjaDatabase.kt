package dz.kherja.app.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Room migration 1 → 2: adds the legal-documents and offline-request
 * tables introduced in v2. Upgrades keep the cached rides/parcels/
 * notifications/sync records — the old `fallbackToDestructiveMigration`
 * (which wiped the whole local cache on upgrade) is gone.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `stored_legal_documents` (" +
                "`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `lang` TEXT NOT NULL, " +
                "`title` TEXT NOT NULL, `updatedAt` TEXT, `body` TEXT NOT NULL, " +
                "`cachedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `stored_offline_requests` (" +
                "`id` TEXT NOT NULL, `phone` TEXT NOT NULL, `pickup` TEXT NOT NULL, " +
                "`dropoff` TEXT NOT NULL, `vehicleType` TEXT NOT NULL, " +
                "`proposedFare` REAL, `smsText` TEXT NOT NULL, `statusRaw` TEXT NOT NULL, " +
                "`rideId` TEXT, `createdAtMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

@Dao
interface RideDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(ride: StoredRide)

    @Query("SELECT * FROM stored_rides ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<StoredRide>>

    @Query("SELECT * FROM stored_rides ORDER BY createdAtMillis DESC")
    suspend fun getAll(): List<StoredRide>

    @Query("SELECT * FROM stored_rides WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StoredRide?

    @Query("DELETE FROM stored_rides WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ParcelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(parcel: StoredParcel)

    @Query("SELECT * FROM stored_parcels ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<StoredParcel>>

    @Query("SELECT * FROM stored_parcels ORDER BY createdAtMillis DESC")
    suspend fun getAll(): List<StoredParcel>

    @Query("SELECT * FROM stored_parcels WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StoredParcel?
}

@Dao
interface NotificationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(notification: StoredNotification)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notifications: List<StoredNotification>)

    @Query("SELECT * FROM stored_notifications ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<StoredNotification>>

    @Query("UPDATE stored_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: String)
}

@Dao
interface SyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: StoredSyncRecord)

    @Update
    suspend fun update(record: StoredSyncRecord)

    @Delete
    suspend fun delete(record: StoredSyncRecord)

    @Query("SELECT * FROM stored_sync_records WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getByIdempotencyKey(key: String): StoredSyncRecord?

    @Query("SELECT * FROM stored_sync_records WHERE stateRaw IN ('PENDING', 'FAILED') ORDER BY createdAtMillis ASC")
    suspend fun getPending(): List<StoredSyncRecord>

    @Query("SELECT * FROM stored_sync_records ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<StoredSyncRecord>>

    @Query("SELECT * FROM stored_sync_records WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StoredSyncRecord?
}

@Dao
interface LegalDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(document: StoredLegalDocument)

    @Query("SELECT * FROM stored_legal_documents WHERE kind = :kind AND lang = :lang LIMIT 1")
    suspend fun get(kind: String, lang: String): StoredLegalDocument?
}

@Dao
interface OfflineRequestDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(request: StoredOfflineRequest)

    @Query("SELECT * FROM stored_offline_requests ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<StoredOfflineRequest>>

    @Query("SELECT * FROM stored_offline_requests WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): StoredOfflineRequest?

    @Query("UPDATE stored_offline_requests SET statusRaw = :status, rideId = :rideId WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, rideId: String?)
}

@Database(
    entities = [StoredRide::class, StoredParcel::class, StoredNotification::class, StoredSyncRecord::class, StoredLegalDocument::class, StoredOfflineRequest::class],
    version = 2,
    exportSchema = false
)
abstract class KherjaDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao
    abstract fun parcelDao(): ParcelDao
    abstract fun notificationDao(): NotificationDao
    abstract fun syncDao(): SyncDao
    abstract fun legalDao(): LegalDao
    abstract fun offlineRequestDao(): OfflineRequestDao

    companion object {
        @Volatile
        private var instance: KherjaDatabase? = null

        fun get(context: Context): KherjaDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KherjaDatabase::class.java,
                    "kherja.db"
                )
                    // Real 1→2 migration (see MIGRATION_1_2 above): upgrades
                    // keep the local cache. No destructive fallback — the
                    // server stays the source of truth, but a version bump
                    // must never silently wipe pending sync records.
                    .addMigrations(MIGRATION_1_2)
                    .build().also { instance = it }
            }
    }
}
