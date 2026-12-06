package dz.kherja.app

import dz.kherja.app.data.model.CreatePaymentRequest
import dz.kherja.app.data.model.CreateRatingRequest
import dz.kherja.app.data.model.Payment
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.PaymentStatus
import dz.kherja.app.data.model.Rating
import dz.kherja.app.data.repository.PaymentResult
import dz.kherja.app.data.repository.RatingResult
import dz.kherja.app.data.repository.SettlementGateway
import dz.kherja.app.data.repository.SettlementHttpException
import dz.kherja.app.data.repository.SettlementQueue
import dz.kherja.app.data.repository.TripSettlement
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val RIDE = "ride-1"
private const val TRIP = "trip-1"

private fun payment(
    status: PaymentStatus = PaymentStatus.PENDING,
    amount: Double = 750.0,
    ref: String = RIDE,
    method: PaymentMethod = PaymentMethod.CASH
) = Payment(
    id = "pay-1", referenceType = "ride", referenceId = ref,
    amountDzd = amount, method = method, status = status
)

/** Scriptable fake of the backend; every call is recorded. */
private class FakeGateway : SettlementGateway {
    val calls = mutableListOf<String>()
    val ratingKeys = mutableListOf<String>()
    val paymentKeys = mutableListOf<String>()
    val cashKeys = mutableListOf<String>()
    var createdPaymentRequest: CreatePaymentRequest? = null

    var onCreateRating: (CreateRatingRequest) -> Rating = {
        Rating(id = "r-1", targetType = it.targetType, targetId = it.targetId, stars = it.stars, comment = it.comment)
    }
    var onMyRatings: () -> List<Rating> = { emptyList() }
    var onRidePayment: () -> Payment = { throw SettlementHttpException(404) }
    var onCreatePayment: () -> Payment = { payment() }
    var onGetPayment: () -> Payment = { payment() }
    var onConfirm: () -> Payment = { payment(PaymentStatus.PAID) }

    override suspend fun createRating(idempotencyKey: String, request: CreateRatingRequest): Rating {
        calls += "createRating"; ratingKeys += idempotencyKey
        return onCreateRating(request)
    }
    override suspend fun myRatings(targetType: String, targetId: String): List<Rating> {
        calls += "myRatings"; return onMyRatings()
    }
    override suspend fun ridePayment(rideId: String): Payment { calls += "ridePayment"; return onRidePayment() }
    override suspend fun createPayment(idempotencyKey: String, request: CreatePaymentRequest): Payment {
        calls += "createPayment"; paymentKeys += idempotencyKey; createdPaymentRequest = request
        return onCreatePayment()
    }
    override suspend fun getPayment(paymentId: String): Payment { calls += "getPayment"; return onGetPayment() }
    override suspend fun confirmCash(paymentId: String, idempotencyKey: String): Payment {
        calls += "confirmCash"; cashKeys += idempotencyKey
        return onConfirm()
    }
}

private class FakeQueue : SettlementQueue {
    val queued = mutableMapOf<String, CreateRatingRequest>()
    override suspend fun enqueueRating(idempotencyKey: String, request: CreateRatingRequest) { queued[idempotencyKey] = request }
    override suspend fun removeQueued(idempotencyKey: String) { queued.remove(idempotencyKey) }
}

class TripSettlementTest {
    private val gw = FakeGateway()
    private val queue = FakeQueue()
    private var online = true
    private val settlement = TripSettlement(gw, queue) { online }

    private fun rate(stars: Int = 5) = runBlocking { settlement.submitTripRating(TRIP, stars, "ok") }
    private fun pay(fare: Double = 750.0, method: PaymentMethod = PaymentMethod.CASH) =
        runBlocking { settlement.settleCash(RIDE, fare, method) }

    // ------------------------------------------------------------ Rating
    @Test fun ratingAcceptedOnlyWhenServerEchoesIt() {
        val r = rate(4)
        assertTrue(r is RatingResult.Accepted)
        assertTrue(r.isRecorded)
        assertTrue(queue.queued.isEmpty())
    }

    @Test fun ratingRejected400IsNotSuccessAndNotQueued() {
        gw.onCreateRating = { throw SettlementHttpException(400) }
        val r = rate()
        assertTrue(r is RatingResult.Rejected)
        assertEquals(400, (r as RatingResult.Rejected).httpCode)
        assertFalse(r.isRecorded)
        assertTrue("a rejected rating must not stay queued", queue.queued.isEmpty())
    }

    @Test fun ratingForbidden403IsRejected() {
        gw.onCreateRating = { throw SettlementHttpException(403) }
        assertTrue(rate() is RatingResult.Rejected)
    }

