@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuChoiceChip
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuDivider
import dz.kherja.app.ui.glass.BubuDriverCard
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuInfoRow
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuMapSheetLayout
import dz.kherja.app.ui.glass.BubuMapView
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuPage
import dz.kherja.app.ui.glass.BubuRouteCard
import dz.kherja.app.ui.glass.BubuRouteProgress
import dz.kherja.app.ui.glass.BubuSearchBar
import dz.kherja.app.ui.glass.BubuSpace
import dz.kherja.app.ui.glass.BubuStarRating
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuStepper
import dz.kherja.app.ui.glass.BubuTextButton
import dz.kherja.app.ui.glass.BubuTextField
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.ErrorState
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.GlassIconTile
import dz.kherja.app.ui.glass.GlassListRow
import dz.kherja.app.ui.glass.GlassOptionCard
import dz.kherja.app.ui.glass.SectionHeader
import dz.kherja.app.ui.glass.SkeletonCard
import dz.kherja.app.ui.glass.StatusBadge
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuLang
import dz.kherja.app.ui.glass.bubuDeblur
import dz.kherja.app.ui.glass.money

// ============================================================================ shared small pieces
@Composable
fun OfflineStrip(offline: Boolean, modifier: Modifier = Modifier) {
    if (offline) BubuNoticeBanner(stringResource(R.string.gp_offline_banner), BubuStatus.Warning, modifier, icon = "offline")
}

@Composable
fun vehicleLabel(type: VehicleType): String =
    stringResource(if (type == VehicleType.CAR) R.string.gp_vehicle_car else R.string.gp_vehicle_moto)

fun vehicleIllustration(type: VehicleType): String = if (type == VehicleType.CAR) "photo_tile_car" else "photo_tile_scooter"

/** A selectable place row (saved address, popular place or recent). */
data class PlaceItem(val id: String, val title: String, val address: String, val icon: String = "map_pin")

// ============================================================================ shared ride types (the request screens live in RideRequestGlass.kt)
enum class LocationKind { PICKUP, DESTINATION }

data class RouteSummary(val pickup: String, val dropoff: String, val distanceKm: Double? = null, val durationMin: Int? = null)

// ============================================================================ P21 / P22 / P23 — searching + multi-driver offers (extrapolated: closest = p20 / p49 cards)
enum class SearchPhase { SEARCHING, OFFERS, PENDING_SYNC, SYNC_FAILED, NO_DRIVER, ACCEPTING }

/**
 * One driver's negotiation thread. A passenger can hold SEVERAL of these at once and answer each independently.
 * [lastActor] = who made the current price ("driver" | "passenger"); [status] = pending | accepted | rejected | expired | withdrawn.
 */
data class OfferItem(
    val id: String, val priceDzd: Double, val isCounter: Boolean,
    val driverName: String? = null, val rating: Double? = null, val vehicle: String? = null,
    val lastActor: String = "driver", val status: String = "pending", val expiresInSeconds: Int? = null, val busy: Boolean = false, val etaMinutes: Int? = null,
)

data class RideSearchUiState(
    val phase: SearchPhase = SearchPhase.SEARCHING, val route: RouteSummary, val vehicle: VehicleType = VehicleType.CAR,
    val proposedDzd: Double = 0.0, val offers: List<OfferItem> = emptyList(), val offline: Boolean = false, val messageKey: String? = null,
    val estimateDzd: Double? = null, val counterFor: OfferItem? = null, val counterDzd: Double = 0.0,
    /** The request asked for a woman driver: badge on the request and on the offers list. */
    val womenPreferred: Boolean = false,
    /** The server refused the women-driver option (live or on replay from the outbox): say that instead of the generic failure. */
    val womenRefused: Boolean = false,
)
data class RideSearchActions(
    val onBack: () -> Unit = {}, val onCancel: () -> Unit = {}, val onOpenOffer: (OfferItem) -> Unit = {}, val onAccept: (OfferItem) -> Unit = {},
    val onDecline: (OfferItem) -> Unit = {}, val onRaise: () -> Unit = {}, val onRetry: () -> Unit = {},
    val onCounter: (OfferItem) -> Unit = {}, val onCounterMinus: () -> Unit = {}, val onCounterPlus: () -> Unit = {}, val onCounterSend: () -> Unit = {}, val onCounterDismiss: () -> Unit = {},
)

/** mm:ss countdown text for an offer expiry. */
fun offerCountdown(seconds: Int): String = "%d:%02d".format(seconds.coerceAtLeast(0) / 60, seconds.coerceAtLeast(0) % 60)

