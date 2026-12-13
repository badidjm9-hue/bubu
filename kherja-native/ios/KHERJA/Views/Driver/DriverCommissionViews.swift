import SwiftUI

// D54 Commission dashboard · D58 pending · D59 confirmed/rejected · D60 overdue (blocked) · D61 settlement history (+ detail).
// The pay flow, payment status / reply and receipt screens are in DriverCommissionPaymentViews.swift (V2, manual
// Flexy / BaridiMob + proof; contract design/COMMISSION_PAYMENTS_V2.md). Real endpoints only; nothing is invented:
// amounts, rate, due dates and methods come from the server. NOT VERIFIED (needs macOS).

func settlementTitle(_ s: CommissionSettlement) -> String {
    let a = BubuServerDate.short(s.weekStart), b = BubuServerDate.short(s.weekEnd)
    return b.isEmpty ? a : "\(a) \u{2013} \(b)"
}

func settlementStatus(_ status: String) -> (String, BubuStatus) {
    switch status {
    case "paid": return (L("driver.commission.status.paid"), .success)
    case "waived": return (L("driver.commission.status.waived"), .neutral)
    case "overdue": return (L("driver.commission.status.overdue"), .danger)
    case "partially_paid": return (L("driver.commission.status.partial"), .warning)
    default: return (L("driver.commission.status.due"), .warning)
    }
}

func bubuStatus(_ tone: CommissionTone) -> BubuStatus {
    switch tone {
    case .success: return .success
    case .warning: return .warning
    case .danger: return .danger
    case .info: return .info
    case .neutral: return .neutral
    }
}

/// Unknown server statuses read as a neutral "In progress" badge, never as paid or rejected.
func paymentStatus(_ status: String) -> (String, BubuStatus) {
    let kind = CommissionStatus(raw: status)
    return (L(kind.labelKey), bubuStatus(kind.tone))
}

enum CommissionRoute: Hashable { case pay(String?), history, settlement(String), payment(String) }

// MARK: - D54 / D60 dashboard

struct DriverCommissionDashboardView: View {
    @StateObject private var cvm = DriverCommissionViewModel()
    @EnvironmentObject private var driverVM: DriverViewModel
    @State private var route: CommissionRoute?
    /// Deep link / notification target (opened once the screen appears).
    var initialRoute: CommissionRoute? = nil

