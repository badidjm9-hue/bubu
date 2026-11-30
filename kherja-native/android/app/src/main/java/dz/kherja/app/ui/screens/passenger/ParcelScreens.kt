package dz.kherja.app.ui.screens.passenger

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.ui.shared.parcelStageLabelRes
import dz.kherja.app.ui.shared.formatIsoDate
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.Place
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.KherjaCard
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaPrimaryButton
import dz.kherja.app.ui.theme.KherjaSecondaryButton
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.screenBackground
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import kotlinx.coroutines.launch

/** Parcel booking (mirrors iOS ParcelBookingView). */
@Composable
fun ParcelBookingScreen(vm: ParcelViewModel, nav: NavController) {
    // Load the server parcel list on open (GET /parcels), not just the Room cache.
    LaunchedEffect(Unit) { vm.refreshParcels() }
    val scope = rememberCoroutineScope()
    val serverParcels by vm.serverParcels.collectAsState()
    val recipientName by vm.recipientName.collectAsState()
    val recipientPhone by vm.recipientPhone.collectAsState()
    val description by vm.description.collectAsState()
    val weight by vm.weightKg.collectAsState()
    val size by vm.size.collectAsState()
    val price by vm.estimatedPriceDzd.collectAsState()
    val pickup by vm.pickup.collectAsState()
    val destination by vm.destination.collectAsState()
    var pickupText by remember { mutableStateOf(pickup.displayName) }
    var destText by remember { mutableStateOf(destination.displayName) }

    LazyColumn(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            Text(stringResource(R.string.parcel_book_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(12.dp))
            KherjaCard {
                OutlinedTextField(
                    value = pickupText,
                    onValueChange = {
                        pickupText = it
                        vm.setPickup(Place(addressText = it))
                    },
                    label = { Text(stringResource(R.string.ride_pickup)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = destText,
                    onValueChange = {
                        destText = it
                        vm.setDestination(Place(addressText = it))
                    },
                    label = { Text(stringResource(R.string.ride_destination)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = recipientName,
                    onValueChange = vm::setRecipientName,
                    label = { Text(stringResource(R.string.parcel_recipient_name)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = recipientPhone,
                    onValueChange = vm::setRecipientPhone,
                    label = { Text(stringResource(R.string.parcel_recipient_phone)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = description,
                    onValueChange = vm::setDescription,
                    label = { Text(stringResource(R.string.parcel_description)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = weight.toString(),
                    onValueChange = { vm.setWeightKg(it.toFloatOrNull() ?: 0.5f); vm.refreshEstimate() },
                    label = { Text(stringResource(R.string.parcel_weight)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            KherjaSectionHeader(stringResource(R.string.parcel_size))
            Row {
                ParcelSize.entries.forEachIndexed { index, option ->
                    val labelRes = when (option) {
                        ParcelSize.SMALL -> R.string.parcel_size_small
                        ParcelSize.MEDIUM -> R.string.parcel_size_medium
                        ParcelSize.LARGE -> R.string.parcel_size_large
                    }
                    val iconSize = when (option) {
                        ParcelSize.SMALL -> 16.dp
                        ParcelSize.MEDIUM -> 20.dp
                        ParcelSize.LARGE -> 24.dp
                    }
                    val selected = size == option
                    KherjaCard(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = if (index < ParcelSize.entries.lastIndex) 8.dp else 0.dp)
                            .then(
                                if (selected) Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(12.dp))
                                else Modifier
                            ),
                        onClick = { vm.setSize(option); vm.refreshEstimate() }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Inventory,
                                contentDescription = null,
                                tint = if (selected) RoyalBlue else Color.Gray,
                                modifier = Modifier.size(iconSize)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                stringResource(labelRes),
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) RoyalBlue else Color.Unspecified,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            KherjaCard {
                Text(
                    stringResource(R.string.parcel_price, price.toInt()),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            KherjaPrimaryButton(
                text = stringResource(R.string.parcel_book),
                onClick = { vm.book { nav.navigate(Routes.PARCEL_TRACKING) } },
                enabled = recipientName.isNotBlank() && recipientPhone.isNotBlank()
            )
            if (serverParcels.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                KherjaSectionHeader(stringResource(R.string.activity_parcels))
                serverParcels.forEach { serverParcel ->
                    KherjaCard(
                        modifier = Modifier.padding(vertical = 6.dp),
                        // Opens the parcel's tracking screen. openParcel
                        // loads it from the server; false (offline /
                        // unknown id) stays on the list.
                        onClick = {
                            scope.launch {
                                if (vm.openParcel(serverParcel.id)) nav.navigate(Routes.PARCEL_TRACKING)
                            }
                        }
                    ) {
                        Text(
                            serverParcel.recipientName,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            "${formatDzd(serverParcel.priceDzd)} — ${stringResource(parcelStageLabelRes(serverParcel.currentStage))}",
                            style = MaterialTheme.typography.bodySmall, color = Color.Gray
                        )
                    }
                }
            }
        }
    }
}

/** Timeline dot: filled check for done, pulsing royal dot for current, hollow grey for upcoming. */
@Composable
private fun StageDot(done: Boolean, current: Boolean) {
    when {
        done -> {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(RoyalBlue, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        current -> {
            val infinite = rememberInfiniteTransition(label = "parcel-current-stage")
            val alpha by infinite.animateFloat(
                initialValue = 1f,
                targetValue = 0.35f,
                animationSpec = infiniteRepeatable(
                    animation = tween(900),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "parcel-current-stage-alpha"
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(RoyalBlue.copy(alpha = alpha), CircleShape)
            )
        }
        else -> {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .border(2.dp, Color(0xFFD1D5DB), CircleShape)
            )
        }
    }
}

private fun stageLabelRes(stage: ParcelStage): Int = when (stage) {
    ParcelStage.CREATED -> R.string.parcel_stage_created
    ParcelStage.DRIVER_ASSIGNED -> R.string.parcel_stage_driver_assigned
    ParcelStage.PICKED_UP -> R.string.parcel_stage_picked_up
    ParcelStage.IN_TRANSIT -> R.string.parcel_stage_in_transit
    ParcelStage.AT_HUB -> R.string.parcel_stage_at_hub
    ParcelStage.OUT_FOR_DELIVERY -> R.string.parcel_stage_out_for_delivery
    ParcelStage.DELIVERED -> R.string.parcel_stage_delivered
}

/** Parcel tracking: 7 stages + delivery PIN (mirrors iOS ParcelTrackingView). */
@Composable
fun ParcelTrackingScreen(vm: ParcelViewModel, nav: NavController) {
    val parcel by vm.bookedParcel.collectAsState()
    val tracking by vm.tracking.collectAsState()
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var pinResult by remember { mutableStateOf<String?>(null) }

    val stages = ParcelStage.entries
    val currentIndex = parcel?.currentStage?.order ?: 0

    // Plain Column (not LazyColumn): the 7-stage list + PIN form overflow
    // small screens, so it scrolls instead of clipping the confirm button.
    Column(modifier = Modifier.fillMaxSize().screenBackground().padding(16.dp).verticalScroll(rememberScrollState())) {
        OfflineBanner()
        Text(stringResource(R.string.parcel_tracking_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(modifier = Modifier.height(12.dp))
        parcel?.let {
            KherjaCard {
                Text("${it.recipientName} · ${formatDzd(it.priceDzd)}", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                SyncStateBadge(it.syncState)
                it.deliveryPin?.let { pinValue ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Burgundy.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            stringResource(R.string.parcel_pin_prompt, pinValue),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Burgundy
                        )
                    }
                }
            }
        } ?: Text(stringResource(R.string.parcels_empty), color = Color.Gray)

        Spacer(modifier = Modifier.height(12.dp))
        KherjaCard {
            stages.forEachIndexed { index, stage ->
                val done = index < currentIndex
                val current = index == currentIndex
                Row {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.width(24.dp)
                    ) {
                        StageDot(done = done, current = current)
                        if (index < stages.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(20.dp)
                                    .background(
                                        if (index < currentIndex) RoyalBlue
                                        else Color(0xFFE5E7EB)
                                    )
                            )
                        }
                    }
                    Text(
                        stringResource(stageLabelRes(stage)),
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (index <= currentIndex) Color.Black else Color.Gray,
                        modifier = Modifier.padding(start = 12.dp, top = 2.dp)
                    )
                }
            }
        }
        tracking?.events?.forEach { event ->
            Text(
                "• ${stringResource(parcelStageLabelRes(event.stage))} — ${event.note ?: ""} (${formatIsoDate(event.createdAt)})",
                style = MaterialTheme.typography.bodySmall, color = Color.Gray,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        KherjaCard {
            Text(
                stringResource(R.string.parcel_pin_enter_prompt),
                style = MaterialTheme.typography.bodySmall, color = Color.Gray
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it.filter { c -> c.isDigit() }.take(4) },
                label = { Text(stringResource(R.string.parcel_pin_confirm)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            KherjaPrimaryButton(
                text = stringResource(R.string.common_confirm),
                onClick = {
                    scope.launch {
                        val ok = vm.confirmDelivery(pin)
                        // Online rejection (wrong PIN) is "failed", not "queued":
                        // only an offline attempt is queued for later sync.
                        pinResult = if (ok) "confirmed" else if (vm.pinConfirmQueued) "queued" else "failed"
                    }
                },
                enabled = pin.length == 4 && parcel != null
            )
            when (pinResult) {
                "confirmed" -> Text(stringResource(R.string.parcel_pin_confirmed))
                "queued" -> Text(stringResource(R.string.parcel_pin_queued))
                "failed" -> Text(
                    stringResource(R.string.parcel_pin_failed),
                    color = Burgundy
                )
                else -> Unit
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        KherjaSecondaryButton(
            text = stringResource(R.string.common_retry),
            onClick = { vm.refreshTracking() }
        )
        // Capture the delegated `parcel` into a local val so the null check
        // smart-casts (delegated properties cannot be smart-cast).
        val currentParcel = parcel
        if (currentParcel != null && !currentParcel.isDelivered) {
            Spacer(modifier = Modifier.height(8.dp))
            KherjaDestructiveTextButton(
                text = stringResource(R.string.ride_cancel),
                onClick = {
                    scope.launch {
                        if (vm.cancelParcel(currentParcel)) nav.popBackStack()
                    }
                }
            )
        }
    }
}
