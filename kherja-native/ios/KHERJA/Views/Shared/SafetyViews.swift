import SwiftUI
import UIKit

// X09 Safety: SOS (opens the m07 SOS screen — Safety/SOSViews.swift; never auto-sends) and trip sharing.
// The old direct `tel:1548` button is replaced; 14 / 17 / 1548 call buttons live on the SOS screen. NOT VERIFIED (needs macOS).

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
            SOSButton(rideId: ride.id.uuidString.lowercased())
            ShareTripButton(ride: ride)
        }
    }
}
