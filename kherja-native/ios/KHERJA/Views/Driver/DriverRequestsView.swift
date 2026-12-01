import SwiftUI
import MapKit

/// DriverRequests: incoming ride requests, accept / decline / counter-offer.
/// Accept/decline are idempotent (sync queue) — a retry never double-accepts.
/// A counter-offer proposes the driver's own price to the passenger
/// (`POST /rides/{id}/counter-offer`); the passenger then accepts or declines.
struct DriverRequestsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @StateObject private var foodVM = FoodOrderViewModel()
    @State private var counterFares: [UUID: String] = [:]
    @State private var counterMessage: String?
    @State private var appeared = false

    /// Assigned food orders still awaiting delivery (the queue endpoint
    /// only returns the courier's own orders; finished ones are hidden).
    var activeFoodOrders: [FoodOrder] {
        foodVM.courierQueue.filter { $0.status != "delivered" && $0.status != "cancelled" }
    }

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            List {
                if !vm.repository.parcelRequests.isEmpty {
                    Section(L("driver.parcels.title")) {
                        ForEach(vm.repository.parcelRequests) { parcel in
                            DriverParcelRow(parcel: parcel)
                        }
                    }
                }
                // Courier food deliveries (board: "Delivery Request —
                // Restaurant → Customer"): orders assigned to this courier
                // (`GET /food-orders?scope=queue`), confirmed with the
                // customer's 4-digit PIN only — no scan.
                Section(L("food.courier.title")) {
                    if foodVM.isLoadingCourierQueue && foodVM.courierQueue.isEmpty {
                        ProgressView()
                    } else if activeFoodOrders.isEmpty {
                        Text(L("food.courier.empty")).foregroundStyle(.secondary)
                    } else {
                        ForEach(activeFoodOrders) { order in
                            CourierFoodOrderRow(order: order)
                                .environmentObject(foodVM)
                        }
                    }
                    if let courierMessage = foodVM.courierMessage {
                        Text(courierMessage).font(.caption).foregroundStyle(.secondary)
                    }
                }
                if vm.repository.requests.isEmpty {
                    Text(vm.isOnline ? L("driver.requests.empty") : L("driver.offline_note"))
                        .foregroundStyle(.secondary)
                }
                ForEach(Array(vm.repository.requests.enumerated()), id: \.element.id) { index, ride in
                    VStack(alignment: .leading, spacing: 8) {
                        Text("\(ride.pickup.name) → \(ride.destination.name)").font(.headline)
                        Text("\(formatDZD(ride.fareDZD)) · \(ride.vehicleType == .car ? L("vehicle.car") : L("vehicle.motorcycle"))")
                            .font(.subheadline)
                        if let proposed = ride.proposedFare {
                            Text("\(L("negotiation.passenger_offer")): \(formatDZD(proposed))")
                                .font(.subheadline).foregroundStyle(KHERJAColor.royalBlue)
                        }
                        HStack {
                            // Like Burst port (UI Moments): accepting bursts
                            // hearts/stars out of the button.
                            BubuBurstButton {
                                Task { await vm.accept(ride) }
                            } label: {
                                Text(L("driver.requests.accept"))
                                    .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(KHERJAColor.royalBlue)
                            Button(L("driver.requests.decline"), role: .destructive) {
                                Task { await vm.decline(ride) }
                            }
                            .buttonStyle(.bordered)
                        }
                        HStack {
                            TextField(L("negotiation.your_price"),
                                      text: Binding(
                                        get: { counterFares[ride.id] ?? "" },
                                        set: { counterFares[ride.id] = $0 }))
                                .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                                .frame(width: 110)
                            Text("DA").foregroundStyle(.secondary)
                            Button(L("negotiation.counter")) {
                                Task {
                                    if let fare = Int(counterFares[ride.id] ?? ""), fare > 0 {
                                        if await vm.counterOffer(ride, fare: fare) != nil {
                                            counterMessage = L("negotiation.counter_sent")
                                        } else {
                                            counterMessage = L("negotiation.counter_failed")
                                        }
                                    }
                                }
                            }
                            .buttonStyle(.bordered)
                            .disabled(Int(counterFares[ride.id] ?? "") == nil)
                        }
                    }
                    .padding(.vertical, 4)
                    // Domino Row port (UI Moments): requests fall in
                    // sequence, staggered by position.
                    .bubuDominoAppear(index: index, appeared: appeared)
                }
            }
            .refreshable {
                await vm.refresh()
                await foodVM.loadCourierQueue()
            }
            if let acceptError = vm.acceptError {
                Text(acceptError).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                    .multilineTextAlignment(.center).padding()
            }
            if let message = counterMessage {
                Text(message).font(.subheadline).padding()
            }
            // Delivery requests (board: "Delivery Request — Restaurant →
            // Customer"): the backend has NO driver-facing goods-request
            // feed — food deliveries are assigned by an admin
            // (`POST /goods-deliveries/:id/assign`) and appear to the
            // driver as parcel requests above. No fake Accept is shown.
            if vm.repository.parcelRequests.isEmpty && vm.repository.requests.isEmpty {
                Text(L("driver.delivery_requests.note"))
                    .font(.footnote).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center).padding()
            }
        }
        .navigationTitle(L("driver.requests.title"))
        .task {
            await vm.refresh()
            await foodVM.loadCourierQueue()
        }
        .onAppear { appeared = true }
    }
}

