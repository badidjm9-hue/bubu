import Foundation

// Driver pages V3, PURE logic (Foundation only; compiled by ios/LinuxTests): vehicle registration wizard rules and data,
// access set-up rules, profile edit rules, photo scaling. Mirrors the Android twins VehicleWizardData / WizardReview /
// ProfileLogic (android .../ui/screens/driver/stage). Static lists are app data, not server data.

// MARK: - Wizard pages and choices

enum WizardPage: String, CaseIterable, Equatable {
    case vehicle, capacity, cert, info, vehiclePhoto, certPhoto, criminal, review, status
}

/// Moto engine capacity. Kept in the wizard only: the backend vehicle has no such field.
enum EngineCapacity: String, CaseIterable, Equatable {
    case under125 = "under_125", over125 = "over_125"
    var titleKey: String { self == .under125 ? "dp.cap_under" : "dp.cap_over" }
}

/// Registration certificate type. Kept in the wizard only: the backend vehicle has no such field.
enum CertType: String, CaseIterable, Equatable {
    case permanent, temporary
    var titleKey: String { self == .permanent ? "dp.cert_perm" : "dp.cert_temp" }
}

struct VehicleColourSpec: Equatable {
    var id: String
    var nameKey: String
    var swatchHex: UInt32
}

enum VehicleWizardData {
    /// Review time shown on the status page. 12 h is the reference value; the owner still has to confirm the real figure.
    static let verifyHours = 12
    static let minYear = 1980

    static let colours: [VehicleColourSpec] = [
        VehicleColourSpec(id: "beige", nameKey: "dp.col_beige", swatchHex: 0xE8DCC0),
        VehicleColourSpec(id: "black", nameKey: "dp.col_black", swatchHex: 0x14121C),
        VehicleColourSpec(id: "blue", nameKey: "dp.col_blue", swatchHex: 0x1F4FD8),
        VehicleColourSpec(id: "bronze", nameKey: "dp.col_bronze", swatchHex: 0xB87333),
        VehicleColourSpec(id: "brown", nameKey: "dp.col_brown", swatchHex: 0x6B4226),
        VehicleColourSpec(id: "burgundy", nameKey: "dp.col_burgundy", swatchHex: 0x6D0F25),
        VehicleColourSpec(id: "darkgrey", nameKey: "dp.col_darkgrey", swatchHex: 0x4A4A55),
        VehicleColourSpec(id: "gold", nameKey: "dp.col_gold", swatchHex: 0xD4AF37),
        VehicleColourSpec(id: "grey", nameKey: "dp.col_grey", swatchHex: 0x9A9AA6),
        VehicleColourSpec(id: "green", nameKey: "dp.col_green", swatchHex: 0x2E8B57),
        VehicleColourSpec(id: "lightblue", nameKey: "dp.col_lightblue", swatchHex: 0x7DC4F0),
        VehicleColourSpec(id: "orange", nameKey: "dp.col_orange", swatchHex: 0xF28C28),
        VehicleColourSpec(id: "pink", nameKey: "dp.col_pink", swatchHex: 0xF4A6C0),
        VehicleColourSpec(id: "violet", nameKey: "dp.col_violet", swatchHex: 0x7B3FE4),
        VehicleColourSpec(id: "red", nameKey: "dp.col_red", swatchHex: 0xD62828),
        VehicleColourSpec(id: "white", nameKey: "dp.col_white", swatchHex: 0xFFFFFF),
    ]

    static func colour(id: String?) -> VehicleColourSpec? {
        guard let id = id else { return nil }
        return colours.first { $0.id == id }
    }

    static let carBrands: [String] = [
        "Audi", "BMW", "Chery", "Chevrolet", "Citro\u{00EB}n", "Dacia", "Daewoo", "Dongfeng", "Fiat", "Ford", "Geely", "Honda",
        "Hyundai", "Isuzu", "Jeep", "Kia", "Land Rover", "Mazda", "Mercedes-Benz", "MG", "Mitsubishi", "Nissan", "Opel", "Peugeot",
        "Renault", "Seat", "\u{0160}koda", "Suzuki", "Toyota", "Volkswagen", "Volvo",
    ]
    static let motoBrands: [String] = [
        "Bajaj", "Benelli", "Haojue", "Honda", "Kymco", "Piaggio", "Sanya", "Suzuki", "SYM", "TVS", "Vespa", "Yamaha", "Zontes",
    ]

