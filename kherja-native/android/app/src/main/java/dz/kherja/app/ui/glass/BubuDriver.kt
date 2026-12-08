package dz.kherja.app.ui.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Driver-specific glass components (BUBU Driver reference: navy header, Go Online pill, 2x2 tiles, banner).

/** "BUBU Driver" wordmark of the navy header (blue-lit B, white remainder). */
@Composable
fun BubuDriverWordmark(driverWord: String, modifier: Modifier = Modifier) {
    val base = BubuType.title.toSpanStyle()
    val text: AnnotatedString = buildAnnotatedString {
        withStyle(base.copy(color = Color(0xFF00B4D8))) { append("B") }
        withStyle(base.copy(color = Color.White)) { append("UBU ") }
        withStyle(base.copy(color = Color.White.copy(alpha = 0.92f), fontSize = 22.sp)) { append(driverWord) }
    }
    androidx.compose.material3.Text(text, modifier, maxLines = 1)
}

/** Header row of the driver home: wordmark + glass bell. */
@Composable
fun BubuDriverTopRow(driverWord: String, bellDescription: String, unread: Int, onBell: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { BubuDriverWordmark(driverWord) }
        GlassIconButton("notifications", onBell, size = 44.dp, badge = unread, contentDescription = bellDescription)
    }
}

/** Big white glass pill: "● Go Online" / "● Go Offline". Dot is green to go online, burgundy to go offline. */
@Composable
fun BubuGoOnlineButton(label: String, goingOnline: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, loading: Boolean = false, enabled: Boolean = true) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Box(
        modifier.fillMaxWidth().height(68.dp).bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = Color.Black, alpha = 0.18f)
            .clip(shape).background(Brush.verticalGradient(listOf(Color.White, Color(0xFFEFF4F7))))
            .border(1.dp, GlassBorderBrush, shape).alpha(if (enabled) 1f else 0.55f)
            .pressScale({ if (enabled && !loading) onClick() }, enabled = enabled).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        // Online/offline transition: the dot cross-fades colour (state token) and the label fades through.
        val dot = androidx.compose.animation.animateColorAsState(if (goingOnline) BubuColor.Success else BubuColor.Burgundy, dz.kherja.app.ui.glass.motion.bubuMotion().state(), label = "goDot").value
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (loading) BubuSpinner() else Box(Modifier.size(26.dp).clip(CircleShape).background(dot))
            dz.kherja.app.ui.glass.motion.BubuStateContent(label, label = "goLabel") { t -> Text(t, style = BubuType.heading.copy(color = BubuColor.Navy), maxLines = 1) }
        }
    }
}

/** 2x2 quick-action tile: duotone glyph over a label (reference "Ride Requests / Deliveries / My Balance / Profile"). */
@Composable
fun BubuQuickTile(label: String, icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, badge: Int = 0, enabled: Boolean = true) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Box(
        modifier.height(118.dp).bubuShadow(shape = shape).clip(shape)
            .background(Brush.verticalGradient(listOf(BubuColor.Card.copy(alpha = 0.92f), BubuColor.Card.copy(alpha = 0.66f))))
            .border(1.dp, GlassBorderBrush, shape).alpha(if (enabled) 1f else 0.6f).pressScale(onClick, enabled = enabled)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box { BubuIcon(icon, size = 44.dp); if (badge > 0) BubuBadge(badge, Modifier.align(Alignment.TopEnd)) }
            Text(label, style = BubuType.label.copy(fontSize = 15.sp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "Drive Smart / Earn More" banner with the blue sedan bleeding off the trailing edge. */
@Composable
fun BubuDriverBanner(line1: String, line2: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Box(
        modifier.fillMaxWidth().height(112.dp).bubuShadow(shape = shape).clip(shape).background(BubuGradient.heroCard())
            .border(1.dp, GlassBorderBrush, shape).let { if (onClick != null) it.pressScale(onClick) else it }
    ) {
        BubuIllustration("photo_driver_banner_car", Modifier.fillMaxSize(), ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.Transparent), endX = 520f)))
        Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp)) {
            Text(line1, style = BubuType.heading.copy(color = BubuColor.Navy, fontSize = 22.sp))
            Text(line2, style = BubuType.heading.copy(color = BubuColor.Blue, fontSize = 22.sp))
        }
    }
}

enum class BubuTone { Success, Warning, Danger, Info, Neutral }

/** Large centred status block: 96 dp glass tile with a glyph, headline and body (verification / payment states). */
@Composable
fun BubuStatusHero(icon: String, title: String, modifier: Modifier = Modifier, body: String? = null, tone: BubuTone = BubuTone.Info) {
    val tint = when (tone) {
        BubuTone.Success -> BubuColor.SuccessSoft; BubuTone.Warning -> BubuColor.WarningSoft; BubuTone.Danger -> BubuColor.LightBurgundy
        BubuTone.Info -> BubuColor.LightBlue; BubuTone.Neutral -> null
    }
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassIconTile(icon, size = 96.dp, tint = tint)
        Text(title, style = BubuType.heading, textAlign = TextAlign.Center)
        if (body != null) Text(body, style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
    }
}

/** Thin countdown / progress bar (request expiry, document completeness, onboarding step). */
@Composable
fun BubuProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = BubuColor.Blue) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(BubuColor.Blue.copy(alpha = 0.14f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxSize().clip(CircleShape).background(color))
    }
}

/** Glass bar chart for earnings: one bar per entry, highlighted maximum in burgundy. */
@Composable
fun BubuBarChart(values: List<Float>, labels: List<String>, modifier: Modifier = Modifier, height: Dp = 130.dp) {
    val max = (values.maxOrNull() ?: 0f).takeIf { it > 0f } ?: 1f
    val top = values.indices.maxByOrNull { values[it] }
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = slot * 0.5f
            values.forEachIndexed { i, v ->
                val h = (size.height * (v / max)).coerceAtLeast(6.dp.toPx())
                val c = if (i == top && v > 0f) listOf(BubuColor.BurgundySoft, BubuColor.Burgundy) else listOf(BubuColor.BlueSoft, BubuColor.Blue)
                drawRoundRect(Brush.verticalGradient(c, startY = size.height - h, endY = size.height), Offset(i * slot + (slot - bw) / 2f, size.height - h), Size(bw, h), CornerRadius(10.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            labels.forEach { Text(it, style = BubuType.caption, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1) }
        }
    }
}

/** Step indicator for multi-step onboarding ("Step 2 of 4" + bar). */
@Composable
fun BubuStepBar(step: Int, total: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = BubuType.caption)
        BubuProgressBar(step.toFloat() / total.coerceAtLeast(1))
    }
}

/** Frosted info chip with a glyph (document row meta, vehicle plate…). */
@Composable
fun BubuInfoChip(text: String, icon: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Card.copy(alpha = 0.8f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) BubuIcon(icon, size = 16.dp)
        Text(text, style = BubuType.label, maxLines = 1)
    }
}

/** Selectable pill for filters on a navy background-free page (period / kind). */
@Composable
fun BubuSpacerV(h: Dp) = Spacer(Modifier.height(h))
@Composable
fun BubuSpacerH(w: Dp) = Spacer(Modifier.width(w))
@Composable
fun BubuFillMax(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) { content() }
