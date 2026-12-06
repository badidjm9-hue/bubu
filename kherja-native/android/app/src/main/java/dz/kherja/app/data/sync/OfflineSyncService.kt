package dz.kherja.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.api.NetworkMonitor
import dz.kherja.app.data.local.KherjaDatabase
import dz.kherja.app.data.local.StoredSyncRecord
import dz.kherja.app.data.local.SyncOperationType
import dz.kherja.app.data.local.SyncRecord
import dz.kherja.app.data.model.SyncOperation
import dz.kherja.app.data.model.SyncStatus
import dz.kherja.app.data.model.UploadSyncQueueRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.min
import kotlin.math.pow

/**
 * Pure exponential backoff for the sync queue: 2s, 4s, 8s … capped at 60s.
 * Top-level (no Android dependency) so it is unit-testable on the JVM.
 */
fun offlineBackoffDelaySeconds(attempts: Int): Long =
    min(2.0 * 2.0.pow(maxOf(0, attempts - 1).toDouble()), 60.0).toLong()

/**
 * Offline-first sync queue (mirrors iOS OfflineSyncService).
 *
 * Rules (V1 spec, non-negotiable):
 * 1. Every mutation made offline is stored locally with a fresh idempotency
 *    key (UUID) and shown as Pending Synchronization — never as confirmed.
 * 2. When connectivity returns, records are sent in creation order with
 *    their ORIGINAL idempotency key, so a retry is never applied twice.
 *    Upload goes to POST /sync/queue (one operation per entry). Each
 *    operation's `body` is the original request JSON, replayed verbatim by
 *    the server — never wrapped in another object.
 * 3. Retry uses exponential backoff (2s, 4s, 8s … capped at 60s) and stops
 *    after 5 attempts, marking the record Synchronization Failed.
 * 4. Reads (history, saved places) work from the Room cache offline and are
 *    labelled Available Offline.
 * 5. A parcel is only "delivered" after the recipient PIN is confirmed by
 *    the server; a payment only "succeeded" after server confirmation.
 * 6. Cash confirmation exists only as POST /payments/{paymentId}/confirm-cash,
 *    a live driver action — it is never an offline-queued replay, and this
 *    service replays only the mutation paths it was given at enqueue time.
 */
