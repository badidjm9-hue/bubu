package dz.kherja.app.ui.glass

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.Canvas

// ============================================================================ screen frame
/** Standard screen frame: reference background + content + optional top/bottom bars. */
@Composable
fun BubuScreen(
    modifier: Modifier = Modifier, topBar: (@Composable () -> Unit)? = null, bottomBar: (@Composable () -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    BubuBackground(modifier) {
        Column(Modifier.fillMaxSize()) {
            if (topBar != null) topBar()
            Box(Modifier.weight(1f).fillMaxWidth(), content = content)
            if (bottomBar != null) bottomBar()
        }
    }
}

// ============================================================================ hero & finance cards
/** "Ride Smart — Get 20% OFF" card: sky-blue gradient, headline, burgundy CTA, 3D art bleeding off the right edge. */
@Composable
fun BubuHeroCard(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, ctaText: String? = null, onCta: (() -> Unit)? = null,
    illustration: String = "photo_car_road", height: Dp = 112.dp,
) {
    // Stitch hero (card-elevated): rounded-xl, bg-surface/85, p20, grid 7/5 — text left, 112px-high rounded-20 image right.
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.fillMaxWidth().bubuShadow(y = 16.dp, blur = 36.dp, shape = shape, color = BubuColor.Blue, alpha = 0.16f)
            .clip(shape).background(BubuColor.Card.copy(alpha = 0.85f)).border(1.dp, BubuColor.Hairline, shape).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(7f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(title, style = BubuType.heading)
                if (subtitle != null) Text(subtitle, style = BubuType.body.copy(color = BubuColor.TextSecondary))
            }
            if (ctaText != null && onCta != null) {
                Row(
                    Modifier.bubuShadow(y = 10.dp, blur = 24.dp, shape = RoundedCornerShape(BubuRadius.Pill), color = BubuColor.Burgundy, alpha = 0.35f)
                        .clip(RoundedCornerShape(BubuRadius.Pill)).background(BubuColor.Burgundy).pressScale(onCta)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(ctaText, style = BubuType.labelMd.copy(color = Color.White), maxLines = 1)
                    BubuIcon("arrow_forward", size = 16.dp, tint = Color.White, mirror = true)
                }
            }
        }
        Box(Modifier.weight(5f).height(height).bubuShadow(y = 8.dp, blur = 20.dp, shape = RoundedCornerShape(BubuRadius.Lg), color = BubuColor.ShadowNavy, alpha = 0.12f)
            .clip(RoundedCornerShape(BubuRadius.Lg))) { BubuIllustration(illustration, Modifier.fillMaxSize(), ContentScale.Crop) }
    }
}

/** Blue wallet-style balance card with the white "+" button (reference "Balance 3,250 DZD"). */
@Composable
fun BubuBalanceCard(label: String, amount: String, modifier: Modifier = Modifier, onAction: (() -> Unit)? = null, actionIcon: String = "plus") {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Box(
        modifier.fillMaxWidth().bubuShadow(shape = shape, color = BubuColor.Blue, alpha = 0.30f).clip(shape).background(BubuGradient.walletCard())
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.20f), Color.Transparent), endY = 160f)))
        Row(Modifier.padding(20.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = BubuType.bodyLg.copy(color = Color.White.copy(alpha = 0.92f)))
                Spacer(Modifier.height(4.dp))
                Text(amount, style = BubuType.display.copy(color = Color.White))
            }
            if (onAction != null) GlassIconButton(actionIcon, onAction, size = 56.dp)
        }
    }
}

/** Driver header block: navy→blue gradient sheet with a frosted "Today Earnings" card inside. */
@Composable
fun BubuNavyHeader(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(bottomStart = BubuRadius.Sheet, bottomEnd = BubuRadius.Sheet)
    Column(
        modifier.fillMaxWidth().clip(shape).background(BubuGradient.navyHeaderVertical()).padding(horizontal = BubuSpace.Screen, vertical = BubuSpace.Lg),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content
    )
}

/** Frosted-on-navy card ("Today Earnings 3,250 DZD" + chart glyph). */
@Composable
fun BubuEarningsCard(label: String, amount: String, modifier: Modifier = Modifier, icon: String = "analytics") {
    val shape = RoundedCornerShape(BubuRadius.Card)
    Row(
        modifier.fillMaxWidth().clip(shape).background(BubuColor.Card.copy(alpha = 0.14f)).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = BubuType.bodyLg.copy(color = Color.White.copy(alpha = 0.9f)))
            Text(amount, style = BubuType.display.copy(color = Color.White))
        }
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(BubuRadius.Md)).background(BubuColor.Card.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            BubuIcon(icon, size = 28.dp, tint = Color.White)
        }
    }
}

