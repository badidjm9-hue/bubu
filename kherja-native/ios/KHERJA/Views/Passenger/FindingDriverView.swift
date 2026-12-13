import SwiftUI

// P21 Searching for driver · P22 offers · P23 counter-offer response · P24 Driver found · P31 Cancel ride.
// Ride states: searching / offers / pending sync (offline) / sync failed / agreed / no driver / cancelled.
// Visual check: NOT VERIFIED (needs macOS).

enum FindingDriverPhase: Equatable {
    case pendingSync          // offline: request stored locally, NOT sent, no driver is being matched
    case syncFailed           // server rejected / failed: retry
    case searching            // proposed fare sent, no driver offer yet
    case offers               // at least one pending offer / counter-offer
    case agreed               // an offer was accepted
    case noDriver
    case cancelled
}

struct FindingDriverState {
    var phase: FindingDriverPhase
    var route: String
    var proposedFare: Int
    var offers: [RideOffer] = []
    var threads: [DriverOfferThread] = []
    var threadWorkingId: String? = nil
    var threadMessage: String? = nil
    var driver: Driver? = nil
    var agreedFare: Int? = nil
    var errorMessage: String? = nil
    var canPropose: Bool = false
    /// Women-driver option: badge the waiting / offers screen when the request asked for a woman driver.
    var preferFemale: Bool = false
}

struct FindingDriverActions {
    var onClose: () -> Void = {}
    var onCancelRide: () -> Void = {}
    var onRetry: () -> Void = {}
    var onAccept: (RideOffer) -> Void = { _ in }
    var onDecline: (RideOffer) -> Void = { _ in }
    var onPropose: (Int) -> Void = { _ in }
    var onRefresh: () -> Void = {}
    var onViewTrip: () -> Void = {}
    var onThreadAccept: (DriverOfferThread) -> Void = { _ in }
    var onThreadCounter: (DriverOfferThread, Int) -> Void = { _, _ in }
    var onThreadReject: (DriverOfferThread) -> Void = { _ in }
}

/// Stateless P21–P24/P31 content.
struct FindingDriverContent: View {
    let state: FindingDriverState
    let actions: FindingDriverActions
    @State private var showCancelDialog = false
    /// Offer → trip: shared namespace for the accepted fare (DriverThreadCard → DriverFoundContent).
    @Namespace private var fareNamespace
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var title: String {
        switch state.phase {
        case .agreed: return L("negotiation.agreed_title")
        default: return L("ride.finding_title")
        }
    }

    var body: some View {
        BubuScreen(title: title, showsBack: false, trailingIcon: "close", trailingLabel: L("common.close"),
                   onTrailing: actions.onClose) {
            OfflineBanner()
            if state.preferFemale, state.phase == .searching || state.phase == .offers {
                HStack { WomanDriverBadge(); Spacer() }
            }
            if let error = state.errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
            switch state.phase {
            case .pendingSync: pendingSync
            case .syncFailed: syncFailed
            case .searching: searching
            case .offers: offers
            case .agreed:
                DriverFoundContent(driver: state.driver, agreedFare: state.agreedFare, route: state.route,
                                   fareNamespace: fareNamespace, onViewTrip: actions.onViewTrip)
                    .transition(.opacity)
            case .noDriver:
                EmptyState(title: L("ride.status.no_driver_found"), message: L("ride.no_driver_body"),
                           actionTitle: L("common.retry"), action: actions.onRetry, illustration: "empty_box")
            case .cancelled:
                EmptyState(title: L("ride.status.cancelled"), actionTitle: L("common.done"),
                           action: actions.onClose, illustration: "empty_box")
            }
            if showsCancel {
                BubuButton(L("ride.cancel"), style: .destructive) { showCancelDialog = true }
            }
        }
        .animation(reduceMotion ? nil : BubuMotionKit.surfaceIn, value: state.phase)
        .bubuDialog(isPresented: $showCancelDialog, title: L("ride.cancel.confirm_title"),
                    message: L("ride.cancel.confirm_body"), icon: "cancellation",
                    confirmTitle: L("ride.cancel"), dismissTitle: L("ride.cancel.keep"), destructive: true,
                    onConfirm: actions.onCancelRide)
    }

    private var showsCancel: Bool {
        switch state.phase {
        case .agreed, .cancelled, .noDriver: return false
        default: return true
        }
    }

    // P21 searching
    @ViewBuilder private var searching: some View {
        GlassCard(strong: true) {
            VStack(spacing: 14) {
                SearchPulse().bubuPopIn()
                Text(L("ride.finding_driver")).bubuText(.heading).multilineTextAlignment(.center).bubuEnter(0)
                Text(state.route).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                    .bubuEnter(1)
                AmountPill(text: formatDZD(state.proposedFare), positive: true)
                    .bubuPriceTransition(state.proposedFare)
                    .bubuEnter(2)
                Text(L("negotiation.waiting")).bubuText(.caption).multilineTextAlignment(.center).bubuEnter(3)
            }
            .frame(maxWidth: .infinity)
        }
        threadCards
        NegotiationContent(offers: [], canPropose: state.canPropose, currentFare: state.proposedFare,
                           onAccept: actions.onAccept, onDecline: actions.onDecline,
                           onPropose: actions.onPropose, onRefresh: actions.onRefresh)
    }

