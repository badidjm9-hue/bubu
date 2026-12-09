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
import androidx.compose.ui.draw.scale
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
/** The reference page: soft periwinkle gradient with a few blurred colour blooms behind the glass. */
@Composable
fun BubuBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    if (BubuThemeMode.pop) {
        // Fresh Pop: lilac ground, a lime circle top-right and a soft lilac circle top-left (the canvas frames).
        Box(
            modifier.fillMaxSize().background(BubuColor.Background).drawBehind {
                val w = size.width
                drawCircle(Color(0xFFC7F25E).copy(alpha = 0.55f), radius = w * 0.26f, center = Offset(w * 0.98f, w * 0.02f))
                drawCircle(Color(0xFFE2DBFF), radius = w * 0.30f, center = Offset(-w * 0.04f, w * 0.10f))
            },
            content = content
        )
        return
    }
    // Stitch canvas: gradient from light-blue/70 over #F7F8FC + two soft orbs (blue/10 top-right, burgundy/10 left). Orbs painted below.
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(BubuColor.BackgroundTop, BubuColor.BackgroundBottom)))
            .drawBehind {
                val w = size.width; val h = size.height
                drawCircle(
                    Brush.radialGradient(listOf(BubuColor.Blue.copy(alpha = 0.16f), Color.Transparent), Offset(w * 0.95f, h * 0.06f), w * 0.55f),
                    radius = w * 0.55f, center = Offset(w * 0.95f, h * 0.06f)
                )
                drawCircle(
                    Brush.radialGradient(listOf(BubuColor.Burgundy.copy(alpha = 0.10f), Color.Transparent), Offset(w * 0.02f, h * 0.55f), w * 0.5f),
                    radius = w * 0.5f, center = Offset(w * 0.02f, h * 0.55f)
                )
                drawCircle(
                    Brush.radialGradient(listOf(BubuColor.BlueSoft.copy(alpha = 0.14f), Color.Transparent), Offset(w * 0.85f, h * 0.95f), w * 0.6f),
                    radius = w * 0.6f, center = Offset(w * 0.85f, h * 0.95f)
                )
            },
        content = content
    )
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
    if (BubuThemeMode.pop) {
        val popShape = if (shape == RoundedCornerShape(BubuRadius.Card)) RoundedCornerShape(28.dp) else shape
        val b = modifier.bubuShadow(y = 10.dp, blur = 26.dp, shape = popShape, color = BubuColor.Blue, alpha = 0.10f).clip(popShape).background(Color.White)
        Column((if (onClick != null) b.pressScale(onClick) else b).padding(contentPadding), content = content)
        return
    }
    // Stitch card: bg-light-surface/85-90, 1px white border, soft BLUE ambient shadow 0 12 28 -8.
    val base = modifier
        .bubuShadow(y = 12.dp, blur = 28.dp, shape = shape, color = BubuColor.Blue, alpha = 0.12f)
        .clip(shape)
        .background(BubuColor.Card.copy(alpha = if (strong) BubuAlpha.GlassStrong else 0.90f))
        .border(1.dp, BubuColor.Hairline, shape)
    val clickable = if (onClick != null) base.pressScale(onClick) else base
    Column(clickable.padding(contentPadding), content = content)
}

/**
 * Press / release feedback used by EVERY tappable glass element (buttons, cards, tiles, rows, chips) — the
 * design-reference motion (BubuMotionSpec): scale to 0.96 in 220 ms cubic-bezier(.22,1,.36,1), and an aqua
 * ripple dot (64 dp, aqua @0.28, scale 0→2.6, opacity .45→0, 550 ms) from the touch point on pointer-down.
 * Drawn in graphicsLayer / draw phase (no relayout). Reduce Motion → no scale, no ripple.
 * [pressed] is kept for source compatibility but the spec scale is used. [guardMs] > 0 ignores a second
 * tap inside that window (double-tap protection for async actions).
 */
