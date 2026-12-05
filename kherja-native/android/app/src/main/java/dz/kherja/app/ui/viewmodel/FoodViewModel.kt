package dz.kherja.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dz.kherja.app.data.api.ApiService
import dz.kherja.app.data.model.ConfirmFoodDeliveryRequest
import dz.kherja.app.data.model.CreateFoodOrderRequest
import dz.kherja.app.data.model.FoodOrder
import dz.kherja.app.data.model.FoodOrderLine
import dz.kherja.app.data.model.MenuItem
import dz.kherja.app.data.model.Restaurant
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Food ordering catalogue + cart (board Row 2/3: Restaurants,
 * RestaurantMenu, Cart, Checkout).
 *
 * The catalogue comes from the REAL backend (GET /restaurants,
 * GET /restaurants/:id/menu) and checkout places a real food order
 * (POST /food-orders, cash on delivery); the order is tracked with
 * GET /food-orders/:id and delivery is confirmed with the 4-digit PIN
 * via POST /food-orders/:id/confirm-delivery (courier-side — the
 * passenger hands the PIN to the courier at the door). Prices always
 * come from the server menu; the cart/checkout screens show the items
 * subtotal + the restaurant's flat delivery fee (delivery_fee_dzd)
 * before the order is placed, and the server returns the final total
 * in the placed order.
 *
 * The cart stays local (no backend cart). [api] is nullable only so
 * the Paparazzi screenshot tests can construct the ViewModel without
 * a network layer — production always passes the real ApiService (see
 * MainActivity). With a null api the catalogue stays empty unless
 * [seedCatalogue] is called; see that function for why.
 */
data class FoodMenuItem(
    val id: String,
    val name: String,
    val priceDzd: Int,
    val description: String = ""
)

data class FoodRestaurant(
    val id: String,
    val name: String,
    val category: String, // Pizza | Burgers | Sushi
    val rating: Double,
    val reviewsLabel: String,
    val etaMinutes: Int,
    val address: String,
    /** Flat delivery fee from the server (delivery_fee_dzd, 150 DZD). */
    val deliveryFeeDzd: Double = 0.0,
    val items: List<FoodMenuItem>
)

data class FoodCartLine(val item: FoodMenuItem, val quantity: Int)

class FoodViewModel(private val api: ApiService? = null) : ViewModel() {

    // -- Catalogue (server) -------------------------------------------------

    private val _restaurants = MutableStateFlow<List<FoodRestaurant>>(emptyList())
    /** Restaurants from GET /restaurants (empty until loaded). */
    val restaurants: StateFlow<List<FoodRestaurant>> = _restaurants.asStateFlow()

    private val _isLoadingRestaurants = MutableStateFlow(false)
    val isLoadingRestaurants: StateFlow<Boolean> = _isLoadingRestaurants.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    private val _menus = MutableStateFlow<Map<String, List<FoodMenuItem>>>(emptyMap())
    /** Menus fetched from GET /restaurants/:id/menu, keyed by restaurant id. */
    val menus: StateFlow<Map<String, List<FoodMenuItem>>> = _menus.asStateFlow()

    /** Loads the restaurant list once (no-op while a load is running). */
    fun loadRestaurants() {
        val api = api ?: return
        if (_isLoadingRestaurants.value) return
        viewModelScope.launch {
            _isLoadingRestaurants.value = true
            _loadError.value = null
            try {
                _restaurants.value = api.listRestaurants().data.map { it.toUi() }
            } catch (e: Exception) {
                _loadError.value = e.message ?: "Could not load restaurants."
            } finally {
                _isLoadingRestaurants.value = false
            }
        }
    }

    /** Loads one restaurant's menu (no-op if already loaded). */
    fun loadMenu(restaurantId: String) {
        val api = api ?: return
        if (_menus.value.containsKey(restaurantId)) return
        viewModelScope.launch {
            try {
                val items = api.getRestaurantMenu(restaurantId).data.map { it.toUi() }
                _menus.value = _menus.value + (restaurantId to items)
            } catch (e: Exception) {
                // Menu stays as the catalogue items (empty for server data);
                // the screen shows the empty-menu state instead of crashing.
            }
        }
    }

