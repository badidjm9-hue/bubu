package dz.kherja.app.ui.glass

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dz.kherja.app.R

/**
 * BUBU "purple stage" theme. ONE family for every language: Readex Pro (OFL, Latin + Arabic in the same design, so the app
 * looks the same in FR / EN / AR), and Space Mono (OFL) only for small uppercase eyebrow labels. Colours come from
 * design/tokens.json via BubuTokens.kt (generated); the type SIZES of the stage board (body 16, inputs 17, buttons 16 bold,
 * section titles 28 bold tight, display 40-44) are set here on top of the generated scale.
 *
 * Light only: deep purple stage scenes and primary buttons, white working sheets, lilac light, lime for the chosen thing.
 */
val BubuReadexFamily = FontFamily(
    Font(R.font.readex_pro_regular, FontWeight.W400),
    Font(R.font.readex_pro_medium, FontWeight.W500),
    Font(R.font.readex_pro_semibold, FontWeight.W600),
    Font(R.font.readex_pro_bold, FontWeight.W700),
    Font(R.font.readex_pro_bold, FontWeight.W800),
)
/** Space Mono: eyebrows ("VOTRE CHAUFFEUR", "DERNIÈRES COURSES"), uppercase, never for Arabic words. */
val BubuSpaceMonoFamily = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.W400),
    Font(R.font.space_mono_bold, FontWeight.W700),
)
/** Kept names (older call sites): all Readex Pro now. */
val BubuLatinFamily = BubuReadexFamily
val BubuDisplayFamily = BubuReadexFamily
val BubuArabicFamily = BubuReadexFamily
/** Codes / PINs / ids: Readex Pro with tabular digits (Space Mono is reserved for eyebrows). */
val BubuMonoFamily = BubuReadexFamily

val LocalBubuIsArabic = compositionLocalOf { false }

/** Stage board sizes on top of the generated scale (BubuTypeScale is generated and stays untouched). */
private fun stage(s: BubuTextSpec): BubuTextSpec = when {
    s === BubuTypeScale.DisplayLg -> s.copy(size = 42, lineHeight = 44, letterSpacing = -1.2f)
    s === BubuTypeScale.Display -> s.copy(size = 34, lineHeight = 38, letterSpacing = -0.9f)
    s === BubuTypeScale.Title -> s.copy(size = 28, lineHeight = 32, letterSpacing = -0.8f)
    s === BubuTypeScale.Heading -> s.copy(size = 22, lineHeight = 27, letterSpacing = -0.5f)
    s === BubuTypeScale.Section -> s.copy(size = 18, weight = 700, lineHeight = 23, letterSpacing = -0.3f)
    s === BubuTypeScale.BodyLg -> s.copy(size = 17, weight = 400, lineHeight = 24)
    s === BubuTypeScale.Body -> s.copy(size = 16, lineHeight = 23)
    s === BubuTypeScale.BodySm -> s.copy(size = 14, lineHeight = 19, letterSpacing = 0f)
    s === BubuTypeScale.Caption -> s.copy(size = 13, lineHeight = 18, letterSpacing = 0f)
    s === BubuTypeScale.Label -> s.copy(size = 15, lineHeight = 20, letterSpacing = 0f)
    s === BubuTypeScale.LabelMd -> s.copy(size = 13, lineHeight = 17, letterSpacing = 0f)
    s === BubuTypeScale.LabelSm -> s.copy(size = 12, lineHeight = 15, letterSpacing = 0f)
    s === BubuTypeScale.Button -> s.copy(size = 16, weight = 700, lineHeight = 20, letterSpacing = -0.15f)
    s === BubuTypeScale.Price -> s.copy(size = 28, lineHeight = 32, letterSpacing = -0.8f)
    s === BubuTypeScale.PriceSm -> s.copy(size = 17, lineHeight = 21, letterSpacing = -0.3f)
    s === BubuTypeScale.Status -> s.copy(size = 12, lineHeight = 15, letterSpacing = 0f)
    else -> s
}

@Composable
@ReadOnlyComposable
private fun spec(raw: BubuTextSpec, color: androidx.compose.ui.graphics.Color = BubuColor.TextPrimary): TextStyle {
    val ar = LocalBubuIsArabic.current
    val s = stage(raw)
    return TextStyle(
        fontFamily = BubuReadexFamily,
        // Arabic letters join: any tracking breaks the joins, so Arabic text is never letter-spaced.
        letterSpacing = (if (ar) 0f else s.letterSpacing).sp,
        fontWeight = FontWeight(s.weight),
        fontSize = s.size.sp,
        // Arabic needs extra line height so tashkeel (diacritics) are never clipped.
        lineHeight = (if (ar) s.lineHeight * 1.15f else s.lineHeight.toFloat()).sp,
        // Prices, counters and codes never jump while they change.
        fontFeatureSettings = if (s.family == "mono" || raw === BubuTypeScale.Price || raw === BubuTypeScale.PriceSm) "tnum" else null,
        color = color,
    )
}

