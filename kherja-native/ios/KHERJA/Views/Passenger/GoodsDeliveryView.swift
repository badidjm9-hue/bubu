import SwiftUI

// P32 Delivery home · P34 Goods delivery · P35 Delivery address · P36 Delivery fare · P37 Delivery request
// confirmation · P38 Delivery tracking · P39 Delivery completed.
// Prices are computed SERVER-SIDE (the app sends no fare and shows the server's fare once created).
// Delivery is confirmed by PIN only — never QR / scan. Visual check: NOT VERIFIED (needs macOS).

// MARK: - P32 Delivery home

struct DeliveryHomeView: View {
    var body: some View {
        BubuScreen(title: L("delivery.home.title")) {
            OfflineBanner()
            if AppCapabilities.foodAtLaunch {
                NavigationLink { RestaurantsView() } label: {
                    hubCard(photo: "photo_food_panel", title: L("delivery.home.food"), subtitle: L("delivery.home.food_sub"),
                            cta: L("delivery.home.order_now"))
                }
                .buttonStyle(BubuPressStyle())
            }
            NavigationLink { GoodsDeliveryView() } label: {
                hubCard(photo: "photo_courier_panel", title: L("delivery.home.goods"), subtitle: L("delivery.home.goods_sub"),
                        cta: L("delivery.home.send_now"))
            }
            .buttonStyle(BubuPressStyle())
        }
    }

    private func hubCard(photo: String, title: String, subtitle: String, cta: String) -> some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        return VStack(spacing: 0) {
            BubuIllustration(photo, fill: true)
                .frame(maxWidth: .infinity)
                .frame(height: 150)
                .clipped()
            VStack(alignment: .leading, spacing: 6) {
                Text(title).bubuText(.heading)
                Text(subtitle).bubuText(.bodySm)
                HStack {
                    Text(cta).bubuText(.label, color: BubuColor.blue)
                    BubuIcon("chevron_right", size: 14, tint: BubuColor.blue, mirror: true)
                }
                .padding(.top, 4)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(BubuColor.card.opacity(0.8))
        }
        .clipShape(shape)
        .overlay(shape.strokeBorder(BubuGlassStyle.border, lineWidth: 1))
        .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 12, x: 0, y: 8)
    }
}

// MARK: - P34–P36 goods form (stateless content)

struct GoodsFormContent: View {
    @Binding var category: GoodsCategory
    @Binding var pickup: String
    @Binding var dropoff: String
    @Binding var descriptionText: String
    @Binding var weightKg: Double
    @Binding var payment: Payment.Method
    let savedPlaces: [SavedAddress]
    let isSubmitting: Bool
    let errorMessage: String?
    let isOffline: Bool
    let onSubmit: () -> Void

    private func icon(_ category: GoodsCategory) -> String {
        switch category {
        case .food: return "food_delivery"
        case .parcel: return "parcel"
        case .clothes: return "goods_delivery"
        case .documents: return "document"
        }
    }

    private var canSubmit: Bool {
        return !isSubmitting && !pickup.trimmingCharacters(in: .whitespaces).isEmpty
            && !dropoff.trimmingCharacters(in: .whitespaces).isEmpty
    }

