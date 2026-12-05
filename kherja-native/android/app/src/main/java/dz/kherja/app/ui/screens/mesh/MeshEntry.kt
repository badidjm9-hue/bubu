package dz.kherja.app.ui.screens.mesh

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import dz.kherja.app.KherjaApp
import dz.kherja.app.data.model.SosRequest
import dz.kherja.app.data.repository.SosMeshBridge
import dz.kherja.app.mesh.MeshGraph
import dz.kherja.app.mesh.MeshRideRequest
import dz.kherja.app.mesh.MeshRuntime
import dz.kherja.app.mesh.MeshSos
import dz.kherja.app.mesh.ble.MeshPermissions
import dz.kherja.app.mesh.ble.MeshRadioStatus
import dz.kherja.app.mesh.ble.MeshRelayService
import dz.kherja.app.mesh.data.DriverDecision
import dz.kherja.app.mesh.data.HeldRecord
import dz.kherja.app.mesh.data.OutboxRecord
import dz.kherja.app.mesh.sync.MeshSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Navigation hook for the BUBU Mesh screens (m01–m06). The app's NavHost calls [register] once; entry points
 * navigate to [PASSENGER_HUB] / [DRIVER_HUB]. Nothing else in the app has to change.
 */
object MeshEntry {
    const val PASSENGER_HUB = "mesh/passenger"
    const val DRIVER_HUB = "mesh/driver"
    const val DISCOVERY = "mesh/discovery"
    const val PROGRESS = "mesh/request/{messageId}"
    const val OFFER = "mesh/offer/{messageId}"
    const val SYNC = "mesh/sync"
    fun progress(id: String) = "mesh/request/$id"
    fun offer(id: String) = "mesh/offer/$id"

    /**
     * @param onSos opens the app's SOS screen (SafetyGlass, which already offers the mesh channel via [installSosBridge]).
     * @param onOpenLiveRequest called with the server resource id once /mesh/sync accepted a request
     *              (CONFIRMED_BY_BACKEND) — route to the normal online ride/delivery screen.
     */
    fun register(builder: NavGraphBuilder, nav: NavController, onSos: () -> Unit = {}, onOpenLiveRequest: (String) -> Unit = {}) {
        installSosBridge(nav.context)
        builder.composable(PASSENGER_HUB) { PassengerHubRoute(nav, onSos) }
        builder.composable(DRIVER_HUB) { DriverHubRoute(nav, onSos) }
        builder.composable(DISCOVERY) { DiscoveryRoute(nav) }
        builder.composable(PROGRESS) { e -> ProgressRoute(nav, e.arguments?.getString("messageId").orEmpty(), onOpenLiveRequest) }
        builder.composable(OFFER) { e -> OfferRoute(nav, e.arguments?.getString("messageId").orEmpty()) }
        builder.composable(SYNC) { TripSyncRoute(nav, onSos) }
    }

    /**
     * Connects the SOS screen's mesh channel (data/repository/SosMeshBridge) to [dz.kherja.app.mesh.MeshOutbox.enqueueSos]:
     * the SOS_ALERT envelope reuses the SAME client_event_id as the online POST /sos (server idempotency).
     * Returns true only once the envelope is persisted in bubu_mesh.db.
     */
    fun installSosBridge(context: Context) {
        val app = context.applicationContext
        SosMeshBridge.enqueueSos = { req: SosRequest ->
            runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(3_000) {
                        val captured = runCatching { Instant.parse(req.capturedAt).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
                        MeshRuntime.get(app).outbox.enqueueSos(MeshSos(req.latitude, req.longitude, req.accuracyM?.toInt(), captured, req.rideId ?: req.tripId, req.clientEventId))
                        true
                    } ?: false
                }
            }.getOrDefault(false)
        }
    }
}

// ============================================================================ shared route plumbing
@Composable
private fun graph(): MeshGraph = MeshRuntime.get(LocalContext.current)

@Composable
private fun onlineState(): Boolean {
    val ctx = LocalContext.current
    val flow = remember { (ctx.applicationContext as? KherjaApp)?.container?.networkMonitor?.isOnline ?: MutableStateFlow(false) }
    val v by flow.collectAsState()
    return v
}

/** Keeps a "now" ticking once per second for TTL countdowns. */
@Composable
private fun nowTicker(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    return now
}

/** Tells the relay service the UI is visible (BALANCED scan while open) for the lifetime of a mesh screen. */
@Composable
private fun MarkVisible() = DisposableEffect(Unit) { MeshRelayService.uiVisible = true; onDispose { MeshRelayService.uiVisible = false } }

