package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.ui.text.font.FontWeight
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.motion.drawTrimmedPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApiError
import dz.kherja.app.ui.glass.*
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

// Shared building blocks of the Stitch driver screens (design/stitch_reference/html/d*.html).

object DriverTab { const val HOME = "home"; const val TRIPS = "trips"; const val EARNINGS = "earnings"; const val PROFILE = "profile" }

/** Stitch d18 bottom bar: Home · My Trips · Earnings · Profile. */
@Composable
fun driverNavItems(): List<BubuNavItem> = listOf(
    BubuNavItem(DriverTab.HOME, stringResource(R.string.gd_nav_home), "home"),
    BubuNavItem(DriverTab.TRIPS, stringResource(R.string.gd_nav_trips), "route"),
    BubuNavItem(DriverTab.EARNINGS, stringResource(R.string.gd_nav_earnings), "payments"),
    BubuNavItem(DriverTab.PROFILE, stringResource(R.string.gd_nav_profile), "person"),
)

fun isoDate(iso: String?): String = iso?.take(10) ?: ""
fun isoTime(iso: String?): String = if (iso != null && iso.length >= 16) iso.substring(11, 16) else ""
/** "12-02" style short date (month-day) from an ISO timestamp; empty when absent. */
fun isoShort(iso: String?): String = if (iso != null && iso.length >= 10) iso.substring(5, 10).replace('-', '/') else ""

/** Initials-only avatar text (no fake photos). */
fun initialsOf(name: String?): String =
    (name ?: "").trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "B" }

@Composable
fun apiErrorText(e: DriverApiError?): String = when (e) {
    null -> ""
    DriverApiError.Offline -> stringResource(R.string.gd_err_offline)
    DriverApiError.Network -> stringResource(R.string.gd_err_network)
    is DriverApiError.CommissionOverdue -> stringResource(R.string.gd_err_commission_overdue)
    is DriverApiError.Http -> when (e.status) {
        409 -> stringResource(R.string.gd_err_conflict)
        403 -> stringResource(R.string.gd_err_forbidden)
        404 -> stringResource(R.string.gd_err_not_found)
        else -> stringResource(R.string.gd_err_generic)
    }
}

@Composable
fun DriverOfflineStrip(offline: Boolean, modifier: Modifier = Modifier) {
    if (offline) BubuNoticeBanner(stringResource(R.string.gd_offline_banner), BubuStatus.Warning, modifier, icon = "wifi_off")
}

/** Light-blue translucent chip (countdown "18s", "15% Rate", "Step 1 of 3"). Accent = burgundy for deliveries. */
@Composable
fun DriverChip(text: String, modifier: Modifier = Modifier, bg: Color = BubuColor.LightBlue, fg: Color = BubuColor.OnLightBlue) {
    Box(modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(bg).padding(horizontal = 12.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Text(text, style = BubuType.labelSm.copy(color = fg), maxLines = 1)
    }
}

/** Pill with a leading dot/glyph over the map ("Online", "Moto Delivery", "PIN Parcel", "Trip Active • 7 min left"). */
@Composable
fun MapPill(text: String, bg: Color, modifier: Modifier = Modifier, icon: String? = null, dot: Boolean = false, fg: Color = Color.White) {
    Row(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(bg).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dot) Box(Modifier.size(8.dp).clip(CircleShape).background(fg))
        if (icon != null) BubuIcon(icon, size = 18.dp, tint = fg)
        Text(text, style = BubuType.labelMd.copy(color = fg), maxLines = 1)
    }
}

/**
 * Schematic Algiers map of the Stitch driver frames (light canvas, one route line with two white-ringed dots). A live Google map
 * replaces it through [liveMap] when a Maps key is configured; previews and Paparazzi always draw the schematic.
 */
