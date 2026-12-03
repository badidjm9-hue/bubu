package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideOffer
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.glass.money
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.DriverOffersViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import kotlinx.coroutines.launch

// =====================================================================================================================
// Wiring layer for the glass ride screens: collects the EXISTING ViewModels' state and calls the stateless Content.
// =====================================================================================================================

private fun SavedAddress.toPlace() = Place(addressText, latitude, longitude, name?.takeIf { it.isNotBlank() } ?: label)

@Composable
private fun routeSummary(vm: PassengerViewModel, km: Double? = null, min: Int? = null): RouteSummary {
    val p by vm.pickup.collectAsState(); val d by vm.destination.collectAsState()
    return RouteSummary(p.displayName, d.displayName, km, min)
}

/** The estimate the server returned for the currently selected vehicle (null while offline — offline numbers are never shown). */
@Composable
private fun rememberEstimate(vm: PassengerViewModel): Triple<dz.kherja.app.data.model.FareEstimate?, Boolean, Boolean> {
    val estimates by vm.estimates.collectAsState(); val phase by vm.phase.collectAsState(); val veh by vm.vehicleType.collectAsState()
    val online by rememberOnline()
    val loading = phase == PassengerViewModel.BookingPhase.ESTIMATING
    val est = if (online) estimates.firstOrNull { it.vehicleType == veh } else null
    return Triple(est, loading, !online)
}

// ---- P15
@Composable
fun RideServiceScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val online by rememberOnline()
    BubuTheme {
        RideServiceContent(
            RideServiceUiState(offline = !online),
            RideServiceActions(
                onBack = { nav.popBackStack() },
                onCar = { vm.setVehicleType(VehicleType.CAR); nav.navigate(Routes.RIDE_PICKUP) },
                onMoto = { vm.setVehicleType(VehicleType.MOTORCYCLE); nav.navigate(Routes.RIDE_PICKUP) },
                onOfflineSms = { nav.navigate(Routes.OFFLINE_REQUEST) },
            )
        )
    }
}

// ---- P16 / P17
@Composable
fun LocationPickerScreenGlass(kind: LocationKind, vm: PassengerViewModel, savedVm: SavedPlacesViewModel?, nav: NavController) {
    val current by (if (kind == LocationKind.PICKUP) vm.pickup else vm.destination).collectAsState()
    var query by remember { mutableStateOf(current.displayName) }
    var showError by remember { mutableStateOf(false) }
    val online by rememberOnline()
    val saved by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SavedAddress>()) }).collectAsState()
    val loading by (savedVm?.loading ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    val failed by (savedVm?.loadFailed ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    LaunchedEffect(Unit) { savedVm?.refresh() }
    val byId = remember(saved) { saved.associateBy { it.id ?: it.addressText } }
    val popular = remember { Place.savedPlaces.map { PlaceItem("pop_" + it.displayName, it.displayName, it.addressText) } }
    val popularById = remember { Place.savedPlaces.associateBy { "pop_" + it.displayName } }
    fun choose(place: Place) {
        if (kind == LocationKind.PICKUP) { vm.setPickup(place); nav.navigate(Routes.RIDE_DESTINATION) }
        else { vm.setDestination(place); vm.estimateFare(); nav.navigate(Routes.RIDE_ROUTE) }
    }
    BubuTheme {
        LocationPickerContent(
            LocationPickerUiState(
                kind = kind, query = query, saved = saved.map { PlaceItem(it.id ?: it.addressText, it.name?.takeIf { n -> n.isNotBlank() } ?: it.label.replaceFirstChar { c -> c.uppercase() }, it.addressText, if (it.label == "home") "home" else if (it.label == "work") "business" else "favorites") },
                popular = popular, loadingSaved = loading, savedError = failed, validationError = showError, offline = !online
            ),
            LocationPickerActions(
                onBack = { nav.popBackStack() },
                onQuery = { query = it; showError = false },
                onPick = { item -> (byId[item.id]?.toPlace() ?: popularById[item.id])?.let(::choose) },
                onConfirmTyped = {
                    if (query.isBlank()) showError = true
                    else choose(Place(addressText = query.trim(), latitude = current.latitude.takeIf { query.trim() == current.addressText || query.trim() == current.displayName }, longitude = current.longitude.takeIf { query.trim() == current.addressText || query.trim() == current.displayName }))
                },
                onRetrySaved = { savedVm?.refresh() },
                onManageSaved = { nav.navigate(Routes.SAVED_PLACES) },
            )
        )
    }
}

// ---- P18
@Composable
fun RoutePreviewScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val (est, loading, offline) = rememberEstimate(vm)
    LaunchedEffect(Unit) { vm.estimateFare() }
    BubuTheme {
        RoutePreviewContent(
            RoutePreviewUiState(routeSummary(vm, est?.distanceKm, est?.durationMinutes ?: est?.etaMinutes), loading = loading && est == null, offline = offline),
            RoutePreviewActions(onBack = { nav.popBackStack() }, onContinue = { nav.navigate(Routes.RIDE_VEHICLE) },
                onEditPickup = { nav.navigate(Routes.RIDE_PICKUP) }, onEditDropoff = { nav.navigate(Routes.RIDE_DESTINATION) }),
            liveMap = liveMapFor(vm)
        )
    }
}

