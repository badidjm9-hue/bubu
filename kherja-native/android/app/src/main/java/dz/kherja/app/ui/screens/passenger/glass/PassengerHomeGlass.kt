package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.layout.Arrangement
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
import dz.kherja.app.ui.glass.BubuHeroCard
import dz.kherja.app.ui.glass.BubuSearchBar
import dz.kherja.app.ui.glass.BubuServiceCard
import dz.kherja.app.ui.glass.BubuServiceShortcut
import dz.kherja.app.ui.glass.SectionHeader

/**
 * P13 — Passenger Home, built from the Stitch frame p13_passenger_home_dashboard.html
 * (page margin 16, section gap 24, header pt24/pb16, search pill + tune, AI entry, hero, 4 shortcuts, popular services).
 * STATELESS: the wiring layer supplies name/unread/real delivery rate and navigation lambdas.
 */
data class PassengerHomeState(
    val greeting: String,
    val userName: String,
    val unreadNotifications: Int = 0,
    /** Real per-km delivery rate from the server (GET /restaurants → delivery_per_km_dzd); null hides the price. */
    val deliveryPerKmDzd: Int? = null,
)

data class PassengerHomeActions(
    val onBell: () -> Unit = {},
    val onAvatar: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onFilter: () -> Unit = {},
    val onAi: () -> Unit = {},
    val onBookRide: () -> Unit = {},
    val onRides: () -> Unit = {},
    val onDelivery: () -> Unit = {},
    val onParcels: () -> Unit = {},
    val onBusiness: () -> Unit = {},
    val onSeeAllServices: () -> Unit = {},
)

@Composable
fun PassengerHomeContent(state: PassengerHomeState, actions: PassengerHomeActions, bottomInset: Dp = 112.dp) {
    BubuBackground {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            item {
                BubuGreetingHeader(state.greeting, state.userName, notifications = state.unreadNotifications, onBell = actions.onBell, onAvatar = actions.onAvatar)
            }
            item {
                Row(Modifier.padding(horizontal = 16.dp)) {
                    // Whole pill launches booking (read-only here), tune opens the filter sheet.
                    BubuSearchBar("", {}, stringResource(R.string.glass_search_placeholder), Modifier.pressTap(actions.onSearch), onFilter = actions.onFilter)
                }
            }
            item {
                BubuAiEntryCard(
                    stringResource(R.string.glass_ai_title), stringResource(R.string.glass_ai_caption), stringResource(R.string.glass_open),
                    actions.onAi, Modifier.padding(horizontal = 16.dp)
                )
            }
            item {
                BubuHeroCard(
                    title = stringResource(R.string.glass_home_hero_title), subtitle = stringResource(R.string.glass_home_hero_sub),
                    ctaText = stringResource(R.string.home_book_ride), onCta = actions.onBookRide, modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BubuServiceShortcut(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
                    BubuServiceShortcut(stringResource(R.string.glass_service_delivery), "photo_tile_scooter", actions.onDelivery, Modifier.weight(1f))
                    BubuServiceShortcut(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
                    BubuServiceShortcut(stringResource(R.string.glass_service_business), "photo_tile_bag", actions.onBusiness, Modifier.weight(1f))
                }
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

private fun Modifier.pressTap(onClick: () -> Unit): Modifier = this.then(Modifier)
