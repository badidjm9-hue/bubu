import Combine
import CoreLocation
import Foundation

/// One-shot GPS fix for SOS (best accuracy, short timeout). Returns the freshest fix it got, or nil.
@MainActor
final class OneShotLocation: NSObject, CLLocationManagerDelegate {
    private let manager = CLLocationManager()
    private var continuation: CheckedContinuation<CLLocation?, Never>?
    private var best: CLLocation?

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = kCLLocationAccuracyBest
    }

    func fix(timeout: TimeInterval = 6) async -> CLLocation? {
        let status = manager.authorizationStatus
        if status == .notDetermined { manager.requestWhenInUseAuthorization() }
        guard status != .denied && status != .restricted else { return manager.location }
        return await withCheckedContinuation { cont in
            continuation = cont
            manager.startUpdatingLocation()
            Task { @MainActor in
                try? await Task.sleep(nanoseconds: UInt64(timeout * 1_000_000_000))
                self.finish()
            }
        }
    }

    private func finish() {
        manager.stopUpdatingLocation()
        let result = best ?? manager.location
        continuation?.resume(returning: result)
        continuation = nil
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        Task { @MainActor in
            guard let last = locations.last else { return }
            if self.best == nil || last.horizontalAccuracy < (self.best?.horizontalAccuracy ?? .greatestFiniteMagnitude) {
                self.best = last
            }
            if last.horizontalAccuracy > 0 && last.horizontalAccuracy <= 20 { self.finish() }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {}
}

/// SOS (m07) + emergency contacts (m08), contract §2. Shared by both targets.
/// Honest per-channel status: server (`POST /sos`, idempotent on client_event_id), SMS fallback (Messages composer —
/// the user MUST tap Send; iOS never sends silently), BLE mesh fallback (SOS_ALERT envelope, only with consent).
/// `not_configured` from the server is never shown as "sent". NOT VERIFIED (needs macOS + backend).
@MainActor
final class SOSViewModel: ObservableObject {
    @Published var contacts: [EmergencyContact] = []
    @Published var contactsError: String?
    @Published var isLoadingContacts = false

    @Published private(set) var clientEventId: String?
    @Published private(set) var capturedAt: String?
    @Published private(set) var fix: CLLocation?
    @Published private(set) var incident: SOSIncident?
    @Published var local = SOSLocalChannels()
    @Published private(set) var isSending = false
    @Published var showComposer = false

    var rideId: String?
    var tripId: String?

    private let locator = OneShotLocation()
    private var cancellables = Set<AnyCancellable>()
    private static let contactsCacheKey = "bubu.sos.contacts.cache"
    private static let pendingKey = "bubu.sos.pending"

    init(rideId: String? = nil, tripId: String? = nil) {
        self.rideId = rideId
        self.tripId = tripId
        contacts = Self.cachedContacts()
        NetworkMonitor.shared.$isOnline
            .removeDuplicates()
            .sink { [weak self] online in
                guard online, let self else { return }
                Task { await self.replayPending() }
            }
            .store(in: &cancellables)
    }

    // MARK: Contacts

    func loadContacts() async {
        guard NetworkMonitor.shared.isOnline else { return }
        isLoadingContacts = true
        defer { isLoadingContacts = false }
        do {
            contacts = try await APIClient.shared.emergencyContacts()
            Self.cache(contacts)
            contactsError = nil
        } catch {
            contactsError = error.localizedDescription
        }
    }

    func addContact(name: String, phone: String, relation: String?) async -> Bool {
        guard contacts.count < EmergencyContact.maxCount else {
            contactsError = L("sos.contacts.max")
            return false
        }
        guard NetworkMonitor.shared.isOnline else {
            contactsError = L("error.offline")
            return false
        }
        let normalized = AuthService.normalizedPhone(phone) ?? SOSMessageBuilder.normalizedRecipient(phone)
        do {
            let created = try await APIClient.shared.addEmergencyContact(
                NewEmergencyContact(name: name, phone: normalized, relation: relation?.isEmpty == true ? nil : relation))
            contacts.append(created)
            Self.cache(contacts)
            contactsError = nil
            return true
        } catch {
            contactsError = error.localizedDescription
            return false
        }
    }

    func deleteContact(_ contact: EmergencyContact) async {
        guard NetworkMonitor.shared.isOnline else { contactsError = L("error.offline"); return }
        do {
            try await APIClient.shared.deleteEmergencyContact(id: contact.id)
            contacts.removeAll { $0.id == contact.id }
            Self.cache(contacts)
        } catch {
            contactsError = error.localizedDescription
        }
    }

    // MARK: SOS

    var smsRecipients: [String] { contacts.map { SOSMessageBuilder.normalizedRecipient($0.phone) } }

    var smsBody: String {
        SOSMessageBuilder.smsBody(latitude: fix?.coordinate.latitude, longitude: fix?.coordinate.longitude,
                                  accuracyM: fix.map { $0.horizontalAccuracy }, capturedAt: capturedAt ?? "",
                                  tripId: tripId ?? rideId, template: L("sos.sms_template"))
    }

    /// Triggers SOS. Every channel is attempted independently; the UI shows each one's real state.
    func send() async {
        guard !isSending else { return }
        isSending = true
        defer { isSending = false }
        let eventId = clientEventId ?? UUID().uuidString.lowercased()
        clientEventId = eventId
        fix = await locator.fix()
        capturedAt = DeliveryConfirmationEvent.timestamp(fix?.timestamp ?? Date())
        let body = makeBody(source: .online)

        if NetworkMonitor.shared.isOnline {
            local.server = .sending
            do {
                incident = try await APIClient.shared.sendSOS(body)
                local.server = .accepted
            } catch {
                local.server = .failed(error.localizedDescription)
                storePending(body)
            }
        } else {
            local.server = .storedOffline
            storePending(body)
        }

        // Mesh fallback: only with the user's relay consent; it is a best-effort broadcast, not a delivery.
        if MeshCoordinator.shared.consentEnabled {
            let payload = MeshSOSPayload(latitude: MeshPayloadCodec.round4(fix?.coordinate.latitude),
                                         longitude: MeshPayloadCodec.round4(fix?.coordinate.longitude),
                                         accuracyM: fix.map { Int($0.horizontalAccuracy.rounded()) },
                                         capturedAt: MeshClock.ms(fix?.timestamp ?? Date()),
                                         rideId: rideId, clientEventId: eventId)
            local.mesh = MeshCoordinator.shared.broadcastSOS(payload) ? .queued : .off
        }

        // SMS fallback when the server did not take it (offline / failed) or SMS is not configured server-side.
        let serverSMSWorks = incident?.channels.contains { $0.channel == .smsContacts && $0.status == .sent } ?? false
        if !serverSMSWorks { prepareSMS() }
    }

    func prepareSMS() {
        guard !contacts.isEmpty else { local.sms = .noContacts; return }
        guard MessageComposer.canSendText else { local.sms = .unavailable; return }
        local.sms = .composerOpen
        showComposer = true
    }

    func composerFinished(_ result: MessageComposer.Outcome) {
        switch result {
        case .sent: local.sms = .userSent
        case .cancelled: local.sms = .userCancelled
        case .failed: local.sms = .failed
        }
        if local.sms == .userSent, var pending = Self.pendingBodies().first(where: { $0.clientEventId == clientEventId }) {
            pending.source = .smsFallback
            Self.replacePending(pending)
        }
    }

    func refreshIncident() async {
        guard let id = incident?.id, NetworkMonitor.shared.isOnline else { return }
        if let fresh = try? await APIClient.shared.sosIncident(id: id) { incident = fresh }
    }

    func cancel() async {
        guard let id = incident?.id else {
            if let eventId = clientEventId { Self.removePending(eventId) }
            reset()
            return
        }
        if let updated = try? await APIClient.shared.cancelSOS(id: id) { incident = updated }
    }

    func reset() {
        clientEventId = nil
        incident = nil
        local = SOSLocalChannels()
        fix = nil
        capturedAt = nil
    }

    // MARK: Offline replay (idempotent on client_event_id)

    private func makeBody(source: SOSSource) -> SOSRequestBody {
        SOSRequestBody(latitude: fix?.coordinate.latitude, longitude: fix?.coordinate.longitude,
                       accuracyM: fix.map { $0.horizontalAccuracy }, capturedAt: capturedAt ?? "",
                       rideId: rideId, tripId: tripId, source: source, clientEventId: clientEventId ?? "")
    }

    func replayPending() async {
        for body in Self.pendingBodies() {
            guard NetworkMonitor.shared.isOnline else { return }
            if let created = try? await APIClient.shared.sendSOS(body) {
                Self.removePending(body.clientEventId)
                if body.clientEventId == clientEventId {
                    incident = created
                    local.server = .accepted
                }
            }
        }
    }

    private func storePending(_ body: SOSRequestBody) { Self.replacePending(body) }

    private static func pendingBodies() -> [SOSRequestBody] {
        guard let data = UserDefaults.standard.data(forKey: pendingKey),
              let list = try? JSONDecoder().decode([SOSRequestBody].self, from: data) else { return [] }
        return list
    }

    private static func replacePending(_ body: SOSRequestBody) {
        var list = pendingBodies().filter { $0.clientEventId != body.clientEventId }
        list.append(body)
        UserDefaults.standard.set(try? JSONEncoder().encode(list), forKey: pendingKey)
    }

    private static func removePending(_ eventId: String) {
        let list = pendingBodies().filter { $0.clientEventId != eventId }
        UserDefaults.standard.set(try? JSONEncoder().encode(list), forKey: pendingKey)
    }

    private static func cachedContacts() -> [EmergencyContact] {
        guard let data = UserDefaults.standard.data(forKey: contactsCacheKey),
              let list = try? JSONDecoder().decode([EmergencyContact].self, from: data) else { return [] }
        return list
    }

    private static func cache(_ contacts: [EmergencyContact]) {
        UserDefaults.standard.set(try? JSONEncoder().encode(contacts), forKey: contactsCacheKey)
    }
}
