import CoreBluetooth
import Foundation

/// BUBU mesh radio — application-level BLE GATT relay (NOT Bluetooth SIG Mesh), wire-compatible with Android
/// (android/.../mesh/ble/MeshBle.kt + MeshGatt.kt): same service / characteristic UUIDs, same chunk format, same
/// HELLO → ENVELOPE* → DONE exchange.
///
/// Roles (both run while the mesh is enabled):
/// - Peripheral (`CBPeripheralManager`): advertises the BUBU service UUID (no local name — privacy) and exposes
///   INBOX (write, central → us) and OUTBOX (notify, us → central).
/// - Central (`CBCentralManager`): scans for the service UUID, connects to one peer at a time, subscribes OUTBOX,
///   writes HELLO, reads the peer HELLO, writes our envelopes, collects theirs until DONE or 3 s idle, disconnects.
///
/// iOS LIMITS (honest, also shown in the UI — see design/status/ios_v2.md "OS-restriction analysis"):
/// - Reliable relay = app in the FOREGROUND. With the `bluetooth-central` / `bluetooth-peripheral` background modes
///   iOS keeps the radio alive but coalesces scans, ignores `CBCentralManagerScanOptionAllowDuplicatesKey`, drops the
///   advertised local name and moves service UUIDs to the "overflow area" (only iOS devices scanning for that exact
///   UUID see it; Android scanners generally do not).
/// - iOS cannot put service data in an advertisement, so Android's scan filter (which reads 4 bytes of service data)
///   may ignore iOS peripherals — iOS-central → Android-peripheral works; Android-central → iOS needs an Android-side
///   fallback (tracked for the Android lead).
/// - State preservation/restoration relaunches the app for BLE events only if the system (not the user) terminated
///   it. A force-quit app gets no BLE events until the user opens it again.
/// NOT VERIFIED: needs physical devices (Simulator has no Bluetooth). See the physical test plan in ios_v2.md.
@MainActor
final class MeshBluetoothManager: NSObject {
    static let serviceUUID = CBUUID(string: "830a8f4e-d1e6-4a7c-9514-7f9828a802e0")
    static let inboxUUID = CBUUID(string: "24fee56f-e313-4bd1-803c-76dd86227bdf")
    static let outboxUUID = CBUUID(string: "81e3ff09-7dd0-4703-a8a9-a44c69039259")

    enum RadioState: Equatable {
        case stopped, starting, running, poweredOff, unauthorized, unsupported, resetting
    }

    struct PeerSighting: Equatable, Identifiable {
        let id: UUID              // CoreBluetooth peripheral identifier (rotates; never shown)
        var ephemeralId: String?  // from Android service data / HELLO
        var rssi: Int
        var lastSeen: Date
        var driver: Bool
        var relay: Bool
        var platform: String

        var label: String { (driver ? "drv_" : "eph_") + (ephemeralId ?? String(id.uuidString.prefix(6)).lowercased()) }
        var signalKey: String { rssi >= -65 ? "mesh.signal.strong" : (rssi >= -80 ? "mesh.signal.fair" : "mesh.signal.weak") }
    }

    /// Supplies frames from / delivers frames to the coordinator (main actor).
    weak var link: MeshLinkProvider?

    private(set) var radioState: RadioState = .stopped { didSet { onChange?() } }
    private(set) var peers: [UUID: PeerSighting] = [:] { didSet { onChange?() } }
    var onChange: (() -> Void)?

    private var central: CBCentralManager?
    private var peripheralManager: CBPeripheralManager?
    private var outbox: CBMutableCharacteristic?
    private var wantRunning = false

    // Peripheral role state
    private var serverReassembler = MeshReassembler()
    private var notifyQueue: [(central: CBCentral, chunk: Data, after: (() -> Void)?)] = []
    private var peerOfCentral: [UUID: MeshPeer] = [:]

    // Central role state
    private var active: CBPeripheral?
    private var activeInbox: CBCharacteristic?
    private var activeOutbox: CBCharacteristic?
    private var clientReassembler = MeshReassembler()
    private var pendingWrites: [Data] = []
    private var writeCompletions: [() -> Void] = []
    private var exchangeStartedAt: Date?
    private var lastRx = Date()
    private var peerHello: MeshPeer?
    private var peerDone = false
    private var sentOurs = false
    private var lastExchange: [UUID: Date] = [:]
    private var transferId: Int32 = Int32.random(in: 1...Int32.max / 2)
    private var tickTimer: Timer?