/**
 * Permission → Bluetooth → location-services → start, one user tap at a time (Android 12+ "Nearby devices";
 * API ≤ 30 fine location + location services). Returns the click handler for "fix / start relay".
 */
@Composable
private fun rememberRadioFixer(g: MeshGraph): () -> Unit {
    val ctx = LocalContext.current
    fun next() {
        when (MeshPermissions.blocker(ctx, g.prefs.relayConsent, ownPending = true)) {
            null -> MeshRelayService.start(ctx)
            else -> Unit
        }
    }
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { next() }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.all { it }) {
            if (!MeshPermissions.bluetoothOn(ctx)) runCatching { btLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) } else next()
        } else g._status.value = MeshRadioStatus.PERMISSION_DENIED
    }
    return {
        when {
            MeshPermissions.missing(ctx).isNotEmpty() -> permLauncher.launch((MeshPermissions.required() + MeshPermissions.optional()).toTypedArray())
            !MeshPermissions.bluetoothOn(ctx) -> runCatching { btLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
            !MeshPermissions.locationOk(ctx) -> ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else -> MeshRelayService.start(ctx)
        }
    }
}


@Composable
private fun lastGps(): GpsFix? {
    val ctx = LocalContext.current
    var fix by remember { mutableStateOf<GpsFix?>(null) }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) return@LaunchedEffect
        val loc = runCatching { (ctx.applicationContext as? KherjaApp)?.container?.locationService?.requestCurrentLocation() }.getOrNull() ?: return@LaunchedEffect
        val t = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC).format(Instant.ofEpochMilli(loc.time))
        fix = GpsFix(loc.latitude, loc.longitude, loc.accuracy.toInt().coerceAtLeast(1), t)
    }
    return fix
}

// ============================================================================ routes
@Composable
private fun PassengerHubRoute(nav: NavController, onSos: () -> Unit) {
    MarkVisible()
    val g = graph()
    val scope = rememberCoroutineScope()
    val radio by g.status.collectAsState()
    val peers by g.peers.collectAsState()
    val outbox by remember { g.outbox.observe() }.collectAsState(initial = emptyList())
    val online = onlineState()
    val gps = lastGps()
    var consent by remember { mutableStateOf(g.prefs.relayConsent) }
    var vehicle by rememberSaveable { mutableStateOf(MeshVehicle.CAR) }
    var destination by rememberSaveable { mutableStateOf("") }
    var fare by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val fix = rememberRadioFixer(g)
    val state = PassengerHubState(
        online = online, radio = radio, gps = gps, peers = peers.size, relayConsent = consent, vehicle = vehicle, destination = destination,
        fareDzd = fare, outbox = outbox.filter { it.envelope.messageType.isRequest || it.envelope.messageType == dz.kherja.app.mesh.core.MeshMessageType.SOS_ALERT }.map(MeshUiMapper::row),
        pendingEvents = outbox.count { !it.snapshot.state.terminal }, busy = busy,
    )
    PassengerMeshHubContent(state, PassengerHubActions(
        onBack = { nav.popBackStack() }, onSos = onSos, onInspectNodes = { nav.navigate(MeshEntry.DISCOVERY) },
        onRelayConsent = { consent = it; g.setRelayConsent(it); if (it) fix() },
        onVehicle = { vehicle = it }, onDestination = { destination = it }, onFare = { fare = it },
        onBroadcast = {
            busy = true
            scope.launch {
                val rec = runCatching {
                    g.outbox.enqueueRideRequest(MeshRideRequest(vehicle.wire, destination.trim(), fare, gps?.lat, gps?.lng, gps?.accuracyM))
                }.getOrNull()
                busy = false
                if (rec != null) { fix(); nav.navigate(MeshEntry.progress(rec.snapshot.messageId)) }
            }
        },
        onOpenQueue = { nav.navigate(MeshEntry.SYNC) }, onOpenRequest = { nav.navigate(MeshEntry.progress(it)) }, onFixRadio = fix,
    ))
}

