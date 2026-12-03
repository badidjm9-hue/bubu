package dz.kherja.app.ui.screens.driver.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.draw.clip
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
import dz.kherja.app.R
import dz.kherja.app.data.model.DriverApiError
import dz.kherja.app.ui.glass.*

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
    routeColor: Color = BubuColor.Burgundy, startColor: Color = BubuColor.Blue, endColor: Color = BubuColor.Burgundy,
    liveMap: (@Composable (Modifier) -> Unit)? = null,
) {
    val live = liveMap != null && !LocalInspectionMode.current
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFFF1F5FF), Color(0xFFF4F6FC))))) {
        if (live) { liveMap!!(Modifier.fillMaxSize()); return@Box }
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            // faint street grid
            val road = Color.White.copy(alpha = 0.55f)
            for (i in 1..5) drawLine(road, Offset(0f, h * i / 6f), Offset(w, h * i / 6f), 5.dp.toPx())
            for (i in 1..4) drawLine(road, Offset(w * i / 5f, 0f), Offset(w * i / 5f, h), 5.dp.toPx())
            if (start != null && end != null) {
                val a = Offset(w * start.x, h * start.y); val b = Offset(w * end.x, h * end.y)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo(a.x + (b.x - a.x) * 0.25f, a.y + (b.y - a.y) * 0.45f, a.x + (b.x - a.x) * 0.55f, a.y + (b.y - a.y) * 0.6f, b.x, b.y)
                }
                drawPath(path, routeColor, style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))
                fun dot(c: Offset, col: Color, r: Float) { drawCircle(Color.White, r + 3.dp.toPx(), c); drawCircle(col, r, c) }
                dot(a, startColor, 8.dp.toPx()); dot(b, endColor, 9.dp.toPx())
            }
        }
    }
}

/**
 * Map frame + rounded white request sheet (Stitch d22/d30/d33/d38/d43/d46): 380 dp map, the sheet overlaps it by 32 dp,
 * floating controls pinned to the top of the map.
 */
@Composable
fun DriverMapSheetScreen(
    modifier: Modifier = Modifier, mapHeight: Dp = 380.dp,
    map: @Composable (Modifier) -> Unit, topBar: @Composable BoxScope.() -> Unit,
    sheet: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().background(BubuColor.SurfaceLow)) {
        map(Modifier.fillMaxWidth().height(mapHeight))
        val shape = RoundedCornerShape(topStart = BubuRadius.Sheet, topEnd = BubuRadius.Sheet)
        Column(
            Modifier.fillMaxSize().padding(top = mapHeight - 32.dp)
                .bubuShadow(y = (-16).dp, blur = 40.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.14f)
                .clip(shape).background(Color.White.copy(alpha = 0.97f)).border(1.dp, Color.White, shape)
                .navigationBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween, content = sheet
        )
        Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 20.dp), content = topBar)
    }
}

/** Floating top controls of the map frames: leading circle, centre pill, trailing circle. */
@Composable
fun MapTopControls(
    leading: (@Composable () -> Unit)?, center: (@Composable () -> Unit)?, trailing: (@Composable () -> Unit)?, modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.size(44.dp)) { leading?.invoke() }
        center?.invoke()
        Box(Modifier.size(44.dp)) { trailing?.invoke() }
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
        if (avatarName != null) Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White).border(1.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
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

/** Decline (light burgundy) + primary action row (Stitch footer grid-cols-2 gap-3). */
@Composable
fun DeclineAcceptRow(
    declineText: String, onDecline: () -> Unit, acceptText: String, onAccept: () -> Unit, modifier: Modifier = Modifier,
    burgundy: Boolean = false, enabled: Boolean = true, loading: Boolean = false,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BubuButton(declineText, onDecline, Modifier.weight(1f), style = BubuButtonStyle.Destructive, height = 48.dp, enabled = !loading)
        BubuButton(acceptText, onAccept, Modifier.weight(1f), style = if (burgundy) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary, height = 48.dp, enabled = enabled, loading = loading)
    }
}

/** Plain top bar of the form-style Stitch frames: 44 px round back button, centred title, optional trailing chip. */
@Composable
fun DriverTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, backDescription: String? = null, centered: Boolean = true) {
    Box(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen).padding(top = 16.dp, bottom = 8.dp).height(44.dp)) {
        if (onBack != null) Box(Modifier.align(Alignment.CenterStart)) { GlassIconButton("arrow_back", onBack, mirror = true, contentDescription = backDescription) }
        if (centered) Text(title, style = BubuType.section, modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp), maxLines = 1, textAlign = TextAlign.Center)
        else Text(title, style = BubuType.heading, modifier = Modifier.align(Alignment.CenterStart).padding(start = if (onBack != null) 56.dp else 0.dp), maxLines = 1)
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

/** White card shell (rounded-24, p20) used by summary / list sections. */
@Composable
fun WhiteCard(modifier: Modifier = Modifier, padding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = padding, content = content)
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
