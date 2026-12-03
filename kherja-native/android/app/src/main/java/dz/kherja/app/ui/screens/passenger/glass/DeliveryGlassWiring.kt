package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.FoodOrder
import dz.kherja.app.data.model.GoodsDelivery
import dz.kherja.app.data.model.Place
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTheme
import dz.kherja.app.ui.glass.TimelineStep
import dz.kherja.app.ui.glass.money
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.formatIsoDate
import dz.kherja.app.ui.viewmodel.FoodViewModel
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel

// ---------------- status helpers (pure, shared by list / details / tracking)
private val FOOD_STEPS = listOf("placed", "confirmed", "preparing", "ready", "picked_up", "delivered")
private val GOODS_STEPS = listOf("created", "searching", "matched", "picked_up", "in_transit", "delivered")

fun deliveryBadge(status: String): BubuStatus = when (status) {
    "delivered" -> BubuStatus.Success
    "cancelled", "failed" -> BubuStatus.Danger
    "placed", "created", "searching" -> BubuStatus.Warning
    else -> BubuStatus.Info
}

@Composable
fun deliveryStatusText(status: String): String = stringResource(
    when (status) {
        "placed" -> R.string.gs_dstatus_placed; "confirmed" -> R.string.gs_dstatus_confirmed; "preparing" -> R.string.gs_dstatus_preparing
        "ready" -> R.string.gs_dstatus_ready; "picked_up" -> R.string.gp_pstatus_picked_up; "delivered" -> R.string.gp_pstatus_delivered
        "cancelled" -> R.string.gp_pstatus_cancelled; "failed" -> R.string.gp_pstatus_failed; "created" -> R.string.gp_pstatus_created
        "searching" -> R.string.gp_pstatus_searching; "matched" -> R.string.gp_pstatus_matched; "in_transit" -> R.string.gp_pstatus_in_transit
        else -> R.string.gp_status
    }
)

@Composable
fun deliverySteps(kind: DeliveryKind, status: String): List<TimelineStep> {
    val list = if (kind == DeliveryKind.FOOD) FOOD_STEPS else GOODS_STEPS
    val cur = list.indexOf(status).coerceAtLeast(0)
    return list.mapIndexed { i, st -> TimelineStep(deliveryStatusText(st), done = i <= cur, current = i == cur) }
}

private fun SavedAddress.toItem() = PlaceItem(id ?: addressText, name?.takeIf { it.isNotBlank() } ?: label.replaceFirstChar { it.uppercase() }, addressText, if (label == "home") "home" else if (label == "work") "business" else "favorites")

// ---- P32
@Composable
fun DeliveryHomeScreenGlass(savedVm: SavedPlacesViewModel?, nav: NavController) {
    val online by rememberOnline()
    val saved by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SavedAddress>()) }).collectAsState()
    LaunchedEffect(Unit) { savedVm?.refresh() }
    val home = saved.firstOrNull { it.label == "home" } ?: saved.firstOrNull()
    BubuTheme {
        DeliveryHomeContent(DeliveryHomeUiState(!online, deliverTo = home?.let { it.name?.takeIf { n -> n.isNotBlank() } ?: it.addressText }), DeliveryHomeActions(
            onBack = { nav.popBackStack() }, onFood = { nav.navigate(Routes.FOOD_RESTAURANTS) }, onGoods = { nav.navigate(Routes.GOODS_DELIVERY) }, onMyDeliveries = { nav.navigate(Routes.ACTIVITY) },
            onAddress = { nav.navigate(Routes.SAVED_PLACES) }))
    }
}

// ---- X04
@Composable
fun RestaurantsScreenGlass(vm: FoodViewModel, nav: NavController) {
    val restaurants by vm.restaurants.collectAsState(); val loading by vm.isLoadingRestaurants.collectAsState(); val error by vm.loadError.collectAsState()
    val query by vm.query.collectAsState(); val cat by vm.category.collectAsState(); val cart by vm.cart.collectAsState(); val online by rememberOnline()
    LaunchedEffect(Unit) { vm.loadRestaurants() }
    val all = stringResource(R.string.gs_all)
    val cats = listOf("All") + restaurants.map { it.category }.distinct()
    val shown = restaurants.filter { (cat == "All" || it.category == cat) && (query.isBlank() || it.name.contains(query, true)) }
    BubuTheme {
        RestaurantsContent(
            RestaurantsUiState(loading && restaurants.isEmpty(), error != null && restaurants.isEmpty(), query, cats.map { if (it == "All") all else it }, if (cat == "All") all else cat,
                shown.map { RestaurantItem(it.id, it.name, it.category, it.rating, it.etaMinutes, it.address) }, vm.cartCount(), vm.cartTotalDzd().toDouble(), !online),
            RestaurantsActions(onBack = { nav.popBackStack() }, onQuery = { vm.setQuery(it) }, onCategory = { vm.setCategory(if (it == all) "All" else it) }, onOpen = { nav.navigate("food_menu/$it") }, onRetry = { vm.loadRestaurants() }, onCart = { nav.navigate(Routes.FOOD_CART) })
        )
    }
}

