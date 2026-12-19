package dz.kherja.app.ui.glass

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================================================================ page background
/** Stage page: white working surface with a soft lilac light at the top. */
@Composable
fun BubuBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    // board phone ground: lavender glow top-right fading into #F6F3FC
    BoardBackground(modifier, content)
}

// ============================================================================ helpers
fun Modifier.bubuShadow(
    y: Dp = BubuElevation.CardY, blur: Dp = BubuElevation.CardBlur, shape: Shape = RoundedCornerShape(BubuRadius.Card),
    color: Color = BubuColor.GlassShadow, alpha: Float = BubuElevation.CardAlpha,
): Modifier = this.shadow(
    elevation = (blur.value / 2f + y.value / 2f).dp, shape = shape, clip = false,
    ambientColor = color.copy(alpha = alpha), spotColor = color.copy(alpha = alpha)
)

/** Mirrors directional glyphs (chevrons, back arrows) under RTL so navigation reads correctly. */
fun Modifier.mirrorInRtl(): Modifier = composed {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    if (rtl) this.graphicsLayer { scaleX = -1f } else this
}

val GlassBorderBrush: Brush get() = Brush.linearGradient(
    listOf(Color.White.copy(alpha = BubuAlpha.GlassBorder), Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = BubuAlpha.GlassBorderSoft))
)

// ============================================================================ GlassCard
/**
 * Frosted glass card: translucent white fill + gradient white border + soft blue-tinted shadow
 * (reference: every card/tile/list row). `strong` = more opaque (used for sheets & forms).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(BubuRadius.Card),
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = BubuSpace.Lg,
    content: @Composable ColumnScope.() -> Unit,
) {
    // stage `.card`: tint fill, 1 dp lavender edge, 24 dp corners, NO drop shadow ([strong] = white, for cards on a tint page)
    val b = modifier.clip(shape).background(if (strong) Color.White else BubuColor.Tint).border(1.dp, BubuColor.Lavender, shape)
    Column((if (onClick != null) b.pressScale(onClick) else b).padding(contentPadding), content = content)
}

/** Board `.glass` card: white liquid glass (search fields, PIN boxes, highlighted rows, chat bubbles). */
@Composable
fun WhiteGlassCard(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(24.dp), onClick: (() -> Unit)? = null, contentPadding: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    val b = modifier.clip(shape).background(Color.White).border(1.dp, BubuColor.Lavender, shape)
    Column((if (onClick != null) b.pressScale(onClick) else b).padding(contentPadding), content = content)
}

/** Stage `.deepc` card: deep purple with white text (earnings, payment mode, support, selected role). */
@Composable
fun VioletGlassCard(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(24.dp), onClick: (() -> Unit)? = null, contentPadding: Dp = 20.dp, content: @Composable ColumnScope.() -> Unit) {
    val b = modifier.violetGlass(shape)
    Column((if (onClick != null) b.pressScale(onClick) else b).padding(contentPadding), content = content)
}

/**
 * Press / release feedback used by EVERY tappable element (buttons, cards, tiles, rows, chips) — stage motion: scale to 0.97
 * while pressed (120 ms) and spring back. Drawn in graphicsLayer (no relayout). Reduce Motion → no scale.
 * [pressed] is kept for source compatibility but the spec scale is used. [guardMs] > 0 ignores a second
 * tap inside that window (double-tap protection for async actions).
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true, pressed: Float = BubuMotionSpec.PressScale, guardMs: Long = 0L, ripple: Boolean = true): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
    // stage press: 0.97 in 120 ms (ease.stage), springs back with spring.pop; no ripple
    val s by animateFloatAsState(
        if (isPressed && !motion.reduced) dz.kherja.app.ui.glass.motion.StageMotion.PRESS_SCALE else 1f,
        if (isPressed) motion.pressDown() else motion.pressReturn(), label = "press"
    )
    val lastClick = remember { longArrayOf(0L) }
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
            val now = android.os.SystemClock.uptimeMillis()
            if (guardMs <= 0L || now - lastClick[0] >= guardMs) { lastClick[0] = now; onClick() }
        }
}

// ============================================================================ buttons
/**
 * Stage buttons. Primary = deep purple pill (the main action on white). Accent = white pill (the main action on a deep purple
 * stage). Glass = white pill with a lavender edge (secondary). Lime = the compact "do it" action (Accepter, Créer un compte):
 * a 4 dp-radius lime rectangle, deliberately not a pill, dark text.
 */
enum class BubuButtonStyle { Primary, Burgundy, Glass, Destructive, Ghost, Accent, Lime }