@Composable
fun RideSearchContent(state: RideSearchUiState, actions: RideSearchActions) {
    BubuPage(
        stringResource(R.string.gp_search_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = { BubuButton(stringResource(R.string.gp_cancel_ride), actions.onCancel, style = BubuButtonStyle.Destructive, height = 56.dp, leadingIcon = "close") }
    ) {
        RideStepsBar(2)
        OfflineStrip(state.offline)
        when (state.phase) {
            SearchPhase.SYNC_FAILED -> ErrorState(stringResource(R.string.gp_request_failed), body = stringResource(if (state.womenRefused) R.string.wd_not_allowed else R.string.gp_request_failed_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
            SearchPhase.NO_DRIVER -> ErrorState(stringResource(R.string.gp_no_driver), body = stringResource(R.string.gp_no_driver_body), retryText = stringResource(R.string.gp_try_again), onRetry = actions.onRetry)
            else -> {
                val hasOffers = state.phase == SearchPhase.OFFERS || state.phase == SearchPhase.ACCEPTING
                if (!hasOffers) {
                    if (dz.kherja.app.ui.glass.BubuThemeMode.pop) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        dz.kherja.app.ui.glass.BubuBot(dz.kherja.app.ui.glass.BotMood.Search, size = 200.dp)
                    } else RadarHero(state.vehicle, active = state.phase != SearchPhase.PENDING_SYNC)
                }
                Text(
                    stringResource(when (state.phase) { SearchPhase.PENDING_SYNC -> R.string.gp_search_pending; SearchPhase.OFFERS, SearchPhase.ACCEPTING -> R.string.gp_search_offers; else -> R.string.gp_search_looking }),
                    style = BubuType.heading, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(if (state.phase == SearchPhase.PENDING_SYNC) R.string.gp_search_pending_body else R.string.gp_search_body),
                    style = BubuType.bodySm, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                GlassCard(Modifier.fillMaxWidth()) {
                    BubuRouteCard(state.route.pickup, state.route.dropoff)
                    BubuDivider()
                    BubuInfoRow(stringResource(R.string.gp_your_offer), money(state.proposedDzd), emphasize = true)
                    if (state.womenPreferred) WomenBadge(modifier = Modifier.padding(top = 6.dp))
                }
                if (hasOffers) SlideUpOnEnter {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (state.womenPreferred) WomenBadge(offers = true)
                        SectionHeader(pluralStringResource(R.plurals.gs_driver_offers, state.offers.size, state.offers.size))
                        // Each driver's card enters on arrival (reference `enter`, once per offer id).
                        state.offers.forEachIndexed { i, o -> androidx.compose.runtime.key(o.id) { AuthEnter(i) { OfferCard(o, state.proposedDzd, state.phase == SearchPhase.ACCEPTING, actions) } } }
                    }
                }
                if (state.messageKey != null) BubuInlineError(stringResource(R.string.error_generic))
            }
        }
    }
    val cf = state.counterFor
    if (cf != null) dz.kherja.app.ui.glass.BubuBottomSheet(actions.onCounterDismiss) { CounterSheetBody(cf, state, actions) }
}

/** Body of the per-driver counter sheet (kept separate so it can be rendered without a Dialog window in screenshots). */
@Composable
fun CounterSheetBody(cf: OfferItem, state: RideSearchUiState, actions: RideSearchActions) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.gs_counter_sheet_title, cf.driverName ?: stringResource(R.string.gp_driver)), style = BubuType.heading)
        Text(stringResource(R.string.gs_counter_sheet_sub, money(cf.priceDzd)), style = BubuType.body.copy(color = BubuColor.TextSecondary))
        BubuStepper(
            money(state.counterDzd), actions.onCounterMinus, actions.onCounterPlus,
            canMinus = FareStepper.canDecrease(state.counterDzd, state.proposedDzd), canPlus = FareStepper.canIncrease(state.counterDzd, state.proposedDzd),
            minusDescription = stringResource(R.string.gp_fare_decrease), plusDescription = stringResource(R.string.gp_fare_increase),
        )
        BubuButton(stringResource(R.string.gs_counter_send, money(state.counterDzd)), actions.onCounterSend, style = BubuButtonStyle.Burgundy, loading = cf.busy)
    }
}

/**
 * Waiting hero: the vehicle photo with two soft rings that expand and fade (a calm "searching" pulse). Purpose = tell the
 * passenger the request is alive. Reduce Motion (system or app setting) → the rings are drawn still; nothing loops.
 */
