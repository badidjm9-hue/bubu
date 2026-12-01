import SwiftUI

/// FindingDriver: shown after booking. If the ride is Pending Synchronization
/// (offline), it says so plainly — no driver is being matched yet.
/// While negotiating, the driver offers list is shown (accept / counter
/// with your price); once an offer is accepted, `AgreedView` shows the
/// final fare and the trip starts.
struct FindingDriverView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var showActiveTrip = false
    @State private var showAgreed = false

    var body: some View {
        // ScrollView: the negotiation list + counter field can exceed a
        // small screen (and the sheet has no other scroll container).
        ScrollView {
            VStack(spacing: 20) {
                OfflineBanner()
                if let ride = vm.currentRide {
                    SyncStateBadge(state: ride.syncState)
                    if let error = vm.errorMessage {
                        Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                            .multilineTextAlignment(.center)
                    }
                    switch ride.syncState {
                    case .pendingSync:
                        Text(L("ride.waiting_sync")).multilineTextAlignment(.center)
                        Text(L("ride.waiting_sync.detail")).font(.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                        // Download Ring port (UI Moments): pending-sync progress.
                        BubuDownloadRing(progress: 0.5)
                    case .syncFailed:
                        Text(L("ride.sync_failed")).foregroundStyle(KHERJAColor.burgundy)
                            .multilineTextAlignment(.center)
                        Button(L("common.retry")) {
                            Task {
                                await vm.bookRide(riderId: ride.riderId, context: context)
                            }
                        }
                        .kherjaPrimaryButton()
                    default:
                        if ride.status.isNegotiating {
                            Text(L("ride.finding_driver")).multilineTextAlignment(.center)
                            // Tide Progress port (UI Moments): rising wave
                            // while searching for a driver.
                            BubuTideProgress()
                            Text("\(formatDZD(ride.offeredFareDZD)) · \(ride.pickup.name) → \(ride.destination.name)")
                                .font(.subheadline).foregroundStyle(.secondary)
                            NegotiationView()
                        } else if let agreed = vm.agreedFare {
                            Text(L("negotiation.agreed_title")).font(.headline)
                            Text(formatDZD(agreed)).font(.largeTitle).bold()
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Button(L("ride.view_trip")) { showActiveTrip = true }
                                .kherjaPrimaryButton()
                        } else {
                            ProgressView()
                            Text(L("ride.finding_driver")).multilineTextAlignment(.center)
                            Text("\(formatDZD(ride.fareDZD)) · \(ride.pickup.name) → \(ride.destination.name)")
                                .font(.subheadline).foregroundStyle(.secondary)
                        }
                    }
                if let driver = ride.driver {
                    DriverCard(driver: driver)
                    Button(L("ride.view_trip")) { showActiveTrip = true }
                        .kherjaPrimaryButton()
                }
                Button(L("ride.cancel"), role: .destructive) {
                    Task { await vm.cancelRide(context: context); dismiss() }
                }
            } else {
                ProgressView(); Text(L("ride.finding_driver"))
            }
            Spacer()
            }
        }
        .padding()
        .navigationTitle(L("ride.finding_title"))
        .task { await vm.refreshOffers() }
        // Poll the offers list while negotiating (cancelled on leave —
        // the .task is cancelled when this view disappears).
        .task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(5))
                guard !Task.isCancelled else { break }
                guard let ride = vm.currentRide, ride.status.isNegotiating,
                      ride.syncState != .pendingSync else { break }
                await vm.refreshOffers()
            }
        }
        .sheet(isPresented: $showActiveTrip) { ActiveTripView() }
        .sheet(isPresented: $showAgreed) { AgreedView() }
        .onChange(of: vm.agreedFare) { _, fare in
            if fare != nil { showAgreed = true }
        }
    }
}

struct DriverCard: View {
    var driver: Driver
    @EnvironmentObject private var appState: AppState

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Image(systemName: "person.circle.fill").font(.largeTitle)
                    .foregroundStyle(KHERJAColor.royalBlue)
                VStack(alignment: .leading) {
                    Text(driver.user.fullName).font(.headline)
                    Text(driver.vehicle.map { "\($0.displayName) · \($0.plateNumber)" } ?? L("driver.no_vehicle"))
                        .font(.subheadline).foregroundStyle(.secondary)
                    Text("★ \(String(format: "%.1f", driver.user.rating))")
                        .font(.subheadline)
                }
                Spacer()
            }
            // Board "Driver found!": Call / Message the driver.
            HStack(spacing: 12) {
                if let phoneURL = URL(string: "tel:\(driver.user.phone.filter { $0.isNumber || $0 == "+" })") {
                    Link(destination: phoneURL) {
                        Label(L("ride.call"), systemImage: "phone.fill")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent).tint(KHERJAColor.royalBlue)
                    .controlSize(.small)
                }
                Button {
                    // Message goes to BUBU chat with this ride as context.
                    appState.openBubuChat = true
                } label: {
                    Label(L("ride.message"), systemImage: "message.fill")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.bordered).controlSize(.small)
            }
        }
        .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
    }
}
