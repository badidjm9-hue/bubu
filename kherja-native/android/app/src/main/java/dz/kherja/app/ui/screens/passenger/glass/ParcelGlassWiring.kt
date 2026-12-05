package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.Parcel
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.ParcelStatus
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.ui.glass.BubuPage
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.BubuValidation
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.formatIsoDate
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import kotlinx.coroutines.launch

fun parcelBadge(status: ParcelStatus): BubuStatus = when (status) {
    ParcelStatus.DELIVERED -> BubuStatus.Success
    ParcelStatus.CANCELLED, ParcelStatus.FAILED -> BubuStatus.Danger
    ParcelStatus.CREATED, ParcelStatus.SEARCHING -> BubuStatus.Warning
    else -> BubuStatus.Info
}

@Composable
fun parcelStatusText(status: ParcelStatus): String = stringResource(
    when (status) {
        ParcelStatus.CREATED -> R.string.gp_pstatus_created; ParcelStatus.SEARCHING -> R.string.gp_pstatus_searching; ParcelStatus.MATCHED -> R.string.gp_pstatus_matched
        ParcelStatus.PICKED_UP -> R.string.gp_pstatus_picked_up; ParcelStatus.IN_TRANSIT -> R.string.gp_pstatus_in_transit; ParcelStatus.OUT_FOR_DELIVERY -> R.string.gp_pstatus_out
        ParcelStatus.DELIVERED -> R.string.gp_pstatus_delivered; ParcelStatus.CANCELLED -> R.string.gp_pstatus_cancelled; ParcelStatus.FAILED -> R.string.gp_pstatus_failed
    }
)

@Composable
fun parcelListItems(parcels: List<Parcel>): List<ParcelListItem> = parcels.map {
    ParcelListItem(it.id, it.recipientName, it.dropoff.displayName, parcelStatusText(it.status), parcelBadge(it.status), it.priceDzd)
}

// ---- P40–P45 — ONE request screen (was: home, package, sender, recipient, price, confirm)
@Composable
fun ParcelRequestScreenGlass(vm: ParcelViewModel, appState: AppState, savedVm: dz.kherja.app.ui.viewmodel.SavedPlacesViewModel?, nav: NavController) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val online by rememberOnline()
    val parcels by vm.serverParcels.collectAsState()
    val booking by vm.booking.collectAsState(); val failed by vm.bookFailed.collectAsState()
    val size by vm.size.collectAsState(); val st by vm.estimateState.collectAsState(); val price by vm.estimatedPriceDzd.collectAsState()
    val name by vm.recipientName.collectAsState(); val phone by vm.recipientPhone.collectAsState(); val desc by vm.description.collectAsState()
    val saved by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<dz.kherja.app.data.model.SavedAddress>()) }).collectAsState()
    val pickup = rememberPlaceField(null, online); val dropoff = rememberPlaceField(null, online)
    var pickupErr by remember { mutableStateOf(false) }; var dropErr by remember { mutableStateOf(false) }
    var nameErr by remember { mutableStateOf(false) }; var phoneErr by remember { mutableStateOf(false) }
    val gender = appState.currentUser?.gender
    val memory = remember { RideMemory(ctx) }
    var rememberedWomen by remember { mutableStateOf(memory.preferWomen()) }
    val womenRejected by vm.womenNotAllowed.collectAsState()
    val features = PassengerFeatures(rememberContainer().capabilities.capabilities.collectAsState().value)
    val preferWomen = WomenDriver.effective(gender, rememberedWomen, features.womenDriver)
    LaunchedEffect(womenRejected) { if (womenRejected) { rememberedWomen = false; memory.setPreferWomen(false) } }
    LaunchedEffect(Unit) { vm.resetForm(); vm.clearWomenNotAllowed(); vm.refreshParcels(); savedVm?.refresh() }
    // The pickup defaults to where the phone is (GPS); the passenger can overwrite it any time.
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun locate() { val app = ctx.applicationContext; scope.launch { gpsFix(app)?.let { f -> pickup.set(f); gpsAddress(app, f)?.let { pickup.set(it) } } } }
    val permission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { g -> if (g.values.any { it }) locate() }
    fun hasPerm() = androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
        androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_COARSE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    fun askLocate() { if (hasPerm()) locate() else permission.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }
    LaunchedEffect(Unit) { if (pickup.text.isBlank()) askLocate() }
    // Every change of route or size asks the server for the price (debounced; older answers are cancelled in the ViewModel).
    val p = pickup.resolved(); val d = dropoff.resolved()
    LaunchedEffect(p?.addressText, p?.latitude, d?.addressText, d?.latitude, size, online) {
        if (p != null && d != null && online) { kotlinx.coroutines.delay(500); vm.setPickup(p); vm.setDestination(d); vm.refreshEstimate() }
    }
    val chips = remember(saved) { orderedSaved(saved).map { a -> PlaceItem(a.id ?: a.addressText, a.name?.takeIf { it.isNotBlank() } ?: a.label.replaceFirstChar { c -> c.uppercase() }, a.addressText, if (a.label == "home") "home" else if (a.label == "work") "work" else "favorite") to Place(a.addressText, a.latitude, a.longitude, a.name?.takeIf { it.isNotBlank() } ?: a.label) } }
    BubuTheme {
        ParcelRequestContent(
            ParcelRequestUiState(
                pickup, dropoff, chips, name, phone, size, desc, appState.currentUser?.fullName.orEmpty(), appState.currentUser?.phone.orEmpty(),
                estimateLoading = st == "loading", estimateError = st == "error" && p != null && d != null, priceDzd = if (st == "ok" && p != null && d != null) price else null,
                pickupError = pickupErr, dropoffError = dropErr, nameError = nameErr, phoneError = phoneErr, booking = booking, bookFailed = failed, offline = !online,
                womenOption = WomenDriver.visible(gender, features.womenDriver), preferWomen = preferWomen, womenNotAllowed = womenRejected,
                activeCount = parcels.count { it.status !in setOf(ParcelStatus.DELIVERED, ParcelStatus.CANCELLED, ParcelStatus.FAILED) },
            ),
            ParcelRequestActions(
                onBack = { nav.popBackStack() }, onMyLocation = { askLocate() },
                onSavedPick = { dropoff.set(it) }, onName = { vm.setRecipientName(it); nameErr = false }, onPhone = { vm.setRecipientPhone(it); phoneErr = false },
                onSize = vm::setSize, onDescription = vm::setDescription, onRetryEstimate = { vm.refreshEstimate() },
                onMyParcels = { nav.navigate("my_parcels") },
                onPreferWomen = { rememberedWomen = it; memory.setPreferWomen(it); vm.clearWomenNotAllowed() },
                onSend = {
                    pickupErr = p == null; dropErr = d == null; nameErr = !BubuValidation.name(name); phoneErr = !BubuValidation.phone(phone)
                    if (!pickupErr && !dropErr && !nameErr && !phoneErr && p != null && d != null) { vm.setPickup(p); vm.setDestination(d); vm.book(preferWomen) { nav.navigate(Routes.PARCEL_PIN) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } } }
                },
            )
        )
    }
}

