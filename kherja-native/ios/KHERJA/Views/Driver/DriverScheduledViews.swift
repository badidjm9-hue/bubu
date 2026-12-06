import SwiftUI

// DRIVER: "Tomorrow's rides" proposals + "My accepted rides" (BUBU night dispatch, AI_CONTRACT_V1 section 7).
// Honesty rules (all enforced in the pure SchedReducer / SchedWire and Linux-tested):
//  - a ride is "accepted" ONLY after the server confirmed it (`confirmed_by_backend`); a lost reply says "check My accepted rides";
//  - fares are labelled "expected per BUBU data" + "an estimate, not a guaranteed total";
//  - a bundle is all-or-nothing; a refused bundle shows which ride clashes and why;
//  - a notification only OPENS this screen: it never accepts anything.
// Hidden when `capabilities.night_dispatch` is false. NOT VERIFIED: never compiled against the SDK, never rendered.

@MainActor
struct DriverScheduledView: View {
    var initialTab: Int = 0
    @StateObject private var vm = DriverScheduledViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @EnvironmentObject private var capabilities: CapabilitiesStore
    @Environment(\.dismiss) private var dismiss
    @State private var cancelId: String?
    @State private var showCancel = false

    private var tab: Binding<Int> { Binding(get: { vm.s.tab }, set: { vm.setTab($0) }) }

    var body: some View {
        BubuScreen(title: L("sd.title"), subtitle: L("sd.eyebrow")) {
            OfflineBanner()
            BubuSegmentedTabs(tabs: [L("sd.tab_proposals"), L("sd.tab_mine")], selected: tab)
            if let notice = vm.s.notice { SchedNoticeView(notice: notice, onDismiss: { vm.dismissNotice() }) }
            if vm.s.loading && vm.s.proposals == nil && vm.s.rides == nil {
                SkeletonList(count: 3)
            } else if let err = vm.s.loadError, (vm.s.tab == 0 ? vm.s.proposals == nil : vm.s.rides == nil) {
                ErrorState(title: L("sd.load_error"), message: L(err.messageKey), retryTitle: L("ai.refresh"),
                           onRetry: { Task { await vm.load() } })
            } else if vm.s.tab == 0 {
                proposals
            } else {
                mine
            }
        }
        .safeAreaInset(edge: .bottom, spacing: 0) {
            if vm.s.tab == 0 && vm.s.selected.count >= 2 {
                VStack(spacing: 6) {
                    BubuButton(String(format: L("sd.bundle_accept"), vm.s.selected.count), enabled: monitor.isOnline && !vm.s.bundleBusy,
                               loading: vm.s.bundleBusy) { Task { await vm.acceptBundle() } }
                    Text(L("sd.bundle_hint")).bubuText(.caption).multilineTextAlignment(.center)
                }
                .padding(.horizontal, BubuSpace.screen)
                .padding(.vertical, 10)
                .frame(maxWidth: .infinity)
                .background(BubuColor.backgroundBottom.opacity(0.94).ignoresSafeArea(edges: .bottom))
            }
        }
        .task {
            // Hidden when the deployment says night dispatch is off.
            if !capabilities.capabilities.nightDispatchVisible { dismiss(); return }
            vm.setTab(initialTab)
            await vm.load()
        }
        .bubuDialog(isPresented: $showCancel, title: L("sd.cancel_title"), message: L("sd.cancel_body"), icon: "cancel",
                    confirmTitle: L("sd.cancel_confirm"), dismissTitle: L("sd.cancel_keep"), destructive: true) {
            if let id = cancelId { Task { vm.askCancel(id); await vm.confirmCancel() } }
        }
    }

    // MARK: Proposals

