import Foundation

/// A proof file ready to upload (already sniffed / converted / size-checked by the picker).
struct CommissionProofFile: Equatable {
    var data: Data
    var mime: String
    var fileName: String
}

enum CommissionSubmitResult: Equatable {
    case idle
    /// The SERVER accepted the payment (201). Only this case may say "sent".
    case submitted(CommissionPayment)
    /// Offline: only a local draft exists. Nothing was sent.
    case draftSaved
}

/// Pay flow (instructions -> amount -> reference + proof), needs_info reply, payment detail and receipt.
/// All rules live in the pure files (CommissionPaymentLogic / CommissionDraftStore); this class only wires them to the API.
@MainActor
final class CommissionPaymentViewModel: ObservableObject {
    @Published var instructions: CommissionPaymentInstructions?
    @Published var isLoading = false
    @Published var loadFailed = false
    @Published var isSubmitting = false
    @Published var failure: CommissionFailure?
    @Published var result: CommissionSubmitResult = .idle
    @Published var detail: CommissionPaymentDetail?
    @Published var receipt: CommissionReceipt?
    @Published var replySent = false

    private var submitAttempt = CommissionAttempt()
    private var respondAttempt = CommissionAttempt()
    private let drafts: CommissionDraftStore

    init(drafts: CommissionDraftStore = CommissionDraftStore.standard()) {
        self.drafts = drafts
    }

    // MARK: Error mapping (APIError -> pure CommissionFailure)

    static func failure(from error: Error) -> CommissionFailure {
        guard let api = error as? APIError else { return CommissionFailure.map(status: 0, code: nil, reason: nil) }
        switch api {
        case .offline: return CommissionFailure.map(status: 0, code: nil, reason: nil)
        case .unauthorized: return CommissionFailure.map(status: 401, code: nil, reason: nil)
        case .server(let status): return CommissionFailure.map(status: status, code: nil, reason: nil)
        case .rateLimited(let message, let retry):
            return CommissionFailure.map(status: 429, code: "RATE_LIMITED", reason: nil, message: message, retryAfterSec: retry)
        case .api(let code, let message, let status, let details):
            var reason: String?
            if case .string(let r)? = details?["reason"] { reason = r }
            var retry: Int?
            if case .int(let n)? = details?["retry_after_sec"] { retry = n }
            return CommissionFailure.map(status: status, code: code, reason: reason, message: message, retryAfterSec: retry)
        case .decoding, .unknown, .otpExpired:
            // A 2xx we could not read: the payment may exist. Keep the attempt key so a retry returns the SAME payment.
            return CommissionFailure(kind: .generic)
        }
    }

    // MARK: Instructions

    func loadInstructions(settlementId: String) async {
        guard NetworkMonitor.shared.isOnline else { loadFailed = instructions == nil; return }
        isLoading = true
        defer { isLoading = false }
        do {
            instructions = try await APIClient.shared.commissionPaymentInstructions(settlementId: settlementId)
            loadFailed = false
        } catch {
            loadFailed = instructions == nil
        }
    }

    // MARK: Draft (offline)

    func restoreDraft(settlementId: String) -> (draft: CommissionDraft, proof: CommissionProofFile?)? {
        guard let saved = drafts.load(settlementId: settlementId) else { return nil }
        var file: CommissionProofFile?
        if let data = saved.proof, let mime = saved.draft.proofMime {
            file = CommissionProofFile(data: data, mime: mime, fileName: CommissionProof.fileName(mime: mime))
        }
        return (saved.draft, file)
    }

    func saveDraft(settlementId: String, method: String, amountText: String, reference: String, proof: CommissionProofFile?) {
        let draft = CommissionDraft(settlementId: settlementId, method: method, amountText: amountText, reference: reference,
                                    proofFileName: nil, proofMime: proof?.mime, savedAt: Date().timeIntervalSince1970)
        drafts.save(draft, proof: proof?.data)
    }