// ---- X05
@Composable
fun MenuScreenGlass(vm: FoodViewModel, restaurantId: String, nav: NavController) {
    val cart by vm.cart.collectAsState(); val menus by vm.menus.collectAsState(); val restaurants by vm.restaurants.collectAsState(); val online by rememberOnline()
    LaunchedEffect(restaurantId) { vm.selectRestaurant(restaurantId); vm.loadMenu(restaurantId) }
    val r = restaurants.firstOrNull { it.id == restaurantId }
    val items = vm.menuFor(restaurantId)
    BubuTheme {
        MenuContent(
            MenuUiState(r?.name.orEmpty(), r?.etaMinutes ?: 0, r?.address.orEmpty(), items.map { MenuItemUi(it.id, it.name, it.description, it.priceDzd.toDouble(), cart[it.id]?.quantity ?: 0) },
                loading = menus[restaurantId] == null && items.isEmpty() && online, cartCount = vm.cartCount(), cartTotal = vm.cartTotalDzd().toDouble(), offline = !online),
            MenuActions(onBack = { nav.popBackStack() }, onAdd = { id -> items.firstOrNull { it.id == id }?.let(vm::addToCart) }, onRemove = { id -> items.firstOrNull { it.id == id }?.let(vm::removeOne) }, onCart = { nav.navigate(Routes.FOOD_CART) })
        )
    }
}

// ---- X06
@Composable
fun CartScreenGlass(vm: FoodViewModel, nav: NavController) {
    val cart by vm.cart.collectAsState()
    BubuTheme {
        CartContent(
            CartUiState(vm.selectedRestaurant()?.name.orEmpty(), cart.values.map { MenuItemUi(it.item.id, it.item.name, it.item.description, it.item.priceDzd.toDouble(), it.quantity) }, vm.cartTotalDzd().toDouble()),
            CartActions(onBack = { nav.popBackStack() }, onAdd = { id -> cart[id]?.item?.let(vm::addToCart) }, onRemove = { id -> cart[id]?.item?.let(vm::removeOne) }, onNext = { nav.navigate(Routes.DELIVERY_ADDRESS) }, onBrowse = { nav.navigate(Routes.FOOD_RESTAURANTS) })
        )
    }
}

// ---- P35 (food)
@Composable
fun DeliveryAddressScreenGlass(vm: FoodViewModel, savedVm: SavedPlacesViewModel?, nav: NavController) {
    val address by vm.deliveryAddress.collectAsState(); val note by vm.note.collectAsState()
    val saved by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SavedAddress>()) }).collectAsState()
    val loading by (savedVm?.loading ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    var err by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { savedVm?.refresh() }
    BubuTheme {
        DeliveryAddressContent(
            DeliveryAddressUiState(address, note, saved.map { it.toItem() }, err, loading),
            DeliveryAddressActions(
                onBack = { nav.popBackStack() }, onAddress = { vm.setDeliveryAddress(it); err = false }, onNote = vm::setNote, onManage = { nav.navigate(Routes.SAVED_PLACES) },
                onSavedPick = { vm.setDeliveryAddress(it.address) },
                onNext = { if (address.isBlank()) err = true else { vm.loadQuote(); nav.navigate(Routes.DELIVERY_FARE) } }
            )
        )
    }
}

