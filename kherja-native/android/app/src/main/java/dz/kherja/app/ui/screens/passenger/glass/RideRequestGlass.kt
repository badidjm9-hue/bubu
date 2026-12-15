@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package dz.kherja.app.ui.screens.passenger.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.VehicleType
import dz.kherja.app.ui.glass.BoardVehicle
import dz.kherja.app.ui.glass.BoardVehicleArt
import dz.kherja.app.ui.glass.LimeBadge
import dz.kherja.app.ui.glass.vehicleWell
import dz.kherja.app.ui.glass.whiteGlass
import dz.kherja.app.ui.glass.boardStagger
import dz.kherja.app.ui.glass.selectionPop
import dz.kherja.app.ui.glass.BubuA11y
import dz.kherja.app.ui.glass.BubuButton
import dz.kherja.app.ui.glass.BubuButtonStyle
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuFormat
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuInlineError
import dz.kherja.app.ui.glass.BubuNoticeBanner
import dz.kherja.app.ui.glass.BubuSpinner
import dz.kherja.app.ui.glass.BubuStatus
import dz.kherja.app.ui.glass.BubuTextButton
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.ErrorState
import dz.kherja.app.ui.glass.FareStepper
import dz.kherja.app.ui.glass.NBBlue
import dz.kherja.app.ui.glass.NBFieldBorder
import dz.kherja.app.ui.glass.NBLightMap
import dz.kherja.app.ui.glass.NBPage
import dz.kherja.app.ui.glass.NBRoundButton
import dz.kherja.app.ui.glass.NBSheet
import dz.kherja.app.ui.glass.NBTile
import dz.kherja.app.ui.glass.SkeletonCard
import dz.kherja.app.ui.glass.Text
import dz.kherja.app.ui.glass.bubuLang
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.money
import dz.kherja.app.ui.glass.motion.AnimatedAmount
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.motion.drawTrimmedPath
import dz.kherja.app.ui.glass.motion.rememberRouteDraw
import dz.kherja.app.ui.glass.nbPin
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.rememberPinDrop

// =====================================================================================================================
// THE RIDE REQUEST, IN TWO SCREENS (+ the waiting screen):
//   1. "Where to?"  — white header card with the route line and two pill inputs, results as white rows, "Choose on map".
//   2. "Confirm"    — light map on top, white sheet: vehicle rows (liquid selection), your price, women-only row, one navy button.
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
    dz.kherja.app.ui.glass.BoardBackground {
        Column(Modifier.fillMaxSize()) {
            WhereHeader(state, actions, dest)
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OfflineStrip(state.offline)
                if (!dest) {
                    NBPlaceRow(
                        PlaceItem(
                            "use", stringResource(R.string.rq_use_my_location),
                            when (state.pickupMode) {
                                PickupMode.LOCATING -> stringResource(R.string.rq_locating)
                                PickupMode.NEEDS_PERMISSION -> stringResource(R.string.rq_location_off)
                                else -> ""
                            }, "my_location"
                        ), accent = true, index = 0,
                    ) { actions.onUseLocation() }
                }
                val typing = state.query.trim().length >= 2
                if (typing) {
                    NBSectionLabel(stringResource(R.string.nbr_results))
                    when {
                        state.searching -> Row(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BubuSpinner(); Text(stringResource(R.string.rq_searching), style = BubuType.bodySm)
                        }
                        else -> state.results.forEachIndexed { i, r -> NBPlaceRow(r, accent = i == 0, index = i + 1) { actions.onPick(r) } }
                    }
                    // The typed text itself is ALWAYS a choice (works offline and when the geocoder knows nothing).
                    if (!state.searching) NBPlaceRow(
                        PlaceItem("typed", stringResource(R.string.rq_use_typed, state.query.trim()), stringResource(R.string.rq_use_typed_sub), "location_on"),
                        accent = state.results.isEmpty(), index = state.results.size + 1,
                    ) { actions.onPick(it) }
                    if (state.noResults && !state.searching) Text(stringResource(if (state.offline) R.string.rq_search_offline else R.string.rq_no_places), style = BubuType.bodySm, modifier = Modifier.padding(horizontal = 10.dp))
                } else {
                    if (state.recents.isNotEmpty()) {
                        NBSectionLabel(stringResource(R.string.rq_recent))
                        state.recents.forEachIndexed { i, r -> NBPlaceRow(r.copy(icon = if (r.icon == "map_pin") "history" else r.icon), accent = false, index = i + 1) { actions.onPick(r) } }
                    }
                    NBSectionLabel(stringResource(R.string.gp_saved_places), actionText = stringResource(R.string.gp_manage), onAction = actions.onManageSaved)
                    when {
                        state.loadingSaved -> { SkeletonCard(lines = 2) }
                        state.savedError -> ErrorState(stringResource(R.string.gp_saved_error), body = stringResource(R.string.gp_saved_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetrySaved)
                        state.saved.isEmpty() -> Text(stringResource(R.string.rq_saved_hint), style = BubuType.bodySm, modifier = Modifier.padding(horizontal = 10.dp))
                        else -> state.saved.forEachIndexed { i, r -> NBPlaceRow(r, accent = false, index = i + 3) { actions.onPick(r) } }
                    }
                }
            }
            if (state.canPickOnMap) Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) {
                BubuButton(stringResource(R.string.rq_pick_on_map), actions.onPickOnMap, height = 60.dp, leadingIcon = "location_on")
            }
        }
    }
}

