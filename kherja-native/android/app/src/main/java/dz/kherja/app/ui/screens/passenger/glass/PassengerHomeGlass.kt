package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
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
)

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
    if (dz.kherja.app.ui.glass.BubuThemeMode.night) { PassengerHomeNight(state, actions, bottomInset); return }
    if (dz.kherja.app.ui.glass.BubuThemeMode.pop) { PassengerHomePop(state, actions, bottomInset); return }
    BubuBackground {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            item {
                BubuEnterItem(0) { BubuGreetingHeader(state.greeting, state.userName, notifications = state.unreadNotifications, onBell = actions.onBell, onAvatar = actions.onAvatar) }
            }
            if (state.activeRide != null) item { BubuEnterItem(1) { ActiveRideBanner(state.activeRide, actions.onOpenRide, Modifier.padding(horizontal = 16.dp)) } }
            item { BubuEnterItem(2) { WhereToCard(actions.onWhereTo, Modifier.padding(horizontal = 16.dp)) } }
            if (state.quickPlaces.isNotEmpty()) item {
                BubuEnterItem(3) {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.quickPlaces.forEach { q -> QuickPlaceRow(q) { actions.onQuickPlace(q.id) } }
                    }
                }
            }
            item {
                BubuEnterItem(4) { Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BubuServiceShortcut(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
                    BubuServiceShortcut(stringResource(R.string.glass_service_delivery), "photo_tile_scooter", actions.onDelivery, Modifier.weight(1f))
                    BubuServiceShortcut(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
                } }
            }
            if (state.showAssistant) item {
                BubuEnterItem(5) { BubuAiEntryCard(
                    stringResource(R.string.pax_assist_title), stringResource(R.string.pax_assist_caption), stringResource(R.string.glass_open),
                    actions.onAi, Modifier.padding(horizontal = 16.dp)
                ) }
            }
            item {
                androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        stringResource(R.string.glass_popular_services), actionText = stringResource(R.string.glass_see_all), onAction = actions.onSeeAllServices
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BubuServiceCard(
                            "BUBU " + stringResource(R.string.glass_service_rides), stringResource(R.string.glass_rides_card_caption),
                            stringResource(R.string.glass_rides_card_caption), "photo_car_road", actions.onRides, Modifier.weight(1f)
                        )
                        BubuServiceCard(
                            "BUBU " + stringResource(R.string.glass_service_delivery), stringResource(R.string.glass_delivery_card_caption),
                            state.deliveryPerKmDzd?.let { stringResource(R.string.glass_from_per_km, it) } ?: stringResource(R.string.glass_delivery_card_caption),
                            "photo_courier_panel", actions.onDelivery, Modifier.weight(1f),
                            accent = BubuColor.Burgundy, accentSoft = BubuColor.LightBurgundy, onAccentSoft = BubuColor.Burgundy
                        )
                    }
                }
            }
        }
    }
}

/** The one big question. 72 dp tall, the whole card is the button (the old search pill was 44 dp and not tappable at all). */
@Composable
fun WhereToCard(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    val label = stringResource(R.string.rq_where_to)
    Row(
        modifier.fillMaxWidth().heightIn(min = 72.dp)
            .bubuShadow(y = 12.dp, blur = 28.dp, shape = shape, color = BubuColor.Blue, alpha = 0.18f)
            .clip(shape).background(BubuColor.Card).border(1.5.dp, BubuColor.Blue.copy(alpha = 0.35f), shape)
            .pressScale(onClick).semantics { contentDescription = label }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon("search", size = 26.dp, tint = Color.White) }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label, style = BubuType.heading)
            Text(stringResource(R.string.rq_home_sub), style = BubuType.bodySm)
        }
        BubuIcon("chevron_right", size = 22.dp, mirror = true, tint = BubuColor.Blue)
    }
}

@Composable
private fun QuickPlaceRow(q: QuickPlaceUi, onClick: () -> Unit) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(BubuColor.Card.copy(alpha = 0.85f)).border(1.dp, BubuColor.Hairline, shape)
            .pressScale(onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BubuIcon(q.icon, size = 22.dp, tint = BubuColor.Blue)
        Text(q.title, style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        BubuIcon("chevron_right", size = 18.dp, mirror = true, tint = BubuColor.TextTertiary)
    }
}

