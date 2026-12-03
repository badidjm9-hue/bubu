package dz.kherja.app.ui.screens.passenger

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.ui.shared.parcelStageLabelRes
import dz.kherja.app.data.model.ParcelSize
import dz.kherja.app.data.model.ParcelStage
import dz.kherja.app.data.model.Place
import dz.kherja.app.ui.navigation.Routes
import dz.kherja.app.ui.shared.KherjaMap
import dz.kherja.app.ui.shared.OfflineBanner
import dz.kherja.app.ui.shared.SyncStateBadge
import dz.kherja.app.ui.shared.formatDzd
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.DarkNavy
import dz.kherja.app.ui.theme.BubuStrokeCheck
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.KherjaAvatar
import dz.kherja.app.ui.theme.softCardShadow
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaSectionHeader
import dz.kherja.app.ui.theme.KherjaStatusPill
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.viewmodel.ParcelViewModel
import kotlinx.coroutines.launch
import dz.kherja.app.ui.shared.BubuCard
import dz.kherja.app.ui.shared.BubuPrimaryButton
import dz.kherja.app.ui.shared.BubuSecondaryButton
import dz.kherja.app.ui.theme.PremiumCardCorner
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.premiumPageBackground
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import dz.kherja.app.ui.theme.premiumSoftShadow

/** Parcel booking (mirrors iOS ParcelBookingView). */
/** Prototype top bar (P-10 / P-11): white circular back + centred title. */
@Composable
private fun ParcelTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .softCardShadow()
                .background(Color.White, CircleShape)
                .clickable { onBack() },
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
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
        )
        Spacer(modifier = Modifier.size(40.dp))
    }
}

/**
 * Stitch P40 — Parcel Home (hub): hero "Send Your Parcels Safely &
 * Securely", Send Parcel → booking, PIN-Protected Handover info card,
 * and the real active parcels (GET /parcels) with tracking on tap.
 * The Stitch "from 60 DZD/km" figure is REMOVED: the parcel price
 * comes from the server estimate at booking (serverParcel.priceDzd),
 * never a per-kilometre rate. Confirmation stays PIN-only — no QR or
 * scan button anywhere.
 */