/** KPI card: label, big number, green/burgundy delta (reference admin "Total Rides 12,540 ↑12%"). */
@Composable
fun BubuStatCard(label: String, value: String, modifier: Modifier = Modifier, delta: String? = null, positive: Boolean = true, icon: String? = null) {
    GlassCard(modifier, contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = BubuType.label, modifier = Modifier.weight(1f), maxLines = 1)
            if (icon != null) BubuIcon(icon, size = 22.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(value, style = BubuType.title)
        if (delta != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                BubuIcon(if (positive) "trend_up" else "trend_down", size = 16.dp)
                Text(delta, style = BubuType.label.copy(color = if (positive) BubuColor.Success else BubuColor.Burgundy))
            }
        }
    }
}

/** Smooth area line chart (reference admin chart & driver earnings). Values are drawn left→right. */
@Composable
fun BubuLineChart(values: List<Float>, modifier: Modifier = Modifier, height: Dp = 140.dp, color: Color = BubuColor.Blue) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (values.size < 2) return@Canvas
        val maxV = (values.maxOrNull() ?: 1f).coerceAtLeast(1f); val minV = values.minOrNull() ?: 0f
        val range = (maxV - minV).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1)
        fun pt(i: Int) = Offset(i * stepX, size.height - ((values[i] - minV) / range) * (size.height * 0.82f) - size.height * 0.08f)
        // faint grid
        for (g in 0..3) drawLine(Color(0xFF6D797E).copy(alpha = 0.18f), Offset(0f, size.height * g / 3f), Offset(size.width, size.height * g / 3f), 1.dp.toPx())
        val line = Path().apply {
            moveTo(pt(0).x, pt(0).y)
            for (i in 1 until values.size) {
                val p0 = pt(i - 1); val p1 = pt(i); val mx = (p0.x + p1.x) / 2f
                cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
            }
        }
        val area = Path().apply { addPath(line); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.02f))))
        drawPath(line, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}

// ============================================================================ states
@Composable
fun Modifier.shimmer(): Modifier {
    // Reduce Motion: a static soft block (no sweeping highlight).
    if (dz.kherja.app.ui.glass.motion.LocalReduceMotion.current) return this.background(BubuColor.Card.copy(alpha = 0.55f), RoundedCornerShape(BubuRadius.Sm))
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(-1f, 2f, infiniteRepeatable(tween(1300, easing = LinearEasing), RepeatMode.Restart), label = "x")
    return this.background(
        Brush.horizontalGradient(
            listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.35f)),
            startX = x * 600f, endX = x * 600f + 600f
        ), RoundedCornerShape(BubuRadius.Sm)
    )
}

/** Loading skeleton block (use several to mimic the real layout, never a lone spinner for lists). */
@Composable
fun SkeletonBox(modifier: Modifier = Modifier, height: Dp = 16.dp) { Box(modifier.height(height).shimmer()) }

@Composable
fun SkeletonCard(modifier: Modifier = Modifier, lines: Int = 2) {
    GlassCard(modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(BubuRadius.Md)).shimmer())
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SkeletonBox(Modifier.fillMaxWidth(0.55f), 14.dp)
                repeat(lines - 1) { SkeletonBox(Modifier.fillMaxWidth(0.8f), 12.dp) }
            }
        }
    }
}

@Composable
private fun StateColumn(
    illustration: String, title: String, body: String?, modifier: Modifier, actionText: String?, onAction: (() -> Unit)?,
    actionStyle: BubuButtonStyle = BubuButtonStyle.Primary, secondaryText: String? = null, onSecondary: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BubuIllustration(illustration, Modifier.size(150.dp))
        Text(title, style = BubuType.heading, textAlign = TextAlign.Center)
        if (body != null) Text(body, style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
        if (actionText != null && onAction != null) { Spacer(Modifier.height(4.dp)); BubuButton(actionText, onAction, style = actionStyle) }
        if (secondaryText != null && onSecondary != null) BubuTextButton(secondaryText, onSecondary)
    }
}

