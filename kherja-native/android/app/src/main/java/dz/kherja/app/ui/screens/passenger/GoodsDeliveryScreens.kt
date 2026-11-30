package dz.kherja.app.ui.screens.passenger

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.ui.shared.localizedGoodsStatus
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.data.model.GoodsCategory
import dz.kherja.app.data.model.PaymentMethod
import dz.kherja.app.data.model.Place
import dz.kherja.app.ui.shared.KherjaButton
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.viewmodel.GoodsViewModel

/**
 * Goods delivery flow (POST /goods-deliveries): category picker — food,
 * parcel, clothes, documents — pickup / dropoff, fare, then PIN
 * confirmation. Food is a goods-delivery category; there is no
 * restaurant/menu feature. Delivery confirmation is PIN-only.
 */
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

    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.goods_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(12.dp))
            Text(stringResource(R.string.goods_category), style = MaterialTheme.typography.titleMedium)
            Row {
                GoodsCategory.entries.forEach { cat ->
                    val label = when (cat) {
                        GoodsCategory.FOOD -> stringResource(R.string.goods_category_food)
                        GoodsCategory.PARCEL -> stringResource(R.string.goods_category_parcel)
                        GoodsCategory.CLOTHES -> stringResource(R.string.goods_category_clothes)
                        GoodsCategory.DOCUMENTS -> stringResource(R.string.goods_category_documents)
                    }
                    FilterChip(
                        selected = category == cat,
                        onClick = { vm.setCategory(cat) },
                        label = { Text(label) },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            }
            if (category == GoodsCategory.FOOD) {
                Text(
                    stringResource(R.string.goods_food_note),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
            OutlinedTextField(
                value = pickupText,
                onValueChange = {
                    pickupText = it
                    vm.setPickup(Place(addressText = it, latitude = pickup.latitude, longitude = pickup.longitude))
                },
                label = { Text(stringResource(R.string.goods_pickup)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = dropoffText,
                onValueChange = {
                    dropoffText = it
                    vm.setDropoff(Place(addressText = it, latitude = dropoff.latitude, longitude = dropoff.longitude))
                },
                label = { Text(stringResource(R.string.goods_dropoff)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = description,
                onValueChange = { vm.setDescription(it) },
                label = { Text(stringResource(R.string.goods_description)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = weightKg.toString(),
                onValueChange = { it.toFloatOrNull()?.let { v -> vm.setWeightKg(v) } },
                label = { Text(stringResource(R.string.goods_weight)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            OutlinedTextField(
                value = fare.toInt().toString(),
                onValueChange = { it.toDoubleOrNull()?.let { v -> vm.setFare(v) } },
                label = { Text(stringResource(R.string.goods_fare)) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            Text(stringResource(R.string.payment_method), style = MaterialTheme.typography.titleMedium)
            Row {
                FilterChip(
                    selected = paymentMethod == PaymentMethod.CASH,
                    onClick = { paymentMethod = PaymentMethod.CASH },
                    label = { Text(stringResource(R.string.payment_cash)) },
                    modifier = Modifier.padding(end = 8.dp)
                )
                FilterChip(
                    selected = paymentMethod == PaymentMethod.DIGITAL,
                    onClick = { paymentMethod = PaymentMethod.DIGITAL },
                    label = { Text(stringResource(R.string.payment_card)) }
                )
            }
            if (paymentMethod == PaymentMethod.DIGITAL) {
                Text(
                    stringResource(R.string.payment_digital_placeholder),
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            KherjaButton(
                text = stringResource(R.string.goods_book),
                onClick = { vm.book(paymentMethod) }
            )
            lastError?.let {
                Text(
                    if (it == "offline_queued") stringResource(R.string.offline_request_saved)
                    else it,
                    color = Color(0xFF85003F),
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            created?.let { delivery ->
                Spacer(modifier = Modifier.height(16.dp))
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
                        style = MaterialTheme.typography.bodySmall, color = Color.Gray
                    )
                }
            }
        }
        item {
            Spacer(modifier = Modifier.height(16.dp))
            Text(stringResource(R.string.goods_list_title), style = MaterialTheme.typography.titleMedium)
        }
        items(deliveries) { delivery ->
            Column(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .clickable { vm.selectDelivery(delivery) }
            ) {
                Text(
                    "${delivery.category.name.lowercase()} — ${delivery.pickupAddress} → ${delivery.dropoffAddress}",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    "${formatDzd(delivery.priceDzd)} · ${localizedGoodsStatus(delivery.status)}",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
            }
        }
        // Detail + tracking + PIN confirmation for the selected delivery.
        selected?.let { detail ->
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text(stringResource(R.string.goods_created), style = MaterialTheme.typography.titleSmall)
                Text(
                    "${detail.category.name.lowercase()} · ${formatDzd(detail.priceDzd)} · ${localizedGoodsStatus(detail.status)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "${detail.pickupAddress} → ${detail.dropoffAddress}",
                    style = MaterialTheme.typography.bodySmall, color = Color.Gray
                )
                detail.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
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
                KherjaButton(
                    text = stringResource(R.string.common_confirm),
                    onClick = { vm.confirmDelivery(confirmPin) },
                    enabled = confirmPin.length == 4
                )
                when (confirmResult) {
                    "confirmed" -> Text(stringResource(R.string.parcel_pin_confirmed))
                    "queued" -> Text(stringResource(R.string.parcel_pin_queued))
                    "failed" -> Text(
                        stringResource(R.string.parcel_pin_failed),
                        color = Color(0xFF85003F)
                    )
                    else -> Unit
                }
            }
        }
    }
}
