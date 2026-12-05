import Combine
import Foundation
import SwiftData
import UIKit

/// Ties the mesh together (shared by both targets): consent, radio, relay engine, SwiftData outbox/held store,
/// originator state machine, and sync (`POST /mesh/sync`, `GET /mesh/requests/:id`) on reconnect.
///
/// Honesty rules (feasibility doc §6): a BLE hand-off is "relayed", never "booked"; a driver ACK is "driver responded —
/// awaiting your confirmation"; only the BACKEND confirms. Foreground-first: the radio starts when the app is active
/// and the user consented (or has an own pending item / SOS); in background iOS throttles it (shown in the UI).
/// NOT VERIFIED (needs macOS + physical devices).
@MainActor
final class MeshCoordinator: ObservableObject {
    static let shared = MeshCoordinator()

    struct OwnItem: Identifiable, Equatable {
        var envelope: MeshEnvelope
        var snapshot: MeshRequestSnapshot
        var id: String { envelope.messageId }
    }

    struct CarriedRequest: Identifiable, Equatable {
        var envelope: MeshEnvelope
        var ride: MeshRideRequestPayload?
        var delivery: MeshDeliveryRequestPayload?
        var signatureValid: Bool
        var id: String { envelope.messageId }
    }

    struct QueueRow: Identifiable, Equatable {
        var id: String
        var type: MeshMessageType
        var own: Bool
        var synced: Bool
    }

    @Published private(set) var consentEnabled: Bool
    @Published var driverAcceptsMeshRides: Bool {
        didSet {
            UserDefaults.standard.set(driverAcceptsMeshRides, forKey: Self.driverKey)
            updateRadio()
        }
    }
    @Published private(set) var radioState: MeshBluetoothManager.RadioState = .stopped
    @Published private(set) var peers: [MeshBluetoothManager.PeerSighting] = []
    @Published private(set) var ownItems: [OwnItem] = []
    @Published private(set) var carriedRequests: [CarriedRequest] = []
    @Published private(set) var queueRows: [QueueRow] = []
    @Published private(set) var relayedCount: Int = 0
    @Published private(set) var isSyncing = false
    @Published private(set) var lastSyncError: String?
    @Published private(set) var consentError: String?
    @Published private(set) var appInForeground = true

    private let radio = MeshBluetoothManager()
    private var engine: MeshRelayEngine
    private var store: MeshOutboxStore?
    private var cancellables = Set<AnyCancellable>()
    private var ephemeralId = MeshHello.newEphemeralId()
    private var ephemeralSince = Date()
    private var housekeepingTimer: Timer?
    private var dismissedIds: Set<String> = []

    private static let consentKey = "bubu.mesh.relayConsent"
    private static let driverKey = "bubu.mesh.driverAcceptsRides"
    private static let relayedKey = "bubu.mesh.relayedCount"
    static let ephemeralRotation: TimeInterval = 15 * 60

    private init() {
        consentEnabled = UserDefaults.standard.bool(forKey: Self.consentKey)
        driverAcceptsMeshRides = UserDefaults.standard.bool(forKey: Self.driverKey)
        relayedCount = UserDefaults.standard.integer(forKey: Self.relayedKey)
        engine = MeshRelayEngine(ownDeviceId: DeviceKeyStore.deviceId)
        radio.link = self
        radio.onChange = { [weak self] in
            guard let self else { return }
            self.radioState = self.radio.radioState
            self.peers = self.radio.peers.values.sorted { $0.rssi > $1.rssi }
        }
        NetworkMonitor.shared.$isOnline
            .removeDuplicates()
            .sink { [weak self] online in
                guard online, let self else { return }
                Task { await self.syncNow() }
            }
            .store(in: &cancellables)
        NotificationCenter.default.publisher(for: UIApplication.didBecomeActiveNotification)
            .sink { [weak self] _ in self?.appInForeground = true; self?.updateRadio() }
            .store(in: &cancellables)
        NotificationCenter.default.publisher(for: UIApplication.didEnterBackgroundNotification)
            .sink { [weak self] _ in self?.appInForeground = false; self?.updateRadio() }
            .store(in: &cancellables)
    }

    var isDriverApp: Bool { AppFlavor.current == .driver }
    var hasOwnLive: Bool { ownItems.contains { !$0.snapshot.state.isTerminal } }
    var pendingSyncCount: Int { queueRows.filter { !$0.synced }.count }

    // MARK: Binding / consent

