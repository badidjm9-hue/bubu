import SwiftUI
import UIKit

// Vehicle registration wizard (DRIVER_PAGES_V3.md section 1): nine pages on the purple stage with a thin progress bar,
// sheets for engine capacity, certificate type, a searchable brand list with letter headers and a colour list with dots,
// camera / gallery capture, a review list with a status per item and the verification timeline.
// iOS twin of android .../stage/VehicleWizard.kt + VehicleWizardRoute.kt. Rides only: car or motorcycle.
// Server calls: POST /drivers/register (page 4), POST /drivers/documents (certificate photo, and the other required documents
// through the existing documents screen), GET /drivers/documents + /drivers/approval-status (review and status pages).
// Local only: engine capacity, certificate type, the vehicle photo, the criminal record extract.
// NOT VERIFIED (needs macOS): never compiled against the iOS SDK nor rendered here.

enum WizardSheet: String, Identifiable {
    case capacity, cert, brand, colour, help
    var id: String { rawValue }
}

struct DriverVehicleWizardView: View {
    /// Called once the server has the vehicle (page 4 done).
    var onRegistered: ((VehicleType) -> Void)? = nil
    /// Called by "Start driving" / "Back to home", and by closing the wizard after the vehicle was registered.
    let onFinished: () -> Void
    /// Called when the driver leaves the wizard before registering. nil = dismiss this screen.
    var onExit: (() -> Void)? = nil

    @EnvironmentObject private var driverVM: DriverViewModel
    @StateObject private var vm = VehicleWizardViewModel()
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var sheet: WizardSheet?
    @State private var showCamera = false
    @State private var showGallery = false
    @State private var photoPage: WizardPage = .vehiclePhoto
    @State private var showDocs = false
    @State private var showAccess = false
    @State private var showSupport = false

    private var page: WizardPage { vm.state.page }

    private func leaveWizard() {
        if vm.state.registered {
            onFinished()
        } else if let onExit = onExit {
            onExit()
        } else {
            dismiss()
        }
    }

    private func goBack() {
        if !vm.back() { leaveWizard() }
    }

