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

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                OfflineBanner()
                // Approval status banner — PENDING is explicit, never hidden.
                VStack(spacing: 6) {
                    Text(L("driver.approval.\(vm.approvalStatus.rawValue)"))
                        .font(.headline)
                        .foregroundStyle(vm.approvalStatus == .approved ? .green : .orange)
                    switch vm.approvalStatus {
                    case .pendingDocuments:
                        Text(L("driver.approval.pending_documents_hint"))
                            .font(.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    case .underReview:
                        Text(L("driver.approval.under_review_hint"))
                            .font(.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    case .rejected:
                        if let reason = rejectionReason {
                            Text("\(L("driver.approval.rejected_reason")): \(reason)")
                                .font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                                .multilineTextAlignment(.center)
                        }
                        Text(L("driver.approval.rejected_hint"))
                            .font(.subheadline).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    case .approved:
                        Text(L("driver.approval.approved_hint"))
                            .font(.subheadline).foregroundStyle(.green)
                            .multilineTextAlignment(.center)
                    case .suspended:
                        Text(L("driver.approval.suspended_hint"))
                            .font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
                            .multilineTextAlignment(.center)
                    }
                }
                .padding().background(KHERJAColor.lightGray, in: RoundedRectangle(cornerRadius: 12))

                Text(L("driver.documents.required"))
                    .font(.headline).frame(maxWidth: .infinity, alignment: .leading)
                // Required-documents checklist (Stroke Checklist port):
                // each row draws its check when the document is uploaded,
                // and shows its review state + per-document upload buttons.
                ForEach(requiredKinds, id: \.self) { kind in
                    VStack(alignment: .leading, spacing: 8) {
                        HStack(spacing: 10) {
                            BubuStrokeCheckRow(
                                title: label(for: kind),
                                done: vm.repository.documents.contains { $0.kind == kind })
                            Spacer()
                            Text(statusText(for: kind))
                                .font(.caption)
                                .foregroundStyle(vm.isDocumentVerified(kind) ? .green
                                    : uploadingKinds.contains(kind) ? KHERJAColor.royalBlue : .secondary)
                        }
                        HStack(spacing: 8) {
                            Button {
                                selectedKind = kind
                                showPhotoPicker = true
                            } label: {
                                Label(L("driver.documents.gallery"), systemImage: "photo")
                            }
                            .buttonStyle(.bordered).controlSize(.small).kherjaMinTouchTarget()
                            .disabled(!NetworkMonitor.shared.isOnline)
                            if UIImagePickerController.isSourceTypeAvailable(.camera) {
                                Button {
                                    selectedKind = kind
                                    showCamera = true
                                } label: {
                                    Label(L("driver.documents.camera"), systemImage: "camera")
                                }
                                .buttonStyle(.bordered).controlSize(.small).kherjaMinTouchTarget()
                                .disabled(!NetworkMonitor.shared.isOnline)
                            }
                            if uploadingKinds.contains(kind) {
                                ProgressView().controlSize(.small)
                            }
                        }
                    }
                    .padding().background(.white, in: RoundedRectangle(cornerRadius: 12))
                    .shadow(radius: 1)
                }
                if let msg = statusMessage {
                    Text(msg).font(.subheadline).multilineTextAlignment(.center)
                }
                if !NetworkMonitor.shared.isOnline {
                    Text(L("driver.documents.offline")).font(.footnote)
                        .foregroundStyle(.secondary).multilineTextAlignment(.center)
                }
                // Submit for review: enabled only when all 5 are uploaded.
                // The server then moves the profile to under_review; there
                // is no separate submit endpoint — the 5th upload does it.
                if let onFinished {
                    Button(L("driver.documents.submit_review")) {
                        onFinished()
                    }
                    .kherjaPrimaryButton()
                    .disabled(!vm.allRequiredDocumentsUploaded)
                    if !vm.allRequiredDocumentsUploaded {
                        Text(L("driver.documents.submit_hint"))
                            .font(.footnote).foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                    }
                }
                Spacer()
            }
            .padding()
        }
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
