import SwiftUI
import MapKit

// P13 Home · P14 All services · tab shell (Accueil · Courses · Portefeuille · Profil, as Android PassengerGlassFlow).
// Purple stage design (board bubu-pitch v3): map-first home + one white sheet. View models / API wiring unchanged.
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
            BubuTabPage(item: BubuNavItem(key: "trips", label: L("tab.my_trips"), icon: "route"),
                        content: AnyView(NavigationStack { MyRidesView() })),
            BubuTabPage(item: BubuNavItem(key: "wallet", label: L("tab.wallet"), icon: "wallet"),
                        content: AnyView(NavigationStack { WalletView(showsBack: false) })),
            BubuTabPage(item: BubuNavItem(key: "profile", label: L("tab.profile"), icon: "person"),
                        content: AnyView(NavigationStack { ProfileView() })),
        ]
        BubuTabShell(pages: pages, selected: $selectedTab)
            .environmentObject(passengerVM)
            .environmentObject(parcelVM)
            .overlay(alignment: .bottomTrailing) {
                // BUBU AI entry: only when the server says `bubu_ai == true` (strict) and BUBU is on in Settings.
                // The home tab shows its own floating "BUBU AI" capsule over the map; the other tabs keep the round FAB.
                if selectedTab != "home" && settings.bubuEnabled && capabilities.capabilities.aiEnabled {
                    AIFab { appState.openBubuChat = true }
                        .padding()
                        .padding(.bottom, 88)
                }
            }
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
    /// Icon per saved place (home / work / pin), same order as `savedPlaces`.
    var savedPlaceIcons: [String] = []
    /// BUBU AI entry: shown only when the server says `bubu_ai == true` (strict) and the rider kept BUBU on.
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
    var onAddPlace: () -> Void = {}
    var onParcel: () -> Void = {}
}

/// Purple stage home (board screens 2 and 3): the real map full screen (lavender-washed), glass orbs on top
/// (profile, bell), the floating "BUBU AI" capsule, then ONE white sheet: "Où allez-vous ?", the search field,
/// Voiture / Moto tiles with the side-view vehicles (selected = lime + tick) and the saved-place chips.
/// The floating nav sits over the bottom of the sheet. Everything mirrors for Arabic (RTL).
struct PassengerHomeContent: View {
    let state: PassengerHomeState
    let actions: PassengerHomeActions

    private var initial: String {
        state.userName.trimmingCharacters(in: .whitespaces).first.map { String($0).uppercased() } ?? "B"
    }

    var body: some View {
        ZStack(alignment: .bottom) {
            HomeLiveMap()
                .ignoresSafeArea()
            VStack(spacing: 0) {
                topRow
                    .padding(.horizontal, 16)
                    .padding(.top, 8)
                    .bubuHeaderIn()
                Spacer(minLength: 12)
                HStack {
                    BubuModeSwitchPill()
                    Spacer()
                    if state.aiAvailable {
                        BubuAICapsule(action: actions.onAi)
                    }
                }
                .padding(.horizontal, 16)
                .padding(.bottom, 12)
                .bubuPopIn()
                sheet
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    /// Profile orb (initial) · bell orb. (The board's "drivers nearby" pill is left out: the app holds no such data.)
    private var topRow: some View {
        HStack(spacing: 8) {
            Button(action: actions.onAvatar) {
                Text(initial)
                    .font(BubuFont.font(size: 16, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.stageDeep)
                    .frame(width: 44, height: 44)
                    .bubuFloatingGlass(Circle(), opacity: 0.8)
            }
            .buttonStyle(BubuPressStyle())
            .accessibilityLabel(L("tab.profile"))
            Spacer(minLength: 8)
            GlassIconButton("notifications", size: 44, dot: state.unreadNotifications > 0,
                            accessibilityText: L("notifications.title"), action: actions.onBell)
        }
    }

    private var sheet: some View {
        BubuStageSheet {
            Text(L("home.where_to"))
                .bubuText(.title, color: BubuColor.ink)
                .lineLimit(2)
                .minimumScaleFactor(0.8)
                .bubuEnter(0)
            OfflineBanner()
            BubuSearchField(placeholder: L("home.search"), action: actions.onSearch)
                .padding(.top, 2)
                .bubuEnter(1)
            HStack(spacing: 12) {
                BubuVehicleTile(type: .car, title: L("vehicle.car"), caption: L("stage.home.car_caption"),
                                selected: state.vehicle == .car, action: { actions.onVehicle(.car) })
                BubuVehicleTile(type: .motorcycle, title: L("vehicle.motorcycle"), caption: L("stage.home.moto_caption"),
                                selected: state.vehicle == .motorcycle, action: { actions.onVehicle(.motorcycle) })
            }
            .padding(.top, 2)
            .bubuEnter(2)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(Array(state.savedPlaces.prefix(4).enumerated()), id: \.element.id) { index, place in
                        BubuPlaceChip(icon: index < state.savedPlaceIcons.count ? state.savedPlaceIcons[index] : "location_on",
                                      title: place.name, action: { actions.onSavedPlace(place) })
                    }
                    BubuPlaceChip(icon: "add", accessibilityText: L("home.saved_places"), action: actions.onAddPlace)
                }
                .padding(.vertical, 2)
            }
            .padding(.bottom, 8)
            .bubuEnter(3)
            if LaunchConfig.delivery {
                Button(action: actions.onParcel) {
                    HStack(spacing: 12) {
                        ZStack {
                            Circle().fill(Color.white)
                            Circle().strokeBorder(BubuColor.lavender, lineWidth: 1)
                            BubuIcon("inventory_2", size: 18, tint: BubuColor.electric)
                        }
                        .frame(width: 38, height: 38)
                        Text(L("home.courier_delivery"))
                            .font(BubuFont.font(size: 16, weight: 600, arabic: false))
                            .foregroundColor(BubuColor.ink)
                            .lineLimit(1)
                        Spacer(minLength: 8)
                        BubuIcon("chevron_right", size: 20, tint: BubuColor.textSecondary)
                    }
                    .padding(.horizontal, 12)
                    .frame(minHeight: 56)
                    .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(BubuColor.tint))
                    .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).strokeBorder(BubuColor.lavender, lineWidth: 1))
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("home.courier_delivery"))
                .bubuEnter(4)
            }
        }
    }
}