    /**
     * Screenshot-test seeding (Paparazzi runs at virtual time 0, so no
     * viewModelScope work has run when the picture is taken): loads the
     * board catalogue synchronously. Production never calls this — the
     * catalogue comes from GET /restaurants.
     */
    fun seedCatalogue(restaurants: List<FoodRestaurant>) {
        _restaurants.value = restaurants
    }

    /**
     * Category chips: the board's All / Pizza / Burgers / Sushi, plus any
     * extra server category not on the board. The board chips stay even
     * when the catalogue has no Sushi restaurant (the board lists only
     * Pizza House and Burger King).
     */
    fun categories(): List<String> =
        (listOf("All", "Pizza", "Burgers", "Sushi") + _restaurants.value.map { it.category })
            .distinct()

    fun visibleRestaurants(): List<FoodRestaurant> =
        _restaurants.value.filter { r ->
            (_category.value == "All" || r.category == _category.value) &&
                (_query.value.isBlank() ||
                    r.name.contains(_query.value, ignoreCase = true))
        }

    fun restaurant(id: String): FoodRestaurant? = _restaurants.value.firstOrNull { it.id == id }

    /**
     * Menu for a restaurant: the fetched menu when present, otherwise the
     * catalogue items that came with the restaurant (screenshot seeds, or
     * GET /restaurants/:id which embeds the menu). Synchronous, so the
     * menu screen renders at Paparazzi virtual time 0.
     */
    fun menuFor(restaurantId: String): List<FoodMenuItem> =
        _menus.value[restaurantId] ?: restaurant(restaurantId)?.items.orEmpty()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    fun setQuery(value: String) { _query.value = value }

    private val _category = MutableStateFlow("All")
    val category: StateFlow<String> = _category.asStateFlow()
    fun setCategory(value: String) { _category.value = value }

    private val _selectedRestaurantId = MutableStateFlow<String?>(null)
    val selectedRestaurantId: StateFlow<String?> = _selectedRestaurantId.asStateFlow()
    fun selectRestaurant(id: String) { _selectedRestaurantId.value = id }

    // -- Cart (local) --------------------------------------------------------

    private val _cart = MutableStateFlow<Map<String, FoodCartLine>>(emptyMap())
    /** Cart lines keyed by menu-item id (ids are unique per restaurant except Coca Cola, which is shared across restaurants, so sharing a line is correct). */
    val cart: StateFlow<Map<String, FoodCartLine>> = _cart.asStateFlow()

    fun quantityOf(itemId: String): Int = _cart.value[itemId]?.quantity ?: 0

    fun addToCart(item: FoodMenuItem) {
        val current = _cart.value.toMutableMap()
        val line = current[item.id]
        current[item.id] = FoodCartLine(item, (line?.quantity ?: 0) + 1)
        _cart.value = current
    }

    fun removeOne(item: FoodMenuItem) {
        val current = _cart.value.toMutableMap()
        val line = current[item.id] ?: return
        if (line.quantity <= 1) current.remove(item.id)
        else current[item.id] = line.copy(quantity = line.quantity - 1)
        _cart.value = current
    }

    fun cartLines(): List<FoodCartLine> = _cart.value.values.toList()

    /** Items sum only — the server adds the delivery fee at order time. */
    fun cartTotalDzd(): Int = _cart.value.values.sumOf { it.item.priceDzd * it.quantity }

    /** The restaurant the cart belongs to (null until one is selected). */
    fun selectedRestaurant(): FoodRestaurant? =
        _selectedRestaurantId.value?.let { restaurant(it) }

    /**
     * Flat delivery fee for the selected restaurant, straight from the
     * server (restaurant delivery_fee_dzd, 150 DZD) — never hardcoded.
     */
    fun deliveryFeeDzd(): Double = selectedRestaurant()?.deliveryFeeDzd ?: 0.0

    /** Items subtotal + delivery fee — the total shown before ordering. */
    fun cartTotalWithFeeDzd(): Double = cartTotalDzd().toDouble() + deliveryFeeDzd()

    fun cartCount(): Int = _cart.value.values.sumOf { it.quantity }

    fun clearCart() { _cart.value = emptyMap() }

