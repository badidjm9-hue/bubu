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

    var body: some View {
        // ScrollView: the offline form + SMS preview exceed iPhone SE
        // height at large Dynamic Type; a plain VStack clipped the send button.
        ScrollView {
            VStack(spacing: 16) {
                Toggle(L("offline.simulate"), isOn: $vm.simulateOffline)
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
            if let manual = vm.manualSMSText {
                VStack(alignment: .leading, spacing: 8) {
                    Text(L("offline.manual_sms_title")).font(.headline)
                    Text(manual).font(.subheadline).monospaced()
                    Text(L("offline.not_booked_yet")).font(.subheadline)
                        .foregroundStyle(.orange)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
            }
            if let request = vm.request {
                OfflineRequestStatusCard(request: request)
                if request.isConfirmed {
                    Button(L("offline.view_ride")) { Task { await vm.refreshStatus() } }
                        .kherjaPrimaryButton()
                } else {
                    Button(L("offline.check_status")) { Task { await vm.refreshStatus() } }
                        .buttonStyle(.bordered)
                    Button(L("offline.new_request"), role: .destructive) { vm.clear() }
                        .font(.subheadline)
                }
            } else {
                TextField(L("offline.phone"), text: $vm.phone)
                    .keyboardType(.phonePad).textFieldStyle(.roundedBorder)
                TextField(L("offline.pickup"), text: $vm.pickup)
                    .textFieldStyle(.roundedBorder)
                TextField(L("offline.dropoff"), text: $vm.dropoff)
                    .textFieldStyle(.roundedBorder)
                Picker(L("ride.vehicle"), selection: $vm.vehicleType) {
                    Text(L("vehicle.car")).tag(VehicleType.car)
                    Text(L("vehicle.motorcycle")).tag(VehicleType.motorcycle)
                }
                .pickerStyle(.segmented)
                HStack {
                    Text(L("offline.proposed_fare")); Spacer()
                    TextField("DA", value: $vm.proposedFare, format: .number)
                        .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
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
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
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
            Spacer()
            }
        }
        .padding()
        .navigationTitle(L("offline.title"))
        .onAppear {
            if vm.phone.isEmpty { vm.phone = appState.currentUser?.phone ?? "" }
            vm.restoreQueued()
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
                    Text(L("offline.confirmed_title")).font(.headline).foregroundStyle(.green)
                    Text(confirmation).font(.subheadline)
                } else {
                    Text(L("offline.confirmed_title")).font(.headline).foregroundStyle(.green)
                }
            } else {
                Text(L("offline.not_booked_yet")).font(.subheadline)
                    .foregroundStyle(.orange).multilineTextAlignment(.leading)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
    }
}
