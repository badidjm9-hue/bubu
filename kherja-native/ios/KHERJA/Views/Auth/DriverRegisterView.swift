import SwiftUI

/// Driver registration (Phase 2, I6 — mirrors Android `DriverFlow.kt:378`).
/// Order (user requirement): vehicle type FIRST (Car / Moto), then the
/// vehicle details, then `POST /drivers/register`. The document upload
/// that follows adapts to the chosen type (car: vehicle registration;
/// moto: moto registration/card). A courier defaults to motorcycle.
/// After registration the auth flow moves to DriverDocumentsView — the
/// driver is PENDING until an admin manually approves.
struct DriverRegisterView: View {
    @ObservedObject var viewModel: AuthViewModel
    var onRegistered: (VehicleType) -> Void
    @StateObject private var driverVM = DriverViewModel()
    @State private var make = "Toyota"
    @State private var model = "Corolla"
    @State private var year = "2021"
    @State private var color = "White"
    @State private var plate = ""
    @State private var type: VehicleType
    @State private var city = "Algiers"
    @State private var errorMessage: String?
    @State private var isSubmitting = false

    init(viewModel: AuthViewModel, onRegistered: @escaping (VehicleType) -> Void) {
        self.viewModel = viewModel
        self.onRegistered = onRegistered
        // Vehicle type FIRST: courier → motorcycle, ride driver → car.
        _type = State(initialValue: viewModel.selectedDriverRole == .courier ? .motorcycle : .car)
    }

    var body: some View {
        // ScrollView: the registration form exceeds iPhone SE height at
        // large Dynamic Type; a plain VStack clipped the submit button.
        ScrollView {
            VStack(spacing: BubuSpacing.cardGap) {
                Text(L("driver.register_title")).font(BubuType.screenTitle)
                // Vehicle art (premium board): the moto courier for a
                // motorcycle, the blue car hero for a car.
                if type == .motorcycle {
                    Image("bubu_moto_courier").resizable().scaledToFit()
                        .frame(height: 120).accessibilityHidden(true)
                } else {
                    BubuCarHeroCard().frame(height: 120)
                }
                // STEP 1 — vehicle type first, before any other field.
                VStack(alignment: .leading, spacing: BubuSpacing.inner) {
                    Text(L("driver.register.vehicle_type")).font(BubuType.section)
                    Picker(L("ride.vehicle"), selection: $type) {
                        Text(L("vehicle.car")).tag(VehicleType.car)
                        Text(L("vehicle.motorcycle")).tag(VehicleType.motorcycle)
                    }
                    .pickerStyle(.segmented)
                    if type == .motorcycle {
                        Text(L("driver.register.moto_hint")).font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                    if viewModel.selectedDriverRole == .courier {
                        Text(L("driver.register.courier_hint")).font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
                .padding(BubuSpacing.screen)
                .bubuFormCard()
                BubuCard {
                    TextField(L("driver.vehicle_make"), text: $make)
                        .textFieldStyle(BubuTextFieldStyle()).accessibilityLabel(L("driver.vehicle_make"))
                    TextField(L("driver.vehicle_model"), text: $model)
                        .textFieldStyle(BubuTextFieldStyle()).accessibilityLabel(L("driver.vehicle_model"))
                    TextField(L("driver.vehicle_year"), text: $year)
                        .keyboardType(.numberPad).textFieldStyle(BubuTextFieldStyle())
                        .accessibilityLabel(L("driver.vehicle_year"))
                    TextField(L("driver.vehicle_color"), text: $color)
                        .textFieldStyle(BubuTextFieldStyle()).accessibilityLabel(L("driver.vehicle_color"))
                    TextField(L("driver.vehicle_plate"), text: $plate)
                        .textFieldStyle(BubuTextFieldStyle()).accessibilityLabel(L("driver.vehicle_plate"))
                    TextField(L("driver.city"), text: $city)
                        .textFieldStyle(BubuTextFieldStyle()).accessibilityLabel(L("driver.city"))
                }
                if let error = errorMessage {
                    BubuFeedbackView(state: .error, message: error)
                }
                BubuPrimaryButton(label: L("driver.register_submit"), action: {
                    Task {
                        isSubmitting = true
                        defer { isSubmitting = false }
                        let vehicle = Vehicle(id: UUID(), type: type, make: make, model: model,
                                              color: color, plateNumber: plate,
                                              year: Int(year) ?? 0)
                        if await driverVM.registerDriver(vehicle: vehicle, city: city, wilaya: nil) {
                            // Next step is the document upload for this vehicle
                            // type — NOT the driver home yet.
                            onRegistered(type)
                        } else {
                            errorMessage = L("driver.register_failed")
                        }
                    }
                }, isLoading: isSubmitting,
                isEnabled: !make.isEmpty && !model.isEmpty && NetworkMonitor.shared.isOnline)
                Spacer()
            }
            .padding(BubuSpacing.screen)
        }
        .bubuScreenBackground()
        .navigationTitle(L("driver.register_title"))
    }
}
