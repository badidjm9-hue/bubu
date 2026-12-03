import SwiftUI

/// Driver tabs (names match Android): Dashboard, Requests, Active Trip, Earnings, Profile.
struct DriverTabView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var driverVM = DriverViewModel()
    @State private var selectedTab = 0

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack { DriverDashboardView(onSelectTab: { selectedTab = $0 }) }
                .tabItem { Label(L("tab.dashboard"), systemImage: "gauge") }
                .tag(0)
            NavigationStack { DriverRequestsView() }
                .tabItem { Label(L("tab.requests"), systemImage: "bell") }
                .tag(1)
            NavigationStack { DriverActiveTripView(onGoHome: { selectedTab = 0 }) }
                .tabItem { Label(L("tab.active_trip"), systemImage: "car") }
                .tag(2)
            NavigationStack { EarningsView() }
                .tabItem { Label(L("tab.earnings"), systemImage: "banknote") }
                .tag(3)
            NavigationStack { DriverProfileView() }
                .tabItem { Label(L("tab.profile"), systemImage: "person") }
                .tag(4)
        }
        // Premium board: frosted glass tab bar (Phase 2 `.bubuTabBar()`).
        .bubuTabBar()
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

/// Approval-status colour: green only for approved, burgundy for
/// rejected/suspended, orange for pending/under review.
func approvalColor(_ status: DriverApprovalStatus) -> Color {
    switch status {
    case .approved: return KHERJAColor.success
    case .rejected, .suspended: return KHERJAColor.burgundy
    case .pendingDocuments, .underReview: return KHERJAColor.warning
    }
}

/// DriverDashboard: online/offline toggle, approval status, today's summary.
/// APPROVAL GATE: the Online toggle is disabled until the admin approves
/// the driver — the server also refuses `POST /drivers/online` with 403
/// before approval, so a pending driver can never receive requests.
/// A rejected driver sees the admin's reason here.
struct DriverDashboardView: View {
    var onSelectTab: (Int) -> Void = { _ in }
    @EnvironmentObject private var vm: DriverViewModel
    @State private var appeared = false
    /// D18 figures: real server summaries for today and this week.
    @State private var todayEarnings: EarningSummary?
    @State private var weekEarnings: EarningSummary?

