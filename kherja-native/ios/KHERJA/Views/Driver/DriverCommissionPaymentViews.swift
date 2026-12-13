import SwiftUI
import UIKit
import PhotosUI
import UniformTypeIdentifiers

// Commission payments V2 screens (manual Flexy / BaridiMob + proof). Contract: design/COMMISSION_PAYMENTS_V2.md.
//   DriverCommissionPayView        instructions (holder / number / RIP + copy, per-settlement reference code) -> amount +
//                                  receipt number + proof -> submitted | local DRAFT (offline)
//   CommissionPaymentDetailView    status timeline (age while under review), needs_info = ACTION REQUIRED + reply form,
//                                  rejected + reason + pay again, approved + receipt
//   CommissionReceiptView          approved payment receipt
// All rules (validation, status mapping, drafts, idempotency, error mapping) live in the pure files
// Services/CommissionPaymentLogic.swift + CommissionDraftStore.swift; these views stay thin. NOT VERIFIED (no Xcode / simulator / device).

// MARK: - Shared helpers

func commissionText(_ message: CommissionMessage) -> String {
    if let amount = message.amount { return String(format: L(message.key), formatDZD(amount)) }
    return L(message.key)
}

func commissionFailureText(_ failure: CommissionFailure) -> String {
    // `amount_too_high` carries the server's own text with the remaining payable amount.
    if failure.kind == .amountTooHigh, let text = failure.serverMessage, !text.isEmpty { return text }
    var text = L(failure.messageKey)
    if failure.kind == .rateLimited, let sec = failure.retryAfterSec, sec > 0 {
        text += " " + String(format: L("driver.commission.retry_after"), max(1, (sec + 59) / 60))
    }
    return text
}

/// "3 h" / "12 min" / "just now" for a created_at instant.
func commissionAgeText(_ createdAt: String?) -> String? {
    guard let minutes = CommissionAge.minutes(since: createdAt, now: Date()) else { return nil }
    let value = CommissionAge.value(minutes: minutes)
    return value.unit == .now ? L(value.key) : String(format: L(value.key), value.count)
}

func commissionMethodTitle(_ method: String) -> String {
    switch method.lowercased() {
    case "flexy": return "Flexy"
    case "baridimob": return "BaridiMob"
    case "chargily": return "Chargily"
    default: return method.capitalized
    }
}

// MARK: - Small components

/// A value with a 44 pt copy button (account numbers, RIP, reference code).
struct CommissionCopyRow: View {
    let label: String
    let value: String
    var mono: Bool = false
    @State private var copied = false

    var body: some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(label).bubuText(.bodySm, color: BubuColor.textSecondary)
                Text(value).bubuText(mono ? .mono : .bodyLg)
                    .textSelection(.enabled)
                    .environment(\.layoutDirection, .leftToRight)   // numbers / codes read left to right in RTL too
            }
            Spacer(minLength: 8)
            Button(action: copy) {
                HStack(spacing: 4) {
                    BubuIcon(copied ? "check" : "content_copy", size: 18, tint: BubuColor.navy)
                    Text(copied ? L("driver.commission.copied") : L("driver.commission.copy"))
                        .bubuText(.labelMd, color: BubuColor.navy)
                }
                .frame(minWidth: 44, minHeight: 44)
            }
            .buttonStyle(BubuPressStyle())
            .accessibilityLabel("\(L("driver.commission.copy")) \(label)")
        }
    }

    private func copy() {
        UIPasteboard.general.string = value
        copied = true
        UIAccessibility.post(notification: .announcement, argument: L("driver.commission.copied"))
        Task {
            try? await Task.sleep(nanoseconds: 1_800_000_000)
            copied = false
        }
    }
}

