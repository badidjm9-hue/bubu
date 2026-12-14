package dz.kherja.app.ui.glass

import dz.kherja.app.ui.glass.motion.drawTrimmedPath
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// ============================================================================ pure logic (unit-tested)
/** Currency + number formatting. One helper for every amount in the app: "850 DZD" / "850 دج" / "850 DA". */
object BubuFormat {
    /** Currency suffix per language: English "DZD", Arabic "دج", French "DA". */
    fun currency(lang: String): String = when (lang) { "ar" -> "دج"; "fr" -> "DA"; else -> "DZD" }

    /** Grouping separator per language: en "," · fr narrow no-break space · ar "," (Algerian Arabic uses Latin digits). */
    private fun group(lang: String): String = if (lang == "fr") " " else ","

    fun number(value: Long, lang: String): String {
        val neg = value < 0
        val digits = kotlin.math.abs(value).toString()
        val sb = StringBuilder()
        digits.forEachIndexed { i, c ->
            if (i > 0 && (digits.length - i) % 3 == 0) sb.append(group(lang))
            sb.append(c)
        }
        return (if (neg) "-" else "") + sb.toString()
    }

    /** Amounts are whole dinars in the product (fares are rounded server side); rounds half-up. */
    fun money(amount: Double, lang: String): String = number(amount.roundToInt().toLong(), lang) + " " + currency(lang)

    fun distanceKm(km: Double, lang: String): String {
        val r = (km * 10).roundToInt() / 10.0
        val s = if (r % 1.0 == 0.0) r.toInt().toString() else r.toString()
        return if (lang == "ar") "$s كم" else "$s km"
    }
}

/** Passenger fare stepper rules. The SERVER owns the estimate; the passenger may propose within 50%–300% of it. */
object FareStepper {
    const val STEP = 10
    const val MIN_FACTOR = 0.5
    const val MAX_FACTOR = 3.0

    fun min(estimate: Double): Int = (ceil(estimate * MIN_FACTOR / STEP) * STEP).toInt().coerceAtLeast(STEP)
    fun max(estimate: Double): Int = (floor(estimate * MAX_FACTOR / STEP) * STEP).toInt().coerceAtLeast(min(estimate))
    fun clamp(value: Double, estimate: Double): Int = value.roundToInt().coerceIn(min(estimate), max(estimate))
    fun step(current: Double, up: Boolean, estimate: Double): Int {
        val snapped = (Math.round(current / STEP) * STEP).toDouble()
        val moved = if (up) { if (snapped > current) snapped else snapped + STEP } else { if (snapped < current) snapped else snapped - STEP }
        return clamp(moved, estimate)
    }
    fun canDecrease(current: Double, estimate: Double) = current > min(estimate)
    fun canIncrease(current: Double, estimate: Double) = current < max(estimate)
    fun isWithinBounds(value: Double, estimate: Double) = value >= min(estimate) && value <= max(estimate)
}

/** Input validation shared by the auth / forms screens. Returns true when acceptable. */
object BubuValidation {
    /** Algerian mobile: optional +213/00213/0 prefix then 9 digits; we accept 9–13 digits overall. */
    fun phone(input: String): Boolean {
        val digits = input.filter { it.isDigit() }
        return digits.length in 9..13
    }
    fun name(input: String): Boolean = input.trim().length >= 2
    fun otp(input: String): Boolean = input.length == 4 && input.all { it.isDigit() }
    /** Delivery PIN: 6 digits (CONTRACTS_V2 §1) or legacy 4. Use PinLogic.isComplete when the order's length is known. */
    fun pin(input: String): Boolean = (input.length == 4 || input.length == 6) && input.all { it.isDigit() }
    fun email(input: String): Boolean = input.isBlank() || Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$").matches(input.trim())
}

// ============================================================================ locale helpers
@Composable
fun bubuLang(): String = LocalConfiguration.current.locales.get(0)?.language ?: "en"

/** Locale-aware amount, e.g. "850 DZD". */
@Composable
fun money(amount: Double): String = BubuFormat.money(amount, bubuLang())

// ============================================================================ page scaffold
/**
 * Standard glass page: reference background, top bar (glass back circle + bold title), a scrolling column and an optional
 * sticky footer (primary CTA) on a soft glass strip. Pass [scroll] = false for screens that manage their own lazy list.
 */