@Composable
private fun liveMapFor(vm: PassengerViewModel): (@Composable (androidx.compose.ui.Modifier) -> Unit) {
    val p by vm.pickup.collectAsState(); val d by vm.destination.collectAsState()
    return { m -> dz.kherja.app.ui.shared.KherjaMap(modifier = m, pickup = p, dropoff = d) }
}

// ---- P19
@Composable
fun VehicleSelectionScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val estimates by vm.estimates.collectAsState(); val phase by vm.phase.collectAsState(); val veh by vm.vehicleType.collectAsState()
    val online by rememberOnline()
    LaunchedEffect(Unit) { vm.estimateFare() }
    val loading = phase == PassengerViewModel.BookingPhase.ESTIMATING
    val options = if (!online) emptyList() else listOf(VehicleType.CAR, VehicleType.MOTORCYCLE).mapNotNull { t ->
        estimates.firstOrNull { it.vehicleType == t }?.let { VehicleOption(t, it.fareDzd, it.etaMinutes) }
    }
    val first = estimates.firstOrNull()
    BubuTheme {
        VehicleSelectionContent(
            VehicleSelectionUiState(routeSummary(vm, first?.distanceKm, first?.durationMinutes), options, veh, loading = loading && options.isEmpty(),
                error = !loading && options.isEmpty(), offline = !online),
            VehicleSelectionActions(onBack = { nav.popBackStack() }, onSelect = { vm.setVehicleType(it) }, onContinue = { nav.navigate(Routes.RIDE_FARE) }, onRetry = { vm.estimateFare() })
        )
    }
}