    /** One-line order summary for the placed-order card. */
    fun orderSummary(): String {
        val restaurant = _selectedRestaurantId.value?.let { restaurant(it) }
        val lines = cartLines().joinToString(", ") { "${it.quantity}x ${it.item.name}" }
        return listOfNotNull(restaurant?.name, lines.ifBlank { null }).joinToString(": ")
    }

    // -- Placing + tracking (POST /food-orders, GET /food-orders/:id) ------

    private val _placing = MutableStateFlow(false)
    val placing: StateFlow<Boolean> = _placing.asStateFlow()

    private val _placedOrder = MutableStateFlow<FoodOrder?>(null)
    /** The order returned by POST /food-orders (null until placed). */
    val placedOrder: StateFlow<FoodOrder?> = _placedOrder.asStateFlow()

    /** The 4-digit delivery PIN — present ONLY in the place-order response. */
    val lastPin: String? get() = _placedOrder.value?.deliveryPin

    private val _orderError = MutableStateFlow<String?>(null)
    val orderError: StateFlow<String?> = _orderError.asStateFlow()

    /**
     * Places the order: POST /food-orders with the cart lines
     * (menu_item_id + quantity — prices always come from the server
     * menu), the delivery address and cash payment. The cart is cleared
     * only after the server confirms the order — never before.
     */
    fun placeOrder(deliveryAddress: String) {
        val api = api ?: run {
            _orderError.value = "Food ordering is not available."
            return
        }
        val restaurantId = _selectedRestaurantId.value ?: return
        val lines = cartLines()
        if (lines.isEmpty() || _placing.value) return
        viewModelScope.launch {
            _placing.value = true
            _orderError.value = null
            try {
                val order = api.createFoodOrder(
                    UUID.randomUUID().toString(),
                    CreateFoodOrderRequest(
                        restaurantId = restaurantId,
                        items = lines.map { FoodOrderLine(menuItemId = it.item.id, quantity = it.quantity) },
                        deliveryAddress = deliveryAddress,
                        note = _note.value.ifBlank { null },
                        paymentMethod = "cash"
                    )
                )
                _placedOrder.value = order
                clearCart()
            } catch (e: Exception) {
                _orderError.value = e.message ?: "Could not place the order."
            } finally {
                _placing.value = false
            }
        }
    }

    // -- Server delivery quote (POST /food-orders/estimate: 90 DZD/km, computed by the server) --------
    private val _quote = MutableStateFlow<dz.kherja.app.data.model.FoodEstimate?>(null)
    val quote: StateFlow<dz.kherja.app.data.model.FoodEstimate?> = _quote.asStateFlow()
    private val _quoteState = MutableStateFlow("idle")
    /** idle | loading | ok | error */
    val quoteState: StateFlow<String> = _quoteState.asStateFlow()
    private val _deliveryAddress = MutableStateFlow("")
    val deliveryAddress: StateFlow<String> = _deliveryAddress.asStateFlow()
    fun setDeliveryAddress(v: String) { _deliveryAddress.value = v }
    private val _note = MutableStateFlow("")
    val note: StateFlow<String> = _note.asStateFlow()
    fun setNote(v: String) { _note.value = v }

    private var quoteJob: kotlinx.coroutines.Job? = null

    fun loadQuote() {
        val api = api ?: run { _quoteState.value = "error"; return }
        val rid = _selectedRestaurantId.value ?: return
        quoteJob?.cancel()
        quoteJob = viewModelScope.launch {
            _quoteState.value = "loading"
            try {
                _quote.value = api.estimateFoodOrder(dz.kherja.app.data.model.FoodEstimateRequest(rid, _deliveryAddress.value.ifBlank { null }))
                _quoteState.value = "ok"
            } catch (e: Exception) { _quoteState.value = "error" }
        }
    }