@Suppress("UNUSED_PARAMETER")
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true, pressed: Float = BubuMotionSpec.PressScale, guardMs: Long = 0L, ripple: Boolean = true): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val motion = dz.kherja.app.ui.glass.motion.bubuMotion()
    val s by animateFloatAsState(
        if (isPressed && !motion.reduced) BubuMotionSpec.PressScale else 1f,
        if (isPressed) motion.pressDown() else motion.pressReturn(), label = "press"
    )
    val rippleProgress = remember { androidx.compose.animation.core.Animatable(1f) }
    val rippleAt = remember { floatArrayOf(0f, 0f) }
    if (ripple && !motion.reduced) {
        androidx.compose.runtime.LaunchedEffect(interaction) {
            interaction.interactions.collect { i ->
                if (i is androidx.compose.foundation.interaction.PressInteraction.Press) {
                    rippleAt[0] = i.pressPosition.x; rippleAt[1] = i.pressPosition.y
                    rippleProgress.snapTo(0f)
                    launch { rippleProgress.animateTo(1f, motion.ripple()) }
                }
            }
        }
    }
    val lastClick = remember { longArrayOf(0L) }
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .drawWithContent {
            drawContent()
            val p = rippleProgress.value
            if (p < 1f) {
                val r = (BubuMotionSpec.RippleSizeDp / 2f).dp.toPx() * BubuMotionSpec.RippleToScale * p
                drawCircle(
                    BubuColor.Aqua.copy(alpha = BubuMotionSpec.RippleColorAlpha * BubuMotionSpec.RippleFromOpacity * (1f - p)),
                    radius = r, center = Offset(rippleAt[0], rippleAt[1])
                )
            }
        }
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button) {
            val now = android.os.SystemClock.uptimeMillis()
            if (guardMs <= 0L || now - lastClick[0] >= guardMs) { lastClick[0] = now; onClick() }
        }
}

// ============================================================================ buttons
enum class BubuButtonStyle { Primary, Burgundy, Glass, Destructive, Ghost }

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
    // Stitch buttons: solid fills (no gradient), full pill, label-lg/md semibold, press = scale .98.
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val (bg0, fg0, border0) = when (style) {
        BubuButtonStyle.Primary -> Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Blue), BubuColor.OnPrimary, null)
        BubuButtonStyle.Burgundy -> Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Burgundy), BubuColor.OnPrimary, null)
        // visible edge on light glass (white-on-white borders vanished): 1.5 dp aqua-teal @ 45 %
        BubuButtonStyle.Glass -> Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Card.copy(alpha = 0.96f)), BubuColor.Navy, BorderStroke(1.5.dp, BubuColor.Blue.copy(alpha = 0.45f)))
        BubuButtonStyle.Destructive -> if (danger) Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.Danger), BubuColor.OnPrimary, null) else Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.LightBurgundy), BubuColor.OnLightBurgundy, null)
        BubuButtonStyle.Ghost -> Triple<Brush, Color, BorderStroke?>(SolidColor(Color.Transparent), BubuColor.Blue, BorderStroke(1.5.dp, BubuColor.Blue))
    }
    val glow = when (style) { BubuButtonStyle.Primary -> BubuColor.Blue; BubuButtonStyle.Burgundy -> BubuColor.Burgundy; else -> BubuColor.ShadowNavy }
    // Disabled = clearly different (flat grey fill + dark-grey label, still >= 4.5:1), not just 50 % opacity of a teal pill.
    val (bg, fg, border) = if (enabled) Triple(bg0, fg0, border0) else Triple<Brush, Color, BorderStroke?>(SolidColor(BubuColor.OutlineVariant), BubuColor.TextSecondary, null)
    val hasShadow = enabled && style == BubuButtonStyle.Primary || style == BubuButtonStyle.Burgundy
    val m = modifier
        // accessibility: never below 48 dp, and it GROWS (instead of clipping the label) with large font scales
        .fillMaxWidth().heightIn(min = height.coerceAtLeast(48.dp))
        .then(if (hasShadow) Modifier.bubuShadow(y = 10.dp, blur = 24.dp, shape = shape, color = glow, alpha = 0.30f) else Modifier)
        .clip(shape).background(bg)
        .let { if (border != null) it.border(border, shape) else it }
        .pressScale(onClick = { if (enabled && !loading) onClick() }, enabled = enabled, pressed = BubuMotion.PressScale, guardMs = dz.kherja.app.ui.glass.motion.BubuMotionTokens.DOUBLE_TAP_GUARD_MS)
        .semantics { contentDescription = text }
    Box(m, contentAlignment = Alignment.Center) {
        // Loading-in-button: label cross-fades to the spinner (state token, 150 ms); taps are ignored while loading.
        androidx.compose.animation.AnimatedContent(loading, transitionSpec = dz.kherja.app.ui.glass.motion.bubuMotion().stateTransform(), label = "btnLoading") { busy ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (busy) BubuSpinner(color = fg)
                else {
                    if (leadingIcon != null) BubuIcon(leadingIcon, size = 20.dp, tint = fg)
                    Text(text, color = fg, style = BubuType.button.copy(color = fg), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (trailingIcon != null) BubuIcon(trailingIcon, size = 18.dp, tint = fg, mirror = true)
                }
            }
        }
    }
}

