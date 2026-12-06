import SwiftUI

// First-run language chooser (AR / FR / EN). Applied immediately app-wide (settings.language drives
// the root `.environment(\.locale)` + layout direction) and persisted via @AppStorage. Also reachable
// from Settings. RTL flips automatically for Arabic. NOT VERIFIED on a device (no Xcode).
struct LanguageChooserView: View {
    /// First-run gate: when true, shows a Continue step; when false (from Settings) each tap applies instantly.
    var firstRun: Bool = true
    var onDone: () -> Void = {}

    @EnvironmentObject private var settings: SettingsViewModel
    @Environment(\.dismiss) private var dismiss
    @AppStorage("bubu.hasChosenLanguage") private var hasChosen = false

    var body: some View {
        VStack(spacing: 24) {
            Spacer().frame(height: 48)
            Image("BubuAppLogo")
                .resizable().scaledToFit()
                .frame(width: 72, height: 72)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .accessibilityHidden(true)
            VStack(spacing: 6) {
                Text(L("language.choose.title")).bubuText(.title)
                Text(L("language.choose.subtitle")).bubuText(.body, color: BubuColor.textSecondary)
            }
            VStack(spacing: 12) {
                ForEach(Language.allCases) { lang in
                    Button {
                        withAnimation(BubuMotionKit.state) { settings.language = lang }
                        Task { await settings.syncToServer() }
                        if !firstRun { finish() }
                    } label: {
                        HStack {
                            Text(lang.displayName).bubuText(.section)
                            Spacer()
                            if settings.language == lang {
                                BubuIcon("success_circle", size: 22, tint: BubuColor.blue)
                            }
                        }
                        .padding(.vertical, 16).padding(.horizontal, 18)
                        .frame(maxWidth: .infinity, minHeight: 56, alignment: .leading)
                        .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous),
                                      strong: settings.language == lang)
                    }
                    .buttonStyle(BubuPressStyle())
                }
            }
            .padding(.horizontal, BubuSpace.screen)
            Spacer()
            if firstRun {
                BubuButton(L("common.continue")) { finish() }
                    .padding(.horizontal, BubuSpace.screen)
                    .padding(.bottom, BubuSpace.screen)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .bubuPageBackground()
    }

    private func finish() {
        hasChosen = true
        onDone()
        if !firstRun { dismiss() }
    }
}
