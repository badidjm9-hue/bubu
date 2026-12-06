import Foundation

// BUBU AI + scheduling wire models (design/AI_CONTRACT_V1.md). PURE Foundation only: compiled and tested on Linux
// (ios/LinuxTests). Every field is decoded leniently: a missing or extra key never fails a screen (Android parity,
// android data/ai/AiModels.kt). Fares are always the SERVER estimate; nothing here ever builds a price.

// MARK: - Lenient decoding helpers

extension KeyedDecodingContainer {
    func lenient<T: Decodable>(_ type: T.Type, _ key: Key, _ fallback: T) -> T {
        ((try? decodeIfPresent(type, forKey: key)) ?? nil) ?? fallback
    }
    func lenientOpt<T: Decodable>(_ type: T.Type, _ key: Key) -> T? {
        (try? decodeIfPresent(type, forKey: key)) ?? nil
    }
}

/// Generic JSON (server `summary` / `data` / prefs / driver objects). Unknown shapes decode, never throw.
enum AIJSON: Codable, Equatable {
    case string(String), int(Int), double(Double), bool(Bool), null
    case array([AIJSON]), object([String: AIJSON])

    init(from decoder: Decoder) throws {
        let c = try decoder.singleValueContainer()
        if c.decodeNil() { self = .null; return }
        if let v = try? c.decode(Bool.self) { self = .bool(v); return }
        if let v = try? c.decode(Int.self) { self = .int(v); return }
        if let v = try? c.decode(Double.self) { self = .double(v); return }
        if let v = try? c.decode(String.self) { self = .string(v); return }
        if let v = try? c.decode([AIJSON].self) { self = .array(v); return }
        if let v = try? c.decode([String: AIJSON].self) { self = .object(v); return }
        self = .null
    }
    func encode(to encoder: Encoder) throws {
        var c = encoder.singleValueContainer()
        switch self {
        case .string(let v): try c.encode(v)
        case .int(let v): try c.encode(v)
        case .double(let v): try c.encode(v)
        case .bool(let v): try c.encode(v)
        case .null: try c.encodeNil()
        case .array(let v): try c.encode(v)
        case .object(let v): try c.encode(v)
        }
    }

    /// Non-blank string value.
    var str: String? { if case .string(let s) = self, !s.trimmingCharacters(in: .whitespaces).isEmpty { return s }; return nil }
    var number: Double? {
        switch self {
        case .int(let i): return Double(i)
        case .double(let d): return d
        default: return nil
        }
    }
    var flag: Bool? { if case .bool(let b) = self { return b }; return nil }
    var obj: [String: AIJSON]? { if case .object(let o) = self { return o }; return nil }
    var arr: [AIJSON]? { if case .array(let a) = self { return a }; return nil }
    subscript(key: String) -> AIJSON? { obj?[key] }
}

extension Optional where Wrapped == AIJSON {
    func str(_ key: String) -> String? { self?[key]?.str }
    func num(_ key: String) -> Double? { self?[key]?.number }
    /// `summary.pickup.address_text` style nested place.
    func place(_ key: String) -> String? { self?[key]?["address_text"]?.str }
}

// MARK: - Capabilities (STRICT for the assistant: hidden unless the server says `true`)

extension AppCapabilities {
    /// BUBU AI entries (floating button, Home card, Support row, Profile rows) exist ONLY when `bubu_ai` is explicitly
    /// `true`. Unknown flag / offline / not loaded = hidden (an assistant must never appear on unknown capabilities).
    var aiEnabled: Bool { features["bubu_ai"] == .bool(true) }
    /// Scheduled rides / routines work without Gemini; shown unless the deployment says they are off.
    var scheduledRidesVisible: Bool { isAvailable(.scheduledRides) }
    var routinesVisible: Bool { isAvailable(.routines) }
    /// Driver "Tomorrow's rides": hidden only when `night_dispatch` is present and false (absent = shown).
    var nightDispatchVisible: Bool { isAvailable(.nightDispatch) }
}

// MARK: - Chat

struct AIStatus: Decodable, Equatable {
    var configured: Bool
    var consentAccepted: Bool
    var memoryEnabled: Bool
    enum CodingKeys: String, CodingKey {
        case configured
        case consentAccepted = "consent_accepted"
        case memoryEnabled = "memory_enabled"
    }
    init(configured: Bool = false, consentAccepted: Bool = false, memoryEnabled: Bool = false) {
        self.configured = configured; self.consentAccepted = consentAccepted; self.memoryEnabled = memoryEnabled
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        configured = c.lenient(Bool.self, .configured, false)
        consentAccepted = c.lenient(Bool.self, .consentAccepted, false)
        memoryEnabled = c.lenient(Bool.self, .memoryEnabled, false)
    }
}

