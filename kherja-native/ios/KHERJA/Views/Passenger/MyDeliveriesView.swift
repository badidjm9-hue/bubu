import SwiftUI
import UIKit
import SwiftData

// P51 My deliveries · P52 Delivery details · P53 My parcels · P54 Parcel details.
// "My Deliveries" tab hosts a segmented Deliveries | Parcels. Goods deliveries come from
// `GET /goods-deliveries`; parcels from the SwiftData cache + `GET /parcels`. There is no passenger list
// endpoint for food orders, so food orders are tracked from the order confirmation screen only.
// Visual check: NOT VERIFIED (needs macOS).

/// Shared status vocabulary for goods deliveries and food orders (server enums).
enum DeliveryStatusInfo {
    static let goodsSteps = ["created", "searching", "matched", "picked_up", "in_transit", "delivered"]
    static let foodSteps = ["placed", "confirmed", "preparing", "ready", "picked_up", "delivered"]

    static func label(_ raw: String) -> String {
        let known = ["created", "searching", "matched", "picked_up", "in_transit", "delivered", "cancelled",
                     "failed", "placed", "confirmed", "preparing", "ready"]
        if known.contains(raw) { return L("delivery.status.\(raw)") }
        return raw.replacingOccurrences(of: "_", with: " ").capitalized
    }

    static func badge(_ raw: String) -> BubuStatus {
        switch raw {
        case "delivered": return .success
        case "cancelled", "failed": return .burgundy
        case "created", "placed", "searching": return .warning
        default: return .info
        }
    }

    static func timeline(steps: [String], current: String) -> [TimelineStep] {
        let index = steps.firstIndex(of: current) ?? 0
        return steps.enumerated().map { i, step in
            TimelineStep(title: label(step), done: i <= index, current: i == index && current != "delivered")
        }
    }
}

struct MyDeliveriesContent: View {
    @Binding var segment: Int
    let deliveries: [GoodsDelivery]
    let parcels: [ParcelRowItem]
    let isLoading: Bool
    let onSelectDelivery: (UUID) -> Void
    let onSelectParcel: (UUID) -> Void
    let onNewDelivery: () -> Void
    let onNewParcel: () -> Void

    var body: some View {
        BubuScreen(title: L("tab.my_deliveries"), showsBack: false) {
            OfflineBanner()
            BubuSegmentedTabs(tabs: [L("deliveries.segment_deliveries"), L("deliveries.segment_parcels")],
                              selected: $segment)
            if segment == 0 { deliveriesList } else { parcelsList }
        }
    }

    @ViewBuilder private var deliveriesList: some View {
        if isLoading && deliveries.isEmpty {
            SkeletonList(count: 3)
        } else if deliveries.isEmpty {
            EmptyState(title: L("deliveries.empty"), message: L("deliveries.empty_body"),
                       actionTitle: L("deliveries.new"), action: onNewDelivery, illustration: "food_bag")
        } else {
            ForEach(deliveries) { delivery in
                GlassCard(padding: 14, onTap: { onSelectDelivery(delivery.id) }) {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .top) {
                            GlassIconTile("goods_delivery", size: BubuSize.iconTileSm)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(L(delivery.category.labelKey)).bubuText(.label)
                                Text("\(delivery.pickupAddress) → \(delivery.dropoffAddress)")
                                    .bubuText(.caption).lineLimit(2)
                            }
                            Spacer(minLength: 6)
                            BubuIcon("chevron_right", size: 18, mirror: true)
                        }
                        HStack {
                            StatusBadge(DeliveryStatusInfo.label(delivery.status),
                                        status: DeliveryStatusInfo.badge(delivery.status))
                            Spacer()
                            Text(formatDZD(delivery.fareDZD)).bubuText(.priceSm, color: BubuColor.blue)
                        }
                    }
                }
            }
        }
    }

    @ViewBuilder private var parcelsList: some View {
        if parcels.isEmpty {
            EmptyState(title: L("parcels.empty"), message: L("parcels.empty_body"),
                       actionTitle: L("parcel.book_title"), action: onNewParcel, illustration: "parcel_box")
        } else {
            ForEach(parcels) { parcel in
                GlassCard(padding: 14, onTap: { onSelectParcel(parcel.id) }) {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack(alignment: .top) {
                            GlassIconTile("parcel", size: BubuSize.iconTileSm)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(parcel.recipient).bubuText(.label)
                                Text(parcel.destination).bubuText(.caption).lineLimit(1)
                            }
                            Spacer(minLength: 6)
                            BubuIcon("chevron_right", size: 18, mirror: true)
                        }
                        HStack {
                            StatusBadge(L(parcel.stage.labelKey), status: parcel.stage == .delivered ? .success : .info)
                            if parcel.syncState != .confirmedOnline { SyncStateBadge(state: parcel.syncState) }
                            Spacer()
                            Text(formatDZD(parcel.priceDZD)).bubuText(.priceSm, color: BubuColor.blue)
                        }
                    }
                }
            }
        }
    }
}

