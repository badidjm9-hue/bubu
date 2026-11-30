import SwiftUI

/// Earnings: period summary (gross / commission / net) + trip breakdown
/// from `GET /drivers/earnings?period=today|week|month|all`, plus a link to
/// withdrawals. Offline: shows the last cached summary, labelled Available Offline.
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