/// DriverActiveTrip: the trip the driver accepted. The Complete button
/// advances ONE step at a time (matched → driver_en_route → arrived →
/// in_progress → completed), each step calling `POST /trips/{id}/status`
/// via `DriverViewModel.advanceTrip(to:)`; "Complete trip" runs the
/// remaining steps in order (`completeTrip()`).
struct DriverActiveTripView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var advanceError: String?
    @State private var cashMessage: String?

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            if let ride = vm.activeRide {
                LiveMapView(driverLatitude: vm.activeTrip?.driverLatitude,
                            driverLongitude: vm.activeTrip?.driverLongitude)
                Text("\(ride.pickup.name) → \(ride.destination.name)").font(.headline)
                Text(formatDZD(ride.fareDZD)).font(.title2).bold()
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
                    .buttonStyle(.borderedProminent).tint(KHERJAColor.royalBlue)
                }
                SyncStateBadge(state: ride.syncState)
                if let trip = vm.activeTrip {
                    Text(L("trip.status.\(trip.status.rawValue)"))
                        .font(.subheadline).foregroundStyle(.secondary)
                }
                if let next = vm.nextTripStatus {
                    Button(L("driver.trip.next_\(next.rawValue)")) {
                        Task {
                            if !(await vm.advanceTrip(to: next)) {
                                advanceError = L("driver.trip.advance_failed")
                            }
                        }
                    }
                    .kherjaPrimaryButton()
                    .accessibilityLabel(L("driver.trip.next_\(next.rawValue)"))
                }
                Button(L("driver.trip.complete_all")) {
                    Task {
                        if !(await vm.completeTrip()) {
                            advanceError = L("driver.trip.advance_failed")
                        }
                    }
                }
                .buttonStyle(.bordered)
                if let error = advanceError {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
                Button(L("payment.confirm_cash")) {
                    Task {
                        let ok = await vm.confirmCashForRide(ride.id)
                        cashMessage = ok ? L("payment.cash_confirmed") : L("payment.cash_not_found")
                    }
                }
                .buttonStyle(.bordered)
                .disabled(!NetworkMonitor.shared.isOnline)
                if let cashMessage { Text(cashMessage).font(.subheadline).foregroundStyle(.secondary) }
            } else {
                Text(L("driver.trip.none")).foregroundStyle(.secondary)
            }
            Spacer()
        }
        .padding()
        .navigationTitle(L("driver.trip.title"))
    }
}

/// Courier food order row: the assigned order + PIN-only delivery
/// confirmation (same pattern as `DriverParcelRow` — the customer reads
/// out the 4-digit PIN, the courier types it in; never a scan).
struct CourierFoodOrderRow: View {
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    var order: FoodOrder
    @State private var pin = ""
    @State private var message: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text(order.restaurant?.name ?? L("food.title")).font(.headline)
            Text(order.deliveryAddress).font(.subheadline).foregroundStyle(.secondary)
            Text(order.items.map { "\($0.name) ×\($0.quantity)" }.joined(separator: ", "))
                .font(.subheadline).foregroundStyle(.secondary)
            Text("\(formatDZD(order.totalDZD)) · \(order.status)").font(.subheadline)
            HStack {
                TextField(L("parcel.pin.label"), text: $pin)
                    .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                    .accessibilityLabel(L("parcel.pin.label"))
                Button(L("parcel.pin.confirm")) {
                    Task {
                        if await foodVM.confirmFoodDelivery(order: order, pin: pin) {
                            message = L("food.courier.confirmed")
                        } else {
                            message = foodVM.courierMessage ?? L("food.courier.failed")
                        }
                    }
                }
                .buttonStyle(.bordered)
                .disabled(pin.count != 4)
            }
            if let message { Text(message).font(.caption).foregroundStyle(.secondary) }
        }
        .padding(.vertical, 4)
    }
}

/// Driver parcel row: advance one stage, or confirm delivery with the
/// recipient PIN (PIN-only, never a scan).
struct DriverParcelRow: View {
    @EnvironmentObject private var vm: DriverViewModel
    var parcel: Parcel
    @State private var pin = ""
    @State private var message: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("\(parcel.recipientName) · \(formatDZD(parcel.priceDZD))").font(.headline)
            Text(L(parcel.stage.labelKey)).font(.subheadline).foregroundStyle(.secondary)
            HStack {
                Button(L("parcel.stage.advance")) {
                    Task {
                        if await vm.advanceParcelStage(parcel) != nil {
                            message = L("parcel.stage.advanced")
                        }
                    }
                }
                .buttonStyle(.bordered)
                .disabled(parcel.stage == .delivered)
                Spacer()
            }
            HStack {
                TextField(L("parcel.pin.label"), text: $pin)
                    .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                    .accessibilityLabel(L("parcel.pin.label"))
                Button(L("parcel.pin.confirm")) {
                    Task {
                        let ok = await vm.confirmParcelDelivery(parcelId: parcel.id, pin: pin)
                        message = ok ? L("parcel.pin.confirmed")
                            : (vm.lastPinConfirmQueued ? L("parcel.pin.queued")
                                                      : L("parcel.pin.failed"))
                    }
                }
                .buttonStyle(.bordered)
                .disabled(pin.count != 4)
            }
            if let message { Text(message).font(.caption).foregroundStyle(.secondary) }
        }
        .padding(.vertical, 4)
    }
}
