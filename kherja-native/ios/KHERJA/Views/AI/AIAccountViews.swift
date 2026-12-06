import SwiftUI

// BUBU AI account screens (passenger): scheduled rides, routines (+ form), memory & preferences (+ consent withdrawal).
// The list state is always the SERVER's: a card is replaced by the object the server returned; a failure never looks like success.
// NOT VERIFIED: never compiled against the SDK, never rendered, never run against a backend.

// MARK: - Scheduled rides

@MainActor
struct ScheduledRidesView: View {
    var focusId: String? = nil
    var onAsk: () -> Void
    @StateObject private var vm = ScheduledRidesViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var editing: AIScheduledRide?
    @State private var cancelId: String?
    @State private var showCancel = false

    var body: some View {
        BubuScreen(title: L("sr.title")) {
            OfflineBanner()
            if vm.doneNotice { BubuNoticeBanner(text: L("sr.saved_ok"), status: .success, icon: "check_circle") }
            if let e = vm.actionError { AIFailureBanner(failure: e, onDismiss: { vm.actionError = nil }) }
            if vm.loading && vm.rides.isEmpty {
                SkeletonList(count: 3)
            } else if let e = vm.error {
                ErrorState(title: L("ai.loading_failed"), message: e.localized, retryTitle: L("ai.refresh"),
                           onRetry: { Task { await vm.load() } })
            } else if vm.rides.isEmpty {
                EmptyState(title: L("sr.empty"), message: L("sr.empty_body"), actionTitle: L("sr.ask_ai"), action: onAsk,
                           illustration: "empty_box")
            } else {
                Text(L("sr.tz")).bubuText(.caption)
                ForEach(Array(vm.rides.enumerated()), id: \.element.id) { index, ride in
                    ScheduledRideCard(ride: ride, busy: vm.busyId == ride.id, highlighted: ride.id == focusId,
                                      online: monitor.isOnline,
                                      onChange: { editing = ride },
                                      onCancel: { cancelId = ride.id; showCancel = true })
                        .bubuEnter(index)
                        .aiDeblurIn()
                }
            }
        }
        .task { await vm.load() }
        .sheet(item: $editing) { ride in
            ChangeTimeSheet(ride: ride) { date, time in
                editing = nil
                Task { await vm.reschedule(ride.id, date: date, time: time) }
            }
        }
        .bubuDialog(isPresented: $showCancel, title: L("sr.cancel_title"), message: L("sr.cancel_body"), icon: "cancel",
                    confirmTitle: L("sr.cancel"), dismissTitle: L("sr.keep"), destructive: true) {
            if let id = cancelId { Task { await vm.cancel(id) } }
        }
    }
}

struct ScheduledRideCard: View {
    let ride: AIScheduledRide
    let busy: Bool
    let highlighted: Bool
    let online: Bool
    let onChange: () -> Void
    let onCancel: () -> Void

    private var stage: AIRideStage { AIRideRules.stage(status: ride.status, assignment: ride.assignment) }

    private var stageText: String {
        switch stage {
        case .searching: return L("sr.stage_searching")
        case .assigned: return L("sr.stage_assigned")
        case .active: return L("sr.stage_active")
        case .completed: return L("sr.stage_completed")
        case .cancelled: return L("sr.stage_cancelled")
        case .noDriver: return L("sr.stage_nodriver")
        }
    }
    private var stageStatus: BubuStatus {
        switch stage {
        case .searching: return .warning
        case .assigned, .active, .completed: return .success
        case .cancelled: return .neutral
        case .noDriver: return .danger
        }
    }