    static let exchangeTimeout: TimeInterval = 25
    static let peerCooldown: TimeInterval = 30
    static let idleAfterDone: TimeInterval = 3

    private var restoreSuffix: String { AppFlavor.current.rawValue }

    // MARK: Lifecycle

    func start() {
        wantRunning = true
        radioState = .starting
        if central == nil {
            central = CBCentralManager(delegate: self, queue: nil, options: [
                CBCentralManagerOptionShowPowerAlertKey: true,
                CBCentralManagerOptionRestoreIdentifierKey: "dz.bubu.mesh.central." + restoreSuffix,
            ])
        } else if central?.state == .poweredOn {
            startScan()
        }
        if peripheralManager == nil {
            peripheralManager = CBPeripheralManager(delegate: self, queue: nil, options: [
                CBPeripheralManagerOptionRestoreIdentifierKey: "dz.bubu.mesh.peripheral." + restoreSuffix,
            ])
        } else if peripheralManager?.state == .poweredOn {
            publishService()
        }
        tickTimer?.invalidate()
        tickTimer = Timer.scheduledTimer(withTimeInterval: 1, repeats: true) { [weak self] _ in
            MainActor.assumeIsolated { self?.tick() }
        }
    }

    func stop() {
        wantRunning = false
        tickTimer?.invalidate()
        tickTimer = nil
        central?.stopScan()
        if let p = active { central?.cancelPeripheralConnection(p) }
        resetExchange()
        peripheralManager?.stopAdvertising()
        peripheralManager?.removeAllServices()
        outbox = nil
        notifyQueue.removeAll()
        peers.removeAll()
        radioState = .stopped
    }

    /// Re-scan now (m03 refresh button).
    func rescan() {
        guard wantRunning, central?.state == .poweredOn else { return }
        central?.stopScan()
        startScan()
    }

    private func startScan() {
        // Service-UUID filter is REQUIRED for any background scanning on iOS. Duplicates are only honoured in foreground.
        central?.scanForPeripherals(withServices: [Self.serviceUUID],
                                    options: [CBCentralManagerScanOptionAllowDuplicatesKey: true])
        radioState = .running
    }

    private func publishService() {
        guard let pm = peripheralManager, pm.state == .poweredOn, outbox == nil else { return }
        let inbox = CBMutableCharacteristic(type: Self.inboxUUID, properties: [.write],
                                            value: nil, permissions: [.writeable])
        let out = CBMutableCharacteristic(type: Self.outboxUUID, properties: [.notify],
                                          value: nil, permissions: [.readable])
        let service = CBMutableService(type: Self.serviceUUID, primary: true)
        service.characteristics = [inbox, out]
        outbox = out
        pm.add(service)
    }

    private func startAdvertising() {
        // No CBAdvertisementDataLocalNameKey: no device name on air. Service data is not supported by iOS advertising.
        peripheralManager?.startAdvertising([CBAdvertisementDataServiceUUIDsKey: [Self.serviceUUID]])
    }

    private func nextTransferId() -> Int32 {
        transferId = transferId == Int32.max ? 1 : transferId + 1
        return transferId
    }

    private func tick() {
        let now = Date()
        // Forget peers not seen for 60 s.
        let stale = peers.filter { now.timeIntervalSince($0.value.lastSeen) > 60 }.map(\.key)
        if !stale.isEmpty { for k in stale { peers[k] = nil } }
        // Exchange timeout / idle completion.
        if let started = exchangeStartedAt, let p = active {
            let idle = now.timeIntervalSince(lastRx)
            if now.timeIntervalSince(started) > Self.exchangeTimeout || (sentOurs && (peerDone || idle > Self.idleAfterDone)) {
                central?.cancelPeripheralConnection(p)
                resetExchange()
            }
        }
    }

    // MARK: Central exchange

    private func maybeConnect(_ peripheral: CBPeripheral) {
        guard active == nil, let central, central.state == .poweredOn else { return }
        if let last = lastExchange[peripheral.identifier], Date().timeIntervalSince(last) < Self.peerCooldown { return }
        guard link?.hasSomethingToExchange() ?? false else { return }
        active = peripheral
        peripheral.delegate = self
        exchangeStartedAt = Date()
        lastRx = Date()
        lastExchange[peripheral.identifier] = Date()
        central.connect(peripheral, options: nil)
    }

    private func resetExchange() {
        active = nil
        activeInbox = nil
        activeOutbox = nil
        pendingWrites.removeAll()
        writeCompletions.removeAll()
        exchangeStartedAt = nil
        peerHello = nil
        peerDone = false
        sentOurs = false
        clientReassembler = MeshReassembler()
    }

