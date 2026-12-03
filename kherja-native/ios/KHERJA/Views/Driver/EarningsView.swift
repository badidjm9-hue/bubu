import SwiftUI
import Charts

/// Earnings: period summary (gross / commission / net) + trip breakdown
/// from `GET /drivers/earnings?period=today|week|month|all`, plus a link to
/// withdrawals. Offline: shows the last cached summary, labelled Available Offline.
/// The board's bar chart ("48,720 DZD This Month") is drawn from the
/// server trip list, grouped by day — never invented figures.
/// Commission is 15% — the figure comes from the server; the "15%" label
/// here is display only and never recomputes it.
struct EarningsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var period = "week"
    @State private var appeared = false
    /// Real ledger rows (`GET /payments`) for the selected period — the
    /// D51 financial summary is computed from these, never invented.
    @State private var transactions: [Transaction] = []

    /// Start of the selected period (same day counts as the server:
    /// today 1, week 7, month 30, all 3650).
    private var periodStart: Date {
        let days = period == "today" ? 1 : period == "month" ? 30 : period == "all" ? 3650 : 7
        return Calendar.current.date(byAdding: .day, value: -days, to: Date()) ?? Date.distantPast
    }

    private var periodTransactions: [Transaction] {
        transactions.filter { ($0.createdAt ?? .distantPast) >= periodStart }
    }

    /// Cash collected from rides in the period (ledger kind ride_fare).
    private var cashCollectedDZD: Int {
        periodTransactions.filter { $0.kind == "ride_fare" && $0.amountDZD > 0 }
            .reduce(0) { $0 + $1.amountDZD }
    }

    /// Delivery & parcel fees in the period (ledger kind parcel_fee).
    private var deliveryFeesDZD: Int {
        periodTransactions.filter { $0.kind == "parcel_fee" && $0.amountDZD > 0 }
            .reduce(0) { $0 + $1.amountDZD }
    }

    private var deliveriesCount: Int {
        periodTransactions.filter { $0.kind == "parcel_fee" && $0.amountDZD > 0 }.count
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                Picker(L("earnings.period"), selection: $period) {
                    Text(L("earnings.today")).tag("today")
                    Text(L("earnings.week")).tag("week")
                    Text(L("earnings.month")).tag("month")
                    Text(L("earnings.all")).tag("all")
                }
                .pickerStyle(.segmented)
                .onChange(of: period) {
                    Task {
                        await vm.repository.refreshEarnings(period: period)
                        transactions = (try? await APIClient.shared.payments()) ?? []
                    }
                }
                // Phase 5: wallet hero art (decorative — the real figures
                // stay in the summary card below).
                Image("bubu_earnings_wallet")
                    .resizable()
                    .scaledToFill()
                    .frame(maxWidth: .infinity)
                    .frame(height: 140)
                    .clipShape(RoundedRectangle(cornerRadius: 20))
                    .shadow(color: .black.opacity(0.10), radius: BubuShadow.heroRadius, x: 0, y: 6)
                    .accessibilityLabel("Wallet illustration")
                if let e = vm.repository.earnings {
                    // Summary card: gross / commission (15%) / net, with
                    // the net figure as the hero number.
                    BubuCard {
                        HStack {
                            Text(L("earnings.net")).font(BubuType.section)
                            Spacer()
                            Text(formatDZD(e.netDZD)).font(BubuType.title)
                                .foregroundStyle(KHERJAColor.royalBlue)
                        }
                        Divider()
                        EarningRow(label: L("earnings.gross"), amount: e.grossDZD, trips: e.tripsCount)
                        HStack {
                            Text(L("earnings.commission")).font(BubuType.body)
                            BubuStatusPill(text: "15%", color: KHERJAColor.burgundy)
                            Spacer()
                            Text(formatDZD(e.commissionDZD)).font(BubuType.body).bold()
                                .foregroundStyle(KHERJAColor.burgundy)
                        }
                        HStack {
                            Text(L("earnings.online_hours")).font(BubuType.body)
                                .foregroundStyle(.secondary)
                            Spacer()
                            Text(String(format: "%.1f", e.onlineHours))
                                .font(BubuType.body).foregroundStyle(.secondary)
                        }
                        Divider()
                        // D51 counts — rides from the server summary,
                        // deliveries counted from real parcel-fee ledger rows.
                        HStack {
                            Text(L("driver.trips")).font(BubuType.body)
                            Spacer()
                            Text("\(e.tripsCount)").font(BubuType.body).bold()
                        }
                        HStack {
                            Text(L("earnings.deliveries")).font(BubuType.body)
                            Spacer()
                            Text("\(deliveriesCount)").font(BubuType.body).bold()
                        }
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                    // D51 Financial Summary — computed from the real
                    // ledger (`GET /payments`) for the selected period.
                    BubuCard {
                        Text(L("earnings.summary")).font(BubuType.section)
                        EarningRow(label: L("earnings.cash_collected"), amount: cashCollectedDZD)
                        EarningRow(label: L("earnings.delivery_fees"), amount: deliveryFeesDZD)
                        HStack {
                            Text(L("earnings.commission_due")).font(BubuType.body)
                            Spacer()
                            Text(formatDZD(e.commissionDZD)).font(BubuType.body).bold()
                                .foregroundStyle(KHERJAColor.burgundy)
                        }
                    }
                    .bubuEntrance(index: 1, appeared: appeared)
                    // Bar chart (board: "48,720 DZD This Month"): daily totals
                    // from the server trip list.
                    if !e.trips.isEmpty {
                        BubuCard {
                            Text(L("earnings.chart.title")).font(BubuType.section)
                            Chart(dailyTotals(e.trips)) { day in
                                BarMark(
                                    x: .value(L("earnings.chart.day"), day.label),
                                    y: .value(L("earnings.chart.amount"), day.total)
                                )
                                .foregroundStyle(BubuGradient.blue)
                                .cornerRadius(6)
                            }
                            .frame(height: 160)
                            .chartYAxis { AxisMarks(position: .leading) }
                        }
                        .bubuEntrance(index: 1, appeared: appeared)
                    }
                    BubuSectionHeader(text: L("earnings.trips"))
                    ForEach(e.trips) { trip in
                        BubuCard {
                            HStack {
                                Text(formatServerDateString(trip.date)).font(BubuType.body)
                                Spacer()
                                Text(formatDZD(trip.fareDZD)).font(BubuType.body).bold()
                            }
                        }
                        .bubuEntrance(index: 2, appeared: appeared)
                    }
                } else {
                    // No invented figures: offline with no cached summary shows
                    // an honest empty state, never demo earnings (Phase 2, I10).
                    BubuCard {
                        Text(L("earnings.empty")).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity, alignment: .center)
                        if !NetworkMonitor.shared.isOnline {
                            Text(L("earnings.offline_cached")).foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                        }
                    }
                }
                NavigationLink(L("withdrawal.title")) { WithdrawalView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                // D54 — Commission & Settlements (real figures from the
                // server earnings + ledger; no manual pay endpoint exists).
                NavigationLink(L("commission.title")) { CommissionDashboardView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("earnings.title"))
        .task {
            await vm.repository.refreshEarnings(period: period)
            transactions = (try? await APIClient.shared.payments()) ?? []
        }
        .onAppear { appeared = true }
    }
}

