import SwiftUI
import MapKit

/// Passenger tabs (names match Android): Home, My Rides, Parcel, Activity, Profile.
struct PassengerTabView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var passengerVM = PassengerViewModel()
    @StateObject private var parcelVM = ParcelViewModel()
    @State private var selectedTab = 0

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack { PassengerHomeView() }
                .tabItem { Label(L("tab.home"), systemImage: "house") }
                .tag(0)
            NavigationStack { MyRidesView() }
                .tabItem { Label(L("tab.my_rides"), systemImage: "car") }
                .tag(1)
            NavigationStack { ParcelBookingView() }
                .tabItem { Label(L("tab.parcel"), systemImage: "shippingbox") }
                .tag(2)
            NavigationStack { ActivityView() }
                .tabItem { Label(L("tab.activity"), systemImage: "clock") }
                .tag(3)
            NavigationStack { ProfileView() }
                .tabItem { Label(L("tab.profile"), systemImage: "person") }
                .tag(4)
        }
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
struct PassengerHomeView: View {
    @EnvironmentObject private var passengerVM: PassengerViewModel
    @EnvironmentObject private var appState: AppState
    @StateObject private var savedPlacesVM = SavedPlacesViewModel()
    @State private var showBookRide = false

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

    var body: some View {
        // ScrollView: the map stays at the top, the content below it
        // scrolls on iPhone SE / large Dynamic Type instead of clipping
        // the Book Ride button.
        ScrollView {
            VStack(spacing: 0) {
                OfflineBanner()
                LiveMapView()
            VStack(alignment: .leading, spacing: 12) {
                // Greeting: interpolate AFTER localisation — the key is
                // "home.hello" ("Hello") with a %@ placeholder (Phase 2).
                Text(String(format: L("home.hello"), appState.currentUser?.fullName ?? ""))
                    .font(.title2).bold()
                Text(L("home.saved_places")).font(.headline)
                ForEach(savedPlaces) { place in
                    Button {
                        passengerVM.destination = place
                        showBookRide = true
                    } label: {
                        Label(place.name, systemImage: "mappin.circle.fill")
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    .buttonStyle(.bordered)
                }
                Button(L("home.book_ride")) { showBookRide = true }
                    .kherjaPrimaryButton().frame(maxWidth: .infinity)
                HStack(spacing: 12) {
                    NavigationLink(L("goods.title")) { GoodsDeliveryView() }
                        .buttonStyle(.bordered).frame(maxWidth: .infinity)
                    NavigationLink(L("offline.title")) { OfflineRequestView() }
                        .buttonStyle(.bordered).frame(maxWidth: .infinity)
                }
            }
            .padding()
        }
        }
        .navigationTitle("BUBU")
        .toolbar {
            NavigationLink { SettingsView() } label: { Image(systemName: "gearshape") }
                .accessibilityLabel(L("settings.title"))
        }
        .sheet(isPresented: $showBookRide) { BookRideView() }
        .task { await savedPlacesVM.refresh() }
    }
}

/// Live map (MapKit, iOS 17 `Map` + `MapCameraPosition`) with the driver's
/// annotation when a driver is assigned. `MapPlaceholderView` below is kept
/// only as the static fallback when MapKit cannot render.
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
        .overlay(alignment: .bottomLeading) {
            Text("Alger — 36.7538, 3.0588").font(.caption)
                .padding(6).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 8))
                .padding(8)
        }
    }
}

/// Static fallback map, used only when the live MapKit map cannot render
/// (e.g. no location services). The live map is `LiveMapView` above.
struct MapPlaceholderView: View {
    var body: some View {
        ZStack {
            KHERJAColor.lightGray
            VStack(spacing: 8) {
                Image(systemName: "map").font(.largeTitle).foregroundStyle(.secondary)
                Text("Alger — 36.7538, 3.0588").font(.caption).foregroundStyle(.secondary)
            }
        }
        .frame(height: 240)
        .accessibilityLabel(L("map.accessibility"))
    }
}
