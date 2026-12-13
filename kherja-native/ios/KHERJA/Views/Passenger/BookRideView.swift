import SwiftUI
import MapKit

// P15 Ride service selection · P16 Pickup · P17 Destination · P18 Route preview · P19 Vehicle selection ·
// P20 Fare proposal. Glass redesign; BookRideView keeps the existing PassengerViewModel wiring (estimate →
// propose fare → book → FindingDriver). Fare negotiation: the passenger proposes, drivers accept/counter.
// Visual check: NOT VERIFIED (needs macOS).

/// Board vehicle tiers: Economy / Comfort (both car) / Moto. Comfort has no separate backend price.
enum RideTier: String, CaseIterable {
    case economy, comfort, moto

    var vehicleType: VehicleType { self == .moto ? .motorcycle : .car }

    /// Board reference fares (DA) shown ONLY when no server estimate is available — always labelled.
    var referenceFareDZD: Int {
        switch self {
        case .economy: return 320
        case .comfort: return 470
        case .moto: return 250
        }
    }

    var referenceEtaMinutes: Int {
        switch self {
        case .economy: return 4
        case .comfort: return 6
        case .moto: return 3
        }
    }

    var illustration: String {
        switch self {
        case .economy: return "sedan_white"
        case .comfort: return "sedan_blue"
        case .moto: return "scooter_red"
        }
    }
}

enum BookRideStep: Int { case route = 0, vehicle, fare }

struct RideTierRow: Identifiable {
    let tier: RideTier
    var etaMinutes: Int
    var priceDZD: Int
    var isReference: Bool
    var id: String { tier.rawValue }
}

struct BookRideState {
    var tiers: [RideTierRow]
    var selectedTier: RideTier
    var savedPlaces: [SavedAddress] = []
    var fareRange: ClosedRange<Int> = 100...2000
    var distanceText: String? = nil
    var pickupCoordinate: CLLocationCoordinate2D? = nil
    var destinationCoordinate: CLLocationCoordinate2D? = nil
    var isEstimating: Bool = false
    var isOffline: Bool = false
    var isBooking: Bool = false
    var errorMessage: String? = nil
}

struct BookRideActions {
    var onClose: () -> Void = {}
    var onUseGPS: () -> Void = {}
    var onPickSaved: (SavedAddress) -> Void = { _ in }
    var onSelectTier: (RideTier) -> Void = { _ in }
    var onEnterVehicleStep: () -> Void = {}
    var onConfirm: () -> Void = {}
}

struct BookRideContent: View {
    let state: BookRideState
    @Binding var step: BookRideStep
    @Binding var pickupText: String
    @Binding var destinationText: String
    @Binding var fare: Int
    @Binding var payment: Payment.Method
    let actions: BookRideActions
    /// Women-driver option (backend v3): shown only for a female profile when the capability is on.
    var showWomenToggle: Bool = false
    var womenPreference: Binding<Bool> = .constant(false)

    private var canContinueFromRoute: Bool {
        return !pickupText.trimmingCharacters(in: .whitespaces).isEmpty
            && !destinationText.trimmingCharacters(in: .whitespaces).isEmpty
    }

    private var stepTitle: String {
        switch step {
        case .route: return L("ride.book_title")
        case .vehicle: return L("ride.choose_vehicle")
        case .fare: return L("ride.fare.title")
        }
    }

