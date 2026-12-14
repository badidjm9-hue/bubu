package dz.kherja.app.ui.screens.passenger.glass

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =====================================================================================================================
// Wiring for the two-screen ride request. See RideRequestGlass.kt for the screens.
// Stack while requesting:  Home → Where to? → Confirm → (request sent) Finding a driver   [back from "Finding" = Home]
// =====================================================================================================================

/** Start a clean request with the passenger's last vehicle preselected. Used by every "request a ride" entry point. */
fun startRideRequest(vm: PassengerViewModel, memory: RideMemory) {
    vm.startNewRequest()
    vm.selectVehicle(memory.lastVehicle())
}

/** Route that resumes an open ride (waiting screen while it is still looking for a driver, else the trip). */
fun resumeRouteFor(ride: dz.kherja.app.data.model.RideRequest): String =
    if (ride.status in PassengerViewModel.OPEN_STATUSES) Routes.FINDING_DRIVER else Routes.ACTIVE_TRIP

private fun SavedAddress.toPlace() = Place(addressText, latitude, longitude, name?.takeIf { it.isNotBlank() } ?: label)

/** Home first, then Work, then the rest. */
fun orderedSaved(saved: List<SavedAddress>): List<SavedAddress> = saved.sortedBy { when (it.label) { "home" -> 0; "work" -> 1; else -> 2 } }

