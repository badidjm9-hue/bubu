import SwiftUI
import UIKit

// Driver wallet (design/WALLET_V3.md, DRIVER_PAGES_V3.md section 3): home, top-up, top-up history and status, transactions,
// dashboard card and blocked notice. iOS twin of android .../stage/Wallet.kt + WalletRoutes.kt.
// Every number comes from the server (WalletViewModel). The per-ride fee amount is written nowhere in these screens.
// NOT VERIFIED (needs macOS): never compiled against the iOS SDK nor rendered here.

// MARK: - Helpers

enum WalletText {
    /// Language the plural keys are picked for (the strings themselves come from L(), which follows the same bundle language).
    static var language: String { Bundle.main.preferredLocalizations.first ?? "en" }

    static func ridesLeft(_ n: Int) -> String {
        String(format: L(WalletRides.key("dp.rides_left", n: n, lang: language)), n)
    }

    static func rides(_ n: Int) -> String {
        String(format: L(WalletRides.key("dp.rides_n", n: n, lang: language)), n)
    }

    static func methodName(_ method: String) -> String {
        L(method == "flexy" ? "dp.method_flexy" : "dp.method_baridi")
    }

    /// "+625 DA" / "-31 DA" with the number kept left-to-right inside Arabic text.
    static func signedMoney(_ v: Double) -> String {
        let n = Int(v.rounded())
        let sign = n > 0 ? "+" : (n < 0 ? "-" : "")
        let f = NumberFormatter()
        f.numberStyle = .decimal
        f.locale = .current
        f.maximumFractionDigits = 0
        let digits = f.string(from: NSNumber(value: abs(n))) ?? "\(abs(n))"
        return "\u{2066}" + sign + digits + "\u{2069} DA"
    }
}

/// Shows `content` when there is a value (also while it refreshes), else a skeleton / error / offline state with a retry.
struct WalletPhaseBody<Content: View>: View {
    let load: WalletLoad
    let hasValue: Bool
    let retry: () -> Void
    private let content: Content

    init(load: WalletLoad, hasValue: Bool, retry: @escaping () -> Void, @ViewBuilder content: () -> Content) {
        self.load = load
        self.hasValue = hasValue
        self.retry = retry
        self.content = content()
    }

    var body: some View {
        if hasValue {
            content
        } else {
            switch load {
            case .loading:
                SkeletonList(count: 3)
            case .offline:
                ErrorState(title: L("dp.err_offline"), message: L("dp.err_offline_body"), retryTitle: L("dp.retry"), onRetry: retry)
            case .failed, .loaded:
                ErrorState(title: L("dp.err_generic"), message: L("dp.err_generic_body"), retryTitle: L("dp.retry"), onRetry: retry)
            }
        }
    }
}

/// One tappable row of the wallet (payment methods, my top-ups).
private struct WalletLinkRow: View {
    let title: String
    let icon: String
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
        Button(action: action) {
            HStack(spacing: 12) {
                BubuIcon(icon, size: 22, tint: BubuColor.electric)
                Text(title).stageLabel().frame(maxWidth: .infinity, alignment: .leading)
                BubuIcon("chevron_right", size: 22, tint: BubuColor.textSecondary, mirror: true)
            }
            .padding(.horizontal, 16)
            .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
            .background(shape.fill(BubuColor.tint))
            .overlay(shape.strokeBorder(BubuColor.lavender, lineWidth: 1))
            .contentShape(shape)
        }
        .buttonStyle(BubuPressStyle())
    }
}

private struct WalletHairline: View {
    var body: some View { Rectangle().fill(BubuColor.lavender).frame(height: 1) }
}

private struct WalletTxRow: View {
    let line: WalletLedgerLine

