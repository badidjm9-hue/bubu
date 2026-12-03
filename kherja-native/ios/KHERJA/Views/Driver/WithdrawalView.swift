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
    @State private var messageIsError = true
    @State private var isSubmitting = false
    @State private var appeared = false

    var availableBalance: Int { vm.repository.earnings?.netDZD ?? 0 }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                if let earnings = vm.repository.earnings {
                    // Available balance hero: soft-blue gradient card with
                    // the big net figure (board wallet style).
                    VStack(alignment: .leading, spacing: 4) {
                        Text(L("withdrawal.available"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                        Text(formatDZD(earnings.netDZD)).font(BubuType.screenTitle)
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(BubuSpacing.screen)
                    .background(BubuGradient.softBlue, in: RoundedRectangle(cornerRadius: BubuRadius.sheet))
                    .overlay(RoundedRectangle(cornerRadius: BubuRadius.sheet)
                        .stroke(Color.white.opacity(0.6), lineWidth: 1))
                    .bubuSoftShadow()
                    .bubuEntrance(index: 0, appeared: appeared)
                }
                BubuCard {
                    TextField(L("withdrawal.amount"), text: $amountText)
                        .keyboardType(.numberPad).textFieldStyle(BubuTextFieldStyle())
                    Picker(L("withdrawal.method"), selection: $method) {
                        ForEach(Withdrawal.Method.allCases) { method in
                            Text(L(method.labelKey)).tag(method)
                        }
                    }
                    .pickerStyle(.segmented)
                    TextField(L("withdrawal.account_reference"), text: $accountReference)
                        .textFieldStyle(BubuTextFieldStyle())
                }
                .bubuEntrance(index: 1, appeared: appeared)
                if let message {
                    BubuFeedbackView(state: messageIsError ? .error : .success,
                                     message: message)
                }
                BubuPrimaryButton(label: L("withdrawal.request"), action: {
                    Task {
                        isSubmitting = true
                        defer { isSubmitting = false }
                        guard let amount = Int(amountText), amount > 0 else {
                            messageIsError = true
                            message = L("withdrawal.invalid_amount"); return
                        }
                        if let withdrawal = await vm.repository.requestWithdrawal(
                            amountDZD: amount, method: method,
                            accountReference: accountReference.isEmpty ? nil : accountReference) {
                            messageIsError = false
                            message = "\(L("withdrawal.requested")) (\(withdrawal.statusLabel))"
                            amountText = ""; accountReference = ""
                        } else {
                            messageIsError = true
                            message = L("withdrawal.failed")
                        }
                    }
                }, isLoading: isSubmitting,
                isEnabled: NetworkMonitor.shared.isOnline)
                .bubuEntrance(index: 2, appeared: appeared)
                if !vm.repository.withdrawals.isEmpty {
                    BubuSectionHeader(text: L("withdrawal.title"))
                    ForEach(vm.repository.withdrawals) { withdrawal in
                        BubuCard {
                            HStack {
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(formatDZD(withdrawal.amountDZD)).font(BubuType.body).bold()
                                    Text(L(withdrawal.method.labelKey))
                                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                                Spacer()
                                BubuStatusPill(text: withdrawal.statusLabel,
                                               color: KHERJAColor.royalBlue)
                            }
                        }
                        .bubuEntrance(index: 3, appeared: appeared)
                    }
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("withdrawal.title"))
        .task { await vm.repository.refreshWithdrawals() }
        .onAppear { appeared = true }
    }
}
