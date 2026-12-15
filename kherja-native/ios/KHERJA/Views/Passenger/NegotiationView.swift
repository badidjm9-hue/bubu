import SwiftUI

// P22 Driver counter-offer · P23 Counter-offer response · P24 Driver found.
// Fare negotiation: the passenger proposes → the driver accepts or counter-offers → the passenger responds
// (accept / decline / propose a new price). Nothing is "booked" until an offer is accepted.
// Visual check: NOT VERIFIED (needs macOS).

// MARK: - Offer card (P22)

/// One pending offer / counter-offer with Accept and Decline.
struct OfferRow: View {
    var offer: RideOffer
    var onAccept: () -> Void
    var onDecline: () -> Void

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    GlassIconTile("counteroffer", size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(offer.isDriverCounter ? L("negotiation.driver_counter") : L("negotiation.your_offer"))
                            .bubuText(.caption)
                        Text(formatDZD(offer.fareDZD)).bubuText(.price, color: BubuColor.navy)
                    }
                    Spacer()
                    StatusBadge(offer.isDriverCounter ? L("negotiation.counter_badge") : L("negotiation.pending_badge"),
                                status: offer.isDriverCounter ? .warning : .info)
                }
                // Only a driver's counter-offer can be accepted / declined; the passenger's own pending
                // offer is shown for reference while drivers respond.
                if offer.isDriverCounter {
                    HStack(spacing: 10) {
                        BubuButton(L("negotiation.decline"), style: .glass, height: 48, action: onDecline)
                        BubuButton(L("negotiation.accept"), height: 48, action: onAccept)
                    }
                }
            }
        }
    }
}

// MARK: - Multi-driver thread cards (one card per driver)

/// One driver's negotiation thread: driver identity + rating + vehicle, current price, whose turn it is, countdown,
/// and per-card Accept / Counter / Reject (Accept only when the driver made the last move).
struct DriverThreadCard: View {
    let thread: DriverOfferThread
    var busy: Bool = false
    /// Offer → trip: the fare of the card being accepted flies into the "Price agreed" card (FindingDriverContent).
    var fareNamespace: Namespace.ID? = nil
    var isAccepting: Bool = false
    let onAccept: () -> Void
    let onCounter: (Int) -> Void
    let onReject: () -> Void

    @State private var showCounter = false
    @State private var counterFare = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var statusBadge: (String, BubuStatus) {
        switch thread.status {
        case "driver_accepted": return (L("negotiation.thread.driver_accepted"), .success)
        case "accepted": return (L("negotiation.thread.accepted"), .success)
        case "rejected": return (L("negotiation.thread.rejected"), .danger)
        case "expired": return (L("negotiation.thread.expired"), .neutral)
        case "closed_other_selected", "closed_ride_cancelled": return (L("negotiation.thread.closed"), .neutral)
        default:
            return thread.lastActor == "driver" ? (L("negotiation.thread.your_turn"), .warning)
                                                 : (L("negotiation.thread.waiting_driver"), .info)
        }
    }

    /// p22: a "matched" card (driver agreed to the passenger's price) gets the success outline.
    private var matched: Bool { thread.status == "driver_accepted" }

