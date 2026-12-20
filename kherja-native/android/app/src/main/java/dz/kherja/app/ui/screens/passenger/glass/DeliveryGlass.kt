@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import dz.kherja.app.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.Text

enum class DeliveryKind { FOOD, GOODS }

// ============================================================================ P32 — delivery home (Stitch p32_delivery_home)
/** [foodPerKm] only when the server told us (never hard-coded); [deliverTo] = the passenger's first saved address, if any. */
data class DeliveryHomeUiState(val offline: Boolean = false, val foodPerKm: Int? = null, val deliverTo: String? = null, /** false = server says food ordering is off: the food entries are removed */ val showFood: Boolean = true)
data class DeliveryHomeActions(val onBack: () -> Unit = {}, val onFood: () -> Unit = {}, val onGoods: () -> Unit = {}, val onMyDeliveries: () -> Unit = {}, val onAddress: () -> Unit = {})

@Composable
fun DeliveryHomeContent(state: DeliveryHomeUiState, actions: DeliveryHomeActions) {
    BubuPage(stringResource(R.string.glass_service_delivery), onBack = actions.onBack, backDescription = stringResource(R.string.gs_back), spacing = 14.dp) {
        if (state.offline) BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off")
        if (state.deliverTo != null) BubuEnterItem(0, Modifier.fillMaxWidth()) {
            GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), onClick = actions.onAddress, contentPadding = 0.dp) {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BubuIcon("location_on", size = 24.dp, tint = BubuColor.Blue)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.gs_deliver_to, state.deliverTo), style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.gs_tap_change_address), style = BubuType.body.copy(fontSize = 13.sp, color = BubuColor.TextSecondary))
                    }
                    BubuIcon("chevron_right", size = 20.dp, mirror = true)
                }
            }
        }
        BubuEnterItem(1, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.gs_delivery_hero_title), style = BubuType.heading)
                Text(stringResource(R.string.gs_delivery_hero_sub), style = BubuType.body.copy(fontSize = 14.sp, color = BubuColor.TextSecondary))
            }
        }
        if (state.showFood) BubuEnterItem(2, Modifier.fillMaxWidth()) {
            DeliveryServiceCard("restaurant", stringResource(R.string.gs_food_delivery), state.foodPerKm?.let { stringResource(R.string.gs_from_per_km, it) } ?: stringResource(R.string.gs_food_sub),
                Color(0xFF80868C), Color(0xFF06080A), actions.onFood)
        }
        BubuEnterItem(3, Modifier.fillMaxWidth()) {
            DeliveryServiceCard("inventory_2", stringResource(R.string.gs_goods_delivery), stringResource(R.string.gs_door_to_door), Color(0xFF111416), Color(0xFF111416), actions.onGoods)
        }
        BubuEnterItem(4, Modifier.fillMaxWidth()) {
            NDListCard(stringResource(R.string.gs_tab_deliveries), stringResource(R.string.gs_deliveries_empty_body), "local_shipping", onClick = actions.onMyDeliveries, from = Color(0xFF06080A), to = Color(0xFF111416),
                trailing = { BubuIcon("chevron_right", size = 20.dp, mirror = true) })
        }
    }
}

/** Artboard card: coloured gradient tile with a flat line icon on the start side, title / subtitle / blue call to action. */
@Composable
private fun DeliveryServiceCard(icon: String, title: String, sub: String, from: Color, to: Color, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), onClick = onClick, contentPadding = 0.dp) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).heightIn(min = 150.dp)) {
            Box(Modifier.width(128.dp).fillMaxHeight().background(Brush.linearGradient(listOf(from, to))), contentAlignment = Alignment.Center) {
                BubuIcon(icon, size = 44.dp, tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(16.dp)) {
                Text(title, style = BubuType.section.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2)
                Text(sub, style = BubuType.body.copy(fontSize = 13.sp, color = BubuColor.TextSecondary), modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(12.dp).weight(1f, fill = false))
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.gs_order_now), style = BubuType.label.copy(fontSize = 13.sp, color = BubuColor.Blue))
                    BubuIcon("arrow_forward", size = 16.dp, tint = BubuColor.Blue, mirror = true)
                }
            }
        }
    }
}