    var body: some View {
        GlassCard(strong: highlighted) {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    StatusBadge(stageText, status: stageStatus)
                    Spacer()
                    if ride.routineId != nil { BubuChip(text: L("sr.from_routine"), icon: "history") }
                }
                Text(ride.whenLocal.isEmpty ? ride.scheduledAt : ride.whenLocal).bubuText(.title)
                routeRow("my_location", ride.pickup.addressText)
                routeRow("location_on", ride.dropoff.addressText)
                if (stage == .assigned || stage == .active), let d = ride.driverBrief { driverRow(d) }
                if let fare = ride.fareEstimateDZD {
                    Text(String(format: L("sr.fare"), formatDZD(Int(fare.rounded())))).bubuText(.label)
                }
                if stage == .searching { Text(L("sr.searching_note")).bubuText(.bodySm, color: BubuColor.textSecondary) }
                if stage == .noDriver { Text(L("sr.nodriver_note")).bubuText(.bodySm, color: BubuColor.textSecondary) }
                if AIRideRules.editable(stage) {
                    HStack(spacing: 8) {
                        BubuButton(L("sr.change_time"), style: .glass, enabled: online && !busy, leadingIcon: "schedule", height: 48, action: onChange)
                        BubuButton(L("sr.cancel"), style: .destructive, enabled: online && !busy, loading: busy, height: 48, action: onCancel)
                    }
                }
            }
        }
        .accessibilityElement(children: .contain)
    }

    private func routeRow(_ icon: String, _ text: String) -> some View {
        HStack(alignment: .top, spacing: 8) {
            BubuIcon(icon, size: 18, tint: BubuColor.blue)
            Text(text).bubuText(.body)
        }
    }

    private func driverRow(_ d: AIDriverBrief) -> some View {
        HStack(spacing: 10) {
            BubuAvatar(name: d.name, size: 40)
            VStack(alignment: .leading, spacing: 0) {
                Text(d.name).bubuText(.label)
                let sub = [d.rating.map { String(format: "%.1f \u{2605}", $0) }, d.vehicle].compactMap { $0 }.joined(separator: " \u{2022} ")
                if !sub.isEmpty { Text(sub).bubuText(.bodySm) }
            }
        }
    }
}

struct ChangeTimeSheet: View {
    let ride: AIScheduledRide
    let onSave: (String, String) -> Void
    @State private var date = ""
    @State private var time = ""

    private var valid: Bool { AIRideRules.isDate(date) && AIRideRules.isTime(time) }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(L("sr.change_time")).bubuText(.title)
            BubuTextField(L("sr.date"), text: $date, label: L("sr.date"), leadingIcon: "schedule",
                          keyboard: .numbersAndPunctuation, noAutocapitalization: true)
            BubuTextField(L("sr.time"), text: $time, label: L("sr.time"), leadingIcon: "schedule",
                          keyboard: .numbersAndPunctuation, noAutocapitalization: true)
            Text(L("sr.tz")).bubuText(.caption)
            BubuButton(L("sr.save"), enabled: valid) { onSave(date, time) }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.top, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationCornerRadius(BubuRadius.sheet)
        .presentationBackground(Color.white.opacity(0.96))
        .bubuSheetUp()
        .onAppear {
            if let parts = AIRideRules.splitWhenLocal(ride.whenLocal) { date = parts.date; time = parts.time }
        }
    }
}

// MARK: - Routines

enum RoutineText {
    static func schedule(_ r: AIRoutine) -> String {
        var head: String
        switch r.frequency {
        case "weekly":
            let names = (r.weekdays ?? []).sorted().map { weekday($0) }
            head = names.isEmpty ? L("rt.weekly") : names.joined(separator: ", ")
        case "monthly":
            head = r.dayOfMonth.map { String(format: L("rt.dom"), $0) } ?? L("rt.monthly")
        default:
            head = L("rt.daily")
        }
        return head + " " + String(format: L("rt.at"), r.time)
    }
    static func window(_ r: AIRoutine) -> String {
        if let end = r.endDate, !end.isEmpty { return String(format: L("rt.window"), r.startDate, end) }
        return String(format: L("rt.window_open"), r.startDate)
    }
    static func weekday(_ n: Int) -> String {
        switch n {
        case 1: return L("rt.wd_1")
        case 2: return L("rt.wd_2")
        case 3: return L("rt.wd_3")
        case 4: return L("rt.wd_4")
        case 5: return L("rt.wd_5")
        case 6: return L("rt.wd_6")
        default: return L("rt.wd_7")
        }
    }
    static func occurrence(_ status: String) -> (String, BubuStatus) {
        switch status {
        case "skipped": return (L("rt.occ_skipped"), .neutral)
        case "paused": return (L("rt.occ_paused"), .warning)
        case "cancelled": return (L("rt.occ_cancelled"), .danger)
        default: return (L("rt.occ_generated"), .success)
        }
    }
}

@MainActor
struct RoutinesView: View {
    var onAsk: () -> Void
    @StateObject private var vm = RoutinesViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var deleteId: String?
    @State private var showDelete = false
    @State private var skipping: AIRoutine?
    @State private var formTarget: RoutineFormTarget?

