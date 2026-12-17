import SwiftUI
import UIKit
import PhotosUI

// Shared pieces of the driver "purple stage" pages (vehicle wizard, access set-up, wallet, profile edit).
// iOS twin of android .../ui/screens/driver/stage/StageDriverKit.kt. Body text is 16 pt or more, buttons are 52 pt,
// lime only marks the chosen thing or a compact action, every motion honours Reduce Motion.
// NOT VERIFIED (needs macOS): never compiled against the iOS SDK nor rendered here.

// MARK: - Type

private struct StageTextModifier: ViewModifier {
    let size: CGFloat
    let weight: Int
    let color: Color
    @Environment(\.locale) private var locale

    func body(content: Content) -> some View {
        content
            .font(BubuFont.font(size: size, weight: weight, arabic: BubuFont.isArabic(locale)))
            .foregroundColor(color)
            .lineSpacing(size * 0.28)
            .fixedSize(horizontal: false, vertical: true)
    }
}

extension View {
    /// Body text of the stage pages: 16 pt, medium.
    func stageBody(_ color: Color = BubuColor.ink) -> some View {
        modifier(StageTextModifier(size: 16, weight: 500, color: color))
    }

    /// Label text of the stage pages: 16 pt semibold by default.
    func stageLabel(_ color: Color = BubuColor.ink, size: CGFloat = 16, weight: Int = 600) -> some View {
        modifier(StageTextModifier(size: size, weight: weight, color: color))
    }
}

// MARK: - Page

/// Deep stage on top (back, "n sur 3", help and close, thin progress bar, white title), then a white 32 pt sheet that
/// scrolls, with the footer buttons pinned at the bottom of the sheet.
struct StagePage<Content: View, Footer: View>: View {
    let title: String
    var eyebrow: String?
    var step: (n: Int, of: Int)?
    var onBack: (() -> Void)?
    var onClose: (() -> Void)?
    var onHelp: (() -> Void)?
    var offline: Bool
    private let content: Content
    private let footer: Footer

    init(title: String, eyebrow: String? = nil, step: (n: Int, of: Int)? = nil,
         onBack: (() -> Void)? = nil, onClose: (() -> Void)? = nil, onHelp: (() -> Void)? = nil,
         offline: Bool = false, @ViewBuilder content: () -> Content, @ViewBuilder footer: () -> Footer) {
        self.title = title
        self.eyebrow = eyebrow
        self.step = step
        self.onBack = onBack
        self.onClose = onClose
        self.onHelp = onHelp
        self.offline = offline
        self.content = content()
        self.footer = footer()
    }

    var body: some View {
        ZStack {
            BubuStageBackground(floorLight: false)
            VStack(spacing: 0) {
                topBar
                titleBlock
                sheet
            }
        }
        .toolbar(.hidden, for: .navigationBar)
        .modifier(BubuChromeHider(active: true))
    }

