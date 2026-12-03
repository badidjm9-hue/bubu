package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuGradient
import dz.kherja.app.ui.glass.BubuGreetingHeader
import dz.kherja.app.ui.glass.BubuHeroCard
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuSearchBar
import dz.kherja.app.ui.glass.BubuSpace
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.SectionHeader
import dz.kherja.app.ui.glass.ServiceTile
import dz.kherja.app.ui.glass.Text

/**
 * P13 — Passenger Home (reference: phone 4, top row).
 *
 * STATELESS content: the wiring layer (PassengerHomeScreen in PassengerFlow.kt) supplies the user's name,
 * the unread count and the navigation lambdas, so this renders identically in the app and in Paparazzi.
 */
data class PassengerHomeState(
    val greeting: String,
    val userName: String,
    val unreadNotifications: Int = 0,
)

data class PassengerHomeActions(
    val onBell: () -> Unit = {},
    val onAvatar: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onBookRide: () -> Unit = {},
    val onRides: () -> Unit = {},
    val onDelivery: () -> Unit = {},
    val onParcels: () -> Unit = {},
    val onBusiness: () -> Unit = {},
    val onSeeAllServices: () -> Unit = {},
)

@Composable
fun PassengerHomeContent(state: PassengerHomeState, actions: PassengerHomeActions, bottomInset: Dp = 104.dp) {
    BubuBackground {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                BubuGreetingHeader(
                    greeting = state.greeting, name = state.userName, notifications = state.unreadNotifications,
                    onBell = actions.onBell, onAvatar = actions.onAvatar
                )
            }
            item {
                // The pill is a launcher for the booking flow (read-only here, like the reference).
                Box(Modifier.padding(horizontal = BubuSpace.Screen)) {
                    BubuSearchBar(value = "", onValueChange = {}, placeholder = stringResource(R.string.glass_search_placeholder))
                    Box(Modifier.matchParentSize().clickable(onClick = actions.onSearch))
                }
            }
            item {
                BubuHeroCard(
                    title = stringResource(R.string.glass_home_hero_title),
                    subtitle = stringResource(R.string.glass_home_hero_sub),
                    ctaText = stringResource(R.string.home_book_ride), onCta = actions.onBookRide,
                    modifier = Modifier.padding(horizontal = BubuSpace.Screen),
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = BubuSpace.Screen), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ServiceTile(stringResource(R.string.glass_service_rides), "photo_tile_car", actions.onRides, Modifier.weight(1f))
                    ServiceTile(stringResource(R.string.glass_service_delivery), "photo_tile_scooter", actions.onDelivery, Modifier.weight(1f))
                    ServiceTile(stringResource(R.string.glass_service_parcels), "photo_tile_parcel", actions.onParcels, Modifier.weight(1f))
                    ServiceTile(stringResource(R.string.glass_service_business), "photo_tile_bag", actions.onBusiness, Modifier.weight(1f))
                }
            }
            item {
                SectionHeader(
                    stringResource(R.string.glass_popular_services), Modifier.padding(horizontal = BubuSpace.Screen),
                    actionText = stringResource(R.string.glass_see_all), onAction = actions.onSeeAllServices
                )
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = BubuSpace.Screen), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PopularServiceCard(
                        word = stringResource(R.string.glass_service_rides), caption = stringResource(R.string.glass_popular_rides_caption),
                        illustration = "photo_tile_car", onClick = actions.onRides, modifier = Modifier.weight(1f)
                    )
                    PopularServiceCard(
                        word = stringResource(R.string.glass_service_delivery), caption = stringResource(R.string.glass_popular_delivery_caption),
                        illustration = "photo_tile_scooter", onClick = actions.onDelivery, modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** Reference "BUBU Rides — From … (+)" card: art chip with a pin, brand-coloured title, caption, blue circular add. */
@Composable
fun PopularServiceCard(word: String, caption: String, illustration: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassCard(modifier, onClick = onClick, contentPadding = 12.dp) {
        Box(Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuGradient.heroCard())) {
            BubuIllustration(illustration, Modifier.fillMaxSize(), androidx.compose.ui.layout.ContentScale.Crop)
            Box(
                Modifier.padding(8.dp).size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.9f)),
                contentAlignment = Alignment.Center
            ) { BubuIcon("map_pin", size = 16.dp) }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                androidx.compose.material3.Text(brandTitle("BUBU", word), maxLines = 1)
                Text(caption, style = BubuType.bodySm, maxLines = 2)
            }
            Box(Modifier.size(34.dp).clip(CircleShape).background(BubuGradient.primary()), contentAlignment = Alignment.Center) {
                BubuIcon("plus", size = 18.dp, tint = Color.White)
            }
        }
    }
}

@Composable
private fun brandTitle(brand: String, word: String): AnnotatedString {
    val burgundy = BubuType.label.toSpanStyle().copy(color = BubuColor.Burgundy)
    val navy = BubuType.label.toSpanStyle().copy(color = BubuColor.Navy)
    return buildAnnotatedString {
        withStyle(burgundy) { append(brand) }
        append(" ")
        withStyle(navy) { append(word) }
    }
}
