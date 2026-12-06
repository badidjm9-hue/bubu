import SwiftUI
import Combine
import UIKit

// M01 Passenger mesh hub · M02 Driver mesh hub · M03 BLE discovery · M04 Multi-hop progress · M05 Offline offer
// (driver response) · M06 Offline trip & sync. design-reference/png/m01–m06 (Aqua tokens). Shared by both targets.
// HONESTY: never "E2E encrypted" (v1 payloads are signed, not encrypted), never "booked" before the backend confirms,
// iOS background limits stated on every hub. NOT VERIFIED (needs macOS + physical devices).

/// Entry for both apps (profile / settings / offline banner).
struct MeshHubView: View {
    var body: some View {
        if AppFlavor.current == .driver { DriverMeshHubView() } else { PassengerMeshHubView() }
    }
}

// MARK: - Shared pieces

/// Honest iOS limitation card (shown on m01, m02, m03).
struct MeshLimitationsCard: View {
    @ObservedObject var mesh = MeshCoordinator.shared

    var body: some View {
        GlassCard {
            HStack(alignment: .top, spacing: 10) {
                BubuIcon("info", size: 20, tint: BubuColor.warning)
                VStack(alignment: .leading, spacing: 4) {
                    Text(L("mesh.limits.title")).bubuText(.label)
                    Text(L("mesh.limits.body")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    if !mesh.appInForeground {
                        StatusBadge(L("mesh.limits.background_now"), status: .warning)
                    }
                }
            }
        }
    }
}

struct MeshRadioBadge: View {
    let state: MeshBluetoothManager.RadioState

    var body: some View {
        switch state {
        case .running: StatusBadge(L("mesh.radio.running"), status: .success).bubuLoop(.radar)
        case .starting: StatusBadge(L("mesh.radio.starting"), status: .info)
        case .stopped: StatusBadge(L("mesh.radio.stopped"), status: .neutral)
        case .poweredOff: StatusBadge(L("mesh.radio.bluetooth_off"), status: .danger)
        case .unauthorized: StatusBadge(L("mesh.radio.unauthorized"), status: .danger)
        case .unsupported: StatusBadge(L("mesh.radio.unsupported"), status: .danger)
        case .resetting: StatusBadge(L("mesh.radio.starting"), status: .warning)
        }
    }
}

private func stateStatus(_ s: MeshRequestState) -> BubuStatus {
    switch s {
    case .confirmedByBackend: return .success
    case .expired, .failed: return .danger
    case .driverAckReceived: return .burgundy
    case .waitingForSync: return .warning
    default: return .info
    }
}

private func ttlText(_ seconds: Int) -> String { String(format: "%02d:%02d", seconds / 60, seconds % 60) }

struct MeshConsentCard: View {
    @ObservedObject var mesh = MeshCoordinator.shared

    var body: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 8) {
                Toggle(isOn: Binding(get: { mesh.consentEnabled },
                                     set: { value in Task { await mesh.setConsent(value) } })) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("mesh.consent.title")).bubuText(.label)
                        Text(L("mesh.consent.body")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                }
                .tint(BubuColor.blue)
                if let error = mesh.consentError {
                    Text(String(format: L("mesh.consent.sync_failed"), error)).bubuText(.caption, color: BubuColor.danger)
                }
            }
        }
    }
}

struct MeshQueueLink: View {
    @ObservedObject var mesh = MeshCoordinator.shared

    var body: some View {
        NavigationLink { MeshTripSyncView() } label: {
            HStack(spacing: 12) {
                GlassIconTile("sync", size: BubuSize.iconTileSm)
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("mesh.queue.title")).bubuText(.label)
                    Text(String(format: L("mesh.queue.pending"), mesh.pendingSyncCount))
                        .bubuText(.bodySm, color: BubuColor.textSecondary)
                }
                Spacer()
                BubuIcon("chevron_right", size: 18, mirror: true)
            }
            .padding(14)
            .frame(maxWidth: .infinity)
            .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
        }
        .buttonStyle(BubuPressStyle())
    }
}