@Composable
fun BubuPage(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backDescription: String? = null,
    subtitle: String? = null,
    trailingIcon: String? = null,
    onTrailing: (() -> Unit)? = null,
    trailingBadge: Int = 0,
    notice: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    scroll: Boolean = true,
    spacing: Dp = 14.dp,
    /** Space under the last item: pushed pages clear the system nav bar, tab pages pass the floating-nav clearance. */
    bottomInset: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bottomPad = 16.dp + (if (footer == null) bottomInset.coerceAtLeast(bubuSystemBottom(0.dp)) else 0.dp)
    BubuBackground(modifier) {
        Column(Modifier.fillMaxSize()) {
            BubuTopBar(title, onBack = onBack, trailingIcon = trailingIcon, onTrailing = onTrailing, trailingBadge = trailingBadge, subtitle = subtitle, backDescription = backDescription)
            if (notice != null) Box(Modifier.padding(horizontal = BubuSpace.Screen).padding(bottom = 8.dp)) { notice() }
            val body = Modifier.weight(1f).fillMaxWidth()
            if (scroll) {
                Column(
                    body.verticalScroll(rememberScrollState()).padding(horizontal = BubuSpace.Screen).padding(bottom = bottomPad),
                    verticalArrangement = Arrangement.spacedBy(spacing), content = content
                )
            } else {
                Column(body.padding(horizontal = BubuSpace.Screen), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
            }
            if (footer != null) {
                Column(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.6f))))
                        .navigationBarsPadding().imePadding().padding(horizontal = BubuSpace.Screen, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = footer
                )
            }
        }
    }
}

// ============================================================================ choice / toggle / info
/** Selectable pill (filters, categories, tip amounts): blue when selected, glass when not. */
@Composable
fun BubuChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null) {
    val bg by animateColorAsState(if (selected) BubuColor.Blue else BubuColor.Card.copy(alpha = 0.78f), label = "chipBg")
    val fg = if (selected) Color.White else BubuColor.Navy
    Row(
        modifier.bubuShadow(y = 3.dp, blur = 10.dp, shape = RoundedCornerShape(BubuRadius.Pill))
            .clip(RoundedCornerShape(BubuRadius.Pill)).background(bg)
            .border(1.dp, if (selected) BubuColor.Blue else BubuColor.Outline.copy(alpha = 0.5f), RoundedCornerShape(BubuRadius.Pill))
            .heightIn(min = 48.dp).pressScale(onClick).padding(horizontal = 16.dp, vertical = 10.dp).semantics { contentDescription = text; this.selected = selected },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) BubuIcon(icon, size = 18.dp, tint = if (selected) Color.White else null)
        Text(text, style = BubuType.label.copy(color = fg), maxLines = 2)
    }
}

/** Glass card that is a single choice (vehicle, payment method, category). Selected = 2 px blue ring + radio dot. */
@Composable
fun GlassOptionCard(
    selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Box(
        modifier.fillMaxWidth().bubuShadow(shape = shape).clip(shape)
            .background(Brush.verticalGradient(listOf(BubuColor.Card.copy(alpha = 0.92f), BubuColor.Card.copy(alpha = 0.62f))))
            .border(if (selected) 2.dp else 1.dp, if (selected) SolidColor(BubuColor.Blue) else SolidColor(BubuColor.Outline.copy(alpha = 0.35f)), shape)
            .pressScale(onClick, enabled = enabled)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), content = content)
            BubuRadio(selected)
        }
    }
}

@Composable
fun BubuRadio(selected: Boolean) {
    Box(
        Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (selected) BubuColor.Blue else BubuColor.TextTertiary, CircleShape),
        contentAlignment = Alignment.Center
    ) { if (selected) Box(Modifier.size(11.dp).clip(CircleShape).background(BubuColor.Blue)) }
}

@Composable
fun BubuSwitch(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val track by animateColorAsState(if (checked) BubuColor.Blue else BubuColor.TextTertiary.copy(alpha = 0.45f), label = "swTrack")
    // 52 x 48 dp touch target around the 52 x 32 track; real switch semantics (TalkBack: "switch, on/off").
    Box(
        modifier.size(width = 52.dp, height = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onChange(it) }),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(width = 52.dp, height = 32.dp).clip(RoundedCornerShape(BubuRadius.Pill)).background(track).padding(3.dp)) {
            Box(
                Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart).size(26.dp)
                    .bubuShadow(y = 2.dp, blur = 6.dp, shape = CircleShape).clip(CircleShape).background(BubuColor.Card)
            )
        }
    }
}

/** Settings row with a trailing switch. */
@Composable
fun GlassToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, subtitle: String? = null, icon: String? = null) {
    GlassListRow(title, modifier, subtitle = subtitle, icon = icon, trailing = { BubuSwitch(checked, onChange) })
}

