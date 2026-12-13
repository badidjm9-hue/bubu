import SwiftUI

// P25 Driver approaching · P26 Driver arrived · P27 Active ride (started) · P28 Ride completed (cash payment) ·
// P29 Ride rating · P30 Ride receipt · P31 Cancel ride (from the approaching state).
// Payment: cash works end to end (`POST /payments`, settled in person). Digital is "coming soon" and cannot
// be charged. Visual check: NOT VERIFIED (needs macOS).

enum TripStage: Equatable {
    case approaching, arrived, started, payment, rating, done, cancelled
}

struct ActiveTripState {
    var stage: TripStage
    var ride: Ride?
    var route: String
    var fareDZD: Int
    var etaMinutes: Int
    var driverLatitude: Double?
    var driverLongitude: Double?
    var paymentError: String? = nil
    var ratingError: String? = nil
    var isWorking: Bool = false
    var receiptPaymentId: UUID? = nil
}

struct ActiveTripActions {
    var onClose: () -> Void = {}
    var onFinishTrip: () -> Void = {}
    var onCancelRide: () -> Void = {}
    var onConfirmCash: () -> Void = {}
    var onSubmitRating: (Int, String) -> Void = { _, _ in }
    var onShowReceipt: () -> Void = {}
}

struct ActiveTripContent: View {
    let state: ActiveTripState
    let actions: ActiveTripActions
    @State private var stars = 5
    @State private var comment = ""
    @State private var showCancelDialog = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var title: String {
        switch state.stage {
        case .approaching: return L("trip.on_the_way")
        case .arrived: return L("ride.status.arrived")
        case .started: return L("ride.status.in_progress")
        case .payment: return L("trip.completed_title")
        case .rating: return L("rating.title")
        case .done: return L("rating.thanks")
        case .cancelled: return L("ride.status.cancelled")
        }
    }

    private var progress: Double {
        switch state.stage {
        case .approaching: return 0.25
        case .arrived: return 0.5
        case .started: return 0.75
        default: return 1
        }
    }

    var body: some View {
        BubuScreen(title: title, showsBack: false, trailingIcon: state.stage == .done ? nil : "close",
                   trailingLabel: L("common.close"), onTrailing: actions.onClose) {
            OfflineBanner()
            switch state.stage {
            case .approaching, .arrived, .started: tracking
            case .payment: payment
            case .rating: rating
            case .done: done
            case .cancelled:
                EmptyState(title: L("ride.status.cancelled"), actionTitle: L("common.done"),
                           action: actions.onClose, illustration: "empty_box")
            }
        }
        .bubuDialog(isPresented: $showCancelDialog, title: L("ride.cancel.confirm_title"),
                    message: L("ride.cancel.confirm_body"), icon: "cancellation",
                    confirmTitle: L("ride.cancel"), dismissTitle: L("ride.cancel.keep"), destructive: true,
                    onConfirm: actions.onCancelRide)
    }

    // MARK: P25 / P26 / P27

