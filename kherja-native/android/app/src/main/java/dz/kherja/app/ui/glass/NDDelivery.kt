package dz.kherja.app.ui.glass

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.motion.bubuMotion

// Shared pieces of the Night Blue delivery / parcel screens (internal to that area).

internal val NDHeroBrush = Brush.verticalGradient(listOf(Color(0xFF0E1A33), Color(0xFF070D1A)))
internal val NDMuted = Color(0xFFC5D1E8)
internal val NDDarkButton = Color(0xFF223559)
internal val NDGreyPill = Color(0xFFEDF0F6)
internal val NDDash = Color(0xFF9AA8C4)

/** Round 48 dp button for dark hero screens. */
@Composable
internal fun NDDarkIconButton(icon: String, description: String, onClick: () -> Unit, mirror: Boolean = false) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(NDDarkButton).pressScale(onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { BubuIcon(icon, size = 22.dp, tint = Color.White, mirror = mirror) }
}

/**
 * Dark hero on top + white sheet (34 dp top corners, 44 x 5 handle) that springs up: the layout of the ride tracking / done artboards.
 * [hero] is centred in the dark area, [sheet] scrolls inside the white sheet, [footer] stays pinned at the bottom of the sheet.
 */
@Composable
internal fun NDHeroSheetPage(
    onBack: (() -> Unit)?, backDescription: String?, trailingIcon: String? = null, trailingDescription: String? = null, onTrailing: (() -> Unit)? = null,
    hero: @Composable ColumnScope.() -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    sheet: @Composable ColumnScope.() -> Unit,
) {
    val still = bubuMotion().reduced || LocalInspectionMode.current
    val rise = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { if (!still) rise.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 200f)) }
    Box(Modifier.fillMaxSize().background(NDHeroBrush)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) NDDarkIconButton("chevron_left", backDescription ?: "", onBack, mirror = true) else Spacer(Modifier.size(48.dp))
                Spacer(Modifier.weight(1f))
                if (trailingIcon != null && onTrailing != null) NDDarkIconButton(trailingIcon, trailingDescription ?: "", onTrailing) else Spacer(Modifier.size(48.dp))
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, content = hero)
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().graphicsLayer { translationY = rise.value * size.height }
                    .clip(RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)).background(Color.White)
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(BubuColor.OutlineVariant))
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(top = 18.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = sheet
                )
                if (footer != null) Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 16.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = footer
                )
            }
        }
    }
}

/** 96 dp blue circle + check with two soft halos; springs in with a small overshoot (still under Reduce Motion). */
@Composable
internal fun NDSuccessRing(modifier: Modifier = Modifier) {
    val still = bubuMotion().reduced || LocalInspectionMode.current
    val s = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { if (!still) s.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
    Box(modifier.size(150.dp).graphicsLayer { scaleX = s.value; scaleY = s.value; alpha = s.value.coerceIn(0f, 1f) }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(150.dp).clip(CircleShape).background(BubuColor.BlueSoft.copy(alpha = 0.08f)))
        Box(Modifier.size(122.dp).clip(CircleShape).background(BubuColor.BlueSoft.copy(alpha = 0.18f)))
        Box(Modifier.size(96.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon("check", size = 52.dp, tint = Color.White) }
    }
}

/** A big flat icon in a blue disc with soft halos (tracking hero). */
@Composable
internal fun NDHeroBadge(icon: String, modifier: Modifier = Modifier) {
    Box(modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(112.dp).clip(CircleShape).background(BubuColor.BlueSoft.copy(alpha = 0.10f)))
        Box(Modifier.size(88.dp).clip(CircleShape).background(BubuColor.BlueSoft.copy(alpha = 0.20f)))
        Box(Modifier.size(68.dp).clip(CircleShape).background(BubuColor.Blue), contentAlignment = Alignment.Center) { BubuIcon(icon, size = 34.dp, tint = Color.White) }
    }
}