@Composable
fun BubuTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = BubuColor.Blue) {
    Text(
        text, color = color, style = BubuType.label.copy(color = color),
        // 48 dp minimum touch target (age-inclusive: large, easy to hit)
        modifier = modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).pressScale(onClick).padding(horizontal = 8.dp, vertical = 6.dp), textAlign = TextAlign.Center
    )
}

@Composable
fun GlassIconButton(
    icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, badge: Int = 0,
    contentDescription: String? = null, mirror: Boolean = false, dot: Boolean = false,
) {
    // Stitch button-icon: 44px round, bg-surface/85, white border, shadow 0 8 20 -6 navy .12, 20px glyph.
    // The TOUCH target is always >= 48 dp (the visual circle may be smaller): press + semantics live on the outer box.
    val target = if (size < 48.dp) 48.dp else size
    Box(
        modifier.size(target).pressScale(onClick).semantics { if (contentDescription != null) this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(size)
                .bubuShadow(shape = CircleShape, y = 8.dp, blur = 20.dp, color = BubuColor.ShadowNavy, alpha = 0.12f)
                .clip(CircleShape).background(BubuColor.Card.copy(alpha = 0.95f)).border(1.dp, if (BubuThemeMode.pop) Color.Transparent else BubuColor.Outline.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) { BubuIcon(icon, size = 20.dp, mirror = mirror) }
        if (badge > 0) BubuBadge(badge, Modifier.align(Alignment.TopEnd))
        if (dot && badge == 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 10.dp).size(10.dp).clip(CircleShape).background(BubuColor.Burgundy).border(2.dp, Color.White, CircleShape))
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
    val pop = BubuThemeMode.pop
    val shape = if (pop) RoundedCornerShape(minHeight / 2) else RoundedCornerShape(BubuRadius.Input)
    val borderColor = if (error != null) BubuColor.Burgundy else if (pop) Color(0xFFE2DBFF) else BubuColor.OutlineVariant.copy(alpha = 0.6f)
    Column(modifier) {
        if (label != null) {
            Text(label, style = BubuType.label.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(minHeight)
                .bubuShadow(y = 4.dp, blur = 14.dp, shape = shape)
                .clip(shape)
                .background(BubuColor.Card)
                .border(if (pop) 2.dp else 1.dp, borderColor, shape)
                .padding(horizontal = if (pop) 22.dp else 16.dp).alpha(if (enabled) 1f else 0.55f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) { BubuIcon(leadingIcon, size = 22.dp); Spacer(Modifier.width(10.dp)) }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(placeholder, style = BubuType.body.copy(color = BubuA11y.TextHint))
                BasicTextField(
                    value = value, onValueChange = onValueChange, enabled = enabled, singleLine = singleLine,
                    textStyle = BubuType.bodyLg, cursorBrush = SolidColor(BubuColor.Blue),
                    keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
                    visualTransformation = visualTransformation, modifier = Modifier.fillMaxWidth()
                )
            }
            if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
        }
        if (error != null) {
            Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                BubuIcon("error_circle", size = 16.dp)
                Spacer(Modifier.width(6.dp))
                Text(error, style = BubuType.caption.copy(color = BubuColor.Burgundy))
            }
        }
    }
}

@Composable
fun BubuSearchBar(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    onFilter: (() -> Unit)? = null,
) {
    // Stitch search: full pill, h44, bg-surface/90, white border, search glyph 20 inside, optional 44px tune button.
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val shape = RoundedCornerShape(BubuRadius.Pill)
        Row(
            Modifier.weight(1f).height(44.dp)
                .bubuShadow(y = 8.dp, blur = 24.dp, shape = shape, color = BubuColor.ShadowNavy, alpha = 0.08f)
                .clip(shape).background(BubuColor.Card.copy(alpha = 0.90f)).border(1.dp, BubuColor.Hairline, shape).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BubuIcon("search", size = 20.dp, tint = BubuColor.TextSecondary)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(placeholder, style = BubuType.body.copy(color = BubuColor.TextSecondary))
                androidx.compose.foundation.text.BasicTextField(
                    value = value, onValueChange = onValueChange, singleLine = true, textStyle = BubuType.body,
                    cursorBrush = SolidColor(BubuColor.Blue), modifier = Modifier.fillMaxWidth()
                )
            }
        }
        if (onFilter != null) GlassIconButton("tune", onFilter, size = 44.dp)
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
    val symId = BubuSymbolIds.ids[if (filled) sym + "_fill" else sym] ?: BubuSymbolIds.ids[sym]
    val m = modifier.size(size).let { if (mirror) it.mirrorInRtl() else it }
    if (symId != null) {
        Image(painterResource(symId), contentDescription = null, modifier = m, contentScale = ContentScale.Fit,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(tint ?: BubuColor.Navy))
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
        tint != null -> Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), tint.copy(alpha = 0.30f)))
        else -> Brush.verticalGradient(listOf(BubuColor.Card.copy(alpha = 0.92f), BubuColor.Card.copy(alpha = 0.55f)))
    }
    val base = modifier.size(size)
        .bubuShadow(y = 6.dp, blur = 18.dp, shape = shape)
        .clip(shape).background(fill)
        .border(if (selected) 2.dp else 1.dp, if (selected) SolidColor(BubuColor.Blue) else GlassBorderBrush, shape)
    Box(if (onClick != null) base.pressScale(onClick) else base, contentAlignment = Alignment.Center, content = content)
}

