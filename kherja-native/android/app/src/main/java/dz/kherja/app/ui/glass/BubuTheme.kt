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
import androidx.compose.ui.unit.sp
import dz.kherja.app.R

/**
 * BUBU glass theme. Fonts: Plus Jakarta Sans (Latin: EN/FR) and IBM Plex Sans Arabic (Arabic), chosen from the
 * active locale. All values come from design/tokens.json via BubuTokens.kt (generated).
 *
 * The reference design is a LIGHT, glass-on-soft-blue look; dark mode is intentionally not offered
 * (the BUBU brand is white/blue/burgundy) so the app always renders the reference palette.
 */
val BubuLatinFamily = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.W400),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.W500),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.W600),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.W700),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.W800),
)
val BubuDisplayFamily = FontFamily(
    Font(R.font.instrument_sans_regular, FontWeight.W400),
    Font(R.font.instrument_sans_medium, FontWeight.W500),
    Font(R.font.instrument_sans_semibold, FontWeight.W600),
    Font(R.font.instrument_sans_bold, FontWeight.W700),
)
val BubuMonoFamily = FontFamily(
    Font(R.font.red_hat_mono_medium, FontWeight.W500),
    Font(R.font.red_hat_mono_semibold, FontWeight.W600),
)
/** Arabic: IBM Plex Sans Arabic (OFL, @fontsource 5.3.0, Arabic+Latin subsets merged into one TTF per weight; picked over Cairo / Readex Pro / Noto Kufi — see design/status/arabic_font_comparison.png). */
val BubuArabicFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.W400),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.W500),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.W600),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.W700),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.W800),
)

val LocalBubuIsArabic = compositionLocalOf { false }

@Composable
@ReadOnlyComposable
private fun spec(s: BubuTextSpec, color: androidx.compose.ui.graphics.Color = BubuColor.TextPrimary): TextStyle {
    val ar = LocalBubuIsArabic.current
    return TextStyle(
        // Stitch: Instrument Sans (display/headline), Plus Jakarta Sans (body/label), Red Hat Mono (ids/PIN/amounts).
        // Arabic always uses IBM Plex Sans Arabic; PIN/ID mono keeps its Latin digits.
        fontFamily = when { ar && s.family != "mono" -> BubuArabicFamily; s.family == "display" -> BubuDisplayFamily; s.family == "mono" -> BubuMonoFamily; else -> BubuLatinFamily },
        letterSpacing = s.letterSpacing.sp,
        fontWeight = FontWeight(s.weight),
        fontSize = s.size.sp,
        // Arabic needs extra line height so tashkeel (diacritics) are never clipped.
        lineHeight = (if (ar) s.lineHeight * 1.15f else s.lineHeight.toFloat()).sp,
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
}

private fun bubuLightScheme() = lightColorScheme(
    primary = BubuColor.Blue, onPrimary = BubuColor.White,
    primaryContainer = BubuColor.LightBlue, onPrimaryContainer = BubuColor.Navy,
    secondary = BubuColor.Burgundy, onSecondary = BubuColor.White,
    secondaryContainer = BubuColor.LightBurgundy, onSecondaryContainer = BubuColor.Burgundy,
    background = BubuColor.Background, onBackground = BubuColor.Navy,
    surface = BubuColor.White, onSurface = BubuColor.Navy,
    surfaceVariant = BubuColor.LightBlue, onSurfaceVariant = BubuColor.TextSecondary,
    outline = BubuColor.TextTertiary, error = BubuColor.Burgundy, onError = BubuColor.White,
)

private fun bubuNightScheme() = androidx.compose.material3.darkColorScheme(
    primary = BubuColor.Blue, onPrimary = BubuColor.OnPrimary,
    primaryContainer = BubuColor.LightBlue, onPrimaryContainer = BubuColor.Blue,
    secondary = BubuColor.Burgundy, onSecondary = BubuColor.OnPrimary,
    secondaryContainer = BubuColor.LightBurgundy, onSecondaryContainer = BubuColor.Burgundy,
    background = BubuColor.Background, onBackground = BubuColor.TextPrimary,
    surface = BubuColor.Card, onSurface = BubuColor.TextPrimary,
    surfaceVariant = BubuColor.SurfaceContainer, onSurfaceVariant = BubuColor.TextSecondary,
    outline = BubuColor.TextTertiary, error = BubuColor.Danger, onError = BubuColor.OnPrimary,
)

private val BubuShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Xs),
    small = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Sm),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Md),
    large = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Card),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(BubuRadius.Sheet),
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
        MaterialTheme(colorScheme = if (BubuThemeMode.night) bubuNightScheme() else bubuLightScheme(), typography = typography, shapes = BubuShapes, content = content)
    }
}