/// The per-settlement reference code, prominent: this is what the driver writes in the transfer note.
struct CommissionReferenceCodeCard: View {
    let code: String
    @State private var copied = false

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 10) {
                Text(L("driver.commission.ref_code_title")).bubuText(.label)
                Text(code).bubuText(.heading, color: BubuColor.navy)
                    .lineLimit(1).minimumScaleFactor(0.6)
                    .textSelection(.enabled)
                    .environment(\.layoutDirection, .leftToRight)
                Text(L("driver.commission.ref_code_hint")).bubuText(.bodySm, color: BubuColor.textSecondary)
                BubuButton(copied ? L("driver.commission.copied") : L("driver.commission.copy_code"), style: .glass,
                           leadingIcon: copied ? "check" : "content_copy") {
                    UIPasteboard.general.string = code
                    copied = true
                    UIAccessibility.post(notification: .announcement, argument: L("driver.commission.copied"))
                }
            }
        }
    }
}

/// needs_info: staff asked a question. Shown first on the dashboard and the blocked screen.
struct CommissionActionRequiredCard: View {
    let payment: CommissionPayment
    let onOpen: () -> Void

    var body: some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 10) {
                BubuChip(text: L("driver.commission.action_required"), background: BubuColor.dangerSoft,
                         foreground: BubuColor.onDangerSoft, icon: "warning")
                Text(payment.infoQuestion ?? L("driver.commission.needs_info_default")).bubuText(.bodyLg)
                if let expires = payment.infoExpiresAtLocal, !expires.isEmpty {
                    Text(String(format: L("driver.commission.answer_by"), CommissionTime.displayDateTime(local: expires)))
                        .bubuText(.bodySm, color: BubuColor.burgundy)
                }
                BubuButton(L("driver.commission.answer_now"), style: .burgundy, action: onOpen)
            }
        }
    }
}

/// Proof attach: photo library, camera, or a file (PDF). HEIC and oversized photos are converted to JPEG here.
struct CommissionProofPicker: View {
    @Binding var proof: CommissionProofFile?
    @Binding var problem: CommissionMessage?
    var hint: String
    @State private var pickedItem: PhotosPickerItem?
    @State private var showPhotos = false
    @State private var showCamera = false
    @State private var showFiles = false

    private var cameraAvailable: Bool { UIImagePickerController.isSourceTypeAvailable(.camera) }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if let proof {
                GlassListRow(title: proof.fileName, subtitle: String(format: L("driver.commission.proof_size_kb"), max(1, proof.data.count / 1024)),
                             icon: proof.mime == "application/pdf" ? "description" : "check_circle") {
                    Button { self.proof = nil } label: {
                        BubuIcon("delete", size: 22, tint: BubuColor.burgundy).frame(minWidth: 44, minHeight: 44)
                    }
                    .accessibilityLabel(L("driver.commission.remove_proof"))
                }
            } else {
                BubuUploadZone(title: L("driver.commission.upload_proof"), hint: hint, state: .missing) { showPhotos = true }
            }
            HStack(spacing: 10) {
                if cameraAvailable {
                    BubuButton(L("driver.commission.take_photo"), style: .glass, leadingIcon: "photo_camera") { showCamera = true }
                }
                BubuButton(L("driver.commission.choose_file"), style: .glass, leadingIcon: "upload_file") { showFiles = true }
            }
            .sheet(isPresented: $showCamera) { CameraPicker { data in accept(data) } }
            if let problem {
                Text(commissionText(problem)).bubuText(.bodySm, color: BubuColor.burgundy)
            }
        }
        .photosPicker(isPresented: $showPhotos, selection: $pickedItem, matching: .images)
        .onChange(of: pickedItem) { _, item in
            Task {
                guard let item, let data = try? await item.loadTransferable(type: Data.self) else { return }
                accept(data)
                pickedItem = nil
            }
        }
        .fileImporter(isPresented: $showFiles, allowedContentTypes: [.pdf, .jpeg, .png, .webP]) { result in
            guard case .success(let url) = result else { return }
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            if let data = try? Data(contentsOf: url) { accept(data) }
        }
    }

    private func accept(_ data: Data) {
        guard let file = Self.prepare(data) else {
            proof = nil
            problem = CommissionProofCheck.badType.message
            return
        }
        let check = CommissionProof.check(size: file.data.count, mime: file.mime)
        proof = check == .ok ? file : nil
        problem = check.message
    }

    /// jpeg / png / webp / pdf pass through; anything else the system can decode (HEIC...) becomes JPEG, shrunk until it fits.
    static func prepare(_ data: Data) -> CommissionProofFile? {
        if let mime = CommissionProof.sniff(data) {
            if data.count <= CommissionProof.maxBytes || mime == "application/pdf" {
                return CommissionProofFile(data: data, mime: mime, fileName: CommissionProof.fileName(mime: mime))
            }
        }
        guard let image = UIImage(data: data) else { return nil }
        var smallest: Data?
        for quality in [0.85, 0.7, 0.5, 0.35] as [CGFloat] {
            guard let jpg = image.jpegData(compressionQuality: quality) else { continue }
            smallest = jpg
            if jpg.count <= CommissionProof.maxBytes { break }
        }
        guard let out = smallest else { return nil }
        return CommissionProofFile(data: out, mime: "image/jpeg", fileName: CommissionProof.fileName(mime: "image/jpeg"))
    }
}

