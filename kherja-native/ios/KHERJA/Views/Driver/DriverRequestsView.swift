import SwiftUI
import Combine
import MapKit

// D22-D29 ride requests + counter-offer · D30-D36 trip · D37-D44 deliveries · D45-D50 parcels.
// Stitch-faithful (d22, d26, d33, d38, d43, d46, d49), stateless pieces + wiring to DriverViewModel / FoodOrderViewModel.
// Behaviour kept: idempotent accept/decline, counter-offer, cash confirmation, PIN-only delivery (never QR),
// 403 COMMISSION_OVERDUE -> overdue banner + payment CTA. NOT VERIFIED (needs macOS).

// MARK: - Shared map + helpers

/// Route map used behind the driver sheets: pickup (blue) -> drop-off (burgundy) with a straight polyline
/// (no routing API), or the driver's own position when coordinates are unknown.
struct DriverRouteMap: View {
    var from: Place?
    var to: Place?

    private func coordinate(_ place: Place?) -> CLLocationCoordinate2D? {
        guard let place = place, place.latitude != 0 || place.longitude != 0 else { return nil }
        return CLLocationCoordinate2D(latitude: place.latitude, longitude: place.longitude)
    }

    var body: some View {
        if let a = coordinate(from), let b = coordinate(to) {
            Map(initialPosition: .automatic) {
                Marker(from?.name ?? "", coordinate: a).tint(BubuColor.navy)
                Marker(to?.name ?? "", coordinate: b).tint(BubuColor.textPrimary)
                MapPolyline(coordinates: [a, b]).stroke(BubuColor.navy, lineWidth: 6)
            }
            .accessibilityLabel(L("ride.route_preview"))
        } else {
            Map(initialPosition: .userLocation(fallback: .automatic)) { UserAnnotation() }
                .accessibilityLabel(L("map.accessibility"))
        }
    }
}

/// Floating top row over the map: back button + centre status pill.
struct DriverMapTopRow: View {
    let pill: String
    var pillColor: Color = BubuColor.success
    var onBack: (() -> Void)? = nil

    var body: some View {
        HStack {
            if let onBack = onBack {
                GlassIconButton("chevron_left", accessibilityText: L("common.back"), mirror: true, action: onBack)
            } else {
                Color.clear.frame(width: 44, height: 44)
            }
            Spacer()
            // Violet board: white glass status pill over the map; the dot keeps the status colour.
            HStack(spacing: 6) {
                Circle().fill(pillColor == BubuColor.success ? BubuLime : pillColor).frame(width: 8, height: 8)
                Text(pill).bubuText(.label).lineLimit(1)
            }
            .padding(.horizontal, 18).padding(.vertical, 10)
            .glassSurface(Capsule())
            Spacer()
            Color.clear.frame(width: 44, height: 44)
        }
    }
}

/// Counts down to an ISO `expires_at` (queue items): a navy ring that drains each second, seconds in the middle
/// (red in the last 10 s). Hidden when unknown / passed. Reduce Motion: the ring steps without easing.
struct DriverCountdownChip: View {
    let expiresAt: String?
    var tint: Color = BubuColor.lightBlue
    var fg: Color = BubuColor.onLightBlue
    @State private var left = 0
    @State private var total = 0
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        Group {
            if expiresAt != nil && left > 0 {
                ZStack {
                    Circle().stroke(BubuColor.outlineVariant, lineWidth: 4)
                    Circle()
                        .trim(from: 0, to: CGFloat(left) / CGFloat(max(total, left, 1)))
                        .stroke(left <= 10 ? BubuColor.danger : BubuColor.navy,
                                style: StrokeStyle(lineWidth: 4, lineCap: .round))
                        .rotationEffect(.degrees(-90))
                        .animation(reduceMotion ? nil : .linear(duration: 1), value: left)
                    Text(left >= 60 ? String(format: "%d:%02d", left / 60, left % 60) : "\(left)")
                        .bubuText(.labelSm, color: BubuColor.navy)
                        .monospacedDigit()
                }
                .frame(width: 44, height: 44)
                .accessibilityLabel(String(format: "%d:%02d", left / 60, left % 60))
            }
        }
        .onAppear {
            left = BubuServerDate.secondsUntil(expiresAt)
            total = left
        }
        .onReceive(timer) { _ in left = BubuServerDate.secondsUntil(expiresAt) }
    }
}

/// Wallet V3: shown when the server answered 403 COMMISSION_OVERDUE (`wallet_low`) or the queue reports `commission_blocked`.
/// "Rechargez votre compte pour recevoir des courses" with a button to the wallet.
struct DriverWalletBlockedBanner: View {
    let onTopUp: () -> Void
    var body: some View {
        WalletBlockedNotice(onTopUp: onTopUp)
    }
}

private func vehicleLabel(_ type: VehicleType) -> String {
    type == .car ? L("vehicle.car") : L("vehicle.motorcycle")
}

// MARK: - Requests list (D22/D23)

struct DriverRideEntry: Identifiable {
    let ride: Ride
    let item: DriverQueueItem?
    var id: UUID { ride.id }
}

enum DriverRequestRoute: Hashable {
    case ride(UUID), counter(UUID), wallet, activeTrip, activeDelivery, deliveries
}

/// Client-side sort of the real request list (violet board "Chauffeur · Demandes").
enum DriverRequestSort: CaseIterable, Hashable {
    case closest, bestPrice, shortest
    var labelKey: String {
        switch self {
        case .closest: return "driver.requests.sort.closest"
        case .bestPrice: return "driver.requests.sort.best_price"
        case .shortest: return "driver.requests.sort.shortest"
        }
    }
}

private func requestFare(_ ride: Ride) -> Int { ride.proposedFare ?? ride.fareDZD }

