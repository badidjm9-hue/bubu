import SwiftUI

// X02 BUBU Offline — request a ride by SMS. Honest throughout: Available Offline (form works without
// connectivity) · Pending Synchronization (SMS request sent/queued, NOT booked) · Confirmed Online (a driver
// accepted and the confirmation SMS arrived) · Synchronization Failed (SMS text shown to send manually, still
// unconfirmed). Visual check: NOT VERIFIED (needs macOS).

struct OfflineRequestView: View {
    @StateObject private var vm = OfflineRequestViewModel()
    @EnvironmentObject private var appState: AppState

    var body: some View {
        BubuScreen(title: L("offline.title")) {
            OfflineBanner()
            GlassCard {
                Toggle(isOn: $vm.simulateOffline) {
                    Text(L("offline.simulate")).bubuText(.label)
                }
                .tint(BubuColor.blue)
            }
            if let manual = vm.manualSMSText {
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 8) {
                        Text(L("offline.manual_sms_title")).bubuText(.label)
                        Text(manual).bubuText(.body).textSelection(.enabled)
                        StatusBadge(L("offline.not_booked_badge"), status: .warning)
                        Text(L("offline.not_booked_yet")).bubuText(.caption)
                    }
                }
            }
            if let request = vm.request {
                OfflineRequestStatusCard(request: request)
                if request.isConfirmed {
                    BubuButton(L("offline.view_ride")) { Task { await vm.refreshStatus() } }
                } else {
                    BubuButton(L("offline.check_status"), style: .glass) { Task { await vm.refreshStatus() } }
                    BubuButton(L("offline.new_request"), style: .destructive, height: 48) { vm.clear() }
                }
            } else {
                form
            }
        }
        .onAppear {
            if vm.phone.isEmpty { vm.phone = appState.currentUser?.phone ?? "" }
            vm.restoreQueued()
        }
    }

    @ViewBuilder private var form: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                BubuTextField(L("offline.phone"), text: $vm.phone, label: L("offline.phone"), leadingIcon: "phone",
                              keyboard: .phonePad, contentType: .telephoneNumber)
                BubuTextField(L("offline.pickup"), text: $vm.pickup, label: L("offline.pickup"),
                              leadingIcon: "pickup_location")
                BubuTextField(L("offline.dropoff"), text: $vm.dropoff, label: L("offline.dropoff"),
                              leadingIcon: "destination")
                BubuSegmentedTabs(tabs: [L("vehicle.car"), L("vehicle.motorcycle")],
                                  selected: Binding(get: { vm.vehicleType == .car ? 0 : 1 },
                                                    set: { vm.vehicleType = $0 == 0 ? .car : .motorcycle }))
                BubuTextField("DA", text: Binding(get: { String(vm.proposedFare) },
                                                  set: { vm.proposedFare = Int($0.filter(\.isNumber)) ?? 0 }),
                              label: L("offline.proposed_fare"), leadingIcon: "cash", keyboard: .numberPad)
            }
        }
        // The exact SMS text, shown BEFORE sending.
        GlassCard {
            VStack(alignment: .leading, spacing: 6) {
                Text(L("offline.sms_preview")).bubuText(.caption)
                Text(vm.smsText).bubuText(.label).textSelection(.enabled)
            }
        }
        BubuNoticeBanner(text: L("offline.honest_note"), status: .info, icon: "info")
        if let error = vm.errorMessage {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
        BubuButton(L("offline.send_sms_request"),
                   enabled: !vm.pickup.isEmpty && !vm.dropoff.isEmpty, loading: vm.isSubmitting) {
            Task { await vm.submit() }
        }
    }
}

/// Status + SMS confirmation card for one offline request.
struct OfflineRequestStatusCard: View {
    var request: OfflineRequest

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 10) {
                SyncStateBadge(state: request.syncState)
                Text("\(request.pickup) → \(request.dropoff)").bubuText(.heading)
                Text("\(request.proposedFare.map { formatDZD($0) } ?? "") · \(request.vehicleType == .car ? L("vehicle.car") : L("vehicle.motorcycle"))")
                    .bubuText(.bodySm)
                if let sms = request.smsText {
                    Text(L("offline.sms_sent")).bubuText(.caption)
                    Text(sms).bubuText(.body)
                }
                if request.isConfirmed {
                    Text(L("offline.confirmed_title")).bubuText(.label, color: BubuColor.success)
                    if let confirmation = request.confirmationSMSText {
                        Text(confirmation).bubuText(.body)
                    }
                } else {
                    BubuNoticeBanner(text: L("offline.not_booked_yet"), status: .warning, icon: "clock")
                }
            }
        }
    }
}