    var body: some View {
        BubuScreen(title: L("goods.title")) {
            OfflineBanner()
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 12) {
                    Text(L("goods.category")).bubuText(.label, color: BubuColor.textSecondary)
                    HStack(spacing: 8) {
                        ForEach(GoodsCategory.allCases) { option in
                            let selected = option == category
                            Button(action: { category = option }) {
                                VStack(spacing: 4) {
                                    BubuIcon(icon(option), size: 28)
                                    Text(L(option.labelKey)).bubuText(.caption, color: selected ? BubuColor.blue : BubuColor.navy)
                                        .lineLimit(1).minimumScaleFactor(0.7)
                                }
                                .frame(maxWidth: .infinity, minHeight: 64)
                                .background(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                    .fill(selected ? BubuColor.lightBlue : Color.white.opacity(0.6)))
                                .overlay(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous)
                                    .strokeBorder(selected ? BubuColor.blue : Color.white.opacity(0.8),
                                                  lineWidth: selected ? 2 : 1))
                            }
                            .buttonStyle(BubuPressStyle())
                            .accessibilityAddTraits(selected ? [.isSelected] : [])
                        }
                    }
                    if category == .food {
                        Text(L("goods.food_note")).bubuText(.caption)
                    }
                }
            }
            // P35 delivery address
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 12) {
                    BubuTextField(L("goods.pickup"), text: $pickup, label: L("goods.pickup"),
                                  leadingIcon: "pickup_location", contentType: .fullStreetAddress)
                    BubuTextField(L("goods.dropoff"), text: $dropoff, label: L("goods.dropoff"),
                                  leadingIcon: "destination", contentType: .fullStreetAddress)
                    if !savedPlaces.isEmpty {
                        Menu {
                            ForEach(savedPlaces) { saved in
                                Button(saved.name ?? saved.addressText) { dropoff = saved.addressText }
                            }
                        } label: {
                            Text(L("places.saved")).bubuText(.label, color: BubuColor.blue).frame(minHeight: 44)
                        }
                    }
                    BubuTextField(L("goods.description"), text: $descriptionText, label: L("goods.description"),
                                  leadingIcon: "document")
                    HStack {
                        Text(L("goods.weight")).bubuText(.label, color: BubuColor.textSecondary)
                        Spacer()
                        Stepper("\(String(format: "%.1f", weightKg)) kg", value: $weightKg, in: 0.1...30, step: 0.1)
                            .fixedSize()
                    }
                }
            }
            // P36 fare: server-priced
            GlassCard {
                HStack(spacing: 12) {
                    GlassIconTile("pricing", size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("goods.fare")).bubuText(.label)
                        Text(L("goods.fare_server_note")).bubuText(.caption)
                    }
                }
            }
            GlassCard {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("payment.method")).bubuText(.label, color: BubuColor.textSecondary)
                    HStack(spacing: 12) {
                        GlassIconTile("cash", size: BubuSize.iconTileSm)
                        Text(L("payment.cash")).bubuText(.label)
                        Spacer()
                    }
                    Text(L("payment.cash_hint")).bubuText(.caption)
                }
            }
            if let errorMessage = errorMessage {
                BubuNoticeBanner(text: errorMessage, status: isOffline ? .warning : .danger, icon: "error_circle")
            }
        }
        .bubuFooter {
            BubuButton(L("goods.create"), enabled: canSubmit, loading: isSubmitting, action: onSubmit)
        }
    }
}

struct GoodsDeliveryView: View {
    @StateObject private var vm = GoodsDeliveryViewModel()
    @StateObject private var placesVM = SavedPlacesViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var showConfirmation = false

    var body: some View {
        GoodsFormContent(
            category: $vm.category, pickup: $vm.pickupAddress, dropoff: $vm.dropoffAddress,
            descriptionText: $vm.description, weightKg: $vm.weightKg, payment: $vm.paymentMethod,
            savedPlaces: placesVM.places, isSubmitting: vm.isSubmitting, errorMessage: vm.errorMessage,
            isOffline: !monitor.isOnline,
            onSubmit: {
                Task {
                    await vm.create()
                    if vm.createdDelivery != nil { showConfirmation = true }
                }
            })
        .sheet(isPresented: $showConfirmation) {
            if let delivery = vm.createdDelivery {
                GoodsDeliveryPINView(delivery: delivery)
            }
        }
        .task {
            await vm.refresh()
            await placesVM.refresh()
        }
    }
}

// MARK: - P37 confirmation (PIN shown once)

