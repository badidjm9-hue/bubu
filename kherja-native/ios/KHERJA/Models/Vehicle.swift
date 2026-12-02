import Foundation

enum VehicleType: String, Codable, CaseIterable, Identifiable {
    case car, motorcycle
    var id: String { rawValue }
    var labelKey: String { "vehicle.\(rawValue)" }
    /// Base fare in DZD (V1 reference fares; server estimate is authoritative).
    var baseFareDZD: Int { self == .car ? 200 : 120 }
}

/// Server Vehicle (`VehicleInput` / `Vehicle`): make/model/year/color/plate.
/// `year` may be null server-side, so decoding tolerates its absence.
struct Vehicle: Identifiable, Codable, Equatable {
    var id: UUID
    var type: VehicleType
    var make: String
    var model: String
    var color: String
    var plateNumber: String
    var year: Int

    var displayName: String { "\(make) \(model)" }

    enum CodingKeys: String, CodingKey {
        case id, type, make, model, color, year
        case plateNumber = "plate_number"
    }

    static let demo = Vehicle(
        id: UUID(), type: .car, make: "Toyota", model: "Corolla",
        color: "White", plateNumber: "12345 112 16", year: 2021)
}

/// Server Place (`PlaceInput` / `Place`): `address_text`, `place_name`,
/// `latitude`, `longitude`. The client adds a local `id` (the server has
/// none) and `isSaved` (local only — saved places live in
/// `GET /users/me/addresses`).
struct Place: Identifiable, Codable, Equatable {
    var id: UUID
    var name: String
    var address: String
    var latitude: Double
    var longitude: Double
    var isSaved: Bool

    enum CodingKeys: String, CodingKey {
        case latitude, longitude
        case name = "place_name"
        case address = "address_text"
    }

    /// Reference places from the V1 spec (Algiers).
    static let hayHydra = Place(id: UUID(), name: "Hay Hydra", address: "Hay Hydra, Algiers",
                                latitude: 36.745, longitude: 3.05, isSaved: true)
    static let grandePoste = Place(id: UUID(), name: "Grande Poste", address: "Grande Poste, Algiers",
                                   latitude: 36.771, longitude: 3.059, isSaved: true)
    static let airport = Place(id: UUID(), name: "Aéroport Houari Boumediene", address: "Dar El Beïda, Alger",
                               latitude: 36.691, longitude: 3.215, isSaved: false)
}

// MARK: - Place convenience initialisers (in an extension so the
// memberwise initialiser used by the static lets above is preserved).
extension Place {
    /// Build a Place from plain address text (no coordinates yet).
    init(addressText: String) {
        self.id = UUID()
        self.name = addressText.split(separator: ",").first.map(String.init) ?? addressText
        self.address = addressText
        self.latitude = 0
        self.longitude = 0
        self.isSaved = false
    }
}

// Lenient decoding in extensions so memberwise initializers are kept.
extension Vehicle {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(UUID.self, forKey: .id) ?? UUID()
        type = try c.decodeIfPresent(VehicleType.self, forKey: .type) ?? .car
        make = try c.decodeIfPresent(String.self, forKey: .make) ?? ""
        model = try c.decodeIfPresent(String.self, forKey: .model) ?? ""
        color = try c.decodeIfPresent(String.self, forKey: .color) ?? ""
        plateNumber = try c.decodeIfPresent(String.self, forKey: .plateNumber) ?? ""
        year = try c.decodeIfPresent(Int.self, forKey: .year) ?? 0
    }
}

extension Place {
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = UUID()
        address = try c.decodeIfPresent(String.self, forKey: .address) ?? ""
        name = try c.decodeIfPresent(String.self, forKey: .name)
            ?? address.split(separator: ",").first.map(String.init) ?? address
        latitude = try c.decodeIfPresent(Double.self, forKey: .latitude) ?? 0
        longitude = try c.decodeIfPresent(Double.self, forKey: .longitude) ?? 0
        isSaved = false
    }

    /// Encodes only real coordinates: a (0, 0) placeholder is sent as null
    /// so the server falls back to its default distance instead of
    /// computing a fare from the Gulf of Guinea.
    func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(address, forKey: .address)
        try c.encode(name, forKey: .name)
        try c.encode(latitude != 0 ? latitude : nil, forKey: .latitude)
        try c.encode(longitude != 0 ? longitude : nil, forKey: .longitude)
    }
}
