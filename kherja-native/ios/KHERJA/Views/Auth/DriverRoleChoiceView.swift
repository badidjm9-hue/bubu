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

    var body: some View {
        BubuScreen(title: L("driver.role.title"), subtitle: L("driver.role.subtitle"), showsBack: false) {
            BubuIllustration("photo_driver_banner_car", fill: true)
                .frame(height: 140)
                .clipShape(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous))
            BubuOptionCard(icon: "directions_car", title: L("driver.role.ride"), subtitle: L("driver.role.ride_desc"),
                           selected: selected == .rideDriver) { BubuMotion.animate(BubuMotion.spring) { selected = .rideDriver } }
            // Courier (parcel) drivers are not part of the first release (LaunchConfig.delivery).
            if LaunchConfig.delivery {
                BubuOptionCard(icon: "two_wheeler", title: L("driver.role.courier"), subtitle: L("driver.role.courier_desc"),
                               selected: selected == .courier) { BubuMotion.animate(BubuMotion.spring) { selected = .courier } }
            }
        }
        .bubuFooter {
            BubuButton(L("driver.role.continue"), trailingIcon: "arrow_forward") { onContinue(selected) }
        }
    }
}
