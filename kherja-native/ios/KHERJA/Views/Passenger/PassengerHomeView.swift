import SwiftUI
import MapKit

// P13 Home · P14 All services · tab shell (Accueil · Courses · Portefeuille · Profil, as Android PassengerGlassFlow).
// Light "white / grey / navy liquid glass" design (spec: bubu-light prototype). View models / API wiring unchanged.
// Launch scope (LaunchConfig): rides only (car or motorcycle) + BUBU AI; delivery, parcels, food and offline entries are removed.
// Visual check: NOT VERIFIED (needs macOS).

// MARK: - Tab shell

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

    var body: some View {
        let pages: [BubuTabPage] = [
            BubuTabPage(item: BubuNavItem(key: "home", label: L("tab.home"), icon: "home"),
                        content: AnyView(NavigationStack {
                            PassengerHomeView(onOpenProfile: { selectedTab = "profile" })
                        })),
            BubuTabPage(item: BubuNavItem(key: "trips", label: L("glass.service.rides"), icon: "directions_car"),
                        content: AnyView(NavigationStack { MyRidesView() })),
            BubuTabPage(item: BubuNavItem(key: "wallet", label: L("tab.wallet"), icon: "wallet"),
                        content: AnyView(NavigationStack { WalletView(showsBack: false) })),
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

    /// Deep-link routing: ride (and a legacy parcel link) → Courses, bubu → chat.
    private func routeDeepLink(_ link: DeepLink) {
        switch link {
        case .ride, .parcel: selectedTab = "trips"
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
    /// BUBU AI entry: shown only when the server says `bubu_ai == true` (strict).
    var aiAvailable: Bool = false
    /// Car or motorcycle, preselected for the booking flow.
    var vehicle: VehicleType = .car
}

struct PassengerHomeActions {
    var onBell: () -> Void = {}
    var onAvatar: () -> Void = {}
    var onSearch: () -> Void = {}
    var onAi: () -> Void = {}
    var onBookRide: () -> Void = {}
    var onVehicle: (VehicleType) -> Void = { _ in }
    var onSavedPlace: (Place) -> Void = { _ in }
}

struct PassengerHomeContent: View {
    let state: PassengerHomeState
    let actions: PassengerHomeActions

    var body: some View {
        ZStack(alignment: .bottom) {
            BubuColor.backgroundBottom.ignoresSafeArea()
            LightMapBackdrop().ignoresSafeArea()
            VStack(spacing: 0) {
                topBar.padding(.horizontal, 18).padding(.top, 8).bubuHeaderIn()
                Spacer(minLength: 0)
            }
            sheet.bubuSheetUp()
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    /// Avatar on the leading side; BUBU AI (navy) and notifications on the trailing side.
    private var topBar: some View {
        HStack(spacing: 10) {
            GlassIconTile("profile", onTap: actions.onAvatar)
                .accessibilityLabel(L("tab.profile"))
            Spacer()
            if state.aiAvailable {
                GlassIconTile("auto_awesome", selected: true, onTap: actions.onAi)
                    .accessibilityLabel(L("glass.ai_title"))
            }
            ZStack(alignment: .topTrailing) {
                GlassIconTile("notifications", onTap: actions.onBell)
                if state.unreadNotifications > 0 {
                    Circle().fill(BubuColor.blue).frame(width: 9, height: 9)
                        .overlay(Circle().strokeBorder(Color.white, lineWidth: 1.5))
                }
            }
            .accessibilityLabel(L("notifications.title"))
        }
    }

    /// Glass sheet: greeting, "Where to" field, car / moto choice, saved places, order button.
    private var sheet: some View {
        VStack(alignment: .leading, spacing: 12) {
            Capsule().fill(BubuColor.outlineVariant).frame(width: 38, height: 5)
                .frame(maxWidth: .infinity)
            OfflineBanner()
            Text(state.greeting + ", " + state.userName).bubuText(.heading).lineLimit(1)
                .bubuEnter(0)
            whereTo.bubuEnter(1)
            HStack(spacing: 10) {
                vehicleCard(.car, icon: "directions_car")
                vehicleCard(.motorcycle, icon: "two_wheeler")
            }
            .bubuEnter(2)
            if !state.savedPlaces.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(state.savedPlaces.prefix(4)) { place in
                            Button(action: { actions.onSavedPlace(place) }) {
                                Text(place.name).bubuText(.label).lineLimit(1)
                                    .padding(.horizontal, 14).padding(.vertical, 9)
                                    .background(Capsule().fill(BubuColor.surfaceLow))
                                    .overlay(Capsule().strokeBorder(BubuColor.hairline, lineWidth: 1))
                            }
                            .buttonStyle(BubuPressStyle())
                        }
                    }
                }
                .bubuEnter(3)
            }
            BubuButton(L("home.order_driver"), height: 56, action: actions.onBookRide)
                .bubuEnter(4)
        }
        .padding(.horizontal, 20).padding(.top, 14).padding(.bottom, 24)
        .glassSurface(UnevenRoundedRectangle(topLeadingRadius: 32, topTrailingRadius: 32))
    }

    private var whereTo: some View {
        Button(action: actions.onSearch) {
            HStack(spacing: 10) {
                GlassIconTile("search", size: BubuSize.iconTileSm)
                Text(L("home.where_to")).bubuText(.body, color: BubuColor.textSecondary).lineLimit(1)
                Spacer(minLength: 0)
            }
            .padding(.horizontal, 8)
            .frame(height: 56)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(Color.white))
            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(BubuColor.hairline, lineWidth: 1))
            .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L("home.where_to"))
    }

    private func vehicleCard(_ type: VehicleType, icon: String) -> some View {
        let selected = state.vehicle == type
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        return Button(action: { actions.onVehicle(type) }) {
            VStack(alignment: .leading, spacing: 8) {
                GlassIconTile(icon, selected: selected)
                Text(L(type.labelKey)).bubuText(.label).lineLimit(1)
            }
            .padding(14)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(selected ? Color.white : BubuColor.surfaceLow))
            .overlay(shape.strokeBorder(selected ? BubuColor.navy : BubuColor.hairline, lineWidth: selected ? 2 : 1))
            .shadow(color: BubuColor.shadowNavy.opacity(selected ? 0.12 : 0), radius: 12, x: 0, y: 10)
            .offset(y: selected ? -2 : 0)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L(type.labelKey))
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

/// Decorative pale city map (blocks, white roads, one park). Draws no route and no marker positions (those need real data).
private struct LightMapBackdrop: View {
    var body: some View {
        Canvas { ctx, size in
            let w = size.width, h = size.height
            ctx.fill(Path(CGRect(x: 0, y: 0, width: w, height: h)), with: .color(BubuColor.backgroundBottom))
            for i in 0..<26 {
                let x = CGFloat((i * 71) % 380) / 390 * w
                let y = CGFloat((i * 131) % 820) / 844 * h
                let rect = CGRect(x: x, y: y, width: CGFloat(40 + (i * 13) % 50), height: CGFloat(30 + (i * 17) % 40))
                ctx.fill(Path(roundedRect: rect, cornerRadius: 6), with: .color(BubuColor.outlineVariant))
            }
            ctx.fill(Path(roundedRect: CGRect(x: w * 0.54, y: h * 0.30, width: 110, height: 80), cornerRadius: 20),
                     with: .color(BubuColor.successSoft))
            func road(_ a: CGPoint, _ b: CGPoint) {
                var p = Path(); p.move(to: a); p.addLine(to: b)
                ctx.stroke(p, with: .color(.white), style: StrokeStyle(lineWidth: 14, lineCap: .round))
            }
            road(CGPoint(x: 0, y: h * 0.24), CGPoint(x: w, y: h * 0.14))
            road(CGPoint(x: 0, y: h * 0.56), CGPoint(x: w, y: h * 0.50))
            road(CGPoint(x: w * 0.20, y: 0), CGPoint(x: w * 0.15, y: h))
            road(CGPoint(x: w * 0.69, y: 0), CGPoint(x: w * 0.77, y: h))
        }
        .accessibilityHidden(true)
    }
}

// MARK: - Wiring (P13)

enum PassengerHomeRoute: Hashable {
    case allServices, delivery, parcels, notifications, food, goods, offline, places, mesh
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
    @State private var route: PassengerHomeRoute?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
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
        s.vehicle = passengerVM.vehicleType
        return s
    }

    var body: some View {
        PassengerHomeContent(
            state: homeState,
            actions: PassengerHomeActions(
                onBell: { route = .notifications },
                onAvatar: onOpenProfile,
                onSearch: { showBookRide = true },
                onAi: { appState.openBubuChat = true },
                onBookRide: { showBookRide = true },
                onVehicle: { type in
                    BubuHaptics.tap()
                    withAnimation(reduceMotion ? nil : BubuMotionKit.state) { passengerVM.vehicleType = type }
                },
                onSavedPlace: { place in
                    passengerVM.destination = place
                    showBookRide = true
                }))
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .notifications: NotificationsView()
            case .places: SavedPlacesView()
            // Delivery, parcels, food and offline entries are not part of the first release (LaunchConfig).
            case .allServices, .delivery, .parcels, .food, .goods, .offline, .mesh: EmptyView()
            }
        }
        .sheet(isPresented: $showBookRide) { BookRideView() }
        .task {
            await savedPlacesVM.refresh()
            await supportVM.refreshNotifications()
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
