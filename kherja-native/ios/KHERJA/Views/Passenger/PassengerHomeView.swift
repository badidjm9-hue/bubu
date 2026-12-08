import SwiftUI
import MapKit

// P13 Home · P14 All services · tab shell (Home · My Trips · My Deliveries · Profile).
// Visual layer = BUBU glass design system (Design/). All view models / API wiring unchanged.
// Visual check: NOT VERIFIED (needs macOS).

// MARK: - Tab shell

/// Passenger tabs: Home · My Trips · My Deliveries · Profile (spec order; there is no passenger wallet backend).
/// BUBU AI sheets reachable from a deep link / notification tap (the profile rows push the same screens).
enum PassengerAIRoute: Identifiable {
    case scheduled(String?)
    case routines
    var id: String {
        switch self {
        case .scheduled(let i): return "scheduled-" + (i ?? "")
        case .routines: return "routines"
        }
    }
}

struct PassengerTabView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @State private var aiRoute: PassengerAIRoute?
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
            BubuTabPage(item: BubuNavItem(key: "deliveries", label: L("tab.deliveries"), icon: "deliveries"),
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
            // BUBU AI chat: a full-screen cover so the keyboard / voice panel owns the screen. The gate inside
            // (AIFlowView) is honest: capability off => "not available", never a fake answer.
            .fullScreenCover(isPresented: $appState.openBubuChat) {
                AIFlowView(language: settings.language.rawValue, capabilityOn: capabilities.capabilities.aiEnabled)
                    .environmentObject(appState)
                    .environmentObject(settings)
                    .environmentObject(capabilities)
            }
            .sheet(item: $aiRoute) { route in
                NavigationStack {
                    switch route {
                    case .scheduled(let id):
                        ScheduledRidesView(focusId: id, onAsk: { openChatFromSheet() })
                    case .routines:
                        RoutinesView(onAsk: { openChatFromSheet() })
                    }
                }
                .environmentObject(appState)
                .environmentObject(settings)
                .environmentObject(capabilities)
            }
    }

    private func openChatFromSheet() {
        aiRoute = nil
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) { appState.openBubuChat = true }
    }

    /// Deep-link routing: ride → My Trips, parcel → My Deliveries (Parcels segment), bubu → chat sheet.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride: selectedTab = "trips"
        case .parcel:
            deliveriesSegment = 1
            selectedTab = "deliveries"
        case .bubu: appState.openBubuChat = true
        case .scheduled(let id): aiRoute = .scheduled(id)
        case .routines: aiRoute = .routines
        case .driverTomorrow, .driverAccepted, .driverCommission: break   // driver-app links: nothing to do in the passenger app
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
    /// Real per-km delivery rate from the server; nil hides the price (never invented).
    var deliveryPerKmDZD: Int? = nil
    /// BUBU AI card: shown only when the server says `bubu_ai == true` (strict).
    var aiAvailable: Bool = false
}