/** Selection pill: navy when selected, white with a light outline otherwise. */
@Composable
internal fun NDNavyChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg by animateColorAsState(if (selected) BubuColor.Navy else Color.White, label = "nbChipBg")
    val fg = if (selected) Color.White else BubuColor.Navy
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier.heightIn(min = 48.dp).clip(shape).background(bg).border(1.5.dp, if (selected) BubuColor.Navy else BubuColor.OutlineVariant, shape)
            .pressScale(onClick).semantics { contentDescription = text; this.selected = selected }.padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = BubuType.label.copy(color = fg), maxLines = 2) }
}

/** White route card with the blue-dot / navy-square markers and two place fields (pickup optional). */
@Composable
internal fun NDRouteFields(
    pickup: PlaceFieldController?, dropoff: PlaceFieldController?, pickupError: Boolean, dropoffError: Boolean,
    saved: List<Pair<PlaceItem, dz.kherja.app.data.model.Place>>, onMyLocation: () -> Unit, onSavedPick: (dz.kherja.app.data.model.Place) -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        if (pickup != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.padding(top = 46.dp)) { NDRouteDot(false) }
            PlaceField(pickup, stringResource(R.string.rq_from), stringResource(R.string.gp_pickup_hint), "location_on", Modifier.weight(1f),
                error = if (pickupError) stringResource(R.string.gp_location_required) else null, onMyLocation = onMyLocation, myLocationDescription = stringResource(R.string.rq_use_my_location))
        }
        if (pickup != null && dropoff != null) Box(Modifier.padding(vertical = 4.dp)) { NDRouteDash() }
        if (dropoff != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.padding(top = 46.dp)) { NDRouteDot(true) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaceField(dropoff, stringResource(R.string.rq_to), stringResource(R.string.rq_where_hint), "navigation", error = if (dropoffError) stringResource(R.string.gp_location_required) else null)
                if (dropoff.text.isEmpty()) SavedPlaceChips(saved, onSavedPick)
            }
        }
    }
}

// ============================================================================ X04 — restaurants
data class RestaurantItem(val id: String, val name: String, val category: String, val rating: Double, val eta: Int, val address: String)
data class RestaurantsUiState(
    val loading: Boolean = false, val error: Boolean = false, val query: String = "", val categories: List<String> = emptyList(), val selected: String = "",
    val restaurants: List<RestaurantItem> = emptyList(), val cartCount: Int = 0, val cartTotal: Double = 0.0, val offline: Boolean = false,
)
data class RestaurantsActions(val onBack: () -> Unit = {}, val onQuery: (String) -> Unit = {}, val onCategory: (String) -> Unit = {}, val onOpen: (String) -> Unit = {}, val onRetry: () -> Unit = {}, val onCart: () -> Unit = {})

@Composable
fun RestaurantsContent(state: RestaurantsUiState, actions: RestaurantsActions) {
    BubuPage(
        stringResource(R.string.gs_restaurants_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = if (state.cartCount > 0) ({ BubuButton(stringResource(R.string.gs_view_cart, state.cartCount, money(state.cartTotal)), actions.onCart, leadingIcon = "food_delivery") }) else null
    ) {
        OfflineStrip(state.offline)
        BubuSearchBar(state.query, actions.onQuery, stringResource(R.string.gs_restaurants_search))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.categories.forEach { BubuChoiceChip(it, it == state.selected, { actions.onCategory(it) }) }
        }
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
              state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.restaurants.isEmpty() -> EmptyState(stringResource(R.string.gs_restaurants_empty), body = stringResource(R.string.gs_restaurants_empty_body), illustration = "food_bag")
              else -> state.restaurants.forEach { r ->
                  GlassListRow(r.name, subtitle = listOfNotNull(r.category, stringResource(R.string.gp_minutes_short, r.eta), r.address.ifBlank { null }).joinToString(" · "), icon = "food_delivery", onClick = { actions.onOpen(r.id) }, trailing = {
                      if (r.rating > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) { BubuIcon("star", size = 14.dp, tint = BubuColor.Star); Text(r.rating.toString().take(3), style = BubuType.label) }
                  })
              }
          }
        }
    }
}