    var body: some View {
        let plus = line.amountDZD >= 0
        HStack(spacing: 12) {
            ZStack {
                Circle().fill(plus ? BubuColor.lavender : BubuColor.tint)
                BubuIcon(plus ? "add" : "remove", size: 20, tint: plus ? BubuColor.electric : BubuColor.stageDeep)
            }
            .frame(width: 40, height: 40)
            VStack(alignment: .leading, spacing: 0) {
                Text(L(line.titleKey)).stageLabel()
                let d = WalletLedgerLogic.shortDate(line.createdAt)
                if !d.isEmpty { Text(d).stageLabel(BubuColor.textSecondary, size: 14, weight: 500) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            Text(WalletText.signedMoney(line.amountDZD))
                .monospacedDigit()
                .stageLabel(plus ? BubuColor.success : BubuColor.ink, weight: 700)
                .lineLimit(1)
        }
        .frame(minHeight: 56)
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Blocked notice (wallet, dashboard, requests)

/// The driver cannot go online until a top-up is approved. `onTopUp` leads to the wallet / the top-up page.
struct WalletBlockedNotice: View {
    let onTopUp: () -> Void

    var body: some View {
        StageNotice(text: L("dp.blocked_msg"), danger: true, icon: "warning", actionTitle: L("dp.top_up"), action: onTopUp)
    }
}

/// The dashboard wallet card (replaces the weekly commission tile): balance, rides left and the compact Recharger.
struct WalletDashCard: View {
    let summary: WalletSummary?
    let onOpen: () -> Void
    let onTopUp: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        HStack(spacing: 12) {
            Button(action: onOpen) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("dp.wallet_card")).stageLabel(weight: 700).lineLimit(1)
                    if let s = summary {
                        Text(formatDZD(s.balanceDZD))
                            .monospacedDigit()
                            .font(BubuFont.font(size: 22, weight: 700, arabic: false))
                            .foregroundColor(BubuColor.electric)
                            .lineLimit(1)
                        Text(WalletText.ridesLeft(s.ridesLeft)).stageLabel(BubuColor.textSecondary, size: 14, weight: 500)
                    } else {
                        Text(L("dp.dash")).font(BubuFont.font(size: 22, weight: 700, arabic: false)).foregroundColor(BubuColor.electric)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
            }
            .buttonStyle(BubuPressStyle())
            .accessibilityLabel(L("dp.wallet_card"))
            StageLimeButton(title: L("dp.top_up"), action: onTopUp)
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, minHeight: 76)
        .background(shape.fill(BubuColor.lavender))
    }
}

// MARK: - Home

enum WalletRoute: Hashable {
    case topup, topups, transactions
}

struct DriverWalletView: View {
    @StateObject private var wallet = WalletViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @State private var route: WalletRoute?

    var body: some View {
        StagePage(title: L("dp.wallet_title"), eyebrow: L("dp.wallet_eyebrow"), onBack: { dismiss() },
                  offline: !monitor.isOnline) {
            WalletPhaseBody(load: wallet.summaryLoad, hasValue: wallet.summary != nil, retry: { Task { await wallet.loadAll() } }) {
                let s = wallet.summary ?? WalletSummary()
                BalanceCard(summary: s, onTopUp: { route = .topup }).bubuEnter(0)
                if s.blocked {
                    WalletBlockedNotice(onTopUp: { route = .topup }).bubuEnter(1)
                }
                if s.pendingTopupDZD > 0 {
                    pendingNotice(s.pendingTopupDZD).bubuEnter(1)
                }
                WalletLinkRow(title: L("dp.pay_methods"), icon: "payments", action: { route = .topup }).bubuEnter(2)
                WalletLinkRow(title: L("dp.my_topups"), icon: "history", action: { route = .topups }).bubuEnter(3)
                history.bubuEnter(4)
            }
        }
        .task { await wallet.loadAll() }
        .refreshable { await wallet.loadAll() }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .topup: WalletTopUpView(wallet: wallet)
            case .topups: WalletTopupsView(wallet: wallet)
            case .transactions: WalletTransactionsView(wallet: wallet)
            }
        }
    }

