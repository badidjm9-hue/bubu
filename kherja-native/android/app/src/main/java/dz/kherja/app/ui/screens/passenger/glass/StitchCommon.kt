package dz.kherja.app.ui.screens.passenger.glass

import dz.kherja.app.ui.glass.mirrorInRtl
import dz.kherja.app.ui.glass.whiteGlass
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import dz.kherja.app.ui.glass.pressScale
import dz.kherja.app.ui.glass.BubuSwitch
import dz.kherja.app.ui.glass.BubuDivider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import dz.kherja.app.ui.glass.bubuShadow
import dz.kherja.app.ui.glass.bubuDeblur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.ui.glass.BubuBackground
import dz.kherja.app.ui.glass.BubuColor
import dz.kherja.app.ui.glass.BubuIcon
import dz.kherja.app.ui.glass.BubuRadius
import dz.kherja.app.ui.glass.BubuType
import dz.kherja.app.ui.glass.GlassIconButton
import dz.kherja.app.ui.glass.Text

/**
 * Stitch screen anatomy (every Stitch passenger frame): `px-page-margin pt-6 pb-8 flex flex-col justify-between` =
 * header row, `main my-auto` (content vertically centred between header and footer) and a footer with the CTA.
 * [centered] = false gives the list-style frames (My Trips, Profile, Wallet…) where content starts under the header.
 */
@Composable
fun StitchPage(
    modifier: Modifier = Modifier,
    topPad: Dp = 24.dp,
    bottomPad: Dp = 32.dp,
    gap: Dp = 24.dp,
    centered: Boolean = true,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    footerGap: Dp = 12.dp,
    /** Screen-specific canvas (e.g. m07's error-container wash); null = the standard BubuBackground. */
    canvas: androidx.compose.ui.graphics.Brush? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bg: @Composable (@Composable BoxScope.() -> Unit) -> Unit = { inner ->
        if (canvas == null) BubuBackground(modifier, content = inner) else Box(modifier.fillMaxSize().background(canvas), content = inner)
    }
    bg {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = topPad, bottom = bottomPad)) {
            if (header != null) header()
            val body = Modifier.weight(1f).fillMaxWidth()
            Box(body, contentAlignment = if (centered) Alignment.Center else Alignment.TopStart) {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = if (header != null) 16.dp else 0.dp),
                    verticalArrangement = Arrangement.spacedBy(gap), content = content
                )
            }
            if (footer != null) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(footerGap), content = footer)
        }
    }
}

/** Stitch header row: 44 px glass back circle · centred headline-sm title (or any centre content) · 44 px end slot. */
@Composable
fun StitchHeader(
    onBack: (() -> Unit)?,
    backDescription: String? = null,
    title: String? = null,
    center: (@Composable () -> Unit)? = null,
    endIcon: String? = null,
    onEnd: (() -> Unit)? = null,
    endDescription: String? = null,
    endBadge: Int = 0,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        if (onBack != null) GlassIconButton("arrow_back", onBack, mirror = true, contentDescription = backDescription) else Spacer(Modifier.size(44.dp))
        if (center != null) center() else if (title != null) Text(title, style = BubuType.section, maxLines = 1)
        if (endIcon != null && onEnd != null) GlassIconButton(endIcon, onEnd, contentDescription = endDescription, badge = endBadge) else Spacer(Modifier.size(44.dp))
    }
}

/** Small tinted pill (`rounded-full px-3 py-1 label-md`), optional leading glyph. */
@Composable
fun StitchPill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, icon: String? = null) {
    Row(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) BubuIcon(icon, size = 16.dp, tint = fg)
        Text(text, style = BubuType.labelMd.copy(color = fg), maxLines = 1)
    }
}

/** Soft tinted square holding a glyph (`h-11 w-11 rounded-md bg-light-blue`). */
@Composable
fun StitchIconBox(icon: String, modifier: Modifier = Modifier, size: Dp = 44.dp, bg: Color = BubuColor.LightBlue, fg: Color = BubuColor.OnLightBlue, round: Boolean = false, filled: Boolean = false) {
    Box(
        modifier.size(size).clip(if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(BubuRadius.Md)).background(bg),
        contentAlignment = Alignment.Center
    ) { BubuIcon(icon, size = size * 0.5f, tint = fg, filled = filled) }
}

@Composable
fun BoxScope.StitchCenter(content: @Composable () -> Unit) = Box(Modifier.align(Alignment.Center)) { content() }

/**
 * Welcome / login / registration / OTP / profile-setup anatomy: the curved Aqua header the splash sweeps in (`AquaCurveHeader`,
 * logo tile at `AquaHeader.LogoCenterDp` scaled `LogoScale`, exactly where the language chooser leaves it), the content cascading
 * below it (`BubuEnterItem(index)` per block, 60 ms stagger) and the footer (CTA) last at [footerIndex].
 */
