package dz.kherja.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R

/**
 * BUBU design system — single source of truth for shared visuals.
 * Premium 3D Soft Realism finish on the approved prototype (white cards
 * on a light-grey page, 12 dp corners, one primary action per screen):
 * cards lift with a soft, blue-tinted realistic shadow; chips and
 * map overlays use SUBTLE Liquid Glass (translucent white, text stays
 * fully legible); the primary button lifts further; the car hero gets
 * a soft ground shadow and sky glow for 3D depth.
 * Visual only: every component keeps the caller's behaviour (click
 * handlers, enabled logic, semantics / content-descriptions). All
 * colours are tints of the official identity (Royal Blue, Burgundy,
 * White, Light Gray, BUBU sky blue) — no new hues.
 */

// Spacing tokens (replace the ad-hoc Spacer(8/12/16.dp) scatter).
val ScreenPadding: Dp = 16.dp
val SectionGap: Dp = 20.dp
val CardGap: Dp = 12.dp
val InnerGap: Dp = 8.dp
val ButtonCorner: Dp = 14.dp
val CardCorner: Dp = 12.dp

/** Soft-realism shadow depths: cards rest at 4 dp, hero art at 12 dp. */
val SoftCardShadow: Dp = 4.dp
val HeroShadow: Dp = 12.dp

/** Subtle Liquid Glass: translucent white, never below 0.85 alpha so
 * text on top stays fully legible. */
val GlassAlpha: Float = 0.85f

/** Solid page background for every screen root (belt-and-braces fix for
 * the transition ghosting: the outgoing screen can never show through). */
@Composable
fun Modifier.screenBackground(): Modifier =
    this.background(MaterialTheme.colorScheme.background)

/**
 * Multi-layer soft realistic shadow for cards: a blue-tinted spot
 * shadow (the light comes from the brand blue) over a faint black
 * ambient shadow. Apply outside a Card whose own elevation is 0 dp so
 * the two shadows never double up.
 */
@Composable
fun Modifier.softCardShadow(elevation: Dp = SoftCardShadow): Modifier =
    this.shadow(
        elevation = elevation,
        shape = RoundedCornerShape(CardCorner),
        clip = false,
        ambientColor = Color.Black.copy(alpha = 0.08f),
        spotColor = RoyalBlue.copy(alpha = 0.10f)
    )

/**
 * Subtle Liquid Glass surface: translucent white with a faint white
 * rim. Use ONLY for small floating surfaces — chips, badges, pills and
 * map overlays — never for full screens or large cards.
 */
@Composable
fun Modifier.liquidGlassBackground(corner: Dp = 16.dp): Modifier =
    this
        .background(Color.White.copy(alpha = GlassAlpha), RoundedCornerShape(corner))
        .border(1.dp, Color.White.copy(alpha = 0.60f), RoundedCornerShape(corner))

/**
 * THE card for every list row, fare, driver, place, parcel, request,
 * earning and ticket row: white surface, 12 dp corners, 1 dp border,
 * soft blue-tinted realistic shadow, 16 dp inner padding.
 */
@Composable
fun KherjaCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(CardCorner)
    val colors = CardDefaults.cardColors(containerColor = Color.White)
    val border = BorderStroke(1.dp, CardBorderGray)
    // Elevation 0 dp: the realistic shadow comes from softCardShadow.
    val elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier.softCardShadow(),
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
        ) { Column(Modifier.padding(16.dp)) { content() } }
    } else {
        Card(
            modifier = modifier.softCardShadow(),
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
        ) { Column(Modifier.padding(16.dp)) { content() } }
    }
}

/**
 * Liquid Glass card for floating overlays (map chips, driver ETA pill,
 * offline badge): translucent white, 16 dp corners, white rim, soft
 * shadow. Text inside stays fully opaque.
 */
@Composable
fun KherjaGlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val glass = Modifier
        .liquidGlassBackground(corner = 16.dp)
        .shadow(
            elevation = SoftCardShadow,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = 0.08f),
            spotColor = RoyalBlue.copy(alpha = 0.10f)
        )
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.then(glass),
            shape = shape,
            color = Color.Transparent
        ) { Column(Modifier.padding(16.dp)) { content() } }
    } else {
        Surface(
            modifier = modifier.then(glass),
            shape = shape,
            color = Color.Transparent
        ) { Column(Modifier.padding(16.dp)) { content() } }
    }
}