// ============================================================================ X05 — menu
data class MenuItemUi(val id: String, val name: String, val description: String, val priceDzd: Double, val quantity: Int)
data class MenuUiState(
    val name: String = "", val eta: Int = 0, val address: String = "", val items: List<MenuItemUi> = emptyList(), val loading: Boolean = false,
    val cartCount: Int = 0, val cartTotal: Double = 0.0, val offline: Boolean = false,
)
data class MenuActions(val onBack: () -> Unit = {}, val onAdd: (String) -> Unit = {}, val onRemove: (String) -> Unit = {}, val onCart: () -> Unit = {})

@Composable
fun MenuContent(state: MenuUiState, actions: MenuActions) {
    BubuPage(
        state.name, onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        subtitle = listOfNotNull(if (state.eta > 0) stringResource(R.string.gp_minutes_short, state.eta) else null, state.address.ifBlank { null }).joinToString(" · ").ifBlank { null },
        footer = if (state.cartCount > 0) ({ BubuButton(stringResource(R.string.gs_view_cart, state.cartCount, money(state.cartTotal)), actions.onCart, leadingIcon = "food_delivery") }) else null
    ) {
        OfflineStrip(state.offline)
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
              state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_menu_empty), body = stringResource(R.string.gs_menu_empty_body), illustration = "food_bag")
              else -> state.items.forEach { it -> MenuRow(it, actions) }
          }
        }
    }
}

@Composable
private fun MenuRow(m: MenuItemUi, actions: MenuActions) {
    GlassCard(Modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(m.name, style = BubuType.label.copy(fontSize = 15.sp))
                if (m.description.isNotBlank()) Text(m.description, style = BubuType.bodySm, maxLines = 2)
                Text(money(m.priceDzd), style = BubuType.priceSm.copy(color = BubuColor.Blue))
            }
            if (m.quantity == 0) GlassIconButton("plus", { actions.onAdd(m.id) }, contentDescription = stringResource(R.string.gs_add_item))
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton("minus", { actions.onRemove(m.id) }, size = 40.dp, contentDescription = stringResource(R.string.gs_remove_item))
                Text(m.quantity.toString(), style = BubuType.section)
                GlassIconButton("plus", { actions.onAdd(m.id) }, size = 40.dp, contentDescription = stringResource(R.string.gs_add_item))
            }
        }
    }
}

// ============================================================================ Food: "Your order" — cart + address + price + place order on ONE screen
// (it used to be cart -> address -> fare -> confirm = 4 screens). The delivery fee is the server's quote for the address.
data class FoodReviewUiState(
    val restaurant: String = "", val lines: List<MenuItemUi> = emptyList(), val itemsTotal: Double = 0.0,
    val address: PlaceFieldController? = null, val saved: List<Pair<PlaceItem, dz.kherja.app.data.model.Place>> = emptyList(), val note: String = "",
    val deliveryFee: Double? = null, val distanceKm: Double? = null, val distanceUnknown: Boolean = false,
    val quoteLoading: Boolean = false, val quoteError: Boolean = false, val addressError: Boolean = false,
    val submitting: Boolean = false, val error: String? = null, val offline: Boolean = false,
)
data class FoodReviewActions(
    val onBack: () -> Unit = {}, val onAdd: (String) -> Unit = {}, val onRemove: (String) -> Unit = {}, val onBrowse: () -> Unit = {},
    val onMyLocation: () -> Unit = {}, val onSavedPick: (dz.kherja.app.data.model.Place) -> Unit = {}, val onNote: (String) -> Unit = {},
    val onRetryQuote: () -> Unit = {}, val onPlaceOrder: () -> Unit = {},
)