// ---- P20
@Composable
fun FareProposalScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val (est, loading, offline) = rememberEstimate(vm)
    val veh by vm.vehicleType.collectAsState()
    var proposed by remember { mutableStateOf<Double?>(null) }
    var submitting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val estimate = est?.fareDzd
    // The stepper starts at the SERVER estimate (never an app-computed number).
    LaunchedEffect(estimate) { if (estimate != null && proposed == null) proposed = FareStepper.clamp(estimate, estimate).toDouble() }
    val ride by vm.currentRide.collectAsState()
    BubuTheme {
        FareProposalContent(
            FareProposalUiState(routeSummary(vm, est?.distanceKm, est?.durationMinutes ?: est?.etaMinutes), veh, estimate, proposed ?: estimate ?: 0.0, loadingEstimate = loading && estimate == null, submitting = submitting, error = failed,
                etaMinutes = est?.etaMinutes, offline = offline),
            FareProposalActions(
                onBack = { nav.popBackStack() },
                onMinus = { estimate?.let { e -> proposed = FareStepper.step(proposed ?: e, false, e).toDouble() } },
                onPlus = { estimate?.let { e -> proposed = FareStepper.step(proposed ?: e, true, e).toDouble() } },
                onEditRoute = { nav.navigate(Routes.RIDE_PICKUP) },
                onVehicle = { v -> if (v != veh) { vm.setVehicleType(v); proposed = null; vm.estimateFare() } },
                onRequest = {
                    val p = proposed ?: return@FareProposalActions
                    submitting = true; failed = false
                    vm.bookRide(PaymentMethod.CASH, p) {
                        submitting = false
                        if (vm.currentRide.value?.syncState == SyncState.SYNC_FAILED) failed = true
                        nav.navigate(Routes.FINDING_DRIVER)
                    }
                }
            ),
            liveMap = liveMapFor(vm)
        )
    }
}