    var body: some View {
        Group {
            if let summary = cvm.summary, summary.state == .overdueBlocked {
                DriverCommissionOverdueContent(summary: summary, actionPayment: cvm.needsInfoPayment,
                                               onPay: { route = .pay(nil) }, onHistory: { route = .history },
                                               onOpenPayment: { if let id = cvm.needsInfoPayment?.id { route = .payment(id) } })
            } else {
                BubuScreen(title: L("driver.commission.title"),
                           trailingLabel: nil) {
                    OfflineBanner()
                    if cvm.isLoading && cvm.summary == nil {
                        SkeletonList(count: 3)
                    } else if cvm.loadFailed && cvm.summary == nil {
                        ErrorState(title: L("error.generic"), message: L("driver.commission.load_failed"),
                                   retryTitle: L("common.retry")) { Task { await cvm.load() } }
                    } else if let summary = cvm.summary {
                        content(summary)
                    }
                }
                .bubuFooter {
                    if let settlement = cvm.payableSettlement {
                        BubuButton(String(format: L("driver.commission.pay_amount"), formatDZD(settlement.payableNowDZD)),
                                   leadingIcon: "payments") { route = .pay(settlement.id) }
                    }
                }
            }
        }
        .refreshable { await cvm.load() }
        .task {
            if route == nil, let initialRoute { route = initialRoute }
            await cvm.load()
        }
        .onChange(of: route) { _, new in if new == nil { Task { await cvm.load() } } }   // refresh after a pushed screen closes
        .onChange(of: cvm.summary?.blocked) { _, _ in Task { await driverVM.refreshCommission() } }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .pay(let settlementId): DriverCommissionPayView(settlementId: settlementId)
            case .history: DriverSettlementHistoryView()
            case .settlement(let id): DriverSettlementDetailView(settlementId: id)
            case .payment(let id): CommissionPaymentDetailView(paymentId: id)
            }
        }
    }

    @ViewBuilder private func content(_ summary: DriverCommissionSummary) -> some View {
        if let action = cvm.needsInfoPayment {
            CommissionActionRequiredCard(payment: action) { route = .payment(action.id) }
        }
        // Violet board "Chauffeur · Commission": violet glass card — due date, amount to pay, rate caption.
        BubuBlueCard {
            VStack(alignment: .leading, spacing: 2) {
                Text(summary.nextDueDate.flatMap { $0.isEmpty ? nil : String(format: L("driver.commission.due_on"), BubuServerDate.short($0)) }
                     ?? L("driver.commission.outstanding"))
                    .bubuText(.bodySm, color: BubuOnVioletSoft)
                BubuCountUpText(text: formatDZD(summary.outstandingDZD), style: .displayLg, color: .white)
                    .lineLimit(1).minimumScaleFactor(0.6)
                Text(String(format: L("driver.earnings.commission_rate"), Int((summary.rate * 100).rounded())))
                    .bubuText(.caption, color: BubuOnVioletSoft)
            }
            Rectangle().fill(Color.white.opacity(0.2)).frame(height: 1)
            HStack(alignment: .top) {
                BubuBlueKpi(label: L("driver.commission.total_due"), value: formatDZD(summary.totalDueDZD))
                BubuBlueKpi(label: L("driver.commission.total_paid"), value: formatDZD(summary.totalPaidDZD))
            }
        }
        switch summary.state {
        case .due:
            BubuNoticeBanner(text: L("driver.commission.policy"), status: .warning, icon: "info")
        case .pendingReview:
            BubuNoticeBanner(text: L("driver.commission.pending_banner"), status: .info, icon: "pending_actions")
        default:
            EmptyView()
        }
        if let rejected = cvm.latestRejected {
            BubuNoticeBanner(text: [L("driver.commission.payment.rejected"), rejected.rejectionReason]
                                .compactMap { $0 }.joined(separator: ": "), status: .danger, icon: "error_circle",
                             actionTitle: L("driver.commission.view_status")) { route = .payment(rejected.id) }
        }
        if let week = summary.currentWeek {
            BubuWhiteCard {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("driver.commission.this_week")).bubuText(.label)
                    BubuKeyValueRow(label: L("driver.dash.rides"), value: "\(week.jobs)")
                    BubuKeyValueRow(label: L("earnings.gross"), value: formatDZD(week.grossDZD))
                    BubuKeyValueRow(label: L("driver.commission.accrued"), value: formatDZD(week.accruedCommissionDZD),
                                    valueColor: BubuColor.burgundy)
                }
            }
        }
        SectionHeader(L("driver.commission.recent"), actionTitle: L("driver.commission.history"), action: { route = .history })
        if cvm.payments.isEmpty {
            Text(L("driver.commission.no_payments")).bubuText(.body, color: BubuColor.textSecondary)
        }
        ForEach(Array(cvm.payments.prefix(3).enumerated()), id: \.element.id) { index, payment in
            let status = paymentStatus(payment.status)
            GlassListRow(title: payment.method.capitalized,
                         subtitle: [BubuServerDate.short(payment.createdAt), payment.reference.map { "Ref #\($0)" }]
                            .compactMap { $0 }.joined(separator: " \u{2022} "),
                         icon: "payments", showChevron: true, onTap: { route = .payment(payment.id) }) {
                VStack(alignment: .trailing, spacing: 4) {
                    Text(formatDZD(payment.amountDZD)).bubuText(.priceSm, color: BubuColor.success)
                    StatusBadge(status.0, status: status.1)
                }
            }
            .bubuEnter(index)
        }
    }
}

