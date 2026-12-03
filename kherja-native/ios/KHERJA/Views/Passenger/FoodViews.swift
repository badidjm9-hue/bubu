import SwiftUI

// X04 Restaurants · X05 Restaurant menu · X06 Cart · X07 Checkout / order placed · P33 Food delivery ·
// P38/P39 Order tracking + completed. The catalogue is the real backend (`GET /restaurants`,
// `GET /restaurants/:id/menu`); checkout places a real order (`POST /food-orders`). The 4-digit delivery PIN is
// shown once and read to the courier — PIN-only handover, never QR. Prices: the server prices the order
// (items + its delivery fee); the app shows the server fee and the server total after ordering.
// Visual check: NOT VERIFIED (needs macOS).

// MARK: - X04 Restaurants

struct RestaurantsView: View {
    @StateObject private var foodVM = FoodOrderViewModel()
    @State private var searchText = ""
    @State private var category: FoodCategory = .all
    @State private var selectedRestaurantId: String?
    @State private var showCart = false
    @State private var showToast = false

    private var filtered: [Restaurant] {
        foodVM.restaurants.filter { r in
            (category == .all || r.category == category)
                && (searchText.isEmpty || r.name.localizedCaseInsensitiveContains(searchText))
        }
    }

    var body: some View {
        BubuScreen(title: L("food.title"), trailingIcon: "food_delivery", trailingLabel: L("food.cart.title"),
                   trailingBadge: foodVM.itemCount, onTrailing: { showCart = true }) {
            OfflineBanner()
            BubuSearchBar(text: $searchText, placeholder: L("food.search"))
            BubuSegmentedTabs(tabs: FoodCategory.allCases.map { L($0.labelKey) },
                              selected: Binding(get: { FoodCategory.allCases.firstIndex(of: category) ?? 0 },
                                                set: { category = FoodCategory.allCases[$0] }))
            if foodVM.isLoadingCatalogue {
                SkeletonList(count: 3)
            } else if filtered.isEmpty {
                EmptyState(title: L("food.no_restaurants"), illustration: "food_bag")
            } else {
                ForEach(filtered) { restaurant in
                    RestaurantRow(restaurant: restaurant, onTap: { selectedRestaurantId = restaurant.id })
                }
            }
        }
        .navigationDestination(item: $selectedRestaurantId) { id in
            if let restaurant = foodVM.restaurants.first(where: { $0.id == id }) {
                RestaurantMenuView(restaurant: restaurant).environmentObject(foodVM)
            }
        }
        .navigationDestination(isPresented: $showCart) { FoodCartView().environmentObject(foodVM) }
        .bubuToast(isPresented: showToast, text: L("food.added"))
        .onChange(of: foodVM.itemCount) { oldCount, newCount in
            guard newCount > oldCount else { return }
            showToast = true
            Task {
                try? await Task.sleep(for: .seconds(2))
                showToast = false
            }
        }
        .task { await foodVM.loadRestaurants() }
    }
}

struct RestaurantRow: View {
    var restaurant: Restaurant
    var onTap: () -> Void = {}

    var body: some View {
        GlassCard(padding: 12, onTap: onTap) {
            HStack(spacing: 12) {
                if let photo = restaurant.photoAssetName {
                    Image(photo).resizable().scaledToFill()
                        .frame(width: 72, height: 72)
                        .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
                        .accessibilityHidden(true)
                } else {
                    GlassIconTile("food_delivery", size: 72)
                }
                VStack(alignment: .leading, spacing: 3) {
                    Text(restaurant.name).bubuText(.label)
                    HStack(spacing: 4) {
                        BubuIcon("star", size: 14)
                        Text("\(String(format: "%.1f", restaurant.rating)) (\(restaurant.reviewsText))").bubuText(.bodySm)
                    }
                    if let address = restaurant.address, !address.isEmpty {
                        Text(address).bubuText(.caption).lineLimit(1)
                    }
                    Text(String(format: L("ride.eta_min"), restaurant.etaMinutes)).bubuText(.caption)
                }
                Spacer(minLength: 4)
                BubuIcon("chevron_right", size: 18, mirror: true)
            }
        }
    }
}

// MARK: - X05 Menu

struct RestaurantMenuView: View {
    var restaurant: Restaurant
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    @State private var showCart = false

    private var menu: [MenuItem] {
        let raw = foodVM.restaurants.first(where: { $0.id == restaurant.id })?.menu ?? restaurant.menu
        return raw.filter { item in
            guard item.name.lowercased() != "frites" else { return false }
            if restaurant.id == "pizza-house" || restaurant.name == "Pizza House" {
                return ["margherita", "pepperoni", "coca cola"].contains(item.name.lowercased())
            }
            return true
        }
    }