    func bind(context: ModelContext) {
        guard store == nil else { return }
        store = MeshOutboxStore(context: context)
        let now = MeshClock.ms()
        for item in store?.all() ?? [] {
            if let e = item.envelope { engine.remember(e, nowMs: now) }
        }
        reload()
        housekeepingTimer?.invalidate()
        housekeepingTimer = Timer.scheduledTimer(withTimeInterval: 10, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.housekeeping() }
        }
        updateRadio()
        Task { await syncNow() }
    }

    /// Consent toggle (default OFF). Persisted locally at once; pushed to the server (`PATCH /users/me`) when online.
    func setConsent(_ enabled: Bool) async {
        consentEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: Self.consentKey)
        updateRadio()
        guard NetworkMonitor.shared.isOnline, APIClient.shared.authToken != nil else { return }
        do {
            try await APIClient.shared.setMeshRelayConsent(enabled)
            consentError = nil
        } catch {
            consentError = error.localizedDescription
        }
    }

    /// Foreground-first. Runs when consented (relay for others), when this device has its own live item / SOS, or when
    /// a driver chose to accept mesh rides.
    func updateRadio() {
        let shouldRun = consentEnabled || hasOwnLive || (isDriverApp && driverAcceptsMeshRides)
        if shouldRun { radio.start() } else { radio.stop() }
    }

    func rescan() { radio.rescan() }

    // MARK: Originator actions

    /// m01: passenger broadcasts a ride request. Fare = what the passenger proposes (no invented price).
    @discardableResult
    func createRideRequest(_ payload: MeshRideRequestPayload) -> OwnItem? {
        createOwn(type: .rideRequest, requestId: "req_" + UUID().uuidString.prefix(12).lowercased(),
                  payload: MeshPayloadCodec.encode(payload))
    }

    /// SOS fallback (consent required by SOSViewModel). Returns false when no key / no store.
    func broadcastSOS(_ payload: MeshSOSPayload) -> Bool {
        createOwn(type: .sosAlert, requestId: "sos_" + payload.clientEventId.prefix(20),
                  payload: MeshPayloadCodec.encode(payload), ttlSeconds: 30 * 60) != nil
    }

    /// m04: passenger confirms the driver's response → BOOKING_CONFIRM (still WAITING_FOR_SYNC until the backend).
    func confirmBooking(_ item: OwnItem) {
        guard item.snapshot.state == .driverAckReceived, let ackId = item.snapshot.ackMessageId,
              let fare = item.snapshot.ackFareDzd else { return }
        let payload = MeshBookingConfirmPayload(requestMessageId: item.envelope.messageId, ackMessageId: ackId, fareDzd: fare)
        _ = createOwn(type: .bookingConfirm, requestId: item.envelope.requestId, payload: MeshPayloadCodec.encode(payload))
        apply(item.envelope.messageId, .passengerConfirmed)
        Task { await syncNow() }
    }

    func cancel(_ item: OwnItem) {
        let payload = MeshCancelPayload(requestMessageId: item.envelope.messageId)
        _ = createOwn(type: .cancel, requestId: item.envelope.requestId, payload: MeshPayloadCodec.encode(payload))
        apply(item.envelope.messageId, .cancelled)
    }

    /// m05 (driver app): accept a carried request at the passenger's fare → DRIVER_ACK. The ride starts only after
    /// the passenger confirms AND the backend accepts.
    func acceptAsDriver(_ request: CarriedRequest) -> Bool {
        guard isDriverApp, let fare = request.ride?.proposedFareDzd ?? request.delivery?.proposedFareDzd else { return false }
        let payload = MeshDriverAckPayload(requestMessageId: request.envelope.messageId, fareDzd: fare,
                                           vehicle: request.ride?.vehicle ?? "car", driverEphemeralId: ephemeralId)
        return createOwn(type: .driverAck, requestId: request.envelope.requestId, payload: MeshPayloadCodec.encode(payload)) != nil
    }

    /// Driver declines locally (no message is sent: silence = no ACK). The envelope is still carried if relaying.
    func dismissCarried(_ request: CarriedRequest) {
        dismissedIds.insert(request.id)
        carriedRequests.removeAll { $0.id == request.id }
    }

    @discardableResult
    private func createOwn(type: MeshMessageType, requestId: String, payload: Data, ttlSeconds: Int64 = 600) -> OwnItem? {
        guard let store else { return nil }
        let unsigned = MeshEnvelope.make(type: type, requestId: requestId, originDeviceId: DeviceKeyStore.deviceId,
                                         payload: payload, nowMs: MeshClock.ms(), ttlSeconds: ttlSeconds)
        guard let envelope = MeshCrypto.sign(unsigned) else { return nil }
        var snapshot = MeshRequestSnapshot(messageId: envelope.messageId, requestId: requestId, messageType: type,
                                           expiresAt: envelope.expiresAtUtc)
        snapshot = MeshStateMachine.reduce(snapshot, .queued, nowMs: MeshClock.ms())
        engine.remember(envelope, nowMs: MeshClock.ms())
        store.insert(StoredMeshEnvelope(envelope: envelope, isOwn: true, receivedFromPeer: nil, forMe: false,
                                        snapshot: snapshot))
        reload()
        updateRadio()
        if NetworkMonitor.shared.isOnline { Task { await syncNow() } }
        return ownItems.first { $0.id == envelope.messageId }
    }

    private func apply(_ messageId: String, _ event: MeshEvent) {
        guard let store, let item = store.get(messageId), var snap = item.snapshot else { return }
        snap = MeshStateMachine.reduce(snap, event, nowMs: MeshClock.ms())
        item.snapshot = snap
        store.save()
        reload()
    }

    // MARK: Sync

    func syncNow() async {
        guard let store, !isSyncing, NetworkMonitor.shared.isOnline, APIClient.shared.authToken != nil else { return }
        let now = MeshClock.ms()
        let pending = store.all().filter { $0.syncStateRaw == "pending" && $0.expiresAt > now - 24 * 3600_000 }
        isSyncing = true
        defer { isSyncing = false; reload() }
        // The server verifies with the key from POST /devices/keys: make sure ours is registered first.
        _ = await DeliveryConfirmationService.shared.ensureDeviceKeyRegistered()
        let envelopes = pending.compactMap(\.envelope)
        if !envelopes.isEmpty {
            do {
                let results = try await APIClient.shared.syncMeshEnvelopes(envelopes)
                for r in results {
                    guard let item = store.get(r.messageId) else { continue }
                    item.syncStateRaw = ["bad_signature", "invalid"].contains(r.result) ? "rejected" : "synced"
                    if item.isOwn, var snap = item.snapshot,
                       let event = MeshStateMachine.event(forSyncResult: r.result, resourceId: r.resourceId),
                       snap.messageType.isRequest || snap.messageType == .sosAlert {
                        // A request the backend accepted becomes a normal pending request online (server-authoritative).
                        snap = MeshStateMachine.reduce(snap, event, nowMs: now)
                        item.snapshot = snap
                    }
                }
                store.save()
                lastSyncError = nil
            } catch {
                lastSyncError = error.localizedDescription
            }
        }
        // Originator: a relay may have synced our request first.
        for item in store.all() where item.isOwn {
            guard var snap = item.snapshot, !snap.state.isTerminal, snap.messageType.isRequest,
                  let server = try? await APIClient.shared.meshRequest(requestId: snap.requestId) else { continue }
            if server.resourceId != nil || server.syncState == "confirmed_online" || server.syncState == "pending_sync" {
                snap = MeshStateMachine.reduce(snap, .backendAccepted(server.resourceId), nowMs: now)
                item.snapshot = snap
            }
        }
        store.save()
    }

    // MARK: Housekeeping / reload

    private func housekeeping() {
        guard let store else { return }
        let now = MeshClock.ms()
        if Date().timeIntervalSince(ephemeralSince) > Self.ephemeralRotation {
            ephemeralId = MeshHello.newEphemeralId()
            ephemeralSince = Date()
        }
        for item in store.all() {
            if item.isOwn, var snap = item.snapshot, !snap.state.isTerminal, now >= snap.expiresAt {
                snap = MeshStateMachine.reduce(snap, .expired, nowMs: now)
                item.snapshot = snap
            }
            // Drop carried envelopes once expired and synced, or a day after expiry.
            if !item.isOwn, now >= item.expiresAt, item.syncStateRaw != "pending" || now - item.expiresAt > 24 * 3600_000 {
                store.delete(item)
            }
        }
        store.save()
        engine.purge(nowMs: now, liveIds: Set(store.all().map(\.messageId)))
        reload()
        updateRadio()
    }

    private func reload() {
        guard let store else { return }
        let all = store.all()
        let tracked: Set<String> = [MeshMessageType.rideRequest.rawValue, MeshMessageType.deliveryRequest.rawValue,
                                    MeshMessageType.sosAlert.rawValue]
        ownItems = all.filter { $0.isOwn && tracked.contains($0.messageTypeRaw) }
            .compactMap { item in
                guard let e = item.envelope, let s = item.snapshot else { return nil }
                return OwnItem(envelope: e, snapshot: s)
            }
            .sorted { $0.envelope.createdAtUtc > $1.envelope.createdAtUtc }
        carriedRequests = all.filter { !$0.isOwn && $0.forMe && ($0.messageTypeRaw == MeshMessageType.rideRequest.rawValue
                                                              || $0.messageTypeRaw == MeshMessageType.deliveryRequest.rawValue) }
            .compactMap { item in
                guard let e = item.envelope, !e.isExpired(nowMs: MeshClock.ms()) else { return nil }
                return CarriedRequest(envelope: e,
                                      ride: MeshPayloadCodec.decode(MeshRideRequestPayload.self, from: e),
                                      delivery: MeshPayloadCodec.decode(MeshDeliveryRequestPayload.self, from: e),
                                      signatureValid: MeshCrypto.verify(e))
            }
            .filter { !dismissedIds.contains($0.id) }
        queueRows = all.map { QueueRow(id: $0.messageId, type: MeshMessageType(rawValue: $0.messageTypeRaw) ?? .cancel,
                                       own: $0.isOwn, synced: $0.syncStateRaw != "pending") }
    }
}

