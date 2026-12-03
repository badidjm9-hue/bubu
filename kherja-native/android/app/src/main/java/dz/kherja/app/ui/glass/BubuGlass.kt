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
    val fill = if (strong) BubuAlpha.GlassStrong else BubuAlpha.Glass
    val base = modifier
        .bubuShadow(shape = shape)
        .clip(shape)
        .background(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = fill + 0.10f), Color.White.copy(alpha = fill - 0.06f)))
        )
        .border(1.dp, GlassBorderBrush, shape)
    val clickable = if (onClick != null) base.pressScale(onClick) else base
    Column(clickable.padding(contentPadding), content = content)
}

/** Subtle press feedback (scale spring) used by every tappable glass element. */
fun Modifier.pressScale(onClick: () -> Unit, enabled: Boolean = true, pressed: Float = 0.97f): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (isPressed) pressed else 1f,
        spring(dampingRatio = BubuMotion.SpringDamping, stiffness = BubuMotion.SpringStiffness), label = "press"
    )
    this
        .scale(s)
        .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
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
) {
    val shape = RoundedCornerShape(BubuRadius.Pill)
    val (bg, fg, border) = when (style) {
        BubuButtonStyle.Primary -> Triple(BubuGradient.primary(), Color.White, null)
        BubuButtonStyle.Burgundy -> Triple(BubuGradient.burgundy(), Color.White, null)
        BubuButtonStyle.Glass -> Triple<Brush, Color, BorderStroke?>(
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.78f))), BubuColor.Navy,
            BorderStroke(1.dp, GlassBorderBrush)
        )
        BubuButtonStyle.Destructive -> Triple<Brush, Color, BorderStroke?>(
            SolidColor(BubuColor.LightBurgundy), BubuColor.Burgundy, BorderStroke(1.dp, BubuColor.Burgundy.copy(alpha = 0.18f))
        )
        BubuButtonStyle.Ghost -> Triple<Brush, Color, BorderStroke?>(SolidColor(Color.Transparent), BubuColor.Blue, null)
    }
    val glow = when (style) {
        BubuButtonStyle.Primary -> BubuColor.Blue
        BubuButtonStyle.Burgundy -> BubuColor.Burgundy
        else -> BubuColor.GlassShadow
    }
    val m = modifier
        .fillMaxWidth()
        .height(height)
        .then(
            if (style == BubuButtonStyle.Ghost || style == BubuButtonStyle.Destructive) Modifier
            else Modifier.bubuShadow(y = BubuElevation.ButtonY, blur = BubuElevation.ButtonBlur, shape = shape, color = glow, alpha = BubuElevation.ButtonAlpha)
        )
        .clip(shape)
        .background(bg)
        .let { if (border != null) it.border(border, shape) else it }
        .alpha(if (enabled) 1f else 0.5f)
        .pressScale(onClick = { if (enabled && !loading) onClick() }, enabled = enabled)
        .semantics { contentDescription = text }
    Box(m, contentAlignment = Alignment.Center) {
        // top sheen: the 3D "lit from above" highlight on gradient buttons
        if (style == BubuButtonStyle.Primary || style == BubuButtonStyle.Burgundy) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), endY = 90f)
                )
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loading) BubuSpinner(color = fg)
            else {
                if (leadingIcon != null) BubuIcon(leadingIcon, size = 22.dp, tint = null)
                Text(text, color = fg, style = BubuType.button.copy(color = fg), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (trailingIcon != null) BubuIcon(trailingIcon, size = 20.dp, tint = fg, mirror = true)
            }
        }
    }
}

@Composable
fun BubuTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = BubuColor.Blue) {
    Text(
        text, color = color, style = BubuType.label.copy(color = color),
        modifier = modifier.pressScale(onClick).padding(horizontal = 8.dp, vertical = 6.dp), textAlign = TextAlign.Center
    )
}

/** Round glass icon button (bell, back, support headset, call, chat) — reference top bars & driver card. */
@Composable
fun GlassIconButton(
    icon: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 44.dp, badge: Int = 0,
    contentDescription: String? = null, mirror: Boolean = false,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(size)
                .bubuShadow(shape = CircleShape, y = 4.dp, blur = 14.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.97f), Color.White.copy(alpha = 0.80f))))
                .border(1.dp, GlassBorderBrush, CircleShape)
                .pressScale(onClick)
                .semantics { if (contentDescription != null) this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center
        ) { BubuIcon(icon, size = size * 0.52f, mirror = mirror) }
        if (badge > 0) BubuBadge(badge, Modifier.align(Alignment.TopEnd))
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
    val shape = RoundedCornerShape(BubuRadius.Input)
    val borderColor = if (error != null) BubuColor.Burgundy else Color.White.copy(alpha = 0.9f)
    Column(modifier) {
        if (label != null) {
            Text(label, style = BubuType.label.copy(color = BubuColor.TextSecondary), modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(minHeight)
                .bubuShadow(y = 4.dp, blur = 14.dp, shape = shape)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.78f))
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 16.dp).alpha(if (enabled) 1f else 0.55f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIcon != null) { BubuIcon(leadingIcon, size = 22.dp); Spacer(Modifier.width(10.dp)) }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(placeholder, style = BubuType.body.copy(color = BubuColor.TextTertiary))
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

/** Reference search pill ("Search in BUBU…"). */
@Composable
fun BubuSearchBar(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    onFilter: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BubuTextField(value, onValueChange, Modifier.weight(1f), placeholder = placeholder, leadingIcon = "search", minHeight = 52.dp)
        if (onFilter != null) GlassIconButton("filter", onFilter, size = 52.dp)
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
    name: String, modifier: Modifier = Modifier, size: Dp = BubuSize.Icon, tint: Color? = null, mirror: Boolean = false,
) {
    val id = BubuAssetIds.icons[name] ?: 0
    val m = modifier.size(size).let { if (mirror) it.mirrorInRtl() else it }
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
        else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.55f)))
    }
    val base = modifier.size(size)
        .bubuShadow(y = 6.dp, blur = 18.dp, shape = shape)
        .clip(shape).background(fill)
        .border(if (selected) 2.dp else 1.dp, if (selected) SolidColor(BubuColor.Blue) else GlassBorderBrush, shape)
    Box(if (onClick != null) base.pressScale(onClick) else base, contentAlignment = Alignment.Center, content = content)
}

@Composable
fun GlassIconTile(icon: String, modifier: Modifier = Modifier, size: Dp = BubuSize.IconTile, tint: Color? = null, onClick: (() -> Unit)? = null) {
    GlassTile(modifier, size, tint, onClick = onClick) { BubuIcon(icon, size = size * 0.55f) }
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
        BubuStatus.Neutral -> Color.White.copy(alpha = 0.8f) to BubuColor.TextSecondary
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
            .border(1.5.dp, Color.White, CircleShape).padding(horizontal = 4.dp),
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
            .clip(RoundedCornerShape(BubuRadius.Pill)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 9.dp)
    ) { Text(text, style = BubuType.priceSm.copy(color = c)) }
}

@Composable
fun BubuSpinner(modifier: Modifier = Modifier, color: Color = BubuColor.Blue, size: Dp = 22.dp) {
    androidx.compose.material3.CircularProgressIndicator(modifier.size(size), color = color, strokeWidth = 2.5.dp)
}
