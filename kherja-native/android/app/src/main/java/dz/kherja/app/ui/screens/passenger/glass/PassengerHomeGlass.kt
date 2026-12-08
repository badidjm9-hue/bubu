package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(shape).background(BubuColor.Card.copy(alpha = 0.85f)).border(1.dp, Color.White, shape)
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
