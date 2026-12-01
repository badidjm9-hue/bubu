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
            VStack(spacing: 20) {
                Image("BUBUHero").resizable().scaledToFit().frame(height: 120)
                    .accessibilityLabel("BUBU")
                Text(L("driver.role.title")).font(.title2).bold()
                Text(L("driver.role.subtitle")).font(.subheadline)
                    .foregroundStyle(.secondary).multilineTextAlignment(.center)
                roleCard(role: .rideDriver, systemImage: "car.fill",
                         titleKey: "driver.role.ride", descKey: "driver.role.ride_desc")
                    .bubuDominoAppear(index: 0, appeared: appeared)
                roleCard(role: .courier, systemImage: "bicycle",
                         titleKey: "driver.role.courier", descKey: "driver.role.courier_desc")
                    .bubuDominoAppear(index: 1, appeared: appeared)
                Button(L("driver.role.continue")) { onContinue(selected) }
                    .kherjaPrimaryButton()
                    .bubuDominoAppear(index: 2, appeared: appeared)
                Spacer()
            }
            .padding()
        }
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
                VStack(alignment: .leading, spacing: 2) {
                    Text(L(titleKey)).font(.headline)
                    Text(L(descKey)).font(.subheadline).foregroundStyle(.secondary)
                }
                Spacer()
                Image(systemName: selected == role
                      ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(selected == role
                                     ? KHERJAColor.royalBlue : .secondary)
            }
            .padding()
            .background(selected == role ? KHERJAColor.royalBlue.opacity(0.08)
                                         : KHERJAColor.lightGray,
                        in: RoundedRectangle(cornerRadius: 12))
            .overlay(RoundedRectangle(cornerRadius: 12)
                .stroke(selected == role ? KHERJAColor.royalBlue : .clear, lineWidth: 2))
        }
        .buttonStyle(.plain)
    }
}