@Composable
private fun RadarHero(vehicle: VehicleType, active: Boolean) {
    val reduced = dz.kherja.app.ui.glass.motion.bubuMotion().reduced
    val animate = active && !reduced
    val p = if (animate) {
        val t = rememberInfiniteTransition(label = "radar")
        val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "p"); v
    } else 0.35f
    Box(Modifier.fillMaxWidth().height(170.dp), contentAlignment = Alignment.Center) {
        if (active) for (k in 0..1) {
            val q = (p + k * 0.5f) % 1f
            Box(Modifier.size((90 + 100 * q).dp).alpha(0.35f * (1f - q)).border(2.dp, BubuColor.Blue, CircleShape))
        }
        Box(Modifier.size(112.dp).clip(CircleShape).background(BubuColor.Card.copy(alpha = 0.9f)).border(1.dp, BubuColor.Hairline, CircleShape), contentAlignment = Alignment.Center) {
            BubuIllustration(vehicleIllustration(vehicle), Modifier.size(86.dp).clip(CircleShape), androidx.compose.ui.layout.ContentScale.Crop)
        }
    }
}

/**
 * One driver's offer card — plain and calm: who, which car, the price (and how it compares with yours), ONE big Accept.
 * "Suggest another price" and "No thanks" are quiet secondary links. Nothing here is invented: name, rating, vehicle, price
 * and expiry all come from the negotiation thread (the server sends no ETA, so none is shown).
 */
@Composable
fun OfferCard(o: OfferItem, proposed: Double, busy: Boolean, actions: RideSearchActions) {
    val waitingForDriver = o.lastActor == "passenger"
    val open = o.status == "pending" && !busy && !o.busy
    val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
    // Closed / expired / rejected threads dim (state token) and their actions collapse (surface-exit).
    val dim by androidx.compose.animation.core.animateFloatAsState(if (o.status == "pending" || o.status == "accepted") 1f else 0.6f, motion.state(), label = "offerDim")
    val name = o.driverName ?: stringResource(R.string.gp_driver)
    GlassCard(Modifier.fillMaxWidth().graphicsLayer { alpha = dim }, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            dz.kherja.app.ui.glass.BubuAvatar(name, size = 52.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = BubuType.section, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (o.rating != null && o.rating > 0) { BubuIcon("star", size = 14.dp, tint = BubuColor.Star, filled = true); Text(o.rating.toString().take(3), style = BubuType.bodySm) }
                    if (o.vehicle != null) Text(if (o.rating != null && o.rating > 0) "· " + o.vehicle else o.vehicle, style = BubuType.bodySm, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (o.etaMinutes != null) Text(stringResource(R.string.gp_eta_away, o.etaMinutes), style = BubuType.caption, maxLines = 1)
            }
            // Price changes (counter-offers) roll like an odometer.
            dz.kherja.app.ui.glass.motion.AnimatedAmount(o.priceDzd, money(o.priceDzd), BubuType.price.copy(fontSize = 24.sp, color = BubuColor.Navy))
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            dz.kherja.app.ui.glass.motion.BubuStateContent(o.status to waitingForDriver, label = "offerStatus") { _ -> when (o.status) {
                "accepted" -> StatusBadge(stringResource(R.string.gs_offer_status_accepted), BubuStatus.Success)
                "rejected" -> StatusBadge(stringResource(R.string.gs_offer_status_rejected), BubuStatus.Danger)
                "expired" -> StatusBadge(stringResource(R.string.gs_offer_status_expired), BubuStatus.Neutral)
                "withdrawn" -> StatusBadge(stringResource(R.string.gs_offer_status_withdrawn), BubuStatus.Neutral)
                "closed_other" -> StatusBadge(stringResource(R.string.gs_offer_status_closed_other), BubuStatus.Neutral)
                else -> {
                    val diff = o.priceDzd - proposed
                    StatusBadge(
                        when {
                            waitingForDriver -> stringResource(R.string.gs_offer_waiting_driver)
                            diff == 0.0 -> stringResource(R.string.rq_offer_same)
                            diff > 0 -> stringResource(R.string.rq_offer_more, money(diff))
                            else -> stringResource(R.string.rq_offer_less, money(-diff))
                        },
                        when { waitingForDriver -> BubuStatus.Warning; diff <= 0.0 -> BubuStatus.Success; else -> BubuStatus.Info }
                    )
                }
            } }
            if (o.expiresInSeconds != null && o.status == "pending") Text(stringResource(R.string.gs_offer_expires, offerCountdown(o.expiresInSeconds)), style = BubuType.caption)
        }
        androidx.compose.animation.AnimatedVisibility(o.status == "pending", enter = motion.expandEnter(), exit = motion.collapseExit()) {
          Column {
            Spacer(Modifier.height(12.dp))
            // ONE obvious action. While the driver still has to answer our counter, the card says so instead of showing a dead button.
            if (!waitingForDriver) BubuButton(stringResource(R.string.rq_accept_for, money(o.priceDzd)), { actions.onAccept(o) }, height = 56.dp, enabled = open, loading = busy || o.busy)
            else Text(stringResource(R.string.rq_offer_wait_note), style = BubuType.bodySm, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                if (!waitingForDriver) dz.kherja.app.ui.glass.BubuTextButton(stringResource(R.string.rq_offer_other_price), { if (open) actions.onCounter(o) }, Modifier.defaultMinSize(minHeight = 48.dp))
                dz.kherja.app.ui.glass.BubuTextButton(stringResource(R.string.rq_offer_no_thanks), { if (open) actions.onDecline(o) }, Modifier.defaultMinSize(minHeight = 48.dp), color = BubuColor.TextSecondary)
            }
          }
        }
    }
}