// MARK: - M01 Passenger hub

struct PassengerMeshHubView: View {
    @ObservedObject private var mesh = MeshCoordinator.shared
    @StateObject private var location = LocationService()
    @State private var pickupLabel = ""
    @State private var destination = ""
    @State private var vehicle: VehicleType = .car
    @State private var fare = 0
    @State private var openItem: MeshCoordinator.OwnItem?
    @State private var error: String?

    var body: some View {
        BubuScreen(title: L("mesh.hub.title"), subtitle: L("mesh.hub.subtitle")) {
            statusCard.bubuEnter(0)
            MeshConsentCard().bubuEnter(1)
            requestCard.bubuEnter(2)
            if !mesh.ownItems.isEmpty {
                SectionHeader(L("mesh.my_requests"))
                ForEach(mesh.ownItems) { item in
                    ownRow(item).transition(BubuMotionKit.listItem)
                }
            }
            MeshQueueLink()
            MeshLimitationsCard()
        }
        .bubuListAnimation(value: mesh.ownItems.map(\.snapshot))
        .navigationDestination(item: Binding(get: { openItem.map { $0.id } }, set: { id in
            openItem = id.flatMap { i in mesh.ownItems.first { $0.id == i } }
        })) { id in
            MeshRequestProgressView(messageId: id)
        }
        .overlay(alignment: .topTrailing) { SOSButton(compact: true).padding(.trailing, BubuSpace.screen).padding(.top, 4) }
        .onAppear { location.startUpdating() }
        .onDisappear { location.stopUpdating() }
    }

    private var statusCard: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    StatusBadge(NetworkMonitor.shared.isOnline ? L("mesh.online") : L("mesh.offline_ble"),
                                status: NetworkMonitor.shared.isOnline ? .success : .warning)
                    Spacer()
                    MeshRadioBadge(state: mesh.radioState)
                }
                Text(L("mesh.hub.explainer")).bubuText(.body, color: BubuColor.textSecondary)
                HStack(spacing: 10) {
                    infoTile(icon: "my_location", title: L("mesh.gps_fix"),
                             value: location.lastLocation.map {
                                 String(format: "%.3f, %.3f", $0.coordinate.latitude, $0.coordinate.longitude)
                             } ?? L("mesh.gps_waiting"),
                             detail: location.lastLocation.map { String(format: L("mesh.accuracy_m"), Int($0.horizontalAccuracy.rounded())) })
                    NavigationLink { MeshDiscoveryView() } label: {
                        infoTile(icon: "bluetooth_searching", title: L("mesh.peers"),
                                 value: String(format: L("mesh.peers_nearby"), mesh.peers.count),
                                 detail: L("mesh.inspect_nodes"))
                    }
                    .buttonStyle(BubuPressStyle())
                }
            }
        }
    }

    private func infoTile(icon: String, title: String, value: String, detail: String?) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 6) {
                BubuIcon(icon, size: 18, tint: BubuColor.blue)
                Text(title).bubuText(.labelMd, color: BubuColor.blue)
            }
            Text(value).bubuText(.label).lineLimit(1).minimumScaleFactor(0.7)
            if let detail { Text(detail).bubuText(.caption, color: BubuColor.textSecondary).lineLimit(1) }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous).fill(BubuColor.surfaceLow))
    }

    private var requestCard: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 12) {
                Text(L("mesh.request.title")).bubuText(.heading)
                BubuTextField(L("mesh.request.pickup_hint"), text: $pickupLabel, label: L("mesh.request.pickup"),
                              leadingIcon: "my_location")
                BubuTextField(L("mesh.request.destination_hint"), text: $destination, label: L("mesh.request.destination"),
                              leadingIcon: "location_on")
                BubuSegmentedTabs(tabs: [L("vehicle.car"), L("vehicle.motorcycle")],
                                  selected: Binding(get: { vehicle == .car ? 0 : 1 },
                                                    set: { vehicle = $0 == 0 ? .car : .motorcycle }))
                Text(L("mesh.request.your_fare")).bubuText(.label)
                BubuAmountStepper(value: $fare, step: 50, minValue: 0)
                Text(L("mesh.request.fare_note")).bubuText(.caption, color: BubuColor.textSecondary)
                if let error { Text(error).bubuText(.bodySm, color: BubuColor.danger) }
                BubuAsyncButton(L("mesh.request.broadcast"), enabled: fare > 0 && !destination.trimmingCharacters(in: .whitespaces).isEmpty,
                                leadingIcon: "cell_tower") {
                    let loc = location.lastLocation
                    let payload = MeshRideRequestPayload(
                        vehicle: vehicle.rawValue,
                        pickupLat: MeshPayloadCodec.round4(loc?.coordinate.latitude),
                        pickupLng: MeshPayloadCodec.round4(loc?.coordinate.longitude),
                        pickupAccuracyM: loc.map { Int($0.horizontalAccuracy.rounded()) },
                        pickupLabel: pickupLabel.isEmpty ? nil : pickupLabel,
                        destinationLabel: destination, proposedFareDzd: fare)
                    guard let item = mesh.createRideRequest(payload) else {
                        error = L("mesh.request.failed")
                        return false
                    }
                    error = nil
                    openItem = item
                    return true
                }
                Text(L("mesh.request.not_booked_note")).bubuText(.caption, color: BubuColor.textSecondary)
            }
        }
    }

    private func ownRow(_ item: MeshCoordinator.OwnItem) -> some View {
        GlassCard(onTap: { openItem = item }) {
            HStack {
                VStack(alignment: .leading, spacing: 4) {
                    Text(item.envelope.messageType == .sosAlert ? L("sos.title")
                         : (MeshPayloadCodec.decode(MeshRideRequestPayload.self, from: item.envelope)?.destinationLabel ?? item.envelope.requestId))
                        .bubuText(.label).lineLimit(1)
                    Text(String(item.envelope.messageId.prefix(8))).bubuText(.mono, color: BubuColor.textSecondary)
                }
                Spacer()
                StatusBadge(L(item.snapshot.state.labelKey), status: stateStatus(item.snapshot.state))
            }
        }
    }
}

