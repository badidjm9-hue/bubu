import SwiftUI
import PhotosUI
import UniformTypeIdentifiers

/// DriverDocuments: upload the 5 required documents (driving licence,
/// vehicle registration, insurance, national ID, profile photo) and see
/// each one's review status + the overall approval status.
/// Uploads need connectivity; offline the user is told to retry when online.
/// Approval status is set by an admin — this screen only shows it.
struct DriverDocumentsView: View {
    @EnvironmentObject private var vm: DriverViewModel
    @State private var selectedItem: PhotosPickerItem?
    @State private var selectedKind: DriverDocument.Kind = .drivingLicence
    @State private var statusMessage: String?

    var body: some View {
        VStack(spacing: 16) {
            OfflineBanner()
            Text(L("driver.approval.\(vm.approvalStatus.rawValue)"))
                .font(.headline)
                .foregroundStyle(vm.approvalStatus == .approved ? .green : .orange)
            if !vm.missingDocuments.isEmpty {
                Text("\(L("driver.documents.missing")): \(vm.missingDocuments.map { L("driver.documents.\($0.rawValue)") }.joined(separator: ", "))")
                    .font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            Picker(L("driver.documents.kind"), selection: $selectedKind) {
                ForEach(DriverDocument.Kind.allCases, id: \.self) { kind in
                    Text(L("driver.documents.\(kind.rawValue)")).tag(kind)
                }
            }
            .pickerStyle(.menu)
            PhotosPicker(selection: $selectedItem, matching: .images) {
                Label(L("driver.documents.upload"), systemImage: "photo.badge.plus")
            }
            .buttonStyle(.borderedProminent).tint(KHERJAColor.royalBlue)
            .disabled(!NetworkMonitor.shared.isOnline)
            if let msg = statusMessage { Text(msg).font(.subheadline).multilineTextAlignment(.center) }
            if !NetworkMonitor.shared.isOnline {
                Text(L("driver.documents.offline")).font(.footnote)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            List(vm.repository.documents) { doc in
                HStack {
                    Text(L("driver.documents.\(doc.kind.rawValue)")).font(.headline)
                    Spacer()
                    Text(L("driver.documents.status.\(doc.status.rawValue)"))
                        .font(.subheadline)
                        .foregroundStyle(doc.status == .approved ? .green : .orange)
                }
            }
            .listStyle(.plain)
            Spacer()
        }
        .padding()
        .navigationTitle(L("driver.documents.title"))
        .task { await vm.repository.refreshDocuments() }
        .onChange(of: selectedItem) { _, item in
            Task {
                guard let item, let data = try? await item.loadTransferable(type: Data.self) else { return }
                // Filename + Content-Type from the picked asset's type
                // (never a hardcoded .jpg): PhotosPicker exposes the UTType.
                let contentType = item.supportedContentTypes.first
                let (fileName, mime) = Self.fileNameAndMime(for: contentType, kind: selectedKind)
                if let doc = await vm.repository.uploadDocument(kind: selectedKind, data: data,
                                                                fileName: fileName, contentType: mime) {
                    statusMessage = L("driver.documents.uploaded")
                    _ = doc
                } else {
                    statusMessage = L("driver.documents.failed")
                }
            }
        }
    }
}

extension DriverDocumentsView {
    /// Maps the picked asset's UTType to a real filename + MIME type.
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