    @Test fun duplicateRating409IsAlreadyRatedNotAFreshSuccess() {
        gw.onCreateRating = { throw SettlementHttpException(409) }
        val r = rate()
        assertEquals(RatingResult.AlreadyRated, r)
        assertTrue(r.isRecorded)
        assertTrue(queue.queued.isEmpty())
    }

    @Test fun ratingNetworkFailureIsQueuedNotSuccess() {
        gw.onCreateRating = { throw IOException("timeout") }
        val r = rate()
        assertEquals(RatingResult.Queued, r)
        assertFalse(r.isRecorded)
        assertEquals(1, queue.queued.size)
    }

    @Test fun rating5xxIsQueuedNotSuccess() {
        gw.onCreateRating = { throw SettlementHttpException(503) }
        assertEquals(RatingResult.Queued, rate())
        assertEquals(1, queue.queued.size)
    }

    @Test fun ratingOfflineIsQueuedWithoutCallingServer() {
        online = false
        assertEquals(RatingResult.Queued, rate())
        assertFalse(gw.calls.contains("createRating"))
        assertEquals(1, queue.queued.size)
    }

    @Test fun ratingServerAnswerThatDoesNotMatchIsRejected() {
        gw.onCreateRating = { Rating(id = "r-1", targetType = "trip", targetId = TRIP, stars = 1) }
        val r = rate(5)
        assertTrue(r is RatingResult.Rejected)
        assertFalse(r.isRecorded)
    }

    @Test fun ratingWithoutIdInAnswerIsRejected() {
        gw.onCreateRating = { Rating(id = null, targetType = "trip", targetId = TRIP, stars = 5) }
        assertTrue(rate(5) is RatingResult.Rejected)
    }

    @Test fun invalidStarsAreNeverSent() {
        assertTrue(rate(0) is RatingResult.Rejected)
        assertTrue(rate(6) is RatingResult.Rejected)
        assertTrue(gw.calls.isEmpty())
    }

    @Test fun retriedRatingReusesTheSameIdempotencyKey() {
        gw.onCreateRating = { throw IOException("down") }
        rate(); rate()
        assertEquals(2, gw.ratingKeys.size)
        assertEquals(gw.ratingKeys[0], gw.ratingKeys[1])
    }

    @Test fun hasRatedTripReflectsServer() {
        assertEquals(false, runBlocking { settlement.hasRatedTrip(TRIP) })
        gw.onMyRatings = { listOf(Rating(id = "r", targetType = "trip", targetId = TRIP, stars = 5)) }
        assertEquals(true, runBlocking { settlement.hasRatedTrip(TRIP) })
    }

    @Test fun hasRatedTripIsUnknownWhenOfflineOrFailing() {
        online = false
        assertNull(runBlocking { settlement.hasRatedTrip(TRIP) })
        online = true
        gw.onMyRatings = { throw IOException("x") }
        assertNull(runBlocking { settlement.hasRatedTrip(TRIP) })
    }

    // ------------------------------------------------------------ Payment
    @Test fun cashPaymentPaidOnlyWhenServerMarksPaid() {
        gw.onRidePayment = { payment() }
        assertEquals(PaymentResult.Paid, pay())
        assertEquals(listOf("ridePayment", "confirmCash"), gw.calls)
    }

    @Test fun missingPaymentIsCreatedWithRideIdAmountAndStableKey() {
        // 404 on lookup, then create, then confirm.
        pay()
        val req = gw.createdPaymentRequest!!
        assertEquals("ride", req.referenceType)
        assertEquals(RIDE, req.referenceId)
        assertEquals(750.0, req.amountDzd, 0.0)
        assertEquals(PaymentMethod.CASH, req.method)
        assertEquals(listOf("ridePayment", "createPayment", "confirmCash"), gw.calls)
    }

    @Test fun retryUsesSameIdempotencyKeys() {
        gw.onConfirm = { throw IOException("drop") }
        assertEquals(PaymentResult.NetworkFailure, pay())
        gw.onConfirm = { payment(PaymentStatus.PAID) }
        assertEquals(PaymentResult.Paid, pay())
        assertEquals(2, gw.cashKeys.size)
        assertEquals(gw.cashKeys[0], gw.cashKeys[1])
        assertEquals(2, gw.paymentKeys.size)
        assertEquals(gw.paymentKeys[0], gw.paymentKeys[1])
    }