    @ViewBuilder private var fareText: some View {
        let text = Text(formatDZD(thread.currentFareDZD)).bubuText(.price, color: BubuColor.textPrimary)
            .bubuPriceTransition(thread.currentFareDZD)
        if let ns = fareNamespace, isAccepting {
            text.matchedGeometryEffect(id: "agreed-fare", in: ns)
        } else {
            text
        }
    }

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 14) {
                HStack(alignment: .top, spacing: 12) {
                    BubuAvatar(name: thread.driver?.fullName ?? "?", size: 48)
                    VStack(alignment: .leading, spacing: 2) {
                        HStack(spacing: 4) {
                            Text(thread.driver?.fullName ?? L("negotiation.driver")).bubuText(.label).lineLimit(1)
                            BubuIcon("verified", size: 16, tint: BubuColor.navy, filled: true)
                        }
                        HStack(spacing: 4) {
                            Text(String(format: "%.1f", thread.driver?.averageRating ?? 0)).bubuText(.bodySm)
                            BubuIcon("star", size: 12, tint: BubuColor.star, filled: true)
                            if let trips = thread.driver?.totalTrips, trips > 0 {
                                Text("(\(trips))").bubuText(.bodySm, color: BubuColor.textSecondary)
                            }
                            if let vehicle = thread.driver?.vehicle {
                                Text("\u{2022} \(vehicle.displayName)").bubuText(.bodySm, color: BubuColor.textSecondary)
                                    .lineLimit(1)
                            }
                        }
                        if let plate = thread.driver?.vehicle?.plateNumber {
                            Text(plate).bubuText(.caption, color: BubuColor.navy).lineLimit(1)
                        }
                    }
                    Spacer(minLength: 6)
                    VStack(alignment: .trailing, spacing: 6) {
                        StatusBadge(statusBadge.0, status: statusBadge.1)
                        fareText
                    }
                }
                if thread.isActive {
                    if showCounter {
                        BubuAmountStepper(value: $counterFare, step: 50, minValue: 0)
                            .transition(BubuMotionKit.sheet)
                        BubuButton(String(format: L("negotiation.send_counter"), formatDZD(counterFare)), enabled: counterFare > 0,
                                   loading: busy, height: 48) {
                            onCounter(counterFare)
                            withAnimation(reduceMotion ? nil : BubuMotionKit.surfaceOut) { showCounter = false }
                        }
                    }
                    // p22 action row: Decline · Counter · Accept. Accept is the PASSENGER's final confirmation and only
                    // exists when the driver made the last move (server rule); otherwise the slot says "Waiting".
                    HStack(spacing: 8) {
                        BubuButton(L("negotiation.decline"), style: .destructive, height: 44, action: onReject)
                        if thread.passengerCanCounter {
                            BubuButton(L("negotiation.counter"), style: .glass, height: 44) {
                                counterFare = thread.currentFareDZD
                                withAnimation(reduceMotion ? nil : BubuMotionKit.sheetUp) { showCounter.toggle() }
                            }
                        }
                        if thread.passengerCanAccept {
                            BubuButton(L("negotiation.accept"), loading: busy, height: 44, action: onAccept)
                        } else {
                            BubuButton(L("negotiation.thread.waiting_short"), style: .glass, enabled: false, height: 44) {}
                        }
                    }
                    if thread.lastActor == "passenger" {
                        Text(L("negotiation.thread.waiting_driver_hint")).bubuText(.caption)
                    }
                }
            }
        }
        .overlay(
            RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                .strokeBorder(matched ? BubuColor.success.opacity(0.55) : Color.clear, lineWidth: 2)
        )
        .animation(reduceMotion ? nil : BubuMotionKit.state, value: thread.status)
    }
}

/// Stateless multi-driver block (p22): route summary + one card per driver; cards enter/leave with the list motion.
struct DriverThreadsContent: View {
    let threads: [DriverOfferThread]
    var workingId: String? = nil
    var message: String? = nil
    var route: String? = nil
    var fareNamespace: Namespace.ID? = nil
    let onAccept: (DriverOfferThread) -> Void
    let onCounter: (DriverOfferThread, Int) -> Void
    let onReject: (DriverOfferThread) -> Void

    var body: some View {
        let active = threads.filter { $0.isActive }
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(String(format: L("negotiation.drivers_count"), active.count))
            GlassCard {
                HStack(alignment: .center, spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        if let route = route { Text(route).bubuText(.label).lineLimit(1) }
                        Text(L("negotiation.accept_closes_others")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                    Spacer(minLength: 0)
                }
            }
            if let message = message { BubuNoticeBanner(text: message, status: .warning, icon: "info") }
            ForEach(Array(active.enumerated()), id: \.element.id) { index, thread in
                DriverThreadCard(thread: thread, busy: workingId == thread.id, fareNamespace: fareNamespace,
                                 isAccepting: workingId == thread.id,
                                 onAccept: { onAccept(thread) }, onCounter: { onCounter(thread, $0) },
                                 onReject: { onReject(thread) })
                    .transition(BubuMotionKit.listItem)
                    .bubuEnter(index)
            }
        }
        .bubuListAnimation(value: active.map(\.id))
    }
}

// MARK: - Negotiation block (offers + propose a new price)

/// Stateless negotiation block: pending offers, waiting hint, propose-a-new-price field.
struct NegotiationContent: View {
    let offers: [RideOffer]
    let canPropose: Bool
    let currentFare: Int
    let onAccept: (RideOffer) -> Void
    let onDecline: (RideOffer) -> Void
    let onPropose: (Int) -> Void
    let onRefresh: () -> Void

    @State private var showCounterField = false
    @State private var counterFareText = ""

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            SectionHeader(L("negotiation.title"))
            if offers.isEmpty {
                BubuNoticeBanner(text: L("negotiation.waiting"), status: .info, icon: "clock")
            }
            ForEach(offers) { offer in
                OfferRow(offer: offer, onAccept: { onAccept(offer) }, onDecline: { onDecline(offer) })
            }
            if canPropose {
                if showCounterField {
                    GlassCard {
                        VStack(alignment: .leading, spacing: 12) {
                            BubuTextField("DA", text: $counterFareText, label: L("negotiation.your_price"),
                                          leadingIcon: "cash", keyboard: .numberPad)
                            BubuButton(L("negotiation.send"), enabled: (Int(counterFareText) ?? 0) > 0) {
                                if let fare = Int(counterFareText), fare > 0 {
                                    onPropose(fare)
                                    showCounterField = false
                                    counterFareText = ""
                                }
                            }
                        }
                    }
                } else {
                    BubuButton(L("negotiation.propose_new"), style: .glass) {
                        counterFareText = "\(currentFare)"
                        showCounterField = true
                    }
                }
                BubuTextButton(L("negotiation.refresh"), action: onRefresh)
                    .frame(maxWidth: .infinity)
            }
        }
    }
}

