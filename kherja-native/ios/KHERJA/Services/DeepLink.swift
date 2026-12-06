import Foundation

/// Deep links (Phase 5): `kherja://ride/{id}`, `kherja://parcel/{id}`,
/// `kherja://bubu` — registered via `CFBundleURLTypes` in `Info.plist`.
///
/// The id is parsed (a UUID) and carried in `AppState.pendingDeepLink`;
/// the tab views route to the matching screen. There is no per-ride or
/// per-parcel detail screen in V1, so a ride link lands on My Rides and a
/// parcel link on the Parcel tab; the id is kept on the link for a future
/// detail screen. A link opened while signed out is deferred until sign-in
/// (`AppState.deferredDeepLink`), never dropped.
///
/// No production domain is invented here: HTTPS App Links / Universal
/// Links (`https://…` + `apple-app-site-association`) are a later step
/// needing the real domain (see `ios/README.md`).
enum DeepLink: Equatable {
    case ride(UUID)
    case parcel(UUID)
    case bubu
    /// BUBU AI scheduling (passenger): `kherja://scheduled[/{id}]`, `kherja://routines`.
    case scheduled(String?)
    case routines
    /// Night dispatch (driver): `bubudriver://tomorrow` (proposals), `bubudriver://accepted` (programme). Opens a list only;
    /// a link / notification NEVER accepts a ride.
    case driverTomorrow
    case driverAccepted

    static func parse(url: URL) -> DeepLink? {
        // Passenger app: kherja:// (unchanged); driver app: bubudriver:// (two apps must not share one scheme).
        guard url.scheme == "kherja" || url.scheme == "bubudriver", let host = url.host else { return nil }
        switch host {
        case "ride":
            guard let idString = url.pathComponents.dropFirst().first,
                  let id = UUID(uuidString: idString) else { return nil }
            return .ride(id)
        case "parcel":
            guard let idString = url.pathComponents.dropFirst().first,
                  let id = UUID(uuidString: idString) else { return nil }
            return .parcel(id)
        case "bubu":
            return .bubu
        case "scheduled":
            guard url.scheme == "kherja" else { return nil }
            return .scheduled(url.pathComponents.dropFirst().first)
        case "routines":
            return url.scheme == "kherja" ? .routines : nil
        case "tomorrow":
            return url.scheme == "bubudriver" ? .driverTomorrow : nil
        case "accepted":
            return url.scheme == "bubudriver" ? .driverAccepted : nil
        default:
            return nil
        }
    }
}