/// Real MapKit map for the home (the rider's own position when allowed, Algiers otherwise), muted and washed toward
/// lavender so the white sheet and glass orbs read on top. Shows no invented markers.
struct HomeLiveMap: View {
    @State private var position = MapCameraPosition.userLocation(
        fallback: .region(MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: 36.7538, longitude: 3.0588),
                                             span: MKCoordinateSpan(latitudeDelta: 0.05, longitudeDelta: 0.05))))

    var body: some View {
        Map(position: $position) {
            UserAnnotation()
        }
        .mapStyle(.standard(elevation: .flat, emphasis: .muted, pointsOfInterest: .excludingAll))
        .tint(BubuColor.electric)
        .overlay(BubuColor.lavender.opacity(0.22).allowsHitTesting(false))
        .accessibilityLabel(L("map.accessibility"))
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
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @StateObject private var supportVM = SupportViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var showBookRide = false
    @State private var showParcel = false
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
        s.savedPlaceIcons = savedPlacesVM.places.map { saved in
            switch saved.label {
            case .home: return "home"
            case .work: return "work"
            case .other: return "location_on"
            }
        }
        s.aiAvailable = settings.bubuEnabled && capabilities.capabilities.aiEnabled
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
                },
                onAddPlace: { route = .places },
                onParcel: { showParcel = true }))
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .notifications: NotificationsView()
            case .places: SavedPlacesView()
            // Delivery, parcels, food and offline entries are not part of the first release (LaunchConfig).
            case .allServices, .delivery, .parcels, .food, .goods, .offline, .mesh: EmptyView()
            }
        }
        .sheet(isPresented: $showBookRide) { BookRideView() }
        .sheet(isPresented: $showParcel) { NavigationStack { ParcelBookingView() } }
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
                    // Board top-down car (lime = your driver).
                    BubuCarTop(lime: true)
                }
            }
        }
        .mapStyle(.standard(elevation: .flat, emphasis: .muted, pointsOfInterest: .excludingAll))
        .tint(BubuColor.electric)
        .frame(height: height)
        .clipShape(shape)
        .overlay(shape.strokeBorder(BubuColor.lavender, lineWidth: 1))
        .accessibilityLabel(L("map.accessibility"))
    }
}

/// Static fallback shown when the live map cannot render.
struct MapPlaceholderView: View {
    var body: some View {
        ZStack {
            BubuMapArt().clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
            BubuYouAreHereDot()
        }
        .frame(height: 240)
        .accessibilityLabel(L("map.accessibility"))
    }
}