@Composable
fun FoodReviewContent(state: FoodReviewUiState, actions: FoodReviewActions) {
    val total = state.deliveryFee?.let { state.itemsTotal + it }
    BubuPage(
        stringResource(R.string.gs_cart_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = state.restaurant.ifBlank { null },
        footer = if (state.lines.isNotEmpty()) ({
            if (state.error != null) BubuInlineError(stringResource(if (state.error == "offline_queued") R.string.gs_order_offline else R.string.gs_order_failed))
            if (total != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.gp_total), style = BubuType.label); Text(stringResource(R.string.gs_pay_cash_on_delivery), style = BubuType.caption) }
                Text(money(total), style = BubuType.price.copy(color = BubuColor.Navy))
            }
            BubuButton(stringResource(R.string.gs_place_order), actions.onPlaceOrder, loading = state.submitting, enabled = !state.offline && total != null && !state.quoteLoading, height = 56.dp, trailingIcon = "chevron_right")
        }) else null
    ) {
        OfflineStrip(state.offline)
        if (state.lines.isEmpty()) EmptyState(stringResource(R.string.gs_cart_empty), body = stringResource(R.string.gs_cart_empty_body), actionText = stringResource(R.string.gs_browse_restaurants), onAction = actions.onBrowse, illustration = "food_bag")
        else {
            state.lines.forEach { MenuRow(it, MenuActions(onAdd = actions.onAdd, onRemove = actions.onRemove)) }
            if (state.address != null) {
                PlaceField(state.address, stringResource(R.string.gs_delivery_address), stringResource(R.string.gp_destination_hint), "location_on", error = if (state.addressError) stringResource(R.string.gp_location_required) else null,
                    onMyLocation = actions.onMyLocation, myLocationDescription = stringResource(R.string.rq_use_my_location))
                if (state.address.text.isEmpty()) SavedPlaceChips(state.saved, actions.onSavedPick)
            }
            BubuTextField(state.note, actions.onNote, label = stringResource(R.string.gs_courier_note), placeholder = stringResource(R.string.gs_courier_note_hint), minHeight = 56.dp)
            GlassCard(Modifier.fillMaxWidth()) {
                BubuInfoRow(stringResource(R.string.gs_items_subtotal), money(state.itemsTotal))
                when {
                    state.quoteLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.rq_fee_loading), style = BubuType.bodySm) }
                    state.quoteError -> { Text(stringResource(R.string.gs_quote_error), style = BubuType.bodySm.copy(color = BubuColor.Burgundy)); BubuTextButton(stringResource(R.string.gp_retry), actions.onRetryQuote, Modifier.defaultMinSize(minHeight = 48.dp)) }
                    state.deliveryFee != null -> {
                        BubuInfoRow(stringResource(R.string.gs_delivery_fee), money(state.deliveryFee))
                        if (state.distanceKm != null && state.distanceKm > 0) BubuInfoRow(stringResource(R.string.gp_distance), BubuFormat.distanceKm(state.distanceKm, bubuLang()))
                        BubuDivider(Modifier.padding(vertical = 6.dp))
                        BubuInfoRow(stringResource(R.string.gp_total), money(state.itemsTotal + state.deliveryFee), emphasize = true)
                    }
                    else -> Text(stringResource(R.string.rq_fee_after_address), style = BubuType.bodySm)
                }
            }
            if (state.distanceUnknown) BubuNoticeBanner(stringResource(R.string.gs_distance_unknown), BubuStatus.Warning, icon = "info")
            BubuNoticeBanner(stringResource(R.string.rq_delivery_pin_note), BubuStatus.Info, icon = "pin")
        }
    }
}

// ============================================================================ Goods: ONE request screen (was request -> fare -> confirm)
data class GoodsRequestUiState(
    val category: GoodsCategory = GoodsCategory.PARCEL, val pickup: PlaceFieldController? = null, val dropoff: PlaceFieldController? = null, val description: String = "",
    val pickupError: Boolean = false, val dropoffError: Boolean = false, val saved: List<Pair<PlaceItem, dz.kherja.app.data.model.Place>> = emptyList(), val offline: Boolean = false,
    val submitting: Boolean = false, val error: String? = null,
    /** Server price (POST /goods-deliveries/estimate); null = not known yet. */
    val priceDzd: Double? = null, val estimateLoading: Boolean = false, val estimateError: Boolean = false, val distanceUnknown: Boolean = false,
)
data class GoodsRequestActions(
    val onBack: () -> Unit = {}, val onCategory: (GoodsCategory) -> Unit = {}, val onMyLocation: () -> Unit = {}, val onDescription: (String) -> Unit = {},
    val onSavedPick: (dz.kherja.app.data.model.Place) -> Unit = {}, val onRequest: () -> Unit = {}, val onRetryEstimate: () -> Unit = {},
)