    @ViewBuilder private var proposals: some View {
        let list = vm.s.proposals ?? []
        Text(L("sd.intro")).bubuText(.body, color: BubuColor.textSecondary)
        if list.isEmpty {
            EmptyState(title: L("sd.empty_title"), message: L("sd.empty_body"), illustration: "empty_box")
        } else {
            if vm.s.selected.count < 2 { Text(L("sd.bundle_pick")).bubuText(.caption) }
            ForEach(Array(list.enumerated()), id: \.element.id) { index, p in
                ProposalCard(proposal: p,
                             selected: vm.s.selected.contains(p.id),
                             canSelect: SchedReducer.canSelect(vm.s, p.id),
                             busy: vm.s.busy.contains(p.id),
                             online: monitor.isOnline,
                             onAccept: { Task { await vm.accept(p.id) } },
                             onToggle: { vm.toggle(p.id) },
                             onDecline: { Task { await vm.decline(p.id) } })
                    .bubuEnter(index)
                    .aiDeblurIn()
            }
        }
    }

    // MARK: Accepted

    @ViewBuilder private var mine: some View {
        let rides = vm.s.rides ?? []
        if rides.isEmpty {
            EmptyState(title: L("sd.mine_empty_title"), message: L("sd.mine_empty_body"), illustration: "empty_box")
        } else {
            if let sum = SchedSummary.of(rides) { SummaryCard(summary: sum) }
            ForEach(Array(rides.enumerated()), id: \.element.id) { index, r in
                AcceptedRideCard(ride: r, busy: vm.s.busy.contains(r.id), online: monitor.isOnline,
                                 onReady: { Task { await vm.ready(r.id) } },
                                 onCancel: { cancelId = r.id; showCancel = true })
                    .bubuEnter(index)
                    .aiDeblurIn()
            }
        }
    }
}

// MARK: - Cards

private func vehicleKey(_ type: String) -> String { type == "motorcycle" ? "sd.vehicle_moto" : "sd.vehicle_car" }

struct ProposalCard: View {
    let proposal: SchedProposal
    let selected: Bool
    let canSelect: Bool
    let busy: Bool
    let online: Bool
    let onAccept: () -> Void
    let onToggle: () -> Void
    let onDecline: () -> Void

    private var ride: SchedRideView { proposal.ride }

    var body: some View {
        GlassCard(strong: selected) {
            VStack(alignment: .leading, spacing: 10) {
                HStack(spacing: 8) {
                    Text(ride.time).bubuText(.title)
                    Spacer()
                    if proposal.kind == "direct" { StatusBadge(L("sd.kind_direct"), status: .info) }
                    if proposal.kind == "replacement" { StatusBadge(L("sd.kind_replacement"), status: .warning) }
                    BubuChip(text: L(vehicleKey(ride.vehicleType)), icon: ride.vehicleType == "motorcycle" ? "two_wheeler" : "directions_car")
                }
                place("my_location", L("sd.pickup"), ride.pickup.addressText)
                place("location_on", L("sd.dropoff"), ride.dropoff.addressText)
                if let km = ride.distanceKm { Text(String(format: "%.1f km", km)).bubuText(.bodySm) }
                if ride.preferFemaleDriver { WomanDriverBadge(driverSide: true) }
                fare
                if !selected && !canSelect {
                    HStack(spacing: 6) {
                        BubuIcon("warning", size: 16, tint: BubuColor.warning)
                        Text(L("sd.overlap")).bubuText(.bodySm, color: BubuColor.onWarningSoft)
                    }
                }
                BubuButton(L("sd.accept"), enabled: online && !busy, loading: busy, leadingIcon: "check", action: onAccept)
                HStack(spacing: 8) {
                    BubuButton(selected ? L("sd.selected") : L("sd.select"), style: .glass, enabled: (selected || canSelect) && !busy,
                               leadingIcon: selected ? "check_circle" : "add", height: 48, action: onToggle)
                    BubuButton(L("ai.cancel"), style: .destructive, enabled: online && !busy, height: 48, action: onDecline)
                }
            }
        }
        .accessibilityElement(children: .contain)
    }

    /// Server fare, ALWAYS labelled expected + not guaranteed.
    @ViewBuilder private var fare: some View {
        if let f = ride.fareEstimateDZD {
            VStack(alignment: .leading, spacing: 2) {
                Text(L("sd.fare_label")).bubuText(.labelSm, color: BubuColor.textSecondary)
                Text(formatDZD(Int(f.rounded()))).bubuText(.price)
                Text(L("sd.fare_note")).bubuText(.caption)
            }
        }
    }