struct ParcelRowItem: Identifiable {
    let id: UUID
    let recipient: String
    let destination: String
    let priceDZD: Int
    let stage: ParcelStage
    let syncState: SyncState
}

/// Wired My Deliveries tab.
struct MyDeliveriesView: View {
    @Binding var segment: Int
    @Query(sort: \StoredParcel.createdAt, order: .reverse) private var storedParcels: [StoredParcel]
    @StateObject private var goodsVM = GoodsDeliveryViewModel()
    @Environment(\.modelContext) private var context
    @State private var isLoading = true
    @State private var selectedDelivery: UUID?
    @State private var selectedParcel: UUID?
    @State private var route: PassengerHomeRoute?

    private var parcelItems: [ParcelRowItem] {
        return storedParcels.map {
            ParcelRowItem(id: $0.id, recipient: $0.recipientName, destination: $0.destinationName,
                          priceDZD: $0.priceDZD, stage: $0.stage, syncState: $0.syncState)
        }
    }

    var body: some View {
        MyDeliveriesContent(
            segment: $segment, deliveries: goodsVM.deliveries, parcels: parcelItems, isLoading: isLoading,
            onSelectDelivery: { selectedDelivery = $0 }, onSelectParcel: { selectedParcel = $0 },
            onNewDelivery: { route = .delivery }, onNewParcel: { route = .parcels })
            .navigationDestination(item: $selectedDelivery) { id in
                if let delivery = goodsVM.deliveries.first(where: { $0.id == id }) {
                    DeliveryDetailsView(delivery: delivery)
                }
            }
            .navigationDestination(item: $selectedParcel) { id in ParcelDetailsView(parcelId: id) }
            .navigationDestination(item: $route) { destination in
                if destination == .parcels { ParcelHomeView() } else { DeliveryHomeView() }
            }
            .task {
                await goodsVM.refresh()
                await ParcelRepository().fetchServerHistory(context: context)
                isLoading = false
            }
    }
}

// MARK: - P52 Delivery details

struct DeliveryDetailsView: View {
    let delivery: GoodsDelivery

    var body: some View {
        BubuScreen(title: L("deliveries.details_title")) {
            GlassCard(strong: true) {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        StatusBadge(DeliveryStatusInfo.label(delivery.status),
                                    status: DeliveryStatusInfo.badge(delivery.status))
                        Spacer()
                        Text(formatDZD(delivery.fareDZD)).bubuText(.price, color: BubuColor.blue)
                    }
                    Text(L(delivery.category.labelKey)).bubuText(.heading)
                    Text("\(delivery.pickupAddress) → \(delivery.dropoffAddress)")
                        .bubuText(.body, color: BubuColor.textSecondary)
                    if let description = delivery.description, !description.isEmpty {
                        Text(description).bubuText(.bodySm)
                    }
                    Divider()
                    BubuTimeline(steps: DeliveryStatusInfo.timeline(steps: DeliveryStatusInfo.goodsSteps,
                                                                    current: delivery.status))
                    if let pin = delivery.deliveryPIN, !pin.isEmpty {
                        PINCard(pin: pin, hint: L("goods.pin_share_hint"))
                    } else {
                        Text(L("goods.pin_already_shown")).bubuText(.caption)
                    }
                }
            }
            NavigationLink {
                SupportView(referenceId: delivery.id)
            } label: {
                HStack(spacing: 10) {
                    BubuIcon("support", size: 22)
                    Text(L("trips.get_help")).bubuText(.button, color: BubuColor.navy)
                }
                .frame(maxWidth: .infinity, minHeight: 56)
                .glassSurface(Capsule())
            }
            .buttonStyle(BubuPressStyle())
        }
    }
}