// ---- P21 / P22 : searching + offers (multi-driver threads + the legacy single-offer flow); auto-continues once agreed
@Composable
fun RideSearchScreenGlass(vm: PassengerViewModel, negotiationVm: NegotiationViewModel, driverOffersVm: DriverOffersViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val offers by negotiationVm.offers.collectAsState()
    val agreed by negotiationVm.agreedRide.collectAsState()
    val message by negotiationVm.message.collectAsState()
    val threads by driverOffersVm.threads.collectAsState()
    val busyThreads by driverOffersVm.busyThreads.collectAsState()
    val threadRideStatus by driverOffersVm.rideStatus.collectAsState()
    val agreedThread by driverOffersVm.agreedRide.collectAsState()
    val threadMsg by driverOffersVm.message.collectAsState()
    val online by rememberOnline()
    val r = ride
    var busyOffer by remember { mutableStateOf(false) }
    var counterId by remember { mutableStateOf<String?>(null) }
    var counterDzd by remember { mutableStateOf(0.0) }
    val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000L) } }
    LaunchedEffect(r?.id) { if (r != null && r.syncState != SyncState.PENDING_SYNC && r.syncState != SyncState.SYNC_FAILED) negotiationVm.pollOffers(r.id) }
    LaunchedEffect(r?.id) { if (r != null && r.syncState != SyncState.PENDING_SYNC && r.syncState != SyncState.SYNC_FAILED) driverOffersVm.poll(r.id) }
    // Also refresh the ride itself so a driver's acceptance (status change) is noticed.
    LaunchedEffect(r?.id) { while (r != null) { vm.refreshActiveTrip(); kotlinx.coroutines.delay(6_000L) } }
    LaunchedEffect(agreed, agreedThread, threadRideStatus, r?.status) {
        val moved = agreed != null || agreedThread != null || threadRideStatus == "accepted" ||
            r?.status in setOf(RideStatus.ACCEPTED, RideStatus.MATCHED, RideStatus.DRIVER_EN_ROUTE, RideStatus.ARRIVED, RideStatus.IN_PROGRESS)
        if (moved) {
            agreed?.let { vm.adoptRide(it) }; agreedThread?.let { vm.adoptRide(it) }
            negotiationVm.clearAgreed(); driverOffersVm.clearAgreed()
            nav.navigate(Routes.ACTIVE_TRIP) { popUpTo(Routes.FINDING_DRIVER) { inclusive = true } }
        }
    }
    LaunchedEffect(message) { if (message != null) busyOffer = false }
    val pending = offers.filter { it.status == "pending" }
    val threadItems = threads.map { OfferMapping.toItem(it, now, it.id in busyThreads) }
    val legacyItems = pending.map { OfferItem(it.id, it.priceDzd, it.isCounterOffer) }
    val items = if (threadItems.isNotEmpty()) threadItems else legacyItems
    val anyOpen = items.any { it.status == "pending" }
    val phase = when {
        r == null -> SearchPhase.SEARCHING
        r.syncState == SyncState.SYNC_FAILED -> SearchPhase.SYNC_FAILED
        r.syncState == SyncState.PENDING_SYNC -> SearchPhase.PENDING_SYNC
        r.status == RideStatus.NO_DRIVER_FOUND -> SearchPhase.NO_DRIVER
        busyOffer -> SearchPhase.ACCEPTING
        items.isNotEmpty() && (anyOpen || threadItems.isNotEmpty()) -> SearchPhase.OFFERS
        else -> SearchPhase.SEARCHING
    }
    val summary = RouteSummary(r?.pickup?.displayName.orEmpty(), r?.dropoff?.displayName.orEmpty())
    val proposed = r?.proposedFare ?: r?.fareDzd ?: 0.0
    val counterItem = items.firstOrNull { it.id == counterId }
    val key = when { threadMsg == "bounds" -> "bounds"; threadMsg == "stale" -> null; threadMsg != null -> "failed"; message == "failed" -> "failed"; else -> null }
    BubuTheme {
        RideSearchContent(
            RideSearchUiState(phase, summary, r?.vehicleType ?: VehicleType.CAR, proposed, items, !online, key, counterFor = counterItem, counterDzd = counterDzd),
            RideSearchActions(
                onBack = { nav.popBackStack() },
                onCancel = { nav.navigate(Routes.RIDE_CANCEL) },
                onOpenOffer = { if (threadItems.isEmpty()) nav.navigate("counter_offer/${it.id}") },
                onAccept = { o ->
                    r?.let { rr ->
                        threads.firstOrNull { it.id == o.id }?.let { driverOffersVm.accept(rr.id, it) }
                            ?: offers.firstOrNull { it.id == o.id }?.let { busyOffer = true; negotiationVm.acceptOffer(rr.id, it) }
                    }
                },
                onDecline = { o ->
                    r?.let { rr ->
                        threads.firstOrNull { it.id == o.id }?.let { driverOffersVm.reject(rr.id, it) }
                            ?: offers.firstOrNull { it.id == o.id }?.let { negotiationVm.declineOffer(rr.id, it) }
                    }
                },
                onCounter = { o -> if (threads.any { it.id == o.id }) { counterId = o.id; counterDzd = FareStepper.clamp(o.priceDzd, proposed).toDouble() } },
                onCounterMinus = { counterDzd = FareStepper.step(counterDzd, false, proposed).toDouble() },
                onCounterPlus = { counterDzd = FareStepper.step(counterDzd, true, proposed).toDouble() },
                onCounterSend = { r?.let { rr -> threads.firstOrNull { it.id == counterId }?.let { driverOffersVm.counter(rr.id, it, counterDzd) } }; counterId = null },
                onCounterDismiss = { counterId = null },
                onRetry = { r?.let { vm.bookRide(paymentMethod = it.paymentMethod, proposedFare = it.proposedFare) } ?: nav.popBackStack() },
            )
        )
    }
}

// ---- P23
@Composable
fun CounterOfferScreenGlass(offerId: String, vm: PassengerViewModel, negotiationVm: NegotiationViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val offers by negotiationVm.offers.collectAsState()
    val agreed by negotiationVm.agreedRide.collectAsState()
    val message by negotiationVm.message.collectAsState()
    var busy by remember { mutableStateOf(false) }
    val offer: RideOffer? = offers.firstOrNull { it.id == offerId }
    LaunchedEffect(agreed) { if (agreed != null) { agreed?.let { vm.adoptRide(it) }; negotiationVm.clearAgreed(); nav.navigate(Routes.ACTIVE_TRIP) { popUpTo(Routes.FINDING_DRIVER) { inclusive = true } } } }
    LaunchedEffect(message) { if (message == "declined") nav.popBackStack(); if (message != null) busy = false }
    val r = ride
    BubuTheme {
        if (offer == null || r == null) {
            CounterOfferResponseContent(
                CounterOfferUiState(OfferItem(offerId, 0.0, true), 0.0, RouteSummary("", ""), error = true), CounterOfferActions(onBack = { nav.popBackStack() }, onDecline = { nav.popBackStack() })
            )
        } else {
            CounterOfferResponseContent(
                CounterOfferUiState(OfferItem(offer.id, offer.priceDzd, offer.isCounterOffer), r.proposedFare ?: r.fareDzd, RouteSummary(r.pickup.displayName, r.dropoff.displayName), busy, message == "failed"),
                CounterOfferActions(onBack = { nav.popBackStack() }, onAccept = { busy = true; negotiationVm.acceptOffer(r.id, offer) }, onDecline = { busy = true; negotiationVm.declineOffer(r.id, offer) })
            )
        }
    }
}