/** Label : value row used by receipts / details (label secondary, value bold, right aligned). */
@Composable
fun BubuInfoRow(label: String, value: String, modifier: Modifier = Modifier, emphasize: Boolean = false, valueColor: Color = BubuColor.Navy) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = BubuType.bodySm, modifier = Modifier.weight(0.45f))
        Spacer(Modifier.width(10.dp))
        Text(
            value, style = (if (emphasize) BubuType.priceSm else BubuType.label.copy(fontSize = 14.sp)).copy(color = valueColor),
            modifier = Modifier.weight(0.55f), textAlign = TextAlign.End
        )
    }
}

@Composable
fun BubuDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(BubuColor.TextTertiary.copy(alpha = 0.18f)))
}

/** Inline validation / error line (burgundy, with the error glyph). */
@Composable
fun BubuInlineError(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BubuIcon("error_circle", size = 16.dp)
        Text(text, style = BubuType.caption.copy(color = BubuColor.Burgundy), modifier = Modifier.weight(1f))
    }
}

// ============================================================================ fare stepper + rating + OTP + PIN
/** Reference fare control (map phone): big price between glass minus / plus circles. */
@Composable
fun BubuStepper(
    valueText: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier,
    canMinus: Boolean = true, canPlus: Boolean = true, minusDescription: String? = null, plusDescription: String? = null, caption: String? = null,
) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.alpha50(canMinus)) { GlassIconButton("minus", { if (canMinus) onMinus() }, size = 44.dp, contentDescription = minusDescription) }
            Text(valueText, style = BubuType.price.copy(color = BubuColor.Navy), textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false))
            Box(Modifier.alpha50(canPlus)) { GlassIconButton("plus", { if (canPlus) onPlus() }, size = 44.dp, contentDescription = plusDescription) }
        }
        if (caption != null) Text(caption, style = BubuType.caption, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
    }
}

private fun Modifier.alpha50(enabled: Boolean): Modifier = if (enabled) this else this.alpha(0.45f)

/** 1–5 star rating (tap to set). */
@Composable
fun BubuStarRating(stars: Int, onChange: ((Int) -> Unit)?, modifier: Modifier = Modifier, size: Dp = 44.dp, starDescription: @Composable (Int) -> String = { it.toString() }) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..5) {
            val on = i <= stars
            val desc = starDescription(i)
            Box(
                Modifier.size(size).let { m -> if (onChange != null) m.pressScale({ onChange(i) }) else m }.semantics { contentDescription = desc },
                contentAlignment = Alignment.Center
            ) { BubuIcon("star", size = size * 0.78f, filled = on, tint = if (on) BubuColor.Blue else BubuColor.OutlineVariant) }
        }
    }
}

/** Code boxes (OTP 4, delivery PIN 4 legacy / 6 new). One hidden text field drives the boxes; 6 boxes are narrower so they fit 360 dp. */
@Composable
fun BubuCodeBoxes(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, length: Int = 4, error: Boolean = false, enabled: Boolean = true) {
    BasicTextField(
        value = value, onValueChange = { onChange(it.filter(Char::isDigit).take(length)) }, enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true,
        cursorBrush = SolidColor(Color.Transparent), textStyle = BubuType.title.copy(color = Color.Transparent),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { _ ->
            val wide = length <= 4
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (wide) 12.dp else 8.dp, Alignment.CenterHorizontally)) {
                for (i in 0 until length) {
                    val c = value.getOrNull(i)
                    val shape = RoundedCornerShape(BubuRadius.Input)
                    val focus = i == value.length
                    Box(
                        Modifier.size(width = if (wide) 62.dp else 46.dp, height = if (wide) 68.dp else 60.dp).bubuShadow(y = 4.dp, blur = 14.dp, shape = shape).clip(shape)
                            .background(if (c != null) BubuColor.LightBlue.copy(alpha = 0.3f) else Color.White)
                            .border(if (error) 2.dp else if (focus) 2.dp else 1.dp, if (error) BubuColor.Burgundy else if (focus || c != null) BubuColor.Blue else BubuColor.OutlineVariant.copy(alpha = 0.6f), shape),
                        contentAlignment = Alignment.Center
                    ) { Text(c?.toString() ?: "", style = BubuType.title) }
                }
            }
        }
    )
}

/** Read-only PIN display (parcel / delivery PIN shown to the sender — never a QR). */
@Composable
fun BubuPinDisplay(pin: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
        pin.forEach { ch ->
            val shape = RoundedCornerShape(BubuRadius.Input)
            Box(
                Modifier.size(width = 62.dp, height = 72.dp).bubuShadow(shape = shape, color = BubuColor.Blue).clip(shape)
                    .background(BubuGradient.primary()), contentAlignment = Alignment.Center
            ) { Text(ch.toString(), style = BubuType.display.copy(color = Color.White)) }
        }
    }
}

