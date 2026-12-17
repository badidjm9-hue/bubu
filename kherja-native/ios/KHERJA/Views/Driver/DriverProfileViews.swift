import SwiftUI

// D63/D64 profile · D65 edit/vehicle · D66-D67 documents link · D68 vehicle + language · D69-D71 history (My Trips) ·
// D72-D76 notifications / support / settings / security / delete via the shared screens.
// NOT VERIFIED (needs macOS).

// MARK: - My Trips (D69 ride, D70 delivery, D71 parcel history) - GET /drivers/history?kind=

struct DriverTripsView: View {
    var showsBack: Bool = false
    @StateObject private var hvm = DriverHistoryViewModel()
    @State private var segment = 0

    private var kind: String { LaunchConfig.delivery ? ["all", "ride", "goods", "parcel"][segment] : "ride" }

    var body: some View {
        BubuScreen(title: L("tab.my_trips"), showsBack: showsBack) {
            OfflineBanner()
            // Deliveries / parcels filters only exist when that product is in the release (LaunchConfig.delivery).
            if LaunchConfig.delivery {
                BubuSegmentedTabs(tabs: [L("trips.all"), L("trips.rides"), L("trips.deliveries"), L("trips.parcels")], selected: $segment)
            }
            if hvm.isLoading && hvm.items.isEmpty {
                SkeletonList(count: 4)
            } else if hvm.failed {
                ErrorState(title: L("error.generic"), message: L("driver.history.load_failed"),
                           retryTitle: L("common.retry")) { Task { await hvm.load(kind: kind) } }
            } else if hvm.items.isEmpty {
                EmptyState(title: L("driver.history.empty"), illustration: "empty_box")
            } else {
                ForEach(Array(hvm.items.enumerated()), id: \.element.id) { index, item in
                    historyRow(item).bubuEnter(index)
                }
            }
        }
        .onChange(of: segment) { _, _ in Task { await hvm.load(kind: kind) } }
        .task { await hvm.load(kind: kind) }
        .refreshable { await hvm.load(kind: kind) }
    }

    private func icon(_ item: DriverHistoryItem) -> String {
        item.isRide ? "directions_car" : (item.isParcel ? "inventory_2" : (item.kind == "food" ? "restaurant" : "local_shipping"))
    }

    private func historyRow(_ item: DriverHistoryItem) -> some View {
        GlassListRow(title: [item.pickup, item.dropoff].compactMap { $0 }.joined(separator: " \u{2192} "),
                     // Wallet V3: the per-ride fee amount is written nowhere, so the row shows date and time only.
                     subtitle: BubuServerDate.dateTime(item.at),
                     icon: icon(item)) {
            VStack(alignment: .trailing, spacing: 4) {
                Text(formatDZD(item.amountDZD)).bubuText(.priceSm)
                StatusBadge(item.completed ? L("driver.history.completed") : item.status,
                            status: item.completed ? .success : .neutral)
            }
        }
    }
}

// MARK: - Profile (D64)