private val ButtonShape = RoundedCornerShape(ButtonCorner)

/** Button label: 15 sp semibold. */
@Composable
private fun ButtonLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall)
}

/**
 * Primary button — royal blue fill, white text. Exactly ONE per screen
 * (the main action). Min 48 dp high, 14 dp corners. Lifts off the page
 * with a soft realistic shadow (4 dp resting, 8 dp when pressed);
 * 24 dp side padding gives the label room to breathe.
 */
@Composable
fun KherjaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = RoyalBlue,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 4.dp,
            pressedElevation = 8.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 24.dp)
    ) { ButtonLabel(text) }
}

/**
 * Secondary button — white fill, 1.5 dp royal-blue border, royal-blue
 * text. For the second action on a screen (Goods / Offline on Home,
 * View trip, Retry). Border/text colours can be overridden (e.g. SOS
 * uses a burgundy outline).
 */
@Composable
fun KherjaSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    borderColor: Color = RoyalBlue,
    textColor: Color = RoyalBlue
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.5.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = textColor
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) { ButtonLabel(text) }
}

/**
 * Destructive filled button — burgundy fill, white text. Only for
 * genuinely destructive confirms (Sign out, Delete account, Cancel ride).
 * Same soft realistic lift as the primary button.
 */
@Composable
fun KherjaDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Burgundy,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 4.dp,
            pressedElevation = 8.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 24.dp)
    ) { ButtonLabel(text) }
}

/** Tertiary action — no fill, royal-blue text (Cancel, Mark read). */
@Composable
fun KherjaTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = RoyalBlue),
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) { ButtonLabel(text) }
}

/** Tertiary destructive action — no fill, burgundy text (Decline, Delete). */
@Composable
fun KherjaDestructiveTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = Burgundy),
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) { ButtonLabel(text) }
}

/**
 * White card row, 56 dp min height: leading icon in a 40 dp light-grey
 * rounded square, title + optional subtitle, chevron trailing (or a
 * custom trailing slot, e.g. a switch or status pill). Replaces every
 * "stack of blue buttons that navigates".
 */
@Composable
fun KherjaListRow(
    title: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    KherjaCard(modifier = modifier, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(LightGray, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = if (icon != null) 12.dp else 0.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryGray
                    )
                }
            }
            if (trailing != null) {
                trailing()
            } else if (onClick != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = SecondaryGray
                )
            }
        }
    }
}

/** Section header: 17 sp semibold + 12 dp top / 8 dp bottom spacing. */
@Composable
fun KherjaSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier.padding(top = 12.dp, bottom = 8.dp)
    )
}

/**
 * Avatar: 56 dp circle, light-blue tinted background with initials in
 * royal blue. No invented photo.
 */
@Composable
fun KherjaAvatar(name: String, size: Dp = 56.dp) {
    val initials = name.trim().split(" ").filter { it.isNotEmpty() }
        .take(2).map { it.first().uppercaseChar() }.joinToString("")
        .ifEmpty { "?" }
    Box(
        modifier = Modifier
            .size(size)
            .background(BubuFur.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = RoyalBlue,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

/**
 * Small status pill: tinted background + coloured text (e.g. approval
 * status, ticket status). Colours are the caller's choice (green
 * approved, amber under-review, burgundy rejected/suspended).
 */
@Composable
fun KherjaStatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(color.copy(alpha = 0.15f), RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Small Liquid Glass pill for floating labels over maps and hero art
 * (e.g. ETA, "Offline", price tag): translucent white, royal-blue text,
 * soft shadow. Text stays fully opaque.
 */
@Composable
fun KherjaGlassPill(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .liquidGlassBackground(corner = 20.dp)
            .shadow(
                elevation = 2.dp,
                shape = RoundedCornerShape(20.dp),
                clip = false,
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = RoyalBlue.copy(alpha = 0.10f)
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = RoyalBlue,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

/**
 * Selection chip (vehicle / category / size pickers): selected = royal-blue
 * tint background + royal-blue text + royal-blue border; unselected =
 * light-grey background + dark text. Same selection logic as before.
 */
@Composable
fun KherjaChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) RoyalBlue.copy(alpha = 0.12f) else LightGray,
        border = if (selected) BorderStroke(1.dp, RoyalBlue) else null
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                color = if (selected) RoyalBlue else Color(0xFF111827),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                style = MaterialTheme.typography.bodyMedium,
                // One line, never wrapped mid-word: a squeezed chip used
                // to render "Receipts" as "Receipt s" (build #15). Rows
                // that cannot fit all chips must scroll instead.
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * The BUBU car hero — the cute smiling blue 3D car with BUBU driving, on
 * the soft blue sky background with the Algiers city/palm silhouette
 * (mosque domes, minarets, palm trees). This is the exact image from the
 * approved reference design (`res/drawable/bubu_car_hero.webp`, copied from
 * `workspace/bubu/media-generation-bubu-driving-blue-car-…webp`).
 * Used full-bleed on Book Ride and on the auth start screens, and cropped
 * on the Home "Where to today?" banner. Decorative: no content description.
 */
@Composable
fun BubuCarHero(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.bubu_car_hero),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

/**
 * 3D hero treatment: the car art floats on a soft sky glow (a radial
 * BUBU-blue halo fading to transparent) with a realistic ground shadow
 * under the rounded frame, so the illustration reads as a physical
 * object with depth rather than a flat picture.
 */
@Composable
fun BubuCarHeroCard(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Sky glow behind the art (matchParentSize so the halo fills the frame).
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            BubuFur.copy(alpha = 0.35f),
                            BubuFur.copy(alpha = 0.0f)
                        )
                    )
                )
        )
        BubuCarHero(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = HeroShadow,
                    shape = shape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.10f),
                    spotColor = BubuFur.copy(alpha = 0.35f)
                )
                .background(Color.White, shape)
                .clip(shape)
        )
    }
}

