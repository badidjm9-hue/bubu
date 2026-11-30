import SwiftUI

/// ActiveTrip: live tracking + payment + rating, in that order.
/// Payment: cash works end to end (`POST /payments`, settled in person);
/// digital is clearly marked "coming soon" and cannot be selected for a
/// charge — no real charge ever happens in V1.
struct ActiveTripView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.modelContext) private var context
    @State private var phase: TripPhase = .tracking
    @State private var paymentMethod: Payment.Method = .cash
    @State private var paymentError: String?
    @State private var stars = 5
    @State private var comment = ""
    @State private var lastPayment: Payment?

    enum TripPhase { case tracking, payment, rating, done }

    var body: some View {
        // ScrollView: tracking + payment + rating exceed small screens
        // at large Dynamic Type; a plain VStack clipped the confirm button.
        ScrollView {
            VStack(spacing: 16) {
            OfflineBanner()
            switch phase {
            case .tracking:
                if let ride = vm.currentRide {
                    LiveMapView(driverLatitude: ride.driver == nil ? nil : ride.trip?.driverLatitude,
                                driverLongitude: ride.driver == nil ? nil : ride.trip?.driverLongitude)
                    if let driver = ride.driver { DriverCard(driver: driver) }
                    Text("\(ride.pickup.name) → \(ride.destination.name)")
                    Text("\(formatDZD(vm.agreedFare ?? ride.fareDZD))").font(.title2).bold()
                    SyncStateBadge(state: ride.syncState)
                    SafetyRow(ride: ride)
                    Button(L("trip.arrived")) { phase = .payment }
                        .kherjaPrimaryButton()
                }
            case .payment:
                Text(L("payment.title")).font(.title2).bold()
                Picker(L("payment.method"), selection: $paymentMethod) {
                    Text(L("payment.cash")).tag(Payment.Method.cash)
                    Text(L("payment.digital")).tag(Payment.Method.digital)
                }
                .pickerStyle(.segmented)
                if paymentMethod == .digital {
                    Text(L("payment.digital_placeholder")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                } else {
                    Text(L("payment.cash_hint")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
                if let error = paymentError {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
                // Cash is recorded with POST /payments and settled in person.
                // Digital stays a placeholder until a provider is connected,
                // so it cannot be confirmed — no charge is ever attempted.
                Button(L("payment.confirm")) {
                    Task {
                        if let payment = await vm.createCashPayment() {
                            lastPayment = payment
                            phase = .rating
                        } else {
                            paymentError = L("payment.failed")
                        }
                    }
                }
                .kherjaPrimaryButton()
                .disabled(paymentMethod == .digital)
            case .rating:
                Text(L("rating.title")).font(.title2).bold()
                HStack {
                    ForEach(1...5, id: \.self) { n in
                        Button { stars = n } label: {
                            Image(systemName: n <= stars ? "star.fill" : "star")
                                .font(.largeTitle).foregroundStyle(.yellow)
                        }
                        .accessibilityLabel("\(n) \(L("rating.stars"))")
                    }
                }
                TextField(L("rating.comment"), text: $comment).textFieldStyle(.roundedBorder)
                if let error = vm.errorMessage {
                    Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                }
                Button(L("rating.submit")) {
                    Task {
                        if await vm.submitRating(stars: stars, comment: comment, context: context) {
                            phase = .done
                        }
                    }
                }
                .kherjaPrimaryButton()
            case .done:
                Text(L("rating.thanks")).font(.title2).bold()
                Image("BUBU").resizable().scaledToFit().frame(width: 120, height: 120)
                if let payment = lastPayment {
                    NavigationLink(L("payment.receipt")) { ReceiptView(paymentId: payment.id) }
                        .buttonStyle(.bordered)
                }
            }
            Spacer()
            }
        }
        .padding()
        .navigationTitle(L("trip.title"))
    }
}