/** Onboarding dots: selected is a wide blue pill (reference: blue pill + two grey dots). */
@Composable
fun BubuPageDots(count: Int, selected: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until count) {
            val sel = i == selected
            Box(Modifier.height(8.dp).width(if (sel) 28.dp else 8.dp).clip(CircleShape).background(if (sel) BubuColor.Blue else BubuColor.OutlineVariant))
        }
    }
}

/** Text block with title + body for list rows that need a second line beyond GlassListRow (e.g. wrap-friendly). */
@Composable
fun BubuTwoLine(title: String, subtitle: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = BubuType.label.copy(fontSize = 15.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, style = BubuType.bodySm, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

// ============================================================================ map
/**
 * Route map. With a real Google Maps key the app shows the live map via [liveMap]; otherwise (and in previews) a
 * stylised drawn map (light base, road grid, park, water) with a burgundy route, pickup/destination pins and an optional
 * moving vehicle. The drawn route is a SCHEMATIC, not the real road geometry: a "Route preview" chip says so.
 */
@Composable
fun BubuMapView(
    modifier: Modifier = Modifier, progress: Float? = null, showRoute: Boolean = true, previewChip: String? = null,
    liveMap: (@Composable (Modifier) -> Unit)? = null,
) {
    val live = liveMap != null && !LocalInspectionMode.current && hasMapsKey()
    // Route draws in once (path trim, reference surface-in easing); Reduce Motion → full route at once.
    val draw = dz.kherja.app.ui.glass.motion.rememberRouteDraw(showRoute)
    Box(modifier.clip(RoundedCornerShape(0.dp))) {
        if (live) liveMap!!(Modifier.fillMaxSize()) else {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                drawRect(Brush.verticalGradient(listOf(Color(0xFFE6F8FD), Color(0xFFDBF5FF))))
                // water (top-right bay) and park (left)
                drawOval(Color(0xFF8ADFF2).copy(alpha = 0.55f), Offset(w * 0.62f, -h * 0.12f), Size(w * 0.7f, h * 0.30f))
                drawRoundRect(Color(0xFFCDEBD6).copy(alpha = 0.75f), Offset(w * 0.02f, h * 0.30f), Size(w * 0.16f, h * 0.20f), CornerRadius(24f, 24f))
                // city blocks + street grid
                val road = Color.White
                val blk = Color(0xFFCDEEF7)
                for (r in 0..6) for (c in 0..4) {
                    val bx = w * (0.04f + c * 0.22f); val by = h * (0.02f + r * 0.15f)
                    drawRoundRect(blk, Offset(bx, by), Size(w * 0.18f, h * 0.115f), CornerRadius(14f, 14f))
                }
                for (r in 0..6) drawLine(road, Offset(0f, h * (0.135f + r * 0.15f)), Offset(w, h * (0.135f + r * 0.15f)), 10f)
                for (c in 0..4) drawLine(road, Offset(w * (0.225f + c * 0.22f), 0f), Offset(w * (0.225f + c * 0.22f), h), 10f)
                if (showRoute) {
                    val p = Path().apply {
                        moveTo(w * 0.30f, h * 0.20f); lineTo(w * 0.30f, h * 0.42f); lineTo(w * 0.52f, h * 0.42f)
                        lineTo(w * 0.52f, h * 0.27f); lineTo(w * 0.74f, h * 0.27f); lineTo(w * 0.74f, h * 0.58f)
                    }
                    drawTrimmedPath(p, draw, BubuColor.Burgundy, 5.dp.toPx())
                    if (progress != null) {
                        val q = Path().apply { moveTo(w * 0.30f, h * 0.20f); lineTo(w * 0.30f, h * 0.42f); lineTo(w * 0.30f + (w * 0.22f) * ((progress * 3f - 1f).coerceIn(0f, 1f)), h * 0.42f) }
                        drawPath(q, BubuColor.Blue, style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    pin(Offset(w * 0.30f, h * 0.20f), BubuColor.Burgundy)
                    pin(Offset(w * 0.74f, h * 0.58f), BubuColor.Blue)
                }
            }
        }
        if (!live && previewChip != null) {
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp)) { StatusBadge(previewChip, BubuStatus.Neutral) }
        }
    }
}

@Composable
private fun hasMapsKey(): Boolean {
    val ctx = LocalContext.current
    return remember { dz.kherja.app.ui.shared.hasGoogleMapsApiKey(ctx) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pin(at: Offset, color: Color) {
    val r = 11.dp.toPx()
    drawCircle(Color.Black.copy(alpha = 0.12f), r + 3.dp.toPx(), at + Offset(0f, 3.dp.toPx()))
    drawCircle(Color.White, r + 3.dp.toPx(), at)
    drawCircle(color, r, at)
    drawCircle(Color.White, r * 0.38f, at)
}

// ============================================================================ map + sheet layout, route card, driver card
/** Reference "map phone" layout: full-bleed map, glass back / locate circles on top, rounded glass sheet anchored at the bottom. */
@Composable
fun BubuMapSheetLayout(
    modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, backDescription: String? = null,
    topEndIcon: String? = null, onTopEnd: (() -> Unit)? = null, topEndDescription: String? = null,
    map: @Composable (Modifier) -> Unit, sheet: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxSize().background(BubuColor.Background)) {
        map(Modifier.fillMaxSize())
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (onBack != null) GlassIconButton("chevron_left", onBack, mirror = true, contentDescription = backDescription) else Spacer(Modifier.size(44.dp))
            if (topEndIcon != null && onTopEnd != null) GlassIconButton(topEndIcon, onTopEnd, contentDescription = topEndDescription)
        }
        val shape = RoundedCornerShape(topStart = BubuRadius.Sheet, topEnd = BubuRadius.Sheet)
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().bubuShadow(y = (-6).dp, blur = 30.dp, shape = shape, alpha = BubuElevation.FloatAlpha)
                .clip(shape).background(Brush.verticalGradient(listOf(BubuColor.Card.copy(alpha = 0.97f), BubuColor.Card.copy(alpha = 0.90f))))
                .border(1.dp, GlassBorderBrush, shape)
                .navigationBarsPadding().imePadding().padding(horizontal = BubuSpace.Screen).padding(top = 20.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp), content = sheet
        )
    }
}


