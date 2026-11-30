import SwiftUI

/// Payment receipt (`GET /payments/{id}/receipt`): receipt number, amount,
/// method, status and date. Linked from the Activity payments list.
struct ReceiptView: View {
    var paymentId: UUID
    @State private var receipt: PaymentReceiptResponse?
    @State private var errorMessage: String?

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            if let receipt {
                Text(L("payment.receipt")).font(.title2).bold()
                VStack(alignment: .leading, spacing: 8) {
                    Text("\(L("payment.receipt_number")): \(receipt.receiptNumber)").font(.headline)
                    Text(formatDZD(receipt.payment.amountDZD)).font(.title).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                    Text(L("payment.method.\(receipt.payment.method.rawValue)"))
                        .font(.subheadline).foregroundStyle(.secondary)
                    Text(L("payment.status.\(receipt.payment.status.rawValue)"))
                        .font(.subheadline).foregroundStyle(.secondary)
                    if let issued = receipt.issuedAt {
                        Text(issued, style: .date).font(.subheadline).foregroundStyle(.secondary)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))
            } else if let error = errorMessage {
                Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
            } else {
                ProgressView()
            }
            Spacer()
        }
        .padding()
        .navigationTitle(L("payment.receipt"))
        .task {
            do {
                receipt = try await APIClient.shared.paymentReceipt(id: paymentId)
            } catch {
                errorMessage = error.localizedDescription
            }
        }
    }
}

/// Ratings for a user/driver (`GET /ratings?target_type=…&target_id=…`):
/// average stars + the list. Used on profiles.
struct RatingsListView: View {
    var targetType: String
    var targetId: UUID
    @State private var ratings: [Rating] = []
    @State private var average: Double?

    var body: some View {
        Group {
            if let average {
                Text("★ \(String(format: "%.1f", average)) (\(ratings.count))")
                    .font(.subheadline)
            }
            ForEach(ratings) { rating in
                VStack(alignment: .leading, spacing: 2) {
                    Text(String(repeating: "★", count: rating.stars)).foregroundStyle(.yellow)
                        .accessibilityLabel("\(rating.stars) \(L("rating.stars"))")
                    if let comment = rating.comment, !comment.isEmpty {
                        Text(comment).font(.subheadline).foregroundStyle(.secondary)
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

/// Driver-profile ratings (target_type driver).
struct DriverRatingsView: View {
    var targetId: UUID
    var body: some View { RatingsListView(targetType: "driver", targetId: targetId) }
}