struct DriverRequestsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var route: DriverRequestRoute?
    @State private var sort: DriverRequestSort = .closest
    /// Requests the driver dismissed with ✕ (local only, nothing is sent to the server).
    @State private var hiddenIds: Set<UUID> = []
    /// Ticks every second so expired requests drop out (and fade) without a refresh.
    @State private var now = Date()
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private let ticker = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    /// Rides from the unified queue, falling back to the legacy list (same endpoint) before the queue loads.
    private var rides: [DriverRideEntry] {
        let fromQueue = vm.queue.compactMap { item -> DriverRideEntry? in
            guard let ride = item.ride else { return nil }
            return DriverRideEntry(ride: ride, item: item)
        }
        if !fromQueue.isEmpty { return fromQueue }
        return vm.repository.requests.map { DriverRideEntry(ride: $0, item: nil) }
    }

    /// Not hidden, not expired, sorted by the chosen chip.
    private var visible: [DriverRideEntry] {
        _ = now
        let live = rides.filter { entry in
            guard !hiddenIds.contains(entry.id) else { return false }
            guard let expires = entry.item?.expiresAt else { return true }
            return BubuServerDate.secondsUntil(expires) > 0
        }
        switch sort {
        case .closest:
            return live.sorted { ($0.item?.distanceToPickupKm ?? .greatestFiniteMagnitude) < ($1.item?.distanceToPickupKm ?? .greatestFiniteMagnitude) }
        case .bestPrice:
            return live.sorted { requestFare($0.ride) > requestFare($1.ride) }
        case .shortest:
            return live.sorted { ($0.ride.distanceKm ?? .greatestFiniteMagnitude) < ($1.ride.distanceKm ?? .greatestFiniteMagnitude) }
        }
    }

    private var closestId: UUID? {
        visible.filter { $0.item?.distanceToPickupKm != nil }
            .min { ($0.item?.distanceToPickupKm ?? 0) < ($1.item?.distanceToPickupKm ?? 0) }?.id
    }

    private var bestPaidId: UUID? {
        visible.count > 1 ? visible.max { requestFare($0.ride) < requestFare($1.ride) }?.id : nil
    }

    private var requestsHeader: some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 0) {
                BubuEyebrow(L("driver.requests.list_title"))
                Text(vm.isOnline ? String(format: L("driver.requests.nearby_count"), visible.count) : L("driver.offline_note"))
                    .bubuText(.title, color: BubuColor.ink)
            }
            Spacer()
            BubuOnlineDot(online: vm.isOnline)
        }
    }

    private var sortChips: some View {
        HStack(spacing: 6) {
            ForEach(DriverRequestSort.allCases, id: \.self) { option in
                let on = option == sort
                BubuFilterChip(title: L(option.labelKey), on: on) {
                    withAnimation(BubuMotion.animationsEnabled ? BubuStageMotion.short : nil) { sort = option }
                }
            }
            Spacer(minLength: 0)
        }
    }

    var body: some View {
        BubuScreen(title: nil) {
            requestsHeader.bubuEnter(0)
            sortChips.bubuEnter(1)
            OfflineBanner()
            if vm.commissionBlocked {
                DriverWalletBlockedBanner { route = .wallet }
            }
            if let error = vm.acceptError {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
            if vm.isLoadingQueue && !vm.queueLoaded && rides.isEmpty {
                SkeletonList(count: 3)
            } else if visible.isEmpty {
                EmptyState(title: L("driver.requests.empty_title"),
                           message: vm.isOnline ? L("driver.requests.empty") : L("driver.offline_note"),
                           illustration: "empty_box")
            } else {
                ForEach(Array(visible.enumerated()), id: \.element.id) { index, entry in
                    DriverRequestChoiceCard(
                        ride: entry.ride, expiresAt: entry.item?.expiresAt,
                        distanceKm: entry.item?.distanceToPickupKm,
                        highlighted: index == 0,
                        isClosest: entry.id == closestId,
                        isBestPaid: entry.id == bestPaidId,
                        blocked: vm.commissionBlocked,
                        onOpen: { route = .ride(entry.ride.id) },
                        onAccept: {
                            // Agree to the passenger's fare as-is: opens MY thread (driver_accepted); the passenger confirms.
                            Task { if await vm.offer(entry.ride, fare: nil) != nil { route = .counter(entry.ride.id) } }
                        },
                        onCounter: { route = .counter(entry.ride.id) },
                        onHide: { hiddenIds.insert(entry.id) })
                    .bubuEnter(2 + index)
                    // New requests slide in from the top with spring.pop; expired / hidden ones fade out.
                    // Reduce Motion: a 150 ms crossfade instead of the slide.
                    .transition(reduceMotion ? .opacity
                                : .asymmetric(insertion: .move(edge: .top).combined(with: .opacity), removal: .opacity))
                }
            }
            if LaunchConfig.delivery && (!vm.queue.filter({ $0.kind != "ride" }).isEmpty || !vm.repository.parcelRequests.isEmpty) {
                BubuNoticeBanner(text: L("driver.requests.deliveries_waiting"), status: .info, icon: "local_shipping",
                                 actionTitle: L("driver.dash.deliveries"), action: { route = .deliveries })
            }
        }
        .animation(reduceMotion ? BubuStageMotion.reducedFade : BubuStageMotion.pop, value: visible.map(\.id))
        .onReceive(ticker) { now = $0 }
        .refreshable { await vm.refresh() }
        .task { await vm.refresh() }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .ride(let id):
                if let entry = rides.first(where: { $0.ride.id == id }) {
                    DriverRideRequestView(ride: entry.ride, expiresAt: entry.item?.expiresAt,
                                          distanceKm: entry.item?.distanceToPickupKm)
                } else {
                    EmptyState(title: L("driver.requests.gone"))
                }
            case .counter(let id):
                if let entry = rides.first(where: { $0.ride.id == id }) {
                    DriverCounterOfferView(ride: entry.ride)
                } else {
                    EmptyState(title: L("driver.requests.gone"))
                }
            case .wallet: DriverWalletView()
            case .activeTrip: DriverActiveTripView()
            case .activeDelivery: DriverActiveDeliveryView()
            case .deliveries: DriverDeliveriesView()
            }
        }
    }
}

/// Violet board request card: rider avatar + rating, distance / ETA to pickup, violet fare, lime badges,
/// "pickup → dropoff · km", expiry bar, Accepter · Proposer · ✕. The first card is glass with a violet border.
struct DriverRequestChoiceCard: View {
    let ride: Ride
    var expiresAt: String?
    var distanceKm: Double?
    var highlighted: Bool
    var isClosest: Bool
    var isBestPaid: Bool
    var blocked: Bool
    let onOpen: () -> Void
    let onAccept: () -> Void
    let onCounter: () -> Void
    let onHide: () -> Void
    @State private var left = 0
    @State private var total = 0
    @State private var flash = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    private var pickupLine: String? {
        let km = distanceKm.map { String(format: "%.1f km", $0) }
        if let km = km, let eta = ride.etaMinutes { return String(format: L("driver.requests.pickup_eta"), km, eta) }
        if let d = distanceKm { return String(format: L("driver.requests.away"), d) }
        return ride.etaMinutes.map { String(format: L("ride.eta_min"), $0) }
    }