/** "Your ride request is open — Open": never lose a request by leaving the waiting screen. */
@Composable
private fun ActiveRideBanner(r: ActiveRideUi, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(BubuColor.Burgundy).pressScale(onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BubuIcon("directions_car", size = 26.dp, tint = Color.White)
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(stringResource(if (r.searching) R.string.rq_active_searching else R.string.rq_active_trip), style = BubuType.label.copy(color = Color.White))
            if (r.destination.isNotBlank()) Text(r.destination, style = BubuType.caption.copy(color = Color.White.copy(alpha = 0.9f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(stringResource(R.string.glass_open), style = BubuType.label.copy(color = Color.White))
        BubuIcon("chevron_right", size = 18.dp, mirror = true, tint = Color.White)
    }
}


// ============================================================================ Night layout (Stitch "BUBU Night Green")
/**
 * Map-first home for the Night theme: a dark map backdrop with a glass greeting card on top and a glass bottom sheet holding the same actions
 * as the Aqua home (Where to, quick places, services, BUBU AI, open ride). The backdrop is decoration only (no route, no price is drawn:
 * real fares exist only after a destination is chosen).
 */
@Composable
private fun PassengerHomeNight(state: PassengerHomeState, actions: PassengerHomeActions, bottomInset: Dp) {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(BubuColor.Background)) {
        NightMapBackdrop(Modifier.fillMaxWidth().fillMaxHeight(0.62f))
        // greeting card
        val cardShape = RoundedCornerShape(22.dp)
        Row(
            Modifier.padding(horizontal = 16.dp).padding(top = 56.dp).fillMaxWidth().heightIn(min = 68.dp)
                .clip(cardShape).background(BubuColor.Card.copy(alpha = 0.78f)).border(1.dp, BubuColor.OutlineVariant, cardShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text(state.greeting.uppercase(), style = BubuType.labelSm.copy(color = BubuColor.TextTertiary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.userName, style = BubuType.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(44.dp).clip(CircleShape).pressScale(actions.onBell), contentAlignment = Alignment.Center) {
                val bell3d = dz.kherja.app.ui.glass.Bubu3D.id("notifications")
                if (bell3d != null) dz.kherja.app.ui.glass.Bubu3DImage(bell3d, 40.dp) else BubuIcon("notifications", size = 24.dp)
                if (state.unreadNotifications > 0) Box(Modifier.align(Alignment.TopEnd).size(10.dp).clip(CircleShape).background(BubuColor.Blue))
            }
        }
        // bottom sheet
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        androidx.compose.foundation.layout.Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(sheetShape).background(BubuColor.Card.copy(alpha = 0.94f))
                .border(1.dp, BubuColor.OutlineVariant, sheetShape)
                .verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(top = 10.dp, bottom = bottomInset).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 40.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(BubuColor.OutlineVariant))
            if (state.activeRide != null) ActiveRideBanner(state.activeRide, actions.onOpenRide)
            WhereToCard(actions.onWhereTo)
            if (state.quickPlaces.isNotEmpty()) {
                state.quickPlaces.forEach { q -> QuickPlaceRow(q) { actions.onQuickPlace(q.id) } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                NightService(stringResource(R.string.glass_service_rides), "trips", actions.onRides)
                NightService(stringResource(R.string.glass_service_delivery), "food", actions.onDelivery)
                NightService(stringResource(R.string.glass_service_parcels), "parcel", actions.onParcels)
            }
            if (state.showAssistant) {
                BubuAiEntryCard(
                    stringResource(R.string.pax_assist_title), stringResource(R.string.pax_assist_caption), stringResource(R.string.glass_open), actions.onAi
                )
            }
        }
    }
}

@Composable
private fun NightService(label: String, icon: String, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Column(
        Modifier.clip(RoundedCornerShape(20.dp)).pressScale(onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        dz.kherja.app.ui.glass.GlassIconTile(icon, size = 64.dp)
        Text(label, style = BubuType.label, maxLines = 1)
    }
}

/** Decorative dark map: faint street grid and a soft green glow. Draws no route and no marker positions (those need real data). */
@Composable
private fun NightMapBackdrop(modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(BubuColor.BackgroundTop, BubuColor.Background)))
        val road = BubuColor.OutlineVariant.copy(alpha = 0.55f)
        val sw = 7.dp.toPx()
        fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float = sw) =
            drawLine(road, androidx.compose.ui.geometry.Offset(x1, y1), androidx.compose.ui.geometry.Offset(x2, y2), strokeWidth = width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        line(0f, h * 0.30f, w, h * 0.22f); line(0f, h * 0.62f, w, h * 0.70f, sw * 0.7f); line(w * 0.22f, 0f, w * 0.30f, h, sw * 0.8f)
        line(w * 0.68f, 0f, w * 0.60f, h, sw); line(0f, h * 0.9f, w, h * 0.82f, sw * 0.6f)
        drawCircle(
            androidx.compose.ui.graphics.Brush.radialGradient(listOf(BubuColor.Blue.copy(alpha = 0.30f), androidx.compose.ui.graphics.Color.Transparent), androidx.compose.ui.geometry.Offset(w * 0.45f, h * 0.55f), w * 0.5f),
            radius = w * 0.5f, center = androidx.compose.ui.geometry.Offset(w * 0.45f, h * 0.55f)
        )
        drawCircle(BubuColor.Blue, radius = 7.dp.toPx(), center = androidx.compose.ui.geometry.Offset(w * 0.45f, h * 0.55f))
        drawCircle(androidx.compose.ui.graphics.Color.White, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(w * 0.45f, h * 0.55f))
    }
}



// ============================================================================ Fresh Pop layout (violet + lime, chosen design)
/**
 * Fresh Pop home: a violet/lime header, a white "Where to today?" pill, lilac/lime place chips, three coloured service cards with 3D icons
 * and a dark BUBU AI card. Same actions as the other homes; no price or route is shown (they exist only after a destination is chosen).
 */
@Composable
private fun PassengerHomePop(state: PassengerHomeState, actions: PassengerHomeActions, bottomInset: Dp) {
    val ink = BubuColor.Navy
    val lime = BubuColor.Aqua
    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(BubuColor.Background).verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = bottomInset)) {
        Box(Modifier.fillMaxWidth().height(318.dp)) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val r = 170.dp.toPx()
                drawCircle(BubuColor.Blue, r, androidx.compose.ui.geometry.Offset(60.dp.toPx(), 20.dp.toPx()))
                drawCircle(lime, 100.dp.toPx(), androidx.compose.ui.geometry.Offset(size.width - 30.dp.toPx(), 110.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 58.dp), verticalAlignment = Alignment.Top) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    BubuEnterItem(0) { Text(state.greeting, style = BubuType.body.copy(color = Color.White.copy(alpha = 0.88f)), maxLines = 1) }
                    BubuEnterItem(1) { Text("Hey ${state.userName}!", style = BubuType.display.copy(color = Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Box(Modifier.size(46.dp).clip(CircleShape).background(Color.White).pressScale(actions.onBell), contentAlignment = Alignment.Center) {
                    BubuIcon("notifications", size = 24.dp, tint = BubuColor.Blue)
                    if (state.unreadNotifications > 0) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(9.dp).clip(CircleShape).background(BubuColor.Burgundy))
                }
            }
            val pill = RoundedCornerShape(36.dp)
            val label = stringResource(R.string.rq_where_to)
            Row(
                Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).fillMaxWidth().height(72.dp)
                    .bubuShadow(y = 14.dp, blur = 30.dp, shape = pill, color = BubuColor.Blue, alpha = 0.25f)
                    .clip(pill).background(Color.White).pressScale(actions.onWhereTo).semantics { contentDescription = label }.padding(start = 22.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(label, style = BubuType.heading.copy(color = ink), modifier = Modifier.weight(1f), maxLines = 1)
                Box(Modifier.size(52.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon("search", size = 26.dp, tint = Color.White) }
            }
        }
        androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (state.activeRide != null) ActiveRideBanner(state.activeRide, actions.onOpenRide)
            if (state.quickPlaces.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                state.quickPlaces.take(2).forEachIndexed { i, q ->
                    val bg = if (i == 0) BubuColor.LightBlue else Color(0xFFF1FBD3); val fg = if (i == 0) BubuColor.Blue else Color(0xFF4B6A0A)
                    Row(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(bg).pressScale({ actions.onQuickPlace(q.id) }).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(fg))
                        Text(q.title, style = BubuType.label.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BubuEnterItem(3, Modifier.weight(1f)) { PopService(stringResource(R.string.glass_service_rides), "trips", BubuColor.Blue, Color.White, actions.onRides, Modifier.fillMaxWidth()) }
                BubuEnterItem(4, Modifier.weight(1f)) { PopService(stringResource(R.string.glass_service_delivery), "food", lime, ink, actions.onDelivery, Modifier.fillMaxWidth()) }
                BubuEnterItem(5, Modifier.weight(1f)) { PopService(stringResource(R.string.glass_service_parcels), "parcel", BubuColor.LightBurgundy, ink, actions.onParcels, Modifier.fillMaxWidth()) }
            }
            if (state.showAssistant) {
                val shape = RoundedCornerShape(32.dp)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(shape).background(ink).pressScale(actions.onAi).padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    dz.kherja.app.ui.glass.BubuBot(dz.kherja.app.ui.glass.BotMood.Wave, size = 54.dp)
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.pax_assist_title), style = BubuType.label.copy(color = Color.White, fontSize = 16.sp))
                        Text(stringResource(R.string.pax_assist_caption), style = BubuType.caption.copy(color = Color.White.copy(alpha = 0.75f)), maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun PopService(label: String, icon: String, bg: Color, fg: Color, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(30.dp)
    androidx.compose.foundation.layout.Column(
        modifier.height(124.dp).clip(shape).background(bg).pressScale(onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        val id3d = dz.kherja.app.ui.glass.Bubu3D.id(icon)
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (bg == BubuColor.Blue) 0.95f else 0.55f)), contentAlignment = Alignment.Center) {
            if (id3d != null) dz.kherja.app.ui.glass.Bubu3DImage(id3d, 44.dp) else BubuIcon(icon, size = 28.dp, tint = fg)
        }
        Text(label, style = BubuType.label.copy(color = fg, fontSize = 15.sp), maxLines = 1)
    }
}