// ---------------------------------------------------------------------------
// Premium board tokens (2026-12-02, "BUBU — Move · Deliver · Connect").
//
// ADDITIVE ONLY: nothing above was changed. These are the new colours from
// the premium board, plus the gradient / glass / radius tokens the new
// premium components (ui/theme/BubuPremium.kt, ui/shared/PremiumComponents.kt)
// build on. DATA AND LOGIC UNCHANGED: fares, demo data, auth, negotiation
// and the PIN-only parcel flow are untouched by this section.
// - Dark Navy #101A3C, Soft Blue #EAF1FF, Light Burgundy #F9EAF1.
// - Green is ONLY for online / verified / success; red is ONLY for
//   errors / destructive actions. Both are single canonical values so
//   screens stop inventing their own greens/reds (build #15 audit found
//   0xFF15803D in 20 places and 0xFFB45309 / 0xFFED8A00 ambers scattered
//   across screens — new code must use these tokens instead).
// - The blue-gradient light end is a TINT of Royal Blue, not a new hue.
// ---------------------------------------------------------------------------

/** Premium board navy (text on dark surfaces, dark gradient end). */
val DarkNavy = Color(0xFF101A3C)

/** Premium board soft blue (tinted surfaces, selected chips, hero glow). */
val SoftBlue = Color(0xFFEAF1FF)

/** Premium board light burgundy (tinted burgundy surfaces). */
val LightBurgundy = Color(0xFFF9EAF1)

/** Light tint of Royal Blue — the light end of the primary gradient. */
val PremiumBlueLight = Color(0xFF3D8BFF)

/** The ONE green: online / verified / success only. */
val PremiumSuccessGreen = Color(0xFF15803D)

/** The ONE red: errors / destructive actions only. */
val PremiumErrorRed = Color(0xFFDC2626)

/** The ONE amber: pending / under-review / warning only. */
val PremiumAmber = Color(0xFFB45309)

/** Primary ink for premium surfaces (near-black navy, warmer than #111827). */
val PremiumInk = Color(0xFF101A3C)

/** Primary button gradient: Royal Blue → lighter Royal Blue tint. */
val PremiumBlueGradient: Brush
    get() = Brush.horizontalGradient(listOf(RoyalBlue, PremiumBlueLight))

/** Burgundy gradient for premium burgundy surfaces (badges, accents). */
val PremiumBurgundyGradient: Brush
    get() = Brush.horizontalGradient(listOf(Burgundy, Color(0xFFA80050)))

/** Premium glass: translucent white for floating surfaces (see GlassCard). */
val PremiumGlassAlpha: Float = 0.72f

/** Premium radii: cards 20 dp, pills fully rounded, buttons 16 dp. */
val PremiumCardCorner: Dp = 20.dp
val PremiumButtonCorner: Dp = 16.dp
val PremiumSheetCorner: Dp = 28.dp