@Composable
fun goodsCategoryLabel(c: GoodsCategory) = stringResource(when (c) { GoodsCategory.FOOD -> R.string.gs_cat_food; GoodsCategory.PARCEL -> R.string.gs_cat_parcel; GoodsCategory.CLOTHES -> R.string.gs_cat_clothes; GoodsCategory.DOCUMENTS -> R.string.gs_cat_documents })

@Composable
fun GoodsRequestContent(state: GoodsRequestUiState, actions: GoodsRequestActions) {
    BubuPage(
        stringResource(R.string.gs_goods_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            if (state.error != null) BubuInlineError(stringResource(if (state.error == "offline_queued") R.string.gs_order_offline else R.string.gs_order_failed))
            BubuButton(stringResource(R.string.rq_goods_request), actions.onRequest, style = BubuButtonStyle.Primary, loading = state.submitting, enabled = !state.offline, height = 58.dp, trailingIcon = "arrow_forward")
        }
    ) {
        OfflineStrip(state.offline)
        BubuEnterItem(0, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NDSectionTitle(stringResource(R.string.gs_goods_category))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodsCategory.values().forEach { NDNavyChip(goodsCategoryLabel(it), it == state.category, { actions.onCategory(it) }) }
                }
            }
        }
        BubuEnterItem(1, Modifier.fillMaxWidth()) { NDRouteFields(state.pickup, state.dropoff, state.pickupError, state.dropoffError, state.saved, actions.onMyLocation, actions.onSavedPick) }
        BubuEnterItem(2, Modifier.fillMaxWidth()) {
            BubuTextField(state.description, actions.onDescription, label = stringResource(R.string.rq_parcel_content_optional), placeholder = stringResource(R.string.gp_parcel_content_hint), leadingIcon = "inventory_2", minHeight = 56.dp)
        }
        BubuEnterItem(3, Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    state.estimateLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.rq_parcel_price_loading), style = BubuType.bodySm) }
                    state.priceDzd != null -> {
                        NDSummaryCard(stringResource(R.string.rq_parcel_price), money(state.priceDzd), stringResource(R.string.rq_pay_cash))
                        if (state.distanceUnknown) Text(stringResource(R.string.rq_distance_unknown), style = BubuType.caption, modifier = Modifier.padding(horizontal = 4.dp))
                    }
                    state.estimateError -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.rq_parcel_price_error), style = BubuType.bodySm.copy(color = BubuColor.Danger), modifier = Modifier.weight(1f))
                        BubuTextButton(stringResource(R.string.gp_retry), actions.onRetryEstimate, Modifier.defaultMinSize(minHeight = 48.dp))
                    }
                    else -> Text(stringResource(R.string.rq_parcel_price_hint), style = BubuType.bodySm, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        Text(stringResource(R.string.rq_goods_price_note), style = BubuType.caption, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

// ============================================================================ P38 — tracking (PIN card, never QR)
data class DeliveryTrackingUiState(
    val kind: DeliveryKind, val loading: Boolean = false, val error: Boolean = false, val steps: List<TimelineStep> = emptyList(), val cancelled: Boolean = false,
    val pin: String? = null, val title: String = "", val dropoff: String = "", val totalDzd: Double = 0.0, val offline: Boolean = false,
    val delivered: Boolean = false, val pinLoading: Boolean = false,
)
data class DeliveryTrackingActions(
    val onBack: () -> Unit = {}, val onRefresh: () -> Unit = {}, val onSupport: () -> Unit = {}, val onDelivered: () -> Unit = {}, val onDetails: () -> Unit = {},
    val onCopyPin: () -> Unit = {}, val onSharePin: () -> Unit = {}, val onRetryPin: () -> Unit = {}, val onSos: (() -> Unit)? = null,
)

@Composable
fun DeliveryTrackingContent(state: DeliveryTrackingUiState, actions: DeliveryTrackingActions) {
    NDHeroSheetPage(
        onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        trailingIcon = "support", trailingDescription = stringResource(R.string.gp_report_problem), onTrailing = actions.onSupport,
        hero = {
            NDHeroBadge(if (state.kind == DeliveryKind.FOOD) "restaurant" else "inventory_2")
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.gs_delivery_tracking), style = BubuType.title.copy(fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White), textAlign = TextAlign.Center)
            if (state.title.isNotBlank()) Text(state.title, style = BubuType.body.copy(fontSize = 15.sp, color = NDMuted), textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
        },
        footer = {
            if (state.delivered) BubuButton(stringResource(R.string.gp_continue), actions.onDelivered, height = 58.dp, trailingIcon = "arrow_forward")
            else if (!state.loading && !state.error) NDGreyPill(stringResource(R.string.gp_refresh), actions.onRefresh, icon = "refresh")
        }
    ) {
        OfflineStrip(state.offline)
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 4) }
                state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRefresh)
                state.cancelled -> EmptyState(stringResource(R.string.gs_delivery_cancelled), body = stringResource(R.string.gs_delivery_cancelled_body), illustration = "empty_box")
                else -> {
                    BubuEnterItem(0, Modifier.fillMaxWidth()) { BubuTimeline(state.steps) }
                    if (!state.delivered) BubuEnterItem(1, Modifier.fillMaxWidth()) {
                        dz.kherja.app.ui.screens.safety.DeliveryPinCard(
                            dz.kherja.app.ui.screens.safety.DeliveryPinCardState(state.pin, state.pinLoading),
                            onCopy = actions.onCopyPin, onShare = actions.onSharePin, onRetry = actions.onRetryPin,
                        )
                    }
                    if (actions.onSos != null && !state.delivered) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { dz.kherja.app.ui.screens.safety.SosChip(actions.onSos) }
                    BubuEnterItem(2, Modifier.fillMaxWidth()) {
                        NDSoftBlock {
                            NDSoftRow(state.title, state.dropoff)
                            NDSoftRow(stringResource(R.string.gp_total), money(state.totalDzd), bold = true)
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================ P39 — delivery completed
data class DeliveryCompletedUiState(val kind: DeliveryKind, val title: String, val totalDzd: Double)
data class DeliveryCompletedActions(val onHome: () -> Unit = {}, val onDetails: () -> Unit = {})

@Composable
fun DeliveryCompletedContent(state: DeliveryCompletedUiState, actions: DeliveryCompletedActions) {
    NDHeroSheetPage(
        onBack = null, backDescription = null,
        hero = {
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                NDSuccessRing()
                BubuConfetti(Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.gs_delivery_completed), style = BubuType.title.copy(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White), textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            NDMoney(money(state.totalDzd), 44.sp, 22.sp, Color.White, BubuColor.BlueSoft)
            Text(stringResource(R.string.gp_pay_cash), style = BubuType.body.copy(fontSize = 14.sp, color = NDMuted), modifier = Modifier.padding(top = 6.dp))
        },
        footer = { BubuButton(stringResource(R.string.gp_back_home), actions.onHome, height = 58.dp, trailingIcon = "arrow_forward") }
    ) {
        BubuEnterItem(0, Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF80868C), Color(0xFF111416)))), contentAlignment = Alignment.Center) {
                    BubuIcon(if (state.kind == DeliveryKind.FOOD) "restaurant" else "inventory_2", size = 26.dp, tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(state.title, style = BubuType.section.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2)
                    Text(stringResource(R.string.gs_delivery_completed_body), style = BubuType.body.copy(fontSize = 13.sp, color = BubuColor.TextSecondary))
                }
            }
        }
        BubuEnterItem(1, Modifier.fillMaxWidth()) {
            NDSoftBlock {
                NDSoftRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                NDSoftRow(stringResource(R.string.gp_total), money(state.totalDzd), bold = true)
            }
        }
        BubuEnterItem(2, Modifier.fillMaxWidth()) { NDGreyPill(stringResource(R.string.gp_view_details), actions.onDetails) }
    }
}

