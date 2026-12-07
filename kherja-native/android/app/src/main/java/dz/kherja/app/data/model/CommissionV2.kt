package dz.kherja.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.OffsetDateTime

// Manual commission payments V2 (Flexy / BaridiMob + proof). Contract: design/COMMISSION_PAYMENTS_V2.md. Pure Kotlin: unit-tested on the JVM.

@Serializable
data class CommissionPolicy(
    @SerialName("max_pending_per_settlement") val maxPendingPerSettlement: Int = 3,
    @SerialName("submit_per_hour") val submitPerHour: Int = 10,
    @SerialName("needs_info_expiry_days") val needsInfoExpiryDays: Int = 5,
    @SerialName("reminder_days_before") val reminderDaysBefore: Int = 2,
    @SerialName("review_sla_hours") val reviewSlaHours: Int = 24,
)

/** Driver-visible thread entry. kind: submitted | info_requested | info_provided | approved | rejected | expired (others are shown generically). */
@Serializable
data class PaymentThreadEvent(
    val id: String = "", val kind: String = "", val actor: String = "", val message: String? = null,
    @SerialName("created_at_local") val createdAtLocal: String? = null,
)

@Serializable
data class InstructionMethod(
    val method: String = "", val enabled: Boolean = false, val holder: String? = null, val number: String? = null, val rip: String? = null,
    @SerialName("copy_value") val copyValue: String? = null, @SerialName("copy_text") val copyText: String? = null,
    @SerialName("requires_proof") val requiresProof: Boolean = true,
) {
    val account: String? get() = (number ?: rip)?.takeIf { it.isNotBlank() }
    /** Exactly what the copy button puts on the clipboard (the server's string, never re-formatted here). */
    val toCopy: String? get() = (copyValue ?: account)?.takeIf { it.isNotBlank() }
}

@Serializable
data class PaymentInstructions(
    @SerialName("settlement_id") val settlementId: String = "",
    @SerialName("reference_code") val referenceCode: String = "",
    val status: String = "due",
    @SerialName("due_dzd") val dueDzd: Double = 0.0, @SerialName("paid_dzd") val paidDzd: Double = 0.0,
    @SerialName("pending_reserved_dzd") val pendingReservedDzd: Double = 0.0,
    @SerialName("payable_dzd") val payableDzd: Double = 0.0,
    @SerialName("due_date_local") val dueDateLocal: String? = null,
    @SerialName("pay_by_local_date") val payByLocalDate: String? = null,
    val methods: List<InstructionMethod> = emptyList(),
    val steps: List<String> = emptyList(),
) {
    /** Only the manual methods of this flow, and only the configured ones. */
    val usable: List<InstructionMethod> get() = methods.filter { it.enabled && (it.method == "flexy" || it.method == "baridimob") }
}

@Serializable
data class PaymentReceipt(
    @SerialName("receipt_no") val receiptNo: String = "", @SerialName("payment_id") val paymentId: String = "",
    @SerialName("settlement_id") val settlementId: String = "", @SerialName("settlement_reference_code") val settlementReferenceCode: String? = null,
    @SerialName("week_start_local") val weekStartLocal: String? = null, @SerialName("week_end_local") val weekEndLocal: String? = null,
    val method: String = "", val reference: String? = null, @SerialName("amount_dzd") val amountDzd: Double = 0.0, val currency: String = "DZD",
    @SerialName("submitted_at_local") val submittedAtLocal: String? = null, @SerialName("reviewed_at_local") val reviewedAtLocal: String? = null,
    @SerialName("settlement_due_dzd") val settlementDueDzd: Double = 0.0, @SerialName("settlement_paid_dzd") val settlementPaidDzd: Double = 0.0,
    @SerialName("settlement_outstanding_dzd") val settlementOutstandingDzd: Double = 0.0, @SerialName("settlement_status") val settlementStatus: String = "",
)