class OfflineSyncService(
    private val context: Context,
    private val api: ApiService,
    private val db: KherjaDatabase,
    private val networkMonitor: NetworkMonitor
) {
    private val _pending = MutableStateFlow<List<SyncRecord>>(emptyList())
    val pending: StateFlow<List<SyncRecord>> = _pending.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    val maxAttempts: Int = 5

    fun backoffDelaySeconds(attempts: Int): Long = offlineBackoffDelaySeconds(attempts)

    /**
     * Enqueues a mutation for replay. Callers MUST pass the SAME
     * [idempotencyKey] they use for the live call (generated once per
     * mutation): the queue entry and the live request then share one key,
     * so a live success followed by a queued replay can never apply the
     * mutation twice, and a live failure leaves exactly one queued record
     * to retry. When the live call succeeds the caller deletes the entry
     * with [removeQueued]. When no key is supplied (legacy callers) a fresh
     * UUID is generated.
     */
    suspend fun enqueue(
        operation: SyncOperationType,
        method: String,
        path: String,
        payloadJson: String,
        idempotencyKey: String? = null
    ): SyncRecord {
        val record = SyncRecord(
            id = UUID.randomUUID().toString(),
            idempotencyKey = idempotencyKey ?: UUID.randomUUID().toString(),
            operation = operation,
            method = method,
            path = path,
            payloadJson = payloadJson
        )
        db.syncDao().insert(record.toStored())
        refreshPending()
        return record
    }

    /** Deletes the queued entry for [idempotencyKey] — call after the live call succeeds. */
    suspend fun removeQueued(idempotencyKey: String) {
        db.syncDao().getByIdempotencyKey(idempotencyKey)?.let { db.syncDao().delete(it) }
        refreshPending()
    }

    /** True while an outbox entry with [idempotencyKey] still waits (or failed) — i.e. the server has NOT confirmed it. */
    suspend fun isQueued(idempotencyKey: String): Boolean = db.syncDao().getByIdempotencyKey(idempotencyKey) != null

    /** True when the outbox gave up on [idempotencyKey] (5 attempts or a server conflict): the request was NOT created. */
    suspend fun isFailed(idempotencyKey: String): Boolean = db.syncDao().getByIdempotencyKey(idempotencyKey)?.stateRaw == SyncStatus.FAILED.name

    suspend fun lastError(idempotencyKey: String): String? = db.syncDao().getByIdempotencyKey(idempotencyKey)?.lastError

    suspend fun refreshPending() {
        _pending.value = db.syncDao().getPending().map { it.toSyncRecord() }
    }

    /** Sends every pending record, in creation order. Safe to call on reconnect. */
    suspend fun syncAll(retryFailed: Boolean = false) {
        if (!networkMonitor.isOnline.value || _isSyncing.value) return
        _isSyncing.value = true
        try {
            val now = System.currentTimeMillis()
            val all = db.syncDao().getPending()
            // A creation that waited too long is dropped (marked FAILED, never sent): see OutboxRules.
            all.filter { OutboxRules.isStale(SyncOperationType.fromRaw(it.operationRaw), it.createdAtMillis, now) && it.stateRaw != SyncStatus.FAILED.name }
                .forEach { db.syncDao().update(it.copy(stateRaw = SyncStatus.FAILED.name, lastError = OutboxRules.STALE_ERROR)) }
            val pendingRecords = all.filter { OutboxRules.shouldSend(SyncOperationType.fromRaw(it.operationRaw), it.createdAtMillis, it.stateRaw == SyncStatus.FAILED.name, now, retryFailed) }
            if (pendingRecords.isEmpty()) return
            val operations = pendingRecords.map {
                // The stored payload is the original request JSON; the server
                // replays `body` verbatim as the request body for that path,
                // so decode it back to a JSON object (never wrap it).
                val bodyObject = runCatching {
                    Json.parseToJsonElement(it.payloadJson).jsonObject
                }.getOrDefault(JsonObject(emptyMap()))
                SyncOperation(
                    clientMutationId = it.idempotencyKey,
                    method = it.method,
                    path = it.path,
                    body = bodyObject,
                    queuedAt = null
                )
            }
            val response = api.uploadSyncQueue(
                UploadSyncQueueRequest(operations = operations)
            )
            val byKey = response.results.associateBy { it.clientMutationId }
            for (stored in pendingRecords) {
                val result = byKey[stored.idempotencyKey]
                when {
                    result == null -> markAttempt(stored, "No result returned by the server.")
                    result.status == SyncStatus.CONFIRMED -> {
                        db.syncDao().delete(stored)
                    }
                    result.status == SyncStatus.CONFLICT -> {
                        db.syncDao().update(
                            stored.copy(
                                stateRaw = SyncStatus.FAILED.name,
                                lastError = result.conflictReason ?: "Conflict with the server state."
                            )
                        )
                    }
                    // A refusal the server will repeat (women-driver 403): final, keep the code so the UI can say why.
                    result.error?.code in dz.kherja.app.data.api.ApiCodes.FEMALE_NOT_ALLOWED -> db.syncDao().update(
                        stored.copy(stateRaw = SyncStatus.FAILED.name, lastError = result.error?.code)
                    )
                    else -> markAttempt(
                        stored,
                        result.error?.message ?: "Sync failed."
                    )
                }
            }
        } catch (e: Exception) {
            // Whole batch failed (e.g. server unreachable): count one attempt
            // per record and keep them pending with backoff, unless exhausted.
            for (stored in db.syncDao().getPending().filter { it.stateRaw != SyncStatus.FAILED.name }) {
                markAttempt(stored, e.message)
            }
        } finally {
            _isSyncing.value = false
            refreshPending()
        }
    }

    private suspend fun markAttempt(stored: StoredSyncRecord, error: String?) {
        val attempts = stored.attempts + 1
        if (attempts >= maxAttempts) {
            db.syncDao().update(
                stored.copy(
                    attempts = attempts,
                    stateRaw = SyncStatus.FAILED.name,
                    lastError = error
                )
            )
        } else {
            val delaySeconds = backoffDelaySeconds(attempts)
            db.syncDao().update(
                stored.copy(
                    attempts = attempts,
                    stateRaw = SyncStatus.PENDING.name,
                    lastError = error,
                    nextRetryAtMillis = System.currentTimeMillis() + delaySeconds * 1000
                )
            )
        }
    }

    /** Schedules a background sync run (WorkManager, network-constrained). */
    fun scheduleBackgroundSync() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            SyncWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    private fun SyncRecord.toStored() = StoredSyncRecord(
        id = id,
        idempotencyKey = idempotencyKey,
        operationRaw = operation.raw,
        method = method,
        path = path,
        payloadJson = payloadJson,
        attempts = attempts,
        lastError = lastError,
        stateRaw = status.name,
        createdAtMillis = createdAtMillis,
        nextRetryAtMillis = nextRetryAtMillis
    )

    private fun StoredSyncRecord.toSyncRecord() = SyncRecord(
        id = id,
        idempotencyKey = idempotencyKey,
        operation = SyncOperationType.fromRaw(operationRaw),
        method = method,
        path = path,
        payloadJson = payloadJson,
        attempts = attempts,
        lastError = lastError,
        status = runCatching { SyncStatus.valueOf(stateRaw) }.getOrDefault(SyncStatus.PENDING),
        createdAtMillis = createdAtMillis,
        nextRetryAtMillis = nextRetryAtMillis
    )
}

/** WorkManager worker that replays the offline queue when online. */
class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // The worker resolves its dependencies from the Application container.
        val app = applicationContext as? dz.kherja.app.KherjaApp
            ?: return Result.failure()
        return try {
            app.container.syncService.syncAll()
            // Offline delivery-PIN confirmations (CONTRACTS_V2 §1) ride the same worker.
            app.container.pinRepository.syncPending()
            val pinsLeft = app.container.database.pinConfirmationDao().pending().isNotEmpty()
            if (app.container.syncService.pending.value.isEmpty() && !pinsLeft) Result.success()
            else Result.retry()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "kherja-offline-sync"
    }
}