    private var routeLine: String {
        var line = ride.pickup.name + " → " + ride.destination.name
        if let km = ride.distanceKm { line += " · " + String(format: "%.1f km", km) }
        return line
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        VStack(alignment: .leading, spacing: 8) {
            Button(action: onOpen) {
                VStack(alignment: .leading, spacing: 8) {
                    HStack(alignment: .top, spacing: 8) {
                        BubuAvatar(name: ride.rider?.fullName ?? "?", size: 36)
                        VStack(alignment: .leading, spacing: 0) {
                            if let rating = ride.rider?.rating, rating > 0 {
                                Text(String(format: "\u{2605} %.1f", rating)).bubuText(.labelMd)
                            } else {
                                Text(ride.rider?.fullName ?? L("driver.requests.passenger")).bubuText(.labelMd).lineLimit(1)
                            }
                            if let pickupLine = pickupLine {
                                Text(pickupLine).bubuText(.caption, color: BubuColor.textSecondary).lineLimit(1)
                            }
                        }
                        Spacer(minLength: 6)
                        VStack(alignment: .trailing, spacing: 4) {
                            Text(formatDZD(requestFare(ride)))
                                .monospacedDigit()
                                .font(BubuFont.font(size: 24, weight: 700, arabic: false))
                                .foregroundColor(BubuColor.electric)
                                .lineLimit(1)
                            if isClosest {
                                BubuLimeBadge(L("driver.requests.sort.closest"))
                            } else if isBestPaid {
                                BubuLimeBadge(L("driver.requests.sort.best_price"))
                            }
                        }
                    }
                    Text(routeLine).bubuText(.labelMd).lineLimit(2)
                    if ride.preferFemaleDriver {
                        WomanDriverBadge(driverSide: true)
                    }
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            if expiresAt != nil && total > 0 {
                BubuExpiryBar(fraction: CGFloat(left) / CGFloat(max(total, 1)))
                .environment(\.layoutDirection, .leftToRight)
                .accessibilityLabel(String(format: "%d:%02d", left / 60, left % 60))
            }
            HStack(spacing: 8) {
                BubuButton(L("driver.requests.accept"), style: .lime, enabled: !blocked, height: 48, action: onAccept)
                Button(action: onCounter) {
                    Text(L("driver.requests.propose")).bubuText(.button, color: BubuColor.ink)
                        .padding(.horizontal, 16)
                        .frame(height: 48)
                        .background(Capsule().fill(Color.white))
                }
                .buttonStyle(BubuPressStyle())
                .disabled(blocked)
                .opacity(blocked ? 0.5 : 1)
                Button(action: onHide) {
                    BubuIcon("close", size: 18, tint: BubuColor.stageDeep)
                        .frame(width: 42, height: 42)
                        .background(Circle().fill(Color.white))
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityLabel(L("driver.requests.hide"))
            }
        }
        .padding(14)
        // Board request card: lavender, radius 24; a new (first) request flashes a lime edge on arrival.
        .background(shape.fill(BubuColor.lavender))
        .overlay(shape.strokeBorder(BubuColor.lime, lineWidth: 2).opacity(flash ? 1 : 0))
        .onAppear {
            guard highlighted, !reduceMotion else { return }
            flash = true
            withAnimation(.easeOut(duration: 0.4).delay(0.4)) { flash = false }
        }
        .onAppear {
            left = BubuServerDate.secondsUntil(expiresAt)
            total = left
        }
        .onReceive(timer) { _ in left = BubuServerDate.secondsUntil(expiresAt) }
    }
}

// MARK: - D22 / D23 request detail (map + bottom sheet)

struct DriverRideRequestView: View {
    let ride: Ride
    var expiresAt: String? = nil
    var distanceKm: Double? = nil
    @EnvironmentObject private var vm: DriverViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var goCounter = false
    @State private var goWallet = false
    @State private var working = false

    private var fare: Int { ride.proposedFare ?? ride.fareDZD }

    /// A counter is allowed unless the wallet blocks the driver (the existing negotiation flow decides the rest).
    private var canCounter: Bool { !vm.commissionBlocked }

    /// +5 %, +10 %, +15 % of the proposed price, rounded to the nearest 5 DA, capped at 3x (see CounterSuggestions).
    private var suggestions: [Int] { canCounter ? CounterSuggestions.forFare(fare) : [] }

    private var subtitle: String {
        let parts: [String?] = [ride.distanceKm.map { String(format: "%.1f km", $0) },
                                ride.durationMinutes.map { "~\($0) min" },
                                distanceKm.map { String(format: L("driver.requests.away"), $0) }]
        return parts.compactMap { $0 }.joined(separator: " \u{2022} ")
    }

    var body: some View {
        BubuMapSheet(map: { DriverRouteMap(from: ride.pickup, to: ride.destination) },
                     overlay: {
                         DriverMapTopRow(pill: vm.isOnline ? L("driver.status.online") : L("driver.status.offline"),
                                         pillColor: vm.isOnline ? BubuColor.success : BubuColor.textTertiary,
                                         onBack: { dismiss() })
                     },
                     sheet: {
            // Short sheets sit as they are; on a small screen the same content scrolls.
            ViewThatFits(in: .vertical) {
                sheetContent
                ScrollView { sheetContent }
            }
        })
        .toolbar(.hidden, for: .navigationBar)
        .modifier(BubuChromeHider(active: true))
        .navigationDestination(isPresented: $goCounter) { DriverCounterOfferView(ride: ride) }
        .navigationDestination(isPresented: $goWallet) { DriverWalletView() }
    }

    @ViewBuilder private var sheetContent: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("driver.requests.new_ride")).bubuText(.title)
                    Text(subtitle).stageBody(BubuColor.textSecondary)
                }
                Spacer()
                DriverCountdownChip(expiresAt: expiresAt)
            }
            BubuRouteCard(pickupTitle: L("driver.req.pickup"), pickup: ride.pickup.name,
                          dropoffTitle: L("driver.req.dropoff"), dropoff: ride.destination.name)
            riderPanel
            if vm.commissionBlocked {
                DriverWalletBlockedBanner { goWallet = true }
            }
            if let error = vm.acceptError ?? vm.negotiationMessage {
                Text(error).stageBody(BubuColor.danger)
            }
            // Large lime "Accepter pour X DA": agrees to the proposed price (opens MY thread, the passenger confirms).
            BubuButton(String(format: L("dp.rq_accept_for"), formatDZD(fare)), style: .lime,
                       enabled: !vm.commissionBlocked, loading: working) {
                Task {
                    working = true
                    if await vm.offer(ride, fare: nil) != nil { goCounter = true }
                    working = false
                }
            }
            if !vm.commissionBlocked {
                Text(L("dp.rq_accept_note")).stageBody(BubuColor.textSecondary).multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
            }
            if canCounter {
                Text(L("dp.rq_propose")).stageBody(BubuColor.textSecondary).multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
                HStack(spacing: 8) {
                    ForEach(suggestions, id: \.self) { amount in
                        suggestionChip(formatDZD(amount)) {
                            Task {
                                working = true
                                if await vm.offer(ride, fare: amount) != nil { goCounter = true }
                                working = false
                            }
                        }
                    }
                    // Free amount: the existing counter-offer page.
                    Button(action: { goCounter = true }) {
                        BubuIcon("edit", size: 22, tint: BubuColor.stageDeep)
                            .frame(maxWidth: .infinity, minHeight: 52)
                            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(BubuColor.lavender))
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(BubuPressStyle())
                    .accessibilityLabel(L("dp.rq_other"))
                }
            }
            BubuButton(L("dp.close"), style: .glass) { dismiss() }
            StageTextLink(L("dp.rq_decline")) {
                Task { await vm.decline(ride); dismiss() }
            }
        }
    }

    private func suggestionChip(_ text: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(text)
                .monospacedDigit()
                .stageLabel(BubuColor.stageDeep, weight: 700)
                .lineLimit(1)
                .minimumScaleFactor(0.7)
                .frame(maxWidth: .infinity, minHeight: 52)
                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(BubuColor.lavender))
                .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
        .disabled(working)
    }

    private var riderPanel: some View {
        BubuPanel(tint: BubuColor.surfaceLow.opacity(0.6)) {
            HStack {
                BubuAvatar(name: ride.rider?.fullName ?? "?", size: 44)
                VStack(alignment: .leading, spacing: 0) {
                    Text(ride.rider?.fullName ?? L("driver.requests.passenger")).bubuText(.bodyLg)
                    if let rating = ride.rider?.rating, rating > 0 {
                        Text(String(format: "%.1f \u{2605} %@", rating, L("driver.requests.passenger_suffix")))
                            .stageBody(BubuColor.textSecondary)
                    }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 0) {
                    Text(L(ride.proposedFare != nil ? "negotiation.passenger_offer" : "ride.fare"))
                        .bubuText(.labelMd, color: BubuColor.onLightBlue)
                    Text(formatDZD(fare)).bubuText(.heading, color: BubuColor.onLightBlue)
                }
            }
        }
    }
}