@Composable
fun ParcelHomeScreen(vm: ParcelViewModel, nav: NavController) {
    // Load the server parcel list on open (GET /parcels), not just the Room cache.
    LaunchedEffect(Unit) { vm.refreshParcels() }
    val scope = rememberCoroutineScope()
    val serverParcels by vm.serverParcels.collectAsState()
    val activeParcels = serverParcels.filter {
        it.currentStage != ParcelStage.DELIVERED
    }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            ParcelTopBar(
                title = stringResource(R.string.parcel_home_title),
                onBack = { nav.popBackStack() }
            )
            OfflineBanner()
            Image(
                painter = painterResource(R.drawable.bubu_parcel_boxes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .padding(bottom = 12.dp)
                    .premiumSoftShadow(corner = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Text(
                stringResource(R.string.parcel_home_hero_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.parcel_home_hero_sub),
                style = MaterialTheme.typography.bodyMedium,
                color = SecondaryGray,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            BubuPrimaryButton(
                text = stringResource(R.string.parcel_home_send),
                onClick = { nav.navigate(Routes.PARCEL_BOOK) }
            )
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(Burgundy.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = Burgundy,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text(
                            stringResource(R.string.parcel_home_pin_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.parcel_home_pin_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
            KherjaSectionHeader(stringResource(R.string.parcel_home_active_title))
            if (activeParcels.isEmpty()) {
                Text(
                    stringResource(R.string.parcel_home_none_active),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryGray
                )
            }
        }
        items(activeParcels.size) { index ->
            val serverParcel = activeParcels[index]
            BubuCard(
                modifier = Modifier.padding(vertical = 6.dp),
                onClick = {
                    scope.launch {
                        if (vm.openParcel(serverParcel.id)) nav.navigate(Routes.PARCEL_TRACKING)
                    }
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            serverParcel.recipientName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${formatDzd(serverParcel.priceDzd)} — ${stringResource(parcelStageLabelRes(serverParcel.currentStage))}",
                            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
                        )
                    }
                    KherjaStatusPill(
                        text = stringResource(parcelStageLabelRes(serverParcel.currentStage)),
                        color = RoyalBlue
                    )
                }
            }
        }
    }
}

/** Parcel booking (P-10, mirrors iOS ParcelBookingView). */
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
    // Prototype P-10 vehicle choice (Moto 45 min / Car 1 h 10). NOTE: the
    // choice is display-only for now — ParcelViewModel has no vehicle field
    // and book() charges the live server estimate; the invented "450 DA /
    // 700 DA" display prices were removed (no such fares exist). The price
    // card below always shows that estimate.
    var selectedVehicle by remember { mutableStateOf("moto") }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            ParcelTopBar(
                title = stringResource(R.string.parcel_book_title),
                onBack = { nav.popBackStack() }
            )
            OfflineBanner()
            // Premium art header (Phase 3 folded fix): the booking screen
            // rendered blank white in the Paparazzi shot — the parcel art
            // now anchors the top of the form, above the route box.
            Image(
                painter = painterResource(R.drawable.bubu_parcel_boxes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .padding(bottom = 12.dp)
                    .premiumSoftShadow(corner = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            // Route box (prototype P-10).
            BubuCard {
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
            }
            KherjaSectionHeader("Parcel details")
            BubuCard {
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
                    BubuCard(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = if (index < ParcelSize.entries.lastIndex) 8.dp else 0.dp)
                            .then(
                                if (selected) Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(PremiumCardCorner))
                                else Modifier
                            ),
                        onClick = { vm.setSize(option); vm.refreshEstimate() }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Inventory,
                                contentDescription = null,
                                tint = if (selected) RoyalBlue else SecondaryGray,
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
            // Vehicle choice (prototype P-10).
            Row {
                BubuCard(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                        .then(
                            if (selectedVehicle == "moto") Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(PremiumCardCorner))
                            else Modifier
                        ),
                    onClick = { selectedVehicle = "moto" }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.TwoWheeler,
                            contentDescription = null,
                            tint = Burgundy,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                "Moto",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "45 min",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray
                            )
                        }
                    }
                }
                BubuCard(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .then(
                            if (selectedVehicle == "car") Modifier.border(1.5.dp, RoyalBlue, RoundedCornerShape(PremiumCardCorner))
                            else Modifier
                        ),
                    onClick = { selectedVehicle = "car" }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.DirectionsCar,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(28.dp)
                        )
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                "Car",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "1 h 10",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryGray
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "ESTIMATED DELIVERY PRICE",
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryGray,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatDzd(price),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                }
                Text(
                    "Cash or digital on confirmation · Receipt in Activity",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryGray,
                    modifier = Modifier.padding(top = 5.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = "Confirm Delivery Request",
                onClick = { vm.book { nav.navigate(Routes.PARCEL_COURIER) } },
                enabled = recipientName.isNotBlank() && recipientPhone.isNotBlank()
            )
            if (serverParcels.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                KherjaSectionHeader(stringResource(R.string.activity_parcels))
                serverParcels.forEach { serverParcel ->
                    BubuCard(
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
                            style = MaterialTheme.typography.bodySmall, color = SecondaryGray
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
            // Stroke Checklist moment (UI Moments): the checkmark draws
            // itself (.3s ease) and the dot pops (.4s spring). No
            // strikethrough here — a struck stage would read as cancelled.
            BubuStrokeCheck(checked = true, circular = true)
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
                    .softCardShadow()
                    .background(RoyalBlue.copy(alpha = alpha), CircleShape)
            )
        }
        else -> {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .border(2.dp, CardBorderGray, CircleShape)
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

/** Formats an ISO instant as "09:02" for timeline rows (prototype P-11). */
private fun formatStageTime(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return try {
        java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            .withZone(java.time.ZoneId.systemDefault())
            .format(java.time.Instant.parse(raw))
    } catch (e: Exception) {
        ""
    }
}

/**
 * Parcel tracking (P-11): top bar, recipient + sync row, map, delivery
 * timeline card with per-stage times from the tracking events, delivery
 * PIN card (PIN-only — no QR/barcode scan anywhere), PIN confirmation
 * form, retry / cancel.
 *
 * Prototype gaps kept honest (see report): the title uses the last 4
 * characters of the real parcel id — the model has no short "KH-2911"
 * tracking number. Stage times come from real tracking events; stages
 * without an event show "—".
 */
@Composable
fun ParcelTrackingScreen(vm: ParcelViewModel, nav: NavController) {
    val parcel by vm.bookedParcel.collectAsState()
    val tracking by vm.tracking.collectAsState()
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var pinResult by remember { mutableStateOf<String?>(null) }

    // Timeline in the Dec 1 board's display order (see
    // ParcelStage.specDisplayOrder), NOT the wire order: stage 3 is
    // "Driver heading to pickup" and stage 5 is "Parcel in transit".
    val stages = ParcelStage.specDisplayOrder
    val currentIndex = parcel?.currentStage?.let { stages.indexOf(it) } ?: 0

    // Plain Column (not LazyColumn): the 7-stage list + PIN form overflow
    // small screens, so it scrolls instead of clipping the confirm button.
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp).verticalScroll(rememberScrollState())) {
        OfflineBanner()
        ParcelTopBar(
            title = "Parcel #${parcel?.id?.takeLast(4)?.uppercase() ?: "—"}",
            onBack = { nav.popBackStack() }
        )
        parcel?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${it.recipientName} · ${formatDzd(it.priceDzd)}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                SyncStateBadge(it.syncState)
            }
            Spacer(modifier = Modifier.height(12.dp))
            KherjaMap(pickup = it.pickup, dropoff = it.dropoff)
            Spacer(modifier = Modifier.height(12.dp))
        } ?: Text(stringResource(R.string.parcels_empty), color = SecondaryGray)

        Spacer(modifier = Modifier.height(12.dp))
        BubuCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Delivery timeline",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                parcel?.let {
                    KherjaStatusPill(
                        text = stringResource(parcelStageLabelRes(it.currentStage)),
                        color = RoyalBlue
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            stages.forEachIndexed { index, stage ->
                val done = index < currentIndex
                val current = index == currentIndex
                val event = tracking?.events?.firstOrNull { it.stage == stage }
                val timeText = when {
                    done -> formatStageTime(event?.createdAt).ifBlank { "✓" }
                    current -> event?.note?.let { "Now · $it" } ?: "Now"
                    else -> "—"
                }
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
                                        else CardBorderGray
                                    )
                            )
                        }
                    }
                    Text(
                        stringResource(stageLabelRes(stage)),
                        fontWeight = FontWeight.Normal,
                        color = if (index <= currentIndex) Color.Black else SecondaryGray,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp, top = 2.dp)
                    )
                    Text(
                        timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = SecondaryGray,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
        // Delivery PIN card (prototype P-11): big spaced PIN, OTP chip.
        parcel?.deliveryPin?.let { pinValue ->
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RoyalBlue.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "DELIVERY PIN — SHARE WITH RECIPIENT ONLY",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryGray
                        )
                        Text(
                            pinValue.toList().joinToString(" "),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 4.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    KherjaStatusPill(text = "OTP", color = RoyalBlue)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
        BubuCard {
            Text(
                stringResource(R.string.parcel_pin_enter_prompt),
                style = MaterialTheme.typography.bodySmall, color = SecondaryGray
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
            BubuPrimaryButton(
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
        BubuSecondaryButton(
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

/** One label/value row in the P-15 details card. */
@Composable
private fun ParcelDetailRow(label: String, value: String, valueColor: Color = Color.Unspecified) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.5f)
        )
    }
}

/**
 * P-15 Parcel Courier On The Way, prototype order: top bar ("Parcel
 * Delivery" + parcel chip), gradient hero (moto + parcel, "Your courier
 * is on the way to pick up your parcel"), courier card (Ahmed B. ·
 * Courier, ETA 6 min, 28% progress, Courier assigned ✓ / Pickup next /
 * Delivery · PIN), details card (pickup, deliver to, parcel, price,
 * delivery PIN), "Track Live →" (burgundy), handover note.
 *
 * Prototype gaps kept honest (see report): the courier name ("Ahmed
 * B."), "ETA 6 min" and the 28% progress are prototype copy — the Parcel
 * model carries no courier name or ETA. The PIN shown is the real
 * delivery PIN from the booked parcel. "Call courier" is NOT rendered:
 * no courier phone exists in the model (see report).
 */
@Composable
fun ParcelCourierOnTheWayScreen(vm: ParcelViewModel, nav: NavController) {
    val parcel by vm.bookedParcel.collectAsState()
    Column(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp).verticalScroll(rememberScrollState())) {
        OfflineBanner()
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
                    tint = DarkNavy,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                "Parcel Delivery",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            KherjaStatusPill(
                text = "#${parcel?.id?.takeLast(4)?.uppercase() ?: "—"}",
                color = Burgundy
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        val currentParcel = parcel
        if (currentParcel == null) {
            Text(stringResource(R.string.parcels_empty), color = SecondaryGray)
            Spacer(modifier = Modifier.height(16.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.parcel_book_title),
                onClick = { nav.navigate(Routes.PARCEL) }
            )
        } else {
            // Hero: gradient, moto + parcel, prototype caption.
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
                    .padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.bubu_moto_courier),
                            contentDescription = null,
                            modifier = Modifier.size(110.dp),
                            contentScale = ContentScale.Fit
                        )
                        Image(
                            painter = painterResource(R.drawable.bubu_parcel_boxes),
                            contentDescription = null,
                            modifier = Modifier
                                .size(84.dp)
                                .padding(start = 8.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Text(
                        "Your courier is on the way to pick up your parcel",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = Burgundy,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KherjaAvatar("Ahmed B.")
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Ahmed B. · Courier",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            KherjaStatusPill(text = "ETA 6 min", color = RoyalBlue)
                        }
                        Text(
                            "Moto courier · Heading to the ${currentParcel.pickup.displayName} pickup",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                }
                Spacer(modifier = Modifier.height(11.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .background(RoyalBlue.copy(alpha = 0.15f), RoundedCornerShape(99.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.28f)
                            .height(7.dp)
                            .background(Burgundy, RoundedCornerShape(99.dp))
                    )
                }
                Spacer(modifier = Modifier.height(7.dp))
                Row {
                    Text(
                        "Courier assigned ✓",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Burgundy,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Pickup next",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        "Delivery · PIN",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuCard {
                ParcelDetailRow("Pickup", currentParcel.pickup.displayName)
                HorizontalDivider(color = CardBorderGray)
                ParcelDetailRow(
                    "Deliver to",
                    "${currentParcel.recipientName} · ${currentParcel.dropoff.displayName}"
                )
                HorizontalDivider(color = CardBorderGray)
                val sizeLabel = when (currentParcel.size) {
                    ParcelSize.SMALL -> stringResource(R.string.parcel_size_small)
                    ParcelSize.MEDIUM -> stringResource(R.string.parcel_size_medium)
                    ParcelSize.LARGE -> stringResource(R.string.parcel_size_large)
                }
                val parcelDesc = listOfNotNull(
                    currentParcel.description?.takeIf { it.isNotBlank() },
                    sizeLabel,
                    "${currentParcel.weightKg} kg"
                ).joinToString(" · ")
                ParcelDetailRow("Parcel", parcelDesc)
                HorizontalDivider(color = CardBorderGray)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Price",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        formatDzd(currentParcel.priceDzd),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                }
                HorizontalDivider(color = CardBorderGray)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Delivery PIN",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    KherjaStatusPill(
                        text = currentParcel.deliveryPin?.toList()?.joinToString(" ") ?: "—",
                        color = RoyalBlue
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            BubuPrimaryButton(
                text = "Track Live →",
                onClick = { nav.navigate(Routes.PARCEL_TRACKING) }
            )
            Text(
                "Hand the parcel to the courier when he arrives · Keep the PIN for the recipient",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryGray,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
    }
}
