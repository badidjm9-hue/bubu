import SwiftUI
import MapKit

/// Passenger tabs (names match Android): Home, My Rides, Parcel, Activity, Profile.
///
/// Premium restyle (Phase 3): frosted glass tab bar (`.bubuTabBar()`),
/// royal-blue accent.
struct PassengerTabView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var passengerVM = PassengerViewModel()
    @StateObject private var parcelVM = ParcelViewModel()
    @State private var selectedTab = 0

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack { PassengerHomeView() }
                .tabItem { Label(L("tab.home"), systemImage: "house.fill") }
                .tag(0)
            NavigationStack { MyRidesView() }
                .tabItem { Label(L("tab.my_rides"), systemImage: "car.fill") }
                .tag(1)
            NavigationStack { ParcelBookingView() }
                .tabItem { Label(L("tab.parcel"), systemImage: "shippingbox.fill") }
                .tag(2)
            NavigationStack { ActivityView() }
                .tabItem { Label(L("tab.activity"), systemImage: "clock.fill") }
                .tag(3)
            NavigationStack { ProfileView() }
                .tabItem { Label(L("tab.profile"), systemImage: "person.fill") }
                .tag(4)
        }
        .bubuTabBar()
        .environmentObject(passengerVM)
        .environmentObject(parcelVM)
        .onChange(of: appState.pendingDeepLink) { _, link in
            if let link { routeDeepLink(link) }
        }
        .onAppear {
            // A link deferred until sign-in is already pending when this
            // view first appears; onChange does not fire for it.
            if let link = appState.pendingDeepLink { routeDeepLink(link) }
        }
    }

    /// Deep-link routing (Phase 5): ride → My Rides, parcel → Parcel tab,
    /// bubu → open the BUBU chat sheet. V1 has no per-ride/per-parcel
    /// detail screen, so the link lands on the matching list screen; the
    /// id stays on the link for a future detail screen.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride: selectedTab = 1
        case .parcel: selectedTab = 2
        case .bubu: appState.openBubuChat = true
        }
        appState.pendingDeepLink = nil
    }
}

/// Home: live map + saved places (from the server) + Book Ride entry.
/// Board tabs (Ride / Food / Delivery) use the Leaf Tabs port
/// (UI Moments): a royal-blue pill glides between tabs.
///
/// Premium restyle (Phase 3): soft-blue page background, glass search
/// bar, blue-gradient Special Offer card, BubuCard rows for places,
/// BubuPrimaryButton for Book Ride. LiveMapView stays (real MapKit).
struct PassengerHomeView: View {
    @EnvironmentObject private var passengerVM: PassengerViewModel
    @EnvironmentObject private var appState: AppState
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var showBookRide = false
    /// 0 Ride, 1 Food, 2 Delivery.
    @State private var homeTab = 0
    @State private var appeared = false

    /// Saved places from the server (`GET /users/me/addresses`); the
    /// reference places are only a fallback before the first load.
    var savedPlaces: [Place] {
        let server = savedPlacesVM.places.map { saved in
            var place = Place(addressText: saved.addressText)
            place.latitude = saved.latitude ?? 0
            place.longitude = saved.longitude ?? 0
            return place
        }
        return server.isEmpty ? [.hayHydra, .grandePoste, .airport] : server
    }

    /// Stitch P13: "Good morning, Samira" — time-of-day greeting with
    /// the real rider's name (never the Stitch sample "Alex Morgan").
    private var greeting: String {
        let hour = Calendar.current.component(.hour, from: Date())
        let key = hour < 12 ? "home.greeting.morning"
            : hour < 18 ? "home.greeting.afternoon" : "home.greeting.evening"
        return String(format: L(key), appState.currentUser?.fullName ?? "")
    }

    /// Stitch P13 service fares (approved real data, never the sample
    /// "From 150 DZD" / "From 90 DZD/km"): Economy 320 / Comfort 470 /
    /// Moto 250 DZD, food delivery 150 DZD flat.
    private var rideFaresLine: String {
        "Economy \(formatDZD(320)) · Comfort \(formatDZD(470)) · Moto \(formatDZD(250))"
    }

