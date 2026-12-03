import SwiftUI

/// FindingDriver: shown after booking. If the ride is Pending Synchronization
/// (offline), it says so plainly — no driver is being matched yet.
/// While negotiating, the driver offers list is shown (accept / counter
/// with your price); once an offer is accepted, `AgreedView` shows the
/// final fare and the trip starts.
///
/// Premium restyle (Phase 3): searching radar art, glass status pills,
/// BubuCard driver card with avatar + star rating, Call/Message as
/// compact primary/secondary pills, burgundy destructive Cancel.
struct FindingDriverView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var showActiveTrip = false
    @State private var showAgreed = false
    /// Set when "View trip" is tapped inside AgreedView: the agreed
    /// sheet dismisses first, then the trip opens — one tap total
    /// (Phase 3 fix (b): the old code only dismissed the sheet and the
    /// user had to tap "View trip" a second time).
    @State private var pendingShowTrip = false

    var body: some View {
        // ScrollView: the negotiation list + counter field can exceed a
        // small screen (and the sheet has no other scroll container).
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                OfflineBanner()
                if let ride = vm.currentRide {
                    SyncStateBadge(state: ride.syncState)
                    if let error = vm.errorMessage {
                        BubuFeedbackView(state: .error, message: error)
                    }
                    switch ride.syncState {
                    case .pendingSync:
                        Text(L("ride.waiting_sync")).font(BubuType.section)
                            .multilineTextAlignment(.center)
                        Text(L("ride.waiting_sync.detail")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                        // Download Ring port (UI Moments): pending-sync progress.
                        BubuDownloadRing(progress: 0.5)
                    case .syncFailed:
                        Text(L("ride.sync_failed")).foregroundStyle(KHERJAColor.error)
                            .multilineTextAlignment(.center)
                        BubuPrimaryButton(label: L("common.retry")) {
                            Task {
                                await vm.bookRide(riderId: ride.riderId, context: context)
                            }
                        }
                    default:
                        if ride.status.isNegotiating {
                            // Searching art: `bubu_searching_radar` when the
                            // parallel assets builder has delivered it,
                            // otherwise the car hero (BubuSafeImage).
                            BubuSafeImage(name: "bubu_searching_radar")
                                .scaledToFit()
                                .frame(height: 140)
                                .accessibilityHidden(true)
                            Text(L("ride.finding_driver")).font(BubuType.section)
                                .multilineTextAlignment(.center)
                            // Tide Progress port (UI Moments): rising wave
                            // while searching for a driver.
                            BubuTideProgress()
                            Text("\(formatDZD(ride.offeredFareDZD)) · \(ride.pickup.name) → \(ride.destination.name)")
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                            NegotiationView()
                        } else if let agreed = vm.agreedFare {
                            Text(L("negotiation.agreed_title")).font(BubuType.section)
                            Text(formatDZD(agreed)).font(.largeTitle).bold()
                                .foregroundStyle(KHERJAColor.royalBlue)
                            BubuPrimaryButton(label: L("ride.view_trip")) { showActiveTrip = true }
                        } else {
                            ProgressView()
                            Text(L("ride.finding_driver")).font(BubuType.section)
                                .multilineTextAlignment(.center)
                            Text("\(formatDZD(ride.fareDZD)) · \(ride.pickup.name) → \(ride.destination.name)")
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                        }
                    }
                if let driver = ride.driver {
                    DriverCard(driver: driver)
                    BubuPrimaryButton(label: L("ride.view_trip")) { showActiveTrip = true }
                }
                BubuDestructiveButton(label: L("ride.cancel")) {
                    Task { await vm.cancelRide(context: context); dismiss() }
                }
            } else {
                ProgressView(); Text(L("ride.finding_driver"))
            }
            Spacer()
            }
        }
        .padding(BubuSpacing.screen)
        .bubuScreenBackground()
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
        .sheet(isPresented: $showAgreed) {
            AgreedView(onViewTrip: { pendingShowTrip = true })
        }
        .onChange(of: vm.agreedFare) { _, fare in
            if fare != nil { showAgreed = true }
        }
        .onChange(of: showAgreed) { _, agreed in
            // The agreed sheet just dismissed after "View trip" — open
            // the trip now, so one tap is enough (fix (b)).
            if !agreed && pendingShowTrip {
                pendingShowTrip = false
                showActiveTrip = true
            }
        }
    }
}

/// Driver found card (board): avatar with initials, name, vehicle +
/// plate, star rating, Call / Message. Driver identity comes from the
/// server — Ahmed B. / Toyota Corolla (4.9, plate 12345 112 16).
struct DriverCard: View {
    var driver: Driver
    @EnvironmentObject private var appState: AppState

    var body: some View {
        BubuCard {
            HStack(spacing: 12) {
                BubuAvatar(name: driver.user.fullName)
                VStack(alignment: .leading, spacing: 2) {
                    Text(driver.user.fullName).font(BubuType.section)
                    Text(driver.vehicle.map { "\($0.displayName) · \($0.plateNumber)" } ?? L("driver.no_vehicle"))
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                    BubuRatingLabel(rating: driver.user.rating)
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
                    .buttonStyle(BubuCompactPrimaryButtonStyle())
                }
                Button {
                    // Message goes to BUBU chat with this ride as context.
                    appState.openBubuChat = true
                } label: {
                    Label(L("ride.message"), systemImage: "message.fill")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(BubuCompactSecondaryButtonStyle())
            }
        }
    }
}
