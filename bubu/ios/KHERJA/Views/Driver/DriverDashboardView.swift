import SwiftUI

/// Driver tabs (names match Android): Dashboard, Requests, Active Trip, Earnings, Profile.
struct DriverTabView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var driverVM = DriverViewModel()
    @State private var selectedTab = 0

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack { DriverDashboardView() }
                .tabItem { Label(L("tab.dashboard"), systemImage: "gauge") }
                .tag(0)
            NavigationStack { DriverRequestsView() }
                .tabItem { Label(L("tab.requests"), systemImage: "bell") }
                .tag(1)
            NavigationStack { DriverActiveTripView() }
                .tabItem { Label(L("tab.active_trip"), systemImage: "car") }
                .tag(2)
            NavigationStack { EarningsView() }
                .tabItem { Label(L("tab.earnings"), systemImage: "banknote") }
                .tag(3)
            NavigationStack { DriverProfileView() }
                .tabItem { Label(L("tab.profile"), systemImage: "person") }
                .tag(4)
        }
        .environmentObject(driverVM)
        .onChange(of: appState.pendingDeepLink) { _, link in
            if let link { routeDeepLink(link) }
        }
        .onAppear {
            if let link = appState.pendingDeepLink { routeDeepLink(link) }
        }
    }

    /// Deep-link routing (Phase 5): ride → Active Trip, parcel → Requests
    /// (which lists parcel requests), bubu → open the BUBU chat sheet.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride: selectedTab = 2
        case .parcel: selectedTab = 1
        case .bubu: appState.openBubuChat = true
        }
        appState.pendingDeepLink = nil
    }
}

/// DriverDashboard: online/offline toggle, approval status, today's summary.
struct DriverDashboardView: View {
    @EnvironmentObject private var vm: DriverViewModel

    var body: some View {
        // ScrollView: dashboard content exceeds iPhone SE height at large
        // Dynamic Type; a plain VStack clipped the offline note.
        ScrollView {
            VStack(spacing: 16) {
                OfflineBanner()
                Toggle(L("driver.online"), isOn: Binding(
                get: { vm.isOnline },
                set: { _ in Task { await vm.toggleOnline() } }))
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
                if let onlineError = vm.onlineError {
                    Text(onlineError).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                        .multilineTextAlignment(.center)
                }
            HStack {
                Text(L("driver.approval.title")).font(.headline)
                Spacer()
                Text(L("driver.approval.\(vm.approvalStatus.rawValue)"))
                    .foregroundStyle(vm.approvalStatus == .approved ? .green : .orange)
            }
            .padding().background(.white, in: RoundedRectangle(cornerRadius: 12)).shadow(radius: 2)
            if let driver = vm.driver {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("driver.today")).font(.headline)
                    Text("\(driver.totalTrips) \(L("driver.trips"))")
                    Text("\(formatDZD(driver.totalEarningsDZD)) \(L("driver.total_earnings"))")
                    Text(driver.vehicle.map { "\($0.displayName) · \($0.plateNumber)" } ?? L("driver.no_vehicle"))
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
            } else {
                Text(L("driver.profile.loading")).font(.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            if !vm.isOnline {
                Text(L("driver.offline_note")).font(.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            Spacer()
            }
        }
        .padding()
        .navigationTitle(L("driver.dashboard_title"))
        .task { await vm.refresh() }
    }
}

struct DriverProfileView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @EnvironmentObject private var appState: AppState
    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            List {
                Section {
                    if let driver = vm.driver {
                        Text(driver.user.fullName).font(.title2).bold()
                        Text(driver.vehicle?.displayName ?? L("driver.no_vehicle")).font(.headline)
                        if let plate = driver.vehicle?.plateNumber {
                            Text(plate).foregroundStyle(.secondary)
                        }
                        Text("★ \(String(format: "%.1f", driver.user.rating))")
                        DriverRatingsView(targetId: driver.id)
                    } else {
                        Text(L("driver.profile.loading")).foregroundStyle(.secondary)
                    }
                }
                Section(L("driver.documents.title")) {
                    NavigationLink(L("driver.documents.upload")) { DriverDocumentsView() }
                    Text(L("driver.approval.\(vm.approvalStatus.rawValue)"))
                        .foregroundStyle(vm.approvalStatus == .approved ? .green : .orange)
                }
                Section {
                    NavigationLink(L("settings.title")) { SettingsView() }
                    Button(L("settings.sign_out"), role: .destructive) { appState.signOut() }
                }
            }
        }
        .navigationTitle(L("profile.title"))
    }
}