/** White header card: round back + title, then the route line (blue dot, dotted line, navy pin that drops) beside the two pill inputs. */
@Composable
private fun WhereHeader(state: WhereToUiState, actions: WhereToActions, dest: Boolean) {
    // board "Destination": back orb + title, then one white-glass card holding the two stops
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            dz.kherja.app.ui.glass.BoardBackOrb(actions.onBack, stringResource(R.string.gp_back))
            Text(stringResource(if (dest) R.string.rq_where_to else R.string.rq_where_are_you), style = BubuType.heading.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        if (dest) {
            Row(Modifier.fillMaxWidth().whiteGlass(RoundedCornerShape(24.dp)).padding(14.dp).height(IntrinsicSize.Min)) {
                WhereGlyph(Modifier.width(14.dp).fillMaxHeight())
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    PickupField(state, actions)
                    Spacer(Modifier.height(12.dp))
                    QueryField(state, actions, label = stringResource(R.string.rq_step_where), placeholder = stringResource(R.string.rq_where_hint))
                }
            }
        } else {
            QueryField(state, actions, label = stringResource(R.string.rq_from), placeholder = stringResource(R.string.rq_pickup_hint))
        }
    }
}

/** Blue dot, dotted line that draws itself, navy pin that drops: the route glyph left of the inputs. */
@Composable
private fun WhereGlyph(modifier: Modifier = Modifier) {
    val draw = rememberRouteDraw("where")
    val drop = rememberPinDrop("where")
    Canvas(modifier) {
        val cx = size.width / 2f
        val top = 40.dp.toPx(); val pinC = size.height - 40.dp.toPx()
        // board: violet dot (from) · dashed line · ink dot (to)
        drawCircle(BubuColor.Navy, 6.dp.toPx(), Offset(cx, top))
        val dash = Path().apply { moveTo(cx, top + 12.dp.toPx()); lineTo(cx, (pinC - 12.dp.toPx()).coerceAtLeast(top + 13.dp.toPx())) }
        drawTrimmedPath(dash, draw, BubuColor.OutlineVariant, 2.dp.toPx())
        drawCircle(BubuColor.TextPrimary.copy(alpha = (1f - drop).coerceIn(0f, 1f)), 6.dp.toPx(), Offset(cx, pinC))
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = BubuType.labelMd.copy(color = BubuColor.TextSecondary, fontWeight = FontWeight.SemiBold), modifier = Modifier.padding(bottom = 5.dp))
}

/** "From: My current location" — one tap to change. States: locating, GPS fix, chosen place, needs permission, unavailable. */
@Composable
private fun PickupField(state: WhereToUiState, actions: WhereToActions) {
    val main = when (state.pickupMode) {
        PickupMode.LOCATING -> stringResource(R.string.rq_locating)
        PickupMode.GPS -> stringResource(R.string.rq_current_location)
        PickupMode.CHOSEN -> state.pickupText
        PickupMode.NEEDS_PERMISSION -> stringResource(R.string.rq_location_off)
        PickupMode.UNAVAILABLE -> stringResource(R.string.rq_location_unavailable)
    }
    val line = if (state.pickupMode == PickupMode.GPS && state.pickupText.isNotBlank()) main + " · " + state.pickupText else main
    Column {
        FieldLabel(stringResource(R.string.rq_from))
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
                .pressScale(actions.onChangePickup).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.pickupMode == PickupMode.LOCATING) BubuSpinner(size = 18.dp)
            Text(line, style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.rq_change), style = BubuType.label.copy(color = BubuColor.Navy))
        }
    }
}

