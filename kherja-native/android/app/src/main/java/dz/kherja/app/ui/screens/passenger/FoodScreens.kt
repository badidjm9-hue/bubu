package dz.kherja.app.ui.screens.passenger

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.FoodOrder
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.theme.BubuDownloadRingButton
import dz.kherja.app.ui.theme.BubuDownloadState
import dz.kherja.app.ui.theme.BubuLeafTabs
import dz.kherja.app.ui.theme.BubuStaggeredItem
import dz.kherja.app.ui.theme.BubuToast
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardGap
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.ScreenPadding
import dz.kherja.app.ui.viewmodel.FoodMenuItem
import dz.kherja.app.ui.viewmodel.FoodRestaurant
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuFeedbackBanner
import dz.kherja.app.ui.shared.BubuFeedbackKind
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * Food ordering (board Row 2/3: Restaurants, RestaurantMenu, Cart,
 * Checkout). The catalogue comes from the backend (GET /restaurants,
 * GET /restaurants/:id/menu) and checkout places a real food order
 * (POST /food-orders, cash on delivery); the placed order is tracked
 * with GET /food-orders/:id and delivery is confirmed with the PIN
 * (courier-side). Every button navigates somewhere real; no dead buttons.
 */

@Composable
private fun FoodTopBar(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(Color.White, CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = RoyalBlue
            )
        }
        Text(
            title,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

@Composable
private fun CartFab(count: Int, totalDzd: Int, onClick: () -> Unit) {
    if (count <= 0) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(RoyalBlue, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.ShoppingCart,
                contentDescription = null,
                tint = Color.White
            )
            Text(
                stringResource(R.string.food_view_cart, count),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp)
            )
            Text(
                formatDzd(totalDzd),
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Items subtotal + delivery fee + total, shown before the order. */
@Composable
private fun FoodPriceBreakdown(subtotalDzd: Int, deliveryFeeDzd: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.food_subtotal),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Text(formatDzd(subtotalDzd), style = MaterialTheme.typography.bodyMedium)
    }
    if (deliveryFeeDzd > 0) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 4.dp)
        ) {
            Text(
                stringResource(R.string.food_delivery_fee),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Text(formatDzd(deliveryFeeDzd), style = MaterialTheme.typography.bodyMedium)
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 4.dp)
    ) {
        Text(
            stringResource(R.string.food_total),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f)
        )
        Text(
            formatDzd(subtotalDzd.toDouble() + deliveryFeeDzd),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = RoyalBlue
        )
    }
}

