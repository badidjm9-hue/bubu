import SwiftUI
import UIKit
import CoreLocation
import UserNotifications

// "Parametrer l'acces aux demandes de courses" (DRIVER_PAGES_V3.md section 2): two rows with a green tick read from the REAL
// system status, refreshed when the app becomes active again. iOS twin of android .../stage/AccessSetup.kt.
//
// What the app really needs to receive requests: notifications (a request arrives as a push while the app is closed) and the
// position while the app is open (it is sent only while the driver is online with the app running). Background ("Always")
// location is deliberately NOT requested: nothing in the app reads the position from the background, so asking for it would
// be a permission the app does not need. Battery optimisation is an Android-only item.
// NOT VERIFIED (needs macOS): never compiled against the iOS SDK nor rendered here.

/// Real status of the two permissions + the actions that change them.
@MainActor
final class AccessModel: NSObject, ObservableObject, CLLocationManagerDelegate {
    @Published private(set) var status = AccessStatusValues()
    @Published private(set) var notificationRaw = 0
    @Published private(set) var locationRaw = 0
    /// False until the first real read, so the dashboard never flashes "set up" before it knows.
    @Published private(set) var loaded = false
    private let manager = CLLocationManager()

    override init() {
        super.init()
        manager.delegate = self
        locationRaw = Int(manager.authorizationStatus.rawValue)
        recompute()
    }

    private func recompute() {
        status = AccessStatusValues(notifications: AccessLogic.notificationsOn(authorizationRaw: notificationRaw),
                                    location: AccessLogic.locationOn(authorizationRaw: locationRaw))
    }

    /// Reads both statuses again (call on appear and whenever the app becomes active).
    func refresh() async {
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        notificationRaw = Int(settings.authorizationStatus.rawValue)
        locationRaw = Int(manager.authorizationStatus.rawValue)
        loaded = true
        recompute()
    }

    func raw(_ item: AccessItem) -> Int { item == .notifications ? notificationRaw : locationRaw }

    /// True when the action of the sheet opens the Settings app (the system prompt was already answered).
    func actionIsSettings(_ item: AccessItem) -> Bool { !AccessLogic.canAsk(item: item, authorizationRaw: raw(item)) }

    func perform(_ item: AccessItem) async {
        if actionIsSettings(item) {
            openSettings()
            return
        }
        switch item {
        case .notifications:
            let granted = (try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge])) ?? false
            if granted {
                UIApplication.shared.registerForRemoteNotifications()
                await PushNotifications.shared.registerPendingToken()
            }
            await refresh()
        case .location:
            manager.requestWhenInUseAuthorization()
        }
    }

    func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor in
            self.locationRaw = Int(manager.authorizationStatus.rawValue)
            self.recompute()
        }
    }
}

struct AccessSetupView: View {
    /// Called by "Done" / "Later". nil = this screen was pushed and just goes back.
    var onDone: (() -> Void)? = nil
    @StateObject private var model = AccessModel()
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @State private var sheetItem: AccessItem?

    private func finish() {
        if let onDone = onDone { onDone() } else { dismiss() }
    }

    var body: some View {
        StagePage(title: L("dp.acc_title"), eyebrow: L("dp.acc_eyebrow"), onBack: { finish() }, content: {
            Text(L("dp.acc_body")).stageBody().bubuEnter(0)
            ForEach(Array(AccessItem.allCases.enumerated()), id: \.element) { index, item in
                row(item).bubuEnter(index + 1)
            }
            Text(L("dp.acc_note")).stageBody(BubuColor.textSecondary).bubuEnter(3)
        }, footer: {
            BubuButton(L(model.status.allDone ? "dp.acc_finish" : "dp.continue"), trailingIcon: "arrow_forward") { finish() }
            if !model.status.allDone {
                StageTextLink(L("dp.later")) { finish() }
            }
        })
        .task { await model.refresh() }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { Task { await model.refresh() } }
        }
        .sheet(item: $sheetItem) { item in
            StageSheetContent(title: L(titleKey(item)), onClose: { sheetItem = nil }) {
                sheetBody(item)
            }
        }
    }

    private func titleKey(_ item: AccessItem) -> String {
        item == .notifications ? "dp.acc_n_title" : "dp.acc_l_title"
    }

    private func row(_ item: AccessItem) -> some View {
        let done = model.status.done(item)
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        return VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .top, spacing: 12) {
                ZStack {
                    Circle().fill(Color.white)
                    BubuIcon(item == .notifications ? "notifications" : "location_on", size: 22, tint: BubuColor.stageDeep)
                }
                .frame(width: 44, height: 44)
                VStack(alignment: .leading, spacing: 2) {
                    Text(L(titleKey(item))).stageLabel(size: 18, weight: 700)
                    Text(L(item == .notifications ? "dp.acc_n_sub" : "dp.acc_l_sub")).stageBody(BubuColor.textSecondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                StageTick(done: done)
            }
            if done {
                Text(L("dp.acc_on")).stageLabel(BubuColor.success, weight: 700)
            } else {
                HStack {
                    StageLimeButton(title: L("dp.acc_setup")) { sheetItem = item }
                    Spacer(minLength: 0)
                }
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(shape.fill(BubuColor.tint))
        .overlay(shape.strokeBorder(done ? BubuColor.success.opacity(0.5) : BubuColor.lavender, lineWidth: 1))
        .accessibilityElement(children: .contain)
    }

    @ViewBuilder private func sheetBody(_ item: AccessItem) -> some View {
        Text(L(item == .notifications ? "dp.acc_n_why" : "dp.acc_l_why")).stageBody(BubuColor.textSecondary)
        StageNumberedSteps(steps: steps(item))
        BubuButton(L(model.actionIsSettings(item) ? "dp.acc_open_settings" : "dp.acc_allow")) {
            let target = item
            sheetItem = nil
            Task { await model.perform(target) }
        }
        .padding(.top, 8)
    }

    private func steps(_ item: AccessItem) -> [String] {
        switch item {
        case .notifications: return ["dp.acc_n_s1", "dp.acc_n_s2", "dp.acc_n_s3"].map { L($0) }
        case .location: return ["dp.acc_l_s1", "dp.acc_l_s2", "dp.acc_l_s3", "dp.acc_l_s4"].map { L($0) }
        }
    }
}

extension AccessItem: Identifiable {
    var id: String { rawValue }
}
