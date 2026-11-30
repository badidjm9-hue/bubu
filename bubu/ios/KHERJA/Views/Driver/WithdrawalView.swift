import SwiftUI

/// Earnings withdrawal: request a payout of driver earnings
/// (`POST /drivers/withdrawals`, methods: bank_transfer / CCP / cash_pickup)
/// and see past requests with their status. The payout itself is a V1
/// placeholder — the request is recorded, no real transfer happens yet.
/// The server rejects amounts above the available balance.
struct WithdrawalView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var amountText = ""
    @State private var method: Withdrawal.Method = .ccp
    @State private var accountReference = ""
    @State private var message: String?
    @State private var isSubmitting = false

    var availableBalance: Int { vm.repository.earnings?.netDZD ?? 0 }

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            if let earnings = vm.repository.earnings {
                Text("\(L("withdrawal.available")): \(formatDZD(earnings.netDZD))")
                    .font(.headline)
            }
            TextField(L("withdrawal.amount"), text: $amountText)
                .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
            Picker(L("withdrawal.method"), selection: $method) {
                ForEach(Withdrawal.Method.allCases) { method in
                    Text(L(method.labelKey)).tag(method)
                }
            }
            .pickerStyle(.segmented)
            TextField(L("withdrawal.account_reference"), text: $accountReference)
                .textFieldStyle(.roundedBorder)
            if let message {
                Text(message).font(.subheadline).multilineTextAlignment(.center)
                    .foregroundStyle(KHERJAColor.burgundy)
            }
            Button(L("withdrawal.request")) {
                Task {
                    isSubmitting = true
                    defer { isSubmitting = false }
                    guard let amount = Int(amountText), amount > 0 else {
                        message = L("withdrawal.invalid_amount"); return
                    }
                    if let withdrawal = await vm.repository.requestWithdrawal(
                        amountDZD: amount, method: method,
                        accountReference: accountReference.isEmpty ? nil : accountReference) {
                        message = "\(L("withdrawal.requested")) (\(withdrawal.statusLabel))"
                        amountText = ""; accountReference = ""
                    } else {
                        message = L("withdrawal.failed")
                    }
                }
            }
            .kherjaPrimaryButton()
            .disabled(isSubmitting || !NetworkMonitor.shared.isOnline)
            List(vm.repository.withdrawals) { withdrawal in
                HStack {
                    Text(formatDZD(withdrawal.amountDZD)).bold()
                    Text(L(withdrawal.method.labelKey)).foregroundStyle(.secondary)
                    Spacer()
                    Text(withdrawal.statusLabel).font(.subheadline)
                }
            }
            .listStyle(.plain)
        }
        .padding()
        .navigationTitle(L("withdrawal.title"))
        .task { await vm.repository.refreshWithdrawals() }
    }
}
