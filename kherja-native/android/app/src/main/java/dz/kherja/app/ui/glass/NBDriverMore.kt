package dz.kherja.app.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.BubuEnterItem
import dz.kherja.app.ui.glass.motion.bubuMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

// Night Blue building blocks of the DRIVER list / detail screens (dark rounded header over a mist body with white cards).
// Used by the earnings, account, commission, onboarding and scheduled screens of the driver app.

internal object NBPalette {
    val DarkTop = Color(0xFFFFFFFF)
    val DarkBottom = Color(0xFFEEF1F6)
    val Panel = Color(0xFFFFFFFF)
    val PanelLine = Color(0xFFE3E7EF)
    val Track = Color(0xFFEEF1F6)
    val Muted = Color(0xFF5B6782)
    val BarIdle = Color(0xFFE3E7EF)
    val TileBg = Color(0xFFEEF1F6)
    val Divider = Color(0xFFEDF0F6)
    val Footer = Color(0xFFF7F9FD)
    val Header: Brush get() = Brush.verticalGradient(listOf(Color.White, Color(0xFFF5F7FA)))
    val HeaderShape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
}

/** Round 44 dp button for dark headers (back). 48 dp touch target. */
@Composable
internal fun NBDarkIconButton(icon: String, onClick: () -> Unit, contentDescription: String?, modifier: Modifier = Modifier, mirror: Boolean = true) {
    Box(
        modifier.size(48.dp).pressScale(onClick).semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(NBPalette.Track), contentAlignment = Alignment.Center) {
            BubuIcon(icon, size = 22.dp, tint = BubuColor.Navy, mirror = mirror)
        }
    }
}

/** Dark rounded header block: back button, title, trailing slot, then [header] content (tabs, amounts, avatar...). */
@Composable
internal fun NBHeader(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null,
    backDescription: String? = null, header: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(
        // board: no header slab — back orb + 20 sp title straight on the lavender ground
        modifier.fillMaxWidth().statusBarsPadding()
            .padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBack != null || title.isNotBlank() || trailing != null) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (onBack != null) BoardBackOrb(onBack, backDescription)
            Box(Modifier.weight(1f)) {
                if (title.isNotBlank()) Text(title, style = BubuType.title.copy(color = BubuColor.TextPrimary, fontSize = if (onBack != null) 20.sp else 26.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2)
            }
            trailing?.invoke()
        }
        header?.invoke(this)
    }
}

/**
 * Same parameters as the old DriverFormPage: dark rounded header (back + title), mist body with white cards, sticky footer for the main action.
 * [header] adds content under the title inside the dark block.
 */
@Composable
internal fun NBDriverPage(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") centered: Boolean = true,
    footer: (@Composable ColumnScope.() -> Unit)? = null, notice: (@Composable () -> Unit)? = null, scroll: Boolean = true,
    backDescription: String? = null, header: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    BoardBackground(modifier) { Column(Modifier.fillMaxSize()) {
        NBHeader(title, onBack, trailing = trailing, backDescription = backDescription, header = header)
        if (notice != null) Box(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp)) { notice() }
        val body = Modifier.weight(1f).fillMaxWidth()
        if (scroll) Column(body.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        else Column(body.padding(horizontal = 20.dp).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
        if (footer != null) Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = footer
        )
    }
} }

/** Onboarding frame: same dark header, the subtitle sits under the title, the footer button enters last (BubuEnterItem). */
@Composable
internal fun NBDriverCurvedPage(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null, subtitle: String? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null, notice: (@Composable () -> Unit)? = null, backDescription: String? = null, footerIndex: Int = 6,
    content: @Composable ColumnScope.() -> Unit,
) {
    val head: (@Composable ColumnScope.() -> Unit)? = if (subtitle != null) ({ Text(subtitle, style = BubuType.bodyLg.copy(color = NBPalette.Muted)) }) else null
    val foot: (@Composable ColumnScope.() -> Unit)? = if (footer != null) ({
        BubuEnterItem(footerIndex, Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = footer) }
    }) else null
    NBDriverPage(title, onBack, modifier, trailing, footer = foot, notice = notice, backDescription = backDescription, header = head, content = content)
}

/** Pill button: Primary = navy (main action on light screens), Accent = blue. Same parameters as DriverButton; 56 dp (48 dp when [compact]). */
@Composable
internal fun NBButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, style: BubuButtonStyle = BubuButtonStyle.Primary,
    enabled: Boolean = true, loading: Boolean = false, leadingIcon: String? = null, trailingIcon: String? = null, compact: Boolean = false,
) = BubuButton(text, onClick, modifier, style, enabled, loading, leadingIcon, trailingIcon, height = if (compact) 48.dp else 56.dp)