    private func queueWrites(_ frame: Data, peripheral: CBPeripheral, after: (() -> Void)? = nil) {
        let size = peripheral.maximumWriteValueLength(for: .withResponse)
        let chunks = MeshChunker.split(frame, transferId: nextTransferId(), maxChunkBytes: size)
        for (i, c) in chunks.enumerated() {
            pendingWrites.append(c)
            writeCompletions.append(i == chunks.count - 1 ? (after ?? {}) : {})
        }
    }

    private func pumpWrites() {
        guard let p = active, let inbox = activeInbox, let next = pendingWrites.first else { return }
        p.writeValue(next, for: inbox, type: .withResponse)
    }

    private func sendOurEnvelopes(to peripheral: CBPeripheral) {
        guard let link else { return }
        let peer = peerHello ?? MeshPeer(ephemeralId: peers[peripheral.identifier]?.ephemeralId
                                         ?? peripheral.identifier.uuidString.prefix(6).lowercased(), deviceTag: nil)
        for env in link.outgoing(for: peer) {
            guard let json = try? env.jsonData() else { continue }
            queueWrites(MeshFrame.encode(type: MeshFrame.envelope, body: json), peripheral: peripheral) { [weak self] in
                self?.link?.didSend(env, to: peer)
            }
        }
        queueWrites(MeshFrame.encode(type: MeshFrame.done, body: Data("{}".utf8)), peripheral: peripheral) { [weak self] in
            self?.sentOurs = true
        }
        pumpWrites()
    }

    private func handleClientFrame(_ frame: Data, peripheral: CBPeripheral) {
        switch MeshFrame.type(frame) {
        case MeshFrame.hello:
            guard peerHello == nil, let h = try? JSONDecoder().decode(MeshHello.self, from: MeshFrame.body(frame)) else { return }
            peerHello = MeshPeer(ephemeralId: h.eph, deviceTag: h.deviceTag)
            updatePeer(peripheral.identifier, hello: h)
            sendOurEnvelopes(to: peripheral)
        case MeshFrame.envelope:
            let from = peerHello?.ephemeralId ?? peripheral.identifier.uuidString
            if let env = try? MeshEnvelope.decode(MeshFrame.body(frame)) { link?.didReceive(env, fromPeer: from) }
        case MeshFrame.done:
            peerDone = true
        default:
            break
        }
    }

    private func updatePeer(_ id: UUID, hello: MeshHello) {
        var p = peers[id] ?? PeerSighting(id: id, ephemeralId: nil, rssi: -100, lastSeen: Date(), driver: false,
                                          relay: false, platform: hello.platform)
        p.ephemeralId = hello.eph
        p.driver = hello.driver
        p.relay = hello.relay
        p.platform = hello.platform
        p.lastSeen = Date()
        peers[id] = p
    }

    // MARK: Peripheral role

    private func handleServerFrame(_ frame: Data, from central: CBCentral) {
        switch MeshFrame.type(frame) {
        case MeshFrame.hello:
            guard let link, let h = try? JSONDecoder().decode(MeshHello.self, from: MeshFrame.body(frame)) else { return }
            let peer = MeshPeer(ephemeralId: h.eph, deviceTag: h.deviceTag)
            peerOfCentral[central.identifier] = peer
            updatePeer(central.identifier, hello: h)
            let size = central.maximumUpdateValueLength
            enqueueNotify(link.helloFrame(), to: central, size: size, after: nil)
            for env in link.outgoing(for: peer) {
                guard let json = try? env.jsonData() else { continue }
                enqueueNotify(MeshFrame.encode(type: MeshFrame.envelope, body: json), to: central, size: size) { [weak self] in
                    self?.link?.didSend(env, to: peer)
                }
            }
            enqueueNotify(MeshFrame.encode(type: MeshFrame.done, body: Data("{}".utf8)), to: central, size: size, after: nil)
            pumpNotify()
        case MeshFrame.envelope:
            let from = peerOfCentral[central.identifier]?.ephemeralId ?? central.identifier.uuidString
            if let env = try? MeshEnvelope.decode(MeshFrame.body(frame)) { link?.didReceive(env, fromPeer: from) }
        default:
            break
        }
    }

    private func enqueueNotify(_ frame: Data, to central: CBCentral, size: Int, after: (() -> Void)?) {
        let chunks = MeshChunker.split(frame, transferId: nextTransferId(), maxChunkBytes: size)
        for (i, c) in chunks.enumerated() {
            notifyQueue.append((central, c, i == chunks.count - 1 ? after : nil))
        }
    }