// MARK: - Pay flow

struct DriverCommissionPayView: View {
    var settlementId: String? = nil
    @StateObject private var cvm = DriverCommissionViewModel()
    @StateObject private var vm = CommissionPaymentViewModel()
    @ObservedObject private var network = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @State private var step = 0
    @State private var method = ""
    @State private var amountText = ""
    @State private var reference = ""
    @State private var proof: CommissionProofFile?
    @State private var proofProblem: CommissionMessage?
    @State private var attempted = false
    @State private var draftRestored = false
    @State private var route: PayRoute?

    private enum PayRoute: Hashable { case payment(String) }

    private var settlement: CommissionSettlement? {
        if let settlementId, let found = cvm.settlements.first(where: { $0.id == settlementId }) { return found }
        return cvm.payableSettlement
    }
    private var targetId: String? { settlement?.id ?? settlementId }
    private var payable: Int { vm.instructions?.payableDZD ?? settlement?.payableNowDZD ?? 0 }
    private var methods: [CommissionInstructionMethod] { vm.instructions?.usableMethods ?? [] }
    private var selected: CommissionInstructionMethod? { methods.first(where: { $0.method == method }) }
    private var formInput: CommissionFormInput {
        CommissionFormInput(method: method, amountText: amountText, reference: reference, proofSize: proof?.data.count,
                            proofMime: proof?.mime, payableDZD: payable, requiresProof: selected?.requiresProof ?? true)
    }
    private var check: CommissionFormCheck { CommissionFormCheck.evaluate(formInput) }
    private var amountError: String? {
        guard attempted || !amountText.isEmpty else { return nil }
        return check.amount.message.map(commissionText)
    }
    private var referenceError: String? { attempted ? check.reference.message.map(commissionText) : nil }

    var body: some View {
        BubuScreen(title: L("driver.commission.pay_title")) {
            OfflineBanner()
            stateContent
        }
        .bubuFooter { footer }
        .navigationDestination(item: $route) { destination in
            if case .payment(let id) = destination { CommissionPaymentDetailView(paymentId: id) }
        }
        .task { await load() }
    }

    // MARK: states

