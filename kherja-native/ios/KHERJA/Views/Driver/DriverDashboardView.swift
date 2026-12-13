import SwiftUI
import MapKit

// D18 Driver home · D19 Online · D20 Offline · D21 Driver map · driver tab shell.
// Stateless `DriverDashboardContent` + `DriverDashboardView` wired to DriverViewModel.
// NOT VERIFIED (needs macOS): never compiled or rendered here.

/// Pushed destinations from the dashboard quick actions.
enum DriverRoute: Hashable {
    case requests, deliveries, documents, commission, pay, map, notifications, activeTrip, history
    case tomorrow   // BUBU night dispatch: "Tomorrow's rides" + "My accepted rides"
}

/// Driver tabs: Home · My Trips · Earnings · Profile (requests/deliveries live on the dashboard quick actions).
struct DriverTabView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    /// 0 = Tomorrow's rides, 1 = My accepted rides (from a notification / deep link; opens a LIST, never accepts).
    @State private var schedTab: Int?
    /// Commission notification / deep link target (opens a screen only; it never pays or approves anything).
    @State private var commissionTarget: CommissionRoute?
    @StateObject private var driverVM = DriverViewModel()
    @State private var selectedTab = "home"

    var body: some View {
        let pages: [BubuTabPage] = [
            BubuTabPage(item: BubuNavItem(key: "home", label: L("tab.home"), icon: "home"),
                        content: AnyView(NavigationStack {
                            DriverDashboardView(onSelectTab: { selectedTab = $0 })
                        })),
            BubuTabPage(item: BubuNavItem(key: "trips", label: L("tab.my_trips"), icon: "route"),
                        content: AnyView(NavigationStack { DriverTripsView() })),
            BubuTabPage(item: BubuNavItem(key: "earnings", label: L("tab.earnings"), icon: "payments"),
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
            .sheet(isPresented: Binding(get: { schedTab != nil }, set: { if !$0 { schedTab = nil } })) {
                NavigationStack { DriverScheduledView(initialTab: schedTab ?? 0) }
                    .environmentObject(appState)
                    .environmentObject(capabilities)
            }
            .sheet(isPresented: Binding(get: { commissionTarget != nil }, set: { if !$0 { commissionTarget = nil } })) {
                NavigationStack { DriverCommissionDashboardView(initialRoute: commissionTarget) }
                    .environmentObject(driverVM)
                    .environmentObject(appState)
            }
    }

    /// Deep links: ride / parcel go to My Trips, bubu opens the chat sheet.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride, .parcel: selectedTab = "trips"
        case .bubu, .scheduled, .routines: break   // the driver app has no AI chat and no passenger scheduling
        case .driverTomorrow:
            if capabilities.capabilities.nightDispatchVisible { schedTab = 0 }
        case .driverAccepted:
            if capabilities.capabilities.nightDispatchVisible { schedTab = 1 }
        case .driverCommission(let paymentId, let settlementId, let pay):
            if let paymentId { commissionTarget = .payment(paymentId) }
            else if pay { commissionTarget = .pay(settlementId) }
            else if let settlementId { commissionTarget = .settlement(settlementId) }
            else { commissionTarget = .history }
        }
        appState.pendingDeepLink = nil
    }
}

// MARK: - Stateless content

