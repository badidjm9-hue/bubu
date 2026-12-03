import SwiftUI
import SwiftData

/// MyRides: history from the local SwiftData cache (Available Offline when
/// offline). Each row shows its honest sync state.
///
/// Premium restyle (Phase 3): BubuCard rows on the soft-blue page
/// background instead of plain list rows.
struct MyRidesView: View {
    @Query(sort: \StoredRide.createdAt, order: .reverse) private var rides: [StoredRide]
    @EnvironmentObject private var appState: AppState
    @Environment(\.modelContext) private var context
    @State private var filter: RideFilter = .all

    /// Stitch P49 tabs: Active / Completed / Cancelled, over the REAL
    /// ride history (local cache merged with the server on load).
    enum RideFilter: String, CaseIterable {
        case all, active, completed, cancelled
        var labelKey: String { "rides.filter.\(rawValue)" }
        func matches(_ ride: StoredRide) -> Bool {
            switch self {
            case .all: return true
            case .active:
                return ["searching", "offered", "counter_offered", "accepted",
                        "matched", "driver_en_route", "arrived", "in_progress"]
                    .contains(ride.statusRaw)
            case .completed: return ride.statusRaw == "completed"
            case .cancelled: return ride.statusRaw == "cancelled"
                || ride.statusRaw == "no_driver_found"
            }
        }
    }