@Composable
fun DriverMapBackdrop(
    modifier: Modifier = Modifier, start: Offset? = Offset(0.35f, 0.32f), end: Offset? = Offset(0.63f, 0.64f),
    routeColor: Color = BubuColor.BlueSoft, startColor: Color = BubuColor.Blue, endColor: Color = BubuColor.Navy,
    liveMap: (@Composable (Modifier) -> Unit)? = null,
) {
    val live = liveMap != null && !LocalInspectionMode.current
    val draw = dz.kherja.app.ui.glass.motion.rememberRouteDraw(start to end)
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF1F6))))) {
        if (live) { liveMap!!(Modifier.fillMaxSize()); return@Box }
        dz.kherja.app.ui.glass.BoardMap(Modifier.fillMaxSize(), route = if (start != null && end != null) dz.kherja.app.ui.glass.BOARD_ROUTE_DRIVER else null)
        if (false) Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            // faint street grid
            val road = Color(0xFFFFFFFF)
            for (i in 1..5) drawLine(road, Offset(0f, h * i / 6f), Offset(w, h * i / 6f), 5.dp.toPx())
            for (i in 1..4) drawLine(road, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 5.dp.toPx())
            if (start != null && end != null) {
                val a = Offset(w * start.x, h * start.y); val b = Offset(w * end.x, h * end.y)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo(a.x + (b.x - a.x) * 0.25f, a.y + (b.y - a.y) * 0.45f, a.x + (b.x - a.x) * 0.55f, a.y + (b.y - a.y) * 0.6f, b.x, b.y)
                }
                drawTrimmedPath(path, draw, startColor.copy(alpha = 0.35f), 11.dp.toPx())
                drawTrimmedPath(path, draw, routeColor, 5.dp.toPx())
                // start: white ring + blue dot; end: white map pin with a dark centre (as the artboards)
                drawCircle(Color.White, 12.dp.toPx(), a); drawCircle(startColor, 7.dp.toPx(), a)
                val pr = 15.dp.toPx()
                val pin = Path().apply {
                    moveTo(b.x, b.y)
                    cubicTo(b.x - pr * 1.1f, b.y - pr * 1.0f, b.x - pr, b.y - pr * 2.4f, b.x, b.y - pr * 2.4f)
                    cubicTo(b.x + pr, b.y - pr * 2.4f, b.x + pr * 1.1f, b.y - pr * 1.0f, b.x, b.y)
                    close()
                }
                drawPath(pin, Color.White)
                drawCircle(endColor, 5.5.dp.toPx(), Offset(b.x, b.y - pr * 1.55f))
            }
        }
    }
}

/**
 * Map frame + rounded white sheet (Stitch d22/d30/d33/d38/d43/d46). Driver-use rules:
 *  - the map is decoration (schematic, no live data) so it never takes more than ~36 % of the screen (26 % at large font);
 *  - [sheet] scrolls, [actions] is PINNED under it, so the primary button is always on screen at any font scale;
 *  - the sheet overlaps the map by 32 dp, floating controls stay pinned to the top of the map.
 */
@Composable
fun DriverMapSheetScreen(
    modifier: Modifier = Modifier, mapHeight: Dp = 380.dp,
    map: @Composable (Modifier) -> Unit, topBar: @Composable BoxScope.() -> Unit,
    sheet: @Composable ColumnScope.() -> Unit,
    actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
    BoxWithConstraints(modifier.fillMaxSize().background(Color(0xFFEEF1F6))) {
        val large = LocalDensity.current.fontScale > 1.15f
        val h = minOf(mapHeight, maxHeight * (if (large) 0.24f else 0.34f))
        map(Modifier.fillMaxWidth().height(h))
        val shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
        // The sheet springs up once when the screen opens (previews / Reduce Motion show the final frame).
        val still = LocalInspectionMode.current || dz.kherja.app.ui.glass.motion.bubuMotion().reduced
        var shown by remember { mutableStateOf(still) }
        LaunchedEffect(Unit) { shown = true }
        BubuSheetSlideUp(shown, Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(top = h - 32.dp)
                .bubuShadow(y = (-8).dp, blur = 30.dp, shape = shape, color = Color.Black, alpha = 0.35f)
                .clip(shape).background(Color.White).navigationBarsPadding()
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 14.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFFE3E7EF)))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 14.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), content = sheet
            )
            if (actions != null) Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp), content = actions
            )
        }
        }
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 20.dp), content = topBar)
    }
}

