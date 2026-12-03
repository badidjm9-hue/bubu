package dz.kherja.app.ui.screens.passenger

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.Wallet
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.theme.BubuBellButton
import dz.kherja.app.ui.theme.BubuCarHero
import dz.kherja.app.ui.theme.BubuLeafTabs
import dz.kherja.app.ui.theme.BubuPebbleStars
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaListRow
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.softCardShadow
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.viewmodel.BubuChatViewModel
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.NegotiationViewModel
import dz.kherja.app.ui.viewmodel.OfflineViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.PassengerViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import kotlinx.coroutines.launch
import dz.kherja.app.ui.viewmodel.SettingsViewModel
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.theme.PremiumInk
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.premiumPageBackground
import dz.kherja.app.ui.shared.BubuDestructiveButton
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import dz.kherja.app.ui.shared.BubuBottomNavBar
import dz.kherja.app.ui.shared.bubuNavItemColors
import dz.kherja.app.ui.theme.BubuTideProgress
import dz.kherja.app.ui.theme.premiumSoftShadow

/**
 * Passenger flow: Home → BookRide → FindingDriver → ActiveTrip → Payment →
 * Rating, plus My Rides / Parcel / Activity / Profile tabs.
 * Mirrors the iOS passenger screens (P-01..P-13).
 *
 * P-03 (Choose a Ride), P-14 (Moto Ride Booking) and P-15 (Parcel Courier
 * On The Way) live in [Routes] as CHOOSE_RIDE / MOTO_RIDE / PARCEL_COURIER.
 * P-02 Confirm navigates to P-03 (car) or P-14 (moto) with the proposed
 * fare + payment method; both book with [PassengerViewModel.bookRide] and
 * continue to FindingDriver. Parcel booking navigates to P-15, whose Track
 * Live button opens Parcel Tracking.
 */

private fun chooseRideRoute(fare: Double, paymentMethod: PaymentMethod): String =
    "choose_ride?fare=${fare.toInt()}&payment=${paymentMethod.name}"

private fun motoRideRoute(fare: Double, paymentMethod: PaymentMethod): String =
    "moto_ride?fare=${fare.toInt()}&payment=${paymentMethod.name}"

/** Parses the `fare` / `payment` nav args of the P-03 / P-14 routes. */
private fun fareArg(entry: androidx.navigation.NavBackStackEntry): Double =
    entry.arguments?.getString("fare")?.toDoubleOrNull() ?: 320.0

private fun paymentArg(entry: androidx.navigation.NavBackStackEntry): PaymentMethod =
    runCatching { PaymentMethod.valueOf(entry.arguments?.getString("payment") ?: "CASH") }
        .getOrDefault(PaymentMethod.CASH)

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
    foodVm: FoodViewModel,
    savedPlacesVm: SavedPlacesViewModel? = null,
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
            // Premium frosted-glass bottom bar (Phase 3): translucent
            // white, no tonal elevation, Soft Blue pill behind the
            // selected tab — the bar floats above the page.
            BubuBottomNavBar {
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
                        colors = bubuNavItemColors()
                    )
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
                PassengerHomeScreen(appState, passengerVm, parcelVm, innerNav, navController)
            }
            composable(Routes.BOOK_RIDE) {
                BookRideScreen(passengerVm, innerNav)
            }
            composable(
                Routes.CHOOSE_RIDE,
                arguments = listOf(
                    navArgument("fare") { type = NavType.StringType; defaultValue = "320" },
                    navArgument("payment") { type = NavType.StringType; defaultValue = "CASH" }
                )
            ) { entry ->
                ChooseRideScreen(passengerVm, innerNav, fareArg(entry), paymentArg(entry))
            }
            composable(
                Routes.MOTO_RIDE,
                arguments = listOf(
                    navArgument("fare") { type = NavType.StringType; defaultValue = "250" },
                    navArgument("payment") { type = NavType.StringType; defaultValue = "CASH" }
                )
            ) { entry ->
                MotoRideBookingScreen(passengerVm, innerNav, fareArg(entry), paymentArg(entry))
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
            composable(Routes.FOOD_RESTAURANTS) {
                RestaurantsScreen(foodVm, innerNav)
            }
            composable(
                Routes.FOOD_MENU,
                arguments = listOf(
                    navArgument("restaurantId") { type = NavType.StringType }
                )
            ) { entry ->
                RestaurantMenuScreen(
                    foodVm,
                    entry.arguments?.getString("restaurantId") ?: "",
                    innerNav
                )
            }
            composable(Routes.FOOD_CART) {
                FoodCartScreen(foodVm, innerNav)
            }
            composable(Routes.FOOD_CHECKOUT) {
                FoodCheckoutScreen(foodVm, innerNav, savedPlacesVm)
            }
            composable(Routes.OFFLINE_REQUEST) {
                OfflineRequestScreen(offlineVm, appState.currentUser?.phone ?: "")
            }
            composable(Routes.ACTIVE_TRIP) {
                ActiveTripScreen(passengerVm, innerNav)
            }
            composable(Routes.RIDE_RECEIPT) {
                RideReceiptScreen(passengerVm, innerNav)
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
                // Stitch P40 parcel home (hub): the booking form moved to
                // PARCEL_BOOK; the tab stays the hub.
                ParcelHomeScreen(parcelVm, innerNav)
            }
            composable(Routes.PARCEL_BOOK) {
                ParcelBookingScreen(parcelVm, innerNav)
            }
            // Stitch P32 delivery hub (food + goods) and P55 honest
            // wallet (cash by default, real transaction history only).
            composable(Routes.DELIVERY_HUB) {
                DeliveryHomeScreen(goodsVm, innerNav, navController)
            }
            composable(Routes.WALLET) {
                WalletScreen(passengerVm, parcelVm, goodsVm, innerNav)
            }
            composable(Routes.PARCEL_TRACKING) {
                ParcelTrackingScreen(parcelVm, innerNav)
            }
            composable(Routes.PARCEL_COURIER) {
                ParcelCourierOnTheWayScreen(parcelVm, innerNav)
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
                PassengerProfileScreen(appState, passengerVm, navController, innerNav)
            }
        }
    }
}

/** Small radio circle for the vehicle pills (reference screen 1). */
@Composable
private fun RadioDot(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .border(2.dp, if (selected) RoyalBlue else SecondaryGray, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(RoyalBlue, CircleShape)
            )
        }
    }
}

/**
 * Prototype top bar (P-02..P-15): white circular back button, centred bold
 * title, optional trailing slot (same 40 dp circle so the title stays centred).
 */
@Composable
private fun TopBar(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .softCardShadow()
                .background(Color.White, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = PremiumInk,
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        Row(
            modifier = Modifier.size(40.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { trailing() }
    }
}

/** Thin rounded progress bar (P-04 search, P-06 trip, P-15 courier). */
@Composable
private fun ProgressBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(7.dp)
            .background(CardBorderGray, RoundedCornerShape(99.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .height(7.dp)
                .background(color, RoundedCornerShape(99.dp))
        )
    }
}

/** Share-trip intent (same text as SosShareRow): system share sheet. */
private fun shareTrip(context: Context, ride: dz.kherja.app.data.model.RideRequest?) {
    val text = if (ride != null) {
        context.getString(
            R.string.safety_share_text,
            ride.pickup.displayName,
            ride.dropoff.displayName,
            ride.driver?.user?.fullName ?: "—",
            ride.driver?.vehicle?.displayName ?: "—",
            ride.fareDzd.toInt()
        ) + " https://maps.google.com/?q=" +
            (ride.pickup.latitude ?: 36.745).toString() + "," +
            (ride.pickup.longitude ?: 3.035).toString()
    } else {
        "BUBU"
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.safety_share_trip)))
}

/** Opens the dialler for a phone number (ACTION_DIAL: dials, never calls silently). */
private fun dialPhone(context: Context, phone: String?) {
    if (phone.isNullOrBlank()) return
    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")))
}

/** Opens the SMS composer for a phone number (no body prefilled). */
private fun smsPhone(context: Context, phone: String?) {
    if (phone.isNullOrBlank()) return
    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone")))
}

/**
 * Home, matching reference screen 2 ("Hello, Samira"): two-line greeting,
 * Ride / Food / Delivery quick actions, "Where to today?" banner with the
 * BUBU car hero, then the agreed functions (route card, Book a ride,
 * Goods / Offline, saved places, nearby drivers). No map on Home — the
 * reference has the banner instead.
 */
