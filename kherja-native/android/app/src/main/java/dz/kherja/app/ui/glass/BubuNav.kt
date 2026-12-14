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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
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

/** Measured height (dp) of the floating bottom bar incl. its margins and the navigation-bar inset; null until the shell has measured it. */
val LocalBubuNavHeight = androidx.compose.runtime.compositionLocalOf<Dp?> { null }

/** Fallback bar height (no inset) used before the first measurement and in previews: 16 margin + 6 pad + 40 orb + 2 + label + 6 pad + 16 margin. */
private val NavBarFallback = 112.dp

/** Space the last item of a scrolling tab screen must leave at the bottom so it clears the floating nav pill (+ system nav bar). */
@Composable
fun bubuNavClearance(extra: Dp = 12.dp): Dp {
    val sys = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return (LocalBubuNavHeight.current ?: (NavBarFallback + sys)) + extra
}

/** Bottom space for a pushed page (no nav pill): the system navigation bar plus [extra]. */
@Composable
fun bubuSystemBottom(extra: Dp = 16.dp): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + extra

/** Size of every liquid-glass orb on Home and in the nav. */
val BubuOrbSize = 40.dp

/**
 * Floating glass bottom bar. Every item is a liquid-glass orb (soft white-lavender body, top specular, thin rim);
 * the selected item is the violet glass orb with a white glyph. Labels are always fully visible: the font shrinks
 * (12 -> 9 sp) to fit one line, and only if that still cannot fit the label wraps to 2 lines. Items are equally
 * weighted so 3 to 5 items lay out evenly. Respects the system navigation-bar inset.
 */
@Composable
fun BubuBottomBar(items: List<BubuNavItem>, selectedKey: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier, indicatorOverride: Float? = null) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
    Box(modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(
            Modifier.fillMaxWidth().navFloatUp()
                .whiteGlass(shape).background(Color.White.copy(alpha = 0.6f))
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.Top
        ) {
            items.forEach { item ->
                val selected = item.key == selectedKey
                val tint by animateColorAsState(if (selected) BubuColor.Navy else Color(0xFF6F6890), motion.state(), label = "navTint")
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).pressScale({ onSelect(item.key) }).padding(horizontal = 0.dp, vertical = 2.dp)
                        .semantics(mergeDescendants = true) { contentDescription = item.label; role = Role.Tab; this.selected = selected },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box {
                        BubuOrb(item.icon, BubuOrbSize, active = selected)
                        if (item.badge > 0) BubuBadge(item.badge, Modifier.align(Alignment.TopEnd))
                    }
                    NavLabel(item.label, tint, selected)
                }
            }
        }
    }
}

/** One nav label that is never clipped: shrinks to fit a single line, else wraps to 2 lines at the smallest size. */
@Composable
private fun NavLabel(text: String, color: Color, selected: Boolean) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val weight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium
    val base = BubuType.labelSm
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        // keep a 8% safety margin: a label that exactly fills its cell would touch (and clip) at the edge
        val maxW = (constraints.maxWidth * 0.92f).toInt()
        fun widthAt(sp: Int) = measurer.measure(text, base.copy(fontSize = sp.sp, fontWeight = weight), softWrap = false, maxLines = 1).size.width
        var size = 12
        while (size > 9 && widthAt(size) > maxW) size--
        val fits = widthAt(size) <= maxW
        Text(
            text, modifier = Modifier.fillMaxWidth(), style = base.copy(color = color, fontSize = size.sp, lineHeight = (size + 3).sp, fontWeight = weight),
            maxLines = if (fits) 1 else 2, textAlign = TextAlign.Center
        )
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
        // board: back orb + 20 sp title on pushed pages; 26 sp title on tab roots
        if (onBack != null) GlassIconButton("arrow_back", onBack, size = 40.dp, mirror = true, contentDescription = backDescription ?: "Back")
        Column(Modifier.weight(1f)) {
            Text(title, style = BubuType.title.copy(fontSize = if (onBack == null) 26.sp else 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, color = BubuColor.TextPrimary), maxLines = 1)
            if (subtitle != null) Text(subtitle, style = BubuType.bodySm, maxLines = 1)
        }
        if (trailingIcon != null && onTrailing != null) GlassIconButton(trailingIcon, onTrailing, badge = trailingBadge, contentDescription = if (trailingIcon == "notifications") androidx.compose.ui.res.stringResource(dz.kherja.app.R.string.notifications_title) else null)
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
        GlassIconButton("notifications", onBell, size = 38.dp, dot = notifications > 0)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.pressScale(onAvatar)) { BubuAvatar(name, size = 44.dp) }
    }
}

// ============================================================================ tabs
/** Segmented glass tabs (reference admin: Overview / Rides / Deliveries) with an animated blue pill. */
@Composable
fun BubuSegmentedTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().whiteGlass(RoundedCornerShape(24.dp)).padding(4.dp)
    ) {
        tabs.forEachIndexed { i, label ->
            val sel = i == selected
            val fg by animateColorAsState(if (sel) Color.White else BubuColor.TextSecondary, label = "tabFg")
            Box(
                Modifier.weight(1f).then(if (sel) Modifier.violetGlass(RoundedCornerShape(20.dp), shadow = false) else Modifier.clip(RoundedCornerShape(20.dp))).heightIn(min = 48.dp).pressScale({ onSelect(i) }).padding(vertical = 11.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = BubuType.label.copy(color = fg), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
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
                    Text(s.title, style = BubuType.label.copy(color = if (s.done || s.current) BubuColor.Navy else BubuA11y.TextHint))
                    if (s.subtitle != null) Text(s.subtitle, style = BubuType.caption)
                }
            }
        }
    }
}
