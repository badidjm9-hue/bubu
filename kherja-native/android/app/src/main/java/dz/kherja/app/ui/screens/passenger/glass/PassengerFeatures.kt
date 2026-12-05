package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.data.api.Capabilities
import dz.kherja.app.data.model.OfflineRequest

/**
 * Which passenger entries exist at all. An entry whose backend capability is reported OFF (GET /config/capabilities) or whose
 * client-side prerequisite is missing is REMOVED, never greyed out. Unknown / offline capabilities = available (see [Capabilities]).
 * Pure: unit-tested.
 */
class PassengerFeatures(private val caps: Capabilities = Capabilities(), private val smsGateway: String? = OfflineRequest.GATEWAY_NUMBER) {
    /** SMS fallback: needs a configured gateway number (never invented) AND a server that takes SMS intake. */
    val smsFallback: Boolean get() = !smsGateway.isNullOrBlank() && caps.isAvailable("offline_sms_intake")
    val mesh: Boolean get() = caps.isAvailable("mesh_sync")
    val food: Boolean get() = caps.isAvailable("food_ordering")
    val womenDriver: Boolean get() = caps.isAvailable("women_driver_option")
    val assistant: Boolean get() = caps.isAvailable(Capabilities.BUBU_AI)
}
