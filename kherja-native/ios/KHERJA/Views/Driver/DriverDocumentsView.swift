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

    private func icon(for kind: DriverDocument.Kind) -> String {
        switch kind {
        case .nationalId: return "badge"
        case .drivingLicence: return "description"
        case .vehicleRegistration: return effectiveVehicleType == .motorcycle ? "two_wheeler" : "directions_car"
        case .insurance: return "verified_user"
        case .profilePhoto: return "person"
        }
    }

    private func docState(_ kind: DriverDocument.Kind) -> BubuDocState {
        if uploadingKinds.contains(kind) { return .uploading }
        guard let doc = vm.repository.documents.first(where: { $0.kind == kind }) else { return .missing }
        switch doc.status {
        case .approved: return .approved
        case .rejected: return .rejected
        case .pending: return .pending
        }
    }

    private var approvalBanner: some View {
        Group {
            switch vm.approvalStatus {
            case .pendingDocuments:
                BubuNoticeBanner(text: L("driver.approval.pending_documents_hint"), status: .warning, icon: "documents")
            case .underReview:
                BubuNoticeBanner(text: L("driver.approval.under_review_hint"), status: .info, icon: "pending_actions")
            case .rejected:
                BubuNoticeBanner(text: [L("driver.approval.rejected_hint"),
                                        rejectionReason.map { "\(L("driver.approval.rejected_reason")): \($0)" }]
                                    .compactMap { $0 }.joined(separator: "\n"),
                                 status: .danger, icon: "error")
            case .approved:
                BubuNoticeBanner(text: L("driver.approval.approved_hint"), status: .success, icon: "verified")
            case .suspended:
                BubuNoticeBanner(text: L("driver.approval.suspended_hint"), status: .danger, icon: "warning")
            }
        }
    }

    /// Violet board "Documents": white card — folder title + lime "n / total" badge, violet progress bar.
    private var progressCard: some View {
        let approved = requiredKinds.filter { docState($0) == .approved }.count
        let total = requiredKinds.count
        return BubuWhiteCard {
            HStack {
                Text(L("driver.documents.title")).bubuText(.label)
                Spacer()
                BubuLimeBadge("\(approved) / \(total) \(L("driver.documents.status.approved").lowercased())")
            }
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(BubuColor.outlineVariant)
                    Capsule()
                        .fill(LinearGradient(colors: [BubuColor.navyMid, BubuColor.navy], startPoint: .leading, endPoint: .trailing))
                        .frame(width: geo.size.width * CGFloat(approved) / CGFloat(max(total, 1)))
                }
            }
            .frame(height: 8)
            .environment(\.layoutDirection, .leftToRight)
            .padding(.top, 2)
        }
        .accessibilityElement(children: .combine)
    }

    var body: some View {
        BubuScreen(title: L("driver.documents.title"), subtitle: L("driver.documents.required")) {
            OfflineBanner()
            approvalBanner
            progressCard.bubuEnter(0)
            ForEach(Array(requiredKinds.enumerated()), id: \.element) { index, kind in
                BubuDocumentRow(icon: icon(for: kind), title: label(for: kind), state: docState(kind),
                                note: vm.repository.documents.first(where: { $0.kind == kind })?.rejectionReason,
                                actionTitle: L("driver.documents.gallery"),
                                onAction: NetworkMonitor.shared.isOnline ? {
                                    selectedKind = kind
                                    showPhotoPicker = true
                                } : nil,
                                onCamera: (UIImagePickerController.isSourceTypeAvailable(.camera) && NetworkMonitor.shared.isOnline) ? {
                                    selectedKind = kind
                                    showCamera = true
                                } : nil)
                    .bubuEnter(1 + index)
            }
            if let msg = statusMessage {
                Text(msg).bubuText(.bodySm, color: BubuColor.textSecondary).multilineTextAlignment(.center)
            }
            if !NetworkMonitor.shared.isOnline {
                Text(L("driver.documents.offline")).bubuText(.bodySm, color: BubuColor.textSecondary)
            }
            // Submit for review (auth flow): enabled only when all 5 are uploaded; the 5th upload moves the profile
            // to under_review server-side, there is no separate submit endpoint.
            if let onFinished {
                BubuButton(L("driver.documents.submit_review"), enabled: vm.allRequiredDocumentsUploaded,
                           trailingIcon: "arrow_forward") { onFinished() }
                if !vm.allRequiredDocumentsUploaded {
                    Text(L("driver.documents.submit_hint")).bubuText(.bodySm, color: BubuColor.textSecondary)
                }
            }
        }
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