/** Minimum touch target for every tappable control of the driver app (in-car use, gloves, big thumbs). */
val DriverTouchMin = 48.dp
/** Height of the ONE primary action of a screen. */
val DriverPrimaryHeight = 60.dp

/**
 * Primary / secondary pill of the driver app: >= 56 dp (>= 48 dp when [compact]), grows with the font scale and wraps to two lines
 * instead of truncating ("Arrived at pickup" must never read "Arrived at pic…"). Same look as [BubuButton].
 */
@Composable
fun DriverButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, style: BubuButtonStyle = BubuButtonStyle.Primary,
    enabled: Boolean = true, loading: Boolean = false, leadingIcon: String? = null, trailingIcon: String? = null, compact: Boolean = false,
) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val (bg, fg, border) = when (style) {
        BubuButtonStyle.Primary -> Triple(BubuColor.Navy, BubuColor.OnPrimary, null)
        BubuButtonStyle.Accent -> Triple(BubuColor.Blue, BubuColor.OnPrimary, null)
        BubuButtonStyle.Burgundy -> Triple(BubuColor.Burgundy, BubuColor.OnPrimary, null)
        // Visible edge on the pale glass background (Outline #6D797E on white = 4.7:1; OutlineVariant was ~1.6:1 and the button vanished).
        BubuButtonStyle.Glass -> Triple(BubuColor.SurfaceLow, BubuColor.Navy, BubuColor.OutlineVariant)
        BubuButtonStyle.Destructive -> Triple(BubuColor.LightBurgundy, BubuColor.OnLightBurgundy, BubuColor.Burgundy.copy(alpha = 0.6f))
        BubuButtonStyle.Ghost -> Triple(Color.Transparent, BubuColor.Blue, BubuColor.Blue)
    }
    val glow = style == BubuButtonStyle.Primary || style == BubuButtonStyle.Accent || style == BubuButtonStyle.Burgundy
    Box(
        modifier.fillMaxWidth().heightIn(min = if (compact) DriverTouchMin else DriverPrimaryHeight)
            .then(if (glow) Modifier.bubuShadow(y = 10.dp, blur = 24.dp, shape = shape, color = bg, alpha = 0.30f) else Modifier)
            .clip(shape).background(bg).let { if (border != null) it.border(1.5.dp, border, shape) else it }
            .alpha(if (enabled) 1f else 0.6f)
            .pressScale(onClick = { if (enabled && !loading) onClick() }, enabled = enabled, guardMs = dz.kherja.app.ui.glass.motion.BubuMotionTokens.DOUBLE_TAP_GUARD_MS)
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = text; if (!enabled) disabled() }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        if (loading) BubuSpinner(color = fg)
        else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (leadingIcon != null) BubuIcon(leadingIcon, size = 22.dp, tint = fg)
            Text(text, style = BubuType.button.copy(color = fg, fontSize = if (compact) 16.sp else 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2, textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
            if (trailingIcon != null) BubuIcon(trailingIcon, size = 20.dp, tint = fg, mirror = true)
        }
    }
}