/// D60: weekly commission overdue, requests paused (full-screen state, burgundy CTA).
struct DriverCommissionOverdueContent: View {
    let summary: DriverCommissionSummary
    var actionPayment: CommissionPayment? = nil
    let onPay: () -> Void
    let onHistory: () -> Void
    var onOpenPayment: (() -> Void)? = nil

    var body: some View {
        BubuScreen(title: nil, showsBack: true) {
            VStack(spacing: 14) {
                ZStack {
                    Circle().fill(BubuColor.dangerSoft)
                    BubuIcon("warning", size: 36, tint: BubuColor.onDangerSoft)
                }
                .frame(width: 64, height: 64)
                Text(L("driver.commission.overdue_title")).bubuText(.heading).multilineTextAlignment(.center)
                Text(L("driver.commission.overdue_body")).bubuText(.body, color: BubuColor.textSecondary)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.top, 24)
            GlassCard {
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text(L("driver.commission.outstanding_balance")).bubuText(.body, color: BubuColor.textSecondary)
                        Spacer()
                        StatusBadge(L("driver.commission.restricted"), status: .danger)
                    }
                    Text(formatDZD(summary.overdueDZD > 0 ? summary.overdueDZD : summary.outstandingDZD))
                        .bubuText(.display, color: BubuColor.burgundy)
                    Text(String(format: L("driver.commission.overdue_detail"),
                                BubuServerDate.short(summary.blockedSince)))
                        .bubuText(.body, color: BubuColor.textSecondary)
                }
            }
            if let action = actionPayment, let open = onOpenPayment {
                CommissionActionRequiredCard(payment: action, onOpen: open)
            } else if summary.pendingReviewCount > 0 {
                BubuNoticeBanner(text: L("driver.commission.blocked_pending"), status: .info, icon: "pending_actions")
            }
            // What to do, in 3 plain steps (a blocked driver must know exactly how to get back online).
            GlassCard {
                VStack(alignment: .leading, spacing: 10) {
                    Text(L("driver.commission.blocked_steps_title")).bubuText(.label)
                    BubuTimeline(steps: [
                        TimelineStep(title: L("driver.commission.blocked_step1_title"),
                                     subtitle: L("driver.commission.blocked_step1_body"), current: true),
                        TimelineStep(title: L("driver.commission.blocked_step2_title"),
                                     subtitle: L("driver.commission.blocked_step2_body")),
                        TimelineStep(title: L("driver.commission.blocked_step3_title"),
                                     subtitle: L("driver.commission.blocked_step3_body")),
                    ])
                }
            }
        }
        .bubuFooter {
            VStack(spacing: 10) {
                BubuButton(L("driver.commission.settle_now"), style: .burgundy, action: onPay)
                BubuButton(L("driver.commission.view_history"), style: .glass, action: onHistory)
            }
        }
    }
}

// MARK: - D61 settlement history (+ detail)

struct DriverSettlementHistoryView: View {
    @StateObject private var cvm = DriverCommissionViewModel()
    @State private var route: CommissionRoute?

    var body: some View {
        BubuScreen(title: L("driver.commission.history")) {
            OfflineBanner()
            if cvm.isLoading && cvm.settlements.isEmpty {
                SkeletonList(count: 4)
            } else if cvm.settlements.isEmpty {
                if cvm.loadFailed {
                    ErrorState(title: L("error.generic"), retryTitle: L("common.retry")) { Task { await cvm.load() } }
                } else {
                    EmptyState(title: L("driver.commission.history_empty"), illustration: "document_stack")
                }
            } else {
                ForEach(Array(cvm.settlements.enumerated()), id: \.element.id) { index, settlement in
                    let status = settlementStatus(settlement.status)
                    GlassListRow(title: settlementTitle(settlement),
                                 subtitle: settlement.isPartiallyPaid
                                    ? String(format: L("driver.commission.paid_of"), formatDZD(settlement.paidDZD), formatDZD(settlement.dueDZD))
                                    : String(format: L("driver.commission.due_on"), BubuServerDate.short(settlement.dueDate)),
                                 icon: "receipt_long", showChevron: true,
                                 onTap: { route = .settlement(settlement.id) }) {
                        VStack(alignment: .trailing, spacing: 4) {
                            Text(formatDZD(settlement.dueDZD)).bubuText(.priceSm)
                            StatusBadge(status.0, status: status.1)
                        }
                    }
                    .bubuEnter(index)
                }
            }
        }
        .refreshable { await cvm.load() }
        .task { await cvm.load() }
        .navigationDestination(item: $route) { destination in
            if case .settlement(let id) = destination { DriverSettlementDetailView(settlementId: id) }
        }
    }
}

