package dz.kherja.app.data.repository

import dz.kherja.app.data.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A proof file already copied (and, for images, downscaled) into the app's private files dir. */
data class ProofFile(val path: String, val mime: String, val name: String)

interface CommissionPort {
    fun isOnline(): Boolean
    suspend fun submit(settlementId: String, idemKey: String, method: String, amount: Double, reference: String, proof: ProofFile?): DResult<CommissionPayment>
    suspend fun respond(paymentId: String, idemKey: String, message: String, proof: ProofFile?): DResult<CommissionPayment>
}

sealed class SubmitState {
    object Idle : SubmitState()
    object Uploading : SubmitState()
    data class Success(val payment: CommissionPayment) : SubmitState()
    data class Failed(val error: PayError) : SubmitState()
}

/**
 * Submit / respond state machine. Rules:
 *  - nothing is sent while offline (the form stays a local DRAFT; success is never faked);
 *  - the idempotency key is created once per attempt, SAVED with the draft BEFORE the request, and re-sent while the form is unchanged,
 *    so a retry after a lost reply (or a killed app) returns the same payment instead of a second one;
 *  - a second tap while uploading is ignored.
 */
class CommissionPayEngine(
    private val port: CommissionPort,
    private val store: FormDraftStore,
    private val newKey: () -> String = { java.util.UUID.randomUUID().toString() },
) {
    private val _state = MutableStateFlow<SubmitState>(SubmitState.Idle)
    val state: StateFlow<SubmitState> = _state.asStateFlow()
    fun reset() { if (_state.value !is SubmitState.Uploading) _state.value = SubmitState.Idle }

    private fun fail(e: PayError): SubmitState { _state.value = SubmitState.Failed(e); return _state.value }

    private fun proofOf(d: FormDraft) = d.proofPath?.let { ProofFile(it, d.proofMime ?: "image/jpeg", d.proofName ?: "proof") }

    suspend fun submit(settlementId: String, draft: FormDraft, payable: Double): SubmitState {
        if (_state.value is SubmitState.Uploading) return _state.value
        val amount = when (val a = CommissionPay.checkAmount(draft.amountText, payable)) {
            is AmountCheck.Ok -> a.value
            is AmountCheck.TooHigh -> return fail(PayError.AmountTooHigh(null))
            else -> return fail(PayError.BadAmount)
        }
        when (CommissionPay.checkReference(draft.reference)) { RefCheck.Ok -> Unit; RefCheck.Empty -> return fail(PayError.ReferenceRequired); RefCheck.Bad -> return fail(PayError.BadReference) }
        if (draft.method.isBlank()) return fail(PayError.Other(null))
        if (draft.proofPath == null) return fail(PayError.ProofRequired)
        store.save(draft)
        if (!port.isOnline()) return fail(PayError.Offline)
        val d = draft.withAttemptKey(newKey).also { store.save(it) }
        _state.value = SubmitState.Uploading
        return when (val r = port.submit(settlementId, d.attemptKey!!, d.method, amount, d.reference, proofOf(d))) {
            is DResult.Ok -> { store.clear(d.key); _state.value = SubmitState.Success(r.value); _state.value }
            is DResult.Err -> fail(PayErrors.of(r.error))
        }
    }

    suspend fun respond(paymentId: String, draft: FormDraft): SubmitState {
        if (_state.value is SubmitState.Uploading) return _state.value
        if (draft.message.isBlank() && draft.proofPath == null) return fail(PayError.MessageRequired)
        store.save(draft)
        if (!port.isOnline()) return fail(PayError.Offline)
        val d = draft.withAttemptKey(newKey).also { store.save(it) }
        _state.value = SubmitState.Uploading
        return when (val r = port.respond(paymentId, d.attemptKey!!, d.message.take(500), proofOf(d))) {
            is DResult.Ok -> { store.clear(d.key); _state.value = SubmitState.Success(r.value); _state.value }
            is DResult.Err -> fail(PayErrors.of(r.error))
        }
    }
}

sealed class ProofResult {
    data class Ok(val file: ProofFile) : ProofResult()
    object WrongType : ProofResult()
    object TooLarge : ProofResult()
    object Unreadable : ProofResult()
}

/** Copies a picked / photographed file into app storage; images are downscaled (long side 2048 px) and re-encoded as JPEG so a 12 MP photo does not take minutes on a weak connection. PDFs are copied as they are. */
object ProofPrep {
    private const val MAX_SIDE = 2048

    fun fromUri(context: android.content.Context, uri: android.net.Uri): ProofResult = try {
        val cr = context.contentResolver
        val mime = (cr.getType(uri) ?: "").lowercase().let { if (it == "image/jpg") "image/jpeg" else it }
        val dir = java.io.File(context.filesDir, "commission_proofs").apply { mkdirs() }
        val id = java.util.UUID.randomUUID().toString().take(8)
        when {
            mime == "application/pdf" -> {
                val out = java.io.File(dir, "proof_$id.pdf")
                val n = cr.openInputStream(uri)?.use { i -> out.outputStream().use { o -> i.copyTo(o) } } ?: -1L
                when { n < 0 -> ProofResult.Unreadable; n > CommissionPay.MAX_PROOF_BYTES -> { out.delete(); ProofResult.TooLarge }; else -> ProofResult.Ok(ProofFile(out.path, mime, "proof.pdf")) }
            }
            mime.startsWith("image/") && mime in CommissionPay.PROOF_MIMES -> {
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0) ProofResult.Unreadable else {
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
                    val bmp = cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
                    if (bmp == null) ProofResult.Unreadable else {
                        val rot = cr.openInputStream(uri)?.use { s ->
                            when (android.media.ExifInterface(s).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
                        } ?: 0f
                        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(bmp.width, bmp.height))
                        val m = android.graphics.Matrix().apply { postScale(scale, scale); postRotate(rot) }
                        val fixed = android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                        val out = java.io.File(dir, "proof_$id.jpg")
                        var q = 85
                        do { out.outputStream().use { fixed.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, it) }; q -= 10 } while (out.length() > CommissionPay.MAX_PROOF_BYTES && q > 30)
                        if (out.length() > CommissionPay.MAX_PROOF_BYTES) { out.delete(); ProofResult.TooLarge } else ProofResult.Ok(ProofFile(out.path, "image/jpeg", "proof.jpg"))
                    }
                }
            }
            else -> ProofResult.WrongType
        }
    } catch (_: Exception) { ProofResult.Unreadable }

    fun delete(path: String?) { try { path?.let { java.io.File(it).delete() } } catch (_: Exception) { } }
}
