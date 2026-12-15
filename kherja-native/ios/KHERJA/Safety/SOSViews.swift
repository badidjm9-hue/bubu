import SwiftUI
import UIKit

// M07 BUBU SOS · M08 Emergency contacts — design-reference/png/m07, m08 (Aqua tokens). Shared by both targets.
// NOT VERIFIED (needs macOS): never compiled with the iOS SDK or rendered.

/// Entry button used on active trips (SafetyRow) and the Mesh hubs: opens the SOS screen, never auto-sends.
struct SOSButton: View {
    var rideId: String? = nil
    var tripId: String? = nil
    var compact = false
    @State private var open = false

    var body: some View {
        Group {
            if compact {
                Button { open = true } label: {
                    Text("SOS").bubuText(.label, color: .white)
                        .frame(width: 48, height: 48)
                        .background(Circle().fill(BubuColor.danger))
                        .shadow(color: BubuColor.danger.opacity(0.35), radius: 10, x: 0, y: 6)
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("sos.title"))
            } else {
                // SOS stays red (danger), never the deep purple of ordinary actions.
                Button { open = true } label: {
                    HStack(spacing: 8) {
                        BubuIcon("sos", size: 20, tint: .white)
                        Text(L("safety.sos")).bubuText(.button, color: .white).lineLimit(1).minimumScaleFactor(0.8)
                    }
                    .padding(.horizontal, 16)
                    .frame(maxWidth: .infinity)
                    .frame(height: 52)
                    .background(Capsule().fill(BubuColor.danger))
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("safety.sos"))
            }
        }
        .fullScreenCover(isPresented: $open) {
            NavigationStack { SOSView(rideId: rideId, tripId: tripId) }
        }
    }
}

struct SOSView: View {
    @StateObject private var vm: SOSViewModel
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var confirmSend = false
    @State private var showContacts = false
    @State private var holdProgress: CGFloat = 0

    init(rideId: String? = nil, tripId: String? = nil) {
        _vm = StateObject(wrappedValue: SOSViewModel(rideId: rideId, tripId: tripId))
    }

