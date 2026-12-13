package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.data.api.Capabilities
import dz.kherja.app.data.model.OfflineRequest

/**
 * Which passenger entries exist at all. An entry whose backend capability is reported OFF (GET /config/capabilities) or whose
 * client-side prerequisite is missing is REMOVED, never greyed out. Unknown / offline capabilities = available (see [Capabilities]).
 * Pure: unit-tested.
 */
/** Launch switches that no server flag can turn back on. Restaurant ordering is NOT part of the first release: its entries are removed everywhere. */
object LaunchConfig {
    const val FOOD_ORDERING = false
    /** First release = rides only (car or motorcycle) + BUBU AI. Delivery, parcels, offline/mesh and the women-driver option are switched off. */
    const val DELIVERY = false
    const val OFFLINE = false
    const val WOMEN_DRIVER = false
}

class PassengerFeatures(private val caps: Capabilities = Capabilities(), private val smsGateway: String? = OfflineRequest.GATEWAY_NUMBER) {
    /** SMS fallback: needs a configured gateway number (never invented) AND a server that takes SMS intake. */
    val smsFallback: Boolean get() = LaunchConfig.OFFLINE && !smsGateway.isNullOrBlank() && caps.isAvailable("offline_sms_intake")
    val mesh: Boolean get() = LaunchConfig.OFFLINE && caps.isAvailable("mesh_sync")
    val food: Boolean get() = LaunchConfig.FOOD_ORDERING && caps.isAvailable("food_ordering")
    val womenDriver: Boolean get() = LaunchConfig.WOMEN_DRIVER && caps.isAvailable("women_driver_option")
    /** BUBU AI entry points exist only when the server says `bubu_ai: true` (strict; never on unknown/offline capabilities). */
    val assistant: Boolean get() = caps.isEnabled(Capabilities.BUBU_AI)
    val routines: Boolean get() = caps.isEnabled("routines")
    val scheduledRides: Boolean get() = caps.isEnabled("scheduled_rides")
}