// ---- P34 / P35 (goods)
@Composable
fun GoodsRequestScreenGlass(vm: GoodsViewModel, savedVm: SavedPlacesViewModel?, nav: NavController) {
    val category by vm.category.collectAsState(); val desc by vm.description.collectAsState(); val weight by vm.weightKg.collectAsState(); val online by rememberOnline()
    val saved by (savedVm?.places ?: remember { kotlinx.coroutines.flow.MutableStateFlow(emptyList<SavedAddress>()) }).collectAsState()
    var p by remember { mutableStateOf("") }; var d by remember { mutableStateOf("") }; var pe by remember { mutableStateOf(false) }; var de by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { savedVm?.refresh() }
    BubuTheme {
        GoodsRequestContent(
            GoodsRequestUiState(category, p, d, desc, weight.toDouble(), pe, de, saved.map { it.toItem() }, !online),
            GoodsRequestActions(
                onBack = { nav.popBackStack() }, onCategory = vm::setCategory, onPickup = { p = it; pe = false }, onDropoff = { d = it; de = false }, onDescription = vm::setDescription,
                onWeightMinus = { vm.setWeightKg(Math.round((weight - 0.5f) * 10) / 10f) }, onWeightPlus = { vm.setWeightKg(Math.round((weight + 0.5f) * 10) / 10f) },
                onSavedPick = { item -> if (p.isBlank()) p = item.address else d = item.address },
                onNext = { pe = p.isBlank(); de = d.isBlank(); if (!pe && !de) { vm.setPickup(Place(addressText = p.trim())); vm.setDropoff(Place(addressText = d.trim())); nav.navigate("delivery_fare_goods") } }
            )
        )
    }
}

// ---- P36
@Composable
fun DeliveryFareScreenGlass(kind: DeliveryKind, foodVm: FoodViewModel, nav: NavController) {
    val quote by foodVm.quote.collectAsState(); val qs by foodVm.quoteState.collectAsState(); val address by foodVm.deliveryAddress.collectAsState(); val online by rememberOnline()
    BubuTheme {
        DeliveryFareContent(
            DeliveryFareUiState(kind, loading = kind == DeliveryKind.FOOD && qs == "loading", error = kind == DeliveryKind.FOOD && qs == "error", itemsTotal = foodVm.cartTotalDzd().toDouble(),
                deliveryFee = quote?.deliveryFeeDzd, distanceKm = quote?.distanceKm?.takeIf { it > 0 }, distanceUnknown = quote?.distanceUnknown == true, address = address, offline = !online),
            DeliveryFareActions(onBack = { nav.popBackStack() }, onRetry = { foodVm.loadQuote() }, onNext = { nav.navigate(Routes.DELIVERY_CONFIRM + "/" + (if (kind == DeliveryKind.FOOD) "food" else "goods")) })
        )
    }
}

// ---- P37 / X07
@Composable
fun DeliveryConfirmScreenGlass(kind: DeliveryKind, foodVm: FoodViewModel, goodsVm: GoodsViewModel, nav: NavController) {
    val online by rememberOnline()
    val address by foodVm.deliveryAddress.collectAsState(); val quote by foodVm.quote.collectAsState(); val placing by foodVm.placing.collectAsState()
    val orderErr by foodVm.orderError.collectAsState(); val placed by foodVm.placedOrder.collectAsState(); val cart by foodVm.cart.collectAsState()
    val category by goodsVm.category.collectAsState(); val pickup by goodsVm.pickup.collectAsState(); val dropoff by goodsVm.dropoff.collectAsState()
    val desc by goodsVm.description.collectAsState(); val weight by goodsVm.weightKg.collectAsState(); val created by goodsVm.created.collectAsState(); val goodsErr by goodsVm.lastError.collectAsState()
    var submitting by remember { mutableStateOf(false) }
    LaunchedEffect(placed?.id) { if (kind == DeliveryKind.FOOD) placed?.let { nav.navigate("delivery_tracking/food/${it.id}") { popUpTo(Routes.DELIVERY_HOME) { inclusive = false } } } }
    LaunchedEffect(created?.id) { if (kind == DeliveryKind.GOODS) created?.let { submitting = false; nav.navigate("delivery_tracking/goods/${it.id}") { popUpTo(Routes.DELIVERY_HOME) { inclusive = false } } } }
    val lines: List<Pair<String, String>>
    val title: String; val total: Double?
    if (kind == DeliveryKind.FOOD) {
        title = foodVm.selectedRestaurant()?.name.orEmpty()
        lines = cart.values.map { "${it.quantity}×  ${it.item.name}" to money(it.item.priceDzd.toDouble() * it.quantity) } +
            (stringResource(R.string.gs_delivery_fee) to (quote?.deliveryFeeDzd?.let { money(it) } ?: stringResource(R.string.gp_dash)))
        total = quote?.deliveryFeeDzd?.let { it + foodVm.cartTotalDzd() }
    } else {
        title = goodsCategoryLabel(category)
        lines = listOfNotNull(desc.takeIf { it.isNotBlank() }?.let { stringResource(R.string.gp_parcel_content) to it }, stringResource(R.string.gp_parcel_weight) to stringResource(R.string.gp_kg_value, weight.toString()))
        total = null
    }
    BubuTheme {
        DeliveryConfirmContent(
            DeliveryConfirmUiState(kind, title, lines, if (kind == DeliveryKind.GOODS) pickup.addressText else null, if (kind == DeliveryKind.FOOD) address else dropoff.addressText, total,
                submitting = placing || submitting, error = if (kind == DeliveryKind.FOOD) orderErr else goodsErr, offline = !online),
            DeliveryConfirmActions(onBack = { nav.popBackStack() }, onConfirm = {
                if (kind == DeliveryKind.FOOD) foodVm.placeOrder(address) else { submitting = true; goodsVm.book { } }
            })
        )
    }
    LaunchedEffect(goodsErr) { if (goodsErr != null) submitting = false }
}

