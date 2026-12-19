package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.ui.glass.whiteGlass
import dz.kherja.app.ui.glass.BubuOrbSize
import dz.kherja.app.ui.glass.StageHandle
import dz.kherja.app.ui.glass.boardStagger
import dz.kherja.app.ui.glass.glassSheet
import dz.kherja.app.ui.glass.sheetSpringUp
import dz.kherja.app.ui.glass.stageField
import dz.kherja.app.ui.glass.selectionPop
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import dz.kherja.app.ui.glass.vehicleWell
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import dz.kherja.app.ui.glass.Bubu3D
import dz.kherja.app.ui.glass.Bubu3DImage
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.GlassIconButton
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import dz.kherja.app.ui.glass.BubuOrb
import androidx.compose.ui.text.style.TextOverflow
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuAiEntryCard
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuGreetingHeader
import dz.kherja.app.ui.glass.BubuServiceCard
import dz.kherja.app.ui.glass.BubuServiceShortcut
import dz.kherja.app.ui.glass.SectionHeader
import dz.kherja.app.ui.glass.motion.BubuEnterItem

/**
 * P13 — Passenger Home. The whole screen is built around ONE question: "Where to?" — a big tappable card, then one-tap
 * places (Home, Work, last destinations), then the services. An open ride request shows as a banner so it is never lost.
 * STATELESS: the wiring layer supplies name/unread/quick places/open ride and navigation lambdas.
 */
data class QuickPlaceUi(val id: String, val title: String, val icon: String)
data class ActiveRideUi(val destination: String, val searching: Boolean)

data class PassengerHomeState(
    val greeting: String,
    val userName: String,
    val unreadNotifications: Int = 0,
    /** Real per-km delivery rate from the server (GET /restaurants → delivery_per_km_dzd); null hides the price. */
    val deliveryPerKmDzd: Int? = null,
    val quickPlaces: List<QuickPlaceUi> = emptyList(),
    val activeRide: ActiveRideUi? = null,
    /** Assistant entry: removed when the capability is off. */
    val showAssistant: Boolean = true,
    /** The offline way to order (SMS or Bluetooth mesh); null removes the card. Shown on the home screen itself, never only in Settings. */
    val offline: OfflineEntry? = null,
    /** Voiture / Moto choice; the nearby-drivers pill follows it. */
    val selectedVehicle: dz.kherja.app.data.model.VehicleType = dz.kherja.app.data.model.VehicleType.CAR,
    /** REAL server count of drivers near the passenger for [selectedVehicle]; null/0 = no pill (never an invented number). */
    val nearbyDrivers: Int? = null,
)

enum class OfflineEntry { SMS, MESH }

data class PassengerHomeActions(
    val onBell: () -> Unit = {},
    val onAvatar: () -> Unit = {},
    val onWhereTo: () -> Unit = {},
    val onQuickPlace: (String) -> Unit = {},
    val onOpenRide: () -> Unit = {},
    val onAi: () -> Unit = {},
    val onRides: () -> Unit = {},
    val onDelivery: () -> Unit = {},
    val onParcels: () -> Unit = {},
    val onSeeAllServices: () -> Unit = {},
    val onOffline: () -> Unit = {},
    val onVehicle: (dz.kherja.app.data.model.VehicleType) -> Unit = {},
    /** The "+" place chip: opens the saved places. */
    val onAddPlace: () -> Unit = {},
)

/** A saved/recent place the home screen offers as a one-tap destination. */
data class QuickPlace(val id: String, val title: String, val icon: String, val place: dz.kherja.app.data.model.Place)

object QuickPlaces {
    const val MAX = 3
    /** Home, Work, then recent destinations — at most [MAX], never the same place twice. Pure (unit-tested). */
    fun build(saved: List<dz.kherja.app.data.model.SavedAddress>, recents: List<dz.kherja.app.data.model.Place>): List<QuickPlace> {
        val out = mutableListOf<QuickPlace>()
        fun add(q: QuickPlace) { if (out.size < MAX && out.none { RecentPlaces.sameAs(it.place, q.place) }) out += q }
        saved.filter { it.label == "home" || it.label == "work" }.forEach {
            add(QuickPlace("s_" + (it.id ?: it.addressText), it.name?.takeIf { n -> n.isNotBlank() } ?: it.label.replaceFirstChar { c -> c.uppercase() }, if (it.label == "home") "home" else "work",
                dz.kherja.app.data.model.Place(it.addressText, it.latitude, it.longitude, it.name?.takeIf { n -> n.isNotBlank() } ?: it.label)))
        }
        recents.forEachIndexed { i, p -> add(QuickPlace("r_$i", p.displayName, "history", p)) }
        return out
    }
}

