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
    StitchPage(
        header = { StitchHeader(actions.onBack, stringResource(R.string.gs_back), title = stringResource(R.string.glass_service_delivery)) },
        gap = 16.dp,
        footer = {
            if (state.deliverTo != null) GlassCard(Modifier.fillMaxWidth(), onClick = actions.onAddress, contentPadding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BubuIcon("location_on", size = 24.dp, tint = BubuColor.Blue)
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.gs_deliver_to, state.deliverTo), style = BubuType.label, maxLines = 1)
                        Text(stringResource(R.string.gs_tap_change_address), style = BubuType.body.copy(color = BubuColor.TextSecondary))
                    }
                    BubuIcon("chevron_right", size = 20.dp, mirror = true)
                }
            }
        },
    ) {
        if (state.offline) BubuNoticeBanner(stringResource(R.string.gs_offline_banner), BubuStatus.Warning, icon = "wifi_off")
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 20.dp) {
            BubuIllustration("photo_courier_panel", Modifier.fillMaxWidth().height(176.dp).clip(RoundedCornerShape(BubuRadius.Lg)), ContentScale.Crop)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.gs_delivery_hero_title), style = BubuType.heading, textAlign = TextAlign.Center)
                Text(stringResource(R.string.gs_delivery_hero_sub), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            BubuButton(stringResource(if (state.showFood) R.string.gs_order_now else R.string.gs_goods_delivery), if (state.showFood) actions.onFood else actions.onGoods, trailingIcon = "arrow_forward")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.showFood) DeliveryTile("restaurant", stringResource(R.string.gs_food_delivery), state.foodPerKm?.let { stringResource(R.string.gs_from_per_km, it) } ?: stringResource(R.string.gs_food_sub), true, actions.onFood, Modifier.weight(1f))
            DeliveryTile("shopping_bag", stringResource(R.string.gs_goods_delivery), stringResource(R.string.gs_door_to_door), false, actions.onGoods, Modifier.weight(1f))
        }
    }
}

@Composable
private fun DeliveryTile(icon: String, title: String, sub: String, burgundy: Boolean, onClick: () -> Unit, modifier: Modifier) {
    GlassCard(modifier, onClick = onClick, contentPadding = 16.dp) {
        StitchIconBox(icon, size = 40.dp, bg = if (burgundy) BubuColor.LightBurgundy else BubuColor.LightBlue, fg = if (burgundy) BubuColor.OnLightBurgundy else BubuColor.OnLightBlue)
        Spacer(Modifier.height(12.dp))
        Text(title, style = BubuType.section.copy(fontSize = 16.sp), maxLines = 2)
        Text(sub, style = BubuType.body.copy(color = BubuColor.TextSecondary))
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
            BubuButton(stringResource(R.string.rq_goods_request), actions.onRequest, loading = state.submitting, enabled = !state.offline, height = 56.dp, trailingIcon = "chevron_right")
        }
    ) {
        OfflineStrip(state.offline)
        SectionHeader(stringResource(R.string.gs_goods_category))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoodsCategory.values().forEach { BubuChoiceChip(goodsCategoryLabel(it), it == state.category, { actions.onCategory(it) }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) }
        }
        if (state.pickup != null) PlaceField(state.pickup, stringResource(R.string.rq_from), stringResource(R.string.gp_pickup_hint), "location_on", error = if (state.pickupError) stringResource(R.string.gp_location_required) else null,
            onMyLocation = actions.onMyLocation, myLocationDescription = stringResource(R.string.rq_use_my_location))
        if (state.dropoff != null) {
            PlaceField(state.dropoff, stringResource(R.string.rq_to), stringResource(R.string.rq_where_hint), "navigation", error = if (state.dropoffError) stringResource(R.string.gp_location_required) else null)
            if (state.dropoff.text.isEmpty()) SavedPlaceChips(state.saved, actions.onSavedPick)
        }
        BubuTextField(state.description, actions.onDescription, label = stringResource(R.string.rq_parcel_content_optional), placeholder = stringResource(R.string.gp_parcel_content_hint), leadingIcon = "inventory_2", minHeight = 56.dp)
        when {
            state.estimateLoading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { BubuSpinner(size = 18.dp); Text(stringResource(R.string.rq_parcel_price_loading), style = BubuType.bodySm) }
            state.priceDzd != null -> GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.rq_parcel_price), style = BubuType.label); Text(stringResource(if (state.distanceUnknown) R.string.rq_distance_unknown else R.string.rq_pay_cash), style = BubuType.caption) }
                    Text(money(state.priceDzd), style = BubuType.price.copy(color = BubuColor.Navy))
                }
            }
            state.estimateError -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.rq_parcel_price_error), style = BubuType.bodySm.copy(color = BubuColor.Burgundy), modifier = Modifier.weight(1f))
                BubuTextButton(stringResource(R.string.gp_retry), actions.onRetryEstimate, Modifier.defaultMinSize(minHeight = 48.dp))
            }
            else -> BubuNoticeBanner(stringResource(R.string.rq_parcel_price_hint), BubuStatus.Info, icon = "info")
        }
        BubuNoticeBanner(stringResource(R.string.rq_goods_price_note), BubuStatus.Info, icon = "info")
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
    BubuPage(
        stringResource(R.string.gs_delivery_tracking), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), trailingIcon = "support", onTrailing = actions.onSupport,
        footer = { if (state.delivered) BubuButton(stringResource(R.string.gp_continue), actions.onDelivered) else if (!state.loading && !state.error) BubuButton(stringResource(R.string.gp_refresh), actions.onRefresh, style = BubuButtonStyle.Glass) }
    ) {
        OfflineStrip(state.offline)
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 4) }
              state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRefresh)
              state.cancelled -> EmptyState(stringResource(R.string.gs_delivery_cancelled), body = stringResource(R.string.gs_delivery_cancelled_body), illustration = "empty_box")
              else -> {
                  BubuIllustration(if (state.kind == DeliveryKind.FOOD) "photo_courier_panel" else "photo_trolley_panel", Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(BubuRadius.Card)), ContentScale.Crop)
                  GlassCard(Modifier.fillMaxWidth()) { BubuTimeline(state.steps) }
                  if (!state.delivered) dz.kherja.app.ui.screens.safety.DeliveryPinCard(
                      dz.kherja.app.ui.screens.safety.DeliveryPinCardState(state.pin, state.pinLoading),
                      onCopy = actions.onCopyPin, onShare = actions.onSharePin, onRetry = actions.onRetryPin,
                  )
                  if (actions.onSos != null && !state.delivered) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { dz.kherja.app.ui.screens.safety.SosChip(actions.onSos) }
                  GlassCard(Modifier.fillMaxWidth()) {
                      BubuInfoRow(state.title, state.dropoff)
                      BubuInfoRow(stringResource(R.string.gp_total), money(state.totalDzd), emphasize = true)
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
    BubuPage(stringResource(R.string.gs_delivery_completed), footer = { BubuButton(stringResource(R.string.gp_back_home), actions.onHome) }) {
        SuccessState(stringResource(R.string.gs_delivery_completed), body = stringResource(R.string.gs_delivery_completed_body))
        GlassCard(Modifier.fillMaxWidth()) {
            BubuInfoRow(state.title, "")
            BubuInfoRow(stringResource(R.string.gp_total), money(state.totalDzd), emphasize = true)
            BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
        }
        BubuButton(stringResource(R.string.gp_view_details), actions.onDetails, style = BubuButtonStyle.Glass, height = 48.dp)
    }
}