private fun hasLocationPermission(ctx: android.content.Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** The phone's current GPS position as a Place with coordinates only (instant); [gpsAddress] adds the street name afterwards. Null = no fix. */
suspend fun gpsFix(app: android.content.Context): Place? {
    val container = (app.applicationContext as dz.kherja.app.KherjaApp).container
    val loc = runCatching { container.locationService.requestCurrentLocation() }.getOrNull() ?: return null
    return Place("%.5f, %.5f".format(java.util.Locale.US, loc.latitude, loc.longitude), loc.latitude, loc.longitude, null)
}

suspend fun gpsAddress(app: android.content.Context, p: Place): Place? {
    val lat = p.latitude ?: return null; val lng = p.longitude ?: return null
    return PlaceSearch.reverse(app, lat, lng)
}

fun locateIntoRide(app: android.content.Context, vm: PassengerViewModel) {
    val ctx = app.applicationContext
    vm.locatePickup(fix = { gpsFix(ctx) }, refine = { gpsAddress(ctx, it) })
}

// ---------------------------------------------------------------------------------------------------- Screen 1 + pickup picker
@Composable
fun WhereToScreenGlass(kind: LocationKind, vm: PassengerViewModel, savedVm: SavedPlacesViewModel?, nav: NavController) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val online by rememberOnline()
    val memory = remember { RideMemory(ctx) }
    val pickup by vm.pickup.collectAsState(); val pickupGps by vm.pickupIsGps.collectAsState()
    val freshSaved by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SavedAddress>()) }).collectAsState()
    val saved = SavedPlacesCache.effective(freshSaved, remember { memory.savedPlaces() })
    LaunchedEffect(freshSaved) { if (freshSaved.isNotEmpty()) memory.cacheSavedPlaces(freshSaved) }
    val loadingSaved by (savedVm?.loading ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val savedFailed by (savedVm?.loadFailed ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    val locating by vm.locating.collectAsState(); val gpsFailed by vm.locateFailed.collectAsState()
    var asked by rememberSaveable { mutableStateOf(false) }
    val recents = remember { memory.recents() }
    val canPickOnMap = remember { dz.kherja.app.ui.shared.hasGoogleMapsApiKey(ctx) }
    LaunchedEffect(Unit) { savedVm?.refresh() }

    fun locate() = locateIntoRide(ctx, vm)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) { locate(); if (kind == LocationKind.PICKUP) nav.popBackStack() }
    }
    fun askOrLocate() { if (hasLocationPermission(ctx)) locate() else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }

    // Destination screen: the pickup defaults to the GPS position. A pickup the passenger chose by hand is respected.
    LaunchedEffect(kind) {
        if (kind == LocationKind.DESTINATION && (pickup.addressText.isBlank() || pickupGps)) {
            if (hasLocationPermission(ctx)) locate() else if (!asked) { asked = true; askOrLocate() }
        }
    }
    // Debounced place search (real geocoder results; offline = none → the typed text is still a choice).
    LaunchedEffect(query, online) {
        val q = query.trim()
        results = emptyList(); searched = false
        if (q.length < 2) { searching = false; return@LaunchedEffect }
        searching = true
        delay(350)
        results = if (online) PlaceSearch.search(ctx, q) else emptyList()
        searching = false; searched = true
    }

    // A place picked on the map arrives through the back-stack entry's saved state.
    val handle = remember { nav.currentBackStackEntry?.savedStateHandle }
    val picked by (handle?.getStateFlow("picked_place", "") ?: remember { kotlinx.coroutines.flow.MutableStateFlow("") }).collectAsState()
    val pickupMode = when {
        pickup.addressText.isNotBlank() -> if (pickupGps) PickupMode.GPS else PickupMode.CHOSEN
        locating -> PickupMode.LOCATING
        gpsFailed || hasLocationPermission(ctx) -> PickupMode.UNAVAILABLE
        else -> PickupMode.NEEDS_PERMISSION
    }
    val savedOrdered = remember(saved) { orderedSaved(saved) }
    val savedItems = savedOrdered.map { PlaceItem("s_" + (it.id ?: it.addressText), it.name?.takeIf { n -> n.isNotBlank() } ?: it.label.replaceFirstChar { c -> c.uppercase() }, it.addressText, if (it.label == "home") "home" else if (it.label == "work") "work" else "favorite") }
    val recentItems = recents.mapIndexed { i, p -> PlaceItem("r_$i", p.displayName, p.addressText, "history") }
    val resultItems = results.mapIndexed { i, p -> PlaceItem("q_$i", p.displayName, p.addressText, "location_on") }

    fun choose(place: Place) {
        if (kind == LocationKind.PICKUP) { vm.setPickup(place); nav.popBackStack(); return }
        vm.setDestination(place)
        // Editing from the confirm screen? go back to it; otherwise open it.
        if (nav.previousBackStackEntry?.destination?.route == Routes.RIDE_FARE) nav.popBackStack() else nav.navigate(Routes.RIDE_FARE)
    }
    fun resolve(item: PlaceItem): Place? = when {
        item.id == "typed" -> Place(addressText = query.trim())
        item.id.startsWith("q_") -> results.getOrNull(item.id.removePrefix("q_").toIntOrNull() ?: -1)
        item.id.startsWith("r_") -> recents.getOrNull(item.id.removePrefix("r_").toIntOrNull() ?: -1)
        item.id.startsWith("s_") -> savedOrdered.firstOrNull { ("s_" + (it.id ?: it.addressText)) == item.id }?.toPlace()
        else -> null
    }

    LaunchedEffect(picked) {
        if (picked.isNotEmpty()) {
            handle?.set("picked_place", "")
            runCatching { kotlinx.serialization.json.Json.decodeFromString(Place.serializer(), picked) }.getOrNull()?.let(::choose)
        }
    }
    BubuTheme {
        WhereToContent(
            WhereToUiState(
                kind = kind, query = query, pickupMode = pickupMode, pickupText = pickup.displayName, results = resultItems, searching = searching,
                saved = savedItems, recents = if (kind == LocationKind.DESTINATION) recentItems else recentItems, loadingSaved = loadingSaved && saved.isEmpty(), savedError = savedFailed && saved.isEmpty(),
                offline = !online, canPickOnMap = canPickOnMap && online, noResults = searched && results.isEmpty(),
            ),
            WhereToActions(
                onBack = { nav.popBackStack() },
                onQuery = { query = it },
                onPick = { item -> if (item.id == "map") nav.navigate("ride_map_pick/" + kind.name) else resolve(item)?.let(::choose) },
                onSubmit = { val first = results.firstOrNull(); if (first != null) choose(first) else if (query.isNotBlank()) choose(Place(addressText = query.trim())) },
                onChangePickup = { nav.navigate(Routes.RIDE_PICKUP) },
                onUseLocation = { val had = hasLocationPermission(ctx); askOrLocate(); if (had && kind == LocationKind.PICKUP) nav.popBackStack() },
                onPickOnMap = { nav.navigate("ride_map_pick/" + kind.name) },
                onManageSaved = { nav.navigate(Routes.SAVED_PLACES) },
                onRetrySaved = { savedVm?.refresh() },
            )
        )
    }
}