// ---- P24-P28
@Composable
fun ActiveTripScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val paymentConfirmed by vm.paymentConfirmed.collectAsState()
    val online by rememberOnline()
    val context = LocalContext.current
    var paying by remember { mutableStateOf(false) }
    var payFailed by remember { mutableStateOf(false) }
    LaunchedEffect(ride?.id) { while (true) { vm.refreshActiveTrip(); kotlinx.coroutines.delay(8_000L) } }
    val r = ride
    if (r == null) {
        BubuTheme {
            ActiveTripContent(
                ActiveTripUiState(TripPhase.FOUND, null, "", "", fareDzd = 0.0, loading = true, offline = !online),
                ActiveTripActions(onBack = { nav.popBackStack() })
            )
        }
        return
    }
    val phase = TripLogic.phaseOf(r)
    val driver = TripLogic.driverInfo(r.driver)
    val shareLabel = stringResource(R.string.gp_share_ride)
    val shareBody = stringResource(R.string.gp_share_body, r.pickup.displayName, r.dropoff.displayName, driver?.name.orEmpty(), driver?.plate.orEmpty())
    BubuTheme {
        ActiveTripContent(
            ActiveTripUiState(
                phase, driver, r.pickup.displayName, r.dropoff.displayName, r.etaMinutes, r.fareDzd,
                TripLogic.progress(phase, r.etaMinutes, r.durationMinutes), r.vehicleType, paying, payFailed, paymentConfirmed, !online,
                distanceKm = r.distanceKm, durationMin = r.durationMinutes,
            ),
            ActiveTripActions(
                onBack = { nav.navigate(Routes.PASSENGER_HOME) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } },
                onSupport = { nav.navigate(Routes.SUPPORT) },
                onCall = { dialPhone(context, driver?.phone) },
                onMessage = { smsPhone(context, driver?.phone) },
                onShare = { shareText(context, shareBody, shareLabel) },
                onCancel = { nav.navigate(Routes.RIDE_CANCEL) },
                onConfirmCash = { paying = true; payFailed = false; vm.confirmCashPayment { ok -> paying = false; payFailed = !ok } },
                onRate = { nav.navigate(Routes.RIDE_RATING) },
                onReceipt = { nav.navigate(Routes.RIDE_RECEIPT) },
                onHome = { vm.finishRide(); nav.navigate(Routes.PASSENGER_HOME) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } },
            )
        )
    }
}