// MARK: - M02 Driver hub

struct DriverMeshHubView: View {
    @ObservedObject private var mesh = MeshCoordinator.shared
    @State private var open: MeshCoordinator.CarriedRequest?

    var body: some View {
        BubuScreen(title: L("mesh.driver.title"), subtitle: keySubtitle) {
            BubuNavyHeaderStats(peers: mesh.peers.count, relayed: mesh.relayedCount, queue: mesh.pendingSyncCount)
                .bubuEnter(0)
            GlassCard {
                VStack(alignment: .leading, spacing: 10) {
                    Toggle(isOn: $mesh.driverAcceptsMeshRides) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("mesh.driver.accept_title")).bubuText(.label)
                            Text(L("mesh.driver.accept_body")).bubuText(.bodySm, color: BubuColor.textSecondary)
                        }
                    }
                    .tint(BubuColor.blue)
                    Divider()
                    Toggle(isOn: Binding(get: { mesh.consentEnabled }, set: { v in Task { await mesh.setConsent(v) } })) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(L("mesh.consent.title")).bubuText(.label)
                            Text(L("mesh.driver.rate_limit")).bubuText(.bodySm, color: BubuColor.textSecondary)
                        }
                    }
                    .tint(BubuColor.blue)
                }
            }
            .bubuEnter(1)
            SectionHeader(String(format: L("mesh.driver.requests"), mesh.carriedRequests.count),
                          actionTitle: L("mesh.peers")) { }
            if mesh.carriedRequests.isEmpty {
                EmptyState(title: L("mesh.driver.none"),
                           message: mesh.driverAcceptsMeshRides ? L("mesh.driver.none_body") : L("mesh.driver.enable_hint"))
            }
            ForEach(mesh.carriedRequests) { req in
                carriedCard(req).transition(BubuMotionKit.listItem)
            }
            NavigationLink { MeshDiscoveryView() } label: {
                Text(L("mesh.ble_peers")).bubuText(.label, color: BubuColor.blue)
            }
            MeshQueueLink()
            MeshLimitationsCard()
        }
        .bubuListAnimation(value: mesh.carriedRequests.map(\.id))
        .overlay(alignment: .topTrailing) { SOSButton(compact: true).padding(.trailing, BubuSpace.screen).padding(.top, 4) }
        .navigationDestination(item: Binding(get: { open?.id }, set: { id in
            open = id.flatMap { i in mesh.carriedRequests.first { $0.id == i } }
        })) { id in
            if let req = mesh.carriedRequests.first(where: { $0.id == id }) {
                MeshOfferResponseView(request: req)
            } else {
                EmptyState(title: L("mesh.state.expired"))
            }
        }
    }

    private var keySubtitle: String {
        DeviceKeyStore.isHardwareBacked ? L("mesh.key.hardware") : L("mesh.key.software")
    }

    private func carriedCard(_ req: MeshCoordinator.CarriedRequest) -> some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    StatusBadge(String(format: L("mesh.hops_ttl"), req.envelope.hopCount,
                                       ttlText(req.envelope.secondsLeft(nowMs: MeshClock.ms()))), status: .burgundy)
                    Spacer()
                    if let fare = req.ride?.proposedFareDzd ?? req.delivery?.proposedFareDzd {
                        Text(formatDZD(fare)).bubuText(.priceSm, color: BubuColor.blue).bubuPriceTransition(fare)
                    }
                }
                Text("\(req.ride?.pickupLabel ?? req.delivery?.pickupLabel ?? L("mesh.gps_pickup")) → \(req.ride?.destinationLabel ?? req.delivery?.dropoffLabel ?? "")")
                    .bubuText(.label).lineLimit(2)
                Text(detailLine(req)).bubuText(.bodySm, color: BubuColor.textSecondary)
                BubuButton(L("mesh.driver.review")) { open = req }
            }
        }
    }

    private func detailLine(_ req: MeshCoordinator.CarriedRequest) -> String {
        var parts: [String] = []
        if let v = req.ride?.vehicle { parts.append(L("vehicle." + (v == "motorcycle" ? "motorcycle" : "car"))) }
        if let acc = req.ride?.pickupAccuracyM { parts.append(String(format: L("mesh.accuracy_m"), acc)) }
        parts.append(req.signatureValid ? L("mesh.sig.integrity_ok") : L("mesh.sig.invalid"))
        return parts.joined(separator: " • ")
    }
}