/** Text-only secondary action with a 48 dp hit area. */
@Composable
fun DriverTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = BubuColor.Blue) {
    Box(modifier.heightIn(min = DriverTouchMin).widthIn(min = DriverTouchMin).pressScale(onClick).semantics { role = Role.Button }, contentAlignment = Alignment.Center) {
        Text(text, style = BubuType.label.copy(color = color), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

/** 118 -> "1:58". Latin digits like the rest of the Algerian UI. */
fun clockText(seconds: Int): String { val s = seconds.coerceAtLeast(0); return "%d:%02d".format(java.util.Locale.US, s / 60, s % 60) }

/** Colour of a countdown: calm, then warning under a minute, then danger under 20 s (never colour alone: the number is always shown). */
fun countdownTone(seconds: Int): Color = when { seconds <= 20 -> BubuColor.Danger; seconds <= 60 -> BubuColor.Warning; else -> BubuColor.Blue }

/**
 * "Time left 1:52" + a thin bar that only ever shrinks. [totalSeconds] is the real server window (120 s), so the bar is truthful.
 * Reduce Motion: the bar still updates once per second, it just does not glide.
 */
@Composable
fun DriverCountdown(secondsLeft: Int, totalSeconds: Int, modifier: Modifier = Modifier, accent: Color? = null) {
    val tone = accent ?: countdownTone(secondsLeft)
    val frac = (secondsLeft.coerceAtLeast(0).toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val animated by androidx.compose.animation.core.animateFloatAsState(frac, dz.kherja.app.ui.glass.motion.bubuMotion().state(), label = "dvCountdown")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dv_time_left), style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), modifier = Modifier.weight(1f), maxLines = 1)
            Text(clockText(secondsLeft), style = BubuType.heading.copy(color = tone), maxLines = 1)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(tone.copy(alpha = 0.15f))) {
            Box(Modifier.fillMaxWidth(animated).height(6.dp).clip(CircleShape).background(tone))
        }
    }
}

/** Floating top controls of the map frames: leading circle, centre pill, trailing circle. */
@Composable
fun MapTopControls(
    leading: (@Composable () -> Unit)?, center: (@Composable () -> Unit)?, trailing: (@Composable () -> Unit)?, modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.size(DriverTouchMin)) { leading?.invoke() }
        center?.invoke()
        Box(Modifier.size(DriverTouchMin)) { trailing?.invoke() }
    }
}

/** Sheet title block: headline-md + body-sm meta on the left, chip on the right. */
@Composable
fun SheetHeader(title: String, meta: String?, modifier: Modifier = Modifier, chip: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (meta != null) Text(meta, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2)
        }
        chip?.invoke()
    }
}

/** Two-stop route card: tinted surface, 1 px outline, two 10 dp dots (or glyphs) with body-md text. */
@Composable
fun RoutePairCard(
    from: String, to: String, modifier: Modifier = Modifier,
    fromColor: Color = BubuColor.Blue, toColor: Color = BubuColor.Burgundy, fromIcon: String? = null, toIcon: String? = null,
) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Column(
        modifier.fillMaxWidth().clip(shape).background(BubuColor.SurfaceLow).border(1.dp, BubuColor.OutlineVariant.copy(alpha = 0.4f), shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Stop(from, fromColor, fromIcon); Stop(to, toColor, toIcon)
    }
}

@Composable
private fun Stop(text: String, color: Color, icon: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (icon != null) BubuIcon(icon, size = 22.dp, tint = color, filled = true) else Box(Modifier.padding(5.dp).size(10.dp).clip(CircleShape).background(color))
        Text(text, style = BubuType.body, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

/** Passenger / item on the left, price on the right (Stitch "Proposed Fare 620 DZD", "Delivery Fee 290 DZD"). */
@Composable
fun PartyFareCard(
    title: String, subtitle: String?, priceLabel: String, price: String, modifier: Modifier = Modifier,
    accent: Color = BubuColor.OnLightBlue, tint: Color = BubuColor.LightBlue, border: Color = BubuColor.Blue, avatarName: String? = null,
) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.fillMaxWidth().clip(shape).background(tint.copy(alpha = 0.4f)).border(1.dp, border.copy(alpha = 0.2f), shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (avatarName != null) Box(Modifier.size(44.dp).clip(CircleShape).background(BubuColor.Card).border(1.dp, BubuColor.Hairline, CircleShape), contentAlignment = Alignment.Center) {
            Text(initialsOf(avatarName), style = BubuType.label.copy(color = BubuColor.Blue))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary), maxLines = 2)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(priceLabel, style = BubuType.labelSm.copy(color = accent), maxLines = 1)
            Text(price, style = BubuType.heading.copy(color = accent), maxLines = 1)
        }
    }
}

