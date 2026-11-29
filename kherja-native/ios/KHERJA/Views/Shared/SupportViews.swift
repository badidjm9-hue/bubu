import SwiftUI

/// Help / support: open a ticket (subject, category, message) and see your
/// tickets with their status and replies. Tickets go to `POST /support/tickets`.
struct SupportView: View {
    /// The ride/parcel this ticket is about, when opened from a ride/parcel.
    var referenceId: UUID? = nil
    @StateObject private var vm = SupportViewModel()
    @State private var submitted = false

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            VStack(spacing: 12) {
                TextField(L("support.subject"), text: $vm.subject)
                    .textFieldStyle(.roundedBorder)
                Picker(L("support.category"), selection: $vm.category) {
                    ForEach(SupportTicket.Category.allCases) { category in
                        Text(L(category.labelKey)).tag(category)
                    }
                }
                .pickerStyle(.menu)
                TextField(L("support.message"), text: $vm.message, axis: .vertical)
                    .lineLimit(4...8).textFieldStyle(.roundedBorder)
                Button(L("support.submit")) {
                    Task {
                        submitted = await vm.submitTicket(referenceId: referenceId)
                    }
                }
                .kherjaPrimaryButton()
                .disabled(!vm.canSubmitTicket || !NetworkMonitor.shared.isOnline)
                if submitted {
                    Text(L("support.submitted")).font(.subheadline).foregroundStyle(.green)
                }
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
            }
            List(vm.tickets) { ticket in
                VStack(alignment: .leading, spacing: 4) {
                    Text(ticket.subject).font(.headline)
                    Text("\(L(ticket.category.labelKey)) · \(ticket.statusLabel)")
                        .font(.subheadline).foregroundStyle(.secondary)
                    ForEach(ticket.messages) { message in
                        Text("\(message.author == "admin" ? L("support.admin") : L("support.you")): \(message.message)")
                            .font(.subheadline)
                    }
                }
            }
            .listStyle(.plain)
        }
        .padding()
        .navigationTitle(L("support.title"))
        .task { await vm.refreshTickets() }
    }
}

/// Notifications list + settings toggles. In-app notifications come from
/// `GET /notifications`; tapping one marks it read (`POST
/// /notifications/{id}/read`). Push delivery is a server-side placeholder
/// (no APNs push is sent yet) — the toggles control in-app delivery.
struct NotificationsView: View {
    @StateObject private var vm = SupportViewModel()
    @EnvironmentObject private var settings: SettingsViewModel

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            Form {
                Section(L("settings.notifications")) {
                    Toggle(L("settings.notifications.enabled"), isOn: $settings.notificationsEnabled)
                    Toggle(L("notifications.ride_alerts"), isOn: $settings.rideAlertsEnabled)
                    Toggle(L("notifications.parcel_alerts"), isOn: $settings.parcelAlertsEnabled)
                    Toggle(L("notifications.promo"), isOn: $settings.promoNotificationsEnabled)
                }
                Section(header: HStack {
                    Text(L("notifications.title"))
                    Spacer()
                    if vm.unreadCount > 0 {
                        Text("\(vm.unreadCount)").font(.caption).bold()
                            .padding(.horizontal, 8).padding(.vertical, 2)
                            .background(KHERJAColor.burgundy, in: Capsule())
                            .foregroundStyle(.white)
                    }
                }) {
                    if vm.notifications.isEmpty {
                        Text(L("notifications.empty")).foregroundStyle(.secondary)
                    }
                    ForEach(vm.notifications) { notification in
                        Button {
                            Task { await vm.markRead(notification) }
                        } label: {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(notification.title).font(.headline)
                                    .foregroundStyle(notification.isRead ? .secondary : .primary)
                                Text(notification.body).font(.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                    }
                }
            }
        }
        .navigationTitle(L("notifications.title"))
        .task { await vm.refreshNotifications() }
        .refreshable { await vm.refreshNotifications() }
    }
}
