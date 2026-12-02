package dz.kherja.app.ui.screens.driver

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Navigation
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dz.kherja.app.R
import dz.kherja.app.data.model.DocumentType
import dz.kherja.app.data.model.DriverApprovalStatus
import dz.kherja.app.data.model.EarningTrip
import dz.kherja.app.data.model.RideRequest
import dz.kherja.app.data.model.TripStatus
import dz.kherja.app.data.model.VehicleInput
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.screens.passenger.CourierFoodOrdersScreen
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.theme.BubuInkToggle
import dz.kherja.app.ui.theme.BubuLikeBurstButton
import dz.kherja.app.ui.theme.BubuStepTrack
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaListRow
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.theme.softCardShadow
import dz.kherja.app.ui.viewmodel.DriverViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

/**
 * Driver flow: Dashboard → Requests → ActiveTrip → Earnings, plus Profile,
 * registration and document upload. Mirrors the iOS driver screens
 * (D-01..D-11).
 */
@Composable
fun DriverFlow(
    appState: AppState,
    driverVm: DriverViewModel,
    settingsVm: SettingsViewModel,
    foodVm: FoodViewModel? = null,
    navController: NavController
) {
    val innerNav = rememberNavController()
    // Deep-link routing (Phase 5): the RootScreen navigates to this flow
    // first; the link is consumed here. Ride → Active Trip tab, parcel →
    // Requests tab (which lists parcel requests). The ride id is carried
    // on the link; the tab shows the driver's accepted trip, if any.
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (pendingLink) {
            is DeepLink.Ride -> {
                appState.consumeDeepLink()
                innerNav.navigate(Routes.DRIVER_ACTIVE_TRIP) { launchSingleTop = true }
            }
            is DeepLink.Parcel -> {
                appState.consumeDeepLink()
                innerNav.navigate(Routes.DRIVER_REQUESTS) { launchSingleTop = true }
            }
            else -> Unit
        }
    }
    val tabs = listOf(
        Routes.DRIVER_DASHBOARD to R.string.tab_dashboard,
        Routes.DRIVER_REQUESTS to R.string.tab_requests,
        Routes.DRIVER_ACTIVE_TRIP to R.string.tab_active_trip,
        Routes.DRIVER_EARNINGS to R.string.tab_earnings,
        Routes.DRIVER_PROFILE to R.string.tab_profile
    )
    // Real selected state + icons (was: selected = false, icon = {}).
    val tabIcons = mapOf(
        Routes.DRIVER_DASHBOARD to (Icons.Filled.Dashboard to Icons.Outlined.Dashboard),
        Routes.DRIVER_REQUESTS to (Icons.Filled.Inbox to Icons.Outlined.Inbox),
        Routes.DRIVER_ACTIVE_TRIP to (Icons.Filled.Navigation to Icons.Outlined.Navigation),
        Routes.DRIVER_EARNINGS to (Icons.Filled.AccountBalanceWallet to Icons.Outlined.AccountBalanceWallet),
        Routes.DRIVER_PROFILE to (Icons.Filled.Person to Icons.Outlined.Person)
    )
    val navBackStackEntry by innerNav.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    // All five destinations are tabs: switch instantly, like iOS TabView
    // (no animation — this kills the ghost-text overlap).
    val noTransitionEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition =
        { EnterTransition.None }
    val noTransitionExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition =
        { ExitTransition.None }
    Scaffold(
        bottomBar = {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CardBorderGray)
                )
                NavigationBar(containerColor = Color.White) {
                    tabs.forEach { (route, labelRes) ->
                        val selected = currentRoute == route
                        val (filledIcon, outlinedIcon) = tabIcons[route]
                            ?: (Icons.Filled.Dashboard to Icons.Outlined.Dashboard)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                innerNav.navigate(route) {
                                    popUpTo(Routes.DRIVER_DASHBOARD) { inclusive = false }
                                    launchSingleTop = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) filledIcon else outlinedIcon,
                                    contentDescription = null
                                )
                            },
                            label = {
                                Text(
                                    stringResource(labelRes),
                                    fontSize = 11.sp
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = RoyalBlue,
                                selectedTextColor = RoyalBlue,
                                unselectedIconColor = SecondaryGray,
                                unselectedTextColor = SecondaryGray,
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = innerNav,
            startDestination = Routes.DRIVER_DASHBOARD,
            modifier = Modifier.padding(padding),
            enterTransition = noTransitionEnter,
            exitTransition = noTransitionExit,
            popEnterTransition = noTransitionEnter,
            popExitTransition = noTransitionExit
        ) {
            composable(Routes.DRIVER_DASHBOARD) {
                DriverDashboardScreen(appState, driverVm, navController, innerNav)
            }
            composable(Routes.DRIVER_REQUESTS) {
                DriverRequestsScreen(driverVm, navController, foodVm, innerNav)
            }
            composable(Routes.DRIVER_FOOD_DELIVERIES) {
                foodVm?.let { CourierFoodOrdersScreen(it, innerNav) }
            }
            composable(Routes.DRIVER_ACTIVE_TRIP) {
                DriverActiveTripScreen(driverVm)
            }
            composable(Routes.DRIVER_EARNINGS) {
                DriverEarningsScreen(driverVm)
            }
            composable(Routes.DRIVER_PROFILE) {
                DriverProfileScreen(appState, driverVm, navController)
            }
        }
    }
}

