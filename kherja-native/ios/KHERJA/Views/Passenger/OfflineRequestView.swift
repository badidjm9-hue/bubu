import SwiftUI

/// BUBU Offline (new concept, the market differentiator).
///
/// A passenger without internet can still request a ride: the request goes
/// by SMS, the driver must be online, and the confirmation returns by SMS.
/// The screen is honest throughout:
/// - Available Offline — the form works without connectivity.
/// - Pending Synchronization — the SMS request is sent/queued, NOT booked.
/// - Confirmed Online — a driver accepted and the confirmation SMS arrived.
/// - Synchronization Failed — the intake could not be reached; the SMS text
///   is shown so the passenger can send it manually, still unconfirmed.
///
/// The `simulateOffline` toggle lets the flow be tried with connectivity:
/// the app behaves as if offline (queues first, shows the SMS card) while
/// still attempting the no-auth SMS intake endpoint.
struct OfflineRequestView: View {
    @StateObject private var vm = OfflineRequestViewModel()
    @EnvironmentObject private var appState: AppState
    @ObservedObject private var monitor = NetworkMonitor.shared
    @ObservedObject private var sync = OfflineSyncService.shared
    @StateObject private var location = LocationService()

    var body: some View {
        // ScrollView: the offline form + SMS preview exceed iPhone SE
        // height at large Dynamic Type; a plain VStack clipped the send button.
        ScrollView {
            VStack(spacing: 16) {
                // M01 — Offline Mesh Hub header: real connectivity, real
                // GPS fix, real sync-queue count. BLE relay is NOT built:
                // no fake relay counts, no fake nearby devices — the
                // request goes by SMS (the real offline channel).
                BubuCard {
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        HStack {
                            Text(L("mesh.hub.title")).font(BubuType.section)
                            Spacer()
                            BubuStatusPill(
                                text: monitor.isOnline ? L("mesh.hub.online") : L("mesh.hub.offline"),
                                color: monitor.isOnline ? KHERJAColor.success : KHERJAColor.warning)
                        }
                        HStack {
                            Image(systemName: "location.fill")
                                .foregroundStyle(KHERJAColor.royalBlue)
                            if let loc = location.lastLocation {
                                Text(String(format: L("mesh.hub.gps_format"),
                                            loc.coordinate.latitude, loc.coordinate.longitude,
                                            String(format: "±%.0f m", loc.horizontalAccuracy)))
                                    .font(BubuType.subheadline).monospacedDigit()
                            } else {
                                Text(L("mesh.hub.gps_unavailable"))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                        }
                        HStack {
                            Image(systemName: "arrow.triangle.2.circlepath")
                                .foregroundStyle(KHERJAColor.royalBlue)
                            Text(String(format: L("mesh.hub.queue_format"), sync.pending.count))
                                .font(BubuType.subheadline)
                            Spacer()
                            NavigationLink(L("mesh.hub.view_queue")) { PendingSyncListView() }
                                .font(BubuType.subheadline)
                        }
                        Text(L("mesh.hub.no_ble_note")).font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                Image("bubu_moto_courier").resizable().scaledToFit()
                    .frame(height: 110).accessibilityHidden(true)
                Toggle(L("offline.simulate"), isOn: $vm.simulateOffline)
                .padding().bubuFormCard()
            if let manual = vm.manualSMSText {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("offline.manual_sms_title")).font(.headline)
                    Text(manual).font(.subheadline).monospaced()
                    Text(L("offline.not_booked_yet")).font(.subheadline)
                        .foregroundStyle(KHERJAColor.warning)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding().bubuFormCard()
            }
            if let request = vm.request {
                OfflineRequestStatusCard(request: request)
                if request.isConfirmed {
                    Button(L("offline.view_ride")) { Task { await vm.refreshStatus() } }
                        .kherjaPrimaryButton()
                } else {
                    BubuSecondaryButton(label: L("offline.check_status")) { Task { await vm.refreshStatus() } }
                    Button(L("offline.new_request"), role: .destructive) { vm.clear() }
                        .font(.subheadline)
                }
            } else {
                TextField(L("offline.phone"), text: $vm.phone)
                    .keyboardType(.phonePad).textFieldStyle(BubuTextFieldStyle())
                TextField(L("offline.pickup"), text: $vm.pickup)
                    .textFieldStyle(BubuTextFieldStyle())
                TextField(L("offline.dropoff"), text: $vm.dropoff)
                    .textFieldStyle(BubuTextFieldStyle())
                Picker(L("ride.vehicle"), selection: $vm.vehicleType) {
                    Text(L("vehicle.car")).tag(VehicleType.car)
                    Text(L("vehicle.motorcycle")).tag(VehicleType.motorcycle)
                }
                .pickerStyle(.segmented)
                .onChange(of: vm.vehicleType) { _, type in
                    // M01 fares follow the real tiers (Economy 320 /
                    // Moto 250 DZD) — never Stitch's 850/480 samples.
                    vm.proposedFare = type == .car ? 320 : 250
                }
                HStack {
                    Text(L("offline.proposed_fare")); Spacer()
                    TextField("DA", value: $vm.proposedFare, format: .number)
                        .keyboardType(.numberPad).textFieldStyle(BubuTextFieldStyle())
                        .frame(width: 110).multilineTextAlignment(.trailing)
                    Text("DA").foregroundStyle(.secondary)
                }
                // The exact SMS text, shown BEFORE sending so the passenger
                // knows what goes out and can send it manually if needed.
                VStack(alignment: .leading, spacing: 4) {
                    Text(L("offline.sms_preview")).font(.caption).foregroundStyle(.secondary)
                    Text(vm.smsText).font(.headline).monospaced()
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding().bubuFormCard()
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
                Text(L("offline.honest_note")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                Button(L("offline.send_sms_request")) {
                    Task { await vm.submit() }
                }
                .kherjaPrimaryButton()
                .disabled(vm.isSubmitting || vm.pickup.isEmpty || vm.dropoff.isEmpty)
            }
            // Mesh hub links (M03/M04/M06/M07/M08): real destinations.
            VStack(spacing: BubuSpacing.inner) {
                NavigationLink(L("mesh.ble.title")) { BleDiscoveryInfoView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("mesh.progress.title")) { MeshRequestProgressView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("mesh.trip.title")) { OfflineTripSyncView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("sos.title")) { SOSView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("sos.contacts.title")) { EmergencyContactsView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
            }
            Spacer()
            }
        }
        .padding()
        .bubuScreenBackground()
        .navigationTitle(L("offline.title"))
        .onAppear {
            if vm.phone.isEmpty { vm.phone = appState.currentUser?.phone ?? "" }
            vm.restoreQueued()
            location.startUpdating()
        }
    }
}

/// Status + SMS confirmation card for one offline request.
struct OfflineRequestStatusCard: View {
    var request: OfflineRequest

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            SyncStateBadge(state: request.syncState)
            Text("\(request.pickup) → \(request.dropoff)").font(.headline)
            Text("\(request.proposedFare.map { formatDZD($0) } ?? "") · \(request.vehicleType == .car ? L("vehicle.car") : L("vehicle.motorcycle"))")
                .font(.subheadline).foregroundStyle(.secondary)
            if let sms = request.smsText {
                Text(L("offline.sms_sent")).font(.caption).foregroundStyle(.secondary)
                Text(sms).font(.subheadline).monospaced()
            }
            if request.isConfirmed {
                if let confirmation = request.confirmationSMSText {
                    Text(L("offline.confirmed_title")).font(.headline).foregroundStyle(KHERJAColor.success)
                    Text(confirmation).font(.subheadline)
                } else {
                    Text(L("offline.confirmed_title")).font(.headline).foregroundStyle(KHERJAColor.success)
                }
            } else {
                Text(L("offline.not_booked_yet")).font(.subheadline)
                    .foregroundStyle(KHERJAColor.warning).multilineTextAlignment(.leading)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding().bubuFormCard()
    }
}

/// M02 — Driver Offline Mesh Hub (Stitch).
///
/// Honest version: there is NO BLE mesh backend. What is real here is
/// the driver's online status, the local sync queue (queued accepts /
/// status changes, each with its real state), and the encrypted local
/// event log (the same queue). The Stitch toggles ("Accept Offline Mesh
/// Rides", "Relay Packets for Others", relay counts, hop counts) have no
/// backend and are NOT shown as if they worked — the note says so.
struct DriverOfflineMeshView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @ObservedObject private var monitor = NetworkMonitor.shared
    @ObservedObject private var sync = OfflineSyncService.shared
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        HStack {
                            Text(L("mesh.driver.title")).font(BubuType.section)
                            Spacer()
                            BubuStatusPill(
                                text: monitor.isOnline ? L("mesh.hub.online") : L("mesh.hub.offline"),
                                color: monitor.isOnline ? KHERJAColor.success : KHERJAColor.warning)
                        }
                        HStack {
                            Text(L("driver.status.online")).font(BubuType.body)
                            Spacer()
                            Text(vm.isOnline ? L("driver.status.online") : L("driver.status.offline"))
                                .font(BubuType.body).bold()
                        }
                        Text(L("mesh.driver.no_ble_note")).font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuSectionHeader(text: L("mesh.driver.queue"))
                if sync.pending.isEmpty {
                    BubuCard {
                        Text(L("sync.none_pending")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(sync.pending) { record in
                        BubuCard {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(record.operation.rawValue).font(BubuType.body).bold()
                                SyncStateBadge(state: record.state)
                                Text(String(format: L("sync.attempts.format"), record.attempts))
                                    .font(BubuType.caption).foregroundStyle(.secondary)
                                if let error = record.lastError {
                                    Text(error).font(BubuType.caption)
                                        .foregroundStyle(KHERJAColor.burgundy)
                                }
                            }
                        }
                    }
                }
                BubuCard {
                    Text(L("mesh.driver.event_log_note")).font(BubuType.subheadline)
                        .foregroundStyle(.secondary)
                }
                .bubuEntrance(index: 1, appeared: appeared)
                NavigationLink(L("mesh.ble.title")) { BleDiscoveryInfoView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("mesh.offer.title")) { OfflineRideOfferView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                NavigationLink(L("mesh.trip.title")) { OfflineTripSyncView(driverVM: vm) }
                    .buttonStyle(BubuSecondaryButtonStyle())
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("mesh.driver.title"))
        .onAppear { appeared = true }
    }
}

/// M03 — BLE Discovery & Relay Devices (Stitch).
///
/// Honest version: BLE discovery does NOT exist in this build — there
/// is no scanner, no nearby-node list, no signal strengths, no ephemeral
/// IDs. This screen states that plainly (with the real iOS background
/// constraint Stitch itself notes) and links to the real offline
/// channel: the SMS request flow.
struct BleDiscoveryInfoView: View {
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "bluetooth.slash")
                            .font(.system(size: 36))
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("mesh.ble.title")).font(BubuType.screenTitle)
                            .multilineTextAlignment(.center)
                        Text(L("mesh.ble.unavailable_body")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuCard {
                    Text(L("mesh.ble.ios_note")).font(BubuType.subheadline)
                        .foregroundStyle(.secondary)
                }
                .bubuEntrance(index: 1, appeared: appeared)
                NavigationLink(L("mesh.ble.open_offline")) { OfflineRequestView() }
                    .buttonStyle(BubuPrimaryButtonStyle())
                    .bubuEntrance(index: 2, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("mesh.ble.title"))
        .onAppear { appeared = true }
    }
}

/// M04 — Multi-Hop Request Progress (Stitch).
///
/// Honest version: there is no multi-hop relay, so there are no hops,
/// no relay path and no message IDs to show. What IS real is the
/// passenger's offline request and its server status: sent (pending
/// SMS) → waiting for an online driver → confirmed by SMS. The timeline
/// below is driven by that real status only, and the screen never
/// presents the ride as booked before the confirmation arrives.
struct MeshRequestProgressView: View {
    @StateObject private var vm = OfflineRequestViewModel()
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if let request = vm.request {
                    BubuCard {
                        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                            Text(L("mesh.progress.title")).font(BubuType.section)
                            SyncStateBadge(state: request.syncState)
                            Text("\(request.pickup) → \(request.dropoff)")
                                .font(BubuType.body).bold()
                            Text("\(request.proposedFare.map { formatDZD($0) } ?? "") · \(request.vehicleType == .car ? L("vehicle.car") : L("vehicle.motorcycle"))")
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        progressStep(done: true, title: L("mesh.progress.sent"))
                        progressStep(done: request.status != "pending_sms",
                                     title: L("mesh.progress.waiting"))
                        progressStep(done: request.isConfirmed,
                                     title: L("mesh.progress.confirmed"))
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(BubuSpacing.screen)
                    .bubuFormCard()
                    .bubuEntrance(index: 1, appeared: appeared)
                    if request.isConfirmed {
                        Text(L("offline.confirmed_title")).font(BubuType.subheadline)
                            .foregroundStyle(KHERJAColor.success)
                    } else {
                        Text(L("offline.not_booked_yet")).font(BubuType.subheadline)
                            .foregroundStyle(KHERJAColor.warning).multilineTextAlignment(.center)
                    }
                    HStack(spacing: BubuSpacing.inner) {
                        BubuSecondaryButton(label: L("offline.check_status")) {
                            Task { await vm.refreshStatus() }
                        }
                        Button(L("mesh.progress.cancel"), role: .destructive) { vm.clear() }
                            .buttonStyle(BubuCompactDestructiveButtonStyle())
                    }
                    .bubuEntrance(index: 2, appeared: appeared)
                } else {
                    BubuCard {
                        Text(L("mesh.progress.empty")).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                    NavigationLink(L("mesh.progress.request_ride")) { OfflineRequestView() }
                        .buttonStyle(BubuPrimaryButtonStyle())
                }
                Text(L("mesh.progress.no_hops_note")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("mesh.progress.title"))
        .onAppear {
            vm.restoreQueued()
            appeared = true
        }
    }

    private func progressStep(done: Bool, title: String) -> some View {
        HStack(spacing: 10) {
            Image(systemName: done ? "checkmark.circle.fill" : "circle")
                .foregroundStyle(done ? KHERJAColor.success : .secondary)
            Text(title).font(BubuType.body)
            Spacer()
        }
    }
}

/// M05 — Offline Ride Offer & Driver Response (Stitch).
///
/// Honest version: there is no BLE mesh offer channel, so no offline
/// offer can arrive. What IS real is the driver's queued accepts:
/// accepts made while offline are stored in the sync queue and sent
/// when connectivity returns — the ride is NOT confirmed until the
/// server accepts it. The list below shows exactly those queued
/// accepts, and nothing else.
struct OfflineRideOfferView: View {
    @ObservedObject private var sync = OfflineSyncService.shared
    @State private var appeared = false

