import SwiftUI
import MapKit

// P13 Home · P14 All services · tab shell (Home · My Trips · My Deliveries · Profile).
// Visual layer = BUBU glass design system (Design/). All view models / API wiring unchanged.
// Visual check: NOT VERIFIED (needs macOS).

// MARK: - Tab shell

/// Passenger tabs: Home · My Trips · My Deliveries · Profile (spec order; there is no passenger wallet backend).
struct PassengerTabView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var passengerVM = PassengerViewModel()
    @StateObject private var parcelVM = ParcelViewModel()
    @State private var selectedTab = "home"
    /// 0 = Deliveries, 1 = Parcels (segmented inside My Deliveries).
    @State private var deliveriesSegment = 0

    var body: some View {
        let pages: [BubuTabPage] = [
            BubuTabPage(item: BubuNavItem(key: "home", label: L("tab.home"), icon: "home"),
                        content: AnyView(NavigationStack {
                            PassengerHomeView(onOpenProfile: { selectedTab = "profile" })
                        })),
            BubuTabPage(item: BubuNavItem(key: "trips", label: L("tab.my_trips"), icon: "trips"),
                        content: AnyView(NavigationStack { MyRidesView() })),
            BubuTabPage(item: BubuNavItem(key: "deliveries", label: L("tab.my_deliveries"), icon: "deliveries"),
                        content: AnyView(NavigationStack { MyDeliveriesView(segment: $deliveriesSegment) })),
            BubuTabPage(item: BubuNavItem(key: "profile", label: L("tab.profile"), icon: "profile"),
                        content: AnyView(NavigationStack { ProfileView() })),
        ]
        BubuTabShell(pages: pages, selected: $selectedTab)
            .environmentObject(passengerVM)
            .environmentObject(parcelVM)
            .onChange(of: appState.pendingDeepLink) { _, link in
                if let link { routeDeepLink(link) }
            }
            .onAppear {
                // A link deferred until sign-in is already pending when this view first appears.
                if let link = appState.pendingDeepLink { routeDeepLink(link) }
            }
    }

    /// Deep-link routing: ride → My Trips, parcel → My Deliveries (Parcels segment), bubu → chat sheet.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride: selectedTab = "trips"
        case .parcel:
            deliveriesSegment = 1
            selectedTab = "deliveries"
        case .bubu: appState.openBubuChat = true
        }
        appState.pendingDeepLink = nil
    }
}

// MARK: - P13 Home (stateless content)

struct PassengerHomeState {
    var greeting: String
    var userName: String
    var unreadNotifications: Int = 0
    var isOffline: Bool = false
    /// Real server-saved places only (never the demo fallback).
    var savedPlaces: [Place] = []
}

struct PassengerHomeActions {
    var onBell: () -> Void = {}
    var onAvatar: () -> Void = {}
    var onSearch: () -> Void = {}
    var onBookRide: () -> Void = {}
    var onRides: () -> Void = {}
    var onDelivery: () -> Void = {}
    var onParcels: () -> Void = {}
    var onBusiness: () -> Void = {}
    var onSeeAllServices: () -> Void = {}
    var onSavedPlace: (Place) -> Void = { _ in }
}

struct PassengerHomeContent: View {
    let state: PassengerHomeState
    let actions: PassengerHomeActions

