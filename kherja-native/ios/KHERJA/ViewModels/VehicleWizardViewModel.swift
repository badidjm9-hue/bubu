import Foundation
import UIKit
import UserNotifications

/// Local state + wiring of the vehicle registration wizard (DRIVER_PAGES_V3.md section 1).
/// Sent to the server: vehicle type, brand, model, colour, year, plate (POST /drivers/register) and the registration
/// certificate photo (POST /drivers/documents, type vehicle_registration). The other required documents go through the
/// existing documents screen. Local only (the backend has no field): engine capacity, certificate type, the vehicle photo
/// and the criminal record extract.
@MainActor
final class VehicleWizardViewModel: ObservableObject {
    @Published var state = WizardState()
    @Published var vehicleImage: UIImage?
    @Published var certImage: UIImage?
    @Published var criminalImage: UIImage?
    @Published var certBusy = false
    @Published var certFailed = false
    @Published var photoBusy = false
    @Published var registerError: String?
    @Published var sending = false
    @Published var notificationsOn = false
    @Published var approval: DriverApprovalStatus = .pendingDocuments
    @Published var rejectionReason: String?
    @Published var docs: [DriverDocument] = []
    @Published var brandQuery = ""

    let currentYear = Calendar(identifier: .gregorian).component(.year, from: Date())

    var moto: Bool { state.moto == true }
    var vehicleType: VehicleType { moto ? .motorcycle : .car }
    var infoOk: Bool { state.infoValid(currentYear: currentYear) }

    // MARK: Documents and status

    /// Server documents by raw type (status, rejection reason) for the review rows.
    var docMap: [String: (status: String, reason: String?)] {
        var out: [String: (status: String, reason: String?)] = [:]
        for d in docs { out[d.kind.rawValue] = (status: d.status.rawValue, reason: d.rejectionReason) }
        return out
    }

    var reviewRows: [ReviewRow] {
        WizardReview.rows(infoOk: infoOk || state.registered, vehiclePhoto: state.vehiclePhoto,
                          criminalPhoto: state.criminalPhoto, docs: docMap, moto: moto)
    }

    var optionalDocsMissing: Bool { !docs.contains { $0.kind == .profilePhoto } }

    func reload(_ repository: DriverRepository) async {
        await repository.refreshDocuments()
        docs = repository.documents
        approval = repository.approvalStatus
        rejectionReason = repository.rejectionReason
        let settings = await UNUserNotificationCenter.current().notificationSettings()
        notificationsOn = AccessLogic.notificationsOn(authorizationRaw: Int(settings.authorizationStatus.rawValue))
    }

    // MARK: Pages

    func chooseMoto(_ m: Bool) { state.setMoto(m) }
    func next() { state.next() }

    /// Leaves one page back; false when the wizard must be left instead.
    func back() -> Bool { state.back() }

    // MARK: Register (page 4)

    /// "Continue" on the vehicle information page: validate, then POST /drivers/register. A 409 (already registered)
    /// counts as done, like on Android. Returns the vehicle type once the server has the vehicle.
    func register() async -> VehicleType? {
        state.showErrors = true
        guard infoOk, !state.registering else { return nil }
        registerError = nil
        state.registering = true
        defer { state.registering = false }
        let colourName = VehicleWizardData.colour(id: state.colourId).map { L($0.nameKey) } ?? ""
        let vehicle = Vehicle(id: UUID(), type: vehicleType, make: state.brand.trimmingCharacters(in: .whitespaces),
                              model: state.model.trimmingCharacters(in: .whitespaces), color: colourName,
                              plateNumber: state.plate.trimmingCharacters(in: .whitespaces), year: Int(state.year) ?? 0)
        guard NetworkMonitor.shared.isOnline else {
            registerError = L("dp.err_offline")
            return nil
        }
        do {
            _ = try await APIClient.shared.registerDriver(vehicle: vehicle, city: nil, wilaya: nil)
        } catch {
            if let api = error as? APIError, case .api(_, let message, let status, _) = api {
                if status == 409 {
                    // Already registered: carry on.
                } else {
                    registerError = status == 400 && !message.isEmpty ? message : L("dp.register_failed")
                    return nil
                }
            } else if let api = error as? APIError, case .offline = api {
                registerError = L("dp.err_offline")
                return nil
            } else if error is URLError {
                registerError = L("dp.err_network")
                return nil
            } else {
                registerError = L("dp.register_failed")
                return nil
            }
        }
        state.registered = true
        state.go(.vehiclePhoto)
        return vehicleType
    }

    // MARK: Photos

    /// A captured / picked picture for the page it was taken on. Only the certificate goes to the server.
    func handle(image: UIImage, page: WizardPage, repository: DriverRepository) async {
        photoBusy = true
        let data = await Task.detached(priority: .userInitiated) { DriverPhoto.jpeg(from: image) }.value
        photoBusy = false
        guard let data = data else {
            if page == .certPhoto { certFailed = true }
            return
        }
        let preview = UIImage(data: data)
        switch page {
        case .vehiclePhoto:
            vehicleImage = preview
            state.vehiclePhoto = true
        case .criminal:
            criminalImage = preview
            state.criminalPhoto = true
            state.criminalSkipped = false
        case .certPhoto:
            certImage = preview
            certBusy = true
            certFailed = false
            let doc = await repository.uploadDocument(kind: .vehicleRegistration, data: data,
                                                      fileName: "vehicle_registration.jpg", contentType: "image/jpeg")
            certBusy = false
            certFailed = doc == nil
            await reload(repository)
        default:
            break
        }
    }

    func skipCriminal() {
        state.criminalSkipped = true
        state.next()
    }

    // MARK: Send

    /// "Send": the server moves the profile to review by itself once the documents are in; this re-reads the status.
    func send(_ repository: DriverRepository) async {
        sending = true
        await reload(repository)
        sending = false
        state.go(.status)
    }

    func photoState(_ page: WizardPage) -> StagePhotoState {
        switch page {
        case .vehiclePhoto: return state.vehiclePhoto ? .done : .empty
        case .criminal: return state.criminalPhoto ? .done : .empty
        default:
            if certBusy { return .uploading }
            if certFailed { return .failed }
            return docs.contains { $0.kind == .vehicleRegistration } ? .done : .empty
        }
    }
}

enum StagePhotoState { case empty, uploading, done, failed }
