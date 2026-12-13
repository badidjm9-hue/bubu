import SwiftUI

// P58 Profile · P59 Edit profile · P55 Wallet · P56 Payment details · P63 Privacy & security.
// The passenger has NO wallet / balance / top-up backend: BUBU rides and deliveries are paid in cash, so the
// Wallet screen shows the real payment history (`GET /payments`) and an honest explainer — never an invented
// balance. Visual check: NOT VERIFIED (needs macOS).

// MARK: - P58 Profile

struct ProfileContent: View {
    let name: String
    let phone: String
    let rating: Double
    let ratingsCount: Int
    let unreadNotifications: Int
    let onSignOut: () -> Void
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @State private var showSignOut = false

    var body: some View {
        BubuScreen(title: L("profile.title"), showsBack: false) {
            OfflineBanner()
            VStack(spacing: 8) {
                BubuAvatar(name: name, size: 84)
                Text(name).font(BubuFont.font(size: 22, weight: 800, arabic: false)).foregroundColor(BubuColor.textPrimary)
                Text(phone).bubuText(.body, color: BubuColor.textSecondary)
                if ratingsCount > 0 {
                    HStack(spacing: 4) {
                        BubuLimeBadge("★ \(String(format: "%.1f", rating)) (\(ratingsCount))")
                    }
                }
            }
            .frame(maxWidth: .infinity)
            .bubuPopIn()
            VStack(spacing: 10) {
                menuLink("profile", L("profile.edit")) { EditProfileView() }
                menuLink("wallet", L("wallet.title")) { WalletView() }
                menuLink("payment", L("payment.methods_title")) { PaymentMethodsView() }
                menuLink("favorites", L("places.title")) { SavedPlacesView() }
                // BUBU AI account rows: absent when the deployment turns the feature off (not greyed out).
                if capabilities.capabilities.scheduledRidesVisible {
                    menuLink("schedule", L("ai.menu_scheduled")) { ScheduledRidesView(onAsk: { appState.openBubuChat = true }) }
                }
                if capabilities.capabilities.routinesVisible {
                    menuLink("history", L("ai.menu_routines")) { RoutinesView(onAsk: { appState.openBubuChat = true }) }
                }
                if capabilities.capabilities.aiEnabled {
                    menuLink("auto_awesome", L("ai.menu_memory")) { AIMemoryView() }
                }
                if capabilities.capabilities.meshAvailable {
                    menuLink("bluetooth_searching", L("mesh.hub.title")) { PassengerMeshHubView() }
                }
                menuLink("sos", L("sos.title")) { SOSView() }
                menuLink("contacts", L("sos.contacts.title")) { EmergencyContactsScreen() }
                menuLink("notifications", L("notifications.title"), badge: unreadNotifications) { NotificationsView() }
                menuLink("support", L("support.title")) { SupportView() }
                menuLink("security", L("privacy.title")) { PrivacySecurityView() }
                menuLink("settings", L("settings.title")) { SettingsView() }
                if LaunchConfig.offline {
                    menuLink("offline", L("sync.title")) { PendingSyncListView() }
                }
            }
            BubuButton(L("settings.sign_out"), style: .destructive) { showSignOut = true }
        }
        .bubuDialog(isPresented: $showSignOut, title: L("settings.sign_out"), message: L("settings.sign_out_confirm"),
                    icon: "logout", confirmTitle: L("settings.sign_out"), dismissTitle: L("common.cancel"),
                    destructive: true, onConfirm: onSignOut)
    }

    private func menuLink<Destination: View>(_ icon: String, _ title: String, badge: Int = 0,
                                             @ViewBuilder destination: @escaping () -> Destination) -> some View {
        NavigationLink {
            destination()
        } label: {
            // Violet board "Profil" row: white card, glass orb, bold title, muted chevron.
            HStack(spacing: 12) {
                BubuOrb(icon: icon)
                Text(title).bubuText(.label)
                Spacer()
                if badge > 0 { BubuLimeBadge("\(badge)", pops: false) }
                BubuIcon("chevron_right", size: 16, tint: BubuColor.textSecondary, mirror: true)
            }
            .padding(10)
            .frame(maxWidth: .infinity)
            .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
            .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
        }
        .buttonStyle(BubuPressStyle())
    }
}

struct ProfileView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var supportVM = SupportViewModel()

    var body: some View {
        ProfileContent(
            name: appState.currentUser?.fullName ?? "",
            phone: appState.currentUser?.phone ?? "",
            rating: appState.currentUser?.rating ?? 0,
            ratingsCount: appState.currentUser?.ratingsCount ?? 0,
            unreadNotifications: supportVM.unreadCount,
            onSignOut: { appState.signOut() })
        .task { await supportVM.refreshNotifications() }
    }
}

// MARK: - P59 Edit profile

