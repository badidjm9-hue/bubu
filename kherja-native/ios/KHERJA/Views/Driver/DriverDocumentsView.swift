import SwiftUI
import PhotosUI
import UniformTypeIdentifiers
import UIKit

/// DriverDocuments: upload the 5 required documents and see each one's
/// review state + the overall approval status.
///
/// Approval flow (server-enforced, backend/server/server.js):
/// 1. Driver registers (vehicle type FIRST — Car or Moto).
/// 2. Driver uploads the documents for THAT vehicle:
///    car  → ID Card, Driving Licence, Vehicle Card (registration), Insurance, Profile Photo
///    moto → ID Card, Driving Licence, Moto Card (registration), Insurance, Profile Photo
/// 3. Once all 5 are uploaded the server moves the profile to
///    `under_review` automatically — the driver sees PENDING.
/// 4. A human admin reviews in the Admin dashboard and ACCEPTS or
///    REJECTS (with a reason). Only after ALL 5 are VERIFIED (approved)
///    can the admin approve; only then can the driver go online or
///    receive requests — the server returns 403 before that, and the
///    dashboard toggle is disabled too.
/// A rejected driver sees the admin's reason here and can re-upload.
struct DriverDocumentsView: View {
    /// Vehicle type chosen at registration; the document list adapts.
    /// Falls back to the registered vehicle on the driver profile.
    var vehicleType: VehicleType? = nil
    /// Auth flow only: called when all required documents are uploaded
    /// (submitted for review) so the flow can sign the driver in as PENDING.
    var onFinished: (() -> Void)? = nil

    @EnvironmentObject private var vm: DriverViewModel
    @State private var selectedKind: DriverDocument.Kind = .nationalId
    @State private var selectedItem: PhotosPickerItem?
    @State private var showPhotoPicker = false
    @State private var showCamera = false
    @State private var uploadingKinds: Set<DriverDocument.Kind> = []
    @State private var statusMessage: String?

    /// Required kinds in board order (ID, licence, vehicle card first).
    private var requiredKinds: [DriverDocument.Kind] {
        [.nationalId, .drivingLicence, .vehicleRegistration, .insurance, .profilePhoto]
    }

    private var effectiveVehicleType: VehicleType {
        vehicleType ?? vm.driver?.vehicle?.type ?? .car
    }

    private var rejectionReason: String? {
        vm.repository.rejectionReason ?? vm.driver?.rejectionReason
    }

    /// Label for a kind; the vehicle card adapts to car vs moto.
    private func label(for kind: DriverDocument.Kind) -> String {
        if kind == .vehicleRegistration && effectiveVehicleType == .motorcycle {
            return L("driver.documents.vehicle_registration_moto")
        }
        return L("driver.documents.\(kind.rawValue)")
    }

    private func statusText(for kind: DriverDocument.Kind) -> String {
        if uploadingKinds.contains(kind) { return L("driver.documents.uploading") }
        if vm.isDocumentVerified(kind) { return L("driver.documents.status.approved") }
        if vm.repository.documents.contains(where: { $0.kind == kind }) {
            return L("driver.documents.status.pending")
        }
        return L("driver.documents.status.missing")
    }

