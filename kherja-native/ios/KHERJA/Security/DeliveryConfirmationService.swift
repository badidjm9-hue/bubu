import Combine
import Foundation

/// PIN delivery confirmation for parcel / goods / food (contract §1), shared by both targets.
///
/// Online: the existing `POST …/confirm-delivery {pin}` call (unchanged flows).
/// Offline (or the network drops mid-call): the courier's device builds a `DeliveryConfirmationEvent`, signs
/// `event_id|order_type|order_id|pin|confirmed_at_device` with the device P-256 key (DeviceKeyStore), stores it
/// durably and shows "Confirmed offline — waiting for sync" (PENDING_SYNC). On reconnect it registers the key once
/// (`POST /devices/keys`) and sends `POST /sync/delivery-confirmations`; the server re-validates the PIN and
/// answers per event (verified | rejected_pin | rejected_signature | duplicate | expired | locked).
/// Nothing is shown as delivered until `verified`. NOT VERIFIED (needs macOS + backend).
@MainActor
final class DeliveryConfirmationService: ObservableObject {
    static let shared = DeliveryConfirmationService()

    enum Outcome: Equatable {
        case confirmed
        case pendingSync
        case failed(String)
    }

    @Published private(set) var items: [PendingDeliveryConfirmation] = []
    @Published private(set) var isSyncing = false
    @Published private(set) var lastSyncError: String?

    private let store: PendingConfirmationStore
    private var cancellables = Set<AnyCancellable>()
    private var started = false

    private init() {
        let dir = (FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
                   ?? URL(fileURLWithPath: NSTemporaryDirectory()))
            .appendingPathComponent("BubuOffline", isDirectory: true)
        store = PendingConfirmationStore(url: dir.appendingPathComponent("delivery_confirmations.json"),
                                         writeOptions: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        items = store.items
    }

    func start() {
        guard !started else { return }
        started = true
        NetworkMonitor.shared.$isOnline
            .removeDuplicates()
            .sink { [weak self] online in
                guard online, let self else { return }
                Task { await self.syncPending() }
            }
            .store(in: &cancellables)
    }

    var pendingCount: Int { items.filter { $0.status == .pendingSync }.count }

    func status(orderType: DeliveryOrderType, orderId: UUID) -> DeliveryConfirmationStatus? {
        store.status(orderType: orderType, orderId: orderId.uuidString.lowercased())
    }

    /// Confirms a delivery. `online` performs the existing direct API call.
    func confirm(orderType: DeliveryOrderType, orderId: UUID, pin: String,
                 online: () async throws -> Void) async -> Outcome {
        if NetworkMonitor.shared.isOnline {
            do {
                try await online()
                return .confirmed
            } catch let error as APIError {
                if case .offline = error { return queueOffline(orderType: orderType, orderId: orderId, pin: pin) }
                return .failed(Self.message(for: error))
            } catch let error as URLError where Self.isConnectivity(error) {
                return queueOffline(orderType: orderType, orderId: orderId, pin: pin)
            } catch {
                return .failed(L("parcel.pin.failed"))
            }
        }
        return queueOffline(orderType: orderType, orderId: orderId, pin: pin)
    }

    private func queueOffline(orderType: DeliveryOrderType, orderId: UUID, pin: String) -> Outcome {
        let eventId = UUID().uuidString.lowercased()
        let orderIdString = orderId.uuidString.lowercased()
        let at = DeliveryConfirmationEvent.timestamp(Date())
        let message = DeliveryConfirmationEvent.canonicalMessage(eventId: eventId, orderType: orderType,
                                                                 orderId: orderIdString, pin: pin, confirmedAtDevice: at)
        guard let signature = DeviceKeyStore.signBase64(message) else {
            return .failed(L("pin.offline.no_key"))
        }
        let event = DeliveryConfirmationEvent(eventId: eventId, orderType: orderType, orderId: orderIdString, pin: pin,
                                              confirmedAtDevice: at, deviceId: DeviceKeyStore.deviceId,
                                              signature: signature)
        guard store.add(event) else { return .pendingSync }  // already queued for this order
        items = store.items
        return .pendingSync
    }

    /// Registers the device public key once per (account, key). Idempotent server side (one active key per user+device).
    func ensureDeviceKeyRegistered() async -> Bool {
        guard APIClient.shared.authToken != nil, let spki = DeviceKeyStore.publicKeySPKIBase64 else { return false }
        let marker = "bubu.devicekey.registered." + String(spki.suffix(24))
        if UserDefaults.standard.bool(forKey: marker) { return true }
        do {
            try await APIClient.shared.registerDeviceKey(deviceId: DeviceKeyStore.deviceId, publicKeySPKIBase64: spki)
            UserDefaults.standard.set(true, forKey: marker)
            return true
        } catch {
            lastSyncError = error.localizedDescription
            return false
        }
    }

    func syncPending() async {
        let pending = store.pending.map(\.event)
        guard !pending.isEmpty, !isSyncing, NetworkMonitor.shared.isOnline else { return }
        isSyncing = true
        defer { isSyncing = false; items = store.items }
        guard await ensureDeviceKeyRegistered() else {
            store.markAttempt(error: lastSyncError)
            return
        }
        do {
            let results = try await APIClient.shared.syncDeliveryConfirmations(pending)
            var map: [String: String] = [:]
            for r in results { map[r.eventId] = r.result }
            store.apply(results: map)
            store.prune()
            lastSyncError = nil
        } catch {
            lastSyncError = error.localizedDescription
            store.markAttempt(error: lastSyncError)
        }
    }

    // MARK: Helpers

    private static func isConnectivity(_ error: URLError) -> Bool {
        [.notConnectedToInternet, .networkConnectionLost, .timedOut, .cannotConnectToHost,
         .cannotFindHost, .dataNotAllowed, .internationalRoamingOff].contains(error.code)
    }

    /// Contract §1 status codes → honest messages.
    static func message(for error: APIError) -> String {
        switch error {
        case .api(let code, _, let status, _):
            if code == "PIN_EXPIRED" || status == 410 { return L("pin.error.expired") }
            if status == 401 { return L("pin.error.wrong") }
            if status == 400 { return L("pin.error.format") }
            if status == 409 { return code.contains("LOCK") ? L("pin.error.locked") : L("pin.error.already") }
            return L("parcel.pin.failed")
        case .server(let status):
            if status == 401 { return L("pin.error.wrong") }
            if status == 409 { return L("pin.error.locked") }
            if status == 410 { return L("pin.error.expired") }
            return L("parcel.pin.failed")
        case .unauthorized:
            // The APIClient maps every 401 to .unauthorized after a refresh retry; for confirm-delivery 401 = wrong PIN.
            return L("pin.error.wrong")
        default:
            return L("parcel.pin.failed")
        }
    }

    static func statusLabelKey(_ status: DeliveryConfirmationStatus) -> String {
        switch status {
        case .pendingSync: return "pin.offline.pending"
        case .verified: return "pin.offline.verified"
        case .rejectedPin: return "pin.offline.rejected_pin"
        case .rejectedSignature: return "pin.offline.rejected_signature"
        case .duplicate: return "pin.offline.duplicate"
        case .expired: return "pin.error.expired"
        case .locked: return "pin.error.locked"
        }
    }
}