    // -- My food orders (GET /food-orders) ----------------------------------------------------------
    private val _myOrders = MutableStateFlow<List<FoodOrder>>(emptyList())
    val myOrders: StateFlow<List<FoodOrder>> = _myOrders.asStateFlow()
    private val _myOrdersState = MutableStateFlow("idle")
    val myOrdersState: StateFlow<String> = _myOrdersState.asStateFlow()
    fun loadMyOrders() {
        val api = api ?: run { _myOrdersState.value = "error"; return }
        viewModelScope.launch {
            _myOrdersState.value = "loading"
            try { _myOrders.value = api.listFoodOrders().data; _myOrdersState.value = "ok" } catch (e: Exception) { _myOrdersState.value = "error" }
        }
    }

    /** Opens an existing order (list -> tracking/details). Returns false when it cannot be loaded. */
    suspend fun openOrder(id: String): Boolean {
        val api = api ?: return false
        return try { _placedOrder.value = api.getFoodOrder(id); true } catch (e: Exception) { false }
    }

    /** Refreshes the placed order's status (GET /food-orders/:id). */
    fun refreshOrder() {
        val api = api ?: return
        val id = _placedOrder.value?.id ?: return
        viewModelScope.launch {
            try {
                val old = _placedOrder.value
                val fresh = api.getFoodOrder(id)
                // The PIN is only returned at creation: keep the one we already hold.
                _placedOrder.value = fresh.copy(deliveryPin = fresh.deliveryPin ?: old?.deliveryPin)
            } catch (e: Exception) {
                // Keep the last known order; the screen keeps showing it.
            }
        }
    }

    /**
     * Confirms delivery with the 4-digit PIN (POST
     * /food-orders/:id/confirm-delivery). Courier-side: the server only
     * allows the assigned courier (or an admin) to confirm — the
     * passenger hands the PIN to the courier at the door. [orderId]
     * confirms a specific order (courier queue); when omitted it
     * confirms the order this passenger just placed.
     */
    fun confirmDelivery(pin: String, orderId: String? = null) {
        val api = api ?: return
        val id = orderId ?: _placedOrder.value?.id ?: return
        viewModelScope.launch {
            try {
                val updated = api.confirmFoodDelivery(
                    id, UUID.randomUUID().toString(), ConfirmFoodDeliveryRequest(pin)
                )
                if (_placedOrder.value?.id == id) _placedOrder.value = updated
                _courierOrders.value =
                    _courierOrders.value.map { if (it.id == id) updated else it }
            } catch (e: Exception) {
                _orderError.value = e.message ?: "Could not confirm delivery."
            }
        }
    }

    fun clearOrderError() { _orderError.value = null }

    // -- Courier queue (GET /food-orders?scope=queue) ----------------------

    private val _courierOrders = MutableStateFlow<List<FoodOrder>>(emptyList())
    /** Food orders assigned to this courier (empty until loaded). */
    val courierOrders: StateFlow<List<FoodOrder>> = _courierOrders.asStateFlow()

    private val _courierLoading = MutableStateFlow(false)
    val courierLoading: StateFlow<Boolean> = _courierLoading.asStateFlow()

    /** Loads the courier's assigned food orders (no-op while loading). */
    fun loadCourierQueue() {
        val api = api ?: return
        if (_courierLoading.value) return
        viewModelScope.launch {
            _courierLoading.value = true
            _orderError.value = null
            try {
                _courierOrders.value = api.listFoodOrders(scope = "queue").data
            } catch (e: Exception) {
                _orderError.value = e.message ?: "Could not load food deliveries."
            } finally {
                _courierLoading.value = false
            }
        }
    }

    fun clearPlacedOrder() {
        _placedOrder.value = null
        _orderError.value = null
    }

    // -- Server -> UI mapping ------------------------------------------------

    private fun Restaurant.toUi(): FoodRestaurant = FoodRestaurant(
        id = id,
        name = name,
        category = category,
        rating = rating,
        reviewsLabel = reviewsLabel(reviewsCount),
        etaMinutes = etaMinutes,
        address = address ?: "",
        deliveryFeeDzd = deliveryFeeDzd,
        items = menu.map { it.toUi() }
    )

    private fun MenuItem.toUi(): FoodMenuItem = FoodMenuItem(
        id = id,
        name = name,
        priceDzd = priceDzd.toInt(),
        description = description ?: ""
    )

    private fun reviewsLabel(count: Int): String =
        if (count >= 1000) "${count / 1000}k" else "$count"
}
