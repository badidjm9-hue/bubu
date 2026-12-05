package dz.kherja.app.mesh

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import dz.kherja.app.mesh.ble.MeshPeerInfo
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.mesh.core.MeshMessageType
import dz.kherja.app.mesh.core.MeshRequestState
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.motion.ProvideBubuMotion
import dz.kherja.app.ui.screens.mesh.*
import org.junit.Rule
import org.junit.Test

/** Sample states shared by the LTR and RTL snapshot tests. Values are SAMPLE data for rendering only. */
object MeshSamples {
    const val NOW = 1_796_261_400_000L
    val gps = GpsFix(36.748, 3.042, 8, "17:41")
    fun row(state: MeshRequestState, relayed: Int = 0, type: MeshMessageType = MeshMessageType.RIDE_REQUEST, id: String = "9941a2c0-7c1b-7000-8a11-4f9e2b10c301", failure: String? = null, res: String? = null) =
        MeshOutboxRow(id, "req_offline_9941a", type, state, relayed, failure, NOW + 258_000, res)
    val hub = PassengerHubState(online = false, radio = MeshRadioStatus.RUNNING, gps = gps, pickupLabel = "Hay Hydra", peers = 4, relayConsent = true,
        vehicle = MeshVehicle.CAR, destination = "Grande Poste, Alger Centre", fareDzd = 850, pendingEvents = 1)
    val request = RelayedRequestUi("9941a2c0-7c1b", "req_offline_9941a", MeshMessageType.RIDE_REQUEST, 3, 5, NOW + 258_000, 850, "car", "Hay Hydra",
        "Grande Poste", 36.748, 3.042, 8)
    val driver = DriverHubState(5, 12, 2, accepting = true, relaying = true, radio = MeshRadioStatus.RUNNING, requests = listOf(request), now = NOW)
    val peers = listOf(
        MeshPeerInfo("8c21f0", -58, NOW, relay = true, driver = false, hasData = false, platform = "android"),
        MeshPeerInfo("49a2b7", -67, NOW, relay = true, driver = true, hasData = true, platform = "android"),
        MeshPeerInfo("19d4e2", -74, NOW, relay = true, driver = false, hasData = true, platform = "unknown", flagsKnown = false),
    )
    fun progress(state: MeshRequestState, relays: List<String> = listOf("8c21f0", "19d4e2"), driver: String? = "49a2b7", res: String? = null) =
        ProgressState(row(state, relays.size, res = res), if (driver != null) 3 else if (relays.isNotEmpty()) 1 else 0, 5, "Hay Hydra", relays, driver, if (driver != null) 3 else null, NOW)
    val trip = TripSyncState(TripUi("Hay Hydra", "Grande Poste", 850, "drv_49a2b7", GpsFix(36.759, 3.051, 10, "17:41")),
        listOf(EventRow(MeshMessageType.BOOKING_CONFIRM, "9941conf", EventChip.QUEUED), EventRow(MeshMessageType.RIDE_REQUEST, "9941a2c0", EventChip.RELAYED),
            EventRow(MeshMessageType.SOS_ALERT, "77210dz1", EventChip.QUEUED, carriedForOthers = true)), online = false)
}

/**
 * Paparazzi renders of every mesh screen/state (m01–m06), compared by eye with design-reference/png/m0*.png.
 * Motion is reduced (static frames). Tall device so whole pages are visible.
 */
class MeshScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4200), theme = "android:Theme.Material.Light.NoActionBar")

    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) { ProvideBubuMotion(true) { BubuTheme { content() } } }
    private val S = MeshSamples

    @Test fun m01PassengerHub() {
        snap("m01_hub_relay_active") { PassengerMeshHubContent(S.hub) }
        snap("m01_hub_outbox_states") {
            PassengerMeshHubContent(S.hub.copy(destination = "", fareDzd = 0, outbox = listOf(
                S.row(MeshRequestState.WAITING_FOR_PEERS), S.row(MeshRequestState.RELAYED, 2, id = "b2c3d4e5-1"),
                S.row(MeshRequestState.DRIVER_ACK_RECEIVED, 3, id = "c3d4e5f6-2"), S.row(MeshRequestState.CONFIRMED_BY_BACKEND, 3, id = "d4e5f6a7-3", res = "ride_1"),
                S.row(MeshRequestState.EXPIRED, 0, id = "e5f6a7b8-4"), S.row(MeshRequestState.FAILED, 0, id = "f6a7b8c9-5", failure = "cancelled"),
                S.row(MeshRequestState.WAITING_FOR_PEERS, type = MeshMessageType.SOS_ALERT, id = "a7b8c9d0-6"))))
        }
        snap("m01_hub_permission_denied") { PassengerMeshHubContent(S.hub.copy(radio = MeshRadioStatus.PERMISSION_DENIED, peers = 0, relayConsent = false, gps = null)) }
        snap("m01_hub_bluetooth_off") { PassengerMeshHubContent(S.hub.copy(radio = MeshRadioStatus.BLUETOOTH_OFF, peers = 0)) }
        snap("m01_hub_online_stopped") { PassengerMeshHubContent(S.hub.copy(online = true, radio = MeshRadioStatus.STOPPED, peers = 0)) }
    }

    @Test fun m02DriverHub() {
        snap("m02_driver_hub") { DriverMeshHubContent(S.driver) }
        snap("m02_driver_hub_empty_off") { DriverMeshHubContent(S.driver.copy(peers = 0, relayed = 0, syncQueue = 0, accepting = false, relaying = false, radio = MeshRadioStatus.STOPPED, requests = emptyList())) }
    }

    @Test fun m03Discovery() {
        snap("m03_discovery") { MeshDiscoveryContent(DiscoveryState(MeshRadioStatus.RUNNING, S.peers)) }
        snap("m03_discovery_empty_battery") { MeshDiscoveryContent(DiscoveryState(MeshRadioStatus.PAUSED_BATTERY, emptyList())) }
        snap("m03_discovery_location_off") { MeshDiscoveryContent(DiscoveryState(MeshRadioStatus.LOCATION_OFF, emptyList())) }
    }

    @Test fun m04Progress() {
        snap("m04_progress_ack_received") { MeshProgressContent(S.progress(MeshRequestState.DRIVER_ACK_RECEIVED)) }
        snap("m04_progress_waiting_peers") { MeshProgressContent(S.progress(MeshRequestState.WAITING_FOR_PEERS, relays = emptyList(), driver = null)) }
        snap("m04_progress_relayed") { MeshProgressContent(S.progress(MeshRequestState.RELAYED, relays = listOf("8c21f0"), driver = null)) }
        snap("m04_progress_waiting_sync") { MeshProgressContent(S.progress(MeshRequestState.WAITING_FOR_SYNC)) }
        snap("m04_progress_confirmed") { MeshProgressContent(S.progress(MeshRequestState.CONFIRMED_BY_BACKEND, res = "ride_123")) }
        snap("m04_progress_expired") { MeshProgressContent(S.progress(MeshRequestState.EXPIRED, driver = null)) }
    }

    @Test fun m05Offer() {
        snap("m05_offer") { MeshOfferContent(OfferState(S.request, now = S.NOW)) }
        snap("m05_offer_accepted") { MeshOfferContent(OfferState(S.request, accepted = true, now = S.NOW)) }
    }

    @Test fun m06TripSync() {
        snap("m06_trip_sync_offline") { MeshTripSyncContent(S.trip) }
        snap("m06_trip_none_online_synced") { MeshTripSyncContent(TripSyncState(null, listOf(EventRow(MeshMessageType.RIDE_REQUEST, "9941a2c0", EventChip.SYNCED)), online = true)) }
    }
}

/** Arabic + RTL renders of the main mesh screens. */
class MeshArabicScreenshotTest {
    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 4200, locale = "ar", layoutDirection = com.android.resources.LayoutDirection.RTL), theme = "android:Theme.Material.Light.NoActionBar")

    private fun snap(name: String, content: @Composable () -> Unit) = paparazzi.snapshot(name) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { ProvideBubuMotion(true) { BubuTheme { content() } } }
    }
    private val S = MeshSamples

    @Test fun arabic() {
        snap("ar_m01_hub") { PassengerMeshHubContent(S.hub.copy(pickupLabel = "حيدرة", destination = "البريد المركزي")) }
        snap("ar_m02_driver") { DriverMeshHubContent(S.driver.copy(requests = listOf(S.request.copy(pickupLabel = "حيدرة", destination = "البريد المركزي")))) }
        snap("ar_m03_discovery") { MeshDiscoveryContent(DiscoveryState(MeshRadioStatus.RUNNING, S.peers)) }
        snap("ar_m04_progress") { MeshProgressContent(S.progress(MeshRequestState.DRIVER_ACK_RECEIVED).copy(pickupLabel = "حيدرة")) }
        snap("ar_m05_offer") { MeshOfferContent(OfferState(S.request.copy(pickupLabel = "حيدرة", destination = "البريد المركزي"), now = S.NOW)) }
        snap("ar_m06_trip") { MeshTripSyncContent(S.trip.copy(trip = S.trip.trip!!.copy(pickup = "حيدرة", destination = "البريد المركزي"))) }
    }
}