/** Board Row 2: Restaurants — search + category chips, from the server. */
@Composable
fun RestaurantsScreen(vm: FoodViewModel, nav: NavController) {
    val query by vm.query.collectAsState()
    val category by vm.category.collectAsState()
    val cartCount = vm.cart.collectAsState().value.values.sumOf { it.quantity }
    val cartTotal = vm.cartTotalDzd()
    val visible = vm.visibleRestaurants()
    val isLoading by vm.isLoadingRestaurants.collectAsState()
    val loadError by vm.loadError.collectAsState()
    LaunchedEffect(Unit) { vm.loadRestaurants() }
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(ScreenPadding)
        ) {
            item {
                OfflineBanner()
                FoodTopBar(
                    title = stringResource(R.string.food_restaurants_title),
                    onBack = { nav.popBackStack() }
                )
                Spacer(modifier = Modifier.height(CardGap))
                OutlinedTextField(
                    value = query,
                    onValueChange = vm::setQuery,
                    label = { Text(stringResource(R.string.food_search_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = RoyalBlue
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(CardGap))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.categories().forEach { item ->
                        KherjaChip(
                            selected = category == item,
                            onClick = { vm.setCategory(item) },
                            label = if (item == "All") stringResource(R.string.food_category_all)
                            else item
                        )
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
            }
            if (isLoading && visible.isEmpty()) {
                item {
                    BubuCard {
                        Text(stringResource(R.string.common_loading))
                    }
                }
            } else if (loadError != null && visible.isEmpty()) {
                item {
                    BubuCard {
                        Text(loadError ?: stringResource(R.string.food_no_restaurants))
                    }
                }
            } else if (visible.isEmpty()) {
                item {
                    BubuCard {
                        Text(stringResource(R.string.food_no_restaurants))
                    }
                }
            }
            itemsIndexed(visible) { index, restaurant ->
                BubuStaggeredItem(index = index) {
                    RestaurantCard(restaurant) {
                        vm.selectRestaurant(restaurant.id)
                        nav.navigate(Routes.FOOD_MENU.replace("{restaurantId}", restaurant.id))
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
            }
        }
        Box(modifier = Modifier.padding(ScreenPadding)) {
            CartFab(count = cartCount, totalDzd = cartTotal) {
                nav.navigate(Routes.FOOD_CART)
            }
        }
    }
}

@Composable
private fun RestaurantCard(restaurant: FoodRestaurant, onClick: () -> Unit) {
    BubuCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Board food photo (pizza / burger) instead of the generic
            // fork-and-knife tile.
            val photoRes = foodPhotoRes(restaurant)
            if (photoRes != null) {
                Image(
                    painter = painterResource(photoRes),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(RoyalBlue.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Restaurant,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                Text(restaurant.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "★ ${"%.1f".format(restaurant.rating)} (${restaurant.reviewsLabel}) · ${restaurant.etaMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 2.dp)
                )
                if (restaurant.address.isNotBlank()) {
                    Text(
                        restaurant.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Text(
                    restaurant.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = RoyalBlue,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

/** Board food photos (delivered as drawables): pizza for Pizza House, burger for Burger King. */
private fun foodPhotoRes(restaurant: FoodRestaurant): Int? = when (restaurant.id) {
    "pizza-house" -> R.drawable.food_pizza_margherita
    "burger-king" -> R.drawable.food_burger_classic
    else -> null
}

/** Board Row 3: Pizza House menu — Margherita 460, Pepperoni 520, Add to Cart. */
@Composable
fun RestaurantMenuScreen(vm: FoodViewModel, restaurantId: String, nav: NavController) {
    val restaurants by vm.restaurants.collectAsState()
    val restaurant = restaurants.firstOrNull { it.id == restaurantId }
    val menus by vm.menus.collectAsState()
    // The fetched menu when present, else the catalogue items that came
    // with the restaurant (screenshot seeds / GET /restaurants/:id).
    val menu = menus[restaurantId] ?: restaurant?.items.orEmpty()
    LaunchedEffect(restaurantId) {
        vm.loadMenu(restaurantId)
        if (vm.restaurant(restaurantId) == null) vm.loadRestaurants()
    }
    var tab by remember { mutableStateOf(0) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var toastVisible by remember { mutableStateOf(false) }
    val cartCount = vm.cart.collectAsState().value.values.sumOf { it.quantity }
    val cartTotal = vm.cartTotalDzd()
    if (restaurant == null) {
        Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
            FoodTopBar(
                title = stringResource(R.string.food_restaurants_title),
                onBack = { nav.popBackStack() }
            )
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard { Text(stringResource(R.string.food_no_restaurants)) }
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .padding(ScreenPadding)
        ) {
            item {
                OfflineBanner()
                FoodTopBar(title = restaurant.name, onBack = { nav.popBackStack() })
                Spacer(modifier = Modifier.height(CardGap))
                // Board menu header: the restaurant's food photo.
                val photoRes = foodPhotoRes(restaurant)
                if (photoRes != null) {
                    Image(
                        painter = painterResource(photoRes),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Spacer(modifier = Modifier.height(CardGap))
                }
                BubuCard {
                    Text(
                        "★ ${"%.1f".format(restaurant.rating)} (${restaurant.reviewsLabel}) · ${restaurant.etaMinutes} min",
                        style = MaterialTheme.typography.titleSmall,
                        color = RoyalBlue
                    )
                    if (restaurant.address.isNotBlank()) {
                        Text(
                            restaurant.address,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    if (restaurant.deliveryFeeDzd > 0) {
                        Text(
                            "${stringResource(R.string.food_delivery_fee)} · ${formatDzd(restaurant.deliveryFeeDzd)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(CardGap))
                BubuLeafTabs(
                    tabs = listOf(
                        stringResource(R.string.food_tab_menu),
                        stringResource(R.string.food_tab_reviews)
                    ),
                    selectedIndex = tab,
                    onSelect = { tab = it }
                )
                Spacer(modifier = Modifier.height(CardGap))
            }
            if (tab == 0) {
                itemsIndexed(menu) { index, item ->
                    BubuStaggeredItem(index = index) {
                        MenuItemRow(
                            item = item,
                            quantity = vm.quantityOf(item.id),
                            onAdd = {
                                vm.addToCart(item)
                                toastMessage = "${item.name} · ${formatDzd(item.priceDzd)}"
                                toastVisible = true
                            },
                            onRemove = { vm.removeOne(item) }
                        )
                    }
                    Spacer(modifier = Modifier.height(CardGap))
                }
            } else {
                item {
                    BubuCard {
                        Text(
                            "★ ${"%.1f".format(restaurant.rating)} (${restaurant.reviewsLabel} ${stringResource(R.string.food_reviews)})",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(R.string.food_reviews_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
        BubuToast(
            message = toastMessage,
            visible = toastVisible,
            onDismiss = { toastVisible = false }
        )
        Box(modifier = Modifier.padding(ScreenPadding)) {
            CartFab(count = cartCount, totalDzd = cartTotal) {
                nav.navigate(Routes.FOOD_CART)
            }
        }
    }
}

@Composable
private fun MenuItemRow(
    item: FoodMenuItem,
    quantity: Int,
    onAdd: () -> Unit,
    onRemove: () -> Unit
) {
    BubuCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleSmall)
                if (item.description.isNotBlank()) {
                    Text(
                        item.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                }
                Text(
                    formatDzd(item.priceDzd),
                    style = MaterialTheme.typography.titleSmall,
                    color = RoyalBlue,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            if (quantity == 0) {
                BubuPrimaryButton(
                    text = stringResource(R.string.food_add_to_cart),
                    onClick = onAdd,
                    modifier = Modifier.width(120.dp)
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White, CircleShape)
                            .clickable(onClick = onRemove),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Remove,
                            contentDescription = null,
                            tint = RoyalBlue
                        )
                    }
                    Text(
                        "$quantity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(RoyalBlue, CircleShape)
                            .clickable(onClick = onAdd),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

/** Board Row 3: Your Cart — Margherita 460, Coca Cola 120, Total 580, Checkout. */
@Composable
fun FoodCartScreen(vm: FoodViewModel, nav: NavController) {
    val lines = vm.cartLines()
    val total = vm.cartTotalDzd()
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        OfflineBanner()
        FoodTopBar(
            title = stringResource(R.string.food_cart_title),
            onBack = { nav.popBackStack() }
        )
        Spacer(modifier = Modifier.height(CardGap))
        if (lines.isEmpty()) {
            BubuCard {
                Text(stringResource(R.string.food_cart_empty))
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuSecondaryButton(
                text = stringResource(R.string.food_restaurants_title),
                onClick = { nav.navigate(Routes.FOOD_RESTAURANTS) }
            )
            return
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(lines) { index, line ->
                BubuStaggeredItem(index = index) {
                    MenuItemRow(
                        item = line.item,
                        quantity = line.quantity,
                        onAdd = { vm.addToCart(line.item) },
                        onRemove = { vm.removeOne(line.item) }
                    )
                }
                Spacer(modifier = Modifier.height(CardGap))
            }
        }
        // Price breakdown, shown BEFORE the order: items subtotal +
        // the restaurant's flat delivery fee from the server
        // (delivery_fee_dzd) = total. The fee is never hardcoded here.
        BubuCard {
            FoodPriceBreakdown(subtotalDzd = total, deliveryFeeDzd = vm.deliveryFeeDzd())
        }
        Spacer(modifier = Modifier.height(CardGap))
        BubuPrimaryButton(
            text = stringResource(R.string.food_checkout),
            onClick = { nav.navigate(Routes.FOOD_CHECKOUT) }
        )
    }
}

/**
 * Food checkout: delivery address + cash, place a real food order
 * (POST /food-orders). The delivery address is this screen's own
 * picker — it never reuses the goods-flow dropoff. An empty address
 * refuses the order in the UI (the server also rejects it with 400).
 */
@Composable
fun FoodCheckoutScreen(
    foodVm: FoodViewModel,
    nav: NavController,
    savedPlacesVm: SavedPlacesViewModel? = null
) {
    val lines = foodVm.cartLines()
    val total = foodVm.cartTotalDzd()
    val placedOrder by foodVm.placedOrder.collectAsState()
    val lastPin = foodVm.lastPin
    val lastError by foodVm.orderError.collectAsState()
    val placing by foodVm.placing.collectAsState()
    // Snapshot the summary BEFORE the cart is cleared on confirmation —
    // orderSummary() reads the (then empty) cart, so the placed card
    // would otherwise show nothing.
    var placedSummary by remember { mutableStateOf("") }
    // Dedicated food delivery address (editable; saved places, when
    // available, are quick picks — never the goods dropoff).
    var address by remember { mutableStateOf("") }
    var addressMissing by remember { mutableStateOf(false) }
    val ringState = when {
        placedOrder != null -> BubuDownloadState.DONE
        placing -> BubuDownloadState.LOADING
        else -> BubuDownloadState.IDLE
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .premiumPageBackground()
            .padding(ScreenPadding)
            .verticalScroll(rememberScrollState())
    ) {
        OfflineBanner()
        FoodTopBar(
            title = stringResource(R.string.food_checkout),
            onBack = { nav.popBackStack() }
        )
        Spacer(modifier = Modifier.height(CardGap))
        if (placedOrder == null) {
            KherjaSectionHeader(stringResource(R.string.food_order_summary))
            BubuCard {
                lines.forEach { line ->
                    Row(modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(
                            "${line.quantity}x ${line.item.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            formatDzd(line.item.priceDzd * line.quantity),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                Text(
                    stringResource(R.string.food_deliver_to),
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryGray
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = {
                        address = it
                        if (it.isNotBlank()) addressMissing = false
                    },
                    label = { Text(stringResource(R.string.food_delivery_address)) },
                    singleLine = true,
                    isError = addressMissing,
                    supportingText = if (addressMissing) {
                        { Text(stringResource(R.string.food_address_required)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
                if (savedPlacesVm != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    SavedPlaceChips(savedPlacesVm) {
                        address = it
                        addressMissing = false
                    }
                }
                Text(
                    stringResource(R.string.food_payment_cash),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuCard {
                FoodPriceBreakdown(subtotalDzd = total, deliveryFeeDzd = foodVm.deliveryFeeDzd())
            }
            if (lastError != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.food_order_failed),
                    color = Burgundy,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                BubuDownloadRingButton(
                    text = stringResource(R.string.food_place_order),
                    state = ringState,
                    progress = null,
                    onClick = {
                        if (lines.isEmpty() || placing) return@BubuDownloadRingButton
                        if (address.isBlank()) {
                            addressMissing = true
                            return@BubuDownloadRingButton
                        }
                        placedSummary = foodVm.orderSummary()
                        // The order only counts once the server created it
                        // — never before. The cart is cleared by the
                        // ViewModel after confirmation.
                        foodVm.placeOrder(deliveryAddress = address.trim())
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.food_checkout_note),
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray
            )
        } else {
            // Order confirmed by the server: show the delivery PIN — the
            // courier is only confirmed with this PIN at the door.
            KherjaSectionHeader(stringResource(R.string.food_order_placed))
            BubuCard {
                Text(
                    placedSummary,
                    style = MaterialTheme.typography.titleSmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.food_delivery_pin),
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryGray
                )
                Text(
                    lastPin ?: "—",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = RoyalBlue
                )
                Text(
                    stringResource(R.string.food_pin_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Server total (items + delivery fee) and live status
                // (GET /food-orders/:id, refreshed with Track delivery).
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.food_total),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatDzd(placedOrder?.totalDzd ?: 0.0),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                }
                Text(
                    stringResource(
                        R.string.food_order_status,
                        (placedOrder?.status ?: "").replaceFirstChar { it.uppercase() }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(CardGap))
            BubuPrimaryButton(
                text = stringResource(R.string.food_track_delivery),
                onClick = { foodVm.refreshOrder() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.common_done),
                onClick = {
                    foodVm.clearPlacedOrder()
                    nav.navigate(Routes.PASSENGER_HOME) {
                        popUpTo(Routes.PASSENGER_HOME) { inclusive = true }
                    }
                }
            )
        }
    }
}

/**
 * Saved places as quick picks for the food delivery address: tapping
 * one fills the address field. The list comes from the server
 * (GET /users/me/addresses) and the row stays hidden when there are
 * no saved places yet.
 */
@Composable
private fun SavedPlaceChips(vm: SavedPlacesViewModel, onPick: (String) -> Unit) {
    val places by vm.places.collectAsState()
    LaunchedEffect(Unit) { vm.refresh() }
    if (places.isEmpty()) return
    Text(
        stringResource(R.string.food_saved_places),
        style = MaterialTheme.typography.labelSmall,
        color = SecondaryGray
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        places.forEach { place ->
            KherjaChip(
                selected = false,
                onClick = { onPick(place.addressText) },
                label = "${place.label.replaceFirstChar { it.uppercase() }} · ${place.addressText}"
            )
        }
    }
}

/**
 * Courier food-order queue (driver side): the food orders assigned to
 * this courier, from GET /food-orders?scope=queue. Delivery is
 * confirmed PIN-only — the customer gives the courier the 4-digit PIN
 * at the door; there is no QR/barcode scan anywhere. The confirm call
 * goes through FoodViewModel.confirmDelivery (POST
 * /food-orders/:id/confirm-delivery); the server only allows the
 * assigned courier to confirm, and a wrong PIN is an error, never a
 * silent success.
 */
@Composable
fun CourierFoodOrdersScreen(vm: FoodViewModel, nav: NavController) {
    val orders by vm.courierOrders.collectAsState()
    val loading by vm.courierLoading.collectAsState()
    val error by vm.orderError.collectAsState()
    var pinOrder by remember { mutableStateOf<FoodOrder?>(null) }
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.loadCourierQueue() }
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(ScreenPadding)) {
        OfflineBanner()
        FoodTopBar(
            title = stringResource(R.string.food_courier_title),
            onBack = { nav.popBackStack() }
        )
        Spacer(modifier = Modifier.height(CardGap))
        if (loading && orders.isEmpty()) {
            BubuCard { Text(stringResource(R.string.common_loading)) }
        } else if (orders.isEmpty()) {
            BubuCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(R.drawable.bubu_delivery_bag),
                        contentDescription = null,
                        modifier = Modifier.size(120.dp),
                        contentScale = ContentScale.Fit
                    )
                    Text(
                        stringResource(R.string.food_courier_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
        if (error != null) {
            Spacer(modifier = Modifier.height(8.dp))
            BubuFeedbackBanner(
                kind = BubuFeedbackKind.Error,
                message = error ?: ""
            )
            Spacer(modifier = Modifier.height(8.dp))
            BubuSecondaryButton(
                text = stringResource(R.string.common_retry),
                onClick = {
                    vm.clearOrderError()
                    vm.loadCourierQueue()
                }
            )
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            itemsIndexed(orders) { index, order ->
                BubuStaggeredItem(index = index) {
                    // Stitch D38/D43: tap an assigned order for its detail
                    // screen (navigate / call / PIN confirm). The inline
                    // PIN button below stays as the quick path.
                    BubuCard(
                        modifier = Modifier.padding(top = CardGap),
                        onClick = { nav.navigate(Routes.DRIVER_FOOD_DETAIL.replace("{orderId}", order.id)) }
                    ) {
                        Text(
                            order.restaurant?.name
                                ?: stringResource(R.string.food_courier_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (order.deliveryAddress.isNotBlank()) {
                            Text(
                                order.deliveryAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        if (order.items.isNotEmpty()) {
                            Text(
                                order.items.joinToString(", ") { "${it.quantity}x ${it.name}" },
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Text(
                                formatDzd(order.totalDzd),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                stringResource(
                                    R.string.food_order_status,
                                    order.status.replaceFirstChar { it.uppercase() }
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (order.status == "delivered") {
                            Text(
                                stringResource(R.string.food_courier_delivered),
                                style = MaterialTheme.typography.titleSmall,
                                color = RoyalBlue
                            )
                        } else if (order.status != "cancelled") {
                            BubuPrimaryButton(
                                text = stringResource(R.string.food_courier_confirm),
                                onClick = {
                                    pinOrder = order
                                    pin = ""
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    val orderToConfirm = pinOrder
    if (orderToConfirm != null) {
        AlertDialog(
            onDismissRequest = { pinOrder = null },
            title = { Text(stringResource(R.string.food_courier_pin_title)) },
            text = {
                Column {
                    Text(
                        stringResource(R.string.food_courier_pin_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.food_delivery_pin)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.confirmDelivery(pin, orderId = orderToConfirm.id)
                        pinOrder = null
                    },
                    enabled = pin.length == 4
                ) { Text(stringResource(R.string.common_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { pinOrder = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
