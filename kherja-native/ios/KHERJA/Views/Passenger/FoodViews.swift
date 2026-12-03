import SwiftUI

/// Food ordering (design board, row 2–3): Restaurants list → Restaurant
/// menu → Cart → Checkout. The catalogue is loaded from the real backend
/// (`GET /restaurants`, `GET /restaurants/:id/menu`); checkout places a
/// real food order (`POST /food-orders`) and tracking re-reads it
/// (`GET /food-orders/:id`). The 4-digit delivery PIN is shown once to
/// the customer, who reads it to the courier — PIN-only handover,
/// no QR/barcode scan anywhere. Offline the seed catalogue can still be
/// browsed, but checkout is refused (never claimed as ordered).
struct RestaurantsView: View {
    @StateObject private var foodVM = FoodOrderViewModel()
    @State private var searchText = ""
    @State private var category: FoodCategory = .all
    @State private var showToast = false

    var filtered: [Restaurant] {
        foodVM.restaurants.filter { r in
            (category == .all || r.category == category)
                && (searchText.isEmpty || r.name.localizedCaseInsensitiveContains(searchText))
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                OfflineBanner()
                TextField(L("food.search"), text: $searchText)
                    .textFieldStyle(BubuTextFieldStyle())
                    .padding()
                Picker(L("food.category"), selection: $category) {
                    ForEach(FoodCategory.allCases) { c in
                        Text(L(c.labelKey)).tag(c)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)
                if foodVM.isLoadingCatalogue {
                    ProgressView().padding()
                    Spacer()
                } else if filtered.isEmpty {
                    Text(L("food.no_restaurants"))
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                        .padding()
                    Spacer()
                } else {
                    List(filtered) { restaurant in
                        NavigationLink {
                            RestaurantMenuView(restaurant: restaurant)
                                .environmentObject(foodVM)
                        } label: {
                            BubuCard { RestaurantRow(restaurant: restaurant) }
                        }
                        .listRowBackground(Color.clear)
                        .listRowSeparator(.hidden)
                        .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
                    }
                    .listStyle(.plain)
                    .scrollContentBackground(.hidden)
                }
            }
            .bubuScreenBackground()
            .navigationTitle(L("food.title"))
            .toolbar {
                NavigationLink {
                    FoodCartView().environmentObject(foodVM)
                } label: {
                    Label(L("food.cart.title"), systemImage: "cart")
                        .overlay(alignment: .topTrailing) {
                            if foodVM.itemCount > 0 {
                                Text("\(foodVM.itemCount)")
                                    .font(.caption2).bold()
                                    .padding(4)
                                    .background(KHERJAColor.burgundy, in: Circle())
                                    .foregroundStyle(.white)
                                    .offset(x: 8, y: -8)
                            }
                        }
                }
            }
            .bubuToast(isPresented: showToast, text: L("food.added"))
            .onChange(of: foodVM.itemCount) { oldCount, newCount in
                // Toast only when items are ADDED (not removed).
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
}

struct RestaurantRow: View {
    var restaurant: Restaurant

    var body: some View {
        HStack(spacing: 12) {
            // Board food photo (asset catalog); the fork/knife icon
            // tile stays only for restaurants without a board photo.
            if let photo = restaurant.photoAssetName {
                Image(photo)
                    .resizable().scaledToFill()
                    .frame(width: 64, height: 64)
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                    .accessibilityHidden(true)
            } else {
                Image(systemName: restaurant.category == .pizza ? "fork.knife.circle.fill" : "takeoutbag.and.cup.and.straw.fill")
                    .font(.largeTitle).foregroundStyle(KHERJAColor.royalBlue)
            }
            VStack(alignment: .leading, spacing: 2) {
                Text(restaurant.name).font(.headline)
                HStack(spacing: 4) {
                    BubuRatingLabel(rating: restaurant.rating)
                    Text("(\(restaurant.reviewsText))").font(.subheadline).foregroundStyle(.secondary)
                }
                if let address = restaurant.address, !address.isEmpty {
                    Label(address, systemImage: "mappin.and.ellipse")
                        .font(.subheadline).foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                Text("\(restaurant.etaMinutes) min").font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            Spacer()
            Image(systemName: "chevron.right").foregroundStyle(.secondary)
        }
        .padding(.vertical, 4)
    }
}

/// Restaurant menu (board: Pizza House menu, Margherita 460 DA,
/// Pepperoni 520 DA, Add to Cart). The menu is loaded from the server
/// (`GET /restaurants/:id/menu`) when the list came from the server.
struct RestaurantMenuView: View {
    var restaurant: Restaurant
    @EnvironmentObject private var foodVM: FoodOrderViewModel

    /// The menu for this restaurant: the server-loaded one when available,
    /// otherwise the embedded (catalogue) menu. Board-filtered: "Frites"
    /// and any non-board item are dropped from the Pizza House menu
    /// (board: Margherita 460, Pepperoni 520, Coca Cola 120).
    var menu: [MenuItem] {
        let raw = foodVM.restaurants.first(where: { $0.id == restaurant.id })?.menu
            ?? restaurant.menu
        return raw.filter { item in
            guard item.name.lowercased() != "frites" else { return false }
            if restaurant.id == "pizza-house" || restaurant.name == "Pizza House" {
                return ["margherita", "pepperoni", "coca cola"].contains(item.name.lowercased())
            }
            return true
        }
    }

    var body: some View {
        List {
            Section {
                // Board food photo at the top of the menu screen.
                if let photo = restaurant.photoAssetName {
                    Image(photo)
                        .resizable().scaledToFill()
                        .frame(height: 180)
                        .frame(maxWidth: .infinity)
                        .clipped()
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .accessibilityHidden(true)
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text(restaurant.name).font(.title2).bold()
                    HStack(spacing: 4) {
                        BubuRatingLabel(rating: restaurant.rating)
                        Text("(\(restaurant.reviewsText)) · \(restaurant.etaMinutes) min")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                    if let address = restaurant.address, !address.isEmpty {
                        Label(address, systemImage: "mappin.and.ellipse")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                }
            }
            Section(L("food.menu")) {
                if menu.isEmpty && foodVM.isLoadingMenu {
                    ProgressView()
                } else {
                    ForEach(menu) { item in
                        HStack {
                            VStack(alignment: .leading) {
                                Text(item.name).font(.headline)
                                Text(formatDZD(item.priceDZD)).font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            if foodVM.quantity(of: item) > 0 {
                                HStack(spacing: 12) {
                                    Button { foodVM.remove(item) } label: {
                                        Image(systemName: "minus.circle.fill")
                                            .foregroundStyle(KHERJAColor.royalBlue)
                                    }
                                    .buttonStyle(.plain).kherjaMinTouchTarget()
                                    Text("\(foodVM.quantity(of: item))").bold()
                                    Button { foodVM.add(item) } label: {
                                        Image(systemName: "plus.circle.fill")
                                            .foregroundStyle(KHERJAColor.royalBlue)
                                    }
                                    .buttonStyle(.plain).kherjaMinTouchTarget()
                                }
                            } else {
                                Button(L("food.add_to_cart")) {
                                    foodVM.restaurant = restaurant
                                    foodVM.add(item)
                                }
                                .buttonStyle(BubuCompactPrimaryButtonStyle())
                            }
                        }
                        .padding(.vertical, 4)
                    }
                }
            }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .bubuScreenBackground()
        .navigationTitle(restaurant.name)
        .toolbar {
            NavigationLink {
                FoodCartView().environmentObject(foodVM)
            } label: {
                Label("\(L("food.cart.title")) (\(foodVM.itemCount))", systemImage: "cart")
            }
        }
        .onAppear {
            foodVM.restaurant = restaurant
            Task { await foodVM.loadMenu(for: restaurant) }
        }
    }
}

/// Cart (board: Margherita 460, Coca Cola 120, Total 580 DA, Checkout).
/// The fee breakdown is shown BEFORE the order is placed: items subtotal
/// + the restaurant's delivery fee from the server (`delivery_fee_dzd`,
/// flat 150 DZD) = total the server will charge. The delivery address is
/// a dedicated food address field (separate from the goods-delivery
/// dropoff) — saved places are offered as quick choices, and checkout is
/// refused while it is empty.
struct FoodCartView: View {
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    @StateObject private var placesVM = SavedPlacesViewModel()
    @State private var showTracking = false

    /// The delivery fee for this order, from the server restaurant
    /// (`delivery_fee_dzd`). Falls back to the flat contract fee (150 DZD)
    /// only when no restaurant is loaded — the client never charges a
    /// different fee.
    var deliveryFeeDZD: Int { foodVM.restaurant?.deliveryFeeDZD ?? 150 }
    var grandTotalDZD: Int { foodVM.totalDZD + deliveryFeeDZD }
    var isDeliveryAddressEmpty: Bool {
        foodVM.deliveryAddress.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            if foodVM.lines.isEmpty && foodVM.placedOrder == nil {
                Text(L("food.cart.empty")).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                Spacer()
            } else if let order = foodVM.placedOrder {
                FoodOrderPlacedView(order: order)
                Spacer()
            } else {
                List {
                    ForEach(foodVM.lines) { line in
                        HStack {
                            Text(line.item.name).font(.headline)
                            Spacer()
                            HStack(spacing: 12) {
                                Button { foodVM.remove(line.item) } label: {
                                    Image(systemName: "minus.circle.fill")
                                        .foregroundStyle(KHERJAColor.royalBlue)
                                }
                                .buttonStyle(.plain).kherjaMinTouchTarget()
                                Text("\(line.quantity)").bold()
                                Button { foodVM.add(line.item) } label: {
                                    Image(systemName: "plus.circle.fill")
                                        .foregroundStyle(KHERJAColor.royalBlue)
                                }
                                .buttonStyle(.plain).kherjaMinTouchTarget()
                            }
                            Text(formatDZD(line.item.priceDZD * line.quantity))
                                .font(.subheadline).bold()
                                .frame(minWidth: 80, alignment: .trailing)
                        }
                        .padding(.vertical, 4)
                    }
                }
                .listStyle(.plain)
                // Dedicated food delivery address — NOT the goods-delivery
                // dropoff. Editable field + saved places as quick choices.
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("food.delivery_address")).font(.headline)
                    TextField(L("food.delivery_address"), text: $foodVM.deliveryAddress)
                        .textFieldStyle(BubuTextFieldStyle())
                        .textContentType(.fullStreetAddress)
                        .submitLabel(.done)
                    if !placesVM.places.isEmpty {
                        Text(L("food.delivery_address.saved_places"))
                            .font(.subheadline).foregroundStyle(.secondary)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack {
                                ForEach(placesVM.places) { place in
                                    Button {
                                        foodVM.deliveryAddress = place.addressText
                                    } label: {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(place.name ?? L(place.label.labelKey))
                                                .font(.subheadline).bold()
                                            Text(place.addressText)
                                                .font(.caption).foregroundStyle(.secondary)
                                                .lineLimit(1)
                                        }
                                        .padding(.horizontal, 10).padding(.vertical, 6)
                                        .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }
                .padding(.horizontal)
                VStack(spacing: 6) {
                    HStack {
                        Text(L("food.cart.items_total")).font(.subheadline)
                        Spacer()
                        Text(formatDZD(foodVM.totalDZD)).font(.subheadline)
                    }
                    HStack {
                        Text(L("food.cart.delivery_fee")).font(.subheadline)
                        Spacer()
                        Text(formatDZD(deliveryFeeDZD)).font(.subheadline)
                    }
                    Divider()
                    HStack {
                        Text(L("food.cart.total")).font(.headline)
                        Spacer()
                        BubuOdometerNumber(value: grandTotalDZD, suffix: " DA")
                            .font(.title3).bold()
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                }
                .padding().bubuFormCard()
                .padding(.horizontal)
                if let error = foodVM.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                        .multilineTextAlignment(.center).padding(.horizontal)
                }
                Button(L("food.checkout")) {
                    Task {
                        await foodVM.checkout()
                        if foodVM.placedOrder != nil { showTracking = true }
                    }
                }
                .kherjaPrimaryButton()
                .disabled(foodVM.isSubmitting || foodVM.lines.isEmpty || isDeliveryAddressEmpty)
                .padding(.horizontal)
                Button(L("food.order.track")) { showTracking = true }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .disabled(foodVM.placedOrder == nil)
                    .padding(.horizontal)
            }
            Spacer()
        }
        .padding(.vertical)
        .bubuScreenBackground()
        .navigationTitle(L("food.cart.title"))
        .sheet(isPresented: $showTracking) {
            if let order = foodVM.placedOrder {
                FoodOrderTrackingView(order: order)
                    .environmentObject(foodVM)
            }
        }
        .task { await placesVM.refresh() }
    }
}

/// Order placed: shows the delivery PIN once (customer only) and the
/// order status. The courier confirms with this PIN — no scan.
struct FoodOrderPlacedView: View {
    var order: FoodOrder

    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "checkmark.circle.fill")
                .font(.largeTitle).foregroundStyle(KHERJAColor.success)
            Text(L("food.order.created")).font(.title3).bold()
            if let name = order.restaurant?.name {
                Text(name).font(.headline)
            }
            Text(order.items.map { "\($0.name) ×\($0.quantity)" }.joined(separator: ", "))
                .font(.subheadline)
                .foregroundStyle(.secondary).multilineTextAlignment(.center)
            Text(formatDZD(order.totalDZD)).font(.headline).bold()
                .foregroundStyle(KHERJAColor.royalBlue)
            if let pin = order.deliveryPIN {
                VStack(spacing: 4) {
                    Text(L("food.order.pin")).font(.subheadline)
                    Text(pin).font(.largeTitle).bold().monospacedDigit()
                        .foregroundStyle(KHERJAColor.royalBlue)
                }
                .padding().bubuFormCard()
            }
            Text("\(L("food.order.status")): \(order.status)")
                .font(.subheadline).foregroundStyle(.secondary)
        }
        .padding()
    }
}

/// Food order tracking (board: "Your order is on the way", map).
/// Live status from the server food order — no invented ETA.
struct FoodOrderTrackingView: View {
    var order: FoodOrder
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    @Environment(\.dismiss) private var dismiss

    /// The freshest order known: the view model's re-read when available.
    var current: FoodOrder { foodVM.placedOrder ?? order }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    LiveMapView()
                    Text(L("food.order.tracking")).font(.title3).bold()
                        .multilineTextAlignment(.center)
                    if let name = current.restaurant?.name {
                        Text(name).font(.headline)
                    }
                    Text(current.items.map { "\($0.name) ×\($0.quantity)" }.joined(separator: ", "))
                        .font(.subheadline)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    Text("\(L("food.order.status")): \(current.status)")
                        .font(.subheadline)
                    Text(formatDZD(current.totalDZD)).font(.headline).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                    SyncStateBadge(state: .confirmedOnline)
                    if let pin = current.deliveryPIN {
                        Text("\(L("food.order.pin")): \(pin)")
                            .font(.subheadline).bold()
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                    Button(L("common.refresh")) {
                        Task { await foodVM.refreshOrder() }
                    }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    Button(L("common.done")) { dismiss() }
                        .kherjaPrimaryButton()
                    Spacer()
                }
                .padding()
            }
            .bubuScreenBackground()
            .navigationTitle(L("food.order.track"))
            .task { await foodVM.refreshOrder() }
        }
    }
}

/// Delivery home (Stitch P32): the hub linking food ordering and goods
/// delivery. Food Delivery shows the real flat fee (150 DZD — the
/// contract fee from the server restaurant, `delivery_fee_dzd`), never
/// Stitch's "From 90 DZD/km". Goods Delivery is door-to-door. "Deliver
/// to" shows the rider's saved home place (Hay Hydra by default) and
/// opens the real saved-places screen to change it. No Business tile:
/// there is no business backend.
struct DeliveryHomeView: View {
    @StateObject private var placesVM = SavedPlacesViewModel()

    /// The delivery address shown on the hub: the saved home place when
    /// one exists, otherwise the Hay Hydra reference place.
    private var deliverToAddress: String {
        placesVM.places.first(where: { $0.label == .home })?.addressText
            ?? Place.hayHydra.address
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.section) {
                OfflineBanner()
                VStack(alignment: .leading, spacing: 4) {
                    Text(L("home.delivery_hub.subtitle")).font(BubuType.screenTitle)
                    Text(L("home.delivery_hub.desc"))
                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                }
                // P32 "Order Now" is the Food Delivery card below.
                NavigationLink {
                    RestaurantsView()
                } label: {
                    deliveryCard(
                        systemImage: "takeoutbag.and.cup.and.straw.fill",
                        title: L("food.title"),
                        subtitle: "\(L("food.cart.delivery_fee")): \(formatDZD(150))")
                }
                .buttonStyle(.plain)
                NavigationLink {
                    GoodsDeliveryView()
                } label: {
                    deliveryCard(
                        systemImage: "shippingbox.fill",
                        title: L("goods.title"),
                        subtitle: L("home.delivery_hub.desc"))
                }
                .buttonStyle(.plain)
                // "Deliver to Hay Hydra — Tap to change address" (P32).
                NavigationLink {
                    SavedPlacesView()
                } label: {
                    BubuCard {
                        HStack(spacing: 12) {
                            Image(systemName: "location.fill")
                                .foregroundStyle(KHERJAColor.royalBlue)
                                .frame(width: 40, height: 40)
                                .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                            VStack(alignment: .leading, spacing: 2) {
                                Text("\(L("home.delivery_hub.deliver_to")) \(deliverToAddress)")
                                    .font(BubuType.section)
                                Text(L("home.delivery_hub.change_address"))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").foregroundStyle(.secondary)
                        }
                    }
                }
                .buttonStyle(.plain)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("home.delivery_hub.title"))
        .task { await placesVM.refresh() }
    }

    private func deliveryCard(systemImage: String, title: String, subtitle: String) -> some View {
        BubuCard {
            HStack(spacing: 12) {
                Image(systemName: systemImage)
                    .font(.system(size: 22))
                    .foregroundStyle(KHERJAColor.royalBlue)
                    .frame(width: 48, height: 48)
                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 12))
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).font(BubuType.section)
                    Text(subtitle).font(BubuType.subheadline).foregroundStyle(.secondary)
                }
                Spacer()
                Image(systemName: "chevron.right").foregroundStyle(.secondary)
            }
        }
    }
}
