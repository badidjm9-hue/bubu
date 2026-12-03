@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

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
data class DeliveryHomeUiState(val offline: Boolean = false, val foodPerKm: Int? = null, val deliverTo: String? = null)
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
            BubuButton(stringResource(R.string.gs_order_now), actions.onFood, trailingIcon = "arrow_forward")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DeliveryTile("restaurant", stringResource(R.string.gs_food_delivery), state.foodPerKm?.let { stringResource(R.string.gs_from_per_km, it) } ?: stringResource(R.string.gs_food_sub), true, actions.onFood, Modifier.weight(1f))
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
        when {
            state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 3) }
            state.items.isEmpty() -> EmptyState(stringResource(R.string.gs_menu_empty), body = stringResource(R.string.gs_menu_empty_body), illustration = "food_bag")
            else -> state.items.forEach { it -> MenuRow(it, actions) }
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

// ============================================================================ X06 — cart
data class CartUiState(val restaurant: String = "", val lines: List<MenuItemUi> = emptyList(), val subtotal: Double = 0.0)
data class CartActions(val onBack: () -> Unit = {}, val onAdd: (String) -> Unit = {}, val onRemove: (String) -> Unit = {}, val onNext: () -> Unit = {}, val onBrowse: () -> Unit = {})

@Composable
fun CartContent(state: CartUiState, actions: CartActions) {
    BubuPage(
        stringResource(R.string.gs_cart_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = state.restaurant.ifBlank { null },
        footer = if (state.lines.isNotEmpty()) ({ BubuButton(stringResource(R.string.gp_continue), actions.onNext, trailingIcon = "chevron_right") }) else null
    ) {
        if (state.lines.isEmpty()) EmptyState(stringResource(R.string.gs_cart_empty), body = stringResource(R.string.gs_cart_empty_body), actionText = stringResource(R.string.gs_browse_restaurants), onAction = actions.onBrowse, illustration = "food_bag")
        else {
            state.lines.forEach { MenuRow(it, MenuActions(onAdd = actions.onAdd, onRemove = actions.onRemove)) }
            GlassCard(Modifier.fillMaxWidth()) {
                BubuInfoRow(stringResource(R.string.gs_items_subtotal), money(state.subtotal), emphasize = true)
                Text(stringResource(R.string.gs_delivery_fee_next), style = BubuType.caption)
            }
        }
    }
}

// ============================================================================ P34 / P35 — goods request (route + details)
data class GoodsRequestUiState(
    val category: GoodsCategory = GoodsCategory.PARCEL, val pickup: String = "", val dropoff: String = "", val description: String = "", val weightKg: Double = 1.0,
    val pickupError: Boolean = false, val dropoffError: Boolean = false, val saved: List<PlaceItem> = emptyList(), val offline: Boolean = false,
)
data class GoodsRequestActions(
    val onBack: () -> Unit = {}, val onCategory: (GoodsCategory) -> Unit = {}, val onPickup: (String) -> Unit = {}, val onDropoff: (String) -> Unit = {},
    val onDescription: (String) -> Unit = {}, val onWeightMinus: () -> Unit = {}, val onWeightPlus: () -> Unit = {}, val onSavedPick: (PlaceItem) -> Unit = {}, val onNext: () -> Unit = {},
)

@Composable
fun goodsCategoryLabel(c: GoodsCategory) = stringResource(when (c) { GoodsCategory.FOOD -> R.string.gs_cat_food; GoodsCategory.PARCEL -> R.string.gs_cat_parcel; GoodsCategory.CLOTHES -> R.string.gs_cat_clothes; GoodsCategory.DOCUMENTS -> R.string.gs_cat_documents })

@Composable
fun GoodsRequestContent(state: GoodsRequestUiState, actions: GoodsRequestActions) {
    BubuPage(
        stringResource(R.string.gs_goods_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gs_goods_sub),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, trailingIcon = "chevron_right") }
    ) {
        OfflineStrip(state.offline)
        SectionHeader(stringResource(R.string.gs_goods_category))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GoodsCategory.values().forEach { BubuChoiceChip(goodsCategoryLabel(it), it == state.category, { actions.onCategory(it) }) }
        }
        BubuTextField(state.pickup, actions.onPickup, label = stringResource(R.string.gp_pickup_title), placeholder = stringResource(R.string.gp_pickup_hint), leadingIcon = "pickup_location", error = if (state.pickupError) stringResource(R.string.gp_location_required) else null)
        BubuTextField(state.dropoff, actions.onDropoff, label = stringResource(R.string.gp_dropoff_title), placeholder = stringResource(R.string.gp_destination_hint), leadingIcon = "destination", error = if (state.dropoffError) stringResource(R.string.gp_location_required) else null)
        if (state.saved.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.saved.forEach { BubuChoiceChip(it.title, false, { actions.onSavedPick(it) }, icon = it.icon) }
        }
        BubuTextField(state.description, actions.onDescription, label = stringResource(R.string.gp_parcel_content), placeholder = stringResource(R.string.gp_parcel_content_hint), leadingIcon = "goods_delivery")
        SectionHeader(stringResource(R.string.gp_parcel_weight))
        BubuStepper(stringResource(R.string.gp_kg_value, state.weightKg.toString()), actions.onWeightMinus, actions.onWeightPlus, canMinus = state.weightKg > 0.1, canPlus = state.weightKg < 30.0)
    }
}