    private var filteredRides: [StoredRide] { rides.filter { filter.matches($0) } }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                Picker(L("rides.title"), selection: $filter) {
                    ForEach(RideFilter.allCases, id: \.self) { f in
                        Text(L(f.labelKey)).tag(f)
                    }
                }
                .pickerStyle(.segmented)
                if filteredRides.isEmpty {
                    Text(L("rides.empty")).foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
                ForEach(filteredRides) { ride in
                    BubuCard {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("\(ride.pickupName) → \(ride.destinationName)").font(BubuType.section)
                            HStack {
                                Text(formatDZD(ride.fareDZD)).bold()
                                Text(ride.createdAt, style: .date).foregroundStyle(.secondary)
                                Spacer()
                                SyncStateBadge(state: ride.syncState)
                            }
                            .font(BubuType.subheadline)
                            if let driver = ride.driverName {
                                Text(driver).font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            if ride.statusRaw == "cancelled" {
                                Text(L("rides.cancelled_by"))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            NavigationLink(L("support.title")) {
                                SupportView(referenceId: ride.id)
                            }
                            .font(BubuType.subheadline)
                            .foregroundStyle(KHERJAColor.royalBlue)
                        }
                    }
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("rides.title"))
        .refreshable {
            await RideRepository().fetchServerHistory(context: context)
            await ParcelRepository().fetchServerHistory(context: context)
        }
        // (I12) Merge server history on load so a fresh install is not empty.
        .task {
            await RideRepository().fetchServerHistory(context: context)
            await ParcelRepository().fetchServerHistory(context: context)
        }
    }
}

/// Activity: rides + parcels + payments (with receipts) + notifications.
///
/// Premium restyle (Phase 3): section headers + BubuCard rows.
struct ActivityView: View {
    @Query(sort: \StoredRide.createdAt, order: .reverse) private var rides: [StoredRide]
    @Query(sort: \StoredParcel.createdAt, order: .reverse) private var parcels: [StoredParcel]
    @Query(sort: \StoredNotification.createdAt, order: .reverse) private var notifications: [StoredNotification]
    @State private var transactions: [Transaction] = []

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuSectionHeader(text: L("activity.rides"))
                if rides.isEmpty {
                    Text(L("rides.empty")).foregroundStyle(.secondary)
                }
                ForEach(rides) { ride in
                    BubuCard {
                        Text("\(ride.pickupName) → \(ride.destinationName) · \(formatDZD(ride.fareDZD))")
                            .font(BubuType.body)
                    }
                }
                BubuSectionHeader(text: L("activity.parcels"))
                if parcels.isEmpty {
                    Text(L("parcels.empty")).foregroundStyle(.secondary)
                }
                ForEach(parcels) { parcel in
                    BubuCard {
                        Text("\(parcel.recipientName) · \(parcel.destinationName) · \(formatDZD(parcel.priceDZD))")
                            .font(BubuType.body)
                    }
                }
                BubuSectionHeader(text: L("activity.payments"))
                if transactions.isEmpty {
                    Text(L("payments.empty")).foregroundStyle(.secondary)
                }
                ForEach(transactions) { transaction in
                    if let paymentId = transaction.paymentId {
                        NavigationLink(L("payment.receipt")) { ReceiptView(paymentId: paymentId) }
                            .buttonStyle(BubuSecondaryButtonStyle())
                    } else {
                        BubuCard {
                            Text("\(transaction.kind) · \(formatDZD(transaction.amountDZD))")
                                .font(BubuType.body)
                        }
                    }
                }
                BubuSectionHeader(text: L("activity.notifications"))
                if notifications.isEmpty {
                    Text(L("notifications.empty")).foregroundStyle(.secondary)
                }
                ForEach(notifications) { n in
                    BubuCard {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(n.title).font(BubuType.section)
                            Text(n.body).font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("activity.title"))
        .task {
            transactions = (try? await APIClient.shared.payments()) ?? []
        }
    }
}

/// Profile: user info, language shortcut, driver-approval status for drivers.
///
/// Premium restyle (Phase 3): avatar header card, BubuRatingLabel,
/// BubuListRow navigation.
///
/// Stitch P58: header with name / phone / "Verified Account", then rows
/// My Trips / My Deliveries / My Parcels / Payment Methods / Settings /
/// Help & Support — every row a real navigation, no dead rows.
///
/// Phase 3 fix (a): the approval section used to show
/// `driver.approval.approved` UNCONDITIONALLY for any driver-role user.
/// It now reads the live approval status from DriverViewModel (the same
/// source DriverProfileView uses) — pending / under review / approved /
/// rejected / suspended — with the rejection reason when rejected.
struct ProfileView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var driverVM = DriverViewModel()

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if let user = appState.currentUser {
                    BubuCard {
                        HStack(spacing: 12) {
                            BubuAvatar(name: user.fullName, size: 64)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(user.fullName).font(BubuType.title)
                                Text(user.phone).foregroundStyle(.secondary)
                                // Stitch P58: "Verified Account" (Samira,
                                // +213555123456 — the real signed-in user).
                                Label(L("profile.verified"), systemImage: "checkmark.circle.fill")
                                    .font(BubuType.subheadline)
                                    .foregroundStyle(KHERJAColor.success)
                                BubuRatingLabel(rating: user.rating)
                                Text(L("profile.role.\(user.role.rawValue)"))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                        }
                    }
                    if user.role == .driver {
                        BubuCard {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(L("driver.approval.title")).font(BubuType.section)
                                Text(L("driver.approval.\(driverVM.approvalStatus.rawValue)"))
                                    .font(BubuType.subheadline)
                                    .foregroundStyle(driverVM.approvalStatus == .approved
                                                     ? KHERJAColor.success : KHERJAColor.warning)
                                if driverVM.approvalStatus == .rejected,
                                   let reason = driverVM.driver?.rejectionReason {
                                    Text("\(L("driver.approval.rejected_reason")): \(reason)")
                                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                            }
                        }
                    }
                }
                // Stitch P58 rows (all real destinations).
                NavigationLink(L("rides.title")) { MyRidesView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("profile.my_deliveries")) { DeliveryHomeView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("profile.my_parcels")) { ParcelBookingView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("profile.payment_methods")) { PassengerWalletView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("settings.title")) { SettingsView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("support.title")) { SupportView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("sync.title")) { PendingSyncListView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                if let user = appState.currentUser {
                    BubuCard {
                        RatingsListView(targetType: "rider", targetId: user.id)
                    }
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("profile.title"))
        .task {
            // Load the real approval status (fix (a)) — only matters
            // for driver-role users; harmless for riders.
            if appState.currentUser?.role == .driver {
                await driverVM.refresh()
            }
        }
    }
}

