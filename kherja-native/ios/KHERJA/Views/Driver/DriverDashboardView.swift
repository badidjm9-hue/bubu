import SwiftUI
import MapKit

// D18 Driver home · D19 Online · D20 Offline · D21 Driver map · driver tab shell.
// Stateless `DriverDashboardContent` + `DriverDashboardView` wired to DriverViewModel.
// NOT VERIFIED (needs macOS): never compiled or rendered here.

/// Pushed destinations from the dashboard quick actions.
enum DriverRoute: Hashable {
    case requests, deliveries, documents, commission, pay, map, notifications, activeTrip, history
}

/// Driver tabs: Home · My Trips · Earnings · Profile (requests/deliveries live on the dashboard quick actions).
struct DriverTabView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var driverVM = DriverViewModel()
    @State private var selectedTab = "home"

    var body: some View {
        let pages: [BubuTabPage] = [
            BubuTabPage(item: BubuNavItem(key: "home", label: L("tab.home"), icon: "home"),
                        content: AnyView(NavigationStack {
                            DriverDashboardView(onSelectTab: { selectedTab = $0 })
                        })),
            BubuTabPage(item: BubuNavItem(key: "trips", label: L("tab.my_trips"), icon: "trips"),
                        content: AnyView(NavigationStack { DriverTripsView() })),
            BubuTabPage(item: BubuNavItem(key: "earnings", label: L("tab.earnings"), icon: "earnings"),
                        content: AnyView(NavigationStack { DriverEarningsView() })),
            BubuTabPage(item: BubuNavItem(key: "profile", label: L("tab.profile"), icon: "profile"),
                        content: AnyView(NavigationStack { DriverProfileView() })),
        ]
        BubuTabShell(pages: pages, selected: $selectedTab)
            .environmentObject(driverVM)
            .onChange(of: appState.pendingDeepLink) { _, link in
                if let link { routeDeepLink(link) }
            }
            .onAppear {
                if let link = appState.pendingDeepLink { routeDeepLink(link) }
            }
    }

    /// Deep links: ride / parcel go to My Trips, bubu opens the chat sheet.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride, .parcel: selectedTab = "trips"
        case .bubu: appState.openBubuChat = true
        }
        appState.pendingDeepLink = nil
    }
}

// MARK: - Stateless content

struct DriverDashboardState {
    var name: String = ""
    var isOnline: Bool = false
    var approval: DriverApprovalStatus = .pendingDocuments
    var rejectionReason: String? = nil
    var todayNet: Int? = nil
    var commission: DriverCommissionSummary.State = .none
    var overdueDZD: Double = 0
    var outstandingDZD: Double = 0
    var nextDueDate: String? = nil
    var rideRequests: Int = 0
    var deliveryRequests: Int = 0
    var unreadNotifications: Int = 0
    var activeTripTitle: String? = nil
    var onlineError: String? = nil
    var toggling: Bool = false
    var isOffline: Bool = false
}

struct DriverDashboardActions {
    var onToggleOnline: () -> Void = {}
    var onOpen: (DriverRoute) -> Void = { _ in }
    var onSelectTab: (String) -> Void = { _ in }
}

struct DriverDashboardContent: View {
    let state: DriverDashboardState
    let actions: DriverDashboardActions

    private var canGoOnline: Bool {
        state.approval == .approved && (state.isOnline || state.commission != .overdueBlocked)
    }

