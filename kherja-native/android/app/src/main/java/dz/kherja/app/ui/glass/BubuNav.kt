package dz.kherja.app.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================ bottom navigation
data class BubuNavItem(val key: String, val label: String, val icon: String, val badge: Int = 0)

/**
 * Floating glass bottom bar (reference: Home / My Trips / Wallet / Profile). Selected item turns
 * BUBU blue with a soft spring scale; a pill highlight sits behind it. Items are equally weighted so
 * 3 (driver reference) to 5 items lay out evenly. Respects the system navigation-bar inset.
 */
@Composable
fun BubuBottomBar(items: List<BubuNavItem>, selectedKey: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    // Stitch: floating full-pill, bg-surface/95, white border, px16 py10, shadow 0 16 40 -8 navy .16, 22px glyph + label-sm.
    // Selected = BUBU blue + FILLED glyph; others = on-surface-variant. No highlight pill.
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Box(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(
            Modifier.fillMaxWidth()
                .bubuShadow(y = 16.dp, blur = 40.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.16f)
                .clip(shape).background(Color.White.copy(alpha = 0.95f)).border(1.dp, Color.White, shape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item.key == selectedKey
                val tint by animateColorAsState(if (selected) BubuColor.Blue else BubuColor.TextSecondary, tween(BubuMotion.Fast), label = "navTint")
                val s by animateFloatAsState(if (selected) 1.06f else 1f, spring(BubuMotion.SpringDamping, BubuMotion.SpringStiffness), label = "navScale")
                Column(
                    Modifier.weight(1f).pressScale({ onSelect(item.key) }, pressed = 0.96f),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(Modifier.scale(s)) {
                        BubuIcon(item.icon, size = 22.dp, tint = tint, filled = selected)
                        if (item.badge > 0) BubuBadge(item.badge, Modifier.align(Alignment.TopEnd))
                    }
                    Text(item.label, style = BubuType.labelSm.copy(color = tint), maxLines = 1, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

// ============================================================================ top bar
/** Reference top bar: glass back circle · bold navy title · optional trailing glass circle. */
@Composable
fun BubuTopBar(
    title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null,
    trailingIcon: String? = null, onTrailing: (() -> Unit)? = null, trailingBadge: Int = 0, subtitle: String? = null,
    backDescription: String? = null,
) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = BubuSpace.Screen, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (onBack != null) GlassIconButton("chevron_left", onBack, mirror = true, contentDescription = backDescription ?: "Back")
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.heading, maxLines = 1)
            if (subtitle != null) Text(subtitle, style = BubuType.bodySm, maxLines = 1)
        }
        if (trailingIcon != null && onTrailing != null) GlassIconButton(trailingIcon, onTrailing, badge = trailingBadge)
    }
}

/** Large greeting header of the home screen: "Good morning," + blue name · bell · avatar. */
@Composable
fun BubuGreetingHeader(
    greeting: String, name: String, modifier: Modifier = Modifier, notifications: Int = 0,
    onBell: () -> Unit = {}, onAvatar: () -> Unit = {},
) {
    // Stitch header: px16 pt24 pb16; greeting body-sm secondary, name headline-md navy; 44px bell with burgundy dot + 44px avatar.
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(greeting, style = BubuType.bodySm.copy(color = BubuColor.TextSecondary))
            Text(name, style = BubuType.heading, maxLines = 1)
        }
        GlassIconButton("notifications", onBell, size = 44.dp, dot = notifications > 0)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.pressScale(onAvatar)) { BubuAvatar(name, size = 44.dp) }
    }
}

// ============================================================================ tabs
/** Segmented glass tabs (reference admin: Overview / Rides / Deliveries) with an animated blue pill. */
@Composable
fun BubuSegmentedTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().bubuShadow(y = 4.dp, blur = 14.dp, shape = RoundedCornerShape(BubuRadius.Pill))
            .clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White.copy(alpha = 0.7f))
            .border(1.dp, GlassBorderBrush, RoundedCornerShape(BubuRadius.Pill)).padding(4.dp)
    ) {
        tabs.forEachIndexed { i, label ->
            val sel = i == selected
            val bg by animateColorAsState(if (sel) BubuColor.Blue else Color.Transparent, label = "tabBg")
            val fg by animateColorAsState(if (sel) Color.White else BubuColor.Navy, label = "tabFg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(BubuRadius.Pill)).background(bg).pressScale({ onSelect(i) }).padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = BubuType.label.copy(color = fg), maxLines = 1) }
        }
    }
}

// ============================================================================ route progress
/** Reference "Arriving in 3 min" stepper: burgundy origin dot → blue vehicle → destination dot. */
@Composable
fun BubuRouteProgress(progress: Float, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), spring(BubuMotion.SpringDamping, 120f), label = "route")
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().height(36.dp)) {
        val w = maxWidth
        Box(Modifier.align(Alignment.CenterStart).fillMaxWidth().height(4.dp).clip(CircleShape).background(BubuColor.Blue.copy(alpha = 0.18f)))
        Box(Modifier.align(Alignment.CenterStart).width(w * p).height(4.dp).clip(CircleShape).background(BubuGradient.primary()))
        Box(Modifier.align(Alignment.CenterStart).size(16.dp).clip(CircleShape).background(BubuColor.Burgundy).border(3.dp, Color.White, CircleShape))
        Box(Modifier.align(Alignment.CenterEnd).size(16.dp).clip(CircleShape).background(BubuColor.Blue.copy(alpha = 0.55f)).border(3.dp, Color.White, CircleShape))
        val x: Dp by animateDpAsState(((w - 36.dp) * p), label = "routeX")
        Box(
            Modifier.padding(start = x).align(Alignment.CenterStart).size(36.dp).bubuShadow(shape = CircleShape, color = BubuColor.Blue, alpha = 0.35f)
                .clip(CircleShape).background(BubuGradient.primary()).border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) { BubuIcon("car", size = 20.dp, tint = Color.White) }
    }
}

/** Vertical status timeline (parcel tracking, ride states, settlement history). */
data class TimelineStep(val title: String, val subtitle: String? = null, val done: Boolean = false, val current: Boolean = false)

@Composable
fun BubuTimeline(steps: List<TimelineStep>, modifier: Modifier = Modifier) {
    Column(modifier) {
        steps.forEachIndexed { i, s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val dot = when { s.current -> BubuColor.Blue; s.done -> BubuColor.Success; else -> BubuColor.TextTertiary.copy(alpha = 0.5f) }
                    Box(Modifier.size(if (s.current) 22.dp else 18.dp).clip(CircleShape).background(dot).border(3.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                        if (s.done && !s.current) BubuIcon("check", size = 10.dp, tint = Color.White)
                    }
                    if (i < steps.lastIndex) Box(Modifier.width(2.dp).height(34.dp).background(if (s.done) BubuColor.Success.copy(alpha = 0.5f) else BubuColor.TextTertiary.copy(alpha = 0.3f)))
                }
                Column(Modifier.padding(bottom = 14.dp)) {
                    Text(s.title, style = BubuType.label.copy(color = if (s.done || s.current) BubuColor.Navy else BubuColor.TextTertiary))
                    if (s.subtitle != null) Text(s.subtitle, style = BubuType.caption)
                }
            }
        }
    }
}
