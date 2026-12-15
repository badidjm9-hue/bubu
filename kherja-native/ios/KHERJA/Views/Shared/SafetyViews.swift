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
            // Board "Partager le trajet": white capsule, share glyph, ink text (reads on the stage and on white sheets).
            HStack(spacing: 8) {
                BubuIcon("share", size: 20, tint: BubuColor.ink)
                Text(L("safety.share_trip")).bubuText(.button, color: BubuColor.ink).lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            .padding(.horizontal, 16)
            .frame(maxWidth: .infinity)
            .frame(height: 52)
            .background(Capsule().fill(Color.white))
            .overlay(Capsule().strokeBorder(BubuColor.lavender, lineWidth: 1))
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