// P23 — response screen for one offer
data class CounterOfferUiState(val offer: OfferItem, val proposedDzd: Double, val route: RouteSummary, val busy: Boolean = false, val error: Boolean = false)
data class CounterOfferActions(val onBack: () -> Unit = {}, val onAccept: () -> Unit = {}, val onDecline: () -> Unit = {})

@Composable
fun CounterOfferResponseContent(state: CounterOfferUiState, actions: CounterOfferActions) {
    BubuPage(
        stringResource(R.string.gp_counter_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            BubuButton(stringResource(R.string.gp_accept_fare, money(state.offer.priceDzd)), actions.onAccept, loading = state.busy)
            BubuButton(stringResource(R.string.gp_decline), actions.onDecline, style = BubuButtonStyle.Destructive, height = 50.dp, enabled = !state.busy)
        }
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                dz.kherja.app.ui.glass.BubuAvatar(state.offer.driverName ?: stringResource(R.string.gp_driver), size = 56.dp)
                Column {
                    Text(state.offer.driverName ?: stringResource(R.string.gp_driver_proposes), style = BubuType.bodySm)
                    Text(money(state.offer.priceDzd), style = BubuType.price)
                }
            }
            BubuDivider(Modifier.padding(vertical = 10.dp))
            BubuInfoRow(stringResource(R.string.gp_your_offer), money(state.proposedDzd))
            val diff = state.offer.priceDzd - state.proposedDzd
            BubuInfoRow(stringResource(R.string.gp_difference), (if (diff > 0) "+" else "") + money(diff), valueColor = if (diff > 0) BubuColor.Burgundy else BubuColor.Success)
        }
        GlassCard(Modifier.fillMaxWidth()) { BubuRouteCard(state.route.pickup, state.route.dropoff) }
        Text(stringResource(R.string.gp_counter_note), style = BubuType.caption)
        if (state.error) BubuInlineError(stringResource(R.string.error_generic))
    }
}

// ============================================================================ P24–P28 — driver found → completed
enum class TripPhase { FOUND, APPROACHING, ARRIVED, STARTED, COMPLETED, CANCELLED }

data class DriverInfo(val name: String, val rating: Double? = null, val trips: Int = 0, val vehicle: String? = null, val plate: String? = null, val phone: String? = null)

data class ActiveTripUiState(
    val phase: TripPhase, val driver: DriverInfo?, val pickup: String, val dropoff: String, val etaMinutes: Int? = null,
    val fareDzd: Double, val progress: Float = 0f, val vehicle: VehicleType = VehicleType.CAR,
    val payingCash: Boolean = false, val paymentError: Boolean = false, val paymentConfirmed: Boolean = false,
    val offline: Boolean = false, val loading: Boolean = false, val cancelReason: String? = null,
    val distanceKm: Double? = null, val durationMin: Int? = null,
)
data class ActiveTripActions(
    val onBack: () -> Unit = {}, val onSupport: () -> Unit = {}, val onCall: () -> Unit = {}, val onMessage: () -> Unit = {}, val onShare: () -> Unit = {},
    val onCancel: () -> Unit = {}, val onConfirmCash: () -> Unit = {}, val onRate: () -> Unit = {}, val onHome: () -> Unit = {}, val onRetry: () -> Unit = {},
    val onReceipt: () -> Unit = {},
    /** Red SOS chip (CONTRACTS_V2 §2) while the trip is live; null hides it. */
    val onSos: (() -> Unit)? = null,
)