struct PassengerHomeActions {
    var onBell: () -> Void = {}
    var onAvatar: () -> Void = {}
    var onSearch: () -> Void = {}
    var onFilter: () -> Void = {}
    var onAi: () -> Void = {}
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
        if BubuThemeMode.night { nightBody } else { aquaBody }
    }

    private var aquaBody: some View {
        BubuBackground {
            ScrollView {
                VStack(spacing: 24) {
                    BubuGreetingHeader(greeting: state.greeting, name: state.userName,
                                       notifications: state.unreadNotifications,
                                       onBell: actions.onBell, onAvatar: actions.onAvatar)
                        .padding(.bottom, -24)
                        .bubuHeaderIn()
                    VStack(spacing: 24) {
                        OfflineBanner()
                        BubuSearchLauncher(placeholder: L("glass.search_placeholder"),
                                           onFilter: actions.onFilter, action: actions.onSearch)
                            .bubuEnter(0)
                        if state.aiAvailable {
                            BubuAiEntryCard(title: L("glass.ai_title"), caption: L("glass.ai_caption"),
                                            openTitle: L("glass.open"), action: actions.onAi)
                                .bubuEnter(1)
                        }
                        BubuHeroCard(title: L("glass.home.hero_title"), subtitle: L("glass.home.hero_sub"),
                                     ctaTitle: L("home.book_ride"), onCta: actions.onBookRide)
                            .bubuEnter(2)
                        HStack(spacing: 12) {
                            BubuServiceShortcut(label: L("glass.service.rides"), art: "photo_tile_car", action: actions.onRides)
                            BubuServiceShortcut(label: L("glass.service.delivery"), art: "photo_tile_scooter", action: actions.onDelivery)
                            BubuServiceShortcut(label: L("glass.service.parcels"), art: "photo_tile_parcel", action: actions.onParcels)
                            BubuServiceShortcut(label: L("glass.service.business"), art: "photo_tile_bag", action: actions.onBusiness)
                        }
                        .bubuEnter(3)
                        VStack(spacing: 12) {
                            SectionHeader(L("glass.popular_services"), actionTitle: L("glass.see_all"),
                                          action: actions.onSeeAllServices)
                            HStack(alignment: .top, spacing: 12) {
                                BubuServiceCard(title: "BUBU " + L("glass.service.rides"),
                                                caption: L("glass.popular.rides_caption"),
                                                price: L("glass.popular.rides_caption"),
                                                art: "photo_car_road", action: actions.onRides)
                                BubuServiceCard(title: "BUBU " + L("glass.service.delivery"),
                                                caption: L("glass.popular.delivery_caption"),
                                                price: state.deliveryPerKmDZD.map { String(format: L("glass.from_per_km"), $0) }
                                                    ?? L("glass.popular.delivery_caption"),
                                                art: "photo_courier_panel",
                                                accent: BubuColor.burgundy, accentSoft: BubuColor.lightBurgundy,
                                                onAccentSoft: BubuColor.burgundy, action: actions.onDelivery)
                            }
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

// MARK: - Night layout (Stitch "BUBU Night Green")
extension PassengerHomeContent {
    /// Map-first home: dark map backdrop (decoration only, no route or price is drawn), glass greeting card and a glass bottom sheet
    /// with the same actions as the Aqua home.
    fileprivate var nightBody: some View {
        ZStack(alignment: .bottom) {
            BubuColor.background.ignoresSafeArea()
            NightMapBackdrop().frame(maxHeight: .infinity, alignment: .top).ignoresSafeArea()
            VStack(spacing: 0) {
                HStack(spacing: 12) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(state.greeting.uppercased()).bubuText(.labelSm, color: BubuColor.textTertiary).lineLimit(1)
                        Text(state.userName).bubuText(.section).lineLimit(1)
                    }
                    Spacer()
                    Button(action: actions.onBell) {
                        ZStack(alignment: .topTrailing) {
                            if let asset = Bubu3D.name(for: "notifications") { Bubu3DImage(asset: asset, size: 40) }
                            if state.unreadNotifications > 0 { Circle().fill(BubuColor.blue).frame(width: 10, height: 10) }
                        }
                    }.buttonStyle(.plain)
                }
                .padding(.horizontal, 16).padding(.vertical, 10)
                .background(BubuColor.card.opacity(0.78), in: RoundedRectangle(cornerRadius: 22, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 22, style: .continuous).stroke(BubuColor.outlineVariant, lineWidth: 1))
                .padding(.horizontal, 16).padding(.top, 8)
                Spacer(minLength: 0)
            }
            VStack(spacing: 14) {
                Capsule().fill(BubuColor.outlineVariant).frame(width: 40, height: 5)
                OfflineBanner()
                BubuSearchLauncher(placeholder: L("glass.search_placeholder"), onFilter: actions.onFilter, action: actions.onSearch)
                ForEach(state.savedPlaces.prefix(3)) { place in
                    GlassListRow(title: place.name, subtitle: place.address, icon: "pickup_location",
                                 showChevron: true, onTap: { actions.onSavedPlace(place) })
                }
                HStack(alignment: .top, spacing: 12) {
                    nightService(L("glass.service.rides"), icon: "trips", action: actions.onRides)
                    nightService(L("glass.service.delivery"), icon: "food", action: actions.onDelivery)
                    nightService(L("glass.service.parcels"), icon: "parcel", action: actions.onParcels)
                }
                if state.aiAvailable {
                    BubuAiEntryCard(title: L("glass.ai_title"), caption: L("glass.ai_caption"),
                                    openTitle: L("glass.open"), action: actions.onAi)
                }
            }
            .padding(.horizontal, 16).padding(.top, 10).padding(.bottom, 24)
            .background(BubuColor.card.opacity(0.94), in: UnevenRoundedRectangle(topLeadingRadius: 28, topTrailingRadius: 28))
            .overlay(UnevenRoundedRectangle(topLeadingRadius: 28, topTrailingRadius: 28).stroke(BubuColor.outlineVariant, lineWidth: 1))
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    private func nightService(_ label: String, icon: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                if let asset = Bubu3D.name(for: icon) { Bubu3DImage(asset: asset, size: 64) }
                Text(label).bubuText(.label).lineLimit(1)
            }
            .frame(maxWidth: .infinity)
        }.buttonStyle(.plain)
    }
}

/// Decorative dark map: faint street grid and a soft green glow. Draws no route and no marker positions (those need real data).
private struct NightMapBackdrop: View {
    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height * 0.62
            ctx.fill(Path(CGRect(x: 0, y: 0, width: w, height: h)),
                     with: .linearGradient(Gradient(colors: [BubuColor.backgroundTop, BubuColor.background]), startPoint: .zero, endPoint: CGPoint(x: 0, y: h)))
            let road = BubuColor.outlineVariant.opacity(0.55)
            func line(_ a: CGPoint, _ b: CGPoint, _ width: CGFloat) {
                var p = Path(); p.move(to: a); p.addLine(to: b)
                ctx.stroke(p, with: .color(road), style: StrokeStyle(lineWidth: width, lineCap: .round))
            }
            line(CGPoint(x: 0, y: h * 0.30), CGPoint(x: w, y: h * 0.22), 7)
            line(CGPoint(x: 0, y: h * 0.62), CGPoint(x: w, y: h * 0.70), 5)
            line(CGPoint(x: w * 0.22, y: 0), CGPoint(x: w * 0.30, y: h), 6)
            line(CGPoint(x: w * 0.68, y: 0), CGPoint(x: w * 0.60, y: h), 7)
            let c = CGPoint(x: w * 0.45, y: h * 0.55)
            ctx.fill(Path(ellipseIn: CGRect(x: c.x - w * 0.5, y: c.y - w * 0.5, width: w, height: w)),
                     with: .radialGradient(Gradient(colors: [BubuColor.blue.opacity(0.30), .clear]), center: c, startRadius: 0, endRadius: w * 0.5))
            ctx.fill(Path(ellipseIn: CGRect(x: c.x - 7, y: c.y - 7, width: 14, height: 14)), with: .color(BubuColor.blue))
            ctx.fill(Path(ellipseIn: CGRect(x: c.x - 3, y: c.y - 3, width: 6, height: 6)), with: .color(.white))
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
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @StateObject private var supportVM = SupportViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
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

    private var homeState: PassengerHomeState {
        var s = PassengerHomeState(greeting: greeting,
                                   userName: appState.currentUser?.fullName ?? "BUBU",
                                   unreadNotifications: supportVM.unreadCount,
                                   isOffline: !monitor.isOnline,
                                   savedPlaces: serverPlaces)
        s.aiAvailable = capabilities.capabilities.aiEnabled
        return s
    }

    var body: some View {
        PassengerHomeContent(
            state: homeState,
            actions: PassengerHomeActions(
                onBell: { route = .notifications },
                onAvatar: onOpenProfile,
                onSearch: { showBookRide = true },
                onFilter: { route = .allServices },
                onAi: { appState.openBubuChat = true },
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
