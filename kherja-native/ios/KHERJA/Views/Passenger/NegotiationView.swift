import SwiftUI

/// Negotiation (Stitch P20 Fare Proposal, inDrive-style): route +
/// distance, BUBU Car / BUBU Moto tier picker, the passenger's offered
/// fare with − / + stepper, cash payment, and Submit Offer at the
/// offered fare. The list of driver offers / counter-offers sits below:
/// the passenger accepts a counter-offer, declines it, or proposes a
/// new price of their own. Nothing here claims a booking — the ride is
/// only agreed once an offer is accepted, and then `AgreedView` shows
/// the final fare. The "AI Tip" card is NOT a traffic claim and NOT a
/// dead button: it opens the real BUBU chat for advice on this route.
/// Stitch's "Submit Offer • 850 DZD" is replaced by the passenger's own
/// proposed fare (tier default Economy 320 / Comfort 470 / Moto 250).
///
/// Premium restyle (Phase 3): white form card, offer rows with compact
/// primary Accept / tertiary burgundy Decline, frosted Propose button.
struct NegotiationView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @EnvironmentObject private var appState: AppState

    var pendingOffers: [RideOffer] { vm.offers.filter { $0.status == .pending } }

    /// P20 tier: Car (Economy 320 default) / Moto (250 default).
    private var isMoto: Bool { vm.vehicleType == .motorcycle }

    /// Route distance/duration from the live ride (never invented).
    private var distanceText: String {
        guard let ride = vm.currentRide else { return "" }
        var parts: [String] = []
        if let km = ride.distanceKm { parts.append(String(format: "%.1f km", km)) }
        if let min = ride.durationMinutes { parts.append("~\(min) min") }
        return parts.joined(separator: " • ")
    }

    private func selectTier(moto: Bool) {
        vm.vehicleType = moto ? .motorcycle : .car
        // Reset the offer to the tier's board starting fare; the
        // passenger can still move it with the stepper below.
        vm.proposedFare = moto ? 250 : 320
    }

    var body: some View {
        VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
            Text(L("negotiation.propose_title")).font(BubuType.screenTitle)
            if let ride = vm.currentRide {
                // Route + distance (P20 header: "5.4 km • ~11 min").
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 6) {
                        Image(systemName: "mappin.circle.fill")
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text(ride.pickup.name).font(BubuType.section)
                    }
                    HStack(spacing: 6) {
                        Image(systemName: "location.fill")
                            .foregroundStyle(KHERJAColor.burgundy)
                        Text(ride.destination.name).font(BubuType.section)
                    }
                    if !distanceText.isEmpty {
                        Text(distanceText).font(BubuType.subheadline).foregroundStyle(.secondary)
                    }
                }
                .padding().bubuFormCard()
                // BUBU Car / BUBU Moto (P20 tier picker).
                HStack(spacing: 12) {
                    tierButton(title: L("negotiation.tier_car"), systemImage: "car.fill",
                               selected: !isMoto) { selectTier(moto: false) }
                    tierButton(title: L("negotiation.tier_moto"), systemImage: "bicycle",
                               selected: isMoto) { selectTier(moto: true) }
                }
                // Cash payment (P20: "Cash").
                HStack {
                    Image(systemName: "banknote.fill").foregroundStyle(KHERJAColor.royalBlue)
                    Text(L("payment.cash")).font(BubuType.section)
                    Spacer()
                    Text(L("payment.cash_hint")).font(.footnote).foregroundStyle(.secondary)
                }
                .padding().bubuFormCard()
                // AI Tip card: opens the real BUBU chat — never a dead
                // button, never an invented traffic claim.
                Button { appState.openBubuChat = true } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "sparkles")
                            .foregroundStyle(KHERJAColor.royalBlue)
                            .frame(width: 40, height: 40)
                            .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                        Text(L("negotiation.ai_tip"))
                            .font(BubuType.subheadline).multilineTextAlignment(.leading)
                        Spacer()
                        Image(systemName: "chevron.right").foregroundStyle(.secondary)
                    }
                    .padding()
                    .bubuGlass()
                }
                .buttonStyle(.plain)
                .accessibilityLabel(L("negotiation.ai_tip"))
            }
            // Offered fare stepper (P20: − [fare] +).
            VStack(alignment: .leading, spacing: 8) {
                Text(L("negotiation.your_price")).font(BubuType.section)
                HStack(spacing: 16) {
                    Button {
                        vm.proposedFare = max(100, vm.proposedFare - 10)
                    } label: {
                        Image(systemName: "minus.circle.fill")
                            .font(.title2).foregroundStyle(KHERJAColor.royalBlue)
                    }
                    .buttonStyle(.plain).kherjaMinTouchTarget()
                    .accessibilityLabel(L("negotiation.decrease"))
                    Spacer()
                    BubuOdometerNumber(value: vm.proposedFare, suffix: " DA")
                        .font(.title).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                    Spacer()
                    Button {
                        vm.proposedFare = min(2000, vm.proposedFare + 10)
                    } label: {
                        Image(systemName: "plus.circle.fill")
                            .font(.title2).foregroundStyle(KHERJAColor.royalBlue)
                    }
                    .buttonStyle(.plain).kherjaMinTouchTarget()
                    .accessibilityLabel(L("negotiation.increase"))
                }
                Text(L("negotiation.price_hint")).font(.footnote)
                    .foregroundStyle(.secondary)
            }
            .padding().bubuFormCard()
            BubuPrimaryButton(label: "\(L("negotiation.submit_offer")) • \(formatDZD(vm.proposedFare))") {
                Task { await vm.proposePrice(vm.proposedFare) }
            }
            .disabled(vm.currentRide == nil)
            if let error = vm.errorMessage {
                BubuFeedbackView(state: .error, message: error)
            }
            BubuSectionHeader(text: L("negotiation.title"))
            if pendingOffers.isEmpty {
                Text(L("negotiation.waiting")).font(BubuType.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.leading)
            }
            ForEach(pendingOffers) { offer in
                OfferRow(offer: offer,
                         onAccept: { Task { await vm.acceptOffer(offer) } },
                         onDecline: { Task { await vm.declineOffer(offer) } })
            }
            if let ride = vm.currentRide, ride.status.isNegotiating {
                BubuTextButton(label: L("negotiation.refresh")) {
                    Task { await vm.refreshOffers() }
                }
            }
        }
        .padding().bubuFormCard()
    }

    private func tierButton(title: String, systemImage: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 8) {
                Image(systemName: systemImage).foregroundStyle(KHERJAColor.royalBlue)
                Text(title).font(BubuType.section)
                Spacer()
                Image(systemName: selected ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(selected ? KHERJAColor.royalBlue : .secondary)
            }
            .padding()
            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                .stroke(selected ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray,
                        lineWidth: selected ? 2 : 1))
        }
        .buttonStyle(.plain)
    }
}

