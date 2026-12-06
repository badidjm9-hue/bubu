package dz.kherja.app.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * BUBU premium component layer (Phase 2). Additive: sits on top of the
 * existing KherjaDesign.kt primitives and reuses its tokens. No string
 * literals live here — every label is passed in by the caller from
 * string resources (EN/AR/FR), so RTL/LTR follows the app locale.
 */

/** Rounded text field (12 dp), royal-blue focus ring, optional error text. */
@Composable
fun BubuTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    singleLine: Boolean = true,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        enabled = enabled,
        isError = errorText != null,
        supportingText = errorText?.let { { Text(it) } },
        shape = RoundedCornerShape(CardCorner),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            errorContainerColor = Color.White,
            focusedIndicatorColor = RoyalBlue,
            unfocusedIndicatorColor = CardBorderGray,
            errorIndicatorColor = Burgundy
        )
    )
}

/** Search bar: pill with leading search icon; [placeholder] comes from resources. */
@Composable
fun BubuSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SecondaryGray) },
        modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        singleLine = true,
        shape = RoundedCornerShape(26.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.White,
            unfocusedContainerColor = Color.White,
            focusedIndicatorColor = RoyalBlue,
            unfocusedIndicatorColor = CardBorderGray
        )
    )
}

/**
 * "Liquid glass" card: translucent white over the map/background with a
 * hairline border and a soft top-to-bottom sheen. Use for map overlays
 * and floating panels. Subtle by design (no blur dependency, so it stays
 * cheap on low-end Android).
 */
@Composable
fun BubuGlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = Color.White.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
        shadowElevation = 6.dp
    ) {
        Box(
            Modifier.background(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)
                )
            ).padding(16.dp)
        ) { content() }
    }
}

/**
 * Vehicle selection card (car / moto). Selection state and click are the
 * caller's: this is visual only, so the existing booking logic is untouched.
 * [price] must already be formatted with formatDzd().
 */
@Composable
fun BubuVehicleCard(
    title: String,
    subtitle: String,
    price: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = 72.dp),
        shape = RoundedCornerShape(CardCorner),
        color = if (selected) RoyalBlue.copy(alpha = 0.08f) else Color.White,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) RoyalBlue else CardBorderGray),
        shadowElevation = if (selected) 4.dp else 1.dp
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(44.dp).background(LightGray, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = RoyalBlue) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SecondaryGray)
            }
            Text(
                price,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) RoyalBlue else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** Loading state: centered spinner + optional caption (pass a string resource). */
@Composable
fun BubuLoadingState(modifier: Modifier = Modifier, message: String? = null) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CircularProgressIndicator(color = RoyalBlue)
        if (message != null) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = SecondaryGray, textAlign = TextAlign.Center)
        }
    }
}

/**
 * Driver-matching pulse: three dots fading in sequence. Light (one infinite
 * transition), used on the "finding driver" screen.
 */
@Composable
fun BubuMatchingDots(modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val t = rememberInfiniteTransition(label = "matching")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(3) { i ->
            val animated by t.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = i * 150),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$i"
            )
            Box(Modifier.size(10.dp).alpha(if (reduced) 1f else animated).background(RoyalBlue, CircleShape))
        }
    }
}

/** Empty state: title + hint + optional action button. */
@Composable
fun BubuEmptyState(
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = SecondaryGray, textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) {
            KherjaSecondaryButton(actionText, onAction, Modifier.padding(top = 8.dp))
        }
    }
}

/** Error state: burgundy title, message, retry button. */
@Composable
fun BubuErrorState(
    title: String,
    message: String,
    retryText: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Burgundy, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = SecondaryGray, textAlign = TextAlign.Center)
        KherjaPrimaryButton(retryText, onRetry, Modifier.padding(top = 8.dp))
    }
}

/** Confirm dialog using the app's button styles. Destructive confirm = burgundy. */
@Composable
fun BubuConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        shape = RoundedCornerShape(16.dp),
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            if (destructive) KherjaDestructiveTextButton(confirmText, onConfirm)
            else KherjaTextButton(confirmText, onConfirm)
        },
        dismissButton = { KherjaTextButton(dismissText, onDismiss) }
    )
}