struct AIConsent: Decodable, Equatable {
    var requiredVersion: String
    var accepted: Bool
    enum CodingKeys: String, CodingKey { case requiredVersion = "required_version", accepted }
    init(requiredVersion: String = "", accepted: Bool = false) { self.requiredVersion = requiredVersion; self.accepted = accepted }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        requiredVersion = c.lenient(String.self, .requiredVersion, "")
        accepted = c.lenient(Bool.self, .accepted, false)
    }
}

struct AIConversation: Decodable, Equatable, Identifiable {
    var id: String
    var lang: String?
    var title: String?
    var createdAt: String
    var updatedAt: String
    enum CodingKeys: String, CodingKey { case id, lang, title, createdAt = "created_at", updatedAt = "updated_at" }
    init(id: String, lang: String? = nil, title: String? = nil, createdAt: String = "", updatedAt: String = "") {
        self.id = id; self.lang = lang; self.title = title; self.createdAt = createdAt; self.updatedAt = updatedAt
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        lang = c.lenientOpt(String.self, .lang)
        title = c.lenientOpt(String.self, .title)
        createdAt = c.lenient(String.self, .createdAt, "")
        updatedAt = c.lenient(String.self, .updatedAt, "")
    }
}

struct AIConversationList: Decodable {
    var data: [AIConversation]
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = c.lenient([AIConversation].self, .data, [])
    }
    enum CodingKeys: String, CodingKey { case data }
}

struct AIMessage: Decodable, Equatable {
    var id: String
    var role: String
    var content: String
    var pendingActionId: String?
    var createdAt: String
    enum CodingKeys: String, CodingKey { case id, role, content, pendingActionId = "pending_action_id", createdAt = "created_at" }
    init(id: String = "", role: String = "assistant", content: String = "", pendingActionId: String? = nil, createdAt: String = "") {
        self.id = id; self.role = role; self.content = content; self.pendingActionId = pendingActionId; self.createdAt = createdAt
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        role = c.lenient(String.self, .role, "assistant")
        content = c.lenient(String.self, .content, "")
        pendingActionId = c.lenientOpt(String.self, .pendingActionId)
        createdAt = c.lenient(String.self, .createdAt, "")
    }
}

struct AIConversationDetail: Decodable {
    var id: String
    var messages: [AIMessage]
    enum CodingKeys: String, CodingKey { case id, messages }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        messages = c.lenient([AIMessage].self, .messages, [])
    }
}

/// Server-built pending action. `summary.text` is the confirmation sentence shown verbatim.
struct AIPendingDTO: Decodable, Equatable {
    var id: String
    var function: String
    var status: String
    var expiresAt: String?
    var summary: AIJSON?
    enum CodingKeys: String, CodingKey { case id, function, status, expiresAt = "expires_at", summary }
    init(id: String, function: String = "", status: String = "pending", expiresAt: String? = nil, summary: AIJSON? = nil) {
        self.id = id; self.function = function; self.status = status; self.expiresAt = expiresAt; self.summary = summary
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        function = c.lenient(String.self, .function, "")
        status = c.lenient(String.self, .status, "pending")
        expiresAt = c.lenientOpt(String.self, .expiresAt)
        summary = c.lenientOpt(AIJSON.self, .summary)
    }
}

struct AISendResponse: Decodable {
    var assistantMessage: AIMessage
    var pendingAction: AIPendingDTO?
    var data: AIJSON?
    enum CodingKeys: String, CodingKey { case assistantMessage = "assistant_message", pendingAction = "pending_action", data }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        assistantMessage = c.lenient(AIMessage.self, .assistantMessage, AIMessage())
        pendingAction = c.lenientOpt(AIPendingDTO.self, .pendingAction)
        data = c.lenientOpt(AIJSON.self, .data)
    }
}

struct AIActionResponse: Decodable {
    var pendingStatus: String
    var result: AIJSON?
    var assistantMessage: AIMessage?
    enum CodingKeys: String, CodingKey { case pendingAction = "pending_action", result, assistantMessage = "assistant_message" }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        pendingStatus = c.lenientOpt(AIJSON.self, .pendingAction)?["status"]?.str ?? ""
        result = c.lenientOpt(AIJSON.self, .result)
        assistantMessage = c.lenientOpt(AIMessage.self, .assistantMessage)
    }
}