@Serializable
data class SettlementReceipt(
    @SerialName("receipt_no") val receiptNo: String = "", @SerialName("settlement_id") val settlementId: String = "",
    @SerialName("reference_code") val referenceCode: String? = null,
    @SerialName("week_start_local") val weekStartLocal: String? = null, @SerialName("week_end_local") val weekEndLocal: String? = null,
    @SerialName("due_dzd") val dueDzd: Double = 0.0, @SerialName("paid_dzd") val paidDzd: Double = 0.0, @SerialName("outstanding_dzd") val outstandingDzd: Double = 0.0,
    val status: String = "", @SerialName("fully_paid") val fullyPaid: Boolean = false, val currency: String = "DZD",
    val payments: List<PaymentReceipt> = emptyList(),
)

/** Derived API status. needs_info is NOT final and means "waiting for you". An unknown future value is UNKNOWN (neutral, not final, never hidden). */
enum class PayStatus {
    PENDING, NEEDS_INFO, APPROVED, REJECTED, UNKNOWN;
    val isFinal: Boolean get() = this == APPROVED || this == REJECTED
    companion object {
        fun of(raw: String?): PayStatus = when (raw?.trim()?.lowercase()) {
            "pending" -> PENDING; "needs_info" -> NEEDS_INFO; "approved" -> APPROVED; "rejected" -> REJECTED; else -> UNKNOWN
        }
    }
}

// ---------------------------------------------------------------- amount / reference validation (same rules as the server, so the driver sees them before sending)
sealed class AmountCheck {
    object Empty : AmountCheck()
    object NotANumber : AmountCheck()
    object NotPositive : AmountCheck()
    data class TooHigh(val max: Double) : AmountCheck()
    data class Ok(val value: Double, val remainingAfter: Double) : AmountCheck()
}

sealed class RefCheck { object Empty : RefCheck(); object Bad : RefCheck(); object Ok : RefCheck() }

object CommissionPay {
    private val REF = Regex("^[A-Za-z0-9][A-Za-z0-9 ._/-]{3,39}$")
    const val MAX_PROOF_BYTES = 10L * 1024 * 1024   // STORAGE_MAX_FILE_BYTES default (backend/server/README.md); the server stays the authority
    val PROOF_MIMES = setOf("image/jpeg", "image/png", "image/webp", "application/pdf")

    fun checkAmount(text: String, payable: Double): AmountCheck {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return AmountCheck.Empty
        val v = t.toDoubleOrNull()?.takeIf { it.isFinite() && Regex("^\\d+(\\.\\d{1,2})?$").matches(t) } ?: return AmountCheck.NotANumber
        if (v <= 0.0) return AmountCheck.NotPositive
        if (v > payable + 0.005) return AmountCheck.TooHigh(payable)
        return AmountCheck.Ok(v, (payable - v).coerceAtLeast(0.0))
    }

    /** 4-40 chars of [A-Za-z0-9 ._/-], starting with a letter or digit, at least 3 letters/digits (contract 3.2). */
    fun checkReference(raw: String): RefCheck {
        val t = raw.trim()
        if (t.isEmpty()) return RefCheck.Empty
        return if (REF.matches(t) && t.count { it.isLetterOrDigit() } >= 3) RefCheck.Ok else RefCheck.Bad
    }