// MARK: - D26-D29 counter-offer (multi-driver thread: POST /rides/:id/driver-offers, /driver-offers/:id/counter|accept|reject)

struct DriverCounterOfferView: View {
    let ride: Ride
    @EnvironmentObject private var vm: DriverViewModel
    @State private var fare = 0
    @State private var working = false
    @State private var goTrip = false

    private var passengerOffer: Int { ride.proposedFare ?? ride.fareDZD }
    private var thread: DriverOfferThread? { vm.thread(for: ride.id) }

    private func time(_ raw: String?) -> String { BubuServerDate.dateTime(raw) }

    private func eventText(_ e: DriverOfferEvent) -> String {
        let amount = e.fareDZD.map { formatDZD($0) } ?? ""
        switch (e.actorRole, e.eventType) {
        case ("passenger", "counteroffer"): return String(format: L("driver.counter.passenger_countered"), amount)
        case ("passenger", "accepted"): return String(format: L("driver.counter.passenger_confirmed"), amount)
        case ("driver", "driver_accepted"): return String(format: L("driver.counter.you_agreed"), amount)
        case ("driver", _): return String(format: L("driver.counter.you_proposed"), amount)
        case ("system", "expired"): return L("negotiation.thread.expired")
        case ("system", _): return L("negotiation.thread.closed")
        default: return String(format: L("driver.counter.passenger_proposed"), amount)
        }
    }

