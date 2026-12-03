import SwiftUI
import MapKit
import CoreLocation

/// DriverRequests: incoming ride requests, accept / decline / counter-offer.
/// Accept/decline are idempotent (sync queue) — a retry never double-accepts.
/// A counter-offer proposes the driver's own price to the passenger
/// (`POST /rides/{id}/counter-offer`); the passenger then accepts or declines.
struct DriverRequestsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @StateObject private var foodVM = FoodOrderViewModel()
    @State private var counterRide: Ride?
    @State private var appeared = false

    /// Assigned food orders still awaiting delivery (the queue endpoint
    /// only returns the courier's own orders; finished ones are hidden).
    var activeFoodOrders: [FoodOrder] {
        foodVM.courierQueue.filter { $0.status != "delivered" && $0.status != "cancelled" }
    }

    /// Incoming ride envelopes (kept so the card can show the real offer
    /// expiry + distance to pickup, which the bare `[Ride]` list drops).
    var rideEnvelopes: [DriverRequest] {
        vm.repository.incomingRequests.filter { $0.kind == "ride" && $0.ride != nil }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if !vm.repository.parcelRequests.isEmpty {
                    BubuSectionHeader(text: L("driver.parcels.title"))
                    ForEach(vm.repository.parcelRequests) { parcel in
                        BubuCard { DriverParcelRow(parcel: parcel) }
                            .bubuEntrance(index: 0, appeared: appeared)
                    }
                }
                // Courier food deliveries (D38/D43): orders from the real
                // queue (`GET /food-orders?scope=queue`) — unassigned
                // orders can be accepted, assigned ones are confirmed
                // with the customer's 4-digit PIN only — no scan.
                BubuSectionHeader(text: L("food.courier.title"))
                if foodVM.isLoadingCourierQueue && foodVM.courierQueue.isEmpty {
                    ProgressView().frame(maxWidth: .infinity, alignment: .center)
                } else if activeFoodOrders.isEmpty {
                    BubuCard {
                        Text(L("food.courier.empty")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(activeFoodOrders) { order in
                        BubuCard {
                            CourierFoodOrderRow(order: order)
                                .environmentObject(foodVM)
                        }
                        .bubuEntrance(index: 1, appeared: appeared)
                    }
                    if let courierMessage = foodVM.courierMessage {
                        Text(courierMessage).font(BubuType.caption).foregroundStyle(.secondary)
                    }
                }
                BubuSectionHeader(text: L("driver.requests.title"))
                if rideEnvelopes.isEmpty {
                    BubuCard {
                        Text(vm.isOnline ? L("driver.requests.empty") : L("driver.offline_note"))
                            .foregroundStyle(.secondary)
                    }
                }
                ForEach(Array(rideEnvelopes.enumerated()), id: \.element.id) { index, envelope in
                    if let ride = envelope.ride {
                        BubuCard {
                            DriverRideRequestCard(ride: ride, envelope: envelope,
                                                  onCounter: { counterRide = ride })
                        }
                        .bubuDominoAppear(index: index, appeared: appeared)
                    }
                }
                if let acceptError = vm.acceptError {
                    BubuFeedbackView(state: .error, message: acceptError)
                }
                // Delivery requests: the backend has NO driver-facing
                // goods-request feed — food deliveries are claimed from
                // the queue above and parcels are admin-assigned. No fake
                // Accept is shown for either.
                if vm.repository.parcelRequests.isEmpty && vm.repository.requests.isEmpty {
                    Text(L("driver.delivery_requests.note"))
                        .font(.footnote).foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .frame(maxWidth: .infinity)
                        .padding(.top, 8)
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .refreshable {
            await vm.refresh()
            await foodVM.loadCourierQueue()
        }
        .navigationTitle(L("driver.requests.title"))
        .task {
            await vm.refresh()
            await foodVM.loadCourierQueue()
        }
        .onAppear { appeared = true }
        .sheet(item: $counterRide) { ride in
            DriverCounterOfferSheet(ride: ride)
        }
    }
}

// MARK: - D22 Incoming Ride Request

/// D22 — one incoming ride request, Stitch layout: "New Ride Request",
/// real distance/duration, a live countdown from the server's real
/// `expires_at` (requests live 120 s), rider name + rating, proposed
/// fare, Decline / Offer-at-fare / Propose Different Price.
struct DriverRideRequestCard: View {
    @EnvironmentObject private var vm: DriverViewModel
    var ride: Ride
    var envelope: DriverRequest
    var onCounter: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
            HStack {
                Text(L("driver.request.new")).font(BubuType.section)
                Spacer()
                if let expiresAt = envelope.expiresAt {
                    TimelineView(.periodic(from: .now, by: 1)) { context in
                        let remaining = Int(expiresAt.timeIntervalSince(context.date))
                        Text(remaining > 0
                             ? "\(remaining)\(L("driver.request.seconds_suffix"))"
                             : L("driver.request.expired"))
                            .font(BubuType.body).bold()
                            .foregroundStyle(remaining > 0 ? KHERJAColor.burgundy : .secondary)
                            .monospacedDigit()
                    }
                }
            }
            if let distance = ride.distanceKm, let duration = ride.durationMinutes {
                Text(String(format: L("driver.request.distance_time"),
                            String(format: "%.1f", distance), duration))
                    .font(BubuType.subheadline).foregroundStyle(.secondary)
            } else if let toPickup = envelope.distanceToPickupKm {
                Text(String(format: L("driver.request.pickup_away"),
                            String(format: "%.1f", toPickup)))
                    .font(BubuType.subheadline).foregroundStyle(.secondary)
            }
            Text("\(ride.pickup.name) → \(ride.destination.name)")
                .font(BubuType.body).bold()
            Text(ride.destination.address).font(BubuType.subheadline)
                .foregroundStyle(.secondary)
            HStack(spacing: BubuSpacing.inner) {
                BubuAvatar(name: ride.rider?.fullName ?? L("driver.request.rider"), size: 36)
                VStack(alignment: .leading, spacing: 2) {
                    Text(ride.rider?.fullName ?? L("driver.request.rider"))
                        .font(BubuType.body).bold()
                    if let rider = ride.rider {
                        BubuRatingLabel(rating: rider.rating)
                    }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 2) {
                    Text(L("driver.request.proposed_fare")).font(BubuType.caption)
                        .foregroundStyle(.secondary)
                    Text(formatDZD(ride.offeredFareDZD)).font(BubuType.title)
                        .foregroundStyle(KHERJAColor.royalBlue)
                }
            }
            HStack(spacing: BubuSpacing.inner) {
                // Like Burst port (UI Moments): accepting bursts
                // hearts/stars out of the button.
                BubuBurstButton {
                    Task { await vm.accept(ride) }
                } label: {
                    Text("\(L("driver.request.offer")) \(formatDZD(ride.offeredFareDZD))")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(BubuCompactPrimaryButtonStyle())
                Button(L("driver.requests.decline"), role: .destructive) {
                    Task { await vm.decline(ride) }
                }
                .buttonStyle(BubuCompactDestructiveButtonStyle())
            }
            BubuSecondaryButton(label: L("driver.request.propose_price"), action: onCounter)
        }
    }
}

// MARK: - D26 Driver Counteroffer

/// D26 — counter-offer sheet: passenger offer, route, ±50 DZD stepper,
/// quick chips (offer / +50 / +100), the real negotiation history
/// (`GET /rides/{id}/offers`), Send Counteroffer, Accept the passenger's
/// latest pending offer, Reject it.
struct DriverCounterOfferSheet: View {
    @EnvironmentObject private var vm: DriverViewModel
    @Environment(\.dismiss) private var dismiss
    var ride: Ride
    @State private var counterFare: Int
    @State private var offers: [RideOffer] = []
    @State private var message: String?
    @State private var isSending = false

    init(ride: Ride) {
        self.ride = ride
        _counterFare = State(initialValue: ride.offeredFareDZD)
    }

    /// The passenger's latest still-pending offer, if any.
    var pendingPassengerOffer: RideOffer? {
        offers.filter { $0.kind == .offer && $0.status == .pending }
            .sorted { $0.createdAt > $1.createdAt }.first
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: BubuSpacing.cardGap) {
                    BubuCard {
                        Text(L("driver.counter.passenger_offer")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                        Text(formatDZD(ride.offeredFareDZD)).font(BubuType.screenTitle)
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text("\(ride.pickup.name) → \(ride.destination.name)")
                            .font(BubuType.body)
                    }
                    BubuCard {
                        Text(L("driver.counter.your_counter")).font(BubuType.section)
                        HStack(spacing: BubuSpacing.inner) {
                            Button {
                                counterFare = max(50, counterFare - 50)
                            } label: {
                                Image(systemName: "minus.circle.fill")
                                    .font(.title2).foregroundStyle(KHERJAColor.royalBlue)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(L("negotiation.decrease"))
                            Text(formatDZD(counterFare)).font(BubuType.screenTitle).bold()
                                .frame(maxWidth: .infinity)
                            Button {
                                counterFare += 50
                            } label: {
                                Image(systemName: "plus.circle.fill")
                                    .font(.title2).foregroundStyle(KHERJAColor.royalBlue)
                            }
                            .buttonStyle(.plain)
                            .accessibilityLabel(L("negotiation.increase"))
                        }
                        HStack(spacing: 8) {
                            ForEach([ride.offeredFareDZD,
                                     ride.offeredFareDZD + 50,
                                     ride.offeredFareDZD + 100], id: \.self) { fare in
                                BubuChip(label: formatDZD(fare), selected: counterFare == fare) {
                                    counterFare = fare
                                }
                            }
                        }
                    }
                    BubuSectionHeader(text: L("driver.counter.history"))
                    if offers.isEmpty {
                        BubuCard {
                            Text(L("driver.counter.awaiting")).foregroundStyle(.secondary)
                        }
                    } else {
                        ForEach(offers.sorted { $0.createdAt < $1.createdAt }) { offer in
                            BubuCard {
                                HStack {
                                    Text(offer.isDriverCounter
                                         ? L("driver.counter.you_proposed")
                                         : L("driver.counter.passenger_proposed"))
                                        .font(BubuType.body)
                                    Spacer()
                                    Text(formatDZD(offer.fareDZD)).font(BubuType.body).bold()
                                    BubuStatusPill(
                                        text: L("negotiation.offer.status.\(offer.status.rawValue)"),
                                        color: offer.status == .accepted ? KHERJAColor.success
                                            : offer.status == .declined ? KHERJAColor.burgundy
                                            : KHERJAColor.royalBlue)
                                }
                                Text(formatDate(offer.createdAt, timeStyle: .short))
                                    .font(BubuType.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                    if let message {
                        Text(message).font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }
                    BubuPrimaryButton(
                        label: "\(L("driver.counter.send")) • \(formatDZD(counterFare))",
                        action: {
                            Task {
                                isSending = true
                                defer { isSending = false }
                                if await vm.counterOffer(ride, fare: counterFare) != nil {
                                    message = L("negotiation.counter_sent")
                                    offers = (try? await APIClient.shared.rideOffers(rideId: ride.id)) ?? offers
                                } else {
                                    message = L("negotiation.counter_failed")
                                }
                            }
                        },
                        isLoading: isSending)
                    if let pending = pendingPassengerOffer {
                        BubuSecondaryButton(
                            label: "\(L("driver.counter.accept_offer")) \(formatDZD(pending.fareDZD))") {
                            Task {
                                do {
                                    _ = try await APIClient.shared.acceptOffer(rideId: ride.id, offerId: pending.id)
                                    message = L("driver.counter.accepted")
                                    await vm.refresh()
                                    dismiss()
                                } catch {
                                    message = L("driver.counter.accept_failed")
                                }
                            }
                        }
                        Button(L("driver.counter.reject"), role: .destructive) {
                            Task {
                                do {
                                    _ = try await APIClient.shared.declineOffer(rideId: ride.id, offerId: pending.id)
                                    message = L("driver.counter.rejected")
                                    offers = (try? await APIClient.shared.rideOffers(rideId: ride.id)) ?? offers
                                } catch {
                                    message = L("driver.counter.accept_failed")
                                }
                            }
                        }
                        .buttonStyle(BubuCompactDestructiveButtonStyle())
                    }
                    Spacer()
                }
                .padding(BubuSpacing.screen)
            }
            .bubuScreenBackground()
            .navigationTitle(L("driver.counter.title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(L("bubu.chat.close")) { dismiss() }
                }
            }
            .task {
                offers = (try? await APIClient.shared.rideOffers(rideId: ride.id)) ?? []
            }
        }
    }
}

// MARK: - D30 / D33 / D35 Active Trip

/// DriverActiveTrip: the trip the driver accepted. The Complete button
/// advances ONE step at a time (matched → driver_en_route → arrived →
/// in_progress → completed), each step calling `POST /trips/{id}/status`
/// via `DriverViewModel.advanceTrip(to:)`; "Complete trip" runs the
/// remaining steps in order (`completeTrip()`).
///
/// D30 (heading to pickup): passenger + call, cash fare, real distance
/// from the driver's live location to the pickup, Arrived at Pickup,
/// Cancel Ride. D33 (in progress): drop-off, elapsed time, remaining
/// distance, SOS, Complete Ride. D35: the completed summary replaces
/// this view once the trip is completed.
struct DriverActiveTripView: View {
    @EnvironmentObject private var vm: DriverViewModel
    var onGoHome: () -> Void = {}
    @State private var advanceError: String?
    @State private var cashMessage: String?
    @State private var cancelMessage: String?
    /// D35: the ride that just completed (kept after the VM clears the
    /// active trip so the summary can show the real fare).
    @State private var completedRide: Ride?
    @State private var completedFare: Int?

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if let completed = completedRide, let fare = completedFare {
                    DriverRideCompletedView(ride: completed, fare: fare) {
                        completedRide = nil
                        completedFare = nil
                        onGoHome()
                    }
                } else if let ride = vm.activeRide {
                    // Live MapKit map (iOS has a real map) in a rounded
                    // premium frame; the driver marker rides on it.
                    LiveMapView(driverLatitude: vm.activeTrip?.driverLatitude,
                                driverLongitude: vm.activeTrip?.driverLongitude)
                        .frame(height: 240)
                        .clipShape(RoundedRectangle(cornerRadius: BubuRadius.sheet))
                        .bubuSoftShadow(radius: BubuShadow.heroRadius)
                    BubuCard {
                        Text("\(ride.pickup.name) → \(ride.destination.name)")
                            .font(BubuType.section)
                        HStack {
                            Text(formatDZD(ride.fareDZD)).font(BubuType.title)
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Spacer()
                            if let trip = vm.activeTrip {
                                BubuStatusPill(text: L("trip.status.\(trip.status.rawValue)"),
                                               color: KHERJAColor.royalBlue)
                            }
                        }
                        SyncStateBadge(state: ride.syncState)
                    }
                    // D30 — heading to pickup (matched / driver_en_route /
                    // arrived): passenger, call, cash fare, live distance.
                    if let trip = vm.activeTrip,
                       trip.status == .matched || trip.status == .driverEnRoute || trip.status == .arrived {
                        pickupCard(ride: ride, trip: trip)
                    }
                    // D33 — trip in progress: drop-off, elapsed, remaining.
                    if let trip = vm.activeTrip, trip.status == .inProgress {
                        activeRideCard(ride: ride, trip: trip)
                    }
                    // Board "Deliver to customer": Navigate opens Apple Maps
                    // with the destination (real coordinates when known).
                    if ride.destination.latitude != 0, ride.destination.longitude != 0 {
                        Button {
                            let placemark = MKPlacemark(coordinate: CLLocationCoordinate2D(
                                latitude: ride.destination.latitude,
                                longitude: ride.destination.longitude))
                            MKMapItem(placemark: placemark).openInMaps(
                                launchOptions: [MKLaunchOptionsDirectionsModeKey: MKLaunchOptionsDirectionsModeDriving])
                        } label: {
                            Label(L("driver.trip.navigate"), systemImage: "arrow.triangle.turn.up.right.diamond.fill")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(BubuSecondaryButtonStyle())
                    }
                    if let next = vm.nextTripStatus {
                        BubuPrimaryButton(label: L("driver.trip.next_\(next.rawValue)")) {
                            Task {
                                await advance(to: next)
                            }
                        }
                        .accessibilityLabel(L("driver.trip.next_\(next.rawValue)"))
                    }
                    BubuSecondaryButton(label: L("driver.trip.complete_all")) {
                        Task {
                            let ride = vm.activeRide
                            let fare = vm.activeTrip?.finalFareDZD ?? ride?.fareDZD
                            if await vm.completeTrip(), let ride, let fare {
                                completedRide = ride
                                completedFare = fare
                            } else {
                                advanceError = L("driver.trip.advance_failed")
                            }
                        }
                    }
                    if let error = advanceError {
                        BubuFeedbackView(state: .error, message: error)
                    }
                    BubuSecondaryButton(label: L("payment.confirm_cash")) {
                        Task {
                            let ok = await vm.confirmCashForRide(ride.id)
                            cashMessage = ok ? L("payment.cash_confirmed") : L("payment.cash_not_found")
                        }
                    }
                    .disabled(!NetworkMonitor.shared.isOnline)
                    if let cashMessage {
                        Text(cashMessage).font(BubuType.subheadline).foregroundStyle(.secondary)
                    }
                    // D30 — Cancel Ride (real `POST /rides/{id}/cancel`).
                    if vm.activeTrip?.status != .completed {
                        BubuDestructiveButton(label: L("driver.trip.cancel_ride")) {
                            Task {
                                if await vm.cancelActiveRide() {
                                    cancelMessage = L("driver.trip.cancelled")
                                } else {
                                    cancelMessage = L("driver.trip.cancel_failed")
                                }
                            }
                        }
                        .disabled(!NetworkMonitor.shared.isOnline)
                        if let cancelMessage {
                            Text(cancelMessage).font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                } else {
                    BubuCard {
                        Text(L("driver.trip.none")).foregroundStyle(.secondary)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.trip.title"))
    }

    /// Advances one step; when the step completes the trip, keep the
    /// completed summary (D35) instead of dropping to the empty state.
    private func advance(to status: Trip.Status) async {
        let ride = vm.activeRide
        let fare = vm.activeTrip?.finalFareDZD ?? ride?.fareDZD
        guard await vm.advanceTrip(to: status) else {
            advanceError = L("driver.trip.advance_failed")
            return
        }
        if status == .completed, let ride, let fare {
            completedRide = ride
            completedFare = fare
        }
    }

    /// D30 pickup card: passenger + call, cash fare, live distance to pickup.
    private func pickupCard(ride: Ride, trip: Trip) -> some View {
        BubuCard {
            VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                Text(L("driver.trip.heading_pickup")).font(BubuType.section)
                Text(ride.pickup.address).font(BubuType.body)
                if let distance = distanceToPickupKm(ride: ride) {
                    Text(String(format: L("driver.request.pickup_away"),
                                String(format: "%.1f", distance)))
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                }
                HStack {
                    Text(L("driver.trip.cash_fare")).font(BubuType.body)
                    Spacer()
                    Text(formatDZD(ride.fareDZD)).font(BubuType.body).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                }
                HStack(spacing: BubuSpacing.inner) {
                    BubuAvatar(name: ride.rider?.fullName ?? L("driver.request.rider"), size: 36)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(ride.rider?.fullName ?? L("driver.request.rider"))
                            .font(BubuType.body).bold()
                        Text(ride.pickup.name).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    if let phone = ride.rider?.phone, !phone.isEmpty,
                       let url = URL(string: "tel:\(phone.filter { $0.isNumber || $0 == "+" })") {
                        Link(destination: url) {
                            Image(systemName: "phone.fill")
                                .foregroundStyle(KHERJAColor.royalBlue)
                                .frame(width: 40, height: 40)
                                .background(KHERJAColor.softBlue, in: Circle())
                        }
                        .accessibilityLabel(L("driver.trip.call_passenger"))
                    }
                }
            }
        }
    }

    /// D33 active-ride card: drop-off, elapsed time, remaining distance, SOS.
    private func activeRideCard(ride: Ride, trip: Trip) -> some View {
        BubuCard {
            VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                HStack {
                    Text(L("driver.trip.active")).font(BubuType.section)
                    Spacer()
                    SOSButton()
                }
                Text(L("driver.trip.dropoff")).font(BubuType.subheadline)
                    .foregroundStyle(.secondary)
                Text(ride.destination.address).font(BubuType.body).bold()
                HStack {
                    Text(L("driver.trip.cash_fare")).font(BubuType.body)
                    Spacer()
                    Text(formatDZD(ride.fareDZD)).font(BubuType.body).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                }
                HStack(spacing: BubuSpacing.inner) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("driver.trip.elapsed")).font(BubuType.caption)
                            .foregroundStyle(.secondary)
                        TimelineView(.periodic(from: .now, by: 1)) { context in
                            Text(elapsedString(since: trip.startedAt ?? trip.createdAt ?? Date(),
                                               now: context.date))
                                .font(BubuType.body).bold().monospacedDigit()
                        }
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(L("driver.trip.remaining")).font(BubuType.caption)
                            .foregroundStyle(.secondary)
                        if let remaining = distanceToDestinationKm(ride: ride) {
                            Text(String(format: L("driver.trip.km_format"),
                                        String(format: "%.1f", remaining)))
                                .font(BubuType.body).bold()
                        } else {
                            Text("—").font(BubuType.body).bold()
                        }
                    }
                }
                HStack(spacing: BubuSpacing.inner) {
                    BubuAvatar(name: ride.rider?.fullName ?? L("driver.request.rider"), size: 36)
                    Text(ride.rider?.fullName ?? L("driver.request.rider"))
                        .font(BubuType.body).bold()
                    Spacer()
                }
            }
        }
    }

    /// Straight-line distance from the driver's live location to the
    /// pickup (nil when either coordinate is unknown — never invented).
    private func distanceToPickupKm(ride: Ride) -> Double? {
        guard let loc = vm.location.lastLocation,
              ride.pickup.latitude != 0, ride.pickup.longitude != 0 else { return nil }
        return loc.distance(from: CLLocation(latitude: ride.pickup.latitude,
                                             longitude: ride.pickup.longitude)) / 1000
    }

    private func distanceToDestinationKm(ride: Ride) -> Double? {
        guard let loc = vm.location.lastLocation,
              ride.destination.latitude != 0, ride.destination.longitude != 0 else { return nil }
        return loc.distance(from: CLLocation(latitude: ride.destination.latitude,
                                             longitude: ride.destination.longitude)) / 1000
    }

    private func elapsedString(since start: Date, now: Date) -> String {
        let seconds = max(0, Int(now.timeIntervalSince(start)))
        return String(format: "%02d:%02d", seconds / 60, seconds % 60)
    }
}

/// D35 — Ride Completed (Stitch): collect-cash hero, the real agreed
/// fare split into gross / 15% commission / net (computed from that fare,
/// the same 15% the server ledger posts), and rating the rider with the
/// real `POST /ratings` (target_type "rider").
struct DriverRideCompletedView: View {
    @EnvironmentObject private var vm: DriverViewModel
    var ride: Ride
    var fare: Int
    var onBack: () -> Void
    @State private var stars = 5
    @State private var ratingMessage: String?

    private var commission: Int { Int((Double(fare) * 0.15).rounded()) }

    var body: some View {
        VStack(spacing: BubuSpacing.cardGap) {
            BubuCard {
                VStack(spacing: BubuSpacing.inner) {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.system(size: 44))
                        .foregroundStyle(KHERJAColor.success)
                    Text(L("driver.trip.completed_title")).font(BubuType.screenTitle)
                    Text("\(ride.pickup.name) → \(ride.destination.name)")
                        .font(BubuType.body).foregroundStyle(.secondary)
                    Text(String(format: L("driver.trip.completed_ref"),
                                String(ride.id.uuidString.prefix(8))))
                        .font(BubuType.caption).foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity)
            }
            BubuCard {
                VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                    Text(L("driver.trip.collect_cash")).font(BubuType.section)
                    Text(formatDZD(fare)).font(BubuType.screenTitle)
                        .foregroundStyle(KHERJAColor.royalBlue)
                    Divider()
                    HStack {
                        Text(L("driver.trip.gross")).font(BubuType.body)
                        Spacer()
                        Text(formatDZD(fare)).font(BubuType.body).bold()
                    }
                    HStack {
                        Text(L("driver.trip.commission")).font(BubuType.body)
                        BubuStatusPill(text: "15%", color: KHERJAColor.burgundy)
                        Spacer()
                        Text("−\(formatDZD(commission))").font(BubuType.body).bold()
                            .foregroundStyle(KHERJAColor.burgundy)
                    }
                    HStack {
                        Text(L("driver.trip.net")).font(BubuType.body)
                        Spacer()
                        Text(formatDZD(fare - commission)).font(BubuType.body).bold()
                    }
                }
            }
            BubuCard {
                VStack(spacing: BubuSpacing.inner) {
                    Text(String(format: L("driver.trip.rate_passenger"),
                                ride.rider?.fullName ?? L("driver.request.rider")))
                        .font(BubuType.section)
                    BubuPebbleStars(stars: $stars)
                    BubuSecondaryButton(label: L("driver.trip.submit_rating")) {
                        Task {
                            if await vm.rateRider(ride: ride, stars: stars, comment: nil) {
                                ratingMessage = L("driver.trip.rate_submitted")
                            } else {
                                ratingMessage = L("driver.trip.rate_failed")
                            }
                        }
                    }
                    .disabled(ratingMessage == L("driver.trip.rate_submitted"))
                    if let ratingMessage {
                        Text(ratingMessage).font(BubuType.caption).foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity)
            }
            BubuPrimaryButton(label: L("driver.trip.back_home"), action: onBack)
        }
    }
}

// MARK: - D38 / D43 Courier Food Order

/// D38 (food delivery request) + D43 (active food delivery), Stitch
/// layout: restaurant, drop-off, items, "Collect X cash", the real flat
/// delivery fee (150 DZD — never a per-km figure). Accept claims an
/// unassigned order (`POST /food-orders/:id/accept`); "Picked Up" moves a
/// ready order to picked_up; delivery is confirmed with the customer's
/// 4-digit PIN only — no scan. There is no decline endpoint: an
/// unaccepted order simply stays in the queue for other couriers.
struct CourierFoodOrderRow: View {
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    @EnvironmentObject private var driverVM: DriverViewModel
    var order: FoodOrder
    @State private var pin = ""
    @State private var message: String?

    /// True when this order is assigned to the signed-in driver.
    var isMine: Bool { order.driverId != nil && order.driverId == driverVM.driver?.id }

    var body: some View {
        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
            HStack {
                Text(order.status == "placed" && order.driverId == nil
                     ? L("food.courier.new_request")
                     : (order.restaurant?.name ?? L("food.title")))
                    .font(BubuType.section)
                Spacer()
                BubuStatusPill(text: order.status, color: KHERJAColor.royalBlue)
            }
            Text(order.deliveryAddress).font(BubuType.subheadline).foregroundStyle(.secondary)
            Text(order.items.map { "\($0.name) ×\($0.quantity)" }.joined(separator: ", "))
                .font(BubuType.subheadline).foregroundStyle(.secondary)
            HStack {
                Text(L("food.courier.collect_cash")).font(BubuType.body)
                Spacer()
                Text(formatDZD(order.totalDZD)).font(BubuType.body).bold()
                    .foregroundStyle(KHERJAColor.royalBlue)
            }
            HStack {
                Text(L("food.courier.delivery_fee")).font(BubuType.body)
                    .foregroundStyle(.secondary)
                Spacer()
                Text(formatDZD(order.deliveryFeeDZD)).font(BubuType.body)
                    .foregroundStyle(.secondary)
            }
            if order.status == "placed" && order.driverId == nil {
                HStack(spacing: BubuSpacing.inner) {
                    BubuBurstButton {
                        Task {
                            if await foodVM.acceptFoodOrder(order) {
                                message = L("food.courier.accepted")
                            } else {
                                message = foodVM.courierMessage ?? L("food.courier.accept_failed")
                            }
                        }
                    } label: {
                        Text(L("food.courier.accept")).frame(maxWidth: .infinity)
                    }
                    .buttonStyle(BubuCompactPrimaryButtonStyle())
                }
                Text(L("food.courier.no_decline_note")).font(.footnote)
                    .foregroundStyle(.secondary)
            } else if isMine && order.status == "ready" {
                BubuSecondaryButton(label: L("food.courier.picked_up")) {
                    Task {
                        if await foodVM.advanceFoodOrder(order, to: "picked_up") {
                            message = L("food.courier.picked_up_done")
                        } else {
                            message = foodVM.courierMessage ?? L("food.courier.status_failed")
                        }
                    }
                }
            } else if isMine && order.status == "picked_up" {
                // D43 — Confirm Cash & Delivered, PIN-only.
                HStack(spacing: BubuSpacing.inner) {
                    TextField(L("parcel.pin.label"), text: $pin)
                        .keyboardType(.numberPad).textFieldStyle(BubuTextFieldStyle())
                        .accessibilityLabel(L("parcel.pin.label"))
                    Button(L("food.courier.confirm_delivered")) {
                        Task {
                            if await foodVM.confirmFoodDelivery(order: order, pin: pin) {
                                message = L("food.courier.confirmed")
                            } else {
                                message = foodVM.courierMessage ?? L("food.courier.failed")
                            }
                        }
                    }
                    .buttonStyle(BubuCompactPrimaryButtonStyle())
                    .disabled(pin.count != 4)
                }
            }
            if let message { Text(message).font(BubuType.caption).foregroundStyle(.secondary) }
        }
    }
}

// MARK: - D46 Parcel Request / D49 PIN Verification

/// D46 — parcel delivery request, Stitch layout: pickup → drop-off,
/// size/weight, "PIN required at drop-off", the real server courier fee.
/// Parcels are admin-assigned — there is NO accept/decline endpoint for
/// them, so none is shown: the driver advances the stage and verifies
/// the delivery PIN (D49).
struct DriverParcelRow: View {
    @EnvironmentObject private var vm: DriverViewModel
    var parcel: Parcel
    @State private var message: String?

    var body: some View {
        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
            HStack {
                Text(L("driver.parcels.request_title")).font(BubuType.section)
                Spacer()
                BubuStatusPill(text: L("driver.parcels.pin_required"), color: KHERJAColor.royalBlue)
            }
            Text("\(parcel.pickup.name) → \(parcel.destination.name)")
                .font(BubuType.body).bold()
            Text(parcel.destination.address).font(BubuType.subheadline)
                .foregroundStyle(.secondary)
            HStack {
                Text(parcel.size.labelKey).font(BubuType.subheadline)
                    .foregroundStyle(.secondary)
                Text(String(format: L("driver.parcels.weight_format"), parcel.weightKg))
                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                Spacer()
                Text(L("driver.parcels.courier_fee")).font(BubuType.subheadline)
                    .foregroundStyle(.secondary)
                Text(formatDZD(parcel.priceDZD)).font(BubuType.body).bold()
                    .foregroundStyle(KHERJAColor.royalBlue)
            }
            BubuStatusPill(text: L(parcel.stage.labelKey), color: KHERJAColor.royalBlue)
            HStack(spacing: BubuSpacing.inner) {
                Button(L("parcel.stage.advance")) {
                    Task {
                        if await vm.advanceParcelStage(parcel) != nil {
                            message = L("parcel.stage.advanced")
                        }
                    }
                }
                .buttonStyle(BubuCompactSecondaryButtonStyle())
                .disabled(parcel.stage == .delivered)
                NavigationLink(L("driver.parcels.verify_pin")) {
                    ParcelPinVerificationView(parcel: parcel)
                }
                .buttonStyle(BubuCompactPrimaryButtonStyle())
                .disabled(parcel.stage == .delivered)
            }
            if let message { Text(message).font(BubuType.caption).foregroundStyle(.secondary) }
        }
    }
}

