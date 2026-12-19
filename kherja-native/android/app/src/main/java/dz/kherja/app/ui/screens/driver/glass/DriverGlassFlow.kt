package dz.kherja.app.ui.screens.driver.glass

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import dz.kherja.app.KherjaApp
import dz.kherja.app.R
import dz.kherja.app.data.model.*
import dz.kherja.app.data.repository.DResult
import dz.kherja.app.data.repository.DriverWorkRepository
import dz.kherja.app.data.repository.ProofPrep
import dz.kherja.app.data.repository.SubmitState
import dz.kherja.app.ui.viewmodel.CommissionPayViewModel
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.viewmodel.ActiveJob
import dz.kherja.app.ui.viewmodel.DriverGlassViewModel
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import dz.kherja.app.viewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object DR {
    const val HOME = "gd_home"; const val TRIPS = "gd_trips"; const val EARN = "gd_earn"; const val PROFILE = "gd_profile"
    const val QUEUE = "gd_queue/{mode}"; const val REQ = "gd_req"; const val NEGO = "gd_nego/{rideId}"
    const val TRIP = "gd_trip"; const val DONE = "gd_done"; const val SUMMARY = "gd_summary"
    const val DELIV = "gd_deliv"; const val PIN = "gd_pin"; const val DELIVDONE = "gd_delivdone"
    const val COMM = "gd_comm"; const val OVERDUE = "gd_overdue"; const val PAYM = "gd_paym"; const val PAYI = "gd_payi"; const val PAYF = "gd_payf"; const val PAYD = "gd_payd/{id}"; const val RCPT = "gd_rcpt/{kind}/{id}"; const val SETTLE = "gd_settle"
    const val SCHED = "gd_sched/{tab}"; const val NOTIFS = "gd_notifs"; fun sched(tab: Int) = "gd_sched/$tab"
    const val WALLET = "gd_wallet"; const val TOPUP = "gd_topup"; const val TOPUPS = "gd_topups"; const val TXNS = "gd_txns"; const val ACCESS = "gd_access"; const val PROFEDIT = "gd_profedit"
    const val WITHDRAW = "gd_withdraw"; const val VEHICLE = "gd_vehicle"; const val VEHEDIT = "gd_vehedit"; const val SUPPORT = "gd_support"; const val SECURITY = "gd_security"
    fun payd(id: String) = "gd_payd/$id"; fun rcpt(kind: String, id: String) = "gd_rcpt/$kind/$id"
    fun queue(mode: String) = "gd_queue/$mode"
    fun nego(rideId: String) = "gd_nego/$rideId"
    val tabs = setOf(HOME, TRIPS, EARN, PROFILE)
}

/** Cross-route selections of the driver flow (kept in memory only; everything shown is re-read from the API). */
private class FlowState {
    var selected by mutableStateOf<DriverRequest?>(null)
    var selectedFood by mutableStateOf<FoodOrder?>(null)
    var completed by mutableStateOf<DriverCompletedUi?>(null)
    var summary by mutableStateOf<DriverCompletedUi?>(null)
    var payMethod by mutableStateOf<String?>(null)
    /** Week being paid; null = the oldest week that still has something payable. */
    var paySettlementId by mutableStateOf<String?>(null)
    var doneAmount by mutableStateOf<Double?>(null)
}

private class Ctx(
    val appState: AppState, val driverVm: DriverViewModel, val gvm: DriverGlassViewModel, val settingsVm: SettingsViewModel,
    val outer: NavController, val nav: NavController, val st: FlowState, val pvm: CommissionPayViewModel, val wvm: dz.kherja.app.ui.viewmodel.WalletViewModel, val online: Boolean, val toggle: () -> Unit, val work: DriverWorkRepository,
    val caps: dz.kherja.app.data.api.Capabilities = dz.kherja.app.data.api.Capabilities(),
)

private fun NavController.goTab(route: String) = navigate(route) { popUpTo(DR.HOME) { inclusive = false }; launchSingleTop = true }

/** The glass driver app: Home · My Trips · Earnings · Profile with every driver screen D01–D76 behind it. */
@Composable
fun DriverGlassFlow(appState: AppState, driverVm: DriverViewModel, settingsVm: SettingsViewModel, outer: NavController) {
    val context = LocalContext.current
    val container = (context.applicationContext as KherjaApp).container
    val work = remember { DriverWorkRepository(context.applicationContext, container.api, container.networkMonitor) }
    driverVm.work = work
    val gvm: DriverGlassViewModel = viewModel(factory = viewModelFactory { DriverGlassViewModel(work, container.pinRepository, dz.kherja.app.ui.viewmodel.ActiveJobStore(context.applicationContext.getSharedPreferences("bubu_driver_job", android.content.Context.MODE_PRIVATE))) })
    val pvm: CommissionPayViewModel = viewModel(factory = viewModelFactory {
        CommissionPayViewModel(work, FormDraftStore(PrefsDraftStorage(context.applicationContext.getSharedPreferences("bubu_commission_drafts", android.content.Context.MODE_PRIVATE))), { u -> ProofPrep.fromUri(context.applicationContext, u) })
    })
    val wvm: dz.kherja.app.ui.viewmodel.WalletViewModel = viewModel(factory = viewModelFactory { dz.kherja.app.ui.viewmodel.WalletViewModel(dz.kherja.app.data.repository.WalletRepository(container.api, work)) })
    val nav = rememberNavController()
    val st = remember { FlowState() }
    val online by container.networkMonitor.isOnline.collectAsState()
    val isOnline by driverVm.isOnline.collectAsState()

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { g ->
        if (g[Manifest.permission.ACCESS_FINE_LOCATION] == true || g[Manifest.permission.ACCESS_COARSE_LOCATION] == true) driverVm.toggleOnline()
    }
    val toggle = {
        val has = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        // Never pretend to be online without a connection: the server (and the passengers) would not know.
        if (!isOnline && !container.networkMonitor.isOnline.value) driverVm.reportOnlineNeedsNetwork()
        else if (isOnline || has) driverVm.toggleOnline() else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val caps by container.capabilities.capabilities.collectAsState()
    val c = Ctx(appState, driverVm, gvm, settingsVm, outer, nav, st, pvm, wvm, online, toggle, work, caps)

    LaunchedEffect(Unit) { driverVm.refresh(); gvm.loadDashboard(); driverVm.restoreActiveTrip(); gvm.restoreActiveJob(); gvm.warmUpOffline() }
    // Connection drops while online -> "connection lost" state; reconnect -> newest buffered position is sent and the server state re-read.
    LaunchedEffect(online) { driverVm.onConnectivity(online) }
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (pendingLink) {
            is DeepLink.Ride -> { appState.consumeDeepLink(); nav.navigate(DR.TRIP) { launchSingleTop = true } }
            is DeepLink.Parcel -> { appState.consumeDeepLink(); nav.navigate(DR.queue("deliveries")) { launchSingleTop = true } }
            is DeepLink.Commission -> { appState.consumeDeepLink(); nav.navigate(DR.WALLET) { launchSingleTop = true } }
            else -> Unit
        }
    }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val selectedTab = when (route) { DR.TRIPS -> DriverTab.TRIPS; DR.EARN -> DriverTab.EARNINGS; DR.PROFILE -> DriverTab.PROFILE; else -> DriverTab.HOME }
    var navPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val navHeight = if (navPx > 0) with(density) { navPx.toDp() } else null
    androidx.compose.runtime.CompositionLocalProvider(dz.kherja.app.ui.glass.LocalBubuNavHeight provides navHeight) {
    Box(Modifier) {
        val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
        NavHost(nav, startDestination = DR.HOME, enterTransition = { motion.pageEnter() }, exitTransition = { motion.pageExit() }, popEnterTransition = { motion.pageEnter() }, popExitTransition = { motion.pageExit() }) {
            composable(DR.HOME) { HomeRoute(c) }
            composable(DR.TRIPS) { TripsRoute(c) }
            composable(DR.EARN) { EarningsRoute(c) }
            composable(DR.PROFILE) { ProfileRoute(c) }
            composable(DR.QUEUE, arguments = listOf(navArgument("mode") { type = NavType.StringType })) { QueueRoute(c, it.arguments?.getString("mode") ?: "rides") }
            composable(DR.REQ) { RequestRoute(c) }
            composable(DR.NEGO, arguments = listOf(navArgument("rideId") { type = NavType.StringType })) { NegoRoute(c, it.arguments?.getString("rideId") ?: "") }
            composable(DR.TRIP) { TripRoute(c) }
            composable(DR.DONE) { DoneRoute(c) }
            composable(DR.SUMMARY) { SummaryRoute(c) }
            composable(DR.DELIV) { DeliveryRoute(c) }
            composable(DR.PIN) { PinRoute(c) }
            composable(DR.SCHED, arguments = listOf(navArgument("tab") { type = NavType.IntType })) { SchedRoute(c, it.arguments?.getInt("tab") ?: 0) }
            composable(DR.NOTIFS) { DriverNotifsRoute(c) }
            // SOS + emergency contacts (CONTRACTS_V2 §2).
            composable(Routes.SOS, arguments = listOf(navArgument("rideId") { type = NavType.StringType; defaultValue = "" }, navArgument("tripId") { type = NavType.StringType; defaultValue = "" })) { e ->
                dz.kherja.app.ui.screens.safety.SosRoute(container, e.arguments?.getString("rideId")?.ifBlank { null }, e.arguments?.getString("tripId")?.ifBlank { null }, nav)
            }
            composable(Routes.EMERGENCY_CONTACTS) { dz.kherja.app.ui.screens.safety.EmergencyContactsRoute(container, nav) }
            // BUBU Mesh (m02–m06, mesh agent). Live requests accepted online continue in the normal trip screen.
            dz.kherja.app.ui.screens.mesh.MeshEntry.register(this, nav, onSos = { nav.navigate(Routes.sos()) }, onOpenLiveRequest = { _ -> nav.navigate(DR.TRIP) })
            composable(DR.DELIVDONE) { DeliveryDoneRoute(c) }
            composable(DR.WALLET) { dz.kherja.app.ui.screens.driver.stage.WalletHomeRoute(c.wvm, c.nav, c.online) }
            composable(DR.TOPUP) { dz.kherja.app.ui.screens.driver.stage.TopUpRoute(c.wvm, c.nav, c.online, { c.outer.navigate(Routes.SUPPORT) }) }
            composable(DR.TOPUPS) { dz.kherja.app.ui.screens.driver.stage.TopUpHistoryRoute(c.wvm, c.nav, c.online) }
            composable(DR.TXNS) { dz.kherja.app.ui.screens.driver.stage.TransactionsRoute(c.wvm, c.nav, c.online) }
            composable(DR.ACCESS) { dz.kherja.app.ui.screens.driver.stage.AccessSetupScreen(onDone = { c.nav.popBackStack() }, onBack = { c.nav.popBackStack() }) }
            composable(DR.PROFEDIT) { dz.kherja.app.ui.screens.driver.stage.ProfileEditScreen(c.appState, c.driverVm, onBack = { c.nav.popBackStack() }, onSupport = { c.outer.navigate(Routes.SUPPORT) }) }
            // Weekly commission (V2): the screens below stay in the code but no navigation reaches them any more (the wallet replaced them).
            composable(DR.COMM) { CommissionRoute(c) }
            composable(DR.OVERDUE) { OverdueRoute(c) }
            composable(DR.PAYM) { PayMethodRoute(c) }
            composable(DR.PAYI) { PayInstructionsRoute(c) }
            composable(DR.PAYF) { PayFormRoute(c) }
            composable(DR.PAYD, arguments = listOf(navArgument("id") { type = NavType.StringType })) { PaymentDetailRoute(c, it.arguments?.getString("id") ?: "") }
            composable(DR.RCPT, arguments = listOf(navArgument("kind") { type = NavType.StringType }, navArgument("id") { type = NavType.StringType })) { ReceiptRoute(c, it.arguments?.getString("kind") ?: "payment", it.arguments?.getString("id") ?: "") }
            composable(DR.SETTLE) { SettlementRoute(c) }
            composable(DR.WITHDRAW) { WithdrawRoute(c) }
            composable(DR.VEHICLE) { VehicleRoute(c) }
            composable(DR.VEHEDIT) { VehicleEditRoute(c) }
            composable(DR.SUPPORT) { SupportRoute(c) }
            composable(DR.SECURITY) { SecurityRoute(c) }
        }
        if (route in DR.tabs) BubuBottomBar(
            driverNavItems(), selectedTab,
            { k -> nav.goTab(when (k) { DriverTab.TRIPS -> DR.TRIPS; DriverTab.EARNINGS -> DR.EARN; DriverTab.PROFILE -> DR.PROFILE; else -> DR.HOME }) },
            Modifier.align(Alignment.BottomCenter).onSizeChanged { navPx = it.height }
        )
    }
    }
}

