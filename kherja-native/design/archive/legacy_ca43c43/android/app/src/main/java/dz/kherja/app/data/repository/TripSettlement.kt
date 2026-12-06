package dz.kherja.app.data.repository

import dz.kherja.app.data.model.CreatePaymentRequest
import dz.kherja.app.data.model.CreateRatingRequest
import dz.kherja.app.data.model.Payment
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.PaymentStatus
import dz.kherja.app.data.model.Rating
import kotlin.coroutines.cancellation.CancellationException
import java.util.UUID
import kotlin.math.abs

/**
 * End-of-trip settlement logic (cash payment + rating) with NO Android
 * dependencies, so it is covered by plain JVM unit tests. Success is only
 * ever reported from a server response that confirms it.
 */

/** The narrow slice of the backend this logic needs. */
interface SettlementGateway {
    suspend fun createRating(idempotencyKey: String, request: CreateRatingRequest): Rating
    suspend fun myRatings(targetType: String, targetId: String): List<Rating>
    /** GET /rides/{id}/payment — throws HTTP 404 when none exists yet. */
    suspend fun ridePayment(rideId: String): Payment
    suspend fun createPayment(idempotencyKey: String, request: CreatePaymentRequest): Payment
    suspend fun getPayment(paymentId: String): Payment
    suspend fun confirmCash(paymentId: String, idempotencyKey: String): Payment
}

/** Offline queue hooks for ratings (payments are never queued: no fake success). */
interface SettlementQueue {
    suspend fun enqueueRating(idempotencyKey: String, request: CreateRatingRequest)
    suspend fun removeQueued(idempotencyKey: String)
}

/** An HTTP failure carrying only its status code (the repository maps Retrofit's HttpException to it). */
class SettlementHttpException(val code: Int, message: String? = null) : RuntimeException(message ?: "HTTP $code")

sealed interface PaymentResult {
    /** The server confirmed this call moved the payment to paid. */
    data object Paid : PaymentResult
    /** The server says it was already paid (retry, or the driver confirmed first). */
    data object AlreadyPaid : PaymentResult
    /** Only cash rides are settled here; digital is "coming soon". */
    data object NotCash : PaymentResult
    /** Offline / timeout / 5xx — nothing was confirmed; safe to retry. */
    data object NetworkFailure : PaymentResult
    /** The server (or its data) refused; retrying will not help. */
    data class Rejected(val httpCode: Int?, val reason: String) : PaymentResult

    val isConfirmed: Boolean get() = this is Paid || this is AlreadyPaid
}

sealed interface RatingResult {
    /** The server returned 201 and echoed the rating. */
    data class Accepted(val rating: Rating) : RatingResult
    /** The server says this trip was already rated by this user (409). */
    data object AlreadyRated : RatingResult
    /** Not delivered yet (offline / 5xx): queued for retry, NOT confirmed. */
    data object Queued : RatingResult
    /** The server refused it (4xx other than 409, or a malformed answer). */
    data class Rejected(val httpCode: Int?, val reason: String) : RatingResult

    /** True only when the user's rating is known to be recorded on the server. */
    val isRecorded: Boolean get() = this is Accepted || this is AlreadyRated
}

private fun stableKey(operation: String, id: String): String =
    UUID.nameUUIDFromBytes("$operation:$id".toByteArray()).toString()

private fun Throwable.httpCodeOrNull(): Int? = (this as? SettlementHttpException)?.code

/**
 * Transport-level trouble, 5xx, or an unreadable answer: nothing was decided,
 * so it is retryable and never a success. Cancellation is not transient.
 */
private fun Throwable.isTransient(): Boolean {
    val code = httpCodeOrNull()
    return if (code != null) code >= 500 else this !is CancellationException
}