    var body: some View {
        // ScrollView: dashboard content exceeds iPhone SE height at large
        // Dynamic Type; a plain VStack clipped the offline note.
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                // D18 header: "BUBU Driver" + verified pill + real name •
                // rating, with the bell opening the real notifications
                // list (GET /notifications). No hero art on this screen —
                // Stitch D18 leads with the driver identity.
                if let driver = vm.driver {
                    BubuCard {
                        HStack(spacing: 12) {
                            BubuAvatar(name: driver.user.fullName)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(L("driver.dashboard.header")).font(BubuType.section)
                                Text(driver.user.fullName).font(BubuType.body).bold()
                                BubuRatingLabel(rating: driver.user.rating)
                            }
                            Spacer()
                            if vm.approvalStatus == .approved {
                                BubuStatusPill(text: L("driver.profile.verified"),
                                               color: KHERJAColor.success)
                            }
                            NavigationLink { NotificationsView() } label: {
                                Image(systemName: "bell")
                                    .font(.system(size: 20))
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 40, height: 40)
                                    .background(KHERJAColor.softBlue, in: Circle())
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(L("notifications.title"))
                        }
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                }
                // Approval banner: PENDING / under review / rejected reason.
                BubuCard {
                    HStack(spacing: BubuSpacing.inner) {
                        Text(L("driver.approval.\(vm.approvalStatus.rawValue)"))
                            .font(BubuType.section)
                        Spacer()
                        BubuStatusPill(text: L("driver.approval.\(vm.approvalStatus.rawValue)"),
                                       color: approvalColor(vm.approvalStatus))
                    }
                    switch vm.approvalStatus {
                    case .pendingDocuments:
                        Text(L("driver.approval.pending_documents_hint"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        NavigationLink(L("driver.documents.upload")) { DriverDocumentsView() }
                            .buttonStyle(BubuSecondaryButtonStyle())
                    case .underReview:
                        Text(L("driver.approval.under_review_hint"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        NavigationLink(L("driver.verification.title")) { DriverVerificationPendingView() }
                            .buttonStyle(BubuSecondaryButtonStyle())
                    case .rejected:
                        if let reason = vm.driver?.rejectionReason ?? vm.repository.rejectionReason {
                            Text("\(L("driver.approval.rejected_reason")): \(reason)")
                                .font(BubuType.subheadline).foregroundStyle(KHERJAColor.burgundy)
                                .multilineTextAlignment(.center)
                        }
                        NavigationLink(L("driver.documents.upload")) { DriverDocumentsView() }
                            .buttonStyle(BubuSecondaryButtonStyle())
                    case .approved:
                        Text(L("driver.approval.approved_hint"))
                            .font(BubuType.subheadline).foregroundStyle(KHERJAColor.success)
                            .multilineTextAlignment(.center)
                    case .suspended:
                        Text(L("driver.approval.suspended_hint"))
                            .font(BubuType.subheadline).foregroundStyle(KHERJAColor.burgundy)
                            .multilineTextAlignment(.center)
                    }
                }
                .bubuEntrance(index: 0, appeared: appeared)
                // Online / offline: Ink Switch port (UI Moments). The
                // toggle is DISABLED until approved — pending drivers
                // cannot go online. Live MapKit map is on the Active Trip
                // tab; the dashboard stays a summary + quick actions.
                BubuCard {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("driver.online")).font(BubuType.section)
                            Text(vm.isOnline ? L("driver.online.hint") : L("driver.offline_note"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                        Spacer()
                        BubuStatusPill(
                            text: vm.isOnline ? L("driver.status.online") : L("driver.status.offline"),
                            color: vm.isOnline ? KHERJAColor.success : KHERJAColor.secondaryGray)
                        Toggle("", isOn: Binding(
                            get: { vm.isOnline },
                            set: { _ in Task { await vm.toggleOnline() } }))
                            .toggleStyle(BubuInkToggleStyle())
                            .disabled(vm.approvalStatus != .approved)
                            .labelsHidden()
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                if vm.approvalStatus != .approved {
                    Text(L("driver.online.not_approved"))
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                if let onlineError = vm.onlineError {
                    BubuFeedbackView(state: .error, message: onlineError)
                }
                // D18 earnings summary — ALL figures real, from
                // GET /drivers/earnings (today + week). No invented
                // "3,250 DZD" / "18,400 DZD" totals: with no completed
                // trips the cards show 0 DZD, honestly.
                BubuCard {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(L("driver.dashboard.today_earnings"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                        Text(formatDZD(todayEarnings?.netDZD ?? 0)).font(BubuType.screenTitle)
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    Divider()
                    HStack(spacing: BubuSpacing.inner) {
                        earningsStat(label: L("driver.dashboard.week_earnings"),
                                     value: formatDZD(weekEarnings?.netDZD ?? 0))
                        Divider().frame(height: 32)
                        earningsStat(label: L("driver.trips"),
                                     value: "\(weekEarnings?.tripsCount ?? 0)")
                        Divider().frame(height: 32)
                        earningsStat(label: L("driver.dashboard.commission"),
                                     value: formatDZD(weekEarnings?.commissionDZD ?? 0))
                    }
                }
                .bubuEntrance(index: 2, appeared: appeared)
                if let driver = vm.driver {
                    BubuCard {
                        HStack(spacing: BubuSpacing.inner) {
                            BubuAvatar(name: driver.user.fullName, size: 40)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(driver.user.fullName).font(BubuType.body).bold()
                                Text(driver.vehicle.map { "\($0.displayName) · \($0.plateNumber)" } ?? L("driver.no_vehicle"))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            Spacer()
                            BubuRatingLabel(rating: driver.user.rating)
                        }
                    }
                    .bubuEntrance(index: 2, appeared: appeared)
                }
                // Quick tiles (D18): real counts, real destinations.
                // "Deliveries" (food + parcels) lives under Requests
                // (tab 1); "My Balance" opens the real withdrawal screen.
                LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())],
                          spacing: BubuSpacing.cardGap) {
                    quickTile(systemImage: "bell.fill",
                              title: L("driver.dashboard.requests"),
                              subtitle: "\(vm.repository.requests.count) \(L("driver.dashboard.nearby"))",
                              tint: KHERJAColor.royalBlue) { onSelectTab(1) }
                    quickTile(systemImage: "shippingbox.fill",
                              title: L("driver.dashboard.deliveries"),
                              subtitle: L("driver.dashboard.deliveries_sub"),
                              tint: KHERJAColor.burgundy) { onSelectTab(1) }
                    NavigationLink { WithdrawalView() } label: {
                        tileContent(systemImage: "banknote.fill",
                                    title: L("driver.dashboard.balance"),
                                    subtitle: L("driver.dashboard.balance_sub"),
                                    tint: KHERJAColor.royalBlue)
                    }
                    .buttonStyle(.plain)
                    quickTile(systemImage: "person.fill", title: L("tab.profile"),
                              subtitle: nil,
                              tint: KHERJAColor.darkNavy) { onSelectTab(4) }
                }
                .bubuEntrance(index: 3, appeared: appeared)
                // D18 "Open Map": the live map lives on the Active Trip tab.
                BubuSecondaryButton(label: L("driver.dashboard.open_map")) { onSelectTab(2) }
                    .bubuEntrance(index: 4, appeared: appeared)
                // Board: "Find Requests" — the one primary action.
                BubuPrimaryButton(label: L("driver.dashboard.find_requests")) { onSelectTab(1) }
                    .disabled(vm.approvalStatus != .approved)
                    .bubuEntrance(index: 4, appeared: appeared)
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.dashboard_title"))
        .task {
            await vm.refresh()
            todayEarnings = try? await APIClient.shared.earnings(period: "today")
            weekEarnings = try? await APIClient.shared.earnings(period: "week")
        }
        .onAppear { appeared = true }
    }

    /// One D18 earnings stat (Weekly / Rides / Commission).
    private func earningsStat(label: String, value: String) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label).font(BubuType.caption).foregroundStyle(.secondary)
            Text(value).font(BubuType.body).bold()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func quickTile(systemImage: String, title: String, subtitle: String?,
                           tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            tileContent(systemImage: systemImage, title: title, subtitle: subtitle, tint: tint)
        }
        .buttonStyle(.plain)
    }

    private func tileContent(systemImage: String, title: String, subtitle: String?,
                            tint: Color) -> some View {
        BubuCard {
            VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                Image(systemName: systemImage)
                    .font(.system(size: 20))
                    .foregroundStyle(tint)
                    .frame(width: 40, height: 40)
                    .background(tint.opacity(0.12), in: RoundedRectangle(cornerRadius: 10))
                Text(title).font(BubuType.body).bold().lineLimit(2)
                if let subtitle {
                    Text(subtitle).font(BubuType.caption).foregroundStyle(.secondary)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

struct DriverProfileView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @EnvironmentObject private var appState: AppState
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                // D63 header: real name / phone / rating / trips, verified
                // pill only when the admin actually approved the driver.
                if let driver = vm.driver {
                    BubuCard {
                        HStack(spacing: 12) {
                            BubuAvatar(name: driver.user.fullName)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(driver.user.fullName).font(BubuType.title)
                                Text(driver.user.phone).font(BubuType.body)
                                    .foregroundStyle(.secondary)
                                BubuRatingLabel(rating: driver.user.rating)
                                Text("\(driver.totalTrips) \(L("driver.trips"))")
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            Spacer()
                        }
                        if vm.approvalStatus == .approved {
                            BubuStatusPill(text: L("driver.profile.verified"),
                                           color: KHERJAColor.success)
                        }
                        DriverRatingsView(targetId: driver.id)
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                } else {
                    Text(L("driver.profile.loading")).foregroundStyle(.secondary)
                }
                // D63 rows — every row is a real destination.
                VStack(spacing: BubuSpacing.cardGap) {
                    profileRow(systemImage: "car.fill",
                               title: L("driver.profile.vehicle_details"),
                               subtitle: vm.driver?.vehicle.map { "\($0.displayName) · \($0.plateNumber)" }
                                   ?? L("driver.no_vehicle")) {
                        DriverVehicleDetailsView()
                    }
                    profileRow(systemImage: "doc.text.fill",
                               title: L("driver.documents.title"),
                               subtitle: L("driver.approval.\(vm.approvalStatus.rawValue)")) {
                        DriverDocumentsView()
                    }
                    profileRow(systemImage: "banknote.fill",
                               title: L("driver.profile.commission"),
                               subtitle: L("driver.profile.commission_sub")) {
                        CommissionDashboardView()
                    }
                    profileRow(systemImage: "globe",
                               title: L("driver.profile.language_support"),
                               subtitle: L("driver.profile.language_support_sub")) {
                        DriverLanguageSupportView()
                    }
                    profileRow(systemImage: "antenna.radiowaves.left.and.right",
                               title: L("driver.profile.offline_mesh"),
                               subtitle: L("driver.profile.offline_mesh_sub")) {
                        DriverOfflineMeshView()
                    }
                    profileRow(systemImage: "gearshape",
                               title: L("settings.title"),
                               subtitle: nil) {
                        SettingsView()
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                BubuDestructiveButton(label: L("settings.sign_out")) { appState.signOut() }
                    .bubuEntrance(index: 2, appeared: appeared)
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("profile.title"))
        .onAppear { appeared = true }
    }

    private func profileRow<Destination: View>(systemImage: String, title: String,
                                               subtitle: String?,
                                               @ViewBuilder destination: () -> Destination) -> some View {
        NavigationLink(destination: destination) {
            BubuCard {
                HStack(spacing: 12) {
                    Image(systemName: systemImage)
                        .font(.system(size: 20))
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .frame(width: 40, height: 40)
                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(title).font(.system(size: 15, weight: .semibold))
                            .foregroundStyle(KHERJAColor.ink)
                        if let subtitle {
                            Text(subtitle).font(BubuType.subheadline)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(.secondary)
                }
                .frame(minHeight: 56)
            }
        }
        .buttonStyle(.plain)
    }
}

/// D65 — Vehicle Details (Stitch).
///
/// Real registered vehicle (make/model/year/color/plate), the real
/// approved documents from the server, and the service modes that follow
/// from the vehicle type (car → car rides + PIN parcels; moto → moto food
/// + PIN parcels). "Update Vehicle Info" opens an editor that saves with
/// the real `PATCH /drivers/me`.
struct DriverVehicleDetailsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var showEdit = false
    @State private var appeared = false

    private var vehicle: Vehicle? { vm.driver?.vehicle }

    private var serviceModes: [(key: String, systemImage: String)] {
        if vehicle?.type == .motorcycle {
            return [("driver.vehicle.mode_moto_food", "bicycle"),
                    ("driver.vehicle.mode_parcel", "shippingbox.fill")]
        }
        return [("driver.vehicle.mode_car", "car.fill"),
                ("driver.vehicle.mode_parcel", "shippingbox.fill")]
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if let vehicle {
                    BubuCard {
                        VStack(alignment: .leading, spacing: 6) {
                            Text(vehicle.displayName).font(BubuType.screenTitle)
                            Text("\(vehicle.color) · \(vehicle.year == 0 ? "—" : "\(vehicle.year)")")
                                .font(BubuType.body).foregroundStyle(.secondary)
                            Text(vehicle.plateNumber).font(BubuType.title).bold()
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Text(vehicle.type == .car ? L("vehicle.car") : L("vehicle.motorcycle"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                } else {
                    BubuCard {
                        Text(L("driver.no_vehicle")).foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                }
                BubuSectionHeader(text: L("driver.vehicle.approved_docs"))
                if vm.repository.documents.isEmpty {
                    BubuCard {
                        Text(L("driver.documents.missing")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(vm.repository.documents) { doc in
                        BubuCard {
                            HStack {
                                Text(L("driver.documents.\(doc.kind.rawValue)")).font(BubuType.body)
                                Spacer()
                                BubuStatusPill(text: L("driver.documents.status.\(doc.status.rawValue)"),
                                               color: doc.status == .approved ? KHERJAColor.success
                                                   : doc.status == .rejected ? KHERJAColor.burgundy
                                                   : KHERJAColor.warning)
                            }
                        }
                    }
                }
                BubuSectionHeader(text: L("driver.vehicle.service_modes"))
                ForEach(serviceModes, id: \.key) { mode in
                    BubuCard {
                        HStack(spacing: 12) {
                            Image(systemName: mode.systemImage)
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Text(L(mode.key)).font(BubuType.body)
                            Spacer()
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundStyle(KHERJAColor.success)
                        }
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                BubuSecondaryButton(label: L("driver.vehicle.update")) { showEdit = true }
                    .disabled(vehicle == nil)
                    .bubuEntrance(index: 2, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.vehicle.title"))
        .task { await vm.repository.refreshDocuments() }
        .onAppear { appeared = true }
        .sheet(isPresented: $showEdit) {
            if let vehicle {
                DriverVehicleEditSheet(vehicle: vehicle) { updated in
                    Task {
                        if await vm.updateVehicle(updated) {
                            await vm.refresh()
                        }
                    }
                }
            }
        }
    }
}

/// Vehicle editor sheet (D65): the same fields as registration, saved
/// with the real `PATCH /drivers/me`.
private struct DriverVehicleEditSheet: View {
    var vehicle: Vehicle
    var onSave: (Vehicle) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var make: String
    @State private var model: String
    @State private var year: String
    @State private var color: String
    @State private var plate: String
    @State private var type: VehicleType

    init(vehicle: Vehicle, onSave: @escaping (Vehicle) -> Void) {
        self.vehicle = vehicle
        self.onSave = onSave
        _make = State(initialValue: vehicle.make)
        _model = State(initialValue: vehicle.model)
        _year = State(initialValue: vehicle.year == 0 ? "" : "\(vehicle.year)")
        _color = State(initialValue: vehicle.color)
        _plate = State(initialValue: vehicle.plateNumber)
        _type = State(initialValue: vehicle.type)
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    Picker(L("ride.vehicle"), selection: $type) {
                        Text(L("vehicle.car")).tag(VehicleType.car)
                        Text(L("vehicle.motorcycle")).tag(VehicleType.motorcycle)
                    }
                    .pickerStyle(.segmented)
                    BubuCard {
                        TextField(L("driver.vehicle_make"), text: $make)
                            .textFieldStyle(BubuTextFieldStyle())
                        TextField(L("driver.vehicle_model"), text: $model)
                            .textFieldStyle(BubuTextFieldStyle())
                        TextField(L("driver.vehicle_year"), text: $year)
                            .keyboardType(.numberPad).textFieldStyle(BubuTextFieldStyle())
                        TextField(L("driver.vehicle_color"), text: $color)
                            .textFieldStyle(BubuTextFieldStyle())
                        TextField(L("driver.vehicle_plate"), text: $plate)
                            .textFieldStyle(BubuTextFieldStyle())
                    }
                    BubuPrimaryButton(label: L("driver.vehicle.save")) {
                        let updated = Vehicle(id: vehicle.id, type: type, make: make,
                                              model: model, color: color, plateNumber: plate,
                                              year: Int(year) ?? 0)
                        onSave(updated)
                        dismiss()
                    }
                    .disabled(make.isEmpty || model.isEmpty)
                }
                .padding(BubuSpacing.screen)
            }
            .bubuScreenBackground()
            .navigationTitle(L("driver.vehicle.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(L("bubu.chat.close")) { dismiss() }
                }
            }
        }
    }
}

/// D68 — Language & Support (Stitch, driver side).
///
/// Language rows switch the real app language (same mechanism as
/// Settings); the FAQ answers are real (commission is auto-deducted, PIN
/// handover, document renewal via the documents screen); "Chat with
/// Driver Support" opens the real BUBU chat; there is no published
/// Algiers dispatch phone number, so the call row is replaced by a real
/// support-ticket link (see report).
struct DriverLanguageSupportView: View {
    @EnvironmentObject private var settings: SettingsViewModel
    @State private var expandedFAQ: String? = nil
    @State private var showChat = false
    @State private var appeared = false

    private var faqTopics: [(key: String, question: String, answer: String)] {
        [
            ("commission", L("driver.support.faq_commission_q"), L("driver.support.faq_commission_a")),
            ("pin", L("driver.support.faq_pin_q"), L("driver.support.faq_pin_a")),
            ("docs", L("driver.support.faq_docs_q"), L("driver.support.faq_docs_a")),
        ]
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuSectionHeader(text: L("driver.support.language"))
                VStack(spacing: BubuSpacing.cardGap) {
                    ForEach(Language.allCases) { lang in
                        Button {
                            settings.language = lang
                            Task { await settings.syncToServer() }
                        } label: {
                            HStack(spacing: 12) {
                                Text(lang.rawValue.uppercased())
                                    .font(.system(size: 15, weight: .bold))
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 40, height: 40)
                                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                Text(lang.displayName)
                                    .font(.system(size: 17, weight: .semibold))
                                    .foregroundStyle(KHERJAColor.ink)
                                Spacer()
                                if settings.language == lang {
                                    Image(systemName: "checkmark.circle.fill")
                                        .foregroundStyle(KHERJAColor.royalBlue)
                                }
                            }
                            .padding(BubuSpacing.screen)
                            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                                .stroke(settings.language == lang ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray,
                                        lineWidth: settings.language == lang ? 2 : 1))
                            .bubuSoftShadow()
                        }
                        .buttonStyle(.plain)
                    }
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuSectionHeader(text: L("support.faq.title"))
                VStack(spacing: BubuSpacing.cardGap) {
                    ForEach(faqTopics, id: \.key) { topic in
                        BubuCard {
                            Button {
                                withAnimation { expandedFAQ = expandedFAQ == topic.key ? nil : topic.key }
                            } label: {
                                HStack {
                                    Text(topic.question).font(BubuType.body).bold()
                                        .multilineTextAlignment(.leading)
                                    Spacer()
                                    Image(systemName: "chevron.right")
                                        .rotationEffect(.degrees(expandedFAQ == topic.key ? 90 : 0))
                                        .foregroundStyle(.secondary)
                                }
                            }
                            .buttonStyle(.plain)
                            if expandedFAQ == topic.key {
                                Text(topic.answer).font(BubuType.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                BubuPrimaryButton(label: L("driver.support.chat")) { showChat = true }
                    .bubuEntrance(index: 2, appeared: appeared)
                NavigationLink(L("driver.support.ticket")) { SupportView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 3, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.support.title"))
        .onAppear { appeared = true }
        .sheet(isPresented: $showChat) {
            BubuChatView(language: settings.language)
                .environmentObject(settings)
        }
    }
}