// ------------------------------------------------------------------------------------------------ helpers
@Composable
private fun nowMs(): Long = produceState(System.currentTimeMillis()) { while (true) { delay(1000); value = System.currentTimeMillis() } }.value

private fun rangeLabel(period: Int): String? {
    if (period == 0) return null
    val end = java.time.LocalDate.now(); val start = end.minusDays(if (period == 1) 6L else 29L)
    val f = java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.getDefault())
    return start.format(f) + " – " + end.format(f)
}

private fun placeName(p: Place?) = p?.displayName ?: ""

/** `snake_case_field ...` — server wording meant for a developer, never for a driver. */
private val DEV_MESSAGE = Regex("^[a-z][a-z0-9_]*_[a-z0-9_]+\\b")

@Composable
private fun errText(e: DriverApiError?): String? {
    if (e == null) return null
    if (e is DriverApiError.Http && e.status == 400 && !e.message.isNullOrBlank()) {
        // A 400 carries the server's own wording. Translate the ones a driver can trigger, and never
        // show a message that still reads like a field name (amount_dzd ..., method must be ...).
        val raw = e.message.orEmpty()
        return when {
            raw.contains("exceeds available balance") -> stringResource(R.string.gd_err_amount_over_balance)
            raw.contains("must be > 0") -> stringResource(R.string.gd_err_amount_positive)
            raw.startsWith("method must be") -> stringResource(R.string.gd_err_method_invalid)
            DEV_MESSAGE.containsMatchIn(raw) -> stringResource(R.string.gd_err_generic)
            else -> raw
        }
    }
    return apiErrorText(e)
}

private fun openMaps(context: android.content.Context, place: Place?) {
    val lat = place?.latitude; val lng = place?.longitude
    val uri = if (lat != null && lng != null) Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(place.displayName)})") else Uri.parse("geo:0,0?q=${Uri.encode(place?.displayName ?: "")}")
    try { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
}

