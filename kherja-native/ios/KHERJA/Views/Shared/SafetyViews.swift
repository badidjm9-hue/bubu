import SwiftUI
import UIKit

/// Emergency / SOS + share trip. The SOS button dials the Algerian
/// emergency number and the share button sends the live trip details
/// (pickup → dropoff, driver, fare) through the system share sheet.
/// Location sharing uses the device's current location via LocationService;
/// there is no background tracking — sharing happens only when tapped.
struct SOSButton: View {
    var body: some View {
        Button {
            if let sosURL = URL(string: "tel:1548") {
                UIApplication.shared.open(sosURL)
            }
        } label: {
            Label(L("safety.sos"), systemImage: "exclamationmark.triangle.fill")
        }
        .buttonStyle(.borderedProminent)
        .tint(KHERJAColor.burgundy)
        .controlSize(.large)
    }
}

struct ShareTripButton: View {
    var ride: Ride

    var shareText: String {
        if let driver = ride.driver {
            let vehicle = driver.vehicle.map { "\($0.displayName) (\($0.plateNumber))" } ?? L("driver.no_vehicle")
            // Localised share sentence (safety.share_text, AR/FR/EN) — the
            // old version built the same sentence in English for every
            // language.
            return String(format: L("safety.share_text"),
                          ride.pickup.name, ride.destination.name,
                          driver.user.fullName, vehicle, ride.fareDZD)
        }
        let text = "BUBU — \(ride.pickup.name) → \(ride.destination.name), \(formatDZD(ride.fareDZD))"
        return text
    }

    var body: some View {
        ShareLink(item: shareText) {
            Label(L("safety.share_trip"), systemImage: "square.and.arrow.up")
        }
        .buttonStyle(.bordered)
    }
}

/// One row combining SOS + share trip, used on the active-trip screen.
struct SafetyRow: View {
    var ride: Ride
    var body: some View {
        HStack(spacing: 12) {
            SOSButton()
            ShareTripButton(ride: ride)
            Spacer()
        }
    }
}