/** Segmented tabs for dark headers: dark track, blue pill that glides to the selected tab. */
@Composable
internal fun NBDarkTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val n = tabs.size.coerceAtLeast(1)
    val m = bubuMotion()
    val pos by animateFloatAsState(selected.toFloat(), if (m.reduced) androidx.compose.animation.core.snap<Float>() else spring<Float>(dampingRatio = 0.8f, stiffness = 300f), label = "nbTabPill")
    val pill = RoundedCornerShape(BubuRadius.Pill)
    Row(
        modifier.fillMaxWidth().clip(pill).background(NBPalette.Track).padding(4.dp).drawBehind {
            val w = size.width / n
            val p = if (layoutDirection == LayoutDirection.Rtl) (n - 1 - pos) else pos
            drawRoundRect(BubuColor.Navy, topLeft = Offset(p * w, 0f), size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2f, size.height / 2f))
        }
    ) {
        tabs.forEachIndexed { i, label ->
            val sel = i == selected
            val fg by animateColorAsState(if (sel) Color.White else NBPalette.Muted, label = "nbTabFg")
            Box(
                Modifier.weight(1f).clip(pill).heightIn(min = 48.dp).pressScale({ onSelect(i) }).semantics { role = Role.Tab; this.selected = sel }.padding(horizontal = 4.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = BubuType.label.copy(color = fg, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold), maxLines = 2, textAlign = TextAlign.Center) }
        }
    }
}

/** Tinted rounded tile with a flat line icon (list rows, 44 dp). */
@Composable
internal fun NBIconTile(icon: String, modifier: Modifier = Modifier, size: Dp = 44.dp, bg: Color = NBPalette.TileBg, fg: Color = BubuColor.Blue) {
    Box(modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(bg), contentAlignment = Alignment.Center) { BubuIcon(icon, size = size * 0.5f, tint = fg) }
}

/** White grouped card (radius 28, soft navy shadow) that holds [NBGroupRow]s. */
@Composable
internal fun NBGroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Row of a grouped card: tinted icon tile, bold title, grey value / subtitle, optional badge and chevron. [divider] draws the hairline above it. */
@Composable
internal fun NBGroupRow(
    icon: String, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, value: String? = null, valueColor: Color = BubuColor.TextSecondary,
    danger: Boolean = false, badge: Int = 0, divider: Boolean = true,
) {
    @Suppress("UNUSED_VARIABLE") val unusedDivider = divider
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier.fillMaxWidth().heightIn(min = 60.dp).bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(Color.White)
            .pressScale(onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BubuOrb(icon, 40.dp, danger = danger)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.label.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (danger) BubuColor.Danger else BubuColor.TextPrimary), maxLines = 2)
            if (value != null) Text(value, style = BubuType.body.copy(color = valueColor), maxLines = 2)
        }
        if (badge > 0) BubuBadge(badge)
        Text("›", style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.mirrorInRtl())
    }
}

/** Big money amount: the number counts up to [value] (jumps with Reduce Motion), the currency is smaller and blue. */
@Composable
internal fun NBAmount(value: Double, modifier: Modifier = Modifier, size: TextUnit = 46.sp, color: Color = BubuColor.Navy) {
    val lang = bubuLang()
    val m = bubuMotion()
    val static = m.reduced || LocalInspectionMode.current
    val shown = remember { Animatable(if (static) value.toFloat() else 0f) }
    LaunchedEffect(value) { if (static) shown.snapTo(value.toFloat()) else shown.animateTo(value.toFloat(), m.counter()) }
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            BubuFormat.number(shown.value.roundToInt().toLong(), lang),
            style = BubuType.display.copy(color = color, fontSize = size, lineHeight = size * 1.1f, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03f * size.value).sp), maxLines = 1
        )
        Text(BubuFormat.currency(lang), style = BubuType.heading.copy(color = if (color == Color.White) Color(0xFFE4DCFF) else BubuColor.Navy, fontSize = size * 0.48f, fontWeight = FontWeight.Bold), maxLines = 1, modifier = Modifier.padding(bottom = 4.dp))
    }
}