struct EarningRow: View {
    var label: String
    var amount: Int
    var trips: Int?
    var body: some View {
        HStack {
            Text(label).font(BubuType.body)
            Spacer()
            if let trips { Text("\(trips) \(L("driver.trips"))").foregroundStyle(.secondary) }
            Text(formatDZD(amount)).font(BubuType.body).bold()
        }
    }
}

/// One bar of the earnings chart: total fares for one day.
struct EarningDayTotal: Identifiable {
    var id: String { label }
    var label: String
    var total: Int
}

extension EarningsView {
    /// Groups the server trip list by day (yyyy-MM-dd sorts
    /// chronologically) and sums fares — the bar chart's data.
    func dailyTotals(_ trips: [EarningTrip]) -> [EarningDayTotal] {
        let grouped = Dictionary(grouping: trips, by: \.date)
        return grouped.keys.sorted().map { day in
            EarningDayTotal(
                label: formatServerDateString(day),
                total: grouped[day, default: []].reduce(0) { $0 + $1.fareDZD })
        }
    }
}

/// D54 — Commission Dashboard (Stitch).
///
/// ALL figures are real, from `GET /drivers/earnings?period=week` and
/// the ledger (`GET /payments`): outstanding commission for the week,
/// commission already deducted this week, and the real withdrawal list
/// as recent settlements. There is NO server due date ("Due Thu 23:59"
/// in Stitch has no backend) and NO separate "total due" beyond the
/// week's outstanding figure — the screen shows one honest total.
/// Commission is deducted automatically from cash earnings by the
/// server ledger; there is no in-app "pay commission" endpoint, so the
/// settle action opens the honest D55 explainer instead of a fake Pay.
struct CommissionDashboardView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var weekEarnings: EarningSummary?
    @State private var transactions: [Transaction] = []
    @State private var appeared = false

    private var outstandingDZD: Int { weekEarnings?.commissionDZD ?? 0 }

    private var deductedThisWeekDZD: Int {
        let start = Calendar.current.date(byAdding: .day, value: -7, to: Date()) ?? .distantPast
        return transactions
            .filter { $0.kind == "commission" && ($0.createdAt ?? .distantPast) >= start }
            .reduce(0) { $0 - $1.amountDZD }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(alignment: .leading, spacing: 4) {
                        HStack {
                            Text(L("commission.outstanding")).font(BubuType.subheadline)
                                .foregroundStyle(.secondary)
                            Spacer()
                            BubuStatusPill(text: L("commission.rate"), color: KHERJAColor.burgundy)
                        }
                        Text(formatDZD(outstandingDZD)).font(BubuType.screenTitle)
                            .foregroundStyle(KHERJAColor.burgundy)
                        Text(L("commission.week_label")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    Divider()
                    HStack {
                        Text(L("commission.total_due")).font(BubuType.body)
                        Spacer()
                        Text(formatDZD(outstandingDZD)).font(BubuType.body).bold()
                    }
                    HStack {
                        Text(L("commission.deducted_week")).font(BubuType.body)
                        Spacer()
                        Text(formatDZD(deductedThisWeekDZD)).font(BubuType.body).bold()
                    }
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuCard {
                    HStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "info.circle").foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("commission.deducted_note")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                if outstandingDZD > 0 {
                    NavigationLink(L("commission.warning.open")) {
                        CommissionWarningView(outstandingDZD: outstandingDZD)
                    }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 2, appeared: appeared)
                }
                BubuSectionHeader(text: L("commission.recent"))
                if vm.repository.withdrawals.isEmpty {
                    BubuCard {
                        Text(L("commission.recent_empty")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(vm.repository.withdrawals.prefix(3)) { withdrawal in
                        BubuCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(L(withdrawal.method.labelKey)).font(BubuType.body).bold()
                                    if let date = withdrawal.createdAt {
                                        Text(formatDate(date)).font(BubuType.subheadline)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                Text(formatDZD(withdrawal.amountDZD)).font(BubuType.body).bold()
                                BubuStatusPill(text: withdrawal.statusLabel,
                                               color: KHERJAColor.royalBlue)
                            }
                        }
                    }
                }
                NavigationLink(L("commission.how_to_settle")) { CommissionPaymentView(outstandingDZD: outstandingDZD) }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 3, appeared: appeared)
                NavigationLink(L("commission.history.title")) { SettlementHistoryView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 4, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("commission.title"))
        .task {
            weekEarnings = try? await APIClient.shared.earnings(period: "week")
            transactions = (try? await APIClient.shared.payments()) ?? []
            await vm.repository.refreshWithdrawals()
        }
        .onAppear { appeared = true }
    }
}