// MARK: - Radio link

extension MeshCoordinator: MeshLinkProvider {
    func hasSomethingToExchange() -> Bool {
        if hasOwnLive { return true }
        if isDriverApp && driverAcceptsMeshRides { return true }   // drivers listen for requests
        // A consenting relay exchanges with every peer: it may carry (or pull) envelopes for others.
        return consentEnabled
    }

    func helloFrame() -> Data {
        let hello = MeshHello(eph: ephemeralId, deviceTag: hasOwnLive ? MeshSHA256.deviceTag(DeviceKeyStore.deviceId) : nil,
                              driver: isDriverApp && driverAcceptsMeshRides, relay: consentEnabled)
        return MeshFrame.encode(type: MeshFrame.hello, body: (try? JSONEncoder().encode(hello)) ?? Data("{}".utf8))
    }

    func outgoing(for peer: MeshPeer) -> [MeshEnvelope] {
        guard let store else { return [] }
        let now = MeshClock.ms()
        var candidates: [MeshHeldEnvelope] = []
        for item in store.all() where item.expiresAt > now {
            guard let e = item.envelope else { continue }
            if item.isOwn {
                if let s = item.snapshot, s.state.isTerminal, e.messageType != .cancel { continue }
                candidates.append(MeshHeldEnvelope(envelope: e, receivedFromPeer: nil))
            } else if consentEnabled, item.syncStateRaw != "rejected" {
                candidates.append(MeshHeldEnvelope(envelope: e, receivedFromPeer: item.receivedFromPeer))
            }
        }
        return engine.outgoing(for: peer, candidates: candidates, nowMs: now)
    }