struct DriverSettlementDetailView: View {
    let settlementId: String
    @State private var settlement: CommissionSettlement?
    @State private var failed = false
    @State private var route: CommissionRoute?

    var body: some View {
        BubuScreen(title: settlement.map { settlementTitle($0) } ?? L("driver.commission.settlement")) {
            if let s = settlement {
                let status = settlementStatus(s.status)
                BubuBlueCard {
                    HStack {
                        Text(L("driver.commission.total_due")).bubuText(.body, color: Color.white.opacity(0.9))
                        Spacer()
                        StatusBadge(status.0, status: status.1)
                    }
                    BubuCountUpText(text: formatDZD(s.dueDZD), style: .displayLg, color: .white).lineLimit(1).minimumScaleFactor(0.6)
                    HStack {
                        BubuBlueKpi(label: L("driver.commission.total_paid"), value: formatDZD(s.paidDZD))
                        BubuBlueKpi(label: L("driver.commission.outstanding"), value: formatDZD(s.outstandingDZD))
                    }
                }
                if let reason = s.waivedReason { BubuNoticeBanner(text: reason, status: .info, icon: "info") }
                if s.isPartiallyPaid {
                    BubuNoticeBanner(text: String(format: L("driver.commission.partial_note"), formatDZD(s.paidDZD),
                                                  formatDZD(s.outstandingDZD)), status: .info, icon: "info")
                }
                if let code = s.referenceCode, !code.isEmpty {
                    CommissionCopyRow(label: L("driver.commission.ref_code_title"), value: code, mono: true)
                }
                if !s.accruals.isEmpty {
                    SectionHeader(L("driver.commission.accruals"))
                    ForEach(s.accruals) { accrual in
                        GlassListRow(title: L("driver.commission.source.\(accrual.sourceType)"),
                                     subtitle: "\(formatDZD(accrual.grossDZD)) \u{00D7} \(Int((accrual.rate * 100).rounded()))%",
                                     icon: "receipt_long") {
                            Text(formatDZD(accrual.commissionDZD)).bubuText(.priceSm, color: BubuColor.burgundy)
                        }
                    }
                }
                if !s.payments.isEmpty {
                    SectionHeader(L("driver.commission.payments"))
                    ForEach(s.payments) { payment in
                        let ps = paymentStatus(payment.status)
                        GlassListRow(title: payment.method.capitalized,
                                     subtitle: CommissionTime.displayDateTime(local: payment.createdAtLocal ?? payment.createdAt),
                                     icon: "payments", showChevron: true, onTap: { route = .payment(payment.id) }) {
                            VStack(alignment: .trailing, spacing: 4) {
                                Text(formatDZD(payment.amountDZD)).bubuText(.priceSm)
                                StatusBadge(ps.0, status: ps.1)
                            }
                        }
                    }
                }
            } else if failed {
                ErrorState(title: L("error.generic"), retryTitle: L("common.retry")) { Task { await load() } }
            } else {
                SkeletonList(count: 3)
            }
        }
        .task { await load() }
        .navigationDestination(item: $route) { destination in
            if case .payment(let id) = destination { CommissionPaymentDetailView(paymentId: id) }
        }
    }

    private func load() async {
        do { settlement = try await APIClient.shared.commissionSettlement(id: settlementId); failed = false }
        catch { failed = true }
    }
}