// ---------------------------------------------------------------------------------------------------- Optional: choose on the map
/** Centre-pin map picker on OpenStreetMap (free, no key): pan the map, the pin stays in the middle, the address updates when it stops. */
@Composable
fun MapPinPickerScreenGlass(kind: LocationKind, vm: PassengerViewModel, nav: NavController) {
    val ctx = LocalContext.current
    val pickup by vm.pickup.collectAsState()
    val start = pickup.takeIf { it.latitude != null && it.longitude != null }
    var centre by remember { mutableStateOf((start?.latitude ?: 36.7538) to (start?.longitude ?: 3.0588)) }
    var label by remember { mutableStateOf<Place?>(null) }
    LaunchedEffect(centre) { label = PlaceSearch.reverse(ctx, centre.first, centre.second) }
    fun confirm() {
        val place = label ?: Place("%.5f, %.5f".format(java.util.Locale.US, centre.first, centre.second), centre.first, centre.second, null)
        // Hand the place back to the screen that asked for it (it decides where to go next).
        nav.previousBackStackEntry?.savedStateHandle?.set("picked_place", kotlinx.serialization.json.Json.encodeToString(Place.serializer(), place))
        nav.popBackStack()
    }
    BubuTheme {
        Box(Modifier.fillMaxSize()) {
            if (androidx.compose.ui.platform.LocalInspectionMode.current) dz.kherja.app.ui.glass.BoardMap(Modifier.fillMaxSize())
            else dz.kherja.app.ui.shared.OsmMapView(
                modifier = Modifier.fillMaxSize(),
                center = org.osmdroid.util.GeoPoint(centre.first, centre.second),
                zoom = if (start != null) 16.0 else 13.0,
                attributionPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, bottom = 150.dp),
                onCenterSettled = { la, lo -> centre = la to lo }
            )
            BubuIcon("location_on", Modifier.align(Alignment.Center).padding(bottom = 24.dp).size(48.dp), size = 48.dp, tint = BubuColor.Burgundy, filled = true)
            Box(Modifier.statusBarsPadding().padding(16.dp)) { GlassIconButton("chevron_left", { nav.popBackStack() }, size = 48.dp, mirror = true, contentDescription = stringResource(R.string.gp_back)) }
            GlassCard(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(16.dp), strong = true) {
                Text(label?.displayName ?: stringResource(R.string.rq_map_hint), style = BubuType.label, maxLines = 2)
                androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
                BubuButton(stringResource(R.string.rq_map_confirm), { confirm() }, height = 56.dp)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------- Screen 2 — confirm
@Composable
fun RideConfirmScreenGlass(vm: PassengerViewModel, nav: NavController, gender: String? = null) {
    val ctx = LocalContext.current
    val memory = remember { RideMemory(ctx) }
    val online by rememberOnline()
    val pickup by vm.pickup.collectAsState(); val dest by vm.destination.collectAsState(); val pickupGps by vm.pickupIsGps.collectAsState()
    val estimates by vm.estimates.collectAsState(); val phase by vm.phase.collectAsState(); val veh by vm.vehicleType.collectAsState(); val failedEstimate by vm.estimateFailed.collectAsState()
    var proposed by rememberSaveable { mutableStateOf<Double?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val needsPickup = pickup.addressText.isBlank()
    // Women-driver option: only for profiles that declared female; the choice is remembered on this phone.
    var rememberedWomen by remember { mutableStateOf(memory.preferWomen()) }
    var womenRejected by remember { mutableStateOf(false) }
    val features = PassengerFeatures(rememberContainer().capabilities.capabilities.collectAsState().value)
    val preferWomen = WomenDriver.effective(gender, rememberedWomen, features.womenDriver)

    // Every change of route (first open, edited pickup/destination) asks the server for both vehicles at once.
    LaunchedEffect(pickup.addressText, pickup.latitude, pickup.longitude, dest.addressText, dest.latitude, dest.longitude, online) { if (online) vm.estimateFare() }
    val options = if (!online) emptyList() else listOf(VehicleType.CAR, VehicleType.MOTORCYCLE).mapNotNull { t -> estimates.firstOrNull { it.vehicleType == t }?.let { VehicleOption(t, it.fareDzd, it.etaMinutes) } }
    val sel = estimates.firstOrNull { it.vehicleType == veh }
    // The price starts at the SERVER estimate and is never an app-computed number.
    LaunchedEffect(sel?.fareDzd, veh) { proposed = sel?.fareDzd?.let { FareStepper.clamp(it, it).toDouble() } }
    val loading = phase == PassengerViewModel.BookingPhase.ESTIMATING && options.isEmpty()
    val estimate = sel?.fareDzd
    val first = sel ?: estimates.firstOrNull()
    val route = RouteSummary(pickup.displayName, dest.displayName, first?.distanceKm, first?.durationMinutes ?: first?.etaMinutes)
    val liveMap: @Composable (Modifier) -> Unit = { m -> dz.kherja.app.ui.shared.KherjaMap(modifier = m, pickup = pickup, dropoff = dest) }
    val nearby by rememberNearbyDrivers(veh)
    BubuTheme {
        RideConfirmContent(
            RideConfirmUiState(
                route = route, options = options, selected = veh, proposedDzd = proposed ?: estimate ?: 0.0, loading = loading,
                error = !loading && options.isEmpty() && (failedEstimate || !online), offline = !online, submitting = submitting, requestFailed = failed,
                distanceUnknown = options.isNotEmpty() && sel?.distanceKm == null, pickupIsGps = pickupGps, pickupMissing = needsPickup, sameRoute = !needsPickup && dest.addressText.isNotBlank() && RecentPlaces.sameAs(pickup, dest),
                womenOption = WomenDriver.visible(gender, features.womenDriver), preferWomen = preferWomen, womenNotAllowed = womenRejected, smsFallback = features.smsFallback, nearbyDrivers = nearby,
            ),
            RideConfirmActions(
                onBack = { nav.popBackStack() },
                onEditPickup = { nav.navigate(Routes.RIDE_PICKUP) },
                onEditDestination = { nav.navigate(Routes.RIDE_DESTINATION) },
                onSelect = { vm.selectVehicle(it); failed = false },
                onPreferWomen = { rememberedWomen = it; memory.setPreferWomen(it); womenRejected = false; failed = false },
                onMinus = { estimate?.let { e -> proposed = FareStepper.step(proposed ?: e, false, e).toDouble() } },
                onPlus = { estimate?.let { e -> proposed = FareStepper.step(proposed ?: e, true, e).toDouble() } },
                onResetPrice = { estimate?.let { e -> proposed = FareStepper.clamp(e, e).toDouble() } },
                onRetry = { vm.estimateFare() },
                onOfflineSms = { nav.navigate(Routes.OFFLINE_REQUEST) },
                onRequest = {
                    val p = proposed ?: return@RideConfirmActions
                    submitting = true; failed = false
                    vm.bookRide(PaymentMethod.CASH, p, preferFemaleDriver = preferWomen) {
                        submitting = false
                        val r = vm.currentRide.value
                        if (r?.syncState == SyncState.SYNC_FAILED && WomenDriver.isNotAllowed(r.errorCode)) {
                            // The server refused the option for this profile: switch it off so the next tap sends a normal request.
                            womenRejected = true; rememberedWomen = false; memory.setPreferWomen(false)
                        } else if (r?.syncState == SyncState.SYNC_FAILED) failed = true
                        else {
                            memory.remember(dest, veh)
                            nav.navigate(Routes.FINDING_DRIVER) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } }
                        }
                    }
                },
            ),
            liveMap = liveMap,
        )
    }
}

/** Redirect for any old "book a ride" entry: start a clean request and open "Where to?" in its place. */
@Composable
fun RideEntryRedirect(vm: PassengerViewModel, nav: NavController) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        startRideRequest(vm, RideMemory(ctx))
        nav.navigate(Routes.RIDE_DESTINATION) { popUpTo(Routes.BOOK_RIDE) { inclusive = true } }
    }
}
