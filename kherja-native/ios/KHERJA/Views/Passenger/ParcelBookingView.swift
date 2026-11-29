import SwiftUI

/// ParcelBooking + ParcelTracking (7 stages, PIN confirmation).
/// The server requires a size (small/medium/large) and generates the
/// delivery PIN at creation; the client never invents one.
/// Names match Android (ParcelBooking, ParcelTracking).
struct ParcelBookingView: View {
    @EnvironmentObject private var vm: ParcelViewModel
    @EnvironmentObject private var appState: AppState
    @Environment(\.modelContext) private var context
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var showTracking = false

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            TextField(L("parcel.recipient_name"), text: $vm.recipientName).textFieldStyle(.roundedBorder)
            TextField(L("parcel.recipient_phone"), text: $vm.recipientPhone)
                .keyboardType(.phonePad).textFieldStyle(.roundedBorder)
            TextField(L("parcel.description"), text: $vm.description).textFieldStyle(.roundedBorder)
            Picker(L("parcel.size"), selection: $vm.size) {
                ForEach(ParcelSize.allCases) { size in
                    Text(L(size.labelKey)).tag(size)
                }
            }
            .pickerStyle(.segmented)
            .onChange(of: vm.size) { Task { await vm.refreshEstimate() } }
            HStack {
                Text(L("parcel.weight")); Spacer()
                Stepper("\(vm.weightKg, specifier: "%.1f") kg", value: $vm.weightKg, in: 0.1...30, step: 0.1)
            }
            .onChange(of: vm.weightKg) { Task { await vm.refreshEstimate() } }
            PlaceField(label: L("ride.pickup"), place: $vm.pickup,
                       savedPlaces: savedPlacesVM.places, location: vm.location, isPickup: true)
            PlaceField(label: L("ride.destination"), place: $vm.destination,
                       savedPlaces: savedPlacesVM.places, location: vm.location, isPickup: false)
            Picker(L("payment.method"), selection: $vm.paymentMethod) {
                Text(L("payment.cash")).tag(Payment.Method.cash)
                Text(L("payment.digital")).tag(Payment.Method.digital)
            }
            .pickerStyle(.segmented)
            if vm.paymentMethod == .digital {
                Text(L("payment.digital_placeholder")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            HStack {
                Text(L("parcel.price")); Spacer()
                if let price = vm.estimatedPriceDZD {
                    Text(formatDZD(price)).bold()
                } else {
                    Text("—").bold()
                }
            }
            Button(L("parcel.book")) {
                Task {
                    await vm.book(senderId: appState.currentUser?.id ?? UUID(), context: context)
                    appState.activeParcelId = vm.bookedParcel?.id.uuidString
                    showTracking = true
                }
            }
            .kherjaPrimaryButton()
            .disabled(vm.recipientName.isEmpty || vm.recipientPhone.isEmpty)
            Spacer()
        }
        .padding()
        .navigationTitle(L("parcel.book_title"))
        .task {
            await savedPlacesVM.refresh()
            await vm.refreshEstimate()
        }
        .sheet(isPresented: $showTracking) { ParcelTrackingView() }
    }
}

struct ParcelTrackingView: View {
    @EnvironmentObject private var vm: ParcelViewModel
    @State private var pin = ""
    @State private var confirmMessage: String?

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            if let parcel = vm.tracking ?? vm.bookedParcel {
                Text("\(parcel.recipientName) · \(formatDZD(parcel.priceDZD))").font(.headline)
                SyncStateBadge(state: parcel.syncState)
                // 7-stage tracker; stages advance only on server confirmation.
                ForEach(ParcelStage.allCases) { stage in
                    HStack {
                        Image(systemName: stage.order <= parcel.stage.order
                              ? "checkmark.circle.fill" : "circle")
                            .foregroundStyle(stage.order <= parcel.stage.order
                                             ? KHERJAColor.royalBlue : .secondary)
                        Text(L(stage.labelKey))
                        Spacer()
                    }
                }
                if !vm.trackingEvents.isEmpty {
                    Divider()
                    ForEach(vm.trackingEvents) { event in
                        HStack {
                            Text(L(event.stage.labelKey)).font(.subheadline)
                            Spacer()
                            if let note = event.note {
                                Text(note).font(.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                if let pin = vm.creationPIN, !pin.isEmpty {
                    // Shown once, at creation, to the sender only. Kept
                    // separately from the parcel: a tracking refresh (which
                    // never returns the PIN) must not clear it.
                    Text("\(L("parcel.pin.label")): \(pin)")
                        .font(.headline).foregroundStyle(KHERJAColor.burgundy)
                }
                Divider()
                Text(L("parcel.pin.prompt")).font(.subheadline)
                TextField("••••", text: $pin).keyboardType(.numberPad)
                    .textFieldStyle(.roundedBorder).multilineTextAlignment(.center)
                    .accessibilityLabel(L("parcel.pin.label"))
                Button(L("parcel.pin.confirm")) {
                    Task {
                        let ok = await vm.confirmDelivery(pin: pin)
                        confirmMessage = ok ? L("parcel.pin.confirmed")
                            : (vm.lastPinConfirmQueued ? L("parcel.pin.queued")
                                                      : L("parcel.pin.failed"))
                    }
                }
                .kherjaPrimaryButton()
                if let msg = confirmMessage { Text(msg).font(.subheadline).multilineTextAlignment(.center) }
            } else {
                Text(L("parcels.empty"))
            }
            Spacer()
        }
        .padding()
        .navigationTitle(L("parcel.tracking_title"))
        .task { await vm.refreshTracking() }
    }
}
