package dz.kherja.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Driver-side models for the weekly commission, work history and the request queue (backend/server/commission.js, server.js).

@Serializable
data class CommissionPaymentMethodInfo(
    val method: String,
    val enabled: Boolean = false,
    val number: String? = null,
    val rip: String? = null,
    val holder: String? = null,
    @SerialName("requires_proof") val requiresProof: Boolean = false,
    @SerialName("copy_value") val copyValue: String? = null,
) {
    /** The account number the driver must pay to (Flexy number or BaridiMob RIP). */
    val account: String? get() = (number ?: rip)?.takeIf { it.isNotBlank() }
}

@Serializable
data class CommissionWeek(
    @SerialName("week_start") val weekStart: String? = null,
    @SerialName("week_end") val weekEnd: String? = null,
    val jobs: Int = 0,
    @SerialName("gross_dzd") val grossDzd: Double = 0.0,
    @SerialName("accrued_commission_dzd") val accruedCommissionDzd: Double = 0.0,
)

@Serializable
data class CommissionSummary(
    val rate: Double = 0.0,
    @SerialName("rate_is_override") val rateIsOverride: Boolean = false,
    @SerialName("current_week") val currentWeek: CommissionWeek? = null,
    @SerialName("total_due_dzd") val totalDueDzd: Double = 0.0,
    @SerialName("total_paid_dzd") val totalPaidDzd: Double = 0.0,
    @SerialName("outstanding_dzd") val outstandingDzd: Double = 0.0,
    @SerialName("pending_review_dzd") val pendingReviewDzd: Double = 0.0,
    @SerialName("pending_review_count") val pendingReviewCount: Int = 0,
    @SerialName("next_due_date") val nextDueDate: String? = null,
    val blocked: Boolean = false,
    @SerialName("overdue_dzd") val overdueDzd: Double = 0.0,
    @SerialName("blocked_since") val blockedSince: String? = null,
    @SerialName("grace_days") val graceDays: Int? = null,
    @SerialName("payment_methods") val paymentMethods: List<CommissionPaymentMethodInfo> = emptyList(),
    val policy: CommissionPolicy? = null,
    @SerialName("needs_info_count") val needsInfoCount: Int = 0,
) {
    /** Rate as a percentage (server sends a fraction, e.g. 0.15). */
    val ratePercent: Int get() = Math.round(rate * 100).toInt()
}