/// m02 navy header with three counters (real values only).
struct BubuNavyHeaderStats: View {
    let peers: Int
    let relayed: Int
    let queue: Int

    var body: some View {
        HStack {
            stat(L("mesh.stat.peers"), peers)
            stat(L("mesh.stat.relayed"), relayed)
            stat(L("mesh.stat.queue"), queue)
        }
        .padding(16)
        .background(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
            .fill(LinearGradient(colors: [BubuColor.navyDeep, BubuColor.blue], startPoint: .topLeading, endPoint: .bottomTrailing)))
    }

    private func stat(_ title: String, _ value: Int) -> some View {
        VStack(spacing: 4) {
            Text(title).bubuText(.bodySm, color: Color.white.opacity(0.8))
            Text("\(value)").bubuText(.display, color: .white).bubuPriceTransition(value)
        }
        .frame(maxWidth: .infinity)
    }
}

// MARK: - M03 Discovery

struct MeshDiscoveryView: View {
    @ObservedObject private var mesh = MeshCoordinator.shared

    var body: some View {
        BubuScreen(title: L("mesh.discovery.title"), trailingIcon: "refresh", trailingLabel: L("common.retry"),
                   onTrailing: { mesh.rescan() }) {
            GlassCard {
                HStack(spacing: 12) {
                    GlassIconTile("bluetooth_searching", size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("mesh.discovery.scanner")).bubuText(.label)
                        Text(L("mesh.discovery.privacy")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                    Spacer()
                    MeshRadioBadge(state: mesh.radioState)
                }
            }
            .bubuEnter(0)
            SectionHeader(String(format: L("mesh.discovery.nodes"), mesh.peers.count))
            if mesh.peers.isEmpty {
                ZStack {
                    BubuRipple(color: BubuColor.aqua, size: 90)
                    GlassIconTile("bluetooth_searching")
                }
                .frame(maxWidth: .infinity, minHeight: 140)
                Text(mesh.radioState == .running ? L("mesh.discovery.none") : L("mesh.discovery.radio_off"))
                    .bubuText(.body, color: BubuColor.textSecondary).frame(maxWidth: .infinity)
            }
            ForEach(Array(mesh.peers.enumerated()), id: \.element.id) { index, peer in
                GlassCard {
                    HStack(spacing: 12) {
                        GlassIconTile(peer.driver ? "local_taxi" : (peer.platform == "ios" ? "devices" : "devices"),
                                      size: BubuSize.iconTileSm,
                                      tint: peer.driver ? BubuColor.burgundy : nil)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(peer.label).bubuText(.mono)
                            Text("\(peer.relay ? L("mesh.peer.relay_ready") : L("mesh.peer.seen")) • \(peer.rssi) dBm • \(peer.platform)")
                                .bubuText(.bodySm, color: BubuColor.textSecondary)
                        }
                        Spacer()
                        StatusBadge(L(peer.signalKey), status: peer.rssi >= -65 ? .success : (peer.rssi >= -80 ? .warning : .neutral))
                    }
                }
                .transition(BubuMotionKit.listItem)
                .bubuEnter(index + 1)
            }
            Text(L("mesh.discovery.unverified_note")).bubuText(.caption, color: BubuColor.textSecondary)
            MeshLimitationsCard()
        }
        .bubuListAnimation(value: mesh.peers.map(\.id))
    }
}