/// D55 — Commission Payment (Stitch).
///
/// Honest version: there is NO backend endpoint to pay commission
/// (no BaridiMob/Chargily/Flexy payment integration in V1) and
/// commission is normally deducted automatically from cash earnings.
/// The three methods are shown ONLY as the approved manual-settlement
/// channels with instructions to arrange settlement via support — no
/// "Pay now" button that pretends to move money.
struct CommissionPaymentView: View {
    var outstandingDZD: Int
    @State private var selectedMethod: String? = nil
    @State private var showInstructions = false
    @State private var appeared = false

    private var methods: [(key: String, title: String, desc: String, icon: String)] {
        [
            ("baridimob", L("commission.pay.method_baridimob"), L("commission.pay.method_baridimob_desc"), "building.columns.fill"),
            ("chargily", L("commission.pay.method_chargily"), L("commission.pay.method_chargily_desc"), "creditcard.fill"),
            ("flexy", L("commission.pay.method_flexy"), L("commission.pay.method_flexy_desc"), "storefront.fill"),
        ]
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(L("commission.pay.amount")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                        Text(formatDZD(outstandingDZD)).font(BubuType.screenTitle)
                            .foregroundStyle(KHERJAColor.burgundy)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuCard {
                    HStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "info.circle").foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("commission.pay.auto_note")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                BubuSectionHeader(text: L("commission.pay.methods"))
                ForEach(methods, id: \.key) { method in
                    Button {
                        selectedMethod = selectedMethod == method.key ? nil : method.key
                    } label: {
                        BubuCard {
                            HStack(spacing: 12) {
                                Image(systemName: method.icon)
                                    .font(.system(size: 20))
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 40, height: 40)
                                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(method.title).font(BubuType.body).bold()
                                    Text(method.desc).font(BubuType.subheadline)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Image(systemName: selectedMethod == method.key
                                      ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(selectedMethod == method.key
                                                   ? KHERJAColor.royalBlue : .secondary)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
                .bubuEntrance(index: 2, appeared: appeared)
                BubuSecondaryButton(label: L("commission.pay.instructions")) {
                    showInstructions.toggle()
                }
                if showInstructions {
                    BubuCard {
                        Text(L("commission.pay.instructions_body")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                NavigationLink(L("driver.support.ticket")) { SupportView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 3, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("commission.pay.title"))
        .onAppear { appeared = true }
    }
}

/// D60 — Unpaid Commission Warning (Stitch).
///
/// Shown when the week's commission is outstanding. The copy is honest:
/// the server does NOT pause ride requests for unpaid commission, so no
/// such claim is made here — the warning is that the balance is due and
/// is normally deducted automatically; manual settlement goes via
/// support (D55).
struct CommissionWarningView: View {
    var outstandingDZD: Int
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "exclamationmark.triangle.fill")
                            .font(.system(size: 36))
                            .foregroundStyle(KHERJAColor.warning)
                        Text(L("commission.warning.title")).font(BubuType.screenTitle)
                            .multilineTextAlignment(.center)
                        Text(L("commission.warning.body")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                        Text(formatDZD(outstandingDZD)).font(BubuType.screenTitle)
                            .foregroundStyle(KHERJAColor.burgundy)
                        BubuStatusPill(text: L("commission.outstanding"),
                                       color: KHERJAColor.burgundy)
                    }
                    .frame(maxWidth: .infinity)
                }
                .bubuEntrance(index: 0, appeared: appeared)
                NavigationLink(L("commission.warning.settle")) {
                    CommissionPaymentView(outstandingDZD: outstandingDZD)
                }
                .buttonStyle(BubuPrimaryButtonStyle())
                .bubuEntrance(index: 1, appeared: appeared)
                NavigationLink(L("commission.history.title")) { SettlementHistoryView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 2, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("commission.warning.title"))
        .onAppear { appeared = true }
    }
}

/// D61 — Settlement History (Stitch).
///
/// Two real sources: the withdrawal requests (`GET /drivers/withdrawals`,
/// method + status + date) and the commission deductions from the ledger
/// (`GET /payments`, kind == 'commission'). Stitch's BaridiMob /
/// Chargily / Flexy rows map onto the real withdrawal methods
/// (bank_transfer / CCP / cash_pickup) — no invented references.
struct SettlementHistoryView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var transactions: [Transaction] = []
    @State private var appeared = false

    private var commissionRows: [Transaction] {
        transactions.filter { $0.kind == "commission" }
            .sorted { ($0.createdAt ?? .distantPast) > ($1.createdAt ?? .distantPast) }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuSectionHeader(text: L("commission.history.withdrawals"))
                if vm.repository.withdrawals.isEmpty {
                    BubuCard {
                        Text(L("commission.history.empty")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(vm.repository.withdrawals) { withdrawal in
                        BubuCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(L(withdrawal.method.labelKey)).font(BubuType.body).bold()
                                    if let date = withdrawal.createdAt {
                                        Text(formatDate(date)).font(BubuType.subheadline)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                Text(formatDZD(withdrawal.amountDZD)).font(BubuType.body).bold()
                                BubuStatusPill(text: withdrawal.statusLabel,
                                               color: withdrawal.status == "paid" ? KHERJAColor.success
                                                   : withdrawal.status == "rejected" ? KHERJAColor.burgundy
                                                   : KHERJAColor.royalBlue)
                            }
                        }
                    }
                }
                BubuSectionHeader(text: L("commission.history.deductions"))
                if commissionRows.isEmpty {
                    BubuCard {
                        Text(L("commission.history.empty")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(commissionRows) { row in
                        BubuCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(row.description ?? L("commission.history.deduction_label"))
                                        .font(BubuType.body)
                                    if let date = row.createdAt {
                                        Text(formatDate(date)).font(BubuType.subheadline)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Spacer()
                                Text(formatDZD(-row.amountDZD)).font(BubuType.body).bold()
                                    .foregroundStyle(KHERJAColor.burgundy)
                            }
                        }
                    }
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("commission.history.title"))
        .task {
            transactions = (try? await APIClient.shared.payments()) ?? []
            await vm.repository.refreshWithdrawals()
        }
        .onAppear { appeared = true }
    }
}