/** Pickup → destination card (blue ring dot, burgundy dot, divider) — reference "Confirm Your Ride" rows. */
@Composable
fun BubuRouteCard(pickup: String, dropoff: String, modifier: Modifier = Modifier, pickupLabel: String? = null, dropoffLabel: String? = null, onPickup: (() -> Unit)? = null, onDropoff: (() -> Unit)? = null) {
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().let { if (onPickup != null) it.pressScale(onPickup) else it }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).border(4.dp, BubuColor.Blue, CircleShape).background(BubuColor.Card))
            Column(Modifier.weight(1f)) {
                if (pickupLabel != null) Text(pickupLabel, style = BubuType.caption)
                Text(pickup, style = BubuType.label.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        BubuDivider()
        Row(
            Modifier.fillMaxWidth().let { if (onDropoff != null) it.pressScale(onDropoff) else it }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(BubuColor.Burgundy))
            Column(Modifier.weight(1f)) {
                if (dropoffLabel != null) Text(dropoffLabel, style = BubuType.caption)
                Text(dropoff, style = BubuType.label.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Reference driver card: avatar, name, rating line, round call + message buttons. */
@Composable
fun BubuDriverCard(
    name: String, subtitle: String?, modifier: Modifier = Modifier, ratingText: String? = null,
    onCall: (() -> Unit)? = null, onMessage: (() -> Unit)? = null, callDescription: String? = null, messageDescription: String? = null,
) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BubuAvatar(name, size = 56.dp)
            Column(Modifier.weight(1f)) {
                Text(name, style = BubuType.section.copy(fontSize = 17.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ratingText != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BubuIcon("star", size = 15.dp, tint = BubuColor.Star)
                    Text(ratingText, style = BubuType.bodySm, maxLines = 1)
                }
                if (subtitle != null) Text(subtitle, style = BubuType.bodySm, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (onCall != null) GlassIconButton("phone", onCall, contentDescription = callDescription)
            if (onMessage != null) GlassIconButton("chat", onMessage, contentDescription = messageDescription)
        }
    }
}

/** Large soft-3D hero area (illustration over a pale blue gradient) used by onboarding, tracking and success screens. */
@Composable
fun BubuHeroArt(illustration: String, modifier: Modifier = Modifier, height: Dp = 220.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(BubuRadius.Sheet)).background(BubuGradient.heroCard().let { Brush.verticalGradient(listOf(Color(0xFFDBF5FF), Color(0xFFF5FAFD))) })) {
        BubuIllustration(illustration, Modifier.fillMaxSize().padding(8.dp))
    }
}
