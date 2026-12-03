import SwiftUI

/// BookRide: pickup/destination, car vs motorcycle, fare estimate, and the
/// passenger's proposed price (inDrive-style negotiation). The slider starts
/// at the board starting fare for the picked tier (Economy 320 DA /
/// Comfort 470 DA / Moto 250 DA); the passenger can offer less or more.
/// The ride is created `offered` and drivers accept or counter-offer in
/// FindingDriver.
/// Names match Android (BookRide, FindingDriver, ActiveTrip).
///
/// Premium restyle (Phase 3): white form cards, tier rows as selectable
/// BubuCards with a royal-blue ring, gradient FareCard, BubuPrimaryButton.
struct BookRideView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @EnvironmentObject private var appState: AppState
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var showFindingDriver = false
    /// Board vehicle tiers: Economy / Comfort (both car) / Moto.
    /// Comfort has no separate backend price — it uses the car estimate
    /// at the standard fare in V1 (see `ride.tier.comfort_note`).
    @State private var tier: RideTier = .economy

    enum RideTier: String, CaseIterable {
        case economy, comfort, moto
        var vehicleType: VehicleType { self == .moto ? .motorcycle : .car }
        /// Board reference fares (DA) shown only when no server estimate
        /// is available yet — always labelled as a reference fare.
        var referenceFareDZD: Int {
            switch self { case .economy: return 320; case .comfort: return 470; case .moto: return 250 }
        }
        var referenceEtaMinutes: Int {
            switch self { case .economy: return 4; case .comfort: return 6; case .moto: return 3 }
        }
        var systemImage: String {
            switch self { case .economy: return "car.fill"; case .comfort: return "car.fill"; case .moto: return "bicycle" }
        }
    }

    var body: some View {
        NavigationStack {
            // ScrollView: on iPhone SE / large Dynamic Type the form is
            // taller than the screen; a plain VStack would clip the
            // confirm button with no way to reach it.
            ScrollView {
                VStack(spacing: BubuSpacing.section) {
                OfflineBanner()
                PlaceField(label: L("ride.pickup"), place: $vm.pickup,
                           savedPlaces: savedPlacesVM.places, location: vm.location, isPickup: true)
                PlaceField(label: L("ride.destination"), place: $vm.destination,
                           savedPlaces: savedPlacesVM.places, location: vm.location, isPickup: false)
                // Choose a vehicle (board): Economy / Comfort / Moto.
                // Fare + ETA come from the live server estimate when
                // available; otherwise the board reference fare, labelled.
                VStack(alignment: .leading, spacing: 8) {
                    BubuSectionHeader(text: L("ride.choose_vehicle"))
                    ForEach(RideTier.allCases, id: \.self) { t in
                        let estimate = vm.estimates.first(where: { $0.vehicleType == t.vehicleType })
                        Button {
                            BubuMotion.animate(BubuMotion.spring) {
                                tier = t
                                vm.vehicleType = t.vehicleType
                            }
                            Task { await vm.estimateFare(referenceFareDZD: t.referenceFareDZD) }
                        } label: {
                            HStack(spacing: 12) {
                                Image(systemName: t.systemImage)
                                    .font(.title2).foregroundStyle(KHERJAColor.royalBlue)
                                    .frame(width: 44, height: 44)
                                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(L("ride.tier.\(t.rawValue)")).font(BubuType.section)
                                    Text("\(estimate?.etaMinutes ?? t.referenceEtaMinutes) min")
                                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer()
                                VStack(alignment: .trailing, spacing: 2) {
                                    Text(formatDZD(estimate?.priceDZD ?? t.referenceFareDZD))
                                        .font(BubuType.section)
                                    if estimate == nil {
                                        Text(L("ride.tier.reference")).font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                }
                                Image(systemName: tier == t ? "checkmark.circle.fill" : "circle")
                                    .foregroundStyle(tier == t ? KHERJAColor.royalBlue : .secondary)
                            }
                            .padding()
                            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                                .stroke(tier == t ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray,
                                        lineWidth: tier == t ? 2 : 1))
                            .bubuSoftShadow()
                        }
                        .buttonStyle(.plain)
                    }
                    if tier == .comfort {
                        Text(L("ride.tier.comfort_note")).font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                if let estimate = vm.estimates.first(where: { $0.vehicleType == vm.vehicleType }) {
                    FareCard(estimate: estimate)
                }
                // Proposed price: the passenger names their fare. Drivers
                // see it in FindingDriver and accept or counter-offer.
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text(L("negotiation.your_price")).font(BubuType.section)
                        Spacer()
                        BubuOdometerNumber(value: vm.proposedFare, suffix: " DA")
                            .font(.title3).bold()
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                    Slider(value: Binding(
                        get: { Double(vm.proposedFare) },
                        set: { vm.proposedFare = Int($0) }),
                           in: 100...2000, step: 50)
                    .tint(KHERJAColor.royalBlue)
                    Text(L("negotiation.price_hint")).font(.footnote)
                        .foregroundStyle(.secondary)
                }
                .padding().bubuFormCard()
                Picker(L("payment.method"), selection: $vm.paymentMethod) {
                    Text(L("payment.cash")).tag(Payment.Method.cash)
                    Text(L("payment.digital")).tag(Payment.Method.digital)
                }
                .pickerStyle(.segmented)
                if vm.paymentMethod == .digital {
                    Text(L("payment.digital_placeholder")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
                if let error = vm.errorMessage {
                    BubuFeedbackView(state: .error, message: error)
                }
                BubuPrimaryButton(label: L("ride.confirm"),
                                  action: {
                                      Task {
                                          await vm.bookRide(riderId: appState.currentUser?.id ?? UUID(), context: context)
                                          appState.activeRideId = vm.currentRide?.id.uuidString
                                          // Server-rejected bookings stay on this screen with
                                          // the error above; only open FindingDriver when the
                                          // ride is confirmed or honestly pending sync.
                                          if vm.currentRide?.syncState != .syncFailed { showFindingDriver = true }
                                      }
                                  },
                                  isLoading: vm.phase == .estimating)
                Spacer()
                }
            }
            .padding(BubuSpacing.screen)
            .bubuScreenBackground()
            .navigationTitle(L("ride.book_title"))
            .task {
                await savedPlacesVM.refresh()
                await vm.estimateFare(referenceFareDZD: tier.referenceFareDZD)
            }
            .sheet(isPresented: $showFindingDriver) { FindingDriverView() }
        }
    }
}

/// Editable place field (Phase 2, I7): type an address, pick a saved
/// place, or use GPS for the pickup. The old display-only field is gone.
struct PlaceField: View {
    var label: String
    @Binding var place: Place
    var savedPlaces: [SavedAddress] = []
    var location: LocationService? = nil
    var isPickup = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label).font(BubuType.label).foregroundStyle(.secondary)
            TextField(label, text: Binding(
                get: { place.address },
                set: { place.address = $0; place.name = $0.split(separator: ",").first.map(String.init) ?? $0 }))
                .textFieldStyle(BubuTextFieldStyle())
                .accessibilityLabel(label)
            HStack(spacing: 8) {
                if !savedPlaces.isEmpty {
                    Menu {
                        ForEach(savedPlaces) { saved in
                            Button(saved.name ?? saved.addressText) {
                                place = Place(addressText: saved.addressText)
                                place.latitude = saved.latitude ?? place.latitude
                                place.longitude = saved.longitude ?? place.longitude
                            }
                        }
                    } label: {
                        Label(L("places.saved"), systemImage: "bookmark")
                    }
                    .buttonStyle(BubuCompactSecondaryButtonStyle())
                    .kherjaMinTouchTarget()
                }
                if isPickup, let location {
                    Button {
                        location.requestPermission()
                        location.startUpdating()
                        if let coord = location.lastLocation?.coordinate {
                            place.latitude = coord.latitude
                            place.longitude = coord.longitude
                            place.name = L("ride.gps_pickup")
                            place.address = L("ride.gps_pickup")
                        }
                    } label: {
                        Label(L("ride.use_gps"), systemImage: "location.fill")
                    }
                    .buttonStyle(BubuCompactSecondaryButtonStyle())
                    .kherjaMinTouchTarget()
                    .accessibilityLabel(L("ride.use_gps"))
                    .accessibilityHint(L("ride.gps_pickup"))
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding().bubuFormCard()
    }
}

struct FareCard: View {
    var estimate: FareEstimate
    var body: some View {
        HStack {
            VStack(alignment: .leading) {
                Text(formatDZD(estimate.priceDZD)).font(BubuType.title)
                    .foregroundStyle(KHERJAColor.darkNavy)
                if let min = estimate.fareMinDZD, let max = estimate.fareMaxDZD {
                    // Range: locale-formatted numbers, one "DA" suffix.
                    Text("\(formatDZD(min).replacingOccurrences(of: " DA", with: ""))–\(formatDZD(max))").font(BubuType.subheadline).foregroundStyle(.secondary)
                }
                Text("\(String(format: "%.1f", estimate.distanceKm)) km · \(estimate.etaMinutes) min")
                    .font(BubuType.subheadline).foregroundStyle(.secondary)
            }
            Spacer()
            if !NetworkMonitor.shared.isOnline {
                SyncStateBadge(state: .availableOffline)
            }
        }
        .padding().bubuFormCard()
    }
}