// MARK: - M04 Multi-hop progress (originator)

struct MeshRequestProgressView: View {
    let messageId: String
    @ObservedObject private var mesh = MeshCoordinator.shared
    @State private var now = Date()
    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    private var item: MeshCoordinator.OwnItem? { mesh.ownItems.first { $0.id == messageId } }

    var body: some View {
        BubuScreen(title: L("mesh.progress.title")) {
            if let item {
                let snap = item.snapshot
                GlassCard {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("MSG-" + String(item.envelope.messageId.prefix(6)).uppercased()).bubuText(.mono, color: BubuColor.blue)
                            Spacer()
                            StatusBadge("TTL " + ttlText(item.envelope.secondsLeft(nowMs: MeshClock.ms(now))), status: .warning)
                        }
                        Text(L("mesh.progress.security")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                }
                GlassCard {
                    VStack(alignment: .leading, spacing: 12) {
                        Text(L("mesh.progress.path")).bubuText(.section)
                        BubuTimeline(steps: steps(snap))
                    }
                }
                .bubuListAnimation(value: snap)
                if snap.state == .driverAckReceived {
                    GlassCard(strong: true) {
                        VStack(alignment: .leading, spacing: 12) {
                            if let fare = snap.ackFareDzd {
                                HStack {
                                    Text(L("mesh.progress.driver_fare")).bubuText(.label)
                                    Spacer()
                                    Text(formatDZD(fare)).bubuText(.price, color: BubuColor.blue).bubuPriceTransition(fare)
                                }
                            }
                            Text(L("mesh.progress.confirm_note")).bubuText(.bodySm, color: BubuColor.textSecondary)
                            HStack(spacing: 10) {
                                BubuButton(L("mesh.progress.cancel"), style: .destructive) { mesh.cancel(item) }
                                BubuButton(L("mesh.progress.confirm")) {
                                    BubuHaptics.success()
                                    mesh.confirmBooking(item)
                                }
                            }
                        }
                    }
                    .bubuSheetUp()
                } else if !snap.state.isTerminal {
                    BubuButton(L("mesh.progress.cancel"), style: .destructive) { mesh.cancel(item) }
                }
                if snap.state == .waitingForSync || snap.state == .confirmedByBackend {
                    NavigationLink { MeshTripSyncView() } label: {
                        Text(L("mesh.trip.open")).bubuText(.label, color: BubuColor.blue)
                    }
                }
            } else {
                EmptyState(title: L("mesh.state.expired"))
            }
        }
        .onReceive(timer) { now = $0 }
    }

