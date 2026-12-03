import SwiftUI

/// Payment receipt (`GET /payments/{id}/receipt`): receipt number, amount,
/// method, status and date. Linked from the Activity payments list and from
/// the completed trip (Stitch P30 Ride Receipt). The totals always come
/// from the server receipt — never a hardcoded fare. The optional ride
/// context (driver / route / distance) is passed in by the trip flow
/// when it is known; the receipt itself stays server-sourced.
struct ReceiptView: View {
    var paymentId: UUID
    var driverText: String? = nil
    var routeText: String? = nil
    var distanceText: String? = nil
    @State private var receipt: PaymentReceiptResponse?
    @State private var errorMessage: String?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            if let receipt {
                Text(L("payment.receipt")).font(.title2).bold()
                VStack(alignment: .leading, spacing: 8) {
                    Text("\(L("payment.receipt_number")): \(receipt.receiptNumber)").font(.headline)
                    if let issued = receipt.issuedAt {
                        Text(issued, style: .date).font(.subheadline).foregroundStyle(.secondary)
                    }
                    Text(L("payment.status.\(receipt.payment.status.rawValue)"))
                        .font(.subheadline).foregroundStyle(.secondary)
                    if let route = routeText {
                        Text(route).font(.subheadline)
                    }
                    if let driver = driverText {
                        Text("\(L("receipt.driver")): \(driver)")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                    if let distance = distanceText {
                        Text("\(L("receipt.distance_time")): \(distance)")
                            .font(.subheadline).foregroundStyle(.secondary)
                    }
                    Text(L("payment.method.\(receipt.payment.method.rawValue)"))
                        .font(.subheadline).foregroundStyle(.secondary)
                    Divider()
                    Text(L("receipt.total_paid")).font(BubuType.subheadline)
                        .foregroundStyle(.secondary)
                    Text(formatDZD(receipt.payment.amountDZD)).font(.title).bold()
                        .foregroundStyle(KHERJAColor.royalBlue)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding().bubuFormCard()
                // Stitch P30: "Back to Home".
                BubuPrimaryButton(label: L("receipt.back_home")) { dismiss() }
            } else if let error = errorMessage {
                Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
            } else {
                ProgressView()
            }
            Spacer()
        }
        .padding(BubuSpacing.screen)
        .bubuScreenBackground()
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
                HStack(spacing: 6) {
                    BubuRatingLabel(rating: average)
                    Text("(\(ratings.count))").font(.subheadline).foregroundStyle(.secondary)
                }
            }
            ForEach(ratings) { rating in
                VStack(alignment: .leading, spacing: 2) {
                    BubuStarsRow(stars: rating.stars)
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