/** Inline toast-style banner (success = blue, error = burgundy). Host it at the top of a screen. */
@Composable
fun BubuToast(message: String, isError: Boolean = false, modifier: Modifier = Modifier) {
    val c = if (isError) Burgundy else RoyalBlue
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = c,
        shadowElevation = 6.dp
    ) {
        Text(
            message,
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

/**
 * True when the user turned system animations off (Developer options /
 * accessibility "remove animations"). Decorative motion must then be skipped.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    return remember(ctx) {
        try {
            Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * Press feedback shared by all BUBU buttons: quick scale-down (0.97) while
 * pressed, springy return. Skipped under reduced motion. Visual only; the
 * click behaviour is untouched.
 */
@Composable
fun Modifier.bubuPressScale(source: MutableInteractionSource): Modifier {
    val reduced = rememberReducedMotion()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduced) 0.97f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "pressScale"
    )
    return this.graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Wraps a click so it also gives a light haptic tick (where the device supports it). */
@Composable
fun rememberHapticClick(onClick: () -> Unit): () -> Unit {
    val haptic = LocalHapticFeedback.current
    return {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

/**
 * Clickable with BUBU feedback: ripple (theme default), press scale and a
 * light haptic tick. Use for icon tiles / custom tappables that are not
 * Material buttons. Same click behaviour as plain `clickable`.
 */
@Composable
fun Modifier.bubuClickable(onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val tap = rememberHapticClick(onClick)
    return this
        .bubuPressScale(source)
        .clickable(interactionSource = source, indication = LocalIndication.current, onClick = tap)
}

/**
 * Entrance for cards/sections: fade + 24 px rise, staggered by [index]
 * (50 ms steps, 280 ms each). Plays once when first composed; skipped
 * entirely under reduced motion.
 */
@Composable
fun BubuAppear(index: Int = 0, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = if (reduced) 0 else 280, delayMillis = if (reduced) 0 else index * 50),
        label = "appear"
    )
    Box(Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 24f }) { content() }
}

/**
 * Matching pulse: two expanding, fading royal-blue rings behind [content]
 * (e.g. the BUBU mascot) while a driver is being found. One infinite
 * transition; rings are not drawn under reduced motion.
 */
@Composable
fun BubuPulseAvatar(size: Dp = 96.dp, content: @Composable () -> Unit) {
    val reduced = rememberReducedMotion()
    val t = rememberInfiniteTransition(label = "pulse")
    val p by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(1800), repeatMode = RepeatMode.Restart),
        label = "pulsePhase"
    )
    Box(Modifier.size(size * 1.8f), contentAlignment = Alignment.Center) {
        if (!reduced) {
            repeat(2) { i ->
                val ph = (p + i * 0.5f) % 1f
                Box(
                    Modifier
                        .size(size * (1f + 0.8f * ph))
                        .alpha((1f - ph) * 0.3f)
                        .background(RoyalBlue, CircleShape)
                )
            }
        }
        Box(Modifier.size(size)) { content() }
    }
}

/**
 * Trip progress: [total] segments, the first [step] filled royal blue
 * (colour eases per segment). Visual only; carries no text.
 */
@Composable
fun BubuStepBar(step: Int, total: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i ->
            val c by animateColorAsState(
                if (i < step) RoyalBlue else CardBorderGray,
                tween(250), label = "step$i"
            )
            Box(Modifier.weight(1f).height(6.dp).background(c, RoundedCornerShape(3.dp)))
        }
    }
}

/** Horizontal bar for real amounts (e.g. a trip's fare vs the week's best). [fraction] is 0..1. */
@Composable
fun BubuFareBar(fraction: Float, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val f by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = tween(if (reduced) 0 else 500),
        label = "fareBar"
    )
    Box(modifier.fillMaxWidth().height(6.dp).background(LightGray, RoundedCornerShape(3.dp))) {
        Box(Modifier.fillMaxWidth(f).height(6.dp).background(RoyalBlue, RoundedCornerShape(3.dp)))
    }
}