@Composable
fun AquaAuthPage(
    onBack: (() -> Unit)?,
    backDescription: String? = null,
    footerIndex: Int = 3,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BubuBackground {
        dz.kherja.app.ui.glass.AquaCurveHeader()
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = top + dz.kherja.app.ui.glass.AquaHeader.LogoCenterDp.dp - 75.dp).size(150.dp)
                .graphicsLayer { scaleX = dz.kherja.app.ui.glass.AquaHeader.LogoScale; scaleY = dz.kherja.app.ui.glass.AquaHeader.LogoScale },
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(150.dp).bubuShadow(y = 16.dp, blur = 40.dp, shape = RoundedCornerShape(42.dp), color = BubuColor.Blue, alpha = 0.18f).clip(RoundedCornerShape(42.dp)).background(BubuColor.Card.copy(alpha = 0.94f)))
            dz.kherja.app.ui.screens.safety.AppMark(driver = dz.kherja.app.AppFlavor.IS_DRIVER_APP, size = 120.dp)
        }
        if (onBack != null) Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 16.dp, top = 8.dp)) {
            GlassIconButton("arrow_back", onBack, mirror = true, contentDescription = backDescription)
        }
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(top = top + dz.kherja.app.ui.glass.AquaHeader.HeightDp.dp)) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
            if (footer != null) AuthEnter(footerIndex) {
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = footer)
            }
        }
    }
}

/** Skeleton -> content reveal: while [loading] the region is blurred, it de-blurs (state/surface tokens) when the data arrives. */
@Composable
fun Reveal(loading: Boolean, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.bubuDeblur(loading), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

/** Spring slide-up (`BubuSheetSlideUp`) the first time the block is composed: offers list, driver / status card. Static in previews. */
@Composable
fun SlideUpOnEnter(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val inspect = androidx.compose.ui.platform.LocalInspectionMode.current || LocalEnterFrame.current != null
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(inspect) }
    androidx.compose.runtime.LaunchedEffect(Unit) { shown = true }
    dz.kherja.app.ui.glass.BubuSheetSlideUp(shown, modifier.fillMaxWidth(), content)
}

/** Pins the cascade clock (ms) for still renders; null = real time. Tests only. */
val LocalEnterFrame = androidx.compose.runtime.staticCompositionLocalOf<Long?> { null }

/** One block of the staggered cascade (60 ms per index, CTA last). */
@Composable
fun AuthEnter(index: Int, content: @Composable () -> Unit) = dz.kherja.app.ui.glass.motion.BubuEnterItem(index, frameMs = LocalEnterFrame.current, content = content)


// ============================================================================ Night Blue account primitives
/** 40 dp (default) tinted tile with a flat line icon: LightBlue background, OnLightBlue glyph. */
@Composable
fun NBTile(icon: String, modifier: Modifier = Modifier, size: Dp = 40.dp, bg: Color = BubuColor.LightBlue, fg: Color = BubuColor.OnLightBlue, round: Boolean = false) {
    Box(
        modifier.size(size).clip(if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(size * 0.32f)).background(bg),
        contentAlignment = Alignment.Center
    ) { BubuIcon(icon, size = size * 0.55f, tint = fg) }
}

/** White grouped list container: radius 28, no border, soft navy shadow. Rows inside use [NBRow] with `divider = true` after the first. */
@Composable
fun NBGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    // board lists: one white card per row, 10 dp apart (rows draw their own card)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Small-caps grey section header above a group. */
@Composable
fun NBSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier = modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp),
        style = BubuType.labelSm.copy(color = BubuColor.TextSecondary, letterSpacing = 0.8.sp), maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