    @ViewBuilder private var tracking: some View {
        if state.stage == .approaching {
            // "Your driver is arriving" hero: navy car tile (prototype "Chauffeur arrive").
            ZStack {
                RoundedRectangle(cornerRadius: 32, style: .continuous)
                    .fill(RadialGradient(colors: [BubuColor.navyMid, BubuColor.navy], center: UnitPoint(x: 0.3, y: 0.2),
                                         startRadius: 0, endRadius: 160))
                BubuIcon("directions_car", size: 54, tint: .white)
            }
            .frame(width: 150, height: 96)
            .shadow(color: BubuColor.shadowNavy.opacity(0.30), radius: 18, x: 0, y: 18)
            .frame(maxWidth: .infinity)
            .bubuPopIn()
            .accessibilityHidden(true)
        }
        LiveMapView(driverLatitude: state.ride?.driver == nil ? nil : state.driverLatitude,
                    driverLongitude: state.ride?.driver == nil ? nil : state.driverLongitude, height: 200)
            .bubuEnter(0)
        if let driver = state.ride?.driver { DriverCard(driver: driver).bubuEnter(1) }
        GlassCard(strong: true) {
            VStack(spacing: 12) {
                switch state.stage {
                case .approaching:
                    Text(String(format: L("trip.arriving_in"), state.etaMinutes)).bubuText(.title)
                case .arrived:
                    Text(L("trip.driver_arrived_body")).bubuText(.heading).multilineTextAlignment(.center)
                default:
                    Text(L("trip.in_progress_body")).bubuText(.heading).multilineTextAlignment(.center)
                }
                BubuRouteProgress(progress: progress)
                Text(state.route).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                AmountPill(text: formatDZD(state.fareDZD), positive: true)
                if let ride = state.ride { SyncStateBadge(state: ride.syncState) }
            }
            .frame(maxWidth: .infinity)
        }
        .bubuEnter(2)
        if let ride = state.ride { SafetyRow(ride: ride).bubuEnter(3) }
        if state.stage == .started {
            BubuButton(L("trip.arrived"), action: actions.onFinishTrip)
        }
        if state.stage == .approaching {
            BubuButton(L("ride.cancel"), style: .destructive, height: 48) { showCancelDialog = true }
        }
    }

    // MARK: P28 completed + cash payment

    @ViewBuilder private var payment: some View {
        // Trip completed: navy check pops in, the fare counts up (prototype "Arrivée et note").
        VStack(spacing: 12) {
            ZStack {
                Circle()
                    .fill(RadialGradient(colors: [BubuColor.navyMid, BubuColor.navy], center: UnitPoint(x: 0.3, y: 0.2),
                                         startRadius: 0, endRadius: 80))
                BubuIcon("check", size: 54, tint: .white)
            }
            .frame(width: 110, height: 110)
            .shadow(color: BubuColor.shadowNavy.opacity(0.35), radius: 20, x: 0, y: 18)
            .bubuPopIn()
            .accessibilityHidden(true)
            Text(L("trip.completed_title")).bubuText(.heading).multilineTextAlignment(.center).bubuEnter(0)
            BubuCountUpText(text: formatDZD(state.fareDZD), style: .displayLg)
                .bubuEnter(1)
            Text(state.route).bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                .bubuEnter(2)
        }
        .frame(maxWidth: .infinity)
        .padding(.top, 8)
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    Text(L("payment.title")).bubuText(.section)
                    Spacer()
                    Text(formatDZD(state.fareDZD)).bubuText(.price, color: BubuColor.navy)
                }
                HStack(spacing: 12) {
                    GlassIconTile("cash", size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("payment.cash")).bubuText(.label)
                        Text(L("payment.cash_hint")).bubuText(.caption)
                    }
                    Spacer()
                }
                HStack(spacing: 12) {
                    GlassIconTile("payment", size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("payment.digital")).bubuText(.label, color: BubuColor.textTertiary)
                        Text(L("payment.digital_placeholder")).bubuText(.caption)
                    }
                    Spacer()
                }
                .opacity(0.6)
            }
        }
        .bubuEnter(3)
        if let error = state.paymentError {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
        BubuButton(L("payment.confirm"), loading: state.isWorking, action: actions.onConfirmCash)
    }

    // MARK: P29 rating

    @ViewBuilder private var rating: some View {
        GlassCard(strong: true) {
            VStack(spacing: 14) {
                Text(L("payment.rate_driver")).bubuText(.heading)
                HStack(spacing: 10) {
                    ForEach(1...5, id: \.self) { value in
                        let lit = value <= stars
                        Button(action: {
                            BubuHaptics.tap()
                            stars = value
                        }) {
                            ZStack {
                                Circle().fill(lit ? BubuColor.navy : BubuColor.surfaceLow)
                                Circle().strokeBorder(lit ? Color.clear : BubuColor.hairline, lineWidth: 1)
                                BubuIcon("star", size: 22, tint: lit ? .white : BubuColor.textSecondary, filled: true)
                            }
                            .frame(width: 50, height: 50)
                            .scaleEffect(lit && !reduceMotion ? 1.08 : 1)
                            // Stars light one after another (60 ms apart); Reduce Motion: instant.
                            .animation(reduceMotion ? nil : BubuMotionKit.state.delay(Double(value - 1) * 0.06), value: stars)
                        }
                        .buttonStyle(BubuPressStyle())
                        .accessibilityLabel("\(value) \(L("rating.stars"))")
                        .accessibilityAddTraits(value == stars ? [.isSelected] : [])
                    }
                }
                .bubuPopIn()
                BubuTextField(L("rating.comment"), text: $comment, multiline: true)
            }
            .frame(maxWidth: .infinity)
        }
        .bubuEnter(0)
        if let error = state.ratingError {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
        BubuButton(L("rating.submit"), loading: state.isWorking) { actions.onSubmitRating(stars, comment) }
    }

    // MARK: P30 receipt / done

    @ViewBuilder private var done: some View {
        SuccessState(title: L("rating.thanks"), message: L("trip.done_body")).bubuPopIn()
        if state.receiptPaymentId != nil {
            BubuButton(L("payment.receipt"), style: .glass, leadingIcon: "receipt", action: actions.onShowReceipt)
        }
        BubuButton(L("common.done"), action: actions.onClose)
    }
}

