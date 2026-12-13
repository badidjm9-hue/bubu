import SwiftUI
import SwiftData

// P49 My trips · P50 Trip details. History comes from the local SwiftData cache merged with the server
// (`GET /rides`); each row shows its honest sync state. Visual check: NOT VERIFIED (needs macOS).

enum TripFilter: Int, CaseIterable {
    case all = 0, active, completed, cancelled

    var labelKey: String {
        switch self {
        case .all: return "trips.filter.all"
        case .active: return "trips.filter.active"
        case .completed: return "trips.filter.completed"
        case .cancelled: return "trips.filter.cancelled"
        }
    }

    func includes(_ status: RideStatus?) -> Bool {
        guard let status = status else { return self == .all }
        switch self {
        case .all: return true
        case .active: return status.isActive
        case .completed: return status == .completed
        case .cancelled: return status == .cancelled || status == .noDriverFound
        }
    }
}

func rideStatusBadge(_ status: RideStatus?) -> (text: String, status: BubuStatus) {
    guard let status = status else { return (L("ride.status.searching"), .neutral) }
    switch status {
    case .completed: return (L(status.labelKey), .success)
    case .cancelled: return (L(status.labelKey), .burgundy)
    case .noDriverFound: return (L(status.labelKey), .warning)
    default: return (L(status.labelKey), .info)
    }
}

/// Plain value for one history row so the content view needs no SwiftData.
struct TripRowItem: Identifiable {
    let id: UUID
    let route: String
    let fareDZD: Int
    let date: Date
    let status: RideStatus?
    let syncState: SyncState
    let driverName: String?
}

enum MyTripsLoadState { case loading, loaded, offlineCached }

struct MyTripsContent: View {
    let items: [TripRowItem]
    let loadState: MyTripsLoadState
    @Binding var filter: TripFilter
    let onSelect: (UUID) -> Void
    let onBook: () -> Void
    let onRefresh: () -> Void

    private var visible: [TripRowItem] { items.filter { filter.includes($0.status) } }

    var body: some View {
        BubuScreen(title: L("rides.title"), showsBack: false) {
            OfflineBanner()
            BubuSegmentedTabs(tabs: TripFilter.allCases.map { L($0.labelKey) },
                              selected: Binding(get: { filter.rawValue },
                                                set: { filter = TripFilter(rawValue: $0) ?? .all }))
            if loadState == .loading && items.isEmpty {
                SkeletonList(count: 4)
            } else if visible.isEmpty {
                EmptyState(title: L("rides.empty"), message: L("trips.empty_body"),
                           actionTitle: L("home.book_ride"), action: onBook, illustration: "sedan_white")
            } else {
                ForEach(Array(visible.enumerated()), id: \.element.id) { index, item in
                    TripRowCard(item: item, onTap: { onSelect(item.id) })
                        .bubuEnter(index)
                }
            }
        }
    }
}

struct TripRowCard: View {
    let item: TripRowItem
    let onTap: () -> Void

    var body: some View {
        let badge = rideStatusBadge(item.status)
        // Violet board "Mes courses" card: muted date, bold route + violet fare, lime / red status, "›".
        Button(action: onTap) {
            VStack(alignment: .leading, spacing: 4) {
                Text(formatDate(item.date, dateStyle: .medium, timeStyle: .short))
                    .bubuText(.caption, color: BubuColor.textSecondary)
                HStack(alignment: .top) {
                    Text(item.route).bubuText(.label).lineLimit(2)
                    Spacer(minLength: 6)
                    Text(formatDZD(item.fareDZD)).bubuText(.label, color: BubuColor.navy)
                }
                HStack(spacing: 8) {
                    if item.status == .completed {
                        BubuLimeBadge(badge.text, pops: false)
                    } else {
                        StatusBadge(badge.text, status: badge.status)
                    }
                    if item.syncState != .confirmedOnline { SyncStateBadge(state: item.syncState) }
                    Spacer()
                    BubuIcon("chevron_right", size: 16, tint: BubuColor.navy, mirror: true)
                }
                .padding(.top, 2)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
        }
        .buttonStyle(BubuPressStyle())
    }
}

/// My trips wired to the SwiftData cache (`StoredRide`) and the server history merge.
struct MyRidesView: View {
    @Query(sort: \StoredRide.createdAt, order: .reverse) private var rides: [StoredRide]
    @Environment(\.modelContext) private var context
    @State private var filter: TripFilter = .all
    @State private var loadState: MyTripsLoadState = .loading
    @State private var selectedId: UUID?
    @State private var showBook = false