/** Accept is the ONE big action (>= 56 dp, full width); Decline sits beside the optional secondary action, >= 48 dp. */
@Composable
fun DeclineAcceptRow(
    declineText: String, onDecline: () -> Unit, acceptText: String, onAccept: () -> Unit, modifier: Modifier = Modifier,
    burgundy: Boolean = false, enabled: Boolean = true, loading: Boolean = false,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DriverButton(acceptText, onAccept, style = if (burgundy) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary, enabled = enabled, loading = loading)
        DriverButton(declineText, onDecline, style = BubuButtonStyle.Destructive, enabled = !loading, compact = true)
    }
}

/** Plain top bar of the form-style Stitch frames: 44 px round back button, centred title, optional trailing chip. */
@Composable
fun DriverTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, backDescription: String? = null, centered: Boolean = true) {
    Box(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 16.dp, bottom = 8.dp).height(DriverTouchMin)) {
        // board: back orb + left-aligned 20 sp title ([centered] kept for callers; the board never centres titles)
        @Suppress("UNUSED_VARIABLE") val unused = centered
        if (onBack != null) Box(Modifier.align(Alignment.CenterStart)) { GlassIconButton("arrow_back", onBack, size = 40.dp, mirror = true, contentDescription = backDescription) }
        Text(title, style = BubuType.title.copy(fontSize = if (onBack != null) 20.sp else 26.sp, fontWeight = FontWeight.ExtraBold, color = BubuColor.TextPrimary), modifier = Modifier.align(Alignment.CenterStart).padding(start = if (onBack != null) 56.dp else 0.dp, end = 56.dp), maxLines = 1)
        if (trailing != null) Box(Modifier.align(Alignment.CenterEnd)) { trailing() }
    }
}

/** Frame of the form-style Stitch frames: background, top bar, scrolling body, sticky pill CTA footer. */
@Composable
fun DriverFormPage(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, centered: Boolean = true,
    footer: (@Composable ColumnScope.() -> Unit)? = null, notice: (@Composable () -> Unit)? = null, scroll: Boolean = true,
    backDescription: String? = null, content: @Composable ColumnScope.() -> Unit,
) {
    BubuBackground(modifier) {
        Column(Modifier.fillMaxSize()) {
            DriverTopBar(title, onBack, trailing = trailing, centered = centered, backDescription = backDescription)
            if (notice != null) Box(Modifier.padding(horizontal = BubuSpace.Screen).padding(bottom = 8.dp)) { notice() }
            val body = Modifier.weight(1f).fillMaxWidth()
            if (scroll) Column(body.verticalScroll(rememberScrollState()).padding(horizontal = BubuSpace.Screen).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
            else Column(body.padding(horizontal = BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
            if (footer != null) Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp), content = footer
            )
        }
    }
}

/**
 * Registration / onboarding frame with the shared curved aqua header (the splash's own shape, logo where the splash left it) and a staggered
 * cascade: pass each block through [BubuEnterItem] with an increasing index (60 ms apart, footer button last).
 */
@Composable
fun DriverCurvedPage(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, subtitle: String? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null, notice: (@Composable () -> Unit)? = null, backDescription: String? = null, footerIndex: Int = 6,
    content: @Composable ColumnScope.() -> Unit,
) {
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BubuBackground(modifier) {
        AquaCurveHeader()
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = top + AquaHeader.LogoCenterDp.dp - 75.dp).size(150.dp).graphicsLayer { scaleX = AquaHeader.LogoScale; scaleY = AquaHeader.LogoScale },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(150.dp).bubuShadow(y = 16.dp, blur = 40.dp, shape = RoundedCornerShape(42.dp), color = BubuColor.Blue, alpha = 0.18f).clip(RoundedCornerShape(42.dp)).background(BubuColor.Card.copy(alpha = 0.94f)))
            dz.kherja.app.ui.screens.safety.AppMark(driver = true, size = 120.dp)
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 8.dp).height(DriverTouchMin), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) GlassIconButton("arrow_back", onBack, size = DriverTouchMin, mirror = true, contentDescription = backDescription)
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
        Column(Modifier.fillMaxSize().padding(top = top + AquaHeader.HeightDp.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = BubuSpace.Screen).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BubuEnterItem(0) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = BubuType.title, textAlign = TextAlign.Center)
                        if (subtitle != null) Text(subtitle, style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                    }
                }
                if (notice != null) notice()
                content()
            }
            if (footer != null) BubuEnterItem(footerIndex) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = footer)
            }
        }
    }
}

