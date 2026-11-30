import SwiftUI

/// Driver registration (Phase 2, I6 — mirrors Android `DriverFlow.kt:378`):
/// vehicle make / model / year / color / plate (+ type, city, wilaya),
/// then `POST /drivers/register`. Shown after OTP verification when the
/// user signed up as a driver.
struct DriverRegisterView: View {
    @ObservedObject var viewModel: AuthViewModel
    var onSignedIn: (User) -> Void
    @StateObject private var driverVM = DriverViewModel()
    @State private var make = "Dacia"
    @State private var model = "Logan"
    @State private var year = "2021"
    @State private var color = "White"
    @State private var plate = ""
    @State private var type: VehicleType = .car
    @State private var city = "Algiers"
    @State private var errorMessage: String?

    var body: some View {
        // ScrollView: the registration form exceeds iPhone SE height at
        // large Dynamic Type; a plain VStack clipped the submit button.
        ScrollView {
            VStack(spacing: 16) {
            Text(L("driver.register_title")).font(.title2).bold()
            Picker(L("ride.vehicle"), selection: $type) {
                Text(L("vehicle.car")).tag(VehicleType.car)
                Text(L("vehicle.motorcycle")).tag(VehicleType.motorcycle)
            }
            .pickerStyle(.segmented)
            TextField(L("driver.vehicle_make"), text: $make)
                .textFieldStyle(.roundedBorder).accessibilityLabel(L("driver.vehicle_make"))
            TextField(L("driver.vehicle_model"), text: $model)
                .textFieldStyle(.roundedBorder).accessibilityLabel(L("driver.vehicle_model"))
            TextField(L("driver.vehicle_year"), text: $year)
                .keyboardType(.numberPad).textFieldStyle(.roundedBorder)
                .accessibilityLabel(L("driver.vehicle_year"))
            TextField(L("driver.vehicle_color"), text: $color)
                .textFieldStyle(.roundedBorder).accessibilityLabel(L("driver.vehicle_color"))
            TextField(L("driver.vehicle_plate"), text: $plate)
                .textFieldStyle(.roundedBorder).accessibilityLabel(L("driver.vehicle_plate"))
            TextField(L("driver.city"), text: $city)
                .textFieldStyle(.roundedBorder).accessibilityLabel(L("driver.city"))
            if let error = errorMessage {
                Text(error).font(.subheadline).foregroundStyle(KHERJAColor.burgundy)
            }
            if driverVM.registrationDone {
                // Signed in by the caller once registration succeeds; the
                // driver uploads documents from their profile next.
                Text(L("driver.register_done")).font(.subheadline).foregroundStyle(.green)
            } else {
                Button(L("driver.register_submit")) {
                    Task {
                        let vehicle = Vehicle(id: UUID(), type: type, make: make, model: model,
                                              color: color, plateNumber: plate,
                                              year: Int(year) ?? 0)
                        if await driverVM.registerDriver(vehicle: vehicle, city: city, wilaya: nil) {
                            if let user = viewModel.verifiedUser { onSignedIn(user) }
                        } else {
                            errorMessage = L("driver.register_failed")
                        }
                    }
                }
                .kherjaPrimaryButton()
                .disabled(make.isEmpty || model.isEmpty || !NetworkMonitor.shared.isOnline)
            }
            Spacer()
            }
        }
        .padding()
        .navigationTitle(L("driver.register_title"))
    }
}