@Serializable
data class CommissionAccrual(
    val id: String? = null,
    @SerialName("source_type") val sourceType: String = "",
    @SerialName("source_id") val sourceId: String? = null,
    @SerialName("gross_dzd") val grossDzd: Double = 0.0,
    val rate: Double = 0.0,
    @SerialName("commission_dzd") val commissionDzd: Double = 0.0,
    val status: String = "accrued",
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class CommissionPayment(
    val id: String,
    @SerialName("settlement_id") val settlementId: String? = null,
    val method: String = "",
    @SerialName("amount_dzd") val amountDzd: Double = 0.0,
    val reference: String? = null,
    @SerialName("proof_url") val proofUrl: String? = null,
    /** pending | needs_info | approved | rejected (anything else = a future status, see [PayStatus]) */
    val status: String = "pending",
    @SerialName("rejection_reason") val rejectionReason: String? = null,
    @SerialName("reviewed_at") val reviewedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    // V2 (design/COMMISSION_PAYMENTS_V2.md 3.4): all optional so an older server still decodes.
    @SerialName("settlement_reference_code") val settlementReferenceCode: String? = null,
    @SerialName("rejection_code") val rejectionCode: String? = null,
    @SerialName("info_question") val infoQuestion: String? = null,
    @SerialName("info_requested_at_local") val infoRequestedAtLocal: String? = null,
    @SerialName("info_expires_at_local") val infoExpiresAtLocal: String? = null,
    @SerialName("can_respond") val canRespond: Boolean = false,
    @SerialName("reviewed_at_local") val reviewedAtLocal: String? = null,
    @SerialName("created_at_local") val createdAtLocal: String? = null,
    val thread: List<PaymentThreadEvent> = emptyList(),
) {
    val payStatus: PayStatus get() = PayStatus.of(status)
    /** needs_info is also "waiting for you" on a server that sent can_respond=false by mistake: the status is what counts. */
    val actionRequired: Boolean get() = payStatus == PayStatus.NEEDS_INFO
}

@Serializable
data class CommissionSettlement(
    val id: String,
    @SerialName("week_start") val weekStart: String? = null,
    @SerialName("week_end") val weekEnd: String? = null,
    @SerialName("due_dzd") val dueDzd: Double = 0.0,
    @SerialName("paid_dzd") val paidDzd: Double = 0.0,
    @SerialName("outstanding_dzd") val outstandingDzd: Double = 0.0,
    /** due | partially_paid | overdue | paid | waived */
    val status: String = "due",
    @SerialName("due_date") val dueDate: String? = null,
    @SerialName("waived_reason") val waivedReason: String? = null,
    @SerialName("reference_code") val referenceCode: String? = null,
    @SerialName("payable_dzd") val payableDzd: Double? = null,
    @SerialName("due_date_local") val dueDateLocal: String? = null,
    @SerialName("week_start_local") val weekStartLocal: String? = null,
    @SerialName("week_end_local") val weekEndLocal: String? = null,
    val accruals: List<CommissionAccrual> = emptyList(),
    val payments: List<CommissionPayment> = emptyList(),
)

@Serializable
data class PagedList<T>(val data: List<T> = emptyList(), val page: Int = 1, @SerialName("page_size") val pageSize: Int = 20, val total: Int = 0)

@Serializable
data class HistoryCommission(@SerialName("commission_dzd") val commissionDzd: Double = 0.0, val rate: Double = 0.0)

@Serializable
data class DriverHistoryItem(
    /** ride | parcel | goods | food */
    val kind: String,
    val id: String,
    val status: String = "",
    @SerialName("amount_dzd") val amountDzd: Double? = null,
    val pickup: String? = null,
    val dropoff: String? = null,
    val at: String? = null,
    val commission: HistoryCommission? = null,
)

@Serializable
data class DriverRequestsResponse(
    val data: List<DriverRequest> = emptyList(),
    @SerialName("commission_blocked") val commissionBlocked: Boolean = false,
    /** "wallet_low" when the prepaid balance is short; absent for the legacy weekly block. */
    @SerialName("blocked_reason") val blockedReason: String? = null,
    @SerialName("overdue_dzd") val overdueDzd: Double = 0.0,
    @SerialName("oldest_due_date") val oldestDueDate: String? = null,
)

@Serializable data class UpdateGoodsStatusRequest(val status: String)
@Serializable data class UpdateFoodStatusRequest(val status: String)

// ---------------------------------------------------------------- multi-driver negotiation (backend: POST /rides/:id/driver-offers, /driver-offers/:id/*)
@Serializable
data class DriverOfferEvent(
    @SerialName("actor_role") val actorRole: String = "",
    @SerialName("event_type") val eventType: String = "",
    @SerialName("fare_dzd") val fareDzd: Double? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

/** One driver's own negotiation thread with the passenger. status: pending | countered | driver_accepted | accepted | rejected | expired | closed_other_selected | closed_ride_cancelled. */
@Serializable
data class DriverOfferThread(
    val id: String,
    @SerialName("ride_id") val rideId: String,
    @SerialName("current_fare_dzd") val currentFareDzd: Double = 0.0,
    @SerialName("last_actor") val lastActor: String = "driver",
    val status: String = "pending",
    val version: Int = 1,
    @SerialName("expires_at") val expiresAt: String? = null,
    val events: List<DriverOfferEvent> = emptyList(),
    val ride: RideRequest? = null,
)

@Serializable
data class DriverOfferList(
    val data: List<DriverOfferThread> = emptyList(),
    @SerialName("ride_status") val rideStatus: String? = null,
    @SerialName("passenger_fare_dzd") val passengerFareDzd: Double? = null,
    @SerialName("offer_ttl_sec") val offerTtlSec: Int? = null,
)

object OfferLogic {
    val ACTIVE = setOf("pending", "countered", "driver_accepted")
    fun isActive(t: DriverOfferThread) = t.status in ACTIVE
    /** Seconds until [expiresAt] (ISO-8601) from [nowMs]; null when unknown, never negative. */
    fun secondsLeft(expiresAt: String?, nowMs: Long): Int? = try {
        expiresAt?.let { ((java.time.Instant.parse(it).toEpochMilli() - nowMs) / 1000L).toInt().coerceAtLeast(0) }
    } catch (e: Exception) { null }
    /** Server turn-taking: the driver may counter / accept only when the passenger acted last (status countered). */
    fun canDriverAct(t: DriverOfferThread) = t.status == "countered" && t.lastActor == "passenger"
    /** The passenger's price the driver may agree to as-is. */
    fun passengerCounter(t: DriverOfferThread): Double? = if (canDriverAct(t)) t.currentFareDzd else null
}

// ---------------------------------------------------------------- pure logic (unit-tested)

/** What the commission screens show, derived ONLY from API data. */
enum class CommissionState { NONE, DUE, PENDING_REVIEW, OVERDUE, REJECTED, SETTLED, NEEDS_INFO }

object CommissionLogic {
    fun stateOf(s: CommissionSummary, payments: List<CommissionPayment>): CommissionState {
        if (s.blocked) return CommissionState.OVERDUE
        // Staff asked a question: nothing else matters until the driver answers (the payment does not move on its own).
        if (s.needsInfoCount > 0 || payments.any { it.actionRequired }) return CommissionState.NEEDS_INFO
        val latest = payments.maxByOrNull { it.createdAt ?: "" }
        if (s.outstandingDzd > 0.005) {
            if (s.pendingReviewDzd + 0.005 >= s.outstandingDzd && s.pendingReviewCount > 0) return CommissionState.PENDING_REVIEW
            if (latest?.payStatus == PayStatus.REJECTED && s.pendingReviewCount == 0) return CommissionState.REJECTED
            return CommissionState.DUE
        }
        if (latest?.payStatus == PayStatus.APPROVED) return CommissionState.SETTLED
        return CommissionState.NONE
    }

    /** Amount still payable on a settlement once pending / needs_info payments are reserved (the server's payable_dzd wins). */
    fun payable(s: CommissionSettlement): Double =
        s.payableDzd?.coerceAtLeast(0.0)
            ?: (s.outstandingDzd - s.payments.filter { it.payStatus == PayStatus.PENDING || it.payStatus == PayStatus.NEEDS_INFO }.sumOf { it.amountDzd }).coerceAtLeast(0.0)

    /** What the driver can still send now, from the summary + payment list (dashboard button). */
    fun payableNow(s: CommissionSummary, payments: List<CommissionPayment>): Double {
        val reserved = maxOf(s.pendingReviewDzd, payments.filter { it.payStatus == PayStatus.PENDING || it.payStatus == PayStatus.NEEDS_INFO }.sumOf { it.amountDzd })
        return (s.outstandingDzd - reserved).coerceAtLeast(0.0)
    }

    fun validateAmount(amount: Double?, payable: Double): Boolean = amount != null && amount > 0.0 && amount <= payable + 0.005
}

/** Typed API failure used by the driver screens. */
sealed class DriverApiError {
    object Offline : DriverApiError()
    data class CommissionOverdue(val overdueDzd: Double) : DriverApiError()
    data class Http(val status: Int, val code: String?, val message: String?, val reason: String? = null, val retryAfterSec: Int? = null) : DriverApiError()
    object Network : DriverApiError()
}

object DriverApiErrors {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Parses the backend error envelope {error:{code,message,details}} (or flat) into a typed error. */
    fun parse(status: Int, body: String?): DriverApiError {
        var code: String? = null; var msg: String? = null; var overdue = 0.0; var reason: String? = null; var retry: Int? = null
        try {
            val root = json.parseToJsonElement(body ?: "{}") as? kotlinx.serialization.json.JsonObject
            val err = (root?.get("error") as? kotlinx.serialization.json.JsonObject) ?: root
            code = (err?.get("code") as? kotlinx.serialization.json.JsonPrimitive)?.content
            msg = (err?.get("message") as? kotlinx.serialization.json.JsonPrimitive)?.content
            val det = err?.get("details") as? kotlinx.serialization.json.JsonObject
            overdue = (det?.get("overdue_dzd") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull() ?: 0.0
            reason = (det?.get("reason") as? kotlinx.serialization.json.JsonPrimitive)?.content
            retry = (det?.get("retry_after_sec") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()?.toInt()
        } catch (_: Exception) { }
        return if (status == 403 && code == "COMMISSION_OVERDUE") DriverApiError.CommissionOverdue(overdue)
        else DriverApiError.Http(status, code, msg, reason, retry)
    }
}

/** GET /drivers/jobs/active. `job.kind` = ride | parcel | goods | food plus the matching object; `others` = kinds of further open jobs. */
@Serializable
data class DriverActiveJobResponse(val job: kotlinx.serialization.json.JsonObject? = null, val others: List<String> = emptyList())