    @ViewBuilder private var stateContent: some View {
        if case .submitted(let sent) = vm.result {
            SuccessState(title: L("driver.commission.submitted_title"),
                         message: String(format: L("driver.commission.submitted_body"), formatDZD(sent.amountDZD)))
        } else if vm.result == .draftSaved {
            // Honest offline state: NOT a success. Nothing was sent.
            EmptyState(title: L("driver.commission.draft_saved_title"), message: L("driver.commission.draft_saved_body"))
        } else if let i = vm.instructions {
            flow(i)
        } else if vm.loadFailed || cvm.loadFailed {
            ErrorState(title: L("error.generic"), message: L("driver.commission.load_failed"), retryTitle: L("common.retry")) {
                Task { await load() }
            }
        } else if cvm.isLoading || vm.isLoading || targetId != nil {
            SkeletonList(count: 3)
        } else if cvm.latestPending != nil {
            SuccessState(title: L("driver.commission.pending_title"), message: L("driver.commission.pending_banner"))
        } else {
            EmptyState(title: L("driver.commission.nothing_due"))
        }
    }

    @ViewBuilder private func flow(_ i: CommissionPaymentInstructions) -> some View {
        if i.payableDZD <= 0 {
            BubuNoticeBanner(text: L("driver.commission.all_reserved"), status: .info, icon: "pending_actions")
            if let waiting = cvm.latestPending {
                GlassListRow(title: commissionMethodTitle(waiting.method), subtitle: waiting.reference, icon: "payments",
                             showChevron: true, onTap: { route = .payment(waiting.id) }) {
                    StatusBadge(paymentStatus(waiting.status).0, status: paymentStatus(waiting.status).1)
                }
            }
        } else if step == 0 {
            instructionStep(i)
        } else {
            detailsStep(i)
        }
    }

    // MARK: step 1 - instructions

    @ViewBuilder private func instructionStep(_ i: CommissionPaymentInstructions) -> some View {
        // Violet board "Commission": violet glass amount card, caps "pay with", method rows (violet edge + lime ✓).
        BubuVioletCard {
            if let due = i.payByLocalDate ?? i.dueDateLocal, !due.isEmpty {
                Text(String(format: L("driver.commission.pay_by"), CommissionTime.displayDate(local: due)))
                    .bubuText(.bodySm, color: BubuOnVioletSoft)
            } else {
                Text(L("driver.commission.payable_now")).bubuText(.bodySm, color: BubuOnVioletSoft)
            }
            BubuCountUpText(text: formatDZD(i.payableDZD), style: .display, color: .white).lineLimit(1).minimumScaleFactor(0.6)
            if i.pendingReservedDZD > 0 {
                Text(String(format: L("driver.commission.reserved_note"), formatDZD(i.pendingReservedDZD)))
                    .bubuText(.caption, color: BubuOnVioletSoft)
            }
        }
        .bubuEnter(0)
        if !i.referenceCode.isEmpty { CommissionReferenceCodeCard(code: i.referenceCode) }
        BubuCapsLabel(L("driver.commission.method"))
        if methods.isEmpty {
            BubuNoticeBanner(text: L("driver.commission.no_methods"), status: .warning, icon: "info")
        }
        ForEach(methods) { m in
            BubuOptionCard(icon: "payments", title: commissionMethodTitle(m.method), selected: method == m.method) {
                method = m.method
            }
        }
        if let m = selected {
            GlassCard {
                VStack(alignment: .leading, spacing: 12) {
                    Text(L("driver.commission.instructions")).bubuText(.label)
                    if let holder = m.holder, !holder.isEmpty {
                        CommissionCopyRow(label: L("driver.commission.account_holder"), value: holder)
                    }
                    if let account = m.copyableAccount {
                        CommissionCopyRow(label: m.method.lowercased() == "baridimob" ? "RIP" : L("driver.commission.account_number"),
                                          value: account, mono: true)
                    }
                    if let all = m.copyText, !all.isEmpty {
                        BubuButton(L("driver.commission.copy_all"), style: .glass, leadingIcon: "content_copy") {
                            UIPasteboard.general.string = all
                            UIAccessibility.post(notification: .announcement, argument: L("driver.commission.copied"))
                        }
                    }
                }
            }
        }
        GlassCard {
            VStack(alignment: .leading, spacing: 10) {
                Text(L("driver.commission.how_it_works")).bubuText(.label)
                BubuTimeline(steps: [
                    TimelineStep(title: L("driver.commission.step_pay"), subtitle: L("driver.commission.step_pay_body"), current: true),
                    TimelineStep(title: L("driver.commission.step_note"), subtitle: L("driver.commission.step_note_body")),
                    TimelineStep(title: L("driver.commission.step_proof"), subtitle: L("driver.commission.step_proof_body")),
                    TimelineStep(title: L("driver.commission.step_wait"), subtitle: L("driver.commission.step_wait_body")),
                ])
            }
        }
    }