/**
 * Pill buttons from the reference: blue gradient (Share Ride / Next), burgundy (Book a Ride →),
 * white glass (Go Online), burgundy-soft (Decline), ghost/text. Always 56dp high, full pill.
 */
@Composable
fun BubuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BubuButtonStyle = BubuButtonStyle.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: String? = null,
    trailingIcon: String? = null,
    height: Dp = BubuSize.ButtonHeight,
    danger: Boolean = false,
) {
    // Stage buttons: solid fills, 52 dp pills (Lime: 4 dp rectangle), 16 sp bold labels, press = 0.97 + spring back.
    val shape = if (style == BubuButtonStyle.Lime) RoundedCornerShape(4.dp) else RoundedCornerShape(BubuRadius.Pill)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val (bg0, fg0, border0) = when (style) {
        BubuButtonStyle.Primary, BubuButtonStyle.Burgundy -> Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.StageDeep), BubuColor.OnPrimary, null)
        BubuButtonStyle.Accent -> Triple<Brush, Color, BorderStroke?>(SolidColor(Color.White), BubuColor.Ink, null)
        BubuButtonStyle.Glass -> Triple<Brush, Color, BorderStroke?>(SolidColor(Color.White), BubuColor.StageDeep, BorderStroke(1.dp, BubuColor.Lavender))
        BubuButtonStyle.Destructive -> if (danger) Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Danger), BubuColor.OnPrimary, null) else Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.DangerSoft), BubuColor.OnDangerSoft, null)
        BubuButtonStyle.Ghost -> Triple<Brush, Color, BorderStroke?>(SolidColor(Color.Transparent), BubuColor.StageDeep, BorderStroke(1.5.dp, BubuColor.StageDeep))
        BubuButtonStyle.Lime -> Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Ink), BubuColor.OnPrimary, null)
    }
    // Disabled = clearly different (flat lavender fill + grey label, still >= 4.5:1), not just 50 % opacity.
    val (bg, fg, border) = if (enabled) Triple(bg0, fg0, border0) else Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Lavender), BubuColor.TextSecondary, null)
    val deepFill = enabled && (style == BubuButtonStyle.Primary || style == BubuButtonStyle.Burgundy)
    val m = modifier
        // accessibility: never below 48 dp, and it GROWS (instead of clipping the label) with large font scales
        .fillMaxWidth().heightIn(min = height.coerceAtLeast(48.dp))
        .clip(shape).background(bg)
        // stage `.btn.deep`: inset 1 dp white top line (no drop shadow, no shine)
        .then(if (deepFill) Modifier.drawBehind { drawRect(Color.White.copy(alpha = 0.18f), size = androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) } else Modifier)
        .let { if (border != null) it.border(border, shape) else it }
        .pressScale(onClick = { if (enabled && !loading) { haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove); onClick() } }, enabled = enabled, pressed = BubuMotion.PressScale, guardMs = dz.kherja.app.ui.glass.motion.BubuMotionTokens.DOUBLE_TAP_GUARD_MS)
        .semantics { contentDescription = text }
    Box(m, contentAlignment = Alignment.Center) {
        // Loading-in-button: label cross-fades to the spinner (state token, 150 ms); taps are ignored while loading.
        androidx.compose.animation.AnimatedContent(loading, transitionSpec = dz.kherja.app.ui.glass.motion.bubuMotion().stateTransform(), label = "btnLoading") { busy ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) BubuSpinner(color = fg)
                else {
                    if (leadingIcon != null) BubuIcon(leadingIcon, size = 18.dp, tint = fg)
                    Text(text, color = fg, style = BubuType.button.copy(color = fg), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 4.dp))
                    if (trailingIcon != null) BubuIcon(trailingIcon, size = 17.dp, tint = fg, mirror = true)
                }
            }
        }
    }
}

@Composable
fun BubuTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = BubuColor.StageDeep) {
    Text(
        text, color = color, style = BubuType.button.copy(color = color, fontSize = 15.sp),
        // 48 dp minimum touch target (age-inclusive: large, easy to hit)
        modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(onClick).padding(horizontal = 8.dp, vertical = 6.dp), textAlign = TextAlign.Center
    )
}