    var body: some View {
        BubuBackground {
            ScrollView {
                VStack(spacing: 18) {
                    BubuGreetingHeader(greeting: state.greeting, name: state.userName,
                                       notifications: state.unreadNotifications,
                                       onBell: actions.onBell, onAvatar: actions.onAvatar)
                    VStack(spacing: 18) {
                        OfflineBanner()
                        BubuSearchLauncher(placeholder: L("glass.search_placeholder"), action: actions.onSearch)
                        BubuHeroCard(title: L("glass.home.hero_title"), subtitle: L("glass.home.hero_sub"),
                                     ctaTitle: L("home.book_ride"), onCta: actions.onBookRide)
                        HStack(spacing: 12) {
                            ServiceTile(label: L("glass.service.rides"), illustration: "photo_tile_car", action: actions.onRides)
                            ServiceTile(label: L("glass.service.delivery"), illustration: "photo_tile_scooter", action: actions.onDelivery)
                            ServiceTile(label: L("glass.service.parcels"), illustration: "photo_tile_parcel", action: actions.onParcels)
                            ServiceTile(label: L("glass.service.business"), illustration: "photo_tile_bag", action: actions.onBusiness)
                        }
                        SectionHeader(L("glass.popular_services"), actionTitle: L("glass.see_all"),
                                      action: actions.onSeeAllServices)
                        HStack(alignment: .top, spacing: 14) {
                            PopularServiceCard(word: L("glass.service.rides"), caption: L("glass.popular.rides_caption"),
                                               illustration: "photo_tile_car", action: actions.onRides)
                            PopularServiceCard(word: L("glass.service.delivery"), caption: L("glass.popular.delivery_caption"),
                                               illustration: "photo_tile_scooter", action: actions.onDelivery)
                        }
                        if !state.savedPlaces.isEmpty {
                            SectionHeader(L("home.saved_places"))
                            ForEach(state.savedPlaces.prefix(3)) { place in
                                GlassListRow(title: place.name, subtitle: place.address, icon: "pickup_location",
                                             showChevron: true, onTap: { actions.onSavedPlace(place) })
                            }
                        }
                    }
                    .padding(.horizontal, BubuSpace.screen)
                }
                .padding(.bottom, 24)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }
}

/// Reference "BUBU Rides — Car or motorcycle (+)" card.
struct PopularServiceCard: View {
    let word: String
    let caption: String
    let illustration: String
    let action: () -> Void

    var body: some View {
        GlassCard(padding: 12, onTap: action) {
            ZStack(alignment: .topLeading) {
                RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous).fill(BubuGradient.heroCard)
                BubuIllustration(illustration, fill: true)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .clipped()
                ZStack {
                    Circle().fill(Color.white.opacity(0.9))
                    BubuIcon("map_pin", size: 16)
                }
                .frame(width: 26, height: 26)
                .padding(8)
            }
            .frame(height: 86)
            .clipShape(RoundedRectangle(cornerRadius: BubuRadius.md, style: .continuous))
            HStack(alignment: .center) {
                VStack(alignment: .leading, spacing: 2) {
                    (Text("BUBU").foregroundColor(BubuColor.burgundy) + Text(" ") + Text(word).foregroundColor(BubuColor.navy))
                        .bubuText(.label)
                        .lineLimit(1)
                    Text(caption).bubuText(.bodySm).lineLimit(3)
                }
                Spacer(minLength: 6)
                ZStack {
                    Circle().fill(BubuGradient.primary)
                    BubuIcon("plus", size: 18, tint: .white)
                }
                .frame(width: 34, height: 34)
            }
            .padding(.top, 10)
        }
    }
}

// MARK: - Wiring (P13)

enum PassengerHomeRoute: Hashable {
    case allServices, delivery, parcels, notifications, food, goods, offline, places
}

/// Home wired to the existing view models (PassengerViewModel, SavedPlacesViewModel, SupportViewModel).
struct PassengerHomeView: View {
    @EnvironmentObject private var passengerVM: PassengerViewModel
    @EnvironmentObject private var appState: AppState
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @StateObject private var supportVM = SupportViewModel()
    @State private var showBookRide = false
    @State private var showBusiness = false
    @State private var route: PassengerHomeRoute?
    var onOpenProfile: () -> Void = {}

    private var greeting: String {
        let hour = Calendar.current.component(.hour, from: Date())
        if hour < 12 { return L("home.greeting.morning") }
        if hour < 18 { return L("home.greeting.afternoon") }
        return L("home.greeting.evening")
    }

    private var serverPlaces: [Place] {
        return savedPlacesVM.places.map { saved in
            var place = Place(addressText: saved.addressText)
            if let name = saved.name, !name.isEmpty { place.name = name }
            place.latitude = saved.latitude ?? 0
            place.longitude = saved.longitude ?? 0
            return place
        }
    }