    // MARK: step 2 - amount, receipt number, proof

    @ViewBuilder private func detailsStep(_ i: CommissionPaymentInstructions) -> some View {
        BubuTextButton(L("driver.commission.back_to_instructions")) { step = 0 }
        if draftRestored {
            BubuNoticeBanner(text: L("driver.commission.draft_restored"), status: .info, icon: "info",
                             actionTitle: L("driver.commission.discard_draft")) {
                if let id = targetId { vm.discardDraft(settlementId: id) }
                draftRestored = false
                amountText = String(payable)
                reference = ""
                proof = nil
            }
        }
        if !i.referenceCode.isEmpty {
            BubuChip(text: i.referenceCode, icon: "pin")
        }
        BubuTextField("0", text: $amountText, label: L("driver.commission.amount"), leadingIcon: "payments",
                      error: amountError, keyboard: .numberPad)
        HStack {
            Text(String(format: L("driver.commission.amount_hint"), formatDZD(i.payableDZD)))
                .bubuText(.bodySm, color: BubuColor.textSecondary)
            Spacer()
            BubuTextButton(L("driver.commission.pay_full")) { amountText = String(i.payableDZD) }
        }
        BubuTextField(L("driver.commission.reference_placeholder"), text: $reference, label: L("driver.commission.reference"),
                      leadingIcon: "pin", error: referenceError, noAutocapitalization: true)
        Text(L("driver.commission.reference_help")).bubuText(.bodySm, color: BubuColor.textSecondary)
        CommissionProofPicker(proof: $proof, problem: $proofProblem,
                              hint: (selected?.requiresProof ?? true) ? L("driver.commission.proof_required") : L("driver.commission.proof_optional"))
        if attempted, proofProblem == nil, let message = check.proof.message {
            Text(commissionText(message)).bubuText(.bodySm, color: BubuColor.burgundy)
        }
        if !network.isOnline {
            BubuNoticeBanner(text: L("driver.commission.offline_draft_note"), status: .warning, icon: "offline")
        }
        if let failure = vm.failure {
            BubuNoticeBanner(text: commissionFailureText(failure), status: .danger, icon: "error_circle")
        }
    }

    // MARK: footer / actions

    @ViewBuilder private var footer: some View {
        if case .submitted(let sent) = vm.result {
            VStack(spacing: 10) {
                BubuButton(L("driver.commission.view_status")) { route = .payment(sent.id) }
                BubuButton(L("common.done"), style: .glass) { dismiss() }
            }
        } else if vm.result == .draftSaved {
            BubuButton(L("common.done")) { dismiss() }
        } else if let i = vm.instructions, i.payableDZD > 0 {
            if step == 0 {
                BubuButton(L("driver.commission.i_paid"), enabled: selected != nil) {
                    if amountText.isEmpty { amountText = String(i.payableDZD) }
                    step = 1
                }
            } else {
                BubuButton(network.isOnline ? L("driver.commission.submit") : L("driver.commission.save_draft"),
                           enabled: !vm.isSubmitting, loading: vm.isSubmitting) { submit() }
            }
        }
    }

    private func submit() {
        attempted = true
        guard check.isValid, let id = targetId else { return }
        Task { await vm.submit(settlementId: id, form: formInput, proof: proof) }
    }

