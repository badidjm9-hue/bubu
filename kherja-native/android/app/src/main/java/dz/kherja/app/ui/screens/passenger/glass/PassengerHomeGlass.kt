package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.ui.glass.whiteGlass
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
 * Home = ONE full-screen map (edge to edge, behind the status bar and the floating nav) with three floating groups:
 * the round glass profile / bell orbs, the "N drivers nearby" pill, and ONE bottom glass card. Everything below the
 * top buttons lives in a single bottom-anchored Column, so the card grows upward and nothing can overlap. An open ride
 * request REPLACES the order form with a tracker card (never both). [navClearance] is the floating nav's height.
 */
@Composable
fun PassengerHomeContent(
    state: PassengerHomeState, actions: PassengerHomeActions,
    /** The full-screen map; gets the padding that keeps its OSM credit above the bottom card and the nav pill. */
    map: @Composable (Modifier, PaddingValues) -> Unit = { m, _ -> dz.kherja.app.ui.glass.BoardMap(m) },
    navClearance: Dp = dz.kherja.app.ui.glass.bubuNavClearance(),
) {
    Box(Modifier.fillMaxSize().background(BubuColor.Background)) {
        var stackPx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
        val stackDp = with(androidx.compose.ui.platform.LocalDensity.current) { stackPx.toDp() }
        map(Modifier.fillMaxSize(), PaddingValues(start = 8.dp, bottom = navClearance + stackDp + 4.dp))
        // soft top scrim: keeps the status bar readable over any map
        Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(BubuColor.Background.copy(alpha = 0.92f), BubuColor.Background.copy(alpha = 0f)))))
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton("person", actions.onAvatar, size = dz.kherja.app.ui.glass.BubuOrbSize, contentDescription = stringResource(R.string.tab_profile))
            GlassIconButton("notifications", actions.onBell, size = dz.kherja.app.ui.glass.BubuOrbSize, badge = state.unreadNotifications, contentDescription = stringResource(R.string.notifications_title))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = navClearance)
                .onSizeChanged { stackPx = it.height },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NearbyDriversPill(state.nearbyDrivers, state.selectedVehicle)
            if (state.activeRide != null) RideTrackerCard(state.activeRide, actions.onOpenRide) else OrderCard(state, actions)
        }
    }
}

private val CardShape = RoundedCornerShape(30.dp)

/** The order form: search field, (saved places), Voiture / Moto, primary button. One Column; scrolls only if the screen is tiny. */
@Composable
private fun OrderCard(state: PassengerHomeState, actions: PassengerHomeActions) {
    Column(
        Modifier.fillMaxWidth().heightIn(max = 520.dp).whiteGlass(CardShape).background(Color.White.copy(alpha = 0.5f))
            .verticalScroll(rememberScrollState()).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        WhereToPill(actions.onWhereTo)
        if (state.quickPlaces.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.quickPlaces.take(2).forEach { q -> QuickPlaceChip(q, Modifier.weight(1f)) { actions.onQuickPlace(q.id) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HomeVehicleTile(dz.kherja.app.data.model.VehicleType.CAR, state.selectedVehicle == dz.kherja.app.data.model.VehicleType.CAR, actions.onVehicle, Modifier.weight(1f))
            HomeVehicleTile(dz.kherja.app.data.model.VehicleType.MOTORCYCLE, state.selectedVehicle == dz.kherja.app.data.model.VehicleType.MOTORCYCLE, actions.onVehicle, Modifier.weight(1f))
        }
        BubuButton(stringResource(R.string.home_order_driver), actions.onRides, height = 56.dp, trailingIcon = "arrow_forward")
    }
}

/** The big question as a white field: the whole field is the button. The hint WRAPS (never truncated). */
@Composable
fun WhereToPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    val label = stringResource(R.string.rq_where_to)
    val hint = stringResource(R.string.rq_home_sub)
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clip(shape).background(Color.White.copy(alpha = 0.85f)).border(1.dp, Color.White, shape).pressScale(onClick).semantics { contentDescription = "$label. $hint" }
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BubuOrb("location_on", dz.kherja.app.ui.glass.BubuOrbSize)
        Column(Modifier.weight(1f)) {
            Text(label, style = BubuType.label.copy(fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), maxLines = 2)
            Text(hint, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 3)
        }
        Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.TextPrimary), contentAlignment = Alignment.Center) { BubuIcon("arrow_forward", size = 20.dp, mirror = true, tint = Color.White) }
    }
}