    var body: some View {
        ZStack {
            pageView
                .id(page)
                .transition(.opacity)
        }
        .animation(reduceMotion ? BubuStageMotion.reducedFade : BubuStageMotion.short, value: page)
        .stagePhotoSources(showCamera: $showCamera, showGallery: $showGallery) { image in
            let target = photoPage
            Task { await vm.handle(image: image, page: target, repository: driverVM.repository) }
        }
        .sheet(item: $sheet) { item in
            StageSheetContent(title: sheetTitle(item), onClose: { closeSheet() }) { sheetBody(item) }
        }
        .sheet(isPresented: $showDocs, onDismiss: { Task { await vm.reload(driverVM.repository) } }) {
            NavigationStack { DriverDocumentsView(vehicleType: vm.vehicleType) }
        }
        .sheet(isPresented: $showAccess, onDismiss: { Task { await vm.reload(driverVM.repository) } }) {
            NavigationStack { AccessSetupView(onDone: { showAccess = false }) }
        }
        .sheet(isPresented: $showSupport) { NavigationStack { SupportView() } }
        .task { await vm.reload(driverVM.repository) }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active { Task { await vm.reload(driverVM.repository) } }
        }
    }

    private func closeSheet() {
        sheet = nil
        vm.brandQuery = ""
    }

    @ViewBuilder private var pageView: some View {
        switch page {
        case .vehicle: vehiclePage
        case .capacity: capacityPage
        case .cert: certPage
        case .info: infoPage
        case .vehiclePhoto:
            photoPageView(.vehiclePhoto, title: "dp.vphoto_title", bodyKey: "dp.vphoto_body", image: vm.vehicleImage, example: true, optional: false)
        case .certPhoto:
            photoPageView(.certPhoto, title: "dp.cphoto_title", bodyKey: "dp.cphoto_body", image: vm.certImage, example: false, optional: false)
        case .criminal:
            photoPageView(.criminal, title: "dp.crim_title", bodyKey: "dp.crim_body", image: vm.criminalImage, example: false, optional: true)
        case .review: reviewPage
        case .status: statusPage
        }
    }

    // MARK: Shared page frame

    private func framed<Content: View, Footer: View>(title: String, canBack: Bool = true,
                                                    @ViewBuilder content: () -> Content,
                                                    @ViewBuilder footer: () -> Footer) -> some View {
        StagePage(title: title, step: VehicleWizardData.stepOf(page),
                  onBack: canBack ? { goBack() } : nil, onClose: { leaveWizard() }, onHelp: { sheet = .help },
                  offline: !monitor.isOnline, content: content, footer: footer)
    }

    // MARK: 1. vehicle

    private var vehiclePage: some View {
        framed(title: L("dp.w1_title"), canBack: false, content: {
            StageChoiceRow(title: L("dp.car"), sub: L("dp.car_sub"), selected: vm.state.moto == false,
                           leading: AnyView(BubuVehicleSide(type: .car))) { vm.chooseMoto(false) }
                .bubuEnter(0)
            StageChoiceRow(title: L("dp.moto"), sub: L("dp.moto_sub"), selected: vm.state.moto == true,
                           leading: AnyView(BubuVehicleSide(type: .motorcycle))) { vm.chooseMoto(true) }
                .bubuEnter(1)
        }, footer: {
            BubuButton(L("dp.continue"), enabled: vm.state.moto != nil, trailingIcon: "arrow_forward") { vm.next() }
        })
    }

    // MARK: 2. capacity

    private var capacityPage: some View {
        framed(title: L("dp.w2_title"), content: {
            Text(L("dp.w2_body")).stageBody(BubuColor.textSecondary)
            StageSelectField(label: L("dp.cap_label"), value: vm.state.capacity.map { L($0.titleKey) },
                             placeholder: L("dp.choose")) { sheet = .capacity }
        }, footer: {
            BubuButton(L("dp.continue"), enabled: vm.state.capacity != nil, trailingIcon: "arrow_forward") { vm.next() }
        })
    }

    // MARK: 3. certificate type

    private var certPage: some View {
        framed(title: L("dp.w3_title"), content: {
            Text(L("dp.w3_body")).stageBody(BubuColor.textSecondary)
            StageSelectField(label: L("dp.cert_label"), value: vm.state.cert.map { L($0.titleKey) },
                             placeholder: L("dp.choose")) { sheet = .cert }
        }, footer: {
            BubuButton(L("dp.continue"), enabled: vm.state.cert != nil, trailingIcon: "arrow_forward") { vm.next() }
        })
    }

    // MARK: 4. vehicle information

    private var infoPage: some View {
        let show = vm.state.showErrors
        let colour = VehicleWizardData.colour(id: vm.state.colourId)
        let required = L("dp.required")
        return framed(title: L(vm.moto ? "dp.w4_title_moto" : "dp.w4_title"), content: {
            StageSelectField(label: L("dp.brand"), value: vm.state.brand.isEmpty ? nil : vm.state.brand,
                             placeholder: L("dp.choose"),
                             error: show && vm.state.brand.trimmingCharacters(in: .whitespaces).isEmpty ? required : nil) { sheet = .brand }
            BubuTextField(L("dp.model"), text: Binding(get: { vm.state.model }, set: { vm.state.model = $0 }),
                          label: L("dp.model"),
                          error: show && vm.state.model.trimmingCharacters(in: .whitespaces).isEmpty ? required : nil)
            StageSelectField(label: L("dp.colour"), value: colour.map { L($0.nameKey) }, placeholder: L("dp.choose"),
                             error: show && colour == nil ? required : nil,
                             dot: colour.map { Color(bubuHex: $0.swatchHex) }) { sheet = .colour }
            BubuTextField("2018", text: Binding(get: { vm.state.year }, set: { vm.state.setYear($0) }),
                          label: L("dp.year"),
                          error: show && !VehicleWizardData.yearOk(vm.state.year, currentYear: vm.currentYear)
                              ? String(format: L("dp.year_bad"), VehicleWizardData.minYear, vm.currentYear + 1) : nil,
                          keyboard: .numberPad)
            BubuTextField(L("dp.plate"), text: Binding(get: { vm.state.plate }, set: { vm.state.plate = $0 }),
                          label: L("dp.plate"),
                          error: show && !VehicleWizardData.plateOk(vm.state.plate) ? required : nil,
                          noAutocapitalization: true)
        }, footer: {
            if let error = vm.registerError { StageInlineError(text: error) }
            BubuButton(L("dp.continue"), enabled: monitor.isOnline, loading: vm.state.registering, trailingIcon: "arrow_forward") {
                Task {
                    if let type = await vm.register() { onRegistered?(type) }
                }
            }
        })
    }

    // MARK: 5-7. photos

    private func photoPageView(_ target: WizardPage, title: String, bodyKey: String, image: UIImage?,
                               example: Bool, optional: Bool) -> some View {
        let state = vm.photoState(target)
        let done = state == .done
        let busy = state == .uploading || vm.photoBusy
        return framed(title: L(title), content: {
            if optional { StagePill(text: L("dp.optional")) }
            Text(L(bodyKey)).stageBody()
            if example && state == .empty { exampleCard }
            if state == .uploading || state == .done {
                StagePhotoPreview(image: image, busy: busy, addedText: L("dp.receipt_added"))
            }
            if state == .failed { StageInlineError(text: L("dp.photo_failed")) }
            StagePhotoButtons(hasPhoto: done, busy: busy,
                              onCamera: { photoPage = target; showCamera = true },
                              onGallery: { photoPage = target; showGallery = true })
        }, footer: {
            BubuButton(L("dp.continue"), enabled: done && !busy, trailingIcon: "arrow_forward") { vm.next() }
            if optional && !done { StageTextLink(L("dp.skip")) { vm.skipCriminal() } }
        })
    }

    /// Example of a good vehicle photo: BUBU's own drawing with the plate marked, not a photograph.
    private var exampleCard: some View {
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        return VStack(spacing: 10) {
            ZStack(alignment: .bottomTrailing) {
                BubuVehicleSide(type: vm.moto ? .motorcycle : .car)
                    .frame(width: 150, height: 64)
                    .padding(.vertical, 16)
                    .padding(.horizontal, 20)
                Text("12345 123 16")
                    .font(BubuFont.mono(size: 12, bold: true))
                    .foregroundColor(BubuColor.ink)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 3)
                    .background(RoundedRectangle(cornerRadius: 4, style: .continuous).fill(BubuColor.lime))
                    .padding(.trailing, 28)
                    .padding(.bottom, 16)
                    .environment(\.layoutDirection, .leftToRight)
            }
            Text(L("dp.example_note")).stageBody(BubuColor.textSecondary).multilineTextAlignment(.center)
        }
        .padding(16)
        .frame(maxWidth: .infinity)
        .background(shape.fill(BubuColor.tint))
        .overlay(shape.strokeBorder(BubuColor.lavender, lineWidth: 1))
        .accessibilityElement(children: .combine)
    }

    // MARK: 8. review

    private var reviewPage: some View {
        let rows = vm.reviewRows
        return framed(title: L("dp.w8_title"), content: {
            Text(L("dp.w8_body")).stageBody(BubuColor.textSecondary)
            ForEach(Array(rows.enumerated()), id: \.element.id) { index, row in
                reviewLine(row).bubuEnter(index)
            }
        }, footer: {
            BubuButton(L("dp.send"), enabled: WizardReview.sendEnabled(rows) && monitor.isOnline, loading: vm.sending) {
                Task { await vm.send(driverVM.repository) }
            }
        })
    }

    private func fix(_ row: ReviewRow) {
        if let target = row.page {
            // The vehicle information is already on the server: it is not edited from here.
            if target != .info { vm.state.go(target) }
        } else {
            showDocs = true
        }
    }

    private func reviewLine(_ row: ReviewRow) -> some View {
        let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
        let ok = row.status == .ok
        let needsFix = row.status == .fix || row.status == .missing
        let sub: String?
        switch row.status {
        case .fix: sub = row.detail ?? L("dp.fix_data")
        case .missing: sub = L("dp.add_it")
        case .waiting: sub = L("dp.in_review")
        case .notRequired: sub = L("dp.optional")
        case .ok: sub = row.detail
        }
        return Button(action: { fix(row) }) {
            HStack(spacing: 12) {
                StageTick(done: ok)
                VStack(alignment: .leading, spacing: 0) {
                    Text(L(row.titleKey)).stageLabel(weight: 700).multilineTextAlignment(.leading)
                    if let sub = sub {
                        Text(sub).stageLabel(needsFix ? BubuColor.danger : BubuColor.textSecondary, size: 15, weight: 500)
                            .multilineTextAlignment(.leading)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                BubuIcon("chevron_right", size: 22, tint: BubuColor.textSecondary, mirror: true)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(maxWidth: .infinity, minHeight: 64, alignment: .leading)
            .background(shape.fill(needsFix ? BubuColor.dangerSoft.opacity(0.55) : BubuColor.tint))
            .overlay(shape.strokeBorder(needsFix ? BubuColor.danger.opacity(0.45) : BubuColor.lavender, lineWidth: 1))
            .contentShape(shape)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityElement(children: .combine)
    }

    // MARK: 9. status

    private var statusPage: some View {
        let approved = vm.approval == .approved
        return StagePage(title: L(approved ? "dp.w9_title_done" : "dp.w9_title"), eyebrow: L("dp.w9_eyebrow"),
                         offline: !monitor.isOnline, content: {
            if let reason = vm.rejectionReason, !reason.isEmpty {
                StageNotice(text: reason, danger: true)
            }
            Text(String(format: L("dp.w9_hours"), VehicleWizardData.verifyHours)).stageLabel(weight: 700)
            VStack(alignment: .leading, spacing: 0) {
                timelineStep(L("dp.t_submitted"), action: nil, done: true, last: false, onTap: nil)
                timelineStep(L("dp.t_notifs"), action: vm.notificationsOn ? nil : L("dp.t_notifs_do"),
                             done: vm.notificationsOn, last: false,
                             onTap: vm.notificationsOn ? nil : { showAccess = true })
                timelineStep(L("dp.t_verified"), action: nil, done: approved, last: true, onTap: nil)
            }
            if vm.optionalDocsMissing {
                StageCard {
                    Text(L("dp.optional_docs")).stageLabel(size: 18, weight: 700)
                    Text(L("dp.optional_docs_body")).stageBody(BubuColor.textSecondary)
                    BubuButton(L("dp.import_docs"), style: .glass) { showDocs = true }
                }
            }
        }, footer: {
            BubuButton(L(approved ? "dp.start_driving" : "dp.back_home")) { onFinished() }
            StageTextLink(L("dp.contact_support")) { showSupport = true }
        })
    }

    private func timelineStep(_ title: String, action: String?, done: Bool, last: Bool, onTap: (() -> Void)?) -> some View {
        let row = HStack(alignment: .top, spacing: 14) {
            StageTick(done: done)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).stageLabel(done ? BubuColor.ink : BubuColor.textSecondary, size: 17, weight: 700)
                    .padding(.top, 4)
                if let action = action {
                    Text(action).stageLabel(BubuColor.electric, weight: 700).frame(minHeight: 44, alignment: .leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.bottom, last ? 0 : 20)
        }
        .background(alignment: .topLeading) {
            if !last {
                Rectangle()
                    .fill(done ? BubuColor.success : BubuColor.lavender)
                    .frame(width: 2)
                    .padding(.top, 32)
                    .padding(.leading, 15)
            }
        }
        return Group {
            if let onTap = onTap {
                Button(action: onTap) { row.contentShape(Rectangle()) }.buttonStyle(BubuPressStyle())
            } else {
                row
            }
        }
        .accessibilityElement(children: .combine)
    }

    // MARK: Sheets

    private func sheetTitle(_ item: WizardSheet) -> String {
        switch item {
        case .capacity: return L("dp.cap_label")
        case .cert: return L("dp.cert_label")
        case .brand: return L("dp.brand")
        case .colour: return L("dp.colour")
        case .help: return L("dp.help")
        }
    }

    @ViewBuilder private func sheetBody(_ item: WizardSheet) -> some View {
        switch item {
        case .capacity:
            ForEach(EngineCapacity.allCases, id: \.self) { c in
                StageSheetOption(label: L(c.titleKey), selected: vm.state.capacity == c) {
                    vm.state.capacity = c
                    closeSheet()
                }
            }
        case .cert:
            ForEach(CertType.allCases, id: \.self) { c in
                StageSheetOption(label: L(c.titleKey), selected: vm.state.cert == c) {
                    vm.state.cert = c
                    closeSheet()
                }
            }
        case .brand:
            brandList
        case .colour:
            ForEach(VehicleWizardData.colours, id: \.id) { c in
                StageSheetOption(label: L(c.nameKey), dot: Color(bubuHex: c.swatchHex), selected: vm.state.colourId == c.id) {
                    vm.state.colourId = c.id
                    closeSheet()
                }
            }
        case .help:
            Text(L("dp.help_body")).stageBody()
            BubuButton(L("dp.contact_support"), style: .glass) {
                closeSheet()
                showSupport = true
            }
        }
    }

    /// Searchable brand list with A-Z letter headers. A search with no match offers the typed text as the brand.
    @ViewBuilder private var brandList: some View {
        BubuTextField(L("dp.brand_search"), text: $vm.brandQuery, leadingIcon: "search")
        let groups = VehicleWizardData.grouped(VehicleWizardData.brands(moto: vm.moto), query: vm.brandQuery)
        ForEach(Array(groups.enumerated()), id: \.offset) { _, group in
            BubuEyebrow(group.letter, color: BubuColor.electric).padding(.top, 6).padding(.leading, 4)
            ForEach(group.names, id: \.self) { name in
                StageSheetOption(label: name, selected: vm.state.brand == name) {
                    vm.state.brand = name
                    closeSheet()
                }
            }
        }
        let typed = vm.brandQuery.trimmingCharacters(in: .whitespaces)
        if groups.isEmpty && !typed.isEmpty {
            StageSheetOption(label: String(format: L("dp.brand_use"), typed), selected: false) {
                vm.state.brand = typed
                closeSheet()
            }
        }
    }
}


/// "Devenir conducteur" for a signed-in rider: choose the driver role, run the vehicle wizard, then open the driver side.
struct BecomeDriverFlowView: View {
    @EnvironmentObject private var appState: AppState
    @StateObject private var driverVM = DriverViewModel()
    @State private var roleChosen = false

    var body: some View {
        NavigationStack {
            if !roleChosen {
                DriverRoleChoiceView { _ in roleChosen = true }
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button(L("common.cancel")) { appState.showBecomeDriver = false }
                        }
                    }
            } else {
                DriverVehicleWizardView(
                    onRegistered: { _ in },
                    onFinished: { Task { await finish() } },
                    onExit: { roleChosen = false })
                .environmentObject(driverVM)
            }
        }
    }

    /// The server turned the rider into a driver when the vehicle was registered: reload the account and open the driver side.
    @MainActor private func finish() async {
        AppFlavor.setCurrent(.driver)
        if let user = try? await APIClient.shared.myProfile() { appState.signIn(user: user) }
        appState.showBecomeDriver = false
    }
}
