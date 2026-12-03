package dz.kherja.app.ui.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dz.kherja.app.ui.theme.BUBU_ENTER_MS
import dz.kherja.app.ui.theme.BubuEasing
import dz.kherja.app.ui.theme.BubuGlass
import dz.kherja.app.ui.theme.BubuPressScale
import dz.kherja.app.ui.theme.BubuRadius
import dz.kherja.app.ui.theme.BubuSpacing
import dz.kherja.app.ui.theme.Burgundy
import dz.kherja.app.ui.theme.CardBorderGray
import dz.kherja.app.ui.theme.LightGray
import dz.kherja.app.ui.theme.PremiumAmber
import dz.kherja.app.ui.theme.PremiumBlueGradient
import dz.kherja.app.ui.theme.PremiumButtonCorner
import dz.kherja.app.ui.theme.PremiumCardCorner
import dz.kherja.app.ui.theme.PremiumErrorRed
import dz.kherja.app.ui.theme.PremiumSuccessGreen
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.SoftBlue
import dz.kherja.app.ui.theme.premiumGlassBackground
import dz.kherja.app.ui.theme.premiumSoftShadow

/**
 * Premium shared components — Phase 2 of the premium redesign
 * ("BUBU — Move · Deliver · Connect", board 2026-12-02).
 *
 * Apple-inspired premium, glassmorphism, soft rounded cards, floating
 * translucent elements, generous white space. Built ONLY on the tokens
 * in ui/theme/BubuPremium.kt + KherjaDesign.kt — no hardcoded hex here.
 *
 * Screens adopt these in Phase 3; nothing here is wired into any screen
 * yet, so no existing behaviour changes. No fake/dead buttons, no
 * "Business" tile, no Google sign-in. Business logic, pricing, fares
 * (320/470/250), demo data and auth are untouched.
 *
 * RTL: every padding here uses start/end (never left/right) and the
 * MaterialTheme type scale follows the app locale (AR = RTL, set in
 * MainActivity). Icons that imply direction must use AutoMirrored
 * variants at the call site.
 */

// ---------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------

/**
 * GlassCard — the premium floating surface: translucent white fill
 * (72%), fine white rim, soft blue-tinted shadow. For map overlays,
 * ETA pills, floating banners and bottom sheets — never for full
 * screens or large content cards (those use [BubuCard]).
 *
 * NOTE on blur: a true backdrop blur cannot be faked by blurring the
 * card itself (that would blur its own text). The translucency +
 * white rim + shadow IS the glass treatment on every API level; the
 * [dz.kherja.app.ui.theme.premiumBlur] modifier exists only for a
 * dedicated background layer behind content, never on content.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = PremiumCardCorner,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val glass = Modifier
        .premiumGlassBackground(corner = corner)
        .premiumSoftShadow(corner = corner)
    val inner = @Composable {
        Column(Modifier.padding(BubuSpacing.md)) { content() }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.then(glass),
            shape = RoundedCornerShape(corner),
            color = Color.Transparent
        ) { inner() }
    } else {
        Surface(
            modifier = modifier.then(glass),
            shape = RoundedCornerShape(corner),
            color = Color.Transparent
        ) { inner() }
    }
}

/**
 * BubuCard — THE premium content card: solid white, 20 dp corners,
 * 1 dp border, soft blue-tinted shadow, 16 dp inner padding. The
 * Phase-3 replacement for ad-hoc white cards; [KherjaCard] (12 dp)
 * stays valid for compact list rows.
 */
@Composable
fun BubuCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(PremiumCardCorner)
    val cardModifier = modifier
        .premiumSoftShadow(corner = PremiumCardCorner)
        .background(Color.White, shape)
        .border(1.dp, CardBorderGray, shape)
        .clip(shape)
    if (onClick != null) {
        Box(
            modifier = cardModifier.clickable(onClick = onClick),
            contentAlignment = Alignment.TopStart
        ) {
            Column(Modifier.padding(BubuSpacing.md)) { content() }
        }
    } else {
        Box(modifier = cardModifier) {
            Column(Modifier.padding(BubuSpacing.md)) { content() }
        }
    }
}

// ---------------------------------------------------------------------------
// Button system
// ---------------------------------------------------------------------------

/** Button feedback states — one button, four honest states. */
enum class BubuButtonState { Idle, Loading, Success, Disabled }

private val PremiumButtonShape = RoundedCornerShape(PremiumButtonCorner)

@Composable
private fun BubuButtonLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall)
}

/**
 * Primary button — blue-gradient pill (Royal Blue → lighter Royal Blue
 * tint), white text, 52 dp min height, 16 dp corners, soft lift.
 * States: [BubuButtonState.Loading] shows a spinner and ignores taps;
 * [BubuButtonState.Success] shows a check; [BubuButtonState.Disabled]
 * (or enabled=false) renders flat light grey. Exactly ONE primary
 * action per screen.
 */
@Composable
fun BubuPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    state: BubuButtonState = BubuButtonState.Idle,
    enabled: Boolean = true
) {
    val effectiveEnabled = enabled && state != BubuButtonState.Loading &&
        state != BubuButtonState.Disabled
    val isSuccess = state == BubuButtonState.Success
    val isLoading = state == BubuButtonState.Loading
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(
                if (effectiveEnabled) {
                    Modifier.background(PremiumBlueGradient, PremiumButtonShape)
                } else {
                    Modifier
                }
            ),
        enabled = effectiveEnabled,
        shape = PremiumButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = Color.White,
            disabledContainerColor = LightGray,
            disabledContentColor = SecondaryGray
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 4.dp,
            pressedElevation = 8.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 24.dp)
    ) {
        when {
            isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            isSuccess -> {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
            else -> BubuButtonLabel(text)
        }
    }
}