@Composable
fun ActiveTripContent(state: ActiveTripUiState, actions: ActiveTripActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    if (state.phase == TripPhase.COMPLETED && !state.loading) { RideCompletedContent(state, actions); return }
    val title = stringResource(
        when (state.phase) {
            TripPhase.FOUND -> R.string.gp_trip_found; TripPhase.APPROACHING -> R.string.gp_trip_on_way; TripPhase.ARRIVED -> R.string.gp_trip_arrived
            TripPhase.STARTED -> R.string.gp_trip_started; TripPhase.COMPLETED -> R.string.gp_trip_completed; TripPhase.CANCELLED -> R.string.gp_trip_cancelled
        }
    )
    BubuBackground {
        Column(Modifier.fillMaxSize()) {
            // top: support button + status pill (reference "Your Ride is on the way")
            Row(
                Modifier.fillMaxWidth().padding(horizontal = BubuSpace.Screen).padding(top = 8.dp).statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val live = state.phase != TripPhase.COMPLETED && state.phase != TripPhase.CANCELLED
                if (actions.onSos != null && live) dz.kherja.app.ui.screens.safety.SosChip(actions.onSos) else Spacer(Modifier.size(44.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Box(Modifier.clip(RoundedCornerShape(999.dp)).background(BubuColor.Card.copy(alpha = 0.85f)).border(1.dp, BubuColor.Hairline, RoundedCornerShape(999.dp)).padding(horizontal = 18.dp, vertical = 10.dp)) {
                        dz.kherja.app.ui.glass.motion.BubuStateContent(title, label = "tripPhase") { t -> Text(t, style = BubuType.label.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                dz.kherja.app.ui.glass.GlassIconButton("support", actions.onSupport, contentDescription = stringResource(R.string.gp_support))
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().bubuDeblur(state.loading).verticalScroll(rememberScrollState()).padding(horizontal = BubuSpace.Screen).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OfflineStrip(state.offline)
                when (state.phase) {
                    TripPhase.STARTED -> Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(28.dp))) {
                        BubuMapView(Modifier.fillMaxSize(), progress = state.progress, previewChip = stringResource(R.string.gp_map_preview), liveMap = liveMap)
                    }
                    TripPhase.COMPLETED -> BubuIllustration("success_burst", Modifier.fillMaxWidth().height(170.dp))
                    TripPhase.CANCELLED -> BubuIllustration("error_cloud", Modifier.fillMaxWidth().height(150.dp))
                    else -> BubuIllustration(if (state.vehicle == VehicleType.CAR) "photo_car_road" else "photo_tile_scooter", Modifier.fillMaxWidth().aspectRatio(if (state.vehicle == VehicleType.CAR) 912f / 356f else 1.6f).clip(RoundedCornerShape(24.dp)), androidx.compose.ui.layout.ContentScale.Crop)
                }
                if (state.driver != null && state.phase != TripPhase.CANCELLED) {
                    val d = state.driver
                    SlideUpOnEnter { BubuDriverCard(
                        d.name, listOfNotNull(d.vehicle, d.plate).joinToString(" · ").ifBlank { null },
                        ratingText = d.rating?.takeIf { it > 0 }?.let { r -> stringResource(R.string.gp_rating_trips, r.toString().take(3), d.trips) },
                        onCall = if (d.phone != null && state.phase != TripPhase.COMPLETED) actions.onCall else null,
                        onMessage = if (d.phone != null && state.phase != TripPhase.COMPLETED) actions.onMessage else null,
                        callDescription = stringResource(R.string.gp_call_driver), messageDescription = stringResource(R.string.gp_message_driver),
                    ) }
                }
                when (state.phase) {
                    TripPhase.FOUND, TripPhase.APPROACHING, TripPhase.ARRIVED, TripPhase.STARTED -> {
                        if (state.phase == TripPhase.ARRIVED) {
                            Text(stringResource(R.string.gp_trip_arrived_body), style = BubuType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        } else {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(if (state.phase == TripPhase.STARTED) R.string.gp_trip_remaining else R.string.gp_trip_arriving_in), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary))
                                Text(
                                    state.etaMinutes?.let { stringResource(R.string.gp_minutes_long, it) } ?: stringResource(R.string.gp_dash),
                                    style = BubuType.display
                                )
                            }
                        }
                        BubuRouteProgress(state.progress)
                        Text(state.dropoff, style = BubuType.section, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        GlassCard(Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                            BubuInfoRow(stringResource(R.string.gp_agreed_fare), money(state.fareDzd), emphasize = true)
                            BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                        }
                        BubuButton(stringResource(R.string.gp_share_ride), actions.onShare, leadingIcon = "share")
                        if (state.phase != TripPhase.STARTED) BubuTextButton(stringResource(R.string.gp_cancel_ride), actions.onCancel, color = BubuColor.Burgundy, modifier = Modifier.fillMaxWidth())
                    }
                    TripPhase.COMPLETED -> {
                        Text(stringResource(R.string.gp_trip_completed_body, state.dropoff), style = BubuType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        GlassCard(Modifier.fillMaxWidth()) {
                            BubuInfoRow(stringResource(R.string.gp_total_to_pay), money(state.fareDzd), emphasize = true)
                            BubuInfoRow(stringResource(R.string.gp_payment), stringResource(R.string.gp_pay_cash))
                        }
                        if (state.paymentConfirmed) {
                            BubuNoticeBanner(stringResource(R.string.gp_cash_confirmed), BubuStatus.Success, icon = "payment_confirmed")
                            BubuButton(stringResource(R.string.gp_rate_driver), actions.onRate, trailingIcon = "chevron_right")
                        } else {
                            BubuNoticeBanner(stringResource(R.string.gp_cash_note), BubuStatus.Info, icon = "cash")
                            if (state.paymentError) BubuInlineError(stringResource(R.string.gp_cash_failed))
                            BubuButton(stringResource(R.string.gp_confirm_cash), actions.onConfirmCash, loading = state.payingCash, enabled = !state.offline)
                        }
                    }
                    TripPhase.CANCELLED -> {
                        Text(stringResource(R.string.gp_trip_cancelled), style = BubuType.heading, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Text(state.cancelReason ?: stringResource(R.string.gp_trip_cancelled_body), style = BubuType.body, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        BubuButton(stringResource(R.string.gp_back_home), actions.onHome)
                    }
                }
            }
        }
    }
}


// ============================================================================ P28 — ride completed (Stitch p28_ride_completed)
@Composable
fun RideCompletedContent(state: ActiveTripUiState, actions: ActiveTripActions) {
    val lang = bubuLang()
    StitchPage(
        footer = {
            if (state.paymentConfirmed) {
                BubuButton(stringResource(R.string.gp_rate_driver), actions.onRate)
                BubuButton(stringResource(R.string.gs_view_receipt), actions.onReceipt, style = BubuButtonStyle.Glass)
            } else {
                if (state.paymentError) BubuInlineError(stringResource(R.string.gp_cash_failed))
                BubuButton(stringResource(R.string.gp_confirm_cash), actions.onConfirmCash, loading = state.payingCash, enabled = !state.offline)
            }
        },
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (dz.kherja.app.ui.glass.BubuThemeMode.pop) Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                dz.kherja.app.ui.glass.BubuBot(dz.kherja.app.ui.glass.BotMood.Happy, size = 160.dp)
                dz.kherja.app.ui.glass.BubuConfetti(Modifier.matchParentSize(), key = state.paymentConfirmed)
            } else Box(Modifier.size(64.dp).clip(CircleShape).background(BubuColor.SuccessSoft), contentAlignment = Alignment.Center) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(BubuColor.OnSuccessSoft), contentAlignment = Alignment.Center) { BubuIcon("check", size = 24.dp, tint = Color.White) }
            }
            Text(stringResource(R.string.gs_arrived_title), style = BubuType.title, textAlign = TextAlign.Center)
            Text(stringResource(R.string.gs_arrived_sub), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(stringResource(R.string.gs_final_fare), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary))
                    Text(money(state.fareDzd), style = BubuType.title.copy(fontSize = 32.sp, lineHeight = 38.sp))
                }
                StitchPill(stringResource(if (state.paymentConfirmed) R.string.gs_cash_paid else R.string.gs_cash_due), BubuColor.LightBlue, BubuColor.OnLightBlue, icon = "payments")
            }
            BubuDivider(Modifier.padding(vertical = 14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.size(10.dp).clip(CircleShape).background(BubuColor.Blue)); Text(state.pickup, style = BubuType.body, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.size(10.dp).clip(CircleShape).background(BubuColor.Burgundy)); Text(state.dropoff, style = BubuType.body, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            if (state.distanceKm != null || state.durationMin != null) {
                BubuDivider(Modifier.padding(vertical = 14.dp))
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.gp_distance), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary)); Text(state.distanceKm?.let { dz.kherja.app.ui.glass.BubuFormat.distanceKm(it, lang) } ?: stringResource(R.string.gp_dash), style = BubuType.bodyLg) }
                    Column(Modifier.weight(1f)) { Text(stringResource(R.string.gs_duration), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary)); Text(state.durationMin?.let { stringResource(R.string.gp_minutes_short, it) } ?: stringResource(R.string.gp_dash), style = BubuType.bodyLg) }
                }
            }
        }
        if (!state.paymentConfirmed) Text(stringResource(R.string.gp_cash_note), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

// ============================================================================ P29 — rating
data class RatingUiState(
    val driverName: String, val stars: Int = 5, val tags: List<String> = emptyList(), val selectedTags: Set<String> = emptySet(),
    val comment: String = "", val submitting: Boolean = false, val errorKey: String? = null, val submitted: Boolean = false,
    val subtitle: String? = null,
)
data class RatingActions(
    val onStars: (Int) -> Unit = {}, val onTag: (String) -> Unit = {}, val onComment: (String) -> Unit = {}, val onSubmit: () -> Unit = {},
    val onSkip: () -> Unit = {}, val onDone: () -> Unit = {},
)

@Composable
fun RideRatingContent(state: RatingUiState, actions: RatingActions) {
    if (state.submitted) {
        StitchPage(footer = { BubuButton(stringResource(R.string.gp_receipt_view), actions.onDone) }) {
            dz.kherja.app.ui.glass.SuccessState(stringResource(R.string.gp_rating_thanks), body = stringResource(R.string.gp_rating_thanks_body))
        }
        return
    }
    // Stitch p29: Skip pill (start) · title · centred card (avatar, "How was X?", stars, tag chips, comment) · Submit Rating
    StitchPage(
        header = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.pressScale(actions.onSkip).clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Card.copy(alpha = 0.85f)).border(1.dp, BubuColor.Hairline, RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.gp_skip), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary))
                }
                Text(stringResource(R.string.gp_rating_title), style = BubuType.section, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(60.dp))
            }
        },
        footer = { BubuButton(stringResource(R.string.gp_rating_submit), actions.onSubmit, loading = state.submitting, enabled = state.stars in 1..5) },
    ) {
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                dz.kherja.app.ui.glass.BubuAvatar(state.driverName, size = 64.dp)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.gs_rating_how, state.driverName), style = BubuType.section.copy(fontSize = 20.sp), textAlign = TextAlign.Center)
                    if (state.subtitle != null) Text(state.subtitle, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                }
                BubuStarRating(state.stars, actions.onStars, size = 40.dp, starDescription = { stringResource(R.string.gp_rate_n_stars, it) })
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.tags.forEach { t ->
                        val sel = t in state.selectedTags
                        Text(t, style = BubuType.label.copy(color = if (sel) Color.White else BubuColor.OnLightBlue),
                            modifier = Modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(if (sel) BubuColor.Blue else BubuColor.LightBlue).pressScale({ actions.onTag(t) }).padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                BubuTextField(state.comment, actions.onComment, placeholder = stringResource(R.string.gp_rating_comment), singleLine = false, minHeight = 80.dp)
                if (state.errorKey != null) BubuInlineError(stringResource(when (state.errorKey) {
                    "rating_no_trip" -> R.string.gp_rating_no_trip
                    "rating_queued" -> R.string.gp_rating_queued
                    "rating_already" -> R.string.gp_rating_already
                    else -> R.string.error_generic
                }))
            }
        }
    }
}