struct DriverProfileView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @State private var route: Route?
    @State private var showLogout = false

    enum Route: Hashable { case documents, vehicle, wallet, edit, access, withdrawal, notifications, support, settings, delete, ratings, privacy, terms, mesh, sos, contacts }

    private var name: String { vm.driver?.user.fullName ?? appState.currentUser?.fullName ?? "" }

    var body: some View {
        BubuScreen(title: L("tab.profile"), showsBack: false) {
            OfflineBanner()
            VStack(spacing: 8) {
                BubuAvatar(name: name, size: BubuSize.avatarLg)
                Text(name).bubuText(.heading)
                Text(appState.currentUser?.phone ?? "").bubuText(.body, color: BubuColor.textSecondary)
                HStack(spacing: 8) {
                    StatusBadge(L(vm.approvalStatus.labelKey), status: vm.approvalStatus == .approved ? .success : .warning)
                    if let rating = vm.driver?.user.rating, rating > 0 {
                        StatusBadge(String(format: "%.1f \u{2605}", rating), status: .info)
                    }
                    if vm.driver?.womenDriverEligible == true { WomanDriverBadge(driverSide: true) }
                }
            }
            .frame(maxWidth: .infinity)
            // Women-driver option (backend v3): self-declared gender + the honest eligibility truth.
            if capabilities.capabilities.womenOptionAvailable {
                GenderPickerCard(selected: vm.driver?.gender, driverSide: true,
                                 eligible: vm.driver?.womenDriverEligible ?? false,
                                 verified: vm.driver?.genderVerified ?? false) { chosen in
                    Task {
                        if (try? await APIClient.shared.updateDriverGender(chosen)) != nil { await vm.refresh() }
                    }
                }
            }
            GlassListRow(title: L("dp.pe_title"), subtitle: L("dp.pe_row_sub"), icon: "edit", showChevron: true,
                         onTap: { route = .edit })
            GlassListRow(title: L("driver.profile.vehicle"), subtitle: vm.driver?.vehicle.map { "\($0.displayName) \u{2022} \($0.plateNumber)" } ?? L("driver.no_vehicle"),
                         icon: vm.driver?.vehicle?.type == .motorcycle ? "two_wheeler" : "directions_car", showChevron: true,
                         onTap: { route = .vehicle })
            GlassListRow(title: L("driver.documents.title"), subtitle: L(vm.approvalStatus.labelKey), icon: "description",
                         showChevron: true, onTap: { route = .documents })
            GlassListRow(title: L("dp.wallet_card"), subtitle: L("dp.tile_wallet_sub"), icon: "account_balance_wallet",
                         showChevron: true, onTap: { route = .wallet })
            GlassListRow(title: L("dp.acc_row"), subtitle: L("dp.acc_row_sub"), icon: "notifications", showChevron: true,
                         onTap: { route = .access })
            // Withdraw hidden when the deployment does not offer driver withdrawals (backend v3).
            if capabilities.capabilities.withdrawalsAvailable {
                GlassListRow(title: L("withdrawal.title"), icon: "account_balance_wallet", showChevron: true,
                             onTap: { route = .withdrawal })
            }
            // Offline mesh hidden when the deployment reports mesh_sync off.
            if capabilities.capabilities.meshAvailable {
                GlassListRow(title: L("mesh.driver.title"), subtitle: L("mesh.entry_sub"), icon: "bluetooth_searching",
                             showChevron: true, onTap: { route = .mesh })
            }
            GlassListRow(title: L("sos.title"), subtitle: L("sos.entry_sub"), icon: "sos", showChevron: true, onTap: { route = .sos })
            GlassListRow(title: L("sos.contacts.title"), icon: "contacts", showChevron: true, onTap: { route = .contacts })
            GlassListRow(title: L("notifications.title"), icon: "notifications", showChevron: true, onTap: { route = .notifications })
            GlassListRow(title: L("support.title"), icon: "support_agent", showChevron: true, onTap: { route = .support })
            GlassListRow(title: L("settings.title"), subtitle: L("driver.profile.language_sub"), icon: "settings", showChevron: true,
                         onTap: { route = .settings })
            GlassListRow(title: L("legal.privacy_title"), icon: "privacy_tip", showChevron: true, onTap: { route = .privacy })
            GlassListRow(title: L("legal.terms_title"), icon: "description", showChevron: true, onTap: { route = .terms })
            GlassListRow(title: L("account.delete_title"), icon: "delete", showChevron: true, onTap: { route = .delete })
            BubuButton(L("account.logout"), style: .destructive, leadingIcon: "logout") { showLogout = true }
        }
        .bubuDialog(isPresented: $showLogout, title: L("account.logout"), message: L("account.logout_confirm"), icon: "logout",
                    confirmTitle: L("account.logout"), dismissTitle: L("common.cancel"), destructive: true) { appState.signOut() }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .documents: DriverDocumentsView()
            case .vehicle: DriverVehicleView()
            case .wallet: DriverWalletView()
            case .edit: DriverProfileEditView()
            case .access: AccessSetupView()
            case .withdrawal: WithdrawalView()
            case .notifications: NotificationsView()
            case .support: SupportView()
            case .settings: SettingsView()
            case .privacy: PrivacyConsentView(requireAcceptance: false)
            case .terms: TermsView()
            case .delete: DeleteAccountView()
            case .ratings:
                // Ratings of a driver are keyed by the driver-profile id (the id passengers send when they rate).
                if let driverId = vm.driver?.id { DriverRatingsView(targetId: driverId) }
                else { EmptyState(title: L("driver.history.empty"), illustration: "empty_box") }
            case .mesh: DriverMeshHubView()
            case .sos: SOSView()
            case .contacts: EmergencyContactsScreen()
            }
        }
        .task { await vm.refresh() }
    }
}

// MARK: - Vehicle (D65 / D68)

struct DriverVehicleView: View {
    @EnvironmentObject private var vm: DriverViewModel

    var body: some View {
        BubuScreen(title: L("driver.profile.vehicle")) {
            if let v = vm.driver?.vehicle {
                // Violet board "Mon véhicule": the CAR / MOTO art in a lavender glass well.
                ZStack {
                    RadialGradient(colors: [BubuArtColor.glassBottom.opacity(0.55), Color.white.opacity(0.6)],
                                   center: .bottom, startRadius: 0, endRadius: 220)
                    BubuCarDriveIn(type: v.type, width: 220).padding(.vertical, 10)
                }
                .frame(maxWidth: .infinity)
                .glassSurface(RoundedRectangle(cornerRadius: 28, style: .continuous))
                .bubuEnter(0)
                GlassCard {
                    VStack(spacing: 12) {
                        HStack {
                            GlassIconTile(v.type == .motorcycle ? "two_wheeler" : "directions_car", size: BubuSize.iconTile)
                            VStack(alignment: .leading, spacing: 0) {
                                Text(v.displayName).bubuText(.heading)
                                Text(L(v.type.labelKey)).bubuText(.body, color: BubuColor.textSecondary)
                            }
                            Spacer()
                        }
                        BubuKeyValueRow(label: L("vehicle.plate"), value: v.plateNumber)
                        BubuKeyValueRow(label: L("vehicle.color"), value: v.color)
                        BubuKeyValueRow(label: L("vehicle.year"), value: String(v.year))
                    }
                }
            } else {
                EmptyState(title: L("driver.no_vehicle"))
            }
            BubuNoticeBanner(text: L("driver.profile.vehicle_edit_note"), status: .info, icon: "info")
        }
    }
}
