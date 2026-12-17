import Foundation
import UIKit

/// State of one server read. The last good value is kept while a refresh runs or fails.
enum WalletLoad: Equatable {
    case loading, loaded, failed, offline
}

/// Driver wallet (design/WALLET_V3.md): balance, ledger, packages, top-up instructions, top-up form and history.
/// Everything shown is what the server returned; a failure keeps the last good value and says why.
@MainActor
final class WalletViewModel: ObservableObject {
    @Published var summary: WalletSummary?
    @Published var summaryLoad: WalletLoad = .loading
    @Published var ledger: [WalletLedgerLine] = []
    @Published var ledgerLoad: WalletLoad = .loading
    @Published var nextCursor: String?
    @Published var packages = WalletPackages()
    @Published var packagesLoaded = false
    @Published var instructions = WalletInstructions()
    @Published var instructionsLoaded = false
    @Published var formLoad: WalletLoad = .loading
    @Published var topups: [WalletTopup] = []
    @Published var topupsLoad: WalletLoad = .loading

    // Top-up form
    @Published var packageId: String?
    @Published var custom = ""
    @Published var method: String?
    @Published var reference = ""
    @Published var proofData: Data?
    @Published var proofPreview: UIImage?
    @Published var proofBusy = false
    @Published var submitting = false
    @Published var errorText: String?
    @Published var showErrors = false
    @Published var sent: WalletTopup?

    private var attempt = CommissionAttempt()

    // MARK: Loading

    private func failure(_ error: Error) -> WalletLoad {
        if let api = error as? APIError, case .offline = api { return .offline }
        return .failed
    }

    func loadSummary() async {
        if summary == nil { summaryLoad = .loading }
        do {
            summary = try await APIClient.shared.walletSummary()
            summaryLoad = .loaded
        } catch {
            summaryLoad = failure(error)
        }
    }

    func loadLedger() async {
        if ledger.isEmpty { ledgerLoad = .loading }
        do {
            let page = try await APIClient.shared.walletLedger(cursor: nil)
            ledger = page.lines
            nextCursor = page.nextCursor
            ledgerLoad = .loaded
        } catch {
            ledgerLoad = failure(error)
        }
    }

    func loadMore() async {
        guard let cursor = nextCursor else { return }
        if let page = try? await APIClient.shared.walletLedger(cursor: cursor) {
            ledger += page.lines
            nextCursor = page.nextCursor
        }
    }

    func loadTopups() async {
        if topups.isEmpty { topupsLoad = .loading }
        do {
            topups = try await APIClient.shared.walletTopups().topups
            topupsLoad = .loaded
        } catch {
            topupsLoad = failure(error)
        }
    }

    func loadAll() async {
        async let a: Void = loadSummary()
        async let b: Void = loadLedger()
        async let c: Void = loadTopups()
        _ = await (a, b, c)
    }

    func loadTopupForm() async {
        if !packagesLoaded || !instructionsLoaded { formLoad = .loading }
        var offline = false
        var failed = false
        do {
            packages = try await APIClient.shared.walletPackages()
            packagesLoaded = true
        } catch {
            if failure(error) == .offline { offline = true } else { failed = true }
        }
        do {
            instructions = try await APIClient.shared.walletInstructions()
            instructionsLoaded = true
        } catch {
            if failure(error) == .offline { offline = true } else { failed = true }
        }
        // Packages are suggestions: the form still works with a custom amount. Without the payment details it cannot.
        if instructionsLoaded {
            formLoad = .loaded
        } else if offline {
            formLoad = .offline
        } else if failed {
            formLoad = .failed
        }
        await loadSummary()
    }

    // MARK: Form

    var selectedPackage: WalletPackage? { packages.packages.first { $0.id == packageId } }

    var amount: Int? {
        WalletTopupRules.amount(package: selectedPackage, custom: custom,
                                min: packages.minCustomDZD, max: packages.maxCustomDZD)
    }

