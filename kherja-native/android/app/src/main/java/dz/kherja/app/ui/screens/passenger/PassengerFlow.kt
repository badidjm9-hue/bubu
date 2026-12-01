package dz.kherja.app.ui.screens.passenger

import androidx.compose.animation.EnterTransition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Money
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dz.kherja.app.ui.theme.BubuToast
import dz.kherja.app.data.model.BookingRules
import dz.kherja.app.data.model.BookingError
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.saveable.rememberSaveable
import dz.kherja.app.data.model.PlaceField
import dz.kherja.app.data.model.PlaceSelection
import dz.kherja.app.ui.theme.BubuLoadingState
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dz.kherja.app.BuildConfig
import dz.kherja.app.R
import dz.kherja.app.ui.shared.rideStatusLabelRes
import dz.kherja.app.ui.shared.parcelStageLabelRes
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.RideStatus
import dz.kherja.app.data.model.SyncState
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.navigation.AppState
import dz.kherja.app.ui.navigation.DeepLink
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.DriverCard
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.shared.FareCard
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SosShareRow
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.theme.BubuAppear
import dz.kherja.app.ui.theme.BubuCarHero
import dz.kherja.app.ui.theme.bubuClickable
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaListRow
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import kotlinx.coroutines.launch
import dz.kherja.app.ui.viewmodel.SettingsViewModel

/**
 * Passenger flow: Home → BookRide → FindingDriver → ActiveTrip → Payment →
 * Rating, plus My Rides / Parcel / Activity / Profile tabs.
 * Mirrors the iOS passenger screens (P-01..P-13).
 */