    var body: some View {
        BubuScreen(title: L("rt.title")) {
            OfflineBanner()
            if let e = vm.actionError { AIFailureBanner(failure: e, onDismiss: { vm.actionError = nil }) }
            HStack(spacing: 8) {
                BubuButton(L("rt.by_chat"), style: .glass, leadingIcon: "auto_awesome", height: 48, action: onAsk)
                BubuButton(L("rt.by_form"), enabled: monitor.isOnline, leadingIcon: "add", height: 48) { formTarget = .new }
            }
            if vm.loading && vm.routines.isEmpty {
                SkeletonList(count: 3)
            } else if let e = vm.error {
                ErrorState(title: L("ai.loading_failed"), message: e.localized, retryTitle: L("ai.refresh"),
                           onRetry: { Task { await vm.load() } })
            } else if vm.routines.isEmpty {
                EmptyState(title: L("rt.empty"), message: L("rt.empty_body"), illustration: "empty_box")
            } else {
                ForEach(Array(vm.routines.enumerated()), id: \.element.id) { index, routine in
                    RoutineCard(routine: routine, busy: vm.busyId == routine.id, online: monitor.isOnline,
                                onPauseResume: {
                                    Task {
                                        if routine.isPaused { await vm.resume(routine.id) } else { await vm.pause(routine.id) }
                                    }
                                },
                                onSkip: { skipping = routine },
                                onEdit: { formTarget = .edit(routine) },
                                onDelete: { deleteId = routine.id; showDelete = true })
                        .bubuEnter(index)
                        .aiDeblurIn()
                }
            }
        }
        .task { await vm.load() }
        .sheet(item: $skipping) { routine in
            SkipDaySheet(routine: vm.routines.first(where: { $0.id == routine.id }) ?? routine, busy: vm.busyId == routine.id) { date, skip in
                Task { await vm.skipDay(routine.id, date: date, skip: skip) }
            }
        }
        .sheet(item: $formTarget) { target in
            NavigationStack { RoutineFormView(vm: vm, editing: target.routine) }
        }
        .bubuDialog(isPresented: $showDelete, title: L("rt.delete_title"), message: L("rt.delete_body"), icon: "delete",
                    confirmTitle: L("rt.delete"), dismissTitle: L("ai.cancel"), destructive: true) {
            if let id = deleteId { Task { await vm.delete(id) } }
        }
    }
}

enum RoutineFormTarget: Identifiable {
    case new
    case edit(AIRoutine)
    var id: String { if case .edit(let r) = self { return r.id }; return "new" }
    var routine: AIRoutine? { if case .edit(let r) = self { return r }; return nil }
}

struct RoutineCard: View {
    let routine: AIRoutine
    let busy: Bool
    let online: Bool
    let onPauseResume: () -> Void
    let onSkip: () -> Void
    let onEdit: () -> Void
    let onDelete: () -> Void

    var body: some View {
        GlassCard {
            VStack(alignment: .leading, spacing: 10) {
                HStack {
                    StatusBadge(routine.isPaused ? L("rt.paused") : L("rt.active"), status: routine.isPaused ? .warning : .success)
                    Spacer()
                }
                Text((routine.name ?? "").isEmpty ? RoutineText.schedule(routine) : (routine.name ?? "")).bubuText(.title)
                if !(routine.name ?? "").isEmpty { Text(RoutineText.schedule(routine)).bubuText(.label) }
                Text(RoutineText.window(routine)).bubuText(.bodySm)
                HStack(alignment: .top, spacing: 8) {
                    BubuIcon("my_location", size: 18, tint: BubuColor.blue)
                    Text(routine.pickup.addressText).bubuText(.body)
                }
                HStack(alignment: .top, spacing: 8) {
                    BubuIcon("location_on", size: 18, tint: BubuColor.blue)
                    Text(routine.dropoff.addressText).bubuText(.body)
                }
                if !routine.upcoming.isEmpty {
                    Text(L("rt.next")).bubuText(.labelSm, color: BubuColor.textSecondary)
                    ForEach(Array(routine.upcoming.prefix(4).enumerated()), id: \.offset) { _, occ in
                        let o = RoutineText.occurrence(occ.status)
                        HStack(spacing: 8) {
                            Text(occ.date).bubuText(.bodySm)
                            StatusBadge(o.0, status: o.1)
                        }
                    }
                }
                HStack(spacing: 8) {
                    BubuButton(routine.isPaused ? L("rt.resume") : L("rt.pause"), style: .glass, enabled: online && !busy,
                               loading: busy, leadingIcon: routine.isPaused ? "sync" : "hourglass_top", height: 48, action: onPauseResume)
                    BubuButton(L("rt.skip"), style: .glass, enabled: online && !busy, leadingIcon: "schedule", height: 48, action: onSkip)
                }
                HStack(spacing: 8) {
                    BubuButton(L("rt.edit"), style: .glass, enabled: online && !busy, leadingIcon: "edit", height: 48, action: onEdit)
                    BubuButton(L("rt.delete"), style: .destructive, enabled: online && !busy, leadingIcon: "delete", height: 48, action: onDelete)
                }
            }
        }
        .accessibilityElement(children: .contain)
    }
}