// MARK: - Memory / preferences

struct AIPrefs: Decodable, Equatable {
    var memoryEnabled: Bool
    var data: [String: AIJSON]
    var allowedKeys: [String]
    enum CodingKeys: String, CodingKey { case memoryEnabled = "memory_enabled", data, allowedKeys = "allowed_keys" }
    init(memoryEnabled: Bool = false, data: [String: AIJSON] = [:], allowedKeys: [String] = []) {
        self.memoryEnabled = memoryEnabled; self.data = data; self.allowedKeys = allowedKeys
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        memoryEnabled = c.lenient(Bool.self, .memoryEnabled, false)
        data = c.lenient([String: AIJSON].self, .data, [:])
        allowedKeys = c.lenient([String].self, .allowedKeys, [])
    }
}

/// Display helpers for the preferences JSON.
enum AIPrefsView {
    static func bool(_ p: AIPrefs, _ key: String) -> Bool? { p.data[key]?.flag }
    static func text(_ p: AIPrefs, _ key: String) -> String? { p.data[key]?.str }
    static func place(_ p: AIPrefs, _ key: String) -> String? { p.data[key]?["address_text"]?.str }
    static func destinations(_ p: AIPrefs) -> [String] {
        (p.data["usual_destinations"]?.arr ?? []).compactMap { $0["label"]?.str }
    }
    /// Quiet hours are read-only (Algiers time); default 22:00-07:00 when the server sent none.
    static func quiet(_ p: AIPrefs) -> (start: String, end: String) {
        let q = p.data["quiet_hours"]
        return (q?["start"]?.str ?? "22:00", q?["end"]?.str ?? "07:00")
    }
    static func placeValue(_ address: String) -> AIJSON { .object(["address_text": .string(address.trimmingCharacters(in: .whitespaces))]) }
    /// Remembered items = everything except the two direct settings and read-only quiet hours.
    static func memoryKeys(_ p: AIPrefs) -> [String] {
        p.data.keys.filter { !["memory_enabled", "proactive_notifications", "quiet_hours"].contains($0) }.sorted()
    }
}

// MARK: - Scheduled rides (passenger)

struct AIPlace: Decodable, Equatable {
    var addressText: String
    var latitude: Double?
    var longitude: Double?
    enum CodingKeys: String, CodingKey { case addressText = "address_text", latitude, longitude }
    init(addressText: String = "") { self.addressText = addressText }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        addressText = c.lenient(String.self, .addressText, "")
        latitude = c.lenientOpt(Double.self, .latitude)
        longitude = c.lenientOpt(Double.self, .longitude)
    }
}

struct AIScheduledRide: Decodable, Equatable, Identifiable {
    var id: String
    var status: String
    var pickup: AIPlace
    var dropoff: AIPlace
    var vehicleType: String
    var paymentMethod: String
    var scheduledAt: String
    var whenLocal: String
    var tz: String?
    var fareEstimateDZD: Double?
    var driver: AIJSON?
    var assignment: String
    var routineId: String?
    var rideId: String?
    enum CodingKeys: String, CodingKey {
        case id, status, pickup, dropoff, tz, assignment, driver
        case vehicleType = "vehicle_type", paymentMethod = "payment_method", scheduledAt = "scheduled_at"
        case whenLocal = "when_local", fareEstimateDZD = "fare_estimate_dzd", routineId = "routine_id", rideId = "ride_id"
    }
    init(id: String, status: String = "scheduled", assignment: String = "none") {
        self.id = id; self.status = status; self.assignment = assignment
        pickup = AIPlace(); dropoff = AIPlace(); vehicleType = "car"; paymentMethod = "cash"; scheduledAt = ""; whenLocal = ""
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        status = c.lenient(String.self, .status, "scheduled")
        pickup = c.lenient(AIPlace.self, .pickup, AIPlace())
        dropoff = c.lenient(AIPlace.self, .dropoff, AIPlace())
        vehicleType = c.lenient(String.self, .vehicleType, "car")
        paymentMethod = c.lenient(String.self, .paymentMethod, "cash")
        scheduledAt = c.lenient(String.self, .scheduledAt, "")
        whenLocal = c.lenient(String.self, .whenLocal, "")
        tz = c.lenientOpt(String.self, .tz)
        fareEstimateDZD = c.lenientOpt(Double.self, .fareEstimateDZD)
        driver = c.lenientOpt(AIJSON.self, .driver)
        assignment = c.lenient(String.self, .assignment, "none")
        routineId = c.lenientOpt(String.self, .routineId)
        rideId = c.lenientOpt(String.self, .rideId)
    }

