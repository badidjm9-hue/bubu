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

    /// The open settlement a payment should be applied to (oldest overdue first, then oldest due). Only settlements with
    /// something payable NOW: an outstanding balance fully reserved by payments under review is not payable again.
    var payableSettlement: CommissionSettlement? {
        let open = settlements.filter { $0.isOpen && $0.outstandingDZD > 0.5 && $0.payableNowDZD > 0 }
        return open.sorted { a, b in
            let ao = a.status == "overdue", bo = b.status == "overdue"
            if ao != bo { return ao }
            return (a.dueDate ?? "") < (b.dueDate ?? "")
        }.first
    }

    /// The latest payment the admin rejected (with reason), if it has not been superseded.
    var latestRejected: CommissionPayment? {
        guard let last = payments.first else { return nil }
        return last.statusKind == .rejected ? last : nil
    }

    /// Payments still waiting (pending / needs_info / unknown): they reserve their amount.
    var latestPending: CommissionPayment? { payments.first(where: { $0.statusKind.reservesAmount }) }
    var latestApproved: CommissionPayment? { payments.first(where: { $0.statusKind == .approved }) }
    /// Staff asked the driver a question: ACTION REQUIRED, shown first.
    var needsInfoPayment: CommissionPayment? { payments.first(where: { $0.isActionRequired }) }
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