    private func pendingNotice(_ amount: Double) -> some View {
        let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
        return Button(action: { route = .topups }) {
            HStack(spacing: 12) {
                BubuIcon("hourglass_top", size: 22, tint: BubuColor.onWarningSoft)
                Text(String(format: L("dp.pending_amount"), formatDZD(amount)))
                    .stageLabel(BubuColor.onWarningSoft)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(14)
            .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
            .background(shape.fill(BubuColor.warningSoft))
            .contentShape(shape)
        }
        .buttonStyle(BubuPressStyle())
    }

    @ViewBuilder private var history: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                StageHeading(L("dp.history"))
                if !wallet.ledger.isEmpty {
                    Button(action: { route = .transactions }) {
                        Text(L("dp.see_all"))
                            .stageLabel(BubuColor.electric, weight: 700)
                            .frame(minHeight: 48)
                    }
                    .buttonStyle(BubuPressStyle())
                }
            }
            if wallet.ledgerLoad == .loading && wallet.ledger.isEmpty {
                SkeletonList(count: 2)
            } else if wallet.ledger.isEmpty {
                Text(wallet.ledgerLoad == .loaded ? L("dp.history_empty") : L("dp.history_failed"))
                    .stageBody(BubuColor.textSecondary)
            } else {
                StageCard(tint: false) {
                    ForEach(Array(wallet.ledger.prefix(3).enumerated()), id: \.element.id) { index, line in
                        if index > 0 { WalletHairline() }
                        WalletTxRow(line: line)
                    }
                }
            }
        }
    }
}

private struct BalanceCard: View {
    let summary: WalletSummary
    let onTopUp: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 28, style: .continuous)
        VStack(alignment: .leading, spacing: 6) {
            Text(L("dp.balance")).stageLabel(BubuColor.lilac, weight: 500)
            BubuCountUpText(text: formatDZD(summary.balanceDZD), style: .displayLg, color: .white, fontSize: 42)
                .lineLimit(1)
                .minimumScaleFactor(0.6)
            HStack(spacing: 12) {
                Text(WalletText.ridesLeft(summary.ridesLeft))
                    .stageLabel(.white)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Capsule().fill(Color.white.opacity(0.16)))
                StageLimeButton(title: L("dp.top_up"), action: onTopUp)
            }
            .padding(.top, 6)
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(shape.fill(BubuGradient.walletCard))
        .clipShape(shape)
        .accessibilityElement(children: .contain)
    }
}

// MARK: - Transactions

struct WalletTransactionsView: View {
    @ObservedObject var wallet: WalletViewModel
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        StagePage(title: L("dp.tx_title"), eyebrow: L("dp.wallet_eyebrow"), onBack: { dismiss() }, offline: !monitor.isOnline) {
            WalletPhaseBody(load: wallet.ledgerLoad, hasValue: !wallet.ledger.isEmpty || wallet.ledgerLoad == .loaded,
                            retry: { Task { await wallet.loadLedger() } }) {
                if wallet.ledger.isEmpty {
                    EmptyState(title: L("dp.tx_empty"), message: L("dp.tx_empty_body"))
                } else {
                    let groups = WalletLedgerLogic.grouped(wallet.ledger)
                    ForEach(Array(groups.enumerated()), id: \.offset) { _, group in
                        VStack(alignment: .leading, spacing: 4) {
                            if !group.day.isEmpty {
                                BubuEyebrow(WalletLedgerLogic.shortDate(group.day), color: BubuColor.electric)
                            }
                            StageCard(tint: false) {
                                ForEach(Array(group.lines.enumerated()), id: \.element.id) { index, line in
                                    if index > 0 { WalletHairline() }
                                    WalletTxRow(line: line)
                                }
                            }
                        }
                    }
                    if wallet.nextCursor != nil {
                        BubuButton(L("dp.load_more"), style: .glass) { Task { await wallet.loadMore() } }
                    }
                }
            }
        }
        .task { await wallet.loadLedger() }
        .refreshable { await wallet.loadLedger() }
    }
}

