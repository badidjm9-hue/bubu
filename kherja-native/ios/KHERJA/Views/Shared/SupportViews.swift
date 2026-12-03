import SwiftUI

/// Help / support: open a ticket (subject, category, message) and see your
/// tickets with their status and replies. Tickets go to `POST /support/tickets`.
struct SupportView: View {
    /// The ride/parcel this ticket is about, when opened from a ride/parcel.
    var referenceId: UUID? = nil
    @EnvironmentObject private var appState: AppState
    @StateObject private var vm = SupportViewModel()
    @State private var submitted = false
    /// Stitch P62 FAQ: which topic is expanded (nil = none).
    @State private var expandedFAQ: String? = nil

    /// Stitch P62 FAQ topics, each with its real answer (no dead rows).
    private var faqTopics: [(key: String, question: String, answer: String)] {
        [
            ("fare", L("support.faq.fare_q"), L("support.faq.fare_a")),
            ("pin", L("support.faq.pin_q"), L("support.faq.pin_a")),
            ("lost", L("support.faq.lost_q"), L("support.faq.lost_a")),
        ]
    }

    var body: some View {
        // ScrollView (was a fixed VStack + inner ticket ScrollView): the
        // added FAQ section makes the whole screen taller than small
        // phones, so everything scrolls together instead of clipping.
        ScrollView {
            VStack(spacing: 16) {
                OfflineBanner()
            // Stitch P62: "Start Live Support Chat" opens the REAL BUBU
            // chat (BubuChatView via appState.openBubuChat) — the live
            // chat surface, not a fake chat screen.
            BubuPrimaryButton(label: L("support.live_chat")) {
                appState.openBubuChat = true
            }
            NavigationLink(L("support.chat.title")) { SupportChatView() }
                .buttonStyle(BubuSecondaryButtonStyle())
            // Stitch P62 FAQ: expandable topics with real text.
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                BubuSectionHeader(text: L("support.faq.title"))
                ForEach(faqTopics, id: \.key) { topic in
                    BubuCard {
                        VStack(alignment: .leading, spacing: 6) {
                            Button {
                                withAnimation { expandedFAQ = expandedFAQ == topic.key ? nil : topic.key }
                            } label: {
                                HStack {
                                    Text(topic.question).font(BubuType.section)
                                        .multilineTextAlignment(.leading)
                                    Spacer()
                                    Image(systemName: expandedFAQ == topic.key ? "chevron.up" : "chevron.down")
                                        .foregroundStyle(.secondary)
                                }
                            }
                            .buttonStyle(.plain)
                            if expandedFAQ == topic.key {
                                Text(topic.answer)
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
            }
            VStack(spacing: 12) {
                TextField(L("support.subject"), text: $vm.subject)
                    .textFieldStyle(BubuTextFieldStyle())
                Picker(L("support.category"), selection: $vm.category) {
                    ForEach(SupportTicket.Category.allCases) { category in
                        Text(L(category.labelKey)).tag(category)
                    }
                }
                .pickerStyle(.menu)
                TextField(L("support.message"), text: $vm.message, axis: .vertical)
                    .lineLimit(4...8).textFieldStyle(BubuTextFieldStyle())
                BubuPrimaryButton(label: L("support.submit"),
                                  action: { Task { submitted = await vm.submitTicket(referenceId: referenceId) } },
                                  isEnabled: vm.canSubmitTicket && NetworkMonitor.shared.isOnline)
                if submitted {
                    Text(L("support.submitted")).font(.subheadline).foregroundStyle(KHERJAColor.success)
                }
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
            }
            .padding().bubuFormCard()
            VStack(spacing: BubuSpacing.cardGap) {
                ForEach(vm.tickets) { ticket in
                        BubuCard {
                            VStack(alignment: .leading, spacing: 4) {
                                HStack {
                                    Text(ticket.subject).font(BubuType.section)
                                    Spacer()
                                    BubuStatusPill(text: ticket.statusLabel,
                                                   color: ticket.status == "resolved" || ticket.status == "closed" ? KHERJAColor.success : KHERJAColor.warning)
                                }
                                Text(L(ticket.category.labelKey))
                                    .font(BubuType.subheadline).foregroundStyle(.secondary)
                                ForEach(ticket.messages) { message in
                                    Text("\(message.author == "admin" ? L("support.admin") : L("support.you")): \(message.message)")
                                        .font(BubuType.subheadline)
                                }
                            }
                        }
                    }
                }
            }
        }
        .padding(BubuSpacing.screen)
        .bubuScreenBackground()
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
                        ForEach(Array(messages.enumerated()), id: \.offset) { _, message in
                            let isAdmin = message.author == "admin"
                            HStack {
                                if !isAdmin { Spacer() }
                                Text(message.message)
                                    .font(.subheadline)
                                    .padding(10)
                                    .background(isAdmin ? KHERJAColor.softBlue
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
                    .lineLimit(1...4).textFieldStyle(BubuTextFieldStyle())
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
        .bubuScreenBackground()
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
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuSectionHeader(text: L("settings.notifications"))
                BubuCard {
                    VStack(spacing: 12) {
                        Toggle(L("settings.notifications.enabled"), isOn: $settings.notificationsEnabled)
                        Divider()
                        // Bell Toggle port (UI Moments): the bell rings on change.
                        Toggle(L("notifications.ride_alerts"), isOn: $settings.rideAlertsEnabled)
                            .toggleStyle(BubuBellToggleStyle())
                        Divider()
                        Toggle(L("notifications.parcel_alerts"), isOn: $settings.parcelAlertsEnabled)
                        Divider()
                        // Bloom Toggle port (UI Moments): petals bloom on enable.
                        Toggle(L("notifications.promo"), isOn: $settings.promoNotificationsEnabled)
                            .toggleStyle(BubuBloomToggleStyle())
                    }
                }
                HStack {
                    BubuSectionHeader(text: L("notifications.title"))
                    Spacer()
                    if vm.unreadCount > 0 {
                        Text("\(vm.unreadCount)").font(.caption).bold()
                            .padding(.horizontal, 8).padding(.vertical, 2)
                            .background(KHERJAColor.burgundy, in: Capsule())
                            .foregroundStyle(.white)
                    }
                }
                if vm.notifications.isEmpty {
                    Text(L("notifications.empty")).foregroundStyle(.secondary)
                }
                ForEach(vm.notifications) { notification in
                    Button {
                        Task { await vm.markRead(notification) }
                    } label: {
                        BubuCard {
                            VStack(alignment: .leading, spacing: 2) {
                                Text(notification.title).font(BubuType.section)
                                    .foregroundStyle(notification.isRead ? .secondary : .primary)
                                Text(notification.body).font(BubuType.subheadline)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                    .buttonStyle(.plain)
                }
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("notifications.title"))
        .task { await vm.refreshNotifications() }
        .refreshable { await vm.refreshNotifications() }
    }
}