    var body: some View {
        BubuScreen(title: L("driver.counter.title"), scrolls: true) {
            BubuWhiteCard {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("negotiation.passenger_offer")).bubuText(.labelMd, color: BubuColor.textSecondary)
                        BubuCountUpText(text: formatDZD(passengerOffer), style: .display)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 2) {
                        Text(L("driver.counter.route")).bubuText(.labelMd, color: BubuColor.textSecondary)
                        Text("\(ride.pickup.name) \u{2192} \(ride.destination.name)")
                            .bubuText(.body).multilineTextAlignment(.trailing).lineLimit(2)
                    }
                }
            }
            if let message = vm.negotiationMessage {
                BubuNoticeBanner(text: message, status: .danger, icon: "error_circle")
            }
            content
            history
        }
        .bubuFooter { footer }
        .onAppear {
            if fare == 0 { fare = CounterSuggestions.forFare(passengerOffer).first ?? (max(passengerOffer, ride.fareDZD) + 50) }
        }
        .task {
            // Poll my thread every 2.5 s (D27 waiting -> D28 accepted / D29 rejected).
            while !Task.isCancelled {
                await vm.refreshMyOffers()
                try? await Task.sleep(for: .seconds(2.5))
            }
        }
        .navigationDestination(isPresented: $goTrip) { DriverActiveTripView() }
        .onChange(of: vm.activeTrip?.id) { _, id in if id != nil { goTrip = true } }
    }

    @ViewBuilder private var content: some View {
        if let t = thread {
            switch t.status {
            case "accepted":
                SuccessState(title: L("driver.counter.accepted"),
                             message: String(format: L("driver.counter.accepted_sub"), formatDZD(t.currentFareDZD)))
            case "rejected", "expired", "closed_other_selected", "closed_ride_cancelled":
                ErrorState(title: t.status == "closed_other_selected" ? L("driver.counter.closed_other") : L("driver.counter.declined"),
                           message: t.status == "closed_other_selected" ? L("driver.counter.closed_other_sub") : L("driver.counter.declined_sub"))
            default:
                if t.driverCanRespond {
                    // Passenger countered: Reject / Accept <price> / counter again.
                    GlassCard {
                        VStack(spacing: 8) {
                            Text(String(format: L("driver.counter.passenger_countered"), formatDZD(t.currentFareDZD)))
                                .bubuText(.heading).multilineTextAlignment(.center)
                            if t.secondsLeft > 0 {
                                Text(String(format: L("driver.counter.expires_in"), t.secondsLeft))
                                    .bubuText(.caption)
                            }
                        }
                        .frame(maxWidth: .infinity)
                    }
                    composeCard
                } else {
                    GlassCard {
                        VStack(spacing: 10) {
                            BubuSpinner(size: 28)
                            Text(t.status == "driver_accepted" ? L("driver.counter.waiting_confirm") : L("driver.counter.waiting"))
                                .bubuText(.heading).multilineTextAlignment(.center)
                            Text(String(format: L("driver.counter.waiting_sub"), formatDZD(t.currentFareDZD)))
                                .bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                        }
                        .frame(maxWidth: .infinity)
                    }
                }
            }
        } else {
            composeCard
        }
    }

    private var composeCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            BubuCapsLabel(L("driver.counter.your"))
            // Suggested prices: +5 %, +10 %, +15 % of the proposed price, rounded to 5 DA, capped at 3x (CounterSuggestions).
            BubuAmountStepper(value: $fare, step: 50, minValue: 0,
                              quickPicks: CounterSuggestions.forFare(passengerOffer))
        }
        .bubuEnter(1)
    }

    @ViewBuilder private var footer: some View {
        if let t = thread {
            if t.driverCanRespond {
                VStack(spacing: 10) {
                    BubuButton(String(format: L("driver.counter.send"), formatDZD(fare)), enabled: fare > 0, loading: working) {
                        Task { working = true; _ = await vm.counter(t, fare: fare); working = false }
                    }
                    HStack(spacing: 12) {
                        BubuButton(L("driver.requests.decline"), style: .destructive, height: 48) {
                            Task { _ = await vm.withdraw(t) }
                        }
                        BubuButton(String(format: L("driver.counter.accept_price"), formatDZD(t.currentFareDZD)),
                                   style: .glass, height: 48) {
                            Task { working = true; _ = await vm.agree(t); working = false }
                        }
                    }
                }
            } else if t.isActive {
                BubuButton(L("driver.counter.withdraw"), style: .destructive) { Task { _ = await vm.withdraw(t) } }
            } else if t.status == "rejected" || t.status == "expired" {
                BubuButton(String(format: L("driver.counter.send"), formatDZD(fare)), enabled: fare > 0, loading: working) {
                    Task { working = true; _ = await vm.offer(ride, fare: fare); working = false }
                }
            } else if t.status == "accepted" {
                BubuButton(L("driver.counter.go_trip"), trailingIcon: "arrow_forward") { goTrip = true }
            }
        } else {
            BubuButton(String(format: L("driver.counter.send"), formatDZD(fare)), enabled: fare > 0, loading: working) {
                Task { working = true; _ = await vm.offer(ride, fare: fare); working = false }
            }
        }
    }

    @ViewBuilder private var history: some View {
        BubuWhiteCard {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    Text(L("driver.counter.history")).bubuText(.label)
                    Spacer()
                    if let t = thread, t.isActive { StatusBadge(L("driver.counter.awaiting"), status: .warning) }
                }
                Text(String(format: L("driver.counter.passenger_proposed"), formatDZD(passengerOffer)))
                    .bubuText(.body, color: BubuColor.textSecondary)
                if let t = thread {
                    ForEach(t.events) { e in
                        Text("\(time(e.createdAt)) \u{2022} \(eventText(e))")
                            .bubuText(.body, color: e.actorRole == "passenger" ? BubuColor.navy : BubuColor.textSecondary)
                    }
                }
            }
        }
    }
}

// MARK: - D30-D36 active trip

