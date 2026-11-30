import SwiftUI
import SwiftData

/// MyRides: history from the local SwiftData cache (Available Offline when
/// offline). Each row shows its honest sync state.
struct MyRidesView: View {
    @Query(sort: \StoredRide.createdAt, order: .reverse) private var rides: [StoredRide]
    @EnvironmentObject private var appState: AppState
    @Environment(\.modelContext) private var context

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            List {
                if rides.isEmpty {
                    Text(L("rides.empty")).foregroundStyle(.secondary)
                }
                ForEach(rides) { ride in
                    VStack(alignment: .leading, spacing: 4) {
                        Text("\(ride.pickupName) → \(ride.destinationName)").font(.headline)
                        HStack {
                            Text(formatDZD(ride.fareDZD)).bold()
                            Text(ride.createdAt, style: .date).foregroundStyle(.secondary)
                            Spacer()
                            SyncStateBadge(state: ride.syncState)
                        }
                        .font(.subheadline)
                        if let driver = ride.driverName {
                            Text(driver).font(.subheadline).foregroundStyle(.secondary)
                        }
                        NavigationLink(L("support.title")) {
                            SupportView(referenceId: ride.id)
                        }
                        .font(.subheadline)
                    }
                }
            }
            .refreshable {
                await RideRepository().fetchServerHistory(context: context)
                await ParcelRepository().fetchServerHistory(context: context)
            }
        }
        .navigationTitle(L("rides.title"))
        // (I12) Merge server history on load so a fresh install is not empty.
        .task {
            await RideRepository().fetchServerHistory(context: context)
            await ParcelRepository().fetchServerHistory(context: context)
        }
    }
}

/// Activity: rides + parcels + payments (with receipts) + notifications.
struct ActivityView: View {
    @Query(sort: \StoredRide.createdAt, order: .reverse) private var rides: [StoredRide]
    @Query(sort: \StoredParcel.createdAt, order: .reverse) private var parcels: [StoredParcel]
    @Query(sort: \StoredNotification.createdAt, order: .reverse) private var notifications: [StoredNotification]
    @State private var transactions: [Transaction] = []

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            List {
                Section(L("activity.rides")) {
                    if rides.isEmpty { Text(L("rides.empty")).foregroundStyle(.secondary) }
                    ForEach(rides) { ride in
                        Text("\(ride.pickupName) → \(ride.destinationName) · \(formatDZD(ride.fareDZD))")
                    }
                }
                Section(L("activity.parcels")) {
                    if parcels.isEmpty { Text(L("parcels.empty")).foregroundStyle(.secondary) }
                    ForEach(parcels) { parcel in
                        Text("\(parcel.recipientName) · \(parcel.destinationName) · \(formatDZD(parcel.priceDZD))")
                    }
                }
                Section(L("activity.payments")) {
                    if transactions.isEmpty { Text(L("payments.empty")).foregroundStyle(.secondary) }
                    ForEach(transactions) { transaction in
                        if let paymentId = transaction.paymentId {
                            NavigationLink(L("payment.receipt")) { ReceiptView(paymentId: paymentId) }
                        } else {
                            Text("\(transaction.kind) · \(formatDZD(transaction.amountDZD))")
                        }
                    }
                }
                Section(L("activity.notifications")) {
                    if notifications.isEmpty { Text(L("notifications.empty")).foregroundStyle(.secondary) }
                    ForEach(notifications) { n in
                        VStack(alignment: .leading) {
                            Text(n.title).font(.headline)
                            Text(n.body).font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                }
            }
        }
        .navigationTitle(L("activity.title"))
        .task {
            transactions = (try? await APIClient.shared.payments()) ?? []
        }
    }
}

/// Profile: user info, language shortcut, driver-approval status for drivers.
struct ProfileView: View {
    @EnvironmentObject private var appState: AppState
    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            List {
                if let user = appState.currentUser {
                    Section {
                        Text(user.fullName).font(.title2).bold()
                        Text(user.phone).foregroundStyle(.secondary)
                        Text("★ \(String(format: "%.1f", user.rating))")
                        Text(L("profile.role.\(user.role.rawValue)")).font(.subheadline)
                    }
                    if user.role == .driver {
                        Section(L("driver.approval.title")) {
                            Text(L("driver.approval.approved"))
                        }
                    }
                }
                Section {
                    if let user = appState.currentUser {
                        RatingsListView(targetType: "rider", targetId: user.id)
                    }
                    NavigationLink(L("settings.title")) { SettingsView() }
                    NavigationLink(L("sync.title")) { PendingSyncListView() }
                }
            }
        }
        .navigationTitle(L("profile.title"))
    }
}