@Composable
fun GlassIconButton(
    icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, badge: Int = 0,
    contentDescription: String? = null, mirror: Boolean = false, dot: Boolean = false, active: Boolean = false,
) {
    // Stage `.orb`: white glass disc, deep purple glyph, soft deep purple float shadow.
    // The TOUCH target is always >= 48 dp (the visual circle may be smaller): press + semantics live on the outer box.
    val target = if (size < 48.dp) 48.dp else size
    Box(
        modifier.size(target).pressScale(onClick).semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        BubuOrb(icon, size, active = active, mirror = mirror, glass = !active)
        if (badge > 0) BubuBadge(badge, Modifier.align(Alignment.TopEnd))
        if (dot && badge == 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(10.dp).clip(CircleShape).background(BubuColor.Electric).border(2.dp, Color.White, CircleShape))
    }
}

// ============================================================================ inputs
@Composable
fun BubuTextField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    placeholder: String = "", label: String? = null, leadingIcon: String? = null, error: String? = null,
    enabled: Boolean = true, singleLine: Boolean = true, keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default, visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null, minHeight: Dp = BubuSize.InputHeight,
) {
    // stage field: white, 18 dp corners, lavender edge; focused = 2 dp lilac ring (fades in, 220 ms) + soft lilac glow
    val shape = RoundedCornerShape(18.dp)
    val focus = remember { MutableInteractionSource() }
    val focused by focus.collectIsFocusedAsState()
    Column(modifier) {
        if (label != null) {
            Text(label, style = BubuType.label.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = minHeight)
                .stageField(shape, focused, error != null)
                .padding(horizontal = 18.dp).alpha(if (enabled) 1f else 0.55f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) { BubuIcon(leadingIcon, size = 22.dp, tint = BubuColor.Electric); Spacer(Modifier.width(10.dp)) }
            Box(Modifier.weight(1f).padding(vertical = 12.dp)) {
                if (value.isEmpty()) Text(placeholder, style = BubuType.bodyLg.copy(color = BubuA11y.TextHint))
                BasicTextField(
                    value = value, onValueChange = onValueChange, enabled = enabled, singleLine = singleLine,
                    textStyle = BubuType.bodyLg, cursorBrush = SolidColor(BubuColor.Electric),
                    keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, interactionSource = focus,
                    visualTransformation = visualTransformation, modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
        if (error != null) {
            Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BubuIcon("error_circle", size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(error, style = BubuType.caption.copy(color = BubuColor.Danger))
            }
        }
    }
}

@Composable
fun BubuSearchBar(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    onFilter: (() -> Unit)? = null,
) {
    // stage search: white, 18 dp corners, electric search glyph, 2 dp lilac ring + soft lilac glow (the one glowing field)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier.weight(1f).heightIn(min = 52.dp)
                .stageField(shape, focused = true, error = false).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BubuIcon("search", size = 22.dp, tint = BubuColor.Electric)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(placeholder, style = BubuType.bodyLg.copy(color = BubuColor.TextSecondary))
                androidx.compose.foundation.text.BasicTextField(
                    value = value, onValueChange = onValueChange, singleLine = true, textStyle = BubuType.bodyLg,
                    cursorBrush = SolidColor(BubuColor.Electric), modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (onFilter != null) GlassIconButton("tune", onFilter, size = 38.dp)
    }
}

// ============================================================================ text + icon primitives
@Composable
fun Text(
    text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: androidx.compose.ui.text.TextStyle = BubuType.body,
    textAlign: TextAlign? = null, maxLines: Int = Int.MAX_VALUE, overflow: TextOverflow = TextOverflow.Clip,
) = androidx.compose.material3.Text(
    text = text, modifier = modifier, color = color, style = style, textAlign = textAlign, maxLines = maxLines, overflow = overflow
)

/**
 * Looks a BUBU duotone icon up by name in the generated BubuAssetIds map (drawable `bubu_ic_<name>`). Missing asset → a neutral dot
 * (never crashes; the asset audit test lists every missing name).
 */
@Composable
fun BubuIcon(
    name: String, modifier: Modifier = Modifier, size: Dp = BubuSize.Icon, tint: Color? = null, mirror: Boolean = false, filled: Boolean = false,
) {
    // 1) Stitch's own icon set: Material Symbols Outlined (generated ids). Legacy names are mapped by BubuSymbolAlias.
    val sym = BubuSymbolAlias.resolve(name)
    val m = modifier.size(size).let { if (mirror) it.mirrorInRtl() else it }
    // 0) the stage line icons (board symbols) for the names they cover
    val stage = StageIcons.vector(sym)
    if (stage != null) {
        Image(androidx.compose.ui.graphics.vector.rememberVectorPainter(stage), contentDescription = null, modifier = m, contentScale = ContentScale.Fit,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint ?: BubuColor.StageDeep))
        return
    }
    val symId = BubuSymbolIds.ids[if (filled) sym + "_fill" else sym] ?: BubuSymbolIds.ids[sym]
    if (symId != null) {
        Image(painterResource(symId), contentDescription = null, modifier = m, contentScale = ContentScale.Fit,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint ?: BubuColor.StageDeep))
        return
    }
    // 2) legacy duotone PNG (only for names Stitch has no symbol for)
    val id = BubuAssetIds.icons[name] ?: 0
    if (id == 0) {
        Box(m.padding(size * 0.3f).clip(CircleShape).background(BubuColor.TextTertiary.copy(alpha = 0.5f)))
    } else {
        Image(
            painterResource(id), contentDescription = null, modifier = m, contentScale = ContentScale.Fit,
            colorFilter = tint?.let { androidx.compose.ui.graphics.ColorFilter.tint(it) }
        )
    }
}

/** Soft-3D illustration drawable `bubu_ill_<name>` (cars, scooter, parcels, …). */
@Composable
fun BubuIllustration(name: String, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val id = BubuAssetIds.illustrations[name] ?: 0
    if (id != 0) Image(painterResource(id), contentDescription = null, modifier = modifier, contentScale = contentScale)
    else Box(modifier.background(BubuColor.LightBlue.copy(alpha = 0.6f), RoundedCornerShape(BubuRadius.Md)))
}

// ============================================================================ tiles / rows / badges
/** Frosted rounded-square tile that holds a glyph or 3D service art (reference: Top Up, Rides, Parcels…). */
@Composable
fun GlassTile(
    modifier: Modifier = Modifier, size: Dp = BubuSize.IconTile, tint: Color? = null, selected: Boolean = false,
    onClick: (() -> Unit)? = null, content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(BubuRadius.Tile)
    val fill = when {
        selected -> BubuColor.Lime
        tint != null -> tint.copy(alpha = 0.45f)
        else -> BubuColor.Lavender
    }
    val base = modifier.size(size)
        .clip(shape).background(fill)
    Box(if (onClick != null) base.pressScale(onClick) else base, contentAlignment = Alignment.Center, content = content)
}

@Composable
fun GlassIconTile(icon: String, modifier: Modifier = Modifier, size: Dp = BubuSize.IconTile, tint: Color? = null, onClick: (() -> Unit)? = null, active: Boolean = false) {
    // Light liquid-glass orb (soft radial white->grey, narrow top highlight, small shadow); navy + white glyph when active.
    // Large hero tiles (>= 64 dp) keep a rounded square; small tiles are round. Tappable tiles keep a 48 dp touch target.
    val shape = if (size >= 64.dp) RoundedCornerShape(size * 0.3f) else CircleShape
    if (onClick != null) {
        Box(modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).pressScale(onClick), contentAlignment = Alignment.Center) {
            BubuOrb(icon, size, active = active, shape = shape)
        }
    } else BubuOrb(icon, size, modifier, active = active, shape = shape)
}

