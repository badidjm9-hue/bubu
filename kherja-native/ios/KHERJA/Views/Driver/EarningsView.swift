import SwiftUI
import Charts

/// Earnings: period summary (gross / commission / net) + trip breakdown
/// from `GET /drivers/earnings?period=today|week|month|all`, plus a link to
/// withdrawals. Offline: shows the last cached summary, labelled Available Offline.
/// The board's bar chart ("48,720 DZD This Month") is drawn from the
/// server trip list, grouped by day — never invented figures.
struct EarningsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var period = "week"

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            Picker(L("earnings.period"), selection: $period) {
                Text(L("earnings.today")).tag("today")
                Text(L("earnings.week")).tag("week")
                Text(L("earnings.month")).tag("month")
                Text(L("earnings.all")).tag("all")
            }
            .pickerStyle(.segmented)
            .onChange(of: period) { Task { await vm.repository.refreshEarnings(period: period) } }
            if let e = vm.repository.earnings {
                EarningRow(label: L("earnings.gross"), amount: e.grossDZD, trips: e.tripsCount)
                EarningRow(label: L("earnings.commission"), amount: e.commissionDZD, trips: nil)
                EarningRow(label: L("earnings.net"), amount: e.netDZD, trips: nil)
                Text("\(L("earnings.online_hours")): \(String(format: "%.1f", e.onlineHours))")
                    .font(.subheadline).foregroundStyle(.secondary)
                // Bar chart (board: "48,720 DZD This Month"): daily totals
                // from the server trip list.
                if !e.trips.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(L("earnings.chart.title")).font(.headline)
                        Chart(dailyTotals(e.trips)) { day in
                            BarMark(
                                x: .value(L("earnings.chart.day"), day.label),
                                y: .value(L("earnings.chart.amount"), day.total)
                            )
                            .foregroundStyle(KHERJAColor.royalBlue)
                        }
                        .frame(height: 160)
                        .chartYAxis { AxisMarks(position: .leading) }
                    }
                    .padding().background(.white, in: RoundedRectangle(cornerRadius: 12))
                    .shadow(radius: 2)
                }
                List(e.trips) { trip in
                    HStack {
                        Text(formatServerDateString(trip.date)).font(.subheadline)
                        Spacer()
                        Text(formatDZD(trip.fareDZD)).bold()
                    }
                }
                .listStyle(.plain)
            } else {
                // No invented figures: offline with no cached summary shows
                // an honest empty state, never demo earnings (Phase 2, I10).
                Text(L("earnings.empty")).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                if !NetworkMonitor.shared.isOnline {
                    Text(L("earnings.offline_cached")).foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
            }
            NavigationLink(L("withdrawal.title")) { WithdrawalView() }
                .buttonStyle(.bordered)
            Spacer()
        }
        .padding()
        .navigationTitle(L("earnings.title"))
        .task { await vm.repository.refreshEarnings(period: period) }
    }
}

struct EarningRow: View {
    var label: String
    var amount: Int
    var trips: Int?
    var body: some View {
        HStack {
            Text(label).font(.headline)
            Spacer()
            if let trips { Text("\(trips) \(L("driver.trips"))").foregroundStyle(.secondary) }
            Text(formatDZD(amount)).bold()
        }
        .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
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
