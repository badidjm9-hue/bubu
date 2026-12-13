package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.getValue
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

@Composable
fun PassengerHomeContent(state: PassengerHomeState, actions: PassengerHomeActions, bottomInset: Dp = 112.dp) {
    Box(Modifier.fillMaxSize().background(Color(0xFFE4E9F3))) {
        HomeMapBackdrop(Modifier.fillMaxSize())
        Box(Modifier.fillMaxWidth().height(300.dp).background(Brush.verticalGradient(listOf(Color(0xFFF7F9FD), Color(0xFFF7F9FD), Color(0x00F7F9FD)))))
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            BubuEnterItem(0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton("person", actions.onAvatar, contentDescription = stringResource(R.string.tab_profile))
                    GlassIconButton("notifications", actions.onBell, badge = state.unreadNotifications, contentDescription = stringResource(R.string.notifications_title))
                }
            }
            BubuEnterItem(1) {
                Column(Modifier.padding(top = 18.dp)) {
                    Text(if (state.userName.isBlank()) state.greeting.trimEnd(',', '،', ' ') else state.greeting.trimEnd(',', '،', ' ') + ", " + state.userName.substringBefore(' '), style = BubuType.display, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.rq_where_to), style = BubuType.title.copy(color = BubuColor.TextSecondary))
                }
            }
            BubuEnterItem(2) { WhereToPill(actions.onWhereTo, Modifier.padding(top = 18.dp)) }
            if (state.activeRide != null) BubuEnterItem(3) { ActiveRideBanner(state.activeRide, actions.onOpenRide, Modifier.padding(top = 12.dp)) }
        }
        BubuEnterItem(3, Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = bottomInset + androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars.asPaddingValues().calculateBottomPadding())) {
            HomeSheet(state, actions)
        }
    }
}

/** The one big question as a white pill: the whole pill is the button. */
@Composable
fun WhereToPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val label = stringResource(R.string.rq_where_to)
    Row(
        modifier.fillMaxWidth().heightIn(min = 68.dp)
            .bubuShadow(y = 14.dp, blur = 32.dp, shape = shape, color = BubuColor.Navy, alpha = 0.16f)
            .clip(shape).background(Color.White).pressScale(onClick).semantics { contentDescription = label }
            .padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BubuIcon("location_on", size = 26.dp, tint = BubuColor.Navy)
        Text(stringResource(R.string.rq_home_sub), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.size(48.dp).clip(CircleShape).background(BubuColor.Background), contentAlignment = Alignment.Center) { BubuIcon("arrow_forward", size = 22.dp, mirror = true, tint = BubuColor.Navy) }
    }
}

/** The bottom sheet: one-tap places, the offline way to order, the services, then the order button. */
@Composable
private fun HomeSheet(state: PassengerHomeState, actions: PassengerHomeActions) {
    val shape = RoundedCornerShape(32.dp)
    Column(
        Modifier.fillMaxWidth().bubuShadow(y = (-6).dp, blur = 30.dp, shape = shape, color = BubuColor.Navy, alpha = 0.14f).clip(shape).background(Color.White)
            .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.quickPlaces.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            state.quickPlaces.take(3).forEach { q -> QuickPlaceChip(q, Modifier.weight(1f)) { actions.onQuickPlace(q.id) } }
        }
        state.offline?.let { OfflineCard(it, actions.onOffline) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (LaunchConfig.DELIVERY) {
                ServiceChip(stringResource(R.string.glass_service_delivery), "deliveries", actions.onDelivery, Modifier.weight(1f))
                ServiceChip(stringResource(R.string.glass_service_parcels), "parcel", actions.onParcels, Modifier.weight(1f))
            }
            if (state.showAssistant) ServiceChip("BUBU AI", "ai", actions.onAi, Modifier.weight(1f))
        }
        BubuButton(stringResource(R.string.home_order_driver), actions.onRides, height = 60.dp, trailingIcon = "arrow_forward")
    }
}