    /// One document row: Stroke Checklist state + review status pill +
    /// gallery/camera upload buttons (shared by all three steps).
    private func documentCard(kind: DriverDocument.Kind) -> some View {
        BubuCard {
            HStack(spacing: 10) {
                BubuStrokeCheckRow(
                    title: label(for: kind),
                    done: vm.repository.documents.contains { $0.kind == kind })
                Spacer()
                BubuStatusPill(
                    text: statusText(for: kind),
                    color: vm.isDocumentVerified(kind) ? KHERJAColor.success
                        : uploadingKinds.contains(kind) ? KHERJAColor.royalBlue
                        : KHERJAColor.secondaryGray)
            }
            if kind == .drivingLicence {
                Text(L("driver.documents.licence_front_note"))
                    .font(.footnote).foregroundStyle(.secondary)
            }
            if kind == .insurance {
                Text(L("driver.documents.insurance_note"))
                    .font(.footnote).foregroundStyle(.secondary)
            }
            HStack(spacing: BubuSpacing.inner) {
                Button {
                    selectedKind = kind
                    showPhotoPicker = true
                } label: {
                    Label(L("driver.documents.gallery"), systemImage: "photo")
                }
                .buttonStyle(BubuCompactSecondaryButtonStyle())
                .disabled(!NetworkMonitor.shared.isOnline)
                if UIImagePickerController.isSourceTypeAvailable(.camera) {
                    Button {
                        selectedKind = kind
                        showCamera = true
                    } label: {
                        Label(L("driver.documents.camera"), systemImage: "camera")
                    }
                    .buttonStyle(BubuCompactSecondaryButtonStyle())
                    .disabled(!NetworkMonitor.shared.isOnline)
                }
                if uploadingKinds.contains(kind) {
                    ProgressView().controlSize(.small)
                }
            }
        }
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                // Vehicle art (premium board): the moto courier for a
                // motorcycle registration, the blue car hero for a car.
                if effectiveVehicleType == .motorcycle {
                    Image("bubu_moto_courier").resizable().scaledToFit()
                        .frame(height: 110).accessibilityHidden(true)
                } else {
                    BubuCarHeroCard().frame(height: 110)
                }
                // Approval status banner — PENDING is explicit, never hidden.
                BubuCard {
                    HStack(spacing: BubuSpacing.inner) {
                        Text(L("driver.approval.\(vm.approvalStatus.rawValue)"))
                            .font(BubuType.section)
                        Spacer()
                        BubuStatusPill(text: L("driver.approval.\(vm.approvalStatus.rawValue)"),
                                       color: approvalColor(vm.approvalStatus))
                    }
                    switch vm.approvalStatus {
                    case .pendingDocuments:
                        Text(L("driver.approval.pending_documents_hint"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    case .underReview:
                        Text(L("driver.approval.under_review_hint"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    case .rejected:
                        if let reason = rejectionReason {
                            Text("\(L("driver.approval.rejected_reason")): \(reason)")
                                .font(BubuType.subheadline).foregroundStyle(KHERJAColor.burgundy)
                                .multilineTextAlignment(.center)
                        }
                        Text(L("driver.approval.rejected_hint"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    case .approved:
                        Text(L("driver.approval.approved_hint"))
                            .font(BubuType.subheadline).foregroundStyle(KHERJAColor.success)
                            .multilineTextAlignment(.center)
                    case .suspended:
                        Text(L("driver.approval.suspended_hint"))
                            .font(BubuType.subheadline).foregroundStyle(KHERJAColor.burgundy)
                            .multilineTextAlignment(.center)
                    }
                }

                // Stitch D07/D08/D09: the 5 required documents are grouped
                // into the 3 registration steps (licence → carte grise →
                // insurance); ID + profile photo sit in their own section.
                // D07 licence is ONE photo per kind on the backend
                // (re-upload supersedes) — the front side is the photo to
                // upload; there is no separate back-side slot (see report).
                // D08 plate/make/model were entered at registration
                // (DriverRegisterView) and are shown here read-only; D09
                // has no policy-number/expiry fields on the backend — the
                // certificate itself is verified.
                BubuSectionHeader(text: L("driver.documents.step1"))
                documentCard(kind: .drivingLicence)
                BubuSectionHeader(text: L("driver.documents.step2"))
                if let vehicle = vm.driver?.vehicle {
                    BubuCard {
                        HStack {
                            Text(L("driver.documents.registered_vehicle")).font(BubuType.body)
                            Spacer()
                            Text("\(vehicle.displayName) · \(vehicle.plateNumber)")
                                .font(BubuType.body).bold()
                        }
                    }
                }
                documentCard(kind: .vehicleRegistration)
                BubuSectionHeader(text: L("driver.documents.step3"))
                documentCard(kind: .insurance)
                BubuSectionHeader(text: L("driver.documents.identity"))
                documentCard(kind: .nationalId)
                documentCard(kind: .profilePhoto)
                if vm.approvalStatus == .underReview {
                    NavigationLink(L("driver.verification.title")) { DriverVerificationPendingView() }
                        .buttonStyle(BubuSecondaryButtonStyle())
                }
                if let msg = statusMessage {
                    Text(msg).font(BubuType.subheadline).multilineTextAlignment(.center)
                }
                if !NetworkMonitor.shared.isOnline {
                    Text(L("driver.documents.offline")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
                // Submit for review: enabled only when all 5 are uploaded.
                // The server then moves the profile to under_review; there
                // is no separate submit endpoint — the 5th upload does it.
                if let onFinished {
                    BubuPrimaryButton(label: L("driver.documents.submit_review"),
                                      action: onFinished,
                                      isEnabled: vm.allRequiredDocumentsUploaded)
                    if !vm.allRequiredDocumentsUploaded {
                        Text(L("driver.documents.submit_hint"))
                            .font(.footnote).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }
                }
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.documents.title"))
        .task { await vm.repository.refreshDocuments() }
        .photosPicker(isPresented: $showPhotoPicker, selection: $selectedItem, matching: .images)
        .sheet(isPresented: $showCamera) {
            CameraPicker { data in upload(data: data, kind: selectedKind) }
        }
        .onChange(of: selectedItem) { _, item in
            Task {
                guard let item, let data = try? await item.loadTransferable(type: Data.self) else { return }
                upload(data: data, kind: selectedKind, contentType: item.supportedContentTypes.first)
            }
        }
    }

    private func upload(data: Data, kind: DriverDocument.Kind, contentType: UTType? = nil) {
        uploadingKinds.insert(kind)
        Task {
            let (fileName, mime) = Self.fileNameAndMime(for: contentType, kind: kind)
            let doc = await vm.repository.uploadDocument(kind: kind, data: data,
                                                         fileName: fileName, contentType: mime)
            uploadingKinds.remove(kind)
            if doc != nil {
                statusMessage = L("driver.documents.uploaded")
                await vm.repository.refreshDocuments()
            } else {
                statusMessage = L("driver.documents.failed")
            }
        }
    }
}

extension DriverDocumentsView {
    /// Maps the picked asset's UTType to a real filename + MIME type.
    /// (never a hardcoded .jpg): PhotosPicker exposes the UTType.
    static func fileNameAndMime(for type: UTType?, kind: DriverDocument.Kind) -> (String, String) {
        switch type {
        case .png: return ("\(kind.rawValue).png", "image/png")
        case .heic: return ("\(kind.rawValue).heic", "image/heic")
        case .heif: return ("\(kind.rawValue).heif", "image/heif")
        case .webP: return ("\(kind.rawValue).webp", "image/webp")
        default: return ("\(kind.rawValue).jpg", "image/jpeg")
        }
    }
}

/// Camera capture (UIImagePickerController, sourceType .camera).
/// Only presented when the device has a camera.
struct CameraPicker: UIViewControllerRepresentable {
    var onImage: (Data) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onImage: onImage) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        var onImage: (Data) -> Void
        init(onImage: @escaping (Data) -> Void) { self.onImage = onImage }

        func imagePickerController(_ picker: UIImagePickerController,
                                   didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            picker.dismiss(animated: true)
            if let image = info[.originalImage] as? UIImage,
               let data = image.jpegData(compressionQuality: 0.85) {
                onImage(data)
            }
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            picker.dismiss(animated: true)
        }
    }
}

/// D15 — Verification Pending (Stitch).
///
/// Shown while an admin manually reviews the documents: the real
/// per-document review state (approved / in review / missing, from
/// `GET /drivers/documents` + approval status), a Refresh button that
/// re-reads the server, and a link to driver support. Nothing here is a
/// timer or a guess — the review has no server-side ETA, so none is shown.
struct DriverVerificationPendingView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var isRefreshing = false
    @State private var appeared = false

    private var kinds: [DriverDocument.Kind] {
        [.drivingLicence, .vehicleRegistration, .insurance, .nationalId, .profilePhoto]
    }

    private func label(for kind: DriverDocument.Kind) -> String {
        if kind == .vehicleRegistration, vm.driver?.vehicle?.type == .motorcycle {
            return L("driver.documents.vehicle_registration_moto")
        }
        return L("driver.documents.\(kind.rawValue)")
    }

    private func status(for kind: DriverDocument.Kind) -> (text: String, color: Color) {
        if vm.isDocumentVerified(kind) {
            return (L("driver.documents.status.approved"), KHERJAColor.success)
        }
        if vm.repository.documents.contains(where: { $0.kind == kind }) {
            return (L("driver.documents.status.pending"), KHERJAColor.warning)
        }
        return (L("driver.documents.status.missing"), KHERJAColor.burgundy)
    }

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                OfflineBanner()
                BubuCard {
                    VStack(spacing: BubuSpacing.inner) {
                        Image(systemName: "hourglass")
                            .font(.system(size: 36))
                            .foregroundStyle(KHERJAColor.royalBlue)
                        Text(L("driver.verification.title")).font(BubuType.screenTitle)
                            .multilineTextAlignment(.center)
                        Text(L("driver.verification.body"))
                            .font(BubuType.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        BubuStatusPill(text: L("driver.approval.\(vm.approvalStatus.rawValue)"),
                                       color: approvalColor(vm.approvalStatus))
                        if let reason = vm.driver?.rejectionReason ?? vm.repository.rejectionReason,
                           vm.approvalStatus == .rejected {
                            Text("\(L("driver.approval.rejected_reason")): \(reason)")
                                .font(BubuType.subheadline).foregroundStyle(KHERJAColor.burgundy)
                                .multilineTextAlignment(.center)
                        }
                    }
                    .frame(maxWidth: .infinity)
                }
                .bubuEntrance(index: 0, appeared: appeared)
                BubuSectionHeader(text: L("driver.verification.documents"))
                ForEach(kinds, id: \.self) { kind in
                    BubuCard {
                        HStack {
                            Text(label(for: kind)).font(BubuType.body)
                            Spacer()
                            let s = status(for: kind)
                            BubuStatusPill(text: s.text, color: s.color)
                        }
                    }
                    .bubuEntrance(index: 1, appeared: appeared)
                }
                BubuSecondaryButton(label: L("driver.verification.refresh")) {
                    Task {
                        isRefreshing = true
                        defer { isRefreshing = false }
                        await vm.refresh()
                    }
                }
                .disabled(isRefreshing || !NetworkMonitor.shared.isOnline)
                .bubuEntrance(index: 2, appeared: appeared)
                NavigationLink(L("driver.verification.support")) { SupportView() }
                    .buttonStyle(BubuSecondaryButtonStyle())
                    .bubuEntrance(index: 3, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.verification.title"))
        .task { await vm.repository.refreshDocuments() }
        .onAppear { appeared = true }
    }
}
