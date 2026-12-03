import SwiftUI
import UIKit

// X09 Safety: SOS (calls the Algerian emergency number 1548) and trip sharing. NOT VERIFIED (needs macOS).

struct SOSButton: View {
    var body: some View {
        BubuButton(L("safety.sos"), style: .burgundy, leadingIcon: "warning", height: 48) {
            if let sosURL = URL(string: "tel:1548") {
                UIApplication.shared.open(sosURL)
            }
        }
    }
}

struct ShareTripButton: View {
    var ride: Ride

    var shareText: String {
        if let driver = ride.driver {
            let vehicle = driver.vehicle.map { "\($0.displayName) (\($0.plateNumber))" } ?? L("driver.no_vehicle")
            // Localised share sentence (safety.share_text, AR/FR/EN).
            return String(format: L("safety.share_text"),
                          ride.pickup.name, ride.destination.name,
                          driver.user.fullName, vehicle, ride.fareDZD)
        }
        return "BUBU — \(ride.pickup.name) → \(ride.destination.name), \(formatDZD(ride.fareDZD))"
    }

    var body: some View {
        ShareLink(item: shareText) {
            HStack(spacing: 8) {
                BubuIcon("share", size: 22)
                Text(L("safety.share_trip")).bubuText(.button, color: BubuColor.navy).lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity)
            .frame(height: 48)
            .background(Capsule().fill(LinearGradient(colors: [Color.white.opacity(0.95), Color.white.opacity(0.78)],
                                                      startPoint: .top, endPoint: .bottom)))
            .overlay(Capsule().strokeBorder(BubuGlassStyle.border, lineWidth: 1))
            .shadow(color: BubuColor.glassShadow.opacity(BubuElevation.buttonAlpha), radius: 9, x: 0, y: 8)
        }
    }
}

struct SafetyRow: View {
    var ride: Ride

    var body: some View {
        HStack(spacing: 12) {
            SOSButton()
            ShareTripButton(ride: ride)
        }
    }
}