private fun dial(context: android.content.Context, phone: String) {
    try { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
}

private fun DriverRequest.toUi(now: Long): DriverRequestUi = when (kind) {
    "parcel" -> DriverRequestUi(
        RequestKind.PARCEL, id, from = placeName(parcel?.pickup), to = placeName(parcel?.dropoff), priceDzd = parcel?.priceDzd ?: 0.0,
        distanceKm = distanceToPickupKm, itemLine = parcel?.let { "${it.weightKg} kg" }, secondsLeft = OfferLogic.secondsLeft(expiresAt, now), womenOnly = womenOnly
    )
    "goods" -> DriverRequestUi(
        RequestKind.GOODS, id, from = goods?.pickupAddress ?: "", to = goods?.dropoffAddress ?: "", priceDzd = goods?.priceDzd ?: 0.0,
        distanceKm = distanceToPickupKm, itemLine = goods?.description, secondsLeft = OfferLogic.secondsLeft(expiresAt, now), womenOnly = womenOnly
    )
    else -> DriverRequestUi(
        RequestKind.RIDE, id, distanceKm = ride?.distanceKm, durationMin = ride?.durationMinutes, from = placeName(ride?.pickup), to = placeName(ride?.dropoff),
        fromHint = distanceToPickupKm?.let { BubuFormat.distanceKm(it, java.util.Locale.getDefault().language) },
        partyName = ride?.rider?.fullName, partyRating = ride?.rider?.takeIf { it.ratingsCount > 0 }?.let { "%.1f".format(java.util.Locale.US, it.averageRating) },
        priceDzd = ride?.proposedFare ?: ride?.fareDzd ?: 0.0, secondsLeft = OfferLogic.secondsLeft(expiresAt, now), canCounter = true, womenOnly = womenOnly, pickupEtaMin = etaMinutes
    )
}

private fun FoodOrder.toUi(): DriverRequestUi = DriverRequestUi(
    RequestKind.FOOD, id, from = restaurant?.let { r -> listOfNotNull(r.name, r.address).joinToString(", ") } ?: "", to = deliveryAddress,
    itemLine = items.joinToString(", ") { "${it.quantity}x ${it.name}" }.ifBlank { null }, itemSub = null, priceDzd = deliveryFeeDzd,
)

// ------------------------------------------------------------------------------------------------ D18–D21 home / map
@Composable
private fun HomeRoute(c: Ctx) {
    val isOnline by c.driverVm.isOnline.collectAsState(); val driver by c.driverVm.driver.collectAsState(); val approval by c.driverVm.approvalStatus.collectAsState()
    val reason by c.driverVm.rejectionReason.collectAsState(); val overdue by c.driverVm.commissionOverdue.collectAsState(); val busy by c.driverVm.onlineBusy.collectAsState()
    val onlineError by c.driverVm.onlineError.collectAsState(); val trip by c.driverVm.activeTrip.collectAsState()
    val comm by c.gvm.commission.collectAsState(); val today by c.gvm.today.collectAsState(); val week by c.gvm.week.collectAsState(); val queue by c.gvm.queue.collectAsState()
    val unread by c.gvm.unread.collectAsState(); val active by c.gvm.active.collectAsState()
    val wallet by c.wvm.summary.collectAsState()
    LaunchedEffect(Unit) { c.wvm.loadSummary() }
    LaunchedEffect(isOnline) { c.gvm.loadDashboard(); if (isOnline) while (true) { delay(5000); c.gvm.loadQueue(); if (c.driverVm.activeTrip.value == null) c.driverVm.restoreActiveTrip() } }
    val blocked = overdue ?: queue.value?.takeIf { it.commissionBlocked }?.overdueDzd ?: comm.value?.takeIf { it.blocked }?.overdueDzd
    val state = DriverDashboardState(
        name = c.appState.currentUser?.fullName ?: driver?.user?.fullName ?: "",
        rating = driver?.takeIf { it.ratingsCount > 0 }?.averageRating, verified = approval == DriverApprovalStatus.APPROVED,
        todayDzd = today.value?.let { dz.kherja.app.ui.viewmodel.EarningsLogic.reconcile(it, null).gross }, weekDzd = week.value?.let { dz.kherja.app.ui.viewmodel.EarningsLogic.reconcile(it, null).gross }, ridesToday = today.value?.tripsCount,
        commissionWeekDzd = comm.value?.currentWeek?.accruedCommissionDzd, loadingStats = today.loading, statsError = today.error != null && today.value == null,
        online = isOnline, busy = busy, approval = approval, rejectionReason = reason, commissionBlockedDzd = blocked, onlineRefused = onlineError != null,
        offline = !c.online, unread = unread, nearbyRequests = if (c.online) queue.value?.data?.size else null, // stale count while disconnected would lie zone = driver?.city,
        scheduledEntry = c.caps.isAvailable("night_dispatch"), docsVerified = approval == DriverApprovalStatus.APPROVED, activeJob = if (trip != null) 1 else if (active != null) 2 else 0,
        wallet = wallet.value, walletBlocked = wallet.value?.blocked == true,
        commissionActionRequired = (comm.value?.needsInfoCount ?: 0) > 0, showMesh = dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.OFFLINE && c.caps.isAvailable("mesh_sync"),
    )
    DriverDashboardContent(
        state,
        DriverDashboardActions(
            onToggleOnline = c.toggle, onBell = { c.nav.navigate(DR.NOTIFS) }, onRequests = { c.nav.navigate(DR.queue("rides")) }, onDeliveries = { c.nav.navigate(DR.queue("deliveries")) },
            onBalance = { c.nav.navigate(DR.WALLET) }, onProfile = { c.nav.goTab(DR.PROFILE) }, onPayCommission = { c.nav.navigate(DR.TOPUP) }, onTopUp = { c.nav.navigate(DR.TOPUP) }, onAccess = { c.nav.navigate(DR.ACCESS) },
            onCommissionAction = { c.nav.navigate(DR.WALLET) }, onScheduled = { c.nav.navigate(DR.sched(0)) }, onDocuments = { c.outer.navigate(Routes.DRIVER_DOCUMENTS) }, onEarnings = { c.nav.goTab(DR.EARN) },
            onRetryStats = { c.gvm.loadDashboard() }, onResume = { c.nav.navigate(if (trip != null) DR.TRIP else DR.DELIV) },
            onMesh = { c.nav.navigate(dz.kherja.app.ui.screens.mesh.MeshEntry.DRIVER_HUB) },
        )
    )
}

// ------------------------------------------------------------------------------------------------ D22–D29, D37 requests + negotiation
@Composable
private fun QueueRoute(c: Ctx, mode: String) {
    val queue by c.gvm.queue.collectAsState(); val food by c.gvm.food.collectAsState(); val threads by c.gvm.threads.collectAsState()
    val isOnline by c.driverVm.isOnline.collectAsState(); val approval by c.driverVm.approvalStatus.collectAsState(); val overdue by c.driverVm.commissionOverdue.collectAsState()
    val now = nowMs()
    LaunchedEffect(mode) { c.gvm.clearNegoError(); while (true) { c.gvm.loadQueue(); if ((dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.FOOD_ORDERING && c.caps.isAvailable("food_ordering"))) c.gvm.loadFood(); c.gvm.loadThreads(); delay(4000) } }
    val negoBusy by c.gvm.negoBusy.collectAsState(); val negoErr by c.gvm.negoError.collectAsState(); val liveTrip by c.driverVm.activeTrip.collectAsState()
    LaunchedEffect(mode) { while (true) { if (liveTrip == null) c.driverVm.restoreActiveTrip(); delay(4000) } }
    var acceptingId by remember { mutableStateOf<String?>(null) }; var blockedDzd by remember { mutableStateOf<Double?>(null) }
    val rides = mode == "rides"
    val badgePending = stringResource(R.string.gd_nego_badge_pending); val badgeCountered = stringResource(R.string.gd_nego_badge_countered); val badgeConfirm = stringResource(R.string.gd_nego_badge_confirm)
    LaunchedEffect(negoErr) { (negoErr as? DriverApiError.CommissionOverdue)?.let { blockedDzd = it.overdueDzd } }
    val reqs = queue.value?.data.orEmpty()
    val activeThreads = if (rides) threads.value.orEmpty().filter { OfferLogic.isActive(it) } else emptyList()
    val threadRideIds = activeThreads.map { it.rideId }.toSet()
    val rows = buildList {
        activeThreads.forEach { t ->
            add(DriverQueueRow("t_" + t.id, RequestKind.RIDE, placeName(t.ride?.pickup), placeName(t.ride?.dropoff), "", t.currentFareDzd, OfferLogic.secondsLeft(t.expiresAt, now),
                badge = when (t.status) { "countered" -> badgeCountered; "driver_accepted" -> badgeConfirm; else -> badgePending }, threadRideId = t.rideId, womenOnly = t.ride?.preferFemaleDriver == true))
        }
        reqs.filter { if (rides) it.kind == "ride" && it.ride?.id !in threadRideIds else it.kind != "ride" }.forEach { r ->
            val ui = r.toUi(now)
            add(DriverQueueRow(r.id, ui.kind, ui.from, ui.to, listOfNotNull(ui.fromHint?.let { stringResource(R.string.dv_pickup_away, it) }, ui.distanceKm?.takeIf { ui.kind != RequestKind.RIDE }?.let { BubuFormat.distanceKm(it, java.util.Locale.getDefault().language) }).joinToString(" • "), ui.priceDzd, ui.secondsLeft, canAccept = ui.kind == RequestKind.RIDE, womenOnly = ui.womenOnly,
                riderName = ui.partyName, riderRating = ui.partyRating, pickupKm = r.distanceToPickupKm, pickupEtaMin = ui.pickupEtaMin,
                tripKm = if (ui.kind == RequestKind.RIDE) ui.distanceKm else null, canCounter = ui.canCounter))
        }
        if (!rides && (dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.FOOD_ORDERING && c.caps.isAvailable("food_ordering"))) food.value.orEmpty().forEach { o -> val ui = o.toUi(); add(DriverQueueRow(o.id, RequestKind.FOOD, ui.from, ui.to, ui.itemLine ?: "", ui.priceDzd)) }
    }
    val err = (queue.error ?: food.error.takeIf { (dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.FOOD_ORDERING && c.caps.isAvailable("food_ordering")) })?.let { errText(it) }
    DriverQueueContent(
        DriverQueueState(
            rows = rows, loading = queue.loading && queue.value == null, error = if (rows.isEmpty()) err else null, offline = !c.online, online = isOnline,
            commissionBlockedDzd = blockedDzd ?: overdue ?: queue.value?.takeIf { it.commissionBlocked }?.overdueDzd, approved = approval == DriverApprovalStatus.APPROVED,
            title = stringResource(if (rides) R.string.vq_title else R.string.gd_tile_deliveries),
            acceptingId = if (negoBusy) acceptingId else null, activeTrip = liveTrip != null, actionError = if (negoErr != null && negoErr !is DriverApiError.CommissionOverdue) errText(negoErr) else null,
        ),
        DriverQueueActions(
            onAccept = { r ->
                c.gvm.clearNegoError(); acceptingId = r.id
                c.gvm.openOffer(r.id, null) { c.nav.navigate(DR.nego(r.id)) }
            },
            onOpen = { r ->
                when {
                    r.threadRideId != null -> c.nav.navigate(DR.nego(r.threadRideId))
                    r.kind == RequestKind.FOOD -> { c.st.selected = null; c.st.selectedFood = food.value?.firstOrNull { it.id == r.id }; c.nav.navigate(DR.REQ) }
                    else -> { c.st.selectedFood = null; c.st.selected = reqs.firstOrNull { it.id == r.id }; c.nav.navigate(DR.REQ) }
                }
            },
            onResume = { c.nav.navigate(DR.TRIP) },
            onBack = { c.nav.popBackStack() }, onRetry = { c.gvm.loadQueue(); if ((dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.FOOD_ORDERING && c.caps.isAvailable("food_ordering"))) c.gvm.loadFood() }, onPay = { c.nav.navigate(DR.TOPUP) },
            onGoOnline = c.toggle, onDocuments = { c.outer.navigate(Routes.DRIVER_DOCUMENTS) }, onRefresh = { c.gvm.loadQueue(); c.gvm.loadFood(); c.gvm.loadThreads() },
            onCounter = { r -> c.nav.navigate(DR.nego(r.threadRideId ?: reqs.firstOrNull { it.id == r.id }?.ride?.id ?: r.id)) },
        ),
        bottomInset = 24.dp
    )
}

@Composable
private fun RequestRoute(c: Ctx) {
    val req = c.st.selected; val food = c.st.selectedFood
    if (req == null && food == null) { LaunchedEffect(Unit) { c.nav.popBackStack() }; return }
    val now = nowMs(); val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf(RequestPhase.NEW) }; var errMsg by remember { mutableStateOf<String?>(null) }; var blockedDzd by remember { mutableStateOf<Double?>(null) }
    val overdue by c.driverVm.commissionOverdue.collectAsState(); val unread by c.gvm.unread.collectAsState()
    val base = req?.toUi(now) ?: food!!.toUi()
    val left = base.secondsLeft
    val effPhase = if (phase == RequestPhase.NEW && left != null && left <= 0) RequestPhase.EXPIRED else phase
    val max = base.priceDzd * 3
    val ui = base.copy(suggestions = if (base.canCounter) dz.kherja.app.data.model.CounterSuggestions.of(base.priceDzd, max) else emptyList(), phase = effPhase, errorText = errMsg, offline = !c.online, commissionBlockedDzd = blockedDzd ?: overdue, unread = unread)
    fun fail(e: DriverApiError?) {
        when {
            e is DriverApiError.CommissionOverdue -> { blockedDzd = e.overdueDzd; phase = RequestPhase.NEW }
            e is DriverApiError.Http && e.status == 409 -> phase = RequestPhase.TAKEN
            e is DriverApiError.Http && (e.status == 404 || e.status == 410) -> phase = RequestPhase.CANCELLED
            else -> { phase = RequestPhase.ERROR; errMsg = (e as? DriverApiError.Http)?.message }
        }
    }
    val errGeneric = stringResource(R.string.gd_err_generic); val errOffline = stringResource(R.string.gd_err_offline)
    // Accepted food / parcel / goods: no extra "Continue" tap, go straight to the job.
    LaunchedEffect(phase) { if (phase == RequestPhase.ACCEPTED) c.nav.navigate(DR.DELIV) { popUpTo(DR.REQ) { inclusive = true } } }
    DriverRequestContent(
        ui,
        DriverRequestActions(
            onAccept = {
                phase = RequestPhase.SENDING; errMsg = null
                scope.launch {
                    when {
                        food != null -> { c.gvm.clearError(); c.gvm.acceptFood(food).join(); val e = c.gvm.error.value; if (e == null) phase = RequestPhase.ACCEPTED else fail(e) }
                        req?.kind == "ride" -> {
                            c.gvm.clearNegoError()
                            val rideId = req.ride?.id ?: req.id
                            c.gvm.openOffer(rideId, null) { c.nav.navigate(DR.nego(rideId)) { popUpTo(DR.REQ) { inclusive = true } } }.join()
                            val e = c.gvm.negoError.value; if (e != null) fail(e) else phase = RequestPhase.NEW
                        }
                        req != null -> { c.gvm.clearError(); c.gvm.accept(req).join(); val e = c.gvm.error.value; if (e == null) phase = RequestPhase.ACCEPTED else fail(e) }
                    }
                    if (phase == RequestPhase.ERROR && errMsg == null) errMsg = if (!c.online) errOffline else errGeneric
                }
            },
            onDecline = {
                scope.launch {
                    if (req != null) { c.gvm.clearError(); c.gvm.decline(req).join() }
                    phase = RequestPhase.DECLINED
                }
            },
            onCounter = { c.nav.navigate(DR.nego(req?.ride?.id ?: req?.id ?: "")) }, onBack = { c.nav.popBackStack() },
            onSuggest = { fare -> val rideId = req?.ride?.id ?: req?.id ?: ""; c.gvm.clearNegoError(); c.gvm.openOffer(rideId, fare) { c.nav.navigate(DR.nego(rideId)) { popUpTo(DR.REQ) { inclusive = true } } } },
            onBell = { c.nav.navigate(DR.NOTIFS) }, onPay = { c.nav.navigate(DR.TOPUP) },
            onContinue = { c.nav.navigate(DR.DELIV) { popUpTo(DR.REQ) { inclusive = true } } },
        ),
        liveMap = null
    )
}