/** Bar chart for a dark header: rounded bars grow from the baseline with a spring, the last (current) bar is light blue. */
@Composable
internal fun NBBarChart(values: List<Float>, labels: List<String>, modifier: Modifier = Modifier, height: Dp = 96.dp) {
    val max = (values.maxOrNull() ?: 0f).takeIf { it > 0f } ?: 1f
    val m = bubuMotion()
    val static = m.reduced || LocalInspectionMode.current
    val bars = remember(values.size) { List(values.size) { Animatable(if (static) 1f else 0f) } }
    LaunchedEffect(values, static) {
        bars.forEachIndexed { i, a ->
            val target = (values.getOrElse(i) { 0f } / max).coerceIn(0f, 1f)
            if (static) a.snapTo(target) else launch { delay(i * 45L); a.animateTo(target, spring(dampingRatio = 0.62f, stiffness = 180f)) }
        }
    }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = (slot * 0.6f).coerceAtMost(34.dp.toPx())
            val r = 10.dp.toPx()
            values.forEachIndexed { i, v ->
                val f = bars.getOrNull(i)?.value ?: 1f
                val minH = if (v > 0f) 6.dp.toPx() * f.coerceIn(0f, 1f) else 3.dp.toPx()
                val h = (size.height * f).coerceAtLeast(minH).coerceAtMost(size.height)
                // board "Gains": lavender bars, the current one in a violet gradient
                drawRoundRect(
                    if (i == values.lastIndex) Brush.verticalGradient(listOf(Color(0xFF7B55F0), BubuColor.Navy), startY = size.height - h, endY = size.height) else androidx.compose.ui.graphics.SolidColor(BubuColor.OutlineVariant),
                    topLeft = Offset(i * slot + (slot - bw) / 2f, size.height - h), size = Size(bw, h), cornerRadius = CornerRadius(r, r)
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            labels.forEachIndexed { i, l ->
                Text(
                    l, style = BubuType.caption.copy(color = if (i == labels.lastIndex) BubuColor.Navy else NBPalette.Muted, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1
                )
            }
        }
    }
}

/** Status block for a dark header: translucent tile with a tone-coloured icon, white title, muted body. */
@Composable
internal fun NBStatusHeader(icon: String, title: String, body: String? = null, tone: BubuTone = BubuTone.Info, modifier: Modifier = Modifier) {
    val fg = when (tone) {
        BubuTone.Success -> BubuColor.SuccessSoft; BubuTone.Warning -> BubuColor.WarningSoft; BubuTone.Danger -> BubuColor.DangerSoft
        BubuTone.Info -> BubuColor.Blue; BubuTone.Neutral -> BubuColor.Navy
    }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        NBIconTile(icon, size = 56.dp, bg = BubuColor.Navy.copy(alpha = 0.05f), fg = fg)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = BubuType.heading.copy(color = BubuColor.Navy, fontWeight = FontWeight.ExtraBold))
            if (body != null) Text(body, style = BubuType.body.copy(color = NBPalette.Muted))
        }
    }
}

/** Dark panel (navy fill + 1 dp line) used for the "commission to pay" style cards and meta blocks. */
@Composable
internal fun NBDarkPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(BubuColor.Navy).padding(20.dp), content = content)
}

/** List row of the Night Blue language: white 24 dp card, 46 dp tinted icon tile, bold title, grey subtitle, optional trailing slot. */
@Composable
internal fun NBListRow(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, icon: String? = null, onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null, showChevron: Boolean = false,
) {
    val shape = RoundedCornerShape(24.dp)
    val base = modifier.fillMaxWidth().bubuShadow(y = 4.dp, blur = 16.dp, shape = shape, color = BubuColor.Navy, alpha = 0.06f).clip(shape).background(Color.White)
    Row(
        (if (onClick != null) base.pressScale(onClick) else base).heightIn(min = 72.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (icon != null) NBIconTile(icon, size = 46.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.bodyLg.copy(fontWeight = FontWeight.Bold), maxLines = 2)
            if (subtitle != null) Text(subtitle, style = BubuType.body.copy(color = BubuColor.TextSecondary, fontSize = 13.sp), maxLines = 2)
        }
        if (trailing != null) trailing()
        if (showChevron) Text("›", style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.mirrorInRtl())
    }
}

/** "Step 2 of 3" + thin progress bar for a dark header; the fill springs to the step. */
@Composable
internal fun NBStepBar(step: Int, total: Int, label: String, modifier: Modifier = Modifier) {
    val m = bubuMotion()
    val target = step.toFloat() / total.coerceAtLeast(1)
    val f by animateFloatAsState(target, if (m.reduced) androidx.compose.animation.core.snap<Float>() else spring<Float>(dampingRatio = 0.8f, stiffness = 200f), label = "nbStep")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = BubuType.label.copy(color = NBPalette.Muted))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(NBPalette.Track)) {
            Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(BubuColor.Navy))
        }
    }
}