/** Compact Voiture / Moto tile: small art + name; the selected one gets a violet edge. */
@Composable
private fun HomeVehicleTile(type: dz.kherja.app.data.model.VehicleType, selected: Boolean, onSelect: (dz.kherja.app.data.model.VehicleType) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(20.dp)
    val name = vehicleLabel(type)
    Row(
        modifier.heightIn(min = 60.dp).clip(shape).background(if (selected) BubuColor.LightBlue else Color.White.copy(alpha = 0.85f))
            .border(if (selected) 2.dp else 1.dp, if (selected) BubuColor.Navy else BubuColor.Hairline, shape)
            .pressScale({ onSelect(type) }).semantics(mergeDescendants = true) { contentDescription = name; role = androidx.compose.ui.semantics.Role.RadioButton; this.selected = selected }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        dz.kherja.app.ui.glass.BoardVehicleArt(if (type == dz.kherja.app.data.model.VehicleType.CAR) dz.kherja.app.ui.glass.BoardVehicle.Car else dz.kherja.app.ui.glass.BoardVehicle.Moto, Modifier.width(52.dp))
        Text(name, style = BubuType.label.copy(fontSize = 15.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Small saved-place chip (Home / Work): glass orb + name, ellipsis for long names. */
@Composable
private fun QuickPlaceChip(q: QuickPlaceUi, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Row(
        modifier.heightIn(min = 52.dp).clip(shape).background(Color.White.copy(alpha = 0.85f)).border(1.dp, BubuColor.Hairline, shape).pressScale(onClick)
            .semantics(mergeDescendants = true) { contentDescription = q.title }.padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BubuOrb(q.icon, dz.kherja.app.ui.glass.BubuOrbSize)
        Text(q.title, style = BubuType.label.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "Your ride request is open" tracker: REPLACES the order form while a request is open. Title wraps; the button is its own row. */
@Composable
private fun RideTrackerCard(r: ActiveRideUi, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().whiteGlass(CardShape).background(Color.White.copy(alpha = 0.5f)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BubuOrb("directions_car", dz.kherja.app.ui.glass.BubuOrbSize, active = true)
            Column(Modifier.weight(1f)) {
                Text(stringResource(if (r.searching) R.string.rq_active_searching else R.string.rq_active_trip), style = BubuType.label.copy(fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), maxLines = 3)
                if (r.destination.isNotBlank()) Text(r.destination, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        BubuButton(stringResource(R.string.glass_open), onOpen, height = 52.dp, trailingIcon = "arrow_forward")
    }
}

@Composable
private fun ServiceChip(label: String, icon: String, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.heightIn(min = 84.dp).clip(shape).background(BubuColor.LightBlue).pressScale(onClick).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        dz.kherja.app.ui.glass.BubuOrb(icon, 36.dp)
        Text(label, style = BubuType.label.copy(color = BubuColor.Navy), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The offline way to order, up front on the home screen: dark card, bright edge, one tap. */
@Composable
fun OfflineCard(kind: OfflineEntry, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val sub = stringResource(if (kind == OfflineEntry.SMS) R.string.home_offline_sub_sms else R.string.home_offline_sub_mesh)
    val title = stringResource(R.string.home_offline_title)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape).background(Brush.linearGradient(listOf(BubuColor.NavyMid, BubuColor.NavyDeep)))
            .border(1.5.dp, BubuColor.BlueSoft, shape).pressScale(onClick).semantics { contentDescription = "$title. $sub" }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(BubuColor.Blue), contentAlignment = Alignment.Center) {
            BubuIcon(if (kind == OfflineEntry.SMS) "chat" else "bluetooth_searching", size = 24.dp, tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label.copy(color = Color.White, fontSize = 16.sp), maxLines = 1)
            Text(sub, style = BubuType.caption.copy(color = Color(0xFFC5D1E8)), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        BubuIcon("chevron_right", size = 20.dp, mirror = true, tint = BubuColor.BlueSoft)
    }
}

/** A light schematic map (decoration only: no live data, no price) with a few cars drifting and a pulsing "you are here". */
@Composable
private fun HomeMapBackdrop(modifier: Modifier = Modifier) {
    dz.kherja.app.ui.glass.BoardMap(modifier)
}