    private func steps(_ s: MeshRequestSnapshot) -> [TimelineStep] {
        let order: [MeshRequestState] = [.createdLocally, .waitingForPeers, .relayed, .driverAckReceived, .waitingForSync, .confirmedByBackend]
        let currentIndex = order.firstIndex(of: s.state) ?? -1
        var out = order.enumerated().map { i, state -> TimelineStep in
            var subtitle: String? = nil
            if state == .relayed && s.relayedCount > 0 { subtitle = String(format: L("mesh.progress.relayed_n"), s.relayedCount) }
            if state == .confirmedByBackend, let id = s.resourceId { subtitle = id }
            return TimelineStep(title: L(state.labelKey), subtitle: subtitle,
                                done: currentIndex >= 0 && i < currentIndex, current: i == currentIndex)
        }
        if s.state == .expired || s.state == .failed {
            out.append(TimelineStep(title: L(s.state.labelKey), subtitle: s.failureReason, done: false, current: true))
        }
        return out
    }
}

// MARK: - M05 Offline offer (driver response)

struct MeshOfferResponseView: View {
    let request: MeshCoordinator.CarriedRequest
    @ObservedObject private var mesh = MeshCoordinator.shared
    @Environment(\.dismiss) private var dismiss
    @State private var sent = false

    var body: some View {
        BubuScreen(title: L("mesh.offer.title")) {
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 14) {
                    HStack(alignment: .top) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("\(L("vehicle." + (request.ride?.vehicle == "motorcycle" ? "motorcycle" : "car"))) • \(L("payment.method.cash"))")
                                .bubuText(.labelMd, color: BubuColor.blue)
                            if let fare = request.ride?.proposedFareDzd ?? request.delivery?.proposedFareDzd {
                                Text(formatDZD(fare)).bubuText(.display)
                            }
                        }
                        Spacer()
                        StatusBadge(request.signatureValid ? L("mesh.sig.integrity_ok") : L("mesh.sig.invalid"),
                                    status: request.signatureValid ? .success : .danger)
                    }
                    VStack(alignment: .leading, spacing: 10) {
                        Text(L("mesh.offer.pickup")).bubuText(.labelMd, color: BubuColor.textSecondary)
                        Text(pickupLine).bubuText(.body)
                        Text(L("mesh.request.destination")).bubuText(.labelMd, color: BubuColor.textSecondary)
                        Text(request.ride?.destinationLabel ?? request.delivery?.dropoffLabel ?? "").bubuText(.body)
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous).fill(BubuColor.surfaceLow))
                    Text(L("mesh.offer.note")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    Text(L("mesh.offer.identity_note")).bubuText(.caption, color: BubuColor.textSecondary)
                    if sent {
                        StatusBadge(L("mesh.offer.sent"), status: .success).bubuPopIn()
                    } else {
                        HStack(spacing: 10) {
                            BubuButton(L("negotiation.decline"), style: .destructive) {
                                mesh.dismissCarried(request)
                                dismiss()
                            }
                            BubuAsyncButton(L("mesh.offer.accept"), enabled: request.signatureValid) {
                                let ok = mesh.acceptAsDriver(request)
                                sent = ok
                                return ok
                            }
                        }
                    }
                }
            }
            .bubuSheetUp()
            Text("REQ: " + request.envelope.requestId).bubuText(.mono, color: BubuColor.textSecondary)
                .frame(maxWidth: .infinity)
        }
    }

    private var pickupLine: String {
        var s = request.ride?.pickupLabel ?? request.delivery?.pickupLabel ?? L("mesh.gps_pickup")
        if let lat = request.ride?.pickupLat, let lng = request.ride?.pickupLng {
            s += String(format: " • %.4f, %.4f", lat, lng)
            if let acc = request.ride?.pickupAccuracyM { s += " (±\(acc) m)" }
        }
        return s
    }
}