    var body: some View {
        BubuScreen(title: restaurant.name, trailingIcon: "food_delivery", trailingLabel: L("food.cart.title"),
                   trailingBadge: foodVM.itemCount, onTrailing: { showCart = true }) {
            OfflineBanner()
            if let photo = restaurant.photoAssetName {
                Image(photo).resizable().scaledToFill()
                    .frame(maxWidth: .infinity).frame(height: 170).clipped()
                    .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
                    .accessibilityHidden(true)
            }
            HStack(spacing: 6) {
                BubuIcon("star", size: 16)
                Text("\(String(format: "%.1f", restaurant.rating)) (\(restaurant.reviewsText)) · \(String(format: L("ride.eta_min"), restaurant.etaMinutes))")
                    .bubuText(.bodySm)
            }
            SectionHeader(L("food.menu"))
            if menu.isEmpty && foodVM.isLoadingMenu {
                SkeletonList(count: 3)
            } else if menu.isEmpty {
                EmptyState(title: L("food.menu_empty"), illustration: "food_bag")
            } else {
                ForEach(menu) { item in menuRow(item) }
            }
        }
        .bubuFooter {
            if foodVM.itemCount > 0 {
                BubuButton("\(L("food.cart.title")) (\(foodVM.itemCount)) · \(formatDZD(foodVM.totalDZD))",
                           trailingIcon: "chevron_right") { showCart = true }
            }
        }
        .navigationDestination(isPresented: $showCart) { FoodCartView().environmentObject(foodVM) }
        .onAppear {
            foodVM.restaurant = restaurant
            Task { await foodVM.loadMenu(for: restaurant) }
        }
    }

    private func menuRow(_ item: MenuItem) -> some View {
        GlassCard(padding: 12) {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(item.name).bubuText(.label)
                    Text(formatDZD(item.priceDZD)).bubuText(.bodySm, color: BubuColor.blue)
                }
                Spacer()
                if foodVM.quantity(of: item) > 0 {
                    quantityStepper(item)
                } else {
                    BubuButton(L("food.add_to_cart"), height: 44) {
                        foodVM.restaurant = restaurant
                        foodVM.add(item)
                    }
                    .frame(width: 140)
                }
            }
        }
    }

    private func quantityStepper(_ item: MenuItem) -> some View {
        HStack(spacing: 10) {
            GlassIconButton("minus", size: 40, accessibilityText: L("food.remove")) { foodVM.remove(item) }
            Text("\(foodVM.quantity(of: item))").bubuText(.label).frame(minWidth: 20)
            GlassIconButton("plus", size: 40, accessibilityText: L("food.add_to_cart")) { foodVM.add(item) }
        }
    }
}

// MARK: - X06 Cart · X07 Checkout

struct FoodCartView: View {
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    @StateObject private var placesVM = SavedPlacesViewModel()
    @State private var showTracking = false

    /// Server quote (`POST /food-orders/estimate`) once an address is typed; before that the restaurant's listed fee. Never client-computed.
    private var deliveryFeeDZD: Int { foodVM.estimate?.deliveryFeeDZD ?? foodVM.restaurant?.deliveryFeeDZD ?? 0 }
    private var grandTotalDZD: Int { foodVM.totalDZD + deliveryFeeDZD }
    private var isAddressEmpty: Bool {
        foodVM.deliveryAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        BubuScreen(title: L("food.cart.title")) {
            OfflineBanner()
            if let order = foodVM.placedOrder {
                FoodOrderPlacedView(order: order)
                BubuButton(L("food.order.track"), trailingIcon: "chevron_right") { showTracking = true }
            } else if foodVM.lines.isEmpty {
                EmptyState(title: L("food.cart.empty"), illustration: "food_bag")
            } else {
                ForEach(foodVM.lines) { line in
                    GlassCard(padding: 12) {
                        HStack(spacing: 10) {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(line.item.name).bubuText(.label)
                                Text(formatDZD(line.item.priceDZD * line.quantity)).bubuText(.bodySm, color: BubuColor.blue)
                            }
                            Spacer()
                            GlassIconButton("minus", size: 40, accessibilityText: L("food.remove")) { foodVM.remove(line.item) }
                            Text("\(line.quantity)").bubuText(.label).frame(minWidth: 20)
                            GlassIconButton("plus", size: 40, accessibilityText: L("food.add_to_cart")) { foodVM.add(line.item) }
                        }
                    }
                }
                // Dedicated delivery address (NOT the goods dropoff) + saved places as quick choices.
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 10) {
                        BubuTextField(L("food.delivery_address"), text: $foodVM.deliveryAddress,
                                      label: L("food.delivery_address"), leadingIcon: "destination",
                                      contentType: .fullStreetAddress)
                        if !placesVM.places.isEmpty {
                            Text(L("food.delivery_address.saved_places")).bubuText(.caption)
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(placesVM.places) { place in
                                        Button { foodVM.deliveryAddress = place.addressText } label: {
                                            Text(place.name ?? L(place.label.labelKey))
                                                .bubuText(.label, color: BubuColor.blue)
                                                .padding(.horizontal, 14).frame(minHeight: 44)
                                                .background(Capsule().fill(BubuColor.lightBlue))
                                        }
                                        .buttonStyle(BubuPressStyle())
                                    }
                                }
                            }
                        }
                    }
                }
                GlassCard {
                    VStack(spacing: 8) {
                        totalRow(L("food.cart.items_total"), foodVM.totalDZD)
                        if foodVM.isEstimating {
                            HStack { Text(L("food.cart.delivery_fee")).bubuText(.body, color: BubuColor.textSecondary); Spacer(); BubuSpinner(size: 16) }
                        } else {
                            totalRow(L("food.cart.delivery_fee"), deliveryFeeDZD)
                        }
                        if let estimate = foodVM.estimate {
                            Text(estimate.distanceUnknown ? L("food.cart.estimate_default_distance")
                                 : String(format: L("food.cart.estimate_distance"), estimate.distanceKm, Int(estimate.perKmDZD)))
                                .bubuText(.caption)
                        } else if foodVM.estimateFailed {
                            Text(L("food.cart.estimate_failed")).bubuText(.caption, color: BubuColor.burgundy)
                        }
                        Divider()
                        HStack {
                            Text(L("food.cart.total")).bubuText(.label)
                            Spacer()
                            Text(formatDZD(grandTotalDZD)).bubuText(.priceSm, color: BubuColor.blue)
                        }
                        Text(L("food.cart.server_note")).bubuText(.caption)
                    }
                }
                if let error = foodVM.errorMessage {
                    BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
                }
            }
        }
        .bubuFooter {
            if foodVM.placedOrder == nil && !foodVM.lines.isEmpty {
                BubuButton(L("food.checkout"), enabled: !isAddressEmpty, loading: foodVM.isSubmitting) {
                    Task {
                        await foodVM.checkout()
                        if foodVM.placedOrder != nil { showTracking = true }
                    }
                }
            }
        }
        .navigationDestination(isPresented: $showTracking) {
            if let order = foodVM.placedOrder { FoodOrderTrackingView(order: order).environmentObject(foodVM) }
        }
        .task { await placesVM.refresh() }
        .task(id: foodVM.deliveryAddress) {
            // Debounced server quote for the typed address.
            try? await Task.sleep(nanoseconds: 600_000_000)
            if !Task.isCancelled { await foodVM.refreshEstimate() }
        }
    }

    private func totalRow(_ title: String, _ amount: Int) -> some View {
        HStack {
            Text(title).bubuText(.body, color: BubuColor.textSecondary)
            Spacer()
            Text(formatDZD(amount)).bubuText(.label)
        }
    }
}