/**
 * Home (P-01), matching the approved prototype in order: greeting +
 * bell (with dot) + wallet, Ride / Moto / Parcel quick cards, the
 * "Where to today?" banner with the BUBU car hero, "Your week at a
 * glance" (real counts: rides / moto / parcels this week — the
 * prototype's +20% / +10% / +15% deltas are NOT shown: no data source
 * exists for them), Saved places in one card, then the agreed functions
 * (route card, Book a ride, Goods / Offline, nearby drivers). No map on
 * Home — the reference has the banner instead.
 *
 * Prototype gaps kept honest (see report): Saved places show the real
 * saved places (Hay Hydra, Grande Poste, airport) — the model has no
 * Home / Work labels and no Bab Ezzouar entry. The bell opens Activity
 * (P-13, where notifications live); the wallet icon opens Profile
 * (P-08, where the wallet card lives). "Edit" opens Profile too — no
 * saved-places editor exists in the passenger NavHost yet.
 */
/** Stitch P13 greeting: time-aware ("Good morning, Samira" in the morning). */
@Composable
private fun homeGreeting(): String {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return stringResource(
        when (hour) {
            in 5..11 -> R.string.home_greeting_morning
            in 12..17 -> R.string.home_greeting_afternoon
            else -> R.string.home_greeting_evening
        }
    )
}