    var customError: Bool {
        !custom.isEmpty && WalletTopupRules.customAmount(custom, min: packages.minCustomDZD, max: packages.maxCustomDZD) == nil
    }

    var canSubmit: Bool {
        WalletTopupRules.canSubmit(amount: amount, method: method, hasProof: proofData != nil, reference: reference)
    }

    func resetForm() {
        packageId = nil
        custom = ""
        method = nil
        reference = ""
        proofData = nil
        proofPreview = nil
        proofBusy = false
        submitting = false
        errorText = nil
        showErrors = false
        sent = nil
        attempt = CommissionAttempt()
    }

    func pickPackage(_ id: String?) {
        packageId = id
        if id != nil { custom = "" }
        errorText = nil
    }

    func setCustom(_ text: String) {
        custom = String(CommissionValidation.normalizeDigits(text).filter { $0 >= "0" && $0 <= "9" }.prefix(7))
        packageId = nil
        errorText = nil
    }

    func setMethod(_ m: String) {
        method = m
        errorText = nil
    }

    func setReference(_ text: String) {
        reference = String(text.prefix(40))
        errorText = nil
    }

    func clearProof() {
        proofData = nil
        proofPreview = nil
        errorText = nil
    }

    /// Camera / gallery picture: scaled to about 1600 px on the long edge and re-encoded as JPEG off the main thread.
    func setProof(image: UIImage) async {
        proofBusy = true
        errorText = nil
        let data = await Task.detached(priority: .userInitiated) { DriverPhoto.jpeg(from: image) }.value
        proofBusy = false
        guard let data = data else {
            errorText = L("driver.commission.err.bad_proof_file")
            return
        }
        if data.count > CommissionProof.maxBytes {
            errorText = L("driver.commission.err.proof_too_large")
            return
        }
        proofData = data
        proofPreview = UIImage(data: data)
    }

    // MARK: Submit (POST /drivers/wallet/topups)

    func submit() async {
        guard !submitting else { return }
        guard canSubmit, let amount = amount, let method = method, let proof = proofData else {
            showErrors = true
            return
        }
        guard case .ok(let cleanReference) = CommissionValidation.reference(reference) else {
            showErrors = true
            return
        }
        let package = selectedPackage
        let fingerprint = CommissionAttempt.fingerprint(settlementId: "wallet", method: method, amountDZD: amount,
                                                        reference: cleanReference, proof: proof)
        let key = attempt.key(for: fingerprint)
        submitting = true
        errorText = nil
        showErrors = false
        do {
            let created = try await APIClient.shared.submitWalletTopup(
                method: method, amountDZD: amount, packageId: package?.id, reference: cleanReference,
                proof: proof, idempotencyKey: key)
            attempt.settle(nil)
            sent = created
            submitting = false
            async let s: Void = loadSummary()
            async let t: Void = loadTopups()
            _ = await (s, t)
        } catch {
            submitting = false
            errorText = L(handle(error))
        }
    }

    /// Maps the error to a localized message key and settles the idempotency attempt:
    /// transport / 429 / 5xx keep the key (a retry cannot double-submit), a definitive 4xx starts a new attempt.
    private func handle(_ error: Error) -> String {
        var status = 0
        var code: String?
        var reason: String?
        if let api = error as? APIError {
            switch api {
            case .offline: status = 0
            case .unauthorized: status = 401
            case .rateLimited: status = 429; code = "RATE_LIMITED"
            case .server(let s): status = s
            case .api(let c, _, let s, let details):
                status = s
                code = c
                if case .string(let r)? = details?["reason"] { reason = r }
            default: status = 500
            }
        } else {
            status = 0
        }
        let definitive = status >= 400 && status < 500 && status != 429 && status != 401
        attempt.settle(CommissionFailure(kind: definitive ? .badAmount : .generic))
        return WalletTopupFailure.messageKey(status: status, code: code, reason: reason)
    }
}
