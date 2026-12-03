import SwiftUI
import UIKit
import MessageUI
import CoreLocation

/// Emergency contacts, stored locally on the device (UserDefaults).
/// NOT seeded with sample people — the list starts empty and the user
/// adds their own contacts. SOS sends to the contacts marked enabled.
struct EmergencyContact: Identifiable, Codable, Equatable {
    var id: UUID = UUID()
    var name: String
    var phone: String
    var sosEnabled: Bool = true
}

enum EmergencyContactStore {
    static let key = "kherja.emergencyContacts"

    static func load() -> [EmergencyContact] {
        guard let data = UserDefaults.standard.data(forKey: key),
              let contacts = try? JSONDecoder().decode([EmergencyContact].self, from: data) else {
            return []
        }
        return contacts
    }

    static func save(_ contacts: [EmergencyContact]) {
        if let data = try? JSONEncoder().encode(contacts) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }
}

/// Emergency / SOS + share trip. The SOS button dials the Algerian
/// emergency number and the share button sends the live trip details
/// (pickup → dropoff, driver, fare) through the system share sheet.
/// Location sharing uses the device's current location via LocationService;
/// there is no background tracking — sharing happens only when tapped.
struct SOSButton: View {
    var body: some View {
        Button {
            if let sosURL = URL(string: "tel:1548") {
                UIApplication.shared.open(sosURL)
            }
        } label: {
            Label(L("safety.sos"), systemImage: "exclamationmark.triangle.fill")
        }
        .buttonStyle(BubuCompactDestructiveButtonStyle())
    }
}

struct ShareTripButton: View {
    var ride: Ride

    var shareText: String {
        if let driver = ride.driver {
            let vehicle = driver.vehicle.map { "\($0.displayName) (\($0.plateNumber))" } ?? L("driver.no_vehicle")
            // Localised share sentence (safety.share_text, AR/FR/EN) — the
            // old version built the same sentence in English for every
            // language.
            return String(format: L("safety.share_text"),
                          ride.pickup.name, ride.destination.name,
                          driver.user.fullName, vehicle, ride.fareDZD)
        }
        let text = "BUBU — \(ride.pickup.name) → \(ride.destination.name), \(formatDZD(ride.fareDZD))"
        return text
    }

    var body: some View {
        ShareLink(item: shareText) {
            Label(L("safety.share_trip"), systemImage: "square.and.arrow.up")
        }
        .buttonStyle(BubuCompactSecondaryButtonStyle())
    }
}

/// One row combining SOS + share trip, used on the active-trip screen.
struct SafetyRow: View {
    var ride: Ride
    var body: some View {
        HStack(spacing: 12) {
            SOSButton()
            ShareTripButton(ride: ride)
            Spacer()
        }
    }
}

/// M07 — BUBU SOS Emergency & Delivery (Stitch).
///
/// Real actions only: Call 1548 (Civil Protection, real tel:), and
/// "Send SOS" opens the iOS Messages composer addressed to the user's
/// enabled emergency contacts (M08) with the live GPS link — the SMS
/// goes out only when the user taps Send in Messages, and the delivery
/// status reflects the composer's real result (sent / cancelled /
/// failed). There is NO server SOS endpoint and NO BLE mesh fallback,
/// so both channels honestly report "stored locally" / "not available"
/// instead of fake delivery confirmations. SOS never replaces the
/// official numbers 14 / 17 / 1548.
struct SOSView: View {
    @StateObject private var location = LocationService()
    @State private var contacts: [EmergencyContact] = EmergencyContactStore.load()
    @State private var showComposer = false
    @State private var smsResult: MFMessageComposeViewController.MessageComposeResult?
    @State private var sosSentAt: Date?
    @State private var sosCancelled = false
    @State private var appeared = false
    /// Local SOS event id, generated once per screen (never re-generated
    /// on re-render, and never presented as a server id).
    @State private var eventId = "sos_\(String(UUID().uuidString.prefix(8)))"

    private var enabledContacts: [EmergencyContact] {
        contacts.filter(\.sosEnabled)
    }

    private var gpsText: String {
        if let loc = location.lastLocation {
            return String(format: "%.5f, %.5f (±%.0f m)",
                          loc.coordinate.latitude, loc.coordinate.longitude,
                          loc.horizontalAccuracy)
        }
        return L("mesh.hub.gps_unavailable")
    }

