import SwiftUI

// P61 Help & support · X12 Support tickets (list + thread) · P57 Notifications. NOT VERIFIED (needs macOS).

struct SupportView: View {
    var referenceId: UUID? = nil
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @StateObject private var vm = SupportViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var submitted = false
    @State private var selectedTicket: UUID?

    var body: some View {
        BubuScreen(title: L("support.title")) {
            OfflineBanner()
            // "Ask BUBU AI": passenger app only, and only when the server says bubu_ai == true.
            if AppFlavor.current == .passenger && capabilities.capabilities.aiEnabled {
                GlassListRow(title: L("ai.fab"), subtitle: L("ai.subtitle"), icon: "auto_awesome", showChevron: true,
                             onTap: { appState.openBubuChat = true })
            }
            // Violet board "Aide et support": the live-chat entry is a violet glass card with a white orb.
            NavigationLink { SupportChatView() } label: {
                HStack(spacing: 12) {
                    BubuOrb(icon: "chat")
                    Text(L("support.chat.title")).bubuText(.label, color: .white)
                    Spacer()
                    BubuIcon("chevron_right", size: 16, tint: BubuOnVioletSoft, mirror: true)
                }
                .padding(14).frame(maxWidth: .infinity)
                .bubuVioletGlass(RoundedRectangle(cornerRadius: 22, style: .continuous))
            }
            .buttonStyle(BubuPressStyle())
            .bubuEnter(0)
            BubuCapsLabel(L("support.subject"))
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 12) {
                    BubuTextField(L("support.subject"), text: $vm.subject, label: L("support.subject"))
                    Menu {
                        ForEach(SupportTicket.Category.allCases) { category in
                            Button(L(category.labelKey)) { vm.category = category }
                        }
                    } label: {
                        HStack {
                            Text(L(vm.category.labelKey)).bubuText(.body)
                            Spacer()
                            BubuIcon("chevron_right", size: 16)
                        }
                        .padding(.horizontal, 16).frame(minHeight: 52)
                        .background(RoundedRectangle(cornerRadius: BubuRadius.input, style: .continuous).fill(Color.white.opacity(0.78)))
                    }
                    .accessibilityLabel(L("support.category"))
                    BubuTextField(L("support.message"), text: $vm.message, label: L("support.message"), multiline: true)
                    BubuButton(L("support.submit"), enabled: vm.canSubmitTicket && monitor.isOnline) {
                        Task { submitted = await vm.submitTicket(referenceId: referenceId) }
                    }
                    if submitted { BubuNoticeBanner(text: L("support.submitted"), status: .success, icon: "check") }
                    if let error = vm.errorMessage { BubuNoticeBanner(text: error, status: .danger, icon: "error_circle") }
                }
            }
            BubuCapsLabel(L("support.tickets"))
            if vm.tickets.isEmpty {
                EmptyState(title: L("support.no_tickets"), illustration: "empty_box")
            }
            ForEach(Array(vm.tickets.enumerated()), id: \.element.id) { index, ticket in
                GlassListRow(title: ticket.subject, subtitle: "\(L(ticket.category.labelKey)) · \(ticket.statusLabel)",
                             icon: "support", showChevron: true, onTap: { selectedTicket = ticket.id })
                    .bubuEnter(index)
            }
        }
        .navigationDestination(item: $selectedTicket) { id in
            if let ticket = vm.tickets.first(where: { $0.id == id }) { SupportTicketThreadView(ticket: ticket) }
        }
        .task { await vm.refreshTickets() }
    }
}

struct SupportTicketThreadView: View {
    let ticket: SupportTicket

    var body: some View {
        BubuScreen(title: ticket.subject) {
            StatusBadge(ticket.statusLabel, status: .info)
            ForEach(ticket.messages) { message in
                let isAdmin = message.author == "admin"
                GlassCard(strong: !isAdmin, padding: 12) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(isAdmin ? L("support.admin") : L("support.you")).bubuText(.caption)
                        Text(message.message).bubuText(.body)
                    }
                }
            }
            Text(L("support.thread_note")).bubuText(.caption)
        }
    }
}

struct SupportChatView: View {
    @StateObject private var vm = SupportViewModel()
    @State private var draft = ""
    @State private var sending = false
    @ObservedObject private var monitor = NetworkMonitor.shared

    private var messages: [SupportMessage] {
        vm.tickets.flatMap { $0.messages }.sorted { ($0.createdAt ?? .distantPast) < ($1.createdAt ?? .distantPast) }
    }