struct FoodOrderPlacedView: View {
    var order: FoodOrder

    var body: some View {
        VStack(spacing: 14) {
            SuccessState(title: L("food.order.created"), message: order.restaurant?.name)
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 8) {
                    Text(order.items.map { "\($0.name) ×\($0.quantity)" }.joined(separator: ", "))
                        .bubuText(.body, color: BubuColor.textSecondary)
                    HStack {
                        Text(L("food.cart.total")).bubuText(.label)
                        Spacer()
                        Text(formatDZD(order.totalDZD)).bubuText(.priceSm, color: BubuColor.blue)
                    }
                    StatusBadge(DeliveryStatusInfo.label(order.status), status: DeliveryStatusInfo.badge(order.status))
                }
            }
            if let pin = order.deliveryPIN, !pin.isEmpty {
                PINCard(pin: pin, hint: L("food.order.pin"))
            }
        }
    }
}

// MARK: - P38 tracking · P39 completed

struct FoodOrderTrackingView: View {
    var order: FoodOrder
    @EnvironmentObject private var foodVM: FoodOrderViewModel

    private var current: FoodOrder { foodVM.placedOrder ?? order }

    var body: some View {
        BubuScreen(title: L("food.order.track")) {
            OfflineBanner()
            if current.status == "delivered" {
                SuccessState(title: L("delivery.completed_title"), message: L("delivery.completed_body"))
            }
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Text(current.restaurant?.name ?? L("food.title")).bubuText(.heading)
                        Spacer()
                        StatusBadge(DeliveryStatusInfo.label(current.status), status: DeliveryStatusInfo.badge(current.status))
                    }
                    Text(current.items.map { "\($0.name) ×\($0.quantity)" }.joined(separator: ", "))
                        .bubuText(.bodySm)
                    Text(formatDZD(current.totalDZD)).bubuText(.priceSm, color: BubuColor.blue)
                    Divider()
                    BubuTimeline(steps: DeliveryStatusInfo.timeline(steps: DeliveryStatusInfo.foodSteps,
                                                                    current: current.status))
                }
            }
            if let pin = current.deliveryPIN, !pin.isEmpty, current.status != "delivered" {
                PINCard(pin: pin, hint: L("food.order.pin"))
            }
            BubuButton(L("common.refresh"), style: .glass) { Task { await foodVM.refreshOrder() } }
        }
        .task {
            while !Task.isCancelled {
                await foodVM.refreshOrder()
                if foodVM.placedOrder?.status == "delivered" || foodVM.placedOrder?.status == "cancelled" { break }
                try? await Task.sleep(for: .seconds(8))
            }
        }
    }
}