    /// Driver display fields out of the tolerant `driver` object (name, rating, vehicle).
    var driverBrief: AIDriverBrief? {
        guard let d = driver, let name = d["name"]?.str ?? d["full_name"]?.str else { return nil }
        var vehicle: String?
        if let v = d["vehicle"] {
            if let s = v.str { vehicle = s }
            else if v.obj != nil {
                let parts = [v["make"]?.str, v["model"]?.str, v["color"]?.str, v["plate_number"]?.str ?? v["plate"]?.str].compactMap { $0 }
                vehicle = parts.isEmpty ? nil : parts.joined(separator: " ")
            }
        }
        return AIDriverBrief(name: name, rating: d["rating"]?.number, vehicle: vehicle)
    }
}

struct AIDriverBrief: Equatable { var name: String; var rating: Double?; var vehicle: String? }

struct AIScheduledRideList: Decodable {
    var data: [AIScheduledRide]
    enum CodingKeys: String, CodingKey { case data }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = c.lenient([AIScheduledRide].self, .data, [])
    }
}

/// Booking stage shown strictly from server fields (never inferred client-side).
enum AIRideStage: Equatable { case searching, assigned, active, completed, cancelled, noDriver }

enum AIRideRules {
    static func stage(status: String, assignment: String) -> AIRideStage {
        switch status {
        case "assigned": return .assigned
        case "active", "activating": return .active
        case "completed": return .completed
        case "cancelled": return .cancelled
        case "no_driver": return .noDriver
        default: return assignment == "assigned" ? .assigned : .searching
        }
    }
    static func editable(_ s: AIRideStage) -> Bool { s == .searching || s == .assigned }
    /// "2026-12-08 08:30" (server wire, ride's own tz) -> ("2026-12-08", "08:30") for the change-time form.
    static func splitWhenLocal(_ w: String) -> (date: String, time: String)? {
        let parts = w.trimmingCharacters(in: .whitespaces).split(separator: " ").map(String.init)
        guard parts.count == 2, parts[0].count == 10, parts[1].count >= 4 else { return nil }
        return (parts[0], String(parts[1].prefix(5)))
    }
    static func isDate(_ s: String) -> Bool { matches(s, #"^\d{4}-\d{2}-\d{2}$"#) }
    static func isTime(_ s: String) -> Bool { matches(s, #"^\d{2}:\d{2}$"#) }
    private static func matches(_ s: String, _ pattern: String) -> Bool { s.range(of: pattern, options: .regularExpression) != nil }
}

// MARK: - Routines

struct AIRoutineOccurrence: Decodable, Equatable {
    var date: String
    var status: String
    enum CodingKeys: String, CodingKey { case date = "occurrence_date", status }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        date = c.lenient(String.self, .date, "")
        status = c.lenient(String.self, .status, "")
    }
}

struct AIRoutine: Decodable, Equatable, Identifiable {
    var id: String
    var name: String?
    var status: String
    var frequency: String
    var weekdays: [Int]?
    var dayOfMonth: Int?
    var time: String
    var pickup: AIPlace
    var dropoff: AIPlace
    var vehicleType: String
    var paymentMethod: String
    var startDate: String
    var endDate: String?
    var exceptions: [String]
    var upcoming: [AIRoutineOccurrence]
    enum CodingKeys: String, CodingKey {
        case id, name, status, frequency, weekdays, time, pickup, dropoff, exceptions, upcoming
        case dayOfMonth = "day_of_month", vehicleType = "vehicle_type", paymentMethod = "payment_method"
        case startDate = "start_date", endDate = "end_date"
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        name = c.lenientOpt(String.self, .name)
        status = c.lenient(String.self, .status, "active")
        frequency = c.lenient(String.self, .frequency, "daily")
        weekdays = c.lenientOpt([Int].self, .weekdays)
        dayOfMonth = c.lenientOpt(Int.self, .dayOfMonth)
        time = c.lenient(String.self, .time, "")
        pickup = c.lenient(AIPlace.self, .pickup, AIPlace())
        dropoff = c.lenient(AIPlace.self, .dropoff, AIPlace())
        vehicleType = c.lenient(String.self, .vehicleType, "car")
        paymentMethod = c.lenient(String.self, .paymentMethod, "cash")
        startDate = c.lenient(String.self, .startDate, "")
        endDate = c.lenientOpt(String.self, .endDate)
        exceptions = c.lenient([String].self, .exceptions, [])
        upcoming = c.lenient([AIRoutineOccurrence].self, .upcoming, [])
    }
    var isPaused: Bool { status == "paused" }
    var draft: AIRoutineDraft {
        AIRoutineDraft(name: name ?? "", pickup: pickup.addressText, dropoff: dropoff.addressText, vehicleType: vehicleType,
                       paymentMethod: paymentMethod, frequency: frequency, weekdays: Set(weekdays ?? []), dayOfMonth: dayOfMonth,
                       time: time, startDate: startDate, endDate: endDate)
    }
}

struct AIRoutineList: Decodable {
    var data: [AIRoutine]
    enum CodingKeys: String, CodingKey { case data }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = c.lenient([AIRoutine].self, .data, [])
    }
}

/// Form-built routine. A price is NEVER part of it (server estimate only). Pure JSON builder: unit-tested.
struct AIRoutineDraft: Equatable {
    var name: String = ""
    var pickup: String = ""
    var dropoff: String = ""
    var vehicleType: String = "car"
    var paymentMethod: String = "cash"
    var frequency: String = "weekly"
    var weekdays: Set<Int> = []
    var dayOfMonth: Int?
    var time: String = "08:00"
    var startDate: String = ""
    var endDate: String?

    func body(includeStart: Bool) -> AIJSON {
        var o: [String: AIJSON] = [:]
        if !name.trimmingCharacters(in: .whitespaces).isEmpty { o["name"] = .string(name.trimmingCharacters(in: .whitespaces)) }
        o["pickup"] = AIPrefsView.placeValue(pickup)
        o["dropoff"] = AIPrefsView.placeValue(dropoff)
        o["vehicle_type"] = .string(vehicleType)
        o["payment_method"] = .string(paymentMethod)
        o["frequency"] = .string(frequency)
        if frequency == "weekly" { o["weekdays"] = .array(weekdays.sorted().map { .int($0) }) }
        if frequency == "monthly", let d = dayOfMonth { o["day_of_month"] = .int(d) }
        o["time"] = .string(time)
        if includeStart { o["start_date"] = .string(startDate) }
        if let e = endDate, !e.isEmpty { o["end_date"] = .string(e) }
        return .object(o)
    }

    /// Client-side completeness check; the server validates for real.
    var isValid: Bool {
        pickup.trimmingCharacters(in: .whitespaces).count >= 2
            && dropoff.trimmingCharacters(in: .whitespaces).count >= 2
            && AIRideRules.isTime(time)
            && (startDate.isEmpty || AIRideRules.isDate(startDate))
            && (frequency != "weekly" || !weekdays.isEmpty)
            && (frequency != "monthly" || (dayOfMonth.map { (1...31).contains($0) } ?? false))
            && ((endDate ?? "").isEmpty || startDate.isEmpty || (AIRideRules.isDate(endDate ?? "") && (endDate ?? "") >= startDate))
    }
}

// MARK: - Driver: night dispatch / scheduled programme (AI_CONTRACT_V1 section 7)

struct SchedPlace: Decodable, Equatable {
    var addressText: String
    enum CodingKeys: String, CodingKey { case addressText = "address_text" }
    init(addressText: String = "") { self.addressText = addressText }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        addressText = c.lenient(String.self, .addressText, "")
    }
}

/// One scheduled ride as the DRIVER sees it (no passenger name / phone). Fare = server estimate, never a guarantee.
struct SchedRideView: Decodable, Equatable, Identifiable {
    var id: String
    var pickup: SchedPlace
    var dropoff: SchedPlace
    var vehicleType: String
    var scheduledAt: String
    var whenLocal: String
    var fareEstimateDZD: Double?
    var distanceKm: Double?
    var preferFemaleDriver: Bool
    var status: String
    var ready: Bool
    enum CodingKeys: String, CodingKey {
        case id, pickup, dropoff, status, ready
        case vehicleType = "vehicle_type", scheduledAt = "scheduled_at", whenLocal = "when_local"
        case fareEstimateDZD = "fare_estimate_dzd", distanceKm = "distance_km", preferFemaleDriver = "prefer_female_driver"
    }
    init(id: String, whenLocal: String = "", scheduledAt: String = "") {
        self.id = id; self.whenLocal = whenLocal; self.scheduledAt = scheduledAt
        pickup = SchedPlace(); dropoff = SchedPlace(); vehicleType = "car"; preferFemaleDriver = false; status = ""; ready = false
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        pickup = c.lenient(SchedPlace.self, .pickup, SchedPlace())
        dropoff = c.lenient(SchedPlace.self, .dropoff, SchedPlace())
        vehicleType = c.lenient(String.self, .vehicleType, "car")
        scheduledAt = c.lenient(String.self, .scheduledAt, "")
        whenLocal = c.lenient(String.self, .whenLocal, "")
        fareEstimateDZD = c.lenientOpt(Double.self, .fareEstimateDZD)
        distanceKm = c.lenientOpt(Double.self, .distanceKm)
        preferFemaleDriver = c.lenient(Bool.self, .preferFemaleDriver, false)
        status = c.lenient(String.self, .status, "")
        ready = c.lenient(Bool.self, .ready, false)
    }
    var date: String { String(whenLocal.prefix(10)) }
    var time: String { whenLocal.count >= 16 ? String(whenLocal.dropFirst(11).prefix(5)) : "" }
}

struct SchedProposal: Decodable, Equatable, Identifiable {
    var id: String
    var kind: String
    var status: String
    var expiresAt: String?
    var ride: SchedRideView
    /// Ids of the OTHER proposals of this driver that overlap in time with this one.
    var conflicts: [String]
    enum CodingKeys: String, CodingKey { case id, kind, status, expiresAt = "expires_at", ride = "scheduled_ride", conflicts }
    init(id: String, ride: SchedRideView, kind: String = "night", conflicts: [String] = []) {
        self.id = id; self.ride = ride; self.kind = kind; self.status = "proposed"; self.conflicts = conflicts
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        kind = c.lenient(String.self, .kind, "night")
        status = c.lenient(String.self, .status, "proposed")
        expiresAt = c.lenientOpt(String.self, .expiresAt)
        ride = c.lenient(SchedRideView.self, .ride, SchedRideView(id: ""))
        conflicts = c.lenient([String].self, .conflicts, [])
    }
}

struct SchedProposalsResponse: Decodable {
    var data: [SchedProposal]
    enum CodingKeys: String, CodingKey { case data }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = c.lenient([SchedProposal].self, .data, [])
    }
}

