package dz.kherja.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.ui.glass.BubuColor

/**
 * Legacy colour names kept only so the pre-Aqua composables that still compile (KherjaDesign.kt, BubuMoments.kt, the old
 * PassengerFlow/DriverFlow screens — none of them reachable from the running app) keep building. They now carry the AQUA
 * tokens (BubuColor), so nothing that is ever drawn can show the old royal blue #075BFF / burgundy #85003F again.
 * New code must use dz.kherja.app.ui.glass.BubuColor directly.
 */
val RoyalBlue = BubuColor.Blue          // was #075BFF
val Burgundy = BubuColor.Burgundy       // was #85003F (now the Aqua palette's amber accent)
val KherjaWhite = Color(0xFFFFFFFF)
val LightGray = BubuColor.Background    // was #F7F8FC

/** Mascot tints (legacy) → Aqua tints. */
val BubuFur = BubuColor.BlueSoft
val BubuFace = BubuColor.LightBlue

val SecondaryGray = BubuColor.TextTertiary
val CardBorderGray = BubuColor.OutlineVariant

/** One light Aqua scheme for the whole app (the brand has no dark mode; BubuTheme documents the same decision). */
private val AquaColors = lightColorScheme(
    primary = BubuColor.StageDeep, onPrimary = KherjaWhite,
    primaryContainer = BubuColor.LightBlue, onPrimaryContainer = BubuColor.Navy,
    secondary = BubuColor.Secondary, onSecondary = KherjaWhite,
    secondaryContainer = BubuColor.SecondaryContainer, onSecondaryContainer = BubuColor.Navy,
    tertiary = BubuColor.Burgundy, onTertiary = KherjaWhite,
    background = BubuColor.Background, onBackground = BubuColor.Navy,
    surface = KherjaWhite, onSurface = BubuColor.Navy,
    surfaceVariant = BubuColor.SurfaceContainer, onSurfaceVariant = BubuColor.TextSecondary,
    outline = BubuColor.Outline, outlineVariant = BubuColor.OutlineVariant,
    error = BubuColor.Danger, onError = KherjaWhite,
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
private val Readex = dz.kherja.app.ui.glass.BubuReadexFamily
private val KherjaTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = Readex, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    titleLarge = TextStyle(
        fontFamily = Readex, fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = Readex, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = Readex, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = Readex, fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = Readex, fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = Readex, fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = Readex, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = Readex, fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp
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
@Suppress("UNUSED_PARAMETER")
fun KherjaTheme(darkTheme: Boolean = false /* kept for legacy test call sites; the brand is light-only */, content: @Composable () -> Unit) {
    // Fonts / layout direction follow the active app locale inside BubuTheme; this wrapper only supplies the Aqua
    // Material scheme to any screen that still reads MaterialTheme.colorScheme (never the old blue / burgundy).
    MaterialTheme(
        colorScheme = AquaColors,
        typography = KherjaTypography,
        shapes = KherjaShapes,
        content = content
    )
}
