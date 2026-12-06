import SwiftUI

// D63 Wallet / withdrawal: POST /drivers/withdrawals (bank_transfer / CCP / cash_pickup) + history.
// The request is recorded; no real transfer happens until an admin processes it (honest copy). NOT VERIFIED (needs macOS).
struct WithdrawalView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var amountText = ""
    @State private var method: Withdrawal.Method = .ccp
    @State private var accountReference = ""
    @State private var message: String?
    @State private var isError = false
    @State private var isSubmitting = false

    var body: some View {
        BubuScreen(title: L("withdrawal.title")) {
            OfflineBanner()
            if let earnings = vm.repository.earnings {
                BubuBalanceCard(label: L("withdrawal.available"), amount: formatDZD(earnings.netDZD))
            }
            GlassCard {
                VStack(alignment: .leading, spacing: 14) {
                    BubuTextField("0", text: $amountText, label: L("withdrawal.amount"), leadingIcon: "payments",
                                  error: isError && Int(amountText) == nil ? L("withdrawal.invalid_amount") : nil,
                                  keyboard: .numberPad)
                    Text(L("withdrawal.method")).bubuText(.label, color: BubuColor.textSecondary)
                    ForEach(Withdrawal.Method.allCases) { option in
                        BubuOptionCard(icon: "account_balance", title: L(option.labelKey), selected: method == option) {
                            method = option
                        }
                    }
                    BubuTextField(L("withdrawal.account_reference"), text: $accountReference,
                                  label: L("withdrawal.account_reference"), leadingIcon: "pin", noAutocapitalization: true)
                }
            }
            BubuNoticeBanner(text: L("withdrawal.honest_note"), status: .info, icon: "info")
            if let message = message {
                BubuNoticeBanner(text: message, status: isError ? .danger : .success, icon: isError ? "error_circle" : "check_circle")
            }
            if !vm.repository.withdrawals.isEmpty {
                SectionHeader(L("withdrawal.history"))
                ForEach(vm.repository.withdrawals) { withdrawal in
                    GlassListRow(title: formatDZD(withdrawal.amountDZD), subtitle: L(withdrawal.method.labelKey),
                                 icon: "payments") {
                        StatusBadge(withdrawal.statusLabel, status: .info)
                    }
                }
            }
        }
        .bubuFooter {
            BubuButton(L("withdrawal.request"), enabled: NetworkMonitor.shared.isOnline, loading: isSubmitting) { submit() }
        }
        .task {
            await vm.repository.refreshWithdrawals()
            if vm.repository.earnings == nil { await vm.repository.refreshEarnings() }
        }
    }

    private func submit() {
        guard let amount = Int(amountText), amount > 0 else {
            message = L("withdrawal.invalid_amount"); isError = true; return
        }
        Task {
            isSubmitting = true
            defer { isSubmitting = false }
            if let withdrawal = await vm.repository.requestWithdrawal(
                amountDZD: amount, method: method,
                accountReference: accountReference.isEmpty ? nil : accountReference) {
                message = "\(L("withdrawal.requested")) (\(withdrawal.statusLabel))"
                isError = false
                amountText = ""; accountReference = ""
            } else {
                message = L("withdrawal.failed"); isError = true
            }
        }
    }
}