@Composable
fun EmptyState(title: String, modifier: Modifier = Modifier, body: String? = null, actionText: String? = null, onAction: (() -> Unit)? = null, illustration: String = "empty_box") =
    StateColumn(illustration, title, body, modifier, actionText, onAction)

@Composable
fun ErrorState(title: String, modifier: Modifier = Modifier, body: String? = null, retryText: String? = null, onRetry: (() -> Unit)? = null) =
    StateColumn("error_cloud", title, body, modifier, retryText, onRetry)

@Composable
fun SuccessState(title: String, modifier: Modifier = Modifier, body: String? = null, actionText: String? = null, onAction: (() -> Unit)? = null) =
    StateColumn("success_burst", title, body, modifier, actionText, onAction)

/** Thin glass strip for offline / info / warning notices (sync pending, commission overdue…). */
@Composable
fun BubuNoticeBanner(text: String, status: BubuStatus, modifier: Modifier = Modifier, icon: String? = null, actionText: String? = null, onAction: (() -> Unit)? = null) {
    val (bg, fg) = when (status) {
        BubuStatus.Danger, BubuStatus.Burgundy -> BubuColor.LightBurgundy to BubuColor.Burgundy
        BubuStatus.Warning -> BubuColor.WarningSoft to Color(0xFF9A6A00)
        BubuStatus.Success -> BubuColor.SuccessSoft to BubuColor.Success
        else -> BubuColor.LightBlue to BubuColor.Blue
    }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(BubuRadius.Md)).background(bg).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (icon != null) BubuIcon(icon, size = 22.dp)
        Text(text, style = BubuType.bodySm.copy(color = fg), modifier = Modifier.weight(1f))
        if (actionText != null && onAction != null) BubuTextButton(actionText, onAction, color = fg)
    }
}

// ============================================================================ dialogs & sheets
@Composable
fun BubuDialog(
    title: String, onDismiss: () -> Unit, modifier: Modifier = Modifier, message: String? = null, icon: String? = null,
    confirmText: String, onConfirm: () -> Unit, dismissText: String? = null, destructive: Boolean = false, content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Dialog(onDismissRequest = onDismiss) {
        // Reference popIn keyframes: scale .94 → 1.015 (70 %) → 1, opacity 0 → 1 (450 ms); Reduce Motion → static.
        val reduced = dz.kherja.app.ui.glass.motion.LocalReduceMotion.current
        val pop = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(if (reduced) 1f else 0.94f) }
        androidx.compose.runtime.LaunchedEffect(Unit) {
            if (!reduced) pop.animateTo(1f, androidx.compose.animation.core.keyframes {
                durationMillis = BubuMotionSpec.PopInDurationMs.toInt()
                0.94f at 0 using BubuMotionSpec.PopInEasing
                1.015f at (BubuMotionSpec.PopInDurationMs * 0.7f).toInt() using BubuMotionSpec.PopInEasing
            })
        }
        GlassCard(modifier.fillMaxWidth().graphicsLayer {
            scaleX = pop.value; scaleY = pop.value
            alpha = if (reduced) 1f else ((pop.value - 0.94f) / 0.06f).coerceIn(0f, 1f)
        }, shape = RoundedCornerShape(BubuRadius.Sheet), strong = true, contentPadding = 22.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (icon != null) GlassIconTile(icon, size = 64.dp, tint = if (destructive) BubuColor.LightBurgundy else BubuColor.LightBlue)
                Text(title, style = BubuType.heading, textAlign = TextAlign.Center)
                if (message != null) Text(message, style = BubuType.body.copy(color = BubuColor.TextSecondary), textAlign = TextAlign.Center)
                if (content != null) content()
                Spacer(Modifier.height(4.dp))
                BubuButton(confirmText, onConfirm, style = if (destructive) BubuButtonStyle.Burgundy else BubuButtonStyle.Primary)
                if (dismissText != null) BubuButton(dismissText, onDismiss, style = BubuButtonStyle.Glass, height = 48.dp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BubuBottomSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = BubuRadius.Sheet, topEnd = BubuRadius.Sheet),
        containerColor = BubuColor.Card.copy(alpha = 0.96f), dragHandle = {
            Box(Modifier.padding(vertical = 10.dp).width(44.dp).height(5.dp).clip(CircleShape).background(BubuColor.TextTertiary.copy(alpha = 0.5f)))
        }
    ) { Column(modifier.fillMaxWidth().padding(horizontal = BubuSpace.Screen).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content) }
}