    /** "300" for 300.0, "299.5" otherwise: the amount as the server expects it in the multipart field. */
    fun amountField(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else "%.2f".format(java.util.Locale.US, v).trimEnd('0').trimEnd('.')

    /** Prefill of the amount field: the whole remaining payable amount. */
    fun prefill(payable: Double): String = if (payable > 0.005) amountField(payable) else ""

    // ---- age / SLA (local times come from the *_local fields: "2026-12-07T10:30:00+01:00")
    fun minutesSince(isoLocal: String?, nowMs: Long): Long? = try {
        isoLocal?.let { ((nowMs - OffsetDateTime.parse(it).toInstant().toEpochMilli()) / 60_000L).coerceAtLeast(0) }
    } catch (_: Exception) { null }

    fun minutesUntil(isoLocal: String?, nowMs: Long): Long? = try {
        isoLocal?.let { ((OffsetDateTime.parse(it).toInstant().toEpochMilli() - nowMs) / 60_000L) }
    } catch (_: Exception) { null }

    /** true when a pending payment waits longer than the review SLA (the screen then says "taking longer than usual"). */
    fun slaBreached(ageMinutes: Long?, slaHours: Int): Boolean = ageMinutes != null && ageMinutes > slaHours * 60L
}

// ---------------------------------------------------------------- typed errors of submit / respond
sealed class PayError {
    object Offline : PayError()
    object Network : PayError()
    object Server : PayError()
    data class RateLimited(val retryAfterSec: Int?) : PayError()
    object DuplicateReference : PayError()
    object DuplicateProof : PayError()
    object TooManyPending : PayError()
    object AlreadySettled : PayError()
    object NotNeedsInfo : PayError()
    object NotFound : PayError()
    data class AmountTooHigh(val message: String?) : PayError()
    object BadAmount : PayError()
    object BadReference : PayError()
    object ReferenceRequired : PayError()
    object ProofRequired : PayError()
    object MessageRequired : PayError()
    data class BadFile(val message: String?) : PayError()
    object StorageDown : PayError()
    data class Other(val message: String?) : PayError()

