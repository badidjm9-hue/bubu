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

    // Violet board "Accueil": greeting row, glass search pill with the dark AI orb, car / moto cards with the
    // board's CAR / MOTO art, saved places, order button. The floating glass tab bar sits below.
    var body: some View {
        BubuBackground {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    header.bubuHeaderIn()
                    OfflineBanner()
                    searchPill.bubuEnter(1)
                    Text(L("ride.choose_vehicle")).bubuText(.section).bubuEnter(2)
                    HStack(spacing: 12) {
                        vehicleCard(.car)
                        vehicleCard(.motorcycle)
                    }
                    .bubuEnter(3)
                    if !state.savedPlaces.isEmpty {
                        Text(L("home.saved_places")).bubuText(.section).bubuEnter(4)
                        ForEach(Array(state.savedPlaces.prefix(4).enumerated()), id: \.element.id) { index, place in
                            placeRow(place).bubuEnter(5 + index)
                        }
                    }
                    BubuButton(L("home.order_driver"), height: 52, action: actions.onBookRide)
                        .bubuEnter(6)
                        .padding(.top, 4)
                }
                .padding(.horizontal, 20)
                .padding(.top, 12)
                .padding(.bottom, 24)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    /// Avatar · "Bonsoir, Amine" (violet) over "Where to?" · bell orb with a lime dot when unread.
    private var header: some View {
        HStack(spacing: 10) {
            Button(action: actions.onAvatar) { BubuAvatar(name: state.userName, size: 46) }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("tab.profile"))
            VStack(alignment: .leading, spacing: 0) {
                Text(state.greeting + " " + state.userName)
                    .font(BubuFont.font(size: 19, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.navy)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(L("home.where_to")).bubuText(.bodySm, color: BubuColor.textSecondary).lineLimit(1)
            }
            Spacer(minLength: 8)
            GlassIconButton("notifications", size: 40, dot: state.unreadNotifications > 0,
                            accessibilityText: L("notifications.title"), action: actions.onBell)
        }
    }

    /// Board glass pill: placeholder + dark round BUBU AI button (search glyph when AI is off).
    private var searchPill: some View {
        HStack(spacing: 8) {
            Button(action: actions.onSearch) {
                HStack {
                    Text(L("home.search")).bubuText(.body, color: BubuColor.textSecondary).lineLimit(1)
                    Spacer(minLength: 0)
                }
                .frame(maxHeight: .infinity)
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(L("home.search"))
            Button(action: state.aiAvailable ? actions.onAi : actions.onSearch) {
                ZStack {
                    Circle().fill(BubuColor.textPrimary)
                    BubuIcon(state.aiAvailable ? "auto_awesome" : "search", size: 18, tint: .white)
                }
                .frame(width: 40, height: 40)
            }
            .buttonStyle(BubuPressStyle(pressedScale: 0.94))
            .accessibilityLabel(state.aiAvailable ? L("glass.ai_title") : L("home.search"))
        }
        .padding(.leading, 16)
        .padding(.trailing, 6)
        .frame(height: 52)
        .glassSurface(Capsule())
    }

    /// Board .veh card: lavender art well with CAR / MOTO, title, violet "+" orb. Selected = violet ring + lime check.
    private func vehicleCard(_ type: VehicleType) -> some View {
        let selected = state.vehicle == type
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        return Button(action: { actions.onVehicle(type) }) {
            VStack(alignment: .leading, spacing: 0) {
                ZStack(alignment: .topLeading) {
                    RadialGradient(colors: [Color(red: 220 / 255, green: 208 / 255, blue: 1),
                                            Color(red: 241 / 255, green: 236 / 255, blue: 254 / 255)],
                                   center: .bottom, startRadius: 0, endRadius: 140)
                    VStack {
                        Spacer(minLength: 0)
                        BubuVehicleArt(type: type, width: 118)
                            .bubuLoop(.float)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, 6)
                    if selected {
                        BubuLimeBadge("✓").padding(8)
                    }
                }
                .frame(height: 96)
                HStack {
                    Text(L(type.labelKey)).bubuText(.label).lineLimit(1)
                    Spacer(minLength: 4)
                    BubuOrb(icon: "add", on: true, size: 30)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
            }
            .background(shape.fill(Color.white))
            .clipShape(shape)
            .overlay(shape.strokeBorder(selected ? BubuColor.navy : Color.clear, lineWidth: 2))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(L(type.labelKey))
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }

    /// Board "Récents" row: white card, pin orb, place name + address.
    private func placeRow(_ place: Place) -> some View {
        Button(action: { actions.onSavedPlace(place) }) {
            HStack(spacing: 10) {
                BubuOrb(icon: "location_on")
                VStack(alignment: .leading, spacing: 0) {
                    Text(place.name).bubuText(.label).lineLimit(1)
                    if !place.address.isEmpty && place.address != place.name {
                        Text(place.address).bubuText(.bodySm, color: BubuColor.textSecondary).lineLimit(1)
                    }
                }
                Spacer(minLength: 0)
            }
            .padding(10)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
        }
        .buttonStyle(BubuPressStyle())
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
                        Circle().fill(BubuColor.navy)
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