@Composable
private fun DriverHubRoute(nav: NavController, onSos: () -> Unit) {
    MarkVisible()
    val g = graph()
    val radio by g.status.collectAsState()
    val peers by g.peers.collectAsState()
    val relayed by g.relayedCount.collectAsState()
    val held by remember { g.heldStore.observe() }.collectAsState(initial = emptyList<HeldRecord>())
    val outbox by remember { g.outbox.observe() }.collectAsState(initial = emptyList<OutboxRecord>())
    var accepting by remember { mutableStateOf(g.prefs.driverAcceptsMeshRides) }
    var relaying by remember { mutableStateOf(g.prefs.relayConsent) }
    val now = nowTicker()
    val fix = rememberRadioFixer(g)
    DriverMeshHubContent(
        DriverHubState(peers.size, relayed, outbox.count { !it.snapshot.state.terminal } + held.count { it.syncState == dz.kherja.app.mesh.data.HeldSyncState.PENDING && !it.forMe },
            accepting, relaying, radio, MeshUiMapper.driverRequests(held, now), now),
        DriverHubActions(
            onBack = { nav.popBackStack() }, onSos = onSos,
            onAccepting = { accepting = it; g.prefs.driverAcceptsMeshRides = it; if (it) fix() },
            onRelaying = { relaying = it; g.setRelayConsent(it); if (it) fix() },
            onPeers = { nav.navigate(MeshEntry.DISCOVERY) }, onReview = { nav.navigate(MeshEntry.offer(it)) },
            onEventLog = { nav.navigate(MeshEntry.SYNC) }, onFixRadio = fix,
        ),
    )
}

@Composable
private fun DiscoveryRoute(nav: NavController) {
    MarkVisible()
    val g = graph()
    val radio by g.status.collectAsState()
    val peers by g.peers.collectAsState()
    val fix = rememberRadioFixer(g)
    val ctx = LocalContext.current
    MeshDiscoveryContent(DiscoveryState(radio, peers), DiscoveryActions(onBack = { nav.popBackStack() },
        onRescan = { if (radio == MeshRadioStatus.RUNNING) MeshRelayService.start(ctx) else fix() }, onFixRadio = fix))
}

@Composable
private fun ProgressRoute(nav: NavController, messageId: String, onOpenLiveRequest: (String) -> Unit) {
    MarkVisible()
    val g = graph()
    val scope = rememberCoroutineScope()
    val now = nowTicker()
    val list by remember { g.outbox.observe() }.collectAsState(initial = emptyList())
    val rec = list.firstOrNull { it.snapshot.messageId == messageId } ?: return
    val pickup = (dz.kherja.app.mesh.core.MeshPayloads.decode<dz.kherja.app.mesh.core.RideRequestPayload>(rec.envelope)?.pickupLabel) ?: "GPS"
    MeshProgressContent(MeshUiMapper.progress(rec, pickup, now), ProgressActions(
        onBack = { nav.popBackStack() },
        onCancel = { scope.launch { g.outbox.cancel(messageId) } },
        onConfirm = { scope.launch { g.outbox.confirmBooking(messageId) } },
        onOpenOnline = onOpenLiveRequest,
    ))
}

@Composable
private fun OfferRoute(nav: NavController, messageId: String) {
    MarkVisible()
    val g = graph()
    val scope = rememberCoroutineScope()
    val now = nowTicker()
    val held by remember { g.heldStore.observe() }.collectAsState(initial = emptyList())
    val h = held.firstOrNull { it.envelope.messageId == messageId } ?: return
    val ui = MeshUiMapper.relayedRequest(h) ?: return
    MeshOfferContent(OfferState(ui, accepted = h.decision == DriverDecision.ACCEPTED, now = now), OfferActions(
        onBack = { nav.popBackStack() },
        onReject = { scope.launch { g.heldStore.upsert(h.copy(decision = DriverDecision.REJECTED)); nav.popBackStack() } },
        onAccept = {
            scope.launch {
                // The ack names this phone by its CURRENT rotating BLE ephemeral id (never a name/phone).
                val eph = g.currentEphemeralId.value ?: dz.kherja.app.mesh.ble.MeshAdvert.newEphemeralId()
                runCatching { g.outbox.enqueueDriverAck(h.envelope, ui.fareDzd, ui.vehicle, eph) }.onSuccess {
                    g.heldStore.upsert(h.copy(decision = DriverDecision.ACCEPTED))
                }
            }
        },
    ))
}

@Composable
private fun TripSyncRoute(nav: NavController, onSos: () -> Unit) {
    MarkVisible()
    val g = graph()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val online = onlineState()
    val gps = lastGps()
    val outbox by remember { g.outbox.observe() }.collectAsState(initial = emptyList())
    val held by remember { g.heldStore.observe() }.collectAsState(initial = emptyList())
    var syncing by remember { mutableStateOf(false) }
    val now = nowTicker()
    MeshTripSyncContent(
        TripSyncState(MeshUiMapper.trip(outbox, gps, "GPS"), MeshUiMapper.events(outbox, held, now), online, syncing),
        TripSyncActions(onBack = { nav.popBackStack() }, onSos = onSos, onSyncNow = {
            syncing = true
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { g.sync.syncOnce(); g.sync.refreshWaiting() } }
                MeshSyncWorker.schedule(ctx)
                syncing = false
            }
        }),
    )
}