private fun nearest10(v: Double) = (Math.round(v / 10.0) * 10).toDouble()

@Composable
private fun NegoRoute(c: Ctx, rideId: String) {
    val threads by c.gvm.threads.collectAsState(); val busy by c.gvm.negoBusy.collectAsState(); val nerr by c.gvm.negoError.collectAsState()
    val now = nowMs()
    LaunchedEffect(rideId) { c.gvm.clearNegoError(); while (true) { c.gvm.loadThreads(); delay(2500) } }
    val thread = threads.value?.firstOrNull { it.rideId == rideId }
    val ride = thread?.ride ?: c.st.selected?.ride
    val passengerFare = ride?.proposedFare ?: ride?.fareDzd ?: 0.0
    var my by remember(rideId) { mutableStateOf(0.0) }
    LaunchedEffect(thread?.currentFareDzd, passengerFare) { if (my == 0.0) my = nearest10(thread?.currentFareDzd ?: passengerFare) }
    val minF = Math.ceil(passengerFare * 0.5 / 10.0) * 10; val maxF = Math.floor(passengerFare * 3.0 / 10.0) * 10
    val quick = listOf(passengerFare * 0.95, passengerFare * 1.1, passengerFare * 1.2).map { nearest10(it).coerceIn(minF, maxF) }.distinct().sorted()
    val evYouOffered = stringResource(R.string.gd_ev_you_offered, "%1\$s"); val evPaxCountered = stringResource(R.string.gd_ev_passenger_countered, "%1\$s")
    val evYouCountered = stringResource(R.string.gd_ev_you_countered, "%1\$s"); val evAgreed = stringResource(R.string.gd_ev_you_agreed, "%1\$s")
    val evChosen = stringResource(R.string.gd_ev_chosen, "%1\$s"); val evRejYou = stringResource(R.string.gd_ev_rejected_you); val evRejPax = stringResource(R.string.gd_ev_rejected_passenger)
    val evExpired = stringResource(R.string.gd_ev_expired); val evClosed = stringResource(R.string.gd_ev_closed)
    val lang = java.util.Locale.getDefault().language
    fun m(v: Double?) = if (v == null) "" else BubuFormat.money(v, lang)
    val history = thread?.events.orEmpty().map { e ->
        val txt = when {
            e.eventType == "offer_created" -> evYouOffered.format(m(e.fareDzd))
            e.eventType == "counteroffer" && e.actorRole == "passenger" -> evPaxCountered.format(m(e.fareDzd))
            e.eventType == "counteroffer" -> evYouCountered.format(m(e.fareDzd))
            e.eventType == "driver_accepted" -> evAgreed.format(m(e.fareDzd))
            e.eventType == "accepted" -> evChosen.format(m(e.fareDzd))
            e.eventType == "rejected" -> if (e.actorRole == "driver") evRejYou else evRejPax
            e.eventType == "expired" -> evExpired
            else -> evClosed
        }
        NegotiationEntry(isoTime(e.createdAt), txt, highlight = e.actorRole == "passenger")
    }
    val phase = when (thread?.status) {
        null, "countered" -> if (busy) CounterUiPhase.SENDING else CounterUiPhase.COMPOSE
        "pending", "driver_accepted" -> CounterUiPhase.WAITING
        "accepted" -> CounterUiPhase.ACCEPTED; "rejected" -> CounterUiPhase.REJECTED; "expired" -> CounterUiPhase.EXPIRED
        "closed_other_selected" -> CounterUiPhase.CLOSED_OTHER; "closed_ride_cancelled" -> CounterUiPhase.CANCELLED_RIDE
        else -> CounterUiPhase.COMPOSE
    }
    val ui = DriverCounterUi(
        passengerFareDzd = if (thread != null && thread.status == "countered") (thread.events.firstOrNull { it.eventType == "offer_created" }?.fareDzd ?: passengerFare) else passengerFare,
        from = placeName(ride?.pickup), to = placeName(ride?.dropoff), myFareDzd = my, minDzd = minF, maxDzd = maxF, quick = quick, history = history,
        passengerCounterDzd = thread?.let { OfferLogic.passengerCounter(it) }, phase = phase, awaiting = thread?.status == "countered",
        secondsLeft = thread?.let { OfferLogic.secondsLeft(it.expiresAt, now) }, awaitingConfirm = thread?.status == "driver_accepted",
        errorText = nerr?.let { errText(it) }, offline = !c.online,
    )
    val actions = DriverCounterActions(
        onBack = { c.nav.popBackStack() },
        onMinus = { my = (my - 10).coerceAtLeast(minF) }, onPlus = { my = (my + 10).coerceAtMost(maxF) }, onQuick = { my = it },
        onSend = { if (thread == null) c.gvm.openOffer(rideId, my) else c.gvm.counterThread(thread, my) },
        onReject = { if (thread != null && OfferLogic.isActive(thread)) c.gvm.rejectThread(thread) { c.nav.popBackStack() } else c.nav.popBackStack() },
        onAcceptPassenger = { thread?.let { c.gvm.acceptThread(it) } },
        onRetry = { c.gvm.clearNegoError(); c.gvm.loadThreads() },
        onContinue = { c.driverVm.restoreActiveTrip { ok -> if (ok) c.nav.navigate(DR.TRIP) { popUpTo(DR.HOME) } else c.gvm.loadThreads() } },
    )
    // The passenger chose me: open the trip at once (no "Continue" tap). The "accepted" screen stays only if the trip cannot be loaded.
    LaunchedEffect(phase) { if (phase == CounterUiPhase.ACCEPTED) actions.onContinue() }
    if (phase == CounterUiPhase.COMPOSE || phase == CounterUiPhase.SENDING) DriverCounterContent(ui, actions) else DriverCounterStatusContent(ui, actions)
}

// ------------------------------------------------------------------------------------------------ D30–D36 ride lifecycle
@Composable
private fun TripRoute(c: Ctx) {
    val trip by c.driverVm.activeTrip.collectAsState(); val ride by c.driverVm.activeRide.collectAsState(); val busy by c.driverVm.tripBusy.collectAsState(); val terr by c.driverVm.tripError.collectAsState()
    val comm by c.gvm.commission.collectAsState()
    val context = LocalContext.current; val now = nowMs()
    var confirmComplete by remember { mutableStateOf(false) }; var confirmCancel by remember { mutableStateOf(false) }
    val t = trip
    if (t == null) {
        DriverFormPage(title = stringResource(R.string.gd_nav_trips), onBack = { c.nav.popBackStack() }, backDescription = stringResource(R.string.gd_back)) {
            EmptyState(stringResource(R.string.gd_no_active_trip), body = stringResource(R.string.gd_no_active_trip_body), actionText = stringResource(R.string.gd_view_requests), onAction = { c.nav.navigate(DR.queue("rides")) })
        }
        return
    }
    val stage = when (t.status) { TripStatus.ARRIVED -> TripStage.AT_PICKUP; TripStatus.IN_PROGRESS -> TripStage.IN_PROGRESS; else -> TripStage.TO_PICKUP }
    val elapsed = t.startedAt?.let { s -> try { val sec = ((now - java.time.Instant.parse(s).toEpochMilli()) / 1000).coerceAtLeast(0); "%02d:%02d".format(sec / 60, sec % 60) } catch (e: Exception) { null } }
    val phone = ride?.rider?.phone
    val fare = t.finalFareDzd ?: ride?.fareDzd ?: 0.0
    val eta = ride?.durationMinutes ?: ride?.etaMinutes
    val ui = DriverTripUi(
        stage, ride?.rider?.fullName ?: "", placeName(ride?.pickup), placeName(ride?.dropoff), fare, eta, ride?.distanceKm, elapsed, busy,
        errorText = if (terr != null) stringResource(R.string.gd_ride_fare_error) else null, offline = !c.online, confirmComplete = confirmComplete, confirmCancel = confirmCancel,
        canCall = !phone.isNullOrBlank(), cash = ride?.paymentMethod?.let { it == PaymentMethod.CASH } ?: true,
    )
    val rate = comm.value?.rate
    DriverTripContent(
        ui,
        DriverTripActions(
            onPrimary = {
                when (stage) {
                    TripStage.TO_PICKUP -> c.driverVm.advanceTo(TripStatus.ARRIVED)
                    TripStage.AT_PICKUP -> c.driverVm.advanceTo(TripStatus.IN_PROGRESS)
                    TripStage.IN_PROGRESS -> confirmComplete = true
                }
            },
            onCancel = { confirmCancel = true }, onDismiss = { confirmComplete = false; confirmCancel = false },
            onSos = { c.nav.navigate(Routes.sos(rideId = ride?.id, tripId = t.id)) },
            onConfirmCancel = { confirmCancel = false; c.driverVm.cancelActiveRide { ok -> if (ok) c.nav.goTab(DR.HOME) } },
            onConfirmComplete = {
                confirmComplete = false
                val snap = DriverCompletedUi(
                    from = placeName(ride?.pickup), to = placeName(ride?.dropoff), ref = ride?.id?.takeLast(6)?.uppercase(), fareDzd = fare, distanceKm = ride?.distanceKm, durationMin = ride?.durationMinutes,
                    commissionRate = rate, passengerName = ride?.rider?.fullName, tripId = t.id, cash = ride?.paymentMethod?.let { it == PaymentMethod.CASH } ?: true,
                )
                c.driverVm.finishTrip { ok -> if (ok) { c.st.completed = snap; c.gvm.resetRating(); c.gvm.loadDashboard(); c.nav.navigate(DR.DONE) { popUpTo(DR.HOME) } } }
            },
            onNavigate = { openMaps(context, if (stage == TripStage.IN_PROGRESS) ride?.dropoff else ride?.pickup) }, onCall = { phone?.let { dial(context, it) } }, onBack = { c.nav.popBackStack() },
        )
    )
}

@Composable
private fun DoneRoute(c: Ctx) {
    val s = c.st.completed ?: DriverCompletedUi(); val rated by c.gvm.ratingDone.collectAsState(); val err by c.gvm.error.collectAsState()
    var stars by remember { mutableStateOf(0) }
    DriverCompletedContent(
        s.copy(stars = stars, ratingSent = rated, ratingError = err?.let { errText(it) }),
        DriverCompletedActions(onHome = { c.nav.goTab(DR.HOME) }, onRate = { n -> stars = n; s.tripId?.let { c.gvm.rateRider(it, n) } })
    )
}