// ---- P38
@Composable
fun DeliveryTrackingScreenGlass(kind: DeliveryKind, id: String, foodVm: FoodViewModel, goodsVm: GoodsViewModel, nav: NavController) {
    val online by rememberOnline()
    val order by foodVm.placedOrder.collectAsState(); val selected by goodsVm.selected.collectAsState(); val created by goodsVm.created.collectAsState(); val goodsPin by goodsVm.lastPin.collectAsState()
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (kind == DeliveryKind.FOOD) { if (order?.id != id) failed = !foodVm.openOrder(id); while (true) { foodVm.refreshOrder(); kotlinx.coroutines.delay(10_000L) } }
        else { val d = goodsVm.deliveries.value.firstOrNull { it.id == id } ?: created?.takeIf { it.id == id }; if (d != null) while (true) { goodsVm.selectDelivery(d); kotlinx.coroutines.delay(10_000L) } else failed = true }
    }
    val food: FoodOrder? = order?.takeIf { it.id == id }
    val goods: GoodsDelivery? = (selected ?: created)?.takeIf { it.id == id }
    val status = if (kind == DeliveryKind.FOOD) food?.status else goods?.status
    val ui = when {
        status == null -> DeliveryTrackingUiState(kind, loading = !failed, error = failed, offline = !online)
        else -> DeliveryTrackingUiState(kind, steps = deliverySteps(kind, status), cancelled = status == "cancelled" || status == "failed",
            pin = if (kind == DeliveryKind.FOOD) food?.deliveryPin else (goods?.deliveryPin ?: goodsPin), title = if (kind == DeliveryKind.FOOD) food?.restaurant?.name ?: stringResource(R.string.glass_service_delivery) else goodsCategoryLabel(goods!!.category),
            dropoff = if (kind == DeliveryKind.FOOD) food?.deliveryAddress.orEmpty() else goods?.dropoffAddress.orEmpty(), totalDzd = if (kind == DeliveryKind.FOOD) food?.totalDzd ?: 0.0 else goods?.priceDzd ?: 0.0,
            offline = !online, delivered = status == "delivered")
    }
    BubuTheme {
        DeliveryTrackingContent(ui, DeliveryTrackingActions(
            onBack = { nav.popBackStack() }, onSupport = { nav.navigate(Routes.SUPPORT) },
            onRefresh = { failed = false; if (kind == DeliveryKind.FOOD) foodVm.refreshOrder() else goods?.let { goodsVm.selectDelivery(it) } },
            onDelivered = { nav.navigate("delivery_completed/${if (kind == DeliveryKind.FOOD) "food" else "goods"}/$id") }))
    }
}

// ---- P39
@Composable
fun DeliveryCompletedScreenGlass(kind: DeliveryKind, id: String, foodVm: FoodViewModel, goodsVm: GoodsViewModel, nav: NavController) {
    val order by foodVm.placedOrder.collectAsState(); val selected by goodsVm.selected.collectAsState()
    val total = if (kind == DeliveryKind.FOOD) order?.totalDzd ?: 0.0 else selected?.priceDzd ?: 0.0
    val title = if (kind == DeliveryKind.FOOD) order?.restaurant?.name ?: stringResource(R.string.glass_service_delivery) else selected?.let { goodsCategoryLabel(it.category) } ?: stringResource(R.string.glass_service_delivery)
    BubuTheme {
        DeliveryCompletedContent(DeliveryCompletedUiState(kind, title, total), DeliveryCompletedActions(
            onHome = { nav.navigate(Routes.PASSENGER_HOME) { popUpTo(Routes.PASSENGER_HOME) { inclusive = false } } },
            onDetails = { nav.navigate("delivery_details/${if (kind == DeliveryKind.FOOD) "food" else "goods"}/$id") }))
    }
}

