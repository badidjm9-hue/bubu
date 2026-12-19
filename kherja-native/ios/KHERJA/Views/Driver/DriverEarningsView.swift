import SwiftUI
import Charts

// D51-D53 Earnings (Daily / Weekly / Monthly) · D62 financial summary · D63 wallet = withdrawal requests.
// Real data only: GET /drivers/earnings?period=, GET /drivers/wallet (wallet V3, balance and rides left), POST/GET /drivers/withdrawals.
// NOT VERIFIED (needs macOS).

struct DriverEarningsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var period = 1            // 0 daily, 1 weekly, 2 monthly
    @State private var loading = false
    @State private var route: Route?
    /// Bars grow from 0 to their value (instant with Reduce Motion).
    @State private var barScale: Double = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    enum Route: Hashable { case withdrawal, wallet }
    private var periodKey: String { ["today", "week", "month"][period] }

    var body: some View {
        BubuScreen(title: L("earnings.title"), showsBack: false) {
            OfflineBanner()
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
            GlassListRow(title: L("dp.wallet_card"), subtitle: L("dp.tile_wallet_sub"), icon: "account_balance_wallet",
                         showChevron: true, onTap: { route = .wallet })
        }
        .onChange(of: period) { _, _ in Task { await load() } }
        .task { await load(); await vm.refreshWallet() }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .withdrawal: WithdrawalView()
            case .wallet: DriverWalletView()
            }
        }
    }

    private func load() async {
        loading = true
        await vm.repository.refreshEarnings(period: periodKey)
        loading = false
    }

    // Violet board "Chauffeur · Gains": caps period label, big net amount + trip count, white bar-chart card
    // (lavender bars, the latest one violet), then the gross / commission rows as white cards.
    @ViewBuilder private func content(_ e: EarningSummary) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            BubuCapsLabel([L("earnings.daily"), L("earnings.weekly"), L("earnings.monthly")][period])
            BubuStageNumber(text: formatDZD(e.netDZD), size: 50)
            Text("\(L("driver.trips")) \(e.tripsCount) \u{00B7} \(L("earnings.online_hours")) \(String(format: "%.1f", e.onlineHours))")
                .bubuText(.caption, color: BubuColor.textSecondary)
        }
        .bubuEnter(0)
        if !e.trips.isEmpty {
            let totals = dailyTotals(e.trips)
            let lastLabel = totals.last?.label
            BubuWhiteCard {
                Chart(totals) { day in
                    BarMark(x: .value(L("earnings.chart.day"), day.label),
                            y: .value(L("earnings.chart.amount"), Double(day.total) * barScale))
                        .foregroundStyle(day.label == lastLabel
                                         ? AnyShapeStyle(LinearGradient(colors: [Color(bubuHex: 0x2B3137), BubuColor.electric],
                                                                        startPoint: .top, endPoint: .bottom))
                                         : AnyShapeStyle(BubuColor.lavender))
                        .cornerRadius(10)
                }
                .chartYScale(domain: 0...Double(max(totals.map(\.total).max() ?? 1, 1)))
                .chartYAxis(.hidden)
                .frame(height: 130)
                .accessibilityLabel(L("earnings.chart.title"))
                .onAppear {
                    if reduceMotion { barScale = 1 } else { withAnimation(BubuMotionKit.surfaceIn.delay(0.15)) { barScale = 1 } }
                }
            }
            .bubuEnter(1)
        }
        // Wallet V3: the platform fee is taken from the prepaid wallet, so no commission line (and no per-ride fee) is shown here.
        valueRow(L("earnings.gross"), formatDZD(e.grossDZD)).bubuEnter(2)
    }

    private func valueRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label).bubuText(.body, color: BubuColor.textSecondary)
            Spacer()
            Text(value).bubuText(.label)
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous).fill(BubuColor.lavender))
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
