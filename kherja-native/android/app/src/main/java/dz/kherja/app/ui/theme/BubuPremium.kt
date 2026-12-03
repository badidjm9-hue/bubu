package dz.kherja.app.ui.theme

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * BUBU Premium design tokens — Phase 2 of the premium redesign
 * ("BUBU — Move · Deliver · Connect", board 2026-12-02).
 *
 * Premium Apple-inspired, glassmorphism, soft 3D realism: frosted
 * translucent surfaces, fine white borders, soft ambient shadows,
 * rounded cards, floating translucent UI, subtle blue/burgundy
 * gradients, generous white space.
 *
 * This file is TOKENS ONLY (colours live in Theme.kt / KherjaDesign.kt —
 * the premium colours DarkNavy / SoftBlue / LightBurgundy /
 * PremiumSuccessGreen / PremiumErrorRed / PremiumAmber were added to
 * KherjaDesign.kt; nothing there was rewritten). Shared components built
 * on these tokens live in ui/shared/PremiumComponents.kt. No screen was
 * restyled here — Phase 2 is the system only; screens adopt it in Phase 3.
 *
 * Rules for callers:
 * - Green ONLY for online / verified / success ([PremiumSuccessGreen]);
 *   red ONLY for errors / destructive ([PremiumErrorRed]).
 * - Never hardcode a hex colour in a screen again — use these tokens.
 * - Never invent a "Business" tile, a Google sign-in button, or any
 *   fake/dead button. No business logic, pricing, fares (320/470/250),
 *   demo data (Samira, Ahmed B. / Toyota Corolla) or auth behaviour
 *   changes in this file.
 * - RTL: all new components use start/end padding and MaterialTheme
 *   typography (which follows the app locale set in MainActivity —
 *   AR renders RTL automatically). Never use absolute left/right
 *   padding in premium components.
 */

/** Spacing scale — generous white space, Apple-HIG-like rhythm. */
object BubuSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
    val section: Dp = 28.dp
}

/** Radius scale — soft rounded cards, fully-rounded pills. */
object BubuRadius {
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val card: Dp = 20.dp
    val hero: Dp = 24.dp
    val sheet: Dp = 28.dp
    val pill: Dp = 999.dp
}

/** Shadow depths — soft ambient + blue-tinted spot, never harsh. */
object BubuShadow {
    val card: Dp = 6.dp
    val floating: Dp = 12.dp
    val hero: Dp = 16.dp
    val buttonRest: Dp = 4.dp
    val buttonPressed: Dp = 8.dp
}

/** Glassmorphism constants. */
object BubuGlass {
    /** Translucent white fill for floating glass surfaces. */
    const val Alpha: Float = 0.72f
    /** Fine white rim (border) over glass. */
    val borderAlpha: Float = 0.60f
    /** Blur radius for the backdrop (API 31+ only; older devices skip it). */
    val blurRadius: Float = 18f
}

/** Premium gradients (subtle blue / burgundy, brand tints only). */
object BubuGradients {
    /** Primary button / hero accent gradient. */
    val blue: Brush get() = PremiumBlueGradient
    /** Burgundy accent gradient. */
    val burgundy: Brush get() = PremiumBurgundyGradient
    /** Soft page wash: Soft Blue fading to white (screen backgrounds). */
    val pageWash: Brush
        get() = Brush.verticalGradient(listOf(SoftBlue.copy(alpha = 0.55f), Color.White))
    /** Sky glow behind hero art: BUBU blue halo fading out. */
    val skyGlow: Brush
        get() = Brush.radialGradient(
            listOf(BubuFur.copy(alpha = 0.35f), BubuFur.copy(alpha = 0.0f))
        )
}

/**
 * Premium type scale — extends the base KherjaTypography (Theme.kt)
 * with the larger editorial sizes the premium board uses. System font,
 * Apple-HIG tracking; Arabic renders through the same styles (the app
 * locale drives RTL, no per-language font switch — see MainActivity).
 */
object BubuType {
    /** Hero / screen hero title, 28 sp bold, tight tracking. */
    val hero: TextStyle
        @Composable get() = MaterialTheme.typography.headlineSmall.copy(
            fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp
        )
    /** Screen title, 24 sp bold (same as headlineSmall). */
    val screenTitle: TextStyle
        @Composable get() = MaterialTheme.typography.headlineSmall
    /** Card title, 17 sp semibold. */
    val cardTitle: TextStyle
        @Composable get() = MaterialTheme.typography.titleMedium
    /** Emphasis / price, 20 sp bold. */
    val price: TextStyle
        @Composable get() = TextStyle(
            fontSize = 20.sp, fontWeight = FontWeight.Bold,
            lineHeight = 26.sp, letterSpacing = (-0.25).sp
        )
    /** Small caps-ish label, 12 sp semibold, used on pills/badges. */
    val eyebrow: TextStyle
        @Composable get() = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold
        )
}

/**
 * Frosted-glass surface: translucent white + fine white rim. Use for
 * floating elements (map overlays, ETA pills, bottom sheets, floating
 * cards). Never for full screens — large surfaces stay solid white on
 * the light-grey page (see [screenBackground]).
 */
@Composable
fun Modifier.premiumGlassBackground(corner: Dp = BubuRadius.card): Modifier =
    this
        .background(
            Color.White.copy(alpha = BubuGlass.Alpha),
            RoundedCornerShape(corner)
        )
        .border(
            1.dp,
            Color.White.copy(alpha = BubuGlass.borderAlpha),
            RoundedCornerShape(corner)
        )

/**
 * Soft realistic shadow for premium cards: blue-tinted spot shadow
 * (light comes from the brand blue) over a faint black ambient shadow.
 */
@Composable
fun Modifier.premiumSoftShadow(
    elevation: Dp = BubuShadow.card,
    corner: Dp = BubuRadius.card
): Modifier = this.shadow(
    elevation = elevation,
    shape = RoundedCornerShape(corner),
    clip = false,
    ambientColor = Color.Black.copy(alpha = 0.08f),
    spotColor = RoyalBlue.copy(alpha = 0.10f)
)

/**
 * Backdrop blur for glass surfaces. Real blur only on API 31+ (where
 * RenderEffect exists); below that the translucent fill + white rim
 * still read as glass, so nothing breaks on minSdk 26.
 */
fun Modifier.premiumBlur(radius: Float = BubuGlass.blurRadius): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.graphicsLayer {
            renderEffect = RenderEffect.createBlurEffect(
                radius, radius, Shader.TileMode.CLAMP
            )
        }
    } else {
        this
    }

/** Blue-gradient fill for primary actions (see PremiumComponents). */
fun Modifier.premiumBlueGradient(corner: Dp = PremiumButtonCorner): Modifier =
    this
        .background(PremiumBlueGradient, RoundedCornerShape(corner))
        .clip(RoundedCornerShape(corner))

/** Soft page wash for premium screen roots (very subtle, white-safe). */
fun Modifier.premiumPageBackground(): Modifier =
    this.background(BubuGradients.pageWash)

/** Standard premium card inner padding (16 dp, start/end aware). */
fun Modifier.premiumCardPadding(): Modifier =
    this.padding(horizontal = BubuSpacing.md, vertical = BubuSpacing.md)