// ============================================================================ P51 — My deliveries (Deliveries | Parcels)
data class DeliveryListItem(val kind: DeliveryKind, val id: String, val title: String, val subtitle: String, val statusText: String, val status: BubuStatus, val totalDzd: Double)
data class MyDeliveriesUiState(
    val segment: Int = 0, val loading: Boolean = false, val error: Boolean = false, val deliveries: List<DeliveryListItem> = emptyList(), val parcels: ParcelListUiState = ParcelListUiState(), val offline: Boolean = false,
)
data class MyDeliveriesActions(val onSegment: (Int) -> Unit = {}, val onOpenDelivery: (DeliveryListItem) -> Unit = {}, val onRetry: () -> Unit = {}, val onNew: () -> Unit = {}, val parcelActions: ParcelListActions = ParcelListActions(), val onBell: () -> Unit = {})

@Composable
fun MyDeliveriesContent(state: MyDeliveriesUiState, actions: MyDeliveriesActions, bottomInset: androidx.compose.ui.unit.Dp = dz.kherja.app.ui.glass.bubuNavClearance()) {
    BubuPage(stringResource(R.string.gs_tab_deliveries), trailingIcon = "notifications", onTrailing = actions.onBell, scroll = false) {
        BubuSegmentedTabs(listOf(stringResource(R.string.gs_seg_deliveries), stringResource(R.string.gs_seg_parcels)), state.segment, actions.onSegment)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.segment == 1) ParcelListBody(state.parcels.copy(offline = state.offline), actions.parcelActions)
            else {
                OfflineStrip(state.offline)
                Reveal(state.loading) {
                    when {
                        state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
                        state.error -> ErrorState(stringResource(R.string.gp_list_error), body = stringResource(R.string.gp_list_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                        state.deliveries.isEmpty() -> EmptyState(stringResource(R.string.gs_deliveries_empty), body = stringResource(R.string.gs_deliveries_empty_body), actionText = stringResource(R.string.gs_new_delivery), onAction = actions.onNew, illustration = "food_bag")
                        else -> state.deliveries.forEachIndexed { i, d ->
                            val food = d.kind == DeliveryKind.FOOD
                            BubuEnterItem(i, Modifier.fillMaxWidth()) {
                                NDListCard(d.title, d.subtitle, if (food) "restaurant" else "inventory_2", onClick = { actions.onOpenDelivery(d) },
                                    from = if (food) Color(0xFF80868C) else Color(0xFF111416), to = if (food) Color(0xFF06080A) else Color(0xFF111416),
                                    trailing = {
                                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            StatusBadge(d.statusText, d.status)
                                            Text(money(d.totalDzd), style = BubuType.label.copy(fontSize = 14.sp))
                                        }
                                    })
                            }
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================ P52 — delivery details
data class DeliveryDetailsUiState(
    val kind: DeliveryKind, val loading: Boolean = false, val error: Boolean = false, val title: String = "", val statusText: String = "", val status: BubuStatus = BubuStatus.Info,
    val lines: List<Pair<String, String>> = emptyList(), val pickup: String? = null, val dropoff: String = "", val totalDzd: Double = 0.0, val created: String? = null,
    val canTrack: Boolean = true,
)
data class DeliveryDetailsActions(val onBack: () -> Unit = {}, val onTrack: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun DeliveryDetailsContent(state: DeliveryDetailsUiState, actions: DeliveryDetailsActions) {
    BubuPage(stringResource(R.string.gs_delivery_details), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { if (!state.loading && !state.error && state.canTrack) BubuButton(stringResource(R.string.gs_track_delivery), actions.onTrack, height = 58.dp, trailingIcon = "arrow_forward") }) {
        Reveal(state.loading) {
            when {
                state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
                state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                else -> {
                    BubuEnterItem(0, Modifier.fillMaxWidth()) {
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(state.title, style = BubuType.section.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.weight(1f))
                                StatusBadge(state.statusText, state.status)
                            }
                            Spacer(Modifier.height(14.dp))
                            if (state.pickup != null) NDRouteStatic(state.pickup, state.dropoff, stringResource(R.string.rq_from), stringResource(R.string.rq_to))
                            else NDSoftRow(stringResource(R.string.gs_delivery_address), state.dropoff)
                        }
                    }
                    BubuEnterItem(1, Modifier.fillMaxWidth()) {
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                            state.lines.forEach { NDSoftRow(it.first, it.second) }
                            if (state.created != null) NDSoftRow(stringResource(R.string.gp_date), state.created)
                            NDSoftRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                        }
                    }
                    BubuEnterItem(2, Modifier.fillMaxWidth()) { NDSummaryCard(stringResource(R.string.gp_total), money(state.totalDzd), null) }
                    BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}