    static func brands(moto: Bool) -> [String] { moto ? motoBrands : carBrands }

    /// Accent- and case-insensitive form used to search and sort.
    static func fold(_ s: String) -> String {
        s.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil).trimmingCharacters(in: .whitespaces)
    }

    static func letterOf(_ s: String) -> String {
        let f = fold(s)
        guard let first = f.first else { return "#" }
        let up = String(first).uppercased()
        if let scalar = up.unicodeScalars.first, scalar.value >= 0x41, scalar.value <= 0x5A { return up }
        return "#"
    }

    /// Brands that contain `query` (accent- and case-insensitive), grouped under A-Z letter headers, in order.
    static func grouped(_ list: [String], query: String) -> [(letter: String, names: [String])] {
        let q = fold(query)
        let matches = list.filter { q.isEmpty || fold($0).contains(q) }.sorted { fold($0) < fold($1) }
        var out: [(letter: String, names: [String])] = []
        for name in matches {
            let letter = letterOf(name)
            if let i = out.firstIndex(where: { $0.letter == letter }) {
                out[i].names.append(name)
            } else {
                out.append((letter: letter, names: [name]))
            }
        }
        return out.sorted { $0.letter < $1.letter }
    }

    static func yearOk(_ text: String, currentYear: Int) -> Bool {
        guard text.count == 4, let y = Int(text) else { return false }
        return y >= minYear && y <= currentYear + 1
    }

    static func plateOk(_ text: String) -> Bool {
        text.trimmingCharacters(in: .whitespaces).count >= 4
    }

    static func infoValid(brand: String, model: String, colourId: String?, year: String, plate: String, currentYear: Int) -> Bool {
        !brand.trimmingCharacters(in: .whitespaces).isEmpty
            && !model.trimmingCharacters(in: .whitespaces).isEmpty
            && colour(id: colourId) != nil
            && yearOk(year, currentYear: currentYear)
            && plateOk(plate)
    }

    /// The thin progress bar groups the pages in three parts: vehicle choice (1), vehicle information and photo (2), documents (3).
    static func stepOf(_ page: WizardPage) -> (n: Int, of: Int)? {
        switch page {
        case .vehicle, .capacity, .cert: return (1, 3)
        case .info, .vehiclePhoto: return (2, 3)
        case .certPhoto, .criminal: return (3, 3)
        case .review, .status: return nil
        }
    }

    /// Next page in the flow; the capacity page exists for motorcycles only.
    static func next(_ page: WizardPage, moto: Bool) -> WizardPage {
        switch page {
        case .vehicle: return moto ? .capacity : .cert
        case .capacity: return .cert
        case .cert: return .info
        case .info: return .vehiclePhoto
        case .vehiclePhoto: return .certPhoto
        case .certPhoto: return .criminal
        case .criminal: return .review
        case .review, .status: return .status
        }
    }

    /// After registration the vehicle information is sent: going back from the photos must not edit it (the server has it),
    /// so the photo pages chain among themselves and the first one has no previous page.
    static func previous(_ page: WizardPage, moto: Bool) -> WizardPage? {
        switch page {
        case .vehicle: return nil
        case .capacity: return .vehicle
        case .cert: return moto ? .capacity : .vehicle
        case .info: return .cert
        case .vehiclePhoto: return nil
        case .certPhoto: return .vehiclePhoto
        case .criminal: return .certPhoto
        case .review: return .criminal
        case .status: return nil
        }
    }
}

// MARK: - Wizard state (local; only the vehicle register + the certificate photo go to the server)

struct WizardState: Equatable {
    var page: WizardPage = .vehicle
    var moto: Bool? = nil
    var capacity: EngineCapacity? = nil
    var cert: CertType? = nil
    var brand = ""
    var model = ""
    var colourId: String? = nil
    var year = ""
    var plate = ""
    var showErrors = false
    var registering = false
    var registered = false
    var vehiclePhoto = false
    var criminalPhoto = false
    var criminalSkipped = false

    mutating func go(_ p: WizardPage) { page = p; showErrors = false }
    mutating func next() { page = VehicleWizardData.next(page, moto: moto == true); showErrors = false }

    /// False when there is no previous page (the caller then leaves the wizard).
    @discardableResult
    mutating func back() -> Bool {
        guard let p = VehicleWizardData.previous(page, moto: moto == true) else { return false }
        go(p)
        return true
    }