    private func load() async {
        await cvm.load()
        guard let id = targetId else { return }
        await vm.loadInstructions(settlementId: id)
        if let saved = vm.restoreDraft(settlementId: id), amountText.isEmpty, reference.isEmpty, proof == nil {
            method = saved.draft.method
            amountText = saved.draft.amountText
            reference = saved.draft.reference
            proof = saved.proof
            draftRestored = true
            step = 1
        }
        if method.isEmpty, methods.count == 1 { method = methods[0].method }
    }
}

// MARK: - Payment detail: status timeline, ACTION REQUIRED reply, rejected, approved + receipt

struct CommissionPaymentDetailView: View {
    let paymentId: String
    @StateObject private var vm = CommissionPaymentViewModel()
    @ObservedObject private var network = NetworkMonitor.shared
    @State private var route: DetailRoute?
    @State private var reply = ""
    @State private var replyProof: CommissionProofFile?
    @State private var proofProblem: CommissionMessage?
    @State private var replyAttempted = false

    private enum DetailRoute: Hashable { case receipt, payAgain(String?) }

    private var replyError: String? {
        guard replyAttempted else { return nil }
        return CommissionRespondCheck.evaluate(message: reply, hasProof: replyProof != nil).message.map(commissionText)
    }

    var body: some View {
        BubuScreen(title: L("driver.commission.payment_title")) {
            OfflineBanner()
            if let detail = vm.detail {
                content(detail)
            } else if vm.loadFailed {
                ErrorState(title: L("error.generic"), message: L("driver.commission.load_failed"), retryTitle: L("common.retry")) {
                    Task { await vm.loadDetail(id: paymentId) }
                }
            } else {
                SkeletonList(count: 3)
            }
        }
        .refreshable { await vm.loadDetail(id: paymentId) }
        .task { await vm.loadDetail(id: paymentId) }
        .navigationDestination(item: $route) { destination in
            switch destination {
            case .receipt: CommissionReceiptView(paymentId: paymentId)
            case .payAgain(let settlementId): DriverCommissionPayView(settlementId: settlementId)
            }
        }
    }

    @ViewBuilder private func content(_ detail: CommissionPaymentDetail) -> some View {
        let p = detail.payment
        let badge = paymentStatus(p.status)
        GlassCard {
            VStack(alignment: .leading, spacing: 8) {
                HStack(alignment: .firstTextBaseline) {
                    BubuCountUpText(text: formatDZD(p.amountDZD), style: .display, color: BubuColor.navy).lineLimit(1).minimumScaleFactor(0.6)
                    Spacer()
                    StatusBadge(badge.0, status: badge.1)
                }
                BubuKeyValueRow(label: L("driver.commission.method"), value: commissionMethodTitle(p.method))
                if let ref = p.reference, !ref.isEmpty { BubuKeyValueRow(label: L("driver.commission.reference"), value: ref) }
                if let code = p.settlementReferenceCode, !code.isEmpty {
                    BubuKeyValueRow(label: L("driver.commission.ref_code_title"), value: code)
                }
            }
        }
        if vm.replySent {
            BubuNoticeBanner(text: L("driver.commission.reply_sent"), status: .success, icon: "check_circle")
        }
        statusBlock(p)
        SectionHeader(L("driver.commission.progress"))
        BubuTimeline(steps: CommissionTimeline.steps(for: p.statusKind).map { timelineStep($0, p) })
        let notes = detail.thread.filter { !($0.message ?? "").isEmpty }
        if !notes.isEmpty {
            SectionHeader(L("driver.commission.thread"))
            ForEach(notes) { event in
                GlassCard {
                    VStack(alignment: .leading, spacing: 4) {
                        if let key = event.eventKind.titleKey { Text(L(key)).bubuText(.label) }
                        Text(event.message ?? "").bubuText(.body)
                        Text(CommissionTime.displayDateTime(local: event.createdAtLocal ?? event.createdAt))
                            .bubuText(.caption)
                    }
                }
            }
        }
    }

