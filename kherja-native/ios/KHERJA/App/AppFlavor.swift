import Foundation

/// One BUBU app, two sides of the same account: `passenger` and `driver`. The side is a RUN-TIME choice remembered on the phone
/// (the old split into two binaries is gone; the `BUBU Driver` target remains in the project only until it is removed).
/// A signed-in driver account opens on the side it last used (driver the first time); everyone else is a passenger.
/// PURE FOUNDATION (tested on Linux).
enum AppFlavor: String {
    case passenger
    case driver

    private static let sideKey = "bubu.app_side"

    /// The side the app is on now (remembered across launches).
    static var current: AppFlavor {
        AppFlavor(rawValue: UserDefaults.standard.string(forKey: sideKey) ?? "") ?? .passenger
    }

    /// True once a side was stored on this phone.
    static var hasRememberedSide: Bool { UserDefaults.standard.string(forKey: sideKey) != nil }

    static func setCurrent(_ side: AppFlavor) { UserDefaults.standard.set(side.rawValue, forKey: sideKey) }

    /// True when the account already has a driver profile (registering turns a rider into a driver).
    static func hasDriverProfile(serverRole role: String) -> Bool { role == "driver" }

    /// The side to open on after sign-in or session restore. A rider has only the passenger side; a driver account opens on the side
    /// it last used, and on the driver side the first time. Stores and returns it.
    static func sideAfterSignIn(serverRole role: String) -> AppFlavor {
        let side: AppFlavor
        if !hasDriverProfile(serverRole: role) { side = .passenger }
        else if hasRememberedSide { side = current }
        else { side = .driver }
        setCurrent(side)
        return side
    }

    /// Server role of this side: passenger = "rider", driver = "driver".
    var serverRole: String { self == .driver ? "driver" : "rider" }

    /// `X-Bubu-App` header value (contract §5; informational, authorization stays role-based on the server): the side the user is on.
    var headerValue: String { rawValue }

    /// Every signed-in account belongs in the one app.
    func accepts(serverRole role: String) -> Bool { true }

    var otherAppNameKey: String { self == .driver ? "wrong_app.other_passenger" : "wrong_app.other_driver" }
}