/** The destination (or pickup) text field: 54 dp pill-ish box with a 2 dp blue edge, clear button, keyboard "search" submits. */
@Composable
private fun QueryField(state: WhereToUiState, actions: WhereToActions, label: String, placeholder: String) {
    val shape = RoundedCornerShape(18.dp)
    val err = state.validationError
    Column {
        FieldLabel(label)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(shape).background(Color.White)
                .border(2.dp, if (err) BubuColor.Danger else BubuColor.Navy, shape).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                if (state.query.isEmpty()) Text(placeholder, style = BubuType.bodyLg.copy(color = BubuA11y.TextHint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicTextField(
                    value = state.query, onValueChange = actions.onQuery, singleLine = true,
                    textStyle = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold), cursorBrush = SolidColor(BubuColor.Blue),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { actions.onSubmit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.query.isNotEmpty()) NBRoundButton("close", stringResource(R.string.rq_clear), { actions.onQuery("") }, bg = Color.Transparent, tint = BubuColor.TextSecondary)
        }
        if (err) Text(stringResource(R.string.gp_location_required), style = BubuType.caption.copy(color = BubuColor.Danger), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    }
}

@Composable
private fun NBSectionLabel(title: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title.uppercase(), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary, fontWeight = FontWeight.Bold, fontSize = 13.sp), maxLines = 1, modifier = Modifier.weight(1f))
        if (actionText != null && onAction != null) Box(Modifier.defaultMinSize(minHeight = 48.dp).pressScale(onAction).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            Text(actionText, style = BubuType.label.copy(color = BubuColor.Blue))
        }
    }
}