// ============================================================================ P35 (food) — delivery address
data class DeliveryAddressUiState(val address: String = "", val note: String = "", val saved: List<PlaceItem> = emptyList(), val addressError: Boolean = false, val loadingSaved: Boolean = false)
data class DeliveryAddressActions(val onBack: () -> Unit = {}, val onAddress: (String) -> Unit = {}, val onNote: (String) -> Unit = {}, val onSavedPick: (PlaceItem) -> Unit = {}, val onNext: () -> Unit = {}, val onManage: () -> Unit = {})

@Composable
fun DeliveryAddressContent(state: DeliveryAddressUiState, actions: DeliveryAddressActions) {
    BubuPage(
        stringResource(R.string.gs_delivery_address), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gs_delivery_address_sub),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, trailingIcon = "chevron_right") }
    ) {
        BubuTextField(state.address, actions.onAddress, label = stringResource(R.string.gs_delivery_address), placeholder = stringResource(R.string.gp_destination_hint), leadingIcon = "destination", error = if (state.addressError) stringResource(R.string.gp_location_required) else null)
        SectionHeader(stringResource(R.string.gp_saved_places), actionText = stringResource(R.string.gp_manage), onAction = actions.onManage)
        if (state.loadingSaved) SkeletonCard(lines = 2) else if (state.saved.isEmpty()) Text(stringResource(R.string.gp_saved_empty), style = BubuType.bodySm)
        else state.saved.forEach { GlassListRow(it.title, subtitle = it.address, icon = it.icon, onClick = { actions.onSavedPick(it) }, showChevron = true) }
        BubuTextField(state.note, actions.onNote, label = stringResource(R.string.gs_courier_note), placeholder = stringResource(R.string.gs_courier_note_hint), singleLine = false, minHeight = 88.dp)
    }
}

// ============================================================================ P36 — delivery fare (server quote)
data class DeliveryFareUiState(
    val kind: DeliveryKind, val loading: Boolean = false, val error: Boolean = false, val itemsTotal: Double? = null, val deliveryFee: Double? = null,
    val distanceKm: Double? = null, val distanceUnknown: Boolean = false, val address: String = "", val offline: Boolean = false,
)
data class DeliveryFareActions(val onBack: () -> Unit = {}, val onNext: () -> Unit = {}, val onRetry: () -> Unit = {})

@Composable
fun DeliveryFareContent(state: DeliveryFareUiState, actions: DeliveryFareActions) {
    val food = state.kind == DeliveryKind.FOOD
    BubuPage(
        stringResource(R.string.gs_fare_screen_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gp_continue), actions.onNext, enabled = !food || (state.deliveryFee != null && !state.loading), trailingIcon = "chevron_right") }
    ) {
        OfflineStrip(state.offline)
        when {
            state.loading -> SkeletonCard(lines = 4)
            state.error -> ErrorState(stringResource(R.string.gs_quote_error), body = stringResource(R.string.gs_quote_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
            food -> {
                GlassCard(Modifier.fillMaxWidth()) {
                    if (state.itemsTotal != null) BubuInfoRow(stringResource(R.string.gs_items_subtotal), money(state.itemsTotal))
                    BubuInfoRow(stringResource(R.string.gs_delivery_fee), state.deliveryFee?.let { money(it) } ?: stringResource(R.string.gp_dash))
                    if (state.distanceKm != null) BubuInfoRow(stringResource(R.string.gp_distance), BubuFormat.distanceKm(state.distanceKm, bubuLang()))
                    BubuDivider(Modifier.padding(vertical = 6.dp))
                    BubuInfoRow(stringResource(R.string.gp_total), money((state.itemsTotal ?: 0.0) + (state.deliveryFee ?: 0.0)), emphasize = true)
                }
                if (state.distanceUnknown) BubuNoticeBanner(stringResource(R.string.gs_distance_unknown), BubuStatus.Warning, icon = "info")
                Text(stringResource(R.string.gs_fare_server_note), style = BubuType.caption)
            }
            else -> {
                GlassCard(Modifier.fillMaxWidth(), strong = true) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassIconTile("pricing", size = 52.dp)
                        Text(stringResource(R.string.gs_goods_fare_info), style = BubuType.body, modifier = Modifier.weight(1f))
                    }
                }
                Text(stringResource(R.string.gs_fare_server_note), style = BubuType.caption)
            }
        }
    }
}