// ============================================================================ P51 — My deliveries (Deliveries | Parcels)
data class DeliveryListItem(val kind: DeliveryKind, val id: String, val title: String, val subtitle: String, val statusText: String, val status: BubuStatus, val totalDzd: Double)
data class MyDeliveriesUiState(
    val segment: Int = 0, val loading: Boolean = false, val error: Boolean = false, val deliveries: List<DeliveryListItem> = emptyList(), val parcels: ParcelListUiState = ParcelListUiState(), val offline: Boolean = false,
)
data class MyDeliveriesActions(val onSegment: (Int) -> Unit = {}, val onOpenDelivery: (DeliveryListItem) -> Unit = {}, val onRetry: () -> Unit = {}, val onNew: () -> Unit = {}, val parcelActions: ParcelListActions = ParcelListActions(), val onBell: () -> Unit = {})

@Composable
fun MyDeliveriesContent(state: MyDeliveriesUiState, actions: MyDeliveriesActions, bottomInset: androidx.compose.ui.unit.Dp = 104.dp) {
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
                      else -> state.deliveries.forEach { d ->
                          GlassListRow(d.title, subtitle = d.subtitle, icon = if (d.kind == DeliveryKind.FOOD) "food_delivery" else "goods_delivery", onClick = { actions.onOpenDelivery(d) }, trailing = {
                              Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) { StatusBadge(d.statusText, d.status); Text(money(d.totalDzd), style = BubuType.priceSm) }
                          })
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
        footer = { if (!state.loading && !state.error && state.canTrack) BubuButton(stringResource(R.string.gs_track_delivery), actions.onTrack, leadingIcon = "tracking") }) {
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
              state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              else -> {
                  GlassCard(Modifier.fillMaxWidth()) {
                      Row(verticalAlignment = Alignment.CenterVertically) { Text(state.title, style = BubuType.section, modifier = Modifier.weight(1f)); StatusBadge(state.statusText, state.status) }
                      BubuDivider(Modifier.padding(vertical = 8.dp))
                      if (state.pickup != null) BubuRouteCard(state.pickup, state.dropoff) else BubuInfoRow(stringResource(R.string.gs_delivery_address), state.dropoff)
                  }
                  GlassCard(Modifier.fillMaxWidth()) {
                      state.lines.forEach { BubuInfoRow(it.first, it.second) }
                      if (state.created != null) BubuInfoRow(stringResource(R.string.gp_date), state.created)
                      BubuDivider(Modifier.padding(vertical = 6.dp))
                      BubuInfoRow(stringResource(R.string.gp_total), money(state.totalDzd), emphasize = true)
                      BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                  }
                  BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}