/** "1,200 DZD" -> big number + smaller blue currency, keeping the locale's own ordering. */
@Composable
internal fun NDMoney(formatted: String, big: TextUnit, cur: TextUnit, numColor: Color, curColor: Color, modifier: Modifier = Modifier) {
    val m = Regex("[0-9٠-٩][0-9٠-٩.,٫٬   ]*[0-9٠-٩]|[0-9٠-٩]").find(formatted)
    val text = if (m == null) buildAnnotatedString { withStyle(SpanStyle(color = numColor)) { append(formatted) } } else buildAnnotatedString {
        val before = formatted.substring(0, m.range.first).trim()
        val after = formatted.substring(m.range.last + 1).trim()
        if (before.isNotEmpty()) { withStyle(SpanStyle(fontSize = cur, color = curColor)) { append(before) }; append(" ") }
        withStyle(SpanStyle(fontSize = big, color = numColor)) { append(m.value) }
        if (after.isNotEmpty()) { append(" "); withStyle(SpanStyle(fontSize = cur, color = curColor)) { append(after) } }
    }
    androidx.compose.material3.Text(text, modifier, style = BubuType.price.copy(fontSize = big, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = numColor), maxLines = 1)
}

@Composable
internal fun NDRouteDot(square: Boolean) {
    Box(Modifier.size(14.dp).clip(RoundedCornerShape(if (square) 4.dp else 7.dp)).background(if (square) BubuColor.Navy else BubuColor.Blue))
}

@Composable
internal fun NDRouteDash(modifier: Modifier = Modifier) {
    Canvas(modifier.padding(start = 6.dp).size(width = 2.dp, height = 16.dp)) {
        drawLine(NDDash, Offset(1.dp.toPx(), 0f), Offset(1.dp.toPx(), size.height), strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
    }
}

/** Read-only pickup / drop-off block: blue dot, dashed line, navy square (the Parcel artboard). */
@Composable
internal fun NDRouteStatic(pickup: String, dropoff: String, pickupLabel: String, dropoffLabel: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NDRouteDot(false)
            Column(Modifier.weight(1f)) {
                Text(pickupLabel, style = BubuType.caption.copy(fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                Text(pickup, style = BubuType.label.copy(fontSize = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(8.dp)); NDRouteDash(); Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            NDRouteDot(true)
            Column(Modifier.weight(1f)) {
                Text(dropoffLabel, style = BubuType.caption.copy(fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold))
                Text(dropoff, style = BubuType.label.copy(fontSize = 16.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** White list card: gradient tile with a flat white icon, bold title, grey subtitle, optional trailing block. */
@Composable
internal fun NDListCard(
    title: String, subtitle: String?, icon: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null,
    from: Color = Color(0xFF1E6FE0), to: Color = BubuColor.Navy, trailing: (@Composable () -> Unit)? = null,
) {
    GlassCard(modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), onClick = onClick, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(from, to))), contentAlignment = Alignment.Center) {
                BubuIcon(icon, size = 24.dp, tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = BubuType.label.copy(fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = BubuType.body.copy(fontSize = 13.sp, color = BubuColor.TextSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) trailing()
        }
    }
}

/** Navy summary card (price estimate / total). */
@Composable
internal fun NDSummaryCard(label: String, amount: String, note: String?, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(BubuColor.Navy).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = BubuType.body.copy(fontSize = 13.sp, color = NDMuted))
            NDMoney(amount, 30.sp, 17.sp, Color.White, BubuColor.BlueSoft)
        }
        if (note != null) Text(note, style = BubuType.body.copy(fontSize = 13.sp, color = NDMuted), textAlign = TextAlign.End, modifier = Modifier.width(120.dp))
    }
}

/** Light-grey pill action (refresh, view details) like "Annuler la course". */
@Composable
internal fun NDGreyPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String? = null, iconTint: Color = BubuColor.Navy) {
    Box(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(999.dp)).background(NDGreyPill).pressScale(onClick).semantics { contentDescription = text }.padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) BubuIcon(icon, size = 20.dp, tint = iconTint)
            Text(text, style = BubuType.button.copy(fontSize = 17.sp, color = BubuColor.Navy), maxLines = 2, textAlign = TextAlign.Center)
        }
    }
}

/** Light key / value block (F2F5FB, 22 dp) used inside white sheets. */
@Composable
internal fun NDSoftRow(label: String, value: String, modifier: Modifier = Modifier, bold: Boolean = false) {
    Row(modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = BubuType.body.copy(fontSize = 14.sp, color = BubuColor.TextSecondary), modifier = Modifier.weight(1f))
        Text(value, style = BubuType.label.copy(fontSize = if (bold) 16.sp else 15.sp), textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
    }
}

@Composable
internal fun NDSoftBlock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(BubuColor.Background).padding(horizontal = 16.dp, vertical = 8.dp), content = content)
}

@Composable
internal fun NDSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = BubuType.label.copy(fontSize = 14.sp), modifier = modifier.padding(start = 4.dp))
}

/** Size of a gap used between blocks, exposed so both files agree. */
internal val NDGap: Dp = 14.dp
