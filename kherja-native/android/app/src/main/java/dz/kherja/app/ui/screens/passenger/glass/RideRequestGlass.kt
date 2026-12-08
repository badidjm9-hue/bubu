@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuFormat
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuIllustration
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuMapView
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuPage
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuRouteCard
import dz.kherja.app.ui.glass.BubuSpinner
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTextButton
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.ErrorState
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.glass.GlassCard
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.GlassListRow
import dz.kherja.app.ui.glass.GlassOptionCard
import dz.kherja.app.ui.glass.SectionHeader
import dz.kherja.app.ui.glass.SkeletonCard
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuLang
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.money
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.bubuMotion

// =====================================================================================================================
// THE RIDE REQUEST, IN TWO SCREENS (+ the waiting screen):
//   1. "Where to?"  — destination only. Pickup is the phone's GPS by default; saved / recent / search / map pin.
//   2. "Confirm"    — vehicle (last one preselected), the price (with "you can offer your own"), cash, ONE big button.
// Everything is a stateless Content composable (wiring in RideRequestWiring.kt) so it renders in Paparazzi.
// =====================================================================================================================

const val RIDE_STEPS = 3

/** Progress indicator: three short bars + the current label, spoken as "Step 2 of 3: Confirm". */
@Composable
fun RideStepsBar(current: Int, modifier: Modifier = Modifier) {
    val labels = listOf(R.string.rq_step_where, R.string.rq_step_confirm, R.string.rq_step_driver).map { stringResource(it) }
    val spoken = stringResource(R.string.rq_step_of, current + 1, RIDE_STEPS) + ": " + labels[current]
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = spoken }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(RIDE_STEPS) { i ->
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(if (i <= current) BubuColor.Blue else BubuColor.OutlineVariant.copy(alpha = 0.55f)))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEachIndexed { i, l ->
                Text(
                    l, style = BubuType.labelSm.copy(color = if (i == current) BubuColor.Navy else BubuColor.TextTertiary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Start,
                )
            }
        }
    }
}

// ============================================================================ Screen 1 — Where to?
enum class PickupMode { LOCATING, GPS, CHOSEN, NEEDS_PERMISSION, UNAVAILABLE }

data class WhereToUiState(
    val kind: LocationKind = LocationKind.DESTINATION,
    val query: String = "",
    val pickupMode: PickupMode = PickupMode.GPS,
    /** Address of the pickup (GPS: reverse-geocoded when the phone could do it). */
    val pickupText: String = "",
    val results: List<PlaceItem> = emptyList(),
    val searching: Boolean = false,
    val saved: List<PlaceItem> = emptyList(),
    val recents: List<PlaceItem> = emptyList(),
    val loadingSaved: Boolean = false,
    val savedError: Boolean = false,
    val offline: Boolean = false,
    val canPickOnMap: Boolean = false,
    val validationError: Boolean = false,
    /** True once the search finished with no result (so "nothing found" is not shown while typing). */
    val noResults: Boolean = false,
)

data class WhereToActions(
    val onBack: () -> Unit = {}, val onQuery: (String) -> Unit = {}, val onPick: (PlaceItem) -> Unit = {}, val onSubmit: () -> Unit = {},
    val onChangePickup: () -> Unit = {}, val onUseLocation: () -> Unit = {}, val onPickOnMap: () -> Unit = {},
    val onManageSaved: () -> Unit = {}, val onRetrySaved: () -> Unit = {},
)