struct DriverActiveTripView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var advanceError: String?
    @State private var cashMessage: String?
    @State private var working = false
    @State private var finishedRide: Ride?
    @State private var finishedFare: Int?
    @State private var showCompleteConfirm = false

    private func openMaps(to place: Place) {
        guard place.latitude != 0 || place.longitude != 0 else { return }
        let item = MKMapItem(placemark: MKPlacemark(coordinate: CLLocationCoordinate2D(latitude: place.latitude,
                                                                                         longitude: place.longitude)))
        item.openInMaps(launchOptions: [MKLaunchOptionsDirectionsModeKey: MKLaunchOptionsDirectionsModeDriving])
    }

    var body: some View {
        Group {
            if let ride = vm.activeRide {
                active(ride)
            } else if let ride = finishedRide {
                completed(ride)
            } else {
                BubuScreen(title: L("driver.trip.title")) {
                    EmptyState(title: L("driver.trip.none"))
                }
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .modifier(BubuChromeHider(active: true))
        .onAppear { if let ride = vm.activeRide { finishedRide = ride } }
        .bubuDialog(isPresented: $showCompleteConfirm, title: L("driver.trip.complete_ride"),
                    message: L("driver.trip.complete_confirm"), icon: "check_circle",
                    confirmTitle: L("driver.trip.complete_ride"), dismissTitle: L("common.cancel")) {
            Task {
                working = true
                let fare = vm.activeRide?.fareDZD
                if await vm.completeTrip() { finishedFare = fare } else { advanceError = L("driver.trip.advance_failed") }
                working = false
            }
        }
    }

    @ViewBuilder private func active(_ ride: Ride) -> some View {
        let status = vm.activeTrip?.status
        let goingToPickup = status == nil || status == .matched || status == .driverEnRoute || status == .arrived
        let target = goingToPickup ? ride.pickup : ride.destination
        BubuMapSheet(map: { DriverRouteMap(from: ride.pickup, to: ride.destination) },
                     overlay: {
                         DriverMapTopRow(pill: status.map { L("trip.status.\($0.rawValue)") } ?? L("driver.trip.title"),
                                         pillColor: BubuColor.navy, onBack: { dismiss() })
                     },
                     sheet: {
            // Violet board "Chauffeur · Course": passenger row with the violet fare, target, route, stats, actions.
            HStack(spacing: 10) {
                BubuAvatar(name: ride.rider?.fullName ?? "?", size: 46)
                VStack(alignment: .leading, spacing: 0) {
                    Text(ride.rider?.fullName ?? L("driver.trip.passenger")).bubuText(.label).lineLimit(1)
                    if let rating = ride.rider?.rating, rating > 0 {
                        Text(String(format: "%@ \u{00B7} \u{2605} %.1f", L("driver.trip.passenger"), rating))
                            .bubuText(.caption, color: BubuColor.textSecondary)
                    }
                }
                Spacer()
                VStack(alignment: .trailing, spacing: 4) {
                    Text(formatDZD(ride.fareDZD))
                        .font(BubuFont.font(size: 20, weight: 800, arabic: false))
                        .foregroundColor(BubuColor.navy)
                    BubuLimeBadge(L("payment.cash"))
                }
            }
            .bubuEnter(0)
            VStack(alignment: .leading, spacing: 2) {
                Text(L(goingToPickup ? "driver.trip.pickup_at" : "driver.trip.dropoff_at"))
                    .bubuText(.caption, color: BubuColor.textSecondary)
                Text(target.name).bubuText(.heading).lineLimit(2)
            }
            BubuRouteDrive(progress: goingToPickup ? 0.35 : 0.8).bubuEnter(1)
            BubuPanel(tint: Color.white) {
                HStack {
                    stat(L("driver.trip.passenger"), ride.rider?.fullName ?? "\u{2014}")
                    stat(L("driver.trip.distance"), ride.distanceKm.map { String(format: "%.1f km", $0) } ?? "\u{2014}")
                    stat(L("driver.trip.eta"), vm.activeTrip?.etaMinutes.map { "\($0) min" } ?? "\u{2014}")
                }
            }
            SyncStateBadge(state: ride.syncState)
            if target.latitude != 0 || target.longitude != 0 {
                BubuButton(L("driver.trip.navigate"), style: .glass, leadingIcon: "navigation", height: 48) {
                    openMaps(to: target)
                }
            }
            if let error = advanceError { Text(error).bubuText(.bodySm, color: BubuColor.burgundy) }
            if let next = vm.nextTripStatus {
                BubuButton(next == .completed ? L("driver.trip.complete_ride") : L("driver.trip.next_\(next.rawValue)"),
                           loading: working) {
                    if next == .completed { showCompleteConfirm = true; return }
                    Task {
                        working = true
                        if await vm.advanceTrip(to: next) { advanceError = nil } else { advanceError = L("driver.trip.advance_failed") }
                        working = false
                    }
                }
            }
            SafetyRow(ride: ride)
        })
    }

    private func stat(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(label).bubuText(.bodySm, color: BubuColor.textSecondary)
            Text(value).bubuText(.label).lineLimit(1).minimumScaleFactor(0.7)
        }
        .frame(maxWidth: .infinity)
    }

    // D35 / D36 summary + cash handover confirmation
    @ViewBuilder private func completed(_ ride: Ride) -> some View {
        BubuScreen(title: L("driver.trip.completed_title"), showsBack: false) {
            BubuCheckBadge(size: 96).frame(maxWidth: .infinity)
            Text(L("driver.trip.completed_title")).bubuText(.heading).frame(maxWidth: .infinity)
            Text(L("driver.trip.completed_sub")).bubuText(.body, color: BubuColor.textSecondary)
                .multilineTextAlignment(.center).frame(maxWidth: .infinity)
            BubuCountUpText(text: formatDZD(finishedFare ?? vm.lastCompletedFare ?? ride.fareDZD), style: .displayLg,
                            color: BubuColor.navy)
                .frame(maxWidth: .infinity)
                .bubuEnter(0)
            GlassCard {
                VStack(spacing: 10) {
                    BubuKeyValueRow(label: L("ride.fare"),
                                    value: formatDZD(finishedFare ?? vm.lastCompletedFare ?? ride.fareDZD), emphasized: true)
                    BubuKeyValueRow(label: L("driver.trip.route"), value: "\(ride.pickup.name) \u{2192} \(ride.destination.name)")
                    BubuKeyValueRow(label: L("payment.method"), value: L("payment.cash"))
                }
            }
            // No commission line: the platform fee comes off the prepaid wallet and is never printed
            // in the product. The banner here also still described the old weekly settlement.
            if let cashMessage = cashMessage { Text(cashMessage).bubuText(.bodySm, color: BubuColor.textSecondary) }
            BubuButton(L("payment.confirm_cash"), style: .glass, enabled: NetworkMonitor.shared.isOnline) {
                Task {
                    let ok = await vm.confirmCashForRide(ride.id)
                    cashMessage = ok ? L("payment.cash_confirmed") : L("payment.cash_not_found")
                }
            }
            BubuButton(L("driver.trip.back_home")) { finishedRide = nil; dismiss() }
        }
    }
}

// MARK: - D37-D44 deliveries (food couriers, goods, parcels)