    /** The request may have reached the server (or never left): retrying with the SAME idempotency key is safe and intended. */
    val transient: Boolean get() = this is Offline || this is Network || this is Server || this is RateLimited
}

object PayErrors {
    fun of(e: DriverApiError): PayError = when (e) {
        DriverApiError.Offline -> PayError.Offline
        DriverApiError.Network -> PayError.Network
        is DriverApiError.CommissionOverdue -> PayError.Other(null)
        is DriverApiError.Http -> when {
            e.status == 429 || e.code == "RATE_LIMITED" -> PayError.RateLimited(e.retryAfterSec)
            e.status == 503 || e.code == "STORAGE_NOT_CONFIGURED" -> PayError.StorageDown
            e.status >= 500 -> PayError.Server
            e.status == 404 -> PayError.NotFound
            else -> when (e.reason) {
                "duplicate_reference" -> PayError.DuplicateReference
                "duplicate_proof" -> PayError.DuplicateProof
                "too_many_pending" -> PayError.TooManyPending
                "already_settled" -> PayError.AlreadySettled
                "not_needs_info" -> PayError.NotNeedsInfo
                "amount_too_high" -> PayError.AmountTooHigh(e.message)
                "bad_amount" -> PayError.BadAmount
                "bad_reference" -> PayError.BadReference
                "reference_required" -> PayError.ReferenceRequired
                "proof_required" -> PayError.ProofRequired
                "message_required" -> PayError.MessageRequired
                "UPLOAD_REQUIRED" -> PayError.ProofRequired
                null -> if (e.status == 400 || e.code == "VALIDATION_ERROR") PayError.BadFile(e.message) else PayError.Other(e.message)
                else -> PayError.Other(e.message)
            }
        }
    }
}

// ---------------------------------------------------------------- local draft + idempotency key (one key per attempt, reused on retry)
/** What the driver typed. key = "pay:<settlementId>" or "respond:<paymentId>". The proof is a COPY inside the app's files dir so it survives a restart. */
@Serializable
data class FormDraft(
    val key: String,
    val method: String = "", val amountText: String = "", val reference: String = "", val message: String = "",
    val proofPath: String? = null, val proofName: String? = null, val proofMime: String? = null,
    val attemptKey: String? = null, val attemptFingerprint: String? = null,
) {
    val fingerprint: String get() = listOf(key, method, amountText.trim(), reference.trim(), message.trim(), proofPath ?: "").joinToString("|")
    val isEmpty: Boolean get() = amountText.isBlank() && reference.isBlank() && message.isBlank() && proofPath == null

    /** Same content as the last attempt -> same key (a retry never double-submits); edited content -> a fresh key. */
    fun withAttemptKey(newKey: () -> String = { java.util.UUID.randomUUID().toString() }): FormDraft =
        if (attemptKey != null && attemptFingerprint == fingerprint) this else copy(attemptKey = newKey(), attemptFingerprint = fingerprint)
}

interface DraftStorage { fun get(k: String): String?; fun put(k: String, v: String); fun remove(k: String) }

class PrefsDraftStorage(private val prefs: android.content.SharedPreferences?) : DraftStorage {
    override fun get(k: String) = try { prefs?.getString(k, null) } catch (_: Exception) { null }
    override fun put(k: String, v: String) { try { prefs?.edit()?.putString(k, v)?.apply() } catch (_: Exception) { } }
    override fun remove(k: String) { try { prefs?.edit()?.remove(k)?.apply() } catch (_: Exception) { } }
}

class FormDraftStore(private val storage: DraftStorage) {
    private val json = Json { ignoreUnknownKeys = true }
    fun load(key: String): FormDraft? = try { storage.get(PREFIX + key)?.let { json.decodeFromString(FormDraft.serializer(), it) } } catch (_: Exception) { null }
    fun save(d: FormDraft) { try { if (d.isEmpty) clear(d.key) else storage.put(PREFIX + d.key, json.encodeToString(FormDraft.serializer(), d)) } catch (_: Exception) { } }
    fun clear(key: String) = storage.remove(PREFIX + key)
    private companion object { const val PREFIX = "draft:" }
}

/** Map of reject codes the server may send (contract 4.3 + info_timeout for an expired question). */
object RejectCodes {
    val known = setOf("proof_unreadable", "amount_mismatch", "reference_not_found", "wrong_recipient", "duplicate_proof", "suspected_fraud", "other", "info_timeout")
}

// ---------------------------------------------------------------- status timeline (submitted -> under review -> approved | rejected | needs_info)
/** kind: submitted | review | info_requested | info_provided | approved | rejected | expired | unknown. [current] = the step the payment is at now. */
data class TimelineEntry(val kind: String, val message: String?, val whenLocal: String?, val current: Boolean = false)

object PaymentTimeline {
    private val KNOWN = setOf("submitted", "info_requested", "info_provided", "approved", "rejected", "expired")

    fun build(p: CommissionPayment): List<TimelineEntry> {
        val st = p.payStatus
        val out = mutableListOf<TimelineEntry>()
        if (p.thread.isNotEmpty()) p.thread.forEach { out += TimelineEntry(if (it.kind in KNOWN) it.kind else "unknown", it.message?.takeIf { m -> m.isNotBlank() }, it.createdAtLocal) }
        else {
            out += TimelineEntry("submitted", null, p.createdAtLocal)
            if (st == PayStatus.NEEDS_INFO) out += TimelineEntry("info_requested", p.infoQuestion, p.infoRequestedAtLocal)
        }
        // An older server may omit the closing event: the status still has to show up in the timeline.
        if (st == PayStatus.APPROVED && out.none { it.kind == "approved" }) out += TimelineEntry("approved", null, p.reviewedAtLocal)
        if (st == PayStatus.REJECTED && out.none { it.kind == "rejected" || it.kind == "expired" }) out += TimelineEntry("rejected", p.rejectionReason, p.reviewedAtLocal)
        if (st == PayStatus.PENDING) out += TimelineEntry("review", null, null)
        if (st == PayStatus.UNKNOWN) out += TimelineEntry("unknown", null, null)
        if (out.isNotEmpty()) out[out.lastIndex] = out.last().copy(current = true)
        return out
    }
}