struct SkipDaySheet: View {
    let routine: AIRoutine
    let busy: Bool
    let onToggle: (String, Bool) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(L("rt.skip_title")).bubuText(.title)
            ScrollView {
                VStack(spacing: 10) {
                    if routine.upcoming.isEmpty { Text(L("rt.empty_body")).bubuText(.body) }
                    ForEach(Array(routine.upcoming.enumerated()), id: \.offset) { _, occ in
                        let skipped = occ.status == "skipped"
                        let o = RoutineText.occurrence(occ.status)
                        GlassCard(padding: 12) {
                            HStack(spacing: 8) {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(occ.date).bubuText(.label)
                                    StatusBadge(o.0, status: o.1)
                                }
                                Spacer()
                                BubuButton(skipped ? L("rt.unskip") : L("rt.skip"), style: .glass,
                                           enabled: !busy && occ.status != "cancelled", height: 48) { onToggle(occ.date, !skipped) }
                                    .frame(maxWidth: 150)
                            }
                        }
                    }
                }
            }
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.top, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
        .presentationCornerRadius(BubuRadius.sheet)
        .presentationBackground(Color.white.opacity(0.96))
    }
}

@MainActor
struct RoutineFormView: View {
    @ObservedObject var vm: RoutinesViewModel
    let editing: AIRoutine?
    @Environment(\.dismiss) private var dismiss
    @ObservedObject private var monitor = NetworkMonitor.shared
    @State private var draft = AIRoutineDraft()
    @State private var loaded = false

    private var vehicleIndex: Binding<Int> {
        Binding(get: { draft.vehicleType == "motorcycle" ? 1 : 0 }, set: { draft.vehicleType = $0 == 1 ? "motorcycle" : "car" })
    }
    private var paymentIndex: Binding<Int> {
        Binding(get: { draft.paymentMethod == "digital" ? 1 : 0 }, set: { draft.paymentMethod = $0 == 1 ? "digital" : "cash" })
    }
    private var frequencyIndex: Binding<Int> {
        Binding(get: { ["daily", "weekly", "monthly"].firstIndex(of: draft.frequency) ?? 1 },
                set: { draft.frequency = ["daily", "weekly", "monthly"][$0] })
    }
    private var dayText: Binding<String> {
        Binding(get: { draft.dayOfMonth.map(String.init) ?? "" }, set: { draft.dayOfMonth = Int($0) })
    }
    private var endText: Binding<String> {
        Binding(get: { draft.endDate ?? "" }, set: { draft.endDate = $0.isEmpty ? nil : $0 })
    }

    var body: some View {
        BubuScreen(title: editing == nil ? L("rt.form_new") : L("rt.form_edit")) {
            OfflineBanner()
            if let e = vm.actionError { AIFailureBanner(failure: e, onDismiss: { vm.actionError = nil }) }
            BubuTextField(L("rt.name"), text: $draft.name, label: L("rt.name"), leadingIcon: "edit")
            BubuTextField(L("ai.from"), text: $draft.pickup, label: L("ai.from"), leadingIcon: "my_location")
            BubuTextField(L("ai.to"), text: $draft.dropoff, label: L("ai.to"), leadingIcon: "location_on")
            Text(L("ai.vehicle")).bubuText(.labelSm, color: BubuColor.textSecondary)
            BubuSegmentedTabs(tabs: [L("ai.car"), L("ai.moto")], selected: vehicleIndex)
            Text(L("ai.payment")).bubuText(.labelSm, color: BubuColor.textSecondary)
            BubuSegmentedTabs(tabs: [L("ai.cash"), L("ai.digital")], selected: paymentIndex)
            BubuSegmentedTabs(tabs: [L("rt.daily"), L("rt.weekly"), L("rt.monthly")], selected: frequencyIndex)
            if draft.frequency == "weekly" { weekdays }
            if draft.frequency == "monthly" {
                BubuTextField(L("rt.dom_label"), text: dayText, label: L("rt.dom_label"), leadingIcon: "schedule",
                              keyboard: .numberPad)
            }
            BubuTextField(L("rt.time"), text: $draft.time, label: L("rt.time"), leadingIcon: "schedule",
                          keyboard: .numbersAndPunctuation, noAutocapitalization: true)
            BubuTextField(L("rt.start"), text: $draft.startDate, label: L("rt.start"), leadingIcon: "schedule",
                          enabled: editing == nil, keyboard: .numbersAndPunctuation, noAutocapitalization: true)
            BubuTextField(L("rt.end"), text: endText, label: L("rt.end"), leadingIcon: "schedule",
                          keyboard: .numbersAndPunctuation, noAutocapitalization: true)
            Text(L("sr.tz")).bubuText(.caption)
            BubuButton(L("rt.save"), enabled: draft.isValid && monitor.isOnline, loading: vm.saving) {
                Task { await vm.save(editing?.id, draft) }
            }
        }
        .onAppear {
            guard !loaded else { return }
            loaded = true
            vm.saved = false
            if let r = editing { draft = r.draft } else { draft.startDate = AIDates.ymd(Date()) }
        }
        .onChange(of: vm.saved) { _, ok in if ok { vm.saved = false; dismiss() } }
    }