    private var queuedAccepts: [SyncRecord] {
        sync.pending.filter { $0.operation == .acceptRequest }
    }

    /// The ride id carried in a queued accept payload, if decodable.
    private func rideId(of record: SyncRecord) -> String? {
        guard let json = try? JSONSerialization.jsonObject(with: record.payload) as? [String: Any] else {
            return nil
        }
        return json["rideId"] as? String
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if queuedAccepts.isEmpty {
                    BubuCard {
                        Text(L("mesh.offer.empty")).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                    Text(L("mesh.offer.empty_body")).font(BubuType.subheadline)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                } else {
                    ForEach(queuedAccepts) { record in
                        BubuCard {
                            VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                                Text(L("mesh.offer.queued")).font(BubuType.section)
                                if let rideId = rideId(of: record) {
                                    Text("REQ: \(String(rideId.prefix(8)))")
                                        .font(BubuType.caption).foregroundStyle(.secondary)
                                        .monospaced()
                                }
                                SyncStateBadge(state: record.state)
                                Text(L("mesh.offer.queued_note")).font(BubuType.subheadline)
                                    .foregroundStyle(.secondary)
                                Text(formatDate(record.createdAt))
                                    .font(BubuType.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                Text(L("mesh.offer.no_mesh_note")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("mesh.offer.title"))
        .onAppear { appeared = true }
    }
}

/// M06 — Offline Active Trip & Sync Status (Stitch).
///
/// Real content only: the driver's active trip when one exists (route,
/// fare, status), the last real GPS checkpoint, and the local event
/// queue with honest per-event states. Events are "Queued" until the
/// server confirms them — backend validation runs when internet
/// returns. No fake driver names, no invented checkpoints.
struct OfflineTripSyncView: View {
    @ObservedObject var driverVM: DriverViewModel?
    @StateObject private var offlineVM = OfflineRequestViewModel()
    @ObservedObject private var sync = OfflineSyncService.shared
    @ObservedObject private var monitor = NetworkMonitor.shared
    @StateObject private var location = LocationService()
    @Environment(\.modelContext) private var context
    @State private var appeared = false
    @State private var isSyncing = false

    init(driverVM: DriverViewModel? = nil) {
        self.driverVM = driverVM
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if let ride = driverVM?.activeRide {
                    BubuCard {
                        VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                            Text(L("mesh.trip.active")).font(BubuType.section)
                            Text("\(ride.pickup.name) → \(ride.destination.name)")
                                .font(BubuType.body).bold()
                            Text(formatDZD(ride.fareDZD)).font(BubuType.body)
                                .foregroundStyle(KHERJAColor.royalBlue)
                            if let trip = driverVM?.activeTrip {
                                BubuStatusPill(text: L("trip.status.\(trip.status.rawValue)"),
                                               color: KHERJAColor.royalBlue)
                            }
                            SyncStateBadge(state: ride.syncState)
                        }
                    }
                    .bubuEntrance(index: 0, appeared: appeared)
                } else if let request = offlineVM.request {
                    OfflineRequestStatusCard(request: request)
                } else {
                    BubuCard {
                        Text(L("mesh.trip.none")).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                }
                BubuCard {
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        Text(L("mesh.trip.last_gps")).font(BubuType.section)
                        if let loc = location.lastLocation {
                            Text(String(format: L("mesh.hub.gps_format"),
                                        loc.coordinate.latitude, loc.coordinate.longitude,
                                        String(format: "±%.0f m", loc.horizontalAccuracy)))
                                .font(BubuType.subheadline).monospacedDigit()
                            Text(formatDate(loc.timestamp, timeStyle: .short))
                                .font(BubuType.caption).foregroundStyle(.secondary)
                        } else {
                            Text(L("mesh.hub.gps_unavailable"))
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                }
                .bubuEntrance(index: 1, appeared: appeared)
                BubuSectionHeader(text: L("mesh.trip.queue"))
                if sync.pending.isEmpty {
                    BubuCard {
                        Text(L("sync.none_pending")).foregroundStyle(.secondary)
                    }
                } else {
                    ForEach(sync.pending) { record in
                        BubuCard {
                            VStack(alignment: .leading, spacing: 4) {
                                Text(record.operation.rawValue).font(BubuType.body).bold()
                                SyncStateBadge(state: record.state)
                                Text(String(format: L("sync.attempts.format"), record.attempts))
                                    .font(BubuType.caption).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                Text(L("mesh.trip.queue_note")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                BubuPrimaryButton(label: L("mesh.trip.sync_now"), action: {
                    Task {
                        isSyncing = true
                        defer { isSyncing = false }
                        await sync.syncAll(context: context)
                    }
                }, isLoading: isSyncing, isEnabled: monitor.isOnline && !sync.pending.isEmpty)
                .bubuEntrance(index: 2, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("mesh.trip.title"))
        .onAppear {
            offlineVM.restoreQueued()
            location.startUpdating()
            appeared = true
        }
    }
}