@Composable
fun GlassIconTile(icon: String, modifier: Modifier = Modifier, size: Dp = BubuSize.IconTile, tint: Color? = null, onClick: (() -> Unit)? = null) {
    val id3d = Bubu3D.id(icon)
    if (id3d != null) {
        // Night theme: the 3D glass icon IS the tile (no second glass frame behind it).
        val m = modifier.size(size)
        Bubu3DImage(id3d, size, if (onClick != null) m.pressScale(onClick) else m)
    } else GlassTile(modifier, size, tint, onClick = onClick) { BubuIcon(icon, size = size * 0.55f) }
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
        BubuStatus.Success -> BubuColor.SuccessSoft to BubuColor.Success
        BubuStatus.Warning -> BubuColor.WarningSoft to Color(0xFF9A6A00)
        BubuStatus.Danger, BubuStatus.Burgundy -> BubuColor.DangerSoft to BubuColor.Burgundy
        BubuStatus.Info -> BubuColor.LightBlue to BubuColor.Blue
        BubuStatus.Neutral -> BubuColor.Card.copy(alpha = 0.8f) to BubuColor.TextSecondary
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
        modifier.defaultMinSize(18.dp, 18.dp).clip(CircleShape).background(BubuColor.Burgundy)
            .border(1.5.dp, BubuColor.Hairline, CircleShape).padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) { Text(if (count > 99) "99+" else count.toString(), style = BubuType.status.copy(color = Color.White, fontSize = 10.sp)) }
}

/** Round avatar with the blue ring of the reference (initials fallback). */
@Composable
fun BubuAvatar(name: String, modifier: Modifier = Modifier, size: Dp = BubuSize.Avatar, imageName: String? = null) {
    Box(
        modifier.size(size).clip(CircleShape)
            .background(BubuGradient.primary())
            .border(2.dp, Brush.linearGradient(listOf(BubuColor.Blue, BubuColor.BlueSoft)), CircleShape)
            .padding(2.dp).clip(CircleShape).background(BubuColor.LightBlue),
        contentAlignment = Alignment.Center
    ) {
        if (imageName != null) BubuIllustration(imageName, Modifier.fillMaxSize(), ContentScale.Crop)
        else Text(
            name.trim().split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "B" },
            style = BubuType.heading.copy(color = BubuColor.Blue, fontSize = (size.value * 0.36f).sp)
        )
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = BubuType.section)
        if (actionText != null && onAction != null) {
            Row(Modifier.pressScale(onAction), verticalAlignment = Alignment.CenterVertically) {
                Text(actionText, style = BubuType.label.copy(color = BubuColor.Blue))
                Spacer(Modifier.width(2.dp))
                BubuIcon("chevron_right", size = 14.dp, tint = BubuColor.Burgundy, mirror = true)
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
                Text(title, style = BubuType.label.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    val c = if (positive) BubuColor.Success else BubuColor.Burgundy
    Box(
        modifier.bubuShadow(y = 3.dp, blur = 10.dp, shape = RoundedCornerShape(BubuRadius.Pill))
            .clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Card.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(text, style = BubuType.priceSm.copy(color = c)) }
}

@Composable
fun BubuSpinner(modifier: Modifier = Modifier, color: Color = BubuColor.Blue, size: Dp = 22.dp) {
    androidx.compose.material3.CircularProgressIndicator(modifier.size(size), color = color, strokeWidth = 2.5.dp)
}