struct OfferRow: View {
    var offer: RideOffer
    var onAccept: () -> Void
    var onDecline: () -> Void

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(offer.isDriverCounter ? L("negotiation.driver_counter") : L("negotiation.your_offer"))
                    .font(.caption).foregroundStyle(.secondary)
                Text(formatDZD(offer.fareDZD)).font(.title3).bold()
            }
            Spacer()
            Button(L("negotiation.accept"), action: onAccept)
                .buttonStyle(BubuCompactPrimaryButtonStyle())
            BubuDestructiveTextButton(label: L("negotiation.decline"), action: onDecline)
        }
        .padding(.vertical, 4)
    }
}

/// Agreed: shown after an offer is accepted — final fare, driver, and the
/// step into the live trip. This is the first screen that may call the ride
/// agreed, because the server confirmed the acceptance.
///
/// Phase 3 fix (b): "View trip" used to only dismiss this sheet, so the
/// user had to tap "View trip" again in FindingDriverView. It now calls
/// `onViewTrip` first; FindingDriverView opens ActiveTripView once this
/// sheet is gone — one tap total.
struct AgreedView: View {
    var onViewTrip: (() -> Void)? = nil
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                OfflineBanner()
                Image(systemName: "checkmark.circle.fill").font(.system(size: 56))
                    .foregroundStyle(KHERJAColor.success)
                Text(L("negotiation.agreed_title")).font(BubuType.screenTitle)
                if let fare = vm.agreedFare {
                    Text(formatDZD(fare)).font(.largeTitle).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                }
                if let ride = vm.currentRide {
                    Text("\(ride.pickup.name) → \(ride.destination.name)")
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                    if let driver = ride.driver { DriverCard(driver: driver) }
                }
                BubuPrimaryButton(label: L("ride.view_trip")) {
                    onViewTrip?()
                    dismiss()
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("negotiation.agreed_title"))
    }
}
