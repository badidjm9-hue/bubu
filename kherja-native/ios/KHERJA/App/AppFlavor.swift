import Foundation

/// Which app this binary is: `BUBU` (passenger, dz.bubu.passenger) or `BUBU Driver` (dz.bubu.driver).
/// Both targets compile the SAME sources (same APIClient, base URL, models, negotiation / commission / pricing /
/// PIN flows); only this flag differs, set per target via SWIFT_ACTIVE_COMPILATION_CONDITIONS
/// (APP_PASSENGER or APP_DRIVER) in project.pbxproj. PURE FOUNDATION (tested on Linux).
enum AppFlavor: String {
    case passenger
    case driver

    static var current: AppFlavor {
        #if APP_DRIVER
        return .driver
        #else
        return .passenger
        #endif
    }

    /// Server role this app serves (`users.role`): passenger app = "rider", driver app = "driver".
    var serverRole: String { self == .driver ? "driver" : "rider" }

    /// `X-Bubu-App` header value (contract §5; informational, authorization stays role-based on the server).
    var headerValue: String { rawValue }

    /// True when a signed-in account belongs in THIS app. A mismatch shows WrongAppView instead of the other role.
    func accepts(serverRole role: String) -> Bool { role == serverRole }

    var otherAppNameKey: String { self == .driver ? "wrong_app.other_passenger" : "wrong_app.other_driver" }
}