@Composable
private fun QuickPlaceChip(q: QuickPlaceUi, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Row(
        modifier.heightIn(min = 48.dp).clip(shape).background(BubuColor.Background).pressScale(onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        BubuIcon(q.icon, size = 20.dp, tint = BubuColor.Navy)
        Text(q.title, style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ServiceChip(label: String, icon: String, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier.heightIn(min = 84.dp).clip(shape).background(BubuColor.LightBlue).pressScale(onClick).padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        val id3d = Bubu3D.id(icon)
        if (id3d != null) Bubu3DImage(id3d, 36.dp) else BubuIcon(icon, size = 28.dp, tint = BubuColor.Blue)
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

/** "Your ride request is open — Open": never lose a request by leaving the waiting screen. */
@Composable
private fun ActiveRideBanner(r: ActiveRideUi, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(BubuColor.Navy).pressScale(onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BubuIcon("directions_car", size = 26.dp, tint = Color.White)
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (r.searching) R.string.rq_active_searching else R.string.rq_active_trip), style = BubuType.label.copy(color = Color.White))
            if (r.destination.isNotBlank()) Text(r.destination, style = BubuType.caption.copy(color = Color.White.copy(alpha = 0.9f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(stringResource(R.string.glass_open), style = BubuType.label.copy(color = Color.White))
        BubuIcon("chevron_right", size = 18.dp, mirror = true, tint = Color.White)
    }
}

/** A light schematic map (decoration only: no live data, no price) with a few cars drifting and a pulsing "you are here". */
@Composable
private fun HomeMapBackdrop(modifier: Modifier = Modifier) {
    val still = dz.kherja.app.ui.glass.motion.bubuMotion().reduced || androidx.compose.ui.platform.LocalInspectionMode.current
    val t = rememberInfiniteTransition(label = "map")
    val drift by if (still) remember { mutableStateOf(0f) } else t.animateFloat(0f, 1f, infiniteRepeatable(tween(5200, easing = LinearEasing), RepeatMode.Reverse), label = "drift")
    val pulse by if (still) remember { mutableStateOf(0f) } else t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    Canvas(modifier) {
        val w = size.width; val h = size.height
        val road = Color.White
        rotate(-18f, Offset(w / 2f, h / 2f)) {
            for (i in -2..9) { val y = h * i / 6f; drawRoundRect(Color(0xFFECF0F8), Offset(-w, y + 14.dp.toPx()), Size(w * 3f, h / 6f - 28.dp.toPx()), CornerRadius(10.dp.toPx())) }
            for (i in -2..9) drawLine(road, Offset(-w, h * i / 6f), Offset(w * 2f, h * i / 6f), 8.dp.toPx())
            for (i in -2..6) drawLine(road, Offset(w * i / 3f, -h), Offset(w * i / 3f, h * 2f), 8.dp.toPx())
        }
        val me = Offset(w * 0.5f, h * 0.56f)
        drawCircle(BubuColor.Blue.copy(alpha = 0.10f + 0.06f * pulse), radius = (56f + 14f * pulse).dp.toPx(), center = me)
        drawCircle(Color.White, 15.dp.toPx(), me); drawCircle(BubuColor.Navy, 10.dp.toPx(), me)
        data class C(val x: Float, val y: Float, val a: Float, val dx: Float, val dy: Float)
        listOf(C(0.24f, 0.45f, 24f, 18f, -26f), C(0.78f, 0.52f, -28f, -20f, 22f), C(0.20f, 0.66f, -35f, 22f, 16f), C(0.70f, 0.70f, 40f, -16f, -20f)).forEach { c ->
            val cx = w * c.x + c.dx.dp.toPx() * drift; val cy = h * c.y + c.dy.dp.toPx() * drift
            rotate(c.a, Offset(cx, cy)) {
                drawRoundRect(Color.White, Offset(cx - 11.dp.toPx(), cy - 22.dp.toPx()), Size(22.dp.toPx(), 44.dp.toPx()), CornerRadius(9.dp.toPx()))
                drawRoundRect(Color(0xFFAEB9D0), Offset(cx - 11.dp.toPx(), cy - 22.dp.toPx()), Size(22.dp.toPx(), 44.dp.toPx()), CornerRadius(9.dp.toPx()), style = Stroke(1.2.dp.toPx()))
                drawRoundRect(Color(0xFF14213D), Offset(cx - 8.dp.toPx(), cy - 8.dp.toPx()), Size(16.dp.toPx(), 12.dp.toPx()), CornerRadius(3.dp.toPx()))
            }
        }
    }
}