// ============================================================================ P37 — confirmation (food checkout X07 + goods)
data class DeliveryConfirmUiState(
    val kind: DeliveryKind, val title: String, val lines: List<Pair<String, String>> = emptyList(), val pickup: String? = null, val dropoff: String = "",
    val totalDzd: Double? = null, val submitting: Boolean = false, val error: String? = null, val offlineQueued: Boolean = false, val offline: Boolean = false,
)
data class DeliveryConfirmActions(val onBack: () -> Unit = {}, val onConfirm: () -> Unit = {})

@Composable
fun DeliveryConfirmContent(state: DeliveryConfirmUiState, actions: DeliveryConfirmActions) {
    BubuPage(
        stringResource(R.string.gs_confirm_delivery_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gs_place_order), actions.onConfirm, loading = state.submitting, enabled = !state.offline, trailingIcon = "chevron_right") }
    ) {
        OfflineStrip(state.offline)
        GlassCard(Modifier.fillMaxWidth()) {
            Text(state.title, style = BubuType.section)
            Spacer(Modifier.height(6.dp))
            state.lines.forEach { BubuInfoRow(it.first, it.second) }
            BubuDivider(Modifier.padding(vertical = 6.dp))
            if (state.pickup != null) BubuRouteCard(state.pickup, state.dropoff) else BubuInfoRow(stringResource(R.string.gs_delivery_address), state.dropoff)
            BubuDivider(Modifier.padding(vertical = 6.dp))
            BubuInfoRow(stringResource(R.string.gp_total), state.totalDzd?.let { money(it) } ?: stringResource(R.string.gs_total_on_confirm), emphasize = true)
            BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gs_pay_cash_on_delivery))
        }
        BubuNoticeBanner(stringResource(R.string.gs_pin_notice_delivery), BubuStatus.Info, icon = "pin_code")
        if (state.error != null) BubuInlineError(stringResource(if (state.error == "offline_queued") R.string.gs_order_offline else R.string.gs_order_failed))
    }
}

// ============================================================================ P38 — tracking (PIN card, never QR)
data class DeliveryTrackingUiState(
    val kind: DeliveryKind, val loading: Boolean = false, val error: Boolean = false, val steps: List<TimelineStep> = emptyList(), val cancelled: Boolean = false,
    val pin: String? = null, val title: String = "", val dropoff: String = "", val totalDzd: Double = 0.0, val offline: Boolean = false,
    val delivered: Boolean = false,
)
data class DeliveryTrackingActions(val onBack: () -> Unit = {}, val onRefresh: () -> Unit = {}, val onSupport: () -> Unit = {}, val onDelivered: () -> Unit = {}, val onDetails: () -> Unit = {})

@Composable
fun DeliveryTrackingContent(state: DeliveryTrackingUiState, actions: DeliveryTrackingActions) {
    BubuPage(
        stringResource(R.string.gs_delivery_tracking), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), trailingIcon = "support", onTrailing = actions.onSupport,
        footer = { if (state.delivered) BubuButton(stringResource(R.string.gp_continue), actions.onDelivered) else if (!state.loading && !state.error) BubuButton(stringResource(R.string.gp_refresh), actions.onRefresh, style = BubuButtonStyle.Glass) }
    ) {
        OfflineStrip(state.offline)
        when {
            state.loading -> { SkeletonCard(lines = 3); SkeletonCard(lines = 4) }
            state.error -> ErrorState(stringResource(R.string.gp_tracking_error), body = stringResource(R.string.gp_tracking_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRefresh)
            state.cancelled -> EmptyState(stringResource(R.string.gs_delivery_cancelled), body = stringResource(R.string.gs_delivery_cancelled_body), illustration = "empty_box")
            else -> {
                BubuIllustration(if (state.kind == DeliveryKind.FOOD) "photo_courier_panel" else "photo_trolley_panel", Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(BubuRadius.Card)), ContentScale.Crop)
                GlassCard(Modifier.fillMaxWidth()) { BubuTimeline(state.steps) }
                GlassCard(Modifier.fillMaxWidth(), strong = true) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.gp_pin_your), style = BubuType.section)
                        if (state.pin != null) BubuPinDisplay(state.pin) else Text(stringResource(R.string.gp_pin_unavailable), style = BubuType.bodySm, textAlign = TextAlign.Center)
                        Text(stringResource(R.string.gs_pin_explain_delivery), style = BubuType.bodySm, textAlign = TextAlign.Center)
                    }
                }
                GlassCard(Modifier.fillMaxWidth()) {
                    BubuInfoRow(state.title, state.dropoff)
                    BubuInfoRow(stringResource(R.string.gp_total), money(state.totalDzd), emphasize = true)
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