@Composable
fun PassengerFlow(
    appState: AppState,
    passengerVm: PassengerViewModel,
    parcelVm: ParcelViewModel,
    negotiationVm: NegotiationViewModel,
    goodsVm: GoodsViewModel,
    offlineVm: OfflineViewModel,
    settingsVm: SettingsViewModel,
    bubuChatVm: BubuChatViewModel? = null,
    savedPlacesVm: SavedPlacesViewModel,
    navController: NavController
) {
    val innerNav = rememberNavController()
    // Deep-link routing (Phase 5): the RootScreen navigates to this flow
    // first; the link is consumed here once the ride/parcel loads.
    val pendingLink = appState.pendingDeepLink
    LaunchedEffect(pendingLink) {
        when (val link = pendingLink) {
            is DeepLink.Ride -> {
                appState.consumeDeepLink()
                passengerVm.openRide(link.id)?.let { route ->
                    innerNav.navigate(route) { launchSingleTop = true }
                }
            }
            is DeepLink.Parcel -> {
                appState.consumeDeepLink()
                if (parcelVm.openParcel(link.id)) {
                    innerNav.navigate(Routes.PARCEL_TRACKING) { launchSingleTop = true }
                }
            }
            else -> Unit
        }
    }
    // Keep BUBU's context current: it may answer about the ride / parcel
    // the user is looking at right now.
    val currentRideForBubu by passengerVm.currentRide.collectAsState()
    val bookedParcelForBubu by parcelVm.bookedParcel.collectAsState()
    LaunchedEffect(currentRideForBubu?.id, bookedParcelForBubu?.id) {
        bubuChatVm?.setContext(currentRideForBubu?.id, bookedParcelForBubu?.id)
    }
    val tabs = listOf(
        Routes.PASSENGER_HOME to R.string.tab_home,
        Routes.MY_RIDES to R.string.tab_my_rides,
        Routes.PARCEL to R.string.tab_parcel,
        Routes.ACTIVITY to R.string.tab_activity,
        Routes.PROFILE to R.string.tab_profile
    )
    // Real selected state + icons (was: selected = false, icon = {}).
    val tabIcons = mapOf(
        Routes.PASSENGER_HOME to (Icons.Filled.Home to Icons.Outlined.Home),
        Routes.MY_RIDES to (Icons.Filled.DirectionsCar to Icons.Outlined.DirectionsCar),
        Routes.PARCEL to (Icons.Filled.Inventory to Icons.Outlined.Inventory),
        Routes.ACTIVITY to (Icons.Filled.History to Icons.Outlined.History),
        Routes.PROFILE to (Icons.Filled.Person to Icons.Outlined.Person)
    )
    val navBackStackEntry by innerNav.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    // Transitions: tabs switch instantly (iOS TabView); push screens
    // slide + fade (250 ms). Reduced motion → no animation anywhere.
    val animationsAllowed = settingsVm.animationsAllowed
    val pushEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = {
        if (animationsAllowed) slideInHorizontally(
            initialOffsetX = { it }, animationSpec = tween(250)
        ) + fadeIn(animationSpec = tween(250)) else EnterTransition.None
    }
    val pushExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
        if (animationsAllowed) slideOutHorizontally(
            targetOffsetX = { -it }, animationSpec = tween(250)
        ) + fadeOut(animationSpec = tween(250)) else ExitTransition.None
    }
    val pushPopEnter: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = {
        if (animationsAllowed) slideInHorizontally(
            initialOffsetX = { -it }, animationSpec = tween(250)
        ) + fadeIn(animationSpec = tween(250)) else EnterTransition.None
    }
    val pushPopExit: androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
        if (animationsAllowed) slideOutHorizontally(
            targetOffsetX = { it }, animationSpec = tween(250)
        ) + fadeOut(animationSpec = tween(250)) else ExitTransition.None
    }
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
                            ?: (Icons.Filled.Home to Icons.Outlined.Home)
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                innerNav.navigate(route) {
                                    popUpTo(Routes.PASSENGER_HOME) { inclusive = false }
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
            startDestination = Routes.PASSENGER_HOME,
            modifier = Modifier.padding(padding),
            enterTransition = pushEnter,
            exitTransition = pushExit,
            popEnterTransition = pushPopEnter,
            popExitTransition = pushPopExit
        ) {
            composable(
                Routes.PASSENGER_HOME,
                enterTransition = noTransitionEnter,
                exitTransition = noTransitionExit,
                popEnterTransition = noTransitionEnter,
                popExitTransition = noTransitionExit
            ) {
                PassengerHomeScreen(appState, passengerVm, parcelVm, innerNav)
            }
            composable(Routes.BOOK_RIDE) {
                BookRideScreen(passengerVm, innerNav)
            }
            composable("${Routes.PICK_PLACE}/{field}") { entry ->
                val field = PlaceField.entries.firstOrNull {
                    it.name == entry.arguments?.getString("field")
                } ?: PlaceField.DESTINATION
                LocationPickerScreen(
                    field = field,
                    vm = passengerVm,
                    savedPlacesVm = savedPlacesVm,
                    onManageSavedPlaces = { navController.navigate(Routes.SAVED_PLACES) },
                    onClose = { innerNav.popBackStack() }
                )
            }
            composable(Routes.FINDING_DRIVER) {
                FindingDriverScreen(passengerVm, negotiationVm, innerNav)
            }
            // NOTE: no AGREED_FARE destination here — the agreed-fare screen
            // renders inline inside FindingDriverNegotiationScreen once an
            // offer is accepted, so a separate route would only ever render
            // blank (and no code navigated to it).
            composable(Routes.GOODS_DELIVERY) {
                GoodsDeliveryScreen(goodsVm, innerNav)
            }
            composable(Routes.OFFLINE_REQUEST) {
                OfflineRequestScreen(offlineVm, appState.currentUser?.phone ?: "")
            }
            composable(Routes.DRIVER_FOUND) {
                DriverFoundScreen(passengerVm, innerNav)
            }
            composable(Routes.DRIVER_ARRIVAL) {
                DriverArrivalScreen(passengerVm, innerNav)
            }
            composable(Routes.ACTIVE_TRIP) {
                ActiveTripScreen(passengerVm, innerNav)
            }
            composable(
                Routes.MY_RIDES,
                enterTransition = noTransitionEnter,
                exitTransition = noTransitionExit,
                popEnterTransition = noTransitionEnter,
                popExitTransition = noTransitionExit
            ) {
                MyRidesScreen(passengerVm, innerNav)
            }
            composable(
                Routes.PARCEL,
                enterTransition = noTransitionEnter,
                exitTransition = noTransitionExit,
                popEnterTransition = noTransitionEnter,
                popExitTransition = noTransitionExit
            ) {
                ParcelBookingScreen(parcelVm, innerNav)
            }
            composable(Routes.PARCEL_TRACKING) {
                ParcelTrackingScreen(parcelVm, innerNav)
            }
            composable(
                Routes.ACTIVITY,
                enterTransition = noTransitionEnter,
                exitTransition = noTransitionExit,
                popEnterTransition = noTransitionEnter,
                popExitTransition = noTransitionExit
            ) {
                ActivityScreen(passengerVm, parcelVm, innerNav)
            }
            composable(
                Routes.PROFILE,
                enterTransition = noTransitionEnter,
                exitTransition = noTransitionExit,
                popEnterTransition = noTransitionEnter,
                popExitTransition = noTransitionExit
            ) {
                PassengerProfileScreen(appState, passengerVm, navController)
            }
        }
    }
}