    private var weekdays: some View {
        LazyVGrid(columns: [GridItem(.adaptive(minimum: 84), spacing: 8)], spacing: 8) {
            ForEach(1...7, id: \.self) { n in
                let on = draft.weekdays.contains(n)
                Button {
                    if on { draft.weekdays.remove(n) } else { draft.weekdays.insert(n) }
                } label: {
                    Text(RoutineText.weekday(n)).bubuText(.labelMd, color: on ? .white : BubuColor.onLightBlue)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(Capsule().fill(on ? BubuColor.blue : BubuColor.lightBlue))
                }
                .buttonStyle(BubuPressStyle())
                .accessibilityAddTraits(on ? [.isSelected] : [])
            }
        }
    }
}

// MARK: - Memory & preferences

@MainActor
struct AIMemoryView: View {
    @StateObject private var vm = MemoryViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @State private var editKey: String?
    @State private var editText = ""
    @State private var showForgetAll = false
    @State private var showWithdraw = false

    private var proactiveOn: Bool { AIPrefsView.bool(vm.prefs, "proactive_notifications") ?? true }

    var body: some View {
        BubuScreen(title: L("mem.title")) {
            OfflineBanner()
            Text(L("mem.intro")).bubuText(.body, color: BubuColor.textSecondary)
            if let e = vm.actionError { AIFailureBanner(failure: e, onDismiss: { vm.actionError = nil }) }
            if vm.loading {
                SkeletonList(count: 3)
            } else if let e = vm.error {
                ErrorState(title: L("ai.loading_failed"), message: e.localized, retryTitle: L("ai.refresh"),
                           onRetry: { Task { await vm.load() } })
            } else {
                content.aiDeblurIn()
            }
        }
        .task { await vm.load() }
        .onChange(of: vm.consentWithdrawn) { _, done in if done { dismiss() } }
        .sheet(item: Binding(get: { editKey.map { MemoryEditKey(key: $0) } }, set: { editKey = $0?.key })) { item in
            MemoryPlaceSheet(title: memoryTitle(item.key), text: $editText) {
                let key = item.key
                let value = AIPrefsView.placeValue(editText)
                editKey = nil
                Task { await vm.setPref(key, value) }
            }
        }
        .bubuDialog(isPresented: $showForgetAll, title: L("mem.forget_all_title"), icon: "delete",
                    confirmTitle: L("mem.forget_all"), dismissTitle: L("ai.cancel"), destructive: true) {
            Task { await vm.forgetAll() }
        }
        .bubuDialog(isPresented: $showWithdraw, title: L("mem.withdraw_title"), message: L("mem.withdraw_body"), icon: "privacy_tip",
                    confirmTitle: L("mem.withdraw"), dismissTitle: L("ai.cancel"), destructive: true) {
            Task { await vm.withdrawConsent() }
        }
    }