struct EditProfileView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var email = ""
    @State private var isSaving = false
    @State private var errorMessage: String?
    @State private var saved = false
    @ObservedObject private var monitor = NetworkMonitor.shared

    var body: some View {
        BubuScreen(title: L("profile.edit")) {
            OfflineBanner()
            BubuAvatar(name: name, size: 96).frame(maxWidth: .infinity)
            GlassCard(strong: true) {
                VStack(spacing: 14) {
                    BubuTextField(L("auth.profile.name"), text: $name, label: L("auth.profile.name"),
                                  leadingIcon: "profile", contentType: .name)
                    BubuTextField(L("auth.profile.email"), text: $email, label: L("auth.profile.email"),
                                  leadingIcon: "document", keyboard: .emailAddress, contentType: .emailAddress,
                                  noAutocapitalization: true)
                    HStack {
                        BubuIcon("phone", size: 22)
                        Text(appState.currentUser?.phone ?? "").bubuText(.body, color: BubuColor.textSecondary)
                        Spacer()
                    }
                }
            }
            // Women-driver option (backend v3): optional self-declared gender. Shown only when the
            // deployment offers it; sent only once the user answers.
            if capabilities.capabilities.womenOptionAvailable {
                GenderPickerCard(selected: appState.currentUser?.gender) { chosen in
                    Task { await saveGender(chosen) }
                }
            }
            if let errorMessage = errorMessage {
                BubuNoticeBanner(text: errorMessage, status: .danger, icon: "error_circle")
            }
            if saved {
                BubuNoticeBanner(text: L("profile.saved"), status: .success, icon: "check")
            }
        }
        .bubuFooter {
            BubuButton(L("places.save"), enabled: !name.trimmingCharacters(in: .whitespaces).isEmpty && monitor.isOnline,
                       loading: isSaving, action: save)
        }
        .onAppear {
            name = appState.currentUser?.fullName ?? ""
            email = appState.currentUser?.email ?? ""
        }
    }

    private func save() {
        guard var user = appState.currentUser else { return }
        user.fullName = name.trimmingCharacters(in: .whitespaces)
        user.email = email.trimmingCharacters(in: .whitespaces).isEmpty ? nil : email
        isSaving = true
        errorMessage = nil
        Task {
            do {
                let updated = try await APIClient.shared.updateProfile(user)
                appState.currentUser = updated
                saved = true
            } catch {
                errorMessage = error.localizedDescription
            }
            isSaving = false
        }
    }

    private func saveGender(_ gender: Gender) async {
        guard appState.currentUser?.gender != gender else { return }
        if let updated = try? await APIClient.shared.updateGender(gender) {
            appState.currentUser = updated
        }
    }
}

// MARK: - P55 Wallet (real payment history, no balance)

enum PaymentsLoadState {
    case loading
    case loaded([Transaction])
    case failed(String)
}

struct WalletContent: View {
    let state: PaymentsLoadState
    let onRetry: () -> Void
    /// false when the wallet is a tab root (keeps the floating tab bar visible).
    var showsBack: Bool = true

    var body: some View {
        BubuScreen(title: L("wallet.title"), showsBack: showsBack) {
            OfflineBanner()
            // Honest hero: the payment method, never a balance.
            // Violet board "Portefeuille": violet glass method card, cash row with a lime check, card row "soon".
            BubuVioletCard {
                Text(L("wallet.pay_with")).bubuText(.bodySm, color: BubuOnVioletSoft)
                Text(L("payment.cash"))
                    .font(BubuFont.font(size: 30, weight: 800, arabic: false))
                    .foregroundColor(.white)
                Text(L("wallet.explainer_body")).bubuText(.caption, color: BubuOnVioletSoft)
            }
            .bubuEnter(0)
            methodRow(icon: "wallet", title: L("payment.cash"), subtitle: nil, on: true).bubuEnter(1)
            methodRow(icon: "payment", title: L("payment.digital"), subtitle: L("payment.digital_placeholder"), on: false)
                .opacity(0.6)
                .bubuEnter(2)
            Text(L("wallet.recent").uppercased())
                .font(BubuFont.font(size: 11, weight: 600, arabic: false))
                .tracking(0.5)
                .foregroundColor(BubuColor.textSecondary)
                .padding(.top, 4)
            switch state {
            case .loading:
                SkeletonList(count: 3)
            case .failed(let message):
                ErrorState(title: L("wallet.error_title"), message: message,
                           retryTitle: L("common.retry"), onRetry: onRetry)
            case .loaded(let transactions):
                if transactions.isEmpty {
                    EmptyState(title: L("payments.empty"), message: L("wallet.empty_body"), illustration: "money_cash")
                } else {
                    ForEach(transactions) { transaction in
                        row(transaction)
                    }
                }
            }
        }
    }