    mutating func setMoto(_ m: Bool) {
        if moto != m { brand = "" }
        moto = m
        if !m { capacity = nil }
    }

    mutating func setYear(_ text: String) {
        year = String(CommissionValidation.normalizeDigits(text).filter { $0 >= "0" && $0 <= "9" }.prefix(4))
    }

    func infoValid(currentYear: Int) -> Bool {
        VehicleWizardData.infoValid(brand: brand, model: model, colourId: colourId, year: year, plate: plate, currentYear: currentYear)
    }
}

// MARK: - Review ("Verifier les informations")

enum ReviewStatus: Equatable { case ok, missing, fix, waiting, notRequired }

struct ReviewRow: Equatable, Identifiable {
    var key: String
    var titleKey: String
    var status: ReviewStatus
    var detail: String? = nil
    /// Wizard page that fixes it (nil = the documents hub).
    var page: WizardPage? = nil
    var required: Bool = true
    var id: String { key }
}

enum WizardReview {
    /// Documents the review requires for this vehicle (raw server type names), as on Android.
    static func requiredDocuments(moto: Bool) -> [String] {
        moto ? ["national_id", "driving_licence", "vehicle_registration"]
             : ["national_id", "driving_licence", "vehicle_registration", "insurance"]
    }

    static func titleKey(forDocument type: String) -> String {
        switch type {
        case "vehicle_registration": return "dp.rv_cert"
        case "national_id": return "dp.rv_id"
        case "driving_licence": return "dp.rv_licence"
        case "insurance": return "dp.rv_insurance"
        default: return "dp.rv_selfie"
        }
    }

    /// `docs` maps a document type to its server status ("pending" | "approved" | "rejected") and rejection reason.
    static func rows(infoOk: Bool, vehiclePhoto: Bool, criminalPhoto: Bool,
                     docs: [String: (status: String, reason: String?)], moto: Bool) -> [ReviewRow] {
        var out: [ReviewRow] = []
        out.append(ReviewRow(key: "info", titleKey: "dp.rv_info", status: infoOk ? .ok : .fix, page: .info))
        out.append(ReviewRow(key: "vphoto", titleKey: "dp.rv_vphoto", status: vehiclePhoto ? .ok : .missing, page: .vehiclePhoto))
        for t in requiredDocuments(moto: moto) {
            let d = docs[t]
            let status: ReviewStatus
            if let d = d { status = d.status == "rejected" ? .fix : .ok } else { status = .missing }
            out.append(ReviewRow(key: t, titleKey: titleKey(forDocument: t), status: status, detail: d?.reason,
                                 page: t == "vehicle_registration" ? .certPhoto : nil))
        }
        out.append(ReviewRow(key: "criminal", titleKey: "dp.rv_criminal", status: criminalPhoto ? .ok : .notRequired,
                             page: .criminal, required: false))
        return out
    }

    static func sendEnabled(_ rows: [ReviewRow]) -> Bool {
        rows.filter { $0.required }.allSatisfy { $0.status == .ok }
    }
}

// MARK: - Photo scaling

enum PhotoScale {
    /// Longest edge of a captured photo sent to the server (full usable resolution, compressed to JPEG).
    static let maxEdge: Double = 1600

    /// Size that fits `maxEdge` on the long side, never enlarging; the aspect ratio is kept.
    static func fit(width: Double, height: Double, maxEdge: Double = PhotoScale.maxEdge) -> (width: Double, height: Double) {
        guard width > 0, height > 0 else { return (0, 0) }
        let long = max(width, height)
        if long <= maxEdge { return (width, height) }
        let k = maxEdge / long
        return ((width * k).rounded(), (height * k).rounded())
    }
}

// MARK: - Access set-up ("Parametrer l'acces aux demandes")

enum AccessItem: String, CaseIterable, Equatable { case notifications, location }

/// Real system status of the two permissions the app needs (no background location, no battery item on iOS).
struct AccessStatusValues: Equatable {
    var notifications = false
    var location = false
    var allDone: Bool { notifications && location }
    func done(_ i: AccessItem) -> Bool { i == .notifications ? notifications : location }
}

enum AccessLogic {
    /// Notification authorization: only "authorized" (or provisional / ephemeral) counts as on.
    static func notificationsOn(authorizationRaw: Int) -> Bool {
        // UNAuthorizationStatus: 0 notDetermined, 1 denied, 2 authorized, 3 provisional, 4 ephemeral
        authorizationRaw == 2 || authorizationRaw == 3 || authorizationRaw == 4
    }

