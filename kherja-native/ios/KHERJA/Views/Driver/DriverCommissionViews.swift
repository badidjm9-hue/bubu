import SwiftUI
import PhotosUI
import UniformTypeIdentifiers

// D54 Commission dashboard · D55-D57 pay + instructions + proof · D58 pending · D59 confirmed/rejected ·
// D60 overdue (blocked) · D61 settlement history (+ detail). Real endpoints only:
// GET /drivers/commission, /drivers/commission/settlements(+/:id), POST .../settlements/:id/payments (multipart proof).
// Nothing is invented: amounts, rate, due dates and methods come from the server. NOT VERIFIED (needs macOS).

private func settlementTitle(_ s: CommissionSettlement) -> String {
    let a = BubuServerDate.short(s.weekStart), b = BubuServerDate.short(s.weekEnd)
    return b.isEmpty ? a : "\(a) \u{2013} \(b)"
}

private func settlementStatus(_ status: String) -> (String, BubuStatus) {
    switch status {
    case "paid": return (L("driver.commission.status.paid"), .success)
    case "waived": return (L("driver.commission.status.waived"), .neutral)
    case "overdue": return (L("driver.commission.status.overdue"), .danger)
    case "partially_paid": return (L("driver.commission.status.partial"), .warning)
    default: return (L("driver.commission.status.due"), .warning)
    }
}

private func paymentStatus(_ status: String) -> (String, BubuStatus) {
    switch status {
    case "approved": return (L("driver.commission.payment.approved"), .success)
    case "rejected": return (L("driver.commission.payment.rejected"), .danger)
    default: return (L("driver.commission.payment.pending"), .warning)
    }
}

enum CommissionRoute: Hashable { case pay, history, settlement(String) }

// MARK: - D54 / D60 dashboard

struct DriverCommissionDashboardView: View {
    @StateObject private var cvm = DriverCommissionViewModel()
    @EnvironmentObject private var driverVM: DriverViewModel
    @State private var route: CommissionRoute?

    var body: some View {
        Group {
            if let summary = cvm.summary, summary.state == .overdueBlocked {
                DriverCommissionOverdueContent(summary: summary,
                                               onPay: { route = .pay }, onHistory: { route = .history })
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
                    if let settlement = cvm.payableSettlement, cvm.latestPending == nil {
                        BubuButton(String(format: L("driver.commission.pay_amount"), formatDZD(settlement.outstandingDZD)),
                                   leadingIcon: "payments") { route = .pay }
                    }
                }
            }
        }
        .refreshable { await cvm.load() }
        .task { await cvm.load() }
        .onChange(of: cvm.summary?.blocked) { _, _ in Task { await driverVM.refreshCommission() } }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .pay: DriverCommissionPayView()
            case .history: DriverSettlementHistoryView()
            case .settlement(let id): DriverSettlementDetailView(settlementId: id)
            }
        }
    }

    @ViewBuilder private func content(_ summary: DriverCommissionSummary) -> some View {
        HStack {
            Spacer()
            BubuChip(text: String(format: L("driver.earnings.commission_rate"), Int((summary.rate * 100).rounded())))
        }
        BubuBlueCard {
            HStack(alignment: .top) {
                Text(L("driver.commission.outstanding")).bubuText(.body, color: Color.white.opacity(0.9))
                Spacer()
                if let due = summary.nextDueDate, !due.isEmpty {
                    BubuChip(text: String(format: L("driver.commission.due_on"), BubuServerDate.short(due)),
                             background: BubuColor.warningSoft, foreground: BubuColor.onWarningSoft)
                }
            }
            Text(formatDZD(summary.outstandingDZD)).bubuText(.displayLg, color: .white).lineLimit(1).minimumScaleFactor(0.6)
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
                                .compactMap { $0 }.joined(separator: ": "), status: .danger, icon: "error_circle")
        }
        if let week = summary.currentWeek {
            GlassCard {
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
        ForEach(cvm.payments.prefix(3)) { payment in
            let status = paymentStatus(payment.status)
            GlassListRow(title: payment.method.capitalized,
                         subtitle: [BubuServerDate.short(payment.createdAt), payment.reference.map { "Ref #\($0)" }]
                            .compactMap { $0 }.joined(separator: " \u{2022} "),
                         icon: "payments") {
                VStack(alignment: .trailing, spacing: 4) {
                    Text(formatDZD(payment.amountDZD)).bubuText(.priceSm, color: BubuColor.success)
                    StatusBadge(status.0, status: status.1)
                }
            }
        }
    }
}

