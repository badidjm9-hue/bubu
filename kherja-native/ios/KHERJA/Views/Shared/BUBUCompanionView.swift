import SwiftUI

/// BUBU — the app's mascot. Fully light-blue shy fluffy hooded blob
/// (fur #8EC5EE, face/hands #8FAFFF, dot eyes, tiny smile, blush, clasped
/// hands). Small, non-intrusive, dismissible, and never blocks content.
/// Animations stop when reduced motion is on or the user disables them.
///
/// Tapping BUBU opens the BUBU AI chat (`BubuChatView`, presented as a
/// sheet) when the user is signed in — the chat needs Bearer auth. Before
/// sign-in, tapping BUBU shows the short tip instead (the chat would only
/// fail with an expired-session error). The × dismisses the companion.
///
/// Premium restyle (Phase 4, 2026-12-02): the tip bubble is a glass card
/// (`.bubuGlass`, dark-navy text, soft blue-tinted shadow) and the mascot
/// wears a fine white rim + premium shadow. Behaviour and wiring are
/// unchanged — only the surfaces changed.
struct BUBUCompanionView: View {
    @EnvironmentObject private var appState: AppState
    @EnvironmentObject private var settings: SettingsViewModel
    @State private var dismissed = false
    @State private var bobbing = false
    @State private var showTip = false
    @State private var showChat = false

    var body: some View {
        if !dismissed && settings.bubuEnabled {
            VStack(alignment: .trailing, spacing: 4) {
                if showTip {
                    Text(L("bubu.tip"))
                        .font(.caption)
                        .foregroundStyle(KHERJAColor.darkNavy)
                        .padding(10)
                        .frame(maxWidth: 180)
                        .bubuGlass(corner: BubuRadius.card)
                }
                HStack(alignment: .top, spacing: 0) {
                    Button { dismissed = true } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(KHERJAColor.darkNavy)
                            .background(.ultraThinMaterial, in: Circle())
                            .overlay(Circle().stroke(Color.white.opacity(0.6), lineWidth: 1))
                            .bubuSoftShadow(radius: 2)
                    }
                    .offset(x: 6, y: -6)
                    .accessibilityLabel(L("bubu.dismiss"))
                    Button {
                        if appState.isAuthenticated {
                            showChat = true
                        } else {
                            showTip.toggle()
                        }
                    } label: {
                        Image("BUBU").resizable().scaledToFit().frame(width: 64, height: 64)
                            .clipShape(Circle())
                            .overlay(Circle().stroke(Color.white.opacity(0.6), lineWidth: 2))
                            .bubuSoftShadow()
                            .offset(y: settings.animationsAllowed && bobbing ? -4 : 0)
                    }
                    .accessibilityLabel(L("bubu.chat.open"))
                }
            }
            .onAppear {
                guard settings.animationsAllowed else { return }
                withAnimation(.easeInOut(duration: 1.6).repeatForever(autoreverses: true)) {
                    bobbing = true
                }
            }
            // Deep link kherja://bubu (Phase 5): open the chat sheet when
            // the tab view routes the link here.
            .onChange(of: appState.openBubuChat) { _, requested in
                if requested && appState.isAuthenticated {
                    appState.openBubuChat = false
                    showChat = true
                }
            }
            .sheet(isPresented: $showChat) {
                BubuChatView(language: settings.language,
                             rideId: appState.activeRideId, parcelId: appState.activeParcelId)
                    .environmentObject(settings)
            }
        }
    }
}
