package dz.kherja.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * BUBU brand colours (mirrors iOS Theme.swift). Do not change;
 * the BUBU logo and brand colours are fixed.
 */
val RoyalBlue = Color(0xFF075BFF)
val Burgundy = Color(0xFF85003F)
val KherjaWhite = Color(0xFFFFFFFF)
val LightGray = Color(0xFFF7F8FC)

/** BUBU mascot colours (light-blue shy fluffy blob, user-approved 2026-11-29). */
val BubuFur = Color(0xFF8EC5EE)
val BubuFace = Color(0xFF8FAFFF)

/**
 * Secondary text grey (already used as onSurfaceVariant) and the card
 * border grey used by every KherjaCard.
 */
val SecondaryGray = Color(0xFF6B7280)
val CardBorderGray = Color(0xFFE5E7EB)

private val LightColors = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = KherjaWhite,
    secondary = Burgundy,
    onSecondary = KherjaWhite,
    // Light-grey page background (prototype): white is reserved for cards.
    background = LightGray,
    onBackground = Color(0xFF111827),
    surface = KherjaWhite,
    onSurface = Color(0xFF111827),
    surfaceVariant = LightGray,
    onSurfaceVariant = Color(0xFF6B7280)
)

private val DarkColors = darkColorScheme(
    primary = RoyalBlue,
    onPrimary = KherjaWhite,
    secondary = Burgundy,
    onSecondary = KherjaWhite,
    background = Color(0xFF111827),
    onBackground = Color(0xFFF9FAFB),
    surface = Color(0xFF1F2937),
    onSurface = Color(0xFFF9FAFB),
    surfaceVariant = Color(0xFF374151),
    onSurfaceVariant = Color(0xFFD1D5DB)
)

/**
 * Type scale matching the approved prototype (system font, Apple-HIG
 * minimalism — no custom font family), with a premium finish: headings
 * use tight Apple-style tracking (-0.5 sp / -0.25 sp) so titles read
 * crisp and editorial; body text keeps neutral spacing.
 * - screen title 24 sp bold (headlineSmall)
 * - section title 17 sp semibold (titleMedium)
 * - body 15 sp (bodyLarge / bodyMedium)
 * - caption 12 sp (labelSmall)
 */
private val KherjaTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp
    )
)

/**
 * Shapes: cards 12 dp, text fields 12 dp, bottom sheets / dialogs
 * 16 dp. Primary buttons use their own 14 dp corner (see KherjaDesign),
 * not the M3 stadium pill.
 */
private val KherjaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

/**
 * Honest offline/sync states. The UI must NEVER present a pending item as
 * confirmed (mirrors iOS SyncState).
 * - AVAILABLE_OFFLINE: cached while online, viewable offline.
 * - PENDING_SYNC: created offline, stored locally, NOT yet sent to the server.
 * - CONFIRMED_ONLINE: the server acknowledged it.
 * - SYNC_FAILED: a send attempt failed; user action / retry is required.
 */
@Composable
fun KherjaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = KherjaTypography,
        shapes = KherjaShapes,
        content = content
    )
}