// ---- P46
@Composable
fun ParcelTrackingScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val parcel by vm.bookedParcel.collectAsState(); val tracking by vm.tracking.collectAsState(); val online by rememberOnline()
    val cancelling by vm.cancelling.collectAsState(); val scope = rememberCoroutineScope()
    LaunchedEffect(parcel?.id) { while (parcel != null) { vm.refreshTracking(); kotlinx.coroutines.delay(10_000L) } }
    val p = parcel
    val times = tracking?.events?.associate { it.stage to formatIsoDate(it.createdAt) }.orEmpty()
    BubuTheme {
        ParcelTrackingContent(
            if (p == null) ParcelTrackingUiState(loading = true, offline = !online) else ParcelTrackingUiState(
                stage = tracking?.currentStage ?: p.currentStage, stageTimes = times, pickup = p.pickup.displayName, dropoff = p.dropoff.displayName, recipient = p.recipientName, priceDzd = p.priceDzd,
                canCancel = p.status in setOf(ParcelStatus.CREATED, ParcelStatus.SEARCHING, ParcelStatus.MATCHED), pendingSync = p.syncState == SyncState.PENDING_SYNC,
                cancelled = p.status == ParcelStatus.CANCELLED, offline = !online, cancelling = cancelling),
            ParcelTrackingActions(
                onBack = { nav.popBackStack() }, onRefresh = { vm.refreshTracking() }, onShowPin = { nav.navigate(Routes.PARCEL_PIN) }, onSupport = { nav.navigate(Routes.SUPPORT) },
                onCancel = { p?.let { scope.launch { vm.setCancelling(true); val ok = vm.cancelParcel(it); vm.setCancelling(false); if (ok) nav.popBackStack() } } }
            )
        )
    }
}

