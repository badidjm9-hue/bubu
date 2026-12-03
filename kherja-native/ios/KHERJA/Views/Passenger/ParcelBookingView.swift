import SwiftUI

/// ParcelBooking + ParcelTracking (7 stages, PIN confirmation).
/// The server requires a size (small/medium/large) and generates the
/// delivery PIN at creation; the client never invents one.
/// Names match Android (ParcelBooking, ParcelTracking).
///
/// Premium restyle (Phase 3): parcel-boxes art, white form cards,
/// 7-stage tracker in a BubuCard. PIN-only confirmation — never QR/scan.
struct ParcelBookingView: View {
    @EnvironmentObject private var vm: ParcelViewModel
    @EnvironmentObject private var appState: AppState
    @Environment(\.modelContext) private var context
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var showTracking = false

    var body: some View {
        ScrollView {
        VStack(spacing: 16) {
            OfflineBanner()
            Image("bubu_parcel_boxes").resizable().scaledToFit()
                .frame(height: 110).accessibilityHidden(true)
            // Stitch P40 hub header: title + subtitle. The "from
            // 60 DZD/km" figure is REMOVED — parcel price comes from the
            // server estimate below, never a per-km figure.
            VStack(spacing: 4) {
                Text(L("parcel.hub_subtitle")).font(BubuType.screenTitle)
                    .multilineTextAlignment(.center)
                Text(L("parcel.hub_desc"))
                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            // PIN-Protected Handover card (P40) — the 4-digit PIN the
            // recipient uses at handover. PIN-only, never QR/scan.
            BubuCard {
                HStack(spacing: 12) {
                    Image(systemName: "lock.fill")
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .frame(width: 40, height: 40)
                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("parcel.pin_card_title")).font(BubuType.section)
                        Text(L("parcel.pin_card_body"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                    }
                }
            }
            Button(L("parcel.view_active")) { showTracking = true }
                .buttonStyle(BubuSecondaryButtonStyle())
            TextField(L("parcel.recipient_name"), text: $vm.recipientName).textFieldStyle(BubuTextFieldStyle())
            TextField(L("parcel.recipient_phone"), text: $vm.recipientPhone)
                .keyboardType(.phonePad).textFieldStyle(BubuTextFieldStyle())
            TextField(L("parcel.description"), text: $vm.description).textFieldStyle(BubuTextFieldStyle())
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
        }
        .padding()
        .bubuScreenBackground()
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
        ScrollView {
        VStack(spacing: 16) {
            OfflineBanner()
            if let parcel = vm.tracking ?? vm.bookedParcel {
                Text("\(parcel.recipientName) · \(formatDZD(parcel.priceDZD))").font(.headline)
                SyncStateBadge(state: parcel.syncState)
                // 7-stage tracker; stages advance only on server confirmation.
                VStack(spacing: 10) {
                    ForEach(ParcelStage.allCases) { stage in
                        HStack {
                            Image(systemName: stage.order <= parcel.stage.order
                                  ? "checkmark.circle.fill" : "circle")
                                .foregroundStyle(stage.order <= parcel.stage.order
                                                 ? KHERJAColor.royalBlue : .secondary)
                            Text(L(stage.labelKey))
                                .font(stage.order <= parcel.stage.order ? .subheadline.bold() : .subheadline)
                                .foregroundStyle(stage.order <= parcel.stage.order ? .primary : .secondary)
                            Spacer()
                        }
                    }
                }
                .padding().bubuFormCard()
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
                // PIN-only confirmation (never QR/scan): the same 4-box
                // input as the auth OTP, bound to the same `pin` string.
                BubuOTPBoxes(code: $pin)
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
        }
        .padding()
        .bubuScreenBackground()
        .navigationTitle(L("parcel.tracking_title"))
        .task { await vm.refreshTracking() }
    }
}