    var body: some View {
        BubuScreen(title: L("sos.title"), trailingIcon: "contacts", trailingLabel: L("sos.contacts.title"),
                   onTrailing: { showContacts = true }) {
            // Never a replacement for official services.
            GlassCard {
                VStack(alignment: .leading, spacing: 10) {
                    HStack(alignment: .top, spacing: 10) {
                        BubuIcon("shield", size: 20, tint: BubuColor.danger)
                        Text(L("sos.disclaimer")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                    HStack(spacing: 10) {
                        callButton("14", label: L("sos.call_civil"))
                        callButton("17", label: L("sos.call_police"))
                        callButton("1548", label: L("sos.call_gendarmerie"))
                    }
                }
            }
            .bubuEnter(0)

            GlassCard(strong: true) {
                VStack(spacing: 16) {
                    if let id = vm.clientEventId {
                        Text("EVT: " + String(id.prefix(13))).bubuText(.mono, color: BubuColor.textSecondary)
                    }
                    ZStack {
                        // Violet board "Urgence": pink halo with red rings pinging out of the SOS disc.
                        Circle()
                            .fill(RadialGradient(colors: [Color(red: 1, green: 225 / 255, blue: 229 / 255), Color.clear],
                                                 center: .center, startRadius: 0, endRadius: 150))
                            .frame(width: 300, height: 300)
                            .allowsHitTesting(false)
                        if vm.clientEventId == nil {
                            BubuRadarPing(color: BubuColor.danger, size: 210)
                        }
                        // Hold to confirm (1.5 s): a white ring fills around the button, then the SOS is sent.
                        // Releasing early cancels. VoiceOver: the activate action opens the confirmation dialog.
                        VStack(spacing: 4) {
                            if vm.isSending {
                                BubuSpinner(color: .white, size: 30)
                            } else {
                                Text("SOS").bubuText(.displayLg, color: .white)
                            }
                            Text(vm.clientEventId == nil ? L("sos.send") : L("sos.send_again"))
                                .bubuText(.label, color: .white)
                        }
                        .frame(width: 168, height: 168)
                        .background(Circle().fill(LinearGradient(colors: [Color(red: 1, green: 107 / 255, blue: 120 / 255),
                                                                          Color(red: 215 / 255, green: 38 / 255, blue: 61 / 255)],
                                                                 startPoint: .topLeading, endPoint: .bottomTrailing)))
                        .overlay(Circle().strokeBorder(LinearGradient(colors: [Color.white.opacity(0.4), Color.white.opacity(0)],
                                                                      startPoint: .top, endPoint: .center), lineWidth: 2))
                        .overlay(
                            Circle().trim(from: 0, to: holdProgress)
                                .stroke(Color.white, style: StrokeStyle(lineWidth: 6, lineCap: .round))
                                .rotationEffect(.degrees(-90))
                                .padding(6))
                        .shadow(color: BubuColor.danger.opacity(0.35), radius: 24, x: 0, y: 14)
                        .scaleEffect(holdProgress > 0 && !reduceMotion ? 0.97 : 1)
                        .contentShape(Circle())
                        .onLongPressGesture(minimumDuration: 1.5, perform: {
                            guard !vm.isSending else { return }
                            BubuHaptics.warning()
                            holdProgress = 0
                            Task { await vm.send() }
                        }, onPressingChanged: { pressing in
                            guard !vm.isSending else { return }
                            if pressing { BubuHaptics.tap() }
                            withAnimation(pressing ? .linear(duration: 1.5) : BubuMotionKit.state) {
                                holdProgress = pressing ? 1 : 0
                            }
                        })
                        .accessibilityElement(children: .ignore)
                        .accessibilityLabel(L("sos.send"))
                        .accessibilityAddTraits(.isButton)
                        .accessibilityAction { confirmSend = true }
                        .bubuLoop(.pulseSoft)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 8)
                    fixRow
                }
            }
            .bubuEnter(1)

            statusCard.bubuEnter(2)

            if vm.incident != nil {
                BubuButton(L("sos.cancel"), style: .destructive) { Task { await vm.cancel() } }
            }
        }
        .bubuDialog(isPresented: $confirmSend, title: L("sos.confirm_title"), message: L("sos.confirm_body"),
                    icon: "sos", confirmTitle: L("sos.send"), dismissTitle: L("common.cancel"), destructive: true) {
            Task { await vm.send() }
        }
        .sheet(isPresented: $vm.showComposer) {
            MessageComposer(recipients: vm.smsRecipients, body: vm.smsBody) { vm.composerFinished($0) }
                .ignoresSafeArea()
        }
        .navigationDestination(isPresented: $showContacts) { EmergencyContactsView(vm: vm) }
        .task { await vm.loadContacts() }
        .onChange(of: vm.local.server) { _, value in
            if value == .accepted { BubuHaptics.success() }
            if case .failed = value { BubuHaptics.error() }
        }
    }

    private func callButton(_ number: String, label: String) -> some View {
        Button {
            if let url = URL(string: "tel:\(number)") { UIApplication.shared.open(url) }
        } label: {
            VStack(spacing: 0) {
                Text(number).bubuText(.label, color: BubuColor.danger)
                Text(label).bubuText(.labelSm, color: BubuColor.textSecondary).lineLimit(1).minimumScaleFactor(0.7)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 8)
            .background(Capsule().fill(BubuColor.dangerSoft))
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityLabel(String(format: L("sos.call_a11y"), label, number))
    }

    private var fixRow: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(L("sos.captured_fix")).bubuText(.bodySm, color: BubuColor.textSecondary)
                if let fix = vm.fix {
                    Text(String(format: "%.4f, %.4f (±%d m)", fix.coordinate.latitude, fix.coordinate.longitude,
                                Int(fix.horizontalAccuracy.rounded())))
                        .bubuText(.label)
                } else {
                    Text(vm.clientEventId == nil ? L("sos.fix_on_send") : L("sos.no_fix")).bubuText(.label)
                }
            }
            Spacer()
            if let at = vm.capturedAt {
                Text(String(at.dropFirst(11).prefix(5)) + " UTC").bubuText(.mono, color: BubuColor.textSecondary)
            }
        }
        .padding(14)
        .background(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous).fill(BubuColor.surfaceLow))
    }

    private var statusCard: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 12) {
                Text(L("sos.status_title")).bubuText(.section)
                Text(L("sos.status_note")).bubuText(.bodySm, color: BubuColor.textSecondary)
                channelRow("cloud_off", L("sos.channel.server"), serverLabel, serverStatus)
                ForEach(vm.incident?.channels ?? []) { channel in
                    channelRow(channel.channel == .adminQueue ? "admin_panel_settings" : "group",
                               L("sos.channel." + channel.channel.rawValue), L(channel.labelKey),
                               channel.status == .sent ? .success : (channel.status == .failed ? .danger : .warning))
                }
                channelRow("sms", String(format: L("sos.channel.sms_fallback"), vm.contacts.count), smsLabel, smsStatus)
                if vm.local.sms == .composerOpen || vm.local.sms == .notStarted {
                    Text(L("sos.sms_tap_note")).bubuText(.caption, color: BubuColor.textSecondary)
                }
                if vm.local.sms == .userCancelled || vm.local.sms == .failed {
                    BubuButton(L("sos.sms_retry"), style: .glass, leadingIcon: "sms", height: 44) { vm.prepareSMS() }
                }
                channelRow("bluetooth_searching", L("sos.channel.mesh"), meshLabel, vm.local.mesh == .off ? .neutral : .info)
            }
        }
        .bubuListAnimation(value: vm.incident?.channels.count ?? 0)
    }

    private func channelRow(_ icon: String, _ title: String, _ value: String, _ status: BubuStatus) -> some View {
        HStack(spacing: 10) {
            BubuIcon(icon, size: 20, tint: BubuColor.navy)
            Text(title).bubuText(.label).lineLimit(2)
            Spacer(minLength: 8)
            StatusBadge(value, status: status)
        }
        .padding(12)
        .background(Capsule().fill(BubuColor.surfaceLow))
        .accessibilityElement(children: .combine)
    }

    private var serverLabel: String {
        switch vm.local.server {
        case .notSent: return L("sos.state.not_sent")
        case .sending: return L("sos.state.sending")
        case .accepted: return L("sos.state.received")
        case .storedOffline: return L("sos.state.stored_offline")
        case .failed: return L("sos.state.failed")
        }
    }

    private var serverStatus: BubuStatus {
        switch vm.local.server {
        case .accepted: return .success
        case .failed: return .danger
        case .storedOffline, .sending: return .warning
        case .notSent: return .neutral
        }
    }

    private var smsLabel: String {
        switch vm.local.sms {
        case .notStarted: return L("sos.state.not_sent")
        case .noContacts: return L("sos.sms.no_contacts")
        case .unavailable: return L("sos.sms.unavailable")
        case .composerOpen: return L("sos.sms.pending_tap")
        case .userSent: return L("sos.sms.handed_to_messages")
        case .userCancelled: return L("sos.sms.cancelled")
        case .failed: return L("sos.state.failed")
        }
    }

    private var smsStatus: BubuStatus {
        switch vm.local.sms {
        case .userSent: return .success
        case .failed, .userCancelled, .unavailable, .noContacts: return .danger
        case .composerOpen: return .warning
        case .notStarted: return .neutral
        }
    }

    private var meshLabel: String {
        switch vm.local.mesh {
        case .off: return MeshCoordinator.shared.consentEnabled ? L("sos.state.not_sent") : L("mesh.consent.off")
        case .queued: return L("mesh.state.waiting_for_nearby")
        case .relayed: return L("mesh.state.relayed")
        }
    }
}