class TripSettlement(
    private val gateway: SettlementGateway,
    private val queue: SettlementQueue,
    private val isOnline: () -> Boolean
) {
    // ------------------------------------------------------------ Rating
    /** True/false from the server; null when it cannot be told (offline / error). */
    suspend fun hasRatedTrip(tripId: String): Boolean? {
        if (!isOnline()) return null
        return try {
            gateway.myRatings("trip", tripId).isNotEmpty()
        } catch (e: Exception) {
            null
        }
    }

    suspend fun submitTripRating(tripId: String, stars: Int, comment: String?): RatingResult {
        if (stars !in 1..5) return RatingResult.Rejected(null, "stars must be 1..5")
        val request = CreateRatingRequest(targetType = "trip", targetId = tripId, stars = stars, comment = comment)
        // One key per trip: a retry replays the same request instead of
        // creating a second rating.
        val key = stableKey("trip-rating", tripId)
        if (!isOnline()) {
            queue.enqueueRating(key, request)
            return RatingResult.Queued
        }
        return try {
            val rating = gateway.createRating(key, request)
            queue.removeQueued(key)
            if (rating.id.isNullOrBlank() || rating.targetId != tripId || rating.stars != stars) {
                RatingResult.Rejected(null, "server answer did not confirm the rating")
            } else {
                RatingResult.Accepted(rating)
            }
        } catch (e: Exception) {
            when {
                e.httpCodeOrNull() == 409 -> { queue.removeQueued(key); RatingResult.AlreadyRated }
                e.isTransient() -> { queue.enqueueRating(key, request); RatingResult.Queued }
                e.httpCodeOrNull() != null -> {
                    // 4xx: the server will refuse a replay too.
                    queue.removeQueued(key)
                    RatingResult.Rejected(e.httpCodeOrNull(), e.message ?: "rejected")
                }
                else -> throw e // cancellation
            }
        }
    }

    // ------------------------------------------------------------ Cash payment
    suspend fun settleCash(
        rideId: String,
        fareDzd: Double,
        method: PaymentMethod
    ): PaymentResult {
        if (method != PaymentMethod.CASH) return PaymentResult.NotCash
        if (!isOnline()) return PaymentResult.NetworkFailure
        return try {
            val payment = findOrCreatePayment(rideId, fareDzd)
            verify(payment, rideId, fareDzd)?.let { return it }
            val id = payment.id ?: return PaymentResult.Rejected(null, "payment has no id")
            when (payment.status) {
                PaymentStatus.PAID -> return PaymentResult.AlreadyPaid
                PaymentStatus.FAILED, PaymentStatus.REFUNDED ->
                    return PaymentResult.Rejected(null, "payment is ${payment.status}")
                PaymentStatus.PENDING -> Unit
            }
            confirm(id, rideId)
        } catch (e: Exception) {
            mapFailure(e)
        }
    }

    private suspend fun findOrCreatePayment(rideId: String, fareDzd: Double): Payment {
        try {
            return gateway.ridePayment(rideId)
        } catch (e: SettlementHttpException) {
            if (e.code != 404) throw e
        }
        return try {
            gateway.createPayment(
                stableKey("ride-payment", rideId),
                CreatePaymentRequest(
                    referenceType = "ride",
                    referenceId = rideId,
                    amountDzd = fareDzd,
                    method = PaymentMethod.CASH
                )
            )
        } catch (e: SettlementHttpException) {
            // 409: it was created in the meantime — resume that payment.
            if (e.code == 409) gateway.ridePayment(rideId) else throw e
        }
    }

    /** Null when the payment matches this ride/amount/method; a rejection otherwise. */
    private fun verify(p: Payment, rideId: String, fareDzd: Double): PaymentResult? = when {
        p.referenceType != "ride" || p.referenceId != rideId ->
            PaymentResult.Rejected(null, "payment belongs to another reference")
        abs(p.amountDzd - fareDzd) > 0.01 ->
            PaymentResult.Rejected(null, "payment amount ${p.amountDzd} != fare $fareDzd")
        p.method != PaymentMethod.CASH ->
            PaymentResult.Rejected(null, "payment is not a cash payment")
        else -> null
    }

    private suspend fun confirm(paymentId: String, rideId: String): PaymentResult {
        return try {
            val confirmed = gateway.confirmCash(paymentId, stableKey("ride-cash", rideId))
            if (confirmed.status == PaymentStatus.PAID) PaymentResult.Paid
            else PaymentResult.Rejected(null, "server did not mark the payment paid (${confirmed.status})")
        } catch (e: SettlementHttpException) {
            if (e.code == 409) {
                // Already paid (a retry, or the driver confirmed): trust only
                // what the server reports now.
                val now = gateway.getPayment(paymentId)
                if (now.status == PaymentStatus.PAID) PaymentResult.AlreadyPaid
                else PaymentResult.Rejected(409, "conflict and payment is ${now.status}")
            } else throw e
        }
    }

    private fun mapFailure(e: Exception): PaymentResult = when {
        e.isTransient() -> PaymentResult.NetworkFailure
        e.httpCodeOrNull() != null -> PaymentResult.Rejected(e.httpCodeOrNull(), e.message ?: "rejected")
        else -> throw e
    }
}