    func discardDraft(settlementId: String) { drafts.clear(settlementId: settlementId) }

    // MARK: Submit

    /// Validates, then either saves a local draft (offline) or submits. NEVER reports success unless the server returned 201.
    func submit(settlementId: String, form: CommissionFormInput, proof: CommissionProofFile?) async {
        let check = CommissionFormCheck.evaluate(form)
        guard check.isValid, let amount = check.amountDZD, let reference = check.cleanReference else { return }
        failure = nil
        guard NetworkMonitor.shared.isOnline else {
            saveDraft(settlementId: settlementId, method: form.method, amountText: form.amountText,
                      reference: form.reference, proof: proof)
            result = .draftSaved
            return
        }
        isSubmitting = true
        defer { isSubmitting = false }
        let fingerprint = CommissionAttempt.fingerprint(settlementId: settlementId, method: form.method, amountDZD: amount,
                                                        reference: reference, proof: proof?.data)
        let key = submitAttempt.key(for: fingerprint)
        do {
            let payment = try await APIClient.shared.submitCommissionPayment(
                settlementId: settlementId, method: form.method, amountDZD: amount, reference: reference,
                proof: proof?.data, proofFileName: proof?.fileName ?? "proof.jpg",
                proofContentType: proof?.mime ?? "image/jpeg", idempotencyKey: key)
            submitAttempt.settle(nil)
            drafts.clear(settlementId: settlementId)
            result = .submitted(payment)
        } catch {
            let f = Self.failure(from: error)
            submitAttempt.settle(f)
            failure = f
            // The connection dropped mid-send: keep what the driver typed (still NOT sent, not confirmed).
            if f.kind == .offline {
                saveDraft(settlementId: settlementId, method: form.method, amountText: form.amountText,
                          reference: form.reference, proof: proof)
            }
        }
    }

    // MARK: Payment detail / reply / receipt

    func loadDetail(id: String) async {
        guard NetworkMonitor.shared.isOnline else { loadFailed = detail == nil; return }
        isLoading = true
        defer { isLoading = false }
        do {
            detail = try await APIClient.shared.commissionPaymentDetail(id: id)
            loadFailed = false
        } catch {
            loadFailed = detail == nil
        }
    }

    /// Answers a needs_info question (same payment id). Offline = refused with a message; nothing is faked.
    func respond(paymentId: String, message: String, proof: CommissionProofFile?) async -> Bool {
        let trimmed = message.trimmingCharacters(in: .whitespacesAndNewlines)
        guard CommissionRespondCheck.evaluate(message: trimmed, hasProof: proof != nil) == .ok else { return false }
        failure = nil
        guard NetworkMonitor.shared.isOnline else { failure = CommissionFailure(kind: .offline); return false }
        isSubmitting = true
        defer { isSubmitting = false }
        let fingerprint = "respond|\(paymentId)|\(trimmed)|\(proof?.data.count ?? 0)"
        let key = respondAttempt.key(for: fingerprint)
        do {
            _ = try await APIClient.shared.respondToCommissionPayment(
                id: paymentId, message: trimmed, proof: proof?.data, proofFileName: proof?.fileName ?? "proof.jpg",
                proofContentType: proof?.mime ?? "image/jpeg", idempotencyKey: key)
            respondAttempt.settle(nil)
            replySent = true
            await loadDetail(id: paymentId)
            return true
        } catch {
            let f = Self.failure(from: error)
            respondAttempt.settle(f)
            failure = f
            return false
        }
    }

    func loadReceipt(paymentId: String) async {
        guard NetworkMonitor.shared.isOnline else { loadFailed = receipt == nil; return }
        isLoading = true
        defer { isLoading = false }
        failure = nil
        do {
            receipt = try await APIClient.shared.commissionPaymentReceipt(id: paymentId)
            loadFailed = false
        } catch {
            failure = Self.failure(from: error)
            loadFailed = receipt == nil
        }
    }
}