/// Wired negotiation block (existing PassengerViewModel).
struct NegotiationView: View {
    @EnvironmentObject private var vm: PassengerViewModel

    var pendingOffers: [RideOffer] { vm.offers.filter { $0.status == .pending } }

    var body: some View {
        NegotiationContent(
            offers: pendingOffers,
            canPropose: vm.currentRide?.status.isNegotiating ?? false,
            currentFare: vm.proposedFare,
            onAccept: { offer in Task { await vm.acceptOffer(offer) } },
            onDecline: { offer in Task { await vm.declineOffer(offer) } },
            onPropose: { fare in Task { await vm.proposePrice(fare) } },
            onRefresh: { Task { await vm.refreshOffers() } })
    }
}

// MARK: - Driver card (P24 / P25)

/// Driver identity + Call / Message (reference "Yassine Benali — 4.9"). Message opens the BUBU chat with
/// the ride as context (no in-app driver chat backend).
struct DriverCard: View {
    var driver: Driver
    @EnvironmentObject private var appState: AppState

    var body: some View {
        // Board driver card: white card (radius 24), lilac initials disc, name, vehicle · rating, lavender call / message.
        HStack(spacing: 12) {
            BubuAvatar(name: driver.user.fullName, size: 48)
            VStack(alignment: .leading, spacing: 2) {
                Text(driver.user.fullName)
                    .font(BubuFont.font(size: 18, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.ink)
                    .lineLimit(1)
                Text([driver.vehicle.map { "\($0.displayName) · \($0.plateNumber)" } ?? L("driver.no_vehicle"),
                      driver.user.rating > 0 ? String(format: "%.1f \u{2605}", driver.user.rating) : nil]
                        .compactMap { $0 }.joined(separator: " · "))
                    .bubuText(.bodySm).lineLimit(2)
            }
            Spacer(minLength: 6)
            if let phoneURL = URL(string: "tel:\(driver.user.phone.filter { $0.isNumber || $0 == "+" })") {
                Link(destination: phoneURL) {
                    ZStack {
                        Circle().fill(BubuColor.lavender)
                        BubuIcon("call", size: 19, tint: BubuColor.stageDeep)
                    }
                    .frame(width: 42, height: 42)
                    .frame(minWidth: 44, minHeight: 44)
                }
                .accessibilityLabel(L("ride.call"))
            }
            BubuCircleButton("chat", style: .lavender, accessibilityText: L("ride.message")) {
                appState.openBubuChat = true
            }
        }
        .padding(.leading, 16)
        .padding(.trailing, 10)
        .padding(.vertical, 14)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous).fill(Color.white))
        .overlay(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous).strokeBorder(BubuColor.lavender, lineWidth: 1))
    }
}

// MARK: - P24 Driver found / price agreed

struct DriverFoundContent: View {
    let driver: Driver?
    let agreedFare: Int?
    let route: String
    var fareNamespace: Namespace.ID? = nil
    let onViewTrip: () -> Void

    var body: some View {
        VStack(spacing: 16) {
            SuccessState(title: L("negotiation.agreed_title"), message: route, illustration: "success_burst")
            if let agreedFare = agreedFare {
                GlassCard(strong: true) {
                    VStack(spacing: 4) {
                        Text(L("negotiation.agreed_fare")).bubuText(.caption)
                        agreedFareText(agreedFare)
                        Text(L("payment.cash_hint")).bubuText(.caption).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            if let driver = driver { DriverCard(driver: driver).bubuEnter(1) }
            BubuButton(L("ride.view_trip"), trailingIcon: "chevron_right", action: onViewTrip).bubuEnter(2)
        }
        .onAppear { BubuHaptics.success() }
    }

    @ViewBuilder private func agreedFareText(_ fare: Int) -> some View {
        let text = Text(formatDZD(fare)).monospacedDigit().bubuText(.price, color: BubuColor.electric)
        if let ns = fareNamespace {
            text.matchedGeometryEffect(id: "agreed-fare", in: ns)
        } else {
            text
        }
    }
}

/// Agreed: shown after an offer is accepted — final fare, driver, and the step into the live trip.
/// This is the first screen that may call the ride agreed, because the server confirmed the acceptance.
struct AgreedView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        BubuScreen(title: L("negotiation.agreed_title"), showsBack: false) {
            OfflineBanner()
            DriverFoundContent(
                driver: vm.currentRide?.driver,
                agreedFare: vm.agreedFare,
                route: vm.currentRide.map { "\($0.pickup.name) → \($0.destination.name)" } ?? "",
                onViewTrip: { dismiss() })
        }
    }
}