// MARK: - Top-up history and status

private struct WalletTopupCard: View {
    let topup: WalletTopup

    var body: some View {
        let ok = topup.status == "approved"
        let bad = topup.status == "rejected"
        StageCard(tint: false) {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(formatDZD(topup.amountDZD))
                        .monospacedDigit()
                        .font(BubuFont.font(size: 22, weight: 700, arabic: false))
                        .foregroundColor(BubuColor.ink)
                        .lineLimit(1)
                    let parts: [String?] = [topup.method.isEmpty ? nil : WalletText.methodName(topup.method),
                                 WalletLedgerLogic.shortDate(topup.createdAt).isEmpty ? nil : WalletLedgerLogic.shortDate(topup.createdAt)]
                    let sub = parts.compactMap { $0 }.joined(separator: " \u{00B7} ")
                    if !sub.isEmpty { Text(sub).stageLabel(BubuColor.textSecondary, size: 14, weight: 500) }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                StagePill(text: L(topup.statusKey),
                          background: ok ? BubuColor.successSoft : (bad ? BubuColor.dangerSoft : BubuColor.warningSoft),
                          foreground: ok ? BubuColor.ink : (bad ? BubuColor.onDangerSoft : BubuColor.onWarningSoft))
            }
            if bad, let reason = topup.rejectionReason, !reason.isEmpty {
                Text(reason).stageBody(BubuColor.danger)
            }
            if topup.status == "needs_info" {
                Text(topup.needsInfoQuestion ?? L("dp.st_needs_info_hint")).stageBody(BubuColor.textSecondary)
            }
            if topup.status == "pending" {
                Text(L("dp.st_pending_hint")).stageBody(BubuColor.textSecondary)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

struct WalletTopupsView: View {
    @ObservedObject var wallet: WalletViewModel
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @State private var goTopUp = false

    var body: some View {
        StagePage(title: L("dp.my_topups"), eyebrow: L("dp.wallet_eyebrow"), onBack: { dismiss() }, offline: !monitor.isOnline) {
            WalletPhaseBody(load: wallet.topupsLoad, hasValue: !wallet.topups.isEmpty || wallet.topupsLoad == .loaded,
                            retry: { Task { await wallet.loadTopups() } }) {
                if wallet.topups.isEmpty {
                    EmptyState(title: L("dp.topups_empty"), message: L("dp.topups_empty_body"),
                               actionTitle: L("dp.top_up"), action: { goTopUp = true })
                } else {
                    let sorted = wallet.topups.sorted { ($0.createdAt ?? "") > ($1.createdAt ?? "") }
                    ForEach(Array(sorted.enumerated()), id: \.element.id) { index, topup in
                        WalletTopupCard(topup: topup).bubuEnter(index)
                    }
                }
            }
        }
        .task { await wallet.loadTopups() }
        .refreshable { await wallet.loadTopups() }
        .navigationDestination(isPresented: $goTopUp) { WalletTopUpView(wallet: wallet) }
    }
}

// MARK: - Top-up

/// Dashboard entry: the top-up form with its own state (the wallet home passes its own view model instead).
struct DriverTopUpScreen: View {
    @StateObject private var wallet = WalletViewModel()

    var body: some View {
        WalletTopUpView(wallet: wallet)
    }
}

struct WalletTopUpView: View {
    @ObservedObject var wallet: WalletViewModel
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @State private var showCamera = false
    @State private var showGallery = false
    @State private var showHistory = false
    @State private var showSupport = false
    @State private var copied = false
    @State private var started = false

    var body: some View {
        Group {
            if let sent = wallet.sent {
                sentPage(sent)
            } else {
                formPage
            }
        }
        .task {
            // The form starts empty once per visit; coming back from the history page keeps the "sent" page.
            if !started {
                started = true
                wallet.resetForm()
            }
            await wallet.loadTopupForm()
        }
        .navigationDestination(isPresented: $showHistory) { WalletTopupsView(wallet: wallet) }
    }

    // MARK: Sent

    private func sentPage(_ sent: WalletTopup) -> some View {
        StagePage(title: L("dp.sent_title"), eyebrow: L("dp.wallet_eyebrow"), onBack: { dismiss() }, content: {
            WalletTopupCard(topup: sent).bubuEnter(0)
            Text(L("dp.sent_body")).stageBody().bubuEnter(1)
        }, footer: {
            BubuButton(L("dp.back_wallet")) { dismiss() }
            StageTextLink(L("dp.my_topups")) { showHistory = true }
        })
    }

    // MARK: Form

    private var amountText: String {
        if let amount = wallet.amount { return String(format: L("dp.send_topup_amount"), formatDZD(amount)) }
        return L("dp.send_topup")
    }

    private var formPage: some View {
        StagePage(title: L("dp.topup_title"), eyebrow: L("dp.wallet_eyebrow"), onBack: { dismiss() },
                  onHelp: { showSupport = true }, offline: !monitor.isOnline, content: {
            WalletPhaseBody(load: wallet.formLoad, hasValue: wallet.instructionsLoaded, retry: { Task { await wallet.loadTopupForm() } }) {
                amountSection
                methodSection
                proofSection
            }
        }, footer: {
            if let error = wallet.errorText { StageInlineError(text: error) }
            if wallet.instructionsLoaded {
                BubuButton(amountText, enabled: monitor.isOnline && !wallet.proofBusy, loading: wallet.submitting) {
                    Task { await wallet.submit() }
                }
            }
        })
        .stagePhotoSources(showCamera: $showCamera, showGallery: $showGallery) { image in
            Task { await wallet.setProof(image: image) }
        }
        .sheet(isPresented: $showSupport) { NavigationStack { SupportView() } }
    }

    @ViewBuilder private var amountSection: some View {
        StageHeading(L("dp.choose_amount"))
        if wallet.packages.packages.isEmpty {
            Text(L("dp.no_packages")).stageBody(BubuColor.textSecondary)
        }
        ForEach(wallet.packages.packages) { p in
            StageChoiceRow(title: String(format: L("dp.pkg_line"), formatDZD(p.priceDZD), WalletText.rides(p.rides)),
                           selected: wallet.packageId == p.id) {
                wallet.pickPackage(wallet.packageId == p.id ? nil : p.id)
            }
        }
        BubuTextField(L("dp.custom_hint"),
                      text: Binding(get: { wallet.custom }, set: { wallet.setCustom($0) }),
                      label: L("dp.custom_amount"),
                      error: customErrorText, keyboard: .numberPad)
    }

    private var customErrorText: String? {
        if wallet.customError {
            return String(format: L("dp.custom_range"), wallet.packages.minCustomDZD, wallet.packages.maxCustomDZD)
        }
        if wallet.showErrors && wallet.amount == nil { return L("dp.amount_required") }
        return nil
    }

    @ViewBuilder private var methodSection: some View {
        StageHeading(L("dp.choose_method")).padding(.top, 6)
        let usable = wallet.instructions.usable
        if usable.isEmpty {
            Text(L("dp.no_methods")).stageBody(BubuColor.textSecondary)
        }
        ForEach(usable) { m in
            StageChoiceRow(title: WalletText.methodName(m.method), sub: m.holder, selected: wallet.method == m.method) {
                wallet.setMethod(m.method)
            }
        }
        if wallet.showErrors && wallet.method == nil {
            Text(L("dp.method_required")).stageLabel(BubuColor.danger, size: 15, weight: 500)
        }
        if let chosen = usable.first(where: { $0.method == wallet.method }) {
            methodCard(chosen)
        }
    }

    private func stepTexts() -> [String] {
        var out: [String] = []
        for raw in wallet.instructions.steps {
            switch WalletSteps.resolve(raw) {
            case .key(let key): out.append(L(key))
            case .text(let text): out.append(text)
            case .skip: break
            }
        }
        if out.isEmpty { out = WalletSteps.fallbackKeys.map { L($0) } }
        return out
    }

    private func methodCard(_ m: WalletMethod) -> some View {
        StageCard {
            Text(L("dp.how_title")).stageLabel(size: 18, weight: 700)
            if let account = m.account {
                let shape = RoundedRectangle(cornerRadius: 16, style: .continuous)
                HStack(spacing: 0) {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(L(m.method == "flexy" ? "dp.flexy_number" : "dp.rip")).stageLabel(BubuColor.textSecondary, size: 14, weight: 500)
                        Text("\u{2066}" + account + "\u{2069}")
                            .monospacedDigit()
                            .stageLabel(size: 18, weight: 700)
                        if let holder = m.holder, !holder.isEmpty {
                            Text(holder).stageLabel(BubuColor.textSecondary, size: 14, weight: 500)
                        }
                    }
                    .padding(.vertical, 10)
                    .padding(.leading, 14)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    Button(action: {
                        UIPasteboard.general.string = m.toCopy
                        BubuHaptics.tap()
                        copied = true
                    }) {
                        VStack(spacing: 2) {
                            BubuIcon(copied ? "check" : "content_copy", size: 22, tint: BubuColor.electric)
                            Text(L(copied ? "dp.copied" : "dp.copy")).stageLabel(BubuColor.electric, size: 12, weight: 600)
                        }
                        .frame(width: 64, height: 64)
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(BubuPressStyle())
                    .accessibilityLabel(L("dp.copy"))
                }
                .background(shape.fill(Color.white))
                .overlay(shape.strokeBorder(BubuColor.lavender, lineWidth: 1))
            }
            StageNumberedSteps(steps: stepTexts())
        }
        .onChange(of: wallet.method) { _, _ in copied = false }
    }

    @ViewBuilder private var proofSection: some View {
        StageHeading(L("dp.receipt_title")).padding(.top, 6)
        Text(L("dp.receipt_body")).stageBody(BubuColor.textSecondary)
        let missing = wallet.showErrors && wallet.proofData == nil
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        VStack(spacing: 10) {
            if wallet.proofData != nil {
                StagePhotoPreview(image: wallet.proofPreview, busy: wallet.proofBusy, addedText: L("dp.receipt_added"))
                BubuButton(L("dp.replace_photo"), style: .glass) { wallet.clearProof() }
            } else if wallet.proofBusy {
                BubuSpinner(size: 32)
            } else {
                BubuIcon("add_a_photo", size: 30, tint: BubuColor.electric)
                StagePhotoButtons(hasPhoto: false, busy: wallet.proofBusy,
                                  onCamera: { showCamera = true }, onGallery: { showGallery = true })
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity)
        .background(shape.fill(wallet.proofData != nil ? BubuColor.successSoft : BubuColor.tint))
        .overlay(shape.strokeBorder(missing ? BubuColor.danger : (wallet.proofData != nil ? BubuColor.success : BubuColor.lilac),
                                    lineWidth: missing ? 2 : 1))
        if missing {
            Text(L("driver.commission.err.proof_required")).stageLabel(BubuColor.danger, size: 15, weight: 500)
        }
        BubuTextField(L("dp.reference_hint"),
                      text: Binding(get: { wallet.reference }, set: { wallet.setReference($0) }),
                      label: L("dp.reference_label"),
                      error: referenceError, noAutocapitalization: true)
    }

    private var referenceError: String? {
        guard wallet.showErrors || !wallet.reference.isEmpty else { return nil }
        switch CommissionValidation.reference(wallet.reference) {
        case .ok: return nil
        case .empty: return wallet.showErrors ? L("driver.commission.err.reference_required") : nil
        case .bad: return wallet.showErrors ? L("driver.commission.err.bad_reference") : nil
        }
    }
}