    @Test fun alreadyPaidOnLookupDoesNotConfirmAgain() {
        gw.onRidePayment = { payment(PaymentStatus.PAID) }
        val r = pay()
        assertEquals(PaymentResult.AlreadyPaid, r)
        assertTrue(r.isConfirmed)
        assertFalse(gw.calls.contains("confirmCash"))
    }

    @Test fun createConflict409ResumesTheExistingPayment() {
        var lookups = 0
        gw.onRidePayment = { if (lookups++ == 0) throw SettlementHttpException(404) else payment() }
        gw.onCreatePayment = { throw SettlementHttpException(409) }
        assertEquals(PaymentResult.Paid, pay())
    }

    @Test fun confirmConflict409WithPaidIsAlreadyPaid() {
        gw.onRidePayment = { payment() }
        gw.onConfirm = { throw SettlementHttpException(409) }
        gw.onGetPayment = { payment(PaymentStatus.PAID) }
        assertEquals(PaymentResult.AlreadyPaid, pay())
    }

    @Test fun confirmConflict409WithoutPaidIsRejected() {
        gw.onRidePayment = { payment() }
        gw.onConfirm = { throw SettlementHttpException(409) }
        gw.onGetPayment = { payment(PaymentStatus.PENDING) }
        val r = pay()
        assertTrue(r is PaymentResult.Rejected)
        assertFalse(r.isConfirmed)
    }

    @Test fun confirmAnswerThatIsNotPaidIsNeverSuccess() {
        gw.onRidePayment = { payment() }
        gw.onConfirm = { payment(PaymentStatus.PENDING) }
        val r = pay()
        assertTrue(r is PaymentResult.Rejected)
        assertFalse(r.isConfirmed)
    }

    @Test fun rejectedPayment403() {
        gw.onRidePayment = { payment() }
        gw.onConfirm = { throw SettlementHttpException(403) }
        val r = pay()
        assertEquals(403, (r as PaymentResult.Rejected).httpCode)
        assertFalse(r.isConfirmed)
    }

    @Test fun rejectedPayment400OnCreate() {
        gw.onCreatePayment = { throw SettlementHttpException(400) }
        assertTrue(pay() is PaymentResult.Rejected)
        assertFalse(gw.calls.contains("confirmCash"))
    }

    @Test fun networkFailureOnLookupIsRetryableNotSuccess() {
        gw.onRidePayment = { throw IOException("offline") }
        val r = pay()
        assertEquals(PaymentResult.NetworkFailure, r)
        assertFalse(r.isConfirmed)
    }

    @Test fun serverError5xxIsRetryableNotSuccess() {
        gw.onRidePayment = { payment() }
        gw.onConfirm = { throw SettlementHttpException(502) }
        assertEquals(PaymentResult.NetworkFailure, pay())
    }

    @Test fun offlineNeverCallsServerOrReportsSuccess() {
        online = false
        assertEquals(PaymentResult.NetworkFailure, pay())
        assertTrue(gw.calls.isEmpty())
    }

    @Test fun digitalRidesAreNotSettledHere() {
        assertEquals(PaymentResult.NotCash, pay(method = PaymentMethod.DIGITAL))
        assertTrue(gw.calls.isEmpty())
    }

    @Test fun amountMismatchIsRejectedBeforeConfirming() {
        gw.onRidePayment = { payment(amount = 700.0) }
        assertTrue(pay(fare = 750.0) is PaymentResult.Rejected)
        assertFalse(gw.calls.contains("confirmCash"))
    }

    @Test fun paymentForAnotherRideIsRejected() {
        gw.onRidePayment = { payment(ref = "other-ride") }
        assertTrue(pay() is PaymentResult.Rejected)
        assertFalse(gw.calls.contains("confirmCash"))
    }

    @Test fun nonCashPaymentRowIsRejected() {
        gw.onRidePayment = { payment(method = PaymentMethod.DIGITAL) }
        assertTrue(pay() is PaymentResult.Rejected)
    }

    @Test fun failedOrRefundedPaymentIsRejected() {
        gw.onRidePayment = { payment(PaymentStatus.FAILED) }
        assertTrue(pay() is PaymentResult.Rejected)
        gw.onRidePayment = { payment(PaymentStatus.REFUNDED) }
        assertTrue(pay() is PaymentResult.Rejected)
    }

    @Test fun unreadableServerAnswerIsNeverSuccess() {
        gw.onCreateRating = { throw IllegalStateException("bad json") }
        assertEquals(RatingResult.Queued, rate())
        gw.onRidePayment = { throw IllegalStateException("bad json") }
        assertEquals(PaymentResult.NetworkFailure, pay())
    }
}
