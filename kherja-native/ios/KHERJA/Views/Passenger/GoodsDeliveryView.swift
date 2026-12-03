import SwiftUI

/// Goods delivery (new concept): category picker (food, parcel, clothes,
/// documents), pickup/dropoff, fare, cash payment. Food is also a goods
/// category here (a simple send, no menu); restaurant ordering with menus
/// lives in FoodViews. After creation the 4-digit delivery PIN is shown
/// once, to the sender only; the recipient gives that PIN to the courier
/// at handover (PIN-only confirmation).
///
/// Premium restyle (Phase 3): delivery-bag art, white form cards,
/// blue-gradient primary pill.
struct GoodsDeliveryView: View {
    @StateObject private var vm = GoodsDeliveryViewModel()
    @State private var showPIN = false

    var body: some View {
        // ScrollView: the form + PIN sheet content exceed iPhone SE height
        // at large Dynamic Type; a plain VStack would clip the create button.
        ScrollView {
            VStack(spacing: 16) {
                OfflineBanner()
                Image("bubu_delivery_bag").resizable().scaledToFit()
                    .frame(height: 110).accessibilityHidden(true)
                Picker(L("goods.category"), selection: $vm.category) {
                    ForEach(GoodsCategory.allCases) { category in
                        Text(L(category.labelKey)).tag(category)
                    }
                }
                .pickerStyle(.segmented)
                .onChange(of: vm.category) { vm.fare = vm.suggestedFare }
            if vm.category == .food {
                Text(L("goods.food_note")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            TextField(L("goods.pickup"), text: $vm.pickupAddress)
                .textFieldStyle(BubuTextFieldStyle())
            TextField(L("goods.dropoff"), text: $vm.dropoffAddress)
                .textFieldStyle(BubuTextFieldStyle())
            TextField(L("goods.description"), text: $vm.description)
                .textFieldStyle(BubuTextFieldStyle())
            HStack {
                Text(L("goods.weight")); Spacer()
                Stepper("\(vm.weightKg, specifier: "%.1f") kg", value: $vm.weightKg, in: 0.1...30, step: 0.1)
            }
            HStack {
                Text(L("goods.fare")); Spacer()
                TextField("DA", value: $vm.fare, format: .number)
                    .keyboardType(.numberPad).textFieldStyle(BubuTextFieldStyle())
                    .frame(width: 110).multilineTextAlignment(.trailing)
                Text("DA").foregroundStyle(.secondary)
            }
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
            }
            Button(L("goods.create")) {
                Task {
                    await vm.create()
                    if vm.createdDelivery != nil { showPIN = true }
                }
            }
            .kherjaPrimaryButton()
            .disabled(vm.isSubmitting || vm.pickupAddress.isEmpty || vm.dropoffAddress.isEmpty)
            Spacer()
            }
        }
        .padding()
        .bubuScreenBackground()
        .navigationTitle(L("goods.title"))
        .sheet(isPresented: $showPIN) {
            if let delivery = vm.createdDelivery {
                GoodsDeliveryPINView(delivery: delivery)
            }
        }
        .task { await vm.refresh() }
    }
}

/// PIN card: shown once at creation. The sender shares this PIN with the
/// recipient (not the driver); the courier confirms delivery with it.
struct GoodsDeliveryPINView: View {
    var delivery: GoodsDelivery
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 16) {
            Text(L("goods.created_title")).font(.title2).bold()
            Text("\(delivery.pickupAddress) → \(delivery.dropoffAddress)")
                .font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
            Text(formatDZD(delivery.fareDZD)).font(.title).bold()
            if let pin = delivery.deliveryPIN {
                VStack(spacing: 4) {
                    Text(L("goods.pin_label")).font(.caption).foregroundStyle(.secondary)
                    Text(pin).font(.largeTitle).bold().monospaced()
                        .foregroundStyle(KHERJAColor.burgundy)
                    Text(L("goods.pin_share_hint")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
                .padding().bubuFormCard()
            } else {
                // PIN already shown once; the server never returns it again.
                Text(L("goods.pin_already_shown")).font(.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            SyncStateBadge(state: .confirmedOnline)
            Button(L("goods.done")) { dismiss() }.kherjaPrimaryButton()
            Spacer()
        }
        .padding()
        .bubuScreenBackground()
    }
}
