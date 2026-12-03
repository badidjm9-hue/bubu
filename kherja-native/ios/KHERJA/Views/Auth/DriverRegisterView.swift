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
    @State private var make = ""
    @State private var model = ""
    @State private var year = ""
    @State private var color = ""
    @State private var plate = ""
    @State private var type: VehicleType
    @State private var city = ""
    @State private var submitting = false
    @State private var errorMessage: String?

    init(viewModel: AuthViewModel, onRegistered: @escaping (VehicleType) -> Void) {
        self.viewModel = viewModel
        self.onRegistered = onRegistered
        // Vehicle type FIRST: courier → motorcycle, ride driver → car.
        _type = State(initialValue: viewModel.selectedDriverRole == .courier ? .motorcycle : .car)
    }

    private var canSubmit: Bool {
        !make.trimmingCharacters(in: .whitespaces).isEmpty && !model.trimmingCharacters(in: .whitespaces).isEmpty
            && !plate.trimmingCharacters(in: .whitespaces).isEmpty && NetworkMonitor.shared.isOnline
    }

    var body: some View {
        BubuScreen(title: L("driver.register_title"), subtitle: L("driver.register.vehicle_type")) {
            // STEP 1 - vehicle type first, before any other field (D10 car / D11 motorcycle).
            HStack(spacing: 12) {
                typeCard(.car, icon: "directions_car", title: L("vehicle.car"))
                typeCard(.motorcycle, icon: "two_wheeler", title: L("vehicle.motorcycle"))
            }
            if type == .motorcycle {
                BubuNoticeBanner(text: L("driver.register.moto_hint"), status: .info, icon: "info")
            }
            if viewModel.selectedDriverRole == .courier {
                BubuNoticeBanner(text: L("driver.register.courier_hint"), status: .info, icon: "info")
            }
            GlassCard {
                VStack(spacing: 14) {
                    BubuTextField(L("driver.vehicle_make"), text: $make, label: L("driver.vehicle_make"))
                    BubuTextField(L("driver.vehicle_model"), text: $model, label: L("driver.vehicle_model"))
                    BubuTextField(L("driver.vehicle_year"), text: $year, label: L("driver.vehicle_year"), keyboard: .numberPad)
                    BubuTextField(L("driver.vehicle_color"), text: $color, label: L("driver.vehicle_color"))
                    BubuTextField(L("driver.vehicle_plate"), text: $plate, label: L("driver.vehicle_plate"),
                                  noAutocapitalization: true)
                    BubuTextField(L("driver.city"), text: $city, label: L("driver.city"))
                }
            }
            if let error = errorMessage {
                BubuNoticeBanner(text: error, status: .danger, icon: "error_circle")
            }
        }
        .bubuFooter {
            BubuButton(L("driver.register_submit"), trailingIcon: "arrow_forward", loading: submitting, enabled: canSubmit) {
                Task {
                    submitting = true
                    let vehicle = Vehicle(id: UUID(), type: type, make: make, model: model,
                                          color: color, plateNumber: plate, year: Int(year) ?? 0)
                    let trimmedCity = city.trimmingCharacters(in: .whitespaces)
                    if await driverVM.registerDriver(vehicle: vehicle, city: trimmedCity.isEmpty ? nil : trimmedCity, wilaya: nil) {
                        // Next step is the document upload for this vehicle type, NOT the driver home yet.
                        onRegistered(type)
                    } else {
                        errorMessage = L("driver.register_failed")
                    }
                    submitting = false
                }
            }
        }
    }

    private func typeCard(_ option: VehicleType, icon: String, title: String) -> some View {
        Button(action: { type = option }) {
            VStack(spacing: 8) {
                BubuIcon(icon, size: 32, tint: type == option ? BubuColor.blue : BubuColor.navy, filled: type == option)
                Text(title).bubuText(.label, color: type == option ? BubuColor.blue : BubuColor.navy)
            }
            .frame(maxWidth: .infinity).padding(.vertical, 18)
            .glassSurface(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous), strong: type == option)
            .overlay(RoundedRectangle(cornerRadius: BubuRadius.card, style: .continuous)
                .strokeBorder(type == option ? BubuColor.blue : Color.clear, lineWidth: 2))
        }
        .buttonStyle(BubuPressStyle())
        .accessibilityAddTraits(type == option ? [.isSelected] : [])
    }
}
