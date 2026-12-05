package dz.kherja.app.data.sync

import dz.kherja.app.data.local.SyncOperationType

/**
 * Pure rules of the passenger outbox (unit-tested on the JVM).
 *  - A ride request that waited too long is NOT replayed: a driver would be sent to a passenger who is long gone.
 *  - A record the outbox gave up on (FAILED) is never re-sent by the automatic reconnect run, only by the explicit "Retry".
 */
object OutboxRules {
    const val RIDE_MAX_AGE_MS = 10 * 60_000L
    const val DELIVERY_MAX_AGE_MS = 60 * 60_000L
    const val STALE_ERROR = "stale_request"

    fun maxAgeMs(op: SyncOperationType): Long? = when (op) {
        SyncOperationType.CREATE_RIDE -> RIDE_MAX_AGE_MS
        SyncOperationType.CREATE_PARCEL, SyncOperationType.CREATE_GOODS_DELIVERY -> DELIVERY_MAX_AGE_MS
        else -> null
    }

    fun isStale(op: SyncOperationType, createdAtMillis: Long, now: Long): Boolean = maxAgeMs(op)?.let { now - createdAtMillis > it } ?: false

    /** [failed] = the record is in the FAILED state. Stale creations are never sent, even on an explicit retry. */
    fun shouldSend(op: SyncOperationType, createdAtMillis: Long, failed: Boolean, now: Long, explicitRetry: Boolean): Boolean =
        !isStale(op, createdAtMillis, now) && (!failed || explicitRetry)
}