@Composable
private fun SummaryRoute(c: Ctx) {
    val s = c.st.summary ?: DriverCompletedUi()
    DriverCompletedContent(s.copy(summary = true), DriverCompletedActions(onBack = { c.nav.popBackStack() }))
}

// ------------------------------------------------------------------------------------------------ D41–D50 delivery lifecycle + PIN
private fun jobKind(j: ActiveJob) = when (j) { is ActiveJob.Goods -> RequestKind.GOODS; is ActiveJob.Food -> RequestKind.FOOD; is ActiveJob.ParcelJob -> RequestKind.PARCEL }

@Composable
private fun DeliveryRoute(c: Ctx) {
    val job by c.gvm.active.collectAsState(); val busy by c.gvm.busy.collectAsState(); val err by c.gvm.error.collectAsState(); val context = LocalContext.current
    val j = job
    if (j == null) {
        DriverFormPage(title = stringResource(R.string.gd_tile_deliveries), onBack = { c.nav.popBackStack() }, backDescription = stringResource(R.string.gd_back)) {
            EmptyState(stringResource(R.string.gd_no_active_job), actionText = stringResource(R.string.gd_view_requests), onAction = { c.nav.navigate(DR.queue("deliveries")) })
        }
        return
    }
    val statusKey: String; val atPickup: Boolean; val hasNext: Boolean
    var pickup = ""; var dropoff = ""; var title = ""; var line: String? = null; var cash: Double? = null; var ref: String? = null; var pickupPlace: Place? = null; var dropPlace: Place? = null
    when (j) {
        is ActiveJob.Goods -> { val g = j.goods; statusKey = g.status; atPickup = g.status == "matched"; hasNext = DriverGlassViewModel.nextGoods(g.status) != null
            pickup = g.pickupAddress; dropoff = g.dropoffAddress; title = g.description ?: ""; cash = g.priceDzd; ref = g.id.takeLast(6).uppercase(); pickupPlace = g.pickup; dropPlace = g.dropoff }
        is ActiveJob.Food -> { val o = j.order; statusKey = o.status; atPickup = o.status != "picked_up"; hasNext = DriverGlassViewModel.nextFood(o.status) != null
            pickup = o.restaurant?.let { r -> listOfNotNull(r.name, r.address).joinToString(", ") } ?: ""; dropoff = o.deliveryAddress; title = o.restaurant?.name ?: ""
            line = o.items.joinToString(", ") { "${it.quantity}x ${it.name}" }.ifBlank { null }; cash = o.totalDzd; ref = o.id.takeLast(6).uppercase() }
        is ActiveJob.ParcelJob -> { val p = j.parcel; val next = DriverGlassViewModel.nextParcelStage(p.currentStage); statusKey = p.currentStage.name.lowercase(); atPickup = p.currentStage == ParcelStage.CREATED || p.currentStage == ParcelStage.DRIVER_ASSIGNED
            hasNext = next != null; pickup = placeName(p.pickup); dropoff = placeName(p.dropoff); title = p.description ?: p.recipientName; line = "${p.weightKg} kg"; cash = null; ref = p.id.takeLast(6).uppercase(); pickupPlace = p.pickup; dropPlace = p.dropoff }
    }
    val stText = stringResource(when (statusKey) {
        "picked_up" -> R.string.gd_st_picked_up; "in_transit" -> R.string.gd_st_in_transit; "out_for_delivery" -> R.string.gd_st_out_for_delivery; "preparing" -> R.string.gd_st_preparing
        "ready" -> R.string.gd_st_ready; "confirmed" -> R.string.gd_st_confirmed; "matched" -> R.string.gd_st_matched; "driver_assigned" -> R.string.gd_st_assigned; else -> R.string.gd_st_created
    })
    // One tap covers every remaining server step to "on my way" (see DriverGlassViewModel.advance); the next action is then the PIN.
    val primary = stringResource(if (!hasNext) R.string.gd_enter_pin else R.string.gd_mark_picked_up)
    val kind = jobKind(j)
    DriverDeliveryContent(
        DriverDeliveryUi(kind, ref, atPickup, pickup, dropoff, title, line, if (atPickup) null else cash, stText, statusKey == "picked_up" || statusKey == "in_transit" || statusKey == "out_for_delivery", primary, busy, err?.let { errText(it) }, !c.online),
        DriverDeliveryActions(
            onPrimary = { if (hasNext) c.gvm.advance() else c.nav.navigate(DR.PIN) },
            onNavigate = { openMaps(context, if (atPickup) pickupPlace else dropPlace) }, onBack = { c.nav.popBackStack() },
            onSos = { c.nav.navigate(Routes.sos()) },
        )
    )
}

@Composable
private fun PinRoute(c: Ctx) {
    val job by c.gvm.active.collectAsState(); val busy by c.gvm.busy.collectAsState(); val pinErr by c.gvm.pinError.collectAsState(); val locked by c.gvm.pinLocked.collectAsState()
    val completed by c.gvm.completed.collectAsState(); val err by c.gvm.error.collectAsState()
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(completed) { completed?.let { done -> c.st.doneAmount = when (done) { is ActiveJob.Goods -> done.goods.priceDzd; is ActiveJob.Food -> done.order.totalDzd; is ActiveJob.ParcelJob -> done.parcel.priceDzd }; c.nav.navigate(DR.DELIVDONE) { popUpTo(DR.HOME) } } }
    val j = job ?: completed
    val kind = j?.let { jobKind(it) } ?: RequestKind.PARCEL
    val ref = when (j) { is ActiveJob.Goods -> j.goods.id; is ActiveJob.Food -> j.order.id; is ActiveJob.ParcelJob -> j.parcel.id; null -> null }?.takeLast(6)?.uppercase()
    val recipient = (j as? ActiveJob.ParcelJob)?.parcel?.recipientName
    val target = remember(j) { c.gvm.pinTarget(j) }
    // The server omits pin_length from driver responses, so the length is often unknown: then show the current 6 boxes and also accept a legacy 4-digit PIN.
    val lengthKnown = c.gvm.pinLengthKnown(j)
    val pinLength = if (lengthKnown) (target?.third ?: 6) else 6
    // Latest offline confirmation stored for this order (Room) → per-event sync result.
    val offlineRow by remember(target?.second) { c.gvm.observeOfflinePin(target?.second.orEmpty()) ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(initial = null)
    var tryAgain by remember(target?.second, offlineRow?.eventId) { mutableStateOf(false) }
    val offlineState = if (tryAgain) null else offlineRow?.let { dz.kherja.app.data.repository.PinLogic.outcomeOfStored(it.statusRaw) }
    val problem = when {
        locked || pinErr == "locked" -> PinProblem.LOCKED; pinErr == "wrong" -> PinProblem.WRONG; pinErr == "expired" -> PinProblem.EXPIRED
        pinErr == "already" -> PinProblem.ALREADY_DELIVERED; pinErr == "format" -> PinProblem.FORMAT; err != null -> PinProblem.GENERIC; else -> PinProblem.NONE
    }
    DriverPinContent(
        DriverPinUi(kind, ref, recipient, null, pin, problem, if (problem == PinProblem.GENERIC) err?.let { errText(it) } else null, busy, !c.online, pinLength, offlineState, pinFlexible = !lengthKnown),
        DriverPinActions(
            onPin = { pin = it; if (pinErr != null) c.gvm.clearError() }, onVerify = { c.gvm.confirmPin(pin) }, onBack = { c.nav.popBackStack() },
            onSupport = { c.outer.navigate(Routes.SUPPORT) }, onConfirmOffline = { c.gvm.confirmPinOffline(pin) }, onHome = { c.nav.goTab(DR.HOME) }, onTryAgain = { pin = ""; c.gvm.clearError(); tryAgain = true },
        )
    )
}

@Composable
private fun DeliveryDoneRoute(c: Ctx) {
    val done by c.gvm.completed.collectAsState()
    val kind = done?.let { jobKind(it) } ?: RequestKind.GOODS
    val ref = when (val d = done) { is ActiveJob.Goods -> d.goods.id; is ActiveJob.Food -> d.order.id; is ActiveJob.ParcelJob -> d.parcel.id; null -> null }?.takeLast(6)?.uppercase()
    DriverDeliveryDoneContent(kind, ref, c.st.doneAmount, cashCollected = kind != RequestKind.PARCEL, onHome = { c.gvm.clearCompleted(); c.nav.goTab(DR.HOME) })
}

// ------------------------------------------------------------------------------------------------ D51–D53, D63, D62/D69–D71
@Composable
private fun EarningsRoute(c: Ctx) {
    val e by c.gvm.earnings.collectAsState(); val comm by c.gvm.commission.collectAsState()
    var period by remember { mutableStateOf(1) }
    val keys = listOf("today", "week", "month")
    LaunchedEffect(period) { c.gvm.loadEarnings(keys[period]); c.gvm.loadCommission() }
    val v = e.value
    val byDate = v?.trips.orEmpty().groupBy { it.date }.toSortedMap().entries.toList().takeLast(7)
    val ratePct = comm.value?.ratePercent
    val money = v?.let { dz.kherja.app.ui.viewmodel.EarningsLogic.reconcile(it, ratePct) }
    DriverEarningsContent(
        DriverEarningsUi(
            period, rangeLabel(period), money?.gross ?: 0.0, money?.commission ?: 0.0, money?.net ?: 0.0, v?.tripsCount ?: 0, null,
            byDate.map { en -> en.value.sumOf { it.fareDzd }.toFloat() }, byDate.map { isoShort(it.key) }, e.loading && v == null, if (e.error != null && v == null) errText(e.error) else null, !c.online, v != null, commissionEstimated = money?.estimated == true, canWithdraw = c.caps.isAvailable("driver_withdrawals"),
        ),
        DriverEarningsActions(onPeriod = { period = it }, onRetry = { c.gvm.loadEarnings(keys[period]) }, onCommission = { c.nav.navigate(DR.WALLET) }, onWithdraw = { c.nav.navigate(DR.WITHDRAW) }, onTransactions = { c.nav.goTab(DR.TRIPS) })
    )
}

@Composable
private fun TripsRoute(c: Ctx) {
    val h by c.gvm.history.collectAsState()
    var filter by remember { mutableStateOf(0) }
    val kinds = listOf("all", "rides", "deliveries", "parcels")
    LaunchedEffect(filter) { c.gvm.loadHistory(kinds[filter]) }
    val kindLabel = mapOf("ride" to stringResource(R.string.gd_kind_ride), "parcel" to stringResource(R.string.gd_kind_parcel), "goods" to stringResource(R.string.gd_kind_goods), "food" to stringResource(R.string.gd_kind_food))
    val rows = h.value.orEmpty().map { i ->
        HistoryRow(i.id, i.kind, if (!i.pickup.isNullOrBlank()) "${i.pickup} → ${i.dropoff ?: ""}" else (kindLabel[i.kind] ?: i.kind) + " #" + i.id.takeLast(6).uppercase(),
            listOfNotNull(isoDate(i.at).ifBlank { null }, kindLabel[i.kind]).joinToString(" • "), i.amountDzd, i.status, i.commission?.commissionDzd,
            i.pickup ?: "", i.dropoff ?: "", i.at, i.id.takeLast(6).uppercase())
    }
    val rate = c.gvm.commission.collectAsState().value.value?.rate
    DriverHistoryContent(
        DriverHistoryUi(filter, rows, h.loading, if (h.error != null && rows.isEmpty()) errText(h.error) else null, !c.online),
        DriverHistoryActions(
            onFilter = { filter = it }, onRetry = { c.gvm.loadHistory(kinds[filter]) },
            onOpen = { r ->
                c.st.summary = DriverCompletedUi(r.from, r.to, r.ref, r.amountDzd ?: 0.0, commissionRate = rate.takeIf { r.commissionDzd != null || it != null }, commissionDzd = r.commissionDzd,
                    summary = true, status = r.status, dateText = isoDate(r.at).ifBlank { null })
                c.nav.navigate(DR.SUMMARY)
            }
        )
    )
}

@Composable
private fun WithdrawRoute(c: Ctx) {
    val w by c.gvm.withdrawals.collectAsState(); val busy by c.gvm.busy.collectAsState(); val err by c.gvm.error.collectAsState()
    var amount by remember { mutableStateOf("") }; var method by remember { mutableStateOf("bank_transfer") }; var ref by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(false) }; var invalid by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { c.gvm.loadWithdrawals(); c.gvm.clearError() }
    val rows = w.value.orEmpty().map { WithdrawalRow(it.id ?: "", it.amountDzd, it.method, it.status, isoDate(it.createdAt)) }
    DriverWithdrawContent(
        DriverWithdrawUi(amount, method, ref, rows, w.loading && w.value == null, w.error != null && w.value == null, busy, err?.let { errText(it) }, ok, !c.online, invalid),
        DriverWithdrawActions(
            onAmount = { amount = it.filter { ch -> ch.isDigit() }; invalid = false; ok = false }, onMethod = { method = it }, onReference = { ref = it },
            onSubmit = {
                val a = amount.toDoubleOrNull()
                if (a == null || a <= 0.0) invalid = true
                else c.gvm.requestWithdrawal(a, method, ref.ifBlank { null }) { good -> ok = good; if (good) amount = "" }
            },
            onBack = { c.nav.popBackStack() }, onRetry = { c.gvm.loadWithdrawals() }, onDone = { ok = false },
        )
    )
}