struct DriverDeliveriesView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @StateObject private var foodVM = FoodOrderViewModel()
    @State private var route: DriverRequestRoute?

    private var activeFood: [FoodOrder] {
        foodVM.courierQueue.filter { $0.status != "delivered" && $0.status != "cancelled" }
    }
    private var deliveryQueue: [DriverQueueItem] { vm.queue.filter { $0.kind != "ride" } }

    var body: some View {
        BubuScreen(title: L("driver.dash.deliveries"), subtitle: L("driver.dash.deliveries_sub")) {
            OfflineBanner()
            if vm.commissionBlocked || foodVM.commissionBlocked {
                DriverWalletBlockedBanner { route = .wallet }
            }
            if let message = vm.deliveryMessage { BubuNoticeBanner(text: message, status: .danger, icon: "error_circle") }
            if vm.activeParcel != nil || vm.activeGoods != nil {
                GlassListRow(title: L("driver.dash.active_trip"),
                             subtitle: vm.activeParcel?.recipientName ?? vm.activeGoods?.dropoffAddress,
                             icon: "local_shipping", showChevron: true, onTap: { route = .activeDelivery })
            }
            SectionHeader(L("food.courier.title"))
            if foodVM.isLoadingCourierQueue && foodVM.courierQueue.isEmpty {
                SkeletonList(count: 2)
            } else if activeFood.isEmpty {
                EmptyState(title: L("food.courier.empty"), illustration: "food_bag")
            } else {
                ForEach(activeFood) { order in
                    CourierFoodOrderRow(order: order, blocked: vm.commissionBlocked || foodVM.commissionBlocked)
                        .environmentObject(foodVM)
                }
            }
            if let message = foodVM.courierMessage { Text(message).bubuText(.bodySm, color: BubuColor.textSecondary) }
            SectionHeader(L("driver.parcels.title"))
            if deliveryQueue.isEmpty && vm.repository.parcelRequests.isEmpty {
                Text(L("driver.delivery_requests.note")).bubuText(.bodySm, color: BubuColor.textSecondary)
            }
            ForEach(deliveryQueue) { item in
                DriverQueueDeliveryCard(item: item, blocked: vm.commissionBlocked) {
                    Task { if await vm.acceptDelivery(item) { route = .activeDelivery } }
                }
                .transition(BubuMotionKit.listItem)
            }
            ForEach(vm.repository.parcelRequests) { parcel in
                DriverParcelRow(parcel: parcel)
            }
        }
        .bubuListAnimation(value: deliveryQueue.map(\.id))
        .refreshable {
            await vm.refresh()
            await foodVM.loadCourierQueue()
        }
        .task {
            await vm.refresh()
            await foodVM.loadCourierQueue()
        }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .wallet: DriverWalletView()
            case .activeDelivery: DriverActiveDeliveryView()
            default: EmptyView()
            }
        }
    }
}

/// D39 / D45-D47 queue entry for goods or a parcel: route panel + fee + Accept.
struct DriverQueueDeliveryCard: View {
    let item: DriverQueueItem
    var blocked: Bool = false
    let onAccept: () -> Void

    var body: some View {
        let isParcel = item.parcel != nil
        BubuRequestCard(icon: isParcel ? "inventory_2" : "local_shipping",
                        kindLabel: L(isParcel ? "driver.req.parcel" : "driver.req.goods"),
                        fare: formatDZD(item.parcel?.priceDZD ?? item.goods?.fareDZD ?? 0),
                        pickup: item.parcel?.pickup.name ?? item.goods?.pickupAddress ?? "",
                        dropoff: item.parcel?.destination.name ?? item.goods?.dropoffAddress ?? "",
                        detail: item.parcel?.description ?? item.goods?.description,
                        distance: item.distanceToPickupKm.map { String(format: L("driver.requests.away"), $0) }) {
            VStack(spacing: 8) {
                if item.parcel?.preferFemaleDriver == true || item.goods?.preferFemaleDriver == true {
                    HStack { WomanDriverBadge(driverSide: true); Spacer() }
                }
                BubuButton(L("driver.requests.accept"), enabled: !blocked, height: 48, action: onAccept)
                HStack {
                    Spacer()
                    DriverCountdownChip(expiresAt: item.expiresAt, tint: BubuColor.lightBurgundy, fg: BubuColor.burgundy)
                }
            }
        }
    }
}

/// Courier food order (D38/D43/D44): accept -> pick up -> PIN-only confirmation.
struct CourierFoodOrderRow: View {
    @EnvironmentObject private var foodVM: FoodOrderViewModel
    var order: FoodOrder
    var blocked: Bool = false
    @State private var pin = ""
    @State private var message: String?
    @State private var working = false

    private var unassigned: Bool { order.driverId == nil && order.status == "placed" }

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    GlassIconTile("restaurant", size: BubuSize.iconTileSm, tint: BubuColor.lightBurgundy)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(order.restaurant?.name ?? L("food.title")).bubuText(.label)
                        Text(order.items.map { "\($0.quantity)x \($0.name)" }.joined(separator: ", "))
                            .bubuText(.bodySm, color: BubuColor.textSecondary).lineLimit(2)
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 0) {
                        Text(L("driver.food.fee")).bubuText(.labelSm, color: BubuColor.burgundy)
                        Text(formatDZD(order.deliveryFeeDZD)).bubuText(.price, color: BubuColor.burgundy)
                    }
                }
                BubuRouteCard(pickupTitle: L("driver.req.pickup"), pickup: order.restaurant?.name ?? "",
                              dropoffTitle: L("driver.req.dropoff"), dropoff: order.deliveryAddress, pickupIcon: "restaurant")
                BubuKeyValueRow(label: L("driver.food.collect"), value: formatDZD(order.totalDZD))
                if unassigned {
                    BubuButton(L("driver.requests.accept"), style: .burgundy, enabled: !blocked, loading: working, height: 48) {
                        Task { working = true; _ = await foodVM.acceptFood(order: order); working = false }
                    }
                } else if order.status == "ready" {
                    BubuButton(L("driver.food.picked_up"), style: .burgundy, loading: working, height: 48) {
                        Task { working = true; _ = await foodVM.markPickedUp(order: order); working = false }
                    }
                } else if order.status == "picked_up" {
                    Text(L("driver.food.ask_pin")).bubuText(.label)
                    let pinLength = DeliveryPinPolicy.length(serverPinLength: order.pinLength)
                    BubuPinEntry(pin: $pin, length: pinLength, error: nil)
                    BubuAsyncButton(L("parcel.pin.confirm"), style: .burgundy,
                                    enabled: DeliveryPinPolicy.isComplete(pin, length: pinLength),
                                    leadingIcon: "verified", height: 48) {
                        let ok = await foodVM.confirmFoodDelivery(order: order, pin: pin)
                        message = ok ? L("food.courier.confirmed") : (foodVM.courierMessage ?? L("food.courier.failed"))
                        return ok
                    }
                } else {
                    StatusBadge(order.status, status: .info)
                }
                if let message = message { Text(message).bubuText(.bodySm, color: BubuColor.textSecondary) }
            }
        }
    }
}