// ---- P51
@Composable
fun MyDeliveriesScreenGlass(foodVm: FoodViewModel, goodsVm: GoodsViewModel, parcelVm: ParcelViewModel, nav: NavController, segmentStart: Int = 0) {
    var segment by remember { mutableStateOf(segmentStart) }
    val goods by goodsVm.deliveries.collectAsState(); val food by foodVm.myOrders.collectAsState(); val fs by foodVm.myOrdersState.collectAsState()
    val parcels by parcelVm.serverParcels.collectAsState(); val online by rememberOnline()
    LaunchedEffect(Unit) { goodsVm.refresh(); foodVm.loadMyOrders(); parcelVm.refreshParcels() }
    val items = (food.map { DeliveryListItem(DeliveryKind.FOOD, it.id, it.restaurant?.name ?: stringResource(R.string.gs_order_food), it.deliveryAddress, deliveryStatusText(it.status), deliveryBadge(it.status), it.totalDzd) } +
        goods.map { DeliveryListItem(DeliveryKind.GOODS, it.id, goodsCategoryLabel(it.category), it.dropoffAddress, deliveryStatusText(it.status), deliveryBadge(it.status), it.priceDzd) })
    BubuTheme {
        MyDeliveriesContent(
            MyDeliveriesUiState(segment, loading = fs == "loading" && items.isEmpty(), error = fs == "error" && items.isEmpty(), deliveries = items, parcels = ParcelListUiState(items = parcelListItems(parcels), offline = !online), offline = !online),
            MyDeliveriesActions(
                onSegment = { segment = it }, onRetry = { foodVm.loadMyOrders(); goodsVm.refresh() }, onNew = { nav.navigate(Routes.DELIVERY_HOME) }, onBell = { nav.navigate(Routes.NOTIFICATIONS) },
                onOpenDelivery = { nav.navigate("delivery_details/${if (it.kind == DeliveryKind.FOOD) "food" else "goods"}/${it.id}") },
                parcelActions = ParcelListActions(onOpen = { nav.navigate("parcel_details/$it") }, onRetry = { parcelVm.refreshParcels() }, onSend = { nav.navigate(Routes.PARCEL) })
            )
        )
    }
}

// ---- P52
@Composable
fun DeliveryDetailsScreenGlass(kind: DeliveryKind, id: String, foodVm: FoodViewModel, goodsVm: GoodsViewModel, nav: NavController) {
    val food by foodVm.myOrders.collectAsState(); val placed by foodVm.placedOrder.collectAsState(); val goods by goodsVm.deliveries.collectAsState()
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(id) { if (kind == DeliveryKind.FOOD && food.none { it.id == id } && placed?.id != id) failed = !foodVm.openOrder(id) else if (kind == DeliveryKind.GOODS && goods.none { it.id == id }) goodsVm.refresh() }
    val f = food.firstOrNull { it.id == id } ?: placed?.takeIf { it.id == id }
    val g = goods.firstOrNull { it.id == id }
    val ui = when {
        kind == DeliveryKind.FOOD && f != null -> DeliveryDetailsUiState(kind, title = f.restaurant?.name ?: stringResource(R.string.gs_order_food), statusText = deliveryStatusText(f.status), status = deliveryBadge(f.status),
            lines = f.items.map { "${it.quantity}×  ${it.name}" to money(it.lineTotalDzd) } + listOf(stringResource(R.string.gs_delivery_fee) to money(f.deliveryFeeDzd)), dropoff = f.deliveryAddress, totalDzd = f.totalDzd, created = f.createdAt?.let { formatIsoDate(it) }, canTrack = f.status != "cancelled")
        kind == DeliveryKind.GOODS && g != null -> DeliveryDetailsUiState(kind, title = goodsCategoryLabel(g.category), statusText = deliveryStatusText(g.status), status = deliveryBadge(g.status),
            lines = listOfNotNull(g.description?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.gp_parcel_content) to it }, g.weightKg?.let { stringResource(R.string.gp_parcel_weight) to stringResource(R.string.gp_kg_value, it.toString()) }),
            pickup = g.pickupAddress, dropoff = g.dropoffAddress, totalDzd = g.priceDzd, created = g.createdAt?.let { formatIsoDate(it) }, canTrack = g.status != "cancelled")
        else -> DeliveryDetailsUiState(kind, loading = !failed, error = failed)
    }
    BubuTheme {
        DeliveryDetailsContent(ui, DeliveryDetailsActions(onBack = { nav.popBackStack() }, onSupport = { nav.navigate(Routes.SUPPORT) }, onRetry = { failed = false; foodVm.loadMyOrders(); goodsVm.refresh() },
            onTrack = { nav.navigate("delivery_tracking/${if (kind == DeliveryKind.FOOD) "food" else "goods"}/$id") }))
    }
}