// ------------------------------------------------------------------------------------------------ D54–D61 weekly commission + manual payments V2
private fun paymentRows(l: List<CommissionPayment>) = l.sortedByDescending { it.createdAt ?: it.createdAtLocal ?: "" }
    .map { PaymentRowUi(it.id, it.method, it.amountDzd, it.status, isoDate(it.createdAtLocal ?: it.createdAt), it.reference, it.rejectionReason, it.settlementId) }

private fun commissionUi(s: CommissionSummary?, pays: List<CommissionPayment>, sets: List<CommissionSettlement>?, loading: Boolean, error: String?, offline: Boolean): CommissionUi {
    val state = if (s != null) CommissionLogic.stateOf(s, pays) else CommissionState.NONE
    val lastRejected = pays.filter { it.payStatus == PayStatus.REJECTED }.maxByOrNull { it.createdAt ?: "" }?.rejectionReason
    val needs = pays.filter { it.actionRequired }
    val due = payTarget(sets)?.dueDateLocal ?: s?.nextDueDate // local date of the oldest unpaid week
    return CommissionUi(
        state, s?.ratePercent, s?.outstandingDzd ?: 0.0, s?.totalDueDzd ?: 0.0, s?.totalPaidDzd ?: 0.0, s?.pendingReviewDzd ?: 0.0, s?.overdueDzd ?: 0.0,
        due?.let { isoDate(it) }, lastRejected, paymentRows(pays), loading, error, offline,
        payableDzd = s?.let { CommissionLogic.payableNow(it, pays) } ?: 0.0, needsInfoCount = maxOf(s?.needsInfoCount ?: 0, needs.size), needsInfoPaymentId = needs.firstOrNull()?.id,
    )
}

/** Oldest week that still has something the driver can pay now (an amount fully reserved by payments under review is not payable). */
private fun payTarget(l: List<CommissionSettlement>?): CommissionSettlement? =
    l.orEmpty().filter { it.status != "paid" && it.status != "waived" && CommissionLogic.payable(it) > 0.005 }.minByOrNull { it.weekStart ?: it.dueDate ?: "" }

private fun startPay(c: Ctx, settlementId: String?) { c.st.paySettlementId = settlementId; c.nav.navigate(DR.PAYM) }

private fun copyToClipboard(context: android.content.Context, text: String) {
    try {
        (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("BUBU", text))
        android.widget.Toast.makeText(context, context.getString(R.string.cp_copied), android.widget.Toast.LENGTH_SHORT).show()
    } catch (_: Exception) { }
}

/** Camera (full-size photo through the FileProvider) + file picker (images and PDF). Both hand the Uri to [onPicked]. */
@Composable
internal fun rememberProofPickers(onPicked: (Uri) -> Unit): Pair<() -> Unit, () -> Unit> {
    val ctx = LocalContext.current
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) onPicked(u) }
    var captured by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) captured?.let(onPicked) }
    val openCamera = {
        try {
            val dir = java.io.File(ctx.cacheDir, "proof_capture").apply { mkdirs() }
            val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".proofs", java.io.File(dir, "cap_${java.util.UUID.randomUUID()}.jpg"))
            captured = u; camera.launch(u)
        } catch (_: Exception) { }
    }
    return Pair(openCamera, { gallery.launch(arrayOf("image/*", "application/pdf")) })
}

@Composable
private fun CommissionRoute(c: Ctx) {
    val comm by c.gvm.commission.collectAsState(); val pays by c.gvm.payments.collectAsState(); val sets by c.gvm.settlements.collectAsState()
    LaunchedEffect(Unit) { c.gvm.loadAllCommission() }
    val ui = commissionUi(comm.value, pays.value.orEmpty(), sets.value, comm.loading && comm.value == null, if (comm.value == null) comm.error?.let { errText(it) } else null, !c.online)
    CommissionDashboardContent(ui, CommissionActions(
        onBack = { c.nav.popBackStack() }, onPay = { if (ui.state == CommissionState.OVERDUE) c.nav.navigate(DR.OVERDUE) else startPay(c, null) },
        onHistory = { c.nav.navigate(DR.SETTLE) }, onRetry = { c.gvm.loadAllCommission() }, onOverdue = { c.nav.navigate(DR.OVERDUE) },
        onPayment = { c.nav.navigate(DR.payd(it.id)) }, onAnswer = { ui.needsInfoPaymentId?.let { id -> c.nav.navigate(DR.payd(id)) } ?: c.nav.navigate(DR.SETTLE) },
    ))
}

@Composable
private fun OverdueRoute(c: Ctx) {
    val comm by c.gvm.commission.collectAsState(); val queue by c.gvm.queue.collectAsState(); val overdue by c.driverVm.commissionOverdue.collectAsState(); val pays by c.gvm.payments.collectAsState()
    LaunchedEffect(Unit) { c.gvm.loadCommission(); c.gvm.loadPayments() }
    val amt = overdue ?: comm.value?.overdueDzd?.takeIf { it > 0 } ?: queue.value?.overdueDzd ?: 0.0
    val deadline = (comm.value?.blockedSince ?: queue.value?.oldestDueDate ?: comm.value?.nextDueDate)?.let { isoDate(it) }
    val needs = pays.value.orEmpty().firstOrNull { it.actionRequired }
    val s = comm.value
    CommissionOverdueContent(
        OverdueUi(amt, deadline, !c.online, payableDzd = s?.let { CommissionLogic.payableNow(it, pays.value.orEmpty()) }, underReviewDzd = s?.pendingReviewDzd ?: 0.0, needsInfo = needs != null || (s?.needsInfoCount ?: 0) > 0, slaHours = s?.policy?.reviewSlaHours ?: 24),
        onSettle = { startPay(c, null) }, onHistory = { c.nav.navigate(DR.SETTLE) }, onBack = { c.nav.popBackStack() },
        onAnswer = { needs?.let { c.nav.navigate(DR.payd(it.id)) } ?: c.nav.navigate(DR.SETTLE) },
    )
}

@Composable
private fun PayMethodRoute(c: Ctx) {
    val comm by c.gvm.commission.collectAsState(); val sets by c.gvm.settlements.collectAsState()
    LaunchedEffect(Unit) { c.gvm.loadCommission(); c.gvm.loadSettlements() }
    val target = c.st.paySettlementId?.let { id -> sets.value.orEmpty().firstOrNull { it.id == id } } ?: payTarget(sets.value)
    val methods = comm.value?.paymentMethods.orEmpty().filter { it.enabled && (it.method == "flexy" || it.method == "baridimob") }.map { MethodOption(it.method, true) } // unavailable / online-gateway methods are not listed
    val sel = c.st.payMethod?.takeIf { m -> methods.any { it.key == m } } ?: methods.firstOrNull()?.key
    val amount = target?.let { CommissionLogic.payable(it) } ?: comm.value?.outstandingDzd ?: 0.0
    // Only one way to pay? Do not make the driver "choose" it: straight to the instructions.
    LaunchedEffect(methods.size, target?.id) { if (methods.size == 1 && target != null) { c.st.payMethod = methods[0].key; c.st.paySettlementId = target.id; c.nav.navigate(DR.PAYI) { popUpTo(DR.PAYM) { inclusive = true } } } }
    CommissionMethodContent(
        PayMethodUi(amount, methods, sel, (comm.loading || sets.loading) && comm.value == null, if (comm.value == null) comm.error?.let { errText(it) } else null, noTarget = target == null && !sets.loading),
        onSelect = { c.st.payMethod = it }, onNext = { c.st.payMethod = sel; c.st.paySettlementId = target?.id; c.nav.navigate(DR.PAYI) }, onBack = { c.nav.popBackStack() }, onRetry = { c.gvm.loadCommission(); c.gvm.loadSettlements() },
    )
}