/** Service shortcut (Rides / Delivery / Parcels / Business): 3D art in a tile with a caption below. */
@Composable
fun ServiceTile(label: String, illustration: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.pressScale(onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassTile(Modifier.fillMaxWidth().height(72.dp), size = 72.dp) {
            // photoreal tile art is full-bleed (cropped by the tile radius); vector art keeps an inset
            if (illustration.startsWith("photo_")) BubuIllustration(illustration, Modifier.fillMaxSize().clip(RoundedCornerShape(BubuRadius.Tile)), ContentScale.Crop)
            else BubuIllustration(illustration, Modifier.fillMaxSize().padding(8.dp))
        }
        Text(label, style = BubuType.label, textAlign = TextAlign.Center, maxLines = 1)
    }
}

enum class BubuStatus { Success, Warning, Danger, Info, Neutral, Burgundy }

@Composable
fun StatusBadge(text: String, status: BubuStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        BubuStatus.Success -> BubuColor.SuccessSoft to BubuColor.OnSuccessSoft
        BubuStatus.Warning -> BubuColor.WarningSoft to BubuColor.OnWarningSoft
        BubuStatus.Danger, BubuStatus.Burgundy -> BubuColor.DangerSoft to BubuColor.OnDangerSoft
        BubuStatus.Info -> BubuColor.Lavender to BubuColor.StageDeep
        BubuStatus.Neutral -> BubuColor.Tint to BubuColor.TextSecondary
    }
    Box(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(bg).padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = BubuType.status.copy(color = fg), maxLines = 1) }
}