/// Shown once at creation: the server fare and the 4-digit delivery PIN. The sender shares the PIN with the
/// recipient, who gives it to the courier at handover (PIN-only confirmation).
struct GoodsDeliveryPINView: View {
    var delivery: GoodsDelivery
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            BubuScreen(title: L("goods.created_title"), showsBack: false, trailingIcon: "close",
                       trailingLabel: L("common.close"), onTrailing: { dismiss() }) {
                SuccessState(title: L("goods.created_title"),
                             message: "\(delivery.pickupAddress) → \(delivery.dropoffAddress)")
                GlassCard(strong: true) {
                    VStack(spacing: 4) {
                        Text(L("goods.fare")).bubuText(.caption)
                        Text(formatDZD(delivery.fareDZD)).bubuText(.price, color: BubuColor.blue)
                        Text(L("goods.fare_server_confirmed")).bubuText(.caption)
                    }
                    .frame(maxWidth: .infinity)
                }
                if let pin = delivery.deliveryPIN, !pin.isEmpty {
                    PINCard(pin: pin, hint: L("goods.pin_share_hint"))
                } else {
                    // The server never returns the PIN again after creation.
                    BubuNoticeBanner(text: L("goods.pin_already_shown"), status: .info, icon: "parcel_pin")
                }
                SyncStateBadge(state: .confirmedOnline)
                NavigationLink {
                    DeliveryTrackingView(delivery: delivery)
                } label: {
                    HStack(spacing: 10) {
                        BubuIcon("tracking", size: 22)
                        Text(L("delivery.track")).bubuText(.button, color: BubuColor.navy)
                    }
                    .frame(maxWidth: .infinity, minHeight: 56)
                    .glassSurface(Capsule())
                }
                .buttonStyle(BubuPressStyle())
                BubuButton(L("goods.done")) { dismiss() }
            }
            .toolbar(.hidden, for: .navigationBar)
        }
    }
}

// MARK: - P38 tracking · P39 completed

struct DeliveryTrackingContent: View {
    let delivery: GoodsDelivery
    let refreshFailed: Bool
    let onRefresh: () -> Void

    var body: some View {
        BubuScreen(title: L("delivery.track")) {
            OfflineBanner()
            if delivery.status == "delivered" {
                SuccessState(title: L("delivery.completed_title"), message: L("delivery.completed_body"))
            }
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        StatusBadge(DeliveryStatusInfo.label(delivery.status),
                                    status: DeliveryStatusInfo.badge(delivery.status))
                        Spacer()
                        Text(formatDZD(delivery.fareDZD)).bubuText(.priceSm, color: BubuColor.blue)
                    }
                    Text("\(delivery.pickupAddress) → \(delivery.dropoffAddress)")
                        .bubuText(.body, color: BubuColor.textSecondary)
                    Divider()
                    BubuTimeline(steps: DeliveryStatusInfo.timeline(steps: DeliveryStatusInfo.goodsSteps,
                                                                    current: delivery.status))
                }
            }
            if refreshFailed {
                BubuNoticeBanner(text: L("delivery.refresh_failed"), status: .warning, icon: "offline",
                                 actionTitle: L("common.retry"), action: onRefresh)
            }
        }
    }
}

struct DeliveryTrackingView: View {
    @State var delivery: GoodsDelivery
    @State private var refreshFailed = false

    var body: some View {
        DeliveryTrackingContent(delivery: delivery, refreshFailed: refreshFailed, onRefresh: { Task { await refresh() } })
            .task {
                while !Task.isCancelled {
                    await refresh()
                    if delivery.status == "delivered" || delivery.status == "cancelled" { break }
                    try? await Task.sleep(for: .seconds(8))
                }
            }
    }

    private func refresh() async {
        guard NetworkMonitor.shared.isOnline else { refreshFailed = true; return }
        if let fresh = try? await APIClient.shared.goodsDelivery(id: delivery.id) {
            // The PIN is only returned at creation: keep the one we have.
            var merged = fresh
            if merged.deliveryPIN == nil { merged.deliveryPIN = delivery.deliveryPIN }
            delivery = merged
            refreshFailed = false
        } else {
            refreshFailed = true
        }
    }
}
