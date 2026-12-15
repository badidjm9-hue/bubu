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
    /// False when the server sent no ETA: the "Arrive dans n min" headline is then replaced by a sentence.
    var etaKnown: Bool = true
    var pickupName: String = ""
    var destinationName: String = ""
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
        Group {
            switch state.stage {
            case .approaching, .arrived, .started:
                trackingScene
            case .payment, .rating:
                arrivedPage
            case .done:
                BubuScreen(title: title, showsBack: false) {
                    done
                }
            case .cancelled:
                BubuScreen(title: title, showsBack: false, trailingIcon: "close",
                           trailingLabel: L("common.close"), onTrailing: actions.onClose) {
                    EmptyState(title: L("ride.status.cancelled"), actionTitle: L("common.done"),
                               action: actions.onClose, illustration: "empty_box")
                }
            }
        }
        .bubuDialog(isPresented: $showCancelDialog, title: L("ride.cancel.confirm_title"),
                    message: L("ride.cancel.confirm_body"), icon: "cancellation",
                    confirmTitle: L("ride.cancel"), dismissTitle: L("ride.cancel.keep"), destructive: true,
                    onConfirm: actions.onCancelRide)
    }

    // MARK: P25 / P26 / P27 — stage scene "Votre chauffeur"

    /// Board screen 5: deep stage, "Arrive dans / n min", night map card with the real driver position, the driver
    /// card, the route card (pickup -> destination · agreed fare), then Share (white capsule) + Cancel (link).
    /// No ride PIN card: the app receives no ride code from the server, so none is shown.
    private var trackingScene: some View {
        ZStack {
            BubuStageBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        BubuCircleButton("close", style: .stage, accessibilityText: L("common.close"),
                                         action: actions.onClose)
                        Spacer()
                        BubuEyebrow(L("stage.trip.your_driver"), color: BubuColor.lilac)
                        Spacer()
                        Color.clear.frame(width: 44, height: 44)
                    }
                    .bubuHeaderIn()
                    headline
                        .padding(.top, 6)
                        .bubuEnter(0)
                    OfflineBanner()
                    LiveMapView(driverLatitude: state.ride?.driver == nil ? nil : state.driverLatitude,
                                driverLongitude: state.ride?.driver == nil ? nil : state.driverLongitude, height: 170)
                        .overlay(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                            .strokeBorder(Color.white.opacity(0.16), lineWidth: 1))
                        .bubuEnter(1)
                    if let driver = state.ride?.driver {
                        DriverCard(driver: driver).bubuEnter(2)
                    }
                    routeCard.bubuEnter(3)
                    if state.stage == .started || state.stage == .arrived {
                        BubuRouteProgress(progress: progress, icon: state.ride?.vehicleType == .motorcycle ? "two_wheeler" : "directions_car")
                            .padding(.horizontal, 4)
                            .bubuEnter(4)
                    }
                    if let ride = state.ride {
                        SyncStateBadge(state: ride.syncState)
                        HStack(spacing: 10) {
                            SOSButton(rideId: ride.id.uuidString.lowercased())
                            ShareTripButton(ride: ride)
                        }
                        .padding(.top, 6)
                        .bubuEnter(5)
                    }
                    if state.stage == .started {
                        BubuButton(L("trip.arrived"), style: .white, action: actions.onFinishTrip)
                    }
                    if state.stage == .approaching {
                        BubuTextButton(L("ride.cancel"), color: .white) { showCancelDialog = true }
                            .frame(maxWidth: .infinity)
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 24)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    /// "Arrive dans" + the minutes in lilac; the number slides when it changes. Other stages: one honest sentence.
    @ViewBuilder private var headline: some View {
        switch state.stage {
        case .approaching where state.etaKnown:
            VStack(alignment: .leading, spacing: 0) {
                Text(L("stage.trip.arriving"))
                    .foregroundColor(.white)
                Text(String(format: L("ride.eta_min"), state.etaMinutes))
                    .monospacedDigit()
                    .foregroundColor(BubuColor.lilac)
                    .contentTransition(reduceMotion ? .identity : .numericText(value: Double(state.etaMinutes)))
                    .animation(reduceMotion ? nil : BubuStageMotion.short, value: state.etaMinutes)
            }
            .font(BubuFont.font(size: 40, weight: 700, arabic: false))
            .lineLimit(2)
            .minimumScaleFactor(0.7)
            .accessibilityElement(children: .combine)
        case .approaching:
            BubuDisplayTitle(line1: L("trip.on_the_way"), size: 34)
        case .arrived:
            BubuDisplayTitle(line1: L("trip.driver_arrived_body"), size: 34)
        default:
            BubuDisplayTitle(line1: L("trip.in_progress_body"), size: 34)
        }
    }

    /// Board route card on the stage: pickup (lilac ring) -> destination (lime dot) · agreed fare.
    private var routeCard: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 10) {
                Circle().fill(Color.white).frame(width: 10, height: 10)
                    .overlay(Circle().strokeBorder(BubuColor.lilac, lineWidth: 3))
                Text(state.pickupName).bubuText(.label, color: .white).lineLimit(1)
            }
            Rectangle().fill(BubuColor.lilac.opacity(0.7)).frame(width: 2, height: 10).padding(.leading, 4)
            HStack(spacing: 10) {
                Circle().fill(BubuColor.lime).frame(width: 10, height: 10)
                Text(state.destinationName).bubuText(.label, color: .white).lineLimit(1)
                Spacer(minLength: 6)
                Text(formatDZD(state.fareDZD))
                    .monospacedDigit()
                    .font(BubuFont.font(size: 15, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.lime)
            }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .bubuStageGlass(RoundedRectangle(cornerRadius: 22, style: .continuous), opacity: 0.12)
        .accessibilityElement(children: .combine)
    }

    // MARK: P28 completed + cash payment · P29 rating — board screen 6 "Arrivé"

    private var arrivedPage: some View {
        BubuBackground {
            ScrollView {
                VStack(spacing: 16) {
                    HStack {
                        BubuLogoLockup(onStage: false)
                        Spacer()
                        BubuEyebrow(L("trip.completed_title"))
                        if state.stage == .rating {
                            BubuCircleButton("close", style: .lavender, size: 38, accessibilityText: L("common.close"),
                                             action: actions.onClose)
                        }
                    }
                    .bubuHeaderIn()
                    arrivedHero.bubuEnter(0)
                    VStack(spacing: 6) {
                        BubuEyebrow(L("stage.trip.arrived_eyebrow"))
                        BubuStageNumber(text: formatDZD(state.fareDZD), size: 52)
                        Text([L("payment.cash"), state.route].filter { !$0.isEmpty }.joined(separator: " · "))
                            .bubuText(.bodySm)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .bubuEnter(1)
                    if state.stage == .payment { payment } else { rating }
                }
                .padding(.horizontal, 20)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
        }
        .toolbar(.hidden, for: .navigationBar)
    }

    /// Lavender well with the lilac glow, the side-view vehicle and the electric check that pops in.
    private var arrivedHero: some View {
        ZStack(alignment: .topTrailing) {
            RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                .fill(LinearGradient(colors: [BubuColor.tint, BubuColor.lavender], startPoint: .top, endPoint: .bottom))
            Ellipse()
                .fill(RadialGradient(colors: [BubuColor.lilac.opacity(0.8), BubuColor.lilac.opacity(0)],
                                     center: .center, startRadius: 0, endRadius: 110))
                .frame(width: 220, height: 120)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            BubuVehicleSide(type: state.ride?.vehicleType ?? .car)
                .frame(width: 220, height: 94)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            BubuCheckBadge(size: 44).padding(14)
        }
        .frame(height: 168)
        .accessibilityHidden(true)
    }

    @ViewBuilder private var payment: some View {
        BubuWhiteCard(padding: 16) {
            VStack(alignment: .leading, spacing: 12) {
                HStack(spacing: 12) {
                    BubuOrb(icon: "cash", size: 36)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("payment.cash")).bubuText(.label, color: BubuColor.ink)
                        Text(L("payment.cash_hint")).bubuText(.caption)
                    }
                    Spacer()
                }
                HStack(spacing: 12) {
                    BubuOrb(icon: "payment", size: 36)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("payment.digital")).bubuText(.label, color: BubuColor.textTertiary)
                        Text(L("payment.digital_placeholder")).bubuText(.caption)
                    }
                    Spacer()
                }
                .opacity(0.6)
            }
        }
        .bubuEnter(2)
        if let error = state.paymentError {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
        BubuButton(L("payment.confirm"), loading: state.isWorking, action: actions.onConfirmCash)
            .bubuEnter(3)
    }

    @ViewBuilder private var rating: some View {
        VStack(spacing: 12) {
            Text(L("stage.trip.how_was_it"))
                .font(BubuFont.font(size: 22, weight: 700, arabic: false))
                .foregroundColor(BubuColor.ink)
                .multilineTextAlignment(.center)
            // Stars fill one after another (50 ms apart, spring.pop); filled = electric.
            BubuStarRating(rating: $stars, size: 32)
        }
        .frame(maxWidth: .infinity)
        .bubuEnter(2)
        BubuTextField(L("rating.comment"), text: $comment, multiline: true)
            .bubuEnter(3)
        if let error = state.ratingError {
            BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
        }
        BubuButton(L("rating.submit"), loading: state.isWorking) { actions.onSubmitRating(stars, comment) }
        BubuTextButton(L("common.later"), action: actions.onClose)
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
        var s = ActiveTripState(
            stage: stage, ride: ride,
            route: ride.map { "\($0.pickup.name) → \($0.destination.name)" } ?? "",
            fareDZD: vm.agreedFare ?? ride?.fareDZD ?? 0,
            etaMinutes: ride?.etaMinutes ?? 2,
            driverLatitude: ride?.trip?.driverLatitude, driverLongitude: ride?.trip?.driverLongitude,
            paymentError: paymentError, ratingError: vm.errorMessage, isWorking: isWorking,
            receiptPaymentId: lastPayment?.id)
        s.etaKnown = ride?.etaMinutes != nil
        s.pickupName = ride?.pickup.name ?? ""
        s.destinationName = ride?.destination.name ?? ""
        return s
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