    /// Sends queued notifications until the transmit queue is full; resumes in `peripheralManagerIsReady`.
    private func pumpNotify() {
        guard let pm = peripheralManager, let out = outbox else { return }
        while let next = notifyQueue.first {
            guard pm.updateValue(next.chunk, for: out, onSubscribedCentrals: [next.central]) else { return }
            notifyQueue.removeFirst()
            next.after?()
        }
    }
}

/// What the radio needs from the coordinator (main actor).
@MainActor
protocol MeshLinkProvider: AnyObject {
    func hasSomethingToExchange() -> Bool
    func helloFrame() -> Data
    func outgoing(for peer: MeshPeer) -> [MeshEnvelope]
    func didSend(_ envelope: MeshEnvelope, to peer: MeshPeer)
    func didReceive(_ envelope: MeshEnvelope, fromPeer: String)
}

// MARK: - CBCentralManagerDelegate (callbacks arrive on the main queue: queue: nil)

extension MeshBluetoothManager: CBCentralManagerDelegate {
    nonisolated func centralManagerDidUpdateState(_ central: CBCentralManager) {
        MainActor.assumeIsolated {
            switch central.state {
            case .poweredOn: if wantRunning { startScan() }
            case .poweredOff: radioState = .poweredOff
            case .unauthorized: radioState = .unauthorized
            case .unsupported: radioState = .unsupported
            case .resetting: radioState = .resetting
            default: break
            }
        }
    }

    /// State restoration: iOS relaunched the app in the background for a BLE event (only after a SYSTEM termination).
    nonisolated func centralManager(_ central: CBCentralManager, willRestoreState dict: [String: Any]) {
        let restored = dict[CBCentralManagerRestoredStatePeripheralsKey] as? [CBPeripheral] ?? []
        MainActor.assumeIsolated {
            self.central = central
            for p in restored { central.cancelPeripheralConnection(p) }  // start clean; the next scan re-discovers
        }
    }

    nonisolated func centralManager(_ central: CBCentralManager, didDiscover peripheral: CBPeripheral,
                                    advertisementData: [String: Any], rssi RSSI: NSNumber) {
        let serviceData = (advertisementData[CBAdvertisementDataServiceDataKey] as? [CBUUID: Data])?[MeshBluetoothManager.serviceUUID]
        let rssi = RSSI.intValue
        MainActor.assumeIsolated {
            var p = peers[peripheral.identifier] ?? PeerSighting(id: peripheral.identifier, ephemeralId: nil, rssi: rssi,
                                                                 lastSeen: Date(), driver: false, relay: false,
                                                                 platform: serviceData == nil ? "ios" : "android")
            p.rssi = rssi == 127 ? p.rssi : rssi
            p.lastSeen = Date()
            // Android advert service data: [0..2] ephemeral id · [3] flags (relay, driver, hasData, iOS).
            if let d = serviceData, d.count >= 4 {
                let b = [UInt8](d)
                p.ephemeralId = b[0..<3].map { String(format: "%02x", $0) }.joined()
                p.relay = b[3] & 1 != 0
                p.driver = b[3] & 2 != 0
            }
            peers[peripheral.identifier] = p
            maybeConnect(peripheral)
        }
    }

    nonisolated func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        MainActor.assumeIsolated { peripheral.discoverServices([MeshBluetoothManager.serviceUUID]) }
    }

    nonisolated func centralManager(_ central: CBCentralManager, didFailToConnect peripheral: CBPeripheral, error: Error?) {
        MainActor.assumeIsolated { if active?.identifier == peripheral.identifier { resetExchange() } }
    }

    nonisolated func centralManager(_ central: CBCentralManager, didDisconnectPeripheral peripheral: CBPeripheral, error: Error?) {
        MainActor.assumeIsolated { if active?.identifier == peripheral.identifier { resetExchange() } }
    }
}

// MARK: - CBPeripheralDelegate (central side of an exchange)

