import SwiftUI
import UIKit

// Profile settings (DRIVER_PAGES_V3.md section 5). Name and photo are verified by BUBU: once the account is verified they are
// read-only. iOS twin of android .../stage/ProfileEdit.kt.
// Server calls: PATCH /users/me (full name, e-mail), PATCH /drivers/me (city), POST /drivers/documents (profile_photo),
// GET /drivers/me (city, read only). The phone number is masked and read-only.
// NOT VERIFIED (needs macOS): never compiled against the iOS SDK nor rendered here.

private struct StageReadOnlyField: View {
    let label: String
    let value: String
    var ltr: Bool = false

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        VStack(alignment: .leading, spacing: 6) {
            Text(label).stageLabel(BubuColor.textSecondary, weight: 500).padding(.horizontal, 4)
            HStack(spacing: 10) {
                Text(ltr ? "\u{2066}" + value + "\u{2069}" : value)
                    .stageBody()
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .leading)
                BubuIcon("lock", size: 18, tint: BubuColor.textSecondary)
            }
            .padding(.horizontal, 16)
            .frame(minHeight: BubuSize.inputHeight)
            .background(shape.fill(BubuColor.lavender.opacity(0.55)))
        }
        .accessibilityElement(children: .combine)
    }
}

struct DriverProfileEditView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var driverVM: DriverViewModel
    @ObservedObject private var monitor = NetworkMonitor.shared
    @Environment(\.dismiss) private var dismiss
    @State private var first = ""
    @State private var last = ""
    @State private var email = ""
    @State private var city = ""
    @State private var originalCity = ""
    @State private var saving = false
    @State private var saved = false
    @State private var failed = false
    @State private var photoBusy = false
    @State private var showCamera = false
    @State private var showGallery = false
    @State private var showSupport = false
    @State private var loadedOnce = false

    private var user: User? { appState.currentUser ?? driverVM.driver?.user }
    private var verified: Bool { driverVM.approvalStatus == .approved }
    private var fullName: String { ProfileLogic.join(first: first, last: last) }

    var body: some View {
        StagePage(title: L("dp.pe_title"), eyebrow: L("dp.pe_eyebrow"), onBack: { dismiss() },
                  offline: !monitor.isOnline, content: {
            photoBlock
            if verified {
                StageReadOnlyField(label: L("dp.pe_first"), value: first)
                StageReadOnlyField(label: L("dp.pe_last"), value: last)
                StageNotice(text: L("dp.pe_locked"), icon: "lock", actionTitle: L("dp.contact_support"),
                            action: { showSupport = true })
            } else {
                BubuTextField(L("dp.pe_first"), text: Binding(get: { first }, set: { first = $0; saved = false }),
                              label: L("dp.pe_first"),
                              error: first.trimmingCharacters(in: .whitespaces).isEmpty ? L("dp.required") : nil)
                BubuTextField(L("dp.pe_last"), text: Binding(get: { last }, set: { last = $0; saved = false }),
                              label: L("dp.pe_last"))
            }
            BubuTextField(L("dp.pe_email"), text: Binding(get: { email }, set: { email = $0; saved = false }),
                          label: L("dp.pe_email"),
                          error: ProfileLogic.emailOk(email) ? nil : L("dp.pe_email_bad"),
                          keyboard: .emailAddress, contentType: .emailAddress, noAutocapitalization: true)
            BubuTextField(L("dp.pe_city"), text: Binding(get: { city }, set: { city = $0; saved = false }),
                          label: L("dp.pe_city"))
            StageReadOnlyField(label: L("dp.pe_phone"), value: ProfileLogic.mask(user?.phone ?? ""), ltr: true)
        }, footer: {
            if failed { StageInlineError(text: L("dp.err_generic")) }
            if saved {
                Text(L("dp.pe_saved")).stageLabel(BubuColor.success, weight: 700).accessibilityAddTraits(.updatesFrequently)
            }
            BubuButton(L("dp.save"), enabled: ProfileLogic.canSave(first: first, email: email) && monitor.isOnline, loading: saving) {
                Task { await save() }
            }
        })
        .stagePhotoSources(showCamera: $showCamera, showGallery: $showGallery) { image in
            Task { await uploadPhoto(image) }
        }
        .sheet(isPresented: $showSupport) { NavigationStack { SupportView() } }
        .task { await load() }
    }

    // MARK: Photo

    private var photoBlock: some View {
        HStack {
            Spacer(minLength: 0)
            ZStack(alignment: .bottomTrailing) {
                BubuAvatar(name: fullName.isEmpty ? "B" : fullName, size: 96)
                    .overlay(Circle().strokeBorder(BubuColor.lilac, lineWidth: 3))
                if !verified {
                    Button(action: {
                        if UIImagePickerController.isSourceTypeAvailable(.camera) { showCamera = true } else { showGallery = true }
                    }) {
                        ZStack {
                            Circle().fill(BubuColor.successSoft)
                            if photoBusy {
                                BubuSpinner(color: BubuColor.ink, size: 16)
                            } else {
                                BubuIcon("photo_camera", size: 18, tint: BubuColor.ink)
                            }
                        }
                        .frame(width: 44, height: 44)
                        .contentShape(Circle())
                    }
                    .buttonStyle(BubuPressStyle())
                    .disabled(photoBusy)
                    .accessibilityLabel(L("dp.take_photo"))
                    .offset(x: 8, y: 8)
                }
            }
            Spacer(minLength: 0)
        }
        .padding(.bottom, 6)
    }

    private func uploadPhoto(_ image: UIImage) async {
        photoBusy = true
        failed = false
        let data = await Task.detached(priority: .userInitiated) { DriverPhoto.jpeg(from: image) }.value
        if let data = data {
            let doc = await driverVM.repository.uploadDocument(kind: .profilePhoto, data: data,
                                                               fileName: "profile_photo.jpg", contentType: "image/jpeg")
            if doc == nil { failed = true }
        } else {
            failed = true
        }
        photoBusy = false
    }

    // MARK: Load and save

    private func load() async {
        guard !loadedOnce else { return }
        loadedOnce = true
        let name = ProfileLogic.split(user?.fullName ?? "")
        first = name.first
        last = name.last
        email = user?.email ?? ""
        // `try?` flattens the optional String: nil = failed or no city on file.
        if let c = try? await APIClient.shared.driverCity() {
            city = c
            originalCity = c
        }
    }

    private func save() async {
        saving = true
        failed = false
        saved = false
        let mail = email.trimmingCharacters(in: .whitespaces)
        let newName = ProfileLogic.nameToSend(verified: verified, first: first, last: last, current: user?.fullName ?? "")
        let newMail: String? = mail.isEmpty ? nil : mail
        let trimmedCity = city.trimmingCharacters(in: .whitespaces)
        do {
            if newName != nil || newMail != nil {
                let updated = try await APIClient.shared.patchMyProfile(fullName: newName, email: newMail)
                appState.currentUser = updated
            }
            if !trimmedCity.isEmpty && trimmedCity != originalCity {
                try await APIClient.shared.patchDriverCity(trimmedCity)
                originalCity = trimmedCity
            }
            await driverVM.refresh()
            saved = true
        } catch {
            failed = true
        }
        saving = false
    }
}