/** A white rounded result row: tinted round icon tile, bold title, grey address. At least 68 dp high. */
@Composable
private fun NBPlaceRow(item: PlaceItem, accent: Boolean, index: Int, onPick: (PlaceItem) -> Unit) {
    BubuEnterItem(index.coerceAtMost(8)) {
        val shape = RoundedCornerShape(22.dp)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White)
                .pressScale({ onPick(item) }).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            dz.kherja.app.ui.glass.BubuOrb(if (item.icon == "map_pin") "location_on" else item.icon, 40.dp, active = accent)
            Column(Modifier.weight(1f)) {
                Text(item.title, style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (item.address.isNotBlank()) Text(item.address, style = BubuType.bodySm.copy(fontSize = 12.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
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
    /** REAL server count of drivers near the passenger for [selected]; null / 0 = no pill. */
    val nearbyDrivers: Int? = null,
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
    val ctx = LocalContext.current
    val hasKey = remember { dz.kherja.app.ui.shared.hasGoogleMapsApiKey(ctx) }
    val liveOk = liveMap != null && !LocalInspectionMode.current && hasKey
    val minutesShort = state.route.durationMin?.let { stringResource(R.string.gp_minutes_short, it) }
    val meta = state.route.distanceKm?.let { km -> BubuFormat.distanceKm(km, lang) + (if (minutesShort != null) " · $minutesShort" else "") }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val mapMod = Modifier.fillMaxWidth().height(maxHeight * 0.46f)
        Box(mapMod) {
            if (liveOk) liveMap!!(Modifier.fillMaxSize()) else NBLightMap(Modifier.fillMaxSize())
            // stage `.frame`: dashed lilac frame inside the map
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(12.dp).statusBarsPadding()) {
                drawRoundRect(BubuColor.Lilac, cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }
        }
        // back orb + the route pill (from -> to; each half edits its place)
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp).padding(top = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            dz.kherja.app.ui.glass.GlassIconButton("arrow_back", actions.onBack, size = 44.dp, mirror = true, contentDescription = stringResource(R.string.gp_back))
            val pill = RoundedCornerShape(30.dp)
            Row(
                Modifier.weight(1f).heightIn(min = 44.dp).whiteGlass(pill).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f).heightIn(min = 44.dp).pressScale(actions.onEditPickup), contentAlignment = Alignment.CenterStart) {
                    Text(
                        if (state.pickupMissing) stringResource(R.string.rq_choose_pickup) else if (state.pickupIsGps) stringResource(R.string.rq_current_location) else state.route.pickup,
                        style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = BubuColor.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                BubuIcon("location_on", size = 17.dp, tint = BubuColor.Electric)
                Box(Modifier.weight(1f).heightIn(min = 44.dp).pressScale(actions.onEditDestination), contentAlignment = Alignment.CenterStart) {
                    Text(state.route.dropoff, style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = BubuColor.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        var sheetPx by remember { mutableStateOf(0) }
        val sheetDp = with(androidx.compose.ui.platform.LocalDensity.current) { sheetPx.toDp() }
        // "N drivers nearby" sits on the map, just above the sheet (never inside it, so it cannot overlap the rows).
        if (sheetPx > 0) Box(Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = sheetDp + 10.dp)) { NearbyDriversPill(state.nearbyDrivers, state.selected) }
        NBSheet(Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight * 0.80f).onSizeChanged { sheetPx = it.height }) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.boardStagger(0)) {
                    // stage eyebrow: the REAL route distance / time (hidden when unknown)
                    if (meta != null) Text(dz.kherja.app.ui.glass.eyebrowText(meta), style = BubuType.eyebrow, maxLines = 1)
                    Text(stringResource(R.string.stage_choose_vehicle), style = BubuType.title.copy(color = BubuColor.Ink))
                }
                OfflineStrip(state.offline)
                when {
                    state.loading -> { SkeletonCard(lines = 2); SkeletonCard(lines = 2) }
                    state.error || state.options.isEmpty() -> {
                        if (state.offline) {
                            if (state.smsFallback) BubuButton(stringResource(R.string.gp_offline_sms_title), actions.onOfflineSms, style = BubuButtonStyle.Glass, height = 56.dp, leadingIcon = "sms")
                            else BubuNoticeBanner(stringResource(R.string.ob_ride_needs_network), BubuStatus.Warning, icon = "offline")
                        } else ErrorState(stringResource(R.string.gp_estimate_error), body = stringResource(R.string.gp_estimate_error_body), retryText = stringResource(R.string.gp_retry), onRetry = actions.onRetry)
                    }
                    else -> {
                        state.options.forEachIndexed { i, o -> dz.kherja.app.ui.glass.NBStagger(i) { VehicleRow(o, o.type == state.selected, state.distanceUnknown, actions.onSelect) } }
                        dz.kherja.app.ui.glass.NBStagger(state.options.size) { PriceCard(state, estimate, actions) }
                        if (state.womenOption) WomenOnlyRow(state.preferWomen, actions.onPreferWomen, state.womenNotAllowed)
                        PaymentNote()
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.sameRoute) BubuInlineError(stringResource(R.string.rq_same_place))
                if (state.requestFailed) BubuInlineError(stringResource(R.string.gp_request_failed))
                BubuButton(
                    stringResource(if (state.selected == VehicleType.CAR) R.string.stage_order_car else R.string.stage_order_moto),
                    actions.onRequest, enabled = canRequest, loading = state.submitting, trailingIcon = "arrow_forward",
                )
            }
        }
    }
}

/** One vehicle row (stage): lime when selected (crossfade + selection pop), lavender otherwise; side-view vehicle, name, REAL ETA, price. */
@Composable
private fun VehicleRow(o: VehicleOption, selected: Boolean, from: Boolean, onSelect: (VehicleType) -> Unit) {
    val name = vehicleLabel(o.type)
    val m = dz.kherja.app.ui.glass.motion.bubuMotion()
    val fill by animateColorAsState(if (selected) BubuColor.Lime else BubuColor.Lavender, m.state(), label = "vFill")
    val shape = RoundedCornerShape(22.dp)
    val eta = o.etaMinutes?.let { stringResource(R.string.gp_eta_away, it) } ?: stringResource(R.string.gp_eta_unknown)
    val price = o.fareDzd?.let { if (from) stringResource(R.string.rq_from_price, money(it)) else money(it) } ?: stringResource(R.string.gp_dash)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).selectionPop(selected).clip(shape).background(fill)
            .pressScale({ onSelect(o.type) }).padding(start = 10.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) { role = Role.RadioButton; this.selected = selected },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoardVehicleArt(if (o.type == VehicleType.CAR) BoardVehicle.Car else BoardVehicle.Moto, Modifier.width(88.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = BubuType.section.copy(color = BubuColor.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(eta, style = BubuType.caption.copy(color = if (selected) BubuColor.Ink else BubuColor.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Text(price, style = BubuType.priceSm.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold, color = BubuColor.Ink), maxLines = 1)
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
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.alpha(if (can) 1f else 0.45f)) { NBRoundButton("remove", stringResource(R.string.gp_fare_decrease), { if (can) actions.onMinus() }, bg = BubuColor.Lavender, tint = BubuColor.StageDeep, size = 48.dp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.rq_your_price), style = BubuType.labelMd.copy(color = BubuColor.TextSecondary))
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                    AnimatedAmount(state.proposedDzd, BubuFormat.number(state.proposedDzd.toLong(), lang), BubuType.price.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold, color = BubuColor.Electric))
                    Text(BubuFormat.currency(lang), style = BubuType.bodyLg.copy(color = BubuColor.Electric, fontWeight = FontWeight.Bold), modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            Box(Modifier.alpha(if (canUp) 1f else 0.45f)) { NBRoundButton("add", stringResource(R.string.gp_fare_increase), { if (canUp) actions.onPlus() }, bg = BubuColor.Lavender, tint = BubuColor.StageDeep, size = 48.dp) }
        }
        Text(stringResource(R.string.rq_price_hint), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        if (estimate != null) {
            if (changed) {
                Text(stringResource(R.string.rq_suggested, money(estimate)), style = BubuType.caption, textAlign = TextAlign.Center)
                BubuTextButton(stringResource(R.string.rq_use_suggested), actions.onResetPrice, Modifier.defaultMinSize(minHeight = 48.dp))
            } else if (state.distanceUnknown) Text(stringResource(R.string.rq_distance_unknown), style = BubuType.caption, textAlign = TextAlign.Center)
            else Text(stringResource(R.string.rq_suggested, money(estimate)), style = BubuType.caption, textAlign = TextAlign.Center)
        }
    }
}

/** The violet "women driver only" row with its own switch (violet track). Same strings and callback as the shared card. */
@Composable
private fun WomenOnlyRow(on: Boolean, onChange: (Boolean) -> Unit, notAllowed: Boolean) {
    val title = stringResource(R.string.wd_title)
    val track by animateColorAsState(if (on) BubuColor.Burgundy else Color(0xFFC9BDE8), spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium), label = "wTrack")
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Color(0xFFF6F1FF)).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).toggleable(value = on, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = title },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BubuIcon("verified_user", size = 22.dp, tint = BubuColor.Burgundy)
            Column(Modifier.weight(1f)) {
                Text(title, style = BubuType.bodyLg.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = BubuColor.BurgundyDeep))
                Text(stringResource(if (on) R.string.wd_on_hint else R.string.wd_note), style = BubuType.bodySm.copy(color = BubuColor.BurgundyDeep.copy(alpha = 0.8f)))
            }
            Box(Modifier.size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(14.dp)).background(track).padding(3.dp)) {
                Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(22.dp).clip(CircleShape).background(Color.White))
            }
        }
        if (notAllowed) BubuInlineError(stringResource(R.string.wd_not_allowed), Modifier.padding(bottom = 8.dp))
    }
}

@Composable
private fun PaymentNote() {
    // stage payment row: tint, lavender edge, wallet in a lavender circle
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(20.dp)).background(BubuColor.Tint).border(1.dp, BubuColor.Lavender, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(BubuColor.Lavender), contentAlignment = Alignment.Center) { BubuIcon("account_balance_wallet", size = 17.dp, tint = BubuColor.StageDeep) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.rq_pay_cash), style = BubuType.bodyLg.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = BubuColor.Ink))
            Text(stringResource(R.string.rq_pay_cash_sub), style = BubuType.bodySm)
        }
    }
}