@Composable
fun PassengerHomeScreen(
    appState: AppState,
    vm: PassengerViewModel,
    parcelVm: ParcelViewModel,
    nav: NavController,
    outerNav: NavController
) {
    val user = appState.currentUser
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    // Real weekly stats only: rides / parcels created in the last 7 days.
    val history by vm.history.collectAsState(initial = emptyList())
    val parcels by parcelVm.parcels.collectAsState(initial = emptyList())
    val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    val ridesThisWeek = history.count { it.createdAtMillis >= weekAgo }
    val parcelsThisWeek = parcels.count { it.createdAtMillis >= weekAgo }
    var homeTab by remember { mutableIntStateOf(0) }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            // Greeting + bell (dot) + wallet, prototype order.
            // Stitch P13: "Good morning, Samira" — time-aware greeting
            // (morning / afternoon / evening) + the real user name.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        homeGreeting(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryGray
                    )
                    Text(
                        user?.fullName ?: "",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                }
                // Bell Toggle moment: the bell swings on tap; the badge
                // pops when there is real activity this week.
                BubuBellButton(
                    hasBadge = ridesThisWeek + parcelsThisWeek > 0,
                    onClick = { nav.navigate(Routes.ACTIVITY) }
                )
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(40.dp)
                        .softCardShadow()
                        .background(Color.White, CircleShape)
                        .clickable { nav.navigate(Routes.WALLET) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Wallet,
                        contentDescription = stringResource(R.string.wallet_title),
                        tint = PremiumInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Board Row 2 search bar: tap opens Book a ride.
            BubuCard(onClick = { nav.navigate(Routes.BOOK_RIDE) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = SecondaryGray,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        stringResource(R.string.home_search_destination),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryGray,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Stitch P13 "Ask BUBU AI" card — opens the REAL BUBU chat
            // (outer nav: the inner NavHost has no BUBU_CHAT route).
            BubuCard(onClick = { outerNav.navigate(Routes.BUBU_CHAT) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(SoftBlue, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    ) {
                        Text(
                            stringResource(R.string.home_ask_bubu),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.home_ask_bubu_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                    Text(
                        stringResource(R.string.common_continue),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowForward,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(18.dp).padding(start = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Board Row 2 tabs (Leaf Tabs moment): Ride / Food / Delivery.
            BubuLeafTabs(
                tabs = listOf(
                    stringResource(R.string.home_quick_ride),
                    stringResource(R.string.home_quick_food),
                    stringResource(R.string.home_quick_delivery)
                ),
                selectedIndex = homeTab,
                onSelect = { index ->
                    homeTab = index
                    when (index) {
                        0 -> nav.navigate(Routes.BOOK_RIDE)
                        1 -> nav.navigate(Routes.FOOD_RESTAURANTS)
                        else -> nav.navigate(Routes.DELIVERY_HUB)
                    }
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
            // Stitch P13 quick actions: Ride / Food / Delivery / Parcels
            // — no Business tile (confirmed omitted, no backend).
            Row(modifier = Modifier.fillMaxWidth()) {
                QuickAction(
                    label = stringResource(R.string.home_quick_ride),
                    icon = Icons.Filled.DirectionsCar,
                    iconTint = RoyalBlue,
                    onClick = {
                        vm.setVehicleType(VehicleType.CAR)
                        nav.navigate(Routes.BOOK_RIDE)
                    },
                    modifier = Modifier.weight(1f).padding(end = 3.dp)
                )
                QuickAction(
                    label = stringResource(R.string.home_quick_food),
                    icon = Icons.Filled.Restaurant,
                    iconTint = Burgundy,
                    onClick = { nav.navigate(Routes.FOOD_RESTAURANTS) },
                    modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                )
                QuickAction(
                    label = stringResource(R.string.home_quick_delivery),
                    icon = Icons.Filled.LocalShipping,
                    iconTint = RoyalBlue,
                    onClick = { nav.navigate(Routes.DELIVERY_HUB) },
                    modifier = Modifier.weight(1f).padding(horizontal = 3.dp)
                )
                QuickAction(
                    label = stringResource(R.string.home_quick_parcel),
                    icon = Icons.Filled.Inventory,
                    iconTint = Burgundy,
                    onClick = { nav.navigate(Routes.PARCEL_HOME) },
                    modifier = Modifier.weight(1f).padding(start = 3.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            // "Where to today?" banner: gradient card, text left, BUBU car
            // hero right, burgundy circular arrow → Book a ride.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .softCardShadow()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                RoyalBlue.copy(alpha = 0.10f),
                                Burgundy.copy(alpha = 0.10f)
                            )
                        ),
                        RoundedCornerShape(20.dp)
                    )
                    .clip(RoundedCornerShape(20.dp))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(16.dp)
                    ) {
                        Text(
                            stringResource(R.string.home_where_to_1),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.home_where_to_2),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Burgundy
                        )
                        Text(
                            stringResource(R.string.home_where_to_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(Burgundy, CircleShape)
                                .clickable { nav.navigate(Routes.BOOK_RIDE) },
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
                            .padding(12.dp)
                            .softCardShadow()
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Stitch P13 "Ride Smart" banner → Book a ride. The Stitch
            // copy claims "20% OFF" — there is no promo engine, so no
            // discount is claimed here; the card shows the real
            // reference fares instead (Economy 320 · Comfort 470 ·
            // Moto 250 DZD).
            BubuCard(onClick = { nav.navigate(Routes.BOOK_RIDE) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.home_ride_smart),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Burgundy
                        )
                        Text(
                            stringResource(R.string.home_ride_smart_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.home_book_ride),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue
                        )
                    }
                    BubuCarHero(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Stitch P13 "Popular Services": BUBU Rides (real fares) +
            // BUBU Delivery (flat 150 DZD food fee). No Business tile.
            KherjaSectionHeader(stringResource(R.string.home_popular_services))
            Row(modifier = Modifier.fillMaxWidth()) {
                BubuCard(
                    onClick = { nav.navigate(Routes.BOOK_RIDE) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DirectionsCar,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        stringResource(R.string.home_service_rides),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        stringResource(R.string.home_service_rides_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                    Text(
                        stringResource(R.string.home_service_rides_fares),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = RoyalBlue,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                BubuCard(
                    onClick = { nav.navigate(Routes.DELIVERY_HUB) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalShipping,
                        contentDescription = null,
                        tint = Burgundy,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        stringResource(R.string.home_service_delivery),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        stringResource(R.string.home_service_delivery_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                    Text(
                        stringResource(R.string.home_service_delivery_fee),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Burgundy,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Pickup → destination in ONE white card (pin icons, divider).
            BubuCard {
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
                            color = SecondaryGray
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
                            color = SecondaryGray
                        )
                        Text(destination.displayName, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // ONE primary button: "Book a ride".
            BubuPrimaryButton(
                text = stringResource(R.string.home_book_ride),
                onClick = { nav.navigate(Routes.BOOK_RIDE) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row {
                BubuSecondaryButton(
                    text = stringResource(R.string.home_goods),
                    onClick = { nav.navigate(Routes.GOODS_DELIVERY) },
                    modifier = Modifier.weight(1f).padding(end = 4.dp)
                )
                BubuSecondaryButton(
                    text = stringResource(R.string.home_offline),
                    onClick = { nav.navigate(Routes.OFFLINE_REQUEST) },
                    modifier = Modifier.weight(1f).padding(start = 4.dp)
                )
            }
            // Board Row 2 "Popular places": Home / Work rows — tap a
            // place to book a ride there.
            KherjaSectionHeader(stringResource(R.string.home_popular_places))
            BubuCard {
                PopularPlaceRow(
                    icon = Icons.Filled.Home,
                    label = stringResource(R.string.home_popular_home),
                    address = Place.hayHydra.addressText,
                    onClick = {
                        vm.setDestination(Place.hayHydra)
                        nav.navigate(Routes.BOOK_RIDE)
                    }
                )
                HorizontalDivider(
                    color = CardBorderGray,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                PopularPlaceRow(
                    icon = Icons.Filled.Work,
                    label = stringResource(R.string.home_popular_work),
                    address = Place.grandePoste.addressText,
                    onClick = {
                        vm.setDestination(Place.grandePoste)
                        nav.navigate(Routes.BOOK_RIDE)
                    }
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(LightGray, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        stringResource(R.string.home_nearby_drivers, 3),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(start = 12.dp).weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(
                                PremiumSuccessGreen,
                                androidx.compose.foundation.shape.CircleShape
                            )
                    )
                }
            }
        }
    }
}

/** Quick-action card (Home): white card with a large tinted icon + label. */
@Composable
private fun QuickAction(
    label: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .softCardShadow()
                .background(Color.White, RoundedCornerShape(16.dp))
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(32.dp)
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

/** One "Popular places" row: icon + label + address, tap to book there. */
@Composable
private fun PopularPlaceRow(
    icon: ImageVector,
    label: String,
    address: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(LightGray, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RoyalBlue,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                address,
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = SecondaryGray,
            modifier = Modifier.size(20.dp)
        )
    }
}

/**
 * P-02 Book a Ride, prototype order: top bar, BUBU car hero, route box
 * (pickup / destination with swap), Car / Moto pills, Total + "Cash ·
 * CIB accepted", Confirm ride, free-cancellation note. The fare
 * negotiation (propose-price slider) and the tier choice live on P-03
 * now; Confirm navigates to P-03 (car) or P-14 (moto) with the proposed
 * fare + payment method — the booking itself still goes through
 * [PassengerViewModel.bookRide] from there.
 */
@Composable
internal fun BookRideScreen(vm: PassengerViewModel, nav: NavController) {
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    val vehicleType by vm.vehicleType.collectAsState()
    var pickupText by remember { mutableStateOf(pickup.displayName) }
    var destText by remember { mutableStateOf(destination.displayName) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    // inDrive-style: the passenger proposes a price (default = the
    // reference fare). Keyed on vehicleType: switching CAR ↔ MOTORCYCLE
    // resets the proposal to that vehicle's reference fare (320 / 250 DA).
    // Car defaults to Economy 320 DA, not Comfort 470 DA (build #15: the
    // total showed 470 with Car selected).
    var proposedFare by remember(vehicleType) {
        mutableDoubleStateOf(if (vehicleType == VehicleType.CAR) 320.0 else 250.0)
    }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground()) {
        item {
            Column(modifier = Modifier.padding(ScreenPadding)) {
                TopBar(
                    title = stringResource(R.string.ride_book_title),
                    onBack = { nav.popBackStack() }
                )
                OfflineBanner()
                // Hero: the BUBU car on the sky background (prototype P-02).
                BubuCarHero(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .softCardShadow()
                        .clip(RoundedCornerShape(20.dp))
                )
                Spacer(modifier = Modifier.height(CardGap))
                // Route box: pickup / destination fields with dots + swap.
                BubuCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            OutlinedTextField(
                                value = pickupText,
                                onValueChange = {
                                    pickupText = it
                                    vm.setPickup(Place(addressText = it, latitude = pickup.latitude, longitude = pickup.longitude))
                                },
                                label = { Text(stringResource(R.string.ride_pickup)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = RoyalBlue
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                            HorizontalDivider(
                                color = CardBorderGray,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                            OutlinedTextField(
                                value = destText,
                                onValueChange = {
                                    destText = it
                                    vm.setDestination(Place(addressText = it, latitude = destination.latitude, longitude = destination.longitude))
                                },
                                label = { Text(stringResource(R.string.ride_destination)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.LocationOn,
                                        contentDescription = null,
                                        tint = Burgundy
                                    )
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(40.dp)
                                .background(LightGray, CircleShape)
                                .clickable {
                                    val tmpText = pickupText
                                    pickupText = destText
                                    destText = tmpText
                                    val tmpPlace = pickup
                                    vm.setPickup(destination)
                                    vm.setDestination(tmpPlace)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "⇅",
                                style = MaterialTheme.typography.titleMedium,
                                color = RoyalBlue
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
                Row {
                    VehiclePill(
                        selected = vehicleType == VehicleType.CAR,
                        onClick = { vm.setVehicleType(VehicleType.CAR) },
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = if (vehicleType == VehicleType.CAR) RoyalBlue else SecondaryGray,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            stringResource(R.string.vehicle_car),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp).weight(1f)
                        )
                        RadioDot(selected = vehicleType == VehicleType.CAR)
                    }
                    VehiclePill(
                        selected = vehicleType == VehicleType.MOTORCYCLE,
                        onClick = { vm.setVehicleType(VehicleType.MOTORCYCLE) },
                        // The Moto pill gets the wider share: "Motorcycle"
                        // is the longer label and used to break mid-word
                        // ("Motorcycl e") in the narrower pill (build #15).
                        modifier = Modifier.weight(1.25f).padding(start = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TwoWheeler,
                            contentDescription = null,
                            tint = if (vehicleType == VehicleType.MOTORCYCLE) Burgundy else SecondaryGray,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            stringResource(R.string.vehicle_motorcycle),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 8.dp).weight(1f)
                        )
                        RadioDot(selected = vehicleType == VehicleType.MOTORCYCLE)
                    }
                }
                // Total (prototype P-02): the fare that will be charged.
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            stringResource(R.string.ride_total),
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryGray
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${proposedFare.toInt()}",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue
                            )
                            Text(
                                " DA",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SecondaryGray,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    KherjaStatusPill(
                        text = "Cash · CIB accepted",
                        color = RoyalBlue
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                BubuPrimaryButton(
                    text = "Confirm ride →",
                    onClick = {
                        if (vehicleType == VehicleType.MOTORCYCLE) {
                            nav.navigate(motoRideRoute(proposedFare, paymentMethod))
                        } else {
                            nav.navigate(chooseRideRoute(proposedFare, paymentMethod))
                        }
                    }
                )
                Text(
                    "Free cancellation within 2 minutes",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                )
            }
        }
    }
}

/** Horizontal selection pill (P-02 Car / Moto): icon + label + radio. */
@Composable
private fun VehiclePill(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Box(
        modifier = modifier
            .softCardShadow()
            .background(
                color = if (selected) RoyalBlue.copy(alpha = 0.08f) else Color.White,
                shape = RoundedCornerShape(16.dp)
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) RoyalBlue else CardBorderGray,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) { content() }
    }
}

/** One route line: coloured dot + label + value (P-14 / P-04 summary). */
@Composable
private fun RouteLine(dotColor: Color, squareDot: Boolean, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .background(
                    dotColor,
                    if (squareDot) RoundedCornerShape(2.dp) else CircleShape
                )
        )
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = SecondaryGray)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
    }
}

/** A ride tier on P-03 (prototype prices/ETAs — see report). */
private data class RideTier(
    val name: String,
    val description: String,
    val fareDzd: Int,
    val etaText: String,
    val vehicleType: VehicleType
)

private val rideTiers = listOf(
    RideTier("Moto", "Fastest in traffic · 1 person", 250, "3 min away", VehicleType.MOTORCYCLE),
    RideTier("Economy", "Affordable everyday rides", 320, "4 min away", VehicleType.CAR),
    RideTier("Comfort", "Newer cars · extra legroom", 470, "4 min away", VehicleType.CAR),
    RideTier("XL Van", "Up to 6 seats · luggage", 1200, "7 min away", VehicleType.CAR)
)

/**
 * P-03 Choose a Ride, prototype order: top bar, map, "8.4 km · 18 min" +
 * "3 cars nearby", four tier rows (Moto / Economy / Comfort selected / XL
 * Van), propose-your-price, Cash card, "Book {tier} · {fare} DA".
 * Booking still goes through [PassengerViewModel.bookRide] with the
 * selected tier's fare as the proposed price.
 *
 * Prototype gaps kept honest (see report): the tier fares/ETAs and the
 * "8.4 km · 18 min" / "3 cars nearby" header are the prototype's fixed
 * reference values (the server estimate is used for the header when it
 * carries a distance/duration). The "Promo KHERJA20 −20% applied" row was
 * removed (coordinator fix): no promo engine exists, so the claim was false.
 */
@Composable
internal fun ChooseRideScreen(
    vm: PassengerViewModel,
    nav: NavController,
    proposedFare: Double,
    paymentMethod: PaymentMethod
) {
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    val estimates by vm.estimates.collectAsState()
    val vehicleType by vm.vehicleType.collectAsState()
    // The incoming proposed fare picks the tier when it matches one;
    // anything else (e.g. a stale 850 DA) falls back to the selected
    // tier's fare — "Propose your price" must default to the selected
    // tier fare (320 / 470 / 250), never to the old 850 DA (build #15).
    val initialTier = when {
        vehicleType == VehicleType.MOTORCYCLE -> rideTiers[0]
        proposedFare == 320.0 -> rideTiers[1]
        proposedFare == 1200.0 -> rideTiers[3]
        else -> rideTiers[2]
    }
    var selectedTier by remember(proposedFare, vehicleType) {
        mutableStateOf(initialTier)
    }
    var selectedFare by remember(proposedFare) {
        mutableDoubleStateOf(
            if (rideTiers.any { it.fareDzd.toDouble() == proposedFare }) proposedFare
            else initialTier.fareDzd.toDouble()
        )
    }
    var payment by remember(paymentMethod) { mutableStateOf(paymentMethod) }
    val carEstimate = estimates.firstOrNull { it.vehicleType == VehicleType.CAR }
    val distanceText = if (carEstimate?.distanceKm != null) {
        "%.1f km · %d min".format(
            carEstimate.distanceKm,
            carEstimate.durationMinutes ?: carEstimate.etaMinutes
        )
    } else {
        "8.4 km · 18 min"
    }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            TopBar(
                title = "Choose a Ride",
                onBack = { nav.popBackStack() }
            )
            OfflineBanner()
            KherjaMap(pickup = pickup, dropoff = destination)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    distanceText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    modifier = Modifier.weight(1f)
                )
                KherjaStatusPill(text = "3 cars nearby", color = RoyalBlue)
            }
            Spacer(modifier = Modifier.height(CardGap))
            rideTiers.forEach { tier ->
                val selected = tier == selectedTier
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .softCardShadow()
                        .background(
                            color = if (selected) RoyalBlue.copy(alpha = 0.06f) else Color.White,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) RoyalBlue else CardBorderGray,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            selectedTier = tier
                            selectedFare = tier.fareDzd.toDouble()
                        }
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (tier.vehicleType == VehicleType.MOTORCYCLE) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(36.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        ) {
                            Text(
                                tier.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                tier.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                formatDzd(tier.fareDzd),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue
                            )
                            Text(
                                tier.etaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray
                            )
                        }
                        Box(modifier = Modifier.padding(start = 12.dp)) {
                            RadioDot(selected = selected)
                        }
                    }
                }
            }
            ProposedPriceSection(
                suggestedFare = selectedTier.fareDzd.toDouble(),
                proposedFare = selectedFare,
                onFareChange = { selectedFare = it },
                paymentMethod = payment
            )
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (payment == PaymentMethod.CASH) stringResource(R.string.payment_cash)
                        else stringResource(R.string.payment_card),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Change ›",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.clickable {
                            payment = if (payment == PaymentMethod.CASH) PaymentMethod.DIGITAL else PaymentMethod.CASH
                        }
                    )
                }
            }
            if (payment == PaymentMethod.DIGITAL) {
                Text(
                    stringResource(R.string.payment_digital_placeholder),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            // Stitch P20: "Submit Offer • {fare} DZD" — the ride is
            // created with the proposed fare (status `offered`); drivers
            // accept or counter-offer. Default is the selected tier fare
            // (320 / 470 / 250), never a stale 850.
            BubuPrimaryButton(
                text = stringResource(R.string.negotiation_submit_offer, selectedFare.toInt()),
                onClick = {
                    vm.setVehicleType(selectedTier.vehicleType)
                    vm.bookRide(payment, selectedFare) { nav.navigate(Routes.FINDING_DRIVER) }
                }
            )
        }
    }
}

/**
 * P-14 Moto Ride Booking, prototype order: top bar ("Moto Ride" +
 * "Fastest" chip), gradient hero (moto + "Beat the traffic — arrive in
 * ~12 min"), map, route box, Yacine M. driver card + chips, requirement
 * chips, Total · Moto, "Confirm Moto · 250 DA" (burgundy), helmet note.
 *
 * Prototype gap kept honest (see report): Yacine M. (Yamaha MT-03,
 * 4.8, plate 055 16 DZ, 3 min away) is the prototype's preview driver
 * shown before matching — he is NOT a live matched driver. The booking
 * itself still goes through [PassengerViewModel.bookRide] as a
 * motorcycle ride and continues to FindingDriver.
 */
@Composable
internal fun MotoRideBookingScreen(
    vm: PassengerViewModel,
    nav: NavController,
    proposedFare: Double,
    paymentMethod: PaymentMethod
) {
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .softCardShadow()
                        .background(Color.White, CircleShape)
                        .clickable { nav.popBackStack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = PremiumInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    "Moto Ride",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                KherjaStatusPill(text = "Fastest", color = Burgundy)
            }
            OfflineBanner()
            // Hero: burgundy/blue gradient, moto glyph, prototype caption.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .softCardShadow()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                Burgundy.copy(alpha = 0.10f),
                                RoyalBlue.copy(alpha = 0.10f)
                            )
                        ),
                        RoundedCornerShape(20.dp)
                    )
                    .clip(RoundedCornerShape(20.dp))
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.TwoWheeler,
                        contentDescription = null,
                        tint = Burgundy,
                        modifier = Modifier.size(72.dp)
                    )
                    Text(
                        "Beat the traffic — arrive in ~12 min",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Burgundy,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            KherjaMap(pickup = pickup, dropoff = destination)
            Spacer(modifier = Modifier.height(CardGap))
            // Route box (display rows + swap).
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        RouteLine(
                            dotColor = RoyalBlue,
                            squareDot = false,
                            label = "Pickup location",
                            value = pickup.displayName
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        RouteLine(
                            dotColor = Burgundy,
                            squareDot = true,
                            label = "Destination",
                            value = destination.displayName
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(40.dp)
                            .background(LightGray, CircleShape)
                            .clickable {
                                val tmpPlace = pickup
                                vm.setPickup(destination)
                                vm.setDestination(tmpPlace)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "⇅",
                            style = MaterialTheme.typography.titleMedium,
                            color = RoyalBlue
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            // Yacine M. — prototype preview driver (see doc above).
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Burgundy, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "YM",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Yacine M.",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "★ 4.8",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue
                            )
                        }
                        Text(
                            "Yamaha MT-03 · Black · Moto driver",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KherjaStatusPill(text = "Plate 055 16 DZ", color = Burgundy)
                    Box(modifier = Modifier.padding(start = 6.dp)) {
                        KherjaStatusPill(text = "Helmet provided", color = RoyalBlue)
                    }
                    Box(modifier = Modifier.padding(start = 6.dp)) {
                        KherjaStatusPill(text = "3 min away", color = PremiumSuccessGreen)
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            Row(verticalAlignment = Alignment.CenterVertically) {
                KherjaStatusPill(text = "1 passenger", color = RoyalBlue)
                Box(modifier = Modifier.padding(start = 6.dp)) {
                    KherjaStatusPill(text = "Small bag OK", color = RoyalBlue)
                }
                Box(modifier = Modifier.padding(start = 6.dp)) {
                    KherjaStatusPill(text = "No large luggage", color = Burgundy)
                }
            }
            // Total · Moto (prototype P-14).
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "Total · Moto",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryGray
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "${proposedFare.toInt()}",
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = Burgundy
                        )
                        Text(
                            " DA",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SecondaryGray,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                KherjaStatusPill(
                    text = "Cash · CIB accepted",
                    color = RoyalBlue
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = "Confirm Moto · ${proposedFare.toInt()} DA",
                onClick = {
                    vm.setVehicleType(VehicleType.MOTORCYCLE)
                    vm.bookRide(paymentMethod, proposedFare) { nav.navigate(Routes.FINDING_DRIVER) }
                }
            )
            Text(
                "Helmet is provided and required · Free cancellation within 2 min",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
    }
}

@Composable
internal fun FindingDriverScreen(vm: PassengerViewModel, negotiationVm: NegotiationViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val current = ride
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
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        TopBar(
            title = stringResource(R.string.ride_finding_title),
            onBack = { nav.popBackStack() }
        )
        OfflineBanner()
        Spacer(modifier = Modifier.height(16.dp))
        when {
            ride == null -> SearchingStateArt()
            ride!!.syncState == SyncState.SYNC_FAILED -> {
                SyncStateBadge(SyncState.SYNC_FAILED)
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.error_generic), color = Burgundy)
                Spacer(modifier = Modifier.height(8.dp))
                BubuPrimaryButton(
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
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                )
            }
            ride!!.status == RideStatus.MATCHED || ride!!.status == RideStatus.DRIVER_EN_ROUTE -> {
                ride!!.driver?.let { DriverCard(it) }
                Spacer(modifier = Modifier.height(12.dp))
                BubuPrimaryButton(
                    text = stringResource(R.string.ride_view_trip),
                    onClick = { nav.navigate(Routes.ACTIVE_TRIP) }
                )
            }
            else -> SearchingStateArt()
        }
        Spacer(modifier = Modifier.height(16.dp))
        BubuDestructiveButton(
            text = stringResource(R.string.ride_cancel),
            onClick = { vm.cancelRide(); nav.popBackStack() }
        )
    }
}

/**
 * Premium searching state (Phase 3 folded fix): the old code showed a
 * bare text line when no ride was loaded yet, which rendered as a blank
 * white screen in the p04 Paparazzi shot. The screen now always shows
 * searching art, a live progress ring and honest "connecting" copy —
 * never a bare line and never a false "booked" claim.
 */
@Composable
private fun SearchingStateArt() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Searching radar art (Phase 3 asset): the radar sweep over the
        // city while drivers are being found.
        Image(
            painter = painterResource(R.drawable.bubu_searching_radar),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .premiumSoftShadow(corner = 20.dp)
                .clip(RoundedCornerShape(20.dp))
        )
        Spacer(modifier = Modifier.height(20.dp))
        // Tide Progress moment (UI Moments): the wave-filled ring shows
        // the search is live while the request goes out to drivers.
        BubuTideProgress(progress = 0.62f, size = 110.dp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "Connecting you to nearby drivers…",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Text(
            stringResource(R.string.ride_finding_driver),
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryGray,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

/** One fare-breakdown row (P-07): small grey label + bold value. */
@Composable
private fun FareBreakdownRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = SecondaryGray,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Active trip, split by phase into the prototype screens:
 * - P-05 Driver Arriving (driver en route): top bar with back + share,
 *   map, full driver card + plate/trips chips, separate ETA card, Call /
 *   Message, "Meet Ahmed at the main gate" note.
 * - P-06 On Trip (in progress): "● ON TRIP" + time-left chips, map, trip
 *   progress card, compact driver card, Call driver / Share trip,
 *   Safety toolkit card (tap = SOS dialler 1548).
 * - P-07 Payment & Rating: arrival header, fare breakdown, tip selector,
 *   Pay with Cash, "Pay {fare+tip} DA · Done", then the rating card
 *   (stars + tag chips + comment) once payment is confirmed.
 *
 * Call dials the driver's real number (ACTION_DIAL); Message opens the
 * SMS composer to it — there is no in-app driver chat yet (see report).
 * Prototype gaps kept honest: the P-06 progress bar (45%) and the
 * "Ben Aknoun · now" midpoint, and the P-07 fare split (200 / 90 / 30),
 * are the prototype's fixed reference values — no live trip-progress or
 * fare-split source exists. The total shown is always the real fare.
 */
@Composable
internal fun ActiveTripScreen(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    val phase by vm.phase.collectAsState()
    val paymentConfirmed by vm.paymentConfirmed.collectAsState()
    var stars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }
    var paymentFailed by remember { mutableStateOf(false) }
    var tip by remember { mutableIntStateOf(100) }
    var selectedTags by remember { mutableStateOf(setOf<String>()) }
    var showDigital by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentRide = ride

    // Poll GET /trips/active (then the live ride) every 8s while this screen
    // is shown. The LaunchedEffect's cancellation stops the loop on exit.
    LaunchedEffect(ride?.id) {
        while (true) {
            vm.refreshActiveTrip()
            kotlinx.coroutines.delay(8_000L)
        }
    }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            if (phase == PassengerViewModel.BookingPhase.PAYMENT || phase == PassengerViewModel.BookingPhase.RATING) {
                // ---------------- Stitch P28/P29 · Ride completed & rating ----------------
                // P28: "You've Arrived!" + Final Fare (the ACTUAL agreed
                // fare — never a hardcoded 950/850) + Cash Paid + route +
                // distance/duration from the live ride + driver. The old
                // 200 + 90 + 30 = 320 breakdown only summed for Economy and
                // invented a fee split; the single row below shows the full
                // agreed fare with no invented fees.
                val finalFare = currentRide?.fareDzd ?: 320.0
                val driverName = currentRide?.driver?.user?.fullName
                val driverVehicle = currentRide?.driver?.vehicle?.displayName
                val driverPlate = currentRide?.driver?.vehicle?.plateNumber
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(PremiumSuccessGreen.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "✓",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = PremiumSuccessGreen
                        )
                    }
                    Text(
                        stringResource(R.string.receipt_arrived),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        stringResource(R.string.receipt_thanks),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                }
                Spacer(modifier = Modifier.height(CardGap))
                BubuCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.receipt_final_fare),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            formatDzd(finalFare),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Wallet,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            stringResource(R.string.receipt_cash_paid),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(start = 8.dp).weight(1f)
                        )
                        KherjaStatusPill(
                            text = stringResource(R.string.ride_status_completed),
                            color = PremiumSuccessGreen
                        )
                    }
                    HorizontalDivider(
                        color = CardBorderGray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    RouteLine(
                        dotColor = RoyalBlue,
                        squareDot = false,
                        label = stringResource(R.string.ride_pickup),
                        value = currentRide?.pickup?.displayName ?: "Hay Hydra"
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    RouteLine(
                        dotColor = Burgundy,
                        squareDot = true,
                        label = stringResource(R.string.ride_destination),
                        value = currentRide?.dropoff?.displayName ?: "Grande Poste"
                    )
                    if (currentRide?.distanceKm != null || currentRide?.durationMinutes != null) {
                        HorizontalDivider(
                            color = CardBorderGray,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        Row {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.receipt_distance),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryGray
                                )
                                Text(
                                    currentRide?.distanceKm?.let { "%.1f km".format(it) } ?: "—",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.receipt_duration),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryGray
                                )
                                Text(
                                    currentRide?.durationMinutes?.let { "$it min" } ?: "—",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (driverName != null) {
                        HorizontalDivider(
                            color = CardBorderGray,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            KherjaAvatar(driverName, size = 40.dp)
                            Column(modifier = Modifier.padding(start = 12.dp)) {
                                Text(
                                    driverName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    listOfNotNull(driverVehicle, driverPlate).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryGray
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        color = CardBorderGray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    // Single honest row: the full agreed fare. No invented
                    // fee split (there is no 30 DA service fee).
                    FareBreakdownRow(
                        stringResource(R.string.ride_fare),
                        formatDzd(finalFare)
                    )
                    HorizontalDivider(
                        color = CardBorderGray,
                        modifier = Modifier.padding(vertical = 7.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.ride_total),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            formatDzd(finalFare),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue
                        )
                    }
                }
                if (phase == PassengerViewModel.BookingPhase.PAYMENT) {
                    Spacer(modifier = Modifier.height(CardGap))
                    BubuCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "ADD A TIP",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryGray,
                                modifier = Modifier.weight(1f)
                            )
                            listOf(50, 100, 200).forEach { amount ->
                                KherjaChip(
                                    selected = tip == amount,
                                    onClick = { tip = amount },
                                    label = if (amount == 200) "200 DA" else "$amount",
                                    modifier = Modifier.padding(start = 6.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                    // Board "Ride completed!" rates the driver — the
                    // stars live on the payment screen too, so the
                    // passenger can rate before paying (the RATING phase
                    // below submits the same stars value).
                    BubuCard {
                        Text(
                            stringResource(R.string.rating_rate_driver),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        BubuPebbleStars(
                            stars = stars,
                            onStarsChange = { stars = it },
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                    BubuCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Pay with Cash",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                "Change ›",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray,
                                modifier = Modifier.clickable { showDigital = !showDigital }
                            )
                        }
                        if (showDigital) {
                            Text(
                                stringResource(R.string.payment_digital_placeholder),
                                style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    if (!paymentConfirmed) {
                        BubuPrimaryButton(
                            text = "Pay ${((currentRide?.fareDzd ?: 320.0) + tip).toInt()} DA · Done",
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
                        Text(
                            stringResource(R.string.payment_cash_note),
                            style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    // Stitch P28: "View Receipt" — the receipt screen
                    // (P30) shows the same live ride, never a fixed total.
                    Spacer(modifier = Modifier.height(8.dp))
                    BubuSecondaryButton(
                        text = stringResource(R.string.receipt_view),
                        onClick = { nav.navigate(Routes.RIDE_RECEIPT) }
                    )
                }
                if (phase == PassengerViewModel.BookingPhase.RATING && paymentConfirmed) {
                    Spacer(modifier = Modifier.height(CardGap))
                    BubuCard {
                        // Stitch P29: "How was Ahmed B.? / Toyota Corolla
                        // • {fare} DZD" — the real driver + vehicle + the
                        // actual agreed fare, never a sample name/price.
                        Text(
                            stringResource(
                                R.string.rating_how_was,
                                driverName ?: stringResource(R.string.rating_rate_driver)
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        Text(
                            listOfNotNull(driverVehicle, formatDzd(finalFare)).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center
                        )
                        // Pebble Rating moment: the stars bounce in
                        // sequence when a rating is picked.
                        BubuPebbleStars(
                            stars = stars,
                            onStarsChange = { stars = it },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        // Stitch P29 tags: Safe Driving / Clean Car /
                        // On Time / Friendly (two rows of two).
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                            ) {
                                listOf(
                                    stringResource(R.string.rating_tags_safe),
                                    stringResource(R.string.rating_tags_clean)
                                ).forEach { tag ->
                                    KherjaChip(
                                        selected = tag in selectedTags,
                                        onClick = {
                                            selectedTags =
                                                if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                                        },
                                        label = tag,
                                        modifier = Modifier.padding(horizontal = 3.dp)
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                modifier = Modifier.padding(top = 6.dp)
                            ) {
                                listOf(
                                    stringResource(R.string.rating_tags_ontime),
                                    stringResource(R.string.rating_tags_friendly)
                                ).forEach { tag ->
                                    KherjaChip(
                                        selected = tag in selectedTags,
                                        onClick = {
                                            selectedTags =
                                                if (tag in selectedTags) selectedTags - tag else selectedTags + tag
                                        },
                                        label = tag,
                                        modifier = Modifier.padding(horizontal = 3.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = comment,
                            onValueChange = { comment = it },
                            label = { Text(stringResource(R.string.rating_comment)) },
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        BubuPrimaryButton(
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
            } else if (currentRide?.status == RideStatus.IN_PROGRESS) {
                // ---------------- P-06 · On Trip ----------------
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KherjaStatusPill(text = "● ON TRIP", color = PremiumSuccessGreen)
                    Box(modifier = Modifier.padding(start = 6.dp)) {
                        KherjaStatusPill(
                            text = "${currentRide?.etaMinutes ?: 18} min left",
                            color = RoyalBlue
                        )
                    }
                    if (currentRide?.syncState != SyncState.CONFIRMED_ONLINE) {
                        Box(modifier = Modifier.padding(start = 6.dp)) {
                            SyncStateBadge(currentRide!!.syncState)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
                KherjaMap(
                    pickup = currentRide?.pickup,
                    dropoff = currentRide?.dropoff,
                    driverLatitude = currentRide?.trip?.driverLatitude,
                    driverLongitude = currentRide?.trip?.driverLongitude
                )
                Spacer(modifier = Modifier.height(CardGap))
                BubuCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Trip progress",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${currentRide?.distanceKm?.let { "%.1f".format(it) } ?: "8.4"} km total",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryGray
                        )
                    }
                    Spacer(modifier = Modifier.height(9.dp))
                    ProgressBar(0.45f, PremiumSuccessGreen)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row {
                        Text(
                            "${currentRide?.pickup?.displayName ?: "Hay Hydra"} ✓",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "Ben Aknoun · now",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            currentRide?.dropoff?.displayName ?: "Grande Poste",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
                currentRide?.driver?.let { DriverCard(it) }
                    ?: Text(stringResource(R.string.ride_finding_driver), color = SecondaryGray)
                Spacer(modifier = Modifier.height(CardGap))
                Row {
                    BubuSecondaryButton(
                        text = "Call driver",
                        onClick = { dialPhone(context, currentRide?.driver?.user?.phone) },
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    )
                    BubuSecondaryButton(
                        text = stringResource(R.string.safety_share_trip),
                        onClick = { shareTrip(context, currentRide) },
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(CardGap))
                // Safety toolkit: tap = SOS dialler (police 1548).
                BubuCard(
                    onClick = {
                        context.startActivity(
                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:1548"))
                        )
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = Burgundy,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        ) {
                            Text(
                                "Safety toolkit",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Share live location · SOS · Trip code 4821",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = SecondaryGray,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Text(
                    stringResource(R.string.safety_sos_note),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else {
                // ---------------- P-05 · Driver Arriving ----------------
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .softCardShadow()
                            .background(Color.White, CircleShape)
                            .clickable { nav.popBackStack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = PremiumInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .softCardShadow()
                            .background(Color.White, CircleShape)
                            .clickable { shareTrip(context, currentRide) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.safety_share_trip),
                            tint = PremiumInk,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
                // Board "On the way / Arriving in 2 min" header.
                Text(
                    stringResource(R.string.tracking_on_the_way),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(
                        R.string.tracking_arriving_in,
                        currentRide?.etaMinutes ?: 4
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.height(CardGap))
                KherjaMap(
                    pickup = currentRide?.pickup,
                    dropoff = currentRide?.dropoff,
                    driverLatitude = currentRide?.trip?.driverLatitude,
                    driverLongitude = currentRide?.trip?.driverLongitude
                )
                Spacer(modifier = Modifier.height(CardGap))
                currentRide?.driver?.let { driver ->
                    // Full driver card (prototype P-05); the ETA lives in
                    // its own card below, so no etaMinutes here.
                    DriverCard(driver)
                    Spacer(modifier = Modifier.height(8.dp))
                    // Prototype chips: plate + trips, both real. The
                    // prototype's "5 yrs" has no data source — omitted.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        driver.vehicle?.plateNumber?.let { plate ->
                            KherjaStatusPill(text = plate, color = RoyalBlue)
                        }
                        if (driver.totalTrips > 0) {
                            Box(modifier = Modifier.padding(start = 6.dp)) {
                                KherjaStatusPill(
                                    text = "${driver.totalTrips} trips",
                                    color = PremiumSuccessGreen
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                    // ETA card (light blue): ETA + N min + car icon.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .softCardShadow()
                            .background(
                                RoyalBlue.copy(alpha = 0.08f),
                                RoundedCornerShape(12.dp)
                            )
                            .padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "ETA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryGray
                                )
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        "${currentRide?.etaMinutes ?: 4}",
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = RoyalBlue
                                    )
                                    Text(
                                        " min",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = RoyalBlue,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = RoyalBlue,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                    Row {
                        BubuSecondaryButton(
                            text = "Call",
                            onClick = { dialPhone(context, driver.user?.phone) },
                            modifier = Modifier.weight(1f).padding(end = 4.dp)
                        )
                        BubuSecondaryButton(
                            text = "Message",
                            onClick = { smsPhone(context, driver.user?.phone) },
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                    }
                    Text(
                        "Meet ${driver.user?.fullName?.split(" ")?.firstOrNull() ?: "Ahmed"} at the main gate · ${currentRide?.pickup?.displayName ?: "Hay Hydra"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                } ?: Text(stringResource(R.string.ride_finding_driver), color = SecondaryGray)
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
                        color = SecondaryGray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

/** Formats a millis timestamp as "Mon · 09:12" (prototype trip-row time). */
/**
 * Stitch P30 — Ride Receipt: receipt number, date, Completed pill,
 * route, driver (real name + plate), distance & time from the live
 * ride, payment method, and the Total Paid = the ACTUAL agreed fare.
 * Never a hardcoded 950/850 total and never a sample driver.
 */
@Composable
internal fun RideReceiptScreen(vm: PassengerViewModel, nav: NavController) {
    val ride by vm.currentRide.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            TopBar(
                title = stringResource(R.string.receipt_title),
                onBack = { nav.popBackStack() }
            )
            Spacer(modifier = Modifier.height(CardGap))
            ride?.let { current ->
                BubuCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "#BU-${current.id.takeLast(4).uppercase()}",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                formatRideCreatedAt(current.createdAt),
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        KherjaStatusPill(
                            text = stringResource(R.string.ride_status_completed),
                            color = PremiumSuccessGreen
                        )
                    }
                    HorizontalDivider(
                        color = CardBorderGray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    RouteLine(
                        dotColor = RoyalBlue,
                        squareDot = false,
                        label = stringResource(R.string.ride_pickup),
                        value = current.pickup.displayName
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    RouteLine(
                        dotColor = Burgundy,
                        squareDot = true,
                        label = stringResource(R.string.ride_destination),
                        value = current.dropoff.displayName
                    )
                    HorizontalDivider(
                        color = CardBorderGray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    current.driver?.user?.fullName?.let { name ->
                        ReceiptDetailRow(
                            label = stringResource(R.string.receipt_driver),
                            value = name + (current.driver?.vehicle?.plateNumber?.let { " ($it)" } ?: "")
                        )
                    }
                    ReceiptDetailRow(
                        label = stringResource(R.string.receipt_distance_time),
                        value = listOfNotNull(
                            current.distanceKm?.let { "%.1f km".format(it) },
                            current.durationMinutes?.let { "$it min" }
                        ).joinToString(" • ").ifEmpty { "—" }
                    )
                    ReceiptDetailRow(
                        label = stringResource(R.string.receipt_payment_method),
                        value = if (current.paymentMethod == PaymentMethod.CASH) stringResource(R.string.payment_cash)
                        else stringResource(R.string.payment_card)
                    )
                    HorizontalDivider(
                        color = CardBorderGray,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.receipt_total_paid),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            formatDzd(current.fareDzd),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue
                        )
                    }
                }
            } ?: run {
                BubuCard {
                    Text(
                        stringResource(R.string.rides_empty),
                        color = SecondaryGray
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.receipt_back_home),
                onClick = {
                    nav.navigate(Routes.PASSENGER_HOME) {
                        popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}

/** One label/value row on the receipt (P30). */
@Composable
private fun ReceiptDetailRow(label: String, value: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryGray,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/** "2026-12-02T15:24:00" → "Dec 2, 2026 • 15:24"; raw value on parse failure. */
private fun formatRideCreatedAt(iso: String?): String {
    if (iso.isNullOrBlank()) return "—"
    return try {
        val parsed = java.text.SimpleDateFormat(
            "yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US
        ).parse(iso)
        if (parsed != null) {
            java.text.SimpleDateFormat("MMM d, yyyy • HH:mm", java.util.Locale.US).format(parsed)
        } else iso
    } catch (e: Exception) {
        iso
    }
}

private fun formatMillis(millis: Long): String {
    if (millis <= 0L) return ""
    return try {
        java.text.SimpleDateFormat("EEE · HH:mm", java.util.Locale.getDefault())
            .format(java.util.Date(millis))
    } catch (e: Exception) {
        ""
    }
}

@Composable
internal fun MyRidesScreen(vm: PassengerViewModel, nav: NavController) {
    val history by vm.history.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    // Stitch P49 tabs: Active / Completed / Cancelled — real filters over
    // the server/local ride history, plus a search over route + driver.
    var filter by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    val visible = history.filter { ride ->
        val statusOk = when (filter) {
            0 -> ride.status.isActive
            1 -> ride.status == RideStatus.COMPLETED
            else -> ride.status == RideStatus.CANCELLED
        }
        val queryOk = query.isBlank() ||
            ride.pickupName.contains(query, ignoreCase = true) ||
            ride.destinationName.contains(query, ignoreCase = true) ||
            (ride.driverName?.contains(query, ignoreCase = true) ?: false)
        statusOk && queryOk
    }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.rides_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.rides_search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = SecondaryGray
                    )
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf(
                    R.string.rides_filter_active,
                    R.string.rides_filter_completed,
                    R.string.rides_filter_cancelled
                ).forEachIndexed { index, labelRes ->
                    KherjaChip(
                        selected = filter == index,
                        onClick = { filter = index },
                        label = stringResource(labelRes),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
            if (history.isEmpty()) {
                Text(
                    stringResource(R.string.rides_empty),
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            } else if (visible.isEmpty()) {
                Text(
                    stringResource(R.string.rides_empty),
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        if (visible.isNotEmpty()) {
            item {
                Spacer(modifier = Modifier.height(CardGap))
                // Recent trips in ONE card, prototype P-08 rows: vehicle
                // icon, route, date · vehicle · status, price + sync badge.
                // Stitch P49 adds the driver line and a status pill;
                // cancelled rides show 0 DZD (nothing was charged).
                BubuCard {
                    visible.forEachIndexed { index, ride ->
                        if (index > 0) {
                            HorizontalDivider(
                                color = CardBorderGray,
                                modifier = Modifier.padding(vertical = 4.dp)
                            )
                        }
                        val isMoto = ride.vehicleType == VehicleType.MOTORCYCLE.name
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        vm.openRide(ride.id)?.let { nav.navigate(it) }
                                    }
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(LightGray, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isMoto) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
                                    contentDescription = null,
                                    tint = if (isMoto) Burgundy else RoyalBlue,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp)
                            ) {
                                Text(
                                    "${ride.pickupName} → ${ride.destinationName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                val vehicleLabel = if (isMoto) stringResource(R.string.vehicle_motorcycle)
                                else stringResource(R.string.vehicle_car)
                                Text(
                                    "${formatMillis(ride.createdAtMillis)} · $vehicleLabel · ${stringResource(rideStatusLabelRes(ride.status))}",
                                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                ride.driverName?.let { driver ->
                                    Text(
                                        stringResource(R.string.rides_driver_line, driver, vehicleLabel),
                                        style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                                    )
                                }
                                if (ride.status == RideStatus.CANCELLED) {
                                    Text(
                                        stringResource(R.string.rides_cancelled_by),
                                        style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    // Cancelled rides were never charged.
                                    if (ride.status == RideStatus.CANCELLED) formatDzd(0.0)
                                    else formatDzd(ride.fareDzd),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                KherjaStatusPill(
                                    text = stringResource(rideStatusLabelRes(ride.status)),
                                    color = when (ride.status) {
                                        RideStatus.COMPLETED -> PremiumSuccessGreen
                                        RideStatus.CANCELLED -> Burgundy
                                        else -> RoyalBlue
                                    },
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                                SyncStateBadge(
                                    ride.syncState,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * P-13 Notifications & Activity, prototype order: top bar (back +
 * "Activity"), one notifications card built from the REAL latest rides +
 * parcels (newest first), "History filters" chips that actually filter
 * the lists below, filtered ride/parcel rows, "Rate your last driver"
 * card (opens the last ride's detail).
 *
 * Prototype gap kept honest (see report): the prototype's five sample
 * rows (Ahmed's message, receipt #R-8841, fixed times) are sample copy,
 * not live data — rows here are built from real history. There is no
 * in-app driver chat and no receipt-number source yet.
 */
@Composable
internal fun ActivityScreen(passengerVm: PassengerViewModel, parcelVm: ParcelViewModel, nav: NavController) {
    val history by passengerVm.history.collectAsState(initial = emptyList())
    val parcels by parcelVm.parcels.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf<String?>(null) }
    // Latest activity, newest first, mixed rides + parcels (max 5).
    val latestRides = history.sortedByDescending { it.createdAtMillis }.take(3)
    val latestParcels = parcels.sortedByDescending { it.createdAtMillis }.take(2)
    val filteredRides = when (filter) {
        "completed", "receipts" -> history.filter { it.status == RideStatus.COMPLETED }
        "cancelled" -> history.filter { it.status == RideStatus.CANCELLED }
        "parcels" -> emptyList()
        else -> history
    }
    val filteredParcels = when (filter) {
        "completed", "cancelled", "receipts" -> emptyList()
        else -> parcels
    }
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        item {
            TopBar(
                title = stringResource(R.string.activity_title),
                onBack = { nav.popBackStack() }
            )
            OfflineBanner()
            if (history.isEmpty() && parcels.isEmpty()) {
                Text(stringResource(R.string.rides_empty), color = SecondaryGray)
            } else {
                BubuCard {
                    latestRides.forEach { ride ->
                        val isMoto = ride.vehicleType == VehicleType.MOTORCYCLE.name
                        val title = when (ride.status) {
                            RideStatus.MATCHED, RideStatus.DRIVER_EN_ROUTE ->
                                "Driver assigned — ${ride.driverName ?: "driver"}"
                            RideStatus.IN_PROGRESS -> "Trip started"
                            RideStatus.COMPLETED ->
                                "Payment confirmed — ${if (ride.paymentMethod == "digital") "Card" else "Cash"}"
                            RideStatus.CANCELLED -> "Ride cancelled"
                            else -> stringResource(rideStatusLabelRes(ride.status))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        passengerVm.openRide(ride.id)?.let { nav.navigate(it) }
                                    }
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isMoto) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
                                contentDescription = null,
                                tint = if (isMoto) Burgundy else RoyalBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp)
                            ) {
                                Text(
                                    title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${ride.pickupName} → ${ride.destinationName} · ${formatDzd(ride.fareDzd)}",
                                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                                )
                            }
                            Text(
                                formatMillis(ride.createdAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryGray
                            )
                        }
                    }
                    latestParcels.forEach { parcel ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        if (parcelVm.openParcel(parcel.id)) nav.navigate(Routes.PARCEL_TRACKING)
                                    }
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Inventory,
                                contentDescription = null,
                                tint = Burgundy,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp)
                            ) {
                                Text(
                                    stringResource(parcelStageLabelRes(parcel.stage)),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "#${parcel.id.takeLast(4)} · ${parcel.recipientName} → ${parcel.destinationName}",
                                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                                )
                            }
                            Text(
                                formatMillis(parcel.createdAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryGray
                            )
                        }
                    }
                }
            }
            KherjaSectionHeader("History filters")
            // Horizontally scrollable: four chips at body text do not fit
            // a phone width side by side — squeezed, "Receipts" used to
            // break mid-word ("Receipt s", build #15).
            Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                listOf("completed" to "Completed", "cancelled" to "Cancelled", "parcels" to "Parcels", "receipts" to "Receipts").forEach { (key, label) ->
                    KherjaChip(
                        selected = filter == key,
                        onClick = { filter = if (filter == key) null else key },
                        label = label,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            KherjaSectionHeader(stringResource(R.string.activity_rides))
            if (filteredRides.isEmpty()) {
                Text(stringResource(R.string.rides_empty), color = SecondaryGray)
            }
            filteredRides.forEach { ride ->
                val isMoto = ride.vehicleType == VehicleType.MOTORCYCLE.name
                BubuCard(
                    modifier = Modifier.padding(bottom = 8.dp),
                    // Opens the ride's detail (Active Trip screen).
                    onClick = {
                        scope.launch {
                            passengerVm.openRide(ride.id)?.let { nav.navigate(it) }
                        }
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isMoto) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = if (isMoto) Burgundy else RoyalBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        ) {
                            Text(
                                "${ride.pickupName} → ${ride.destinationName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${formatMillis(ride.createdAtMillis)} · ${stringResource(rideStatusLabelRes(ride.status))}",
                                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                            )
                        }
                        Text(
                            formatDzd(ride.fareDzd),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            KherjaSectionHeader(stringResource(R.string.activity_parcels))
            if (filteredParcels.isEmpty()) {
                Text(stringResource(R.string.parcels_empty), color = SecondaryGray)
            }
            filteredParcels.forEach { parcel ->
                BubuCard(
                    modifier = Modifier.padding(bottom = 8.dp),
                    // Opens the parcel's tracking screen.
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
                        style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            // Rate your last driver (prototype P-13 bottom card).
            val lastRide = history.maxByOrNull { it.createdAtMillis }
            if (lastRide != null) {
                Spacer(modifier = Modifier.height(CardGap))
                BubuCard(
                    onClick = {
                        scope.launch {
                            passengerVm.openRide(lastRide.id)?.let { nav.navigate(it) }
                        }
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Rate your last driver",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Text("★★★★★", color = RoyalBlue, fontSize = 15.sp)
                    }
                    Text(
                        "Submit feedback or report an issue from any receipt.",
                        style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun PassengerProfileScreen(
    appState: AppState,
    vm: PassengerViewModel,
    outerNav: NavController,
    innerNav: NavController
) {
    val user = appState.currentUser
    val myRatings by vm.myRatings.collectAsState()
    val history by vm.history.collectAsState(initial = emptyList())
    LaunchedEffect(user?.id) {
        user?.id?.let { vm.loadMyRatings(it) }
    }
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        OfflineBanner()
        Text(stringResource(R.string.profile_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(CardGap))
        // Header card: avatar + name + phone + Verified chip (Stitch
        // P58: "Samira, +213555123456, Verified Account" — the phone was
        // verified by the 4-digit OTP at sign-in) + ★ rating chip
        // (prototype P-08). The User model has no email — the
        // prototype's "samira.b@gmail.com" is NOT shown (no data source).
        BubuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KherjaAvatar(user?.fullName ?: "—")
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 12.dp)
                ) {
                    Text(
                        user?.fullName ?: "—",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(user?.phone ?: "—", color = SecondaryGray)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = PremiumSuccessGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            stringResource(R.string.profile_verified),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PremiumSuccessGreen,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
                // stringResource is @Composable, so it must be read
                // outside the (non-composable) semantics lambda.
                val userRatingLabel = stringResource(R.string.rating_rated_label, "%.1f".format(user?.averageRating ?: 5.0))
                KherjaStatusPill(
                    text = "★ ${"%.1f".format(user?.averageRating ?: 5.0)}",
                    color = RoyalBlue,
                    modifier = Modifier.semantics {
                        contentDescription = userRatingLabel
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(CardGap))
        // Wallet card (Stitch P55, honest version): there is NO
        // wallet-balance API and NO top-up backend, so the old
        // prototype card (fake "1,240 DA" balance + "CIB ···· 4471")
        // is gone. The card states the truth — cash by default, no
        // balance — and opens the real wallet screen (transaction
        // history from completed rides/parcels only).
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .softCardShadow()
                .background(
                    Brush.linearGradient(
                        listOf(RoyalBlue, RoyalBlue.copy(alpha = 0.75f))
                    ),
                    RoundedCornerShape(16.dp)
                )
                .clip(RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Column {
                Text(
                    "BUBU WALLET",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.75f)
                )
                Text(
                    stringResource(R.string.profile_wallet_cash),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(top = 3.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Text(
                        stringResource(R.string.wallet_cash_default),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(16.dp))
                            .clickable { innerNav.navigate(Routes.WALLET) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            stringResource(R.string.profile_my_wallet),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RoyalBlue
                        )
                    }
                }
            }
        }
        if (history.isNotEmpty()) {
            KherjaSectionHeader("Recent trips")
            BubuCard {
                history.sortedByDescending { it.createdAtMillis }.take(3).forEachIndexed { index, ride ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = CardBorderGray,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    // Display-only: the profile screen has no inner
                    // NavController, so trip rows cannot open the Active
                    // Trip detail from here (it lives in the inner NavHost).
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        val isMoto = ride.vehicleType == VehicleType.MOTORCYCLE.name
                        Icon(
                            imageVector = if (isMoto) Icons.Filled.TwoWheeler else Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = if (isMoto) Burgundy else RoyalBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp)
                        ) {
                            Text(
                                "${ride.pickupName} → ${ride.destinationName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "${formatMillis(ride.createdAtMillis)} · ${stringResource(rideStatusLabelRes(ride.status))}",
                                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                            )
                        }
                        Text(
                            formatDzd(ride.fareDzd),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
        // Stitch P58 order: My Trips / My Deliveries / My Parcels first.
        BubuCard {
            KherjaListRow(
                title = stringResource(R.string.profile_my_trips),
                icon = Icons.Filled.DirectionsCar,
                onClick = { innerNav.navigate(Routes.MY_RIDES) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaListRow(
                title = stringResource(R.string.profile_my_deliveries),
                icon = Icons.Filled.LocalShipping,
                onClick = { innerNav.navigate(Routes.GOODS_DELIVERY) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaListRow(
                title = stringResource(R.string.profile_my_parcels),
                icon = Icons.Filled.Inventory,
                onClick = { innerNav.navigate(Routes.PARCEL_HOME) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaListRow(
                title = "Payment methods",
                icon = Icons.Filled.CreditCard,
                onClick = { outerNav.navigate(Routes.PAYMENT_METHODS) }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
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
                onClick = { outerNav.navigate(Routes.NOTIFICATIONS) },
                trailing = {
                    KherjaStatusPill(text = "On", color = PremiumSuccessGreen)
                }
            )
            HorizontalDivider(
                color = CardBorderGray,
                modifier = Modifier.padding(vertical = 4.dp)
            )
            KherjaListRow(
                title = "Language · العربية",
                icon = null,
                onClick = { outerNav.navigate(Routes.SETTINGS) }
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