// ---- P47
@Composable
fun ParcelPinScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val parcel by vm.bookedParcel.collectAsState(); val scope = rememberCoroutineScope()
    var entered by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var result by remember { mutableStateOf(PinResult.NONE) }
    val delivered = parcel?.isDelivered == true || result == PinResult.CONFIRMED
    // The creation response carries the PIN once; afterwards the owner re-fetches it (GET /parcels/:id/pin).
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val container = (ctx.applicationContext as dz.kherja.app.KherjaApp).container
    var fetchedPin by remember { mutableStateOf<String?>(null) }; var pinLoading by remember { mutableStateOf(false) }; var pinTry by remember { mutableStateOf(0) }
    val pin = parcel?.deliveryPin ?: fetchedPin
    LaunchedEffect(parcel?.id, pinTry) {
        val id = parcel?.id ?: return@LaunchedEffect
        if (parcel?.deliveryPin == null && !delivered) { pinLoading = true; fetchedPin = container.pinRepository.fetchPin(dz.kherja.app.data.repository.PinOrderType.PARCEL, id); pinLoading = false }
    }
    val copied = stringResource(R.string.v2_pin_copied)
    val shareText = pin?.let { stringResource(R.string.v2_pin_share_text, it) }
    BubuTheme {
        ParcelPinContent(
            ParcelPinUiState(
                pin, entered, busy, result, delivered,
                title = parcel?.id?.let { stringResource(R.string.gd_parcel_ref, it.takeLast(6).uppercase()) },
                subtitle = parcel?.let { listOfNotNull(it.dropoff.displayName.takeIf { d -> d.isNotBlank() }, dz.kherja.app.ui.glass.money(it.priceDzd)).joinToString(" • ") },
                pinLoading = pinLoading, pinLength = dz.kherja.app.data.repository.PinLogic.lengthFor(parcel?.pinLength, pin),
            ),
            ParcelPinActions(
                onCopy = { pin?.let { dz.kherja.app.ui.screens.safety.copyText(ctx, "PIN", it, copied) } },
                onShare = { shareText?.let { dz.kherja.app.ui.screens.safety.shareText(ctx, it) } },
                onRetryPin = { pinTry++ },
                onBack = { nav.popBackStack() }, onEntered = { entered = it; result = PinResult.NONE }, onTrack = { nav.navigate(Routes.PARCEL_TRACKING) { popUpTo(Routes.PARCEL_PIN) { inclusive = true } } },
                onConfirm = { scope.launch { busy = true; val ok = vm.confirmDelivery(entered); busy = false; result = if (ok) PinResult.CONFIRMED else if (vm.pinConfirmQueued) PinResult.QUEUED else PinResult.WRONG; if (ok) { vm.refreshTracking(); nav.navigate(Routes.PARCEL_DONE) } } },
                onDone = { nav.navigate(Routes.PARCEL_DONE) }
            )
        )
    }
}

// ---- P48
@Composable
fun ParcelDoneScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val parcel by vm.bookedParcel.collectAsState()
    BubuTheme {
        ParcelDoneContent(
            ParcelDoneUiState(parcel?.recipientName.orEmpty(), parcel?.priceDzd ?: 0.0, parcel?.deliveredAt?.let { formatIsoDate(it) }),
            ParcelDoneActions(onDone = { nav.navigate(Routes.PASSENGER_HOME) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } }, onDetails = { parcel?.let { nav.navigate("parcel_details/${it.id}") } })
        )
    }
}

// ---- P54
@Composable
fun ParcelDetailsScreenGlass(id: String, vm: ParcelViewModel, nav: NavController) {
    val parcels by vm.serverParcels.collectAsState(); val booked by vm.bookedParcel.collectAsState(); val cancelling by vm.cancelling.collectAsState()
    val scope = rememberCoroutineScope()
    var loadedError by remember { mutableStateOf(false) }
    LaunchedEffect(id) { if (parcels.none { it.id == id } && booked?.id != id) { loadedError = !vm.openParcel(id) } }
    val p = parcels.firstOrNull { it.id == id } ?: booked?.takeIf { it.id == id }
    BubuTheme {
        ParcelDetailsContent(
            if (p == null) ParcelDetailsUiState(loading = !loadedError, error = loadedError) else ParcelDetailsUiState(
                pickup = p.pickup.displayName, dropoff = p.dropoff.displayName, recipient = p.recipientName, recipientPhone = p.recipientPhone, size = p.size, weightKg = p.weightKg,
                description = p.description, priceDzd = p.priceDzd, statusText = parcelStatusText(p.status), status = parcelBadge(p.status), created = p.createdAt?.let { formatIsoDate(it) },
                canCancel = p.status in setOf(ParcelStatus.CREATED, ParcelStatus.SEARCHING, ParcelStatus.MATCHED), cancelling = cancelling),
            ParcelDetailsActions(
                onBack = { nav.popBackStack() }, onSupport = { nav.navigate(Routes.SUPPORT) }, onRetry = { loadedError = false; scope.launch { loadedError = !vm.openParcel(id) } },
                onTrack = { scope.launch { if (vm.openParcel(id)) nav.navigate(Routes.PARCEL_TRACKING) } },
                onCancel = { p?.let { scope.launch { vm.setCancelling(true); val ok = vm.cancelParcel(it); vm.setCancelling(false); if (ok) nav.popBackStack() } } }
            )
        )
    }
}