@Composable
fun WhereToContent(state: WhereToUiState, actions: WhereToActions) {
    val dest = state.kind == LocationKind.DESTINATION
    BubuPage(
        stringResource(if (dest) R.string.rq_where_to else R.string.rq_where_are_you), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
    ) {
        if (dest) RideStepsBar(0)
        OfflineStrip(state.offline)
        if (dest) PickupRow(state, actions) else UseLocationRow(state, actions)
        BubuSearchField(state, actions)
        val typing = state.query.trim().length >= 2
        if (typing) {
            when {
                state.searching -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BubuSpinner(); Text(stringResource(R.string.rq_searching), style = BubuType.bodySm)
                }
                else -> state.results.forEach { BigPlaceRow(it, actions.onPick) }
            }
            // The typed text itself is ALWAYS a choice (works offline and when the geocoder knows nothing).
            if (!state.searching) BigPlaceRow(PlaceItem("typed", stringResource(R.string.rq_use_typed, state.query.trim()), stringResource(R.string.rq_use_typed_sub), "location_on"), actions.onPick)
            if (state.noResults && !state.searching) Text(stringResource(if (state.offline) R.string.rq_search_offline else R.string.rq_no_places), style = BubuType.bodySm)
        } else {
            if (state.canPickOnMap) BigPlaceRow(PlaceItem("map", stringResource(R.string.rq_pick_on_map), stringResource(R.string.rq_pick_on_map_sub), "map"), actions.onPick)
            if (state.recents.isNotEmpty()) {
                SectionHeader(stringResource(R.string.rq_recent))
                state.recents.forEach { BigPlaceRow(it, actions.onPick) }
            }
            SectionHeader(stringResource(R.string.gp_saved_places), actionText = stringResource(R.string.gp_manage), onAction = actions.onManageSaved)
            when {
                state.loadingSaved -> { SkeletonCard(lines = 2) }
                state.savedError -> ErrorState(stringResource(R.string.gp_saved_error), body = stringResource(R.string.gp_saved_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetrySaved)
                state.saved.isEmpty() -> Text(stringResource(R.string.rq_saved_hint), style = BubuType.bodySm)
                else -> state.saved.forEach { BigPlaceRow(it, actions.onPick) }
            }
        }
    }
}

/** "From: My current location" — one tap to change. States: locating, GPS fix, chosen place, needs permission, unavailable. */
@Composable
private fun PickupRow(state: WhereToUiState, actions: WhereToActions) {
    GlassCard(Modifier.fillMaxWidth(), onClick = actions.onChangePickup, contentPadding = 12.dp) {
        Row(Modifier.defaultMinSize(minHeight = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(BubuColor.LightBlue), contentAlignment = Alignment.Center) {
                if (state.pickupMode == PickupMode.LOCATING) BubuSpinner(size = 20.dp) else BubuIcon(if (state.pickupMode == PickupMode.GPS) "my_location" else "location_on", size = 22.dp, tint = BubuColor.Blue)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.rq_from), style = BubuType.caption)
                val main = when (state.pickupMode) {
                    PickupMode.LOCATING -> stringResource(R.string.rq_locating)
                    PickupMode.GPS -> stringResource(R.string.rq_current_location)
                    PickupMode.CHOSEN -> state.pickupText
                    PickupMode.NEEDS_PERMISSION -> stringResource(R.string.rq_location_off)
                    PickupMode.UNAVAILABLE -> stringResource(R.string.rq_location_unavailable)
                }
                Text(main, style = BubuType.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (state.pickupMode == PickupMode.GPS && state.pickupText.isNotBlank()) Text(state.pickupText, style = BubuType.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(stringResource(R.string.rq_change), style = BubuType.label.copy(color = BubuColor.Blue))
        }
    }
}

@Composable
private fun UseLocationRow(state: WhereToUiState, actions: WhereToActions) {
    GlassListRow(
        stringResource(R.string.rq_use_my_location), subtitle = when (state.pickupMode) {
            PickupMode.LOCATING -> stringResource(R.string.rq_locating)
            PickupMode.NEEDS_PERMISSION -> stringResource(R.string.rq_location_off)
            else -> null
        }, icon = "my_location", onClick = actions.onUseLocation, showChevron = true, modifier = Modifier.defaultMinSize(minHeight = 56.dp)
    )
}

/** Big, plain search field: 56 dp, clear button, keyboard "search" key submits what is typed. */
@Composable
private fun BubuSearchField(state: WhereToUiState, actions: WhereToActions) {
    val dest = state.kind == LocationKind.DESTINATION
    dz.kherja.app.ui.glass.BubuTextField(
        state.query, actions.onQuery, minHeight = 56.dp,
        placeholder = stringResource(if (dest) R.string.rq_where_hint else R.string.rq_pickup_hint), leadingIcon = "search",
        error = if (state.validationError) stringResource(R.string.gp_location_required) else null,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { actions.onSubmit() }),
        trailing = if (state.query.isNotEmpty()) ({ GlassIconButton("close", { actions.onQuery("") }, size = 48.dp, contentDescription = stringResource(R.string.rq_clear)) }) else null,
    )
}

/** A choice you tap once: icon, name, address — at least 56 dp high. */
@Composable
private fun BigPlaceRow(item: PlaceItem, onPick: (PlaceItem) -> Unit) {
    GlassListRow(item.title, subtitle = item.address, icon = item.icon, onClick = { onPick(item) }, showChevron = true, modifier = Modifier.defaultMinSize(minHeight = 56.dp))
}