@Composable
private fun PayInstructionsRoute(c: Ctx) {
    val context = LocalContext.current
    val sets by c.gvm.settlements.collectAsState(); val ins by c.pvm.instructions.collectAsState()
    LaunchedEffect(Unit) { if (sets.value == null) c.gvm.loadSettlements() }
    val settlementId = c.st.paySettlementId ?: payTarget(sets.value)?.id
    LaunchedEffect(settlementId) { settlementId?.let { c.pvm.loadInstructions(it, force = true) } }
    val v = ins.value?.takeIf { it.settlementId == settlementId }
    val methods = v?.usable.orEmpty().map { InstrMethodUi(it.method, it.holder, it.account, it.toCopy, it.copyText) }
    val sel = c.st.payMethod?.takeIf { m -> methods.any { it.method == m } } ?: methods.firstOrNull()?.method
    CommissionInstructionsContent(
        PayInstructionsUi(methods, sel, v?.referenceCode.orEmpty(), v?.payableDzd ?: 0.0, v?.payByLocalDate, loading = (ins.loading || (settlementId == null && sets.loading)) && v == null,
            error = if (v == null) ins.error?.let { errText(it) } else null, offline = !c.online),
        PayInstructionsActions(
            onSelect = { c.st.payMethod = it }, onCopy = { _, value -> copyToClipboard(context, value) }, onBack = { c.nav.popBackStack() }, onRetry = { settlementId?.let { c.pvm.loadInstructions(it, force = true) } },
            onContinue = { if (settlementId != null && v != null) { c.pvm.openPay(settlementId, sel); c.pvm.prefillAmount(v.payableDzd); c.nav.navigate(DR.PAYF) } },
        )
    )
}

@Composable
private fun PayFormRoute(c: Ctx) {
    val form by c.pvm.form.collectAsState(); val st by c.pvm.submit.collectAsState(); val proofBusy by c.pvm.proofBusy.collectAsState(); val problem by c.pvm.proofError.collectAsState()
    val ins by c.pvm.instructions.collectAsState(); val done by c.pvm.justSubmitted.collectAsState()
    val settlementId = form.key.removePrefix("pay:")
    val payable = ins.value?.takeIf { it.settlementId == settlementId }?.payableDzd ?: 0.0
    var showErrors by remember { mutableStateOf(false) }
    val (camera, gallery) = rememberProofPickers { c.pvm.attachProof(it) }
    LaunchedEffect(done) { done?.let { c.gvm.loadAllCommission(); c.nav.navigate(DR.payd(it.id)) { popUpTo(DR.PAYI) { inclusive = true } } } }
    CommissionFormContent(
        PayFormUi(form.method.ifBlank { c.st.payMethod ?: "baridimob" }, payable, form.amountText, form.reference, form.proofName, proofBusy, problem, st is SubmitState.Uploading, (st as? SubmitState.Failed)?.error, showErrors, !c.online),
        PayFormActions(
            onAmount = { c.pvm.setAmount(it) }, onFullAmount = { c.pvm.setAmount(CommissionPay.prefill(payable)) }, onReference = { c.pvm.setReference(it) },
            onCamera = camera, onGallery = gallery, onClearProof = { c.pvm.clearProof() }, onSubmit = { showErrors = true; c.pvm.pay(payable) }, onBack = { c.nav.popBackStack() },
        )
    )
}

@Composable
private fun PaymentDetailRoute(c: Ctx, id: String) {
    val pay by c.pvm.payment.collectAsState(); val reply by c.pvm.reply.collectAsState(); val st by c.pvm.submit.collectAsState()
    val proofBusy by c.pvm.proofBusy.collectAsState(); val problem by c.pvm.proofError.collectAsState(); val comm by c.gvm.commission.collectAsState()
    LaunchedEffect(id) { c.pvm.loadPayment(id); if (comm.value == null) c.gvm.loadCommission() }
    // Status moves on the server (staff review): re-read while it is not final.
    LaunchedEffect(id) { while (true) { delay(30_000); val s = c.pvm.payment.value.value?.payStatus; if (c.online && (s == null || !s.isFinal)) c.pvm.loadPayment(id) } }
    val (camera, gallery) = rememberProofPickers { c.pvm.attachReplyProof(it) }
    val p = pay.value?.takeIf { it.id == id }
    PaymentDetailContent(
        PaymentDetailUi(p, pay.loading && p == null, pay.error?.let { errText(it) }, !c.online, System.currentTimeMillis(), comm.value?.policy?.reviewSlaHours ?: 24,
            ReplyUi(reply.message, reply.proofName, proofBusy, problem, st is SubmitState.Uploading, (st as? SubmitState.Failed)?.error)),
        PaymentDetailActions(
            onBack = { c.nav.popBackStack() }, onRetry = { c.pvm.loadPayment(id) }, onReplyMessage = { c.pvm.setReplyMessage(it) }, onReplyCamera = camera, onReplyGallery = gallery,
            onReplyClearProof = { c.pvm.clearReplyProof() }, onSendReply = { c.pvm.sendReply() }, onReceipt = { c.nav.navigate(DR.rcpt("payment", id)) },
            onResubmit = { p?.let { r -> c.st.payMethod = r.method; c.st.paySettlementId = r.settlementId; c.pvm.openPay(r.settlementId ?: "", r.method); c.pvm.prefillFrom(r); c.nav.navigate(DR.PAYI) } },
        )
    )
}

