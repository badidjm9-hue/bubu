import Foundation

/// Saved places (`GET/POST/PATCH/DELETE /users/me/addresses`).
/// Labels: home / work / other. The server caps saved addresses at 20.
@MainActor
final class SavedPlacesViewModel: ObservableObject {
    @Published var places: [SavedAddress] = []
    @Published var errorMessage: String?
    @Published var isLoading = false

    // Editor state
    @Published var editingId: UUID?
    @Published var label: SavedAddress.Label = .home
    @Published var name = ""
    @Published var addressText = ""
    /// Coordinates captured for the place (GPS on save, or geocoded).
    @Published var latitude: Double?
    @Published var longitude: Double?

    private let api = APIClient.shared
    private let location = LocationService()

    /// Captures the device's current GPS position for the place being edited.
    func useCurrentLocation() {
        location.requestPermission()
        location.startUpdating()
        if let coord = location.lastLocation?.coordinate {
            latitude = coord.latitude
            longitude = coord.longitude
        }
    }

    var canSave: Bool { !addressText.isEmpty }

    func refresh() async {
        guard NetworkMonitor.shared.isOnline else { return }
        isLoading = true
        defer { isLoading = false }
        places = (try? await api.savedAddresses()) ?? []
    }

    func startAdd() {
        editingId = nil
        label = .home; name = ""; addressText = ""
        latitude = nil; longitude = nil
    }

    func startEdit(_ place: SavedAddress) {
        editingId = place.id
        label = place.label; name = place.name ?? ""; addressText = place.addressText
        latitude = place.latitude; longitude = place.longitude
    }

    func save() async -> Bool {
        guard canSave else { return false }
        // Capture coordinates: GPS first, otherwise geocode the address.
        if latitude == nil || longitude == nil {
            if let coord = await location.geocode(addressText) {
                latitude = coord.latitude
                longitude = coord.longitude
            }
        }
        let nameValue: String? = name.isEmpty ? nil : name
        if !NetworkMonitor.shared.isOnline {
            // Offline: queue the creation (never claim it saved) and show
            // the place locally as pending.
            let payload: [String: JSONValue] = [
                "label": .string(label.rawValue),
                "name": nameValue.map(JSONValue.string) ?? .null,
                "address_text": .string(addressText),
                "latitude": latitude.map(JSONValue.double) ?? .null,
                "longitude": longitude.map(JSONValue.double) ?? .null,
            ]
            _ = OfflineSyncService.shared.enqueue(operation: .createSavedAddress, payload: payload)
            errorMessage = L("places.queued_offline")
            return false
        }
        do {
            if let id = editingId {
                let updated = try await api.updateSavedAddress(
                    id: id, name: nameValue, addressText: addressText,
                    latitude: latitude, longitude: longitude)
                if let index = places.firstIndex(where: { $0.id == id }) { places[index] = updated }
            } else {
                let created = try await api.createSavedAddress(
                    label: label, name: nameValue,
                    addressText: addressText, latitude: latitude, longitude: longitude)
                places.append(created)
            }
            errorMessage = nil
            return true
        } catch {
            errorMessage = error.localizedDescription
            return false
        }
    }

    func delete(_ place: SavedAddress) async {
        guard NetworkMonitor.shared.isOnline else { return }
        _ = try? await api.deleteSavedAddress(id: place.id)
        places.removeAll { $0.id == place.id }
    }
}