    var body: some View {
        BubuScreen(title: L("support.chat.title")) {
            OfflineBanner()
            if messages.isEmpty { EmptyState(title: L("support.chat.empty"), illustration: "empty_box") }
            ForEach(messages.indices, id: \.self) { index in
                let message = messages[index]
                let isAdmin = message.author == "admin"
                HStack {
                    if !isAdmin { Spacer(minLength: 40) }
                    let bubble = UnevenRoundedRectangle(topLeadingRadius: 20, bottomLeadingRadius: isAdmin ? 6 : 20,
                                                        bottomTrailingRadius: isAdmin ? 20 : 6, topTrailingRadius: 20,
                                                        style: .continuous)
                    Text(message.message)
                        .bubuText(.body, color: isAdmin ? BubuColor.textPrimary : .white)
                        .padding(12)
                        .background {
                            if isAdmin { Color.clear.glassSurface(bubble) } else { Color.clear.bubuVioletGlass(bubble, glow: false) }
                        }
                    if isAdmin { Spacer(minLength: 40) }
                }
            }
            Text(L("support.chat.hint")).bubuText(.caption)
        }
        .bubuFooter {
            HStack(spacing: 8) {
                BubuTextField(L("support.chat.placeholder"), text: $draft, enabled: !sending && monitor.isOnline)
                GlassIconButton("chat", size: 52, accessibilityText: L("support.chat.send")) { send() }
            }
        }
        .task { await vm.refreshTickets() }
    }

    private func send() {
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
}

struct NotificationsView: View {
    @StateObject private var vm = SupportViewModel()
    @EnvironmentObject private var settings: SettingsViewModel
    @EnvironmentObject private var appState: AppState

    var body: some View {
        BubuScreen(title: L("notifications.title")) {
            OfflineBanner()
            GlassCard {
                VStack(spacing: 4) {
                    Toggle(isOn: $settings.notificationsEnabled) { Text(L("settings.notifications.enabled")).bubuText(.label) }
                    Toggle(isOn: $settings.rideAlertsEnabled) { Text(L("notifications.ride_alerts")).bubuText(.label) }
                    Toggle(isOn: $settings.parcelAlertsEnabled) { Text(L("notifications.parcel_alerts")).bubuText(.label) }
                }
                .tint(BubuColor.navy)
            }
            if vm.notifications.isEmpty {
                EmptyState(title: L("notifications.empty"), illustration: "empty_box")
            }
            ForEach(Array(vm.notifications.enumerated()), id: \.element.id) { index, notification in
                // BUBU AI types (AI_CONTRACT_V1 section 8) get their own icon; a tap marks read and OPENS the related list.
                // A notification never books or accepts anything.
                // Violet board: unread = white glass + violet orb + lime dot; read = white card + glass orb.
                let unread = !notification.isRead
                let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
                Button(action: {
                    Task { await vm.markRead(notification) }
                    open(notification)
                }) {
                    HStack(spacing: 10) {
                        BubuOrb(icon: AINotifications.isAIType(notification.type) ? AINotifications.icon(notification.type)
                                : (CommissionNotifications.isCommissionType(notification.type)
                                   ? CommissionNotifications.icon(notification.type) : "notifications"),
                                on: unread)
                        VStack(alignment: .leading, spacing: 0) {
                            Text(notification.title).bubuText(.label).lineLimit(1)
                            Text(notification.body).bubuText(.caption, color: BubuColor.textSecondary).lineLimit(2)
                        }
                        Spacer(minLength: 6)
                        if unread { Circle().fill(BubuLime).frame(width: 9, height: 9).bubuPop() }
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background {
                        if unread {
                            Color.clear.glassSurface(shape)
                        } else {
                            shape.fill(Color.white).shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
                        }
                    }
                }
                .buttonStyle(BubuPressStyle())
                .bubuEnter(index)
            }
        }
        .task { await vm.refreshNotifications() }
    }

    /// Routes an AI notification to its list through the same deep-link path the tab views already handle.
    private func open(_ n: AppNotification) {
        var ids: [String: String] = [:]
        for (key, value) in n.data ?? [:] {
            if case .string(let s) = value { ids[key] = s }
        }
        // Commission payments (driver app): opens the payment / pay screen; never pays or approves anything.
        if CommissionNotifications.isCommissionType(n.type) {
            if AppFlavor.current == .driver { appState.pendingDeepLink = CommissionNotifications.deepLink(type: n.type, data: ids) }
            return
        }
        guard AINotifications.isAIType(n.type) else { return }
        switch AINotifications.route(type: n.type, data: ids, driver: AppFlavor.current == .driver) {
        case .scheduledRide(let id): appState.pendingDeepLink = .scheduled(id)
        case .routine: appState.pendingDeepLink = .routines
        case .driverProposals: appState.pendingDeepLink = .driverTomorrow
        case .driverAccepted: appState.pendingDeepLink = .driverAccepted
        case .none: break
        }
    }
}
