import Foundation

/// Weekly commission (D54-D61): summary, settlements, payments, and proof submission.
/// Real endpoints only (`/drivers/commission/...`); nothing is invented client-side.
@MainActor
final class DriverCommissionViewModel: ObservableObject {
    @Published var summary: DriverCommissionSummary?
    @Published var settlements: [CommissionSettlement] = []
    @Published var payments: [CommissionPayment] = []
    @Published var isLoading = false
    @Published var loadFailed = false
    @Published var isSubmitting = false
    @Published var submitError: String?
    /// Set after a successful submit so the UI can show the "pending review" screen.
    @Published var submitted: CommissionPayment?

    func load() async {
        guard NetworkMonitor.shared.isOnline else { loadFailed = summary == nil; return }
        isLoading = true
        defer { isLoading = false }
        loadFailed = false
        async let s = try? APIClient.shared.driverCommission()
        async let l = try? APIClient.shared.commissionSettlements()
        async let p = try? APIClient.shared.commissionPayments()
        let (summaryResult, settlementsResult, paymentsResult) = await (s, l, p)
        if let summaryResult { summary = summaryResult } else if summary == nil { loadFailed = true }
        if let settlementsResult { settlements = settlementsResult }
        if let paymentsResult { payments = paymentsResult }
    }

    /// The open settlement a payment should be applied to (oldest overdue first, then oldest due).
    var payableSettlement: CommissionSettlement? {
        let open = settlements.filter { $0.isOpen && $0.outstandingDZD > 0.5 }
        return open.sorted { a, b in
            let ao = a.status == "overdue", bo = b.status == "overdue"
            if ao != bo { return ao }
            return (a.dueDate ?? "") < (b.dueDate ?? "")
        }.first
    }

    /// The latest payment the admin rejected (with reason), if it has not been superseded.
    var latestRejected: CommissionPayment? {
        guard let last = payments.first else { return nil }
        return last.status == "rejected" ? last : nil
    }

    var latestPending: CommissionPayment? { payments.first(where: { $0.status == "pending" }) }
    var latestApproved: CommissionPayment? { payments.first(where: { $0.status == "approved" }) }

    func submit(settlement: CommissionSettlement, method: String, amountDZD: Int, reference: String,
                proof: Data?, proofFileName: String, proofContentType: String) async -> Bool {
        submitError = nil
        isSubmitting = true
        defer { isSubmitting = false }
        do {
            let payment = try await APIClient.shared.submitCommissionPayment(
                settlementId: settlement.id, method: method, amountDZD: amountDZD,
                reference: reference.trimmingCharacters(in: .whitespaces).isEmpty ? nil : reference,
                proof: proof, proofFileName: proofFileName, proofContentType: proofContentType,
                idempotencyKey: UUID().uuidString)
            submitted = payment
            await load()
            return true
        } catch let error as APIError {
            if case .api(_, let message, _, _) = error { submitError = message } else { submitError = L("driver.commission.submit_failed") }
            return false
        } catch {
            submitError = L("driver.commission.submit_failed")
            return false
        }
    }
}

/// Driver history (D69-D71): `GET /drivers/history?kind=`.
@MainActor
final class DriverHistoryViewModel: ObservableObject {
    @Published var items: [DriverHistoryItem] = []
    @Published var isLoading = false
    @Published var failed = false

    func load(kind: String) async {
        guard NetworkMonitor.shared.isOnline else { failed = items.isEmpty; return }
        isLoading = true
        defer { isLoading = false }
        do {
            items = try await APIClient.shared.driverHistory(kind: kind)
            failed = false
        } catch {
            failed = items.isEmpty
        }
    }
}