/** Typography accessors: `BubuType.title`, `BubuType.body.copy(color = ...)`. */
object BubuType {
    val display @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Display)
    val title @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Title)
    val heading @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Heading)
    val section @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Section)
    val bodyLg @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.BodyLg)
    val body @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Body)
    val bodySm @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.BodySm, BubuColor.TextSecondary)
    val caption @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Caption, BubuColor.TextSecondary)
    val label @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Label)
    val button @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Button, BubuColor.OnPrimary)
    val price @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Price)
    val priceSm @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.PriceSm)
    val status @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.Status)
    val displayLg @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.DisplayLg)
    val labelMd @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.LabelMd)
    val labelSm @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.LabelSm)
    val mono @Composable @ReadOnlyComposable get() = spec(BubuTypeScale.MonoMd)
    /** Stage eyebrow: Space Mono 12 sp UPPERCASE (call sites pass the text through [eyebrowText]). Arabic falls back to Readex medium. */
    val eyebrow @Composable @ReadOnlyComposable get() = if (LocalBubuIsArabic.current)
        TextStyle(fontFamily = BubuReadexFamily, fontWeight = FontWeight.W500, fontSize = 13.sp, lineHeight = 18.sp, color = BubuColor.Electric)
    else TextStyle(fontFamily = BubuSpaceMonoFamily, fontWeight = FontWeight.W400, fontSize = 12.sp, lineHeight = 17.sp, letterSpacing = 0.25.sp, color = BubuColor.Electric)
}

/** Eyebrow text: uppercase in Latin scripts (Arabic has no case). */
fun eyebrowText(s: String): String = s.uppercase()

private fun bubuLightScheme() = lightColorScheme(
    primary = BubuColor.StageDeep, onPrimary = BubuColor.White,
    primaryContainer = BubuColor.LightBlue, onPrimaryContainer = BubuColor.Navy,
    secondary = BubuColor.Burgundy, onSecondary = BubuColor.White,
    secondaryContainer = BubuColor.LightBurgundy, onSecondaryContainer = BubuColor.Burgundy,
    background = BubuColor.Background, onBackground = BubuColor.Navy,
    surface = BubuColor.White, onSurface = BubuColor.Navy,
    surfaceVariant = BubuColor.LightBlue, onSurfaceVariant = BubuColor.TextSecondary,
    outline = BubuColor.TextTertiary, error = BubuColor.Burgundy, onError = BubuColor.White,
)

private val BubuShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Xs),
    small = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Sm),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Md),
    large = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Card),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)

@Composable
fun BubuTheme(content: @Composable () -> Unit) {
    val lang = LocalConfiguration.current.locales.get(0)?.language ?: "en"
    val ar = lang == "ar"
    val family = if (ar) BubuArabicFamily else BubuLatinFamily
    val typography = Typography().let { t ->
        t.copy(
            displayLarge = t.displayLarge.copy(fontFamily = family), displayMedium = t.displayMedium.copy(fontFamily = family),
            displaySmall = t.displaySmall.copy(fontFamily = family), headlineLarge = t.headlineLarge.copy(fontFamily = family),
            headlineMedium = t.headlineMedium.copy(fontFamily = family), headlineSmall = t.headlineSmall.copy(fontFamily = family),
            titleLarge = t.titleLarge.copy(fontFamily = family), titleMedium = t.titleMedium.copy(fontFamily = family),
            titleSmall = t.titleSmall.copy(fontFamily = family), bodyLarge = t.bodyLarge.copy(fontFamily = family),
            bodyMedium = t.bodyMedium.copy(fontFamily = family), bodySmall = t.bodySmall.copy(fontFamily = family),
            labelLarge = t.labelLarge.copy(fontFamily = family), labelMedium = t.labelMedium.copy(fontFamily = family),
            labelSmall = t.labelSmall.copy(fontFamily = family),
        )
    }
    CompositionLocalProvider(LocalBubuIsArabic provides ar) {
        MaterialTheme(colorScheme = bubuLightScheme(), typography = typography, shapes = BubuShapes, content = content)
    }
}