// MARK: - M08 Emergency contacts

struct EmergencyContactsView: View {
    @ObservedObject var vm: SOSViewModel
    @State private var adding = false
    @State private var name = ""
    @State private var phone = ""
    @State private var relation = ""
    @State private var pendingDelete: EmergencyContact?

    var body: some View {
        BubuScreen(title: L("sos.contacts.title")) {
            GlassCard {
                HStack(alignment: .top, spacing: 10) {
                    BubuIcon("privacy_tip", size: 22, tint: BubuColor.navy)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(L("sos.contacts.what_title")).bubuText(.label, color: BubuColor.navy)
                        Text(L("sos.contacts.what_body")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                }
            }
            .bubuEnter(0)
            if vm.contacts.isEmpty && !vm.isLoadingContacts {
                EmptyState(title: L("sos.contacts.empty"), message: L("sos.contacts.empty_body"))
            }
            ForEach(Array(vm.contacts.enumerated()), id: \.element.id) { index, contact in
                GlassCard {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(contact.relation.map { "\(contact.name) (\($0))" } ?? contact.name).bubuText(.label)
                            Text(contact.phone).bubuText(.mono, color: BubuColor.textSecondary)
                        }
                        Spacer()
                        StatusBadge(L("sos.contacts.enabled"), status: .success)
                        GlassIconButton("delete", size: 36, accessibilityText: L("common.delete")) { pendingDelete = contact }
                    }
                }
                .transition(BubuMotionKit.listItem)
                .bubuEnter(index + 1)
            }
            if let error = vm.contactsError {
                BubuNoticeBanner(text: error, status: .danger, icon: "error")
            }
            if adding {
                GlassCard(strong: true) {
                    VStack(spacing: 12) {
                        BubuTextField(L("sos.contacts.name"), text: $name, label: L("sos.contacts.name"), leadingIcon: "person")
                        BubuTextField("+213 5XX XX XX XX", text: $phone, label: L("sos.contacts.phone"), leadingIcon: "call",
                                      keyboard: .phonePad, contentType: .telephoneNumber)
                        BubuTextField(L("sos.contacts.relation"), text: $relation, label: L("sos.contacts.relation"),
                                      leadingIcon: "group")
                        BubuAsyncButton(L("sos.contacts.save"),
                                        enabled: !name.trimmingCharacters(in: .whitespaces).isEmpty && phone.count >= 9) {
                            let ok = await vm.addContact(name: name, phone: phone, relation: relation)
                            if ok { name = ""; phone = ""; relation = ""; adding = false }
                            return ok
                        }
                    }
                }
                .transition(BubuMotionKit.sheet)
            } else if vm.contacts.count < EmergencyContact.maxCount {
                BubuButton(L("sos.contacts.add"), leadingIcon: "person_add") {
                    BubuMotion.animate(BubuMotionKit.sheetUp) { adding = true }
                }
            } else {
                Text(L("sos.contacts.max")).bubuText(.bodySm, color: BubuColor.textSecondary)
            }
        }
        .bubuListAnimation(value: vm.contacts.map(\.id))
        .bubuDialog(isPresented: Binding(get: { pendingDelete != nil }, set: { if !$0 { pendingDelete = nil } }),
                    title: L("sos.contacts.delete_title"), message: pendingDelete?.name, icon: "delete",
                    confirmTitle: L("common.delete"), dismissTitle: L("common.cancel"), destructive: true) {
            if let contact = pendingDelete { Task { await vm.deleteContact(contact) } }
        }
        .task { await vm.loadContacts() }
    }
}

/// Standalone entry (profile menus): owns its own view model.
struct EmergencyContactsScreen: View {
    @StateObject private var vm = SOSViewModel()
    var body: some View { EmergencyContactsView(vm: vm) }
}