/// Passenger wallet (Stitch P55) — HONEST screen: there is NO
/// wallet-balance API and NO top-up backend, so this screen shows NO
/// invented balance and has NO Top Up button. What it does show:
/// "Rides are paid in cash by default" + cash info, and a transaction
/// history built ONLY from real completed rides, real parcels, and the
/// server's recorded payments (`GET /payments` transactions, each with
/// a receipt link when one exists).
struct PassengerWalletView: View {
    @Query(sort: \StoredRide.createdAt, order: .reverse) private var rides: [StoredRide]
    @Query(sort: \StoredParcel.createdAt, order: .reverse) private var parcels: [StoredParcel]
    @State private var transactions: [Transaction] = []

    private var hasHistory: Bool {
        !rides.isEmpty || !parcels.isEmpty || !transactions.isEmpty
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                // Cash-first: no balance is stored or shown anywhere.
                BubuCard {
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 8) {
                            Image(systemName: "banknote.fill")
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Text(L("wallet.cash_default")).font(BubuType.section)
                        }
                        Text(L("wallet.cash_info_body"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                    }
                }
                BubuSectionHeader(text: L("wallet.cash_info"))
                BubuCard {
                    HStack(spacing: 12) {
                        Image(systemName: "banknote.fill")
                            .foregroundStyle(KHERJAColor.royalBlue)
                            .frame(width: 40, height: 40)
                            .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("payment.cash")).font(BubuType.section)
                            Text(L("wallet.cash_default"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                }
                BubuSectionHeader(text: L("wallet.history"))
                if !hasHistory {
                    Text(L("wallet.empty")).foregroundStyle(.secondary)
                }
                ForEach(rides) { ride in
                    BubuCard {
                        HStack {
                            Image(systemName: "car.fill").foregroundStyle(KHERJAColor.royalBlue)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(L("wallet.ride_payment")).font(BubuType.section)
                                Text(ride.createdAt, style: .date)
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                                Text("\(ride.pickupName) → \(ride.destinationName)")
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text("-\(formatDZD(ride.fareDZD))").font(BubuType.section)
                        }
                    }
                }
                ForEach(parcels) { parcel in
                    BubuCard {
                        HStack {
                            Image(systemName: "shippingbox.fill").foregroundStyle(KHERJAColor.royalBlue)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(L("wallet.parcel_payment")).font(BubuType.section)
                                Text(parcel.createdAt, style: .date)
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                                Text(parcel.recipientName)
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Text("-\(formatDZD(parcel.priceDZD))").font(BubuType.section)
                        }
                    }
                }
                ForEach(transactions) { transaction in
                    BubuCard {
                        HStack {
                            Image(systemName: "receipt.fill").foregroundStyle(KHERJAColor.royalBlue)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(transaction.description ?? transaction.kind)
                                    .font(BubuType.section)
                                if let date = transaction.createdAt {
                                    Text(date, style: .date)
                                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                            }
                            Spacer()
                            Text("-\(formatDZD(transaction.amountDZD))").font(BubuType.section)
                            if let paymentId = transaction.paymentId {
                                NavigationLink(L("payment.receipt")) { ReceiptView(paymentId: paymentId) }
                                    .font(BubuType.subheadline)
                                    .foregroundStyle(KHERJAColor.royalBlue)
                            }
                        }
                    }
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("wallet.title"))
        .task {
            transactions = (try? await APIClient.shared.payments()) ?? []
        }
        .refreshable {
            transactions = (try? await APIClient.shared.payments()) ?? []
        }
    }
}