// MARK: - P54 Parcel details (read-only history view)

struct ParcelDetailsView: View {
    let parcelId: UUID
    @State private var parcel: Parcel?
    @State private var events: [ParcelTrackingEvent] = []
    @State private var failed = false
    private let repository = ParcelRepository()

    var body: some View {
        BubuScreen(title: L("parcels.details_title")) {
            OfflineBanner()
            if let parcel = parcel {
                GlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 14) {
                        HStack {
                            StatusBadge(L(parcel.stage.labelKey), status: parcel.stage == .delivered ? .success : .info)
                            Spacer()
                            Text(formatDZD(parcel.priceDZD)).bubuText(.price, color: BubuColor.blue)
                        }
                        Text(parcel.recipientName).bubuText(.heading)
                        Text("\(parcel.pickup.name) → \(parcel.destination.name)")
                            .bubuText(.body, color: BubuColor.textSecondary)
                        Divider()
                        BubuTimeline(steps: ParcelStage.allCases.map { stage in
                            TimelineStep(title: L(stage.labelKey), done: stage.order <= parcel.stage.order,
                                         current: stage == parcel.stage && stage != .delivered)
                        })
                    }
                }
            } else if failed {
                ErrorState(title: L("parcels.load_error"), retryTitle: L("common.retry")) { Task { await load() } }
            } else {
                SkeletonList(count: 2)
            }
        }
        .task { await load() }
    }

    private func load() async {
        failed = false
        if let fresh = await repository.tracking(id: parcelId) {
            parcel = fresh
            events = await repository.trackingEvents(id: parcelId)
        } else {
            failed = true
        }
    }
}

/// Delivery PIN card (p45 'Aqua Splash'): PIN-only handover badge, one aqua box per digit (6 for new orders,
/// 4 for legacy ones — the PIN string decides), hint, and Copy delivery PIN. Never a QR / barcode.
struct PINCard: View {
    let pin: String
    let hint: String
    @State private var copied = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        GlassCard(strong: true) {
            VStack(spacing: 14) {
                StatusBadge(L("pin.handover_badge"), status: .info)
                Text(String(format: L("pin.share_n_digits"), pin.count)).bubuText(.label, color: BubuColor.textSecondary)
                    .multilineTextAlignment(.center)
                HStack(spacing: pin.count > 4 ? 8 : 14) {
                    ForEach(Array(pin.enumerated()), id: \.offset) { index, digit in
                        Text(String(digit))
                            .bubuText(.display, color: BubuColor.navy)
                            .frame(maxWidth: pin.count > 4 ? 48 : 56)
                            .frame(height: 64)
                            .background(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous)
                                .fill(BubuColor.lightBlue))
                            .overlay(RoundedRectangle(cornerRadius: BubuRadius.lg, style: .continuous)
                                .strokeBorder(BubuColor.blue.opacity(0.35), lineWidth: 1))
                            .bubuEnter(index)
                    }
                }
                .accessibilityElement(children: .ignore)
                .accessibilityLabel("\(L("goods.pin_label")) \(pin.map(String.init).joined(separator: " "))")
                Text(hint).bubuText(.bodySm, color: BubuColor.textSecondary).multilineTextAlignment(.center)
                BubuButton(copied ? L("pin.copied") : L("pin.copy"), style: .primary, leadingIcon: copied ? "check" : "content_copy",
                           height: 48) {
                    UIPasteboard.general.string = pin
                    BubuHaptics.success()
                    withAnimation(reduceMotion ? nil : BubuMotionKit.state) { copied = true }
                }
            }
            .frame(maxWidth: .infinity)
        }
    }
}