/**
 * Secondary button — frosted glass: translucent white fill, fine white
 * rim, royal-blue text. For the second action on a screen (View trip,
 * Retry, secondary navigation). Never the main action.
 */
@Composable
fun BubuSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        enabled = enabled,
        shape = PremiumButtonShape,
        border = BorderStroke(1.dp, Color.White.copy(alpha = BubuGlass.borderAlpha)),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White.copy(alpha = BubuGlass.Alpha),
            contentColor = RoyalBlue,
            disabledContainerColor = LightGray,
            disabledContentColor = SecondaryGray
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 2.dp,
            pressedElevation = 4.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) { BubuButtonLabel(text) }
}

/**
 * Destructive button — soft red: light-red tint fill, red text, soft
 * red border. Only for genuinely destructive confirms (Cancel ride,
 * Delete account, Decline). Set [filled] for the filled-red variant
 * when the destructive action is the screen's main action.
 */
@Composable
fun BubuDestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    filled: Boolean = false
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        enabled = enabled,
        shape = PremiumButtonShape,
        border = if (filled) null else BorderStroke(
            1.dp, PremiumErrorRed.copy(alpha = 0.40f)
        ),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) PremiumErrorRed
            else PremiumErrorRed.copy(alpha = 0.12f),
            contentColor = if (filled) Color.White else PremiumErrorRed,
            disabledContainerColor = LightGray,
            disabledContentColor = SecondaryGray
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (filled) 4.dp else 0.dp,
            pressedElevation = if (filled) 8.dp else 2.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 24.dp)
    ) { BubuButtonLabel(text) }
}

// ---------------------------------------------------------------------------
// Bottom navigation styling
// ---------------------------------------------------------------------------

/**
 * Bottom-nav item colours for the premium bar: selected tab royal
 * blue with a Soft Blue indicator pill; unselected tabs secondary grey.
 * Use with [BubuBottomNavBar] (or any NavigationBar) — the indicator
 * colour is what makes the selected tab read as a floating pill.
 */
@Composable
fun bubuNavItemColors(): NavigationBarItemColors =
    NavigationBarItemDefaults.colors(
        selectedIconColor = RoyalBlue,
        selectedTextColor = RoyalBlue,
        unselectedIconColor = SecondaryGray,
        unselectedTextColor = SecondaryGray,
        indicatorColor = SoftBlue
    )

/**
 * Premium bottom bar: frosted translucent white (glass) with no tonal
 * elevation, so content scrolling underneath stays faintly visible
 * and the bar floats above the page like the board's floating UI.
 * Pass the tab items as [content]; pair each item with
 * [bubuNavItemColors].
 */
@Composable
fun BubuBottomNavBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    NavigationBar(
        modifier = modifier,
        containerColor = Color.White.copy(alpha = 0.85f),
        tonalElevation = 0.dp,
        content = content
    )
}

// ---------------------------------------------------------------------------
// Motion helpers (built on BubuMotion — no new durations invented)
// ---------------------------------------------------------------------------

/**
 * Entrance fade + slide for premium content: fades in while rising
 * slightly (BUBU_ENTER_MS, FastOutSlowInEasing — the shared motion
 * token). Gate on SettingsViewModel.animationsAllowed at the call site
 * when reduced motion is on (same rule MainActivity already follows).
 */
@Composable
fun BubuEntrance(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { it / 4 },
            animationSpec = tween(durationMillis = BUBU_ENTER_MS, easing = BubuEasing)
        ) + fadeIn(animationSpec = tween(durationMillis = BUBU_ENTER_MS, easing = BubuEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = BUBU_ENTER_MS)),
        modifier = modifier
    ) { content() }
}

/**
 * Press-scale wrapper: scales content to 0.97 while pressed (via the
 * shared [BubuPressScale]) and handles the tap. Use for premium cards
 * and tiles that act as buttons.
 */
@Composable
fun BubuPressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    BubuPressScale(pressed = pressed && enabled, modifier = modifier) {
        Box(
            modifier = Modifier.clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
        ) { content() }
    }
}

// ---------------------------------------------------------------------------
// Loading / success / error feedback
// ---------------------------------------------------------------------------

/** Feedback kinds for [BubuFeedbackBanner] — green = success only. */
enum class BubuFeedbackKind { Loading, Success, Error, Info }

/**
 * Inline feedback banner: tinted background + icon + message.
 * - Loading: soft-blue tint, spinner. - Success: green tint, check
 *   (the ONLY green use besides online/verified badges).
 * - Error: soft-red tint. - Info: burgundy tint.
 * Use for form errors, sync failures and success confirmations; never
 * present a pending item as confirmed.
 */
@Composable
fun BubuFeedbackBanner(
    kind: BubuFeedbackKind,
    message: String,
    modifier: Modifier = Modifier
) {
    val (bg, fg, icon): Triple<Color, Color, ImageVector> = when (kind) {
        BubuFeedbackKind.Loading -> Triple(
            SoftBlue, RoyalBlue, Icons.Filled.Info
        )
        BubuFeedbackKind.Success -> Triple(
            PremiumSuccessGreen.copy(alpha = 0.12f),
            PremiumSuccessGreen, Icons.Filled.CheckCircle
        )
        BubuFeedbackKind.Error -> Triple(
            PremiumErrorRed.copy(alpha = 0.10f),
            PremiumErrorRed, Icons.Filled.Error
        )
        BubuFeedbackKind.Info -> Triple(
            Burgundy.copy(alpha = 0.10f), Burgundy, Icons.Filled.Info
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(BubuRadius.md))
            .padding(horizontal = BubuSpacing.sm, vertical = BubuSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (kind == BubuFeedbackKind.Loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = fg,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = message,
            color = fg,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = BubuSpacing.xs)
        )
    }
}