    var body: some View {
        // ScrollView: the map stays at the top, the content below it
        // scrolls on iPhone SE / large Dynamic Type instead of clipping
        // the Book Ride button.
        ScrollView {
            VStack(spacing: 0) {
                OfflineBanner()
                LiveMapView()
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                // Greeting: time-of-day + the real rider's name
                // (Stitch P13: "Good morning, Samira").
                Text(greeting)
                    .font(BubuType.screenTitle)
                    .foregroundStyle(KHERJAColor.darkNavy)
                    .bubuEntrance(index: 0, appeared: appeared)
                Text(L("home.where_to")).font(BubuType.section)
                    .bubuEntrance(index: 1, appeared: appeared)
                // Board search bar — opens the same Book Ride sheet as
                // "Where to today?".
                Button { showBookRide = true } label: {
                    HStack {
                        Image(systemName: "magnifyingglass").foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("home.search")).foregroundStyle(.secondary)
                        Spacer()
                    }
                    .padding()
                    .bubuGlass()
                }
                .buttonStyle(.plain)
                .accessibilityLabel(L("home.search"))
                .bubuEntrance(index: 2, appeared: appeared)
                BubuLeafTabs(tabs: [L("home.tabs.ride"), L("home.tabs.food"), L("home.tabs.delivery")],
                             selected: $homeTab)
                // Stitch P13: "Ask BUBU AI" card — opens the REAL BUBU
                // chat (BubuChatView via appState.openBubuChat).
                Button { appState.openBubuChat = true } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "sparkles")
                            .font(.system(size: 20))
                            .foregroundStyle(KHERJAColor.royalBlue)
                            .frame(width: 40, height: 40)
                            .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("home.ask_bubu.title")).font(BubuType.section)
                            Text(L("home.ask_bubu.subtitle"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundStyle(.secondary)
                    }
                    .padding()
                    .bubuGlass()
                }
                .buttonStyle(.plain)
                .accessibilityLabel(L("home.ask_bubu.title"))
                .bubuEntrance(index: 3, appeared: appeared)
                // Special Offer card REMOVED (coordinator fix): the board's
                // "Get 50% OFF" claim has no promo engine behind it, so the
                // card would be a false claim. Restore only with a real promo.
                // Stitch P13: Popular Services — Ride / Food / Delivery /
                // Parcels only (NO Business tile: no business backend).
                // Real fares, never the Stitch samples.
                BubuSectionHeader(text: L("home.services.title"))
                Button { showBookRide = true } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "car.fill")
                            .font(.system(size: 20))
                            .foregroundStyle(KHERJAColor.royalBlue)
                            .frame(width: 40, height: 40)
                            .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("home.services.rides")).font(BubuType.section)
                            Text(L("home.services.rides_sub"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                            Text(rideFaresLine)
                                .font(BubuType.subheadline).foregroundStyle(KHERJAColor.royalBlue)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundStyle(.secondary)
                    }
                    .padding()
                    .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                    .bubuSoftShadow()
                }
                .buttonStyle(.plain)
                .accessibilityLabel("\(L("home.services.rides")) — \(rideFaresLine)")
                NavigationLink { DeliveryHomeView() } label: {
                    HStack(spacing: 12) {
                        Image(systemName: "shippingbox.fill")
                            .font(.system(size: 20))
                            .foregroundStyle(KHERJAColor.royalBlue)
                            .frame(width: 40, height: 40)
                            .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 10))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("home.services.delivery")).font(BubuType.section)
                            Text(L("home.services.delivery_sub"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                            Text("\(L("food.cart.delivery_fee")): \(formatDZD(150))")
                                .font(BubuType.subheadline).foregroundStyle(KHERJAColor.royalBlue)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundStyle(.secondary)
                    }
                    .padding()
                    .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
                    .bubuSoftShadow()
                }
                .buttonStyle(.plain)
                switch homeTab {
                case 1:
                    // Food tab: featured restaurants + full list.
                    BubuSectionHeader(text: L("home.food.featured"))
                    NavigationLink {
                        RestaurantsView()
                    } label: {
                        Label(L("food.title"), systemImage: "fork.knife")
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    NavigationLink {
                        RestaurantsView()
                    } label: {
                        BubuCard {
                            HStack {
                                Text("Pizza House").font(BubuType.section)
                                Spacer()
                                BubuRatingLabel(rating: 4.7)
                                Text("· 30 min").font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                case 2:
                    // Delivery tab: the delivery hub (Stitch P32) linking
                    // food ordering and goods delivery.
                    NavigationLink(L("home.delivery_hub.title")) { DeliveryHomeView() }
                        .buttonStyle(BubuSecondaryButtonStyle())
                default:
                    // Ride tab: Popular places (board) + Book Ride
                    // (existing flow). Home = Hay Hydra and Work =
                    // Grande Poste — the demo rider's places; server
                    // saved places follow below. There is no "Your week
                    // at a glance" card on the board, and none here.
                    HStack {
                        Text(L("home.popular.places")).font(BubuType.section)
                        Spacer()
                        NavigationLink(L("home.popular.see_all")) { SavedPlacesView() }
                            .font(BubuType.subheadline)
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                    BubuListRow(title: L("home.popular.home"), subtitle: Place.hayHydra.name,
                                systemImage: "house.fill") {
                        passengerVM.destination = .hayHydra
                        showBookRide = true
                    }
                    BubuListRow(title: L("home.popular.work"), subtitle: Place.grandePoste.name,
                                systemImage: "briefcase.fill") {
                        passengerVM.destination = .grandePoste
                        showBookRide = true
                    }
                    BubuSectionHeader(text: L("home.saved_places"))
                    ForEach(savedPlaces) { place in
                        BubuListRow(title: place.name, systemImage: "mappin.circle.fill") {
                            passengerVM.destination = place
                            showBookRide = true
                        }
                    }
                    BubuPrimaryButton(label: L("home.book_ride")) { showBookRide = true }
                    HStack(spacing: 12) {
                        NavigationLink(L("goods.title")) { GoodsDeliveryView() }
                            .buttonStyle(BubuSecondaryButtonStyle())
                        NavigationLink(L("offline.title")) { OfflineRequestView() }
                            .buttonStyle(BubuSecondaryButtonStyle())
                    }
                }
            }
            .padding(BubuSpacing.screen)
            }
            .animation(BubuMotion.animationsEnabled ? BubuMotion.screen : nil, value: homeTab)
        }
        .bubuScreenBackground()
        .navigationTitle("BUBU")
        .toolbar {
            NavigationLink { SettingsView() } label: { Image(systemName: "gearshape") }
                .accessibilityLabel(L("settings.title"))
        }
        .sheet(isPresented: $showBookRide) { BookRideView() }
        .task { await savedPlacesVM.refresh() }
        .onAppear { appeared = true }
    }
}