/**
 * Home (stage): ONE full real map behind everything, a top row of glass orbs (profile initial, the REAL nearby-drivers pill,
 * bell), a floating deep "BUBU AI" pill, and ONE white bottom sheet: "Où allez-vous ?", the glowing search field, the
 * Voiture / Moto tiles (selected = lime with a tick) and the saved-place chips. The floating nav sits over the sheet's bottom;
 * [navClearance] keeps the sheet content above it. An open ride request REPLACES the order form inside the sheet.
 */
@Composable
fun PassengerHomeContent(
    state: PassengerHomeState, actions: PassengerHomeActions,
    /** The full-screen map; gets the padding that keeps its OSM credit above the sheet. */
    map: @Composable (Modifier, PaddingValues) -> Unit = { m, _ -> dz.kherja.app.ui.glass.BoardMap(m) },
    navClearance: Dp = dz.kherja.app.ui.glass.bubuNavClearance(),
) {
    Box(Modifier.fillMaxSize().background(Color.White)) {
        var sheetPx by remember { mutableStateOf(0) }
        val sheetDp = with(androidx.compose.ui.platform.LocalDensity.current) { sheetPx.toDp() }
        map(Modifier.fillMaxSize(), PaddingValues(start = 8.dp, bottom = sheetDp + 4.dp))
        // soft white veil under the status bar so the clock stays readable over any map
        Box(Modifier.fillMaxWidth().height(96.dp).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0f)))))
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).boardStagger(0),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfileOrb(state.userName, actions.onAvatar)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { NearbyDriversPill(state.nearbyDrivers, state.selectedVehicle) }
            GlassIconButton("notifications", actions.onBell, size = BubuOrbSize, badge = state.unreadNotifications, contentDescription = stringResource(R.string.notifications_title))
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { sheetPx = it.height }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                dz.kherja.app.ui.glass.ModeSwitchPill()
                Spacer(Modifier.weight(1f))
                if (state.showAssistant) BubuAiPill(actions.onAi)
            }
            Column(
                Modifier.fillMaxWidth().sheetSpringUp().glassSheet().heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = navClearance + 4.dp),
            ) {
                StageHandle(Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(12.dp))
                if (state.activeRide != null) RideTrackerCard(state.activeRide, actions.onOpenRide) else OrderSheet(state, actions)
            }
        }
    }
}

/** Round glass profile orb with the passenger's initial (board "S"); a person glyph when the name is unknown. */
@Composable
private fun ProfileOrb(name: String, onClick: () -> Unit) {
    val initial = name.trim().firstOrNull()?.uppercase()
    val desc = stringResource(R.string.tab_profile)
    Box(Modifier.size(48.dp).pressScale(onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        if (initial == null) BubuOrb("person", BubuOrbSize, glass = true)
        else Box(Modifier.size(BubuOrbSize).whiteGlass(CircleShape), contentAlignment = Alignment.Center) {
            Text(initial, style = BubuType.label.copy(color = BubuColor.StageDeep, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}

/** Floating deep "BUBU AI" pill with a lilac spark circle (board). Only when the server offers the assistant. */
@Composable
fun BubuAiPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.stage_bubu_ai)
    Row(
        modifier.heightIn(min = 48.dp).bubuShadow(y = 12.dp, blur = 26.dp, shape = RoundedCornerShape(30.dp), color = BubuColor.StageDeep, alpha = 0.35f)
            .clip(RoundedCornerShape(30.dp)).background(BubuColor.StageDeep).pressScale(onClick)
            .semantics(mergeDescendants = true) { contentDescription = label; role = androidx.compose.ui.semantics.Role.Button }
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(BubuColor.Lilac), contentAlignment = Alignment.Center) { BubuIcon("auto_awesome", size = 17.dp, tint = BubuColor.StageDeep) }
        Text(label, style = BubuType.label.copy(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** The order form inside the sheet: title, search field, Voiture / Moto tiles, saved places. */
@Composable
private fun OrderSheet(state: PassengerHomeState, actions: PassengerHomeActions) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.rq_where_to), style = BubuType.title.copy(color = BubuColor.Ink), modifier = Modifier.boardStagger(1))
        WhereToPill(actions.onWhereTo, Modifier.boardStagger(2), onGo = actions.onRides)
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max).boardStagger(3), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeVehicleTile(dz.kherja.app.data.model.VehicleType.CAR, state.selectedVehicle == dz.kherja.app.data.model.VehicleType.CAR, actions.onVehicle, Modifier.weight(1f).fillMaxHeight())
            HomeVehicleTile(dz.kherja.app.data.model.VehicleType.MOTORCYCLE, state.selectedVehicle == dz.kherja.app.data.model.VehicleType.MOTORCYCLE, actions.onVehicle, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).boardStagger(4), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.quickPlaces.take(2).forEach { q -> QuickPlaceChip(q) { actions.onQuickPlace(q.id) } }
            AddPlaceChip(actions.onAddPlace)
        }
        if (LaunchConfig.DELIVERY) CourierDeliveryRow(actions.onParcels, Modifier.boardStagger(5))
    }
}