// ---- P29
@Composable
fun RideRatingScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    var stars by remember { mutableStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(setOf<String>()) }
    var submitting by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var submitted by remember { mutableStateOf(false) }
    val tagLabels = listOf(stringResource(R.string.gp_tag_friendly), stringResource(R.string.gp_tag_clean), stringResource(R.string.gp_tag_safe), stringResource(R.string.gp_tag_ontime))
    val name = ride?.driver?.user?.fullName ?: stringResource(R.string.gp_driver)
    BubuTheme {
        RideRatingContent(
            RatingUiState(name, stars, tagLabels, tags, comment, submitting, err, submitted, subtitle = ride?.let { listOfNotNull(TripLogic.driverInfo(it.driver)?.vehicle, money(it.fareDzd)).joinToString(" • ") }),
            RatingActions(
                onStars = { stars = it }, onTag = { t -> tags = if (t in tags) tags - t else tags + t }, onComment = { comment = it },
                onSubmit = {
                    submitting = true; err = null
                    val full = (tags.toList() + comment.trim()).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null }
                    vm.submitRating(stars, full) { ok -> submitting = false; if (ok) submitted = true else err = vm.errorMessage.value ?: "error" }
                },
                onSkip = { nav.navigate(Routes.RIDE_RECEIPT) { popUpTo(Routes.RIDE_RATING) { inclusive = true } } },
                onDone = { nav.navigate(Routes.RIDE_RECEIPT) { popUpTo(Routes.RIDE_RATING) { inclusive = true } } },
            )
        )
    }
}

// ---- P30
@Composable
fun RideReceiptScreenGlass(vm: PassengerViewModel, nav: NavController) {
    val receipt by vm.receipt.collectAsState()
    val state by vm.receiptState.collectAsState()
    val ride by vm.currentRide.collectAsState()
    val context = LocalContext.current
    LaunchedEffect(Unit) { vm.loadReceipt() }
    val r = ride
    val rec = receipt
    val ui = when (state) {
        "loading", "idle" -> ReceiptUiState(loading = true)
        "none" -> ReceiptUiState(notAvailable = true)
        "error" -> ReceiptUiState(error = true)
        else -> ReceiptUiState(
            receiptNumber = rec?.receiptNumber, date = dz.kherja.app.ui.shared.formatIsoDate(rec?.issuedAt ?: rec?.payment?.createdAt), pickup = r?.pickup?.displayName.orEmpty(), dropoff = r?.dropoff?.displayName.orEmpty(),
            driverName = r?.driver?.user?.fullName, vehicle = TripLogic.driverInfo(r?.driver)?.let { listOfNotNull(it.vehicle, it.plate).joinToString(" · ") }?.ifBlank { null },
            fareDzd = rec?.payment?.amountDzd ?: r?.fareDzd ?: 0.0, paymentStatusPaid = rec?.payment?.status == dz.kherja.app.data.model.PaymentStatus.PAID, distanceKm = r?.distanceKm,
        )
    }
    val shareLabel = stringResource(R.string.gp_receipt_share)
    val shareBody = stringResource(R.string.gp_receipt_share_body, ui.receiptNumber ?: "", ui.pickup, ui.dropoff, money(ui.fareDzd))
    BubuTheme {
        RideReceiptContent(ui, ReceiptActions(
            onBack = { nav.popBackStack() }, onShare = { shareText(context, shareBody, shareLabel) },
            onDone = { vm.finishRide(); nav.navigate(Routes.PASSENGER_HOME) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } },
            onRetry = { vm.loadReceipt() }, onSupport = { nav.navigate(Routes.SUPPORT) }
        ))
    }
}

// ---- P31
@Composable
fun CancelRideScreenGlass(vm: PassengerViewModel, nav: NavController) {
    var selected by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val reasons = listOf(
        "changed_plans" to stringResource(R.string.gp_cancel_r_plans), "driver_far" to stringResource(R.string.gp_cancel_r_far),
        "found_other_ride" to stringResource(R.string.gp_cancel_r_other_ride), "wrong_pickup" to stringResource(R.string.gp_cancel_r_pickup),
        "price" to stringResource(R.string.gp_cancel_r_price),
    )
    BubuTheme {
        CancelRideContent(
            CancelRideUiState(reasons, selected, busy),
            CancelRideActions(
                onBack = { nav.popBackStack() }, onKeep = { nav.popBackStack() }, onSelect = { selected = it },
                onConfirm = { busy = true; vm.cancelRide(selected ?: "changed_plans") { nav.navigate(Routes.PASSENGER_HOME) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } } }
            )
        )
    }
}
