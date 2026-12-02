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
            NavigationLink(L("support.chat.title")) { SupportChatView() }
                .buttonStyle(.bordered)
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

/// Support chat (board, row 4): ticket messages as chat bubbles.
/// The backend has no live-chat endpoint — sending a message opens a
/// support ticket (`POST /support/tickets`) and the admin's replies
/// appear in this thread. Nothing here is faked as instant chat.
struct SupportChatView: View {
    @StateObject private var vm = SupportViewModel()
    @State private var draft = ""
    @State private var sending = false

    /// All ticket messages, oldest first, across the user's tickets.
    private var messages: [SupportMessage] {
        vm.tickets.flatMap { $0.messages }
            .sorted { ($0.createdAt ?? .distantPast) < ($1.createdAt ?? .distantPast) }
    }

    var body: some View {
        VStack(spacing: 0) {
            OfflineBanner()
            if messages.isEmpty {
                Text(L("support.chat.empty")).foregroundStyle(.secondary)
                    .multilineTextAlignment(.center).padding()
                Spacer()
            } else {
                ScrollView {
                    VStack(spacing: 8) {
                        ForEach(messages.indices, id: \.self) { index in
                            let message = messages[index]
                            let isAdmin = message.author == "admin"
                            HStack {
                                if !isAdmin { Spacer() }
                                Text(message.message)
                                    .font(.subheadline)
                                    .padding(10)
                                    .background(isAdmin ? KHERJAColor.lightGray
                                                        : KHERJAColor.royalBlue,
                                                in: RoundedRectangle(cornerRadius: 14))
                                    .foregroundStyle(isAdmin ? .primary : .white)
                                if isAdmin { Spacer() }
                            }
                        }
                    }
                    .padding()
                }
            }
            Text(L("support.chat.hint")).font(.footnote)
                .foregroundStyle(.secondary).multilineTextAlignment(.center)
                .padding(.horizontal)
            HStack(spacing: 8) {
                TextField(L("support.chat.placeholder"), text: $draft, axis: .vertical)
                    .lineLimit(1...4).textFieldStyle(.roundedBorder)
                    .disabled(sending || !NetworkMonitor.shared.isOnline)
                // Paper Plane Send port (UI Moments): the plane flies off
                // when the message sends.
                BubuPaperPlaneSendButton {
                    let text = draft.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !text.isEmpty else { return }
                    sending = true
                    draft = ""
                    Task {
                        vm.subject = String(text.prefix(40))
                        vm.category = .other
                        vm.message = text
                        _ = await vm.submitTicket()
                        vm.subject = ""; vm.message = ""
                        sending = false
                        await vm.refreshTickets()
                    }
                }
                .opacity(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? 0.5 : 1)
                .disabled(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
            .padding()
        }
        .navigationTitle(L("support.chat.title"))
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
                    // Bell Toggle port (UI Moments): the bell rings on change.
                    Toggle(L("notifications.ride_alerts"), isOn: $settings.rideAlertsEnabled)
                        .toggleStyle(BubuBellToggleStyle())
                    Toggle(L("notifications.parcel_alerts"), isOn: $settings.parcelAlertsEnabled)
                    // Bloom Toggle port (UI Moments): petals bloom on enable.
                    Toggle(L("notifications.promo"), isOn: $settings.promoNotificationsEnabled)
                        .toggleStyle(BubuBloomToggleStyle())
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
