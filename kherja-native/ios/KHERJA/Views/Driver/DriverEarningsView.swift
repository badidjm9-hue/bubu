import SwiftUI
import Charts

// D51-D53 Earnings (Daily / Weekly / Monthly) · D62 financial summary · D63 wallet = withdrawal requests.
// Real data only: GET /drivers/earnings?period=, /drivers/commission (rate), POST/GET /drivers/withdrawals.
// NOT VERIFIED (needs macOS).

struct DriverEarningsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var period = 1            // 0 daily, 1 weekly, 2 monthly
    @State private var loading = false
    @State private var route: Route?
    /// Bars grow from 0 to their value (instant with Reduce Motion).
    @State private var barScale: Double = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    enum Route: Hashable { case withdrawal, commission }
    private var periodKey: String { ["today", "week", "month"][period] }

    var body: some View {
        BubuScreen(title: L("earnings.title"), showsBack: false) {
            OfflineBanner()
            if let summary = vm.commission {
                HStack {
                    Spacer()
                    BubuChip(text: String(format: L("driver.earnings.commission_rate"), Int((summary.rate * 100).rounded())))
                }
            }
            BubuSegmentedTabs(tabs: [L("earnings.daily"), L("earnings.weekly"), L("earnings.monthly")], selected: $period)
            if let e = vm.repository.earnings, e.period == periodKey {
                content(e)
            } else if loading {
                SkeletonList(count: 3)
            } else {
                EmptyState(title: L("earnings.empty"),
                           message: NetworkMonitor.shared.isOnline ? nil : L("earnings.offline_cached"))
            }
            GlassListRow(title: L("withdrawal.title"), subtitle: L("driver.earnings.wallet_sub"), icon: "account_balance_wallet",
                         showChevron: true, onTap: { route = .withdrawal })
            GlassListRow(title: L("driver.dash.my_balance"), subtitle: L("driver.dash.settlements"), icon: "sell",
                         showChevron: true, onTap: { route = .commission })
        }
        .onChange(of: period) { _, _ in Task { await load() } }
        .task { await load(); await vm.refreshCommission() }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .withdrawal: WithdrawalView()
            case .commission: DriverCommissionDashboardView()
            }
        }
    }

    private func load() async {
        loading = true
        await vm.repository.refreshEarnings(period: periodKey)
        loading = false
    }

    @ViewBuilder private func content(_ e: EarningSummary) -> some View {
        BubuBlueCard {
            Text(L("earnings.net")).bubuText(.body, color: Color.white.opacity(0.9))
            BubuCountUpText(text: formatDZD(e.netDZD), style: .displayLg, color: .white).lineLimit(1).minimumScaleFactor(0.6)
            Rectangle().fill(Color.white.opacity(0.2)).frame(height: 1)
            HStack(alignment: .top) {
                BubuBlueKpi(label: L("driver.trips"), value: "\(e.tripsCount)")
                BubuBlueKpi(label: L("earnings.gross"), value: formatDZD(e.grossDZD))
                BubuBlueKpi(label: L("earnings.online_hours"), value: String(format: "%.1f", e.onlineHours))
            }
        }
        .bubuEnter(0)
        GlassCard {
            VStack(alignment: .leading, spacing: 14) {
                Text(L("driver.earnings.summary")).bubuText(.heading)
                BubuKeyValueRow(label: L("earnings.gross"), value: formatDZD(e.grossDZD), emphasized: false)
                Divider()
                BubuKeyValueRow(label: L("driver.earnings.commission_due"), value: formatDZD(e.commissionDZD),
                                valueColor: BubuColor.burgundy)
            }
        }
        .bubuEnter(1)
        if !e.trips.isEmpty {
            GlassCard {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("earnings.chart.title")).bubuText(.label)
                    Chart(dailyTotals(e.trips)) { day in
                        BarMark(x: .value(L("earnings.chart.day"), day.label),
                                y: .value(L("earnings.chart.amount"), Double(day.total) * barScale))
                            .foregroundStyle(BubuColor.navy)
                            .cornerRadius(6)
                    }
                    .chartYScale(domain: 0...Double(max(dailyTotals(e.trips).map(\.total).max() ?? 1, 1)))
                    .frame(height: 150)
                    .chartYAxis { AxisMarks(position: .leading) }
                    .onAppear {
                        if reduceMotion { barScale = 1 } else { withAnimation(BubuMotionKit.surfaceIn.delay(0.15)) { barScale = 1 } }
                    }
                }
            }
            .bubuEnter(2)
        }
    }

    private func dailyTotals(_ trips: [EarningTrip]) -> [EarningDayTotal] {
        let grouped = Dictionary(grouping: trips, by: \.date)
        return grouped.keys.sorted().map { day in
            EarningDayTotal(label: formatServerDateString(day), total: grouped[day, default: []].reduce(0) { $0 + $1.fareDZD })
        }
    }
}

/// One bar of the earnings chart: total fares for one day.
struct EarningDayTotal: Identifiable {
    var id: String { label }
    var label: String
    var total: Int
}