/** White card shell (rounded-24, p20) used by summary / list sections. */
@Composable
fun WhiteCard(modifier: Modifier = Modifier, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = minOf(padding, 16.dp), content = content)
}

/** Label left, value right (Stitch "Financial Summary" rows). */
@Composable
fun LabeledAmountRow(label: String, value: String, modifier: Modifier = Modifier, valueColor: Color = BubuColor.Navy, labelColor: Color = BubuColor.TextSecondary, bold: Boolean = false) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = (if (bold) BubuType.label else BubuType.bodyLg).copy(color = labelColor), modifier = Modifier.weight(1f))
        Text(value, style = BubuType.label.copy(color = valueColor), maxLines = 1)
    }
}

/** Stitch status hero: 64 dp tinted circle with a 32 dp glyph, headline-md title and a secondary body (d15 / d35 / d60 frames). */
@Composable
fun DriverStatusHero(icon: String, title: String, modifier: Modifier = Modifier, body: String? = null, tone: BubuTone = BubuTone.Info) {
    val (bg, fg) = when (tone) {
        BubuTone.Success -> BubuColor.SuccessSoft to BubuColor.OnSuccessSoft
        BubuTone.Warning -> BubuColor.WarningSoft to BubuColor.OnWarningSoft
        BubuTone.Danger -> BubuColor.DangerSoft to BubuColor.OnDangerSoft
        BubuTone.Info -> BubuColor.LightBlue to BubuColor.OnLightBlue
        BubuTone.Neutral -> BubuColor.SurfaceHigh to BubuColor.Navy
    }
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp).bubuShadow(y = 6.dp, blur = 18.dp, shape = CircleShape).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 32.dp, tint = fg, filled = true) }
        Text(title, style = BubuType.heading, textAlign = TextAlign.Center)
        if (body != null) Text(body, style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
    }
}

/**
 * Crisp, resolution-independent hero for vehicles (Compose-drawn glyphs on the aqua gradient) — replaces the blurry cropped 3D photos.
 * [moto] null = both (welcome screen). It is an illustration, not the driver's real vehicle photo (the API has none).
 */
@Composable
fun DriverVehicleArt(modifier: Modifier = Modifier, moto: Boolean? = null, height: Dp = 140.dp, description: String? = null) {
    // board "Mon véhicule": white glass well with the violet CAR() / MOTO() art
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier.fillMaxWidth().height(height).whiteGlass(shape).vehicleWell(shape)
            .semantics { if (description != null) contentDescription = description },
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(Modifier.padding(bottom = 10.dp, start = 12.dp, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
            if (moto != true) BoardVehicleArt(BoardVehicle.Car, Modifier.height(height * 0.62f))
            if (moto != false) BoardVehicleArt(BoardVehicle.Moto, Modifier.height(height * 0.62f))
        }
    }
}