/** Red dot counter used on bells / nav items. */
@Composable
fun BubuBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier.defaultMinSize(18.dp, 18.dp).clip(CircleShape).background(BubuColor.Electric)
            .border(1.5.dp, Color.White, CircleShape).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) { Text(if (count > 99) "99+" else count.toString(), style = BubuType.status.copy(color = Color.White, fontSize = 10.sp)) }
}

/** Round avatar with the blue ring of the reference (initials fallback). */
@Composable
fun BubuAvatar(name: String, modifier: Modifier = Modifier, size: Dp = BubuSize.Avatar, imageName: String? = null) {
    // stage avatar: lilac disc, deep purple initials (no ring, no photo invented)
    Box(
        modifier.size(size).clip(CircleShape).background(BubuColor.Lilac),
        contentAlignment = Alignment.Center
    ) {
        if (imageName != null) BubuIllustration(imageName, Modifier.fillMaxSize(), ContentScale.Crop)
        else Text(
            name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "B" },
            style = BubuType.heading.copy(color = BubuColor.StageDeep, fontSize = (size.value * 0.34f).sp)
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = BubuType.section)
        if (actionText != null && onAction != null) {
            Row(Modifier.pressScale(onAction), verticalAlignment = Alignment.CenterVertically) {
                Text(actionText, style = BubuType.label.copy(color = BubuColor.Electric, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                Spacer(Modifier.width(2.dp))
                BubuIcon("chevron_right", size = 14.dp, tint = BubuColor.Electric, mirror = true)
            }
        }
    }
}

/** Reference transaction / list row: glass tile icon, title + subtitle, trailing amount pill or chevron. */
@Composable
fun GlassListRow(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, icon: String? = null, onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null, showChevron: Boolean = false,
) {
    GlassCard(modifier.fillMaxWidth(), shape = RoundedCornerShape(BubuRadius.Card), onClick = onClick, contentPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) GlassIconTile(icon, size = BubuSize.IconTileSm)
            Column(Modifier.weight(1f)) {
                Text(title, style = BubuType.label.copy(fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = BubuType.bodySm, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (trailing != null) trailing()
            if (showChevron) BubuIcon("chevron_right", size = 18.dp, mirror = true)
        }
    }
}

/** "-850 DZD" burgundy / "+2,000 DZD" green capsule from the wallet screen. */
@Composable
fun AmountPill(text: String, positive: Boolean, modifier: Modifier = Modifier) {
    val c = if (positive) BubuColor.Success else BubuColor.StageDeep
    Box(
        modifier.clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White).border(1.dp, BubuColor.Lavender, RoundedCornerShape(BubuRadius.Pill)).padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(text, style = BubuType.priceSm.copy(color = c)) }
}

@Composable
fun BubuSpinner(modifier: Modifier = Modifier, color: Color = BubuColor.Electric, size: Dp = 22.dp) {
    androidx.compose.material3.CircularProgressIndicator(modifier.size(size), color = color, strokeWidth = 2.5.dp)
}

/**
 * Stage input surface: white fill, lavender hairline; when [focused] a 2 dp lilac ring (2 dp outside) and a soft lilac glow
 * (stage `.search` / `.composer`, the ONLY elements that glow). [error] = 2 dp danger edge.
 */
fun Modifier.stageField(shape: Shape, focused: Boolean, error: Boolean): Modifier = composed {
    val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
    val ring by animateFloatAsState(if (focused) 1f else 0f, motion.state(), label = "ring")
    this
        .drawBehind {
            if (ring > 0f) {
                val o = 3.dp.toPx() * ring
                val outline = shape.createOutline(androidx.compose.ui.geometry.Size(size.width + o * 2, size.height + o * 2), layoutDirection, this)
                // soft lilac glow below the field
                val glow = shape.createOutline(androidx.compose.ui.geometry.Size(size.width, size.height), layoutDirection, this)
                translate(0f, 10.dp.toPx() * ring) {
                    drawOutline(glow, Brush.verticalGradient(listOf(BubuColor.Lilac.copy(alpha = 0f), BubuColor.Lilac.copy(alpha = 0.32f * ring)), startY = 0f, endY = size.height))
                }
                translate(-o, -o) {
                    drawOutline(outline, BubuColor.Lilac.copy(alpha = ring), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                }
            }
        }
        .clip(shape).background(Color.White)
        .border(if (error) 2.dp else 1.dp, if (error) BubuColor.Danger else BubuColor.Lavender, shape)
}