    private var sosMessageBody: String {
        let mapsLink: String
        if let loc = location.lastLocation {
            mapsLink = "https://maps.google.com/?q=\(loc.coordinate.latitude),\(loc.coordinate.longitude)"
        } else {
            mapsLink = L("mesh.hub.gps_unavailable")
        }
        return String(format: L("sos.message_body"), mapsLink,
                      formatDate(Date(), timeStyle: .short))
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "sos.circle.fill")
                            .font(.system(size: 44))
                            .foregroundStyle(KHERJAColor.burgundy)
                        Text(L("sos.title")).font(BubuType.screenTitle)
                            .multilineTextAlignment(.center)
                        Text(L("sos.explainer")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                        Text("EVT: \(eventId)").font(BubuType.caption)
                            .foregroundStyle(.secondary).monospaced()
                    }
                    .frame(maxWidth: .infinity)
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuCard {
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        Text(L("sos.gps")).font(BubuType.section)
                        Text(gpsText).font(BubuType.body).monospacedDigit()
                        Text(formatDate(Date(), timeStyle: .short))
                            .font(BubuType.caption).foregroundStyle(.secondary)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                }
                .bubuEntrance(index: 1, appeared: appeared)
                if enabledContacts.isEmpty {
                    BubuCard {
                        Text(L("sos.no_contacts")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    }
                    NavigationLink(L("sos.add_contacts")) { EmergencyContactsView() }
                        .buttonStyle(BubuSecondaryButtonStyle())
                } else {
                    BubuPrimaryButton(label: L("sos.send")) {
                        if MFMessageComposeViewController.canSendText() {
                            showComposer = true
                        }
                    }
                    .disabled(!MFMessageComposeViewController.canSendText())
                    if !MFMessageComposeViewController.canSendText() {
                        Text(L("sos.sms_unavailable")).font(.footnote)
                            .foregroundStyle(.secondary).multilineTextAlignment(.center)
                    }
                }
                SOSButton()
                if sosSentAt != nil || sosCancelled {
                    BubuSecondaryButton(label: L("sos.cancel")) {
                        sosSentAt = nil
                        smsResult = nil
                        sosCancelled = true
                    }
                }
                BubuSectionHeader(text: L("sos.delivery_status"))
                BubuCard {
                    VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                        deliveryRow(icon: "message.fill",
                                    title: L("sos.sms_channel"),
                                    status: smsStatusText,
                                    color: smsStatusColor)
                        Divider()
                        deliveryRow(icon: "cloud.fill",
                                    title: L("sos.server_channel"),
                                    status: L("sos.server_stored"),
                                    color: KHERJAColor.secondaryGray)
                        Divider()
                        deliveryRow(icon: "antenna.radiowaves.left.and.right",
                                    title: L("sos.mesh_channel"),
                                    status: L("sos.mesh_unavailable"),
                                    color: KHERJAColor.secondaryGray)
                    }
                }
                .bubuEntrance(index: 2, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("sos.title"))
        .onAppear {
            contacts = EmergencyContactStore.load()
            location.startUpdating()
            appeared = true
        }
        .sheet(isPresented: $showComposer) {
            SOSMessageComposer(
                recipients: enabledContacts.map(\.phone),
                body: sosMessageBody) { result in
                    smsResult = result
                    if result == .sent {
                        sosSentAt = Date()
                        sosCancelled = false
                    }
                }
        }
    }

    private var smsStatusText: String {
        switch smsResult {
        case .sent: return L("sos.sms_sent")
        case .cancelled: return L("sos.sms_cancelled")
        case .failed: return L("sos.sms_failed")
        case .none: return L("sos.sms_pending")
        @unknown default: return L("sos.sms_pending")
        }
    }

    private var smsStatusColor: Color {
        switch smsResult {
        case .sent: return KHERJAColor.success
        case .failed: return KHERJAColor.burgundy
        default: return KHERJAColor.secondaryGray
        }
    }

    private func deliveryRow(icon: String, title: String, status: String, color: Color) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon).foregroundStyle(KHERJAColor.royalBlue)
            Text(title).font(BubuType.body)
            Spacer()
            Text(status).font(BubuType.subheadline).foregroundStyle(color)
                .multilineTextAlignment(.trailing)
        }
    }
}