/// D49 — Parcel PIN Verification (Stitch): the recipient's 4-digit PIN,
/// typed into the OTP boxes and validated by the backend
/// (`POST /parcels/{id}/confirm-delivery`). Delivery is confirmed ONLY
/// after the backend validates the PIN — never locally, never by scan.
struct ParcelPinVerificationView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @Environment(\.dismiss) private var dismiss
    var parcel: Parcel
    @State private var pin = ""
    @State private var message: String?
    @State private var isVerifying = false
    @State private var verified = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "lock.shield.fill")
                            .font(.system(size: 36))
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("parcel.pin.verify_title")).font(BubuType.screenTitle)
                            .multilineTextAlignment(.center)
                        Text(L("parcel.pin.verify_subtitle")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                        Text(String(format: L("parcel.pin.parcel_ref"),
                                    String(parcel.id.uuidString.prefix(8))))
                            .font(BubuType.caption).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity)
                }
                BubuCard {
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        Text(String(format: L("parcel.pin.recipient"),
                                    parcel.recipientName))
                            .font(BubuType.body).bold()
                        Text(parcel.destination.address).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                        Text(L("parcel.pin.ask")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                BubuOTPBoxes(code: $pin)
                if let message {
                    Text(message).font(BubuType.subheadline).foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                BubuPrimaryButton(label: L("parcel.pin.verify_button"), action: {
                    Task {
                        isVerifying = true
                        defer { isVerifying = false }
                        let ok = await vm.confirmParcelDelivery(parcelId: parcel.id, pin: pin)
                        if ok {
                            verified = true
                            message = L("parcel.pin.confirmed")
                        } else {
                            message = vm.lastPinConfirmQueued ? L("parcel.pin.queued")
                                                              : L("parcel.pin.failed")
                        }
                    }
                }, isLoading: isVerifying, isEnabled: pin.count == 4)
                if verified {
                    BubuSecondaryButton(label: L("driver.trip.back_home")) { dismiss() }
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("parcel.pin.verify_title"))
    }
}
