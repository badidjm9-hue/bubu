import SwiftUI

// P30 Ride receipt / P56 Payment details (GET /payments/:id/receipt) + ratings list. NOT VERIFIED (needs macOS).

enum ReceiptLoadState {
    case loading
    case loaded(PaymentReceiptResponse)
    case failed(String)
}

struct ReceiptContent: View {
    let state: ReceiptLoadState
    let onRetry: () -> Void

    var body: some View {
        BubuScreen(title: L("payment.receipt")) {
            OfflineBanner()
            switch state {
            case .loading:
                SkeletonList(count: 2)
            case .failed(let message):
                ErrorState(title: L("receipt.error_title"), message: message,
                           retryTitle: L("common.retry"), onRetry: onRetry)
            case .loaded(let receipt):
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack {
                            GlassIconTile("receipt", size: BubuSize.iconTileSm)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(L("payment.receipt_number")).bubuText(.caption)
                                Text(receipt.receiptNumber).bubuText(.label)
                            }
                            Spacer()
                            StatusBadge(L("payment.status.\(receipt.payment.status.rawValue)"),
                                        status: receipt.payment.status == .paid ? .success : .warning)
                        }
                        BubuCountUpText(text: formatDZD(receipt.payment.amountDZD), style: .display, color: BubuColor.navy)
                        Divider()
                        row(L("payment.method"), L("payment.method.\(receipt.payment.method.rawValue)"))
                        if let issued = receipt.issuedAt {
                            row(L("receipt.date"), formatDate(issued, dateStyle: .medium, timeStyle: .short))
                        }
                    }
                }
                Text(L("payment.cash_hint")).bubuText(.caption)
            }
        }
    }

    private func row(_ title: String, _ value: String) -> some View {
        HStack {
            Text(title).bubuText(.body, color: BubuColor.textSecondary)
            Spacer()
            Text(value).bubuText(.label)
        }
    }
}

struct ReceiptView: View {
    var paymentId: UUID
    @State private var state: ReceiptLoadState = .loading

    var body: some View {
        ReceiptContent(state: state, onRetry: { Task { await load() } })
            .task { await load() }
    }

    private func load() async {
        state = .loading
        do {
            state = .loaded(try await APIClient.shared.paymentReceipt(id: paymentId))
        } catch {
            state = .failed(error.localizedDescription)
        }
    }
}

struct RatingsListView: View {
    var targetType: String
    var targetId: UUID
    @State private var ratings: [Rating] = []
    @State private var average: Double?

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let average = average {
                HStack(spacing: 6) {
                    BubuIcon("star", size: 18)
                    Text("\(String(format: "%.1f", average)) (\(ratings.count))").bubuText(.label)
                }
            }
            ForEach(ratings) { rating in
                VStack(alignment: .leading, spacing: 2) {
                    HStack(spacing: 2) {
                        ForEach(0..<max(0, rating.stars), id: \.self) { _ in BubuIcon("star", size: 14) }
                    }
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("\(rating.stars) \(L("rating.stars"))")
                    if let comment = rating.comment, !comment.isEmpty {
                        Text(comment).bubuText(.bodySm)
                    }
                }
            }
        }
        .task {
            let (items, avg) = (try? await APIClient.shared.listRatings(targetType: targetType, targetId: targetId)) ?? ([], nil)
            ratings = items
            average = avg
        }
    }
}

struct DriverRatingsView: View {
    var targetId: UUID
    var body: some View { RatingsListView(targetType: "driver", targetId: targetId) }
}