    @ViewBuilder private func row(_ transaction: Transaction) -> some View {
        let title = (transaction.description?.isEmpty == false ? transaction.description : nil)
            ?? transaction.kind.replacingOccurrences(of: "_", with: " ").capitalized
        let subtitle = transaction.createdAt.map { formatDate($0, dateStyle: .medium, timeStyle: .short) }
        if let paymentId = transaction.paymentId {
            NavigationLink {
                ReceiptView(paymentId: paymentId)
            } label: {
                transactionRow(title, subtitle, transaction.amountDZD, showChevron: true)
            }
            .buttonStyle(BubuPressStyle())
        } else {
            transactionRow(title, subtitle, transaction.amountDZD, showChevron: false)
        }
    }

    private func methodRow(icon: String, title: String, subtitle: String?, on: Bool) -> some View {
        HStack(spacing: 10) {
            BubuOrb(icon: icon, on: on)
            VStack(alignment: .leading, spacing: 0) {
                Text(title).bubuText(.label)
                if let subtitle = subtitle { Text(subtitle).bubuText(.caption, color: BubuColor.textSecondary) }
            }
            Spacer()
            if on { BubuLimeBadge("✓") }
        }
        .padding(12)
        .background(RoundedRectangle(cornerRadius: 22, style: .continuous).fill(Color.white))
        .shadow(color: BubuColor.shadowNavy.opacity(0.08), radius: 11, x: 0, y: 8)
    }

    private func transactionRow(_ title: String, _ subtitle: String?, _ amount: Int, showChevron: Bool) -> some View {
        GlassListRow(title: title, subtitle: subtitle, icon: "receipt", showChevron: showChevron) {
            AmountPill(text: "-\(formatDZD(amount))", positive: false)
        }
    }
}

struct WalletView: View {
    var showsBack: Bool = true
    @State private var state: PaymentsLoadState = .loading

    var body: some View {
        WalletContent(state: state, onRetry: { Task { await load() } }, showsBack: showsBack)
            .task { await load() }
    }

    private func load() async {
        state = .loading
        do {
            state = .loaded(try await APIClient.shared.payments())
        } catch {
            state = .failed(error.localizedDescription)
        }
    }
}

// MARK: - P56 Payment methods / details

struct PaymentMethodsView: View {
    var body: some View {
        BubuScreen(title: L("payment.methods_title")) {
            GlassCard(strong: true) {
                HStack(spacing: 12) {
                    GlassIconTile("cash", size: BubuSize.iconTile)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("payment.cash")).bubuText(.label)
                        Text(L("payment.cash_hint")).bubuText(.caption)
                    }
                    Spacer()
                    StatusBadge(L("payment.default"), status: .success)
                }
            }
            GlassCard {
                HStack(spacing: 12) {
                    GlassIconTile("payment", size: BubuSize.iconTile)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("payment.digital")).bubuText(.label, color: BubuColor.textTertiary)
                        Text(L("payment.digital_placeholder")).bubuText(.caption)
                    }
                    Spacer()
                }
                .opacity(0.65)
            }
            BubuNoticeBanner(text: L("payment.methods_note"), status: .info, icon: "info")
            NavigationLink { WalletView() } label: {
                HStack(spacing: 10) {
                    BubuIcon("history", size: 22)
                    Text(L("wallet.recent")).bubuText(.button, color: BubuColor.navy)
                }
                .frame(maxWidth: .infinity, minHeight: 56)
                .glassSurface(Capsule())
            }
            .buttonStyle(BubuPressStyle())
        }
    }
}

// MARK: - P63 Privacy & security

struct PrivacySecurityView: View {
    @EnvironmentObject private var appState: AppState
    @State private var showSignOutAll = false
    @State private var isWorking = false

    var body: some View {
        BubuScreen(title: L("privacy.title")) {
            BubuNoticeBanner(text: L("privacy.intro"), status: .info, icon: "shield")
            link("privacy", L("legal.privacy_title")) { PrivacyPolicyView() }
            link("document", L("legal.terms_title")) { TermsView() }
            GlassListRow(title: L("privacy.sign_out_all"), subtitle: L("privacy.sign_out_all_sub"), icon: "logout",
                         showChevron: true, onTap: { showSignOutAll = true })
            link("trash", L("account.delete_title")) { DeleteAccountView() }
        }
        .bubuDialog(isPresented: $showSignOutAll, title: L("privacy.sign_out_all"),
                    message: L("privacy.sign_out_all_confirm"), icon: "logout",
                    confirmTitle: L("privacy.sign_out_all"), dismissTitle: L("common.cancel"), destructive: true) {
            Task {
                _ = try? await APIClient.shared.logout(allDevices: true)
                appState.signOut()
            }
        }
    }

    private func link<Destination: View>(_ icon: String, _ title: String,
                                         @ViewBuilder destination: @escaping () -> Destination) -> some View {
        NavigationLink {
            destination()
        } label: {
            HStack(spacing: 12) {
                GlassIconTile(icon, size: BubuSize.iconTileSm)
                Text(title).bubuText(.label)
                Spacer()
                BubuIcon("chevron_right", size: 18, mirror: true)
            }
            .padding(12)
            .frame(maxWidth: .infinity)
            .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
        }
        .buttonStyle(BubuPressStyle())
    }
}