    @ViewBuilder private func statusBlock(_ p: CommissionPayment) -> some View {
        switch p.statusKind {
        case .needsInfo:
            if p.canRespond { replyCard(p) } else {
                BubuNoticeBanner(text: L("driver.commission.needs_info_closed"), status: .warning, icon: "info")
            }
        case .rejected:
            VStack(alignment: .leading, spacing: 10) {
                BubuNoticeBanner(text: rejectionText(p), status: .danger, icon: "error_circle")
                BubuButton(L("driver.commission.pay_again")) { route = .payAgain(p.settlementId) }
            }
        case .approved:
            VStack(alignment: .leading, spacing: 10) {
                BubuNoticeBanner(text: String(format: L("driver.commission.approved_on"),
                                              CommissionTime.displayDateTime(local: p.reviewedAtLocal ?? p.reviewedAt)),
                                 status: .success, icon: "check_circle")
                BubuButton(L("driver.commission.view_receipt"), leadingIcon: "receipt_long") { route = .receipt }
            }
        case .pending, .unknown:
            underReview(p)
        }
    }

    @ViewBuilder private func underReview(_ p: CommissionPayment) -> some View {
        let age = commissionAgeText(p.createdAt)
        let minutes = CommissionAge.minutes(since: p.createdAt, now: Date()) ?? 0
        BubuNoticeBanner(text: age.map { String(format: L("driver.commission.waiting_for"), $0) } ?? L("driver.commission.pending_banner"),
                         status: .info, icon: "pending_actions")
        if CommissionAge.isLongerThanUsual(minutes: minutes, slaHours: 24) {
            BubuNoticeBanner(text: L("driver.commission.review_slow"), status: .warning, icon: "schedule")
        }
    }

    @ViewBuilder private func replyCard(_ p: CommissionPayment) -> some View {
        GlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                BubuChip(text: L("driver.commission.action_required"), background: BubuColor.dangerSoft,
                         foreground: BubuColor.onDangerSoft, icon: "warning")
                Text(p.infoQuestion ?? L("driver.commission.needs_info_default")).bubuText(.bodyLg)
                if let expires = p.infoExpiresAtLocal, !expires.isEmpty {
                    Text(String(format: L("driver.commission.answer_by"), CommissionTime.displayDateTime(local: expires)))
                        .bubuText(.bodySm, color: BubuColor.burgundy)
                }
                BubuTextField(L("driver.commission.reply_placeholder"), text: $reply, label: L("driver.commission.reply_label"),
                              error: replyError, multiline: true, minHeight: 96)
                CommissionProofPicker(proof: $replyProof, problem: $proofProblem, hint: L("driver.commission.reply_proof_hint"))
                if let failure = vm.failure {
                    BubuNoticeBanner(text: commissionFailureText(failure), status: .danger, icon: "error_circle")
                }
                if !network.isOnline {
                    Text(L("driver.commission.reply_needs_connection")).bubuText(.bodySm, color: BubuColor.textSecondary)
                }
                BubuButton(L("driver.commission.send_reply"), enabled: network.isOnline && !vm.isSubmitting,
                           loading: vm.isSubmitting) { sendReply() }
            }
        }
    }

    private func sendReply() {
        replyAttempted = true
        guard CommissionRespondCheck.evaluate(message: reply, hasProof: replyProof != nil) == .ok else { return }
        Task {
            if await vm.respond(paymentId: paymentId, message: reply, proof: replyProof) {
                reply = ""
                replyProof = nil
                replyAttempted = false
            }
        }
    }

    private func rejectionText(_ p: CommissionPayment) -> String {
        var parts = [L("driver.commission.payment.rejected")]
        if let key = CommissionRejection.labelKey(p.rejectionCode) { parts.append(L(key)) }
        if let reason = p.rejectionReason, !reason.isEmpty { parts.append(reason) }
        return parts.joined(separator: ": ")
    }

    private func timelineStep(_ step: CommissionTimelineStep, _ p: CommissionPayment) -> TimelineStep {
        var subtitle: String?
        switch step.kind {
        case .submitted: subtitle = CommissionTime.displayDateTime(local: p.createdAtLocal ?? p.createdAt)
        case .underReview:
            if step.state == .current, let age = commissionAgeText(p.createdAt) {
                subtitle = String(format: L("driver.commission.waiting_for"), age)
            }
        case .needsInfo: subtitle = CommissionTime.displayDateTime(local: p.infoRequestedAtLocal)
        case .approved, .rejected: subtitle = CommissionTime.displayDateTime(local: p.reviewedAtLocal ?? p.reviewedAt)
        case .decision: subtitle = nil
        }
        let shown = (subtitle?.isEmpty ?? true) ? nil : subtitle
        return TimelineStep(title: L(step.kind.titleKey), subtitle: shown, done: step.state == .done,
                            current: step.state == .current || step.state == .action || step.state == .failed)
    }
}