/// Live map (MapKit, iOS 17 `Map` + `MapCameraPosition`) with the driver's
/// annotation when a driver is assigned. `MapPlaceholderView` below is kept
/// only as the static fallback when MapKit cannot render.
///
/// Phase 3 fix (c): the debug coordinate readout overlay ("Alger —
/// 36.7538, 3.0588") is removed from every map — it was not on the board.
/// The map centre coordinates below are the live camera position, not a
/// displayed overlay.
struct LiveMapView: View {
    var driverLatitude: Double? = nil
    var driverLongitude: Double? = nil
    @State private var position = MapCameraPosition.region(MKCoordinateRegion(
        center: CLLocationCoordinate2D(latitude: 36.7538, longitude: 3.0588),
        span: MKCoordinateSpan(latitudeDelta: 0.08, longitudeDelta: 0.08)))

    var body: some View {
        Map(position: $position) {
            UserAnnotation()
            if let lat = driverLatitude, let lon = driverLongitude {
                Annotation(L("map.driver"), coordinate: CLLocationCoordinate2D(latitude: lat, longitude: lon)) {
                    Image(systemName: "car.fill")
                        .foregroundStyle(KHERJAColor.royalBlue)
                        .padding(8).background(.white, in: Circle()).shadow(radius: 2)
                }
            }
        }
        .frame(height: 240)
        .accessibilityLabel(L("map.accessibility"))
    }
}

/// Static fallback map, used only when the live MapKit map cannot render
/// (e.g. no location services). The live map is `LiveMapView` above.
/// Phase 3: no coordinate readout here either (see LiveMapView).
struct MapPlaceholderView: View {
    var body: some View {
        ZStack {
            KHERJAColor.softBlue
            VStack(spacing: 8) {
                Image(systemName: "map").font(.largeTitle).foregroundStyle(KHERJAColor.royalBlue)
            }
        }
        .frame(height: 240)
        .accessibilityLabel(L("map.accessibility"))
    }
}
