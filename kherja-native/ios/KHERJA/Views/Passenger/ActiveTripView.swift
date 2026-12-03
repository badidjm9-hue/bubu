import SwiftUI

/// ActiveTrip: live tracking + payment + rating, in that order.
/// Payment: cash works end to end (`POST /payments`, settled in person);
/// digital is clearly marked "coming soon" and cannot be selected for a
/// charge — no real charge ever happens in V1.
///
/// Premium restyle (Phase 3): glass ETA pill over the live map, driver
/// card, BubuCard payment/rating sections, BubuPebbleStars kept.
struct ActiveTripView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var phase: TripPhase = .tracking
    @State private var paymentMethod: Payment.Method = .cash
    @State private var paymentError: String?
    @State private var stars = 5
    @State private var comment = ""
    @State private var lastPayment: Payment?
    /// P29 rating tags (multi-select, joined into the submitted comment).
    @State private var selectedTags: Set<String> = []

    /// One P29 tag chip: toggles its key in `selectedTags`.
    private func ratingTagChip(_ index: Int) -> some View {
        let tag = ratingTags[index]
        return BubuChip(label: tag.label, selected: selectedTags.contains(tag.key)) {
            if selectedTags.contains(tag.key) {
                selectedTags.remove(tag.key)
            } else {
                selectedTags.insert(tag.key)
            }
        }
    }

    enum TripPhase { case tracking, payment, completed, rating, done }

    /// P29 tags in fixed order, so the submitted comment is stable.
    private var ratingTags: [(key: String, label: String)] {
        [("safe", L("rating.tag.safe")), ("clean", L("rating.tag.clean")),
         ("ontime", L("rating.tag.ontime")), ("friendly", L("rating.tag.friendly"))]
    }

    /// The final fare for this ride — the ACTUAL agreed fare (or the
    /// recorded cash payment), never a hardcoded figure (Stitch P28/P30
    /// show 950 DZD; the real total comes from the ride itself).
    private var finalFareDZD: Int? {
        if let payment = lastPayment { return payment.amountDZD }
        if let agreed = vm.agreedFare { return agreed }
        return vm.currentRide?.fareDZD
    }

    /// P28/P30 distance + duration from the live ride, never invented.
    private var distanceDurationText: String? {
        guard let ride = vm.currentRide else { return nil }
        var parts: [String] = []
        if let km = ride.distanceKm { parts.append(String(format: "%.1f km", km)) }
        if let min = ride.durationMinutes { parts.append("\(min) min") }
        return parts.isEmpty ? nil : parts.joined(separator: " • ")
    }

    var body: some View {
        // ScrollView: tracking + payment + rating exceed small screens
        // at large Dynamic Type; a plain VStack clipped the confirm button.
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
            OfflineBanner()
            switch phase {
            case .tracking:
                if let ride = vm.currentRide {
                    ZStack(alignment: .topLeading) {
                        LiveMapView(driverLatitude: ride.driver == nil ? nil : ride.trip?.driverLatitude,
                                    driverLongitude: ride.driver == nil ? nil : ride.trip?.driverLongitude)
                            .clipShape(RoundedRectangle(cornerRadius: BubuRadius.sheet))
                        // Board "On the way": ETA as a floating glass pill.
                        BubuGlassPill(text: String(format: L("trip.arriving_in"), ride.etaMinutes ?? 2))
                            .padding(12)
                    }
                    if let driver = ride.driver { DriverCard(driver: driver) }
                    VStack(spacing: 4) {
                        Text("\(ride.pickup.name) → \(ride.destination.name)")
                            .font(BubuType.body).multilineTextAlignment(.center)
                        Text("\(formatDZD(vm.agreedFare ?? ride.fareDZD))").font(BubuType.title)
                            .foregroundStyle(KHERJAColor.royalBlue)
                    }
                    .frame(maxWidth: .infinity)
                    .padding().bubuFormCard()
                    SyncStateBadge(state: ride.syncState)
                    SafetyRow(ride: ride)
                    BubuPrimaryButton(label: L("trip.arrived")) { phase = .payment }
                }
            case .payment:
                VStack(alignment: .leading, spacing: BubuSpacing.cardGap) {
                    Text(L("payment.title")).font(BubuType.screenTitle)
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
                        BubuFeedbackView(state: .error, message: error)
                    }
                }
                .padding().bubuFormCard()
                // Cash is recorded with POST /payments and settled in person.
                // Digital stays a placeholder until a provider is connected,
                // so it cannot be confirmed — no charge is ever attempted.
                BubuPrimaryButton(label: L("payment.confirm"),
                                  action: {
                                      Task {
                                          if let payment = await vm.createCashPayment() {
                                              lastPayment = payment
                                              phase = .completed
                                          } else {
                                              paymentError = L("payment.failed")
                                          }
                                      }
                                  },
                                  isEnabled: paymentMethod != .digital)
            case .completed:
                // Stitch P28 Ride Completed: checkmark, "You've Arrived!",
                // final fare, Cash Paid, route, distance/duration, then
                // Rate Your Driver / View Receipt.
                if let ride = vm.currentRide {
                    VStack(spacing: BubuSpacing.cardGap) {
                        Image(systemName: "checkmark.circle.fill")
                            .font(.system(size: 56))
                            .foregroundStyle(KHERJAColor.success)
                        Text(L("trip.completed_title")).font(BubuType.screenTitle)
                            .multilineTextAlignment(.center)
                        Text(L("trip.completed_subtitle"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        VStack(spacing: 4) {
                            Text(L("trip.final_fare")).font(BubuType.subheadline)
                                .foregroundStyle(.secondary)
                            if let fare = finalFareDZD {
                                Text(formatDZD(fare)).font(.largeTitle).bold()
                                    .foregroundStyle(KHERJAColor.royalBlue)
                            }
                            HStack(spacing: 6) {
                                Image(systemName: "banknote.fill")
                                    .foregroundStyle(KHERJAColor.royalBlue)
                                Text(L("trip.cash_paid")).font(BubuType.subheadline)
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding().bubuFormCard()
                        VStack(alignment: .leading, spacing: 4) {
                            Text("\(ride.pickup.name) → \(ride.destination.name)")
                                .font(BubuType.body)
                            HStack(spacing: 16) {
                                if let km = ride.distanceKm {
                                    Text("\(L("trip.distance")): \(String(format: "%.1f km", km))")
                                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                                if let min = ride.durationMinutes {
                                    Text("\(L("trip.duration")): \(min) min")
                                        .font(BubuType.subheadline).foregroundStyle(.secondary)
                                }
                            }
                            if let driver = ride.driver { DriverCard(driver: driver) }
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding().bubuFormCard()
                        BubuPrimaryButton(label: L("trip.rate_driver")) { phase = .rating }
                        if let payment = lastPayment {
                            NavigationLink(L("trip.view_receipt")) {
                                ReceiptView(paymentId: payment.id,
                                            driverText: ride.driver.map { "\($0.user.fullName) · \($0.vehicle?.displayName ?? "")" },
                                            routeText: "\(ride.pickup.name) → \(ride.destination.name)",
                                            distanceText: distanceDurationText)
                            }
                            .buttonStyle(BubuSecondaryButtonStyle())
                        }
                    }
                }
            case .rating:
                VStack(spacing: BubuSpacing.cardGap) {
                    Text(L("rating.title")).font(BubuType.screenTitle)
                    // Stitch P29: "How was Ahmed B.?" + vehicle • fare.
                    if let driver = vm.currentRide?.driver {
                        Text(String(format: L("rating.driver_prompt"), driver.user.fullName))
                            .font(BubuType.section).multilineTextAlignment(.center)
                        if let vehicle = driver.vehicle, let fare = finalFareDZD {
                            Text("\(vehicle.displayName) • \(formatDZD(fare))")
                                .font(BubuType.subheadline).foregroundStyle(.secondary)
                        }
                    }
                    // Pebble Rating port (UI Moments): stars wobble like
                    // pebbles when tapped, settling with a spring.
                    BubuPebbleStars(stars: $stars)
                    // P29 tag chips (multi-select, 2 rows of 2).
                    VStack(spacing: 8) {
                        HStack(spacing: 8) {
                            ratingTagChip(0)
                            ratingTagChip(1)
                        }
                        HStack(spacing: 8) {
                            ratingTagChip(2)
                            ratingTagChip(3)
                        }
                    }
                    TextField(L("rating.comment"), text: $comment)
                        .textFieldStyle(BubuTextFieldStyle())
                    if let error = vm.errorMessage {
                        BubuFeedbackView(state: .error, message: error)
                    }
                    BubuPrimaryButton(label: L("rating.submit")) {
                        Task {
                            // Tags join the comment so they reach the server.
                            let tagText = ratingTags.filter { selectedTags.contains($0.key) }
                                .map { $0.label }.joined(separator: ", ")
                            let fullComment = [tagText, comment]
                                .filter { !$0.isEmpty }.joined(separator: " — ")
                            if await vm.submitRating(stars: stars,
                                                     comment: fullComment.isEmpty ? nil : fullComment,
                                                     context: context) {
                                phase = .done
                            }
                        }
                    }
                }
                .padding().bubuFormCard()
            case .done:
                VStack(spacing: BubuSpacing.cardGap) {
                    Text(L("rating.thanks")).font(BubuType.screenTitle)
                        .multilineTextAlignment(.center)
                    Image("BUBU").resizable().scaledToFit().frame(width: 120, height: 120)
                    if let payment = lastPayment, let ride = vm.currentRide {
                        NavigationLink(L("payment.receipt")) {
                            ReceiptView(paymentId: payment.id,
                                        driverText: ride.driver.map { "\($0.user.fullName) · \($0.vehicle?.displayName ?? "")" },
                                        routeText: "\(ride.pickup.name) → \(ride.destination.name)",
                                        distanceText: distanceDurationText)
                        }
                            .buttonStyle(BubuSecondaryButtonStyle())
                    }
                    // Board "Ride completed!": Done returns to the home screen.
                    BubuPrimaryButton(label: L("common.done")) { dismiss() }
                }
                .padding().bubuFormCard()
            }
            Spacer()
            }
        }
        .padding(BubuSpacing.screen)
        .bubuScreenBackground()
        .navigationTitle(L("trip.title"))
    }
}