    // P22 / P23 offers + response
    @ViewBuilder private var offers: some View {
        GlassCard {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(state.route).bubuText(.label).lineLimit(2)
                    Text(L("negotiation.your_price")).bubuText(.caption)
                }
                Spacer()
                AmountPill(text: formatDZD(state.proposedFare), positive: true)
                    .bubuPriceTransition(state.proposedFare)
            }
        }
        .bubuEnter(0)
        threadCards
        NegotiationContent(offers: state.offers, canPropose: state.canPropose, currentFare: state.proposedFare,
                           onAccept: actions.onAccept, onDecline: actions.onDecline,
                           onPropose: actions.onPropose, onRefresh: actions.onRefresh)
    }

    /// One card per driver (multi-driver negotiation), each with its own Accept / Counter / Reject.
    @ViewBuilder private var threadCards: some View {
        if state.threads.contains(where: { $0.isActive }) {
            DriverThreadsContent(threads: state.threads, workingId: state.threadWorkingId, message: state.threadMessage,
                                 route: state.route, fareNamespace: fareNamespace,
                                 onAccept: actions.onThreadAccept, onCounter: actions.onThreadCounter,
                                 onReject: actions.onThreadReject)
        }
    }

    // Offline: honest "not sent yet"
    @ViewBuilder private var pendingSync: some View {
        GlassCard(strong: true) {
            VStack(spacing: 12) {
                BubuIllustration("route_dots").frame(width: 120, height: 120)
                SyncStateBadge(state: .pendingSync)
                Text(L("ride.waiting_sync")).bubuText(.heading).multilineTextAlignment(.center)
                Text(L("ride.waiting_sync.detail")).bubuText(.body, color: BubuColor.textSecondary)
                    .multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
        }
    }

    @ViewBuilder private var syncFailed: some View {
        ErrorState(title: L("ride.sync_failed"), retryTitle: L("common.retry"), onRetry: actions.onRetry)
    }
}

/// Radar while searching: three soft blue discs ping out from a navy car tile (prototype "Recherche").
/// Reduce Motion: no rings, the tile stays still.
struct SearchPulse: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var expanded = false

    private var period: Double { BubuMotionKit.seconds(BubuMotionSpec.radarPeriodMs) }

    var body: some View {
        ZStack {
            if !reduceMotion {
                ForEach(0..<3, id: \.self) { index in
                    Circle()
                        .fill(BubuColor.blue.opacity(0.14))
                        .overlay(Circle().stroke(BubuColor.blue.opacity(0.40), lineWidth: 1))
                        .scaleEffect(expanded ? 1.0 : 0.2)
                        .opacity(expanded ? 0 : 0.6)
                        .animation(.easeOut(duration: period).repeatForever(autoreverses: false)
                                   .delay(Double(index) * period / 3), value: expanded)
                }
            }
            GlassIconTile("directions_car", size: 64, selected: true)
        }
        .frame(width: 160, height: 160)
        .onAppear { expanded = !reduceMotion }
        .accessibilityHidden(true)
    }
}

// MARK: - Wiring (existing PassengerViewModel)

/// FindingDriver: shown after booking. If the ride is Pending Synchronization (offline) it says so plainly —
/// no driver is being matched yet.
struct FindingDriverView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var showActiveTrip = false

    private var phase: FindingDriverPhase {
        guard let ride = vm.currentRide else { return .cancelled }
        switch ride.syncState {
        case .pendingSync: return .pendingSync
        case .syncFailed: return .syncFailed
        default: break
        }
        if ride.status == .cancelled { return .cancelled }
        if ride.status == .noDriverFound { return .noDriver }
        if ride.status.isNegotiating {
            return (vm.offers.contains(where: { $0.status == .pending }) || vm.threads.contains(where: { $0.isActive })) ? .offers : .searching
        }
        return .agreed
    }

    private var state: FindingDriverState {
        let ride = vm.currentRide
        return FindingDriverState(
            phase: phase,
            route: ride.map { "\($0.pickup.name) → \($0.destination.name)" } ?? "",
            proposedFare: ride?.offeredFareDZD ?? vm.proposedFare,
            offers: vm.offers.filter { $0.status == .pending },
            threads: vm.threads,
            threadWorkingId: vm.workingThreadId,
            threadMessage: vm.threadMessage,
            driver: ride?.driver,
            agreedFare: vm.agreedFare ?? ride?.fareDZD,
            errorMessage: vm.errorMessage,
            canPropose: ride?.status.isNegotiating ?? false,
            preferFemale: ride?.preferFemaleDriver ?? vm.preferFemaleDriver)
    }

    var body: some View {
        FindingDriverContent(
            state: state,
            actions: FindingDriverActions(
                onClose: { dismiss() },
                onCancelRide: {
                    Task {
                        await vm.cancelRide(context: context)
                        dismiss()
                    }
                },
                onRetry: {
                    guard let ride = vm.currentRide else { dismiss(); return }
                    Task { await vm.bookRide(riderId: ride.riderId, context: context) }
                },
                onAccept: { offer in Task { await vm.acceptOffer(offer) } },
                onDecline: { offer in Task { await vm.declineOffer(offer) } },
                onPropose: { fare in Task { await vm.proposePrice(fare) } },
                onRefresh: { Task { await vm.refreshOffers() } },
                onViewTrip: { showActiveTrip = true },
                onThreadAccept: { thread in Task { await vm.acceptThread(thread) } },
                onThreadCounter: { thread, fare in Task { await vm.counterThread(thread, fare: fare) } },
                onThreadReject: { thread in Task { await vm.rejectThread(thread) } }))
        .task { await vm.refreshOffers() }
        // Poll the offers list while negotiating (cancelled when this view disappears).
        .task {
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(2.5))
                guard !Task.isCancelled else { break }
                guard let ride = vm.currentRide, ride.status.isNegotiating,
                      ride.syncState != .pendingSync else { break }
                await vm.refreshOffers()
            }
        }
        .sheet(isPresented: $showActiveTrip) { ActiveTripView() }
    }
}