    var body: some View {
        BubuBackground {
            VStack(spacing: 0) {
                BubuTopBar(title: stepTitle, subtitle: L("ride.step_of") + " \(step.rawValue + 1)/3",
                           onBack: backAction)
                ScrollView {
                    VStack(alignment: .leading, spacing: 16) {
                        OfflineBanner()
                        switch step {
                        case .route: routeStep
                        case .vehicle: vehicleStep
                        case .fare: fareStep
                        }
                    }
                    .padding(.horizontal, BubuSpace.screen)
                    .padding(.top, 8)
                    .padding(.bottom, 24)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .scrollDismissesKeyboard(.interactively)
            }
        }
        .bubuFooter { footer }
    }

    private var backAction: () -> Void {
        return {
            switch step {
            case .route: actions.onClose()
            case .vehicle: step = .route
            case .fare: step = .vehicle
            }
        }
    }

    // MARK: Step 1 — pickup + destination (P16, P17)

    @ViewBuilder private var routeStep: some View {
        // Violet board "Destination": one glass card — violet dot + pickup, dark dot + destination in a
        // white field with a violet edge; saved-place chips; saved places as rows with a pin orb.
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                Circle().fill(BubuColor.navy).frame(width: 12, height: 12)
                TextField("", text: $pickupText, prompt: Text(L("ride.pickup")).foregroundColor(BubuColor.textSecondary))
                    .textContentType(.fullStreetAddress)
                    .bubuText(.body)
                    .accessibilityLabel(L("ride.pickup"))
                Button(action: actions.onUseGPS) {
                    BubuIcon("my_location", size: 20, tint: BubuColor.navy).frame(width: 44, height: 44)
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("ride.use_gps"))
            }
            .padding(.leading, 4)
            HStack(spacing: 10) {
                Circle().fill(BubuColor.textPrimary).frame(width: 12, height: 12)
                TextField("", text: $destinationText,
                          prompt: Text(L("ride.destination")).foregroundColor(BubuColor.textSecondary))
                    .textContentType(.fullStreetAddress)
                    .bubuText(.label)
                    .accessibilityLabel(L("ride.destination"))
            }
            .padding(10)
            .frame(minHeight: 48)
            .background(RoundedRectangle(cornerRadius: 18, style: .continuous).fill(Color.white))
            .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).strokeBorder(BubuColor.navy, lineWidth: 2))
        }
        .padding(14)
        .glassSurface(RoundedRectangle(cornerRadius: 24, style: .continuous))
        .bubuEnter(0)
        if !state.savedPlaces.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(state.savedPlaces.prefix(4)) { place in
                        Button(action: { actions.onPickSaved(place) }) {
                            Text(place.name ?? L(place.label.labelKey))
                                .bubuText(.labelMd, color: BubuColor.textSecondary)
                                .lineLimit(1)
                                .padding(.horizontal, 14).padding(.vertical, 8)
                                .background(Capsule().fill(Color.white))
                                .overlay(Capsule().strokeBorder(BubuColor.hairline, lineWidth: 1))
                        }
                        .buttonStyle(BubuPressStyle())
                    }
                }
            }
            .bubuEnter(1)
            ForEach(Array(state.savedPlaces.enumerated()), id: \.element.id) { index, place in
                GlassListRow(title: place.name ?? L(place.label.labelKey), subtitle: place.addressText,
                             icon: "location_on", onTap: { actions.onPickSaved(place) })
                    .bubuEnter(2 + index)
            }
        }
    }

    // MARK: Step 2 — route preview + vehicle (P18, P19, P15)

    @ViewBuilder private var vehicleStep: some View {
        RoutePreviewCard(pickup: pickupText, destination: destinationText,
                         pickupCoordinate: state.pickupCoordinate,
                         destinationCoordinate: state.destinationCoordinate,
                         distanceText: state.distanceText)
        if state.isEstimating {
            SkeletonList(count: 3)
        } else {
            ForEach(Array(state.tiers.enumerated()), id: \.element.id) { index, row in
                RideTierCard(row: row, selected: state.selectedTier == row.tier,
                             onTap: { actions.onSelectTier(row.tier) })
                    .bubuEnter(index)
            }
            if state.selectedTier == .comfort {
                Text(L("ride.tier.comfort_note")).bubuText(.caption)
            }
            if state.tiers.contains(where: { $0.isReference }) {
                BubuNoticeBanner(text: L("ride.tier.reference_note"), status: .info, icon: "info")
            }
        }
    }

    // MARK: Step 3 — propose your fare (P20)

    @ViewBuilder private var fareStep: some View {
        GlassCard(strong: true) {
            VStack(spacing: 12) {
                Text(L("negotiation.your_price")).bubuText(.label, color: BubuColor.textSecondary)
                HStack(spacing: 16) {
                    Button(action: { adjust(-50) }) {
                        ZStack {
                            Circle().fill(Color.white).shadow(color: BubuColor.shadowNavy.opacity(0.12), radius: 8, x: 0, y: 6)
                            BubuIcon("remove", size: 24)
                        }
                        .frame(width: 48, height: 48)
                    }
                    .buttonStyle(BubuPressStyle(pressedScale: 0.96))
                    .accessibilityLabel(L("ride.fare.decrease"))
                    HStack(alignment: .lastTextBaseline, spacing: 6) {
                        Text("\(fare)").bubuText(.displayLg).lineLimit(1).minimumScaleFactor(0.6)
                            .bubuPriceTransition(fare)
                        Text("DZD").bubuText(.bodyLg, color: BubuColor.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    Button(action: { adjust(50) }) {
                        ZStack {
                            Circle().fill(BubuColor.navy)
                            BubuIcon("add", size: 24, tint: .white)
                        }
                        .frame(width: 48, height: 48)
                        .shadow(color: BubuColor.shadowNavy.opacity(0.28), radius: 8, x: 0, y: 6)
                    }
                    .buttonStyle(BubuPressStyle(pressedScale: 0.96))
                    .accessibilityLabel(L("ride.fare.increase"))
                }
                Slider(value: Binding(get: { Double(fare) },
                                      set: { fare = Int($0) }),
                       in: Double(state.fareRange.lowerBound)...Double(state.fareRange.upperBound), step: 50)
                    .tint(BubuColor.navy)
                    .accessibilityLabel(L("negotiation.your_price"))
                Text(String(format: L("ride.fare.range"),
                            "\(formatDZD(state.fareRange.lowerBound)) – \(formatDZD(state.fareRange.upperBound))"))
                    .bubuText(.caption)
                Text(L("negotiation.price_hint")).bubuText(.bodySm).multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
        }
        .bubuEnter(0)
        GlassCard {
            VStack(alignment: .leading, spacing: 10) {
                Text(L("payment.method")).bubuText(.label, color: BubuColor.textSecondary)
                HStack(spacing: 10) {
                    paymentChip(L("payment.cash"), icon: "cash", method: .cash)
                    paymentChip(L("payment.digital"), icon: "payment", method: .digital)
                }
                Text(payment == .cash ? L("payment.cash_hint") : L("payment.digital_placeholder"))
                    .bubuText(.caption)
            }
        }
        .bubuEnter(1)
        if showWomenToggle {
            WomenPreferenceCard(isOn: womenPreference)
        }
        if let error = state.errorMessage {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
    }

    private func adjust(_ delta: Int) {
        let next = fare + delta
        fare = min(max(next, state.fareRange.lowerBound), state.fareRange.upperBound)
    }

    private func paymentChip(_ title: String, icon: String, method: Payment.Method) -> some View {
        let selected = payment == method
        return Button(action: { payment = method }) {
            HStack(spacing: 8) {
                BubuIcon(icon, size: 22)
                Text(title).bubuText(.label, color: BubuColor.navy).lineLimit(1)
                    .minimumScaleFactor(0.7)
            }
            .frame(maxWidth: .infinity, minHeight: 48)
            .background(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                .fill(selected ? Color.white : BubuColor.surfaceLow))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                .strokeBorder(selected ? BubuColor.navy : BubuColor.hairline, lineWidth: selected ? 2 : 1))
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }

    // MARK: Footer

    @ViewBuilder private var footer: some View {
        switch step {
        case .route:
            BubuButton(L("ride.continue"), enabled: canContinueFromRoute, trailingIcon: "chevron_right") {
                step = .vehicle
                actions.onEnterVehicleStep()
            }
        case .vehicle:
            BubuButton(L("ride.continue"), enabled: !state.isEstimating, trailingIcon: "chevron_right") {
                step = .fare
            }
        case .fare:
            BubuButton(L("ride.request"), style: .burgundy,
                       enabled: !state.isBooking && payment == .cash, loading: state.isBooking) {
                actions.onConfirm()
            }
        }
    }
}

/// P18 route preview: map with both markers when the places have coordinates, otherwise an honest card.
struct RoutePreviewCard: View {
    let pickup: String
    let destination: String
    var pickupCoordinate: CLLocationCoordinate2D?
    var destinationCoordinate: CLLocationCoordinate2D?
    var distanceText: String?

    var body: some View {
        GlassCard(padding: 12) {
            if let from = pickupCoordinate, let to = destinationCoordinate {
                Map(initialPosition: .automatic) {
                    Marker(pickup, coordinate: from).tint(BubuColor.burgundy)
                    Marker(destination, coordinate: to).tint(BubuColor.navy)
                    MapPolyline(coordinates: [from, to]).stroke(BubuColor.navy, lineWidth: 4)
                }
                .frame(height: 150)
                .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
                .accessibilityLabel(L("ride.route_preview"))
            } else {
                // Decorative board map (no real positions): the route draws, then the pin drops.
                BubuMapArt(route: .booking)
                    .frame(height: 150)
                    .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
                Text(L("ride.route_preview.unavailable")).bubuText(.bodySm).padding(.top, 8)
            }
            VStack(alignment: .leading, spacing: 8) {
                routeLine(color: BubuColor.navy, text: pickup)
                routeLine(color: BubuColor.textPrimary, text: destination)
                if let distanceText = distanceText {
                    Text(distanceText).bubuText(.label, color: BubuColor.navy)
                }
            }
            .padding(.top, 10)
        }
    }

    private func routeLine(color: Color, text: String) -> some View {
        HStack(spacing: 10) {
            Circle().fill(color).frame(width: 10, height: 10)
            Text(text).bubuText(.body).lineLimit(1)
        }
    }
}

/// One selectable vehicle tier (P19).
struct RideTierCard: View {
    let row: RideTierRow
    let selected: Bool
    let onTap: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        Button(action: onTap) {
            HStack(spacing: 12) {
                BubuVehicleArt(type: row.tier == .moto ? .motorcycle : .car, width: 72)
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("ride.tier.\(row.tier.rawValue)")).bubuText(.label, color: selected ? .white : nil)
                    Text(String(format: L("ride.eta_min"), row.etaMinutes))
                        .bubuText(.bodySm, color: selected ? BubuOnVioletSoft : nil)
                }
                Spacer(minLength: 8)
                VStack(alignment: .trailing, spacing: 2) {
                    if selected { BubuLimeBadge("✓") }
                    Text(formatDZD(row.priceDZD)).bubuText(.priceSm, color: selected ? .white : BubuColor.navy)
                        .bubuPriceTransition(row.priceDZD)
                    if row.isReference {
                        Text(L("ride.tier.reference")).bubuText(.caption, color: selected ? BubuOnVioletSoft : nil)
                    }
                }
            }
            .padding(12)
            .frame(maxWidth: .infinity)
            // Violet board "Choix du trajet": the chosen tier is solid violet glass with a lime check.
            .background {
                if selected {
                    Color.clear.bubuVioletGlass(shape)
                } else {
                    Color.clear.glassSurface(shape)
                }
            }
            // Selected tier lifts slightly (prototype "Choix du trajet").
            .offset(y: selected ? -2 : 0)
            .animation(reduceMotion ? nil : BubuMotionKit.state, value: selected)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

// MARK: - Wiring (existing PassengerViewModel)

struct BookRideView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var showFindingDriver = false
    @State private var step: BookRideStep = .route
    @State private var tier: RideTier = .economy
    @State private var isBooking = false

    private var pickupText: Binding<String> {
        Binding(get: { vm.pickup.address },
                set: {
                    vm.pickup.address = $0
                    vm.pickup.name = $0.split(separator: ",").first.map(String.init) ?? $0
                })
    }

    private var destinationText: Binding<String> {
        Binding(get: { vm.destination.address },
                set: {
                    vm.destination.address = $0
                    vm.destination.name = $0.split(separator: ",").first.map(String.init) ?? $0
                })
    }

    private func coordinate(_ place: Place) -> CLLocationCoordinate2D? {
        if place.latitude == 0 && place.longitude == 0 { return nil }
        return CLLocationCoordinate2D(latitude: place.latitude, longitude: place.longitude)
    }

    private var tierRows: [RideTierRow] {
        return RideTier.allCases.map { tier in
            let estimate = vm.estimates.first(where: { $0.vehicleType == tier.vehicleType })
            return RideTierRow(tier: tier, etaMinutes: estimate?.etaMinutes ?? tier.referenceEtaMinutes,
                               priceDZD: estimate?.priceDZD ?? tier.referenceFareDZD, isReference: estimate == nil)
        }
    }

    private var currentEstimate: FareEstimate? {
        return vm.estimates.first(where: { $0.vehicleType == vm.vehicleType })
    }

    /// Slider bounds come from the server estimate (the API accepts 50 %–300 % of it); before an estimate
    /// exists the old 100–2000 DA range applies.
    private var fareRange: ClosedRange<Int> {
        guard let estimate = currentEstimate, estimate.priceDZD > 0 else { return 100...2000 }
        let low = estimate.fareMinDZD ?? Int(Double(estimate.priceDZD) * 0.5)
        let high = estimate.fareMaxDZD ?? Int(Double(estimate.priceDZD) * 3)
        return max(50, low)...max(max(50, low) + 50, high)
    }

    private var distanceText: String? {
        guard let estimate = currentEstimate else { return nil }
        return "\(String(format: "%.1f", estimate.distanceKm)) km · \(estimate.etaMinutes) min"
    }

    var body: some View {
        NavigationStack {
            BookRideContent(
                state: BookRideState(tiers: tierRows, selectedTier: tier, savedPlaces: savedPlacesVM.places,
                                     fareRange: fareRange, distanceText: distanceText,
                                     pickupCoordinate: coordinate(vm.pickup),
                                     destinationCoordinate: coordinate(vm.destination),
                                     isEstimating: vm.phase == .estimating, isOffline: !monitor.isOnline,
                                     isBooking: isBooking, errorMessage: vm.errorMessage),
                step: $step, pickupText: pickupText, destinationText: destinationText,
                fare: $vm.proposedFare, payment: $vm.paymentMethod,
                actions: BookRideActions(
                    onClose: { dismiss() },
                    onUseGPS: useGPS,
                    onPickSaved: { saved in
                        var place = Place(addressText: saved.addressText)
                        place.latitude = saved.latitude ?? place.latitude
                        place.longitude = saved.longitude ?? place.longitude
                        vm.destination = place
                    },
                    onSelectTier: { selected in
                        BubuMotion.animate(BubuMotion.spring) {
                            tier = selected
                            vm.vehicleType = selected.vehicleType
                        }
                        Task { await vm.estimateFare(referenceFareDZD: selected.referenceFareDZD) }
                    },
                    onEnterVehicleStep: {
                        Task { await vm.estimateFare(referenceFareDZD: tier.referenceFareDZD) }
                    },
                    onConfirm: confirm),
                showWomenToggle: WomenDriver.showPreferenceToggle(
                    gender: appState.currentUser?.gender,
                    capabilityOn: capabilities.capabilities.womenOptionAvailable),
                womenPreference: $vm.preferFemaleDriver)
            .toolbar(.hidden, for: .navigationBar)
            .task { await savedPlacesVM.refresh() }
            // Car / moto chosen on the home sheet preselects the tier.
            .onAppear { if vm.vehicleType == .motorcycle { tier = .moto } else if tier == .moto { tier = .economy } }
            .sheet(isPresented: $showFindingDriver) { FindingDriverView() }
            .onChange(of: showFindingDriver) { _, shown in
                // Ride cancelled from the finding-driver sheet: close the booking flow as well.
                if !shown && vm.currentRide == nil { dismiss() }
            }
        }
    }

    private func useGPS() {
        vm.location.requestPermission()
        vm.location.startUpdating()
        if let coord = vm.location.lastLocation?.coordinate {
            vm.pickup.latitude = coord.latitude
            vm.pickup.longitude = coord.longitude
            vm.pickup.name = L("ride.gps_pickup")
            vm.pickup.address = L("ride.gps_pickup")
        }
    }

    private func confirm() {
        isBooking = true
        Task {
            await vm.bookRide(riderId: appState.currentUser?.id ?? UUID(), context: context)
            appState.activeRideId = vm.currentRide?.id.uuidString
            isBooking = false
            // Server-rejected bookings stay here with the error shown; only open FindingDriver when the
            // ride is confirmed or honestly pending sync.
            if vm.currentRide?.syncState != .syncFailed { showFindingDriver = true }
        }
    }
}

// MARK: - Glass place field (parcels / goods; same signature as before)

/// Editable place field: type an address, pick a saved place, or use GPS for the pickup.
struct PlaceField: View {
    var label: String
    @Binding var place: Place
    var savedPlaces: [SavedAddress] = []
    var location: LocationService? = nil
    var isPickup = false

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            BubuTextField(label, text: Binding(
                get: { place.address },
                set: { place.address = $0; place.name = $0.split(separator: ",").first.map(String.init) ?? $0 }),
                          label: label, leadingIcon: isPickup ? "pickup_location" : "destination",
                          contentType: .fullStreetAddress)
            HStack(spacing: 14) {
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
                        Text(L("places.saved")).bubuText(.label, color: BubuColor.navy).frame(minHeight: 44)
                    }
                }
                if isPickup, let location = location {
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
                        Text(L("ride.use_gps")).bubuText(.label, color: BubuColor.navy).frame(minHeight: 44)
                    }
                    .accessibilityHint(L("ride.gps_pickup"))
                }
            }
        }
    }
}

/// Fare summary card (kept for callers that show a server estimate).
struct FareCard: View {
    var estimate: FareEstimate

    var body: some View {
        GlassCard {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(formatDZD(estimate.priceDZD)).bubuText(.price)
                    if let min = estimate.fareMinDZD, let max = estimate.fareMaxDZD {
                        Text("\(formatDZD(min)) – \(formatDZD(max))").bubuText(.bodySm)
                    }
                    Text("\(String(format: "%.1f", estimate.distanceKm)) km · \(estimate.etaMinutes) min")
                        .bubuText(.bodySm)
                }
                Spacer()
                if !NetworkMonitor.shared.isOnline {
                    SyncStateBadge(state: .availableOffline)
                }
            }
        }
    }
}