// MARK: - M06 Offline trip & sync

struct MeshTripSyncView: View {
    @ObservedObject private var mesh = MeshCoordinator.shared
    @ObservedObject private var confirmations = DeliveryConfirmationService.shared
    @ObservedObject private var network = NetworkMonitor.shared

    var body: some View {
        BubuScreen(title: L("mesh.trip.title")) {
            if let item = mesh.ownItems.first(where: { $0.snapshot.state == .waitingForSync || $0.snapshot.state == .confirmedByBackend }),
               let ride = MeshPayloadCodec.decode(MeshRideRequestPayload.self, from: item.envelope) {
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            StatusBadge(L(item.snapshot.state.labelKey), status: stateStatus(item.snapshot.state))
                            Spacer()
                            if let fare = item.snapshot.ackFareDzd {
                                Text(formatDZD(fare) + " " + L("payment.method.cash")).bubuText(.priceSm, color: BubuColor.blue)
                            }
                        }
                        Text("\(ride.pickupLabel ?? L("mesh.gps_pickup")) → \(ride.destinationLabel)").bubuText(.heading)
                        Text(L("mesh.trip.not_final")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                }
                .bubuEnter(0)
            }
            GlassCard {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text(L("mesh.queue.local")).bubuText(.section)
                        Spacer()
                        StatusBadge(network.isOnline ? L("mesh.queue.online") : L("mesh.queue.pending_online"),
                                    status: network.isOnline ? .success : .warning)
                    }
                    Text(L("mesh.queue.explainer")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    if mesh.queueRows.isEmpty && confirmations.items.isEmpty {
                        Text(L("mesh.queue.empty")).bubuText(.body, color: BubuColor.textSecondary)
                    }
                    ForEach(mesh.queueRows) { row in
                        queueRow(title: row.type.rawValue, id: row.id, synced: row.synced)
                            .transition(BubuMotionKit.listItem)
                    }
                    ForEach(confirmations.items) { c in
                        queueRow(title: "PIN_CONFIRMATION · " + c.event.orderType.rawValue, id: c.event.eventId,
                                 synced: c.status != .pendingSync,
                                 label: L(DeliveryConfirmationService.statusLabelKey(c.status)))
                    }
                    if let error = mesh.lastSyncError ?? confirmations.lastSyncError {
                        Text(error).bubuText(.caption, color: BubuColor.danger)
                    }
                    BubuAsyncButton(network.isOnline ? L("mesh.queue.sync_now") : L("mesh.queue.sync_when_online"),
                                    enabled: network.isOnline) {
                        await mesh.syncNow()
                        await confirmations.syncPending()
                        return mesh.lastSyncError == nil && confirmations.lastSyncError == nil
                    }
                }
            }
            .bubuListAnimation(value: mesh.queueRows)
        }
    }

    private func queueRow(title: String, id: String, synced: Bool, label: String? = nil) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).bubuText(.labelMd)
                Text(String(id.prefix(13))).bubuText(.mono, color: BubuColor.textSecondary)
            }
            Spacer()
            StatusBadge(label ?? (synced ? L("mesh.queue.synced") : L("mesh.queue.queued")), status: synced ? .success : .warning)
        }
        .padding(12)
        .background(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous).fill(BubuColor.surfaceLow))
    }
}
