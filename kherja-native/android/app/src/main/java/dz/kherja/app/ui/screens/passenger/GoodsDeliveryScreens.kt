package dz.kherja.app.ui.screens.passenger

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.ui.shared.localizedGoodsStatus
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.KherjaChip
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.viewmodel.GoodsViewModel
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.theme.PremiumCardCorner
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * Goods delivery flow (POST /goods-deliveries): category picker — food,
 * parcel, clothes, documents — pickup / dropoff, fare, then PIN
 * confirmation. Food is a goods-delivery category; there is no
 * restaurant/menu feature. Delivery confirmation is PIN-only.
 */

/**
 * Stitch P32 — Delivery Home (hub): hero "Order Food & Goods" with
 * Order Now → restaurants, Food Delivery card (flat 150 DZD fee — the
 * Stitch "From 90 DZD/km" is sample data, the real food fee is a flat
 * 150 DZD from the server) and Goods Delivery card (door-to-door),
 * plus "Deliver to {address}" → saved places. No Business tile.
 */
@Composable
fun DeliveryHomeScreen(vm: GoodsViewModel, nav: NavController, outerNav: NavController) {
    val pickup by vm.pickup.collectAsState()
    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color.White, CircleShape)
                        .clickable { nav.popBackStack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    stringResource(R.string.delivery_hub_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Spacer(modifier = Modifier.size(40.dp))
            }
            OfflineBanner()
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                Text(
                    stringResource(R.string.delivery_hub_hero_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.delivery_hub_hero_sub),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                BubuPrimaryButton(
                    text = stringResource(R.string.delivery_hub_order_now),
                    onClick = { nav.navigate(Routes.FOOD_RESTAURANTS) }
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(onClick = { nav.navigate(Routes.FOOD_RESTAURANTS) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(SoftBlue, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Restaurant,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    ) {
                        Text(
                            stringResource(R.string.delivery_hub_food),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.delivery_hub_food_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                        Text(
                            stringResource(R.string.delivery_hub_food_fee),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RoyalBlue,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SecondaryGray
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(onClick = { nav.navigate(Routes.GOODS_DELIVERY) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(LightGray, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalShipping,
                            contentDescription = null,
                            tint = Burgundy,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    ) {
                        Text(
                            stringResource(R.string.delivery_hub_goods),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.delivery_hub_goods_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SecondaryGray
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard(onClick = { outerNav.navigate(Routes.SAVED_PLACES) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    ) {
                        Text(
                            "${stringResource(R.string.delivery_hub_deliver_to)} ${pickup.displayName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.delivery_hub_change_address),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SecondaryGray
                    )
                }
            }
        }
    }
}

/** Goods delivery booking screen (form + PIN confirmation). */
@Composable
fun GoodsDeliveryScreen(vm: GoodsViewModel, nav: NavController) {
    // Load the server list on open (GET /goods-deliveries).
    LaunchedEffect(Unit) { vm.refresh() }
    val category by vm.category.collectAsState()
    val pickup by vm.pickup.collectAsState()
    val dropoff by vm.dropoff.collectAsState()
    val description by vm.description.collectAsState()
    val weightKg by vm.weightKg.collectAsState()
    val fare by vm.fare.collectAsState()
    val created by vm.created.collectAsState()
    val lastPin by vm.lastPin.collectAsState()
    val lastError by vm.lastError.collectAsState()
    val deliveries by vm.deliveries.collectAsState()
    val selected by vm.selected.collectAsState()
    val confirmResult by vm.confirmResult.collectAsState()
    var confirmPin by remember { mutableStateOf("") }
    var pickupText by remember { mutableStateOf(pickup.displayName) }
    var dropoffText by remember { mutableStateOf(dropoff.displayName) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            // Prototype top bar (back + centred title), like P-10.
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color.White, CircleShape)
                        .clickable { nav.popBackStack() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    stringResource(R.string.goods_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Spacer(modifier = Modifier.size(40.dp))
            }
            OfflineBanner()
            Spacer(modifier = Modifier.height(12.dp))
            KherjaSectionHeader(stringResource(R.string.goods_category))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodsCategoryCard(
                        label = stringResource(R.string.goods_category_food),
                        icon = Icons.Filled.Restaurant,
                        selected = category == GoodsCategory.FOOD,
                        onClick = { vm.setCategory(GoodsCategory.FOOD) },
                        modifier = Modifier.weight(1f)
                    )
                    GoodsCategoryCard(
                        label = stringResource(R.string.goods_category_parcel),
                        icon = Icons.Filled.Inventory,
                        selected = category == GoodsCategory.PARCEL,
                        onClick = { vm.setCategory(GoodsCategory.PARCEL) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GoodsCategoryCard(
                        label = stringResource(R.string.goods_category_clothes),
                        icon = Icons.Filled.Checkroom,
                        selected = category == GoodsCategory.CLOTHES,
                        onClick = { vm.setCategory(GoodsCategory.CLOTHES) },
                        modifier = Modifier.weight(1f)
                    )
                    GoodsCategoryCard(
                        label = stringResource(R.string.goods_category_documents),
                        icon = Icons.Filled.Description,
                        selected = category == GoodsCategory.DOCUMENTS,
                        onClick = { vm.setCategory(GoodsCategory.DOCUMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (category == GoodsCategory.FOOD) {
                Text(
                    stringResource(R.string.goods_food_note),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                OutlinedTextField(
                    value = pickupText,
                    onValueChange = {
                        pickupText = it
                        vm.setPickup(Place(addressText = it, latitude = pickup.latitude, longitude = pickup.longitude))
                    },
                    label = { Text(stringResource(R.string.goods_pickup)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = dropoffText,
                    onValueChange = {
                        dropoffText = it
                        vm.setDropoff(Place(addressText = it, latitude = dropoff.latitude, longitude = dropoff.longitude))
                    },
                    label = { Text(stringResource(R.string.goods_dropoff)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = { vm.setDescription(it) },
                    label = { Text(stringResource(R.string.goods_description)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = weightKg.toString(),
                    onValueChange = { it.toFloatOrNull()?.let { v -> vm.setWeightKg(v) } },
                    label = { Text(stringResource(R.string.goods_weight)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                OutlinedTextField(
                    value = fare.toInt().toString(),
                    onValueChange = { it.toDoubleOrNull()?.let { v -> vm.setFare(v) } },
                    label = { Text(stringResource(R.string.goods_fare)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(stringResource(R.string.payment_method), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row {
                    KherjaChip(
                        selected = paymentMethod == PaymentMethod.CASH,
                        onClick = { paymentMethod = PaymentMethod.CASH },
                        label = stringResource(R.string.payment_cash),
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    KherjaChip(
                        selected = paymentMethod == PaymentMethod.DIGITAL,
                        onClick = { paymentMethod = PaymentMethod.DIGITAL },
                        label = stringResource(R.string.payment_card)
                    )
                }
                if (paymentMethod == PaymentMethod.DIGITAL) {
                    Text(
                        stringResource(R.string.payment_digital_placeholder),
                        style = MaterialTheme.typography.bodySmall, color = SecondaryGray,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.goods_book),
                onClick = { vm.book(paymentMethod) }
            )
            lastError?.let {
                Text(
                    if (it == "offline_queued") stringResource(R.string.offline_request_saved)
                    else it,
                    color = Burgundy,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            created?.let { delivery ->
                Spacer(modifier = Modifier.height(16.dp))
                BubuCard(
                    modifier = Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(PremiumCardCorner))
                ) {
                    Text(stringResource(R.string.goods_created), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${delivery.category.name.lowercase()} · ${formatDzd(delivery.priceDzd)} · ${localizedGoodsStatus(delivery.status)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    lastPin?.let { pin ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.goods_pin_title), style = MaterialTheme.typography.titleMedium)
                        Text(pin, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(
                            stringResource(R.string.goods_pin_note),
                            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                        )
                    }
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(16.dp))
            KherjaSectionHeader(stringResource(R.string.goods_list_title))
        }
        items(deliveries) { delivery ->
            BubuCard(
                modifier = Modifier.padding(vertical = 6.dp),
                onClick = { vm.selectDelivery(delivery) }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${delivery.category.name.lowercase()} — ${delivery.pickupAddress} → ${delivery.dropoffAddress}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "${formatDzd(delivery.priceDzd)} · ${localizedGoodsStatus(delivery.status)}",
                            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                        )
                    }
                    KherjaStatusPill(
                        text = localizedGoodsStatus(delivery.status),
                        color = goodsStatusColor(delivery.status)
                    )
                }
            }
        }
        // Detail + tracking + PIN confirmation for the selected delivery.
        selected?.let { detail ->
            item {
                Spacer(modifier = Modifier.height(16.dp))
                BubuCard {
                    Text(stringResource(R.string.goods_created), style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${detail.category.name.lowercase()} · ${formatDzd(detail.priceDzd)} · ${localizedGoodsStatus(detail.status)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${detail.pickupAddress} → ${detail.dropoffAddress}",
                        style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                    )
                    detail.description?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text(stringResource(R.string.parcel_pin_confirm)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BubuPrimaryButton(
                        text = stringResource(R.string.common_confirm),
                        onClick = { vm.confirmDelivery(confirmPin) },
                        enabled = confirmPin.length == 4
                    )
                    when (confirmResult) {
                        "confirmed" -> Text(stringResource(R.string.parcel_pin_confirmed))
                        "queued" -> Text(stringResource(R.string.parcel_pin_queued))
                        "failed" -> Text(
                            stringResource(R.string.parcel_pin_failed),
                            color = Burgundy
                        )
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun GoodsCategoryCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    BubuCard(
        modifier = modifier.then(
            if (selected) Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(PremiumCardCorner))
            else Modifier
        ),
        onClick = onClick
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) RoyalBlue else SecondaryGray,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                label,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) RoyalBlue else Color.Unspecified,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun goodsStatusColor(status: String): Color = when (status) {
    "delivered" -> PremiumSuccessGreen
    "cancelled", "failed" -> Burgundy
    else -> RoyalBlue
}
