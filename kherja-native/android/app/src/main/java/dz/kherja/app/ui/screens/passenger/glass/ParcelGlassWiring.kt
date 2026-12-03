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

// ---- P40
@Composable
fun ParcelHomeScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val parcels by vm.serverParcels.collectAsState(); val online by rememberOnline()
    LaunchedEffect(Unit) { vm.refreshParcels() }
    BubuTheme {
        ParcelHomeContent(
            ParcelHomeUiState(parcels.count { it.status !in setOf(ParcelStatus.DELIVERED, ParcelStatus.CANCELLED, ParcelStatus.FAILED) }, !online),
            ParcelHomeActions(onBack = { nav.popBackStack() }, onSend = { vm.resetForm(); nav.navigate(Routes.PARCEL_PACKAGE) }, onMyParcels = { nav.navigate(Routes.ACTIVITY) })
        )
    }
}

// ---- P41
@Composable
fun ParcelPackageScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val pickup by vm.pickup.collectAsState(); val dest by vm.destination.collectAsState()
    val size by vm.size.collectAsState(); val weight by vm.weightKg.collectAsState(); val desc by vm.description.collectAsState()
    var p by remember { mutableStateOf(pickup.displayName) }; var d by remember { mutableStateOf(dest.displayName) }
    var pe by remember { mutableStateOf(false) }; var de by remember { mutableStateOf(false) }
    fun same(place: Place, t: String) = t.trim() == place.displayName || t.trim() == place.addressText
    BubuTheme {
        ParcelPackageContent(
            ParcelPackageUiState(p, d, size, weight.toDouble(), desc, pe, de),
            ParcelPackageActions(
                onBack = { nav.popBackStack() }, onPickup = { p = it; pe = false }, onDropoff = { d = it; de = false }, onSize = { vm.setSize(it) },
                onWeightMinus = { vm.setWeightKg((Math.round((weight - 0.5f) * 10) / 10f)) }, onWeightPlus = { vm.setWeightKg((Math.round((weight + 0.5f) * 10) / 10f)) },
                onDescription = { vm.setDescription(it) },
                onNext = {
                    pe = p.isBlank(); de = d.isBlank()
                    if (!pe && !de) {
                        if (!same(pickup, p)) vm.setPickup(Place(addressText = p.trim())); if (!same(dest, d)) vm.setDestination(Place(addressText = d.trim()))
                        nav.navigate(Routes.PARCEL_SENDER)
                    }
                }
            )
        )
    }
}

// ---- P42
@Composable
fun ParcelSenderScreenGlass(vm: ParcelViewModel, appState: AppState, nav: NavController) {
    val pickup by vm.pickup.collectAsState()
    BubuTheme {
        ParcelSenderContent(
            ParcelSenderUiState(appState.currentUser?.fullName.orEmpty(), appState.currentUser?.phone.orEmpty(), pickup.displayName),
            ParcelSenderActions(onBack = { nav.popBackStack() }, onNext = { nav.navigate(Routes.PARCEL_RECIPIENT) }, onEditPickup = { nav.popBackStack() })
        )
    }
}

// ---- P43
@Composable
fun ParcelRecipientScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val name by vm.recipientName.collectAsState(); val phone by vm.recipientPhone.collectAsState()
    var ne by remember { mutableStateOf(false) }; var pe by remember { mutableStateOf(false) }
    BubuTheme {
        ParcelRecipientContent(
            ParcelRecipientUiState(name, phone, ne, pe),
            ParcelRecipientActions(
                onBack = { nav.popBackStack() }, onName = { vm.setRecipientName(it); ne = false }, onPhone = { vm.setRecipientPhone(it); pe = false },
                onNext = {
                    ne = !BubuValidation.name(name); pe = !BubuValidation.phone(phone)
                    if (!ne && !pe) { vm.refreshEstimate(); nav.navigate(Routes.PARCEL_PRICE) }
                }
            )
        )
    }
}

// ---- P44
@Composable
fun ParcelPriceScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val st by vm.estimateState.collectAsState(); val price by vm.estimatedPriceDzd.collectAsState()
    val pickup by vm.pickup.collectAsState(); val dest by vm.destination.collectAsState()
    val size by vm.size.collectAsState(); val weight by vm.weightKg.collectAsState(); val online by rememberOnline()
    LaunchedEffect(Unit) { if (st == "idle") vm.refreshEstimate() }
    BubuTheme {
        ParcelPriceContent(
            ParcelPriceUiState(pickup.displayName, dest.displayName, size, weight.toDouble(), loading = st == "loading" || st == "idle", error = st == "error", priceDzd = if (st == "ok") price else null, offline = !online),
            ParcelPriceActions(onBack = { nav.popBackStack() }, onNext = { nav.navigate(Routes.PARCEL_CONFIRM) }, onRetry = { vm.refreshEstimate() })
        )
    }
}

// ---- P45
@Composable
fun ParcelConfirmScreenGlass(vm: ParcelViewModel, nav: NavController) {
    val pickup by vm.pickup.collectAsState(); val dest by vm.destination.collectAsState()
    val name by vm.recipientName.collectAsState(); val phone by vm.recipientPhone.collectAsState()
    val size by vm.size.collectAsState(); val weight by vm.weightKg.collectAsState(); val price by vm.estimatedPriceDzd.collectAsState()
    val booking by vm.booking.collectAsState(); val failed by vm.bookFailed.collectAsState(); val online by rememberOnline()
    BubuTheme {
        ParcelConfirmContent(
            ParcelConfirmUiState(pickup.displayName, dest.displayName, name, phone, size, weight.toDouble(), price, booking, failed, !online),
            ParcelConfirmActions(onBack = { nav.popBackStack() }, onEdit = { nav.popBackStack(Routes.PARCEL_PACKAGE, false) }, onConfirm = { vm.book { nav.navigate(Routes.PARCEL_PIN) } })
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
    BubuTheme {
        ParcelPinContent(
            ParcelPinUiState(parcel?.deliveryPin, entered, busy, result, delivered),
            ParcelPinActions(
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
