import SwiftUI

/// Shown when the signed-in account belongs to the OTHER app (driver in BUBU, rider in BUBU Driver).
/// Never shows the other role's screens; offers sign-out. No App Store link is invented (none is published yet).
/// NOT VERIFIED (needs macOS).
struct WrongAppView: View {
    @EnvironmentObject private var appState: AppState

    var body: some View {
        BubuScreen(title: L("wrong_app.title"), showsBack: false) {
            VStack(spacing: 16) {
                ZStack {
                    Circle().fill(BubuColor.lightBlue).frame(width: 96, height: 96)
                    BubuIcon(AppFlavor.current == .driver ? "person" : "directions_car", size: 44, tint: BubuColor.blue)
                }
                .bubuPopIn()
                Text(L(AppFlavor.current == .driver ? "wrong_app.is_rider" : "wrong_app.is_driver"))
                    .bubuText(.heading).multilineTextAlignment(.center)
                Text(String(format: L("wrong_app.body"), L(AppFlavor.current.otherAppNameKey)))
                    .bubuText(.body, color: BubuColor.textSecondary).multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.top, 32)
            GlassCard {
                HStack(spacing: 12) {
                    BubuIcon("info", size: 20, tint: BubuColor.blue)
                    Text(L("wrong_app.same_account")).bubuText(.bodySm, color: BubuColor.textSecondary)
                }
            }
            .bubuEnter(1)
        }
        .bubuFooter {
            BubuButton(L("settings.sign_out"), style: .primary, leadingIcon: "logout") { appState.signOut() }
        }
    }
}