    func didSend(_ envelope: MeshEnvelope, to peer: MeshPeer) {
        if envelope.originDeviceId == DeviceKeyStore.deviceId {
            apply(envelope.messageId, .handedToPeer(peer.ephemeralId))
        } else {
            relayedCount += 1
            UserDefaults.standard.set(relayedCount, forKey: Self.relayedKey)
        }
    }

    func didReceive(_ envelope: MeshEnvelope, fromPeer: String) {
        guard let store else { return }
        let ownRequestIds = Set(ownItems.map { $0.envelope.requestId })
        let driverMode = isDriverApp && driverAcceptsMeshRides
        let result = engine.ingest(envelope, fromPeer: fromPeer, nowMs: MeshClock.ms(), relayForOthers: consentEnabled,
                                   verify: MeshCrypto.verify) { e in
            switch e.messageType {
            case .rideRequest, .deliveryRequest: return driverMode
            case .driverAck: return ownRequestIds.contains(e.requestId)
            case .bookingConfirm, .cancel: return driverMode
            case .sosAlert: return false
            }
        }
        guard case .accepted(_, let forMe) = result else { return }
        if store.get(envelope.messageId) == nil {
            store.insert(StoredMeshEnvelope(envelope: envelope, isOwn: false, receivedFromPeer: fromPeer, forMe: forMe,
                                            snapshot: nil))
        }
        if envelope.messageType == .driverAck, forMe {
            // Signature already verified by the engine; attach to the matching own request.
            for item in ownItems where item.envelope.requestId == envelope.requestId && item.envelope.messageType.isRequest {
                apply(item.envelope.messageId, .driverAckVerified(envelope))
            }
            BubuHaptics.success()
        }
        reload()
    }
}