// MARK: - Wiring (existing PassengerViewModel)

/// ActiveTrip: live tracking → payment → rating → receipt. Trip status comes from `GET /trips/active`
/// (polled); the stage can also be advanced by the passenger (existing "I have arrived" action).
struct ActiveTripView: View {
    @EnvironmentObject private var vm: PassengerViewModel
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var override: TripStage?
    @State private var paymentError: String?
    @State private var isWorking = false
    @State private var lastPayment: Payment?
    @State private var showReceipt = false

    private var derivedStage: TripStage {
        guard let ride = vm.currentRide else { return .cancelled }
        if ride.status == .cancelled { return .cancelled }
        switch ride.trip?.status {
        case .some(.arrived): return .arrived
        case .some(.inProgress): return .started
        case .some(.completed): return .payment
        default: return ride.status == .completed ? .payment : .approaching
        }
    }

    private var stage: TripStage { override ?? derivedStage }

    private var state: ActiveTripState {
        let ride = vm.currentRide
        return ActiveTripState(
            stage: stage, ride: ride,
            route: ride.map { "\($0.pickup.name) → \($0.destination.name)" } ?? "",
            fareDZD: vm.agreedFare ?? ride?.fareDZD ?? 0,
            etaMinutes: ride?.etaMinutes ?? 2,
            driverLatitude: ride?.trip?.driverLatitude, driverLongitude: ride?.trip?.driverLongitude,
            paymentError: paymentError, ratingError: vm.errorMessage, isWorking: isWorking,
            receiptPaymentId: lastPayment?.id)
    }

    var body: some View {
        NavigationStack {
            ActiveTripContent(
                state: state,
                actions: ActiveTripActions(
                    onClose: { dismiss() },
                    onFinishTrip: { override = .payment },
                    onCancelRide: {
                        Task {
                            await vm.cancelRide(context: context)
                            dismiss()
                        }
                    },
                    onConfirmCash: {
                        isWorking = true
                        Task {
                            if let payment = await vm.createCashPayment() {
                                lastPayment = payment
                                paymentError = nil
                                override = .rating
                            } else {
                                paymentError = L("payment.failed")
                            }
                            isWorking = false
                        }
                    },
                    onSubmitRating: { stars, comment in
                        isWorking = true
                        Task {
                            if await vm.submitRating(stars: stars, comment: comment.isEmpty ? nil : comment,
                                                     context: context) {
                                override = .done
                            }
                            isWorking = false
                        }
                    },
                    onShowReceipt: { showReceipt = true }))
            .toolbar(.hidden, for: .navigationBar)
            .navigationDestination(isPresented: $showReceipt) {
                if let payment = lastPayment { ReceiptView(paymentId: payment.id) }
            }
        }
        // Poll the live trip while the passenger is still on the tracking stages.
        .task {
            while !Task.isCancelled {
                await vm.refreshTrip()
                try? await Task.sleep(for: .seconds(5))
            }
        }
    }
}