    var body: some View {
        BubuBackground {
            GeometryReader { geo in
                ZStack(alignment: .top) {
                    ScrollView {
                        VStack(spacing: 16) {
                            header
                            VStack(spacing: 16) {
                                banners
                                tiles
                                if let trip = state.activeTripTitle {
                                    GlassListRow(title: L("driver.dash.active_trip"), subtitle: trip, icon: "ride",
                                                 showChevron: true, onTap: { actions.onOpen(.activeTrip) })
                                }
                                GlassListRow(title: L("driver.dash.map"), subtitle: L("driver.dash.map_sub"), icon: "map_pin",
                                             showChevron: true, onTap: { actions.onOpen(.map) })
                                BubuHeroCard(title: L("driver.dash.hero_title"), subtitle: nil,
                                             illustration: "photo_driver_banner_car", height: 150)
                            }
                            .padding(.horizontal, BubuSpace.screen)
                        }
                        .padding(.bottom, 24)
                    }
                    // Navy strip behind the status bar so the header reads as one block.
                    VStack(spacing: 0) {
                        BubuColor.navy.frame(height: geo.safeAreaInsets.top)
                        Spacer()
                    }
                    .ignoresSafeArea(edges: .top)
                    .allowsHitTesting(false)
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    private var header: some View {
        BubuNavyHeader {
            HStack {
                HStack(spacing: 0) {
                    Text("B").bubuText(.title, color: BubuColor.blueSoft)
                    Text("UBU").bubuText(.title, color: .white)
                    Text(" " + L("driver.dash.brand_suffix")).bubuText(.bodyLg, color: Color.white.opacity(0.9))
                }
                Spacer()
                GlassIconButton("notifications", badge: state.unreadNotifications,
                                accessibilityText: L("notifications.title")) { actions.onOpen(.notifications) }
            }
            BubuEarningsCard(label: L("driver.dash.today_earnings"),
                             amount: state.todayNet.map { formatDZD($0) } ?? "—")
            BubuGoOnlinePill(title: state.isOnline ? L("driver.dash.go_offline") : L("driver.dash.go_online"),
                             isOnline: state.isOnline, loading: state.toggling, enabled: canGoOnline,
                             action: actions.onToggleOnline)
            if let error = state.onlineError {
                Text(error).bubuText(.bodySm, color: Color.white).multilineTextAlignment(.leading)
            } else if state.approval == .approved {
                Text(state.isOnline ? L("driver.dash.online_hint") : L("driver.offline_note"))
                    .bubuText(.bodySm, color: Color.white.opacity(0.85))
            }
        }
    }

    @ViewBuilder private var banners: some View {
        if state.isOffline {
            OfflineBanner()
        }
        switch state.approval {
        case .approved:
            EmptyView()
        case .pendingDocuments:
            BubuNoticeBanner(text: L("driver.approval.pending_documents_hint"), status: .warning, icon: "documents",
                             actionTitle: L("driver.documents.upload"), action: { actions.onOpen(.documents) })
        case .underReview:
            BubuNoticeBanner(text: L("driver.approval.under_review_hint"), status: .info, icon: "pending_review",
                             actionTitle: L("driver.dash.view_status"), action: { actions.onOpen(.documents) })
        case .rejected:
            BubuNoticeBanner(text: [L("driver.approval.rejected_hint"), state.rejectionReason].compactMap { $0 }.joined(separator: "\n"),
                             status: .danger, icon: "rejected_doc",
                             actionTitle: L("driver.documents.upload"), action: { actions.onOpen(.documents) })
        case .suspended:
            BubuNoticeBanner(text: L("driver.approval.suspended_hint"), status: .danger, icon: "warning")
        }
        switch state.commission {
        case .overdueBlocked:
            BubuNoticeBanner(text: String(format: L("driver.commission.blocked_banner_amount"), formatDZD(state.overdueDZD)),
                             status: .danger, icon: "payment_due",
                             actionTitle: L("driver.commission.pay_now"), action: { actions.onOpen(.pay) })
        case .due:
            BubuNoticeBanner(text: String(format: L("driver.commission.due_banner"), formatDZD(state.outstandingDZD),
                                          BubuServerDate.short(state.nextDueDate)),
                             status: .warning, icon: "payment_due",
                             actionTitle: L("driver.commission.view"), action: { actions.onOpen(.commission) })
        case .pendingReview:
            BubuNoticeBanner(text: L("driver.commission.pending_banner"), status: .info, icon: "pending_review",
                             actionTitle: L("driver.commission.view"), action: { actions.onOpen(.commission) })
        case .none:
            EmptyView()
        }
    }

    private var tiles: some View {
        let columns = [GridItem(.flexible(), spacing: 14), GridItem(.flexible(), spacing: 14)]
        return LazyVGrid(columns: columns, spacing: 14) {
            DriverActionTile(icon: "ride_requests", title: L("driver.dash.ride_requests"), badge: state.rideRequests) {
                actions.onOpen(.requests)
            }
            DriverActionTile(icon: "deliveries", title: L("driver.dash.deliveries"), badge: state.deliveryRequests) {
                actions.onOpen(.deliveries)
            }
            DriverActionTile(icon: "wallet", title: L("driver.dash.my_balance")) { actions.onSelectTab("earnings") }
            DriverActionTile(icon: "profile", title: L("tab.profile")) { actions.onSelectTab("profile") }
        }
    }
}

// MARK: - Wired view

struct DriverDashboardView: View {
    var onSelectTab: (String) -> Void = { _ in }
    @EnvironmentObject private var vm: DriverViewModel
    @EnvironmentObject private var appState: AppState
    @StateObject private var supportVM = SupportViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var route: DriverRoute?
    @State private var toggling = false

    private var state: DriverDashboardState {
        let rides = vm.queue.filter { $0.kind == "ride" }.count
        let deliveries = vm.queue.filter { $0.kind != "ride" }.count
        var s = DriverDashboardState()
        s.name = vm.driver?.user.fullName ?? appState.currentUser?.fullName ?? ""
        s.isOnline = vm.isOnline
        s.approval = vm.approvalStatus
        s.rejectionReason = vm.driver?.rejectionReason ?? vm.repository.rejectionReason
        s.todayNet = vm.todayNet
        s.commission = vm.commission?.state ?? (vm.commissionBlocked ? .overdueBlocked : .none)
        s.overdueDZD = vm.commission?.overdueDZD ?? vm.overdueDZD
        s.outstandingDZD = vm.commission?.outstandingDZD ?? 0
        s.nextDueDate = vm.commission?.nextDueDate
        s.rideRequests = rides
        s.deliveryRequests = deliveries
        s.unreadNotifications = supportVM.unreadCount
        if let ride = vm.activeRide {
            s.activeTripTitle = "\(ride.pickup.name) → \(ride.destination.name)"
        } else if let parcel = vm.activeParcel {
            s.activeTripTitle = parcel.recipientName
        } else if let goods = vm.activeGoods {
            s.activeTripTitle = goods.dropoffAddress
        }
        s.onlineError = vm.onlineError
        s.toggling = toggling
        s.isOffline = !monitor.isOnline
        return s
    }

    var body: some View {
        DriverDashboardContent(
            state: state,
            actions: DriverDashboardActions(
                onToggleOnline: {
                    toggling = true
                    Task { await vm.toggleOnline(); toggling = false }
                },
                onOpen: { route = $0 },
                onSelectTab: onSelectTab))
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .requests: DriverRequestsView()
            case .deliveries: DriverDeliveriesView()
            case .documents: DriverDocumentsView()
            case .commission: DriverCommissionDashboardView()
            case .pay: DriverCommissionPayView()
            case .map: DriverMapView()
            case .notifications: NotificationsView()
            case .activeTrip: DriverActiveTripView()
            case .history: DriverTripsView(showsBack: true)
            }
        }
        .task {
            await vm.refresh()
            await supportVM.refreshNotifications()
        }
    }
}

// MARK: - D21 Driver map

/// Dedicated map: the driver's own position (MapKit user annotation). Location posting is owned by
/// `DriverViewModel.toggleOnline()` (POST /drivers/location while online).
struct DriverMapView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var position = MapCameraPosition.userLocation(
        fallback: .region(MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: 36.7538, longitude: 3.0588),
                                             span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08))))

    var body: some View {
        BubuScreen(title: L("driver.dash.map"), subtitle: vm.isOnline ? L("driver.dash.online_hint") : L("driver.offline_note"),
                   scrolls: false) {
            ZStack(alignment: .bottom) {
                Map(position: $position) {
                    UserAnnotation()
                }
                .mapControls { MapUserLocationButton(); MapCompass() }
                .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
                .padding(.horizontal, BubuSpace.screen)
                GlassCard(padding: 12) {
                    HStack(spacing: 10) {
                        Circle().fill(vm.isOnline ? BubuColor.success : BubuColor.textTertiary).frame(width: 12, height: 12)
                        Text(vm.isOnline ? L("driver.map.online") : L("driver.map.offline")).bubuText(.label)
                        Spacer()
                    }
                }
                .padding(.horizontal, BubuSpace.screen + 8)
                .padding(.bottom, 16)
            }
        }
    }
}