// ============================================================================ P30 — receipt
data class ReceiptUiState(
    val loading: Boolean = false, val error: Boolean = false, val notAvailable: Boolean = false,
    val receiptNumber: String? = null, val date: String? = null, val pickup: String = "", val dropoff: String = "",
    val driverName: String? = null, val vehicle: String? = null, val fareDzd: Double = 0.0, val paymentStatusPaid: Boolean = false,
    val distanceKm: Double? = null, val durationMin: Int? = null,
)
data class ReceiptActions(val onBack: () -> Unit = {}, val onShare: () -> Unit = {}, val onDone: () -> Unit = {}, val onRetry: () -> Unit = {}, val onSupport: () -> Unit = {})

@Composable
fun RideReceiptContent(state: ReceiptUiState, actions: ReceiptActions) {
    // Stitch p30: back + centred title · card (mono #id + date + status pill, route, key/value rows, Total Paid) · Back to Home
    StitchPage(
        header = { StitchHeader(actions.onBack, stringResource(R.string.gp_back), title = stringResource(R.string.gp_receipt_title), endIcon = if (!state.loading && !state.error && !state.notAvailable) "share" else null, onEnd = actions.onShare, endDescription = stringResource(R.string.gp_receipt_share)) },
        footer = { BubuButton(stringResource(R.string.gs_back_home), actions.onDone) },
    ) {
        Reveal(state.loading) {
          when {
              state.loading -> { SkeletonCard(lines = 4); SkeletonCard(lines = 3) }
              state.error -> ErrorState(stringResource(R.string.gp_receipt_error), body = stringResource(R.string.gp_receipt_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
              state.notAvailable -> dz.kherja.app.ui.glass.EmptyState(stringResource(R.string.gp_receipt_none), body = stringResource(R.string.gp_receipt_none_body), illustration = "document_stack")
              else -> {
                  GlassCard(Modifier.fillMaxWidth(), contentPadding = 24.dp) {
                      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
                          Column(Modifier.weight(1f)) {
                              Text("#" + (state.receiptNumber ?: stringResource(R.string.gp_dash)), style = BubuType.mono.copy(color = BubuColor.Blue, fontSize = 18.sp))
                              if (state.date != null) Text(state.date, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
                          }
                          StatusBadge(stringResource(if (state.paymentStatusPaid) R.string.gs_completed else R.string.gp_status_pending), if (state.paymentStatusPaid) BubuStatus.Success else BubuStatus.Warning)
                      }
                      BubuDivider(Modifier.padding(vertical = 14.dp))
                      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.size(10.dp).clip(CircleShape).background(BubuColor.Blue)); Text(state.pickup, style = BubuType.body, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Box(Modifier.size(10.dp).clip(CircleShape).background(BubuColor.Burgundy)); Text(state.dropoff, style = BubuType.body, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                      }
                      BubuDivider(Modifier.padding(vertical = 14.dp))
                      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                          if (state.driverName != null) ReceiptRow(stringResource(R.string.gp_driver), state.driverName)
                          if (state.vehicle != null) ReceiptRow(stringResource(R.string.gp_vehicle), state.vehicle)
                          if (state.distanceKm != null) ReceiptRow(stringResource(R.string.gp_distance), dz.kherja.app.ui.glass.BubuFormat.distanceKm(state.distanceKm, bubuLang()))
                          ReceiptRow(stringResource(R.string.gs_payment_method), stringResource(R.string.gs_cash))
                      }
                      BubuDivider(Modifier.padding(vertical = 14.dp))
                      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                          Text(stringResource(R.string.gs_total_paid), style = BubuType.section)
                          Text(money(state.fareDzd), style = BubuType.heading.copy(color = BubuColor.Blue))
                      }
                  }
                  BubuTextButton(stringResource(R.string.gp_report_problem), actions.onSupport, modifier = Modifier.fillMaxWidth())
              }
          }
        }
    }
}