/// D60: weekly commission overdue, requests paused (full-screen state, burgundy CTA).
struct DriverCommissionOverdueContent: View {
    let summary: DriverCommissionSummary
    let onPay: () -> Void
    let onHistory: () -> Void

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
        }
        .bubuFooter {
            VStack(spacing: 10) {
                BubuButton(L("driver.commission.settle_now"), style: .burgundy, action: onPay)
                BubuButton(L("driver.commission.view_history"), style: .glass, action: onHistory)
            }
        }
    }
}

// MARK: - D55-D59 pay (method -> instructions -> proof -> pending / failed)

struct DriverCommissionPayView: View {
    @StateObject private var cvm = DriverCommissionViewModel()
    @Environment(\.dismiss) private var dismiss
    @State private var method: String = ""
    @State private var reference = ""
    @State private var amountText = ""
    @State private var pickedItem: PhotosPickerItem?
    @State private var proofData: Data?
    @State private var proofName = "proof.jpg"
    @State private var proofType = "image/jpeg"
    @State private var showPicker = false
    @State private var validation: String?

    private var enabledMethods: [CommissionPaymentMethod] { (cvm.summary?.paymentMethods ?? []).filter { $0.enabled } }
    private var selectedMethod: CommissionPaymentMethod? { enabledMethods.first(where: { $0.method == method }) }

    private func title(_ m: String) -> String {
        switch m.lowercased() {
        case "flexy": return "Flexy"
        case "baridimob": return "BaridiMob"
        case "chargily": return "Chargily"
        default: return m.capitalized
        }
    }

