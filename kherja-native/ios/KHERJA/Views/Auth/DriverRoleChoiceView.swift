import SwiftUI

/// Driver role choice (design board, row 3): "Become a driver — Choose
/// your role": Driver (Ride & Delivery) or Courier (Deliver Packages).
/// This is a LOCAL choice — the server role stays `driver`; the choice
/// adapts the registration that follows (Courier defaults to motorcycle
/// and parcel-focused documents) and is stored on the AuthViewModel so
/// DriverRegisterView and DriverDocumentsView can adapt.
/// A courier still registers a vehicle and uploads documents, and still
/// needs manual admin approval before going online.
enum DriverRole: String, Codable {
    case rideDriver = "ride_driver"
    case courier
}

struct DriverRoleChoiceView: View {
    var onContinue: (DriverRole) -> Void
    @State private var selected: DriverRole = .rideDriver
    @State private var appeared = false

    var body: some View {
        ScrollView {
            VStack(spacing: BubuSpacing.section) {
                // Phase 3 leftover fixed: the legacy `BUBUHero` art is gone —
                // the approved `bubu_car_hero` (BUBU driving the blue car)
                // in the premium hero treatment, as on onboarding.
                BubuCarHeroCard().frame(height: 150)
                Text(L("driver.role.title")).font(BubuType.screenTitle)
                Text(L("driver.role.subtitle")).font(BubuType.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                roleCard(role: .rideDriver, systemImage: "car.fill",
                         titleKey: "driver.role.ride", descKey: "driver.role.ride_desc")
                    .bubuDominoAppear(index: 0, appeared: appeared)
                roleCard(role: .courier, systemImage: "bicycle",
                         titleKey: "driver.role.courier", descKey: "driver.role.courier_desc")
                    .bubuDominoAppear(index: 1, appeared: appeared)
                BubuPrimaryButton(label: L("driver.role.continue")) { onContinue(selected) }
                    .bubuDominoAppear(index: 2, appeared: appeared)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.role.title"))
        .onAppear { appeared = true }
    }

    private func roleCard(role: DriverRole, systemImage: String,
                          titleKey: String, descKey: String) -> some View {
        Button {
            BubuMotion.animate(BubuMotion.spring) { selected = role }
        } label: {
            HStack(spacing: 14) {
                Image(systemName: systemImage)
                    .font(.largeTitle).foregroundStyle(KHERJAColor.royalBlue)
                    .frame(width: 56, height: 56)
                    .background(KHERJAColor.softBlue, in: RoundedRectangle(cornerRadius: 14))
                VStack(alignment: .leading, spacing: 2) {
                    Text(L(titleKey)).font(BubuType.section)
                    Text(L(descKey)).font(BubuType.subheadline).foregroundStyle(.secondary)
                }
                Spacer()
                Image(systemName: selected == role
                      ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(selected == role
                                     ? KHERJAColor.royalBlue : .secondary)
            }
            .padding(BubuSpacing.screen)
            .background(Color.white, in: RoundedRectangle(cornerRadius: BubuRadius.card))
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card)
                .stroke(selected == role ? KHERJAColor.royalBlue : KHERJAColor.cardBorderGray,
                        lineWidth: selected == role ? 2 : 1))
            .bubuSoftShadow()
        }
        .buttonStyle(.plain)
    }
}
