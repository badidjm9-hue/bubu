import CoreLocation
import Combine

/// CoreLocation wrapper: GPS position, permission state, geocoding, and
/// periodic driver-location posting (`POST /drivers/location`).
@MainActor
final class LocationService: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published private(set) var authorization: CLAuthorizationStatus = .notDetermined
    @Published private(set) var lastLocation: CLLocation?
    @Published private(set) var locationError: String?

    private let manager = CLLocationManager()
    /// When true (driver online / on-trip) the last location is posted to
    /// `POST /drivers/location` every 30 s while online.
    var isPostingDriverLocation = false
    private var postTimer: Timer?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
        authorization = manager.authorizationStatus
    }

    func requestPermission() { manager.requestWhenInUseAuthorization() }

    func startUpdating() {
        guard authorization == .authorizedWhenInUse || authorization == .authorizedAlways else {
            requestPermission(); return
        }
        manager.startUpdatingLocation()
    }

    func stopUpdating() { manager.stopUpdatingLocation() }

    /// Starts GPS + the 30 s driver-location posting loop. Call when the
    /// driver goes online / accepts a trip; `stopDriverLocationPosting()`
    /// when they go offline. Posting is best-effort and online-only.
    func startDriverLocationPosting() {
        isPostingDriverLocation = true
        startUpdating()
        postTimer?.invalidate()
        postTimer = Timer.scheduledTimer(withTimeInterval: 30, repeats: true) { [weak self] _ in
            Task { @MainActor in await self?.postDriverLocation() }
        }
    }

    func stopDriverLocationPosting() {
        isPostingDriverLocation = false
        postTimer?.invalidate()
        postTimer = nil
    }

    func postDriverLocation() async {
        guard isPostingDriverLocation, NetworkMonitor.shared.isOnline,
              let location = lastLocation else { return }
        _ = try? await APIClient.shared.updateDriverLocation(
            latitude: location.coordinate.latitude, longitude: location.coordinate.longitude)
    }

    /// One-shot reverse-geocode of an address string (used when saving a
    /// place without GPS coordinates). Returns nil when it cannot be resolved.
    func geocode(_ address: String) async -> (latitude: Double, longitude: Double)? {
        await withCheckedContinuation { continuation in
            CLGeocoder().geocodeAddressString(address) { placemarks, _ in
                if let coord = placemarks?.first?.location?.coordinate {
                    continuation.resume(returning: (coord.latitude, coord.longitude))
                } else {
                    continuation.resume(returning: nil)
                }
            }
        }
    }

    // MARK: CLLocationManagerDelegate
    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        Task { @MainActor in
            self.lastLocation = locations.last
            if self.isPostingDriverLocation {
                await self.postDriverLocation()
            }
        }
    }
    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in self.locationError = error.localizedDescription }
    }
    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor in
            self.authorization = manager.authorizationStatus
            if self.authorization == .authorizedWhenInUse { self.manager.startUpdatingLocation() }
        }
    }
}