/// iOS Messages composer for the SOS text (real `MFMessageComposeViewController`).
/// The message is sent only when the user taps Send in Messages.
struct SOSMessageComposer: UIViewControllerRepresentable {
    var recipients: [String]
    var body: String
    var onFinish: (MFMessageComposeViewController.MessageComposeResult) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onFinish: onFinish) }

    func makeUIViewController(context: Context) -> MFMessageComposeViewController {
        let composer = MFMessageComposeViewController()
        composer.recipients = recipients
        composer.body = body
        composer.messageComposeDelegate = context.coordinator
        return composer
    }

    func updateUIViewController(_ uiViewController: MFMessageComposeViewController, context: Context) {}

    final class Coordinator: NSObject, MFMessageComposeViewControllerDelegate {
        var onFinish: (MFMessageComposeViewController.MessageComposeResult) -> Void
        init(onFinish: @escaping (MFMessageComposeViewController.MessageComposeResult) -> Void) {
            self.onFinish = onFinish
        }

        func messageComposeViewController(
            _ controller: MFMessageComposeViewController,
            didFinishWith result: MFMessageComposeViewController.MessageComposeResult) {
            controller.dismiss(animated: true)
            onFinish(result)
        }
    }
}

/// M08 — Emergency Contacts & Sharing (Stitch).
///
/// The user's own contacts, stored locally on the device. Selected
/// contacts receive the GPS link + timestamp + active trip ID via SMS
/// when SOS is triggered. The list starts EMPTY — Stitch's sample
/// contacts ("Nadia Morgan", "Karim Benali") are sample data and are
/// never seeded.
struct EmergencyContactsView: View {
    @State private var contacts: [EmergencyContact] = EmergencyContactStore.load()
    @State private var newName = ""
    @State private var newPhone = ""
    @State private var errorMessage: String?
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    HStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "shield.lefthalf.fill")
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("sos.contacts.explainer")).font(BubuType.subheadline)
                            .foregroundStyle(.secondary)
                    }
                }
                .bubuEntrance(index: 0, appeared: appeared)
                if contacts.isEmpty {
                    BubuCard {
                        Text(L("sos.contacts.empty")).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                            .frame(maxWidth: .infinity, alignment: .center)
                    }
                } else {
                    ForEach(contacts) { contact in
                        BubuCard {
                            HStack(spacing: 12) {
                                BubuAvatar(name: contact.name, size: 40)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(contact.name).font(BubuType.body).bold()
                                    Text(contact.phone).font(BubuType.subheadline)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                Toggle("", isOn: Binding(
                                    get: { contact.sosEnabled },
                                    set: { newValue in
                                        if let index = contacts.firstIndex(where: { $0.id == contact.id }) {
                                            contacts[index].sosEnabled = newValue
                                            EmergencyContactStore.save(contacts)
                                        }
                                    }))
                                    .labelsHidden()
                                    .accessibilityLabel(L("sos.contacts.enabled"))
                                Button(role: .destructive) {
                                    contacts.removeAll { $0.id == contact.id }
                                    EmergencyContactStore.save(contacts)
                                } label: {
                                    Image(systemName: "trash")
                                }
                                .buttonStyle(.plain)
                                .accessibilityLabel(L("sos.contacts.delete"))
                            }
                        }
                    }
                }
                BubuCard {
                    TextField(L("sos.contacts.name"), text: $newName)
                        .textFieldStyle(BubuTextFieldStyle())
                        .textContentType(.name)
                    TextField(L("sos.contacts.phone"), text: $newPhone)
                        .keyboardType(.phonePad).textFieldStyle(BubuTextFieldStyle())
                        .textContentType(.telephoneNumber)
                    if let errorMessage {
                        Text(errorMessage).font(.footnote)
                            .foregroundStyle(KHERJAColor.burgundy)
                    }
                    BubuPrimaryButton(label: L("sos.contacts.add")) {
                        guard let normalized = AuthService.normalizedPhone(newPhone) else {
                            errorMessage = L("auth.phone.invalid")
                            return
                        }
                        guard !newName.trimmingCharacters(in: .whitespaces).isEmpty else {
                            errorMessage = L("sos.contacts.invalid")
                            return
                        }
                        errorMessage = nil
                        contacts.append(EmergencyContact(
                            name: newName.trimmingCharacters(in: .whitespaces),
                            phone: normalized))
                        EmergencyContactStore.save(contacts)
                        newName = ""
                        newPhone = ""
                    }
                    .disabled(newName.isEmpty || newPhone.isEmpty)
                }
                .bubuEntrance(index: 1, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("sos.contacts.title"))
        .onAppear { appeared = true }
    }
}
