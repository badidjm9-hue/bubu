import SwiftUI

/// Negotiation (inDrive-style): the list of driver offers / counter-offers
/// on the current ride. The passenger accepts a counter-offer, declines it,
/// or proposes a new price of their own. Nothing here claims a booking —
/// the ride is only agreed once an offer is accepted, and then
/// `AgreedView` shows the final fare.
struct NegotiationView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @State private var counterFareText = ""
    @State private var showCounterField = false

    var pendingOffers: [RideOffer] { vm.offers.filter { $0.status == .pending } }

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(L("negotiation.title")).font(.headline)
            if pendingOffers.isEmpty {
                Text(L("negotiation.waiting")).font(.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.leading)
            }
            ForEach(pendingOffers) { offer in
                OfferRow(offer: offer,
                         onAccept: { Task { await vm.acceptOffer(offer) } },
                         onDecline: { Task { await vm.declineOffer(offer) } })
            }
            if let ride = vm.currentRide, ride.status.isNegotiating {
                if showCounterField {
                    HStack {
                        TextField(L("negotiation.your_price"), text: $counterFareText)
                            .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                        Text("DA").foregroundStyle(.secondary)
                        Button(L("negotiation.send")) {
                            if let fare = Int(counterFareText), fare > 0 {
                                Task { await vm.proposePrice(fare) }
                                showCounterField = false
                                counterFareText = ""
                            }
                        }
                        .kherjaPrimaryButton()
                        .disabled(Int(counterFareText) == nil)
                    }
                } else {
                    Button(L("negotiation.propose_new")) {
                        counterFareText = "\(vm.proposedFare)"
                        showCounterField = true
                    }
                    .buttonStyle(.bordered)
                }
                Button(L("negotiation.refresh")) { Task { await vm.refreshOffers() } }
                    .font(.subheadline)
            }
        }
        .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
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
                .kherjaPrimaryButton()
            Button(L("negotiation.decline"), role: .destructive, action: onDecline)
                .buttonStyle(.bordered)
        }
        .padding(.vertical, 4)
    }
}

/// Agreed: shown after an offer is accepted — final fare, driver, and the
/// step into the live trip. This is the first screen that may call the ride
/// agreed, because the server confirmed the acceptance.
struct AgreedView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            Image(systemName: "checkmark.circle.fill").font(.largeTitle)
                .foregroundStyle(.green)
            Text(L("negotiation.agreed_title")).font(.title2).bold()
            if let fare = vm.agreedFare {
                Text(formatDZD(fare)).font(.largeTitle).bold()
                    .foregroundStyle(KHERJAColor.royalBlue)
            }
            if let ride = vm.currentRide {
                Text("\(ride.pickup.name) → \(ride.destination.name)")
                    .font(.subheadline).foregroundStyle(.secondary)
                if let driver = ride.driver { DriverCard(driver: driver) }
            }
            Button(L("ride.view_trip")) { dismiss() }
                .kherjaPrimaryButton()
            Spacer()
        }
        .padding()
        .navigationTitle(L("negotiation.agreed_title"))
    }
}