// ============================================================================ Screen 2 — Confirm
data class VehicleOption(val type: VehicleType, val fareDzd: Double?, val etaMinutes: Int?)

data class RideConfirmUiState(
    val route: RouteSummary,
    val options: List<VehicleOption> = emptyList(),
    val selected: VehicleType = VehicleType.CAR,
    val proposedDzd: Double = 0.0,
    val loading: Boolean = false,
    val error: Boolean = false,
    val offline: Boolean = false,
    val submitting: Boolean = false,
    val requestFailed: Boolean = false,
    /** The server priced WITHOUT a known distance (typed address): say "from" instead of promising a price. */
    val distanceUnknown: Boolean = false,
    val pickupIsGps: Boolean = false,
    /** No GPS and no chosen pickup yet: the From row asks the passenger to choose one (request stays disabled). */
    val pickupMissing: Boolean = false,
    /** Pickup and destination are the same place (restored remote BookingRules.SAME_PLACE guard): the request stays disabled. */
    val sameRoute: Boolean = false,
    /** "Prefer a woman driver" toggle: shown ONLY when the profile gender is female. */
    val womenOption: Boolean = false, val preferWomen: Boolean = false, val womenNotAllowed: Boolean = false,
    /** The SMS fallback exists (gateway configured + server takes SMS intake). */
    val smsFallback: Boolean = false,
)

data class RideConfirmActions(
    val onBack: () -> Unit = {}, val onEditPickup: () -> Unit = {}, val onEditDestination: () -> Unit = {}, val onSelect: (VehicleType) -> Unit = {},
    val onMinus: () -> Unit = {}, val onPlus: () -> Unit = {}, val onResetPrice: () -> Unit = {}, val onRequest: () -> Unit = {}, val onRetry: () -> Unit = {},
    val onOfflineSms: () -> Unit = {}, val onPreferWomen: (Boolean) -> Unit = {},
)

@Composable
fun RideConfirmContent(state: RideConfirmUiState, actions: RideConfirmActions, liveMap: (@Composable (Modifier) -> Unit)? = null) {
    val sel = state.options.firstOrNull { it.type == state.selected }
    val estimate = sel?.fareDzd
    val canRequest = estimate != null && !state.submitting && !state.loading && !state.offline && !state.pickupMissing && !state.sameRoute && FareStepper.isWithinBounds(state.proposedDzd, estimate)
    val lang = bubuLang()
    val chip = state.route.distanceKm?.let { km -> BubuFormat.distanceKm(km, lang) + (state.route.durationMin?.let { " • ~" + stringResource(R.string.gp_minutes_short, it) } ?: "") } ?: stringResource(R.string.gp_map_preview)
    BubuPage(
        stringResource(R.string.rq_confirm_title), onBack = actions.onBack, backDescription = stringResource(R.string.gp_back),
        footer = {
            if (state.sameRoute) BubuInlineError(stringResource(R.string.rq_same_place))
            if (state.requestFailed) BubuInlineError(stringResource(R.string.gp_request_failed))
            BubuButton(stringResource(R.string.rq_request_ride), actions.onRequest, style = BubuButtonStyle.Burgundy, enabled = canRequest, loading = state.submitting, height = 56.dp, trailingIcon = "chevron_right")
        }
    ) {
        RideStepsBar(1)
        OfflineStrip(state.offline)
        // Compact route map (schematic unless a Maps key is configured) — comprehension, not decoration.
        Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(BubuRadius.Card)).border(1.dp, BubuColor.Hairline, RoundedCornerShape(BubuRadius.Card))) {
            BubuMapView(Modifier.fillMaxWidth().height(120.dp), previewChip = chip, liveMap = liveMap)
        }
        GlassCard(Modifier.fillMaxWidth(), contentPadding = 8.dp) {
            BubuRouteCard(
                if (state.pickupMissing) stringResource(R.string.rq_choose_pickup) else if (state.pickupIsGps) stringResource(R.string.rq_current_location) else state.route.pickup, state.route.dropoff,
                pickupLabel = stringResource(R.string.rq_from), dropoffLabel = stringResource(R.string.rq_to),
                onPickup = actions.onEditPickup, onDropoff = actions.onEditDestination,
            )
        }
        SectionHeader(stringResource(R.string.rq_choose_ride))
        when {
            state.loading -> { SkeletonCard(lines = 2); SkeletonCard(lines = 2) }
            state.error || state.options.isEmpty() -> {
                if (state.offline) {
                    if (state.smsFallback) BubuButton(stringResource(R.string.gp_offline_sms_title), actions.onOfflineSms, style = BubuButtonStyle.Glass, height = 56.dp, leadingIcon = "sms")
                    else BubuNoticeBanner(stringResource(R.string.ob_ride_needs_network), BubuStatus.Warning, icon = "offline")
                } else ErrorState(stringResource(R.string.gp_estimate_error), body = stringResource(R.string.gp_estimate_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
            }
            else -> {
                state.options.forEach { o -> VehicleRow(o, o.type == state.selected, state.distanceUnknown, actions.onSelect) }
                PriceCard(state, estimate, actions)
                if (state.womenOption) WomenDriverCard(state.preferWomen, actions.onPreferWomen, state.womenNotAllowed)
                PaymentRow()
                Spacer(Modifier.height(24.dp)) // the last card (women option / cash) never sits under the footer gradient
            }
        }
    }
}