struct SchedRidesResponse: Decodable {
    var data: [SchedRideView]
    enum CodingKeys: String, CodingKey { case data }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        data = c.lenient([SchedRideView].self, .data, [])
    }
}

struct SchedRejected: Decodable, Equatable {
    var proposalId: String
    var scheduledRideId: String
    var reason: String
    enum CodingKeys: String, CodingKey { case proposalId = "proposal_id", scheduledRideId = "scheduled_ride_id", reason }
    init(proposalId: String = "", scheduledRideId: String = "", reason: String = "") {
        self.proposalId = proposalId; self.scheduledRideId = scheduledRideId; self.reason = reason
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        proposalId = c.lenient(String.self, .proposalId, "")
        scheduledRideId = c.lenient(String.self, .scheduledRideId, "")
        reason = c.lenient(String.self, .reason, "")
    }
}

struct SchedAcceptResponse: Decodable {
    var accepted: [SchedRideView]
    var rejected: [SchedRejected]
    var confirmedByBackend: Bool
    enum CodingKeys: String, CodingKey { case accepted, rejected, confirmedByBackend = "confirmed_by_backend" }
    init(accepted: [SchedRideView] = [], rejected: [SchedRejected] = [], confirmedByBackend: Bool = false) {
        self.accepted = accepted; self.rejected = rejected; self.confirmedByBackend = confirmedByBackend
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        accepted = c.lenient([SchedRideView].self, .accepted, [])
        rejected = c.lenient([SchedRejected].self, .rejected, [])
        confirmedByBackend = c.lenient(Bool.self, .confirmedByBackend, false)
    }
}

struct SchedReadyResponse: Decodable {
    var id: String
    var ready: Bool
    enum CodingKeys: String, CodingKey { case id, ready }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        ready = c.lenient(Bool.self, .ready, false)
    }
}

struct SchedCancelResponse: Decodable {
    var id: String
    var status: String
    var replacementProposals: Int
    enum CodingKeys: String, CodingKey { case id, status, replacementProposals = "replacement_proposals" }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = c.lenient(String.self, .id, "")
        status = c.lenient(String.self, .status, "")
        replacementProposals = c.lenient(Int.self, .replacementProposals, 0)
    }
}