@Composable
private fun ReceiptRoute(c: Ctx, kind: String, id: String) {
    val context = LocalContext.current
    val pr by c.pvm.receipt.collectAsState(); val sr by c.pvm.settlementReceipt.collectAsState()
    LaunchedEffect(kind, id) { if (kind == "settlement") c.pvm.loadSettlementReceipt(id) else c.pvm.loadReceipt(id) }
    fun range(a: String?, b: String?) = listOf(isoDate(a), isoDate(b)).filter { it.isNotBlank() }.joinToString(" – ")
    fun row(r: PaymentReceipt) = ReceiptRowUi(r.method, r.amountDzd, r.reference, r.reviewedAtLocal, r.receiptNo)
    val noReceipt = stringResource(R.string.cp_receipt_none)
    val load = if (kind == "settlement") sr else null
    val ui = if (kind == "settlement") sr.value?.let { r ->
        ReceiptUi(r.receiptNo, range(r.weekStartLocal, r.weekEndLocal), r.payments.map(::row), r.dueDzd, r.paidDzd, r.outstandingDzd, r.fullyPaid, offline = !c.online)
    } else pr.value?.let { r -> ReceiptUi(r.receiptNo, range(r.weekStartLocal, r.weekEndLocal), listOf(row(r)), r.settlementDueDzd, r.settlementPaidDzd, r.settlementOutstandingDzd, r.settlementStatus == "paid", offline = !c.online) }
    val err = (load ?: pr).let { l -> l.error?.let { e -> if (e is DriverApiError.Http && e.status == 409) noReceipt else errText(e) } }
    val shown = ui ?: ReceiptUi(loading = (load ?: pr).loading, error = err, offline = !c.online)
    val methodNames = shown.rows.map { paymentTitle(it.method) }.distinct().joinToString()
    val text = if (shown.rows.isEmpty()) "" else stringResource(R.string.cp_receipt_text, shown.receiptNo, shown.week, money(shown.rows.sumOf { it.amountDzd }), methodNames, shown.receiptNo, shown.rows.mapNotNull { it.reference }.joinToString())
    ReceiptContent(shown, ReceiptActions(
        onBack = { c.nav.popBackStack() }, onRetry = { if (kind == "settlement") c.pvm.loadSettlementReceipt(id) else c.pvm.loadReceipt(id) },
        onShare = { try { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { } },
        onCopy = { copyToClipboard(context, shown.receiptNo) },
    ))
}

@Composable
private fun SettlementRoute(c: Ctx) {
    val pays by c.gvm.payments.collectAsState(); val sets by c.gvm.settlements.collectAsState()
    var tab by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { c.gvm.loadSettlements(); c.gvm.loadPayments() }
    val byWeek = pays.value.orEmpty().groupBy { it.settlementId }
    val rows = sets.value.orEmpty().map {
        val own = byWeek[it.id] ?: it.payments
        SettlementRowUi(
            it.id, listOfNotNull(isoShort(it.weekStartLocal ?: it.weekStart).ifBlank { null }, isoShort(it.weekEndLocal ?: it.weekEnd).ifBlank { null }).joinToString(" – "), it.dueDzd, it.outstandingDzd, it.status,
            paidDzd = it.paidDzd, referenceCode = it.referenceCode, payableDzd = if (it.status == "paid" || it.status == "waived") 0.0 else CommissionLogic.payable(it),
            payments = paymentRows(own), hasApproved = own.any { p -> p.payStatus == PayStatus.APPROVED } || it.paidDzd > 0.005,
        )
    }
    SettlementHistoryContent(
        SettlementHistoryUi(paymentRows(pays.value.orEmpty()), rows, tab, (pays.loading || sets.loading) && pays.value == null, if (pays.value == null) pays.error?.let { errText(it) } else null, !c.online),
        onTab = { tab = it }, onBack = { c.nav.popBackStack() }, onRetry = { c.gvm.loadSettlements(); c.gvm.loadPayments() },
        onPayment = { p -> c.nav.navigate(DR.payd(p.id)) }, onPay = { id -> startPay(c, id) }, onReceipt = { id -> c.nav.navigate(DR.rcpt("settlement", id)) },
    )
}

// ------------------------------------------------------------------------------------------------ D64–D76 account
@Composable
private fun ProfileRoute(c: Ctx) {
    val driver by c.driverVm.driver.collectAsState(); val approval by c.driverVm.approvalStatus.collectAsState(); val docs by c.gvm.docs.collectAsState(); val comm by c.gvm.commission.collectAsState()
    val unread by c.gvm.unread.collectAsState()
    val gBusy by c.driverVm.genderBusy.collectAsState(); val gErr by c.driverVm.genderError.collectAsState()
    var gSaved by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { c.driverVm.refresh(); c.gvm.loadDocs(); c.gvm.loadCommission() }
    val verified = approval == DriverApprovalStatus.APPROVED
    val docsOk = docs.value?.let { l -> l.isNotEmpty() && l.all { it.status == "approved" } } ?: false
    val v = driver?.vehicle
    DriverProfileContent(
        DriverProfileUi(
            c.appState.currentUser?.fullName ?: driver?.user?.fullName ?: "", c.appState.currentUser?.phone ?: driver?.user?.phone ?: "", driver?.averageRating?.takeIf { (driver?.ratingsCount ?: 0) > 0 },
            driver?.totalTrips ?: 0, verified, stringResource(if (verified) R.string.gd_ver_approved else R.string.gd_doc_st_review),
            v?.let { listOfNotNull(it.displayName, it.plateNumber).joinToString(" • ") },
            if (docs.value == null) null else stringResource(if (docsOk) R.string.gd_tile_docs_ok else R.string.gd_tile_docs_todo), docsOk,
            comm.value?.outstandingDzd?.takeIf { it > 0.005 }?.let { BubuFormat.money(it, java.util.Locale.getDefault().language) },
            "English, Français, العربية", offline = !c.online, unread = unread,
            gender = if (dz.kherja.app.ui.screens.passenger.glass.LaunchConfig.WOMEN_DRIVER && c.caps.isAvailable("women_driver_option") && driver != null) (driver?.gender ?: "") else null, genderVerified = driver?.womenDriverEligible == true || driver?.genderVerified == true,
            genderBusy = gBusy, genderError = gErr != null, genderSaved = gSaved,
        ),
        DriverProfileActions(onEmergencyContacts = { c.nav.navigate(Routes.EMERGENCY_CONTACTS) },
            onMesh = if (c.caps.isAvailable("mesh_sync")) ({ c.nav.navigate(dz.kherja.app.ui.screens.mesh.MeshEntry.DRIVER_HUB) }) else null, onGender = { gSaved = true; c.driverVm.setGender(it) },
            onVehicle = { c.nav.navigate(DR.VEHICLE) }, onDocuments = { c.outer.navigate(Routes.DRIVER_DOCUMENTS) }, onCommission = { c.nav.navigate(DR.WALLET) }, onAccess = { c.nav.navigate(DR.ACCESS) }, onEditProfile = { c.nav.navigate(DR.PROFEDIT) }, onLanguage = { c.nav.navigate(DR.SUPPORT) },
            onNotifications = { c.nav.navigate(DR.NOTIFS) }, onSecurity = { c.nav.navigate(DR.SECURITY) }, onSettings = { c.outer.navigate(Routes.SETTINGS) }, onSignOut = { c.nav.navigate(DR.SECURITY) },
        )
    )
}

@Composable
private fun VehicleRoute(c: Ctx) {
    val driver by c.driverVm.driver.collectAsState(); val docs by c.gvm.docs.collectAsState()
    LaunchedEffect(Unit) { c.driverVm.refresh(); c.gvm.loadDocs() }
    val v = driver?.vehicle; val moto = v?.type == VehicleType.MOTORCYCLE
    fun st(t: DocumentType) = docs.value?.firstOrNull { it.type == t }?.status
    val rows = buildList {
        add(VehicleDocRow(if (moto) R.string.gd_doc_title_licence_moto else R.string.gd_doc_title_licence, st(DocumentType.DRIVING_LICENCE)))
        add(VehicleDocRow(if (moto) R.string.gd_doc_title_registration_moto else R.string.gd_doc_title_registration, st(DocumentType.VEHICLE_REGISTRATION)))
        if (!moto) add(VehicleDocRow(R.string.gd_doc_title_insurance, st(DocumentType.INSURANCE)))
    }
    DriverVehicleContent(
        DriverVehicleUi(v?.displayName ?: "", listOfNotNull(v?.year?.toString(), v?.color).joinToString(" • "), v?.plateNumber ?: "", moto, rows, driver == null && c.online, null, !c.online),
        onEdit = { c.nav.navigate(DR.VEHEDIT) }, onBack = { c.nav.popBackStack() }, onRetry = { c.driverVm.refresh() }
    )
}

@Composable
private fun VehicleEditRoute(c: Ctx) {
    val driver by c.driverVm.driver.collectAsState(); val scope = rememberCoroutineScope()
    val errOffline = stringResource(R.string.gd_err_offline); val errNetwork = stringResource(R.string.gd_err_network); val errSave = stringResource(R.string.dv_vehicle_save_failed)
    fun vehicleErr(e: DriverApiError) = when (e) { DriverApiError.Offline -> errOffline; DriverApiError.Network -> errNetwork; else -> errSave }
    val v = driver?.vehicle
    var make by remember(v) { mutableStateOf(v?.make ?: "") }; var model by remember(v) { mutableStateOf(v?.model ?: "") }; var year by remember(v) { mutableStateOf(v?.year?.toString() ?: "") }
    var color by remember(v) { mutableStateOf(v?.color ?: "") }; var plate by remember(v) { mutableStateOf(v?.plateNumber ?: "") }
    var show by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }
    DriverVehicleFormContent(
        DriverVehicleFormUi(v?.type == VehicleType.MOTORCYCLE, "", make, model, year, color, plate, show, busy, err, !c.online, edit = true, lockType = true),
        DriverVehicleFormActions(
            onMake = { make = it }, onModel = { model = it }, onYear = { year = it.filter { ch -> ch.isDigit() }.take(4) }, onColor = { color = it }, onPlate = { plate = it }, onBack = { c.nav.popBackStack() },
            onSubmit = {
                show = true
                if (make.isNotBlank() && model.isNotBlank() && plate.isNotBlank() && v != null) {
                    busy = true; err = null
                    scope.launch {
                        val r = c.work.updateVehicle(VehicleInput(v.type, make, model, year.toIntOrNull(), color.ifBlank { null }, plate))
                        busy = false
                        when (r) { is DResult.Ok -> { c.driverVm.refresh(); c.nav.popBackStack() }; is DResult.Err -> err = if (r.error is DriverApiError.Http && (r.error as DriverApiError.Http).status == 400 && !(r.error as DriverApiError.Http).message.isNullOrBlank()) (r.error as DriverApiError.Http).message else vehicleErr(r.error) }
                    }
                }
            },
        )
    )
}


@Composable
private fun SupportRoute(c: Ctx) {
    val lang by c.settingsVm.language.collectAsState()
    DriverSupportContent(
        DriverSupportUi(lang.code, !c.online),
        onLanguage = { code -> Language.values().firstOrNull { it.code == code }?.let { c.settingsVm.setLanguage(it) } },
        onChat = { c.outer.navigate(Routes.SUPPORT) }, onTickets = { c.outer.navigate(Routes.SUPPORT) }, onBack = { c.nav.popBackStack() },
    )
}

@Composable
private fun SecurityRoute(c: Ctx) {
    var confirm by remember { mutableStateOf(false) }
    DriverSecurityContent(
        DriverSecurityUi(c.appState.currentUser?.phone ?: "", !c.online, confirm),
        onSignOut = { confirm = true }, onConfirmSignOut = { confirm = false; c.appState.signOut() }, onDismiss = { confirm = false },
        onPrivacy = { c.outer.navigate(Routes.PRIVACY) }, onDelete = { c.outer.navigate(Routes.SETTINGS) }, onBack = { c.nav.popBackStack() }
    )
}

// ------------------------------------------------------------------------------------------------ AI_CONTRACT_V1 §7/§8: night dispatch + driver notifications
@Composable
private fun SchedRoute(c: Ctx, tab: Int) {
    val container = (androidx.compose.ui.platform.LocalContext.current.applicationContext as KherjaApp).container
    val vm: ScheduledDriverViewModel = viewModel(factory = viewModelFactory { ScheduledDriverViewModel(dz.kherja.app.data.repository.ScheduledDriverRepository(container.api, container.networkMonitor)) })
    val s by vm.state.collectAsState()
    LaunchedEffect(Unit) { vm.setTab(tab); vm.load() }
    // Hidden when the backend says night_dispatch is off: never a dead screen.
    if (!c.caps.isAvailable("night_dispatch")) { LaunchedEffect(Unit) { c.nav.popBackStack() }; return }
    BubuTheme {
        SchedulerContent(s, SchedActions(
            onBack = { c.nav.popBackStack() }, onTab = vm::setTab, onRetry = vm::load, onToggle = vm::toggle, onAccept = vm::accept, onDecline = vm::decline, onBundle = vm::acceptBundle,
            onReady = vm::ready, onAskCancel = vm::askCancel, onConfirmCancel = vm::confirmCancel, onKeep = vm::dismissCancel), offline = !c.online)
    }
}

@Composable
private fun DriverNotifsRoute(c: Ctx) {
    val container = (androidx.compose.ui.platform.LocalContext.current.applicationContext as KherjaApp).container
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<DriverNotifItem>>(emptyList()) }; var loading by remember { mutableStateOf(true) }; var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        loading = true
        try {
            val r = container.api.listNotifications().data
            container.database.notificationDao().insertAll(r.map { dz.kherja.app.data.local.StoredNotification(it.id, it.type.name, it.title, it.body, it.isRead, System.currentTimeMillis()) })
            items = r.map { DriverNotifItem(it.id, it.title, it.body, it.isRead, it.type, it.data) }
        } catch (_: Exception) { }
        loading = false
    }
    val on = c.caps.isAvailable("night_dispatch")
    BubuTheme {
        DriverNotificationsContent(DriverNotifState(items, loading, !c.online, on), DriverNotifActions(
            onBack = { c.nav.popBackStack() }, onRefresh = { reload++ },
            onOpen = { n ->
                scope.launch { try { container.api.markNotificationRead(n.id) } catch (_: Exception) { }; container.database.notificationDao().markRead(n.id) }
                when (DriverNotifRoute.target(n.type)) {
                    NotifTarget.COMMISSION -> when (val d = DriverNotifRoute.commissionDest(n.type, n.data)) {
                        is NotifDest.Payment, is NotifDest.Pay, NotifDest.Overdue, NotifDest.Commission -> c.nav.navigate(DR.WALLET)
                    }
                    NotifTarget.PROPOSALS -> if (on) c.nav.navigate(DR.sched(0))
                    NotifTarget.MINE -> if (on) c.nav.navigate(DR.sched(1))
                    NotifTarget.NONE -> Unit
                }
            }))
    }
}