    var body: some View {
        BubuScreen(title: L("driver.commission.pay_title")) {
            OfflineBanner()
            if let sent = cvm.submitted {
                // D58 payment pending (admin review)
                SuccessState(title: L("driver.commission.submitted_title"),
                             message: String(format: L("driver.commission.submitted_body"), formatDZD(sent.amountDZD)),
                             actionTitle: L("common.done")) { dismiss() }
            } else if cvm.isLoading && cvm.summary == nil {
                SkeletonList(count: 3)
            } else if let settlement = cvm.payableSettlement {
                GlassCard {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(L("driver.commission.outstanding")).bubuText(.body, color: BubuColor.textSecondary)
                        Text(formatDZD(settlement.outstandingDZD)).bubuText(.display, color: BubuColor.blue)
                        Text(settlementTitle(settlement)).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                }
                if let rejected = cvm.latestRejected {
                    BubuNoticeBanner(text: [L("driver.commission.payment.rejected"), rejected.rejectionReason]
                                        .compactMap { $0 }.joined(separator: ": "), status: .danger, icon: "error_circle")
                }
                SectionHeader(L("driver.commission.method"))
                if enabledMethods.isEmpty {
                    BubuNoticeBanner(text: L("driver.commission.no_methods"), status: .warning, icon: "info")
                }
                ForEach(enabledMethods) { m in
                    BubuOptionCard(icon: "payments", title: title(m.method), selected: method == m.method) {
                        method = m.method
                        if amountText.isEmpty { amountText = String(Int(settlement.outstandingDZD.rounded())) }
                    }
                }
                if let m = selectedMethod {
                    // D56 instructions (server-provided account details)
                    GlassCard {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(L("driver.commission.instructions")).bubuText(.label)
                            if let number = m.number, !number.isEmpty {
                                BubuKeyValueRow(label: L("driver.commission.account_number"), value: number)
                            }
                            if let rip = m.rip, !rip.isEmpty { BubuKeyValueRow(label: "RIP", value: rip) }
                            if let holder = m.holder, !holder.isEmpty {
                                BubuKeyValueRow(label: L("driver.commission.account_holder"), value: holder)
                            }
                        }
                    }
                    // D57 proof
                    BubuTextField("0", text: $amountText, label: L("driver.commission.amount"), leadingIcon: "payments",
                                  keyboard: .numberPad)
                    BubuTextField(L("driver.commission.reference"), text: $reference,
                                  label: L("driver.commission.reference"), leadingIcon: "pin", noAutocapitalization: true)
                    BubuUploadZone(title: proofData == nil ? L("driver.commission.upload_proof") : L("driver.commission.proof_added"),
                                   hint: m.requiresProof ? L("driver.commission.proof_required") : L("driver.commission.proof_optional"),
                                   state: proofData == nil ? .missing : .pending) { showPicker = true }
                    if let validation = validation { Text(validation).bubuText(.bodySm, color: BubuColor.burgundy) }
                    if let error = cvm.submitError { Text(error).bubuText(.bodySm, color: BubuColor.burgundy) }
                }
            } else if cvm.latestPending != nil {
                SuccessState(title: L("driver.commission.pending_title"), message: L("driver.commission.pending_banner"))
            } else {
                EmptyState(title: L("driver.commission.nothing_due"))
            }
        }
        .bubuFooter {
            if cvm.submitted == nil, let settlement = cvm.payableSettlement, selectedMethod != nil {
                BubuButton(L("driver.commission.submit"), loading: cvm.isSubmitting,
                           enabled: NetworkMonitor.shared.isOnline) { submit(settlement) }
            }
        }
        .photosPicker(isPresented: $showPicker, selection: $pickedItem, matching: .images)
        .onChange(of: pickedItem) { _, item in
            Task {
                guard let item, let data = try? await item.loadTransferable(type: Data.self) else { return }
                proofData = data
                let type = item.supportedContentTypes.first
                if type == .png { proofName = "proof.png"; proofType = "image/png" }
                else if type == .heic { proofName = "proof.heic"; proofType = "image/heic" }
                else { proofName = "proof.jpg"; proofType = "image/jpeg" }
            }
        }
        .task { await cvm.load() }
    }

    private func submit(_ settlement: CommissionSettlement) {
        validation = nil
        guard let m = selectedMethod else { return }
        guard let amount = Int(amountText), amount > 0 else { validation = L("withdrawal.invalid_amount"); return }
        if m.requiresProof && proofData == nil { validation = L("driver.commission.proof_required"); return }
        Task {
            _ = await cvm.submit(settlement: settlement, method: m.method, amountDZD: amount, reference: reference,
                                 proof: proofData, proofFileName: proofName, proofContentType: proofType)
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
                ForEach(cvm.settlements) { settlement in
                    let status = settlementStatus(settlement.status)
                    GlassListRow(title: settlementTitle(settlement),
                                 subtitle: String(format: L("driver.commission.due_on"), BubuServerDate.short(settlement.dueDate)),
                                 icon: "receipt_long", showChevron: true,
                                 onTap: { route = .settlement(settlement.id) }) {
                        VStack(alignment: .trailing, spacing: 4) {
                            Text(formatDZD(settlement.dueDZD)).bubuText(.priceSm)
                            StatusBadge(status.0, status: status.1)
                        }
                    }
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
                    Text(formatDZD(s.dueDZD)).bubuText(.displayLg, color: .white).lineLimit(1).minimumScaleFactor(0.6)
                    HStack {
                        BubuBlueKpi(label: L("driver.commission.total_paid"), value: formatDZD(s.paidDZD))
                        BubuBlueKpi(label: L("driver.commission.outstanding"), value: formatDZD(s.outstandingDZD))
                    }
                }
                if let reason = s.waivedReason { BubuNoticeBanner(text: reason, status: .info, icon: "info") }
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
                        GlassListRow(title: payment.method.capitalized, subtitle: BubuServerDate.dateTime(payment.createdAt),
                                     icon: "payments") {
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
    }

    private func load() async {
        do { settlement = try await APIClient.shared.commissionSettlement(id: settlementId); failed = false }
        catch { failed = true }
    }
}