/**
 * Selectable card option (vehicle / payment / role pickers): white card,
 * selected = royal-blue border + light royal-blue tint.
 */
@Composable
private fun OptionCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    // Animated selection state: fill, border colour and border width ease
    // over 160 ms (no animation change in the selection logic itself).
    val fill by animateColorAsState(
        if (selected) RoyalBlue.copy(alpha = 0.08f) else Color.White,
        tween(160), label = "optFill"
    )
    val stroke by animateColorAsState(
        if (selected) RoyalBlue else CardBorderGray,
        tween(160), label = "optStroke"
    )
    val strokeWidth by animateDpAsState(
        if (selected) 2.dp else 1.dp,
        tween(160), label = "optWidth"
    )
    Box(
        modifier = modifier
            .background(color = fill, shape = RoundedCornerShape(12.dp))
            .border(width = strokeWidth, color = stroke, shape = RoundedCornerShape(12.dp))
            .bubuClickable(onClick)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

/** Small radio circle for the vehicle pills (reference screen 1). */
@Composable
private fun RadioDot(selected: Boolean) {
    val ring by animateColorAsState(
        if (selected) RoyalBlue else Color.Gray, tween(160), label = "dotRing"
    )
    val dot by animateFloatAsState(
        if (selected) 1f else 0f, tween(160), label = "dotScale"
    )
    Box(
        modifier = Modifier
            .size(20.dp)
            .border(2.dp, ring, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .graphicsLayer { scaleX = dot; scaleY = dot }
                .background(RoyalBlue, CircleShape)
        )
    }
}

/**
 * Home, matching reference screen 2 ("Hello, Samira"): two-line greeting,
 * Ride / Food / Parcel quick actions, "Where to today?" banner with the
 * BUBU car hero, real "Your week at a glance" stats, then the agreed
 * functions (route card, Book a ride, Goods / Offline, saved places,
 * nearby drivers). No map on Home — the reference has the banner instead.
 */
@Composable
fun PassengerHomeScreen(appState: AppState, vm: PassengerViewModel, parcelVm: ParcelViewModel, nav: NavController) {
    val user = appState.currentUser
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    // Real weekly stats only: rides / parcels created in the last 7 days.
    // No fake percentages and no Meals column (no data source exists).
    val history by vm.history.collectAsState(initial = emptyList())
    val parcels by parcelVm.parcels.collectAsState(initial = emptyList())
    val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    val ridesThisWeek = history.count { it.createdAtMillis >= weekAgo }
    val parcelsThisWeek = parcels.count { it.createdAtMillis >= weekAgo }
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(
                stringResource(R.string.home_hello_small),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.Gray
            )
            Text(
                user?.fullName ?: "",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = RoyalBlue
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Quick actions: Ride / Food / Parcel (reference screen 2).
            BubuAppear(0) {
            Row(modifier = Modifier.fillMaxWidth()) {
                QuickAction(
                    label = stringResource(R.string.home_quick_ride),
                    icon = Icons.Filled.DirectionsCar,
                    iconTint = RoyalBlue,
                    onClick = { nav.navigate(Routes.BOOK_RIDE) },
                    modifier = Modifier.weight(1f)
                )
                QuickAction(
                    label = stringResource(R.string.home_quick_food),
                    icon = Icons.Filled.Restaurant,
                    iconTint = Burgundy,
                    onClick = { nav.navigate(Routes.GOODS_DELIVERY) },
                    modifier = Modifier.weight(1f)
                )
                QuickAction(
                    label = stringResource(R.string.home_quick_parcel),
                    icon = Icons.Filled.Inventory,
                    iconTint = RoyalBlue,
                    onClick = { nav.navigate(Routes.PARCEL) },
                    modifier = Modifier.weight(1f)
                )
            }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // "Where to today?" banner: text left, BUBU car hero right,
            // burgundy circular arrow → Book a ride.
            BubuAppear(1) {
            KherjaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row {
                            Text(
                                stringResource(R.string.home_where_to_1) + " ",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                stringResource(R.string.home_where_to_2),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = Burgundy
                            )
                        }
                        Text(
                            stringResource(R.string.home_where_to_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Burgundy, CircleShape)
                                .bubuClickable { nav.navigate(Routes.BOOK_RIDE) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.home_book_ride),
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    BubuCarHero(
                        modifier = Modifier
                            .weight(0.85f)
                            .height(132.dp)
                            .padding(start = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
            }
            KherjaSectionHeader(stringResource(R.string.home_week_glance))
            KherjaCard {
                Row(modifier = Modifier.fillMaxWidth()) {
                    WeekStat(
                        label = stringResource(R.string.home_stats_rides),
                        count = ridesThisWeek,
                        modifier = Modifier.weight(1f)
                    )
                    WeekStat(
                        label = stringResource(R.string.home_stats_parcels),
                        count = parcelsThisWeek,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Pickup → destination in ONE white card (pin icons, divider).
            KherjaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            stringResource(R.string.ride_pickup),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                        Text(pickup.displayName, style = MaterialTheme.typography.titleMedium)
                    }
                }
                HorizontalDivider(
                    color = CardBorderGray,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = Burgundy,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            stringResource(R.string.ride_destination),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                        Text(destination.displayName, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            CurrentRideBanner(vm, nav)
            // ONE primary button: "Book a ride".
            KherjaButton(
                text = stringResource(R.string.home_book_ride),
                onClick = { nav.navigate(Routes.BOOK_RIDE) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                KherjaSecondaryButton(
                    text = stringResource(R.string.home_goods),
                    onClick = { nav.navigate(Routes.GOODS_DELIVERY) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                KherjaSecondaryButton(
                    text = stringResource(R.string.home_offline),
                    onClick = { nav.navigate(Routes.OFFLINE_REQUEST) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            KherjaSectionHeader(stringResource(R.string.home_saved_places))
            Place.savedPlaces.forEach { place ->
                KherjaListRow(
                    title = place.displayName,
                    icon = Icons.Filled.LocationOn,
                    onClick = {
                        vm.setDestination(place)
                        nav.navigate(Routes.BOOK_RIDE)
                    },
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        }
    }
}

/** Icon + label quick action (Home): 56 dp light-grey rounded square. */
@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.bubuClickable(onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(LightGray, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** One weekly-stat cell: big bold real count + small grey label. */
@Composable
private fun WeekStat(label: String, count: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "$count",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
    }
}

@Composable
private fun BookRideScreen(vm: PassengerViewModel, nav: NavController) {
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    val vehicleType by vm.vehicleType.collectAsState()
    val estimates by vm.estimates.collectAsState()
    val estimating by vm.estimating.collectAsState()
    // Saveable: both survive the round trip to the place picker.
    var paymentMethod by rememberSaveable { mutableStateOf(PaymentMethod.CASH) }
    LaunchedEffect(pickup, destination) { vm.estimateFare() }
    val bookingError by vm.bookingError.collectAsState()
    val estimate = BookingRules.validEstimate(estimates, vehicleType)
    // inDrive-style: the passenger proposes a price. It starts at the server
    // estimate; an edit is kept only for this vehicle and these places.
    var editedFare by rememberSaveable(vehicleType, pickup.addressText, destination.addressText) {
        mutableStateOf<Double?>(null)
    }
    val proposedFare = editedFare ?: estimate?.fareDzd
    val carPrice = BookingRules.validEstimate(estimates, VehicleType.CAR)?.fareDzd
    val motoPrice = BookingRules.validEstimate(estimates, VehicleType.MOTORCYCLE)?.fareDzd

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground()) {
        item {
            // Hero: the BUBU car on the sky background, back button +
            // title overlaid — reference screen 1 ("Book a Ride").
            Box(modifier = Modifier.fillMaxWidth().height(260.dp)) {
                BubuCarHero(modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .padding(16.dp)
                        .size(40.dp)
                        .background(Color.White, CircleShape)
                        .bubuClickable { nav.popBackStack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color(0xFF111827),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    stringResource(R.string.ride_book_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF111827),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp)
                )
            }
        }
        item {
            Column(modifier = Modifier.padding(ScreenPadding)) {
            OfflineBanner()
            // Pickup / destination in one card; each row opens the picker.
            TripPlacesCard(
                pickup = pickup,
                destination = destination,
                onPick = { field -> nav.navigate("${Routes.PICK_PLACE}/${field.name}") },
                onSwap = vm::swapPlaces
            )
            KherjaSectionHeader(stringResource(R.string.ride_vehicle))
            Row {
                OptionCard(
                    selected = vehicleType == VehicleType.CAR,
                    onClick = { vm.setVehicleType(VehicleType.CAR) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                ) {
                    RadioDot(selected = vehicleType == VehicleType.CAR)
                    Spacer(modifier = Modifier.height(8.dp))
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = null,
                        tint = if (vehicleType == VehicleType.CAR) RoyalBlue else Color.Gray,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        stringResource(R.string.vehicle_car),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        carPrice?.let { formatDzd(it) } ?: "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
                OptionCard(
                    selected = vehicleType == VehicleType.MOTORCYCLE,
                    onClick = { vm.setVehicleType(VehicleType.MOTORCYCLE) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                ) {
                    RadioDot(selected = vehicleType == VehicleType.MOTORCYCLE)
                    Spacer(modifier = Modifier.height(8.dp))
                    Icon(
                        imageVector = Icons.Filled.TwoWheeler,
                        contentDescription = null,
                        tint = if (vehicleType == VehicleType.MOTORCYCLE) RoyalBlue else Color.Gray,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        stringResource(R.string.vehicle_motorcycle),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        motoPrice?.let { formatDzd(it) } ?: "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }
            // Total (reference screen 1): the fare that will be charged.
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.ride_total),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    proposedFare?.let { formatDzd(it) } ?: "—",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = RoyalBlue
                )
            }
            KherjaSectionHeader(stringResource(R.string.ride_fare))
            if (estimate != null && proposedFare != null) {
                FareCard(estimate)
                Spacer(modifier = Modifier.height(CardGap))
                ProposedPriceSection(
                    suggestedFare = estimate.fareDzd,
                    proposedFare = proposedFare,
                    onFareChange = { editedFare = it }
                )
            } else if (estimating) {
                BubuLoadingState(message = stringResource(R.string.common_loading))
            } else {
                Text(stringResource(R.string.ride_estimate_unavailable), color = Color.Gray)
                // Retrying cannot help while a place has no map position.
                if (PlaceSelection.hasCoordinates(pickup) &&
                    PlaceSelection.hasCoordinates(destination)
                ) {
                    KherjaTextButton(
                        text = stringResource(R.string.ride_estimate_retry),
                        onClick = vm::estimateFare
                    )
                }
            }
            KherjaSectionHeader(stringResource(R.string.payment_method))
            Row {
                OptionCard(
                    selected = paymentMethod == PaymentMethod.CASH,
                    onClick = { paymentMethod = PaymentMethod.CASH },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Money,
                        contentDescription = null,
                        tint = if (paymentMethod == PaymentMethod.CASH) RoyalBlue else Color.Gray,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        stringResource(R.string.payment_cash),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                OptionCard(
                    selected = paymentMethod == PaymentMethod.DIGITAL,
                    onClick = { paymentMethod = PaymentMethod.DIGITAL },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CreditCard,
                        contentDescription = null,
                        tint = if (paymentMethod == PaymentMethod.DIGITAL) RoyalBlue else Color.Gray,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        stringResource(R.string.payment_card),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            if (paymentMethod == PaymentMethod.DIGITAL) {
                Text(
                    stringResource(R.string.payment_digital_placeholder),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            AnimatedVisibility(visible = bookingError != null) {
                bookingError?.let {
                    BubuToast(
                        stringResource(bookingErrorRes(it)),
                        isError = true,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }
            // Always tappable so that a blocked booking explains itself.
            KherjaButton(
                text = stringResource(R.string.ride_confirm),
                onClick = {
                    vm.bookRide(paymentMethod, proposedFare) { nav.navigate(Routes.FINDING_DRIVER) }
                }
            )
            }
        }
    }
}

private fun bookingErrorRes(error: BookingError): Int = when (error) {
    BookingError.SAME_PLACE -> R.string.picker_same_place
    BookingError.MISSING_COORDINATES -> R.string.booking_error_coordinates
    BookingError.NO_ESTIMATE -> R.string.booking_error_estimate
    BookingError.INVALID_FARE -> R.string.booking_error_fare
    BookingError.REJECTED -> R.string.booking_error_rejected
}

@Composable
private fun FindingDriverScreen(vm: PassengerViewModel, negotiationVm: NegotiationViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val current = ride
    val agreed by negotiationVm.agreedRide.collectAsState()
    // An accepted counter-offer returns the assigned ride straight away.
    LaunchedEffect(agreed) {
        agreed?.let {
            if (it.id == vm.currentRide.value?.id) vm.adoptRide(it)
            negotiationVm.clearAgreed()
        }
    }
    // A driver can also accept the passenger's price: poll the ride itself.
    LaunchedEffect(current?.id) {
        while (true) {
            vm.refreshCurrentRide()
            kotlinx.coroutines.delay(5_000L)
        }
    }
    FollowRideStage(current, Routes.FINDING_DRIVER, nav)
    if (current != null &&
        (current.status == RideStatus.NO_DRIVER_FOUND || current.status == RideStatus.CANCELLED)
    ) {
        RideEndedState(current.status, nav)
        return
    }
    // Offers are polled in a cancellable loop by FindingDriverNegotiationScreen
    // (every 5s while the screen is shown); there is no one-shot load here.
    if (current != null && current.syncState != SyncState.PENDING_SYNC && current.syncState != SyncState.SYNC_FAILED) {
        FindingDriverNegotiationScreen(
            ride = current,
            negotiationVm = negotiationVm,
            nav = nav,
            onCancel = { vm.cancelRide(); nav.popBackStack() }
        )
        return
    }
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        OfflineBanner()
        Text(stringResource(R.string.ride_finding_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(16.dp))
        when {
            ride == null -> Text(stringResource(R.string.ride_finding_driver))
            ride!!.syncState == SyncState.SYNC_FAILED -> {
                SyncStateBadge(SyncState.SYNC_FAILED)
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.error_generic), color = Color(0xFF85003F))
                Spacer(modifier = Modifier.height(8.dp))
                KherjaButton(
                    text = stringResource(R.string.common_retry),
                    // Retry with the SAME proposed fare / payment method the
                    // failed booking used — a bare bookRide() would drop the
                    // passenger's proposed price and re-book at server fare.
                    // `current` is the local capture of the delegated `ride`
                    // (delegated properties cannot be smart-cast inside the
                    // onClick lambda); it is non-null in this branch.
                    onClick = { vm.bookRide(paymentMethod = current!!.paymentMethod, proposedFare = current!!.proposedFare) }
                )
            }
            ride!!.syncState == SyncState.PENDING_SYNC -> {
                SyncStateBadge(SyncState.PENDING_SYNC)
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.ride_waiting_sync))
                Text(
                    stringResource(R.string.ride_waiting_sync_detail),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
            else -> Text(stringResource(R.string.ride_finding_driver))
        }
        Spacer(modifier = Modifier.height(16.dp))
        KherjaButton(
            text = stringResource(R.string.ride_cancel),
            onClick = { vm.cancelRide(); nav.popBackStack() },
            isDestructive = true
        )
    }
}

@Composable
private fun ActiveTripScreen(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val phase by vm.phase.collectAsState()
    val paymentConfirmed by vm.paymentConfirmed.collectAsState()
    var stars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var paymentFailed by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    FollowRideStage(ride, Routes.ACTIVE_TRIP, nav)
    ride?.takeIf { it.status == RideStatus.CANCELLED }?.let {
        RideEndedState(it.status, nav)
        return
    }

    // Refresh the live ride every 8s while this screen
    // is shown. The LaunchedEffect's cancellation stops the loop on exit.
    LaunchedEffect(ride?.id) {
        while (true) {
            vm.refreshActiveTrip()
            kotlinx.coroutines.delay(8_000L)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.trip_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(12.dp))
            KherjaMap(
                pickup = ride?.pickup,
                dropoff = ride?.dropoff,
                driverLatitude = ride?.trip?.driverLatitude,
                driverLongitude = ride?.trip?.driverLongitude
            )
            Spacer(modifier = Modifier.height(CardGap))
            ride?.driver?.let { DriverCard(it, etaMinutes = ride?.etaMinutes) }
                ?: Text(stringResource(R.string.ride_finding_driver), color = Color.Gray)
            Spacer(modifier = Modifier.height(CardGap))
            SosShareRow(ride)
            Spacer(modifier = Modifier.height(CardGap))
            ride?.let {
                KherjaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                formatDzd(it.fareDzd),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            // Only show an ETA the server actually provided
                            // (no invented default), localized via resources.
                            it.etaMinutes?.let { eta ->
                                Text(
                                    stringResource(R.string.trip_eta_min, eta),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Gray
                                )
                            }
                        }
                        SyncStateBadge(it.syncState)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            if (phase == PassengerViewModel.BookingPhase.PAYMENT || phase == PassengerViewModel.BookingPhase.RATING) {
                BubuAppear {
                KherjaCard {
                    Text(stringResource(R.string.payment_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.payment_cash_note),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        stringResource(R.string.payment_digital_placeholder),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray
                    )
                    if (!paymentConfirmed) {
                        Spacer(modifier = Modifier.height(12.dp))
                        KherjaButton(
                            text = stringResource(R.string.payment_confirm),
                            // Cash only: creates the payment and confirms the
                            // cash handover server-side. Rating unlocks only on
                            // server confirmation; digital stays "coming soon".
                            onClick = {
                                scope.launch {
                                    vm.confirmCashPayment { ok -> paymentFailed = !ok }
                                }
                            }
                        )
                        if (paymentFailed) {
                            Text(
                                stringResource(R.string.error_generic),
                                color = Color.Red,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }
                }
            }
            if (phase == PassengerViewModel.BookingPhase.RATING && paymentConfirmed) {
                Spacer(modifier = Modifier.height(CardGap))
                BubuAppear {
                KherjaCard {
                    Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.titleMedium)
                    Row(modifier = Modifier.padding(vertical = 8.dp)) {
                        (1..5).forEach { value ->
                            // stringResource is @Composable: read it before the
                            // (non-composable) semantics lambda.
                            val rateLabel = stringResource(R.string.rating_rate_label, value)
                            val starScale by animateFloatAsState(
                                targetValue = if (value <= stars) 1.15f else 1f,
                                animationSpec = tween(120),
                                label = "star$value"
                            )
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .graphicsLayer { scaleX = starScale; scaleY = starScale }
                                    .bubuClickable { stars = value }
                                    .semantics { contentDescription = rateLabel },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (value <= stars) "★" else "☆",
                                    fontSize = 24.sp,
                                    color = if (value <= stars) RoyalBlue else Color.Gray
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text(stringResource(R.string.rating_comment)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KherjaButton(
                        text = stringResource(R.string.rating_submit),
                        onClick = {
                            // Only leave the rating screen when the rating was
                            // actually sent (or queued with a real trip id). If
                            // no trip id could be resolved the screen stays and
                            // shows the error instead of a false "done".
                            vm.submitRating(stars, comment.ifBlank { null }) { ok ->
                                if (ok) {
                                    nav.navigate(Routes.PASSENGER_HOME) {
                                        popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                                    }
                                }
                            }
                        }
                    )
                    val ratingError by vm.errorMessage.collectAsState()
                    if (ratingError == "rating_no_trip") {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.rating_no_trip),
                            color = Color.Red,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                }
            }
            if (BuildConfig.DEBUG &&
                (phase == PassengerViewModel.BookingPhase.FINDING_DRIVER ||
                    phase == PassengerViewModel.BookingPhase.ACTIVE_TRIP)
            ) {
                // DEBUG ONLY: demo progression for the offline/DEBUG flow —
                // the driver completes the trip and the rider moves to
                // payment. Gated on BuildConfig.DEBUG so it can NEVER fire
                // in a release build: the rider must only reach payment
                // after the server confirms the trip completed. Kept as a
                // small grey text button — clearly secondary, not a primary
                // action.
                Spacer(modifier = Modifier.height(16.dp))
                TextButton(
                    onClick = { vm.setPhase(PassengerViewModel.BookingPhase.PAYMENT) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(R.string.driver_trip_complete),
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun MyRidesScreen(vm: PassengerViewModel, nav: NavController) {
    val history by vm.history.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.rides_title), style = MaterialTheme.typography.headlineSmall)
            if (history.isEmpty()) {
                Text(
                    stringResource(R.string.rides_empty),
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        items(history) { ride ->
            KherjaCard(
                modifier = Modifier.padding(top = CardGap),
                // Opens the ride's detail (Active Trip screen). openRide
                // loads the ride from the server and returns its screen;
                // null (offline / unknown id) stays on the list.
                onClick = {
                    scope.launch {
                        vm.openRide(ride.id)?.let { nav.navigate(it) }
                    }
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${ride.pickupName} → ${ride.destinationName}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "${formatDzd(ride.fareDzd)} · ${ride.vehicleType} · ${stringResource(rideStatusLabelRes(ride.status))}",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    SyncStateBadge(ride.syncState)
                }
            }
        }
    }
}

@Composable
private fun ActivityScreen(passengerVm: PassengerViewModel, parcelVm: ParcelViewModel, nav: NavController) {
    val history by passengerVm.history.collectAsState(initial = emptyList())
    val parcels by parcelVm.parcels.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.activity_title), style = MaterialTheme.typography.headlineSmall)
            KherjaSectionHeader(stringResource(R.string.activity_rides))
            if (history.isEmpty()) {
                Text(stringResource(R.string.rides_empty), color = Color.Gray)
            }
            history.forEach { ride ->
                KherjaCard(
                    modifier = Modifier.padding(bottom = 8.dp),
                    // Opens the ride's detail (Active Trip screen).
                    onClick = {
                        scope.launch {
                            passengerVm.openRide(ride.id)?.let { nav.navigate(it) }
                        }
                    }
                ) {
                    Text(
                        "${ride.pickupName} → ${ride.destinationName}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        formatDzd(ride.fareDzd),
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            KherjaSectionHeader(stringResource(R.string.activity_parcels))
            if (parcels.isEmpty()) {
                Text(stringResource(R.string.parcels_empty), color = Color.Gray)
            }
            parcels.forEach { parcel ->
                KherjaCard(
                    modifier = Modifier.padding(bottom = 8.dp),
                    // Opens the parcel's tracking screen. openParcel loads
                    // it from the server; false (offline / unknown id)
                    // stays on the list.
                    onClick = {
                        scope.launch {
                            if (parcelVm.openParcel(parcel.id)) nav.navigate(Routes.PARCEL_TRACKING)
                        }
                    }
                ) {
                    Text(
                        parcel.recipientName,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        "${formatDzd(parcel.priceDzd)} — ${stringResource(parcelStageLabelRes(parcel.stage))}",
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PassengerProfileScreen(appState: AppState, vm: PassengerViewModel, outerNav: NavController) {
    val user = appState.currentUser
    val myRatings by vm.myRatings.collectAsState()
    LaunchedEffect(user?.id) {
        user?.id?.let { vm.loadMyRatings(it) }
    }
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(ScreenPadding)) {
        OfflineBanner()
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        // Header card: avatar + name + phone + ★ rating row.
        KherjaCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KherjaAvatar(user?.fullName ?: "—")
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        user?.fullName ?: "—",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(user?.phone ?: "—", color = Color.Gray)
                    // stringResource is @Composable, so it must be read
                    // outside the (non-composable) semantics lambda.
                    val userRatingLabel = stringResource(R.string.rating_rated_label, "%.1f".format(user?.averageRating ?: 5.0))
                    Text(
                        "★ ${"%.1f".format(user?.averageRating ?: 5.0)}",
                        color = RoyalBlue,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics {
                            contentDescription = userRatingLabel
                        }
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        if (myRatings.isNotEmpty()) {
            Text(stringResource(R.string.rating_title), style = MaterialTheme.typography.titleMedium)
            myRatings.forEach { rating ->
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
            Spacer(modifier = Modifier.height(16.dp))
        }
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
                title = stringResource(R.string.notifications_title),
                icon = Icons.Filled.Notifications,
                onClick = { outerNav.navigate(Routes.NOTIFICATIONS) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaListRow(
                title = stringResource(R.string.profile_support),
                icon = Icons.Filled.HelpOutline,
                onClick = { outerNav.navigate(Routes.SUPPORT) }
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
                        outerNav.navigate(Routes.AUTH_PHONE) {
                            popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                        }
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