@Composable
private fun ReceiptRow(k: String, v: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(k, style = BubuType.body.copy(color = BubuColor.TextSecondary)); Text(v, style = BubuType.label, textAlign = TextAlign.End, modifier = Modifier.padding(start = 12.dp))
    }
}

// ============================================================================ P31 — cancel ride
data class CancelRideUiState(val reasons: List<Pair<String, String>>, val selected: String? = null, val busy: Boolean = false, val showFeeNote: Boolean = false)
data class CancelRideActions(val onBack: () -> Unit = {}, val onSelect: (String) -> Unit = {}, val onConfirm: () -> Unit = {}, val onKeep: () -> Unit = {})

@Composable
fun CancelRideContent(state: CancelRideUiState, actions: CancelRideActions) {
    BubuPage(
        stringResource(R.string.gp_cancel_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back), subtitle = stringResource(R.string.gp_cancel_sub),
        footer = {
            BubuButton(stringResource(R.string.gp_cancel_confirm), actions.onConfirm, style = BubuButtonStyle.Burgundy, enabled = state.selected != null, loading = state.busy)
            BubuButton(stringResource(R.string.gp_cancel_keep), actions.onKeep, style = BubuButtonStyle.Glass, height = 50.dp, enabled = !state.busy)
        }
    ) {
        state.reasons.forEach { (key, label) ->
            GlassOptionCard(selected = state.selected == key, onClick = { actions.onSelect(key) }) { Text(label, style = BubuType.label.copy(fontSize = 15.sp)) }
        }
    }
}