// MARK: - Receipt

struct CommissionReceiptView: View {
    let paymentId: String
    @StateObject private var vm = CommissionPaymentViewModel()

    var body: some View {
        BubuScreen(title: L("driver.commission.receipt_title")) {
            OfflineBanner()
            if let r = vm.receipt {
                receipt(r)
            } else if vm.loadFailed {
                ErrorState(title: L("error.generic"),
                           message: vm.failure.map(commissionFailureText) ?? L("driver.commission.load_failed"),
                           retryTitle: L("common.retry")) { Task { await vm.loadReceipt(paymentId: paymentId) } }
            } else {
                SkeletonList(count: 3)
            }
        }
        .task { await vm.loadReceipt(paymentId: paymentId) }
    }

    @ViewBuilder private func receipt(_ r: CommissionReceipt) -> some View {
        BubuBlueCard {
            Text(L("driver.commission.receipt_amount")).bubuText(.body, color: Color.white.opacity(0.9))
            BubuCountUpText(text: formatDZD(r.amountDZD), style: .displayLg, color: .white).lineLimit(1).minimumScaleFactor(0.6)
            Text(r.receiptNo).bubuText(.mono, color: .white)
        }
        GlassCard {
            VStack(alignment: .leading, spacing: 8) {
                BubuKeyValueRow(label: L("driver.commission.method"), value: commissionMethodTitle(r.method))
                if let ref = r.reference, !ref.isEmpty { BubuKeyValueRow(label: L("driver.commission.reference"), value: ref) }
                if let code = r.settlementReferenceCode, !code.isEmpty {
                    BubuKeyValueRow(label: L("driver.commission.ref_code_title"), value: code)
                }
                BubuKeyValueRow(label: L("driver.commission.week"),
                                value: "\(CommissionTime.displayDate(local: r.weekStartLocal)) \u{2013} \(CommissionTime.displayDate(local: r.weekEndLocal))")
                BubuKeyValueRow(label: L("driver.commission.submitted_at"), value: CommissionTime.displayDateTime(local: r.submittedAtLocal))
                BubuKeyValueRow(label: L("driver.commission.approved_at"), value: CommissionTime.displayDateTime(local: r.reviewedAtLocal))
            }
        }
        GlassCard {
            VStack(alignment: .leading, spacing: 8) {
                Text(L("driver.commission.settlement")).bubuText(.label)
                BubuKeyValueRow(label: L("driver.commission.total_due"), value: formatDZD(r.settlementDueDZD))
                BubuKeyValueRow(label: L("driver.commission.total_paid"), value: formatDZD(r.settlementPaidDZD))
                BubuKeyValueRow(label: L("driver.commission.outstanding"), value: formatDZD(r.settlementOutstandingDZD),
                                valueColor: r.settlementOutstandingDZD > 0 ? BubuColor.burgundy : BubuColor.success)
            }
        }
        Text(L("driver.commission.receipt_note")).bubuText(.bodySm, color: BubuColor.textSecondary)
    }
}