struct DriverDashboardState {
    var name: String = ""
    var rating: Double = 0
    var weeklyNet: Int? = nil
    var weeklyTrips: Int? = nil
    var weeklyCommission: Int? = nil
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
    /// "Tomorrow's rides" banner: hidden when the deployment reports `night_dispatch: false`.
    var showTomorrow: Bool = false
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
            ScrollView {
                VStack(spacing: 0) {
                    header
                    VStack(spacing: BubuSpace.section) {
                        banners
                        if state.showTomorrow && state.approval == .approved {
                            BubuNoticeBanner(text: L("sd.home_banner"), status: .info, icon: "schedule",
                                             actionTitle: L("sd.notif_view"), action: { actions.onOpen(.tomorrow) })
                        }
                        tiles
                        if let trip = state.activeTripTitle {
                            GlassListRow(title: L("driver.dash.active_trip"), subtitle: trip, icon: "ride",
                                         showChevron: true, onTap: { actions.onOpen(.activeTrip) })
                        }
                        mapPreview
                    }
                    .padding(.horizontal, BubuSpace.screen)
                    .padding(.top, BubuSpace.section)
                }
                .padding(.bottom, 24)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    private var ratingLine: String {
        var parts = [L("driver.dash.title")]
        if state.rating > 0 { parts.append(String(format: "%.1f \u{2605}", state.rating)) }
        return parts.filter { !$0.isEmpty }.joined(separator: " \u{2022} ")
    }

    private var greeting: String {
        let hour = Calendar.current.component(.hour, from: Date())
        if hour < 12 { return L("home.greeting.morning") }
        if hour < 18 { return L("home.greeting.afternoon") }
        return L("home.greeting.evening")
    }

    // Violet board "Chauffeur · Tableau de bord": greeting row + bell orb, white "online" card with the lime pulse
    // dot and a violet switch, violet glass "today's earnings" card, then the 2 x 2 tiles.
    private var header: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 10) {
                BubuAvatar(name: state.name, size: 46)
                VStack(alignment: .leading, spacing: 0) {
                    HStack(spacing: 6) {
                        Text(greeting + " " + (state.name.split(separator: " ").first.map(String.init) ?? ""))
                            .font(BubuFont.font(size: 19, weight: 700, arabic: false))
                            .foregroundColor(BubuColor.navy)
                            .lineLimit(1)
                        if state.approval == .approved {
                            BubuIcon("verified", size: 16, tint: BubuColor.navy, filled: true)
                        }
                    }
                    Text(ratingLine).bubuText(.bodySm, color: BubuColor.textSecondary).lineLimit(1)
                }
                Spacer(minLength: 8)
                GlassIconButton("notifications", size: 40, dot: state.unreadNotifications > 0,
                                accessibilityText: L("notifications.title")) { actions.onOpen(.notifications) }
            }
            .bubuHeaderIn()
            onlineCard.bubuEnter(0)
            if let error = state.onlineError {
                Text(error).bubuText(.bodySm, color: BubuColor.danger)
            }
            BubuVioletCard(radius: 24, padding: 18) {
                Text(L("driver.dash.today_earnings")).bubuText(.bodySm, color: BubuOnVioletSoft)
                BubuCountUpText(text: state.todayNet.map { formatDZD($0) } ?? "\u{2014}", style: .displayLg, color: .white)
                    .lineLimit(1).minimumScaleFactor(0.6)
                Text([state.weeklyTrips.map { "\(L("driver.dash.rides")) \($0)" },
                      state.weeklyCommission.map { "\(L("earnings.commission")) \(formatDZD($0))" }]
                        .compactMap { $0 }.joined(separator: " \u{00B7} "))
                    .bubuText(.caption, color: BubuOnVioletSoft)
            }
            .bubuEnter(1)
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.top, 12)
    }

    private var onlineCard: some View {
        Button(action: actions.onToggleOnline) {
            HStack(spacing: 10) {
                BubuOnlineDot(online: state.isOnline)
                VStack(alignment: .leading, spacing: 0) {
                    Text(state.isOnline ? L("driver.status.online") : L("driver.status.offline")).bubuText(.label)
                    Text(state.isOnline ? L("driver.dash.online_hint") : L("driver.offline_note"))
                        .bubuText(.caption, color: BubuColor.textSecondary).lineLimit(2)
                }
                Spacer(minLength: 8)
                if state.toggling {
                    BubuSpinner(color: BubuColor.navy, size: 22)
                } else {
                    ZStack(alignment: state.isOnline ? .trailing : .leading) {
                        Capsule().fill(state.isOnline ? BubuColor.navy : BubuColor.hairline)
                        Circle().fill(Color.white).frame(width: 22, height: 22).padding(3)
                    }
                    .frame(width: 48, height: 28)
                    .animation(BubuMotion.animationsEnabled ? BubuMotionKit.state : nil, value: state.isOnline)
                }
            }
            .padding(14)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
            .opacity(canGoOnline ? 1 : 0.6)
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!canGoOnline || state.toggling)
        .accessibilityLabel(state.isOnline ? L("driver.dash.go_offline") : L("driver.dash.go_online"))
    }

    private var mapPreview: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        return Button(action: { actions.onOpen(.map) }) {
            ZStack(alignment: .bottom) {
                Map(initialPosition: .userLocation(fallback: .automatic)) { UserAnnotation() }
                    .allowsHitTesting(false)
                    .frame(height: 144)
                LinearGradient(colors: [BubuColor.navyDeep.opacity(0.95), BubuColor.navyDeep.opacity(0.6), .clear],
                               startPoint: .bottom, endPoint: .top)
                    .frame(height: 144)
                    .allowsHitTesting(false)
                HStack(alignment: .bottom) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(L("driver.dash.map")).bubuText(.labelMd, color: .white)
                        Text(L("driver.dash.map_sub")).bubuText(.bodySm, color: Color.white.opacity(0.9)).lineLimit(2)
                    }
                    Spacer(minLength: 8)
                    HStack(spacing: 6) {
                        BubuIcon("navigation", size: 16, tint: BubuColor.navy)
                        Text(L("driver.dash.open_map")).bubuText(.labelSm)
                    }
                    .padding(.horizontal, 12).padding(.vertical, 6)
                    .background(Capsule().fill(Color.white))
                }
                .padding(16)
                .frame(height: 144, alignment: .bottom)
            }
            .frame(height: 144)
            .clipShape(shape)
            .overlay(shape.strokeBorder(Color.white, lineWidth: 1))
            .shadow(color: BubuColor.shadowNavy.opacity(0.10), radius: 16, x: 0, y: 12)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L("driver.dash.map"))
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
        let columns = [GridItem(.flexible(), spacing: 12), GridItem(.flexible(), spacing: 12)]
        return LazyVGrid(columns: columns, spacing: 12) {
            DriverActionTile(icon: "directions_car", title: L("driver.dash.ride_requests"),
                             subtitle: String(format: L("driver.dash.nearby"), state.rideRequests),
                             subtitleColor: BubuColor.navy, badge: 0) { actions.onOpen(.requests) }
                .bubuEnter(2)
            // Delivery / parcel / food courier jobs are not part of the first release (LaunchConfig.delivery).
            if LaunchConfig.delivery {
                DriverActionTile(icon: "two_wheeler", title: L("driver.dash.deliveries"),
                                 subtitle: L("driver.dash.deliveries_sub"),
                                 iconBackground: BubuColor.lightBurgundy, iconColor: BubuColor.burgundy) { actions.onOpen(.deliveries) }
            }
            DriverActionTile(icon: "account_balance_wallet", title: L("driver.dash.my_balance"),
                             subtitle: L("driver.dash.settlements"),
                             iconBackground: BubuColor.surfaceContainer, iconColor: BubuColor.navy) { actions.onOpen(.commission) }
                .bubuEnter(3)
            DriverActionTile(icon: "badge", title: L("tab.profile"),
                             subtitle: state.approval == .approved ? L("driver.dash.docs_verified") : L(state.approval.labelKey),
                             subtitleColor: state.approval == .approved ? BubuColor.success : BubuColor.textSecondary,
                             iconBackground: BubuColor.surfaceContainer, iconColor: BubuColor.navy) { actions.onSelectTab("profile") }
                .bubuEnter(4)
        }
    }
}

// MARK: - Wired view

struct DriverDashboardView: View {
    var onSelectTab: (String) -> Void = { _ in }
    @EnvironmentObject private var vm: DriverViewModel
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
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
        s.rating = vm.driver?.user.rating ?? 0
        if let week = vm.repository.earnings, week.period == "week" {
            s.weeklyNet = week.netDZD
            s.weeklyTrips = week.tripsCount
            s.weeklyCommission = week.commissionDZD
        }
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
        s.showTomorrow = capabilities.capabilities.nightDispatchVisible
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
            case .tomorrow: DriverScheduledView()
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
