package dz.kherja.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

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

private val LightColors = lightColorScheme(
    primary = RoyalBlue,
    onPrimary = KherjaWhite,
    secondary = Burgundy,
    onSecondary = KherjaWhite,
    background = KherjaWhite,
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
        content = content
    )
}