    private var topBar: some View {
        VStack(spacing: 6) {
            HStack(spacing: 8) {
                if let onBack = onBack {
                    BubuCircleButton("arrow_back", style: .stage, mirror: true, accessibilityText: L("dp.back"), action: onBack)
                } else {
                    Color.clear.frame(width: 44, height: 44)
                }
                Spacer(minLength: 0)
                if let step = step {
                    Text(String(format: L("dp.step_of"), step.n, step.of))
                        .stageLabel(BubuColor.lavender)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                if let onHelp = onHelp {
                    BubuCircleButton("help", style: .stage, accessibilityText: L("dp.help"), action: onHelp)
                }
                if let onClose = onClose {
                    BubuCircleButton("close", style: .stage, accessibilityText: L("dp.close"), action: onClose)
                }
                if onHelp == nil && onClose == nil {
                    Color.clear.frame(width: 44, height: 44)
                }
            }
            if let step = step {
                StageProgress(n: step.n, of: step.of).padding(.horizontal, 4)
            }
        }
        .padding(.horizontal, 12)
        .padding(.top, 6)
    }

    private var titleBlock: some View {
        VStack(alignment: .leading, spacing: 6) {
            if let eyebrow = eyebrow {
                BubuEyebrow(eyebrow, color: BubuColor.lilac)
            }
            Text(title)
                .font(BubuFont.font(size: 30, weight: 700, arabic: false))
                .foregroundColor(.white)
                .lineLimit(3)
                .minimumScaleFactor(0.8)
                .accessibilityAddTraits(.isHeader)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 20)
        .padding(.top, 8)
        .padding(.bottom, 18)
    }

    private var sheet: some View {
        let shape = UnevenRoundedRectangle(topLeadingRadius: 32, topTrailingRadius: 32, style: .continuous)
        return VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if offline {
                        StageNotice(text: L("dp.offline_strip"), icon: "wifi_off")
                    }
                    content
                }
                .padding(.horizontal, 20)
                .padding(.top, 22)
                .padding(.bottom, 16)
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .scrollDismissesKeyboard(.interactively)
            if Footer.self != EmptyView.self {
                VStack(spacing: 8) { footer }
                    .padding(.horizontal, 20)
                    .padding(.top, 6)
                    .padding(.bottom, 14)
                    .frame(maxWidth: .infinity)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(shape.fill(Color.white).ignoresSafeArea(edges: .bottom))
    }
}

extension StagePage where Footer == EmptyView {
    init(title: String, eyebrow: String? = nil, step: (n: Int, of: Int)? = nil,
         onBack: (() -> Void)? = nil, onClose: (() -> Void)? = nil, onHelp: (() -> Void)? = nil,
         offline: Bool = false, @ViewBuilder content: () -> Content) {
        self.init(title: title, eyebrow: eyebrow, step: step, onBack: onBack, onClose: onClose, onHelp: onHelp,
                  offline: offline, content: content, footer: { EmptyView() })
    }
}

/// Thin progress bar of the wizard: white 22 % track, lime fill that grows (220 ms). Fills from the reading side.
struct StageProgress: View {
    let n: Int
    let of: Int
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let fraction = max(0, min(1, CGFloat(n) / CGFloat(max(of, 1))))
        GeometryReader { geo in
            ZStack(alignment: .leading) {
                Capsule().fill(Color.white.opacity(0.22))
                Capsule().fill(BubuColor.lime).frame(width: geo.size.width * fraction)
            }
        }
        .frame(height: 4)
        .animation(reduceMotion ? nil : BubuStageMotion.short, value: fraction)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(String(format: L("dp.step_of"), n, of))
    }
}

// MARK: - Buttons and links

/// Compact lime action with 4 pt corners and ink text (Recharger, Parametrer, notice actions). Min 44 pt tall.
struct StageLimeButton: View {
    let title: String
    var enabled: Bool = true
    let action: () -> Void

    var body: some View {
        Button(action: {
            BubuHaptics.tap()
            action()
        }) {
            Text(title)
                .font(BubuFont.font(size: 16, weight: 700, arabic: false))
                .foregroundColor(BubuColor.ink)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
                .padding(.horizontal, 16)
                .frame(minHeight: 44)
                .background(RoundedRectangle(cornerRadius: 4, style: .continuous).fill(BubuColor.lime))
                .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
        .disabled(!enabled)
        .opacity(enabled ? 1 : 0.5)
    }
}

/// Text link row (48 pt tall): "Ignorer", "Plus tard".
struct StageTextLink: View {
    let title: String
    let action: () -> Void

    init(_ title: String, action: @escaping () -> Void) {
        self.title = title
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(BubuFont.font(size: 16, weight: 700, arabic: false))
                .foregroundColor(BubuColor.stageDeep)
                .multilineTextAlignment(.center)
                .frame(maxWidth: .infinity, minHeight: 48)
                .contentShape(Rectangle())
        }
        .buttonStyle(BubuPressStyle())
    }
}

// MARK: - Rows and cards

