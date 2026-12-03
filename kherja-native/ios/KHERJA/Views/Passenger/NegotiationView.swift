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
                        Text(formatDZD(offer.fareDZD)).bubuText(.price, color: BubuColor.blue)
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
        GlassCard(strong: true, padding: 14) {
            HStack(spacing: 12) {
                BubuAvatar(name: driver.user.fullName, size: 56)
                VStack(alignment: .leading, spacing: 2) {
                    Text(driver.user.fullName).bubuText(.label).lineLimit(1)
                    HStack(spacing: 4) {
                        BubuIcon("star", size: 14)
                        Text(String(format: "%.1f", driver.user.rating)).bubuText(.bodySm)
                    }
                    Text(driver.vehicle.map { "\($0.displayName) · \($0.plateNumber)" } ?? L("driver.no_vehicle"))
                        .bubuText(.caption).lineLimit(1)
                }
                Spacer(minLength: 6)
                if let phoneURL = URL(string: "tel:\(driver.user.phone.filter { $0.isNumber || $0 == "+" })") {
                    Link(destination: phoneURL) {
                        ZStack {
                            Circle().fill(LinearGradient(colors: [Color.white.opacity(0.97), Color.white.opacity(0.8)],
                                                         startPoint: .top, endPoint: .bottom))
                                .overlay(Circle().strokeBorder(BubuGlassStyle.border, lineWidth: 1))
                            BubuIcon("phone", size: 22)
                        }
                        .frame(width: 44, height: 44)
                    }
                    .accessibilityLabel(L("ride.call"))
                }
                GlassIconButton("chat", accessibilityText: L("ride.message")) {
                    appState.openBubuChat = true
                }
            }
        }
    }
}

// MARK: - P24 Driver found / price agreed

struct DriverFoundContent: View {
    let driver: Driver?
    let agreedFare: Int?
    let route: String
    let onViewTrip: () -> Void

    var body: some View {
        VStack(spacing: 16) {
            SuccessState(title: L("negotiation.agreed_title"), message: route, illustration: "success_burst")
            if let agreedFare = agreedFare {
                GlassCard(strong: true) {
                    VStack(spacing: 4) {
                        Text(L("negotiation.agreed_fare")).bubuText(.caption)
                        Text(formatDZD(agreedFare)).bubuText(.price, color: BubuColor.blue)
                        Text(L("payment.cash_hint")).bubuText(.caption).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            if let driver = driver { DriverCard(driver: driver) }
            BubuButton(L("ride.view_trip"), trailingIcon: "chevron_right", action: onViewTrip)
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