    private func place(_ icon: String, _ label: String, _ text: String) -> some View {
        HStack(alignment: .top, spacing: 8) {
            BubuIcon(icon, size: 18, tint: BubuColor.blue)
            VStack(alignment: .leading, spacing: 0) {
                Text(label).bubuText(.labelSm, color: BubuColor.textSecondary)
                Text(text).bubuText(.body)
            }
        }
    }
}

struct SummaryCard: View {
    let summary: SchedSummary
    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 6) {
                Text(L("sd.summary_title")).bubuText(.section)
                Text(String(format: L("sd.summary_rides"), summary.count)).bubuText(.label)
                Text(String(format: L("sd.summary_span"), summary.first, summary.last)).bubuText(.bodySm)
                if summary.distanceKm > 0 { Text(String(format: L("sd.summary_dist"), String(format: "%.1f km", summary.distanceKm))).bubuText(.bodySm) }
                if summary.fareDZD > 0 { Text(String(format: L("sd.summary_fare"), formatDZD(summary.fareDZD))).bubuText(.bodySm) }
            }
        }
    }
}

struct AcceptedRideCard: View {
    let ride: SchedRideView
    let busy: Bool
    let online: Bool
    let onReady: () -> Void
    let onCancel: () -> Void

    var body: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    Text(ride.time).bubuText(.title)
                    Spacer()
                    StatusBadge(ride.status == "active" || ride.status == "activating" ? L("sd.status_active") : L("sd.status_assigned"),
                                status: .success)
                    if ride.ready { StatusBadge(L("sd.ready_chip"), status: .info) }
                }
                Text(ride.date).bubuText(.bodySm)
                HStack(alignment: .top, spacing: 8) {
                    BubuIcon("my_location", size: 18, tint: BubuColor.blue)
                    Text(ride.pickup.addressText).bubuText(.body)
                }
                HStack(alignment: .top, spacing: 8) {
                    BubuIcon("location_on", size: 18, tint: BubuColor.blue)
                    Text(ride.dropoff.addressText).bubuText(.body)
                }
                if let f = ride.fareEstimateDZD {
                    Text(L("sd.fare_label")).bubuText(.labelSm, color: BubuColor.textSecondary)
                    Text(formatDZD(Int(f.rounded()))).bubuText(.label)
                    Text(L("sd.fare_note")).bubuText(.caption)
                }
                if !ride.ready {
                    Text(L("sd.ready_ask")).bubuText(.bodySm, color: BubuColor.textSecondary)
                    BubuButton(L("sd.ready_btn"), enabled: online && !busy, loading: busy, leadingIcon: "check", action: onReady)
                }
                BubuButton(L("sd.cancel_btn"), style: .destructive, enabled: online && !busy, height: 48, action: onCancel)
            }
        }
        .accessibilityElement(children: .contain)
    }
}

/// Result banner. Success only exists after the server confirmed; every failure says "nothing was assigned" and why.
struct SchedNoticeView: View {
    let notice: SchedNotice
    let onDismiss: () -> Void

    private var text: String {
        switch notice.kind {
        case .accepted: return L("sd.ok_accepted")
        case .bundleAccepted: return String(format: L("sd.ok_bundle"), notice.count)
        case .declined: return L("sd.ok_declined")
        case .ready: return L("sd.ok_ready")
        case .cancelled: return L("sd.ok_cancelled")
        case .failed: return L((notice.failure ?? .generic).messageKey)
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            BubuNoticeBanner(text: text, status: notice.success ? .success : .danger,
                             icon: notice.success ? "check_circle" : "warning",
                             actionTitle: L("ai.dismiss"), action: onDismiss)
            ForEach(Array(notice.lines.enumerated()), id: \.offset) { _, line in
                VStack(alignment: .leading, spacing: 2) {
                    Text(line.time + "  " + line.route).bubuText(.labelMd)
                    Text(L(line.reason.messageKey)).bubuText(.bodySm, color: BubuColor.burgundy)
                }
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(RoundedRectangle(cornerRadius: BubuRadius.sm, style: .continuous).fill(BubuColor.lightBurgundy))
            }
        }
        .accessibilityElement(children: .contain)
    }
}