    @ViewBuilder private var content: some View {
        GlassCard {
            Toggle(isOn: Binding(get: { vm.prefs.memoryEnabled }, set: { v in Task { await vm.setMemory(v) } })) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(L("mem.toggle")).bubuText(.label)
                    Text(L("mem.toggle_sub")).bubuText(.caption)
                }
            }
            .tint(BubuColor.blue)
            .frame(minHeight: 44)
            .disabled(vm.busy || !monitor.isOnline)
        }
        if !vm.prefs.memoryEnabled { Text(L("mem.off")).bubuText(.bodySm, color: BubuColor.textSecondary) }
        GlassCard {
            VStack(alignment: .leading, spacing: 8) {
                Toggle(isOn: Binding(get: { proactiveOn }, set: { v in Task { await vm.setProactive(v) } })) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(L("mem.proactive")).bubuText(.label)
                        Text(L("mem.proactive_sub")).bubuText(.caption)
                    }
                }
                .tint(BubuColor.blue)
                .frame(minHeight: 44)
                .disabled(vm.busy || !monitor.isOnline)
                let q = AIPrefsView.quiet(vm.prefs)
                Text(String(format: L("mem.quiet"), q.start, q.end)).bubuText(.bodySm)
            }
        }
        let keys = AIPrefsView.memoryKeys(vm.prefs)
        if keys.isEmpty {
            Text(L("mem.empty")).bubuText(.bodySm, color: BubuColor.textSecondary)
        } else {
            ForEach(keys, id: \.self) { key in memoryRow(key) }
            BubuButton(L("mem.forget_all"), style: .destructive, enabled: monitor.isOnline && !vm.busy, leadingIcon: "delete",
                       height: 48) { showForgetAll = true }
        }
        BubuButton(L("mem.withdraw"), style: .glass, enabled: monitor.isOnline, leadingIcon: "privacy_tip", height: 48) { showWithdraw = true }
    }

    private func memoryTitle(_ key: String) -> String {
        switch key {
        case "home": return L("mem.home")
        case "work": return L("mem.work")
        case "preferred_vehicle": return L("mem.vehicle")
        case "preferred_payment": return L("mem.payment")
        case "preferred_language": return L("mem.language")
        case "usual_destinations": return L("mem.destinations")
        default: return key
        }
    }

    private func memoryValue(_ key: String) -> String {
        switch key {
        case "home", "work": return AIPrefsView.place(vm.prefs, key) ?? ""
        case "usual_destinations": return AIPrefsView.destinations(vm.prefs).joined(separator: ", ")
        case "preferred_vehicle": return AIPrefsView.text(vm.prefs, key) == "motorcycle" ? L("ai.moto") : L("ai.car")
        case "preferred_payment": return AIPrefsView.text(vm.prefs, key) == "digital" ? L("ai.digital") : L("ai.cash")
        case "preferred_language":
            switch AIPrefsView.text(vm.prefs, key) {
            case "ar"?: return L("mem.lang_ar")
            case "fr"?: return L("mem.lang_fr")
            default: return L("mem.lang_en")
            }
        default: return AIPrefsView.text(vm.prefs, key) ?? ""
        }
    }

    private func memoryRow(_ key: String) -> some View {
        GlassCard(padding: 12) {
            HStack(spacing: 8) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(memoryTitle(key)).bubuText(.labelSm, color: BubuColor.textSecondary)
                    Text(memoryValue(key)).bubuText(.label)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if (key == "home" || key == "work") && vm.prefs.memoryEnabled {
                    Button { editText = AIPrefsView.place(vm.prefs, key) ?? ""; editKey = key } label: {
                        BubuIcon("edit", size: 22, tint: BubuColor.blue).frame(width: 44, height: 44)
                    }
                    .buttonStyle(BubuPressStyle())
                    .accessibilityLabel(L("mem.edit"))
                }
                Button { Task { await vm.forget(key) } } label: {
                    BubuIcon("delete", size: 22, tint: BubuColor.burgundy).frame(width: 44, height: 44)
                }
                .buttonStyle(BubuPressStyle())
                .disabled(!monitor.isOnline || vm.busy)
                .accessibilityLabel(L("mem.forget"))
            }
        }
    }
}

struct MemoryEditKey: Identifiable { let key: String; var id: String { key } }

struct MemoryPlaceSheet: View {
    let title: String
    @Binding var text: String
    let onSave: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text(title).bubuText(.title)
            BubuTextField(L("mem.address"), text: $text, label: L("mem.address"), leadingIcon: "location_on")
            BubuButton(L("mem.save"), enabled: text.trimmingCharacters(in: .whitespaces).count >= 2, action: onSave)
            Spacer(minLength: 0)
        }
        .padding(.horizontal, BubuSpace.screen)
        .padding(.top, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .presentationDetents([.medium])
        .presentationDragIndicator(.visible)
        .presentationCornerRadius(BubuRadius.sheet)
        .presentationBackground(Color.white.opacity(0.96))
        .bubuSheetUp()
    }
}