/**
 * The stage search field (`.search`): white, 18 dp corners, electric search glyph, the 2 dp lilac ring and soft lilac glow,
 * and a deep round "go" button at the end. The whole field opens the destination search.
 */
@Composable
fun WhereToPill(onClick: () -> Unit, modifier: Modifier = Modifier, onGo: () -> Unit = onClick) {
    val shape = RoundedCornerShape(18.dp)
    val label = stringResource(R.string.rq_where_to)
    val hint = stringResource(R.string.stage_search_place)
    Row(
        modifier.fillMaxWidth().heightIn(min = 58.dp).stageField(shape, focused = true, error = false)
            .pressScale(onClick).semantics { contentDescription = "$label. $hint" }
            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BubuIcon("search", size = 22.dp, tint = BubuColor.Electric)
        Text(hint, style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary, fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f), maxLines = 2)
        Box(Modifier.size(42.dp).clip(CircleShape).background(BubuColor.StageDeep).pressScale(onGo), contentAlignment = Alignment.Center) {
            BubuIcon("arrow_forward", size = 18.dp, mirror = true, tint = Color.White)
        }
    }
}

/** Voiture / Moto tile (stage `.tile`): side-view vehicle, name, capacity line; selected = lime + tick that scales in (selection pop). */
@Composable
private fun HomeVehicleTile(type: dz.kherja.app.data.model.VehicleType, selected: Boolean, onSelect: (dz.kherja.app.data.model.VehicleType) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    val name = vehicleLabel(type)
    val car = type == dz.kherja.app.data.model.VehicleType.CAR
    val caption = stringResource(if (car) R.string.stage_car_capacity else R.string.stage_moto_capacity)
    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
    val bg by androidx.compose.animation.animateColorAsState(if (selected) BubuColor.Lime else BubuColor.Lavender, m.state(), label = "tile")
    val tick by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f, m.pop(), label = "tick")
    Box(
        modifier.selectionPop(selected).clip(shape).background(bg)
            .pressScale({ onSelect(type) }).semantics(mergeDescendants = true) { contentDescription = "$name. $caption"; role = androidx.compose.ui.semantics.Role.RadioButton; this.selected = selected }
            .padding(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            dz.kherja.app.ui.glass.BoardVehicleArt(if (car) dz.kherja.app.ui.glass.BoardVehicle.Car else dz.kherja.app.ui.glass.BoardVehicle.Moto, Modifier.height(46.dp).padding(end = 22.dp))
            Spacer(Modifier.height(4.dp))
            Text(name, style = BubuType.section.copy(fontSize = 17.sp, color = BubuColor.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(caption, style = BubuType.caption.copy(color = if (selected) BubuColor.Ink else BubuColor.TextSecondary), maxLines = 2)
        }
        if (tick > 0.01f) Box(
            Modifier.align(Alignment.TopEnd).size(24.dp).graphicsLayer { scaleX = tick; scaleY = tick }.clip(CircleShape).background(BubuColor.StageDeep),
            contentAlignment = Alignment.Center
        ) { BubuIcon("check", size = 15.dp, tint = BubuColor.OnPrimary) }
    }
}

/** Saved-place chip (stage `.place`): tint pill, lavender edge, white circle with the electric glyph, name. */
@Composable
private fun QuickPlaceChip(q: QuickPlaceUi, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Row(
        Modifier.heightIn(min = 48.dp).widthIn(max = 220.dp).clip(shape).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, shape).pressScale(onClick)
            .semantics(mergeDescendants = true) { contentDescription = q.title }.padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White).border(1.dp, BubuColor.Lavender, CircleShape), contentAlignment = Alignment.Center) {
            BubuIcon(q.icon, size = 17.dp, tint = BubuColor.Electric)
        }
        Text(q.title, style = BubuType.label.copy(fontWeight = FontWeight.SemiBold, color = BubuColor.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The round "+" chip: opens the saved places (add Home / Work). */
@Composable
private fun AddPlaceChip(onClick: () -> Unit) {
    val desc = stringResource(R.string.stage_add_place)
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, CircleShape).pressScale(onClick).semantics { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Color.White).border(1.dp, BubuColor.Lavender, CircleShape), contentAlignment = Alignment.Center) {
            BubuIcon("add", size = 17.dp, tint = BubuColor.Electric)
        }
    }
}