@Composable
private fun VehicleRow(o: VehicleOption, selected: Boolean, from: Boolean, onSelect: (VehicleType) -> Unit) {
    val name = vehicleLabel(o.type)
    GlassOptionCard(selected = selected, onClick = { onSelect(o.type) }, modifier = Modifier.defaultMinSize(minHeight = 72.dp)) {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(60.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFE8EFFF))) {
                BubuIllustration(vehicleIllustration(o.type), Modifier.fillMaxWidth().height(60.dp), androidx.compose.ui.layout.ContentScale.Crop)
            }
            Column(Modifier.weight(1f)) {
                Text(name, style = BubuType.section, maxLines = 1)
                Text(o.etaMinutes?.let { stringResource(R.string.gp_eta_away, it) } ?: stringResource(R.string.gp_eta_unknown), style = BubuType.bodySm, maxLines = 1)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(o.fareDzd?.let { (if (from) stringResource(R.string.rq_from_price, money(it)) else money(it)) } ?: stringResource(R.string.gp_dash), style = BubuType.priceSm.copy(color = BubuColor.Navy), maxLines = 1)
            }
        }
    }
}

/** The price the passenger offers. Starts at the SERVER estimate; ± in 10 DZD steps inside the server's 50%–300% bounds. */
@Composable
private fun PriceCard(state: RideConfirmUiState, estimate: Double?, actions: RideConfirmActions) {
    val lang = bubuLang()
    val can = estimate != null && FareStepper.canDecrease(state.proposedDzd, estimate)
    val canUp = estimate != null && FareStepper.canIncrease(state.proposedDzd, estimate)
    val changed = estimate != null && state.proposedDzd.toInt() != estimate.toInt()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(BubuRadius.Card)).background(BubuColor.LightBlue.copy(alpha = 0.6f)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(stringResource(R.string.rq_your_price), style = BubuType.label.copy(color = BubuColor.TextSecondary))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.alpha(if (can) 1f else 0.45f)) { GlassIconButton("remove", { if (can) actions.onMinus() }, size = 56.dp, contentDescription = stringResource(R.string.gp_fare_decrease)) }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                AnimatedAmount(state.proposedDzd, BubuFormat.number(state.proposedDzd.toLong(), lang), BubuType.displayLg)
                Text(BubuFormat.currency(lang), style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(bottom = 8.dp))
            }
            Box(Modifier.alpha(if (canUp) 1f else 0.45f)) { GlassIconButton("add", { if (canUp) actions.onPlus() }, size = 56.dp, contentDescription = stringResource(R.string.gp_fare_increase)) }
        }
        Text(stringResource(R.string.rq_price_hint), style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        if (estimate != null) {
            if (changed) {
                Text(stringResource(R.string.rq_suggested, money(estimate)), style = BubuType.caption, textAlign = TextAlign.Center)
                BubuTextButton(stringResource(R.string.rq_use_suggested), actions.onResetPrice, Modifier.defaultMinSize(minHeight = 48.dp))
            } else if (state.distanceUnknown) Text(stringResource(R.string.rq_distance_unknown), style = BubuType.caption, textAlign = TextAlign.Center)
            else Text(stringResource(R.string.rq_suggested, money(estimate)), style = BubuType.caption, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PaymentRow() {
    GlassListRow(stringResource(R.string.rq_pay_cash), subtitle = stringResource(R.string.rq_pay_cash_sub), icon = "payments", modifier = Modifier.defaultMinSize(minHeight = 56.dp))
}
