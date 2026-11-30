package dz.kherja.app.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.R

/**
 * BUBU design system — single source of truth for shared visuals.
 * Mirrors the approved prototype (white cards on a light-grey page,
 * 12 dp corners, soft shadows, one primary action per screen).
 * Visual only: every component keeps the caller's behaviour (click
 * handlers, enabled logic, semantics / content-descriptions).
 */

// Spacing tokens (replace the ad-hoc Spacer(8/12/16.dp) scatter).
val ScreenPadding: Dp = 16.dp
val SectionGap: Dp = 20.dp
val CardGap: Dp = 12.dp
val InnerGap: Dp = 8.dp
val ButtonCorner: Dp = 14.dp
val CardCorner: Dp = 12.dp

/** Solid page background for every screen root (belt-and-braces fix for
 * the transition ghosting: the outgoing screen can never show through). */
@Composable
fun Modifier.screenBackground(): Modifier =
    this.background(MaterialTheme.colorScheme.background)

/**
 * THE card for every list row, fare, driver, place, parcel, request,
 * earning and ticket row: white surface, 12 dp corners, 1 dp border,
 * 2 dp elevation, 16 dp inner padding.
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
    val elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
        ) { Column(Modifier.padding(16.dp)) { content() } }
    } else {
        Card(
            modifier = modifier,
            shape = shape,
            colors = colors,
            border = border,
            elevation = elevation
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
 * (the main action). Min 48 dp high, 14 dp corners.
 */
@Composable
fun KherjaPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val tap = rememberHapticClick(onClick)
    Button(
        onClick = tap,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).bubuPressScale(interaction),
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = RoyalBlue,
            contentColor = Color.White
        )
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
    val interaction = remember { MutableInteractionSource() }
    val tap = rememberHapticClick(onClick)
    OutlinedButton(
        onClick = tap,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).bubuPressScale(interaction),
        enabled = enabled,
        shape = ButtonShape,
        border = BorderStroke(1.5.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = textColor
        )
    ) { ButtonLabel(text) }
}

/**
 * Destructive filled button — burgundy fill, white text. Only for
 * genuinely destructive confirms (Sign out, Delete account, Cancel ride).
 */
@Composable
fun KherjaDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    val tap = rememberHapticClick(onClick)
    Button(
        onClick = tap,
        interactionSource = interaction,
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp).bubuPressScale(interaction),
        enabled = enabled,
        shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Burgundy,
            contentColor = Color.White
        )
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
        colors = ButtonDefaults.textButtonColors(contentColor = RoyalBlue)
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
        colors = ButtonDefaults.textButtonColors(contentColor = Burgundy)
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
                style = MaterialTheme.typography.bodyMedium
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