/** "Your ride request is open" tracker: REPLACES the order form while a request is open. Title wraps; the button is its own row. */
@Composable
private fun RideTrackerCard(r: ActiveRideUi, onOpen: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BubuOrb(if (r.searching) "search" else "directions_car", 48.dp, active = true)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (r.searching) R.string.rq_active_searching else R.string.rq_active_trip), style = BubuType.heading.copy(color = BubuColor.Ink), maxLines = 3)
                if (r.destination.isNotBlank()) Text(r.destination, style = BubuType.body.copy(color = BubuColor.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        BubuButton(stringResource(R.string.glass_open), onOpen, trailingIcon = "arrow_forward")
    }
}

@Composable
private fun ServiceChip(label: String, icon: String, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.heightIn(min = 84.dp).clip(shape).background(BubuColor.Lavender).pressScale(onClick).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        dz.kherja.app.ui.glass.BubuOrb(icon, 36.dp)
        Text(label, style = BubuType.label.copy(color = BubuColor.StageDeep), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The offline way to order, up front on the home screen: dark card, bright edge, one tap. */
@Composable
fun OfflineCard(kind: OfflineEntry, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val sub = stringResource(if (kind == OfflineEntry.SMS) R.string.home_offline_sub_sms else R.string.home_offline_sub_mesh)
    val title = stringResource(R.string.home_offline_title)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape).background(BubuColor.StageDeep).pressScale(onClick).semantics { contentDescription = "$title. $sub" }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(BubuColor.Lilac), contentAlignment = Alignment.Center) {
            BubuIcon(if (kind == OfflineEntry.SMS) "chat" else "bluetooth_searching", size = 24.dp, tint = BubuColor.StageDeep)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label.copy(color = Color.White, fontSize = 16.sp), maxLines = 1)
            Text(sub, style = BubuType.caption.copy(color = BubuColor.Lilac), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        BubuIcon("arrow_forward", size = 20.dp, mirror = true, tint = BubuColor.Lilac)
    }
}

/** A light schematic map (decoration only: no live data, no price) with a few cars drifting and a pulsing "you are here". */
@Composable
private fun HomeMapBackdrop(modifier: Modifier = Modifier) {
    dz.kherja.app.ui.glass.BoardMap(modifier)
}

/** "Livraison par coursier": one calm row under the places, opens the parcel request (pickup, drop-off, stops, details). */
@Composable
private fun CourierDeliveryRow(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.home_courier_delivery)
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(BubuColor.Tint)
            .border(1.dp, BubuColor.Lavender, RoundedCornerShape(20.dp)).pressScale(onClick)
            .semantics(mergeDescendants = true) { contentDescription = label; role = androidx.compose.ui.semantics.Role.Button }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White).border(1.dp, BubuColor.Lavender, CircleShape), contentAlignment = Alignment.Center) {
            BubuIcon("inventory_2", size = 18.dp, tint = BubuColor.Electric)
        }
        Text(label, style = BubuType.body.copy(color = BubuColor.Ink, fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 1)
        BubuIcon("chevron_right", size = 20.dp, tint = BubuColor.TextSecondary)
    }
}