    /// CLAuthorizationStatus: 0 notDetermined, 1 restricted, 2 denied, 3 authorizedAlways, 4 authorizedWhenInUse.
    /// While-in-use is enough: nothing in the app reads the position in the background.
    static func locationOn(authorizationRaw: Int) -> Bool {
        authorizationRaw == 3 || authorizationRaw == 4
    }

    /// True when the system will never show its permission prompt again (denied / restricted): the only way is Settings.
    static func needsSettings(item: AccessItem, authorizationRaw: Int) -> Bool {
        switch item {
        case .notifications: return authorizationRaw == 1
        case .location: return authorizationRaw == 1 || authorizationRaw == 2
        }
    }

    /// True when the system prompt has not been shown yet (the action asks, not opens Settings).
    static func canAsk(item: AccessItem, authorizationRaw: Int) -> Bool { authorizationRaw == 0 }
}

// MARK: - Profile edit

enum ProfileLogic {
    /// First word = first name, the rest = last name (the account stores one full name).
    static func split(_ full: String) -> (first: String, last: String) {
        let parts = full.trimmingCharacters(in: .whitespacesAndNewlines).split(maxSplits: 1, omittingEmptySubsequences: true) { $0 == " " || $0 == "\n" || $0 == "\t" }
        let first = parts.count > 0 ? String(parts[0]) : ""
        let last = parts.count > 1 ? String(parts[1]).trimmingCharacters(in: .whitespaces) : ""
        return (first, last)
    }

    static func join(first: String, last: String) -> String {
        [first.trimmingCharacters(in: .whitespaces), last.trimmingCharacters(in: .whitespaces)].filter { !$0.isEmpty }.joined(separator: " ")
    }

    /// Keeps the first two and last two characters: 0550123451 -> 05\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}\u{2022}51.
    static func mask(_ phone: String) -> String {
        let d = phone.trimmingCharacters(in: .whitespaces)
        if d.count <= 4 { return d }
        let dots = String(repeating: "\u{2022}", count: min(d.count - 4, 8))
        return String(d.prefix(2)) + dots + String(d.suffix(2))
    }

    static func emailOk(_ e: String) -> Bool {
        let t = e.trimmingCharacters(in: .whitespaces)
        if t.isEmpty { return true }
        if t.contains(" ") || t.filter({ $0 == "@" }).count != 1 { return false }
        let parts = t.split(separator: "@", omittingEmptySubsequences: false)
        guard parts.count == 2, !parts[0].isEmpty, let dot = parts[1].lastIndex(of: ".") else { return false }
        let domain = parts[1]
        return dot != domain.startIndex && domain.index(after: dot) != domain.endIndex
    }

    static func canSave(first: String, email: String) -> Bool {
        !first.trimmingCharacters(in: .whitespaces).isEmpty && emailOk(email)
    }

    /// Verified accounts never send the name (BUBU verified it); otherwise it is sent only when it changed.
    static func nameToSend(verified: Bool, first: String, last: String, current: String) -> String? {
        if verified { return nil }
        let joined = join(first: first, last: last)
        return joined.isEmpty || joined == current ? nil : joined
    }
}

// MARK: - Localization keys of the driver pages that are built at runtime (checked against the catalog by the Linux tests)

enum DriverPagesStrings {
    static var dynamicKeys: [String] {
        var keys: [String] = []
        keys += EngineCapacity.allCases.map { $0.titleKey }
        keys += CertType.allCases.map { $0.titleKey }
        keys += VehicleWizardData.colours.map { $0.nameKey }
        keys += ["dp.rv_info", "dp.rv_vphoto", "dp.rv_cert", "dp.rv_id", "dp.rv_licence", "dp.rv_insurance", "dp.rv_selfie", "dp.rv_criminal"]
        keys += ["dp.tx_topup", "dp.tx_ride_fee", "dp.tx_refund", "dp.tx_adjustment", "dp.tx_other"]
        keys += ["dp.st_approved", "dp.st_rejected", "dp.st_needs_info", "dp.st_pending", "dp.st_other"]
        keys += WalletSteps.localKeys + WalletSteps.fallbackKeys
        keys += WalletTopupFailure.ownKeys
        keys += WalletRides.allKeys
        return keys
    }
}