    var body: some View {
        PassengerHomeContent(
            state: PassengerHomeState(greeting: greeting,
                                      userName: appState.currentUser?.fullName ?? "BUBU",
                                      unreadNotifications: supportVM.unreadCount,
                                      savedPlaces: serverPlaces),
            actions: PassengerHomeActions(
                onBell: { route = .notifications },
                onAvatar: onOpenProfile,
                onSearch: { showBookRide = true },
                onBookRide: { showBookRide = true },
                onRides: { showBookRide = true },
                onDelivery: { route = .delivery },
                onParcels: { route = .parcels },
                onBusiness: { showBusiness = true },
                onSeeAllServices: { route = .allServices },
                onSavedPlace: { place in
                    passengerVM.destination = place
                    showBookRide = true
                }))
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .allServices:
                AllServicesView(onBookRide: { route = nil; showBookRide = true },
                                onBusiness: { showBusiness = true },
                                onNavigate: { route = $0 })
            case .delivery: DeliveryHomeView()
            case .parcels: ParcelHomeView()
            case .notifications: NotificationsView()
            case .food: RestaurantsView()
            case .goods: GoodsDeliveryView()
            case .offline: OfflineRequestView()
            case .places: SavedPlacesView()
            }
        }
        .sheet(isPresented: $showBookRide) { BookRideView() }
        .bubuSheet(isPresented: $showBusiness) {
            BubuComingSoonSheet(title: L("glass.business.title"), message: L("glass.business.body")) {
                showBusiness = false
            }
        }
        .task {
            await savedPlacesVM.refresh()
            await supportVM.refreshNotifications()
        }
    }
}

// MARK: - P14 All services

struct AllServicesView: View {
    var onBookRide: () -> Void
    var onBusiness: () -> Void
    var onNavigate: (PassengerHomeRoute) -> Void

    var body: some View {
        BubuScreen(title: L("services.all_title")) {
            GlassListRow(title: L("services.rides"), subtitle: L("services.rides_sub"), icon: "car",
                         showChevron: true, onTap: onBookRide)
            GlassListRow(title: L("services.food"), subtitle: L("services.food_sub"), icon: "food_delivery",
                         showChevron: true, onTap: { onNavigate(.food) })
            GlassListRow(title: L("services.goods"), subtitle: L("services.goods_sub"), icon: "goods_delivery",
                         showChevron: true, onTap: { onNavigate(.goods) })
            GlassListRow(title: L("services.parcels"), subtitle: L("services.parcels_sub"), icon: "parcel",
                         showChevron: true, onTap: { onNavigate(.parcels) })
            GlassListRow(title: L("offline.title"), subtitle: L("services.offline_sub"), icon: "offline",
                         showChevron: true, onTap: { onNavigate(.offline) })
            GlassListRow(title: L("glass.service.business"), subtitle: L("common.coming_soon"), icon: "business",
                         showChevron: true, onTap: onBusiness)
        }
    }
}

// MARK: - Live map (also used by the driver screens)

/// Live map (MapKit, iOS 17 `Map` + `MapCameraPosition`) with the driver's annotation when assigned.
struct LiveMapView: View {
    var driverLatitude: Double? = nil
    var driverLongitude: Double? = nil
    var height: CGFloat = 240
    @State private var position = MapCameraPosition.region(MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 36.7538, longitude: 3.0588),
        span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08)))

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
        Map(position: $position) {
            UserAnnotation()
            if let lat = driverLatitude, let lon = driverLongitude {
                Annotation(L("map.driver"), coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon)) {
                    ZStack {
                        Circle().fill(BubuGradient.primary)
                        BubuIcon("car", size: 20, tint: .white)
                    }
                    .frame(width: 36, height: 36)
                    .overlay(Circle().strokeBorder(Color.white, lineWidth: 2))
                }
            }
        }
        .frame(height: height)
        .clipShape(shape)
        .overlay(shape.strokeBorder(BubuGlassStyle.border, lineWidth: 1))
        .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.cardAlpha), radius: 12, x: 0, y: 8)
        .accessibilityLabel(L("map.accessibility"))
    }
}

/// Static fallback shown when the live map cannot render.
struct MapPlaceholderView: View {
    var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous).fill(BubuColor.lightBlue)
            BubuIllustration("map_pin").frame(width: 90, height: 90)
        }
        .frame(height: 240)
        .accessibilityLabel(L("map.accessibility"))
    }
}