/**
 * Selectable card option (vehicle pickers): white card, selected =
 * royal-blue border + light royal-blue tint.
 */
@Composable
private fun OptionCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    // Phase 3: soft realistic shadow (same 12 dp corners as the box shape);
    // selected tint / border / click behaviour unchanged.
    Box(
        modifier = modifier
            .softCardShadow()
            .background(
                color = if (selected) RoyalBlue.copy(alpha = 0.08f) else Color.White,
                shape = RoundedCornerShape(12.dp)
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) RoyalBlue else CardBorderGray,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

@Composable
internal fun DriverDashboardScreen(
    appState: AppState,
    vm: DriverViewModel,
    outerNav: NavController,
    tabNav: NavController = outerNav
) {
    val context = LocalContext.current
    val isOnline by vm.isOnline.collectAsState()
    val driver by vm.driver.collectAsState()
    val approval by vm.approvalStatus.collectAsState()
    val rejectionReason by vm.rejectionReason.collectAsState()
    val earnings by vm.earnings.collectAsState()
    val onlineError by vm.onlineError.collectAsState()

    // Location permission: requested when the driver tries to go online
    // (runtime permission — the manifest declaration alone is not enough).
    // Granted → go online and start live location updates.
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val fine = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarse = granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fine || coarse) vm.toggleOnline()
    }
    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED

    LaunchedEffect(Unit) { vm.refresh() }
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.driver_dashboard_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(CardGap))
            // Greeting card: avatar + name + approval status pill.
            KherjaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KherjaAvatar(appState.currentUser?.fullName ?: driver?.user?.fullName ?: "—")
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            appState.currentUser?.fullName ?: driver?.user?.fullName ?: "—",
                            style = MaterialTheme.typography.titleLarge
                        )
                        val approvalRes = when (approval) {
                            DriverApprovalStatus.APPROVED -> R.string.driver_approval_approved
                            DriverApprovalStatus.UNDER_REVIEW -> R.string.driver_approval_under_review
                            DriverApprovalStatus.REJECTED -> R.string.driver_approval_rejected
                            DriverApprovalStatus.SUSPENDED -> R.string.driver_approval_suspended
                            DriverApprovalStatus.PENDING_DOCUMENTS -> R.string.driver_approval_pending_documents
                        }
                        val approvalColor = when (approval) {
                            DriverApprovalStatus.APPROVED -> Color(0xFF15803D)
                            DriverApprovalStatus.UNDER_REVIEW,
                            DriverApprovalStatus.PENDING_DOCUMENTS -> Color(0xFFB45309)
                            DriverApprovalStatus.REJECTED,
                            DriverApprovalStatus.SUSPENDED -> Burgundy
                        }
                        KherjaStatusPill(
                            text = stringResource(approvalRes),
                            color = approvalColor,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Online / offline card: big switch + status dot.
            KherjaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                if (isOnline) Color(0xFF15803D) else Color.Gray,
                                CircleShape
                            )
                    )
                    Text(
                        stringResource(if (isOnline) R.string.driver_online else R.string.driver_offline_note),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    )
                    // Ink Switch moment (UI Moments): the knob slides with
                    // the ink fill. Behaviour unchanged — going online needs
                    // location permission first; the approval gate itself
                    // lives in DriverViewModel (unapproved drivers stay
                    // offline and see the approval error below).
                    val onlineToggleLabel = stringResource(
                        if (isOnline) R.string.driver_go_offline else R.string.driver_go_online
                    )
                    BubuInkToggle(
                        checked = isOnline,
                        onCheckedChange = {
                            if (!isOnline && !hasLocationPermission()) {
                                locationPermissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else {
                                vm.toggleOnline()
                            }
                        },
                        modifier = Modifier.semantics {
                            contentDescription = onlineToggleLabel
                        }
                    )
                }
                if (onlineError == "approval_blocked") {
                    Text(
                        stringResource(R.string.driver_online_blocked),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF85003F),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                if (!isOnline) {
                    Text(
                        stringResource(R.string.driver_offline_note),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Manual admin review (user 2026-12-01): the driver sees the
            // real status here — PENDING while a human reviews the
            // documents, and the rejection reason when rejected.
            when (approval) {
                DriverApprovalStatus.PENDING_DOCUMENTS -> {
                    KherjaCard {
                        Text(
                            stringResource(R.string.driver_approval_pending_documents),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(R.string.driver_approval_upload_first),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        KherjaSecondaryButton(
                            text = stringResource(R.string.driver_documents_title),
                            onClick = { outerNav.navigate(Routes.DRIVER_DOCUMENTS) }
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
                DriverApprovalStatus.UNDER_REVIEW -> {
                    KherjaCard {
                        Text(
                            stringResource(R.string.driver_approval_under_review),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(R.string.driver_approval_review_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
                DriverApprovalStatus.REJECTED -> {
                    KherjaCard {
                        Text(
                            stringResource(R.string.driver_approval_rejected),
                            style = MaterialTheme.typography.titleSmall,
                            color = Burgundy
                        )
                        val reason = rejectionReason
                        if (!reason.isNullOrBlank()) {
                            Text(
                                reason,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        KherjaSecondaryButton(
                            text = stringResource(R.string.driver_documents_title),
                            onClick = { outerNav.navigate(Routes.DRIVER_DOCUMENTS) }
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
                else -> Unit
            }
            KherjaMap()
            Spacer(modifier = Modifier.height(CardGap))
            // "Today" earnings card.
            KherjaCard {
                Text(
                    stringResource(R.string.driver_today),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
                Text(
                    stringResource(R.string.driver_trips, earnings?.tripsCount ?: 0),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    "${formatDzd(earnings?.netDzd ?: 0.0)}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Board Row 3 driver home: Find Requests + Your earnings.
            Row {
                KherjaButton(
                    text = stringResource(R.string.driver_find_requests),
                    onClick = { tabNav.navigate(Routes.DRIVER_REQUESTS) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                KherjaSecondaryButton(
                    text = stringResource(R.string.driver_your_earnings),
                    onClick = { tabNav.navigate(Routes.DRIVER_EARNINGS) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            KherjaSecondaryButton(
                text = stringResource(R.string.driver_documents_title),
                // DRIVER_DOCUMENTS lives in the OUTER NavHost (MainActivity),
                // not the inner tab NavHost — navigating the inner controller
                // to it throws. Same pattern as DriverProfileScreen.
                onClick = { outerNav.navigate(Routes.DRIVER_DOCUMENTS) }
            )
        }
    }
}

@Composable
internal fun DriverRequestsScreen(
    vm: DriverViewModel,
    outerNav: NavController? = null,
    foodVm: FoodViewModel? = null,
    innerNav: NavController? = null
) {
    val requests by vm.requests.collectAsState()
    val approval by vm.approvalStatus.collectAsState()
    val rejectionReason by vm.rejectionReason.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.driver_requests_title), style = MaterialTheme.typography.headlineSmall)
            // Approval lock (user 2026-12-01): no requests until a human
            // admin approves the documents. The list stays hidden — the
            // driver must never be offered a ride they cannot take.
            if (approval != DriverApprovalStatus.APPROVED) {
                Spacer(modifier = Modifier.height(CardGap))
                KherjaCard {
                    Text(
                        stringResource(
                            when (approval) {
                                DriverApprovalStatus.UNDER_REVIEW -> R.string.driver_approval_under_review
                                DriverApprovalStatus.REJECTED -> R.string.driver_approval_rejected
                                DriverApprovalStatus.SUSPENDED -> R.string.driver_approval_suspended
                                else -> R.string.driver_approval_pending_documents
                            }
                        ),
                        style = MaterialTheme.typography.titleSmall
                    )
                    val reason = rejectionReason
                    if (approval == DriverApprovalStatus.REJECTED && !reason.isNullOrBlank()) {
                        Text(
                            reason,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (approval == DriverApprovalStatus.UNDER_REVIEW) {
                        Text(
                            stringResource(R.string.driver_approval_review_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    KherjaSecondaryButton(
                        text = stringResource(R.string.driver_documents_title),
                        onClick = { outerNav?.navigate(Routes.DRIVER_DOCUMENTS) }
                    )
                }
                return@item
            }
            if (requests.isEmpty()) {
                Text(
                    stringResource(R.string.driver_requests_empty),
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            // Courier food deliveries (GET /food-orders?scope=queue):
            // approved drivers only — the entry sits behind the same
            // approval lock as the ride/parcel requests above.
            if (foodVm != null) {
                Spacer(modifier = Modifier.height(CardGap))
                KherjaCard(onClick = { innerNav?.navigate(Routes.DRIVER_FOOD_DELIVERIES) }) {
                    Text(
                        stringResource(R.string.food_courier_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
        }
        items(requests) { request ->
            var counterText by remember { mutableStateOf("") }
            var counterSent by remember { mutableStateOf(false) }
            KherjaCard(modifier = Modifier.padding(top = CardGap)) {
                val ride = request.ride
                val parcel = request.parcel
                Text(
                    when {
                        ride != null -> "${ride.pickup.displayName} → ${ride.dropoff.displayName}"
                        parcel != null -> "${parcel.pickup.displayName} → ${parcel.dropoff.displayName}"
                        else -> request.kind
                    },
                    style = MaterialTheme.typography.titleSmall
                )
                ride?.let {
                    Text(
                        "${formatDzd(it.fareDzd)} · ${it.vehicleType}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                parcel?.let {
                    Text(
                        "${formatDzd(it.priceDzd)} · ${it.recipientName}",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                request.distanceToPickupKm?.let {
                    Text(
                        stringResource(R.string.ride_distance, "%.1f".format(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
                Row(modifier = Modifier.padding(top = 12.dp)) {
                    // Like Burst moment (UI Moments): the accept bursts
                    // with a ring + sparks. The accept itself fires
                    // immediately — the burst never gates it.
                    BubuLikeBurstButton(
                        text = stringResource(R.string.driver_requests_accept),
                        onClick = { vm.accept(request) },
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    )
                    KherjaDestructiveTextButton(
                        text = stringResource(R.string.driver_requests_decline),
                        onClick = { vm.decline(request) },
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                }
                // inDrive-style: the passenger proposed a price — accept it
                // as-is, or counter with the driver's own price.
                ride?.let { r ->
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = CardBorderGray)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(stringResource(R.string.driver_counter_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.driver_counter_hint, r.fareDzd.toInt()),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        stringResource(R.string.driver_offer_note),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray
                    )
                    OutlinedTextField(
                        value = counterText,
                        onValueChange = { counterText = it },
                        label = { Text(stringResource(R.string.negotiation_your_counter)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                    KherjaSecondaryButton(
                        text = stringResource(R.string.driver_counter_send),
                        onClick = {
                            counterText.toDoubleOrNull()?.let { fare ->
                                vm.counterOffer(r.id, fare) { counterSent = it }
                            }
                        },
                        enabled = counterText.toDoubleOrNull()?.let { it > 0 } ?: false
                    )
                    if (counterSent) {
                        Text(
                            stringResource(R.string.negotiation_offer_sent),
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DriverActiveTripScreen(vm: DriverViewModel) {
    val context = LocalContext.current
    val trip by vm.activeTrip.collectAsState()
    val ride by vm.activeRide.collectAsState()
    val tripError by vm.tripError.collectAsState()
    // Scrollable: map + buttons overflow small screens at large font sizes.
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding).verticalScroll(rememberScrollState())) {
        OfflineBanner()
        Text(stringResource(R.string.driver_trip_title), style = MaterialTheme.typography.headlineSmall)
        if (trip == null || ride == null) {
            Text(
                stringResource(R.string.driver_trip_none),
                color = Color.Gray,
                modifier = Modifier.padding(top = 8.dp)
            )
            return
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaMap(
            pickup = ride?.pickup,
            dropoff = ride?.dropoff,
            driverLatitude = trip?.driverLatitude,
            driverLongitude = trip?.driverLongitude
        )
        Spacer(modifier = Modifier.height(CardGap))
        // Route + fare card.
        val currentRide = ride
        val currentTrip = trip
        KherjaCard {
            Text(
                "${currentRide!!.pickup.displayName} → ${currentRide.dropoff.displayName}",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                "${formatDzd(currentRide.fareDzd)}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        if (tripError != null) {
            Text(stringResource(R.string.driver_trip_advance_failed), color = Color(0xFF85003F))
            Spacer(modifier = Modifier.height(8.dp))
        }
        // ONE primary button for the CURRENT step only — each button calls
        // exactly the next legal server transition (server TRIP_NEXT:
        // matched → driver_en_route → arrived → in_progress → completed).
        // The old three-button layout called illegal jumps (Start skipped
        // straight to IN_PROGRESS; Arrived went backwards from IN_PROGRESS)
        // and every out-of-order tap 409d, so the driver could not progress.
        when (currentTrip!!.status) {
            TripStatus.MATCHED -> KherjaButton(
                text = stringResource(R.string.driver_trip_start),
                onClick = { vm.advanceTrip(TripStatus.DRIVER_EN_ROUTE) }
            )
            TripStatus.DRIVER_EN_ROUTE -> KherjaButton(
                text = stringResource(R.string.driver_trip_arrived),
                onClick = { vm.advanceTrip(TripStatus.ARRIVED) }
            )
            TripStatus.ARRIVED -> KherjaButton(
                text = stringResource(R.string.driver_trip_start),
                onClick = { vm.advanceTrip(TripStatus.IN_PROGRESS) }
            )
            TripStatus.IN_PROGRESS -> KherjaButton(
                text = stringResource(R.string.driver_trip_complete_cash),
                onClick = { vm.completeTrip() }
            )
            else -> Unit
        }
        Spacer(modifier = Modifier.height(CardGap))
        // Board Row 4 "Deliver to customer": open the system maps app
        // with the drop-off (real navigation, not a placeholder).
        KherjaSecondaryButton(
            text = stringResource(R.string.driver_trip_navigate),
            onClick = { navigateToDropoff(context, ride) }
        )
    }
}

/** Opens the drop-off in the system maps app (geo: intent, no hard dependency on Google Maps). */
private fun navigateToDropoff(context: Context, ride: RideRequest?) {
    val dest = ride?.dropoff ?: return
    val uri = if (dest.latitude != null && dest.longitude != null) {
        Uri.parse("geo:${dest.latitude},${dest.longitude}?q=${dest.latitude},${dest.longitude}(${Uri.encode(dest.displayName)})")
    } else {
        Uri.parse("geo:0,0?q=${Uri.encode(dest.addressText)}")
    }
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
}

@Composable
internal fun DriverEarningsScreen(vm: DriverViewModel) {
    val earnings by vm.earnings.collectAsState()
    val scope = rememberCoroutineScope()
    var withdrawAmount by remember { mutableStateOf("") }
    var withdrawDone by remember { mutableStateOf(false) }
    var showAllTrips by remember { mutableStateOf(false) }
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.earnings_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(CardGap))
            // Earnings summary card.
            KherjaCard {
                Text(stringResource(R.string.earnings_week), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.earnings_gross, (earnings?.grossDzd ?: 0.0).toInt()),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    stringResource(R.string.earnings_commission, (earnings?.commissionDzd ?: 0.0).toInt()),
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    stringResource(R.string.earnings_net, (earnings?.netDzd ?: 0.0).toInt()),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    stringResource(R.string.earnings_offline_cached),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Withdraw section in its own card.
            KherjaCard {
                Text(stringResource(R.string.earnings_withdraw), style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = withdrawAmount,
                    onValueChange = { withdrawAmount = it.filter { c -> c.isDigit() } },
                    label = { Text(stringResource(R.string.earnings_withdraw_amount)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                KherjaButton(
                    text = stringResource(R.string.earnings_withdraw),
                    onClick = {
                        scope.launch {
                            val amount = withdrawAmount.toDoubleOrNull() ?: 0.0
                            val result = vm.requestWithdrawal(amount, "ccp", null)
                            withdrawDone = result != null
                        }
                    },
                    enabled = (withdrawAmount.toDoubleOrNull() ?: 0.0) > 0
                )
                if (withdrawDone) {
                    Text(
                        stringResource(R.string.earnings_withdraw_done),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            // Board Row 4 "Your Earnings": bar chart of the real trips
            // behind the summary (no invented month total — the server
            // summary here is the week; a month total needs a separate
            // month-period flow, see report).
            val trips = earnings?.trips.orEmpty()
            if (trips.isNotEmpty()) {
                KherjaSectionHeader(stringResource(R.string.earnings_chart_title))
                EarningsBarChart(trips)
            }
            KherjaSectionHeader(stringResource(R.string.earnings_week))
            val shownTrips = if (showAllTrips) trips else trips.take(3)
            shownTrips.forEach { trip ->
                KherjaCard(modifier = Modifier.padding(bottom = 8.dp)) {
                    Text(
                        "${trip.date} — ${formatDzd(trip.fareDzd)}",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }
            if (trips.size > 3) {
                KherjaSecondaryButton(
                    text = stringResource(
                        if (showAllTrips) R.string.earnings_show_less
                        else R.string.earnings_view_details
                    ),
                    onClick = { showAllTrips = !showAllTrips }
                )
            }
        }
    }
}

/**
 * Earnings bar chart (board Row 4): one bar per recent trip, height
 * relative to the biggest fare. Real trips only — never invented data.
 */
@Composable
private fun EarningsBarChart(trips: List<EarningTrip>) {
    val shown = trips.takeLast(7)
    val maxFare = shown.maxOfOrNull { it.fareDzd }?.takeIf { it > 0 } ?: 1.0
    val maxTrip = shown.maxByOrNull { it.fareDzd }
    KherjaCard {
        Row(
            modifier = Modifier.fillMaxWidth().height(120.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            shown.forEach { trip ->
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(
                                    (110.0 * (trip.fareDzd / maxFare)).dp.coerceAtLeast(4.dp)
                                )
                                .background(
                                    if (trip == maxTrip) Burgundy else RoyalBlue,
                                    RoundedCornerShape(4.dp, 4.dp, 2.dp, 2.dp)
                                )
                        )
                    }
                    Text(
                        trip.date.takeLast(5),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.Gray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DriverProfileScreen(appState: AppState, vm: DriverViewModel, outerNav: NavController) {
    val driver by vm.driver.collectAsState()
    val ratings by vm.driverRatings.collectAsState()
    LaunchedEffect(driver?.id, driver?.userId) {
        vm.loadDriverRatings()
    }
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        OfflineBanner()
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        // Header card: avatar + name + vehicle + ★ rating row.
        KherjaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KherjaAvatar(driver?.user?.fullName ?: appState.currentUser?.fullName ?: "—")
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        driver?.user?.fullName ?: appState.currentUser?.fullName ?: "—",
                        style = MaterialTheme.typography.titleLarge
                    )
                    // Vehicle + plate lines are shown only when known —
                    // a bare "—" under the name (build #15) reads as a
                    // broken field; an empty plate line is hidden too.
                    driver?.vehicle?.displayName?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color.Gray)
                    }
                    driver?.vehicle?.plateNumber?.takeIf { it.isNotBlank() }?.let {
                        Text(it, color = Color.Gray)
                    }
                    // stringResource is @Composable, so it must be read
                    // outside the (non-composable) semantics lambda.
                    val ratingLabel = stringResource(R.string.rating_rated_label, "%.1f".format(driver?.averageRating ?: 0.0))
                    Text(
                        "★ ${"%.1f".format(driver?.averageRating ?: 0.0)} · ${stringResource(R.string.driver_trips, driver?.totalTrips ?: 0)}",
                        color = RoyalBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics {
                            contentDescription = ratingLabel
                        }
                    )
                }
            }
        }
        if (ratings.isNotEmpty()) {
            Spacer(modifier = Modifier.height(CardGap))
            Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.titleMedium)
            ratings.forEach { rating ->
                // stringResource is @Composable: read it before the
                // (non-composable) semantics lambda.
                val ratingDescription = stringResource(R.string.rating_rated_label, "${rating.stars}") +
                    (rating.comment?.let { ", $it" } ?: "")
                Text(
                    "${"★".repeat(rating.stars)}${"☆".repeat((5 - rating.stars).coerceAtLeast(0))}" +
                        (rating.comment?.let { " — $it" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .padding(vertical = 2.dp)
                        .semantics {
                            contentDescription = ratingDescription
                        }
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        // ONE white card with list rows; Sign out is a burgundy text row
        // at the bottom of the same card (not a full-width pill).
        KherjaCard {
            KherjaListRow(
                title = stringResource(R.string.settings_title),
                icon = Icons.Filled.Settings,
                onClick = { outerNav.navigate(Routes.SETTINGS) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaListRow(
                title = stringResource(R.string.driver_documents_title),
                icon = Icons.Filled.Description,
                onClick = { outerNav.navigate(Routes.DRIVER_DOCUMENTS) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable {
                        appState.signOut()
                        outerNav.navigate(Routes.AUTH_PHONE) { popUpTo(Routes.DRIVER_DASHBOARD) { inclusive = true } }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.settings_sign_out),
                    color = Burgundy,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
    }
}

/**
 * Board Row 3 "Become a driver — Choose your role": Driver (Ride &
 * Delivery) or Courier (Deliver Packages). The choice is stored on the
 * ViewModel and shown in registration; couriers get parcel/food
 * delivery requests in the Requests tab.
 */
@Composable
fun DriverRoleScreen(vm: DriverViewModel, navController: NavController) {
    val role by vm.driverRole.collectAsState()
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding).verticalScroll(rememberScrollState())) {
        OfflineBanner()
        Text(stringResource(R.string.driver_role_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.driver_role_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = Color.Gray,
            modifier = Modifier.padding(top = 4.dp)
        )
        Spacer(modifier = Modifier.height(CardGap))
        OptionCard(
            selected = role == DriverViewModel.DriverRole.RIDE_DELIVERY,
            onClick = { vm.setDriverRole(DriverViewModel.DriverRole.RIDE_DELIVERY) },
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.DirectionsCar,
                contentDescription = null,
                tint = if (role == DriverViewModel.DriverRole.RIDE_DELIVERY) RoyalBlue else Color.Gray,
                modifier = Modifier.size(28.dp)
            )
            Text(
                stringResource(R.string.driver_role_ride),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                stringResource(R.string.driver_role_ride_sub),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )
        }
        OptionCard(
            selected = role == DriverViewModel.DriverRole.COURIER,
            onClick = { vm.setDriverRole(DriverViewModel.DriverRole.COURIER) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Filled.Inventory,
                contentDescription = null,
                tint = if (role == DriverViewModel.DriverRole.COURIER) RoyalBlue else Color.Gray,
                modifier = Modifier.size(28.dp)
            )
            Text(
                stringResource(R.string.driver_role_courier),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 8.dp)
            )
            Text(
                stringResource(R.string.driver_role_courier_sub),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaButton(
            text = stringResource(R.string.common_continue),
            onClick = { navController.navigate(Routes.DRIVER_REGISTER) }
        )
    }
}

/** Driver registration (mirrors iOS DriverRegisterView). */
@Composable
fun DriverRegisterScreen(vm: DriverViewModel, navController: NavController, userName: String? = null) {
    val done by vm.registrationDone.collectAsState()
    // Blank by default: no invented demo vehicle is ever prefilled.
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(VehicleType.CAR) }
    var licence by remember { mutableStateOf(vm.licenceNumber.value) }
    val role by vm.driverRole.collectAsState()

    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding).verticalScroll(rememberScrollState())) {
        OfflineBanner()
        Text(stringResource(R.string.driver_register_title), style = MaterialTheme.typography.headlineSmall)
        // Step Track moment (UI Moments): Personal → Licence → Vehicle.
        val completedSteps = listOf(
            !userName.isNullOrBlank(), licence.isNotBlank(),
            make.isNotBlank() && model.isNotBlank()
        ).count { it }
        Spacer(modifier = Modifier.height(CardGap))
        BubuStepTrack(
            currentStep = (completedSteps - 1).coerceIn(0, 2),
            labels = listOf(
                stringResource(R.string.driver_step_personal),
                stringResource(R.string.driver_step_licence),
                stringResource(R.string.driver_step_vehicle)
            )
        )
        if (done) {
            Spacer(modifier = Modifier.height(CardGap))
            Text(stringResource(R.string.driver_register_done))
            Spacer(modifier = Modifier.height(CardGap))
            KherjaButton(
                text = stringResource(R.string.driver_documents_title),
                onClick = { navController.navigate(Routes.DRIVER_DOCUMENTS) }
            )
            return
        }
        Spacer(modifier = Modifier.height(CardGap))
        // Vehicle type FIRST (user 2026-12-01): the document list adapts
        // to the type chosen here.
        Text(stringResource(R.string.driver_vehicle_type), style = MaterialTheme.typography.titleMedium)
        if (role == DriverViewModel.DriverRole.COURIER) {
            Text(
                stringResource(R.string.driver_role_courier_note),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row {
            OptionCard(
                selected = type == VehicleType.CAR,
                onClick = { type = VehicleType.CAR },
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.DirectionsCar,
                    contentDescription = null,
                    tint = if (type == VehicleType.CAR) RoyalBlue else Color.Gray,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    stringResource(R.string.vehicle_car),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            OptionCard(
                selected = type == VehicleType.MOTORCYCLE,
                onClick = { type = VehicleType.MOTORCYCLE },
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.TwoWheeler,
                    contentDescription = null,
                    tint = if (type == VehicleType.MOTORCYCLE) RoyalBlue else Color.Gray,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    stringResource(R.string.vehicle_motorcycle),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        // Personal information (board Row 3): the name comes from the
        // signed-up account and is shown read-only; the licence number
        // is stored on the ViewModel — the admin reviews the uploaded
        // licence photo, not this typed number.
        KherjaSectionHeader(stringResource(R.string.driver_register_personal))
        KherjaCard {
            // The name comes from the signed-up account; when it is not
            // known yet the line is hidden — a bare "—" placeholder (build
            // #15) reads as a broken field.
            if (!userName.isNullOrBlank()) {
                Text(
                    userName,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            OutlinedTextField(
                value = licence,
                onValueChange = { licence = it },
                label = { Text(stringResource(R.string.driver_licence_number)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaSectionHeader(stringResource(R.string.driver_register_vehicle))
        if (type == VehicleType.MOTORCYCLE) {
            Text(
                stringResource(R.string.driver_moto_docs_note),
                style = MaterialTheme.typography.bodySmall,
                color = Color.Gray,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        // Form fields inside a white card.
        KherjaCard {
            OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text(stringResource(R.string.driver_vehicle_make)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text(stringResource(R.string.driver_vehicle_model)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            OutlinedTextField(value = year, onValueChange = { year = it.filter { c -> c.isDigit() }.take(4) }, label = { Text(stringResource(R.string.driver_vehicle_year)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            OutlinedTextField(value = color, onValueChange = { color = it }, label = { Text(stringResource(R.string.driver_vehicle_color)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            OutlinedTextField(value = plate, onValueChange = { plate = it }, label = { Text(stringResource(R.string.driver_vehicle_plate)) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }
        Spacer(modifier = Modifier.height(CardGap))
        KherjaButton(
            text = stringResource(R.string.driver_register_submit),
            onClick = {
                vm.setLicenceNumber(licence)
                vm.register(
                    VehicleInput(
                        type = type, make = make, model = model,
                        year = year.toIntOrNull(), color = color.ifBlank { null },
                        plateNumber = plate.ifBlank { null }
                    )
                )
            },
            enabled = make.isNotBlank() && model.isNotBlank()
        )
    }
}

/** Document upload (mirrors iOS DriverDocumentsView).
 *
 * Approval flow (user 2026-12-01): the vehicle type was chosen FIRST in
 * registration, so the required list adapts to it — car: ID Card,
 * Driving Licence, Vehicle Card/registration, insurance; moto: ID Card,
 * Driving Licence, Moto registration/card. Upload from camera or
 * gallery, one state per document (not uploaded / pending / approved /
 * rejected). "Submit for review" unlocks only when ALL required
 * documents are uploaded; a human admin then reviews them in the Admin
 * site (ACCEPT / REJECT with a reason). Until approval the driver stays
 * PENDING and cannot go online or receive requests. A rejected driver
 * sees the reason here and can re-upload.
 */
@Composable
fun DriverDocumentsScreen(vm: DriverViewModel) {
    val scope = rememberCoroutineScope()
    val vehicleType by vm.registrationVehicleType.collectAsState()
    val approval by vm.approvalStatus.collectAsState()
    val rejectionReason by vm.rejectionReason.collectAsState()
    val submitted by vm.submittedForReview.collectAsState()
    val required = remember(vehicleType) { vm.requiredDocuments(vehicleType) }
    val optional = remember(vehicleType) { vm.optionalDocuments(vehicleType) }
    var selectedType by remember { mutableStateOf(DocumentType.NATIONAL_ID) }
    var uploadResult by remember { mutableStateOf<String?>(null) }
    var documents by remember { mutableStateOf<List<dz.kherja.app.data.model.Document>>(emptyList()) }

    fun docLabel(type: DocumentType): Int = when (type) {
        DocumentType.NATIONAL_ID -> R.string.driver_doc_national_id
        DocumentType.DRIVING_LICENCE -> R.string.driver_doc_driving_licence
        DocumentType.VEHICLE_REGISTRATION ->
            if (vehicleType == VehicleType.MOTORCYCLE) R.string.driver_doc_moto_registration
            else R.string.driver_doc_vehicle_registration
        DocumentType.INSURANCE -> R.string.driver_doc_insurance
        DocumentType.PROFILE_PHOTO -> R.string.driver_doc_profile_photo
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = vm.uploadDocument(selectedType, uri)
                uploadResult = if (ok) "uploaded" else "failed"
                documents = vm.listDocuments()
            }
        }
    }
    // Camera: TakePicturePreview returns a Bitmap — no FileProvider or
    // CAMERA permission needed (the system camera app takes the photo).
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap: Bitmap? ->
        if (bitmap != null) {
            scope.launch {
                val ok = vm.uploadDocumentBitmap(selectedType, bitmap)
                uploadResult = if (ok) "uploaded" else "failed"
                documents = vm.listDocuments()
            }
        }
    }

    // Load previously uploaded documents on entry — previously the list was
    // only filled after a new upload, so existing documents were invisible.
    LaunchedEffect(Unit) {
        documents = vm.listDocuments()
        vm.refreshApproval()
    }

    val allRequiredUploaded = vm.requiredDocumentsUploaded(documents, vehicleType)

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.driver_documents_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(
                    if (vehicleType == VehicleType.MOTORCYCLE) R.string.driver_documents_for_moto
                    else R.string.driver_documents_for_car
                ),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(CardGap))
            // Review status: PENDING while a human reviews; the rejection
            // reason when rejected (re-upload to try again).
            when (approval) {
                DriverApprovalStatus.UNDER_REVIEW -> {
                    KherjaCard {
                        Text(
                            stringResource(R.string.driver_approval_under_review),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(R.string.driver_approval_review_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
                DriverApprovalStatus.REJECTED -> {
                    KherjaCard {
                        Text(
                            stringResource(R.string.driver_approval_rejected),
                            style = MaterialTheme.typography.titleSmall,
                            color = Burgundy
                        )
                        val reason = rejectionReason
                        if (!reason.isNullOrBlank()) {
                            Text(
                                reason,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Text(
                            stringResource(R.string.driver_documents_reupload_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
                DriverApprovalStatus.APPROVED -> {
                    KherjaCard {
                        Text(
                            stringResource(R.string.driver_approval_approved),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFF15803D)
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
                else -> Unit
            }
            // Required documents for this vehicle.
            KherjaCard {
                Text(stringResource(R.string.driver_documents_required), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                required.forEach { type ->
                    val uploaded = documents.firstOrNull { it.type == type }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        KherjaChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = stringResource(docLabel(type)),
                            modifier = Modifier.weight(1f)
                        )
                        val statusColor = when (uploaded?.status?.lowercase()) {
                            "approved", "verified" -> Color(0xFF15803D)
                            "rejected" -> Burgundy
                            "pending", "under_review" -> Color(0xFFB45309)
                            else -> Color.Gray
                        }
                        KherjaStatusPill(
                            text = uploaded?.status ?: stringResource(R.string.driver_doc_missing),
                            color = statusColor,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Optional documents (never block review).
            KherjaCard {
                Text(stringResource(R.string.driver_documents_optional), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                optional.forEach { type ->
                    val uploaded = documents.firstOrNull { it.type == type }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        KherjaChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = stringResource(docLabel(type)),
                            modifier = Modifier.weight(1f)
                        )
                        if (uploaded != null) {
                            KherjaStatusPill(
                                text = uploaded.status,
                                color = Color(0xFF15803D),
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Upload the selected document: camera or gallery.
            Row {
                KherjaSecondaryButton(
                    text = stringResource(R.string.driver_documents_camera),
                    onClick = { cameraLauncher.launch(null) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                KherjaSecondaryButton(
                    text = stringResource(R.string.driver_documents_gallery),
                    onClick = { galleryPicker.launch("image/*") },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            when (uploadResult) {
                "uploaded" -> Text(
                    stringResource(R.string.driver_documents_uploaded),
                    modifier = Modifier.padding(top = 8.dp)
                )
                "failed" -> Text(
                    stringResource(R.string.driver_documents_failed),
                    color = Color(0xFF85003F),
                    modifier = Modifier.padding(top = 8.dp)
                )
                else -> Unit
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Submit for manual review — locked until ALL required
            // documents are uploaded (the admin lock, not a fake gate).
            KherjaButton(
                text = stringResource(R.string.driver_documents_submit),
                onClick = { vm.submitForReview() },
                enabled = allRequiredUploaded && approval != DriverApprovalStatus.UNDER_REVIEW
            )
            if (!allRequiredUploaded) {
                Text(
                    stringResource(R.string.driver_documents_missing_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            if (submitted && approval != DriverApprovalStatus.APPROVED) {
                Text(
                    stringResource(R.string.driver_documents_submitted),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            Text(
                stringResource(R.string.driver_documents_offline),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray
            )
        }
    }
}