/** One row of an [NBGroup]: tinted tile, bold title, grey subtitle, optional value text / trailing slot / chevron. */
@Composable
fun NBRow(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, icon: String? = null, value: String? = null, onClick: (() -> Unit)? = null,
    showChevron: Boolean = false, divider: Boolean = false, tileSize: Dp = 40.dp, tileBg: Color = BubuColor.LightBlue, tileFg: Color = BubuColor.OnLightBlue,
    titleColor: Color = BubuColor.TextPrimary, bold: Boolean = true, trailing: (@Composable () -> Unit)? = null,
    /** Board highlighted row (unread notification): white liquid glass and a violet orb. */
    glass: Boolean = false,
) {
    @Suppress("UNUSED_VARIABLE") val unusedDivider = divider; @Suppress("UNUSED_VARIABLE") val unusedTile = tileBg to tileFg
    val shape = RoundedCornerShape(22.dp)
    val surface = if (glass) Modifier.whiteGlass(shape) else Modifier.bubuShadow(y = 8.dp, blur = 22.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f).clip(shape).background(BubuColor.Card)
    Column(modifier.fillMaxWidth().then(surface)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 60.dp).let { if (onClick != null) it.pressScale(onClick) else it }.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) dz.kherja.app.ui.glass.BubuOrb(icon, 40.dp, active = glass)
            Column(Modifier.weight(1f)) {
                Text(title, style = BubuType.label.copy(color = if (titleColor == BubuColor.Navy) BubuColor.TextPrimary else titleColor, fontSize = 14.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = BubuType.body.copy(color = BubuColor.TextSecondary, fontSize = 12.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (value != null) Text(value, style = BubuType.label.copy(color = BubuColor.TextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
            if (trailing != null) trailing()
            if (showChevron) Text("›", style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary), modifier = Modifier.mirrorInRtl())
        }
    }
}

/** Settings row with a trailing switch. */
@Composable
fun NBToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, icon: String? = null, divider: Boolean = false, subtitle: String? = null) {
    NBRow(title, subtitle = subtitle, icon = icon, divider = divider, trailing = { BubuSwitch(checked, onChange) })
}

/** Full-width 56 dp pill used for secondary / destructive account actions (white + red sign out, soft-red delete). */
@Composable
fun NBPillButton(text: String, icon: String?, bg: Color, fg: Color, onClick: () -> Unit, modifier: Modifier = Modifier, shadow: Boolean = true) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    Row(
        modifier.fillMaxWidth().let { if (shadow) it.bubuShadow(y = 4.dp, blur = 16.dp, shape = shape, color = BubuColor.Navy, alpha = 0.08f) else it }
            .clip(shape).background(bg).heightIn(min = 56.dp).pressScale(onClick).semantics { role = Role.Button }.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) { BubuIcon(icon, size = 20.dp, tint = fg); Spacer(Modifier.width(10.dp)) }
        Text(text, style = BubuType.bodyLg.copy(color = fg, fontWeight = FontWeight.Bold), maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** "1 450 DA": splits the trailing currency token of an already formatted amount and shows it smaller, in BUBU blue. */
@Composable
fun nbMoney(text: String, bigSp: Int, color: Color = BubuColor.Navy): AnnotatedString {
    val i = text.trimEnd().lastIndexOf(' ')
    val cur = if (i > 0) text.substring(i + 1) else ""
    val hasCurrency = cur.isNotEmpty() && cur.none { it.isDigit() }
    return buildAnnotatedString {
        if (hasCurrency) {
            withStyle(SpanStyle(color = color, fontSize = bigSp.sp, fontWeight = FontWeight.ExtraBold)) { append(text.substring(0, i)) }
            withStyle(SpanStyle(color = BubuColor.Blue, fontSize = (bigSp * 0.5f).sp, fontWeight = FontWeight.ExtraBold)) { append(" " + cur) }
        } else withStyle(SpanStyle(color = color, fontSize = bigSp.sp, fontWeight = FontWeight.ExtraBold)) { append(text) }
    }
}

/**
 * Route line of the trip cards: blue dot, dotted connector (draws itself top to bottom), navy square.
 * [toY] is the y (dp) of the destination centre; the pickup centre is at 11 dp.
 */
@Composable
fun NBRouteLine(modifier: Modifier = Modifier, key: Any? = null, toY: Dp = 53.dp) {
    val still = androidx.compose.ui.platform.LocalInspectionMode.current || LocalEnterFrame.current != null
    val anim = dz.kherja.app.ui.glass.motion.rememberRouteDraw(key)
    val f = if (still) 1f else anim
    Canvas(modifier.width(16.dp)) {
        val d = density
        val cx = size.width / 2f
        drawCircle(BubuColor.Blue, radius = 5.5f * d, center = Offset(cx, 11f * d))
        val y0 = 21f * d; val y1 = (toY.value - 9f) * d
        val step = 6f * d
        val n = ((y1 - y0) / step).toInt().coerceAtLeast(0)
        val shown = (n * f).toInt()
        for (k in 0..shown.coerceAtMost(n)) if (k <= n) drawCircle(BubuColor.Outline, radius = 1f * d, center = Offset(cx, y0 + k * step))
        val sq = 11f * d
        if (f > 0.85f) drawRoundRect(BubuColor.Navy, topLeft = Offset(cx - sq / 2f, toY.value * d - sq / 2f), size = androidx.compose.ui.geometry.Size(sq, sq), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * d))
    }
}
