import SwiftUI

/// BookRide: pickup/destination, car vs motorcycle, fare estimate, and the
/// passenger's proposed price (inDrive-style negotiation). The slider starts
/// at the server estimate (850 DA car / 400 DA moto on the reference route);
/// the passenger can offer less or more. The ride is created `offered` and
/// drivers accept or counter-offer in FindingDriver.
/// Names match Android (BookRide, FindingDriver, ActiveTrip).
struct BookRideView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @EnvironmentObject private var appState: AppState
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var showFindingDriver = false

    var body: some View {
        NavigationStack {
            // ScrollView: on iPhone SE / large Dynamic Type the form is
            // taller than the screen; a plain VStack would clip the
            // confirm button with no way to reach it.
            ScrollView {
                VStack(spacing: 16) {
                OfflineBanner()
                PlaceField(label: L("ride.pickup"), place: $vm.pickup,
                           savedPlaces: savedPlacesVM.places, location: vm.location, isPickup: true)
                PlaceField(label: L("ride.destination"), place: $vm.destination,
                           savedPlaces: savedPlacesVM.places, location: vm.location, isPickup: false)
                Picker(L("ride.vehicle"), selection: $vm.vehicleType) {
                    Text(L("vehicle.car")).tag(VehicleType.car)
                    Text(L("vehicle.motorcycle")).tag(VehicleType.motorcycle)
                }
                .pickerStyle(.segmented)
                .onChange(of: vm.vehicleType) { Task { await vm.estimateFare() } }
                if let estimate = vm.estimates.first(where: { $0.vehicleType == vm.vehicleType }) {
                    FareCard(estimate: estimate)
                }
                // Proposed price: the passenger names their fare. Drivers
                // see it in FindingDriver and accept or counter-offer.
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text(L("negotiation.your_price")).font(.headline)
                        Spacer()
                        Text(formatDZD(vm.proposedFare)).font(.title3).bold()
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
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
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
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                        .multilineTextAlignment(.center)
                }
                Button(L("ride.confirm")) {
                    Task {
                        await vm.bookRide(riderId: appState.currentUser?.id ?? UUID(), context: context)
                        appState.activeRideId = vm.currentRide?.id.uuidString
                        // Server-rejected bookings stay on this screen with
                        // the error above; only open FindingDriver when the
                        // ride is confirmed or honestly pending sync.
                        if vm.currentRide?.syncState != .syncFailed { showFindingDriver = true }
                    }
                }
                .kherjaPrimaryButton()
                .disabled(vm.phase == .estimating)
                Spacer()
                }
            }
            .padding()
            .navigationTitle(L("ride.book_title"))
            .task {
                await savedPlacesVM.refresh()
                await vm.estimateFare()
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
            Text(label).font(.caption).foregroundStyle(.secondary)
            TextField(label, text: Binding(
                get: { place.address },
                set: { place.address = $0; place.name = $0.split(separator: ",").first.map(String.init) ?? $0 }))
                .textFieldStyle(.roundedBorder)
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
                    .buttonStyle(.bordered)
                    .controlSize(.small)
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
                    .buttonStyle(.bordered)
                    .controlSize(.small)
                    .kherjaMinTouchTarget()
                    .accessibilityLabel(L("ride.use_gps"))
                    .accessibilityHint(L("ride.gps_pickup"))
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
    }
}

struct FareCard: View {
    var estimate: FareEstimate
    var body: some View {
        HStack {
            VStack(alignment: .leading) {
                Text(formatDZD(estimate.priceDZD)).font(.title2).bold()
                if let min = estimate.fareMinDZD, let max = estimate.fareMaxDZD {
                    // Range: locale-formatted numbers, one "DA" suffix.
                    Text("\(formatDZD(min).replacingOccurrences(of: " DA", with: ""))–\(formatDZD(max))").font(.subheadline).foregroundStyle(.secondary)
                }
                Text("\(String(format: "%.1f", estimate.distanceKm)) km · \(estimate.etaMinutes) min")
                    .font(.subheadline).foregroundStyle(.secondary)
            }
            Spacer()
            if !NetworkMonitor.shared.isOnline {
                SyncStateBadge(state: .availableOffline)
            }
        }
        .padding().background(.white, in: RoundedRectangle(cornerRadius: 12))
        .shadow(radius: 2)
    }
}