    private var items: [TripRowItem] {
        return rides.map { ride in
            TripRowItem(id: ride.id, route: "\(ride.pickupName) → \(ride.destinationName)", fareDZD: ride.fareDZD,
                        date: ride.createdAt, status: RideStatus(rawValue: ride.statusRaw),
                        syncState: ride.syncState, driverName: ride.driverName)
        }
    }

    var body: some View {
        MyTripsContent(items: items, loadState: loadState, filter: $filter,
                       onSelect: { selectedId = $0 }, onBook: { showBook = true },
                       onRefresh: { Task { await reload() } })
            .navigationDestination(item: $selectedId) { id in
                if let item = items.first(where: { $0.id == id }) {
                    TripDetailsView(item: item)
                }
            }
            .sheet(isPresented: $showBook) { BookRideView() }
            // (I12) Merge server history on load so a fresh install is not empty.
            .task { await reload() }
    }

    private func reload() async {
        await RideRepository().fetchServerHistory(context: context)
        await ParcelRepository().fetchServerHistory(context: context)
        loadState = NetworkMonitor.shared.isOnline ? .loaded : .offlineCached
    }
}

// MARK: - P50 Trip details

struct TripDetailsView: View {
    let item: TripRowItem

    var body: some View {
        let badge = rideStatusBadge(item.status)
        let parts = item.route.components(separatedBy: " → ")
        BubuScreen(title: L("trips.details_title")) {
            // Violet board "Détail course": decorative map (no real positions), route, then the amounts card.
            BubuMapArt(route: .detail)
                .frame(height: 170)
                .clipShape(RoundedRectangle(cornerRadius: 24, style: .continuous))
                .bubuEnter(0)
            BubuRouteCard(pickupTitle: L("ride.pickup"), pickup: parts.first ?? item.route,
                          dropoffTitle: L("ride.destination"), dropoff: parts.count > 1 ? parts[1] : "")
                .bubuEnter(1)
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    if item.status == .completed {
                        BubuLimeBadge(badge.text, pops: false)
                    } else {
                        StatusBadge(badge.text, status: badge.status)
                    }
                    if item.syncState != .confirmedOnline { SyncStateBadge(state: item.syncState) }
                    Spacer()
                }
                detailRow(L("trips.date"), formatDate(item.date, dateStyle: .medium, timeStyle: .short))
                if let driver = item.driverName {
                    detailRow(L("trips.driver"), driver)
                }
                detailRow(L("payment.method"), L("payment.cash"))
                Rectangle().fill(BubuColor.hairline).frame(height: 1)
                HStack {
                    Text(L("ride.fare")).bubuText(.label)
                    Spacer()
                    Text(formatDZD(item.fareDZD))
                        .font(BubuFont.font(size: 18, weight: 800, arabic: false))
                        .foregroundColor(BubuColor.navy)
                }
            }
            .padding(14)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
            .bubuEnter(2)
            NavigationLink {
                SupportView(referenceId: item.id)
            } label: {
                HStack(spacing: 10) {
                    BubuIcon("support", size: 22)
                    Text(L("trips.get_help")).bubuText(.button, color: BubuColor.navy)
                }
                .frame(maxWidth: .infinity, minHeight: 56)
                .glassSurface(Capsule())
            }
            .buttonStyle(BubuPressStyle())
        }
    }

    private func detailRow(_ title: String, _ value: String) -> some View {
        HStack {
            Text(title).bubuText(.body, color: BubuColor.textSecondary)
            Spacer()
            Text(value).bubuText(.label)
        }
    }
}