// MARK: - D43 / D46-D50 active parcel / goods delivery (PIN-only)

struct DriverActiveDeliveryView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @Environment(\.dismiss) private var dismiss
    @State private var pin = ""
    @State private var pinError: String?
    @State private var working = false
    @State private var done = false

    var body: some View {
        BubuScreen(title: L("driver.delivery.active_title")) {
            if done {
                SuccessState(title: L("driver.delivery.completed"), message: L("driver.delivery.completed_sub"),
                             actionTitle: L("driver.trip.back_home")) { dismiss() }
            } else if let parcel = vm.activeParcel {
                GlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            StatusBadge(L("driver.delivery.pin_only"), status: .burgundy)
                            Spacer()
                            Text(formatDZD(parcel.priceDZD)).bubuText(.price, color: BubuColor.navy)
                        }
                        Text(parcel.recipientName).bubuText(.heading)
                        Text(L(parcel.stage.labelKey)).bubuText(.body, color: BubuColor.textSecondary)
                        BubuRouteCard(pickupTitle: L("driver.req.pickup"), pickup: parcel.pickup.name,
                                      dropoffTitle: L("driver.req.dropoff"), dropoff: parcel.destination.name)
                    }
                }
                if parcel.stage != .delivered {
                    BubuButton(L("parcel.stage.advance"), style: .glass, loading: working, height: 48) {
                        Task { working = true; _ = await vm.advanceActiveParcel(); working = false }
                    }
                }
                pinCard(length: DeliveryPinPolicy.length(serverPinLength: parcel.pinLength)) { await confirmParcel(parcel) }
            } else if let goods = vm.activeGoods {
                GlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            StatusBadge(L("driver.delivery.pin_only"), status: .burgundy)
                            Spacer()
                            Text(formatDZD(goods.fareDZD)).bubuText(.price, color: BubuColor.navy)
                        }
                        Text(L(goods.category.labelKey)).bubuText(.heading)
                        BubuRouteCard(pickupTitle: L("driver.req.pickup"), pickup: goods.pickupAddress,
                                      dropoffTitle: L("driver.req.dropoff"), dropoff: goods.dropoffAddress)
                    }
                }
                if goods.status == "matched" || goods.status == "picked_up" {
                    BubuButton(goods.status == "matched" ? L("driver.food.picked_up") : L("parcel.stage.advance"),
                               style: .glass, loading: working, height: 48) {
                        Task { working = true; _ = await vm.advanceActiveGoods(); working = false }
                    }
                }
                pinCard(length: DeliveryPinPolicy.length(serverPinLength: goods.pinLength)) { await confirmGoods() }
            } else {
                EmptyState(title: L("driver.trip.none"))
            }
        }
    }

    private func pinCard(length: Int, _ confirm: @escaping () async -> Bool) -> some View {
        GlassCard {
            VStack(spacing: 12) {
                Text(L("driver.delivery.ask_pin")).bubuText(.label).multilineTextAlignment(.center)
                BubuPinEntry(pin: $pin, length: length, error: pinError)
                Text(L("driver.delivery.pin_note")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    .multilineTextAlignment(.center)
                if vm.lastPinConfirmQueued {
                    StatusBadge(L("pin.offline.pending"), status: .warning)
                        .bubuPopIn()
                }
                BubuAsyncButton(L("driver.delivery.verify"), enabled: DeliveryPinPolicy.isComplete(pin, length: length),
                                leadingIcon: "verified") {
                    await confirm()
                }
            }
            .frame(maxWidth: .infinity)
        }
    }

    private func outcomeMessage() -> String {
        switch vm.lastPinOutcome {
        case .pendingSync?: return L("pin.offline.pending")
        case .failed(let message)?: return message
        default: return L("parcel.pin.failed")
        }
    }

    private func confirmParcel(_ parcel: Parcel) async -> Bool {
        if await vm.confirmParcelDelivery(parcelId: parcel.id, pin: pin) {
            vm.finishParcel(parcel)
            pinError = nil
            done = true
            return true
        }
        pinError = outcomeMessage()
        return false
    }

    private func confirmGoods() async -> Bool {
        if await vm.confirmGoodsDelivery(pin: pin) {
            pinError = nil
            done = true
            return true
        }
        pinError = outcomeMessage()
        return false
    }
}

/// Parcel row used inside lists: advance a stage, or confirm with the recipient PIN (PIN-only, never a scan).
struct DriverParcelRow: View {
    @EnvironmentObject private var vm: DriverViewModel
    var parcel: Parcel
    @State private var pin = ""
    @State private var message: String?

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                HStack {
                    GlassIconTile("inventory_2", size: BubuSize.iconTileSm)
                    VStack(alignment: .leading, spacing: 0) {
                        Text(parcel.recipientName).bubuText(.label)
                        Text(L(parcel.stage.labelKey)).bubuText(.bodySm, color: BubuColor.textSecondary)
                    }
                    Spacer()
                    Text(formatDZD(parcel.priceDZD)).bubuText(.price, color: BubuColor.navy)
                }
                BubuButton(L("parcel.stage.advance"), style: .glass, enabled: parcel.stage != .delivered, height: 44) {
                    Task { if await vm.advanceParcelStage(parcel) != nil { message = L("parcel.stage.advanced") } }
                }
                let pinLength = DeliveryPinPolicy.length(serverPinLength: parcel.pinLength)
                BubuPinEntry(pin: $pin, length: pinLength)
                BubuAsyncButton(L("parcel.pin.confirm"), enabled: DeliveryPinPolicy.isComplete(pin, length: pinLength),
                                leadingIcon: "verified", height: 48) {
                    let ok = await vm.confirmParcelDelivery(parcelId: parcel.id, pin: pin)
                    if ok {
                        message = L("parcel.pin.confirmed")
                    } else if case .failed(let m)? = vm.lastPinOutcome {
                        message = m
                    } else {
                        message = vm.lastPinConfirmQueued ? L("pin.offline.pending") : L("parcel.pin.failed")
                    }
                    return ok
                }
                if let message = message { Text(message).bubuText(.bodySm, color: BubuColor.textSecondary) }
            }
        }
    }
}