/// Large selectable row (vehicle choice, method choice, package): the chosen one turns lime with a tick that pops in.
struct StageChoiceRow: View {
    let title: String
    var sub: String? = nil
    var selected: Bool
    var leading: AnyView? = nil
    let action: () -> Void
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 22, style: .continuous)
        Button(action: {
            BubuHaptics.tap()
            action()
        }) {
            HStack(spacing: 14) {
                if let leading = leading {
                    leading.frame(width: 64, height: 44)
                }
                VStack(alignment: .leading, spacing: 2) {
                    Text(title).stageLabel(size: 18, weight: 700).multilineTextAlignment(.leading)
                    if let sub = sub {
                        Text(sub).stageBody(selected ? BubuColor.ink : BubuColor.textSecondary).multilineTextAlignment(.leading)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                ZStack {
                    Circle().fill(selected ? BubuColor.stageDeep : Color.white)
                    Circle().strokeBorder(selected ? BubuColor.stageDeep : BubuColor.lilac, lineWidth: 1.5)
                    if selected {
                        BubuIcon("check", size: 16, tint: BubuColor.lime)
                            .transition(reduceMotion ? .opacity : .scale(scale: 0.01).combined(with: .opacity))
                    }
                }
                .frame(width: 28, height: 28)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: 72, alignment: .leading)
            .background(shape.fill(selected ? BubuColor.lime : BubuColor.tint))
            .overlay(shape.strokeBorder(selected ? BubuColor.lime : BubuColor.lavender, lineWidth: 1))
            .contentShape(shape)
            .animation(reduceMotion ? nil : BubuStageMotion.short, value: selected)
            .bubuSelectionPop(selected)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

/// Tinted field-like row that opens a bottom sheet (brand, colour, certificate, capacity).
struct StageSelectField: View {
    let label: String
    var value: String?
    let placeholder: String
    var error: String? = nil
    var dot: Color? = nil
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        VStack(alignment: .leading, spacing: 6) {
            Text(label).stageLabel(BubuColor.textSecondary, weight: 500).padding(.horizontal, 4)
            Button(action: action) {
                HStack(spacing: 10) {
                    if let dot = dot { StageColourDot(color: dot, size: 22) }
                    Text(value ?? placeholder)
                        .stageBody(value != nil ? BubuColor.ink : BubuColor.textSecondary)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    // Not mirrored: rotated by 90 degrees it points down in both reading directions.
                    BubuIcon("chevron_right", size: 22, tint: BubuColor.textSecondary)
                        .rotationEffect(.degrees(90))
                }
                .padding(.horizontal, 16)
                .frame(minHeight: BubuSize.inputHeight)
                .background(shape.fill(Color.white))
                .overlay(shape.strokeBorder(error != nil ? BubuColor.danger : BubuColor.lavender, lineWidth: error != nil ? 2 : 1))
                .contentShape(shape)
            }
            .buttonStyle(BubuPressStyle())
            .accessibilityLabel(label)
            .accessibilityValue(value ?? placeholder)
            if let error = error {
                Text(error).stageLabel(BubuColor.danger, size: 14, weight: 500).padding(.horizontal, 4)
            }
        }
    }
}

struct StageColourDot: View {
    let color: Color
    var size: CGFloat = 28

    var body: some View {
        Circle().fill(color)
            .overlay(Circle().strokeBorder(BubuColor.hairline, lineWidth: 1))
            .frame(width: size, height: size)
            .accessibilityHidden(true)
    }
}

/// White / tint card with a lavender edge for grouped rows.
struct StageCard<Content: View>: View {
    var tint: Bool = true
    private let content: Content

    init(tint: Bool = true, @ViewBuilder content: () -> Content) {
        self.tint = tint
        self.content = content()
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        VStack(alignment: .leading, spacing: 10) { content }
            .padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(shape.fill(tint ? BubuColor.tint : Color.white))
            .overlay(shape.strokeBorder(BubuColor.lavender, lineWidth: 1))
    }
}

/// Round status tick (green with a white check when done, lilac ring when not).
struct StageTick: View {
    let done: Bool
    var size: CGFloat = 32

    var body: some View {
        ZStack {
            Circle().fill(done ? BubuColor.success : Color.white)
            Circle().strokeBorder(done ? BubuColor.success : BubuColor.lilac, lineWidth: 1.5)
            if done { BubuIcon("check", size: size * 0.56, tint: .white) }
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

/// Inline notice (info / danger) with a 16 pt message and an optional compact lime action.
struct StageNotice: View {
    let text: String
    var danger: Bool = false
    var icon: String? = nil
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 20, style: .continuous)
        let tone = danger ? BubuColor.danger : BubuColor.electric
        HStack(spacing: 12) {
            BubuIcon(icon ?? (danger ? "warning" : "info"), size: 22, tint: tone)
            Text(text).stageBody().frame(maxWidth: .infinity, alignment: .leading)
            if let actionTitle = actionTitle, let action = action {
                StageLimeButton(title: actionTitle, action: action)
            }
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(shape.fill(danger ? BubuColor.dangerSoft : BubuColor.tint))
        .overlay(shape.strokeBorder(danger ? BubuColor.danger.opacity(0.5) : BubuColor.lavender, lineWidth: 1))
        .accessibilityElement(children: .contain)
    }
}

/// Numbered steps (how to top up, how to open Settings).
struct StageNumberedSteps: View {
    let steps: [String]

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ForEach(Array(steps.enumerated()), id: \.offset) { index, text in
                HStack(alignment: .top, spacing: 12) {
                    Text("\(index + 1)")
                        .font(BubuFont.font(size: 14, weight: 700, arabic: false))
                        .foregroundColor(.white)
                        .frame(width: 28, height: 28)
                        .background(Circle().fill(BubuColor.stageDeep))
                        .accessibilityHidden(true)
                    Text(text).stageBody().frame(maxWidth: .infinity, alignment: .leading)
                }
                .accessibilityElement(children: .combine)
                .accessibilityLabel("\(index + 1). \(text)")
            }
        }
    }
}

/// Small lavender pill ("Facultatif", status labels on a white sheet).
struct StagePill: View {
    let text: String
    var background: Color = BubuColor.lavender
    var foreground: Color = BubuColor.stageDeep

    var body: some View {
        Text(text)
            .stageLabel(foreground, size: 14, weight: 700)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(Capsule().fill(background))
    }
}

/// Section heading of a stage sheet.
struct StageHeading: View {
    let text: String

    init(_ text: String) { self.text = text }

    var body: some View {
        Text(text)
            .font(BubuFont.font(size: 20, weight: 700, arabic: false))
            .foregroundColor(BubuColor.ink)
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityAddTraits(.isHeader)
    }
}

/// Inline error under a button.
struct StageInlineError: View {
    let text: String

    var body: some View {
        HStack(alignment: .top, spacing: 8) {
            BubuIcon("error_circle", size: 18, tint: BubuColor.danger)
            Text(text).stageLabel(BubuColor.danger, size: 15, weight: 500)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .accessibilityElement(children: .combine)
    }
}

// MARK: - Bottom sheet

/// Body of a bottom sheet (white, 32 pt corners, detents). Present it with `.sheet(item:)` / `.sheet(isPresented:)`;
/// the system sheet slides up and honours Reduce Motion by itself.
struct StageSheetContent<Content: View>: View {
    let title: String
    let onClose: () -> Void
    private let content: Content

    init(title: String, onClose: @escaping () -> Void, @ViewBuilder content: () -> Content) {
        self.title = title
        self.onClose = onClose
        self.content = content()
    }

    var body: some View {
        VStack(spacing: 0) {
            BubuSheetHandle().padding(.top, 10)
            HStack(spacing: 8) {
                Text(title)
                    .font(BubuFont.font(size: 22, weight: 700, arabic: false))
                    .foregroundColor(BubuColor.ink)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityAddTraits(.isHeader)
                BubuCircleButton("close", style: .lavender, accessibilityText: L("dp.close"), action: onClose)
            }
            .padding(.leading, 20)
            .padding(.trailing, 8)
            .padding(.top, 4)
            ScrollView {
                VStack(alignment: .leading, spacing: 8) { content }
                    .padding(.horizontal, 20)
                    .padding(.top, 6)
                    .padding(.bottom, 24)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .top)
        .background(Color.white.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.hidden)
        .presentationCornerRadius(32)
        .presentationBackground(Color.white)
    }
}

/// One option row of a sheet list: label, optional colour dot, lime background and tick when chosen.
struct StageSheetOption: View {
    let label: String
    var sub: String? = nil
    var dot: Color? = nil
    var selected: Bool
    let action: () -> Void

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 18, style: .continuous)
        Button(action: {
            BubuHaptics.tap()
            action()
        }) {
            HStack(spacing: 14) {
                if let dot = dot { StageColourDot(color: dot) }
                VStack(alignment: .leading, spacing: 0) {
                    Text(label).stageLabel(weight: selected ? 700 : 500).multilineTextAlignment(.leading)
                    if let sub = sub {
                        Text(sub).stageBody(BubuColor.textSecondary).multilineTextAlignment(.leading)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if selected { BubuIcon("check", size: 22, tint: BubuColor.ink) }
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 8)
            .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
            .background(shape.fill(selected ? BubuColor.lime : Color.clear))
            .contentShape(shape)
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

// MARK: - Photos (camera or gallery, compressed to JPEG about 1600 px on the long edge)

enum DriverPhoto {
    /// Full usable resolution, re-encoded as JPEG with the long edge at most `PhotoScale.maxEdge` (1600 px).
    /// The orientation is baked in, so the server (and the preview) never see a rotated picture. Never enlarges.
    static func jpeg(from image: UIImage, quality: CGFloat = 0.82) -> Data? {
        let pixelW = Double(image.size.width * image.scale)
        let pixelH = Double(image.size.height * image.scale)
        let fit = PhotoScale.fit(width: pixelW, height: pixelH)
        guard fit.width > 0, fit.height > 0 else { return nil }
        let target = CGSize(width: fit.width, height: fit.height)
        let format = UIGraphicsImageRendererFormat.default()
        format.scale = 1
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: target, format: format)
        let drawn = renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: target))
        }
        return drawn.jpegData(compressionQuality: quality)
    }
}

/// Camera capture (UIImagePickerController, sourceType .camera). Only presented when the device has a camera.
struct StageCameraPicker: UIViewControllerRepresentable {
    let onImage: (UIImage) -> Void
    let onCancel: () -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onImage: onImage, onCancel: onCancel) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = UIImagePickerController.isSourceTypeAvailable(.camera) ? .camera : .photoLibrary
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let onImage: (UIImage) -> Void
        let onCancel: () -> Void
        init(onImage: @escaping (UIImage) -> Void, onCancel: @escaping () -> Void) {
            self.onImage = onImage
            self.onCancel = onCancel
        }

        func imagePickerController(_ picker: UIImagePickerController,
                                   didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
            if let image = info[.originalImage] as? UIImage { onImage(image) } else { onCancel() }
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { onCancel() }
    }
}

/// Adds the camera and the gallery (PHPicker through PhotosPicker) to a page. Both hand back a `UIImage`.
struct StagePhotoSources: ViewModifier {
    @Binding var showCamera: Bool
    @Binding var showGallery: Bool
    let onImage: (UIImage) -> Void
    @State private var item: PhotosPickerItem?

    func body(content: Content) -> some View {
        content
            .photosPicker(isPresented: $showGallery, selection: $item, matching: .images)
            .fullScreenCover(isPresented: $showCamera) {
                StageCameraPicker(onImage: { image in
                    showCamera = false
                    onImage(image)
                }, onCancel: { showCamera = false })
                .ignoresSafeArea()
            }
            .onChange(of: item) { _, newItem in
                guard let newItem = newItem else { return }
                Task {
                    if let data = try? await newItem.loadTransferable(type: Data.self), let image = UIImage(data: data) {
                        onImage(image)
                    }
                    item = nil
                }
            }
    }
}

extension View {
    func stagePhotoSources(showCamera: Binding<Bool>, showGallery: Binding<Bool>,
                           onImage: @escaping (UIImage) -> Void) -> some View {
        modifier(StagePhotoSources(showCamera: showCamera, showGallery: showGallery, onImage: onImage))
    }
}

/// Camera / gallery buttons of a photo step. The camera button is hidden on a device with no camera.
struct StagePhotoButtons: View {
    var hasPhoto: Bool
    var busy: Bool
    let onCamera: () -> Void
    let onGallery: () -> Void

    private var cameraAvailable: Bool { UIImagePickerController.isSourceTypeAvailable(.camera) }

    var body: some View {
        VStack(spacing: 8) {
            if cameraAvailable {
                BubuButton(L(hasPhoto ? "dp.retake" : "dp.take_photo"), style: hasPhoto ? .glass : .primary,
                           enabled: !busy, leadingIcon: "photo_camera", action: onCamera)
            }
            if hasPhoto {
                StageTextLink(L("dp.pick_gallery"), action: onGallery)
            } else {
                BubuButton(L("dp.pick_gallery"), style: .glass, enabled: !busy, leadingIcon: "upload_file", action: onGallery)
            }
        }
    }
}

/// Preview of a captured photo with a tick (or a spinner while it uploads).
struct StagePhotoPreview: View {
    let image: UIImage?
    var busy: Bool = false
    var addedText: String? = nil

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 24, style: .continuous)
        ZStack {
            shape.fill(BubuColor.successSoft)
            if let image = image {
                Image(uiImage: image).resizable().scaledToFill()
            } else if let addedText = addedText {
                Text(addedText).stageLabel(BubuColor.onSuccessSoft)
            }
            if busy {
                Color.white.opacity(0.6)
                BubuSpinner(size: 32)
            } else {
                VStack {
                    HStack {
                        Spacer()
                        StageTick(done: true, size: 36).padding(10)
                    }
                    Spacer()
                }
            }
        }
        .frame(maxWidth: .infinity)
        .frame(height: 190)
        .clipShape(shape)
        .overlay(shape.strokeBorder(BubuColor.success, lineWidth: 1))
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(L("dp.photo_added"))
    }
}