extension MeshBluetoothManager: CBPeripheralDelegate {
    nonisolated func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        MainActor.assumeIsolated {
            guard error == nil, let s = peripheral.services?.first(where: { $0.uuid == MeshBluetoothManager.serviceUUID }) else {
                central?.cancelPeripheralConnection(peripheral); return
            }
            peripheral.discoverCharacteristics([MeshBluetoothManager.inboxUUID, MeshBluetoothManager.outboxUUID], for: s)
        }
    }

    nonisolated func peripheral(_ peripheral: CBPeripheral, didDiscoverCharacteristicsFor service: CBService, error: Error?) {
        MainActor.assumeIsolated {
            activeInbox = service.characteristics?.first { $0.uuid == MeshBluetoothManager.inboxUUID }
            activeOutbox = service.characteristics?.first { $0.uuid == MeshBluetoothManager.outboxUUID }
            guard error == nil, let out = activeOutbox, activeInbox != nil else {
                central?.cancelPeripheralConnection(peripheral); return
            }
            peripheral.setNotifyValue(true, for: out)
        }
    }

    nonisolated func peripheral(_ peripheral: CBPeripheral, didUpdateNotificationStateFor characteristic: CBCharacteristic,
                                error: Error?) {
        MainActor.assumeIsolated {
            guard error == nil, characteristic.isNotifying, let link else {
                central?.cancelPeripheralConnection(peripheral); return
            }
            queueWrites(link.helloFrame(), peripheral: peripheral)
            pumpWrites()
        }
    }

    nonisolated func peripheral(_ peripheral: CBPeripheral, didWriteValueFor characteristic: CBCharacteristic, error: Error?) {
        MainActor.assumeIsolated {
            guard error == nil else { central?.cancelPeripheralConnection(peripheral); return }
            if !pendingWrites.isEmpty {
                pendingWrites.removeFirst()
                writeCompletions.removeFirst()()
            }
            pumpWrites()
        }
    }

    nonisolated func peripheral(_ peripheral: CBPeripheral, didUpdateValueFor characteristic: CBCharacteristic, error: Error?) {
        let value = characteristic.value
        MainActor.assumeIsolated {
            guard error == nil, let value else { return }
            lastRx = Date()
            if case .complete(let frame) = clientReassembler.accept(sender: peripheral.identifier.uuidString, chunk: value,
                                                                    nowMs: MeshClock.ms()) {
                handleClientFrame(frame, peripheral: peripheral)
            }
        }
    }
}

// MARK: - CBPeripheralManagerDelegate (peripheral role)

extension MeshBluetoothManager: CBPeripheralManagerDelegate {
    nonisolated func peripheralManagerDidUpdateState(_ peripheral: CBPeripheralManager) {
        MainActor.assumeIsolated {
            if peripheral.state == .poweredOn, wantRunning { publishService() }
            if peripheral.state != .poweredOn { outbox = nil }
        }
    }

    nonisolated func peripheralManager(_ peripheral: CBPeripheralManager, willRestoreState dict: [String: Any]) {
        MainActor.assumeIsolated {
            self.peripheralManager = peripheral
            // Restored services keep their CBMutableCharacteristic; re-bind OUTBOX if present.
            let services = dict[CBPeripheralManagerRestoredStateServicesKey] as? [CBMutableService] ?? []
            outbox = services.first { $0.uuid == MeshBluetoothManager.serviceUUID }?
                .characteristics?.first { $0.uuid == MeshBluetoothManager.outboxUUID } as? CBMutableCharacteristic
        }
    }

    nonisolated func peripheralManager(_ peripheral: CBPeripheralManager, didAdd service: CBService, error: Error?) {
        MainActor.assumeIsolated { if error == nil, wantRunning { startAdvertising() } }
    }

    nonisolated func peripheralManager(_ peripheral: CBPeripheralManager, didReceiveWrite requests: [CBATTRequest]) {
        MainActor.assumeIsolated {
            for r in requests {
                guard r.characteristic.uuid == MeshBluetoothManager.inboxUUID, r.offset == 0, let value = r.value else {
                    peripheral.respond(to: r, withResult: .requestNotSupported); continue
                }
                if case .complete(let frame) = serverReassembler.accept(sender: r.central.identifier.uuidString,
                                                                        chunk: value, nowMs: MeshClock.ms()) {
                    handleServerFrame(frame, from: r.central)
                }
            }
            if let first = requests.first { peripheral.respond(to: first, withResult: .success) }
        }
    }

    nonisolated func peripheralManagerIsReady(toUpdateSubscribers peripheral: CBPeripheralManager) {
        MainActor.assumeIsolated { pumpNotify() }
    }

    nonisolated func peripheralManager(_ peripheral: CBPeripheralManager, central: CBCentral,
                                       didUnsubscribeFrom characteristic: CBCharacteristic) {
        MainActor.assumeIsolated {
            notifyQueue.removeAll { $0.central.identifier == central.identifier }
            serverReassembler.clear(sender: central.identifier.uuidString)
            peerOfCentral[central.identifier] = nil
        }
    }
}
